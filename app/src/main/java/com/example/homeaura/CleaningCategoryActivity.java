package com.example.homeaura;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class CleaningCategoryActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cleaning_category);

        View bgDim = findViewById(R.id.bgDim);
        ImageView btnClose = findViewById(R.id.btnClose);
        
        bgDim.setOnClickListener(v -> finish());
        btnClose.setOnClickListener(v -> finish());

        LinearLayout cardBathKitchen = findViewById(R.id.cardBathKitchen);
        LinearLayout cardSofaCarpet = findViewById(R.id.cardSofaCarpet);

        cardBathKitchen.setOnClickListener(v -> {
            Intent intent = new Intent(this, BathroomKitchenCatalogueActivity.class);
            startActivity(intent);
            finish(); // Optional: finish bottom sheet when opening catalogue
        });

        cardSofaCarpet.setOnClickListener(v -> {
            Toast.makeText(this, "Coming soon!", Toast.LENGTH_SHORT).show();
        });
    }
}
