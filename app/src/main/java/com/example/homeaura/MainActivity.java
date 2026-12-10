package com.example.homeaura;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

public class MainActivity extends AppCompatActivity {

    private EditText emailEditText;
    private EditText passwordEditText;
    private Button loginButton;
    private TextView signupText;
    private ProgressBar loadingSpinner;
    private ScrollView loginScrollView;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    // Timeout for auto-login Firestore role check (10 seconds)
    private static final long AUTO_LOGIN_TIMEOUT_MS = 10_000;
    private final Handler timeoutHandler = new Handler(Looper.getMainLooper());
    private boolean autoLoginResolved = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        // Firebase
        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Seed the canonical service catalogue (Firestore "services") with the
        // original hardcoded services under their stable "legacy_*" document
        // IDs. Idempotent and safe on every launch: per-document existence
        // checks never overwrite admin edits, and the _meta/legacy_migration_v2
        // sentinel short-circuits once complete. Every device — customer or
        // admin — must run this so the customer category screens (which render
        // the canonical catalogue) always contain the original services.
        LegacyServiceMigration.runIfNeeded(db);

        // Connect XML views
        emailEditText = findViewById(R.id.emailEditText);
        passwordEditText = findViewById(R.id.passwordEditText);
        loginButton = findViewById(R.id.loginButton);
        signupText = findViewById(R.id.signupText);
        loadingSpinner = findViewById(R.id.loadingSpinner);
        loginScrollView = findViewById(R.id.loginScrollView);

        // ALWAYS setup click listeners so the UI is immediately interactive
        setupLoginForm();

        // If a user session exists, try background auto-login with a short 3-second timeout
        if (mAuth.getCurrentUser() != null) {
            CartManager.getInstance().init(this);
            String uid = mAuth.getCurrentUser().getUid();

            if (mAuth.getCurrentUser().getEmail() != null) {
                emailEditText.setText(mAuth.getCurrentUser().getEmail());
            }

            if (loadingSpinner != null) {
                loadingSpinner.setVisibility(View.VISIBLE);
            }

            timeoutHandler.postDelayed(() -> {
                if (!autoLoginResolved && !isFinishing()) {
                    autoLoginResolved = true;
                    if (loadingSpinner != null) {
                        loadingSpinner.setVisibility(View.GONE);
                    }
                    if (loginButton != null) {
                        loginButton.setEnabled(true);
                    }
                }
            }, 3000);

            checkUserRole(uid);
        }
    }

    /** Wires up the login form click listeners. */
    private void setupLoginForm() {
        // Login
        loginButton.setOnClickListener(v -> loginUser());

        // Sign Up
        signupText.setOnClickListener(v -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    SignupActivity.class
            );
            startActivity(intent);
        });
    }

    private void showAutoLoginLoading(boolean loading) {
        if (loadingSpinner != null) {
            loadingSpinner.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
    }

    private void loginUser() {

        String email = emailEditText.getText().toString().trim();
        String password = passwordEditText.getText().toString().trim();

        // Validate email
        if (TextUtils.isEmpty(email)) {
            emailEditText.setError("Enter your email");
            emailEditText.requestFocus();
            return;
        }

        // Validate password
        if (TextUtils.isEmpty(password)) {
            passwordEditText.setError("Enter your password");
            passwordEditText.requestFocus();
            return;
        }

        loginButton.setEnabled(false);

        // Firebase Authentication
        mAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {

                    if (task.isSuccessful()) {

                        String uid = mAuth.getCurrentUser().getUid();

                        // Check user's role in Firestore
                        checkUserRole(uid);

                    } else {

                        loginButton.setEnabled(true);

                        String message = "Login failed";

                        if (task.getException() != null) {
                            message = "Login failed: "
                                    + task.getException().getMessage();
                        }

                        Toast.makeText(
                                MainActivity.this,
                                message,
                                Toast.LENGTH_LONG
                        ).show();
                    }
                });
    }

    private void checkUserRole(String uid) {

        db.collection("users")
                .document(uid)
                .get()
                .addOnCompleteListener(task -> {

                    // Cancel the auto-login timeout — Firestore responded
                    if (!autoLoginResolved) {
                        autoLoginResolved = true;
                        timeoutHandler.removeCallbacksAndMessages(null);
                    }

                    // Hide loading spinner
                    showAutoLoginLoading(false);

                    if (loginButton != null) {
                        loginButton.setEnabled(true);
                    }

                    if (task.isSuccessful()) {

                        if (task.getResult().exists()) {

                            String role = task.getResult()
                                    .getString("role");

                            if (role == null) {
                                role = "user";
                            }

                            if (role.equalsIgnoreCase("admin")) {

                                // ADMIN
                                Toast.makeText(
                                        MainActivity.this,
                                        "Admin login successful",
                                        Toast.LENGTH_SHORT
                                ).show();

                                Intent intent = new Intent(
                                        MainActivity.this,
                                        AdminActivity.class
                                );

                                startActivity(intent);
                                finish();

                            } else {

                                // NORMAL USER
                                Toast.makeText(
                                        MainActivity.this,
                                        "Login successful",
                                        Toast.LENGTH_SHORT
                                ).show();

                                Intent intent = new Intent(
                                        MainActivity.this,
                                        HomeActivity.class
                                );

                                startActivity(intent);
                                finish();
                            }

                        } else {

                            Toast.makeText(
                                    MainActivity.this,
                                    "User profile not found",
                                    Toast.LENGTH_LONG
                            ).show();
                            // Show login form in case called from auto-login path
                            setupLoginForm();
                        }

                    } else {

                        Toast.makeText(
                                MainActivity.this,
                                "Unable to check user role",
                                Toast.LENGTH_LONG
                        ).show();
                        // Show login form in case called from auto-login path
                        setupLoginForm();
                    }
                });
    }
}