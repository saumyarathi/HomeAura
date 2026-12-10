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
 * ComboDetailActivity — Genuine combo offer: Sofa Cleaning + Carpet Cleaning
 * in one visit. Every combo option shows both component services with their
 * exact catalog prices; the combo total is precisely their sum (no invented
 * discount). Adds one cart line per combo option through the shared
 * CartManager, so the standard cart, scheduling, payment and order flows
 * apply unchanged.
 */
public class ComboDetailActivity extends AppCompatActivity
        implements CartManager.CartChangeListener {

    private static final String COMBO_NAME = "Sofa + Carpet Combo";

    private static class ComboOption {
        final String title;
        final String sofaLine;   // e.g. "Sofa Cleaning — 2-Seater — ₹500"
        final String carpetLine; // e.g. "Carpet Cleaning — Small (4×6 ft) — ₹250"
        final int totalPrice;

        ComboOption(String title, String sofaLine, String carpetLine, int totalPrice) {
            this.title = title;
            this.sofaLine = sofaLine;
            this.carpetLine = carpetLine;
            this.totalPrice = totalPrice;
        }
    }

    // Prices are the exact catalog prices from SofaCleaningDetailActivity
    // (500/699/899) and CarpetCleaningDetailActivity (250/399/549).
    private final ComboOption[] options = {
            new ComboOption("2-Seater Sofa + Small Carpet (4×6 ft)",
                    "Sofa Cleaning — 2-Seater — ₹500",
                    "Carpet Cleaning — Small (4×6 ft) — ₹250", 750),
            new ComboOption("3-Seater Sofa + Medium Carpet (6×9 ft)",
                    "Sofa Cleaning — 3-Seater — ₹699",
                    "Carpet Cleaning — Medium (6×9 ft) — ₹399", 1098),
            new ComboOption("L-Shape Sofa + Large Carpet (9×12 ft)",
                    "Sofa Cleaning — L-Shape — ₹899",
                    "Carpet Cleaning — Large (9×12 ft) — ₹549", 1448),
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

        ((ImageView) findViewById(R.id.ivComboHero)).setImageResource(R.drawable.spotlight_sofa_carpet);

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
        super.onDestroy();
        CartManager.getInstance().removeListener(this);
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
            for (String line : new String[]{option.sofaLine, option.carpetLine}) {
                TextView tv = new TextView(this);
                tv.setText("• " + line);
                tv.setTextColor(Color.parseColor("#42395C"));
                tv.setTextSize(12);
                includes.addView(tv);
            }

            Button btnAdd = card.findViewById(R.id.btnAddToCart);
            boolean inCart = CartManager.getInstance().isInCart(COMBO_NAME, option.title);
            applyAddState(btnAdd, inCart);
            btnAdd.setOnClickListener(v ->
                    CartManager.getInstance().addOrIncrement(COMBO_NAME, option.title, option.totalPrice));

            // Wishlist toggle (same model and docId convention as service screens)
            View btnWishlist = card.findViewById(R.id.btnWishlistCombo);
            ImageView ivHeart = card.findViewById(R.id.ivWishlistHeartCombo);
            TextView tvWishLabel = card.findViewById(R.id.tvWishlistComboLabel);
            final String wishDocId = ComboWishlistHelper.docId(COMBO_NAME, option.title);
            final boolean saved = wishlistedDocIds.contains(wishDocId);
            ComboWishlistHelper.applyUiState(ivHeart, tvWishLabel, saved);
            btnWishlist.setOnClickListener(v ->
                    ComboWishlistHelper.toggle(this, COMBO_NAME, option.title,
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
