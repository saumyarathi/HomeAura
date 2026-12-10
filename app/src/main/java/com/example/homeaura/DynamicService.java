package com.example.homeaura;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * DynamicService — A service catalogue entry created from the Admin Panel
 * (Firestore collection "services"). The three supported top-level categories
 * are fixed so dynamic services always land on an existing user-panel screen.
 *
 * Pricing options reuse the existing cart model: every option becomes a
 * selectable card (label + subtitle + price) that is added to CartManager as
 * (serviceName, optionLabel, price) exactly like the hardcoded services.
 *
 * Cover/additional images are stored as JPEG Base64 strings inside the
 * document. Firebase Storage needs the pay-as-you-go Blaze plan for new
 * projects, so Base64-in-Firestore keeps the feature free-tier compatible
 * while remaining persistent for every device.
 */
public class DynamicService {

    public static final String CATEGORY_GARDENING = "Gardening";
    public static final String CATEGORY_CLEANING = "Cleaning";
    public static final String CATEGORY_PEST_CONTROL = "Pest Control";

    public static final String[] SUPPORTED_CATEGORIES = {
            CATEGORY_GARDENING, CATEGORY_CLEANING, CATEGORY_PEST_CONTROL
    };

    public static boolean isSupportedCategory(String category) {
        for (String c : SUPPORTED_CATEGORIES) {
            if (c.equals(category)) return true;
        }
        return false;
    }

    public static class Option {
        public String label;
        public String subtitle;
        public int price;

        public Option() {}

        public Option(String label, String subtitle, int price) {
            this.label = label;
            this.subtitle = subtitle;
            this.price = price;
        }

        /** Cart option label, same convention as the hardcoded service screens. */
        public String cartOptionLabel() {
            if (subtitle == null || subtitle.trim().isEmpty()) return label;
            return label + " " + subtitle.trim();
        }
    }

    public String id;
    public String category;
    public String name;
    public String about;
    public List<String> includedPoints = new ArrayList<>();
    public List<String> processSteps = new ArrayList<>();
    public List<Option> options = new ArrayList<>();
    public String coverImageB64;
    public String additionalImageB64;
    public boolean active = true;
    /** createdAt server timestamp in epoch millis, or 0 when absent. Used as a
     * stable tie-breaker when selecting the canonical record of a service that
     * has duplicate Firestore documents. */
    public long createdAtMillis;
    /** True when this document was identified as a redundant copy of another
     * canonical service record (same category + name). Duplicate records are
     * never shown to customers. */
    public boolean duplicateOfCanonical;

    /** Lowest option price, used for the "Starts at ₹X" label on category cards. */
    public int startingPrice() {
        int min = Integer.MAX_VALUE;
        for (Option o : options) {
            if (o.price < min) min = o.price;
        }
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    /** Highest option price, used by the admin list. */
    public int highestPrice() {
        int max = 0;
        for (Option o : options) {
            if (o.price > max) max = o.price;
        }
        return max;
    }

    @SuppressWarnings({"unchecked", "ConstantConditions"})
    public static DynamicService fromSnapshot(DocumentSnapshot doc) {
        DynamicService s = new DynamicService();
        s.id = doc.getId();
        s.category = doc.getString("category");
        s.name = doc.getString("name");
        s.about = doc.getString("about");

        // createdAt written by LegacyServiceMigration/AdminServiceFormActivity
        // as a server timestamp. Extracted robustly (works on both older
        // Date-based and current Timestamp-based Firestore SDKs).
        Object createdAtObj = doc.get("createdAt");
        if (createdAtObj instanceof com.google.firebase.Timestamp) {
            com.google.firebase.Timestamp ts = (com.google.firebase.Timestamp) createdAtObj;
            s.createdAtMillis = ts.getSeconds() * 1000L + ts.getNanoseconds() / 1_000_000L;
        } else if (createdAtObj instanceof java.util.Date) {
            s.createdAtMillis = ((java.util.Date) createdAtObj).getTime();
        }
        s.coverImageB64 = doc.getString("coverImageB64");
        s.additionalImageB64 = doc.getString("additionalImageB64");
        Boolean isActive = doc.getBoolean("active");
        s.active = isActive == null || isActive;

        List<String> points = (List<String>) doc.get("includedPoints");
        if (points != null) s.includedPoints.addAll(points);

        List<String> steps = (List<String>) doc.get("processSteps");
        if (steps != null) s.processSteps.addAll(steps);

        List<Map<String, Object>> rawOptions =
                (List<Map<String, Object>>) doc.get("options");
        if (rawOptions != null) {
            for (Map<String, Object> raw : rawOptions) {
                if (raw == null) continue;
                String label = raw.get("label") != null ? raw.get("label").toString() : "";
                String subtitle = raw.get("subtitle") != null ? raw.get("subtitle").toString() : "";
                int price = 0;
                Object priceObj = raw.get("price");
                if (priceObj instanceof Number) {
                    price = ((Number) priceObj).intValue();
                }
                if (!label.isEmpty() && price > 0) {
                    s.options.add(new Option(label, subtitle, price));
                }
            }
        }
        return s;
    }

    /** Firestore document representation for save/update (images optional keys). */
    public Map<String, Object> toDocument() {
        Map<String, Object> map = new java.util.HashMap<>();
        map.put("category", category);
        map.put("name", name);
        // Case-insensitive duplicate lookup key (set alongside name on save).
        map.put("nameLower", name == null ? "" : name.toLowerCase());
        map.put("about", about);
        map.put("includedPoints", includedPoints);
        map.put("processSteps", processSteps);
        map.put("active", active);
        List<Map<String, Object>> rawOptions = new ArrayList<>();
        for (Option o : options) {
            Map<String, Object> raw = new java.util.HashMap<>();
            raw.put("label", o.label);
            raw.put("subtitle", o.subtitle);
            raw.put("price", o.price);
            rawOptions.add(raw);
        }
        map.put("options", rawOptions);
        if (coverImageB64 != null) map.put("coverImageB64", coverImageB64);
        if (additionalImageB64 != null) map.put("additionalImageB64", additionalImageB64);
        return map;
    }
}
