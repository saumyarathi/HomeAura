package com.example.homeaura;

import android.os.Bundle;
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
import java.util.UUID;

public class BookingConfirmationActivity extends AppCompatActivity {

    private TextView tvServiceName, tvServicePrice, tvUserAddress;
    private Button btnConfirmBooking;

    private String serviceName, serviceCategory, price, userAddress, userName, userEmail, userPhone;
    
    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_booking_confirmation);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        serviceName = getIntent().getStringExtra("serviceName");
        serviceCategory = getIntent().getStringExtra("serviceCategory");
        price = getIntent().getStringExtra("price");

        tvServiceName = findViewById(R.id.tvServiceName);
        tvServicePrice = findViewById(R.id.tvServicePrice);
        tvUserAddress = findViewById(R.id.tvUserAddress);
        btnConfirmBooking = findViewById(R.id.btnConfirmBooking);
        
        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        tvServiceName.setText(serviceName != null ? serviceName : "Unknown Service");
        tvServicePrice.setText(price != null ? price : "Price unavailable");

        loadUserData();

        btnConfirmBooking.setOnClickListener(v -> confirmBooking());
    }

    private void loadUserData() {
        if (mAuth.getCurrentUser() == null) return;
        String uid = mAuth.getCurrentUser().getUid();

        db.collection("users").document(uid).get()
            .addOnSuccessListener(doc -> {
                if (doc.exists()) {
                    userName = doc.getString("name");
                    userEmail = doc.getString("email");
                    userPhone = doc.getString("phone");
                    
                    userAddress = buildAddress(doc);
                    tvUserAddress.setText(userAddress);
                } else {
                    tvUserAddress.setText("Address not found.");
                }
            })
            .addOnFailureListener(e -> tvUserAddress.setText("Failed to load address."));
    }

    private String buildAddress(DocumentSnapshot doc) {
        String house = doc.getString("house");
        String street = doc.getString("street");
        String city = doc.getString("city");
        String state = doc.getString("state");
        String pin = doc.getString("pin");

        StringBuilder sb = new StringBuilder();
        if (house != null && !house.isEmpty()) sb.append(house).append(", ");
        if (street != null && !street.isEmpty()) sb.append(street).append("\n");
        if (city != null && !city.isEmpty()) sb.append(city).append(", ");
        if (state != null && !state.isEmpty()) sb.append(state).append(" - ");
        if (pin != null && !pin.isEmpty()) sb.append(pin);
        
        return sb.toString().trim();
    }

    private void confirmBooking() {
        if (mAuth.getCurrentUser() == null) return;
        String uid = mAuth.getCurrentUser().getUid();

        btnConfirmBooking.setEnabled(false);
        btnConfirmBooking.setText("Processing...");

        String requestId = UUID.randomUUID().toString();

        Map<String, Object> request = new HashMap<>();
        request.put("requestId", requestId);
        request.put("userId", uid);
        request.put("userName", userName != null ? userName : "");
        request.put("userEmail", userEmail != null ? userEmail : "");
        request.put("userPhone", userPhone != null ? userPhone : "");
        request.put("serviceCategory", serviceCategory != null ? serviceCategory : "");
        request.put("serviceName", serviceName != null ? serviceName : "");
        request.put("price", price != null ? price : "");
        request.put("address", userAddress != null ? userAddress : "");
        request.put("status", "Pending");
        request.put("createdAt", FieldValue.serverTimestamp());

        db.collection("service_requests").document(requestId)
            .set(request)
            .addOnSuccessListener(aVoid -> {
                Toast.makeText(this, "Booking Confirmed!", Toast.LENGTH_LONG).show();
                finish();
            })
            .addOnFailureListener(e -> {
                Toast.makeText(this, "Failed to confirm booking: " + e.getMessage(), Toast.LENGTH_LONG).show();
                btnConfirmBooking.setEnabled(true);
                btnConfirmBooking.setText("Confirm Booking");
            });
    }
}
