package com.example.homeaura;

import android.os.Bundle;
import android.widget.ImageView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * CleaningServicesListActivity — Shows 4 cleaning service cards.
 * Sofa and Carpet cleaning now open full detail activities (like Bathroom/Dining).
 */
public class CleaningServicesListActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cleaning_services_list);

        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // The full canonical cleaning catalogue — the original Bathroom, Dining,
        // Sofa and Carpet services plus anything the admin adds — is rendered
        // from Firestore in onResume() via DynamicServiceCards, so there is no
        // hardcoded card wiring here.
        DynamicServiceCards.loadInto(this,
                findViewById(R.id.dynamicServicesContainer),
                DynamicService.CATEGORY_CLEANING);
    }
}
