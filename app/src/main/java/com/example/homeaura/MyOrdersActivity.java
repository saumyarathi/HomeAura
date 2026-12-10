package com.example.homeaura;

import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowInsetsController;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * MyOrdersActivity — Displays user bookings with:
 * - Scheduled appointment date and time slot
 * - Real-time booking and delivery status
 * - 5-star interactive rating and feedback submission for completed orders
 */
public class MyOrdersActivity extends AppCompatActivity {

    private LinearLayout ordersContainer;
    private TextView tvNoOrders;
    private FirebaseFirestore db;
    private FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_my_orders);
        getWindow().setStatusBarColor(Color.parseColor("#F4F0FB"));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsAppearance(
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
            }
        } else {
            View decor = getWindow().getDecorView();
            decor.setSystemUiVisibility(decor.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        ordersContainer = findViewById(R.id.ordersContainer);
        tvNoOrders = findViewById(R.id.tvNoOrders);

        loadOrders();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadOrders();
    }

    private void loadOrders() {
        if (mAuth.getCurrentUser() == null) {
            finish();
            return;
        }
        String uid = mAuth.getCurrentUser().getUid();

        // Query top-level orders collection
        db.collection("orders")
                .whereEqualTo("userId", uid)
                .get()
                .addOnSuccessListener(snapshots -> {
                    if (!snapshots.isEmpty()) {
                        ordersContainer.removeAllViews();
                        tvNoOrders.setVisibility(View.GONE);

                        // Sort newest first by orderTimeMillis
                        List<DocumentSnapshot> docs = new ArrayList<>(snapshots.getDocuments());
                        docs.sort((a, b) -> {
                            long t1 = a.contains("orderTimeMillis") && a.getLong("orderTimeMillis") != null ? a.getLong("orderTimeMillis") : 0L;
                            long t2 = b.contains("orderTimeMillis") && b.getLong("orderTimeMillis") != null ? b.getLong("orderTimeMillis") : 0L;
                            return Long.compare(t2, t1);
                        });

                        for (DocumentSnapshot doc : docs) {
                            addOrderCard(doc);
                        }
                    } else {
                        // Fallback: check legacy path orders/{uid}/items
                        loadLegacyOrders(uid);
                    }
                })
                .addOnFailureListener(e -> loadLegacyOrders(uid));
    }

    private void loadLegacyOrders(String uid) {
        db.collection("orders")
                .document(uid)
                .collection("items")
                .get()
                .addOnSuccessListener(snapshots -> {
                    ordersContainer.removeAllViews();
                    if (snapshots.isEmpty()) {
                        tvNoOrders.setVisibility(View.VISIBLE);
                        return;
                    }
                    tvNoOrders.setVisibility(View.GONE);
                    for (DocumentSnapshot doc : snapshots) {
                        addOrderCard(doc);
                    }
                })
                .addOnFailureListener(e -> {
                    tvNoOrders.setVisibility(View.VISIBLE);
                    Toast.makeText(this, "Failed to load orders", Toast.LENGTH_SHORT).show();
                });
    }

    private void addOrderCard(DocumentSnapshot doc) {
        final String orderId = doc.getId();
        final String uid = doc.getString("userId") != null ? doc.getString("userId") : (mAuth.getCurrentUser() != null ? mAuth.getCurrentUser().getUid() : "");

        final String serviceName = doc.getString("serviceName") != null ? doc.getString("serviceName") : "Service";
        final String specifications = doc.getString("specifications") != null ? doc.getString("specifications") : (doc.getString("optionLabel") != null ? doc.getString("optionLabel") : "Standard");
        final long qty = doc.getLong("quantity") != null ? doc.getLong("quantity") : 1L;
        final long price = doc.getLong("price") != null ? doc.getLong("price") : (doc.getLong("pricePerUnit") != null ? doc.getLong("pricePerUnit") : 0L);
        final long totalAmount = doc.getLong("totalAmount") != null ? doc.getLong("totalAmount") : (doc.getLong("lineTotal") != null ? doc.getLong("lineTotal") : price * qty);
        // Platform fee is stored only on orders placed after the feature shipped;
        // historical orders fall back to their stored total with no fee shown.
        final long platformFee = doc.getLong("platformFee") != null ? doc.getLong("platformFee") : 0L;
        final long serviceSubtotal = doc.getLong("serviceSubtotal") != null ? doc.getLong("serviceSubtotal")
                : (doc.getLong("lineTotal") != null ? doc.getLong("lineTotal") : price * qty);
        final String payMode = doc.getString("paymentMode") != null ? doc.getString("paymentMode") : "Online";

        // Scheduled appointment details (with fallback for legacy orders)
        final String serviceDate = doc.getString("serviceDate");
        final String serviceTimeSlot = doc.getString("serviceTimeSlot");

        // Timestamps
        long orderTimeMillis = 0L;
        if (doc.contains("orderTimeMillis") && doc.getLong("orderTimeMillis") != null) {
            orderTimeMillis = doc.getLong("orderTimeMillis");
        } else if (doc.getTimestamp("orderTimestamp") != null) {
            orderTimeMillis = doc.getTimestamp("orderTimestamp").toDate().getTime();
        } else if (doc.getTimestamp("bookedAt") != null) {
            orderTimeMillis = doc.getTimestamp("bookedAt").toDate().getTime();
        } else {
            orderTimeMillis = System.currentTimeMillis();
        }

        final SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        final String orderDateFormatted = sdf.format(new Date(orderTimeMillis));

        final boolean delivered = Boolean.TRUE.equals(doc.getBoolean("delivered"));
        String deliveryStatus = doc.getString("deliveryStatus");
        if (TextUtils.isEmpty(deliveryStatus)) {
            deliveryStatus = doc.getString("status");
        }
        if (TextUtils.isEmpty(deliveryStatus)) {
            deliveryStatus = delivered ? "COMPLETED" : "SCHEDULED";
        }

        final boolean isCompleted = delivered ||
                "DELIVERED".equalsIgnoreCase(deliveryStatus) ||
                "COMPLETED".equalsIgnoreCase(deliveryStatus);

        final long rating = doc.getLong("rating") != null ? doc.getLong("rating") : 0L;
        final String feedback = doc.getString("feedback") != null ? doc.getString("feedback") : "";

        View card = LayoutInflater.from(this).inflate(R.layout.item_order, ordersContainer, false);

        TextView tvOrderService = card.findViewById(R.id.tvOrderService);
        TextView tvOrderOption = card.findViewById(R.id.tvOrderOption);
        TextView tvOrderPrice = card.findViewById(R.id.tvOrderPrice);
        TextView tvOrderFeeBreakdown = card.findViewById(R.id.tvOrderFeeBreakdown);
        TextView tvOrderQty = card.findViewById(R.id.tvOrderQty);
        TextView tvOrderPayMode = card.findViewById(R.id.tvOrderPayMode);
        TextView tvOrderDate = card.findViewById(R.id.tvOrderDate);
        TextView tvOrderAppointment = card.findViewById(R.id.tvOrderAppointment);

        TextView tvDeliveryStatus = card.findViewById(R.id.tvDeliveryStatus);
        TextView tvDeliveryDetail = card.findViewById(R.id.tvDeliveryDetail);

        View layoutRatingSection = card.findViewById(R.id.layoutRatingSection);

        tvOrderService.setText(serviceName);
        tvOrderOption.setText("Specifications: " + specifications);
        tvOrderQty.setText("Qty: " + qty);
        tvOrderPrice.setText("₹" + totalAmount);
        if (platformFee > 0) {
            tvOrderFeeBreakdown.setText("₹" + serviceSubtotal + " service + ₹" + platformFee + " platform fee");
            tvOrderFeeBreakdown.setVisibility(View.VISIBLE);
        } else {
            tvOrderFeeBreakdown.setVisibility(View.GONE);
        }
        tvOrderPayMode.setText("Paid via " + payMode);
        tvOrderDate.setText("Order Time: " + orderDateFormatted);

        // Display scheduled appointment or legacy fallback
        if (!TextUtils.isEmpty(serviceDate) && !TextUtils.isEmpty(serviceTimeSlot)) {
            tvOrderAppointment.setText("Scheduled: " + serviceDate + " | " + serviceTimeSlot);
        } else if (!TextUtils.isEmpty(serviceDate)) {
            tvOrderAppointment.setText("Scheduled: " + serviceDate);
        } else {
            tvOrderAppointment.setText("Scheduled: Standard Delivery (" + orderDateFormatted + ")");
        }

        if (isCompleted) {
            tvDeliveryStatus.setText("✓  Service Completed");
            tvDeliveryStatus.setTextColor(Color.parseColor("#2E7D32"));
            tvDeliveryDetail.setText("Service has been completed. Please share your rating and feedback below.");

            // Show Ratings & Feedback Section only when completed
            layoutRatingSection.setVisibility(View.VISIBLE);
            setupRatingSection(card, orderId, uid, (int) rating, feedback);
        } else {
            tvDeliveryStatus.setText("Appointment Scheduled");
            tvDeliveryStatus.setTextColor(Color.parseColor("#7057D9"));
            String slotText = (!TextUtils.isEmpty(serviceTimeSlot)) ? ("during " + serviceTimeSlot) : "as scheduled";
            String dateText = (!TextUtils.isEmpty(serviceDate)) ? serviceDate : "your requested date";
            tvDeliveryDetail.setText("Our professional will arrive on " + dateText + " " + slotText + ".");

            layoutRatingSection.setVisibility(View.GONE);
        }

        ordersContainer.addView(card);
    }

    private void setupRatingSection(View card, String orderId, String uid, int currentRating, String currentFeedback) {
        View layoutRatingForm = card.findViewById(R.id.layoutRatingForm);
        View layoutRatingSubmitted = card.findViewById(R.id.layoutRatingSubmitted);
        TextView tvSubmittedRating = card.findViewById(R.id.tvSubmittedRating);
        TextView tvSubmittedFeedback = card.findViewById(R.id.tvSubmittedFeedback);

        if (currentRating > 0) {
            // Already rated: display "You rated: ★★★★☆" and "Your feedback: [feedback]"
            layoutRatingForm.setVisibility(View.GONE);
            layoutRatingSubmitted.setVisibility(View.VISIBLE);

            StringBuilder starsSb = new StringBuilder();
            for (int i = 1; i <= 5; i++) {
                starsSb.append(i <= currentRating ? "★" : "☆");
            }
            tvSubmittedRating.setText("You rated: " + starsSb.toString());
            tvSubmittedFeedback.setText(TextUtils.isEmpty(currentFeedback) ? "No written feedback provided." : "Your feedback: " + currentFeedback);

        } else {
            // Not rated yet: show rating form
            layoutRatingForm.setVisibility(View.VISIBLE);
            layoutRatingSubmitted.setVisibility(View.GONE);

            final int[] selectedRating = {5}; // Default 5 stars
            TextView star1 = card.findViewById(R.id.star1);
            TextView star2 = card.findViewById(R.id.star2);
            TextView star3 = card.findViewById(R.id.star3);
            TextView star4 = card.findViewById(R.id.star4);
            TextView star5 = card.findViewById(R.id.star5);
            TextView[] stars = new TextView[]{star1, star2, star3, star4, star5};

            Runnable updateStarsUI = () -> {
                for (int i = 0; i < 5; i++) {
                    if (i < selectedRating[0]) {
                        stars[i].setText("★");
                        stars[i].setTextColor(Color.parseColor("#FFB300")); // Gold
                    } else {
                        stars[i].setText("☆");
                        stars[i].setTextColor(Color.parseColor("#BDBDBD")); // Grey
                    }
                }
            };
            updateStarsUI.run();

            for (int i = 0; i < 5; i++) {
                final int ratingVal = i + 1;
                stars[i].setOnClickListener(v -> {
                    selectedRating[0] = ratingVal;
                    updateStarsUI.run();
                });
            }

            EditText etFeedback = card.findViewById(R.id.etFeedback);
            Button btnSubmitRating = card.findViewById(R.id.btnSubmitRating);

            btnSubmitRating.setOnClickListener(v -> {
                String feedbackText = etFeedback.getText().toString().trim();

                btnSubmitRating.setEnabled(false);
                btnSubmitRating.setText("Submitting...");

                Map<String, Object> ratingUpdates = new HashMap<>();
                ratingUpdates.put("rating", selectedRating[0]);
                ratingUpdates.put("feedback", feedbackText);
                ratingUpdates.put("ratedAt", FieldValue.serverTimestamp());

                db.collection("orders").document(orderId).set(ratingUpdates, SetOptions.merge())
                        .addOnSuccessListener(aVoid -> {
                            db.collection("orders").document(uid).collection("items").document(orderId)
                                    .set(ratingUpdates, SetOptions.merge());

                            Toast.makeText(this, "Thank you for your feedback!", Toast.LENGTH_SHORT).show();

                            // Replace rating form with submitted state
                            layoutRatingForm.setVisibility(View.GONE);
                            layoutRatingSubmitted.setVisibility(View.VISIBLE);

                            StringBuilder starsSb = new StringBuilder();
                            for (int s = 1; s <= 5; s++) {
                                starsSb.append(s <= selectedRating[0] ? "★" : "☆");
                            }
                            tvSubmittedRating.setText("You rated: " + starsSb.toString());
                            tvSubmittedFeedback.setText(TextUtils.isEmpty(feedbackText) ? "No written feedback provided." : "Your feedback: " + feedbackText);
                        })
                        .addOnFailureListener(e -> {
                            btnSubmitRating.setEnabled(true);
                            btnSubmitRating.setText("Submit Feedback");
                            Toast.makeText(this, "Failed to submit rating: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        });
            });
        }
    }
}
