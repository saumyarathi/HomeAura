package com.example.homeaura;

import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowInsetsController;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.Source;

/**
 * WishlistActivity — Shows services the user has saved to their wishlist.
 * Displays service name on line 1 and option label on line 2.
 * Data stored in Firestore: users/{uid}/wishlist/{docId}
 *
 * Key design decision: always fetch from SERVER (not cache) to avoid
 * the Firestore cache firing the success callback a second time, which
 * caused duplicate cards to appear.
 * loadWishlist() is called ONLY from onResume (Android guarantees onResume
 * fires once after onCreate, so no double-load).
 */
public class WishlistActivity extends AppCompatActivity {

    private LinearLayout wishlistContainer;
    private View         emptyWishlistLayout;
    private TextView     emptyWishlistText;

    private FirebaseAuth      mAuth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_wishlist);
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

        mAuth = FirebaseAuth.getInstance();
        db    = FirebaseFirestore.getInstance();

        if (mAuth.getCurrentUser() == null) {
            finish();
            return;
        }

        // Back button
        View backButton = findViewById(R.id.backButton);
        if (backButton != null) backButton.setOnClickListener(v -> finish());

        wishlistContainer = findViewById(R.id.wishlistContainer);
        emptyWishlistLayout = findViewById(R.id.emptyWishlistLayout);
        emptyWishlistText = findViewById(R.id.emptyWishlistText);

        View exploreButton = findViewById(R.id.btnExploreServices);
        if (exploreButton != null) {
            exploreButton.setOnClickListener(v -> {
                Intent intent = new Intent(this, HomeActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                finish();
            });
        }

        // NOTE: Do NOT call loadWishlist() here.
        // onResume is always called right after onCreate — it will load data.
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadWishlist();
    }

    /**
     * Fetches wishlist from Firestore SERVER only (bypasses local cache).
     * Clears and rebuilds the UI inside the success callback so it only
     * runs once per fetch, eliminating the cache+network double-callback bug.
     */
    private void loadWishlist() {
        if (mAuth.getCurrentUser() == null) return;
        String uid = mAuth.getCurrentUser().getUid();

        // Force network fetch — skip local Firestore cache
        db.collection("users")
                .document(uid)
                .collection("wishlist")
                .get(Source.SERVER)
                .addOnSuccessListener(snapshots -> {
                    // Clear inside callback — guarantees one clear per one result set
                    wishlistContainer.removeAllViews();

                    if (snapshots.isEmpty()) {
                        showEmptyWishlist(true);
                        return;
                    }
                    showEmptyWishlist(false);

                    java.util.Set<String> seenDocIds = new java.util.HashSet<>();
                    for (QueryDocumentSnapshot doc : snapshots) {
                        String docId = doc.getId();
                        if (seenDocIds.contains(docId)) {
                            continue; // Prevent any duplicate card from rendering
                        }
                        seenDocIds.add(docId);
                        addWishlistCard(doc);
                    }
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Unable to load wishlist", Toast.LENGTH_SHORT).show());
    }

    private void showEmptyWishlist(boolean empty) {
        if (emptyWishlistLayout != null) {
            emptyWishlistLayout.setVisibility(empty ? View.VISIBLE : View.GONE);
        }
        if (emptyWishlistText != null) {
            emptyWishlistText.setVisibility(empty ? View.VISIBLE : View.GONE);
        }
    }

    private void addWishlistCard(QueryDocumentSnapshot doc) {
        String serviceName = doc.getString("serviceName");
        String optionLabel = doc.getString("optionLabel");
        String price       = doc.getString("price");
        String docId       = doc.getId();

        View card = LayoutInflater.from(this)
                .inflate(R.layout.item_wishlist, wishlistContainer, false);

        TextView  tvName    = card.findViewById(R.id.tvWishlistServiceName);
        TextView  tvOption  = card.findViewById(R.id.tvWishlistOptionLabel);
        TextView  tvPrice   = card.findViewById(R.id.tvWishlistPrice);
        ImageView btnRemove = card.findViewById(R.id.btnRemoveWishlist);

        tvName.setText(serviceName != null ? serviceName : "Service");
        if (optionLabel == null || optionLabel.trim().isEmpty()) {
            tvOption.setVisibility(View.GONE);
        } else {
            tvOption.setVisibility(View.VISIBLE);
            tvOption.setText(optionLabel);
        }
        if (price == null || price.trim().isEmpty()) {
            tvPrice.setVisibility(View.GONE);
        } else {
            tvPrice.setVisibility(View.VISIBLE);
            tvPrice.setText(price);
        }

        btnRemove.setOnClickListener(v -> removeFromWishlist(docId, card));

        card.setOnClickListener(v -> {
            if (serviceName == null) return;
            if (serviceName.contains("Sofa + Carpet Combo")) {
                startActivity(new Intent(this, ComboDetailActivity.class));
            } else if (serviceName.contains("Bathroom + Kitchen Combo")) {
                startActivity(new Intent(this, BathroomKitchenComboActivity.class));
            } else if (serviceName.contains("Complete Home Care Combo")) {
                startActivity(new Intent(this, CompleteHomeCareComboActivity.class));
            } else if (serviceName.contains("Cockroach")) {
                Intent intent = new Intent(this, PestControlDetailActivity.class);
                intent.putExtra(PestControlDetailActivity.EXTRA_SERVICE_TYPE, PestControlDetailActivity.TYPE_COCKROACH_ANT);
                startActivity(intent);
            } else if (serviceName.contains("Termite")) {
                Intent intent = new Intent(this, PestControlDetailActivity.class);
                intent.putExtra(PestControlDetailActivity.EXTRA_SERVICE_TYPE, PestControlDetailActivity.TYPE_TERMITE);
                startActivity(intent);
            } else if (serviceName.contains("Mosquito")) {
                Intent intent = new Intent(this, PestControlDetailActivity.class);
                intent.putExtra(PestControlDetailActivity.EXTRA_SERVICE_TYPE, PestControlDetailActivity.TYPE_MOSQUITO);
                startActivity(intent);
            } else if (serviceName.contains("Rodent")) {
                Intent intent = new Intent(this, PestControlDetailActivity.class);
                intent.putExtra(PestControlDetailActivity.EXTRA_SERVICE_TYPE, PestControlDetailActivity.TYPE_RODENT);
                startActivity(intent);
            } else if (serviceName.contains("Bathroom")) {
                startActivity(new Intent(this, BathroomCleaningDetailActivity.class));
            } else if (serviceName.contains("Sofa")) {
                startActivity(new Intent(this, SofaCleaningDetailActivity.class));
            } else if (serviceName.contains("Carpet")) {
                startActivity(new Intent(this, CarpetCleaningDetailActivity.class));
            } else if (serviceName.contains("Dining")) {
                startActivity(new Intent(this, DiningTableDetailActivity.class));
            } else if (serviceName.contains("Plant Care")) {
                startActivity(new Intent(this, GardeningDetailActivity.class)
                        .putExtra(GardeningDetailActivity.EXTRA_SERVICE_TYPE, GardeningDetailActivity.TYPE_PLANT_CARE));
            } else if (serviceName.contains("Pruning")) {
                startActivity(new Intent(this, GardeningDetailActivity.class)
                        .putExtra(GardeningDetailActivity.EXTRA_SERVICE_TYPE, GardeningDetailActivity.TYPE_PRUNING_TRIMMING));
            } else if (serviceName.contains("Garden Designing")) {
                startActivity(new Intent(this, GardeningDetailActivity.class)
                        .putExtra(GardeningDetailActivity.EXTRA_SERVICE_TYPE, GardeningDetailActivity.TYPE_GARDEN_DESIGNING));
            }
        });

        wishlistContainer.addView(card);
    }

    private void removeFromWishlist(String docId, View cardView) {
        if (mAuth.getCurrentUser() == null) return;
        String uid = mAuth.getCurrentUser().getUid();

        db.collection("users")
                .document(uid)
                .collection("wishlist")
                .document(docId)
                .delete()
                .addOnSuccessListener(aVoid -> {
                    wishlistContainer.removeView(cardView);
                    if (wishlistContainer.getChildCount() == 0) {
                        showEmptyWishlist(true);
                    }
                    Toast.makeText(this, "Removed from wishlist", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Failed to remove", Toast.LENGTH_SHORT).show());
    }
}
