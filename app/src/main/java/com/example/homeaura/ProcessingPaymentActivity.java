package com.example.homeaura;

import android.animation.ValueAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ProcessingPaymentActivity — Shows 10-second animated circular progress,
 * then switches to "Payment Successful" state with green tick.
 * On success: persists order with appointment date and time slot to Firestore and clears cart.
 */
public class ProcessingPaymentActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_processing_payment);

        final int sentServiceSubtotal = getIntent().getIntExtra("serviceSubtotal", -1);
        final int sentPlatformFee = getIntent().getIntExtra("platformFee", -1);
        final String paymentMode = getIntent().getStringExtra("paymentMode");
        final String serviceDate = getIntent().getStringExtra("serviceDate");
        final String serviceTimeSlot = getIntent().getStringExtra("serviceTimeSlot");
        final long serviceDateMillis = getIntent().getLongExtra("serviceDateMillis", System.currentTimeMillis());

        LinearLayout layoutProcessing = findViewById(R.id.layoutProcessing);
        LinearLayout layoutSuccess    = findViewById(R.id.layoutSuccess);
        ProgressBar  circularProgress = findViewById(R.id.circularProgress);
        TextView     tvSuccessAmount  = findViewById(R.id.tvSuccessAmount);
        Button       btnGoHome        = findViewById(R.id.btnGoHome);

        // Animate circular progress from 0 → 100 over 10 seconds
        ValueAnimator animator = ValueAnimator.ofInt(0, 100);
        animator.setDuration(10_000);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(animation -> {
            int val = (int) animation.getAnimatedValue();
            circularProgress.setProgress(val);
        });
        animator.start();

        // After 10 seconds — show success
        new Handler().postDelayed(() -> {
            // Snapshot cart items and clear cart
            List<CartManager.CartItem> itemsToOrder = new ArrayList<>(CartManager.getInstance().getItems());
            CartManager.getInstance().clear();

            // Recompute the bill from the snapshot itself so the displayed, charged and
            // saved amounts can never disagree, even if the cart changed mid-processing.
            int snapshotSubtotal = 0;
            int snapshotItemCount = 0;
            for (CartManager.CartItem it : itemsToOrder) {
                snapshotSubtotal += it.lineTotal();
                snapshotItemCount += it.quantity;
            }
            int snapshotFee = CartManager.PLATFORM_FEE_PER_ITEM * snapshotItemCount;
            int serviceSubtotal = sentServiceSubtotal >= 0 ? sentServiceSubtotal : snapshotSubtotal;
            int platformFee = sentPlatformFee >= 0 ? sentPlatformFee : snapshotFee;
            int finalPayable = snapshotSubtotal + snapshotFee;

            layoutProcessing.setVisibility(View.GONE);
            layoutSuccess.setVisibility(View.VISIBLE);
            tvSuccessAmount.setText("Payment of ₹" + finalPayable + " was successful.");

            // Save order to Firestore with scheduled appointment details
            saveOrderToFirestore(itemsToOrder, finalPayable, serviceSubtotal, platformFee, paymentMode, serviceDate, serviceTimeSlot, serviceDateMillis);
        }, 10_000);

        btnGoHome.setOnClickListener(v -> {
            Intent intent = new Intent(this, HomeActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
    }

    private void saveOrderToFirestore(List<CartManager.CartItem> items, int totalAmount, int serviceSubtotal, int platformFee, String paymentMode, String serviceDate, String serviceTimeSlot, long serviceDateMillis) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null || items == null || items.isEmpty()) return;
        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();

        FirebaseFirestore db = FirebaseFirestore.getInstance();

        db.collection("users").document(uid).get().addOnSuccessListener(userDoc -> {
            String userName = userDoc != null ? userDoc.getString("name") : "User";
            String userEmail = userDoc != null ? userDoc.getString("email") : "";
            String userPhone = userDoc != null ? userDoc.getString("phone") : "";
            String userAddress = userDoc != null ? userDoc.getString("permanentAddress") : "";
            if (userAddress == null || userAddress.isEmpty()) {
                if (userDoc != null) {
                    String h = userDoc.getString("house");
                    String s = userDoc.getString("street");
                    String c = userDoc.getString("city");
                    String st = userDoc.getString("state");
                    String p = userDoc.getString("pin");
                    userAddress = (h != null ? h + ", " : "") +
                            (s != null ? s + ", " : "") +
                            (c != null ? c + ", " : "") +
                            (st != null ? st + " - " : "") +
                            (p != null ? p : "");
                }
            }

            long now = System.currentTimeMillis();

            for (CartManager.CartItem item : items) {
                String orderId = db.collection("orders").document().getId();

                Map<String, Object> order = new HashMap<>();
                order.put("orderId", orderId);
                order.put("userId", uid);
                order.put("userName", userName != null ? userName : "User");
                order.put("userEmail", userEmail != null ? userEmail : "");
                order.put("userPhone", userPhone != null ? userPhone : "");
                order.put("userAddress", userAddress != null ? userAddress.trim() : "Address not provided");

                order.put("serviceName", item.serviceName);
                order.put("specifications", item.optionLabel != null ? item.optionLabel : "");
                order.put("optionLabel", item.optionLabel != null ? item.optionLabel : "");
                order.put("quantity", item.quantity);
                order.put("pricePerUnit", item.pricePerUnit);
                order.put("price", item.pricePerUnit);
                order.put("lineTotal", item.lineTotal());

                // Platform fee allocation: each order document is one cart line, so it is
                // charged exactly ₹25 × its own quantity — never the whole cart's fee.
                int itemPlatformFee = CartManager.PLATFORM_FEE_PER_ITEM * item.quantity;
                order.put("platformFee", itemPlatformFee);
                order.put("serviceSubtotal", item.lineTotal());
                order.put("totalAmount", item.lineTotal() + itemPlatformFee);
                order.put("totalOrderAmount", totalAmount);
                order.put("paymentMode", paymentMode != null ? paymentMode : "Online");

                // Appointment scheduling fields
                order.put("serviceDate", serviceDate != null ? serviceDate : "");
                order.put("serviceTimeSlot", serviceTimeSlot != null ? serviceTimeSlot : "");
                order.put("serviceDateMillis", serviceDateMillis);

                order.put("orderTimestamp", FieldValue.serverTimestamp());
                order.put("bookedAt", FieldValue.serverTimestamp());
                order.put("orderTimeMillis", now);

                order.put("delivered", false);
                order.put("deliveryStatus", "SCHEDULED");
                order.put("status", "Scheduled");
                order.put("deliveredAt", null);
                order.put("deliveryConfirmedAtFormatted", "");

                order.put("rating", 0);
                order.put("feedback", "");
                order.put("ratedAt", null);

                // Write to top-level orders collection
                db.collection("orders").document(orderId).set(order);

                // Also write to user's orders collection for backward compatibility
                db.collection("orders").document(uid).collection("items").document(orderId).set(order);
            }
        });
    }
}
