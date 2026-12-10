package com.example.homeaura;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.view.LayoutInflater;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.List;

/**
 * HomeActivity — Main user panel screen.
 * Bottom nav: Services | Wishlist | My Orders
 * Header: Profile icon only (no wishlist icon in header)
 */
public class HomeActivity extends AppCompatActivity implements CartManager.CartChangeListener {

    private static final String TAG = "HomeAuraLocationDebug";

    // Views
    private TextView greetingText;
    private View layoutHeaderAddress;
    private TextView tvAddressTitle;
    private TextView userAddressText;
    private ActivityResultLauncher<Intent> locationLauncher;

    // Cart Bar
    private View cartBar;
    private TextView tvCartCount;

    // Service category cards
    private LinearLayout gardeningCard;
    private LinearLayout cleaningCard;
    private LinearLayout pestControlCard;

    // Header icons — profile only
    private ImageView headerProfileIcon;

    private EditText homeSearchEditText;
    private LinearLayout homeSearchResults;

    // Bottom navigation items (3 tabs)
    private LinearLayout navHome;      // Services
    private LinearLayout navWishlist;  // Wishlist
    private LinearLayout navOrders;    // My Orders

    // Firebase
    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        if (mAuth.getCurrentUser() == null) {
            goToLogin();
            return;
        }

        // Init cart for logged-in user
        CartManager.getInstance().init(this);

        // Bind views
        greetingText        = findViewById(R.id.greetingText);
        layoutHeaderAddress = findViewById(R.id.layoutHeaderAddress);
        tvAddressTitle      = findViewById(R.id.tvAddressTitle);
        userAddressText     = findViewById(R.id.userAddressText);

        gardeningCard   = findViewById(R.id.gardeningCard);
        cleaningCard    = findViewById(R.id.cleaningCard);
        pestControlCard = findViewById(R.id.pestControlCard);

        // Header: profile icon only
        headerProfileIcon = findViewById(R.id.headerProfileIcon);

        homeSearchEditText = findViewById(R.id.homeSearchEditText);
        homeSearchResults = findViewById(R.id.homeSearchResults);
        setupHomeSearch();

        // Bottom nav (3 tabs)
        navHome     = findViewById(R.id.navHome);
        navWishlist = findViewById(R.id.navWishlist);
        navOrders   = findViewById(R.id.navOrders);

        // Load user data
        loadUserData();

        // ── Service category clicks ──────────────────────────────────────────
        cleaningCard.setOnClickListener(v ->
                startActivity(new Intent(this, CleaningServicesListActivity.class)));

        gardeningCard.setOnClickListener(v ->
                startActivity(new Intent(this, GardeningCategoryActivity.class)));

        pestControlCard.setOnClickListener(v ->
                startActivity(new Intent(this, PestControlCategoryActivity.class)));

        // ── Functional spotlight carousel (9 featured cards) ─────────────────
        setupSpotlightCards();

        // Location launcher for immediate header update
        locationLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        String addr = result.getData().getStringExtra(SelectLocationActivity.EXTRA_PERMANENT_ADDRESS);
                        String house = result.getData().getStringExtra(SelectLocationActivity.EXTRA_HOUSE);
                        String street = result.getData().getStringExtra(SelectLocationActivity.EXTRA_STREET);
                        String city = result.getData().getStringExtra(SelectLocationActivity.EXTRA_CITY);
                        String state = result.getData().getStringExtra(SelectLocationActivity.EXTRA_STATE);
                        String pin = result.getData().getStringExtra(SelectLocationActivity.EXTRA_PIN);
                        Log.d(TAG, "HomeActivity received updated permanent address result: addr='" + addr + "', house='" + house + "', street='" + street + "', city='" + city + "'");
                        updateAddressViewsDirect(addr, house, street, city, state, pin);
                    }
                    loadUserData();
                }
        );

        // ── Header clicks ─────────────────────────────────────────────────────
        if (layoutHeaderAddress != null) {
            layoutHeaderAddress.setOnClickListener(v ->
                    locationLauncher.launch(new Intent(this, SelectLocationActivity.class)));
        }

        headerProfileIcon.setOnClickListener(v ->
                startActivity(new Intent(this, ProfileActivity.class)));

        // ── Bottom nav clicks ────────────────────────────────────────────────
        navHome.setOnClickListener(v -> {
            // Already on Services/home screen
        });

        navWishlist.setOnClickListener(v ->
                startActivity(new Intent(this, WishlistActivity.class)));

        navOrders.setOnClickListener(v ->
                startActivity(new Intent(this, MyOrdersActivity.class)));

        // ── View Cart Bar ────────────────────────────────────────────────────
        cartBar     = findViewById(R.id.cartBar);
        tvCartCount = findViewById(R.id.tvCartCount);
        if (cartBar != null) {
            cartBar.setOnClickListener(v ->
                    startActivity(new Intent(this, CartActivity.class)));
        }
        CartManager.getInstance().addListener(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadUserData();
        updateCartBar();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        CartManager.getInstance().removeListener(this);
    }

    @Override
    public void onCartChanged() {
        runOnUiThread(this::updateCartBar);
    }

    private void updateCartBar() {
        if (cartBar == null) return;
        int count = CartManager.getInstance().getTotalItems();
        if (count > 0) {
            cartBar.setVisibility(View.VISIBLE);
            if (tvCartCount != null) {
                tvCartCount.setText(count + (count == 1 ? " item" : " items"));
            }
        } else {
            cartBar.setVisibility(View.GONE);
        }
    }


    // ── Spotlight: combo offers ───────────────────────────────────────────────
    // One section, three combo cards wired to the combo detail screens.
    // Prices are the genuine starting totals of each combo (exact sums of
    // their catalogue components — see the combo activities).
    private void setupSpotlightCards() {
        LinearLayout container = findViewById(R.id.spotlightCardsContainer);
        if (container == null) return;

        Object[][] cards = {
            // badge, title, desc, price text, image, action
            {"Popular", "Sofa + Carpet Combo", "Sofa and carpet shampooing in one visit", "Starts at ₹750",
                R.drawable.spotlight_sofa_carpet,
                (Runnable) () -> startActivity(new Intent(this, ComboDetailActivity.class))},
            {"New", "Bathroom + Kitchen Combo", "Bathroom and kitchen deep-clean in one visit", "Starts at ₹950",
                R.drawable.spotlight_bathroom_kitchen,
                (Runnable) () -> startActivity(new Intent(this, BathroomKitchenComboActivity.class))},
            {"New", "Complete Home Care Combo", "Cleaning, gardening and pest care in one visit", "Starts at ₹2,250",
                R.drawable.spotlight_home_care,
                (Runnable) () -> startActivity(new Intent(this, CompleteHomeCareComboActivity.class))},
        };

        LayoutInflater inflater = LayoutInflater.from(this);
        for (Object[] c : cards) {
            String badge = (String) c[0];
            String name = (String) c[1];
            String desc = (String) c[2];
            String price = (String) c[3];
            int imageRes = (int) c[4];
            Runnable action = (Runnable) c[5];

            View card = inflater.inflate(R.layout.item_spotlight_card, container, false);
            ((TextView) card.findViewById(R.id.spotlightBadge)).setText(badge);
            ((TextView) card.findViewById(R.id.spotlightName)).setText(name);
            ((TextView) card.findViewById(R.id.spotlightDesc)).setText(desc);
            ((TextView) card.findViewById(R.id.spotlightPrice)).setText(price);
            ((TextView) card.findViewById(R.id.spotlightAction)).setText("Book now");
            ((ImageView) card.findViewById(R.id.spotlightImage)).setImageResource(imageRes);
            card.setOnClickListener(v -> action.run());
            container.addView(card);
        }
    }

    private void loadUserData() {
        String uid = mAuth.getCurrentUser().getUid();

        db.collection("users")
                .document(uid)
                .get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists()) {
                        String name = documentSnapshot.getString("name");
                        if (name != null && !name.trim().isEmpty()) {
                            String[] nameParts = name.split(" ");
                            greetingText.setText("Hello, " + nameParts[0] + "!");
                        } else {
                            greetingText.setText("Hello!");
                        }
                        updateAddressViews(documentSnapshot);
                    } else {
                        greetingText.setText("Hello!");
                        if (tvAddressTitle != null) tvAddressTitle.setText("Select Location");
                        if (userAddressText != null) userAddressText.setText("Tap to choose address");
                    }
                })
                .addOnFailureListener(e -> {
                    greetingText.setText("Hello!");
                    if (tvAddressTitle != null) tvAddressTitle.setText("Select Location");
                    if (userAddressText != null) userAddressText.setText("Unable to load address");
                });
    }

    private void updateAddressViews(DocumentSnapshot doc) {
        updateAddressViewsDirect(
                doc.getString("permanentAddress"),
                doc.getString("house"),
                doc.getString("street"),
                doc.getString("city"),
                doc.getString("state"),
                doc.getString("pin")
        );
    }

    private void updateAddressViewsDirect(String permanentAddress, String house, String street, String city, String state, String pin) {
        String title = "";
        String subtitle = "";

        if (street != null && !street.trim().isEmpty()) {
            title = street.trim();
        } else if (house != null && !house.trim().isEmpty()) {
            title = house.trim();
        }

        StringBuilder subSb = new StringBuilder();
        if (city != null && !city.trim().isEmpty()) subSb.append(city.trim());
        if (state != null && !state.trim().isEmpty()) {
            if (subSb.length() > 0) subSb.append(", ");
            subSb.append(state.trim());
        }
        if (pin != null && !pin.trim().isEmpty()) {
            if (subSb.length() > 0) subSb.append(" - ");
            subSb.append(pin.trim());
        }
        subtitle = subSb.toString();

        if (permanentAddress != null && !permanentAddress.trim().isEmpty()) {
            String pAddr = permanentAddress.trim();
            if (title.isEmpty()) {
                String[] parts = pAddr.split(",", 2);
                title = parts[0].trim();
                if (parts.length > 1) {
                    subtitle = parts[1].trim();
                } else {
                    subtitle = pAddr;
                }
            } else if (subtitle.isEmpty()) {
                subtitle = pAddr;
            }
        }

        if (title.isEmpty() && subtitle.isEmpty()) {
            title = "Select Location";
            subtitle = "Tap to choose address";
        } else if (title.isEmpty()) {
            title = subtitle;
        }

        if (tvAddressTitle != null) {
            tvAddressTitle.setText(title);
        }
        if (userAddressText != null) {
            userAddressText.setText(subtitle);
        }
    }

    private void setupHomeSearch() {
        if (homeSearchEditText == null || homeSearchResults == null) {
            return;
        }

        homeSearchEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                showSearchSuggestions(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) { }
        });

        homeSearchEditText.setOnEditorActionListener((v, actionId, event) -> {
            boolean searchAction = actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN);
            if (searchAction) {
                openBestSearchMatch(homeSearchEditText.getText().toString());
                return true;
            }
            return false;
        });
    }

    private List<HomeSearchItem> matchingServices(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase();
        List<HomeSearchItem> matches = new ArrayList<>();
        if (query.isEmpty()) {
            return matches;
        }
        for (HomeSearchItem item : catalogSearchItems()) {
            if (item.matches(query)) {
                matches.add(item);
            }
        }
        return matches;
    }

    private void showSearchSuggestions(String rawQuery) {
        List<HomeSearchItem> matches = matchingServices(rawQuery);
        homeSearchResults.removeAllViews();
        if (TextUtils.isEmpty(rawQuery == null ? "" : rawQuery.trim())) {
            homeSearchResults.setVisibility(View.GONE);
            return;
        }

        homeSearchResults.setVisibility(View.VISIBLE);
        if (matches.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No matching services");
            empty.setTextColor(0xFF756C91);
            empty.setTextSize(14);
            empty.setPadding(dp(16), dp(12), dp(16), dp(12));
            homeSearchResults.addView(empty);
            return;
        }

        for (HomeSearchItem item : matches) {
            TextView row = new TextView(this);
            row.setText(item.label);
            row.setTextColor(0xFF29213F);
            row.setTextSize(15);
            row.setPadding(dp(16), dp(12), dp(16), dp(12));
            row.setBackgroundResource(android.R.drawable.list_selector_background);
            row.setOnClickListener(v -> openSearchItem(item));
            homeSearchResults.addView(row);
        }
    }

    private void openBestSearchMatch(String rawQuery) {
        List<HomeSearchItem> matches = matchingServices(rawQuery);
        if (matches.isEmpty()) {
            Toast.makeText(this, "No matching services", Toast.LENGTH_SHORT).show();
            return;
        }
        openSearchItem(matches.get(0));
    }

    private void openSearchItem(HomeSearchItem item) {
        hideKeyboard();
        if (homeSearchEditText != null) {
            homeSearchEditText.setText("");
        }
        if (homeSearchResults != null) {
            homeSearchResults.setVisibility(View.GONE);
        }
        startActivity(item.intent(this));
    }

    private void hideKeyboard() {
        View current = getCurrentFocus();
        if (current == null) {
            return;
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(current.getWindowToken(), 0);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private List<HomeSearchItem> catalogSearchItems() {
        List<HomeSearchItem> items = new ArrayList<>();
        items.add(new HomeSearchItem("Cleaning", "cleaning,deep,home clean",
                CleaningServicesListActivity.class, null, 0));
        items.add(new HomeSearchItem("Bathroom Cleaning", "bathroom,bath,kitchen,deep cleaning",
                BathroomCleaningDetailActivity.class, null, 0));
        items.add(new HomeSearchItem("Dining Table Cleaning", "dining,table,chairs",
                DiningTableDetailActivity.class, null, 0));
        items.add(new HomeSearchItem("Sofa Cleaning", "sofa,upholstery",
                SofaCleaningDetailActivity.class, null, 0));
        items.add(new HomeSearchItem("Carpet Cleaning", "carpet,rug",
                CarpetCleaningDetailActivity.class, null, 0));
        items.add(new HomeSearchItem("Gardening", "garden,gardening,plants,green",
                GardeningCategoryActivity.class, null, 0));
        items.add(new HomeSearchItem("Plant Care", "plant care,plants",
                GardeningDetailActivity.class, GardeningDetailActivity.EXTRA_SERVICE_TYPE,
                GardeningDetailActivity.TYPE_PLANT_CARE));
        items.add(new HomeSearchItem("Pruning & Trimming", "pruning,trimming,hedge",
                GardeningDetailActivity.class, GardeningDetailActivity.EXTRA_SERVICE_TYPE,
                GardeningDetailActivity.TYPE_PRUNING_TRIMMING));
        items.add(new HomeSearchItem("Garden Designing", "garden design,landscap",
                GardeningDetailActivity.class, GardeningDetailActivity.EXTRA_SERVICE_TYPE,
                GardeningDetailActivity.TYPE_GARDEN_DESIGNING));
        items.add(new HomeSearchItem("Pest Control", "pest,insect,bug",
                PestControlCategoryActivity.class, null, 0));
        items.add(new HomeSearchItem("Cockroach and Ant Treatment", "cockroach,ant",
                PestControlDetailActivity.class, PestControlDetailActivity.EXTRA_SERVICE_TYPE,
                PestControlDetailActivity.TYPE_COCKROACH_ANT));
        items.add(new HomeSearchItem("Termite Treatment", "termite",
                PestControlDetailActivity.class, PestControlDetailActivity.EXTRA_SERVICE_TYPE,
                PestControlDetailActivity.TYPE_TERMITE));
        items.add(new HomeSearchItem("Mosquito Treatment", "mosquito",
                PestControlDetailActivity.class, PestControlDetailActivity.EXTRA_SERVICE_TYPE,
                PestControlDetailActivity.TYPE_MOSQUITO));
        items.add(new HomeSearchItem("Rodent Treatment", "rodent,rat,mouse",
                PestControlDetailActivity.class, PestControlDetailActivity.EXTRA_SERVICE_TYPE,
                PestControlDetailActivity.TYPE_RODENT));
        return items;
    }

    private static final class HomeSearchItem {
        final String label;
        final String keywords;
        final Class<?> destination;
        final String extraKey;
        final int extraValue;

        HomeSearchItem(String label, String keywords, Class<?> destination, String extraKey, int extraValue) {
            this.label = label;
            this.keywords = keywords;
            this.destination = destination;
            this.extraKey = extraKey;
            this.extraValue = extraValue;
        }

        boolean matches(String query) {
            if (label.toLowerCase().contains(query)) {
                return true;
            }
            String[] parts = keywords.split(",");
            for (String part : parts) {
                if (part.trim().contains(query) || query.contains(part.trim())) {
                    return true;
                }
            }
            return false;
        }

        Intent intent(Context context) {
            Intent intent = new Intent(context, destination);
            if (extraKey != null) {
                intent.putExtra(extraKey, extraValue);
            }
            return intent;
        }
    }

    private void goToLogin() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}