package com.example.homeaura;

import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsetsController;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * ProfileActivity — Displays current user profile. Provides buttons for
 * Edit Profile (opens EditProfileActivity) and Logout.
 */
public class ProfileActivity extends AppCompatActivity {

    private TextView profileNameLarge;
    private TextView profileName;
    private TextView profileEmail;
    private TextView profilePhone;
    private TextView profileAddress;
    private TextView editProfileButton;
    private TextView logoutButton;
    private TextView backButton;

    private FirebaseAuth      mAuth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);
        applyPurpleStatusBar();

        mAuth = FirebaseAuth.getInstance();
        db    = FirebaseFirestore.getInstance();

        if (mAuth.getCurrentUser() == null) {
            goToLogin();
            return;
        }

        // Bind views
        profileNameLarge  = findViewById(R.id.profileNameLarge);
        profileName       = findViewById(R.id.profileName);
        profileEmail      = findViewById(R.id.profileEmail);
        profilePhone      = findViewById(R.id.profilePhone);
        profileAddress    = findViewById(R.id.profileAddress);
        editProfileButton = findViewById(R.id.editProfileButton);
        logoutButton      = findViewById(R.id.logoutButton);
        backButton        = findViewById(R.id.backButton);

        backButton.setOnClickListener(v -> finish());

        // Saved Address click → opens SelectLocationActivity to change permanent location
        View cardSavedAddress = findViewById(R.id.cardSavedAddress);
        if (cardSavedAddress != null) {
            cardSavedAddress.setOnClickListener(v ->
                    startActivity(new Intent(this, SelectLocationActivity.class)));
        }

        // Edit profile → opens EditProfileActivity
        editProfileButton.setOnClickListener(v ->
                startActivity(new Intent(this, EditProfileActivity.class)));

        // Logout
        logoutButton.setOnClickListener(v -> logoutUser());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Reload data when returning from EditProfileActivity
        if (mAuth.getCurrentUser() != null) {
            loadProfileData();
        }
    }

    private void loadProfileData() {
        String uid = mAuth.getCurrentUser().getUid();

        db.collection("users")
                .document(uid)
                .get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists()) {
                        String name  = documentSnapshot.getString("name");
                        String email = documentSnapshot.getString("email");
                        String phone = documentSnapshot.getString("phone");

                        profileNameLarge.setText(name  != null ? name  : "User");
                        profileName.setText(name        != null ? name  : "Not available");
                        profileEmail.setText(email      != null ? email : "Not available");
                        profilePhone.setText(phone      != null ? phone : "Not available");
                        profileAddress.setText(buildAddress(documentSnapshot));
                    } else {
                        Toast.makeText(this, "Unable to load user information",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Unable to load profile",
                                Toast.LENGTH_SHORT).show());
    }

    private String buildAddress(DocumentSnapshot doc) {
        String permanentAddress = doc.getString("permanentAddress");
        if (permanentAddress != null && !permanentAddress.trim().isEmpty()) {
            return permanentAddress.trim();
        }

        String house  = doc.getString("house");
        String street = doc.getString("street");
        String city   = doc.getString("city");
        String state  = doc.getString("state");
        String pin    = doc.getString("pin");

        StringBuilder sb = new StringBuilder();
        if (house  != null && !house.isEmpty())  sb.append(house).append("\n");
        if (street != null && !street.isEmpty()) sb.append(street).append("\n");
        if (city   != null && !city.isEmpty())   sb.append(city);
        if (state  != null && !state.isEmpty())  sb.append(", ").append(state);
        if (pin    != null && !pin.isEmpty())    sb.append(" - ").append(pin);

        return sb.length() > 0 ? sb.toString() : "Address not available";
    }

    private void logoutUser() {
        CartManager.getInstance().clear();   // clear cart on logout
        mAuth.signOut();
        Toast.makeText(this, "Logged out successfully", Toast.LENGTH_SHORT).show();
        goToLogin();
    }

    private void goToLogin() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void applyPurpleStatusBar() {
        getWindow().setStatusBarColor(Color.parseColor("#6B4FE0"));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
            }
        } else {
            View decor = getWindow().getDecorView();
            decor.setSystemUiVisibility(decor.getSystemUiVisibility() & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }
}
