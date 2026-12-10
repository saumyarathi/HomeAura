package com.example.homeaura;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * MyRequestsActivity — Shows the current user's service requests from Firestore.
 * Each request shows service name, status, address, and date.
 */
public class MyRequestsActivity extends AppCompatActivity {

    private LinearLayout requestsContainer;
    private TextView emptyRequestsText;
    private TextView backButton;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_my_requests);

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

        loadMyRequests();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Refresh on resume in case status was updated
        loadMyRequests();
    }

    /**
     * Query Firestore for requests belonging to current user and display them.
     */
    private void loadMyRequests() {
        String uid = mAuth.getCurrentUser().getUid();

        // Clear existing cards
        requestsContainer.removeAllViews();

        db.collection("service_requests")
                .whereEqualTo("userId", uid)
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
     * Inflate and populate a request card view from a Firestore document.
     */
    private void addRequestCard(QueryDocumentSnapshot doc) {
        View cardView = LayoutInflater.from(this)
                .inflate(R.layout.item_request, requestsContainer, false);

        TextView serviceNameView = cardView.findViewById(R.id.requestServiceName);
        TextView statusView = cardView.findViewById(R.id.requestStatus);
        TextView addressView = cardView.findViewById(R.id.requestAddress);
        TextView dateView = cardView.findViewById(R.id.requestDate);

        String svcName = doc.getString("serviceName");
        String status = doc.getString("status");
        String address = doc.getString("address");

        serviceNameView.setText(svcName != null ? svcName : "Service");
        addressView.setText(address != null ? address : "Address not available");

        // Status with colour coding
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
                default:
                    statusView.setTextColor(0xFF7057D9);
                    break;
            }
        } else {
            statusView.setText("Pending");
        }

        // Date
        com.google.firebase.Timestamp ts = doc.getTimestamp("createdAt");
        if (ts != null) {
            Date date = ts.toDate();
            SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
            dateView.setText("Requested: " + sdf.format(date));
        } else {
            dateView.setText("Date: Not available");
        }

        requestsContainer.addView(cardView);
    }
}
