package com.example.homeaura;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * AdminServiceListActivity — Update/Delete Existing Services.
 *
 * Data source & identity:
 *   • The catalogue shown for editing/deleting is the SAME canonical
 *     catalogue customers see (Firestore "services", reconciled by
 *     DynamicServicesRepository). Editing or deleting a record therefore
 *     updates/removes exactly what customers see — no stale or hidden copy
 *     can override it, and no duplicate doc can "re-activate" a deleted
 *     service.
 *   • Legacy services (migrated originals, stable "legacy_*" IDs) resolve
 *     their images via {@link ServiceImages}, so the admin list shows the
 *     same artwork customers see.
 *
 * Reconciliation (safe, non-destructive by default):
 *   • Canonical records — one entry per service, with Edit and Delete.
 *   • Duplicate records — redundant copies of the same service identity
 *     (category + name) that customers never see. Each can be hidden from
 *     every flow ("Deactivate") or hard-deleted after an explicit
 *     confirmation. Nothing is removed automatically.
 *   • Inactive records — deactivated services, listed with a Restore option.
 *
 * Edits open AdminServiceFormActivity with the exact document ID and are
 * saved back to that same document. Past bookings are unaffected: they store
 * their own copy of the service details at checkout.
 */
public class AdminServiceListActivity extends AppCompatActivity {

    private LinearLayout servicesContainer;
    private TextView tvServiceCount;
    private TextView tvEmptyState;
    private ProgressBar servicesProgressBar;
    private TextView tvErrorState;

    private final List<DynamicService> canonical = new ArrayList<>();
    private final List<DynamicService> duplicates = new ArrayList<>();
    private final List<DynamicService> inactive = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_service_list);

        verifyAdminRole();

        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        servicesContainer = findViewById(R.id.servicesContainer);
        tvServiceCount = findViewById(R.id.tvServiceCount);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        servicesProgressBar = findViewById(R.id.servicesProgressBar);
        tvErrorState = findViewById(R.id.tvErrorState);

        AdminUi.applyPurpleHeaderInsets(this,
                findViewById(R.id.adminHeader),
                findViewById(R.id.adminRoot));
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadServices();
    }

    private void verifyAdminRole() {
        if (com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() == null) {
            finish();
            return;
        }
        String uid = com.google.firebase.auth.FirebaseAuth.getInstance()
                .getCurrentUser().getUid();
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    String role = doc.exists() ? doc.getString("role") : null;
                    if (role == null || !role.equalsIgnoreCase("admin")) {
                        Toast.makeText(this, "Access denied: Admin privileges required",
                                Toast.LENGTH_SHORT).show();
                        finish();
                    }
                })
                .addOnFailureListener(e -> finish());
    }

    private void loadServices() {
        servicesProgressBar.setVisibility(View.VISIBLE);
        tvErrorState.setVisibility(View.GONE);
        tvEmptyState.setVisibility(View.GONE);
        servicesContainer.removeAllViews();

        DynamicServicesRepository.loadAllRaw(all -> {
            if (isFinishing()) return;
            servicesProgressBar.setVisibility(View.GONE);

            canonical.clear();
            duplicates.clear();
            inactive.clear();

            List<DynamicService> active = new ArrayList<>();
            for (DynamicService s : all) {
                if (s == null) continue;
                if (!s.active) {
                    inactive.add(s);
                } else {
                    active.add(s);
                }
            }
            canonical.addAll(DynamicServicesRepository.reconcile(active));
            canonical.sort((a, b) -> {
                int byCategory = a.category == null ? 0
                        : a.category.compareToIgnoreCase(
                                b.category == null ? "" : b.category);
                if (byCategory != 0) return byCategory;
                return a.name.compareToIgnoreCase(b.name);
            });
            for (DynamicService s : active) {
                if (s.duplicateOfCanonical) duplicates.add(s);
            }
            duplicates.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
            inactive.sort((a, b) -> a.name == null ? 0 : a.name.compareToIgnoreCase(
                    b.name == null ? "" : b.name));

            render();
        }, this::onLoadFailed);
    }

    private void onLoadFailed(Exception e) {
        if (isFinishing()) return;
        servicesProgressBar.setVisibility(View.GONE);
        servicesContainer.removeAllViews();
        tvServiceCount.setText("0 services");
        String msg = e.getMessage() != null ? e.getMessage() : "Unknown error";
        String errorText;
        if (msg.contains("PERMISSION_DENIED") || msg.contains("permission")) {
            errorText = "Access denied.\n\nFirestore security rules are blocking "
                    + "this read. Ask your project owner to allow authenticated "
                    + "admin reads on the \"services\" collection.\n\nError: " + msg;
        } else {
            errorText = "Couldn't load services.\n" + msg
                    + "\n\nCheck your connection and reopen this screen.";
        }
        tvErrorState.setText(errorText);
        tvErrorState.setVisibility(View.VISIBLE);
    }

    private void render() {
        servicesContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        int totalRecords = canonical.size() + duplicates.size() + inactive.size();
        tvServiceCount.setText(totalRecords + (totalRecords == 1 ? " record" : " records"));
        tvEmptyState.setVisibility(totalRecords == 0 ? View.VISIBLE : View.GONE);

        renderSectionHeading("CATALOGUE — one record per service (what customers see)");

        if (canonical.isEmpty()) {
            servicesContainer.addView(sectionNote(inflater,
                    "No active services yet. Add one from Add New Service."));
        } else {
            for (final DynamicService service : canonical) {
                servicesContainer.addView(serviceRow(inflater, service,
                        /* isDuplicate */ false, /* isInactive */ false));
            }
        }

        if (!duplicates.isEmpty()) {
            renderSectionHeading("DUPLICATE RECORDS — " + duplicates.size()
                    + " redundant copy" + (duplicates.size() == 1 ? "" : "ies")
                    + " of services above (customers never see these)");
            for (DynamicService dup : duplicates) {
                servicesContainer.addView(sectionNote(inflater,
                        "\"" + dup.name + "\" (" + dup.category + ", record ID "
                                + dup.id + ") duplicates the canonical record — safe to "
                                + "deactivate after you confirm its content isn't needed."));
                servicesContainer.addView(serviceRow(inflater, dup, true, false));
            }
        }

        if (!inactive.isEmpty()) {
            renderSectionHeading("INACTIVE — hidden from customer listings");
            for (DynamicService s : inactive) {
                servicesContainer.addView(serviceRow(inflater, s, false, true));
            }
        }
    }

    private void renderSectionHeading(String text) {
        TextView heading = new TextView(this);
        heading.setText(text);
        heading.setTextColor(0xFF5C5670);
        heading.setTextSize(12f);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.setAllCaps(false);
        heading.setPadding(dp(4), dp(14), dp(4), dp(6));
        servicesContainer.addView(heading);
    }

    private TextView sectionNote(LayoutInflater inflater, String text) {
        TextView note = new TextView(this);
        note.setText(text);
        note.setTextColor(0xFF756C91);
        note.setTextSize(12f);
        note.setPadding(dp(4), 0, dp(4), dp(6));
        return note;
    }

    /** Renders one admin row for a catalogue / duplicate / inactive record. */
    private View serviceRow(LayoutInflater inflater, final DynamicService service,
                            boolean isDuplicate, boolean isInactive) {
        View row = inflater.inflate(R.layout.item_admin_service_manage, servicesContainer, false);
        androidx.cardview.widget.CardView card = (androidx.cardview.widget.CardView) row;
        if (isDuplicate) {
            card.setCardBackgroundColor(0xFFFDF6EC); // warm tint for review-needed copies
        } else if (isInactive) {
            card.setCardBackgroundColor(0xFFF2F2F2);
        }

        // Bind cover image through the shared resolver: stored Base64 first,
        // then the legacy drawable for the same service — the exact same
        // image customers see on the category card.
        ImageView ivCover = row.findViewById(R.id.ivAdminServiceCover);
        ServiceImages.bindCover(ivCover, service);

        ((TextView) row.findViewById(R.id.tvAdminServiceName)).setText(service.name);
        String idLine = (service.category == null ? "" : service.category)
                + "  •  ID " + service.id;
        ((TextView) row.findViewById(R.id.tvAdminServiceCategory)).setText(idLine);

        String priceText;
        if (service.options.isEmpty()) {
            priceText = "No pricing set";
        } else if (service.startingPrice() == service.highestPrice()) {
            priceText = String.format(Locale.US, "\u20b9%,d  \u2022  %d option%s",
                    service.startingPrice(),
                    service.options.size(),
                    service.options.size() == 1 ? "" : "s");
        } else {
            priceText = String.format(Locale.US, "\u20b9%,d \u2013 \u20b9%,d  \u2022  %d option%s",
                    service.startingPrice(), service.highestPrice(),
                    service.options.size(),
                    service.options.size() == 1 ? "" : "s");
        }
        ((TextView) row.findViewById(R.id.tvAdminServicePrice)).setText(priceText);

        TextView badge = row.findViewById(R.id.tvInactiveBadge);
        badge.setVisibility((isInactive || isDuplicate) ? View.VISIBLE : View.GONE);
        if (isDuplicate) badge.setText("Duplicate copy — hidden from customers");
        else if (isInactive) badge.setText("Inactive");

        android.widget.Button btnPrimary = row.findViewById(R.id.btnEditService);
        android.widget.Button btnSecondary = row.findViewById(R.id.btnDeleteService);

        if (isInactive) {
            btnPrimary.setText("Restore");
            btnPrimary.setOnClickListener(v -> setActive(service, true, "restored"));
            btnSecondary.setText("Delete permanently");
            btnSecondary.setOnClickListener(v -> confirmDelete(service));
        } else if (isDuplicate) {
            btnPrimary.setText("Deactivate");
            btnPrimary.setOnClickListener(v -> deactivateDuplicate(service));
            btnSecondary.setText("Delete copy");
            btnSecondary.setOnClickListener(v -> confirmDelete(service));
        } else {
            // Edit button → form pre-filled from THIS exact document ID.
            btnPrimary.setOnClickListener(v -> {
                Intent intent = new Intent(this, AdminServiceFormActivity.class);
                intent.putExtra(AdminServiceFormActivity.EXTRA_SERVICE_ID, service.id);
                startActivity(intent);
            });
            btnSecondary.setOnClickListener(v -> confirmDelete(service));
        }
        return row;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // ───────────────────── Actions ────────────────────────────────────────

    /** Hide (never destroy) a duplicate copy so it can never resurface. */
    private void deactivateDuplicate(DynamicService dup) {
        DynamicService canonicalOfDup = findCanonicalFor(dup);
        Map<String, Object> update = new HashMap<>();
        update.put("active", false);
        update.put("markedDuplicateAt", FieldValue.serverTimestamp());
        if (canonicalOfDup != null) update.put("mergedInto", canonicalOfDup.id);

        FirebaseFirestore.getInstance().collection("services")
                .document(dup.id)
                .set(update, SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this,
                            "Duplicate copy hidden. The original record keeps serving customers.",
                            Toast.LENGTH_SHORT).show();
                    loadServices();
                })
                .addOnFailureListener(e -> Toast.makeText(this,
                        "Could not deactivate: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    /** Set the record active/inactive (restore) with an explicit confirm. */
    private void setActive(DynamicService service, boolean active, String verb) {
        Map<String, Object> update = new HashMap<>();
        update.put("active", active);
        update.put("updatedAt", FieldValue.serverTimestamp());
        FirebaseFirestore.getInstance().collection("services")
                .document(service.id)
                .set(update, SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "\"" + service.name + "\" " + verb,
                            Toast.LENGTH_SHORT).show();
                    loadServices();
                })
                .addOnFailureListener(e -> Toast.makeText(this,
                        "Failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private DynamicService findCanonicalFor(DynamicService dup) {
        for (DynamicService s : canonical) {
            if (DynamicServicesRepository.identityKey(s)
                    .equals(DynamicServicesRepository.identityKey(dup))) return s;
        }
        return null;
    }

    /**
     * Delete confirmation that identifies the exact record by name AND ID and
     * warns about remaining same-service copies: deleting the canonical
     * record while an active duplicate exists would let the service
     * "reappear" from that copy, so the dialog offers to hide those too.
     */
    private void confirmDelete(DynamicService service) {
        List<DynamicService> sameServiceCopies = new ArrayList<>();
        boolean deletedIsCanonical = !service.duplicateOfCanonical;
        if (deletedIsCanonical) {
            for (DynamicService s : activeNonCanonical()) {
                if (DynamicServicesRepository.identityKey(s)
                        .equals(DynamicServicesRepository.identityKey(service))) {
                    sameServiceCopies.add(s);
                }
            }
        }

        String message = "Delete the service record \"" + service.name + "\" (ID "
                + service.id + ") from the catalogue?\n\n"
                + "It will be removed from the user panel immediately. Past "
                + "bookings keep their own copy of the service details.\n\n"
                + (sameServiceCopies.isEmpty()
                        ? (deletedIsCanonical
                                ? "Customers currently see THIS record."
                                : "This is a redundant copy; customers never saw it.")
                        : (deletedIsCanonical && !sameServiceCopies.isEmpty()
                                ? "⚠ " + sameServiceCopies.size()
                                        + " duplicate copy/copies of this service still exist. "
                                        + "\"Also remove them\" prevents the service from "
                                        + "reappearing through a duplicate record."
                                : ""));

        new AlertDialog.Builder(this)
                .setTitle("Delete \"" + service.name + "\"?")
                .setMessage(message)
                .setPositiveButton(sameServiceCopies.isEmpty()
                        ? "Delete"
                        : "Delete + remove copies", (dialog, which) -> {
                    deleteRecord(service, () -> {
                        for (DynamicService copy : sameServiceCopies) {
                            deleteRecord(copy, null);
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private List<DynamicService> activeNonCanonical() {
        List<DynamicService> out = new ArrayList<>();
        for (DynamicService s : canonical) out.add(s); // canonical are active
        out.addAll(duplicates);                        // duplicates are active by definition
        return out;
    }

    /** Hard-deletes ONE document by its explicit ID (user-confirmed). */
    private void deleteRecord(DynamicService service, Runnable afterAll) {
        FirebaseFirestore.getInstance()
                .collection("services")
                .document(service.id)
                .delete()
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "\"" + service.name + "\" ("
                            + service.id + ") deleted", Toast.LENGTH_SHORT).show();
                    loadServices();
                    if (afterAll != null) afterAll.run();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this,
                            "Delete failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    if (afterAll != null) afterAll.run();
                });
    }
}
