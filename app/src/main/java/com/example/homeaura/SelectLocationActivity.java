package com.example.homeaura;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * SelectLocationActivity — Urban Company styled location selection.
 * Top search box: "Search for your location/society/apartment" with back button.
 * "Use current location" button with GPS crosshair target icon.
 * Interactive Leaflet Map with draggable pin & search suggestions.
 * Confirms with: "Are you sure you want to set this as your permanent location?"
 * Automatically updates user profile in Firestore and syncs across Home and Profile.
 */
public class SelectLocationActivity extends AppCompatActivity {

    private static final String TAG = "HomeAuraLocationDebug";

    public static final String EXTRA_PERMANENT_ADDRESS = "permanentAddress";
    public static final String EXTRA_HOUSE = "house";
    public static final String EXTRA_STREET = "street";
    public static final String EXTRA_CITY = "city";
    public static final String EXTRA_STATE = "state";
    public static final String EXTRA_PIN = "pin";
    public static final String EXTRA_LATITUDE = "latitude";
    public static final String EXTRA_LONGITUDE = "longitude";

    private static final int LOCATION_PERMISSION_REQUEST = 1001;

    // Views
    private ImageView btnBack;
    private EditText etSearchLocation;
    private ImageView btnClearSearch;
    private ProgressBar searchProgressBar;
    private LinearLayout layoutUseCurrentLocation;

    private ScrollView layoutSearchResultsScroll;
    private LinearLayout layoutSearchResults;

    private WebView mapWebView;
    private FloatingActionButton btnMyLocation;
    private TextView tvSelectedAddress;
    private TextView tvSelectedDetails;
    private Button btnConfirmLocation;

    // Default to user's real detected region (Gurugram / Delhi NCR, India)
    private double currentLat = 28.4597;
    private double currentLng = 77.0282;
    private boolean locationHasBeenSet = false;

    private String selectedAddress = "";
    private String selectedHouse = "";
    private String selectedStreet = "";
    private String selectedCity = "";
    private String selectedState = "";
    private String selectedPin = "";

    private boolean isMapReady = false;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable searchDebounceRunnable;
    private AlertDialog detectingDialog;
    private FusedLocationProviderClient fusedLocationClient;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_select_location);

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        initViews();
        setupSearch();
        setupUseCurrentLocation();
        setupWebView();
        setupMyLocationButton();

        btnConfirmLocation.setOnClickListener(v -> showConfirmationPopup());

        // Load existing saved location from profile, or detect current location
        loadInitialLocation();
    }

    private void initViews() {
        btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        etSearchLocation = findViewById(R.id.etSearchLocation);
        btnClearSearch = findViewById(R.id.btnClearSearch);
        searchProgressBar = findViewById(R.id.searchProgressBar);
        layoutUseCurrentLocation = findViewById(R.id.layoutUseCurrentLocation);

        layoutSearchResultsScroll = findViewById(R.id.layoutSearchResultsScroll);
        layoutSearchResults = findViewById(R.id.layoutSearchResults);

        mapWebView = findViewById(R.id.mapWebView);
        btnMyLocation = findViewById(R.id.btnMyLocation);
        tvSelectedAddress = findViewById(R.id.tvSelectedAddress);
        tvSelectedDetails = findViewById(R.id.tvSelectedDetails);
        btnConfirmLocation = findViewById(R.id.btnConfirmLocation);

        tvSelectedAddress.setText("Tap 'Use current location' or pin the map to select");
    }

    private void setupSearch() {
        btnClearSearch.setOnClickListener(v -> {
            etSearchLocation.setText("");
            layoutSearchResults.removeAllViews();
            layoutSearchResultsScroll.setVisibility(View.GONE);
            btnClearSearch.setVisibility(View.GONE);
        });

        etSearchLocation.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString().trim();
                if (query.isEmpty()) {
                    btnClearSearch.setVisibility(View.GONE);
                    layoutSearchResults.removeAllViews();
                    layoutSearchResultsScroll.setVisibility(View.GONE);
                    if (searchDebounceRunnable != null) {
                        mainHandler.removeCallbacks(searchDebounceRunnable);
                    }
                } else {
                    btnClearSearch.setVisibility(View.VISIBLE);
                    if (searchDebounceRunnable != null) {
                        mainHandler.removeCallbacks(searchDebounceRunnable);
                    }
                    searchDebounceRunnable = () -> performSearch(query);
                    mainHandler.postDelayed(searchDebounceRunnable, 350);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        etSearchLocation.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                String query = etSearchLocation.getText().toString().trim();
                if (!query.isEmpty()) {
                    if (searchDebounceRunnable != null) {
                        mainHandler.removeCallbacks(searchDebounceRunnable);
                    }
                    performSearch(query);
                }
                hideKeyboard();
                return true;
            }
            return false;
        });
    }

    private void setupUseCurrentLocation() {
        layoutUseCurrentLocation.setOnClickListener(v -> {
            hideKeyboard();
            layoutSearchResultsScroll.setVisibility(View.GONE);
            checkAndRequestLocationPermission(true);
        });
    }

    private static class SearchItem {
        final String title;
        final String subtitle;
        final double lat;
        final double lng;

        SearchItem(String title, String subtitle, double lat, double lng) {
            this.title = title;
            this.subtitle = subtitle;
            this.lat = lat;
            this.lng = lng;
        }
    }

    private void performSearch(String query) {
        if (query.isEmpty()) return;

        searchProgressBar.setVisibility(View.VISIBLE);

        new Thread(() -> {
            List<SearchItem> items = new ArrayList<>();

            // 1. Android Geocoder
            try {
                Geocoder geocoder = new Geocoder(SelectLocationActivity.this, Locale.getDefault());
                List<Address> results = geocoder.getFromLocationName(query, 6);
                if (results != null && !results.isEmpty()) {
                    for (Address addr : results) {
                        String title = addr.getFeatureName() != null ? addr.getFeatureName() : "";
                        if (title.isEmpty() && addr.getSubLocality() != null) {
                            title = addr.getSubLocality();
                        }
                        if (title.isEmpty() && addr.getLocality() != null) {
                            title = addr.getLocality();
                        }
                        if (title.isEmpty()) title = query;

                        StringBuilder sub = new StringBuilder();
                        if (addr.getMaxAddressLineIndex() >= 0) {
                            sub.append(addr.getAddressLine(0));
                        } else {
                            if (addr.getLocality() != null) sub.append(addr.getLocality()).append(", ");
                            if (addr.getAdminArea() != null) sub.append(addr.getAdminArea());
                            if (addr.getPostalCode() != null) sub.append(" - ").append(addr.getPostalCode());
                        }

                        items.add(new SearchItem(title, sub.toString().trim(), addr.getLatitude(), addr.getLongitude()));
                    }
                }
            } catch (Exception ignored) {}

            // 2. Photon Geocoding (fast autocomplete for cities, areas, societies)
            if (items.isEmpty()) {
                try {
                    String encodedQuery = java.net.URLEncoder.encode(query, "UTF-8");
                    URL url = new URL("https://photon.komoot.io/api/?q=" + encodedQuery + "&limit=8");
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestProperty("User-Agent", "HomeAura-Android/1.0");
                    conn.setConnectTimeout(5000);
                    conn.setReadTimeout(5000);

                    if (conn.getResponseCode() == 200) {
                        BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                        StringBuilder response = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) response.append(line);
                        reader.close();

                        JSONObject json = new JSONObject(response.toString());
                        JSONArray features = json.optJSONArray("features");
                        if (features != null) {
                            for (int i = 0; i < features.length(); i++) {
                                JSONObject feat = features.getJSONObject(i);
                                JSONObject props = feat.optJSONObject("properties");
                                JSONObject geom = feat.optJSONObject("geometry");
                                if (props == null || geom == null) continue;

                                JSONArray coords = geom.optJSONArray("coordinates");
                                if (coords == null || coords.length() < 2) continue;
                                double lng = coords.getDouble(0);
                                double lat = coords.getDouble(1);

                                String title = props.optString("name", "");
                                if (title.isEmpty()) title = props.optString("street", query);

                                StringBuilder sub = new StringBuilder();
                                if (props.has("street") && !props.optString("street").equals(title)) {
                                    sub.append(props.optString("street")).append(", ");
                                }
                                if (props.has("district")) sub.append(props.optString("district")).append(", ");
                                if (props.has("city")) sub.append(props.optString("city")).append(", ");
                                if (props.has("state")) sub.append(props.optString("state")).append(" ");
                                if (props.has("postcode")) sub.append(props.optString("postcode")).append("- ");
                                if (props.has("country")) sub.append(props.optString("country"));

                                String subStr = sub.toString().trim();
                                if (subStr.endsWith(",")) subStr = subStr.substring(0, subStr.length() - 1);
                                if (subStr.isEmpty()) subStr = title;

                                items.add(new SearchItem(title, subStr, lat, lng));
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }

            // 3. OSM Nominatim Fallback if still empty
            if (items.isEmpty()) {
                try {
                    String encodedQuery = java.net.URLEncoder.encode(query, "UTF-8");
                    URL url = new URL("https://nominatim.openstreetmap.org/search?q=" + encodedQuery + "&format=json&limit=6");
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestProperty("User-Agent", "HomeAura-Android-App/1.0 (contact: support@homeaura.app)");
                    conn.setConnectTimeout(5000);
                    conn.setReadTimeout(5000);

                    if (conn.getResponseCode() == 200) {
                        BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                        StringBuilder response = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) response.append(line);
                        reader.close();

                        JSONArray array = new JSONArray(response.toString());
                        for (int i = 0; i < array.length(); i++) {
                            JSONObject obj = array.getJSONObject(i);
                            String displayName = obj.optString("display_name", query);
                            String[] parts = displayName.split(",", 2);
                            String title = parts[0].trim();
                            String sub = parts.length > 1 ? parts[1].trim() : displayName;
                            double lat = obj.getDouble("lat");
                            double lng = obj.getDouble("lon");
                            items.add(new SearchItem(title, sub, lat, lng));
                        }
                    }
                } catch (Exception ignored) {}
            }

            mainHandler.post(() -> {
                searchProgressBar.setVisibility(View.GONE);
                displaySearchResults(items);
            });
        }).start();
    }

    private void displaySearchResults(List<SearchItem> items) {
        layoutSearchResults.removeAllViews();

        if (items.isEmpty()) {
            layoutSearchResultsScroll.setVisibility(View.GONE);
            Toast.makeText(this, "No matching locations found", Toast.LENGTH_SHORT).show();
            return;
        }

        layoutSearchResultsScroll.setVisibility(View.VISIBLE);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (SearchItem item : items) {
            View itemView = inflater.inflate(R.layout.item_location_suggestion, layoutSearchResults, false);
            TextView tvTitle = itemView.findViewById(R.id.tvSuggestionTitle);
            TextView tvSubtitle = itemView.findViewById(R.id.tvSuggestionSubtitle);

            tvTitle.setText(item.title);
            tvSubtitle.setText(item.subtitle);

            itemView.setOnClickListener(v -> {
                hideKeyboard();
                layoutSearchResultsScroll.setVisibility(View.GONE);
                moveMapTo(item.lat, item.lng, 16);
                handleLocationChanged(item.lat, item.lng, false);
            });

            layoutSearchResults.addView(itemView);

            // Add separator
            View sep = new View(this);
            sep.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1));
            sep.setBackgroundColor(0xFFEEEEEE);
            layoutSearchResults.addView(sep);
        }
    }

    private void setupWebView() {
        WebSettings settings = mapWebView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setGeolocationEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setUserAgentString("Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.0.0 Mobile Safari/537.36 HomeAura/1.0");

        mapWebView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onLocationChanged(double lat, double lng) {
                mainHandler.post(() -> handleLocationChanged(lat, lng, false));
            }

            @JavascriptInterface
            public void onMapReady() {
                mainHandler.post(() -> {
                    isMapReady = true;
                    // Only move the map camera when a valid real location has already been established
                    // (either loaded from Firestore or obtained from device GPS).
                    // Do NOT trigger handleLocationChanged with the hardcoded default coordinates.
                    if (locationHasBeenSet) {
                        moveMapTo(currentLat, currentLng, 16);
                    }
                    // If no location is set yet, loadInitialLocation() will call detectLocation()
                    // which will obtain actual GPS and then call moveMapTo() + handleLocationChanged().
                });
            }
        }, "AndroidBridge");

        String html = "<!DOCTYPE html>\n" +
                "<html>\n" +
                "<head>\n" +
                "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no\" />\n" +
                "  <link rel=\"stylesheet\" href=\"https://unpkg.com/leaflet@1.9.4/dist/leaflet.css\" />\n" +
                "  <script src=\"https://unpkg.com/leaflet@1.9.4/dist/leaflet.js\"></script>\n" +
                "  <style>\n" +
                "    html, body, #map { height: 100%; width: 100%; margin: 0; padding: 0; background: #F3F0FF; }\n" +
                "    .leaflet-control-attribution { display: none !important; }\n" +
                "  </style>\n" +
                "</head>\n" +
                "<body>\n" +
                "  <div id=\"map\"></div>\n" +
                "  <script>\n" +
                "    var map = L.map('map', { zoomControl: false }).setView([" + currentLat + ", " + currentLng + "], 15);\n" +
                "    L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}', {\n" +
                "      maxZoom: 19\n" +
                "    }).addTo(map);\n" +
                "\n" +
                "    var pinIcon = L.icon({\n" +
                "      iconUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon.png',\n" +
                "      shadowUrl: 'https://unpkg.com/leaflet@1.9.4/dist/images/marker-shadow.png',\n" +
                "      iconSize: [25, 41],\n" +
                "      iconAnchor: [12, 41],\n" +
                "      popupAnchor: [1, -34]\n" +
                "    });\n" +
                "\n" +
                "    var marker = L.marker([" + currentLat + ", " + currentLng + "], { draggable: true, icon: pinIcon }).addTo(map);\n" +
                "\n" +
                "    marker.on('dragend', function(e) {\n" +
                "      var pos = marker.getLatLng();\n" +
                "      if (window.AndroidBridge) {\n" +
                "        window.AndroidBridge.onLocationChanged(pos.lat, pos.lng);\n" +
                "      }\n" +
                "    });\n" +
                "\n" +
                "    map.on('click', function(e) {\n" +
                "      marker.setLatLng([e.latlng.lat, e.latlng.lng]);\n" +
                "      map.panTo([e.latlng.lat, e.latlng.lng]);\n" +
                "      if (window.AndroidBridge) {\n" +
                "        window.AndroidBridge.onLocationChanged(e.latlng.lat, e.latlng.lng);\n" +
                "      }\n" +
                "    });\n" +
                "\n" +
                "    function setMarker(lat, lng, zoom) {\n" +
                "      marker.setLatLng([lat, lng]);\n" +
                "      map.setView([lat, lng], zoom || map.getZoom());\n" +
                "    }\n" +
                "\n" +
                "    if (window.AndroidBridge) {\n" +
                "      window.AndroidBridge.onMapReady();\n" +
                "    }\n" +
                "  </script>\n" +
                "</body>\n" +
                "</html>";

        mapWebView.loadDataWithBaseURL("https://openstreetmap.org", html, "text/html", "UTF-8", null);
    }

    private void moveMapTo(double lat, double lng, int zoom) {
        currentLat = lat;
        currentLng = lng;
        Log.d(TAG, "Map camera moving to coordinates: lat=" + lat + ", lng=" + lng + ", zoom=" + zoom);
        Log.d(TAG, "Map marker positioned at coordinates: lat=" + lat + ", lng=" + lng);
        if (mapWebView != null) {
            mapWebView.evaluateJavascript("setMarker(" + lat + ", " + lng + ", " + zoom + ");", null);
        }
    }

    private void handleLocationChanged(double lat, double lng, boolean promptConfirmationAfterGeocode) {
        currentLat = lat;
        currentLng = lng;
        locationHasBeenSet = true;
        Log.d(TAG, "Reverse geocoding submitted for coordinates: lat=" + lat + ", lng=" + lng);
        tvSelectedAddress.setText("Fetching address...");
        tvSelectedDetails.setText(String.format(Locale.US, "Lat: %.4f, Lng: %.4f", lat, lng));

        new Thread(() -> {
            boolean success = false;
            try {
                Geocoder geocoder = new Geocoder(SelectLocationActivity.this, Locale.getDefault());
                List<Address> addresses = geocoder.getFromLocation(lat, lng, 1);
                if (addresses != null && !addresses.isEmpty()) {
                    Address addr = addresses.get(0);
                    parseAddress(addr);
                    success = true;
                }
            } catch (Exception ignored) {}

            if (!success) {
                reverseGeocodeFallback(lat, lng);
            } else {
                updateAddressUi();
            }

            if (promptConfirmationAfterGeocode) {
                mainHandler.post(this::showConfirmationPopup);
            }
        }).start();
    }

    private void parseAddress(Address addr) {
        selectedHouse = addr.getFeatureName() != null ? addr.getFeatureName() : "";
        selectedStreet = addr.getThoroughfare() != null ? addr.getThoroughfare() : "";
        if (selectedStreet.isEmpty() && addr.getSubLocality() != null) {
            selectedStreet = addr.getSubLocality();
        }
        selectedCity = addr.getLocality() != null ? addr.getLocality() : (addr.getSubAdminArea() != null ? addr.getSubAdminArea() : "");
        selectedState = addr.getAdminArea() != null ? addr.getAdminArea() : "";
        selectedPin = addr.getPostalCode() != null ? addr.getPostalCode() : "";

        StringBuilder full = new StringBuilder();
        if (addr.getMaxAddressLineIndex() >= 0) {
            full.append(addr.getAddressLine(0));
        } else {
            if (!selectedHouse.isEmpty()) full.append(selectedHouse).append(", ");
            if (!selectedStreet.isEmpty()) full.append(selectedStreet).append(", ");
            if (!selectedCity.isEmpty()) full.append(selectedCity).append(", ");
            if (!selectedState.isEmpty()) full.append(selectedState).append(" ");
            if (!selectedPin.isEmpty()) full.append("- ").append(selectedPin);
        }
        selectedAddress = full.toString().trim();
    }

    private void reverseGeocodeFallback(double lat, double lng) {
        boolean parsed = false;
        // 1. Photon Reverse Geocoding
        try {
            URL url = new URL("https://photon.komoot.io/reverse?lat=" + lat + "&lon=" + lng);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestProperty("User-Agent", "HomeAura-Android/1.0");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);

            if (conn.getResponseCode() == 200) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) response.append(line);
                reader.close();

                JSONObject json = new JSONObject(response.toString());
                JSONArray features = json.optJSONArray("features");
                if (features != null && features.length() > 0) {
                    JSONObject props = features.getJSONObject(0).optJSONObject("properties");
                    if (props != null) {
                        selectedHouse = props.optString("housenumber", props.optString("name", ""));
                        selectedStreet = props.optString("street", props.optString("locality", ""));
                        selectedCity = props.optString("city", props.optString("district", ""));
                        selectedState = props.optString("state", "");
                        selectedPin = props.optString("postcode", "");

                        StringBuilder full = new StringBuilder();
                        if (props.has("name")) full.append(props.optString("name")).append(", ");
                        if (props.has("street") && !props.optString("street").equals(props.optString("name"))) {
                            full.append(props.optString("street")).append(", ");
                        }
                        if (!selectedCity.isEmpty()) full.append(selectedCity).append(", ");
                        if (!selectedState.isEmpty()) full.append(selectedState).append(" ");
                        if (!selectedPin.isEmpty()) full.append("- ").append(selectedPin);
                        if (props.has("country")) full.append(", ").append(props.optString("country"));

                        selectedAddress = full.toString().trim();
                        if (selectedAddress.endsWith(",")) selectedAddress = selectedAddress.substring(0, selectedAddress.length() - 1);
                        parsed = true;
                    }
                }
            }
        } catch (Exception ignored) {}

        // 2. OSM Nominatim Fallback
        if (!parsed) {
            try {
                URL url = new URL("https://nominatim.openstreetmap.org/reverse?format=json&lat=" + lat + "&lon=" + lng);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestProperty("User-Agent", "HomeAura-Android-App/1.0 (contact: support@homeaura.app)");
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);

                if (conn.getResponseCode() == 200) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder response = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) response.append(line);
                    reader.close();

                    JSONObject json = new JSONObject(response.toString());
                    selectedAddress = json.optString("display_name", "Selected Location");
                    JSONObject addressObj = json.optJSONObject("address");
                    if (addressObj != null) {
                        selectedHouse = addressObj.optString("house_number", "");
                        selectedStreet = addressObj.optString("road", addressObj.optString("suburb", ""));
                        selectedCity = addressObj.optString("city", addressObj.optString("town", addressObj.optString("village", "")));
                        selectedState = addressObj.optString("state", "");
                        selectedPin = addressObj.optString("postcode", "");
                    }
                    parsed = true;
                }
            } catch (Exception ignored) {}
        }

        if (!parsed) {
            selectedAddress = String.format(Locale.US, "Location (%.4f, %.4f)", lat, lng);
        }

        updateAddressUi();
    }

    private void updateAddressUi() {
        mainHandler.post(() -> {
            if (selectedAddress.isEmpty()) {
                selectedAddress = String.format(Locale.US, "Location (%.4f, %.4f)", currentLat, currentLng);
            }
            Log.d(TAG, "Reverse geocoding returned address: '" + selectedAddress + "' for lat=" + currentLat + ", lng=" + currentLng);
            tvSelectedAddress.setText(selectedAddress);

            StringBuilder details = new StringBuilder();
            if (!selectedCity.isEmpty()) details.append(selectedCity);
            if (!selectedState.isEmpty()) {
                if (details.length() > 0) details.append(", ");
                details.append(selectedState);
            }
            if (!selectedPin.isEmpty()) {
                if (details.length() > 0) details.append(" - ");
                details.append(selectedPin);
            }
            tvSelectedDetails.setText(details.toString());
        });
    }

    private void setupMyLocationButton() {
        btnMyLocation.setOnClickListener(v -> checkAndRequestLocationPermission(true));
    }

    /**
     * Load initial location:
     * 1. If user already has a saved permanent address in Firestore, display and center on it.
     * 2. If not saved yet, auto-detect location.
     */
    private void loadInitialLocation() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            FirebaseFirestore.getInstance().collection("users")
                    .document(user.getUid())
                    .get()
                    .addOnSuccessListener(doc -> {
                        if (doc.exists()) {
                            Double lat = doc.getDouble("latitude");
                            Double lng = doc.getDouble("longitude");
                            String addr = doc.getString("permanentAddress");

                            if (lat != null && lng != null && isValidCoordinates(lat, lng) && !isDummyEmulatorLocation(lat, lng)) {
                                currentLat = lat;
                                currentLng = lng;
                                selectedAddress = addr != null ? addr : "";
                                selectedHouse = doc.getString("house") != null ? doc.getString("house") : "";
                                selectedStreet = doc.getString("street") != null ? doc.getString("street") : "";
                                selectedCity = doc.getString("city") != null ? doc.getString("city") : "";
                                selectedState = doc.getString("state") != null ? doc.getString("state") : "";
                                selectedPin = doc.getString("pin") != null ? doc.getString("pin") : "";
                                locationHasBeenSet = true;

                                updateAddressUi();
                                if (isMapReady) {
                                    moveMapTo(currentLat, currentLng, 16);
                                }
                                return;
                            }
                        }
                        // If no valid saved location in profile, detect location
                        detectLocation(false);
                    })
                    .addOnFailureListener(e -> detectLocation(false));
        } else {
            detectLocation(false);
        }
    }

    private boolean isValidCoordinates(double lat, double lng) {
        return lat != 0.0 && lng != 0.0 && lat >= -90.0 && lat <= 90.0 && lng >= -180.0 && lng <= 180.0;
    }

    private boolean isDummyEmulatorLocation(double lat, double lng) {
        // Android Emulator defaults to Googleplex HQ: 37.4219983, -122.084
        return Math.abs(lat - 37.42199) < 0.05 && Math.abs(lng - (-122.084)) < 0.05;
    }

    private void checkAndRequestLocationPermission(boolean userInitiated) {
        boolean fineGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean coarseGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        Log.d(TAG, "checkAndRequestLocationPermission: ACCESS_FINE_LOCATION=" + fineGranted + ", ACCESS_COARSE_LOCATION=" + coarseGranted + ", userInitiated=" + userInitiated);

        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        boolean isGpsEnabled = lm != null && lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
        boolean isNetworkEnabled = lm != null && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        Log.d(TAG, "Device Location Services enabled: GPS_PROVIDER=" + isGpsEnabled + ", NETWORK_PROVIDER=" + isNetworkEnabled);

        // Prompt user if Location/GPS services are completely disabled
        if (userInitiated && !isGpsEnabled && !isNetworkEnabled) {
            new AlertDialog.Builder(this)
                    .setTitle("Location Services Disabled")
                    .setMessage("Please enable Location (GPS) in your device settings to detect your current position, or select your location manually on the map.")
                    .setPositiveButton("Settings", (dialog, which) -> {
                        startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                    })
                    .setNegativeButton("Select Manually", (dialog, which) -> dialog.dismiss())
                    .show();
            return;
        }

        if (fineGranted) {
            detectLocation(userInitiated);
        } else if (coarseGranted && userInitiated) {
            // Explain approximate location limitation and allow user to request precise or continue
            new AlertDialog.Builder(this)
                    .setTitle("Precise Location Recommended")
                    .setMessage("You have granted approximate location access. Precise location is recommended for accurate service delivery. Would you like to grant precise location access?")
                    .setPositiveButton("Grant Precise", (dialog, which) -> {
                        ActivityCompat.requestPermissions(
                                this,
                                new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                                LOCATION_PERMISSION_REQUEST
                        );
                    })
                    .setNegativeButton("Use Approximate", (dialog, which) -> detectLocation(userInitiated))
                    .show();
        } else {
            Log.d(TAG, "Requesting location permissions from user...");
            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    LOCATION_PERMISSION_REQUEST
            );
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Log.d(TAG, "onRequestPermissionsResult: granted=" + granted);
            if (granted) {
                detectLocation(true);
            } else {
                Log.w(TAG, "onRequestPermissionsResult: Permission denied by user.");
                new AlertDialog.Builder(this)
                        .setTitle("Location Permission Needed")
                        .setMessage("Location permission is required to automatically detect your location. You can enable it in Settings or select your location manually on the map.")
                        .setPositiveButton("Settings", (dialog, which) -> {
                            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                            intent.setData(Uri.fromParts("package", getPackageName(), null));
                            startActivity(intent);
                        })
                        .setNegativeButton("Select Manually", (dialog, which) -> dialog.dismiss())
                        .show();
            }
        }
    }

    /**
     * Detects real device location using Google Play Services Fused Location Provider.
     * Requests high-accuracy fresh location from GPS, with last-known fallback.
     */
    private void detectLocation(boolean userInitiated) {
        Log.d(TAG, "detectLocation() started. userInitiated=" + userInitiated);
        if (userInitiated) {
            detectingDialog = new AlertDialog.Builder(this)
                    .setTitle("Detecting Location")
                    .setMessage("Finding your current location...")
                    .setCancelable(false)
                    .show();
        }

        boolean fineGranted = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarseGranted = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        Log.d(TAG, "detectLocation permissions: fine=" + fineGranted + ", coarse=" + coarseGranted);

        if (!fineGranted && !coarseGranted) {
            Log.w(TAG, "No location permission granted.");
            handleLocationUnavailable(userInitiated);
            return;
        }

        // 1. Google Play Services Fused Location Provider with 12s timeout
        try {
            CancellationTokenSource cts = new CancellationTokenSource();
            Runnable timeoutRunnable = () -> {
                Log.w(TAG, "FusedLocationProviderClient timed out after 12s, cancelling token.");
                cts.cancel();
            };
            mainHandler.postDelayed(timeoutRunnable, 12000);

            Log.d(TAG, "Calling fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY)");
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.getToken())
                    .addOnSuccessListener(location -> {
                        mainHandler.removeCallbacks(timeoutRunnable);
                        if (location != null && isValidCoordinates(location.getLatitude(), location.getLongitude())) {
                            long ageMs = System.currentTimeMillis() - location.getTime();
                            boolean isMock = location.isMock();
                            boolean isDummy = isDummyEmulatorLocation(location.getLatitude(), location.getLongitude());
                            Log.d(TAG, "Fresh location returned: lat=" + location.getLatitude()
                                    + ", lng=" + location.getLongitude()
                                    + ", accuracy=" + location.getAccuracy() + "m"
                                    + ", age=" + ageMs + "ms, isMock=" + isMock
                                    + ", isDummyEmulator=" + isDummy);

                            if (!isDummy) {
                                dismissDetectingDialog();
                                moveMapTo(location.getLatitude(), location.getLongitude(), 16);
                                handleLocationChanged(location.getLatitude(), location.getLongitude(), false);
                                return;
                            } else {
                                Log.w(TAG, "Fresh location matched default emulator coordinates (Googleplex HQ).");
                            }
                        } else {
                            Log.w(TAG, "fusedLocationClient.getCurrentLocation returned null or invalid!");
                        }

                        // Try getLastLocation as fast fallback
                        Log.d(TAG, "Calling fusedLocationClient.getLastLocation()");
                        fusedLocationClient.getLastLocation().addOnSuccessListener(lastLoc -> {
                            if (lastLoc != null && isValidCoordinates(lastLoc.getLatitude(), lastLoc.getLongitude())) {
                                long ageMs = System.currentTimeMillis() - lastLoc.getTime();
                                boolean isMock = lastLoc.isMock();
                                boolean isDummy = isDummyEmulatorLocation(lastLoc.getLatitude(), lastLoc.getLongitude());
                                Log.d(TAG, "Cached/last-known location returned: lat=" + lastLoc.getLatitude()
                                        + ", lng=" + lastLoc.getLongitude()
                                        + ", accuracy=" + lastLoc.getAccuracy() + "m"
                                        + ", age=" + ageMs + "ms, isMock=" + isMock
                                        + ", isDummyEmulator=" + isDummy);

                                if (!isDummy) {
                                    dismissDetectingDialog();
                                    moveMapTo(lastLoc.getLatitude(), lastLoc.getLongitude(), 16);
                                    handleLocationChanged(lastLoc.getLatitude(), lastLoc.getLongitude(), false);
                                    return;
                                }
                            } else {
                                Log.w(TAG, "fusedLocationClient.getLastLocation returned null or invalid!");
                            }
                            Log.w(TAG, "GPS location unavailable or dummy.");
                            handleLocationUnavailable(userInitiated);
                        }).addOnFailureListener(e -> {
                            Log.e(TAG, "fusedLocationClient.getLastLocation failed: " + e.getMessage());
                            handleLocationUnavailable(userInitiated);
                        });
                    })
                    .addOnFailureListener(e -> {
                        mainHandler.removeCallbacks(timeoutRunnable);
                        Log.e(TAG, "fusedLocationClient.getCurrentLocation failed: " + e.getMessage());
                        handleLocationUnavailable(userInitiated);
                    });
        } catch (Exception e) {
            Log.e(TAG, "Exception calling fusedLocationClient: " + e.getMessage(), e);
            handleLocationUnavailable(userInitiated);
        }
    }

    /**
     * Called when GPS location cannot be obtained (permission denied, GPS disabled, timeout, or
     * unavailable indoors). Displays an explicit retry dialog and keeps manual selection available.
     * Per master prompt requirement: never use IP geolocation as a substitute for device GPS.
     */
    private void handleLocationUnavailable(boolean userInitiated) {
        Log.w(TAG, "handleLocationUnavailable() called — GPS unavailable.");
        mainHandler.post(() -> {
            dismissDetectingDialog();
            if (userInitiated) {
                tvSelectedAddress.setText("Unable to determine your current location. Please check location permissions and GPS, try again, or select your location manually.");
                tvSelectedDetails.setText("");
                new AlertDialog.Builder(this)
                        .setTitle("Location Unavailable")
                        .setMessage("Unable to determine your current location. Please check that GPS is enabled and has a clear signal, try again, or select your location manually on the map.")
                        .setPositiveButton("Try Again", (dialog, which) -> detectLocation(true))
                        .setNegativeButton("Select Manually", (dialog, which) -> dialog.dismiss())
                        .show();
            }
        });
    }

    private void dismissDetectingDialog() {
        if (detectingDialog != null && detectingDialog.isShowing()) {
            try {
                detectingDialog.dismiss();
            } catch (Exception ignored) {}
        }
    }

    /**
     * Confirmation popup requested:
     * “Are you sure you want to set this as your permanent location?”
     */
    private void showConfirmationPopup() {
        if (selectedAddress == null || selectedAddress.isEmpty() || selectedAddress.startsWith("Fetching") || selectedAddress.startsWith("Locating")) {
            Toast.makeText(this, "Please wait while address is being located", Toast.LENGTH_SHORT).show();
            return;
        }

        String msg = "Are you sure you want to set this as your permanent location?\n\n" + selectedAddress;

        new AlertDialog.Builder(this)
                .setTitle("Permanent Location")
                .setMessage(msg)
                .setPositiveButton("Yes", (dialog, which) -> saveAndReturnPermanentLocation())
                .setNegativeButton("No", (dialog, which) -> dialog.dismiss())
                .show();
    }

    /**
     * Saves the chosen permanent location to the user's profile in Firestore and syncs across the app.
     */
    private void saveAndReturnPermanentLocation() {
        AlertDialog savingDialog = new AlertDialog.Builder(this)
                .setTitle("Saving Location")
                .setMessage("Saving permanent address to your profile...")
                .setCancelable(false)
                .show();

        Log.d(TAG, "saveAndReturnPermanentLocation() called with: lat=" + currentLat + ", lng=" + currentLng
                + ", address='" + selectedAddress + "', house='" + selectedHouse + "', street='" + selectedStreet
                + "', city='" + selectedCity + "', state='" + selectedState + "', pin='" + selectedPin + "'");

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            String uid = user.getUid();
            Log.d(TAG, "Saving to Firestore users collection for UID: " + uid);
            Map<String, Object> locationData = new HashMap<>();
            locationData.put("permanentAddress", selectedAddress);

            // Populate house, street, city, state, pin intelligently if not separately parsed
            if (!selectedHouse.isEmpty()) {
                locationData.put("house", selectedHouse);
            } else {
                String[] parts = selectedAddress.split(",");
                if (parts.length > 0 && !parts[0].trim().isEmpty()) {
                    locationData.put("house", parts[0].trim());
                }
            }

            if (!selectedStreet.isEmpty()) {
                locationData.put("street", selectedStreet);
            } else {
                String[] parts = selectedAddress.split(",");
                if (parts.length > 1 && !parts[1].trim().isEmpty()) {
                    locationData.put("street", parts[1].trim());
                }
            }

            if (!selectedCity.isEmpty()) {
                locationData.put("city", selectedCity);
            }
            if (!selectedState.isEmpty()) {
                locationData.put("state", selectedState);
            }
            if (!selectedPin.isEmpty()) {
                locationData.put("pin", selectedPin);
            }
            locationData.put("latitude", currentLat);
            locationData.put("longitude", currentLng);

            FirebaseFirestore.getInstance().collection("users")
                    .document(uid)
                    .set(locationData, SetOptions.merge())
                    .addOnSuccessListener(aVoid -> {
                        Log.d(TAG, "Firestore write SUCCEEDED for user: " + uid + " with permanentAddress='" + selectedAddress + "'");
                        if (!isFinishing() && !isDestroyed()) {
                            try { savingDialog.dismiss(); } catch (Exception ignored) {}
                            Toast.makeText(this, "Permanent location saved to profile!", Toast.LENGTH_SHORT).show();
                            completeAndFinish();
                        }
                    })
                    .addOnFailureListener(e -> {
                        Log.e(TAG, "Firestore write FAILED for user: " + uid + ", error=" + e.getMessage(), e);
                        if (!isFinishing() && !isDestroyed()) {
                            try { savingDialog.dismiss(); } catch (Exception ignored) {}
                            Toast.makeText(this, "Failed to save location: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
        } else {
            Log.w(TAG, "FirebaseAuth.getInstance().getCurrentUser() is NULL!");
            try { savingDialog.dismiss(); } catch (Exception ignored) {}
            completeAndFinish();
        }
    }

    private void completeAndFinish() {
        Intent resultIntent = new Intent();
        resultIntent.putExtra(EXTRA_PERMANENT_ADDRESS, selectedAddress);
        resultIntent.putExtra(EXTRA_HOUSE, selectedHouse);
        resultIntent.putExtra(EXTRA_STREET, selectedStreet);
        resultIntent.putExtra(EXTRA_CITY, selectedCity);
        resultIntent.putExtra(EXTRA_STATE, selectedState);
        resultIntent.putExtra(EXTRA_PIN, selectedPin);
        resultIntent.putExtra(EXTRA_LATITUDE, currentLat);
        resultIntent.putExtra(EXTRA_LONGITUDE, currentLng);

        setResult(RESULT_OK, resultIntent);
        finish();
    }

    private void hideKeyboard() {
        View view = this.getCurrentFocus();
        if (view != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
        }
    }
}
