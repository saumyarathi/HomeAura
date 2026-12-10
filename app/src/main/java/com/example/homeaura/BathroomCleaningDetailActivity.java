package com.example.homeaura;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.Source;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * BathroomCleaningDetailActivity
 *
 * Shows:
 *  - Hero image + back button (with notch clearance)
 *  - Title / rating
 *  - Horizontal scrollable option cards:
 *      â€¢ Bottom-right + and - stepper buttons
 *      â€¢ Heart / Add to Wishlist on each card (saves to Firestore under users/{uid}/wishlist)
 *  - Equipment section with uncut bathroom_cleaning_2 image
 *  - What is covered checklist
 *  - Rectangular CART button at the bottom (visible only when cart has >= 1 service)
 */
public class BathroomCleaningDetailActivity extends AppCompatActivity
        implements CartManager.CartChangeListener {

    private static final String SERVICE_NAME = "Intense Bathroom Cleaning";

    private static final String[] LABELS = {"1 Bathroom", "2 Bathrooms", "3 Bathrooms"};
    private static final int[]    PRICES = {550, 950, 1350};

    private View         cartBar;
    private TextView     tvCartCount;
    private TextView     tvCartTotal;
    private LinearLayout optionsRow;
    private final Set<String> wishlistedDocIds = new HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CartManager.getInstance().init(this);
        setContentView(R.layout.activity_bathroom_cleaning_detail);

        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        cartBar      = findViewById(R.id.cartBar);
        tvCartCount  = findViewById(R.id.tvCartCount);
        tvCartTotal  = findViewById(R.id.tvCartTotal);
        cartBar.setOnClickListener(v ->
                startActivity(new Intent(this, CartActivity.class)));

        optionsRow = findViewById(R.id.optionsRow);

        CartManager.getInstance().addListener(this);
        loadWishlistState();
        updateCartBar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        CartManager.getInstance().loadCartFromStorage();
        loadWishlistState();
        updateCartBar();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        CartManager.getInstance().removeListener(this);
    }

    @Override
    public void onCartChanged() {
        runOnUiThread(() -> {
            renderOptionCards();
            updateCartBar();
        });
    }

    private void updateCartBar() {
        int total = CartManager.getInstance().getTotalItems();
        int price = CartManager.getInstance().getTotalPrice();
        if (total > 0) {
            cartBar.setVisibility(View.VISIBLE);
            tvCartCount.setText(total + (total == 1 ? " service" : " services"));
            if (tvCartTotal != null) tvCartTotal.setText("\u20B9" + price);
        } else {
            cartBar.setVisibility(View.GONE);
        }
    }

    /** Fetch wishlist doc IDs from Firestore, then re-render cards. */
    private void loadWishlistState() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            renderOptionCards();
            return;
        }
        FirebaseFirestore.getInstance()
                .collection("users").document(user.getUid()).collection("wishlist")
                .get(Source.SERVER)
                .addOnSuccessListener(snapshots -> {
                    wishlistedDocIds.clear();
                    for (QueryDocumentSnapshot doc : snapshots) {
                        wishlistedDocIds.add(doc.getId());
                    }
                    renderOptionCards();
                })
                .addOnFailureListener(e -> renderOptionCards());
    }

    private void renderOptionCards() {
        if (optionsRow == null) return;
        optionsRow.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        for (int i = 0; i < LABELS.length; i++) {
            final String label = LABELS[i];
            final int    price = PRICES[i];
            final String docId = (SERVICE_NAME + "_" + label).replaceAll("[^a-zA-Z0-9_]", "_");

            View card = inflater.inflate(R.layout.item_cleaning_option_card, optionsRow, false);

            TextView  tvLabel         = card.findViewById(R.id.tvOptionLabel);
            TextView  tvPrice         = card.findViewById(R.id.tvOptionPrice);
            ImageView btnWishlist     = card.findViewById(R.id.btnWishlist);
            TextView  tvAddToWishlist = card.findViewById(R.id.tvAddToWishlist);

            tvLabel.setText(label);
            tvPrice.setText("\u20B9" + price);

            // — Wishlist heart toggle —
            boolean isWishlisted = wishlistedDocIds.contains(docId);
            if (isWishlisted) {
                btnWishlist.setColorFilter(Color.parseColor("#E91E63"));
                tvAddToWishlist.setText("Wishlisted");
            } else {
                btnWishlist.setColorFilter(Color.parseColor("#BDBDBD"));
                tvAddToWishlist.setText("Add to Wishlist");
            }

            View.OnClickListener wishlistClick = v -> {
                if (wishlistedDocIds.contains(docId)) {
                    // Already wishlisted — remove it
                    removeFromWishlist(SERVICE_NAME, label, docId, btnWishlist, tvAddToWishlist);
                } else {
                    // Add to wishlist
                    addToWishlist(SERVICE_NAME, label, "\u20B9" + price, docId, btnWishlist, tvAddToWishlist);
                }
            };
            btnWishlist.setOnClickListener(wishlistClick);
            tvAddToWishlist.setOnClickListener(wishlistClick);

            // Explicit Add button; its state mirrors the shared cart and re-renders on cart changes
            Button btnAddToCart = card.findViewById(R.id.btnAddToCart);
            boolean alreadyInCart = CartManager.getInstance().isInCart(SERVICE_NAME, label);
            btnAddToCart.setText(alreadyInCart ? "✓ Added" : "+ Add");
            btnAddToCart.setEnabled(!alreadyInCart);
            btnAddToCart.setOnClickListener(v ->
                    CartManager.getInstance().addOrIncrement(SERVICE_NAME, label, price));

            optionsRow.addView(card);
        }
    }

    private void addToWishlist(String serviceName, String optionLabel, String price,
                                String docId, ImageView heart, TextView label) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            Toast.makeText(this, "Please log in first", Toast.LENGTH_SHORT).show();
            return;
        }
        // Optimistic UI update
        wishlistedDocIds.add(docId);
        heart.setColorFilter(Color.parseColor("#E91E63"));
        label.setText("Wishlisted");

        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        Map<String, Object> item = new HashMap<>();
        item.put("serviceName", serviceName);
        item.put("optionLabel", optionLabel);
        item.put("serviceType", "cleaning");
        item.put("price", price);
        item.put("addedAt", FieldValue.serverTimestamp());

        FirebaseFirestore.getInstance().collection("users")
                .document(uid).collection("wishlist").document(docId)
                .set(item)
                .addOnSuccessListener(aVoid ->
                        Toast.makeText(this, "Added to wishlist", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> {
                    // Roll back optimistic update
                    wishlistedDocIds.remove(docId);
                    heart.setColorFilter(Color.parseColor("#BDBDBD"));
                    label.setText("Add to Wishlist");
                    Toast.makeText(this, "Failed to add to wishlist", Toast.LENGTH_SHORT).show();
                });
    }

    private void removeFromWishlist(String serviceName, String optionLabel,
                                     String docId, ImageView heart, TextView label) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        // Optimistic UI update
        wishlistedDocIds.remove(docId);
        heart.setColorFilter(Color.parseColor("#BDBDBD"));
        label.setText("Add to Wishlist");

        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        FirebaseFirestore.getInstance().collection("users")
                .document(uid).collection("wishlist").document(docId)
                .delete()
                .addOnSuccessListener(aVoid ->
                        Toast.makeText(this, "Removed from wishlist", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> {
                    // Roll back
                    wishlistedDocIds.add(docId);
                    heart.setColorFilter(Color.parseColor("#E91E63"));
                    label.setText("Wishlisted");
                    Toast.makeText(this, "Failed to remove", Toast.LENGTH_SHORT).show();
                });
    }
}

