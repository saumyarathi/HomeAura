package com.example.homeaura;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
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
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * AdminComplaintsActivity — Customer service complaints management.
 * Displays customer name, service booked, order date/time, and complaint reason.
 * Clicking a complaint shows complete order details so the admin can resolve the issue with the user or service provider.
 */
public class AdminComplaintsActivity extends AppCompatActivity {

    private LinearLayout complaintsContainer;
    private TextView emptyComplaintsText;
    private TextView tvComplaintsCount;
    private TextView backButton;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_complaints);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        if (mAuth.getCurrentUser() == null) {
            finish();
            return;
        }

        complaintsContainer = findViewById(R.id.complaintsContainer);
        emptyComplaintsText = findViewById(R.id.emptyComplaintsText);
        tvComplaintsCount = findViewById(R.id.tvComplaintsCount);
        backButton = findViewById(R.id.backButton);

        backButton.setOnClickListener(v -> finish());

        loadComplaints();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadComplaints();
    }

    private void loadComplaints() {
        complaintsContainer.removeAllViews();

        db.collection("complaints")
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    if (queryDocumentSnapshots.isEmpty()) {
                        emptyComplaintsText.setVisibility(View.VISIBLE);
                        tvComplaintsCount.setText("0 active complaints");
                        return;
                    }

                    emptyComplaintsText.setVisibility(View.GONE);
                    List<DocumentSnapshot> docs = new ArrayList<>(queryDocumentSnapshots.getDocuments());

                    // Sort newest first
                    docs.sort((a, b) -> {
                        long t1 = a.contains("timestamp") && a.getLong("timestamp") != null ? a.getLong("timestamp") : (a.contains("orderTimeMillis") && a.getLong("orderTimeMillis") != null ? a.getLong("orderTimeMillis") : 0L);
                        long t2 = b.contains("timestamp") && b.getLong("timestamp") != null ? b.getLong("timestamp") : (b.contains("orderTimeMillis") && b.getLong("orderTimeMillis") != null ? b.getLong("orderTimeMillis") : 0L);
                        return Long.compare(t2, t1);
                    });

                    tvComplaintsCount.setText(docs.size() + (docs.size() == 1 ? " active complaint" : " active complaints"));

                    for (DocumentSnapshot doc : docs) {
                        addComplaintCard(doc);
                    }
                })
                .addOnFailureListener(e -> {
                    emptyComplaintsText.setVisibility(View.VISIBLE);
                    tvComplaintsCount.setText("0 active complaints");
                });
    }

    private void addComplaintCard(DocumentSnapshot doc) {
        View card = LayoutInflater.from(this).inflate(R.layout.item_admin_complaint, complaintsContainer, false);

        final String complaintId = doc.getId();
        final String orderId = doc.getString("orderId") != null ? doc.getString("orderId") : doc.getId();
        final String userName = doc.getString("userName") != null ? doc.getString("userName") : "Customer";
        final String userPhone = doc.getString("userPhone") != null ? doc.getString("userPhone") : "";
        final String userEmail = doc.getString("userEmail") != null ? doc.getString("userEmail") : "";
        final String userAddress = doc.getString("userAddress") != null ? doc.getString("userAddress") : "Address not provided";

        final String serviceName = doc.getString("serviceName") != null ? doc.getString("serviceName") : "Service";
        final String specs = doc.getString("specifications") != null ? doc.getString("specifications") : (doc.getString("optionLabel") != null ? doc.getString("optionLabel") : "Standard");
        final long totalAmount = doc.getLong("totalAmount") != null ? doc.getLong("totalAmount") : (doc.getLong("lineTotal") != null ? doc.getLong("lineTotal") : 0L);
        final String reason = doc.getString("reason") != null ? doc.getString("reason") : "Service issue reported";
        final String status = doc.getString("status") != null ? doc.getString("status") : "OPEN";

        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        String orderDateFormatted = doc.getString("orderDateFormatted");
        if (TextUtils.isEmpty(orderDateFormatted)) {
            if (doc.contains("orderTimeMillis") && doc.getLong("orderTimeMillis") != null) {
                orderDateFormatted = sdf.format(new Date(doc.getLong("orderTimeMillis")));
            } else if (doc.getTimestamp("orderTimestamp") != null) {
                orderDateFormatted = sdf.format(doc.getTimestamp("orderTimestamp").toDate());
            } else {
                orderDateFormatted = "N/A";
            }
        }

        TextView tvComplaintUserName = card.findViewById(R.id.tvComplaintUserName);
        TextView tvComplaintStatusBadge = card.findViewById(R.id.tvComplaintStatusBadge);
        TextView tvComplaintService = card.findViewById(R.id.tvComplaintService);
        TextView tvComplaintOrderTime = card.findViewById(R.id.tvComplaintOrderTime);
        TextView tvComplaintReason = card.findViewById(R.id.tvComplaintReason);

        tvComplaintUserName.setText("Customer: " + userName);
        tvComplaintStatusBadge.setText("⚠️ " + status);
        tvComplaintService.setText("Service Booked: " + serviceName + " (" + specs + ")");
        tvComplaintOrderTime.setText("Order Date/Time: " + orderDateFormatted);
        tvComplaintReason.setText("Reason: " + reason);

        final String finalOrderDate = orderDateFormatted;

        // Clicking a complaint shows complete order details so admin can contact the responsible service provider
        card.setOnClickListener(v -> {
            showComplaintDetailDialog(complaintId, orderId, userName, userPhone, userEmail, userAddress,
                    serviceName, specs, totalAmount, finalOrderDate, reason, status);
        });

        complaintsContainer.addView(card);
    }

    private void showComplaintDetailDialog(String complaintId, String orderId, String userName, String userPhone,
                                           String userEmail, String userAddress, String serviceName,
                                           String specs, long totalAmount, String orderDate,
                                           String reason, String status) {

        String message =
                "📋 Order ID: " + orderId + "\n\n" +
                "👤 Customer Details:\n" +
                "• Name: " + userName + "\n" +
                "• Phone: " + (!userPhone.isEmpty() ? userPhone : "N/A") + "\n" +
                "• Email: " + (!userEmail.isEmpty() ? userEmail : "N/A") + "\n" +
                "• Address: " + userAddress + "\n\n" +
                "🛠️ Service Details:\n" +
                "• Service: " + serviceName + "\n" +
                "• Specifications: " + specs + "\n" +
                "• Price: ₹" + totalAmount + "\n\n" +
                "⏰ Order Date/Time:\n" +
                "• Booked At: " + orderDate + "\n\n" +
                "⚠️ Complaint Reason:\n" + reason + "\n\n" +
                "Current Status: " + status + "\n\n" +
                "Action: Contact the responsible service provider or customer to resolve issue.";

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Complaint Details & Resolution");
        builder.setMessage(message);

        // Quick action: Call Service Provider / Team
        builder.setPositiveButton("📞 Call Provider", (dialog, which) -> {
            Intent dialIntent = new Intent(Intent.ACTION_DIAL);
            dialIntent.setData(Uri.parse("tel:18001234567"));
            startActivity(dialIntent);
        });

        // Quick action: Call Customer
        if (!TextUtils.isEmpty(userPhone)) {
            builder.setNeutralButton("📱 Call User", (dialog, which) -> {
                Intent dialIntent = new Intent(Intent.ACTION_DIAL);
                dialIntent.setData(Uri.parse("tel:" + userPhone));
                startActivity(dialIntent);
            });
        }

        builder.setNegativeButton("Close", (dialog, which) -> dialog.dismiss());

        builder.show();
    }
}
