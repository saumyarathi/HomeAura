package com.example.homeaura;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class BathroomKitchenCatalogueActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_bathroom_kitchen_catalogue);

        // Back button
        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        /* ─── Service 1: Intense Bathroom Cleaning ─── */
        final String bathName     = "Intense Bathroom Cleaning";
        final String bathCategory = "cleaning";
        final String bathDesc     = "Complete removal of hard water stains and deep cleaning of all bathroom fixtures using professional-grade equipment.";
        final String[] bathLabels = {"1 Bathroom", "2 Bathrooms", "3 Bathrooms"};
        final String[] bathPrices = {"₹550",       "₹950",        "₹1,350"};

        // View Details → ServiceOptionActivity
        TextView viewDetailsBath = findViewById(R.id.viewDetailsBath);
        viewDetailsBath.setOnClickListener(v ->
                openServiceOptions(bathName, bathCategory, bathDesc, bathLabels, bathPrices));

        /* ─── Service 2: Dining Table & Chairs Cleaning ─── */
        final String diningName     = "Dining Table & Chairs Cleaning";
        final String diningCategory = "cleaning";
        final String diningDesc     = "Dusting and wet wiping of all dining table surfaces and wet shampooing of cushioned fabric chairs to remove tough stains.";
        final String[] diningLabels = {"4-Seater", "6-Seater", "8-Seater"};
        final String[] diningPrices = {"₹399",      "₹499",     "₹599"};

        // View Details
        TextView viewDetailsDining = findViewById(R.id.viewDetailsDining);
        viewDetailsDining.setOnClickListener(v ->
                openServiceOptions(diningName, diningCategory, diningDesc, diningLabels, diningPrices));
    }

    /** Opens the View Details / pricing-options screen. */
    private void openServiceOptions(String name, String category, String desc,
                                    String[] labels, String[] prices) {
        Intent intent = new Intent(this, ServiceOptionActivity.class);
        intent.putExtra("serviceName",     name);
        intent.putExtra("serviceCategory", category);
        intent.putExtra("description",     desc);
        intent.putExtra("optionLabels",    labels);
        intent.putExtra("optionPrices",    prices);
        startActivity(intent);
    }

}
