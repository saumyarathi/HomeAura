package com.example.homeaura;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AdminActivity — Admin Panel with 3 main sections:
 * 1. Users (List all registered users, details, saved address/locations, joining date)
 * 2. Bookings (Display all bookings in readable 6-column table with full details)
 * 3. Manage Services (Add, edit and manage the service catalogue shown in the user panel)
 * The Complaints section was removed from the admin panel; the complaints data and the
 * user-side complaint flow remain untouched, and FCM registration is kept because the
 * saved admin token is shared infrastructure for push notifications.
 */
public class AdminActivity extends AppCompatActivity {

    private static final int NOTIFICATION_PERMISSION_REQUEST = 2001;

    private TextView adminNameText;
    private TextView tvTotalUsersCount;
    private TextView tvTotalBookingsCount;
    private TextView tvServicesCount;

    private View cardSectionUsers;
    private View cardSectionBookings;
    private View cardSectionServices;
    private Button logoutButton;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // One-time idempotent migration: writes all hardcoded legacy services
        // (Cleaning, Gardening, Pest Control) into the Firestore "services"
        // collection so the admin management list can display, edit, and delete
        // them. Safe to call on every launch — uses stable document IDs and a
        // per-document existence check so admin edits are never overwritten.
        LegacyServiceMigration.runIfNeeded(db);

        if (mAuth.getCurrentUser() == null) {
            goToLogin();
            return;
        }

        adminNameText = findViewById(R.id.adminNameText);
        tvTotalUsersCount = findViewById(R.id.tvTotalUsersCount);
        tvTotalBookingsCount = findViewById(R.id.tvTotalBookingsCount);
        tvServicesCount = findViewById(R.id.tvServicesCount);

        // Draw the dark-purple header behind the status bar and pad the
        // content above the navigation bar so nothing is cut off on any
        // device size (shared with all internal admin screens).
        AdminUi.applyPurpleHeaderInsets(this,
                findViewById(R.id.adminHeader),
                findViewById(R.id.adminContentScroll));

        cardSectionUsers = findViewById(R.id.cardSectionUsers);
        cardSectionBookings = findViewById(R.id.cardSectionBookings);
        cardSectionServices = findViewById(R.id.cardSectionServices);
        logoutButton = findViewById(R.id.logoutButton);

        loadAdminData();
        loadStats();

        // Section 1: Users
        cardSectionUsers.setOnClickListener(v -> {
            Intent intent = new Intent(AdminActivity.this, AdminUsersActivity.class);
            startActivity(intent);
        });

        // Section 2: Bookings
        cardSectionBookings.setOnClickListener(v -> {
            Intent intent = new Intent(AdminActivity.this, AdminBookingsActivity.class);
            startActivity(intent);
        });

        // Section 3: Manage Services
        cardSectionServices.setOnClickListener(v -> {
            Intent intent = new Intent(AdminActivity.this, AdminServicesActivity.class);
            startActivity(intent);
        });

        logoutButton.setOnClickListener(v -> logoutAdmin());

        // Setup FCM Push Notifications for Complaints
        setupFcmNotifications();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadStats();
    }

    private void loadAdminData() {
        String uid = mAuth.getCurrentUser().getUid();

        db.collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        String role = doc.getString("role");
                        if (role == null || !role.equalsIgnoreCase("admin")) {
                            // Unauthorized access attempt by customer
                            Toast.makeText(this, "Access denied: Admin credentials required", Toast.LENGTH_SHORT).show();
                            Intent intent = new Intent(AdminActivity.this, HomeActivity.class);
                            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                            finish();
                            return;
                        }
                        String name = doc.getString("name");
                        adminNameText.setText("Welcome, " + (name != null ? name : "Admin"));
                    } else {
                        adminNameText.setText("Welcome, Admin");
                    }
                })
                .addOnFailureListener(e -> adminNameText.setText("Welcome, Admin"));
    }

    private void loadStats() {
        // Loading state while counts are fetched; "–" is the fallback if a
        // count cannot be loaded. Real Firestore data only — nothing hardcoded.
        tvTotalUsersCount.setText("…");
        tvTotalBookingsCount.setText("…");
        tvServicesCount.setText("…");

        // 1. Registered Users Count
        db.collection("users")
                .whereEqualTo("role", "user")
                .get()
                .addOnSuccessListener(snapshots ->
                        tvTotalUsersCount.setText(String.valueOf(snapshots.size())))
                .addOnFailureListener(e -> tvTotalUsersCount.setText("–"));

        // 2. Bookings Count
        db.collection("orders")
                .get()
                .addOnSuccessListener(snapshots ->
                        tvTotalBookingsCount.setText(String.valueOf(snapshots.size())))
                .addOnFailureListener(e -> tvTotalBookingsCount.setText("–"));

        // 3. Active Services Count — canonical catalogue (one record per
        // service identity), consistent with what customers and the admin
        // management list see, not the raw document count that would count
        // duplicate legacy copies.
        db.collection("services")
                .whereEqualTo("active", true)
                .get()
                .addOnSuccessListener(snapshots -> {
                    List<DynamicService> all = new ArrayList<>();
                    for (com.google.firebase.firestore.QueryDocumentSnapshot doc
                            : snapshots) {
                        all.add(DynamicService.fromSnapshot(doc));
                    }
                    all.removeAll(Collections.singleton(null));
                    tvServicesCount.setText(String.valueOf(
                            DynamicServicesRepository.reconcile(all).size()));
                })
                .addOnFailureListener(e -> tvServicesCount.setText("–"));
    }

    private void setupFcmNotifications() {
        // Request POST_NOTIFICATIONS permission on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                        this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        NOTIFICATION_PERMISSION_REQUEST
                );
            }
        }

        // Subscribe to FCM topic for admin complaints
        FirebaseMessaging.getInstance().subscribeToTopic("admin_complaints")
                .addOnCompleteListener(task -> {
                    // Successfully subscribed to admin_complaints
                });

        // Save admin FCM token to Firestore
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> {
            if (mAuth.getCurrentUser() != null) {
                String uid = mAuth.getCurrentUser().getUid();
                Map<String, Object> tokenData = new HashMap<>();
                tokenData.put("token", token);
                tokenData.put("uid", uid);
                tokenData.put("role", "admin");
                tokenData.put("updatedAt", FieldValue.serverTimestamp());

                db.collection("admin_tokens").document(token)
                        .set(tokenData, SetOptions.merge());
            }
        });
    }

    private void logoutAdmin() {
        mAuth.signOut();
        Toast.makeText(this, "Logged out successfully", Toast.LENGTH_SHORT).show();
        goToLogin();
    }

    private void goToLogin() {
        Intent intent = new Intent(AdminActivity.this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}