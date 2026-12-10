package com.example.homeaura;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * PestControlCategoryActivity — Displays 4 pest control services:
 * 1. Cockroach and Ant Treatment (Starts at ₹1,000)
 * 2. Termite Treatment (Starts at ₹3,000)
 * 3. Mosquito Treatment (Starts at ₹1,400)
 * 4. Rodent Treatment (Starts at ₹700)
 *
 * Each card has a View Details button leading to PestControlDetailActivity.
 * Also includes persistent Blinkit-style View Cart bar.
 */
public class PestControlCategoryActivity extends AppCompatActivity
        implements CartManager.CartChangeListener {

    private View cartBar;
    private TextView tvCartCount;
    private TextView tvCartTotal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CartManager.getInstance().init(this);
        setContentView(R.layout.activity_pest_control_category);

        ImageView btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        // All cards — original and admin-created services — are rendered from
        // the canonical Firestore catalogue in onResume() via
        // DynamicServiceCards, so there is no hardcoded card wiring here.

        // View Cart Bar
        cartBar = findViewById(R.id.cartBar);
        tvCartCount = findViewById(R.id.tvCartCount);
        tvCartTotal = findViewById(R.id.tvCartTotal);

        if (cartBar != null) {
            cartBar.setOnClickListener(v ->
                    startActivity(new Intent(this, CartActivity.class)));
        }

        CartManager.getInstance().addListener(this);
        updateCartBar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        CartManager.getInstance().loadCartFromStorage();
        updateCartBar();
        DynamicServiceCards.loadInto(this,
                findViewById(R.id.dynamicServicesContainer),
                DynamicService.CATEGORY_PEST_CONTROL);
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
        int total = CartManager.getInstance().getTotalItems();
        int price = CartManager.getInstance().getTotalPrice();
        if (total > 0) {
            cartBar.setVisibility(View.VISIBLE);
            if (tvCartCount != null) {
                tvCartCount.setText(total + (total == 1 ? " service" : " services"));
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
