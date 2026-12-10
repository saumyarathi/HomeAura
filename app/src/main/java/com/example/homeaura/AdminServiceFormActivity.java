package com.example.homeaura;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AdminServiceFormActivity — Add / Edit form for service catalogue entries.
 *
 * Fields: category (fixed dropdown of the 3 supported categories), cover image
 * (required), optional additional image, name, about, "What's Included" points
 * (multi-row), process steps (multi-row, numbered on the details screen),
 * pricing/booking options (label + optional subtitle + exact price — these map
 * 1:1 onto the existing cart model), and the active toggle.
 *
 * Images are downscaled and stored as Base64 JPEGs inside the Firestore
 * document (see ServiceImageCodec) so the feature works without Firebase
 * Storage, which requires the paid Blaze plan for new buckets.
 */
public class AdminServiceFormActivity extends AppCompatActivity {

    public static final String EXTRA_SERVICE_ID = "extra_service_id";

    private static final int MAX_TOTAL_B64_CHARS = 850_000; // stays under Firestore's 1 MiB doc limit

    private AutoCompleteTextView actvCategory;
    private EditText etServiceName;
    private EditText etAbout;
    private LinearLayout containerIncluded;
    private LinearLayout containerProcess;
    private LinearLayout containerOptions;
    private androidx.appcompat.widget.SwitchCompat switchActive;

    private ImageView ivCoverPreview;
    private ImageView ivAdditionalPreview;
    private Button btnRemoveAdditional;

    private String coverImageB64;
    private String additionalImageB64;

    private String editingServiceId;
    private boolean saving = false;

    private ActivityResultLauncher<String> pickCoverLauncher;
    private ActivityResultLauncher<String> pickAdditionalLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_service_form);

        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        // Draw the purple header behind the status bar; pad content above nav bar.
        AdminUi.applyPurpleHeaderInsets(this,
                findViewById(R.id.adminHeader),
                findViewById(R.id.formScroll));

        // Same client-side guard as the other admin screens (Firestore rules
        // enforce the same restriction server-side once deployed).
        verifyAdminRole();

        actvCategory = findViewById(R.id.actvCategory);
        etServiceName = findViewById(R.id.etServiceName);
        etAbout = findViewById(R.id.etAbout);
        containerIncluded = findViewById(R.id.containerIncluded);
        containerProcess = findViewById(R.id.containerProcess);
        containerOptions = findViewById(R.id.containerOptions);
        switchActive = findViewById(R.id.switchActive);
        ivCoverPreview = findViewById(R.id.ivCoverPreview);
        ivAdditionalPreview = findViewById(R.id.ivAdditionalPreview);
        btnRemoveAdditional = findViewById(R.id.btnRemoveAdditional);

        setupCategoryDropdown();
        setupImagePickers();

        findViewById(R.id.btnPickCover).setOnClickListener(v -> pickCoverLauncher.launch("image/*"));
        findViewById(R.id.btnPickAdditional).setOnClickListener(v ->
                pickAdditionalLauncher.launch("image/*"));
        btnRemoveAdditional.setOnClickListener(v -> {
            additionalImageB64 = null;
            ivAdditionalPreview.setImageDrawable(null);
            btnRemoveAdditional.setVisibility(View.GONE);
        });

        findViewById(R.id.btnAddIncludedPoint).setOnClickListener(v -> addIncludedRow(""));
        findViewById(R.id.btnAddProcessStep).setOnClickListener(v -> addProcessRow(""));
        findViewById(R.id.btnAddOption).setOnClickListener(v -> addOptionRow("", "", ""));

        findViewById(R.id.btnSaveService).setOnClickListener(v -> saveService());

        // Start with one empty row of each list so the form is immediately usable
        addIncludedRow("");
        addProcessRow("");
        addOptionRow("", "", "");

        editingServiceId = getIntent().getStringExtra(EXTRA_SERVICE_ID);
        if (editingServiceId != null && !editingServiceId.isEmpty()) {
            ((TextView) findViewById(R.id.tvFormTitle)).setText("Edit Service");
            ((Button) findViewById(R.id.btnSaveService)).setText("UPDATE SERVICE");
            loadExistingService(editingServiceId);
        }
    }

    private void verifyAdminRole() {
        if (com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() == null) {
            finish();
            return;
        }
        String uid = com.google.firebase.auth.FirebaseAuth.getInstance()
                .getCurrentUser().getUid();
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    String role = doc.exists() ? doc.getString("role") : null;
                    if (role == null || !role.equalsIgnoreCase("admin")) {
                        Toast.makeText(this, "Access denied: Admin privileges required",
                                Toast.LENGTH_SHORT).show();
                        finish();
                    }
                })
                .addOnFailureListener(e -> finish());
    }

    private void setupCategoryDropdown() {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, DynamicService.SUPPORTED_CATEGORIES);
        actvCategory.setAdapter(adapter);
        actvCategory.setThreshold(0);
        actvCategory.setOnClickListener(v -> actvCategory.showDropDown());
        actvCategory.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) actvCategory.showDropDown();
        });
    }

    private void setupImagePickers() {
        pickCoverLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(), uri -> {
                    if (uri != null) encodeAndPreview(uri, true);
                });
        pickAdditionalLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(), uri -> {
                    if (uri != null) encodeAndPreview(uri, false);
                });
    }

    private void encodeAndPreview(Uri uri, boolean isCover) {
        Toast.makeText(this, "Processing image…", Toast.LENGTH_SHORT).show();
        ServiceImageCodec.encodeAsync(this, uri, (b64, error) -> runOnUiThread(() -> {
            if (error != null || b64 == null) {
                Toast.makeText(this,
                        error != null ? error : "Could not process the image",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (isCover) {
                coverImageB64 = b64;
                Bitmap cover = ServiceImageCodec.decode(b64);
                ivCoverPreview.setImageBitmap(cover);
            } else {
                additionalImageB64 = b64;
                Bitmap extra = ServiceImageCodec.decode(b64);
                ivAdditionalPreview.setImageBitmap(extra);
                btnRemoveAdditional.setVisibility(View.VISIBLE);
            }
            checkImageBudget();
        }));
    }

    private void checkImageBudget() {
        int total = (coverImageB64 == null ? 0 : coverImageB64.length())
                + (additionalImageB64 == null ? 0 : additionalImageB64.length());
        if (total > MAX_TOTAL_B64_CHARS) {
            Toast.makeText(this,
                    "The two images together are too large for one Firestore document. "
                            + "Please choose smaller images (the app already compresses them).",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void loadExistingService(String serviceId) {
        DynamicServicesRepository.loadById(serviceId, loaded -> runOnUiThread(() -> {
            if (loaded.isEmpty()) {
                Toast.makeText(this, "Service not found", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            DynamicService s = loaded.get(0);
            actvCategory.setText(s.category, false);
            etServiceName.setText(s.name);
            etAbout.setText(s.about);

            containerIncluded.removeAllViews();
            if (s.includedPoints.isEmpty()) {
                addIncludedRow("");
            } else {
                for (String point : s.includedPoints) addIncludedRow(point);
            }

            containerProcess.removeAllViews();
            if (s.processSteps.isEmpty()) {
                addProcessRow("");
            } else {
                for (String step : s.processSteps) addProcessRow(step);
            }

            containerOptions.removeAllViews();
            if (s.options.isEmpty()) {
                addOptionRow("", "", "");
            } else {
                for (DynamicService.Option o : s.options) {
                    addOptionRow(o.label, o.subtitle, o.price == 0 ? "" : String.valueOf(o.price));
                }
            }

            switchActive.setChecked(s.active);

            coverImageB64 = s.coverImageB64;
            Bitmap cover = ServiceImageCodec.decode(coverImageB64);
            if (cover != null) ivCoverPreview.setImageBitmap(cover);

            additionalImageB64 = s.additionalImageB64;
            Bitmap extra = ServiceImageCodec.decode(additionalImageB64);
            if (extra != null) {
                ivAdditionalPreview.setImageBitmap(extra);
                btnRemoveAdditional.setVisibility(View.VISIBLE);
            }
        }));
    }

    // ————— Dynamic row builders —————

    private void addIncludedRow(String text) {
        View row = LayoutInflater.from(this).inflate(
                R.layout.item_admin_list_field_row, containerIncluded, false);
        EditText et = row.findViewById(R.id.etRowText);
        et.setText(text);
        row.findViewById(R.id.btnRemoveRow).setOnClickListener(v -> {
            containerIncluded.removeView(row);
            if (containerIncluded.getChildCount() == 0) addIncludedRow("");
        });
        containerIncluded.addView(row);
    }

    private void addProcessRow(String text) {
        View row = LayoutInflater.from(this).inflate(
                R.layout.item_admin_list_field_row, containerProcess, false);
        EditText et = row.findViewById(R.id.etRowText);
        et.setText(text);
        row.findViewById(R.id.btnRemoveRow).setOnClickListener(v -> {
            containerProcess.removeView(row);
            if (containerProcess.getChildCount() == 0) addProcessRow("");
        });
        containerProcess.addView(row);
    }

    private void addOptionRow(String label, String subtitle, String price) {
        View row = LayoutInflater.from(this).inflate(
                R.layout.item_admin_option_row, containerOptions, false);
        ((EditText) row.findViewById(R.id.etOptionLabel)).setText(label);
        ((EditText) row.findViewById(R.id.etOptionSubtitle)).setText(subtitle);
        ((EditText) row.findViewById(R.id.etOptionPrice)).setText(price);
        row.findViewById(R.id.btnRemoveOption).setOnClickListener(v -> {
            containerOptions.removeView(row);
            if (containerOptions.getChildCount() == 0) addOptionRow("", "", "");
        });
        containerOptions.addView(row);
    }

    // ————— Validation & save —————

    private List<String> readRowTexts(LinearLayout container) {
        List<String> values = new ArrayList<>();
        for (int i = 0; i < container.getChildCount(); i++) {
            EditText et = container.getChildAt(i).findViewById(R.id.etRowText);
            if (et != null && !et.getText().toString().trim().isEmpty()) {
                values.add(et.getText().toString().trim());
            }
        }
        return values;
    }

    private List<DynamicService.Option> readOptions(List<View> errorRows) {
        List<DynamicService.Option> options = new ArrayList<>();
        for (int i = 0; i < containerOptions.getChildCount(); i++) {
            View row = containerOptions.getChildAt(i);
            EditText etLabel = row.findViewById(R.id.etOptionLabel);
            EditText etSubtitle = row.findViewById(R.id.etOptionSubtitle);
            EditText etPrice = row.findViewById(R.id.etOptionPrice);

            String label = etLabel.getText().toString().trim();
            String subtitle = etSubtitle.getText().toString().trim();
            String priceStr = etPrice.getText().toString().trim();

            if (label.isEmpty() && priceStr.isEmpty() && subtitle.isEmpty()) {
                continue; // fully blank row — ignore
            }
            if (label.isEmpty()) {
                etLabel.setError("Option name is required");
                errorRows.add(row);
                continue;
            }
            int price = 0;
            try {
                price = Integer.parseInt(priceStr);
            } catch (NumberFormatException ignored) {}
            if (price <= 0) {
                etPrice.setError("Enter a valid price");
                errorRows.add(row);
                continue;
            }
            options.add(new DynamicService.Option(label, subtitle, price));
        }
        return options;
    }

    private void saveService() {
        if (saving) return;

        final String category = actvCategory.getText().toString().trim();
        final String name = etServiceName.getText().toString().trim();
        final String about = etAbout.getText().toString().trim();
        final List<String> includedPoints = readRowTexts(containerIncluded);
        final List<String> processSteps = readRowTexts(containerProcess);

        boolean valid = true;
        if (!DynamicService.isSupportedCategory(category)) {
            actvCategory.setError("Select a category from the list");
            actvCategory.requestFocus();
            actvCategory.showDropDown();
            valid = false;
        }
        if (coverImageB64 == null) {
            Toast.makeText(this, "Please choose a cover image", Toast.LENGTH_LONG).show();
            valid = false;
        }
        if (TextUtils.isEmpty(name)) {
            etServiceName.setError("Service name is required");
            etServiceName.requestFocus();
            valid = false;
        }
        if (TextUtils.isEmpty(about)) {
            etAbout.setError("A short description is required");
            etAbout.requestFocus();
            valid = false;
        }
        if (includedPoints.isEmpty()) {
            Toast.makeText(this, "Add at least one “What's Included” point",
                    Toast.LENGTH_LONG).show();
            valid = false;
        }
        if (processSteps.isEmpty()) {
            Toast.makeText(this, "Add at least one process step", Toast.LENGTH_LONG).show();
            valid = false;
        }

        List<View> optionErrorRows = new ArrayList<>();
        final List<DynamicService.Option> options = readOptions(optionErrorRows);
        if (options.isEmpty()) {
            Toast.makeText(this,
                    "Add at least one priced option — a service cannot be booked without pricing",
                    Toast.LENGTH_LONG).show();
            valid = false;
        }
        if (!optionErrorRows.isEmpty()) {
            optionErrorRows.get(0).requestFocus();
            valid = false;
        }

        int imageBudget = (coverImageB64 == null ? 0 : coverImageB64.length())
                + (additionalImageB64 == null ? 0 : additionalImageB64.length());
        if (imageBudget > MAX_TOTAL_B64_CHARS) {
            Toast.makeText(this,
                    "Images exceed the Firestore document limit. Replace one of the images "
                            + "with a smaller photo.", Toast.LENGTH_LONG).show();
            valid = false;
        }

        if (!valid) return;

        setSaving(true);

        // Duplicate-name guard (case-insensitive) inside the same category.
        // Canonical-aware: identities already containing an older canonical
        // record (a migrated "legacy_*" original or an older copy) stay
        // reserved — but editing a record that IS the canonical owner of its
        // identity is always allowed, so legitimate renames/updates succeed.
        FirebaseFirestore.getInstance()
                .collection("services")
                .whereEqualTo("category", category)
                .whereEqualTo("nameLower", name.toLowerCase())
                .get()
                .addOnSuccessListener(snap -> {
                    String selfId = editingServiceId == null ? "" : editingServiceId;
                    boolean duplicate = false;
                    boolean duplicateIsLegacyOriginal = false;
                    for (QueryDocumentSnapshot doc : snap) {
                        if (!selfId.isEmpty() && doc.getId().equals(selfId)) continue;
                        DynamicService other = DynamicService.fromSnapshot(doc);
                        if (!other.active) continue; // inactive copies don't reserve names
                        // A migrated "legacy_*" original always owns its
                        // identity — nobody else may claim the name.
                        if (ServiceImages.isLegacyId(other.id)) {
                            duplicate = true;
                            duplicateIsLegacyOriginal = true;
                            break;
                        }
                        // Creating a NEW record with an active duplicate's
                        // name is blocked. Existing records may be re-saved
                        // (renamed/updated) even while non-legacy duplicate
                        // copies still exist so the admin can fix the exact
                        // record customers see; the catalogue keeps showing
                        // the canonical record regardless.
                        duplicate = selfId.isEmpty();
                        if (duplicate) break;
                    }
                    if (duplicate) {
                        setSaving(false);
                        etServiceName.setError("A service with this name already exists");
                        Toast.makeText(this,
                                duplicateIsLegacyOriginal
                                        ? "This name belongs to the original migrated service. "
                                        + "Edit that record instead, or choose another name."
                                        : "“" + name + "” already exists under " + category
                                        + ". Choose another name.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    writeService(category, name, about, includedPoints, processSteps, options);
                })
                .addOnFailureListener(e -> {
                    // Duplicate check is an extra guard; write anyway if it fails.
                    writeService(category, name, about, includedPoints, processSteps, options);
                });
    }

    private void writeService(String category, String name, String about,
                              List<String> includedPoints, List<String> processSteps,
                              List<DynamicService.Option> options) {
        DynamicService service = new DynamicService();
        service.category = category;
        service.name = name;
        service.about = about;
        service.includedPoints.addAll(includedPoints);
        service.processSteps.addAll(processSteps);
        service.options.addAll(options);
        service.coverImageB64 = coverImageB64;
        service.additionalImageB64 = additionalImageB64;
        service.active = switchActive.isChecked();

        Map<String, Object> doc = service.toDocument();
        doc.put("updatedAt", FieldValue.serverTimestamp());

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        if (editingServiceId != null && !editingServiceId.isEmpty()) {
            db.collection("services").document(editingServiceId)
                    .set(doc, com.google.firebase.firestore.SetOptions.merge())
                    .addOnSuccessListener(aVoid -> onSaveSucceeded(true))
                    .addOnFailureListener(this::onSaveFailed);
        } else {
            doc.put("createdAt", FieldValue.serverTimestamp());
            db.collection("services").document()
                    .set(doc)
                    .addOnSuccessListener(aVoid -> onSaveSucceeded(false))
                    .addOnFailureListener(this::onSaveFailed);
        }
    }

    private void onSaveSucceeded(boolean updated) {
        setSaving(false);
        Toast.makeText(this,
                updated ? "Service updated" : "Service saved — it now appears in the user panel",
                Toast.LENGTH_LONG).show();
        setResult(RESULT_OK);
        finish();
    }

    private void onSaveFailed(Exception e) {
        setSaving(false);
        Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
    }

    private void setSaving(boolean isSaving) {
        saving = isSaving;
        Button btn = findViewById(R.id.btnSaveService);
        btn.setEnabled(!isSaving);
        btn.setText(isSaving
                ? (editingServiceId == null ? "SAVING…" : "UPDATING…")
                : (editingServiceId == null ? "SAVE SERVICE" : "UPDATE SERVICE"));
        btn.setAlpha(isSaving ? 0.6f : 1.0f);
    }
}
