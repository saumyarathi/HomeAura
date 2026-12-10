package com.example.homeaura;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

/**
 * PaymentActivity — Shows 3 payment options (UPI, Cards, Net Banking).
 * On clicking any option, shows a success dialog and clears the cart.
 */
public class PaymentActivity extends AppCompatActivity {

    private int totalAmount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_payment);

        totalAmount = getIntent().getIntExtra("totalAmount", 0);

        TextView tvAmount = findViewById(R.id.tvAmount);
        tvAmount.setText("Total: ₹" + totalAmount);

        // All three options trigger the same simulated success
        findViewById(R.id.cardUPI).setOnClickListener(v ->
                showSuccess("UPI Apps"));
        findViewById(R.id.cardCredit).setOnClickListener(v ->
                showSuccess("Credit & Debit Cards"));
        findViewById(R.id.cardNetBanking).setOnClickListener(v ->
                showSuccess("Net Banking"));
    }

    private void showSuccess(String method) {
        new AlertDialog.Builder(this)
                .setTitle("Payment Successful! 🎉")
                .setMessage("Payment of ₹" + totalAmount +
                        " via " + method + " is successful.\n\nYour booking is confirmed!")
                .setPositiveButton("Done", (d, w) -> {
                    // Clear cart and go back to home
                    CartManager.getInstance().clear();
                    Intent intent = new Intent(this, HomeActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(intent);
                    finish();
                })
                .setCancelable(false)
                .show();
    }
}
