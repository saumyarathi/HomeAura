package com.example.homeaura;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * DynamicServicesRepository — The ONE canonical source for the service
 * catalogue: the Firestore "services" collection. Customer category screens,
 * the service details screen, the cart/booking flow and the admin panel all
 * read from here, so a service can exist exactly once and every edit or
 * delete applies to the same record everywhere.
 *
 * Identity & duplication policy
 * ─────────────────────────────
 * A service record's identity key is  (normalized category, normalized name).
 * Older app revisions could write the same hardcoded service into "services"
 * more than once with auto-generated document IDs, so duplicate documents
 * exist in the wild. {@link #reconcile(List)} picks exactly ONE canonical
 * record per identity key instead of deleting anything:
 *
 *   1. A stable {@code legacy_*} document (written by LegacyServiceMigration)
 *      always wins — it is the migrated original with serving intent.
 *   2. Otherwise the oldest record (by createdAt, then document ID) wins,
 *      because customer-facing screens have historically shown it.
 *
 * Non-canonical duplicates are flagged ({@code duplicateOfCanonical}) and
 * NEVER rendered for customers. They are surfaced in the admin panel's
 * "duplicate records" section so the owner can review/deactivate them; the
 * original documents are preserved until then (no destructive action).
 */
public final class DynamicServicesRepository {

    public interface ServicesCallback {
        void onLoaded(List<DynamicService> services);
    }

    /** Result of loading one full category. */
    public static class CategoryResult {
        /** Canonical, active, customer-facing services of this category. */
        public final List<DynamicService> services;
        /** Redundant duplicate copies found in this category (not shown to customers). */
        public final List<DynamicService> duplicates;

        CategoryResult(List<DynamicService> services, List<DynamicService> duplicates) {
            this.services = services;
            this.duplicates = duplicates;
        }
    }

    public interface CategoryCallback {
        void onLoaded(CategoryResult result);
    }

    private DynamicServicesRepository() {}

    /** Normalized category value used for comparisons and identity checks. */
    public static String normalizeCategory(@Nullable String category) {
        return category == null ? "" : category.trim().toLowerCase();
    }

    /** Normalized service name used for comparisons and identity checks. */
    public static String normalizeName(@Nullable String name) {
        return name == null ? "" : name.trim().toLowerCase();
    }

    /** Stable identity key of a service record. */
    public static String identityKey(@Nullable DynamicService s) {
        if (s == null) return "|";
        return normalizeCategory(s.category) + "|" + normalizeName(s.name);
    }

    /**
     * Picks the canonical record among Same-identity documents.
     * legacy_* migration documents win; otherwise the oldest createdAt wins
     * (ties broken by document ID for absolute stability).
     */
    public static DynamicService pickCanonical(List<DynamicService> sameIdentity) {
        DynamicService best = null;
        for (DynamicService s : sameIdentity) {
            if (s == null) continue;
            if (best == null || betterCanonical(s, best)) best = s;
        }
        return best;
    }

    private static boolean betterCanonical(DynamicService candidate, DynamicService currentBest) {
        boolean candLegacy = ServiceImages.isLegacyId(candidate.id);
        boolean bestLegacy = ServiceImages.isLegacyId(currentBest.id);
        if (candLegacy != bestLegacy) return candLegacy; // legacy beats non-legacy
        if (candidate.createdAtMillis != currentBest.createdAtMillis) {
            return candidate.createdAtMillis < currentBest.createdAtMillis; // older first
        }
        String candId = candidate.id == null ? "" : candidate.id;
        String bestId = currentBest.id == null ? "" : currentBest.id;
        return candId.compareTo(bestId) < 0; // stable final tie-break by ID
    }

    /**
     * Reconciles an arbitrary set of records into the canonical catalogue:
     * exactly one record per identity key, everything else flagged as
     * {@code duplicateOfCanonical}. Does NOT mutate Firestore in any way.
     */
    public static List<DynamicService> reconcile(List<DynamicService> all) {
        Map<String, List<DynamicService>> byIdentity = new HashMap<>();
        for (DynamicService s : all) {
            if (s == null || !s.active) continue;
            if (s.name == null || s.name.trim().isEmpty()) continue;
            byIdentity.computeIfAbsent(identityKey(s), k -> new ArrayList<>()).add(s);
        }

        List<DynamicService> canonical = new ArrayList<>();
        for (List<DynamicService> group : byIdentity.values()) {
            DynamicService best = pickCanonical(group);
            for (DynamicService s : group) {
                if (s == best) canonical.add(s);
                else s.duplicateOfCanonical = true;
            }
        }
        canonical.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return canonical;
    }

    /**
     * Loads the canonical customer-facing services of ONE category plus the
     * duplicate records detected in that category. Only active documents are
     * considered; legacy permission for the admin panel uses the full load.
     */
    public static void loadCatalog(@NonNull String category,
                                   @NonNull CategoryCallback callback) {
        FirebaseFirestore.getInstance()
                .collection("services")
                .whereEqualTo("category", category)
                .get()
                .addOnSuccessListener(snap -> {
                    List<DynamicService> all = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : snap) {
                        DynamicService s = DynamicService.fromSnapshot(doc);
                        if (!s.active) continue;
                        if (s.name == null || s.name.trim().isEmpty()) continue;
                        if (s.options.isEmpty()) continue;
                        all.add(s);
                    }
                    List<DynamicService> canonical = reconcile(all);

                    List<DynamicService> duplicates = new ArrayList<>();
                    for (DynamicService s : all) {
                        if (s.duplicateOfCanonical) duplicates.add(s);
                    }
                    duplicates.sort((a, b) -> a.name.compareToIgnoreCase(b.name));

                    callback.onLoaded(new CategoryResult(canonical, duplicates));
                })
                .addOnFailureListener(e -> callback.onLoaded(
                        new CategoryResult(new ArrayList<>(), new ArrayList<>())));
    }

    /**
     * Loads the whole collection for admin purposes (includes inactive and
     * all documents); the caller applies {@link #reconcile(List)} if needed.
     */
    public static void loadAllRaw(@NonNull ServicesCallback callback,
                                  @Nullable LoadFailureCallback failureCallback) {
        FirebaseFirestore.getInstance()
                .collection("services")
                .get()
                .addOnSuccessListener(snap -> {
                    List<DynamicService> result = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : snap) {
                        result.add(DynamicService.fromSnapshot(doc));
                    }
                    callback.onLoaded(result);
                })
                .addOnFailureListener(e -> {
                    if (failureCallback != null) failureCallback.onFailure(e);
                    else callback.onLoaded(new ArrayList<>());
                });
    }

    /** Failure hook for admin loads that must surface Firestore errors. */
    public interface LoadFailureCallback {
        void onFailure(Exception e);
    }

    /** Single service by document id (used by the detail screen and the edit form). */
    public static void loadById(@NonNull String serviceId,
                                @NonNull ServicesCallback callback) {
        FirebaseFirestore.getInstance()
                .collection("services")
                .document(serviceId)
                .get()
                .addOnSuccessListener(doc -> {
                    List<DynamicService> result = new ArrayList<>();
                    if (doc.exists()) {
                        result.add(DynamicService.fromSnapshot(doc));
                    }
                    callback.onLoaded(result);
                })
                .addOnFailureListener(e -> callback.onLoaded(new ArrayList<>()));
    }
}
