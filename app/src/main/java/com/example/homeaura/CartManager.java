package com.example.homeaura;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CartManager — Persistent cart state for each authenticated user.
 * Supports cross-category additions, real-time listener updates, and Firestore backup.
 */
public class CartManager {

    public static class CartItem {
        public String serviceName;
        public String optionLabel;
        public int pricePerUnit;
        public int quantity;

        public CartItem(String serviceName, String optionLabel, int pricePerUnit, int quantity) {
            this.serviceName = serviceName;
            this.optionLabel = optionLabel;
            this.pricePerUnit = pricePerUnit;
            this.quantity = quantity;
        }

        public int lineTotal() {
            return pricePerUnit * quantity;
        }
    }

    /** Fixed platform fee charged per individual service item (per unit) in the cart. */
    public static final int PLATFORM_FEE_PER_ITEM = 25;

    public interface CartChangeListener {
        void onCartChanged();
    }

    private static CartManager instance;

    public static synchronized CartManager getInstance() {
        if (instance == null) {
            instance = new CartManager();
        }
        return instance;
    }

    private final List<CartItem> items = new ArrayList<>();
    private final List<CartChangeListener> listeners = new ArrayList<>();
    private Context appContext;

    private CartManager() {}

    public void init(Context context) {
        this.appContext = context.getApplicationContext();
        loadCartFromStorage();
    }

    /**
     * Adds the item to the cart only if the exact (serviceName, optionLabel) pair is NOT already
     * present. If the pair is already in the cart, does nothing (no duplicate, no quantity bump).
     *
     * @return true if the item was added, false if it was already in the cart.
     */
    public synchronized boolean addOrIncrement(String serviceName, String optionLabel, int pricePerUnit) {
        for (CartItem item : items) {
            if (item.serviceName.equals(serviceName) && item.optionLabel.equals(optionLabel)) {
                // Already in cart — do not add a duplicate.
                return false;
            }
        }
        items.add(new CartItem(serviceName, optionLabel, pricePerUnit, 1));
        saveCartToStorage();
        notifyListeners();
        return true;
    }

    /** Returns true if the exact (serviceName, optionLabel) pair is currently in the cart. */
    public synchronized boolean isInCart(String serviceName, String optionLabel) {
        for (CartItem item : items) {
            if (item.serviceName.equals(serviceName) && item.optionLabel.equals(optionLabel)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Cleaning services keep quantity controls; quantity cannot drop below 1
     * while the line stays in the cart (delete removes it instead).
     */
    public synchronized boolean isCleaningService(String serviceName) {
        if (serviceName == null) return false;
        return serviceName.equals("Intense Bathroom Cleaning")
                || serviceName.equals("Dining Table & Chairs Cleaning")
                || serviceName.equals("Sofa Cleaning")
                || serviceName.equals("Carpet Cleaning")
                || serviceName.equals("Sofa + Carpet Combo")
                || serviceName.equals("Bathroom + Kitchen Combo");
    }

    public synchronized void decrement(String serviceName, String optionLabel) {
        for (int i = 0; i < items.size(); i++) {
            CartItem item = items.get(i);
            if (item.serviceName.equals(serviceName) && item.optionLabel.equals(optionLabel)) {
                item.quantity--;
                if (item.quantity <= 0) {
                    items.remove(i);
                }
                saveCartToStorage();
                notifyListeners();
                return;
            }
        }
    }

    public synchronized void setQuantity(int index, int qty) {
        if (index < 0 || index >= items.size()) return;
        if (qty <= 0) {
            items.remove(index);
        } else {
            items.get(index).quantity = qty;
        }
        saveCartToStorage();
        notifyListeners();
    }

    public synchronized int getQuantity(String serviceName, String optionLabel) {
        for (CartItem item : items) {
            if (item.serviceName.equals(serviceName) && item.optionLabel.equals(optionLabel)) {
                return item.quantity;
            }
        }
        return 0;
    }

    public synchronized void clear() {
        items.clear();
        saveCartToStorage();
        notifyListeners();
    }

    public synchronized List<CartItem> getItems() {
        return new ArrayList<>(items);
    }

    public synchronized int getTotalItems() {
        int count = 0;
        for (CartItem item : items) {
            count += item.quantity;
        }
        return count;
    }

    public synchronized int getTotalPrice() {
        int sum = 0;
        for (CartItem item : items) {
            sum += item.lineTotal();
        }
        return sum;
    }

    /** Platform fee = ₹25 × total number of service items (each unit of every line counts). */
    public synchronized int getPlatformFee() {
        return PLATFORM_FEE_PER_ITEM * getTotalItems();
    }

    /** Final payable amount = service subtotal + platform fee (all int rupee math). */
    public synchronized int getFinalPayable() {
        return getTotalPrice() + getPlatformFee();
    }

    public void addListener(CartChangeListener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(CartChangeListener listener) {
        listeners.remove(listener);
    }

    private void notifyListeners() {
        for (CartChangeListener listener : listeners) {
            listener.onCartChanged();
        }
    }

    private String getStorageKey() {
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            return "cart_" + FirebaseAuth.getInstance().getCurrentUser().getUid();
        }
        return "cart_guest";
    }

    private void saveCartToStorage() {
        if (appContext == null) return;
        try {
            SharedPreferences prefs = appContext.getSharedPreferences("HomeAuraCart", Context.MODE_PRIVATE);
            JSONArray array = new JSONArray();
            for (CartItem item : items) {
                JSONObject obj = new JSONObject();
                obj.put("serviceName", item.serviceName);
                obj.put("optionLabel", item.optionLabel);
                obj.put("pricePerUnit", item.pricePerUnit);
                obj.put("quantity", item.quantity);
                array.put(obj);
            }
            prefs.edit().putString(getStorageKey(), array.toString()).apply();

            // Also persist to Firestore if user is authenticated
            if (FirebaseAuth.getInstance().getCurrentUser() != null) {
                String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
                Map<String, Object> data = new HashMap<>();
                data.put("cartJson", array.toString());
                FirebaseFirestore.getInstance().collection("users").document(uid)
                        .set(data, SetOptions.merge());
            }
        } catch (Exception ignored) {}
    }

    public void loadCartFromStorage() {
        if (appContext == null) return;
        try {
            SharedPreferences prefs = appContext.getSharedPreferences("HomeAuraCart", Context.MODE_PRIVATE);
            String jsonStr = prefs.getString(getStorageKey(), null);
            if (jsonStr != null && !jsonStr.isEmpty()) {
                parseCartJson(jsonStr);
            }

            // Sync with Firestore if logged in
            if (FirebaseAuth.getInstance().getCurrentUser() != null) {
                String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
                FirebaseFirestore.getInstance().collection("users").document(uid).get()
                        .addOnSuccessListener(doc -> {
                            if (doc != null && doc.contains("cartJson")) {
                                String remoteJson = doc.getString("cartJson");
                                if (remoteJson != null && !remoteJson.isEmpty()) {
                                    parseCartJson(remoteJson);
                                    notifyListeners();
                                }
                            }
                        });
            }
        } catch (Exception ignored) {}
    }

    private synchronized void parseCartJson(String jsonStr) {
        try {
            items.clear();
            JSONArray array = new JSONArray(jsonStr);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                items.add(new CartItem(
                        obj.getString("serviceName"),
                        obj.getString("optionLabel"),
                        obj.getInt("pricePerUnit"),
                        obj.getInt("quantity")
                ));
            }
        } catch (Exception ignored) {}
    }
}
