package com.example.homeaura;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * AdminBookingDetailsActivity — Comprehensive booking details screen for administrators.
 * Displays order ID, booking status, customer information, service specifications,
 * quantity, item price, total amount, payment mode, order timestamp, scheduled appointment date
 * & time slot, delivery confirmation timestamp, and customer ratings/feedback.
 */
public class AdminBookingDetailsActivity extends AppCompatActivity {

    public static final String EXTRA_ORDER_ID = "extra_order_id";

    private TextView btnBack;
    private TextView tvDetailBookingStatusBadge;
    private TextView tvDetailOrderId;
    private Button btnMarkCompleted;

    private TextView tvDetailCustomerName;
    private TextView tvDetailCustomerPhone;
    private Button btnCallCustomer;
    private TextView tvDetailCustomerEmail;
    private TextView tvDetailDeliveryAddress;

    private TextView tvDetailServiceName;
    private TextView tvDetailSpecifications;
    private TextView tvDetailQuantity;
    private TextView tvDetailItemPrice;
    private TextView tvDetailTotalAmount;
    private TextView tvDetailPlatformFee;

    private TextView tvDetailPaymentMode;
    private TextView tvDetailPaymentStatus;

    private TextView tvDetailOrderDate;
    private TextView tvDetailScheduledDate;
    private TextView tvDetailTimeSlot;
    private TextView tvDetailDeliveredAt;

    private TextView tvDetailRating;
    private TextView tvDetailFeedback;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private String orderId = "";
    private String customerUid = "";
    private boolean isAlreadyDelivered = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_booking_details);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        if (mAuth.getCurrentUser() == null) {
            finish();
            return;
        }

        verifyAdminRole();

        orderId = getIntent().getStringExtra(EXTRA_ORDER_ID);
        if (TextUtils.isEmpty(orderId)) {
            Toast.makeText(this, "Order ID not provided", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        initViews();
        loadBookingDetails(orderId);
    }

    private void verifyAdminRole() {
        String myUid = mAuth.getCurrentUser().getUid();
        db.collection("users").document(myUid).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        String role = doc.getString("role");
                        if (role == null || !role.equalsIgnoreCase("admin")) {
                            Toast.makeText(this, "Access denied: Admin privileges required", Toast.LENGTH_SHORT).show();
                            finish();
                        }
                    }
                });
    }

    private void initViews() {
        btnBack = findViewById(R.id.btnBack);
        tvDetailBookingStatusBadge = findViewById(R.id.tvDetailBookingStatusBadge);
        tvDetailOrderId = findViewById(R.id.tvDetailOrderId);
        btnMarkCompleted = findViewById(R.id.btnMarkCompleted);

        tvDetailCustomerName = findViewById(R.id.tvDetailCustomerName);
        tvDetailCustomerPhone = findViewById(R.id.tvDetailCustomerPhone);
        btnCallCustomer = findViewById(R.id.btnCallCustomer);
        tvDetailCustomerEmail = findViewById(R.id.tvDetailCustomerEmail);
        tvDetailDeliveryAddress = findViewById(R.id.tvDetailDeliveryAddress);

        tvDetailServiceName = findViewById(R.id.tvDetailServiceName);
        tvDetailSpecifications = findViewById(R.id.tvDetailSpecifications);
        tvDetailQuantity = findViewById(R.id.tvDetailQuantity);
        tvDetailItemPrice = findViewById(R.id.tvDetailItemPrice);
        tvDetailTotalAmount = findViewById(R.id.tvDetailTotalAmount);
        tvDetailPlatformFee = findViewById(R.id.tvDetailPlatformFee);

        tvDetailPaymentMode = findViewById(R.id.tvDetailPaymentMode);
        tvDetailPaymentStatus = findViewById(R.id.tvDetailPaymentStatus);

        tvDetailOrderDate = findViewById(R.id.tvDetailOrderDate);
        tvDetailScheduledDate = findViewById(R.id.tvDetailScheduledDate);
        tvDetailTimeSlot = findViewById(R.id.tvDetailTimeSlot);
        tvDetailDeliveredAt = findViewById(R.id.tvDetailDeliveredAt);

        tvDetailRating = findViewById(R.id.tvDetailRating);
        tvDetailFeedback = findViewById(R.id.tvDetailFeedback);

        btnBack.setOnClickListener(v -> finish());

        btnMarkCompleted.setOnClickListener(v -> {
            if (isAlreadyDelivered) {
                Toast.makeText(this, "This booking has already been completed.", Toast.LENGTH_SHORT).show();
            } else {
                confirmMarkCompleted();
            }
        });
    }

    private void loadBookingDetails(String id) {
        tvDetailOrderId.setText("Order #" + id);

        db.collection("orders").document(id).get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()) {
                        Toast.makeText(this, "Booking record not found", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    populateBookingData(doc);
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Failed to load booking: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void populateBookingData(DocumentSnapshot doc) {
        customerUid = doc.getString("userId");
        if (customerUid == null) customerUid = "";

        String userName = doc.getString("userName");
        String userPhone = doc.getString("userPhone");
        String userEmail = doc.getString("userEmail");
        String userAddress = doc.getString("userAddress");

        String serviceName = doc.getString("serviceName");
        String specs = doc.getString("specifications");
        if (TextUtils.isEmpty(specs)) specs = doc.getString("optionLabel");
        if (TextUtils.isEmpty(specs)) specs = "Standard";

        Long qty = doc.getLong("quantity");
        if (qty == null) qty = 1L;

        Long pricePerUnit = doc.getLong("pricePerUnit");
        if (pricePerUnit == null) pricePerUnit = doc.getLong("price");
        if (pricePerUnit == null) pricePerUnit = 0L;

        Long totalAmount = doc.getLong("totalAmount");
        if (totalAmount == null) totalAmount = doc.getLong("lineTotal");
        if (totalAmount == null) totalAmount = pricePerUnit * qty;

        // Fee fields exist only on orders placed after the platform-fee feature;
        // historical orders keep their stored amounts untouched.
        Long platformFee = doc.getLong("platformFee");
        if (platformFee == null) platformFee = 0L;

        String payMode = doc.getString("paymentMode");
        if (TextUtils.isEmpty(payMode)) payMode = "Online";

        // Scheduled appointment details
        String serviceDate = doc.getString("serviceDate");
        String serviceTimeSlot = doc.getString("serviceTimeSlot");

        // Order date/time
        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        String orderDateTime = "N/A";
        if (doc.contains("orderTimeMillis") && doc.getLong("orderTimeMillis") != null) {
            orderDateTime = sdf.format(new Date(doc.getLong("orderTimeMillis")));
        } else if (doc.getTimestamp("orderTimestamp") != null) {
            orderDateTime = sdf.format(doc.getTimestamp("orderTimestamp").toDate());
        } else if (doc.getTimestamp("bookedAt") != null) {
            orderDateTime = sdf.format(doc.getTimestamp("bookedAt").toDate());
        }

        // Delivery Status
        boolean delivered = Boolean.TRUE.equals(doc.getBoolean("delivered"));
        String deliveryStatus = doc.getString("deliveryStatus");
        if (TextUtils.isEmpty(deliveryStatus)) deliveryStatus = doc.getString("status");
        if (TextUtils.isEmpty(deliveryStatus)) deliveryStatus = delivered ? "COMPLETED" : "SCHEDULED";

        isAlreadyDelivered = delivered || "DELIVERED".equalsIgnoreCase(deliveryStatus) || "COMPLETED".equalsIgnoreCase(deliveryStatus);

        String deliveryConfirmationTime = "Not yet confirmed";
        String confirmedAt = doc.getString("deliveryConfirmedAtFormatted");
        if (!TextUtils.isEmpty(confirmedAt)) {
            deliveryConfirmationTime = confirmedAt;
        } else if (doc.getTimestamp("deliveredAt") != null) {
            deliveryConfirmationTime = sdf.format(doc.getTimestamp("deliveredAt").toDate());
        }

        // Ratings & Feedback
        Long rating = doc.getLong("rating");
        String feedback = doc.getString("feedback");

        // Populate Views
        tvDetailCustomerName.setText(!TextUtils.isEmpty(userName) ? userName : "Customer");
        final String finalPhone = !TextUtils.isEmpty(userPhone) ? userPhone : "";
        tvDetailCustomerPhone.setText(!finalPhone.isEmpty() ? finalPhone : "Not provided");
        btnCallCustomer.setOnClickListener(v -> {
            if (!finalPhone.isEmpty()) {
                Intent dial = new Intent(Intent.ACTION_DIAL);
                dial.setData(Uri.parse("tel:" + finalPhone));
                startActivity(dial);
            } else {
                Toast.makeText(this, "No phone number available", Toast.LENGTH_SHORT).show();
            }
        });

        tvDetailCustomerEmail.setText(!TextUtils.isEmpty(userEmail) ? userEmail : "Not provided");
        tvDetailDeliveryAddress.setText(!TextUtils.isEmpty(userAddress) ? userAddress : "Address not provided");

        tvDetailServiceName.setText(!TextUtils.isEmpty(serviceName) ? serviceName : "Service");
        tvDetailSpecifications.setText(specs);
        tvDetailQuantity.setText(String.valueOf(qty));
        tvDetailItemPrice.setText("₹" + pricePerUnit);
        tvDetailTotalAmount.setText("₹" + totalAmount);
        if (platformFee > 0) {
            tvDetailPlatformFee.setText("Platform Fee: ₹" + platformFee + " (₹25 × " + qty + " item" + (qty > 1 ? "s" : "") + ")");
            tvDetailPlatformFee.setVisibility(View.VISIBLE);
        } else {
            tvDetailPlatformFee.setVisibility(View.GONE);
        }

        tvDetailPaymentMode.setText(payMode);
        tvDetailPaymentStatus.setText(isAlreadyDelivered ? "Paid / Settled" : (payMode.equalsIgnoreCase("Cash on Delivery") ? "Pending at Service Delivery" : "Paid Online"));

        tvDetailOrderDate.setText(orderDateTime);
        tvDetailScheduledDate.setText(!TextUtils.isEmpty(serviceDate) ? serviceDate : "Standard Delivery");
        tvDetailTimeSlot.setText(!TextUtils.isEmpty(serviceTimeSlot) ? serviceTimeSlot : "Standard Slot");
        tvDetailDeliveredAt.setText(deliveryConfirmationTime);

        if (isAlreadyDelivered) {
            tvDetailBookingStatusBadge.setText("COMPLETED");
            tvDetailBookingStatusBadge.setTextColor(Color.parseColor("#2E7D32"));
            tvDetailBookingStatusBadge.setBackgroundColor(Color.parseColor("#E8F5E9"));
            btnMarkCompleted.setText("✓ Service Completed");
            btnMarkCompleted.setEnabled(false);
            btnMarkCompleted.setAlpha(0.6f);
        } else {
            tvDetailBookingStatusBadge.setText("SCHEDULED");
            tvDetailBookingStatusBadge.setTextColor(Color.parseColor("#7057D9"));
            tvDetailBookingStatusBadge.setBackgroundColor(Color.parseColor("#F0ECFC"));
            btnMarkCompleted.setText("Mark as Completed");
            btnMarkCompleted.setEnabled(true);
            btnMarkCompleted.setAlpha(1.0f);
        }

        if (rating != null && rating > 0) {
            StringBuilder stars = new StringBuilder();
            for (int i = 1; i <= 5; i++) {
                stars.append(i <= rating ? "★" : "☆");
            }
            tvDetailRating.setText("Rating: " + stars.toString() + " (" + rating + "/5)");
            tvDetailRating.setTextColor(Color.parseColor("#FF8F00"));
        } else {
            tvDetailRating.setText("Rating: Not Rated Yet");
            tvDetailRating.setTextColor(Color.parseColor("#756C91"));
        }

        if (!TextUtils.isEmpty(feedback)) {
            tvDetailFeedback.setText("Feedback: \"" + feedback + "\"");
        } else {
            tvDetailFeedback.setText("Feedback: No feedback submitted yet");
        }
    }

    private void confirmMarkCompleted() {
        new AlertDialog.Builder(this)
                .setTitle("Complete Booking")
                .setMessage("Are you sure you want to mark this booking as Completed / Delivered?")
                .setPositiveButton("Yes, Complete", (dialog, which) -> executeMarkCompleted())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void executeMarkCompleted() {
        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        String formattedNow = sdf.format(new Date());

        Map<String, Object> updates = new HashMap<>();
        updates.put("delivered", true);
        updates.put("deliveryStatus", "COMPLETED");
        updates.put("status", "Completed");
        updates.put("deliveredAt", FieldValue.serverTimestamp());
        updates.put("deliveryConfirmedAtFormatted", formattedNow);

        // Update in top-level orders collection
        db.collection("orders").document(orderId)
                .set(updates, SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    // Also update in user subcollection for backward compatibility
                    if (!TextUtils.isEmpty(customerUid)) {
                        db.collection("orders").document(customerUid)
                                .collection("items").document(orderId)
                                .set(updates, SetOptions.merge());
                    }

                    Toast.makeText(this, "Booking marked as Completed!", Toast.LENGTH_SHORT).show();
                    loadBookingDetails(orderId);
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Failed to update booking: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }
}
