package com.example.homeaura;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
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

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * DynamicServiceDetailActivity — Detail screen for admin-created services.
 * Reuses the shared activity_pest_control_detail layout and the shared
 * CartManager so a dynamic service books exactly like a hardcoded one:
 * option cards (+ Add) → cart → scheduling → payment → orders.
 * Includes: hero + cover images, About, What's Included, process steps,
 * and the shared wishlist model (users/{uid}/wishlist/{docId}).
 */
public class DynamicServiceDetailActivity extends AppCompatActivity
        implements CartManager.CartChangeListener {

    public static final String EXTRA_SERVICE_ID = "extra_service_id";

    private DynamicService service;
    private final Set<String> wishlistedDocIds = new HashSet<>();
    private boolean viewsInitialised = false;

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

        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        layoutSizeCardsContainer = findViewById(R.id.layoutSizeCardsContainer);
        layoutWhatsIncluded = findViewById(R.id.layoutWhatsIncluded);
        layoutTreatmentProcess = findViewById(R.id.layoutTreatmentProcess);

        TextView tvSelectSizeHeading = findViewById(R.id.tvSelectSizeHeading);
        if (tvSelectSizeHeading != null) {
            tvSelectSizeHeading.setText("Select Option");
        }

        // The shared layout titles this section "Treatment Process" for pest
        // control; retitle it for admin-created services of any category.
        if (layoutTreatmentProcess != null
                && layoutTreatmentProcess.getParent() instanceof LinearLayout) {
            LinearLayout processSection = (LinearLayout) layoutTreatmentProcess.getParent();
            if (processSection.getChildAt(0) instanceof TextView) {
                ((TextView) processSection.getChildAt(0)).setText("How It Works");
            }
        }

        cartBar = findViewById(R.id.cartBar);
        tvCartCount = findViewById(R.id.tvCartCount);
        tvCartTotal = findViewById(R.id.tvCartTotal);
        if (cartBar != null) {
            cartBar.setOnClickListener(v ->
                    startActivity(new Intent(this, CartActivity.class)));
        }

        CartManager.getInstance().addListener(this);

        String serviceId = getIntent().getStringExtra(EXTRA_SERVICE_ID);
        if (serviceId == null || serviceId.isEmpty()) {
            Toast.makeText(this, "Service not found", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        loadService(serviceId);
    }

    @Override
    protected void onResume() {
        super.onResume();
        CartManager.getInstance().loadCartFromStorage();
        loadWishlistState();
        updateCartBar();
        renderOptions();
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
            renderOptions();
        });
    }

    private void loadService(String serviceId) {
        DynamicServicesRepository.loadById(serviceId, loaded -> runOnUiThread(() -> {
            if (loaded.isEmpty()) {
                Toast.makeText(this, "Service unavailable", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            service = loaded.get(0);
            if (!service.active) {
                Toast.makeText(this, "This service is no longer available",
                        Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            renderService();
            renderOptions();
            renderAbout();
            renderWhatsIncluded();
            renderProcessSteps();
            loadWishlistState();
        }));
    }

    private void renderService() {
        ImageView ivServiceHero = findViewById(R.id.ivServiceHero);
        TextView tvServiceName = findViewById(R.id.tvServiceName);
        TextView tvServiceRating = findViewById(R.id.tvServiceRating);

        // Same resolution as the category cards and the admin list: the
        // service's own stored image, else the legacy drawable for the exact
        // same artwork customers always saw. Never another category's image.
        if (ivServiceHero != null) {
            ServiceImages.bindCover(ivServiceHero, service);
            ivServiceHero.setScaleType(ImageView.ScaleType.CENTER_CROP);
        }

        if (tvServiceName != null) {
            tvServiceName.setText(service.name);
        }
        // Dynamic services have no booking statistics; hide the rating line.
        if (tvServiceRating != null) {
            tvServiceRating.setVisibility(View.GONE);
        }
    }

    private void renderAbout() {
        if (TextUtils.isEmpty(service.about) || layoutSizeCardsContainer == null) return;
        // Show the description at the top of the options section, directly
        // under the service title divider (container → HorizontalScrollView → section).
        if (layoutSizeCardsContainer.getParent() instanceof android.view.ViewGroup
                && layoutSizeCardsContainer.getParent().getParent() instanceof LinearLayout) {
            LinearLayout optionsSection =
                    (LinearLayout) layoutSizeCardsContainer.getParent().getParent();
            TextView tvAbout = new TextView(this);
            tvAbout.setText(service.about);
            tvAbout.setTextColor(Color.parseColor("#5C5670"));
            tvAbout.setTextSize(13);
            tvAbout.setLineSpacing(4, 1.1f);
            tvAbout.setPadding(0, 0, 0, dp(4));
            optionsSection.addView(tvAbout, 0);
        }
    }

    /** Optional additional image, shown between the options and What's Included. */
    private void renderAdditionalImage(LinearLayout container) {
        Bitmap extra = ServiceImageCodec.decode(service.additionalImageB64);
        if (extra == null) return; // hidden cleanly when the admin did not supply one

        TextView heading = new TextView(this);
        heading.setText("More about this service");
        heading.setTextColor(Color.parseColor("#29213F"));
        heading.setTextSize(18);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.setPadding(0, 0, 0, dp(12));
        container.addView(heading);

        CardView imageCard = new CardView(this);
        imageCard.setRadius(dp(16));
        imageCard.setCardElevation(2);
        imageCard.setUseCompatPadding(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(180));
        imageCard.setLayoutParams(lp);

        ImageView iv = new ImageView(this);
        iv.setImageBitmap(extra);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setContentDescription("Additional service image");
        imageCard.addView(iv);

        container.addView(imageCard);
    }

    private void renderOptions() {
        if (service == null || layoutSizeCardsContainer == null) return;
        layoutSizeCardsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        for (DynamicService.Option option : service.options) {
            View cardView = inflater.inflate(R.layout.item_pest_size_card,
                    layoutSizeCardsContainer, false);
            TextView tvLabel = cardView.findViewById(R.id.tvOptionLabel);
            TextView tvSubtitle = cardView.findViewById(R.id.tvOptionSubtitle);
            TextView tvPrice = cardView.findViewById(R.id.tvOptionPrice);
            ImageView btnWishlist = cardView.findViewById(R.id.btnWishlist);
            TextView tvAddToWishlist = cardView.findViewById(R.id.tvAddToWishlist);

            tvLabel.setText(option.label);
            tvSubtitle.setVisibility(TextUtils.isEmpty(option.subtitle) ? View.GONE : View.VISIBLE);
            tvSubtitle.setText(option.subtitle == null ? "" : option.subtitle);
            tvPrice.setText("₹" + String.format(java.util.Locale.US, "%,d", option.price));

            final String optionLabel = option.cartOptionLabel();
            final String docId = (service.name + "_" + optionLabel)
                    .replaceAll("[^a-zA-Z0-9_]", "_");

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
                    removeFromWishlist(optionLabel, "₹" + option.price, docId, btnWishlist, tvAddToWishlist);
                } else {
                    addToWishlist(optionLabel, "₹" + option.price, docId, btnWishlist, tvAddToWishlist);
                }
            };
            btnWishlist.setOnClickListener(wishlistClick);
            tvAddToWishlist.setOnClickListener(wishlistClick);

            Button btnAddToCart = cardView.findViewById(R.id.btnAddToCart);
            boolean alreadyInCart = CartManager.getInstance().isInCart(service.name, optionLabel);
            btnAddToCart.setText(alreadyInCart ? "✓ Added" : "+ Add");
            btnAddToCart.setEnabled(!alreadyInCart);
            btnAddToCart.setOnClickListener(v ->
                    CartManager.getInstance().addOrIncrement(service.name, optionLabel, option.price));

            layoutSizeCardsContainer.addView(cardView);
        }
    }

    private void renderWhatsIncluded() {
        if (layoutWhatsIncluded == null) return;
        layoutWhatsIncluded.removeAllViews();

        renderAdditionalImage(layoutWhatsIncluded);

        for (String point : service.includedPoints) {
            if (point == null || point.trim().isEmpty()) continue;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, 0, 0, 16);

            TextView tvIcon = new TextView(this);
            tvIcon.setText("☑  ");
            tvIcon.setTextColor(Color.parseColor("#2E7D32"));
            tvIcon.setTextSize(15);

            TextView tvText = new TextView(this);
            tvText.setText(point.trim());
            tvText.setTextColor(Color.parseColor("#333333"));
            tvText.setTextSize(14);
            tvText.setLineSpacing(4, 1.1f);

            row.addView(tvIcon);
            row.addView(tvText);
            layoutWhatsIncluded.addView(row);
        }

        // Hide the whole section (heading included) when the admin provided
        // neither included points nor an additional image, so no empty
        // heading or awkward gap remains.
        if (layoutWhatsIncluded.getParent() instanceof LinearLayout) {
            LinearLayout section = (LinearLayout) layoutWhatsIncluded.getParent();
            boolean empty = service.includedPoints.isEmpty()
                    && service.additionalImageB64 == null;
            section.setVisibility(empty ? View.GONE : View.VISIBLE);
        }
    }

    private void renderProcessSteps() {
        if (layoutTreatmentProcess == null) return;
        layoutTreatmentProcess.removeAllViews();

        LinearLayout section = null;
        if (layoutTreatmentProcess.getParent() instanceof LinearLayout) {
            section = (LinearLayout) layoutTreatmentProcess.getParent();
        }

        int displayStep = 0;
        for (String step : service.processSteps) {
            if (step == null || step.trim().isEmpty()) continue;
            displayStep++;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, 0, 0, 16);

            TextView tvNumber = new TextView(this);
            tvNumber.setText(displayStep + ".  ");
            tvNumber.setTextColor(Color.parseColor("#7057D9"));
            tvNumber.setTextSize(15);
            tvNumber.setTypeface(null, android.graphics.Typeface.BOLD);

            TextView tvText = new TextView(this);
            SpannableString span = new SpannableString(step.trim());
            span.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), 0,
                    span.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            tvText.setText(span);
            tvText.setTextColor(Color.parseColor("#333333"));
            tvText.setTextSize(14);
            tvText.setLineSpacing(4, 1.1f);

            row.addView(tvNumber);
            row.addView(tvText);
            layoutTreatmentProcess.addView(row);
        }

        if (section != null) {
            section.setVisibility(
                    displayStep == 0 ? View.GONE : View.VISIBLE);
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

    /** Same wishlist storage as every service screen: users/{uid}/wishlist/{docId}. */
    private void loadWishlistState() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || service == null) {
            renderOptions();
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
                    renderOptions();
                })
                .addOnFailureListener(e -> renderOptions());
    }

    private void addToWishlist(String optionLabel, String price, String docId,
                               ImageView heart, TextView label) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            Toast.makeText(this, "Please log in first", Toast.LENGTH_SHORT).show();
            return;
        }
        wishlistedDocIds.add(docId);
        heart.setColorFilter(Color.parseColor("#E91E63"));
        label.setText("Wishlisted");

        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        Map<String, Object> item = new HashMap<>();
        item.put("serviceName", service.name);
        item.put("optionLabel", optionLabel);
        item.put("serviceType", "dynamic-" + (service.category == null ? "" : service.category));
        item.put("price", price);
        item.put("addedAt", FieldValue.serverTimestamp());

        FirebaseFirestore.getInstance().collection("users")
                .document(uid).collection("wishlist").document(docId)
                .set(item)
                .addOnSuccessListener(aVoid ->
                        Toast.makeText(this, "Added to wishlist", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> {
                    wishlistedDocIds.remove(docId);
                    heart.setColorFilter(Color.parseColor("#BDBDBD"));
                    label.setText("Add to Wishlist");
                    Toast.makeText(this, "Failed to add to wishlist", Toast.LENGTH_SHORT).show();
                });
    }

    private void removeFromWishlist(String optionLabel, String price, String docId,
                                    ImageView heart, TextView label) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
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
                    wishlistedDocIds.add(docId);
                    heart.setColorFilter(Color.parseColor("#E91E63"));
                    label.setText("Wishlisted");
                    Toast.makeText(this, "Failed to remove", Toast.LENGTH_SHORT).show();
                });
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
