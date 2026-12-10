package com.example.homeaura;

import android.content.Context;
import android.graphics.Color;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * ComboWishlistHelper — Shared wishlist support for combo option cards.
 * Uses the exact same Firestore model as the service screens
 * (users/{uid}/wishlist/{docId} with serviceName/optionLabel/serviceType/
 * price/addedAt) and the same docId convention, so combos appear in
 * My Wishlist alongside regular services and toggle with the same
 * optimistic-UI behaviour.
 */
public final class ComboWishlistHelper {

    private ComboWishlistHelper() {
    }

    /** Same docId convention as the service detail screens. */
    public static String docId(String comboName, String optionLabel) {
        return (comboName + "_" + optionLabel).replaceAll("[^a-zA-Z0-9_]", "_");
    }

    public interface LoadCallback {
        void onLoaded(Set<String> docIds);
    }

    /** Loads the user's wishlist doc ids (empty set when signed out or offline). */
    public static void load(final LoadCallback cb) {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() == null) {
            cb.onLoaded(new HashSet<>());
            return;
        }
        FirebaseFirestore.getInstance()
                .collection("users").document(auth.getCurrentUser().getUid())
                .collection("wishlist").get()
                .addOnSuccessListener(snapshots -> {
                    Set<String> ids = new HashSet<>();
                    for (com.google.firebase.firestore.QueryDocumentSnapshot d : snapshots) {
                        ids.add(d.getId());
                    }
                    cb.onLoaded(ids);
                })
                .addOnFailureListener(e -> cb.onLoaded(new HashSet<>()));
    }

    public static void applyUiState(ImageView heart, TextView label, boolean saved) {
        heart.setColorFilter(Color.parseColor(saved ? "#E91E63" : "#BDBDBD"));
        label.setText(saved ? "Wishlisted" : "Add to Wishlist");
    }

    /**
     * Toggles a combo package in the wishlist with optimistic UI updates and
     * rollback on failure, mirroring the service-screen behaviour.
     */
    public static void toggle(Context ctx, String comboName, String optionLabel, String price,
                              boolean currentlySaved, Set<String> savedIds,
                              ImageView heart, TextView label) {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() == null) {
            Toast.makeText(ctx, "Please log in first", Toast.LENGTH_SHORT).show();
            return;
        }

        final String docId = docId(comboName, optionLabel);
        final boolean nowSaved = !currentlySaved;
        applyUiState(heart, label, nowSaved);

        if (nowSaved) {
            savedIds.add(docId);
            Map<String, Object> item = new HashMap<>();
            item.put("serviceName", comboName);
            item.put("optionLabel", optionLabel);
            item.put("serviceType", "combo");
            item.put("price", price);
            item.put("addedAt", FieldValue.serverTimestamp());

            FirebaseFirestore.getInstance().collection("users")
                    .document(auth.getCurrentUser().getUid())
                    .collection("wishlist").document(docId)
                    .set(item)
                    .addOnSuccessListener(aVoid ->
                            Toast.makeText(ctx, "Added to wishlist", Toast.LENGTH_SHORT).show())
                    .addOnFailureListener(e -> {
                        savedIds.remove(docId);
                        applyUiState(heart, label, false);
                        Toast.makeText(ctx, "Failed to add to wishlist", Toast.LENGTH_SHORT).show();
                    });
        } else {
            savedIds.remove(docId);
            FirebaseFirestore.getInstance().collection("users")
                    .document(auth.getCurrentUser().getUid())
                    .collection("wishlist").document(docId)
                    .delete()
                    .addOnSuccessListener(aVoid ->
                            Toast.makeText(ctx, "Removed from wishlist", Toast.LENGTH_SHORT).show())
                    .addOnFailureListener(e -> {
                        savedIds.add(docId);
                        applyUiState(heart, label, true);
                        Toast.makeText(ctx, "Failed to remove from wishlist", Toast.LENGTH_SHORT).show();
                    });
        }
    }
}
