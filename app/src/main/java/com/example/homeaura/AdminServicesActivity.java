package com.example.homeaura;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ImageView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * AdminServicesActivity — Manage Services landing screen.
 *
 * Shows two clear action cards:
 *   1. Add Service  → AdminServiceFormActivity (existing add/edit form)
 *   2. Update / Delete Existing Services → AdminServiceListActivity
 */
public class AdminServicesActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_services);

        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        AdminUi.applyPurpleHeaderInsets(this,
                findViewById(R.id.adminHeader),
                findViewById(R.id.adminRoot));

        // Card 1: Add Service
        findViewById(R.id.cardAddService).setOnClickListener(v ->
                startActivity(new Intent(this, AdminServiceFormActivity.class)));

        // Card 2: Update / Delete Existing Services
        findViewById(R.id.cardManageExisting).setOnClickListener(v ->
                startActivity(new Intent(this, AdminServiceListActivity.class)));
    }
}
