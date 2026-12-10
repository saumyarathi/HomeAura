package com.example.homeaura;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Patterns;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class SignupActivity extends AppCompatActivity {

    private EditText nameEditText;
    private EditText emailEditText;
    private EditText phoneEditText;
    private EditText passwordEditText;
    private EditText confirmPasswordEditText;

    // Password requirements indicator views
    private TextView tvReqUppercase;
    private TextView tvReqLowercase;
    private TextView tvReqSpecial;
    private TextView tvReqLength;

    // Location selection views
    private View btnSelectLocation;
    private CardView cardPermanentLocation;
    private TextView tvPermanentLocationAddress;

    private EditText houseEditText;
    private EditText streetEditText;
    private EditText cityEditText;
    private AutoCompleteTextView stateEditText;
    private EditText pinEditText;

    // All 28 Indian states and 8 union territories (official names)
    private static final String[] INDIAN_STATES_UTS = {
            "Andhra Pradesh", "Arunachal Pradesh", "Assam", "Bihar", "Chhattisgarh",
            "Goa", "Gujarat", "Haryana", "Himachal Pradesh", "Jharkhand", "Karnataka",
            "Kerala", "Madhya Pradesh", "Maharashtra", "Manipur", "Meghalaya", "Mizoram",
            "Nagaland", "Odisha", "Punjab", "Rajasthan", "Sikkim", "Tamil Nadu",
            "Telangana", "Tripura", "Uttar Pradesh", "Uttarakhand", "West Bengal",
            "Andaman and Nicobar Islands", "Chandigarh",
            "Dadra and Nagar Haveli and Daman and Diu", "Delhi", "Jammu and Kashmir",
            "Ladakh", "Lakshadweep", "Puducherry"
    };

    private Button createAccountButton;
    private TextView loginText;
    private boolean isRegistering = false;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    // Permanent location values from map selection
    private String selectedPermanentAddress = "";
    private double selectedLatitude = 0.0;
    private double selectedLongitude = 0.0;

    private ActivityResultLauncher<Intent> locationLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_signup2);

        // Firebase
        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Register Activity Result Launcher for Location selection
        locationLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Intent data = result.getData();
                        selectedPermanentAddress = data.getStringExtra(SelectLocationActivity.EXTRA_PERMANENT_ADDRESS);
                        if (selectedPermanentAddress == null) selectedPermanentAddress = "";

                        String house = data.getStringExtra(SelectLocationActivity.EXTRA_HOUSE);
                        String street = data.getStringExtra(SelectLocationActivity.EXTRA_STREET);
                        String city = data.getStringExtra(SelectLocationActivity.EXTRA_CITY);
                        String state = data.getStringExtra(SelectLocationActivity.EXTRA_STATE);
                        String pin = data.getStringExtra(SelectLocationActivity.EXTRA_PIN);
                        selectedLatitude = data.getDoubleExtra(SelectLocationActivity.EXTRA_LATITUDE, 0.0);
                        selectedLongitude = data.getDoubleExtra(SelectLocationActivity.EXTRA_LONGITUDE, 0.0);

                        if (house != null && !house.isEmpty()) houseEditText.setText(house);
                        if (street != null && !street.isEmpty()) streetEditText.setText(street);
                        if (city != null && !city.isEmpty()) cityEditText.setText(city);
                        if (state != null && !state.isEmpty()) stateEditText.setText(state);
                        if (pin != null && !pin.isEmpty()) pinEditText.setText(pin);

                        if (!selectedPermanentAddress.isEmpty()) {
                            cardPermanentLocation.setVisibility(View.VISIBLE);
                            tvPermanentLocationAddress.setText(selectedPermanentAddress);
                        }
                    }
                }
        );

        // Find views
        nameEditText = findViewById(R.id.nameEditText);
        emailEditText = findViewById(R.id.emailEditText);
        phoneEditText = findViewById(R.id.phoneEditText);
        passwordEditText = findViewById(R.id.passwordEditText);
        confirmPasswordEditText = findViewById(R.id.confirmPasswordEditText);

        tvReqUppercase = findViewById(R.id.tvReqUppercase);
        tvReqLowercase = findViewById(R.id.tvReqLowercase);
        tvReqSpecial = findViewById(R.id.tvReqSpecial);
        tvReqLength = findViewById(R.id.tvReqLength);

        btnSelectLocation = findViewById(R.id.btnSelectLocation);
        cardPermanentLocation = findViewById(R.id.cardPermanentLocation);
        tvPermanentLocationAddress = findViewById(R.id.tvPermanentLocationAddress);

        houseEditText = findViewById(R.id.houseEditText);
        streetEditText = findViewById(R.id.streetEditText);
        cityEditText = findViewById(R.id.cityEditText);
        stateEditText = findViewById(R.id.stateEditText);
        pinEditText = findViewById(R.id.pinEditText);

        setupStateDropdown();

        createAccountButton = findViewById(R.id.createAccountButton);
        loginText = findViewById(R.id.loginText);

        setupRealTimeValidations();

        // Location selection launcher
        btnSelectLocation.setOnClickListener(v -> {
            Intent intent = new Intent(SignupActivity.this, SelectLocationActivity.class);
            locationLauncher.launch(intent);
        });

        // Create account
        createAccountButton.setOnClickListener(v -> createAccount());

        // Go back to login
        loginText.setOnClickListener(v -> finish());
    }

    /**
     * Attaches real-time validation listeners to input fields
     */
    private void setupRealTimeValidations() {
        // 0. Name and City accept only letters (any script) and spaces —
        // digits and symbols are blocked at the keyboard level, plus the
        // final validation in createAccount() re-checks the whole value.
        InputFilter alphabeticOnly = (source, start, end, dest, dstart, dend) -> {
            String candidate = source.subSequence(start, end).toString();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < candidate.length(); ) {
                int cp = candidate.codePointAt(i);
                if (Character.isLetter(cp) || cp == ' ') {
                    sb.appendCodePoint(cp);
                }
                i += Character.charCount(cp);
            }
            return sb.length() == candidate.length() ? null : sb.toString();
        };
        nameEditText.setFilters(new InputFilter[]{alphabeticOnly});
        cityEditText.setFilters(new InputFilter[]{alphabeticOnly});

        // 1. Email real-time validation
        emailEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                String email = s.toString().trim();
                if (email.isEmpty()) {
                    emailEditText.setError(null);
                } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    emailEditText.setError("Invalid email format (e.g. name@example.com)");
                } else {
                    emailEditText.setError(null);
                }
            }
        });

        // 2. Mobile number real-time validation.
        // Accepts formatting variants (+91, 91, 0 prefixes, spaces, hyphens);
        // the canonical 10-digit form is derived in createAccount().
        phoneEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                String phone = s.toString().trim();
                if (phone.isEmpty()) {
                    phoneEditText.setError(null);
                } else if (PhoneUtils.normalize(phone) == null) {
                    phoneEditText.setError("Enter a valid 10-digit mobile number");
                } else {
                    phoneEditText.setError(null);
                }
            }
        });

        // 3. Password requirements real-time validation
        passwordEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                updatePasswordIndicators(s.toString());
                checkConfirmPassword();
            }
        });

        // 4. Confirm password real-time validation
        confirmPasswordEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                checkConfirmPassword();
            }
        });

        // Initialize password indicators state
        updatePasswordIndicators("");
    }

    private void updatePasswordIndicators(String password) {
        boolean hasUpper = password.matches(".*[A-Z].*");
        boolean hasLower = password.matches(".*[a-z].*");
        boolean hasSpecial = password.matches(".*[!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>\\/?].*");
        boolean hasLength = password.length() >= 6;

        setRequirementStatus(tvReqUppercase, hasUpper, "At least 1 uppercase letter (A-Z)");
        setRequirementStatus(tvReqLowercase, hasLower, "At least 1 lowercase letter (a-z)");
        setRequirementStatus(tvReqSpecial, hasSpecial, "At least 1 special character (!@#$%...)");
        setRequirementStatus(tvReqLength, hasLength, "Minimum 6 characters");
    }

    private void setRequirementStatus(TextView tv, boolean satisfied, String label) {
        if (satisfied) {
            tv.setText("✓ " + label);
            tv.setTextColor(Color.parseColor("#2E7D32")); // Green
        } else {
            tv.setText("✕ " + label);
            tv.setTextColor(Color.parseColor("#756C91")); // Grey/Subtle
        }
    }

    private void checkConfirmPassword() {
        String pass = passwordEditText.getText().toString();
        String confirm = confirmPasswordEditText.getText().toString();
        if (confirm.isEmpty()) {
            confirmPasswordEditText.setError(null);
        } else if (!pass.equals(confirm)) {
            confirmPasswordEditText.setError("Passwords do not match");
        } else {
            confirmPasswordEditText.setError(null);
        }
    }

    /**
     * Wires the state field as a searchable dropdown of all Indian states
     * and union territories. ArrayAdapter's built-in filtering lets the
     * user type to narrow the list; tapping the field shows all options.
     */
    private void setupStateDropdown() {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, INDIAN_STATES_UTS);
        stateEditText.setAdapter(adapter);
        stateEditText.setThreshold(1);
        stateEditText.setOnClickListener(v -> stateEditText.showDropDown());
        stateEditText.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) stateEditText.showDropDown();
        });
    }

    /** Unicode-aware check: letters (any script) and spaces only, non-blank. */
    private static boolean isAlphabeticWithSpaces(String s) {
        if (s == null || s.trim().isEmpty()) return false;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            if (!Character.isLetter(cp) && cp != ' ') return false;
            i += Character.charCount(cp);
        }
        return true;
    }

    /** Returns the canonical spelling of a state/UT name, or null if unknown. */
    private static String findCanonicalState(String entered) {
        if (entered == null) return null;
        String candidate = entered.trim().replaceAll("\\s+", " ");
        for (String official : INDIAN_STATES_UTS) {
            if (official.equalsIgnoreCase(candidate)) return official;
        }
        return null;
    }

    private void createAccount() {

        // Guard against double taps: a registration already in flight must
        // never be started a second time.
        if (isRegistering) return;
        String name = nameEditText.getText().toString().trim();
        String email = emailEditText.getText().toString().trim();
        String phone = phoneEditText.getText().toString().trim();

        String password = passwordEditText.getText().toString();
        String confirmPassword = confirmPasswordEditText.getText().toString();

        String house = houseEditText.getText().toString().trim();
        String street = streetEditText.getText().toString().trim();
        String city = cityEditText.getText().toString().trim();
        String state = stateEditText.getText().toString().trim();
        String pin = pinEditText.getText().toString().trim();

        // Validation
        if (TextUtils.isEmpty(name)) {
            nameEditText.setError("Enter your full name");
            nameEditText.requestFocus();
            return;
        }

        if (!isAlphabeticWithSpaces(name)) {
            nameEditText.setError("Name must contain only alphabetic characters and spaces");
            nameEditText.requestFocus();
            return;
        }

        if (TextUtils.isEmpty(email)) {
            emailEditText.setError("Enter your email");
            emailEditText.requestFocus();
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailEditText.setError("Enter a valid email address");
            emailEditText.requestFocus();
            return;
        }

        // Normalize email consistently: trim + lowercase
        email = email.toLowerCase(Locale.ROOT);

        if (TextUtils.isEmpty(phone)) {
            phoneEditText.setError("Enter your phone number");
            phoneEditText.requestFocus();
            return;
        }

        // Normalize formatting variants ("+91 98765 43210" etc.) to the
        // canonical 10-digit form. Invalid input is rejected BEFORE any
        // account creation happens.
        final String finalPhone = PhoneUtils.normalize(phone);
        if (finalPhone == null) {
            phoneEditText.setError("Enter a valid 10-digit mobile number");
            phoneEditText.requestFocus();
            return;
        }

        if (TextUtils.isEmpty(password)) {
            passwordEditText.setError("Create a password");
            passwordEditText.requestFocus();
            return;
        }

        boolean hasUpper = password.matches(".*[A-Z].*");
        boolean hasLower = password.matches(".*[a-z].*");
        boolean hasSpecial = password.matches(".*[!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>\\/?].*");
        boolean hasLength = password.length() >= 6;

        if (!hasLength || !hasUpper || !hasLower || !hasSpecial) {
            passwordEditText.setError("Password does not meet all required conditions");
            passwordEditText.requestFocus();
            return;
        }

        if (!password.equals(confirmPassword)) {
            confirmPasswordEditText.setError("Passwords do not match");
            confirmPasswordEditText.requestFocus();
            return;
        }

        if (TextUtils.isEmpty(house)) {
            houseEditText.setError("Enter house / flat number");
            houseEditText.requestFocus();
            return;
        }

        if (TextUtils.isEmpty(street)) {
            streetEditText.setError("Enter street / area");
            streetEditText.requestFocus();
            return;
        }

        if (TextUtils.isEmpty(city)) {
            cityEditText.setError("Enter city");
            cityEditText.requestFocus();
            return;
        }

        if (!isAlphabeticWithSpaces(city)) {
            cityEditText.setError("City must contain only alphabetic characters and spaces");
            cityEditText.requestFocus();
            return;
        }

        final String stateCanonical = findCanonicalState(state);
        if (stateCanonical == null) {
            stateEditText.setError("Select a valid state or union territory from the list");
            stateEditText.requestFocus();
            stateEditText.showDropDown();
            return;
        }

        if (TextUtils.isEmpty(pin)) {
            pinEditText.setError("Enter PIN code");
            pinEditText.requestFocus();
            return;
        }

        if (pin.length() != 6) {
            pinEditText.setError("PIN code must contain 6 digits");
            pinEditText.requestFocus();
            return;
        }

        // Disable button while processing
        isRegistering = true;
        createAccountButton.setEnabled(false);
        createAccountButton.setText("CREATING...");

        final String finalEmail = email;
        final String finalName = name;
        final String finalCity = city;

        // Create Firebase Authentication account (Firebase Auth is the
        // authoritative check for email uniqueness)
        mAuth.createUserWithEmailAndPassword(finalEmail, password)
                .addOnCompleteListener(task -> {

                    if (task.isSuccessful()) {

                        String uid = mAuth.getCurrentUser().getUid();

                        // Reserve the phone number transactionally. If another
                        // user already holds the reservation, roll the whole
                        // signup back (delete the just-created auth account).
                        reservePhoneThenSaveProfile(uid, finalPhone, finalEmail, finalName,
                                house, street, finalCity, stateCanonical, pin);

                    } else {

                        isRegistering = false;
                        createAccountButton.setEnabled(true);
                        createAccountButton.setText("CREATE ACCOUNT");

                        Exception e = task.getException();
                        if (e instanceof FirebaseAuthUserCollisionException) {
                            Toast.makeText(SignupActivity.this,
                                    "Email already used. Please log in instead.",
                                    Toast.LENGTH_LONG).show();
                            emailEditText.setError("Email already used");
                            emailEditText.requestFocus();
                        } else {
                            Toast.makeText(SignupActivity.this,
                                    "Registration failed: "
                                            + (e != null ? e.getMessage() : "unknown error"),
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
    }

    /**
     * Transactionally claims the phone reservation (phone_reservations/{phone}).
     * The document ID is the NORMALIZED 10-digit number, so every accepted
     * formatting variant maps to the same reservation.
     * - Reservation free or already ours  → write the user profile.
     * - Reservation held by someone else  → roll back: delete the just-created
     *   auth account and report "Phone number already used".
     * Any other transaction failure (network, contention) also rolls back but
     * with an actionable retry message instead of a false "phone taken".
     * If the reservation rules are not deployed yet (permission denied), the
     * signup degrades gracefully to the pre-existing behavior and the
     * limitation is logged.
     */
    private void reservePhoneThenSaveProfile(String uid, String phone, String email,
                                             String name, String house, String street,
                                             String city, String state, String pin) {
        final String reservationPath = PhoneUtils.reservationId(phone);

        db.runTransaction(transaction -> {
            com.google.firebase.firestore.DocumentSnapshot res =
                    transaction.get(db.collection("phone_reservations").document(reservationPath));
            if (res.exists() && !uid.equals(res.getString("uid"))) {
                throw new FirebaseFirestoreException("PHONE_TAKEN",
                        FirebaseFirestoreException.Code.ABORTED);
            }
            Map<String, Object> reservation = new HashMap<>();
            reservation.put("uid", uid);
            reservation.put("email", email);
            reservation.put("phone", phone);
            reservation.put("createdAt", FieldValue.serverTimestamp());
            transaction.set(db.collection("phone_reservations").document(reservationPath), reservation);
            return null;
        }).addOnSuccessListener(unused -> saveUserProfile(uid, phone, email, name,
                house, street, city, state, pin))
          .addOnFailureListener(e -> {
              if (e instanceof FirebaseFirestoreException
                      && ((FirebaseFirestoreException) e).getCode()
                              == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                  // Enforcement backend (rules) not deployed yet — continue
                  // without the reservation but do not break registration.
                  android.util.Log.w("SignupActivity",
                          "phone_reservations rules not deployed; phone uniqueness not enforced");
                  saveUserProfile(uid, phone, email, name, house, street, city, state, pin);
              } else if (e instanceof FirebaseFirestoreException
                      && "PHONE_TAKEN".equals(e.getMessage())) {
                  // The number genuinely belongs to another registered account.
                  rollbackFailedSignup("Phone number already used. Please use a different number.");
              } else {
                  // Network / transient failure — not a uniqueness problem.
                  android.util.Log.w("SignupActivity", "phone reservation failed", e);
                  rollbackFailedSignup("Registration could not be completed. Please check your "
                          + "internet connection and try again.");
              }
          });
    }

    /** Writes the user profile document (existing schema, plus phoneNormalized). */
    private void saveUserProfile(String uid, String phone, String email, String name,
                                 String house, String street, String city, String state, String pin) {
        Map<String, Object> user = new HashMap<>();

        user.put("uid", uid);
        user.put("name", name);
        user.put("email", email);
        user.put("phone", phone);
        // Normalized duplicate of "phone" so future migrations/queries can
        // compare numbers regardless of the format legacy records used.
        user.put("phoneNormalized", phone);

        user.put("house", house);
        user.put("street", street);
        user.put("city", city);
        user.put("state", state);
        user.put("pin", pin);

        // Permanent location handling
        if (selectedPermanentAddress != null && !selectedPermanentAddress.trim().isEmpty()) {
            user.put("permanentAddress", selectedPermanentAddress.trim());
        } else {
            String combined = (house + ", " + street + ", " + city + ", " + state + " - " + pin).trim();
            user.put("permanentAddress", combined);
        }

        if (selectedLatitude != 0.0 || selectedLongitude != 0.0) {
            user.put("latitude", selectedLatitude);
            user.put("longitude", selectedLongitude);
        }

        user.put("role", "user");
        user.put("createdAt", FieldValue.serverTimestamp());
        user.put("signupTimestamp", FieldValue.serverTimestamp());

        db.collection("users")
                .document(uid)
                .set(user)
                .addOnSuccessListener(unused -> {

                    Toast.makeText(SignupActivity.this,
                            "Account created successfully!", Toast.LENGTH_LONG).show();

                    isRegistering = false;
                    finish();
                })
                .addOnFailureListener(e -> {
                    // Profile save failed: release the phone reservation (the
                    // just-created auth account is rolled back below) so the
                    // number is not locked forever. The release can fail if
                    // the updated security rules are not deployed yet — that
                    // is logged and reported to the admin tool, never fatal.
                    db.collection("phone_reservations").document(PhoneUtils.reservationId(phone))
                            .delete()
                            .addOnFailureListener(del ->
                                    android.util.Log.w("SignupActivity",
                                            "Could not release phone reservation", del));
                    Toast.makeText(SignupActivity.this,
                            "Account created, but data could not be saved. Please try again: "
                                    + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                    rollbackFailedSignup(null);
                });
    }

    /**
     * Rolls back a failed signup: signs out and deletes the just-created
     * Firebase Auth account so the user can retry cleanly. The account is
     * brand new (created seconds ago in this flow) and owns no data yet, so
     * deleting it cannot destroy an existing account. If the delete itself
     * fails, the user gets an actionable message instead of a silent orphan.
     */
    private void rollbackFailedSignup(String message) {
        if (message != null) {
            Toast.makeText(SignupActivity.this, message, Toast.LENGTH_LONG).show();
        }
        isRegistering = false;
        createAccountButton.setEnabled(true);
        createAccountButton.setText("CREATE ACCOUNT");

        com.google.firebase.auth.FirebaseUser freshAccount = mAuth.getCurrentUser();
        if (freshAccount != null) {
            freshAccount.delete()
                    .addOnSuccessListener(unused -> mAuth.signOut())
                    .addOnFailureListener(e -> {
                        android.util.Log.w("SignupActivity", "Auth rollback delete failed", e);
                        mAuth.signOut();
                        Toast.makeText(SignupActivity.this,
                                "An incomplete account was left behind for this email. "
                                        + "Please try signing up again; if it is then reported "
                                        + "as already used, try logging in with it instead.",
                                Toast.LENGTH_LONG).show();
                    });
        } else {
            mAuth.signOut();
        }
    }
}