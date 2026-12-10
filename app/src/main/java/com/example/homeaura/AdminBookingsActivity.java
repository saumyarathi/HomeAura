package com.example.homeaura;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * AdminBookingsActivity — 6-Column Horizontally Scrollable Table of all HomeAura bookings.
 * Primary 6 columns in exact required order:
 * 1. User Name
 * 2. Service & Specifications
 * 3. Quantity
 * 4. Price
 * 5. Payment Mode
 * 6. Order Date
 * Tapping any row opens AdminBookingDetailsActivity.
 * Supports search and status filtering (All, Scheduled, Completed).
 */
public class AdminBookingsActivity extends AppCompatActivity {

    private TextView backButton;
    private TextView tvBookingsCount;
    private EditText etSearchBookings;
    private Button btnFilterAll;
    private Button btnFilterScheduled;
    private Button btnFilterCompleted;

    private ProgressBar bookingsProgressBar;
    private TextView emptyBookingsText;
    private LinearLayout bookingsTableRowsContainer;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    private final List<DocumentSnapshot> allBookingDocs = new ArrayList<>();
    private String currentStatusFilter = "ALL";
    private String currentSearchQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_bookings);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        if (mAuth.getCurrentUser() == null) {
            finish();
            return;
        }

        verifyAdminRole();
        initViews();
        setupSearchAndFilters();
        loadAllBookings();

        // Draw the purple header behind the status bar; pad content above nav bar.
        AdminUi.applyPurpleHeaderInsets(this,
                findViewById(R.id.adminHeader),
                findViewById(R.id.horizontalTableScroll));
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAllBookings();
    }

    private void verifyAdminRole() {
        String uid = mAuth.getCurrentUser().getUid();
        db.collection("users").document(uid).get()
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
        backButton = findViewById(R.id.backButton);
        tvBookingsCount = findViewById(R.id.tvBookingsCount);
        etSearchBookings = findViewById(R.id.etSearchBookings);
        btnFilterAll = findViewById(R.id.btnFilterAll);
        btnFilterScheduled = findViewById(R.id.btnFilterScheduled);
        btnFilterCompleted = findViewById(R.id.btnFilterCompleted);

        bookingsProgressBar = findViewById(R.id.bookingsProgressBar);
        emptyBookingsText = findViewById(R.id.emptyBookingsText);
        bookingsTableRowsContainer = findViewById(R.id.bookingsTableRowsContainer);

        backButton.setOnClickListener(v -> finish());
    }

    private void setupSearchAndFilters() {
        etSearchBookings.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentSearchQuery = s.toString().trim();
                applyFilterAndSearch();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        btnFilterAll.setOnClickListener(v -> {
            currentStatusFilter = "ALL";
            updateFilterButtonStyles();
            applyFilterAndSearch();
        });

        btnFilterScheduled.setOnClickListener(v -> {
            currentStatusFilter = "SCHEDULED";
            updateFilterButtonStyles();
            applyFilterAndSearch();
        });

        btnFilterCompleted.setOnClickListener(v -> {
            currentStatusFilter = "COMPLETED";
            updateFilterButtonStyles();
            applyFilterAndSearch();
        });
    }

    private void updateFilterButtonStyles() {
        if ("ALL".equalsIgnoreCase(currentStatusFilter)) {
            btnFilterAll.setBackgroundResource(R.drawable.login_button_background);
            btnFilterAll.setTextColor(Color.WHITE);

            btnFilterScheduled.setBackgroundResource(R.drawable.outline_button_background);
            btnFilterScheduled.setTextColor(Color.parseColor("#5633A8"));

            btnFilterCompleted.setBackgroundResource(R.drawable.outline_button_green);
            btnFilterCompleted.setTextColor(Color.parseColor("#2E9B57"));
        } else if ("SCHEDULED".equalsIgnoreCase(currentStatusFilter)) {
            btnFilterAll.setBackgroundResource(R.drawable.outline_button_background);
            btnFilterAll.setTextColor(Color.parseColor("#5633A8"));

            btnFilterScheduled.setBackgroundResource(R.drawable.login_button_background);
            btnFilterScheduled.setTextColor(Color.WHITE);

            btnFilterCompleted.setBackgroundResource(R.drawable.outline_button_green);
            btnFilterCompleted.setTextColor(Color.parseColor("#2E9B57"));
        } else if ("COMPLETED".equalsIgnoreCase(currentStatusFilter)) {
            btnFilterAll.setBackgroundResource(R.drawable.outline_button_background);
            btnFilterAll.setTextColor(Color.parseColor("#5633A8"));

            btnFilterScheduled.setBackgroundResource(R.drawable.outline_button_background);
            btnFilterScheduled.setTextColor(Color.parseColor("#5633A8"));

            btnFilterCompleted.setBackgroundResource(R.drawable.login_button_background);
            btnFilterCompleted.setTextColor(Color.WHITE);
        }
    }

    private void loadAllBookings() {
        bookingsProgressBar.setVisibility(View.VISIBLE);
        emptyBookingsText.setVisibility(View.GONE);

        db.collection("orders")
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    bookingsProgressBar.setVisibility(View.GONE);
                    allBookingDocs.clear();

                    if (queryDocumentSnapshots == null || queryDocumentSnapshots.isEmpty()) {
                        emptyBookingsText.setVisibility(View.VISIBLE);
                        tvBookingsCount.setText("0 total bookings");
                        return;
                    }

                    allBookingDocs.addAll(queryDocumentSnapshots.getDocuments());

                    // Sort newest first by orderTimeMillis
                    allBookingDocs.sort((a, b) -> {
                        long t1 = a.contains("orderTimeMillis") && a.getLong("orderTimeMillis") != null ? a.getLong("orderTimeMillis") : 0L;
                        long t2 = b.contains("orderTimeMillis") && b.getLong("orderTimeMillis") != null ? b.getLong("orderTimeMillis") : 0L;
                        return Long.compare(t2, t1);
                    });

                    applyFilterAndSearch();
                })
                .addOnFailureListener(e -> {
                    bookingsProgressBar.setVisibility(View.GONE);
                    emptyBookingsText.setVisibility(View.VISIBLE);
                    emptyBookingsText.setText("Unable to load bookings: " + e.getMessage());
                    tvBookingsCount.setText("Error loading bookings");
                    Toast.makeText(this, "Failed to load bookings: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void applyFilterAndSearch() {
        List<DocumentSnapshot> filtered = new ArrayList<>();
        String lowerQuery = currentSearchQuery.toLowerCase(Locale.getDefault());

        for (DocumentSnapshot doc : allBookingDocs) {
            boolean delivered = Boolean.TRUE.equals(doc.getBoolean("delivered"));
            String deliveryStatus = doc.getString("deliveryStatus");
            if (TextUtils.isEmpty(deliveryStatus)) deliveryStatus = doc.getString("status");
            if (TextUtils.isEmpty(deliveryStatus)) deliveryStatus = delivered ? "COMPLETED" : "SCHEDULED";

            boolean isCompleted = delivered || "DELIVERED".equalsIgnoreCase(deliveryStatus) || "COMPLETED".equalsIgnoreCase(deliveryStatus);

            // Filter check
            if ("SCHEDULED".equalsIgnoreCase(currentStatusFilter) && isCompleted) {
                continue;
            }
            if ("COMPLETED".equalsIgnoreCase(currentStatusFilter) && !isCompleted) {
                continue;
            }

            // Search query check
            if (!TextUtils.isEmpty(lowerQuery)) {
                String userName = doc.getString("userName");
                String serviceName = doc.getString("serviceName");
                String specs = doc.getString("specifications");
                if (TextUtils.isEmpty(specs)) specs = doc.getString("optionLabel");
                String orderId = doc.getString("orderId") != null ? doc.getString("orderId") : doc.getId();

                boolean mUser = userName != null && userName.toLowerCase(Locale.getDefault()).contains(lowerQuery);
                boolean mService = serviceName != null && serviceName.toLowerCase(Locale.getDefault()).contains(lowerQuery);
                boolean mSpecs = specs != null && specs.toLowerCase(Locale.getDefault()).contains(lowerQuery);
                boolean mId = orderId != null && orderId.toLowerCase(Locale.getDefault()).contains(lowerQuery);

                if (!mUser && !mService && !mSpecs && !mId) {
                    continue;
                }
            }

            filtered.add(doc);
        }

        tvBookingsCount.setText(filtered.size() + " of " + allBookingDocs.size() + " bookings");
        renderTableRows(filtered);
    }

    private void renderTableRows(List<DocumentSnapshot> docs) {
        bookingsTableRowsContainer.removeAllViews();

        if (docs.isEmpty()) {
            emptyBookingsText.setVisibility(View.VISIBLE);
            emptyBookingsText.setText("No bookings match your filter criteria.");
            return;
        }

        emptyBookingsText.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());

        for (int i = 0; i < docs.size(); i++) {
            DocumentSnapshot doc = docs.get(i);
            View row = inflater.inflate(R.layout.item_admin_booking_row, bookingsTableRowsContainer, false);

            // Alternating row background colors for clarity
            if (i % 2 == 1) {
                row.setBackgroundColor(Color.parseColor("#FAF8FF"));
            } else {
                row.setBackgroundColor(Color.WHITE);
            }

            // Bind Views
            TextView tvColUserName = row.findViewById(R.id.tvColUserName);
            TextView tvColServiceName = row.findViewById(R.id.tvColServiceName);
            TextView tvColSpecifications = row.findViewById(R.id.tvColSpecifications);
            TextView tvColQuantity = row.findViewById(R.id.tvColQuantity);
            TextView tvColPrice = row.findViewById(R.id.tvColPrice);
            TextView tvColItemPrice = row.findViewById(R.id.tvColItemPrice);
            TextView tvColPaymentMode = row.findViewById(R.id.tvColPaymentMode);
            TextView tvColOrderDate = row.findViewById(R.id.tvColOrderDate);

            // 1. Column 1 — User Name
            String userName = doc.getString("userName");
            tvColUserName.setText(!TextUtils.isEmpty(userName) ? userName : "Customer");

            // 2. Column 2 — Service & Specifications
            String serviceName = doc.getString("serviceName");
            String specs = doc.getString("specifications");
            if (TextUtils.isEmpty(specs)) specs = doc.getString("optionLabel");

            tvColServiceName.setText(!TextUtils.isEmpty(serviceName) ? serviceName : "Service");
            tvColSpecifications.setText(!TextUtils.isEmpty(specs) ? specs : "Standard");

            // 3. Column 3 — Quantity
            Long qty = doc.getLong("quantity");
            if (qty == null) qty = 1L;
            tvColQuantity.setText(String.valueOf(qty));

            // 4. Column 4 — Price (final payable: original service price + ₹25/item platform fee)
            Long pricePerUnit = doc.getLong("pricePerUnit");
            if (pricePerUnit == null) pricePerUnit = doc.getLong("price");
            if (pricePerUnit == null) pricePerUnit = 0L;

            Long totalAmount = doc.getLong("totalAmount");
            if (totalAmount == null) totalAmount = doc.getLong("lineTotal");
            if (totalAmount == null) totalAmount = pricePerUnit * qty;

            // Fee fields exist only on orders placed after the platform-fee feature;
            // historical orders keep their stored amounts untouched.
            Long lineTotal = doc.getLong("lineTotal");
            if (lineTotal == null) lineTotal = pricePerUnit * qty;
            Long platformFee = doc.getLong("platformFee");
            if (platformFee == null) platformFee = 0L;

            tvColPrice.setText("₹" + totalAmount);
            if (platformFee > 0) {
                // New orders: show the original-price + fee breakdown under the final price.
                tvColItemPrice.setVisibility(View.VISIBLE);
                if (qty > 1 && pricePerUnit > 0) {
                    tvColItemPrice.setText("@ ₹" + pricePerUnit + "/ea + ₹" + platformFee + " fee");
                } else {
                    tvColItemPrice.setText("₹" + lineTotal + " + ₹" + platformFee + " fee");
                }
            } else if (qty > 1 && pricePerUnit > 0) {
                tvColItemPrice.setVisibility(View.VISIBLE);
                tvColItemPrice.setText("@ ₹" + pricePerUnit + "/ea");
            } else {
                tvColItemPrice.setVisibility(View.GONE);
            }

            // 5. Column 5 — Payment Mode
            String payMode = doc.getString("paymentMode");
            tvColPaymentMode.setText(!TextUtils.isEmpty(payMode) ? payMode : "Not recorded");

            // 6. Column 6 — Order Date (Authoritative order creation timestamp, distinct from scheduled date)
            String orderDateTime = "N/A";
            if (doc.contains("orderTimeMillis") && doc.getLong("orderTimeMillis") != null) {
                orderDateTime = sdf.format(new Date(doc.getLong("orderTimeMillis")));
            } else if (doc.getTimestamp("orderTimestamp") != null) {
                orderDateTime = sdf.format(doc.getTimestamp("orderTimestamp").toDate());
            } else if (doc.getTimestamp("bookedAt") != null) {
                orderDateTime = sdf.format(doc.getTimestamp("bookedAt").toDate());
            }
            tvColOrderDate.setText(orderDateTime);

            // 7. Column 7 — Appointment (scheduled service date & slot, NOT the order time)
            TextView tvColApptDate = row.findViewById(R.id.tvColApptDate);
            TextView tvColApptTime = row.findViewById(R.id.tvColApptTime);
            String apptDate = doc.getString("serviceDate");
            String apptSlot = doc.getString("serviceTimeSlot");
            if (TextUtils.isEmpty(apptDate) && TextUtils.isEmpty(apptSlot)) {
                tvColApptDate.setText("Not scheduled");
                tvColApptDate.setTextColor(Color.parseColor("#888888"));
                tvColApptTime.setVisibility(View.GONE);
            } else {
                tvColApptDate.setVisibility(View.VISIBLE);
                tvColApptTime.setVisibility(View.VISIBLE);
                tvColApptDate.setTextColor(Color.parseColor("#29213F"));
                tvColApptDate.setText(!TextUtils.isEmpty(apptDate) ? apptDate : "Not scheduled");
                tvColApptTime.setText(!TextUtils.isEmpty(apptSlot) ? apptSlot : "Slot not set");
            }

            // 8. Column 8 — Customer Rating (from the order's own rating field; not inferred from status)
            TextView tvColRating = row.findViewById(R.id.tvColRating);
            Long ratingVal = doc.getLong("rating");
            if (ratingVal != null && ratingVal >= 1 && ratingVal <= 5) {
                StringBuilder stars = new StringBuilder();
                for (int s = 1; s <= 5; s++) {
                    stars.append(s <= ratingVal ? "★" : "☆");
                }
                tvColRating.setText(stars + " (" + ratingVal + "/5)");
                tvColRating.setTextColor(Color.parseColor("#FF8F00"));
            } else {
                tvColRating.setText("Not rated yet");
                tvColRating.setTextColor(Color.parseColor("#888888"));
            }

            // 9. Column 9 — Customer Feedback (this order's own feedback; full text in booking details)
            TextView tvColFeedback = row.findViewById(R.id.tvColFeedback);
            String feedback = doc.getString("feedback");
            if (feedback == null || feedback.trim().isEmpty()) {
                tvColFeedback.setText("No feedback provided yet");
                tvColFeedback.setTextColor(Color.parseColor("#888888"));
            } else {
                String trimmed = feedback.trim();
                if (trimmed.length() > 60) {
                    trimmed = trimmed.substring(0, 60).trim() + "…";
                }
                tvColFeedback.setText(trimmed);
                tvColFeedback.setTextColor(Color.parseColor("#333333"));
            }

            // Row click -> opens AdminBookingDetailsActivity
            final String orderId = doc.getId();
            row.setOnClickListener(v -> {
                Intent intent = new Intent(AdminBookingsActivity.this, AdminBookingDetailsActivity.class);
                intent.putExtra(AdminBookingDetailsActivity.EXTRA_ORDER_ID, orderId);
                startActivity(intent);
            });

            bookingsTableRowsContainer.addView(row);

            // Add thin divider between rows
            View divider = new View(this);
            divider.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1));
            divider.setBackgroundColor(Color.parseColor("#EAE6F5"));
            bookingsTableRowsContainer.addView(divider);
        }
    }
}
