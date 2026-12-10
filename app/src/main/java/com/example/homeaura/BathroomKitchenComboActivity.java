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
 * BathroomKitchenComboActivity — Genuine combo offer: Intense Bathroom
 * Cleaning + Kitchen Cleaning in one visit. Bathroom prices are the exact
 * catalogue prices (550/950/1350 for 1/2/3 Bathrooms). HomeAura has no
 * standalone Kitchen Cleaning service, so the kitchen component uses the
 * prices proposed with this combo (400/550/700). Every package shows both
 * components with their individual prices; the combo total is precisely
 * their sum (no invented discount). Adds one cart line per package through
 * the shared CartManager, so the standard cart, scheduling, payment and
 * order flows apply unchanged.
 */
public class BathroomKitchenComboActivity extends AppCompatActivity
        implements CartManager.CartChangeListener {

    private static final String COMBO_NAME = "Bathroom + Kitchen Combo";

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

    private final ComboOption[] options = {
            new ComboOption("Small: 1 Bathroom + Small Kitchen",
                    "Small — Bathroom Cleaning ₹550 + Kitchen Cleaning ₹400",
                    new String[]{
                            "Intense Bathroom Cleaning — 1 Bathroom — ₹550",
                            "Kitchen Cleaning — Small — ₹400"}, 950),
            new ComboOption("Standard: 2 Bathrooms + Standard Kitchen",
                    "Standard — Bathroom Cleaning ₹950 + Kitchen Cleaning ₹550",
                    new String[]{
                            "Intense Bathroom Cleaning — 2 Bathrooms — ₹950",
                            "Kitchen Cleaning — Standard — ₹550"}, 1500),
            new ComboOption("Large: 3 Bathrooms + Large Kitchen",
                    "Large — Bathroom Cleaning ₹1,350 + Kitchen Cleaning ₹700",
                    new String[]{
                            "Intense Bathroom Cleaning — 3 Bathrooms — ₹1,350",
                            "Kitchen Cleaning — Large — ₹700"}, 2050),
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

        ((ImageView) findViewById(R.id.ivComboHero)).setImageResource(R.drawable.spotlight_bathroom_kitchen);
        ((TextView) findViewById(R.id.tvComboName)).setText(COMBO_NAME);
        ((TextView) findViewById(R.id.tvComboDesc)).setText(
                "Your bathroom and kitchen deep-cleaned together in one scheduled visit. Each package "
                        + "pairs our Intense Bathroom Cleaning with a full kitchen clean — you pay exactly "
                        + "the sum of the two services, no hidden charges.");
        ((TextView) findViewById(R.id.tvComboIncluded)).setText(
                "• Bathroom cleaning: fixtures, tiles, floor and sanitisation\n"
                        + "• Kitchen cleaning: counters, sink, stove and cabinet exteriors\n"
                        + "• Per-service pricing shown in each package above — the combo total is their exact sum");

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
