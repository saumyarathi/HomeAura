package com.example.homeaura;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

/**
 * EditProfileActivity — Lets users edit their name, email, phone, and address.
 * Pre-fills existing data from Firestore. Saves only changed fields (merge).
 * Email changes are processed through Firebase Authentication.
 */
public class EditProfileActivity extends AppCompatActivity {

    private EditText etName, etEmail, etPhone, etHouse, etStreet, etCity, etState, etPin;
    private Button   btnSave;
    private TextView tvBack;
    private ProgressBar progressBar;

    private FirebaseAuth      mAuth;
    private FirebaseFirestore db;

    // Current password cached for re-authentication if email changes
    private String currentEmail = "";
    // Normalized phone currently stored on the profile (null if none/invalid)
    private String currentPhone = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit_profile);

        mAuth = FirebaseAuth.getInstance();
        db    = FirebaseFirestore.getInstance();

        if (mAuth.getCurrentUser() == null) {
            finish();
            return;
        }

        // Bind views
        tvBack      = findViewById(R.id.backButton);
        etName      = findViewById(R.id.etName);
        etEmail     = findViewById(R.id.etEmail);
        etPhone     = findViewById(R.id.etPhone);
        etHouse     = findViewById(R.id.etHouse);
        etStreet    = findViewById(R.id.etStreet);
        etCity      = findViewById(R.id.etCity);
        etState     = findViewById(R.id.etState);
        etPin       = findViewById(R.id.etPin);
        btnSave     = findViewById(R.id.btnSaveProfile);
        progressBar = findViewById(R.id.progressBar);

        tvBack.setOnClickListener(v -> finish());

        // Load existing data
        loadProfileData();

        btnSave.setOnClickListener(v -> saveProfile());
    }

    private void loadProfileData() {
        String uid = mAuth.getCurrentUser().getUid();
        progressBar.setVisibility(View.VISIBLE);

        db.collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    progressBar.setVisibility(View.GONE);
                    if (doc.exists()) {
                        setText(etName,   doc.getString("name"));
                        setText(etEmail,  doc.getString("email"));
                        setText(etPhone,  doc.getString("phone"));
                        String storedPhone = PhoneUtils.normalize(doc.getString("phone"));
                        currentPhone = storedPhone != null ? storedPhone : "";
                        setText(etHouse,  doc.getString("house"));
                        setText(etStreet, doc.getString("street"));
                        setText(etCity,   doc.getString("city"));
                        setText(etState,  doc.getString("state"));
                        setText(etPin,    doc.getString("pin"));
                        currentEmail = doc.getString("email") != null
                                ? doc.getString("email") : "";
                    }
                })
                .addOnFailureListener(e -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(this, "Failed to load profile", Toast.LENGTH_SHORT).show();
                });
    }

    private void setText(EditText et, String value) {
        if (value != null) et.setText(value);
    }

    private void saveProfile() {
        String name   = etName.getText().toString().trim();
        String email  = etEmail.getText().toString().trim();
        String phone  = etPhone.getText().toString().trim();
        String house  = etHouse.getText().toString().trim();
        String street = etStreet.getText().toString().trim();
        String city   = etCity.getText().toString().trim();
        String state  = etState.getText().toString().trim();
        String pin    = etPin.getText().toString().trim();

        // Validate
        if (TextUtils.isEmpty(name)) {
            etName.setError("Name is required");
            etName.requestFocus();
            return;
        }
        if (TextUtils.isEmpty(email) || !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Valid email is required");
            etEmail.requestFocus();
            return;
        }
        // Normalize the phone; reject invalid non-empty input before saving.
        final String normalizedPhone = TextUtils.isEmpty(phone) ? "" : PhoneUtils.normalize(phone);
        if (!TextUtils.isEmpty(phone) && normalizedPhone == null) {
            etPhone.setError("Enter a valid 10-digit mobile number");
            etPhone.requestFocus();
            return;
        }
        if (!TextUtils.isEmpty(pin) && pin.length() < 6) {
            etPin.setError("PIN code must be 6 digits");
            etPin.requestFocus();
            return;
        }

        progressBar.setVisibility(View.VISIBLE);
        btnSave.setEnabled(false);

        boolean emailChanged = !email.equalsIgnoreCase(currentEmail);

        if (emailChanged) {
            // Need re-authentication to update email in Firebase Auth
            // Prompt for current password via a simple dialog
            showReAuthDialog(name, email, normalizedPhone, house, street, city, state, pin);
        } else {
            // Just update Firestore
            updateFirestore(name, email, normalizedPhone, house, street, city, state, pin);
        }
    }

    /** Show a simple dialog asking for password to re-authenticate before changing email. */
    private void showReAuthDialog(String name, String email, String phone,
                                   String house, String street, String city,
                                   String state, String pin) {
        progressBar.setVisibility(View.GONE);
        btnSave.setEnabled(true);

        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
        builder.setTitle("Confirm Password");
        builder.setMessage("Please enter your current password to change your email address.");

        final EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("Current password");
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        builder.setView(input);
        ((android.widget.LinearLayout) input.getParent()).setPadding(pad, 0, pad, 0);

        builder.setPositiveButton("Confirm", (dialog, which) -> {
            String password = input.getText().toString().trim();
            if (TextUtils.isEmpty(password)) {
                Toast.makeText(this, "Password required", Toast.LENGTH_SHORT).show();
                return;
            }
            progressBar.setVisibility(View.VISIBLE);
            btnSave.setEnabled(false);
            FirebaseUser user = mAuth.getCurrentUser();
            if (user == null) { finish(); return; }

            AuthCredential credential = EmailAuthProvider.getCredential(currentEmail, password);
            user.reauthenticate(credential)
                    .addOnSuccessListener(aVoid -> user.updateEmail(email)
                            .addOnSuccessListener(aVoid2 ->
                                    updateFirestore(name, email, phone, house, street, city, state, pin))
                            .addOnFailureListener(e -> {
                                progressBar.setVisibility(View.GONE);
                                btnSave.setEnabled(true);
                                Toast.makeText(this, "Email update failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            }))
                    .addOnFailureListener(e -> {
                        progressBar.setVisibility(View.GONE);
                        btnSave.setEnabled(true);
                        Toast.makeText(this, "Wrong password. Please try again.", Toast.LENGTH_SHORT).show();
                    });
        });
        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.dismiss());
        builder.show();
    }

    private void updateFirestore(String name, String email, String phone,
                                  String house, String street, String city,
                                  String state, String pin) {
        String uid = mAuth.getCurrentUser().getUid();

        // Phone is changing to a number this account does not already hold —
        // claim its reservation transactionally before writing the profile so
        // uniqueness is enforced atomically, then release the old number.
        if (!TextUtils.isEmpty(phone) && !phone.equals(currentPhone)) {
            claimPhoneThenUpdate(uid, phone, name, email, house, street, city, state, pin);
            return;
        }
        writeProfileUpdate(uid, phone, name, email, house, street, city, state, pin);
    }

    /** Transactionally claims phone_reservations/{newPhone} for this uid. */
    private void claimPhoneThenUpdate(String uid, String newPhone, String name, String email,
                                      String house, String street, String city,
                                      String state, String pin) {
        db.runTransaction(transaction -> {
            com.google.firebase.firestore.DocumentSnapshot res = transaction.get(
                    db.collection("phone_reservations").document(PhoneUtils.reservationId(newPhone)));
            if (res.exists() && !uid.equals(res.getString("uid"))) {
                throw new com.google.firebase.firestore.FirebaseFirestoreException("PHONE_TAKEN",
                        com.google.firebase.firestore.FirebaseFirestoreException.Code.ABORTED);
            }
            java.util.Map<String, Object> reservation = new HashMap<>();
            reservation.put("uid", uid);
            reservation.put("email", email);
            reservation.put("phone", newPhone);
            reservation.put("createdAt", com.google.firebase.firestore.FieldValue.serverTimestamp());
            transaction.set(db.collection("phone_reservations")
                    .document(PhoneUtils.reservationId(newPhone)), reservation);
            return null;
        }).addOnSuccessListener(unused ->
                writeProfileUpdate(uid, newPhone, name, email, house, street, city, state, pin))
          .addOnFailureListener(e -> {
              progressBar.setVisibility(View.GONE);
              btnSave.setEnabled(true);
              if (e instanceof com.google.firebase.firestore.FirebaseFirestoreException
                      && ((com.google.firebase.firestore.FirebaseFirestoreException) e).getCode()
                              == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                  // Reservation rules not deployed yet — degrade gracefully.
                  android.util.Log.w("EditProfileActivity",
                          "phone_reservations rules not deployed; uniqueness not enforced");
                  writeProfileUpdate(uid, newPhone, name, email, house, street, city, state, pin);
              } else if (e instanceof com.google.firebase.firestore.FirebaseFirestoreException
                      && "PHONE_TAKEN".equals(e.getMessage())) {
                  Toast.makeText(this, "Phone number already used. Please use a different number.",
                          Toast.LENGTH_LONG).show();
              } else {
                  Toast.makeText(this, "Could not verify phone number availability. "
                          + "Please check your connection and try again.", Toast.LENGTH_LONG).show();
              }
          });
    }

    /** Writes the profile fields and releases the previously held number. */
    private void writeProfileUpdate(String uid, String phone, String name, String email,
                                    String house, String street, String city,
                                    String state, String pin) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("name",   name);
        updates.put("email",  email);
        updates.put("phone",  phone);
        if (!TextUtils.isEmpty(phone)) {
            updates.put("phoneNormalized", phone);
        }
        updates.put("house",  house);
        updates.put("street", street);
        updates.put("city",   city);
        updates.put("state",  state);
        updates.put("pin",    pin);

        String permanentAddress = (house + ", " + street + ", " + city + ", " + state + " - " + pin).trim();
        updates.put("permanentAddress", permanentAddress);

        db.collection("users").document(uid)
                .set(updates, SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    // Release the old number's reservation so others can use it.
                    if (!TextUtils.isEmpty(currentPhone) && !currentPhone.equals(phone)) {
                        db.collection("phone_reservations")
                                .document(PhoneUtils.reservationId(currentPhone))
                                .delete()
                                .addOnFailureListener(e -> android.util.Log.w("EditProfileActivity",
                                        "Could not release old phone reservation", e));
                    }
                    progressBar.setVisibility(View.GONE);
                    btnSave.setEnabled(true);
                    Toast.makeText(this, "Profile updated successfully", Toast.LENGTH_SHORT).show();
                    finish(); // go back to ProfileActivity which will reload
                })
                .addOnFailureListener(e -> {
                    progressBar.setVisibility(View.GONE);
                    btnSave.setEnabled(true);
                    Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }
}
