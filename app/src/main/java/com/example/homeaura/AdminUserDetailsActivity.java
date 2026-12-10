package com.example.homeaura;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * AdminUserDetailsActivity — Comprehensive user details screen for administrators.
 * Shows full name, email, phone, complete saved address (house, street, city, state, pin),
 * permanent address, coordinates (if recorded), joining date & time, user ID, and booking history count.
 */
public class AdminUserDetailsActivity extends AppCompatActivity {

    public static final String EXTRA_USER_ID = "extra_user_id";

    private TextView btnBack;
    private TextView tvDetailUserName;
    private TextView tvDetailUserRole;
    private TextView tvDetailUserId;
    private TextView tvDetailJoiningDate;
    private TextView tvDetailTotalBookings;
    private TextView tvDetailEmail;
    private Button btnEmailUser;
    private TextView tvDetailPhone;
    private Button btnCallUser;
    private TextView tvDetailPermanentAddress;
    private TextView tvDetailHouse;
    private TextView tvDetailStreet;
    private TextView tvDetailCityStatePin;
    private TextView tvDetailCoordinates;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private String targetUserId = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_user_details);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        if (mAuth.getCurrentUser() == null) {
            finish();
            return;
        }

        // Verify admin role
        verifyAdminRole();

        targetUserId = getIntent().getStringExtra(EXTRA_USER_ID);
        if (TextUtils.isEmpty(targetUserId)) {
            Toast.makeText(this, "User ID not provided", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        initViews();
        loadUserDetails(targetUserId);
        loadUserBookingsCount(targetUserId);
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
        tvDetailUserName = findViewById(R.id.tvDetailUserName);
        tvDetailUserRole = findViewById(R.id.tvDetailUserRole);
        tvDetailUserId = findViewById(R.id.tvDetailUserId);
        tvDetailJoiningDate = findViewById(R.id.tvDetailJoiningDate);
        tvDetailTotalBookings = findViewById(R.id.tvDetailTotalBookings);
        tvDetailEmail = findViewById(R.id.tvDetailEmail);
        btnEmailUser = findViewById(R.id.btnEmailUser);
        tvDetailPhone = findViewById(R.id.tvDetailPhone);
        btnCallUser = findViewById(R.id.btnCallUser);
        tvDetailPermanentAddress = findViewById(R.id.tvDetailPermanentAddress);
        tvDetailHouse = findViewById(R.id.tvDetailHouse);
        tvDetailStreet = findViewById(R.id.tvDetailStreet);
        tvDetailCityStatePin = findViewById(R.id.tvDetailCityStatePin);
        tvDetailCoordinates = findViewById(R.id.tvDetailCoordinates);

        btnBack.setOnClickListener(v -> finish());
    }

    private void loadUserDetails(String uid) {
        tvDetailUserId.setText(uid);

        db.collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()) {
                        Toast.makeText(this, "User profile not found", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    populateUserData(doc);
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Failed to load user details: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void populateUserData(DocumentSnapshot doc) {
        String name = doc.getString("name");
        String email = doc.getString("email");
        String phone = doc.getString("phone");
        String role = doc.getString("role");

        String house = doc.getString("house");
        String street = doc.getString("street");
        String city = doc.getString("city");
        String state = doc.getString("state");
        String pin = doc.getString("pin");
        String permanentAddress = doc.getString("permanentAddress");

        Double lat = doc.getDouble("latitude");
        Double lng = doc.getDouble("longitude");

        // Format Name & Role
        tvDetailUserName.setText(!TextUtils.isEmpty(name) ? name : "User");
        tvDetailUserRole.setText("Role: " + (!TextUtils.isEmpty(role) ? role.toUpperCase(Locale.US) : "USER"));

        // Format Email
        final String finalEmail = !TextUtils.isEmpty(email) ? email : "Not available";
        tvDetailEmail.setText(finalEmail);
        btnEmailUser.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(email)) {
                Intent emailIntent = new Intent(Intent.ACTION_SENDTO);
                emailIntent.setData(Uri.parse("mailto:" + email));
                startActivity(Intent.createChooser(emailIntent, "Send Email"));
            } else {
                Toast.makeText(this, "No email address registered", Toast.LENGTH_SHORT).show();
            }
        });

        // Format Phone
        final String finalPhone = !TextUtils.isEmpty(phone) ? phone : "Not provided";
        tvDetailPhone.setText(finalPhone);
        btnCallUser.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(phone)) {
                Intent dialIntent = new Intent(Intent.ACTION_DIAL);
                dialIntent.setData(Uri.parse("tel:" + phone));
                startActivity(dialIntent);
            } else {
                Toast.makeText(this, "No phone number registered", Toast.LENGTH_SHORT).show();
            }
        });

        // Format Joining Date (Strictly show "Not available" for historical accounts without a timestamp)
        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        String joiningFormatted = "Not available";
        if (doc.getTimestamp("createdAt") != null) {
            joiningFormatted = sdf.format(doc.getTimestamp("createdAt").toDate());
        } else if (doc.getTimestamp("signupTimestamp") != null) {
            joiningFormatted = sdf.format(doc.getTimestamp("signupTimestamp").toDate());
        } else if (doc.getDate("createdAt") != null) {
            joiningFormatted = sdf.format(doc.getDate("createdAt"));
        }
        tvDetailJoiningDate.setText(joiningFormatted);

        // Format Saved Address Components
        tvDetailHouse.setText("House / Flat: " + (!TextUtils.isEmpty(house) ? house : "Not specified"));
        tvDetailStreet.setText("Street / Area: " + (!TextUtils.isEmpty(street) ? street : "Not specified"));

        StringBuilder cityStatePinSb = new StringBuilder("City, State - PIN: ");
        boolean hasCityStatePin = false;
        if (!TextUtils.isEmpty(city)) {
            cityStatePinSb.append(city);
            hasCityStatePin = true;
        }
        if (!TextUtils.isEmpty(state)) {
            if (hasCityStatePin) cityStatePinSb.append(", ");
            cityStatePinSb.append(state);
            hasCityStatePin = true;
        }
        if (!TextUtils.isEmpty(pin)) {
            if (hasCityStatePin) cityStatePinSb.append(" - ");
            cityStatePinSb.append(pin);
            hasCityStatePin = true;
        }
        tvDetailCityStatePin.setText(hasCityStatePin ? cityStatePinSb.toString() : "City, State - PIN: Not specified");

        // Format Permanent Address
        if (!TextUtils.isEmpty(permanentAddress)) {
            tvDetailPermanentAddress.setText(permanentAddress);
        } else {
            // Build fallback from components if permanentAddress is not stored directly
            StringBuilder fallback = new StringBuilder();
            if (!TextUtils.isEmpty(house)) fallback.append(house).append(", ");
            if (!TextUtils.isEmpty(street)) fallback.append(street).append(", ");
            if (!TextUtils.isEmpty(city)) fallback.append(city).append(", ");
            if (!TextUtils.isEmpty(state)) fallback.append(state).append(" ");
            if (!TextUtils.isEmpty(pin)) fallback.append("- ").append(pin);
            String fbStr = fallback.toString().trim();
            if (fbStr.endsWith(",")) fbStr = fbStr.substring(0, fbStr.length() - 1);
            tvDetailPermanentAddress.setText(!TextUtils.isEmpty(fbStr) ? fbStr : "Address not provided");
        }

        // Format GPS Coordinates only if genuinely recorded
        if (lat != null && lng != null && (lat != 0.0 || lng != 0.0)) {
            tvDetailCoordinates.setText(String.format(Locale.US, "Latitude: %.6f, Longitude: %.6f", lat, lng));
        } else {
            tvDetailCoordinates.setText("Coordinates not recorded");
        }
    }

    private void loadUserBookingsCount(String uid) {
        db.collection("orders")
                .whereEqualTo("userId", uid)
                .get()
                .addOnSuccessListener(snapshots -> {
                    int count = snapshots != null ? snapshots.size() : 0;
                    tvDetailTotalBookings.setText(count + (count == 1 ? " booking placed" : " bookings placed"));
                })
                .addOnFailureListener(e -> {
                    tvDetailTotalBookings.setText("Unable to load bookings count");
                });
    }
}
