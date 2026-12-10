package com.example.homeaura;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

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
 * GardeningDetailActivity — Reusable detail activity for the 3 Gardening services.
 * Reuses the Pest Control detail layout architecture (activity_pest_control_detail +
 * item_pest_size_card) and the shared CartManager.
 * Implements:
 * 1. Hero image at the top with circular back button
 * 2. Service name in bold & rating
 * 3. Bold heading "Select Garden Size"
 * 4. Three horizontally scrollable garden-size cards with the same + add button
 *    as Cleaning and Pest Control (no confirmation dialog)
 * 5. + adds the variant to the shared CartManager directly
 * 6. Persistent View Cart bar updates immediately via the shared CartManager listener
 * 7. Wishlist heart per size card (same Firestore model as Cleaning and Pest Control:
 *    users/{uid}/wishlist/{docId})
 * 8. "What's Included" section (bullet points)
 * 9. "Treatment Process" section (numbered steps)
 */
public class GardeningDetailActivity extends AppCompatActivity
        implements CartManager.CartChangeListener {

    public static final String EXTRA_SERVICE_TYPE = "extra_service_type";
    public static final int TYPE_PLANT_CARE = 1;
    public static final int TYPE_PRUNING_TRIMMING = 2;
    public static final int TYPE_GARDEN_DESIGNING = 3;

    private static class GardenSizeOption {
        final String title;
        final String subtitle;
        final int price;
        final String displayPrice;

        GardenSizeOption(String title, String subtitle, int price, String displayPrice) {
            this.title = title;
            this.subtitle = subtitle;
            this.price = price;
            this.displayPrice = displayPrice;
        }

        String getCartOptionLabel() {
            return title + " " + subtitle;
        }
    }

    private int serviceType;
    private String serviceName;
    private int heroImageRes;
    private String ratingText;
    private final List<GardenSizeOption> sizeOptions = new ArrayList<>();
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

        serviceType = getIntent().getIntExtra(EXTRA_SERVICE_TYPE, TYPE_PLANT_CARE);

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

        // Same shared layout as Pest Control — retitle the size section for Gardening
        TextView tvSelectSizeHeading = findViewById(R.id.tvSelectSizeHeading);
        if (tvSelectSizeHeading != null) {
            tvSelectSizeHeading.setText("Select Garden Size");
        }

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
                tvCartCount.setText(total + (total == 1 ? " item added to cart" : " items added to cart"));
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

        final String sizeSmall = "(up to 200 sq. ft.)";
        final String sizeMedium = "(200–500 sq. ft.)";
        final String sizeLarge = "(500–1,000 sq. ft.)";

        switch (serviceType) {
            case TYPE_PRUNING_TRIMMING:
                serviceName = "Pruning & Trimming";
                heroImageRes = R.drawable.photo_pruning;
                ratingText = "★ 4.85  (6.2K bookings)";

                sizeOptions.add(new GardenSizeOption("Small", sizeSmall, 900, "₹900"));
                sizeOptions.add(new GardenSizeOption("Medium", sizeMedium, 1400, "₹1,400"));
                sizeOptions.add(new GardenSizeOption("Large", sizeLarge, 2000, "₹2,000"));

                whatsIncludedList.add(new String[]{"Shape pruning:", "For hedges and topiaries"});
                whatsIncludedList.add(new String[]{"Dead or diseased branch removal:", "Cut away cleanly"});
                whatsIncludedList.add(new String[]{"Shrub and bush trimming:", "For a tidy, healthy shape"});
                whatsIncludedList.add(new String[]{"Canopy thinning:", "For small trees"});
                whatsIncludedList.add(new String[]{"Green waste disposal:", "All cuttings cleared away"});

                treatmentProcessList.add(new String[]{"Identify", "overgrown or damaged branches."});
                treatmentProcessList.add(new String[]{"Use sterilized tools", "for clean cuts."});
                treatmentProcessList.add(new String[]{"Shape plants", "for health and aesthetics."});
                treatmentProcessList.add(new String[]{"Clear and dispose", "of all cuttings."});
                treatmentProcessList.add(new String[]{"Seal large cuts", "where applicable."});
                break;

            case TYPE_GARDEN_DESIGNING:
                serviceName = "Garden Designing";
                heroImageRes = R.drawable.photo_garden_design;
                ratingText = "★ 4.90  (3.4K bookings)";

                sizeOptions.add(new GardenSizeOption("Small", sizeSmall, 2500, "₹2,500"));
                sizeOptions.add(new GardenSizeOption("Medium", sizeMedium, 4500, "₹4,500"));
                sizeOptions.add(new GardenSizeOption("Large", sizeLarge, 7000, "₹7,000"));

                whatsIncludedList.add(new String[]{"Site measurement & layout planning:", "Space measured and planned"});
                whatsIncludedList.add(new String[]{"Plant selection:", "Flowering plants, foliage, and herbs"});
                whatsIncludedList.add(new String[]{"Soil preparation & bed creation:", "Beds ready for planting"});
                whatsIncludedList.add(new String[]{"Hardscape suggestions:", "Such as paths and pebbles"});
                whatsIncludedList.add(new String[]{"Installation and planting:", "Complete setup done for you"});

                treatmentProcessList.add(new String[]{"Visit and measure", "the space."});
                treatmentProcessList.add(new String[]{"Discuss theme", "and plant preferences."});
                treatmentProcessList.add(new String[]{"Draw a layout plan,", "digitally or as a sketch."});
                treatmentProcessList.add(new String[]{"Prepare soil, mark zones,", "and plant according to the design."});
                treatmentProcessList.add(new String[]{"Conduct a final walkthrough", "with maintenance tips."});
                break;

            case TYPE_PLANT_CARE:
            default:
                serviceName = "Plant Care";
                heroImageRes = R.drawable.photo_plant_care;
                ratingText = "★ 4.87  (7.9K bookings)";

                sizeOptions.add(new GardenSizeOption("Small", sizeSmall, 700, "₹700"));
                sizeOptions.add(new GardenSizeOption("Medium", sizeMedium, 1100, "₹1,100"));
                sizeOptions.add(new GardenSizeOption("Large", sizeLarge, 1600, "₹1,600"));

                whatsIncludedList.add(new String[]{"Watering:", "As per plant type and season"});
                whatsIncludedList.add(new String[]{"Liquid fertilizer application:", "For healthy growth"});
                whatsIncludedList.add(new String[]{"Checking leaves:", "For pests, spots, or yellowing"});
                whatsIncludedList.add(new String[]{"Dead leaf removal:", "Dry, dead, or diseased leaves removed"});
                whatsIncludedList.add(new String[]{"Large leaf cleaning:", "Dust cleaned off large leaves"});
                whatsIncludedList.add(new String[]{"Repotting:", "If root-bound (extra charge)"});
                whatsIncludedList.add(new String[]{"Pot rotation:", "For even sunlight exposure"});

                treatmentProcessList.add(new String[]{"Check each plant", "by examining leaves, soil, and roots."});
                treatmentProcessList.add(new String[]{"Trim dead or yellow leaves", "with clean scissors."});
                treatmentProcessList.add(new String[]{"Apply organic fertilizer", "or seaweed tonic."});
                treatmentProcessList.add(new String[]{"Spray neem oil", "if pests are found."});
                treatmentProcessList.add(new String[]{"Water", "appropriately."});
                treatmentProcessList.add(new String[]{"Wipe dusty leaves", "with a soft cloth."});
                treatmentProcessList.add(new String[]{"Move pots", "if needed for better light."});
                treatmentProcessList.add(new String[]{"Share basic care tips", "with the customer."});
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

    /** Fetch wishlist doc IDs from Firestore, then re-render cards (same as Pest Control). */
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

    private void renderSizeCards() {
        if (layoutSizeCardsContainer == null) return;
        layoutSizeCardsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        for (int i = 0; i < sizeOptions.size(); i++) {
            final GardenSizeOption option = sizeOptions.get(i);

            View cardView = inflater.inflate(R.layout.item_pest_size_card, layoutSizeCardsContainer, false);
            TextView tvLabel = cardView.findViewById(R.id.tvOptionLabel);
            TextView tvSubtitle = cardView.findViewById(R.id.tvOptionSubtitle);
            TextView tvPrice = cardView.findViewById(R.id.tvOptionPrice);
            ImageView btnWishlist = cardView.findViewById(R.id.btnWishlist);
            TextView tvAddToWishlist = cardView.findViewById(R.id.tvAddToWishlist);

            tvLabel.setText(option.title);
            tvSubtitle.setText(option.subtitle);
            tvPrice.setText(option.displayPrice);

            final String optionLabel = option.getCartOptionLabel();
            final String docId = (serviceName + "_" + optionLabel).replaceAll("[^a-zA-Z0-9_]", "_");

            // — Wishlist heart & text toggle (same as Cleaning and Pest Control) —
            boolean isWishlisted = wishlistedDocIds.contains(docId);
            if (isWishlisted) {
                btnWishlist.setColorFilter(Color.parseColor("#E91E63"));
                tvAddToWishlist.setText("Wishlisted");
            } else {
                btnWishlist.setColorFilter(Color.parseColor("#BDBDBD"));
                tvAddToWishlist.setText("Add to Wishlist");
            }

            View.OnClickListener wishlistClick = v -> {
                if (wishlistedDocIds.contains(docId)) {
                    removeFromWishlist(serviceName, optionLabel, option.displayPrice, docId, btnWishlist, tvAddToWishlist);
                } else {
                    addToWishlist(serviceName, optionLabel, option.displayPrice, docId, btnWishlist, tvAddToWishlist);
                }
            };
            btnWishlist.setOnClickListener(wishlistClick);
            tvAddToWishlist.setOnClickListener(wishlistClick);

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

    /** Same wishlist storage as Cleaning and Pest Control: users/{uid}/wishlist/{docId}. */
    private void addToWishlist(String serviceName, String optionLabel, String price,
                                String docId, ImageView heart, TextView label) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            Toast.makeText(this, "Please log in first", Toast.LENGTH_SHORT).show();
            return;
        }
        // Optimistic UI update
        wishlistedDocIds.add(docId);
        heart.setColorFilter(Color.parseColor("#E91E63"));
        label.setText("Wishlisted");

        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        Map<String, Object> item = new HashMap<>();
        item.put("serviceName", serviceName);
        item.put("optionLabel", optionLabel);
        item.put("serviceType", "gardening");
        item.put("price", price);
        item.put("addedAt", FieldValue.serverTimestamp());

        FirebaseFirestore.getInstance().collection("users")
                .document(uid).collection("wishlist").document(docId)
                .set(item)
                .addOnSuccessListener(aVoid ->
                        Toast.makeText(this, "Added to wishlist", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> {
                    // Roll back optimistic update
                    wishlistedDocIds.remove(docId);
                    heart.setColorFilter(Color.parseColor("#BDBDBD"));
                    label.setText("Add to Wishlist");
                    Toast.makeText(this, "Failed to add to wishlist", Toast.LENGTH_SHORT).show();
                });
    }

    private void removeFromWishlist(String serviceName, String optionLabel, String price,
                                     String docId, ImageView heart, TextView label) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        // Optimistic UI update
        wishlistedDocIds.remove(docId);
        heart.setColorFilter(Color.parseColor("#BDBDBD"));
        label.setText("Add to Wishlist");

        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        FirebaseFirestore.getInstance().collection("users")
                .document(uid).collection("wishlist").document(docId)
                .delete()
                .addOnSuccessListener(aVoid ->
                        Toast.makeText(this, "Removed from wishlist", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> {
                    // Roll back
                    wishlistedDocIds.add(docId);
                    heart.setColorFilter(Color.parseColor("#E91E63"));
                    label.setText("Wishlisted");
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
