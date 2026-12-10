package com.example.homeaura;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * CartActivity — Displays all cart items with dynamic qty +/- controls.
 * Shows appointment scheduling dialog (date &amp; time slot) before payment dialog -> ProcessingPaymentActivity.
 */
public class CartActivity extends AppCompatActivity
        implements CartManager.CartChangeListener {

    private LinearLayout cartItemsContainer;
    private TextView     tvTotal;
    private TextView     tvCartSubtotal;
    private TextView     tvCartPlatformFee;
    private TextView     tvPlatformFeeLabel;
    private FrameLayout  layoutAppointmentOverlay;
    private FrameLayout  layoutPaymentOverlay;
    private Calendar     appointmentCalendar;
    private SimpleDateFormat dateSdf;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cart);

        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        cartItemsContainer       = findViewById(R.id.cartItemsContainer);
        tvTotal                  = findViewById(R.id.tvTotal);
        tvCartSubtotal           = findViewById(R.id.tvCartSubtotal);
        tvCartPlatformFee        = findViewById(R.id.tvCartPlatformFee);
        tvPlatformFeeLabel       = findViewById(R.id.tvPlatformFeeLabel);
        layoutAppointmentOverlay = findViewById(R.id.layoutAppointmentOverlay);
        layoutPaymentOverlay     = findViewById(R.id.layoutPaymentOverlay);

        if (layoutAppointmentOverlay != null) {
            layoutAppointmentOverlay.setOnClickListener(v -> layoutAppointmentOverlay.setVisibility(View.GONE));
        }
        if (layoutPaymentOverlay != null) {
            layoutPaymentOverlay.setOnClickListener(v -> layoutPaymentOverlay.setVisibility(View.GONE));
        }

        CartManager.getInstance().addListener(this);
        renderCart();

        // "Click here to pay" button
        TextView btnPay = findViewById(R.id.btnBookNow);
        btnPay.setText("Click here to pay");
        btnPay.setOnClickListener(v -> {
            if (CartManager.getInstance().getItems().isEmpty()) {
                Toast.makeText(this, "Your cart is empty", Toast.LENGTH_SHORT).show();
                return;
            }
            showAppointmentDialog();
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        CartManager.getInstance().removeListener(this);
    }

    @Override
    public void onCartChanged() {
        runOnUiThread(this::renderCart);
    }

    private void renderCart() {
        cartItemsContainer.removeAllViews();
        List<CartManager.CartItem> items = CartManager.getInstance().getItems();

        LayoutInflater inflater = LayoutInflater.from(this);

        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            CartManager.CartItem item = items.get(i);

            View row = inflater.inflate(R.layout.item_cart, cartItemsContainer, false);

            TextView tvName   = row.findViewById(R.id.tvCartItemName);
            TextView tvOption = row.findViewById(R.id.tvCartItemOption);
            TextView tvPrice  = row.findViewById(R.id.tvCartItemPrice);
            ImageView btnDelete = row.findViewById(R.id.btnDeleteCart);

            tvName.setText(item.serviceName);
            tvOption.setText(item.optionLabel);

            tvPrice.setText("₹" + item.lineTotal());

            // Delete removes this item from the shared cart; listeners re-render totals
            btnDelete.setOnClickListener(v ->
                    CartManager.getInstance().setQuantity(idx, 0));

            cartItemsContainer.addView(row);
        }

        // Bill breakdown: subtotal, platform fee (₹25 × item count), final payable.
        // Re-rendered on every cart change, so totals update on add/remove/qty change.
        int serviceSubtotal = CartManager.getInstance().getTotalPrice();
        int platformFee     = CartManager.getInstance().getPlatformFee();
        int itemCount       = CartManager.getInstance().getTotalItems();

        tvCartSubtotal.setText("₹" + serviceSubtotal);
        if (itemCount > 0) {
            tvPlatformFeeLabel.setText("Platform Fee (" + itemCount + " × ₹25)");
            tvCartPlatformFee.setText("₹" + platformFee);
            tvCartPlatformFee.setVisibility(View.VISIBLE);
        } else {
            tvPlatformFeeLabel.setText("Platform Fee");
            tvCartPlatformFee.setText("₹0");
        }
        tvTotal.setText("₹" + CartManager.getInstance().getFinalPayable());
    }

    private void showAppointmentDialog() {
        if (layoutAppointmentOverlay == null) return;
        layoutAppointmentOverlay.setVisibility(View.VISIBLE);

        LinearLayout layoutSelectDate = layoutAppointmentOverlay.findViewById(R.id.layoutSelectDate);
        TextView tvSelectedDate = layoutAppointmentOverlay.findViewById(R.id.tvSelectedDate);
        RadioGroup radioGroupSlots = layoutAppointmentOverlay.findViewById(R.id.radioGroupSlots);
        RadioButton rbSlot1 = layoutAppointmentOverlay.findViewById(R.id.rbSlot1);
        RadioButton rbSlot2 = layoutAppointmentOverlay.findViewById(R.id.rbSlot2);
        RadioButton rbSlot3 = layoutAppointmentOverlay.findViewById(R.id.rbSlot3);
        RadioButton rbSlot4 = layoutAppointmentOverlay.findViewById(R.id.rbSlot4);
        TextView tvSlotWarning = layoutAppointmentOverlay.findViewById(R.id.tvSlotWarning);
        Button btnContinueToPayment = layoutAppointmentOverlay.findViewById(R.id.btnContinueToPayment);

        if (appointmentCalendar == null) {
            appointmentCalendar = Calendar.getInstance();
        }
        if (dateSdf == null) {
            dateSdf = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
        }
        tvSelectedDate.setText(dateSdf.format(appointmentCalendar.getTime()));

        updateSlotAvailability(appointmentCalendar, rbSlot1, rbSlot2, rbSlot3, rbSlot4, tvSlotWarning, radioGroupSlots, btnContinueToPayment);

        layoutSelectDate.setOnClickListener(v -> {
            DatePickerDialog datePickerDialog = new DatePickerDialog(
                    this,
                    (view, year, month, dayOfMonth) -> {
                        appointmentCalendar.set(Calendar.YEAR, year);
                        appointmentCalendar.set(Calendar.MONTH, month);
                        appointmentCalendar.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                        tvSelectedDate.setText(dateSdf.format(appointmentCalendar.getTime()));
                        updateSlotAvailability(appointmentCalendar, rbSlot1, rbSlot2, rbSlot3, rbSlot4, tvSlotWarning, radioGroupSlots, btnContinueToPayment);
                    },
                    appointmentCalendar.get(Calendar.YEAR),
                    appointmentCalendar.get(Calendar.MONTH),
                    appointmentCalendar.get(Calendar.DAY_OF_MONTH)
            );
            // Disable past dates: allow today and future dates
            Calendar minCal = Calendar.getInstance();
            minCal.set(Calendar.HOUR_OF_DAY, 0);
            minCal.set(Calendar.MINUTE, 0);
            minCal.set(Calendar.SECOND, 0);
            minCal.set(Calendar.MILLISECOND, 0);
            datePickerDialog.getDatePicker().setMinDate(minCal.getTimeInMillis());
            if (datePickerDialog.getWindow() != null) {
                datePickerDialog.getWindow().setWindowAnimations(0);
            }
            datePickerDialog.show();
        });

        btnContinueToPayment.setOnClickListener(v -> {
            int selectedSlotId = radioGroupSlots.getCheckedRadioButtonId();
            if (selectedSlotId == -1) {
                Toast.makeText(this, "Please select an available time slot", Toast.LENGTH_SHORT).show();
                return;
            }

            RadioButton selectedSlotRb = layoutAppointmentOverlay.findViewById(selectedSlotId);
            if (selectedSlotRb == null || !selectedSlotRb.isEnabled()) {
                Toast.makeText(this, "The selected time slot is not available. Please choose another slot.", Toast.LENGTH_SHORT).show();
                return;
            }

            String serviceDate = dateSdf.format(appointmentCalendar.getTime());
            String serviceTimeSlot = selectedSlotRb.getText().toString();
            long serviceDateMillis = appointmentCalendar.getTimeInMillis();

            layoutAppointmentOverlay.setVisibility(View.GONE);
            showPaymentDialog(serviceDate, serviceTimeSlot, serviceDateMillis);
        });
    }

    private void updateSlotAvailability(Calendar selectedCalendar,
                                        RadioButton rbSlot1,
                                        RadioButton rbSlot2,
                                        RadioButton rbSlot3,
                                        RadioButton rbSlot4,
                                        TextView tvSlotWarning,
                                        RadioGroup radioGroupSlots,
                                        Button btnContinueToPayment) {
        Calendar today = Calendar.getInstance();
        boolean isToday = (today.get(Calendar.YEAR) == selectedCalendar.get(Calendar.YEAR) &&
                           today.get(Calendar.DAY_OF_YEAR) == selectedCalendar.get(Calendar.DAY_OF_YEAR));

        int currentHour = today.get(Calendar.HOUR_OF_DAY);

        // Slot 1: 9 AM–11 AM (start time: 9)
        boolean slot1Available = !isToday || (currentHour < 9);
        // Slot 2: 11 AM–1 PM (start time: 11)
        boolean slot2Available = !isToday || (currentHour < 11);
        // Slot 3: 1 PM–4 PM (start time: 13)
        boolean slot3Available = !isToday || (currentHour < 13);
        // Slot 4: 4 PM–7 PM (start time: 16)
        boolean slot4Available = !isToday || (currentHour < 16);

        setSlotState(rbSlot1, slot1Available);
        setSlotState(rbSlot2, slot2Available);
        setSlotState(rbSlot3, slot3Available);
        setSlotState(rbSlot4, slot4Available);

        int checkedId = radioGroupSlots.getCheckedRadioButtonId();
        if ((checkedId == R.id.rbSlot1 && !slot1Available) ||
            (checkedId == R.id.rbSlot2 && !slot2Available) ||
            (checkedId == R.id.rbSlot3 && !slot3Available) ||
            (checkedId == R.id.rbSlot4 && !slot4Available)) {
            radioGroupSlots.clearCheck();
        }

        boolean anySlotAvailable = slot1Available || slot2Available || slot3Available || slot4Available;
        if (!anySlotAvailable) {
            tvSlotWarning.setVisibility(View.VISIBLE);
            btnContinueToPayment.setEnabled(false);
            btnContinueToPayment.setAlpha(0.5f);
        } else {
            tvSlotWarning.setVisibility(View.GONE);
            btnContinueToPayment.setEnabled(true);
            btnContinueToPayment.setAlpha(1.0f);
        }
    }

    private void setSlotState(RadioButton rb, boolean enabled) {
        rb.setEnabled(enabled);
        rb.setAlpha(enabled ? 1.0f : 0.4f);
    }

    private void showPaymentDialog(String serviceDate, String serviceTimeSlot, long serviceDateMillis) {
        if (layoutPaymentOverlay == null) return;
        layoutPaymentOverlay.setVisibility(View.VISIBLE);

        RadioGroup radioGroup  = layoutPaymentOverlay.findViewById(R.id.radioGroupPayment);
        Button     btnPayNow   = layoutPaymentOverlay.findViewById(R.id.btnPayNow);

        btnPayNow.setOnClickListener(v -> {
            int selectedId = radioGroup.getCheckedRadioButtonId();
            if (selectedId == -1) {
                Toast.makeText(this,
                        "pls select mode of payment first to make payment",
                        Toast.LENGTH_SHORT).show();
                return;
            }

            RadioButton selected = layoutPaymentOverlay.findViewById(selectedId);
            String paymentMode = (selected != null) ? selected.getText().toString() : "UPI Apps";

            layoutPaymentOverlay.setVisibility(View.GONE);

            // Open processing screen with appointment info.
            // The amount charged is the exact final payable shown in the cart breakdown:
            // service subtotal + ₹25 platform fee per service item.
            Intent intent = new Intent(this, ProcessingPaymentActivity.class);
            intent.putExtra("totalAmount", CartManager.getInstance().getFinalPayable());
            intent.putExtra("serviceSubtotal", CartManager.getInstance().getTotalPrice());
            intent.putExtra("platformFee", CartManager.getInstance().getPlatformFee());
            intent.putExtra("paymentMode", paymentMode);
            intent.putExtra("serviceDate", serviceDate);
            intent.putExtra("serviceTimeSlot", serviceTimeSlot);
            intent.putExtra("serviceDateMillis", serviceDateMillis);
            startActivity(intent);
        });
    }

    @Override
    public void onBackPressed() {
        if (layoutPaymentOverlay != null && layoutPaymentOverlay.getVisibility() == View.VISIBLE) {
            layoutPaymentOverlay.setVisibility(View.GONE);
            return;
        }
        if (layoutAppointmentOverlay != null && layoutAppointmentOverlay.getVisibility() == View.VISIBLE) {
            layoutAppointmentOverlay.setVisibility(View.GONE);
            return;
        }
        super.onBackPressed();
    }
}
