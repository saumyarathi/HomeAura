package com.example.homeaura;

import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * LegacyServiceMigration — One-time idempotent migration that writes all
 * hardcoded HomeAura services into the Firestore "services" collection so
 * that the admin management list can display, edit, and delete them.
 *
 * Each service uses a stable document ID ("legacy_*") so the migration is
 * safe to re-run: a per-document existence check ensures that if the admin
 * later edits a service via AdminServiceFormActivity the edits are preserved
 * and never overwritten on the next app launch.
 *
 * Customer-facing screens render these migrated records from the single
 * canonical catalogue (see DynamicServicesRepository) alongside admin-created
 * services, so the admin's edits and deletions always affect exactly what
 * customers see. The original hardcoded detail activities (GardeningDetail-
 * Activity, PestControlDetailActivity, etc.) remain in the project for the
 * Home search deep-links and are not part of the category listings.
 */
public final class LegacyServiceMigration {

    private LegacyServiceMigration() {}

    /**
     * Runs the migration asynchronously. Safe to call every app start.
     * A _meta sentinel prevents redundant batch writes on subsequent
     * launches; individual per-document checks provide a second safety net.
     *
     * Sentinel version history:
     *  • v1 — an earlier app revision seeded the catalogue with documents
     *    that ended up as duplicates of the hardcoded screens (auto IDs).
     *  • v2 — current revision: every original service is written with a
     *    stable "legacy_*" document ID so it exists exactly once and can be
     *    edited/deleted by the admin while remaining the SAME record that
     *    customer screens display.
     */
    public static void runIfNeeded(FirebaseFirestore db) {
        db.collection("_meta").document("legacy_migration_v2")
                .get()
                .addOnSuccessListener(snap -> {
                    if (!snap.exists()) {
                        writeLegacyServices(db);
                    }
                })
                .addOnFailureListener(e -> {
                    // If the meta check fails (e.g. offline first launch),
                    // attempt the individual writes anyway — each uses an
                    // existence check so it is always safe to call.
                    writeLegacyServices(db);
                });
    }

    private static void writeLegacyServices(FirebaseFirestore db) {
        List<Map.Entry<String, Map<String, Object>>> services = buildServiceList();
        final int[] remaining = {services.size()};

        for (Map.Entry<String, Map<String, Object>> entry : services) {
            final String docId = entry.getKey();
            final Map<String, Object> data = entry.getValue();

            db.collection("services").document(docId)
                    .get()
                    .addOnSuccessListener(existing -> {
                        if (!existing.exists()) {
                            data.put("createdAt", FieldValue.serverTimestamp());
                            db.collection("services").document(docId)
                                    .set(data)
                                    .addOnSuccessListener(v  -> done(db, remaining))
                                    .addOnFailureListener(e  -> done(db, remaining));
                        } else {
                            done(db, remaining);
                        }
                    })
                    .addOnFailureListener(e -> done(db, remaining));
        }
    }

    private static synchronized void done(FirebaseFirestore db, int[] remaining) {
        remaining[0]--;
        if (remaining[0] <= 0) {
            Map<String, Object> meta = new HashMap<>();
            meta.put("completedAt", FieldValue.serverTimestamp());
            db.collection("_meta").document("legacy_migration_v2")
                    .set(meta, SetOptions.merge());
        }
    }

    // ───────────────────── Service catalogue ──────────────────────────────

    private static List<Map.Entry<String, Map<String, Object>>> buildServiceList() {
        List<Map.Entry<String, Map<String, Object>>> list = new ArrayList<>();

        // ── Cleaning ───────────────────────────────────────────────────────

        list.add(e("legacy_intense_bathroom_cleaning", svc(
                "Cleaning",
                "Intense Bathroom Cleaning",
                "Complete removal of hard water stains and deep cleaning of all bathroom "
                        + "fixtures using professional-grade equipment.",
                asList(
                        "Hard water stain removal: From tiles, glass, and fixtures",
                        "Toilet deep cleaning: Including bowl, seat, and cistern",
                        "Tap and fitting descaling: Removes limescale buildup",
                        "Floor scrubbing: Grout lines and corners cleaned",
                        "Exhaust fan and mirror cleaning: Streak-free finish"),
                asList(
                        "Pre-treatment: Apply descaling solution to stained surfaces.",
                        "Scrub: Agitate tiles, grout, and fixtures with professional tools.",
                        "Rinse: Flush surfaces with clean water.",
                        "Polish: Buff fixtures and mirrors to a streak-free shine.",
                        "Inspect: Final walkthrough with the customer."),
                asList(
                        opt("1 Bathroom",  "", 550),
                        opt("2 Bathrooms", "", 950),
                        opt("3 Bathrooms", "", 1350))
        )));

        list.add(e("legacy_dining_table_chairs_cleaning", svc(
                "Cleaning",
                "Dining Table & Chairs Cleaning",
                "Dusting and wet wiping of all dining table surfaces and wet shampooing "
                        + "of cushioned fabric chairs to remove tough stains.",
                asList(
                        "Table surface cleaning: Removes dust, grease, and stains",
                        "Chair fabric shampooing: Deep-cleans cushioned surfaces",
                        "Leg and underside cleaning: No surface left untouched",
                        "Stain treatment: Pre-spray on stubborn marks",
                        "Air drying guidance: Tips to dry upholstery quickly"),
                asList(
                        "Inspect: Identify stains and fabric type.",
                        "Pre-spray: Apply stain remover to heavy spots.",
                        "Shampoo: Machine or hand-scrub chair fabric.",
                        "Wipe table: Damp and dry wipe all table surfaces.",
                        "Dry: Blot excess moisture and advise on drying time."),
                asList(
                        opt("4-Seater", "", 399),
                        opt("6-Seater", "", 499),
                        opt("8-Seater", "", 599))
        )));

        list.add(e("legacy_sofa_cleaning", svc(
                "Cleaning",
                "Sofa Cleaning",
                "Professional deep cleaning and shampooing of your sofa to restore its "
                        + "look, remove stains, allergens, and odours.",
                asList(
                        "Vacuuming: Removes loose dust, hair, and debris",
                        "Stain pre-treatment: Targeted spray on spots and marks",
                        "Shampoo wash: Deep cleans fabric or leather surface",
                        "Moisture extraction: High-powered suction to speed drying",
                        "Deodorising: Leaves the sofa fresh and odour-free"),
                asList(
                        "Vacuum entire sofa to remove surface debris.",
                        "Apply pre-treatment spray to stained areas.",
                        "Shampoo or steam clean based on fabric type.",
                        "Extract moisture with wet-dry vacuum.",
                        "Deodorise and advise on drying time."),
                asList(
                        opt("2-Seater",       "", 499),
                        opt("3-Seater",       "", 649),
                        opt("L-Shaped / Large", "", 899))
        )));

        list.add(e("legacy_carpet_cleaning", svc(
                "Cleaning",
                "Carpet Cleaning",
                "Deep shampooing and steam cleaning of carpets and rugs to remove embedded "
                        + "dirt, dust mites, stains, and allergens.",
                asList(
                        "Vacuuming: Pre-clean to remove loose particles",
                        "Stain removal: Pre-spray on high-traffic and stained zones",
                        "Hot water extraction: Deep-cleans carpet fibres",
                        "Odour treatment: Neutralises pet and food smells",
                        "Fast drying: Low-moisture technique for quick results"),
                asList(
                        "Vacuum carpet thoroughly.",
                        "Apply stain remover to marked areas.",
                        "Hot-water extract or shampoo carpet fibres.",
                        "Rake fibres for even drying.",
                        "Deodorise and advise on foot-traffic timing."),
                asList(
                        opt("Small (up to 4x6 ft)",  "", 399),
                        opt("Medium (up to 6x9 ft)", "", 599),
                        opt("Large (up to 9x12 ft)", "", 849))
        )));

        // ── Gardening ──────────────────────────────────────────────────────

        list.add(e("legacy_plant_care", svc(
                "Gardening",
                "Plant Care",
                "Expert care for your indoor and outdoor plants including watering, "
                        + "fertilising, pest checks, and repotting.",
                asList(
                        "Watering: As per plant type and season",
                        "Liquid fertilizer application: For healthy growth",
                        "Checking leaves: For pests, spots, or yellowing",
                        "Dead leaf removal: Dry, dead, or diseased leaves removed",
                        "Large leaf cleaning: Dust cleaned off large leaves",
                        "Repotting: If root-bound (extra charge)",
                        "Pot rotation: For even sunlight exposure"),
                asList(
                        "Check each plant by examining leaves, soil, and roots.",
                        "Trim dead or yellow leaves with clean scissors.",
                        "Apply organic fertilizer or seaweed tonic.",
                        "Spray neem oil if pests are found.",
                        "Water appropriately.",
                        "Wipe dusty leaves with a soft cloth.",
                        "Move pots if needed for better light.",
                        "Share basic care tips with the customer."),
                asList(
                        opt("Small",  "(up to 200 sq. ft.)",   700),
                        opt("Medium", "(200\u2013500 sq. ft.)", 1100),
                        opt("Large",  "(500\u20131,000 sq. ft.)", 1600))
        )));

        list.add(e("legacy_pruning_trimming", svc(
                "Gardening",
                "Pruning & Trimming",
                "Professional pruning and trimming of hedges, shrubs, and small trees "
                        + "to keep your garden healthy and well-shaped.",
                asList(
                        "Shape pruning: For hedges and topiaries",
                        "Dead or diseased branch removal: Cut away cleanly",
                        "Shrub and bush trimming: For a tidy, healthy shape",
                        "Canopy thinning: For small trees",
                        "Green waste disposal: All cuttings cleared away"),
                asList(
                        "Identify overgrown or damaged branches.",
                        "Use sterilized tools for clean cuts.",
                        "Shape plants for health and aesthetics.",
                        "Clear and dispose of all cuttings.",
                        "Seal large cuts where applicable."),
                asList(
                        opt("Small",  "(up to 200 sq. ft.)",   900),
                        opt("Medium", "(200\u2013500 sq. ft.)", 1400),
                        opt("Large",  "(500\u20131,000 sq. ft.)", 2000))
        )));

        list.add(e("legacy_garden_designing", svc(
                "Gardening",
                "Garden Designing",
                "Complete garden design and installation service including layout planning, "
                        + "plant selection, soil preparation, and planting.",
                asList(
                        "Site measurement & layout planning: Space measured and planned",
                        "Plant selection: Flowering plants, foliage, and herbs",
                        "Soil preparation & bed creation: Beds ready for planting",
                        "Hardscape suggestions: Such as paths and pebbles",
                        "Installation and planting: Complete setup done for you"),
                asList(
                        "Visit and measure the space.",
                        "Discuss theme and plant preferences.",
                        "Draw a layout plan, digitally or as a sketch.",
                        "Prepare soil, mark zones, and plant according to the design.",
                        "Conduct a final walkthrough with maintenance tips."),
                asList(
                        opt("Small",  "(up to 200 sq. ft.)",   2500),
                        opt("Medium", "(200\u2013500 sq. ft.)", 4500),
                        opt("Large",  "(500\u20131,000 sq. ft.)", 7000))
        )));

        // ── Pest Control ───────────────────────────────────────────────────

        list.add(e("legacy_cockroach_ant_treatment", svc(
                "Pest Control",
                "Cockroach and Ant Treatment",
                "Targeted gel baiting and residual spray treatment to eliminate cockroach "
                        + "and ant infestations at the source.",
                asList(
                        "Inspection: Identify entry points and nests.",
                        "Gel Baiting: Targeted application in high-traffic zones.",
                        "Residual Spray: Barrier treatment around baseboards and doors.",
                        "IGRs: Insect growth regulators to break the breeding cycle.",
                        "Prevention Advice: Sanitation tips to stop re-infestation."),
                asList(
                        "Assessment: Locate harborage areas.",
                        "Application: Deploy baits and non-repellent sprays.",
                        "Exclusion: Seal visible cracks and gaps.",
                        "Follow-up: Monitor bait consumption and reapply if needed."),
                asList(
                        opt("1 BHK",                  "(400\u2013700 sq. ft.)",     1000),
                        opt("2 BHK",                  "(700\u20131,000 sq. ft.)",   1200),
                        opt("3 BHK",                  "(1,000\u20131,600 sq. ft.)", 1400),
                        opt("Commercial / Large Units","Large Space",               2000))
        )));

        list.add(e("legacy_termite_treatment", svc(
                "Pest Control",
                "Termite Treatment",
                "Comprehensive termite elimination with liquid soil barrier, baiting stations, "
                        + "and wood treatment for lasting protection.",
                asList(
                        "Comprehensive Inspection: Identifies species, extent of damage, and moisture sources.",
                        "Liquid Soil Barrier: Creates a continuous chemical shield around the foundation.",
                        "Baiting Stations: In-ground monitors to eliminate colonies at the source.",
                        "Wood Treatment: Direct application to infested structural timber.",
                        "Post-Treatment Monitoring: Regular checks to ensure colony eradication."),
                asList(
                        "Survey: Map infestation boundaries and entry points.",
                        "Barrier Application: Trench and treat soil along the perimeter.",
                        "Bait Installation: Place stations in active zones.",
                        "Structural Repair Guidance: Document damaged areas for follow-up.",
                        "Prevention Plan: Address moisture issues and wood-to-soil contact."),
                asList(
                        opt("1 BHK",                  "(400\u2013700 sq. ft.)",     3000),
                        opt("2 BHK",                  "(700\u20131,000 sq. ft.)",   4200),
                        opt("3 BHK",                  "(1,000\u20131,600 sq. ft.)", 5000),
                        opt("Commercial / Large Units","Large Space",               7000))
        )));

        list.add(e("legacy_mosquito_treatment", svc(
                "Pest Control",
                "Mosquito Treatment",
                "Property-wide larvicide and adulticide treatment with residual barrier spray "
                        + "to eliminate mosquitoes and prevent re-infestation.",
                asList(
                        "Property Inspection: Identifies breeding sites, including standing water, gutters, and foliage.",
                        "Larvicide Application: Targets mosquito larvae in water sources.",
                        "Adulticide Fogging: Kills active adult mosquitoes in resting areas.",
                        "Residual Barrier Spray: Creates a lasting shield on vegetation and the property perimeter.",
                        "Prevention Checklist: Removal of stagnant water and debris."),
                asList(
                        "Inspect: Locate all breeding and resting zones.",
                        "Treat Larvae: Apply larvicides to standing water.",
                        "Fog Adults: Mist dense vegetation and shaded areas.",
                        "Barrier Coat: Spray perimeter foliage with residual insecticide.",
                        "Schedule Repeat: Monthly follow-ups during peak season."),
                asList(
                        opt("1 BHK",                  "(400\u2013700 sq. ft.)",     1400),
                        opt("2 BHK",                  "(700\u20131,000 sq. ft.)",   1800),
                        opt("3 BHK",                  "(1,000\u20131,600 sq. ft.)", 2100),
                        opt("Commercial / Large Units","Large Space",               2700))
        )));

        list.add(e("legacy_rodent_treatment", svc(
                "Pest Control",
                "Rodent Treatment",
                "Complete rodent control with exclusion, trapping, baiting, and sanitation "
                        + "guidance to eliminate rats and mice.",
                asList(
                        "Full Inspection: Identifies entry points, nests, and activity zones.",
                        "Exclusion: Seals gaps, holes, and cracks to block entry.",
                        "Trapping: Strategic placement of snap traps or live traps.",
                        "Baiting: Tamper-proof bait stations for exterior use.",
                        "Sanitation Guidance: Remove food and water sources and clutter."),
                asList(
                        "Inspect: Map droppings, gnaw marks, and runways.",
                        "Seal: Close all entry points larger than 1/4 inch.",
                        "Set Traps: Place traps along walls and active paths.",
                        "Bait Exterior: Install secured bait stations outside.",
                        "Monitor: Regular check-ins and trap removal."),
                asList(
                        opt("1 BHK",                  "(400\u2013700 sq. ft.)",     700),
                        opt("2 BHK",                  "(700\u20131,000 sq. ft.)",   900),
                        opt("3 BHK",                  "(1,000\u20131,600 sq. ft.)", 1200),
                        opt("Commercial / Large Units","Large Space",               2000))
        )));

        return list;
    }

    // ─── Builder helpers ───────────────────────────────────────────────────

    private static Map<String, Object> svc(
            String category, String name, String about,
            List<String> includedPoints,
            List<String> processSteps,
            List<Map<String, Object>> options) {
        Map<String, Object> m = new HashMap<>();
        m.put("category",      category);
        m.put("name",          name);
        m.put("nameLower",     name.toLowerCase());
        m.put("about",         about);
        m.put("includedPoints", includedPoints);
        m.put("processSteps",  processSteps);
        m.put("options",       options);
        m.put("active",        true);
        // coverImageB64 / additionalImageB64 intentionally omitted —
        // legacy services use drawable resources, not stored images.
        return m;
    }

    private static Map<String, Object> opt(String label, String subtitle, int price) {
        Map<String, Object> o = new HashMap<>();
        o.put("label",    label);
        o.put("subtitle", subtitle);
        o.put("price",    price);
        return o;
    }

    @SafeVarargs
    private static <T> List<T> asList(T... items) {
        return new ArrayList<>(Arrays.asList(items));
    }

    private static Map.Entry<String, Map<String, Object>> e(
            String id, Map<String, Object> data) {
        return new java.util.AbstractMap.SimpleEntry<>(id, data);
    }
}
