package com.example.homeaura;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * AdminUsersActivity — User management screen listing all registered HomeAura users.
 * Supports real-time search by name, email, or phone.
 * Displays real user count, loading/empty/error states.
 * Tapping a user opens AdminUserDetailsActivity.
 */
public class AdminUsersActivity extends AppCompatActivity {

    private LinearLayout usersContainer;
    private TextView emptyUsersText;
    private TextView tvUsersCount;
    private EditText etSearchUsers;
    private ProgressBar usersProgressBar;
    private TextView backButton;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private final List<DocumentSnapshot> allUserDocs = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_users);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        if (mAuth.getCurrentUser() == null) {
            finish();
            return;
        }

        verifyAdminRole();
        initViews();
        setupSearch();
        loadUsers();

        // Draw the purple header behind the status bar; pad content above nav bar.
        AdminUi.applyPurpleHeaderInsets(this,
                findViewById(R.id.adminHeader),
                findViewById(R.id.usersScroll));
    }

    private void verifyAdminRole() {
        String uid = mAuth.getCurrentUser().getUid();
        db.collection("users").document(uid).get()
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
        usersContainer = findViewById(R.id.usersContainer);
        emptyUsersText = findViewById(R.id.emptyUsersText);
        tvUsersCount = findViewById(R.id.tvUsersCount);
        etSearchUsers = findViewById(R.id.etSearchUsers);
        usersProgressBar = findViewById(R.id.usersProgressBar);
        backButton = findViewById(R.id.backButton);

        backButton.setOnClickListener(v -> finish());
    }

    private void setupSearch() {
        etSearchUsers.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterUsers(s.toString().trim());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void loadUsers() {
        usersProgressBar.setVisibility(View.VISIBLE);
        emptyUsersText.setVisibility(View.GONE);
        usersContainer.removeAllViews();

        db.collection("users")
                .whereEqualTo("role", "user")
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    usersProgressBar.setVisibility(View.GONE);
                    allUserDocs.clear();

                    if (queryDocumentSnapshots == null || queryDocumentSnapshots.isEmpty()) {
                        emptyUsersText.setVisibility(View.VISIBLE);
                        tvUsersCount.setText("0 registered users");
                        return;
                    }

                    allUserDocs.addAll(queryDocumentSnapshots.getDocuments());
                    int total = allUserDocs.size();
                    tvUsersCount.setText(total + (total == 1 ? " registered user" : " registered users"));

                    renderUserCards(allUserDocs);
                })
                .addOnFailureListener(e -> {
                    usersProgressBar.setVisibility(View.GONE);
                    emptyUsersText.setVisibility(View.VISIBLE);
                    emptyUsersText.setText("Unable to load users: " + e.getMessage());
                    tvUsersCount.setText("Error loading users");
                    Toast.makeText(this, "Unable to load users: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void filterUsers(String query) {
        if (TextUtils.isEmpty(query)) {
            renderUserCards(allUserDocs);
            int total = allUserDocs.size();
            tvUsersCount.setText(total + (total == 1 ? " registered user" : " registered users"));
            return;
        }

        String lowerQuery = query.toLowerCase(Locale.getDefault());
        List<DocumentSnapshot> filtered = new ArrayList<>();

        for (DocumentSnapshot doc : allUserDocs) {
            String name = doc.getString("name");
            String email = doc.getString("email");
            String phone = doc.getString("phone");

            boolean matchesName = name != null && name.toLowerCase(Locale.getDefault()).contains(lowerQuery);
            boolean matchesEmail = email != null && email.toLowerCase(Locale.getDefault()).contains(lowerQuery);
            boolean matchesPhone = phone != null && phone.toLowerCase(Locale.getDefault()).contains(lowerQuery);

            if (matchesName || matchesEmail || matchesPhone) {
                filtered.add(doc);
            }
        }

        renderUserCards(filtered);
        tvUsersCount.setText(filtered.size() + " of " + allUserDocs.size() + " users");
    }

    private void renderUserCards(List<DocumentSnapshot> docs) {
        usersContainer.removeAllViews();

        if (docs.isEmpty()) {
            emptyUsersText.setVisibility(View.VISIBLE);
            emptyUsersText.setText("No users matching search criteria.");
            return;
        }

        emptyUsersText.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (DocumentSnapshot doc : docs) {
            View cardView = inflater.inflate(R.layout.item_admin_user, usersContainer, false);

            TextView nameView = cardView.findViewById(R.id.userName);
            TextView emailView = cardView.findViewById(R.id.userEmail);
            TextView phoneView = cardView.findViewById(R.id.userPhone);
            TextView regDateView = cardView.findViewById(R.id.userRegDate);
            TextView cityView = cardView.findViewById(R.id.userCity);

            String name = doc.getString("name");
            String email = doc.getString("email");
            String phone = doc.getString("phone");
            String city = doc.getString("city");
            String state = doc.getString("state");
            String permanentAddress = doc.getString("permanentAddress");

            // Format Registration Date (strictly "Not available" if no timestamp recorded)
            SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
            String regDateFormatted = "Registered: Not available";
            if (doc.getTimestamp("createdAt") != null) {
                regDateFormatted = "Registered: " + sdf.format(doc.getTimestamp("createdAt").toDate());
            } else if (doc.getTimestamp("signupTimestamp") != null) {
                regDateFormatted = "Registered: " + sdf.format(doc.getTimestamp("signupTimestamp").toDate());
            } else if (doc.getDate("createdAt") != null) {
                regDateFormatted = "Registered: " + sdf.format(doc.getDate("createdAt"));
            }

            nameView.setText(!TextUtils.isEmpty(name) ? name : "User");
            emailView.setText(!TextUtils.isEmpty(email) ? email : "No email registered");
            phoneView.setText("Mobile: " + (!TextUtils.isEmpty(phone) ? phone : "Not provided"));
            regDateView.setText(regDateFormatted);

            // Format address / city
            String addressSnippet = "";
            if (!TextUtils.isEmpty(permanentAddress)) {
                addressSnippet = permanentAddress;
            } else {
                if (!TextUtils.isEmpty(city)) addressSnippet = city;
                if (!TextUtils.isEmpty(state)) addressSnippet += (addressSnippet.isEmpty() ? "" : ", ") + state;
            }
            cityView.setText(!addressSnippet.isEmpty() ? addressSnippet : "Location not provided");

            final String uid = doc.getId();

            cardView.setOnClickListener(v -> {
                Intent intent = new Intent(AdminUsersActivity.this, AdminUserDetailsActivity.class);
                intent.putExtra(AdminUserDetailsActivity.EXTRA_USER_ID, uid);
                startActivity(intent);
            });

            usersContainer.addView(cardView);
        }
    }

}
