package com.example.homeaura;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Button;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * ServiceOptionActivity — Shows selectable pricing options for a service
 * (e.g. 1 bathroom / 2 bathrooms / 3 bathrooms with dynamic price update).
 *
 * Extras received via Intent:
 *   "serviceName"     - display name of service
 *   "serviceCategory" - category string (e.g. "cleaning")
 *   "description"     - short description
 *   "optionLabels"    - String[] of option labels
 *   "optionPrices"    - String[] of option prices (e.g. "₹550")
 */
public class ServiceOptionActivity extends AppCompatActivity {

    private String serviceName;
    private String serviceCategory;
    private String description;
    private String[] optionLabels;
    private String[] optionPrices;

    private TextView tvServiceName, tvDescription, tvSelectedPrice;
    private LinearLayout optionsContainer;
    private Button btnConfirm;

    private int selectedIndex = 0; // default: first option selected
    private List<View> optionViews = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_service_option);

        // Back button
        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        // Read intent extras
        serviceName     = getIntent().getStringExtra("serviceName");
        serviceCategory = getIntent().getStringExtra("serviceCategory");
        description     = getIntent().getStringExtra("description");
        optionLabels    = getIntent().getStringArrayExtra("optionLabels");
        optionPrices    = getIntent().getStringArrayExtra("optionPrices");

        // Bind views
        tvServiceName   = findViewById(R.id.tvServiceName);
        tvDescription   = findViewById(R.id.tvDescription);
        tvSelectedPrice = findViewById(R.id.tvSelectedPrice);
        optionsContainer = findViewById(R.id.optionsContainer);
        btnConfirm      = findViewById(R.id.btnConfirm);

        // Title bar
        TextView tvTitle = findViewById(R.id.tvTitle);
        if (tvTitle != null && serviceName != null) {
            tvTitle.setText(serviceName);
        }

        // Populate text
        if (serviceName   != null) tvServiceName.setText(serviceName);
        if (description   != null) tvDescription.setText(description);

        // Build option rows
        if (optionLabels != null && optionPrices != null) {
            buildOptions();
        }

        // Confirm → go to BookingConfirmationActivity
        btnConfirm.setOnClickListener(v -> {
            if (optionLabels == null || optionPrices == null
                    || selectedIndex >= optionPrices.length) {
                Toast.makeText(this, "Please select an option", Toast.LENGTH_SHORT).show();
                return;
            }
            String selectedPrice = optionPrices[selectedIndex];
            String selectedLabel = optionLabels[selectedIndex];

            Intent intent = new Intent(this, BookingConfirmationActivity.class);
            intent.putExtra("serviceName",     serviceName + " — " + selectedLabel);
            intent.putExtra("serviceCategory", serviceCategory);
            intent.putExtra("price",           selectedPrice);
            startActivity(intent);
        });
    }

    /** Inflate one row per option and wire selection logic. */
    private void buildOptions() {
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < optionLabels.length; i++) {
            final int idx = i;
            View row = inflater.inflate(R.layout.item_service_option, optionsContainer, false);

            TextView tvLabel = row.findViewById(R.id.tvOptionLabel);
            TextView tvPrice = row.findViewById(R.id.tvOptionPrice);
            ImageView ivRadio = row.findViewById(R.id.ivRadio);

            tvLabel.setText(optionLabels[i]);
            tvPrice.setText(optionPrices[i]);

            // Apply initial selection state
            applySelectionState(row, ivRadio, i == selectedIndex);

            row.setOnClickListener(v -> {
                selectedIndex = idx;
                refreshSelection();
                tvSelectedPrice.setText(optionPrices[idx]);
            });

            optionsContainer.addView(row);
            optionViews.add(row);
        }

        // Set initial selected price
        if (optionPrices.length > 0) {
            tvSelectedPrice.setText(optionPrices[selectedIndex]);
        }
    }

    /** Update backgrounds and radio icons for all rows. */
    private void refreshSelection() {
        for (int i = 0; i < optionViews.size(); i++) {
            View row = optionViews.get(i);
            ImageView ivRadio = row.findViewById(R.id.ivRadio);
            applySelectionState(row, ivRadio, i == selectedIndex);
        }
    }

    private void applySelectionState(View row, ImageView ivRadio, boolean selected) {
        if (selected) {
            row.setBackground(getResources().getDrawable(R.drawable.bg_option_item_selected, null));
            ivRadio.setImageResource(R.drawable.ic_radio_selected);
        } else {
            row.setBackground(getResources().getDrawable(R.drawable.bg_option_item, null));
            ivRadio.setImageResource(R.drawable.ic_radio_unselected);
        }
    }
}
