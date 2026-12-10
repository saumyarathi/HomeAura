package com.example.homeaura;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * ServiceDetailActivity — Displays details for a selected service.
 * Users can view description, pricing, included items and request or wishlist the service.
 */
public class ServiceDetailActivity extends AppCompatActivity {

    // Service data passed via Intent extras
    private String serviceName;
    private String serviceType;
    private String description;
    private String price;
    private String includes;

    // Views
    private ImageView serviceIcon;
    private TextView serviceNameText;
    private TextView servicePriceText;
    private TextView serviceDescriptionText;
    private TextView serviceIncludesText;
    private Button bookServiceButton;
    private Button wishlistButton;
    private TextView backButton;

    // Firebase
    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    // Wishlist state
    private boolean isInWishlist = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_service_detail);

        // Firebase
        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Ensure user is authenticated
        if (mAuth.getCurrentUser() == null) {
            finish();
            return;
        }

        // Get data from intent
        serviceName = getIntent().getStringExtra("serviceName");
        serviceType = getIntent().getStringExtra("serviceType");
        description = getIntent().getStringExtra("description");
        price = getIntent().getStringExtra("price");
        includes = getIntent().getStringExtra("includes");

        // Bind views
        serviceIcon = findViewById(R.id.serviceIcon);
        serviceNameText = findViewById(R.id.serviceNameText);
        servicePriceText = findViewById(R.id.servicePriceText);
        serviceDescriptionText = findViewById(R.id.serviceDescriptionText);
        serviceIncludesText = findViewById(R.id.serviceIncludesText);
        bookServiceButton = findViewById(R.id.bookServiceButton);
        wishlistButton = findViewById(R.id.wishlistButton);
        backButton = findViewById(R.id.backButton);

        // Populate views
        serviceNameText.setText(serviceName);
        servicePriceText.setText(price);
        serviceDescriptionText.setText(description);
        serviceIncludesText.setText(includes);

        // Set icon based on service type
        if ("gardening".equals(serviceType)) {
            serviceIcon.setImageResource(R.drawable.ic_gardening);
        } else if ("cleaning".equals(serviceType)) {
            serviceIcon.setImageResource(R.drawable.ic_cleaning);
        } else if ("pest_control".equals(serviceType)) {
            serviceIcon.setImageResource(R.drawable.ic_pest_control);
        }

        // Check if already in wishlist
        checkWishlistStatus();

        // Back
        backButton.setOnClickListener(v -> finish());

        // Book service
        bookServiceButton.setOnClickListener(v -> showBookingConfirmation());

        // Wishlist toggle
        wishlistButton.setOnClickListener(v -> toggleWishlist());
    }

    /**
     * Check Firestore to see if this service is already in wishlist.
     */
    private void checkWishlistStatus() {
        String uid = mAuth.getCurrentUser().getUid();

        db.collection("users")
                .document(uid)
                .collection("wishlist")
                .document(serviceType)
                .get()
                .addOnSuccessListener(documentSnapshot -> {
                    isInWishlist = documentSnapshot.exists();
                    updateWishlistButton();
                })
                .addOnFailureListener(e -> {
                    isInWishlist = false;
                    updateWishlistButton();
                });
    }

    /**
     * Update wishlist button text/appearance based on current state.
     */
    private void updateWishlistButton() {
        if (isInWishlist) {
            wishlistButton.setText("♥ Wishlisted");
        } else {
            wishlistButton.setText("♡ Wishlist");
        }
    }

    /**
     * Toggle wishlist state and update Firestore.
     */
    private void toggleWishlist() {
        String uid = mAuth.getCurrentUser().getUid();

        if (isInWishlist) {
            // Remove from wishlist
            db.collection("users")
                    .document(uid)
                    .collection("wishlist")
                    .document(serviceType)
                    .delete()
                    .addOnSuccessListener(unused -> {
                        isInWishlist = false;
                        updateWishlistButton();
                        Toast.makeText(this, "Removed from wishlist", Toast.LENGTH_SHORT).show();
                    })
                    .addOnFailureListener(e -> {
                        Toast.makeText(this, "Failed to update wishlist", Toast.LENGTH_SHORT).show();
                    });
        } else {
            // Add to wishlist
            Map<String, Object> wishlistItem = new HashMap<>();
            wishlistItem.put("serviceType", serviceType);
            wishlistItem.put("serviceName", serviceName);
            wishlistItem.put("price", price);
            wishlistItem.put("addedAt", FieldValue.serverTimestamp());

            db.collection("users")
                    .document(uid)
                    .collection("wishlist")
                    .document(serviceType)
                    .set(wishlistItem)
                    .addOnSuccessListener(unused -> {
                        isInWishlist = true;
                        updateWishlistButton();
                        Toast.makeText(this, serviceName + " added to wishlist!", Toast.LENGTH_SHORT).show();
                    })
                    .addOnFailureListener(e -> {
                        Toast.makeText(this, "Failed to add to wishlist", Toast.LENGTH_SHORT).show();
                    });
        }
    }

    /**
     * Show a confirmation dialog before creating a service request.
     */
    private void showBookingConfirmation() {
        new AlertDialog.Builder(this)
                .setTitle("Confirm Request")
                .setMessage("Do you want to request " + serviceName + " service?")
                .setPositiveButton("Yes, Request", (dialog, which) -> createServiceRequest())
                .setNegativeButton("Cancel", null)
                .show();
    }

    /**
     * Create a service request in Firestore under service_requests collection.
     */
    private void createServiceRequest() {
        String uid = mAuth.getCurrentUser().getUid();

        bookServiceButton.setEnabled(false);
        bookServiceButton.setText("Requesting...");

        // Load user details for the request
        db.collection("users")
                .document(uid)
                .get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists()) {
                        String userName = documentSnapshot.getString("name");
                        String userEmail = documentSnapshot.getString("email");
                        String userPhone = documentSnapshot.getString("phone");

                        // Build address string
                        String address = buildAddress(documentSnapshot);

                        // Create request document
                        Map<String, Object> request = new HashMap<>();
                        request.put("userId", uid);
                        request.put("userName", userName != null ? userName : "");
                        request.put("userEmail", userEmail != null ? userEmail : "");
                        request.put("userPhone", userPhone != null ? userPhone : "");
                        request.put("serviceType", serviceType);
                        request.put("serviceName", serviceName);
                        request.put("address", address);
                        request.put("status", "Pending");
                        request.put("createdAt", FieldValue.serverTimestamp());

                        // Save to Firestore
                        db.collection("service_requests")
                                .add(request)
                                .addOnSuccessListener(documentReference -> {
                                    bookServiceButton.setEnabled(true);
                                    bookServiceButton.setText("Request Service");

                                    Toast.makeText(this,
                                            "Service request created successfully!",
                                            Toast.LENGTH_LONG).show();

                                    // Offer to view requests
                                    showRequestSuccessDialog();
                                })
                                .addOnFailureListener(e -> {
                                    bookServiceButton.setEnabled(true);
                                    bookServiceButton.setText("Request Service");
                                    Toast.makeText(this,
                                            "Failed to create request: " + e.getMessage(),
                                            Toast.LENGTH_LONG).show();
                                });

                    } else {
                        bookServiceButton.setEnabled(true);
                        bookServiceButton.setText("Request Service");
                        Toast.makeText(this, "Unable to load user data", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> {
                    bookServiceButton.setEnabled(true);
                    bookServiceButton.setText("Request Service");
                    Toast.makeText(this, "Unable to load user data", Toast.LENGTH_SHORT).show();
                });
    }

    /**
     * Build address string from Firestore document snapshot.
     */
    private String buildAddress(DocumentSnapshot doc) {
        String house = doc.getString("house");
        String street = doc.getString("street");
        String city = doc.getString("city");
        String state = doc.getString("state");
        String pin = doc.getString("pin");

        StringBuilder sb = new StringBuilder();
        if (house != null && !house.isEmpty()) sb.append(house).append(", ");
        if (street != null && !street.isEmpty()) sb.append(street).append(", ");
        if (city != null && !city.isEmpty()) sb.append(city);
        if (state != null && !state.isEmpty()) sb.append(", ").append(state);
        if (pin != null && !pin.isEmpty()) sb.append(" - ").append(pin);

        return sb.length() > 0 ? sb.toString() : "Address not provided";
    }

    /**
     * Show a dialog after successful request asking if user wants to view their requests.
     */
    private void showRequestSuccessDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Request Sent!")
                .setMessage("Your " + serviceName + " request has been sent. Status: Pending.\n\nWould you like to view your requests?")
                .setPositiveButton("View Requests", (dialog, which) -> {
                    Intent intent = new Intent(this, MyRequestsActivity.class);
                    startActivity(intent);
                })
                .setNegativeButton("Stay Here", null)
                .show();
    }
}
