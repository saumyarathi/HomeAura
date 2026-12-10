package com.example.homeaura;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * AdminRequestsActivity — Admin screen to view and update all service requests.
 * Admin can change status: Pending → Accepted → In Progress → Completed / Cancelled.
 */
public class AdminRequestsActivity extends AppCompatActivity {

    private LinearLayout requestsContainer;
    private TextView emptyRequestsText;
    private TextView backButton;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_requests);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        if (mAuth.getCurrentUser() == null) {
            finish();
            return;
        }

        requestsContainer = findViewById(R.id.requestsContainer);
        emptyRequestsText = findViewById(R.id.emptyRequestsText);
        backButton = findViewById(R.id.backButton);

        backButton.setOnClickListener(v -> finish());

        loadAllRequests();
    }

    /**
     * Load all service requests from Firestore, sorted by creation date (newest first).
     */
    private void loadAllRequests() {
        requestsContainer.removeAllViews();

        db.collection("service_requests")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    if (queryDocumentSnapshots.isEmpty()) {
                        emptyRequestsText.setVisibility(View.VISIBLE);
                        return;
                    }

                    emptyRequestsText.setVisibility(View.GONE);

                    for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                        addRequestCard(doc);
                    }
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this,
                            "Unable to load requests: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
    }

    /**
     * Inflate and populate an admin request card from Firestore document.
     */
    private void addRequestCard(QueryDocumentSnapshot doc) {
        View cardView = LayoutInflater.from(this)
                .inflate(R.layout.item_admin_request, requestsContainer, false);

        TextView serviceNameView = cardView.findViewById(R.id.adminReqServiceName);
        TextView statusView = cardView.findViewById(R.id.adminReqStatus);
        TextView userNameView = cardView.findViewById(R.id.adminReqUserName);
        TextView phoneView = cardView.findViewById(R.id.adminReqPhone);
        TextView addressView = cardView.findViewById(R.id.adminReqAddress);
        TextView dateView = cardView.findViewById(R.id.adminReqDate);
        Button updateStatusBtn = cardView.findViewById(R.id.updateStatusButton);

        String requestId = doc.getId();
        String svcName = doc.getString("serviceName");
        String status = doc.getString("status");
        String userName = doc.getString("userName");
        String userPhone = doc.getString("userPhone");
        String address = doc.getString("address");

        serviceNameView.setText(svcName != null ? svcName : "Service");
        userNameView.setText("User: " + (userName != null ? userName : "Unknown"));
        phoneView.setText("Phone: " + (userPhone != null ? userPhone : "N/A"));
        addressView.setText("Address: " + (address != null ? address : "N/A"));

        // Status with color coding
        applyStatusStyle(statusView, status);

        // Date
        com.google.firebase.Timestamp ts = doc.getTimestamp("createdAt");
        if (ts != null) {
            Date date = ts.toDate();
            SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
            dateView.setText("Date: " + sdf.format(date));
        } else {
            dateView.setText("Date: N/A");
        }

        // Update status button
        final String[] currentStatus = {status};
        updateStatusBtn.setOnClickListener(v -> {
            showStatusUpdateDialog(requestId, currentStatus[0], statusView, currentStatus);
        });

        requestsContainer.addView(cardView);
    }

    /**
     * Apply colour styling to a status TextView.
     */
    private void applyStatusStyle(TextView statusView, String status) {
        if (status != null) {
            statusView.setText(status);
            switch (status) {
                case "Accepted":
                    statusView.setTextColor(0xFF1565C0);
                    break;
                case "In Progress":
                    statusView.setTextColor(0xFFE65100);
                    break;
                case "Completed":
                    statusView.setTextColor(0xFF2E7D32);
                    break;
                case "Cancelled":
                    statusView.setTextColor(0xFFB71C1C);
                    break;
                default: // Pending
                    statusView.setTextColor(0xFF7057D9);
                    break;
            }
        } else {
            statusView.setText("Pending");
            statusView.setTextColor(0xFF7057D9);
        }
    }

    /**
     * Show a dialog to select a new status for the request.
     * Admin can choose: Pending, Accepted, In Progress, Completed, Cancelled.
     */
    private void showStatusUpdateDialog(String requestId, String currentStatus,
                                        TextView statusView, String[] currentStatusRef) {
        String[] statuses = {"Pending", "Accepted", "In Progress", "Completed", "Cancelled"};

        // Find current selection index
        int currentIndex = 0;
        for (int i = 0; i < statuses.length; i++) {
            if (statuses[i].equals(currentStatus)) {
                currentIndex = i;
                break;
            }
        }

        final int[] selectedIndex = {currentIndex};

        new AlertDialog.Builder(this)
                .setTitle("Update Request Status")
                .setSingleChoiceItems(statuses, currentIndex, (dialog, which) -> {
                    selectedIndex[0] = which;
                })
                .setPositiveButton("Update", (dialog, which) -> {
                    String newStatus = statuses[selectedIndex[0]];
                    updateRequestStatus(requestId, newStatus, statusView, currentStatusRef);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /**
     * Update the request status in Firestore.
     */
    private void updateRequestStatus(String requestId, String newStatus,
                                     TextView statusView, String[] currentStatusRef) {
        db.collection("service_requests")
                .document(requestId)
                .update("status", newStatus)
                .addOnSuccessListener(unused -> {
                    currentStatusRef[0] = newStatus;
                    applyStatusStyle(statusView, newStatus);
                    Toast.makeText(this, "Status updated to: " + newStatus, Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this,
                            "Failed to update status: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
    }
}
