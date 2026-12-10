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

import androidx.appcompat.app.AppCompatActivity;

/**
 * CompleteHomeCareComboActivity — Genuine combo offer bundling one cleaning,
 * one gardening and one pest-control service from the real catalogue.
 * Every package shows all three components with their exact catalogue
 * prices; the combo total is precisely their sum (no invented discount).
 * Adds one cart line per package through the shared CartManager, so the
 * standard cart, scheduling, payment and order flows apply unchanged.
 */
public class CompleteHomeCareComboActivity extends AppCompatActivity
        implements CartManager.CartChangeListener {

    private static final String COMBO_NAME = "Complete Home Care Combo";

    private static class ComboOption {
        final String title;
        final String cartLabel; // stored as the cart/order option label
        final String[] componentLines;
        final int totalPrice;

        ComboOption(String title, String cartLabel, String[] componentLines, int totalPrice) {
            this.title = title;
            this.cartLabel = cartLabel;
            this.componentLines = componentLines;
            this.totalPrice = totalPrice;
        }
    }

    // Components use exact catalogue prices: Intense Bathroom Cleaning
    // (550/950/1350), Plant Care Small 700, Pruning & Trimming Medium 1400,
    // Garden Designing Large 7000, Cockroach and Ant 1/2 BHK 1000/1200,
    // Termite 1 BHK 3000.
    private final ComboOption[] options = {
            new ComboOption("Essential Home Care",
                    "Essential — Bathroom ₹550 + Plant Care ₹700 + Cockroach & Ant ₹1,000",
                    new String[]{
                            "Intense Bathroom Cleaning — 1 Bathroom — ₹550",
                            "Plant Care — Small (up to 200 sq. ft.) — ₹700",
                            "Cockroach and Ant Treatment — 1 BHK — ₹1,000"}, 2250),
            new ComboOption("Plus Home Care",
                    "Plus — Bathroom ₹950 + Pruning & Trimming ₹1,400 + Cockroach & Ant ₹1,200",
                    new String[]{
                            "Intense Bathroom Cleaning — 2 Bathrooms — ₹950",
                            "Pruning & Trimming — Medium (200–500 sq. ft.) — ₹1,400",
                            "Cockroach and Ant Treatment — 2 BHK — ₹1,200"}, 3550),
            new ComboOption("Premium Home Care",
                    "Premium — Bathroom ₹1,350 + Garden Designing ₹7,000 + Termite ₹3,000",
                    new String[]{
                            "Intense Bathroom Cleaning — 3 Bathrooms — ₹1,350",
                            "Garden Designing — Large (1,000+ sq. ft.) — ₹7,000",
                            "Termite Treatment — 1 BHK — ₹3,000"}, 11350),
    };

    private LinearLayout comboOptionsContainer;
    private View cartBar;
    private TextView tvCartCount;
    private TextView tvCartTotal;
    private final java.util.Set<String> wishlistedDocIds = new java.util.HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CartManager.getInstance().init(this);
        setContentView(R.layout.activity_combo_detail);

        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        ((ImageView) findViewById(R.id.ivComboHero)).setImageResource(R.drawable.spotlight_home_care);
        ((TextView) findViewById(R.id.tvComboName)).setText(COMBO_NAME);
        ((TextView) findViewById(R.id.tvComboDesc)).setText(
                "Cleaning, gardening and pest control planned together in a single visit. Each bundle "
                        + "combines three real catalogue services — you pay exactly the sum of the "
                        + "components, no invented discounts.");
        ((TextView) findViewById(R.id.tvComboIncluded)).setText(
                "• One professional cleaning service (Intense Bathroom Cleaning)\n"
                        + "• One gardening service (Plant Care / Pruning & Trimming / Garden Designing)\n"
                        + "• One pest-control treatment (Cockroach & Ant / Termite)\n"
                        + "• Component prices shown per bundle — the total is their exact sum");

        comboOptionsContainer = findViewById(R.id.comboOptionsContainer);

        cartBar = findViewById(R.id.cartBar);
        tvCartCount = findViewById(R.id.tvCartCount);
        tvCartTotal = findViewById(R.id.tvCartTotal);
        if (cartBar != null) {
            cartBar.setOnClickListener(v -> startActivity(new Intent(this, CartActivity.class)));
        }

        CartManager.getInstance().addListener(this);
        renderOptions();
        updateCartBar();
        loadWishlistState();
    }

    private void loadWishlistState() {
        ComboWishlistHelper.load(ids -> runOnUiThread(() -> {
            wishlistedDocIds.clear();
            wishlistedDocIds.addAll(ids);
            renderOptions();
        }));
    }

    @Override
    protected void onResume() {
        super.onResume();
        CartManager.getInstance().loadCartFromStorage();
        renderOptions();
        updateCartBar();
        loadWishlistState();
    }

    @Override
    protected void onDestroy() {
        CartManager.getInstance().removeListener(this);
        super.onDestroy();
    }

    @Override
    public void onCartChanged() {
        runOnUiThread(() -> {
            renderOptions();
            updateCartBar();
        });
    }

    private void renderOptions() {
        if (comboOptionsContainer == null) return;
        comboOptionsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        for (final ComboOption option : options) {
            View card = inflater.inflate(R.layout.item_combo_option, comboOptionsContainer, false);

            ((TextView) card.findViewById(R.id.tvComboOptionTitle)).setText(option.title);
            ((TextView) card.findViewById(R.id.tvComboOptionTotal)).setText("₹" + option.totalPrice);

            LinearLayout includes = card.findViewById(R.id.comboIncludesContainer);
            for (String line : option.componentLines) {
                TextView tv = new TextView(this);
                tv.setText("• " + line);
                tv.setTextColor(Color.parseColor("#42395C"));
                tv.setTextSize(12);
                includes.addView(tv);
            }

            Button btnAdd = card.findViewById(R.id.btnAddToCart);
            boolean inCart = CartManager.getInstance().isInCart(COMBO_NAME, option.cartLabel);
            applyAddState(btnAdd, inCart);
            btnAdd.setOnClickListener(v ->
                    CartManager.getInstance().addOrIncrement(COMBO_NAME, option.cartLabel, option.totalPrice));

            // Wishlist toggle (same model and docId convention as service screens)
            View btnWishlist = card.findViewById(R.id.btnWishlistCombo);
            ImageView ivHeart = card.findViewById(R.id.ivWishlistHeartCombo);
            TextView tvWishLabel = card.findViewById(R.id.tvWishlistComboLabel);
            final String wishDocId = ComboWishlistHelper.docId(COMBO_NAME, option.cartLabel);
            final boolean saved = wishlistedDocIds.contains(wishDocId);
            ComboWishlistHelper.applyUiState(ivHeart, tvWishLabel, saved);
            btnWishlist.setOnClickListener(v ->
                    ComboWishlistHelper.toggle(this, COMBO_NAME, option.cartLabel,
                            "₹" + option.totalPrice, wishlistedDocIds.contains(wishDocId),
                            wishlistedDocIds, ivHeart, tvWishLabel));

            comboOptionsContainer.addView(card);
        }
    }

    private void applyAddState(Button btn, boolean added) {
        btn.setText(added ? "✓ Added" : "+ Add");
        btn.setEnabled(!added);
    }

    private void updateCartBar() {
        if (cartBar == null) return;
        int total = CartManager.getInstance().getTotalItems();
        int price = CartManager.getInstance().getTotalPrice();
        if (total > 0) {
            cartBar.setVisibility(View.VISIBLE);
            if (tvCartCount != null) {
                tvCartCount.setText(total + (total == 1 ? " item added to cart" : " items added to cart"));
            }
            if (tvCartTotal != null) {
                tvCartTotal.setVisibility(View.VISIBLE);
                tvCartTotal.setText("₹" + price);
            }
        } else {
            cartBar.setVisibility(View.GONE);
        }
    }
}
