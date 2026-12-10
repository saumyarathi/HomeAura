package com.example.homeaura;

import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * DynamicServiceCards — Renders the canonical service catalogue of ONE
 * category into a category screen's {@code dynamicServicesContainer}.
 *
 * After the catalogue reconciliation these cards are the ONLY cards shown on
 * the category screens: the previously hardcoded static cards were removed
 * from the layouts because the exact same services (same names, prices,
 * options, descriptions and images) are now served from their canonical
 * Firestore records — original services through the idempotent
 * LegacyServiceMigration ("legacy_*" IDs, images resolved by
 * {@link ServiceImages}) and admin-created services through
 * AdminServiceFormActivity.
 *
 * Every card opens DynamicServiceDetailActivity with the service's actual
 * document ID, so details, cart and bookings stay tied to that record.
 *
 * The container is fully cleared and rebuilt on every load, so repeated
 * visits or concurrent loads can never accumulate duplicate cards.
 */
public final class DynamicServiceCards {

    private DynamicServiceCards() {}

    /**
     * Fetches the category's canonical services and binds them into the
     * container. Shows an inline notice when nothing could be loaded (e.g.
     * offline) instead of silently leaving the screen empty.
     */
    public static void loadInto(AppCompatActivity activity, LinearLayout container,
                                String category) {
        if (container == null) return;
        DynamicServicesRepository.loadCatalog(category, result ->
                activity.runOnUiThread(() -> bind(activity, container, result)));
    }

    private static void bind(AppCompatActivity activity, LinearLayout container,
                             DynamicServicesRepository.CategoryResult result) {
        if (container == null) return;
        container.removeAllViews();

        if (result.services.isEmpty()) {
            container.addView(makeStatusView(activity,
                    "Services could not be loaded. Check your connection and reopen this screen."));
            return;
        }

        LayoutInflater inflater = LayoutInflater.from(activity);
        for (final DynamicService service : result.services) {
            View card = inflater.inflate(R.layout.item_dynamic_service_card,
                    container, false);

            // Bind the service's own image; never a category-generic fallback.
            ServiceImages.bindCover(card.findViewById(R.id.ivDynamicCover), service);

            TextView tvName = card.findViewById(R.id.tvDynamicName);
            tvName.setText(service.name);

            TextView tvAbout = card.findViewById(R.id.tvDynamicAbout);
            if (service.about == null || service.about.trim().isEmpty()) {
                tvAbout.setVisibility(View.GONE);
            } else {
                tvAbout.setVisibility(View.VISIBLE);
                tvAbout.setText(service.about.trim());
            }

            TextView tvPrice = card.findViewById(R.id.tvDynamicPrice);
            int start = service.startingPrice();
            tvPrice.setText("Starts at ₹" + String.format(java.util.Locale.US, "%,d", start));

            View.OnClickListener open = v -> {
                android.content.Intent intent = new android.content.Intent(activity,
                        DynamicServiceDetailActivity.class);
                intent.putExtra(DynamicServiceDetailActivity.EXTRA_SERVICE_ID, service.id);
                activity.startActivity(intent);
            };
            card.setOnClickListener(open);
            card.findViewById(R.id.tvDynamicViewDetails).setOnClickListener(open);

            container.addView(card);
        }
    }

    /** Neutral inline status message (no image) used for empty/error states. */
    private static TextView makeStatusView(AppCompatActivity activity, String message) {
        TextView tv = new TextView(activity);
        tv.setText(message);
        tv.setTextColor(0xFF756C91);
        tv.setTextSize(13f);
        tv.setPadding(0, dp(activity, 8), 0, dp(activity, 8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFF3F0FB);
        bg.setCornerRadius(dp(activity, 16f));
        tv.setBackground(bg);
        tv.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));
        return tv;
    }

    private static int dp(AppCompatActivity activity, float value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
