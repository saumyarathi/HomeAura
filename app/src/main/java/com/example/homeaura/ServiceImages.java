package com.example.homeaura;

import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.widget.ImageView;

import java.util.HashMap;
import java.util.Map;

/**
 * ServiceImages — Single, central image resolver for the canonical service
 * catalogue. Used by the customer category cards, the service details screen
 * and the admin list so the SAME service always shows the SAME image.
 *
 * Resolution order (highest priority first):
 *   1. The service's own stored cover image ("coverImageB64", JPEG Base64
 *      written by AdminServiceFormActivity) — used whenever it decodes.
 *   2. The known drawable for a legacy migrated service ("legacy_*" document
 *      IDs written by LegacyServiceMigration) — the exact same artwork the
 *      customer-facing screens used before the catalogue moved to Firestore.
 *   3. A neutral placeholder (soft lavender block). No category-specific
 *      fallback image is ever substituted for a service that has none, so no
 *      service inherits an unrelated picture.
 */
public final class ServiceImages {

    /**
     * Maps each legacy ("legacy_*") document ID written by
     * LegacyServiceMigration to the drawable resource used by the original
     * hardcoded customer-facing card/detail screens.
     */
    private static final Map<String, Integer> LEGACY_DRAWABLES = new HashMap<>();
    static {
        // Cleaning — the same hero/cover images the static cards used
        LEGACY_DRAWABLES.put("legacy_intense_bathroom_cleaning", R.drawable.bathroom_cleaning_1);
        LEGACY_DRAWABLES.put("legacy_dining_table_chairs_cleaning", R.drawable.table_chair_1);
        LEGACY_DRAWABLES.put("legacy_sofa_cleaning",   R.drawable.sofa_cleaning_1);
        LEGACY_DRAWABLES.put("legacy_carpet_cleaning", R.drawable.carpet_cleaning_1);
        // Gardening — the same images the gardening category/detail screens used
        LEGACY_DRAWABLES.put("legacy_plant_care",       R.drawable.photo_plant_care);
        LEGACY_DRAWABLES.put("legacy_pruning_trimming", R.drawable.photo_pruning);
        LEGACY_DRAWABLES.put("legacy_garden_designing", R.drawable.photo_garden_design);
        // Pest Control — the same hero images PestControlDetailActivity uses
        LEGACY_DRAWABLES.put("legacy_cockroach_ant_treatment", R.drawable.pest_cockroach_ant);
        LEGACY_DRAWABLES.put("legacy_termite_treatment",       R.drawable.pest_termite);
        LEGACY_DRAWABLES.put("legacy_mosquito_treatment",      R.drawable.pest_mosquito);
        LEGACY_DRAWABLES.put("legacy_rodent_treatment",        R.drawable.pest_rodent);
    }

    private ServiceImages() {}

    /** True when {@code id} is one of the stable migrated legacy document IDs. */
    public static boolean isLegacyId(String id) {
        return id != null && id.startsWith("legacy_");
    }

    /** Returns the legacy drawable for {@code id}, or null for unknown/non-legacy IDs. */
    public static Integer legacyDrawable(String id) {
        return LEGACY_DRAWABLES.get(id);
    }

    /**
     * Fallback for the original service definitions identified by
     * (category, name) rather than document ID. This covers databases where
     * an older app revision seeded the same original services under
     * auto-generated document IDs: the canonical record for such a service is
     * still one of the ORIGINAL services, so it keeps its original artwork.
     * Precedence-wise this is strictly weaker than the ID mapping above and
     * only ever applies to (category, name) pairs of the original hardcoded
     * catalogue, so admin-created services are unaffected.
     */
    private static final Map<String, Integer> LEGACY_DRAWABLES_BY_NAME = new HashMap<>();
    static {
        putByName(LEGACY_DRAWABLES_BY_NAME, "Cleaning",
                "Intense Bathroom Cleaning", R.drawable.bathroom_cleaning_1);
        putByName(LEGACY_DRAWABLES_BY_NAME, "Cleaning",
                "Dining Table & Chairs Cleaning", R.drawable.table_chair_1);
        putByName(LEGACY_DRAWABLES_BY_NAME, "Cleaning",
                "Sofa Cleaning", R.drawable.sofa_cleaning_1);
        putByName(LEGACY_DRAWABLES_BY_NAME, "Cleaning",
                "Carpet Cleaning", R.drawable.carpet_cleaning_1);
        putByName(LEGACY_DRAWABLES_BY_NAME, "Gardening",
                "Plant Care", R.drawable.photo_plant_care);
        putByName(LEGACY_DRAWABLES_BY_NAME, "Gardening",
                "Pruning & Trimming", R.drawable.photo_pruning);
        putByName(LEGACY_DRAWABLES_BY_NAME, "Gardening",
                "Garden Designing", R.drawable.photo_garden_design);
        putByName(LEGACY_DRAWABLES_BY_NAME, "Pest Control",
                "Cockroach and Ant Treatment", R.drawable.pest_cockroach_ant);
        putByName(LEGACY_DRAWABLES_BY_NAME, "Pest Control",
                "Termite Treatment", R.drawable.pest_termite);
        putByName(LEGACY_DRAWABLES_BY_NAME, "Pest Control",
                "Mosquito Treatment", R.drawable.pest_mosquito);
        putByName(LEGACY_DRAWABLES_BY_NAME, "Pest Control",
                "Rodent Treatment", R.drawable.pest_rodent);
    }

    private static void putByName(Map<String, Integer> map, String category,
                                  String name, int drawableRes) {
        map.put(category.toLowerCase() + "|" + name.toLowerCase(), drawableRes);
    }

    /**
     * Resolves the cover image for a service: its own stored image if valid,
     * otherwise the legacy drawable, otherwise null (caller shows placeholder).
     */
    public static Object resolveCover(DynamicService service) {
        if (service == null) return null;

        Bitmap stored = ServiceImageCodec.decode(service.coverImageB64);
        if (stored != null) return stored; // Bitmap

        Integer legacy = service.id == null ? null : LEGACY_DRAWABLES.get(service.id);
        if (legacy == null && service.name != null) {
            legacy = LEGACY_DRAWABLES_BY_NAME.get(
                    DynamicServicesRepository.normalizeCategory(service.category)
                            + "|" + DynamicServicesRepository.normalizeName(service.name));
        }
        if (legacy != null) return legacy; // Integer drawable res
        return null;
    }

    /**
     * Binds the service's cover image into an ImageView, clearing any previous
     * content first (so RecyclerView/LinearLayout recycling can never show a
     * stale image from another service) and falling back to the neutral
     * placeholder when the service genuinely has no valid image.
     */
    public static void bindCover(ImageView iv, DynamicService service) {
        if (iv == null) return;
        iv.setImageDrawable(null);
        iv.setBackgroundResource(0);

        Object resolved = resolveCover(service);
        if (resolved instanceof Bitmap) {
            iv.setImageBitmap((Bitmap) resolved);
            return;
        }
        if (resolved instanceof Integer) {
            iv.setImageResource((Integer) resolved);
            return;
        }
        // Neutral placeholder: soft lavender block, no unrelated artwork.
        GradientDrawable placeholder = new GradientDrawable();
        placeholder.setColor(0xFFEDE9F7);
        placeholder.setCornerRadius(
                iv.getResources().getDisplayMetrics().density * 16f);
        iv.setImageDrawable(placeholder);
    }
}
