package com.example.homeaura;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.Source;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * PestControlDetailActivity — Reusable detail activity for the 4 Pest Control services.
 * Implements:
 * 1. Hero image at the top with circular back button
 * 2. Service name in bold & rating
 * 3. Bold heading "Select House/Flat Size"
 * 4. Four horizontally scrollable property-size cards with distinct selection styling
 * 5. Confirmation popup: "Are you sure you want to add this to your cart?" (Yes/No)
 * 6. Adds to existing CartManager and updates the persistent View Cart bar
 * 7. "What's Included" section (5 bullet points)
 * 8. "Treatment Process" section (numbered steps)
 * 9. Wishlist toggle: saves to Firestore under users/{uid}/wishlist, mirrors Cleaning
 */
public class PestControlDetailActivity extends AppCompatActivity
        implements CartManager.CartChangeListener {

    public static final String EXTRA_SERVICE_TYPE = "extra_service_type";
    public static final int TYPE_COCKROACH_ANT = 1;
    public static final int TYPE_TERMITE = 2;
    public static final int TYPE_MOSQUITO = 3;
    public static final int TYPE_RODENT = 4;

    private static class PropertySizeOption {
        final String title;
        final String subtitle;
        final int price;
        final String displayPrice;
        final String note;

        PropertySizeOption(String title, String subtitle, int price, String displayPrice, String note) {
            this.title = title;
            this.subtitle = subtitle;
            this.price = price;
            this.displayPrice = displayPrice;
            this.note = note;
        }

        String getCartOptionLabel() {
            return title + " " + subtitle;
        }
    }

    private int serviceType;
    private String serviceName;
    private int heroImageRes;
    private String ratingText;
    private final List<PropertySizeOption> sizeOptions = new ArrayList<>();
    private final List<String[]> whatsIncludedList = new ArrayList<>();
    private final List<String[]> treatmentProcessList = new ArrayList<>();
    private final Set<String> wishlistedDocIds = new HashSet<>();

    private ImageView ivServiceHero;
    private TextView tvServiceName;
    private TextView tvServiceRating;
    private LinearLayout layoutSizeCardsContainer;
    private LinearLayout layoutWhatsIncluded;
    private LinearLayout layoutTreatmentProcess;

    private View cartBar;
    private TextView tvCartCount;
    private TextView tvCartTotal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CartManager.getInstance().init(this);
        setContentView(R.layout.activity_pest_control_detail);

        serviceType = getIntent().getIntExtra(EXTRA_SERVICE_TYPE, TYPE_COCKROACH_ANT);

        initViews();
        loadServiceData();
        renderServiceHeader();
        renderSizeCards();
        renderWhatsIncluded();
        renderTreatmentProcess();

        CartManager.getInstance().addListener(this);
        loadWishlistState();
        updateCartBar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        CartManager.getInstance().loadCartFromStorage();
        loadWishlistState();
        updateCartBar();
        renderSizeCards();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        CartManager.getInstance().removeListener(this);
    }

    @Override
    public void onCartChanged() {
        runOnUiThread(() -> {
            updateCartBar();
            renderSizeCards();
        });
    }

    private void initViews() {
        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        ivServiceHero = findViewById(R.id.ivServiceHero);
        tvServiceName = findViewById(R.id.tvServiceName);
        tvServiceRating = findViewById(R.id.tvServiceRating);
        layoutSizeCardsContainer = findViewById(R.id.layoutSizeCardsContainer);
        layoutWhatsIncluded = findViewById(R.id.layoutWhatsIncluded);
        layoutTreatmentProcess = findViewById(R.id.layoutTreatmentProcess);

        cartBar = findViewById(R.id.cartBar);
        tvCartCount = findViewById(R.id.tvCartCount);
        tvCartTotal = findViewById(R.id.tvCartTotal);

        if (cartBar != null) {
            cartBar.setOnClickListener(v ->
                    startActivity(new Intent(this, CartActivity.class)));
        }
    }

    private void updateCartBar() {
        if (cartBar == null) return;
        int total = CartManager.getInstance().getTotalItems();
        int price = CartManager.getInstance().getTotalPrice();
        if (total > 0) {
            cartBar.setVisibility(View.VISIBLE);
            if (tvCartCount != null) {
                tvCartCount.setText(total + (total == 1 ? " service" : " services"));
            }
            if (tvCartTotal != null) {
                tvCartTotal.setVisibility(View.VISIBLE);
                tvCartTotal.setText("₹" + price);
            }
        } else {
            cartBar.setVisibility(View.GONE);
        }
    }

    private void loadServiceData() {
        sizeOptions.clear();
        whatsIncludedList.clear();
        treatmentProcessList.clear();

        switch (serviceType) {
            case TYPE_TERMITE:
                serviceName = "Termite Treatment";
                heroImageRes = R.drawable.pest_termite;
                ratingText = "★ 4.92  (8.7K bookings)";

                sizeOptions.add(new PropertySizeOption("1 BHK", "(400–700 sq. ft.)", 3000, "₹3,000", null));
                sizeOptions.add(new PropertySizeOption("2 BHK", "(700–1,000 sq. ft.)", 4200, "₹4,200", null));
                sizeOptions.add(new PropertySizeOption("3 BHK", "(1,000–1,600 sq. ft.)", 5000, "₹5,000", null));
                sizeOptions.add(new PropertySizeOption("Commercial / Large Units", "Large Space", 7000, "₹7,000–₹9,000+", "Price varies based on total square footage."));

                whatsIncludedList.add(new String[]{"Comprehensive Inspection:", "Identifies species, extent of damage, and moisture sources."});
                whatsIncludedList.add(new String[]{"Liquid Soil Barrier:", "Creates a continuous chemical shield around the foundation."});
                whatsIncludedList.add(new String[]{"Baiting Stations:", "In-ground monitors to eliminate colonies at the source."});
                whatsIncludedList.add(new String[]{"Wood Treatment:", "Direct application to infested structural timber."});
                whatsIncludedList.add(new String[]{"Post-Treatment Monitoring:", "Regular checks to ensure colony eradication."});

                treatmentProcessList.add(new String[]{"Survey:", "Map infestation boundaries and entry points."});
                treatmentProcessList.add(new String[]{"Barrier Application:", "Trench and treat soil along the perimeter."});
                treatmentProcessList.add(new String[]{"Bait Installation:", "Place stations in active zones."});
                treatmentProcessList.add(new String[]{"Structural Repair Guidance:", "Document damaged areas for follow-up."});
                treatmentProcessList.add(new String[]{"Prevention Plan:", "Address moisture issues and wood-to-soil contact."});
                break;

            case TYPE_MOSQUITO:
                serviceName = "Mosquito Treatment";
                heroImageRes = R.drawable.pest_mosquito;
                ratingText = "★ 4.85  (19.1K bookings)";

                sizeOptions.add(new PropertySizeOption("1 BHK", "(400–700 sq. ft.)", 1400, "₹1,400", null));
                sizeOptions.add(new PropertySizeOption("2 BHK", "(700–1,000 sq. ft.)", 1800, "₹1,800", null));
                sizeOptions.add(new PropertySizeOption("3 BHK", "(1,000–1,600 sq. ft.)", 2100, "₹2,100", null));
                sizeOptions.add(new PropertySizeOption("Commercial / Large Units", "Large Space", 2700, "₹2,700–₹4,000+", "Price varies based on total square footage."));

                whatsIncludedList.add(new String[]{"Property Inspection:", "Identifies breeding sites, including standing water, gutters, and foliage."});
                whatsIncludedList.add(new String[]{"Larvicide Application:", "Targets mosquito larvae in water sources."});
                whatsIncludedList.add(new String[]{"Adulticide Fogging:", "Kills active adult mosquitoes in resting areas."});
                whatsIncludedList.add(new String[]{"Residual Barrier Spray:", "Creates a lasting shield on vegetation and the property perimeter."});
                whatsIncludedList.add(new String[]{"Prevention Checklist:", "Removal of stagnant water and debris."});

                treatmentProcessList.add(new String[]{"Inspect:", "Locate all breeding and resting zones."});
                treatmentProcessList.add(new String[]{"Treat Larvae:", "Apply larvicides to standing water."});
                treatmentProcessList.add(new String[]{"Fog Adults:", "Mist dense vegetation and shaded areas."});
                treatmentProcessList.add(new String[]{"Barrier Coat:", "Spray perimeter foliage with residual insecticide."});
                treatmentProcessList.add(new String[]{"Schedule Repeat:", "Monthly follow-ups during peak season."});
                break;

            case TYPE_RODENT:
                serviceName = "Rodent Treatment";
                heroImageRes = R.drawable.pest_rodent;
                ratingText = "★ 4.89  (10.3K bookings)";

                sizeOptions.add(new PropertySizeOption("1 BHK", "(400–700 sq. ft.)", 700, "₹700", null));
                sizeOptions.add(new PropertySizeOption("2 BHK", "(700–1,000 sq. ft.)", 900, "₹900", null));
                sizeOptions.add(new PropertySizeOption("3 BHK", "(1,000–1,600 sq. ft.)", 1200, "₹1,200", null));
                sizeOptions.add(new PropertySizeOption("Commercial / Large Units", "Large Space", 2000, "₹2,000–₹4,500+", "Price varies based on total square footage."));

                whatsIncludedList.add(new String[]{"Full Inspection:", "Identifies entry points, nests, and activity zones."});
                whatsIncludedList.add(new String[]{"Exclusion:", "Seals gaps, holes, and cracks to block entry."});
                whatsIncludedList.add(new String[]{"Trapping:", "Strategic placement of snap traps or live traps."});
                whatsIncludedList.add(new String[]{"Baiting:", "Tamper-proof bait stations for exterior use."});
                whatsIncludedList.add(new String[]{"Sanitation Guidance:", "Remove food and water sources and clutter."});

                treatmentProcessList.add(new String[]{"Inspect:", "Map droppings, gnaw marks, and runways."});
                treatmentProcessList.add(new String[]{"Seal:", "Close all entry points larger than ¼ inch."});
                treatmentProcessList.add(new String[]{"Set Traps:", "Place traps along walls and active paths."});
                treatmentProcessList.add(new String[]{"Bait Exterior:", "Install secured bait stations outside."});
                treatmentProcessList.add(new String[]{"Monitor:", "Regular check-ins and trap removal."});
                break;

            case TYPE_COCKROACH_ANT:
            default:
                serviceName = "Cockroach and Ant Treatment";
                heroImageRes = R.drawable.pest_cockroach_ant;
                ratingText = "★ 4.88  (14.2K bookings)";

                sizeOptions.add(new PropertySizeOption("1 BHK", "(400–700 sq. ft.)", 1000, "₹1,000", null));
                sizeOptions.add(new PropertySizeOption("2 BHK", "(700–1,000 sq. ft.)", 1200, "₹1,200", null));
                sizeOptions.add(new PropertySizeOption("3 BHK", "(1,000–1,600 sq. ft.)", 1400, "₹1,400", null));
                sizeOptions.add(new PropertySizeOption("Commercial / Large Units", "Large Space", 2000, "₹2,000–₹4,000+", "Price varies based on total square footage."));

                whatsIncludedList.add(new String[]{"Inspection:", "Identify entry points and nests."});
                whatsIncludedList.add(new String[]{"Gel Baiting:", "Targeted application in high-traffic zones."});
                whatsIncludedList.add(new String[]{"Residual Spray:", "Barrier treatment around baseboards and doors."});
                whatsIncludedList.add(new String[]{"IGRs:", "Insect growth regulators to break the breeding cycle."});
                whatsIncludedList.add(new String[]{"Prevention Advice:", "Sanitation tips to stop re-infestation."});

                treatmentProcessList.add(new String[]{"Assessment:", "Locate harborage areas."});
                treatmentProcessList.add(new String[]{"Application:", "Deploy baits and non-repellent sprays."});
                treatmentProcessList.add(new String[]{"Exclusion:", "Seal visible cracks and gaps."});
                treatmentProcessList.add(new String[]{"Follow-up:", "Monitor bait consumption and reapply if needed."});
                break;
        }
    }

    private void renderServiceHeader() {
        if (ivServiceHero != null) {
            ivServiceHero.setImageResource(heroImageRes);
        }
        if (tvServiceName != null) {
            tvServiceName.setText(serviceName);
        }
        if (tvServiceRating != null) {
            tvServiceRating.setText(ratingText);
        }
    }

    private void renderSizeCards() {
        if (layoutSizeCardsContainer == null) return;
        layoutSizeCardsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        for (int i = 0; i < sizeOptions.size(); i++) {
            final int index = i;
            final PropertySizeOption option = sizeOptions.get(i);

            View cardView = inflater.inflate(R.layout.item_pest_size_card, layoutSizeCardsContainer, false);
            TextView tvLabel = cardView.findViewById(R.id.tvOptionLabel);
            TextView tvSubtitle = cardView.findViewById(R.id.tvOptionSubtitle);
            TextView tvPrice = cardView.findViewById(R.id.tvOptionPrice);
            ImageView btnWishlist = cardView.findViewById(R.id.btnWishlist);
            TextView tvAddToWishlist = cardView.findViewById(R.id.tvAddToWishlist);

            tvLabel.setText(option.title);
            if (option.subtitle != null && !option.subtitle.isEmpty()) {
                tvSubtitle.setVisibility(View.VISIBLE);
                tvSubtitle.setText(option.subtitle);
            } else {
                tvSubtitle.setVisibility(View.GONE);
            }
            tvPrice.setText(option.displayPrice);

            final String optionLabel = option.getCartOptionLabel();
            final String docId = (serviceName + "_" + optionLabel).replaceAll("[^a-zA-Z0-9_]", "_");

            // — Wishlist heart & text toggle (same as Cleaning) —
            boolean isWishlisted = wishlistedDocIds.contains(docId);
            if (isWishlisted) {
                if (btnWishlist != null) btnWishlist.setColorFilter(Color.parseColor("#E91E63"));
                if (tvAddToWishlist != null) tvAddToWishlist.setText("Wishlisted");
            } else {
                if (btnWishlist != null) btnWishlist.setColorFilter(Color.parseColor("#BDBDBD"));
                if (tvAddToWishlist != null) tvAddToWishlist.setText("Add to Wishlist");
            }

            View.OnClickListener wishlistClick = v -> {
                if (wishlistedDocIds.contains(docId)) {
                    removeFromWishlist(serviceName, optionLabel, docId, btnWishlist, tvAddToWishlist);
                } else {
                    addToWishlist(serviceName, optionLabel, option.displayPrice, docId, btnWishlist, tvAddToWishlist);
                }
            };
            if (btnWishlist != null) btnWishlist.setOnClickListener(wishlistClick);
            if (tvAddToWishlist != null) tvAddToWishlist.setOnClickListener(wishlistClick);

            // Explicit Add button; its state mirrors the shared cart and re-renders on cart changes
            Button btnAddToCart = cardView.findViewById(R.id.btnAddToCart);
            boolean alreadyInCart = CartManager.getInstance().isInCart(serviceName, optionLabel);
            btnAddToCart.setText(alreadyInCart ? "✓ Added" : "+ Add");
            btnAddToCart.setEnabled(!alreadyInCart);
            btnAddToCart.setOnClickListener(v ->
                    CartManager.getInstance().addOrIncrement(serviceName, optionLabel, option.price));

            layoutSizeCardsContainer.addView(cardView);
        }
    }

    /** Fetch wishlist doc IDs from Firestore, then re-render cards. */
    private void loadWishlistState() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            renderSizeCards();
            return;
        }
        FirebaseFirestore.getInstance()
                .collection("users").document(user.getUid()).collection("wishlist")
                .get(Source.SERVER)
                .addOnSuccessListener(snapshots -> {
                    wishlistedDocIds.clear();
                    for (QueryDocumentSnapshot doc : snapshots) {
                        wishlistedDocIds.add(doc.getId());
                    }
                    renderSizeCards();
                })
                .addOnFailureListener(e -> renderSizeCards());
    }

    private void addToWishlist(String serviceName, String optionLabel, String price,
                                String docId, ImageView heart, TextView label) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            Toast.makeText(this, "Please log in first", Toast.LENGTH_SHORT).show();
            return;
        }
        wishlistedDocIds.add(docId);
        if (heart != null) heart.setColorFilter(Color.parseColor("#E91E63"));
        if (label != null) label.setText("Wishlisted");

        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        Map<String, Object> item = new HashMap<>();
        item.put("serviceName", serviceName);
        item.put("optionLabel", optionLabel);
        item.put("serviceType", "pest_control");
        item.put("price", price);
        item.put("addedAt", FieldValue.serverTimestamp());

        FirebaseFirestore.getInstance().collection("users")
                .document(uid).collection("wishlist").document(docId)
                .set(item)
                .addOnSuccessListener(aVoid ->
                        Toast.makeText(this, "Added to wishlist", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> {
                    wishlistedDocIds.remove(docId);
                    if (heart != null) heart.setColorFilter(Color.parseColor("#BDBDBD"));
                    if (label != null) label.setText("Add to Wishlist");
                    Toast.makeText(this, "Failed to add to wishlist", Toast.LENGTH_SHORT).show();
                });
    }

    private void removeFromWishlist(String serviceName, String optionLabel,
                                     String docId, ImageView heart, TextView label) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        wishlistedDocIds.remove(docId);
        if (heart != null) heart.setColorFilter(Color.parseColor("#BDBDBD"));
        if (label != null) label.setText("Add to Wishlist");

        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        FirebaseFirestore.getInstance().collection("users")
                .document(uid).collection("wishlist").document(docId)
                .delete()
                .addOnSuccessListener(aVoid ->
                        Toast.makeText(this, "Removed from wishlist", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> {
                    wishlistedDocIds.add(docId);
                    if (heart != null) heart.setColorFilter(Color.parseColor("#E91E63"));
                    if (label != null) label.setText("Wishlisted");
                    Toast.makeText(this, "Failed to remove", Toast.LENGTH_SHORT).show();
                });
    }


    private void renderWhatsIncluded() {
        if (layoutWhatsIncluded == null) return;
        layoutWhatsIncluded.removeAllViews();

        for (String[] item : whatsIncludedList) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, 0, 0, 16);

            TextView tvIcon = new TextView(this);
            tvIcon.setText("☑  ");
            tvIcon.setTextColor(Color.parseColor("#2E7D32"));
            tvIcon.setTextSize(15);

            TextView tvText = new TextView(this);
            SpannableString span = new SpannableString(item[0] + " " + item[1]);
            span.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), 0, item[0].length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            tvText.setText(span);
            tvText.setTextColor(Color.parseColor("#333333"));
            tvText.setTextSize(14);
            tvText.setLineSpacing(4, 1.1f);

            row.addView(tvIcon);
            row.addView(tvText);
            layoutWhatsIncluded.addView(row);
        }
    }

    private void renderTreatmentProcess() {
        if (layoutTreatmentProcess == null) return;
        layoutTreatmentProcess.removeAllViews();

        for (int i = 0; i < treatmentProcessList.size(); i++) {
            String[] step = treatmentProcessList.get(i);
            int stepNum = i + 1;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, 0, 0, 16);

            TextView tvNumber = new TextView(this);
            tvNumber.setText(stepNum + ".  ");
            tvNumber.setTextColor(Color.parseColor("#7057D9"));
            tvNumber.setTextSize(15);
            tvNumber.setTypeface(null, android.graphics.Typeface.BOLD);

            TextView tvText = new TextView(this);
            SpannableString span = new SpannableString(step[0] + " " + step[1]);
            span.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), 0, step[0].length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            tvText.setText(span);
            tvText.setTextColor(Color.parseColor("#333333"));
            tvText.setTextSize(14);
            tvText.setLineSpacing(4, 1.1f);

            row.addView(tvNumber);
            row.addView(tvText);
            layoutTreatmentProcess.addView(row);
        }
    }
}
