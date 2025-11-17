package com.example.ricecue;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class Dashb_Treatment extends AppCompatActivity {

    private LinearLayout navHome, navHistory, navContact, navProfile;
    private LinearLayout backButton;
    private CardView cameraButton;
    private CardView diseaseCard1, diseaseCard2, diseaseCard3, diseaseCard4, diseaseCard5;
    private LinearLayout cardsContainer;
    private LinearLayout completedTab, inProgressTab;
    private TextView completedText, inProgressText;
    private ImageView filterIcon;

    public static enum FilterType { COMPLETED, IN_PROGRESS }
    private FilterType currentFilter = FilterType.IN_PROGRESS;

    // Filter variables
    private Set<String> selectedCategories = new HashSet<>();
    private Set<String> selectedStatuses = new HashSet<>();
    private Set<String> selectedPeriods = new HashSet<>();
    private long startDate = 0;
    private long endDate = 0;

    // Auth
    private FirebaseAuth mAuth;
    private FirebaseUser currentUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_dashb_treatment);

        // Initialize auth
        mAuth = FirebaseAuth.getInstance();
        currentUser = mAuth.getCurrentUser();

        Intent intent = getIntent();
        if (intent != null && intent.getBooleanExtra("show_completed_tab", false)) {
            currentFilter = FilterType.COMPLETED;
        }

        // Initialize views
        initializeViews();
        configureTabs();
        loadAndDisplayTreatments();
        setupNavigationListeners();
        highlightCurrentPage();

        // ✅ OPTIMIZATION: Handle reload_data intent for immediate UI refresh
        if (intent != null && intent.getBooleanExtra("reload_data", false)) {
            android.util.Log.d("DashbTreatment", "🔄 onCreate: Reload data requested - refreshing UI immediately");
            // ✅ CRITICAL FIX: Direct call since we're already on UI thread in onCreate
            loadAndDisplayTreatments();
            applyTabVisualState();
        }
    }

    private void initializeViews() {
        diseaseCard1 = findViewById(R.id.diseaseCard1);
        diseaseCard2 = findViewById(R.id.diseaseCard2);
        diseaseCard3 = findViewById(R.id.diseaseCard3);
        diseaseCard4 = findViewById(R.id.diseaseCard4);
        diseaseCard5 = findViewById(R.id.diseaseCard5);
        cardsContainer = findViewById(R.id.cards_container);

        // Initialize navigation views
        navHome = findViewById(R.id.nav_home);
        navHistory = findViewById(R.id.nav_history);
        navContact = findViewById(R.id.nav_contact);
        navProfile = findViewById(R.id.nav_profile);
        cameraButton = findViewById(R.id.camera_button);

        // Initialize back button
        backButton = findViewById(R.id.backButton);

        // Initialize filter icon
        filterIcon = findViewById(R.id.filter_icon);
        if (filterIcon != null) {
            filterIcon.setOnClickListener(v -> showFilterDialog());
        }

        // Tabs
        completedTab = findViewById(R.id.completed_tab);
        inProgressTab = findViewById(R.id.in_progress_tab);
        completedText = findViewById(R.id.completed_text);
        inProgressText = findViewById(R.id.in_progress_text);
    }

    private void loadAndDisplayTreatments() {
        String userId = getCurrentUserId();
        android.util.Log.e("DashbTreatment", "🔍 DEBUG: Using userId: " + userId);

        SharedPreferences prefs = getTreatmentPrefs();
        int treatmentCount = prefs.getInt("treatment_count", 0);

        // ✅ DEBUG: Log current treatment data
        android.util.Log.d("DashbTreatment", "════════════════════════════════");
        android.util.Log.d("DashbTreatment", "🔄 loadAndDisplayTreatments() - treatmentCount: " + treatmentCount);
        android.util.Log.e("DashbTreatment", "🔍 DEBUG: Reading from SharedPreferences: treatment_history_" + userId);

        // Debug: Check a few recent treatments for status
        for (int i = Math.max(1, treatmentCount - 2); i <= treatmentCount; i++) {
            String diseaseName = prefs.getString("disease_name_" + i, "");
            String status = prefs.getString("status_" + i, "pending");
            android.util.Log.d("DashbTreatment", "  Index " + i + ": " + diseaseName + " (status: " + status + ")");
        }
        android.util.Log.d("DashbTreatment", "════════════════════════════════");

        // Clear any dynamically added items first
        if (cardsContainer != null) {
            cardsContainer.removeAllViews();
        }

        // Hide the 5 static placeholder cards
        if (diseaseCard1 != null) diseaseCard1.setVisibility(View.GONE);
        if (diseaseCard2 != null) diseaseCard2.setVisibility(View.GONE);
        if (diseaseCard3 != null) diseaseCard3.setVisibility(View.GONE);
        if (diseaseCard4 != null) diseaseCard4.setVisibility(View.GONE);
        if (diseaseCard5 != null) diseaseCard5.setVisibility(View.GONE);

        // Load and display treatments in reverse order (most recent first)
        for (int idx = treatmentCount; idx >= 1; idx--) {
            // Load treatment data
            String diseaseName = prefs.getString("disease_name_" + idx, "");
            String severity = prefs.getString("severity_" + idx, "Unknown");
            String damagePercentage = prefs.getString("damage_percentage_" + idx, "0");
            long timestamp = prefs.getLong("timestamp_" + idx, System.currentTimeMillis());
            String paddyLocation = prefs.getString("paddy_location_" + idx, "Unknown Location");
            String status = prefs.getString("status_" + idx, "pending");

            android.util.Log.d("DashbTreatment", "📋 Loading index " + idx + ": disease='" + diseaseName + "', status='" + status + "'");

            // ✅ CRITICAL: Skip empty/invalid entries
            if (diseaseName == null || diseaseName.trim().isEmpty()) {
                android.util.Log.d("DashbTreatment", "  ❌ Skipped - empty disease name");
                continue;
            }

            // Only support 'pending' and 'treated' statuses in dashboard; skip others
            String statusLower = status != null ? status.toLowerCase() : "pending";
            if (!"pending".equals(statusLower) && !"treated".equals(statusLower)) {
                android.util.Log.d("DashbTreatment", "  ❌ Skipped - invalid status: '" + statusLower + "'");
                continue;
            }

            // Apply filters
            boolean passesFilters = applyFiltersToTreatment(diseaseName, timestamp, status);

            // Filter visibility based on current tab
            boolean isTreated = status != null && "treated".equalsIgnoreCase(status);
            boolean shouldShow = (currentFilter == FilterType.COMPLETED) ? isTreated : !isTreated;
            shouldShow = shouldShow && passesFilters;

            android.util.Log.d("DashbTreatment", "  Filter check: isTreated=" + isTreated + ", currentFilter=" + currentFilter + ", shouldShow=" + shouldShow);

            if (!shouldShow) {
                android.util.Log.d("DashbTreatment", "  ❌ Skipped - doesn't match current tab filter");
                continue;
            }

            android.util.Log.d("DashbTreatment", "  ✅ DISPLAYING card for index " + idx);

            // Inflate a dynamic card item and bind data
            View itemView = LayoutInflater.from(this).inflate(R.layout.item_treatment_card, cardsContainer, false);
            bindTreatmentCard(itemView, diseaseName, severity, damagePercentage, timestamp, paddyLocation, status, idx);

            final int finalTreatmentIndex = idx;
            itemView.setOnClickListener(v -> {
                Intent intent = new Intent(Dashb_Treatment.this, Rescan.class);
                intent.putExtra("treatment_index", finalTreatmentIndex);
                intent.putExtra("diseaseName", diseaseName);
                intent.putExtra("severity", severity);  // ✅ FIX: Pass severity!
                intent.putExtra("paddyLocation", paddyLocation);
                intent.putExtra("timestamp", timestamp);
                startActivity(intent);
            });

            if (cardsContainer != null) {
                cardsContainer.addView(itemView);
            }
        }
    }

    private void configureTabs() {
        // Default state is In Progress active
        applyTabVisualState();

        if (completedTab != null) {
            completedTab.setOnClickListener(v -> {
                currentFilter = FilterType.COMPLETED;
                applyTabVisualState();
                loadAndDisplayTreatments();
            });
        }

        if (inProgressTab != null) {
            inProgressTab.setOnClickListener(v -> {
                currentFilter = FilterType.IN_PROGRESS;
                applyTabVisualState();
                loadAndDisplayTreatments();
            });
        }
    }

    /**
     * Shows the filter dialog using activity_filter.xml layout
     */
    private void showFilterDialog() {
        View filterView = getLayoutInflater().inflate(R.layout.activity_filter, null);

        androidx.appcompat.app.AlertDialog.Builder builder = new androidx.appcompat.app.AlertDialog.Builder(this);
        builder.setView(filterView);
        builder.setCancelable(true);

        androidx.appcompat.app.AlertDialog filterDialog = builder.create();
        filterDialog.show();

        // Setup filter functionality
        setupFilterDialog(filterView, filterDialog);
    }

    private void setupFilterDialog(View filterView, androidx.appcompat.app.AlertDialog dialog) {
        // Clear button
        TextView clearButton = filterView.findViewById(R.id.tvClear);
        clearButton.setOnClickListener(v -> {
            selectedCategories.clear();
            selectedStatuses.clear();
            selectedPeriods.clear();
            startDate = 0;
            endDate = 0;
            updateFilterUI(filterView);
        });

        // Category filters
        setupCategoryFilters(filterView);

        // Status filters
        setupStatusFilters(filterView);

        // Period filters
        setupPeriodFilters(filterView);

        // Date range filters
        setupDateRangeFilters(filterView);

        // Show Result button
        Button showResultButton = filterView.findViewById(R.id.btnShowResult);
        showResultButton.setOnClickListener(v -> {
            dialog.dismiss();
            loadAndDisplayTreatments();
        });

        // Initialize UI state
        updateFilterUI(filterView);
    }

    private void setupCategoryFilters(View filterView) {
        int[] categoryIds = {
                R.id.tvCategoryAll, R.id.tvCategoryLeafBlast, R.id.tvCategorySheathBlight,
                R.id.tvCategoryHealthy, R.id.tvCategoryTungro, R.id.tvCategoryBrownSpot,
                R.id.tvCategoryBacterial
        };

        String[] categoryNames = {
                "All", "Leaf Blast", "Sheath Blight", "Healthy", "Tungro", "Brown Spot", "Bacterial Leaf Blight"
        };

        for (int i = 0; i < categoryIds.length; i++) {
            TextView categoryView = filterView.findViewById(categoryIds[i]);
            String categoryName = categoryNames[i];

            categoryView.setOnClickListener(v -> {
                if ("All".equals(categoryName)) {
                    selectedCategories.clear();
                    selectedCategories.add("All");
                } else {
                    selectedCategories.remove("All");
                    if (selectedCategories.contains(categoryName)) {
                        selectedCategories.remove(categoryName);
                    } else {
                        selectedCategories.add(categoryName);
                    }
                }
                updateFilterUI(filterView);
            });
        }
    }

    private void setupStatusFilters(View filterView) {
        int[] statusIds = {R.id.tvStatusTreated, R.id.tvStatusPending};
        String[] statusNames = {"treated", "pending"};

        for (int i = 0; i < statusIds.length; i++) {
            TextView statusView = filterView.findViewById(statusIds[i]);
            String statusName = statusNames[i];

            statusView.setOnClickListener(v -> {
                if (selectedStatuses.contains(statusName)) {
                    selectedStatuses.remove(statusName);
                } else {
                    selectedStatuses.add(statusName);
                }
                updateFilterUI(filterView);
            });
        }
    }

    private void setupPeriodFilters(View filterView) {
        int[] periodIds = {
                R.id.tvPeriodToday, R.id.tvPeriodThisWeek, R.id.tvPeriodThisYear,
                R.id.tvPeriodPreviousMonth, R.id.tvPeriodThisMonth
        };

        String[] periodNames = {
                "Today", "This Week", "This Year", "Previous Month", "This Month"
        };

        for (int i = 0; i < periodIds.length; i++) {
            TextView periodView = filterView.findViewById(periodIds[i]);
            String periodName = periodNames[i];

            periodView.setOnClickListener(v -> {
                if (selectedPeriods.contains(periodName)) {
                    selectedPeriods.remove(periodName);
                } else {
                    selectedPeriods.add(periodName);
                }
                updateFilterUI(filterView);
            });
        }
    }

    private void setupDateRangeFilters(View filterView) {
        LinearLayout startDateLayout = filterView.findViewById(R.id.tvStartDate);
        LinearLayout endDateLayout = filterView.findViewById(R.id.tvEndDate);
        TextView startDateText = filterView.findViewById(R.id.start_date_text);
        TextView endDateText = filterView.findViewById(R.id.end_date_text);

        startDateLayout.setOnClickListener(v -> showDatePickerDialog(true, startDateText));
        endDateLayout.setOnClickListener(v -> showDatePickerDialog(false, endDateText));
    }

    private void showDatePickerDialog(boolean isStartDate, TextView dateText) {
        Calendar calendar = Calendar.getInstance();
        if (isStartDate && startDate != 0) {
            calendar.setTimeInMillis(startDate);
        } else if (!isStartDate && endDate != 0) {
            calendar.setTimeInMillis(endDate);
        }

        android.app.DatePickerDialog datePickerDialog = new android.app.DatePickerDialog(this,
                (view, year, month, dayOfMonth) -> {
                    Calendar selectedDate = Calendar.getInstance();
                    selectedDate.set(year, month, dayOfMonth);

                    if (isStartDate) {
                        startDate = selectedDate.getTimeInMillis();
                        dateText.setText(new SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(selectedDate.getTime()));
                    } else {
                        endDate = selectedDate.getTimeInMillis();
                        dateText.setText(new SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(selectedDate.getTime()));
                    }
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH));

        datePickerDialog.show();
    }

    private void updateFilterUI(View filterView) {
        // Update category filter visual states
        updateCategoryFilterUI(filterView);

        // Update status filter visual states
        updateStatusFilterUI(filterView);

        // Update period filter visual states
        updatePeriodFilterUI(filterView);
    }

    private void updateCategoryFilterUI(View filterView) {
        int[] categoryIds = {
                R.id.tvCategoryAll, R.id.tvCategoryLeafBlast, R.id.tvCategorySheathBlight,
                R.id.tvCategoryHealthy, R.id.tvCategoryTungro, R.id.tvCategoryBrownSpot,
                R.id.tvCategoryBacterial
        };

        String[] categoryNames = {
                "All", "Leaf Blast", "Sheath Blight", "Healthy", "Tungro", "Brown Spot", "Bacterial Leaf Blight"
        };

        for (int i = 0; i < categoryIds.length; i++) {
            TextView categoryView = filterView.findViewById(categoryIds[i]);
            String categoryName = categoryNames[i];

            boolean isSelected = selectedCategories.contains(categoryName);
            categoryView.setSelected(isSelected);
        }
    }

    private void updateStatusFilterUI(View filterView) {
        int[] statusIds = {R.id.tvStatusTreated, R.id.tvStatusPending};
        String[] statusNames = {"treated", "pending"};

        for (int i = 0; i < statusIds.length; i++) {
            TextView statusView = filterView.findViewById(statusIds[i]);
            String statusName = statusNames[i];

            boolean isSelected = selectedStatuses.contains(statusName);
            statusView.setSelected(isSelected);
        }
    }

    private void updatePeriodFilterUI(View filterView) {
        int[] periodIds = {
                R.id.tvPeriodToday, R.id.tvPeriodThisWeek, R.id.tvPeriodThisYear,
                R.id.tvPeriodPreviousMonth, R.id.tvPeriodThisMonth
        };

        String[] periodNames = {
                "Today", "This Week", "This Year", "Previous Month", "This Month"
        };

        for (int i = 0; i < periodIds.length; i++) {
            TextView periodView = filterView.findViewById(periodIds[i]);
            String periodName = periodNames[i];

            boolean isSelected = selectedPeriods.contains(periodName);
            periodView.setSelected(isSelected);
        }
    }

    private void applyTabVisualState() {
        if (completedTab != null) {
            completedTab.setBackgroundResource(currentFilter == FilterType.COMPLETED ? R.drawable.tab_active_background : R.drawable.tab_inactive_background);
        }
        if (inProgressTab != null) {
            inProgressTab.setBackgroundResource(currentFilter == FilterType.IN_PROGRESS ? R.drawable.tab_active_background : R.drawable.tab_inactive_background);
        }
        if (completedText != null) {
            completedText.setTextColor(currentFilter == FilterType.COMPLETED ? Color.parseColor("#2E7D32") : Color.parseColor("#9E9E9E"));
        }
        if (inProgressText != null) {
            inProgressText.setTextColor(currentFilter == FilterType.IN_PROGRESS ? Color.parseColor("#2E7D32") : Color.parseColor("#9E9E9E"));
        }
    }

    private void bindTreatmentCard(View cardView, String diseaseName, String severity, String damagePercentage, long timestamp, String paddyLocation, String status, int historyIndex) {
        // Find views within the dynamic card
        TextView diseaseText = cardView.findViewById(R.id.disease_title);
        TextView paddyLocationText = cardView.findViewById(R.id.paddy_location);
        TextView statusText = cardView.findViewById(R.id.status_badge);
        TextView progressText = cardView.findViewById(R.id.confidence_level); // Reusing confidence_level view for progress
        TextView timeText = cardView.findViewById(R.id.time_text);
        TextView severityText = cardView.findViewById(R.id.severity_level);
        TextView dateText = cardView.findViewById(R.id.date_text);
        ImageView diseaseImage = cardView.findViewById(R.id.disease_image);

        // Update disease name
        if (diseaseText != null) diseaseText.setText(diseaseName);

        // Update paddy location
        if (paddyLocationText != null) paddyLocationText.setText(paddyLocation);

        // Update status
        if (statusText != null) {
            String normalized = status != null ? status.toLowerCase() : "pending";
            statusText.setText(normalized);
            if ("treated".equals(normalized)) {
                statusText.setBackgroundResource(R.drawable.status_treated);
                statusText.setTextColor(Color.parseColor("#136232"));
            } else {
                statusText.setBackgroundResource(R.drawable.status_pending);
                statusText.setTextColor(Color.parseColor("#FF9800"));
            }
        }

        // Update progress percentage from treatment checkboxes
        if (progressText != null) {
            int progressPercentage = calculateTreatmentProgress(historyIndex);
            progressText.setText(progressPercentage + "% treated");
        }

        // Update time and date
        SimpleDateFormat timeFormat = new SimpleDateFormat("h:mm a", Locale.getDefault());
        SimpleDateFormat dateFormat = new SimpleDateFormat("MMM d, yyyy", Locale.getDefault());

        if (timeText != null) timeText.setText(timeFormat.format(new Date(timestamp)));

        if (dateText != null) dateText.setText(dateFormat.format(new Date(timestamp)));

        // Update severity
        if (severityText != null) severityText.setText("Severity: " + severity);

        // Load scanned image
        if (diseaseImage != null) {
            loadImageForCard(diseaseImage, historyIndex);
        }
    }

    /**
     * Load scanned image for treatment card
     */
    private void loadImageForCard(ImageView imageView, int historyIndex) {
        android.util.Log.d("DashbTreatment", "🖼️ Loading image for historyIndex: " + historyIndex);
        // Debug: list files in rice_scans to verify expected naming
        try {
            java.io.File debugDir = new java.io.File(getFilesDir(), "rice_scans");
            String expectedPrefix = "scan_" + historyIndex + "_";
            if (debugDir.exists()) {
                java.io.File[] all = debugDir.listFiles((dir, name) -> name.endsWith(".jpg"));
                android.util.Log.d("DashbTreatment", "📂 rice_scans exists. Total JPG files: " + (all != null ? all.length : 0));
                if (all != null && all.length > 0) {
                    int sample = Math.min(5, all.length);
                    for (int i = 0; i < sample; i++) {
                        android.util.Log.d("DashbTreatment", "   • " + all[i].getName());
                    }
                }
                android.util.Log.d("DashbTreatment", "Expected prefix for this card: " + expectedPrefix);
            } else {
                android.util.Log.d("DashbTreatment", "📂 rice_scans directory does NOT exist yet");
            }
        } catch (Exception e) {
            android.util.Log.w("DashbTreatment", "Debug listing error: " + e.getMessage());
        }

        // ✅ STEP 1: Check local files FIRST for instant preview (fastest)
        java.io.File imagesDir = new java.io.File(getFilesDir(), "rice_scans");
        if (imagesDir.exists()) {
            java.io.File[] imageFiles = imagesDir.listFiles((dir, name) -> 
                name.startsWith("scan_" + historyIndex + "_") && name.endsWith(".jpg")
            );
            if (imageFiles != null && imageFiles.length > 0 && imageFiles[0].exists()) {
                android.util.Log.d("DashbTreatment", "✅ Found local image file directly for index " + historyIndex);
                try {
                    com.bumptech.glide.Glide.with(this)
                            .load(imageFiles[0])
                            .placeholder(R.drawable.placeholder_square)
                            .error(R.drawable.placeholder_square)
                            .override(200, 200)
                            .centerCrop()
                            .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.ALL)
                            .into(imageView);
                    return;
                } catch (Exception e) {
                    android.util.Log.e("DashbTreatment", "Error loading local file", e);
                }
            }
        }
        
        // ✅ STEP 2: Check local thumbnail
        java.io.File thumbnailsDir = new java.io.File(getFilesDir(), "thumbnails");
        if (thumbnailsDir.exists()) {
            java.io.File thumbFile = new java.io.File(thumbnailsDir, "thumb_" + historyIndex + ".jpg");
            if (thumbFile.exists()) {
                android.util.Log.d("DashbTreatment", "✅ Found local thumbnail for index " + historyIndex);
                try {
                    com.bumptech.glide.Glide.with(this)
                            .load(thumbFile)
                            .placeholder(R.drawable.placeholder_square)
                            .error(R.drawable.placeholder_square)
                            .override(200, 200)
                            .centerCrop()
                            .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.ALL)
                            .into(imageView);
                    return;
                } catch (Exception e) {
                    android.util.Log.e("DashbTreatment", "Error loading thumbnail", e);
                }
            }
        }

        // ✅ STEP 3: Check SharedPreferences for local path
        SharedPreferences historyPrefs = getSharedPreferences("history_" + getCurrentUserId(), MODE_PRIVATE);
        String localPathFromPrefs = historyPrefs.getString("local_image_path_" + historyIndex, null);
        if (localPathFromPrefs != null && !localPathFromPrefs.isEmpty()) {
            java.io.File localFile = new java.io.File(localPathFromPrefs);
            if (localFile.exists()) {
                android.util.Log.d("DashbTreatment", "✅ Found local path in SharedPreferences for index " + historyIndex);
                try {
                    com.bumptech.glide.Glide.with(this)
                            .load(localFile)
                            .placeholder(R.drawable.placeholder_square)
                            .error(R.drawable.placeholder_square)
                            .override(200, 200)
                            .centerCrop()
                            .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.ALL)
                            .into(imageView);
                    return;
                } catch (Exception e) {
                    android.util.Log.e("DashbTreatment", "Error loading from SharedPrefs local path", e);
                }
            }
        }
        
        // ✅ STEP 4: Check SharedPreferences for Firebase URL (slower fallback)
        String firebaseUrlFromPrefs = historyPrefs.getString("firebase_image_url_" + historyIndex, null);
        firebaseUrlFromPrefs = sanitizeFirebaseUrl(firebaseUrlFromPrefs);
        if (firebaseUrlFromPrefs != null && !firebaseUrlFromPrefs.isEmpty()) {
            android.util.Log.d("DashbTreatment", "✅ Found Firebase URL in SharedPreferences for index " + historyIndex);
            try {
                com.bumptech.glide.Glide.with(this)
                        .load(firebaseUrlFromPrefs)
                        .thumbnail(0.1f)
                        .placeholder(R.drawable.placeholder_square)
                        .error(R.drawable.placeholder_square)
                        .override(200, 200)
                        .centerCrop()
                        .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.ALL)
                        .into(imageView);
                return;
            } catch (Exception e) {
                android.util.Log.e("DashbTreatment", "Error loading from SharedPrefs URL", e);
            }
        }

        // ✅ STEP 5: Fallback: Use ImageSyncManager (will check Room DB and Firebase)
        com.example.ricecue.sync.ImageSyncManager syncManager =
                com.example.ricecue.sync.ImageSyncManager.getInstance(this);

        syncManager.getThumbnailUrl(historyIndex, new com.example.ricecue.sync.ImageSyncManager.ImageUrlCallback() {
            @Override
            public void onFirebaseUrl(String url) {
                final String safeUrl = sanitizeFirebaseUrl(url);
                android.util.Log.d("DashbTreatment", "📸 Firebase URL callback for index " + historyIndex + ": " +
                        (safeUrl != null && !safeUrl.isEmpty() ? "FOUND" : "NULL/EMPTY"));

                if (safeUrl == null || safeUrl.isEmpty()) {
                    return;
                }

                // Load from Firebase using Glide
                runOnUiThread(() -> {
                    try {
                        com.bumptech.glide.Glide.with(Dashb_Treatment.this)
                                .load(safeUrl)
                                .thumbnail(0.1f)
                                .placeholder(R.drawable.placeholder_square)
                                .error(R.drawable.placeholder_square)
                                .override(200, 200)
                                .centerCrop()
                                .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.ALL)
                                .into(imageView);
                    } catch (Exception e) {
                        android.util.Log.e("DashbTreatment", "Error loading image with Glide", e);
                    }
                });
            }

            @Override
            public void onLocalPath(String path) {
                android.util.Log.d("DashbTreatment", "📁 Local path callback for index " + historyIndex + ": " + path);

                // Load local thumbnail
                runOnUiThread(() -> {
                    try {
                        java.io.File thumbFile = new java.io.File(path);
                        com.bumptech.glide.Glide.with(Dashb_Treatment.this)
                                .load(thumbFile)
                                .placeholder(R.drawable.placeholder_square)
                                .error(R.drawable.placeholder_square)
                                .override(200, 200)
                                .centerCrop()
                                .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.ALL)
                                .into(imageView);
                    } catch (Exception e) {
                        android.util.Log.e("DashbTreatment", "Error loading local thumbnail", e);
                    }
                });
            }

            @Override
            public void onError(String error) {
                android.util.Log.e("DashbTreatment", "❌ Could not load image for index " + historyIndex + ": " + error);
                // Keep placeholder image
            }
        });
    }

    // Sanitize legacy Firebase URLs with wrong domain
    private String sanitizeFirebaseUrl(String url) {
        if (url == null) return null;
        if (url.contains("firebasestorage.app")) {
            return url.replace("firebasestorage.app", "appspot.com");
        }
        return url;
    }

    private void setupNavigationListeners() {
        // Back button navigation
        if (backButton != null) {
            backButton.setOnClickListener(v -> {
                Intent intent = new Intent(Dashb_Treatment.this, Dashboard.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                overridePendingTransition(0, 0);
                finish();
            });
        }

        // Home navigation
        if (navHome != null) {
            navHome.setOnClickListener(v -> {
                Intent intent = new Intent(Dashb_Treatment.this, Dashboard.class);
                startActivity(intent);
                overridePendingTransition(0, 0);
                finish();
            });
        }

        // History navigation
        if (navHistory != null) {
            navHistory.setOnClickListener(v -> {
                Intent intent = new Intent(Dashb_Treatment.this, Nav_History.class);
                startActivity(intent);
                overridePendingTransition(0, 0);
                finish();
            });
        }

        // Contact navigation
        if (navContact != null) {
            navContact.setOnClickListener(v -> {
                Intent intent = new Intent(Dashb_Treatment.this, Nav_Contact.class);
                startActivity(intent);
                overridePendingTransition(0, 0);
                finish();
            });
        }

        // Profile navigation
        if (navProfile != null) {
            navProfile.setOnClickListener(v -> {
                Intent intent = new Intent(Dashb_Treatment.this, Nav_Profile.class);
                startActivity(intent);
                overridePendingTransition(0, 0);
                finish();
            });
        }

        // Camera button navigation
        if (cameraButton != null) {
            cameraButton.setOnClickListener(v -> {
                Intent intent = new Intent(Dashb_Treatment.this, Nav_Camera.class);
                startActivity(intent);
                overridePendingTransition(0, 0);
                finish();
            });
        }
    }

    private void highlightCurrentPage() {
        // Since this is the Treatment page, we don't highlight any navigation item
        // All navigation items should have default colors
        resetAllNavItemColors();
    }

    private void resetAllNavItemColors() {
        if (navHome != null) {
            ImageView homeIcon = (ImageView) navHome.getChildAt(0);
            TextView homeText = (TextView) navHome.getChildAt(1);
            homeText.setTextColor(Color.parseColor("#151F28"));
            homeIcon.setColorFilter(Color.parseColor("#151F28"));
        }

        if (navHistory != null) {
            ImageView historyIcon = (ImageView) navHistory.getChildAt(0);
            TextView historyText = (TextView) navHistory.getChildAt(1);
            historyText.setTextColor(Color.parseColor("#151F28"));
            historyIcon.setColorFilter(Color.parseColor("#151F28"));
        }

        if (navContact != null) {
            ImageView contactIcon = (ImageView) navContact.getChildAt(0);
            TextView contactText = (TextView) navContact.getChildAt(1);
            contactText.setTextColor(Color.parseColor("#151F28"));
            contactIcon.setColorFilter(Color.parseColor("#151F28"));
        }

        if (navProfile != null) {
            ImageView profileIcon = (ImageView) navProfile.getChildAt(0);
            TextView profileText = (TextView) navProfile.getChildAt(1);
            profileText.setTextColor(Color.parseColor("#151F28"));
            profileIcon.setColorFilter(Color.parseColor("#151F28"));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Kick pending image uploads as soon as we enter this screen
        try {
            com.example.ricecue.sync.ImageSyncManager.getInstance(this).syncPendingUploads();
        } catch (Exception ignored) {}

        // ✅ OPTIMIZATION: Check if we need immediate refresh first
        Intent intent = getIntent();
        boolean needsImmediateRefresh = intent != null && intent.getBooleanExtra("reload_data", false);

        if (needsImmediateRefresh) {
            android.util.Log.e("DashbTreatment", "🚀🚀🚀 IMMEDIATE REFRESH TRIGGERED! 🚀🚀🚀");
            android.util.Log.e("DashbTreatment", "🔄 onResume: Immediate refresh requested - SKIPPING cloud sync");
            // Clear the reload_data flag to prevent repeated refreshes
            intent.removeExtra("reload_data");

            // ✅ CRITICAL FIX: Immediate UI refresh WITHOUT any cloud sync operations
            android.util.Log.e("DashbTreatment", "📱 Calling loadAndDisplayTreatments() immediately...");
            loadAndDisplayTreatments();
            android.util.Log.e("DashbTreatment", "📱 Calling applyTabVisualState() immediately...");
            applyTabVisualState();
            android.util.Log.e("DashbTreatment", "📱 Calling highlightCurrentPage() immediately...");
            highlightCurrentPage();

            // ✅ BACKGROUND CLOUD SYNC: Run cloud operations in background without blocking UI
            android.util.Log.d("DashbTreatment", "☁️ Starting background cloud sync after immediate refresh");
            runCloudSyncInBackground();
            android.util.Log.e("DashbTreatment", "✅ IMMEDIATE REFRESH COMPLETED!");
            return; // ✅ EXIT EARLY - don't run the blocking cloud sync below
        }

        // ✅ NORMAL onResume: Only run cloud sync when NOT doing immediate refresh
        android.util.Log.d("DashbTreatment", "🔄 onResume: Normal flow - running cloud sync");
        runCloudSyncInBackground();
    }

    /**
     * Run cloud sync operations in background without blocking UI
     */
    private void runCloudSyncInBackground() {
        // ✅ STEP 1: Load and display first (maintains sequence)
        loadAndDisplayTreatments();
        applyTabVisualState();
        
        // ✅ STEP 2: Then sync deletions in background (doesn't affect current display)
        String userId = getCurrentUserId();
        if (userId != null && !userId.isEmpty()) {
            com.example.ricecue.sync.FirestoreToRoomSyncManager syncManager =
                    com.example.ricecue.sync.FirestoreToRoomSyncManager.getInstance(this);

            // Sync deletions from Room DB first
            syncManager.syncDeletionsFromFirestore(userId, new com.example.ricecue.sync.FirestoreToRoomSyncManager.SyncCallback() {
                @Override
                public void onSuccess(int deletedCount) {
                    android.util.Log.d("DashbTreatment", "✅ Room DB deletion sync complete: " + deletedCount + " scans removed");
                    
                    // ✅ SYNC 2: Delete from SharedPreferences (this is the key fix!)
                    syncManager.syncDeletionsFromSharedPreferences(userId, new com.example.ricecue.sync.FirestoreToRoomSyncManager.SyncCallback() {
                        @Override
                        public void onSuccess(int deletedCount) {
                            android.util.Log.d("DashbTreatment", "✅ SharedPreferences deletion sync complete: " + deletedCount + " entries removed");
                            // ✅ Only refresh if deletions occurred (preserves current view if no changes)
                            if (deletedCount > 0) {
                                runOnUiThread(() -> {
                                    android.widget.Toast.makeText(Dashb_Treatment.this,
                                            "Removed " + deletedCount + " deleted scan(s)",
                                            android.widget.Toast.LENGTH_SHORT).show();
                                    // Use the safer sync method that only adds new items without affecting existing statuses
                                    DataSyncUtils.syncOnlyNewItems(Dashb_Treatment.this);
                                    loadAndDisplayTreatments(); // Refresh after deletion
                                    applyTabVisualState();
                                    highlightCurrentPage();
                                });
                            }
                        }

                        @Override
                        public void onError(String error) {
                            android.util.Log.e("DashbTreatment", "❌ SharedPreferences deletion sync error: " + error);
                            // Don't refresh on error - keep current display
                        }
                    });
                }

                @Override
                public void onError(String error) {
                    android.util.Log.e("DashbTreatment", "❌ Deletion sync error: " + error);
                    runOnUiThread(() -> {
                        DataSyncUtils.syncOnlyNewItems(Dashb_Treatment.this);
                        applyTabVisualState();
                        loadAndDisplayTreatments();
                        highlightCurrentPage();
                    });
                }
            });
        } else {
            // No user ID - just load normally
            DataSyncUtils.syncOnlyNewItems(this);
            applyTabVisualState();
            loadAndDisplayTreatments();
            highlightCurrentPage();
        }
    }

    private boolean applyFiltersToTreatment(String diseaseName, long timestamp, String status) {
        // Apply category filter
        if (!selectedCategories.isEmpty() && !selectedCategories.contains("All")) {
            boolean categoryMatch = false;
            for (String category : selectedCategories) {
                if (diseaseName.toLowerCase().contains(category.toLowerCase())) {
                    categoryMatch = true;
                    break;
                }
            }
            if (!categoryMatch) return false;
        }

        // Apply status filter
        if (!selectedStatuses.isEmpty()) {
            boolean statusMatch = false;
            for (String selectedStatus : selectedStatuses) {
                if (status.toLowerCase().contains(selectedStatus.toLowerCase())) {
                    statusMatch = true;
                    break;
                }
            }
            if (!statusMatch) return false;
        }

        // Apply period filter
        if (!selectedPeriods.isEmpty()) {
            boolean periodMatch = false;
            Calendar entryDate = Calendar.getInstance();
            entryDate.setTimeInMillis(timestamp);
            Calendar now = Calendar.getInstance();

            for (String period : selectedPeriods) {
                switch (period) {
                    case "Today":
                        if (isSameDay(entryDate, now)) periodMatch = true;
                        break;
                    case "This Week":
                        if (isSameWeek(entryDate, now)) periodMatch = true;
                        break;
                    case "This Month":
                        if (isSameMonth(entryDate, now)) periodMatch = true;
                        break;
                    case "Previous Month":
                        Calendar prevMonth = Calendar.getInstance();
                        prevMonth.add(Calendar.MONTH, -1);
                        if (isSameMonth(entryDate, prevMonth)) periodMatch = true;
                        break;
                    case "This Year":
                        if (isSameYear(entryDate, now)) periodMatch = true;
                        break;
                }
                if (periodMatch) break;
            }
            if (!periodMatch) return false;
        }

        // Apply date range filter
        if (startDate != 0 && timestamp < startDate) return false;
        if (endDate != 0 && timestamp > endDate) return false;

        return true;
    }

    private boolean isSameDay(Calendar cal1, Calendar cal2) {
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
                cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR);
    }

    private boolean isSameWeek(Calendar cal1, Calendar cal2) {
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
                cal1.get(Calendar.WEEK_OF_YEAR) == cal2.get(Calendar.WEEK_OF_YEAR);
    }

    private boolean isSameMonth(Calendar cal1, Calendar cal2) {
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
                cal1.get(Calendar.MONTH) == cal2.get(Calendar.MONTH);
    }

    private boolean isSameYear(Calendar cal1, Calendar cal2) {
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR);
    }

    private SharedPreferences getTreatmentPrefs() {
        String userId = getCurrentUserId();
        return getSharedPreferences("treatment_history_" + userId, MODE_PRIVATE);
    }

    /**
     * Calculate treatment progress percentage based on completed checkboxes
     * This fetches the same checkbox data that Rescan.java uses for progress tracking
     */
    private int calculateTreatmentProgress(int historyIndex) {
        SharedPreferences prefs = getTreatmentPrefs();
        if (prefs == null) {
            android.util.Log.w("DashbTreatment", "⚠️ Cannot calculate progress - prefs is null");
            return 0;
        }

        // Count completed treatment steps (same logic as Rescan.java)
        int checkedCount = 0;
        String scope = String.valueOf(historyIndex);

        boolean checkbox1 = prefs.getBoolean("checkbox_1_" + scope, false);
        boolean checkbox2 = prefs.getBoolean("checkbox_2_" + scope, false);
        boolean checkbox3 = prefs.getBoolean("checkbox_3_" + scope, false);
        boolean checkbox4 = prefs.getBoolean("checkbox_4_" + scope, false);

        if (checkbox1) checkedCount++;
        if (checkbox2) checkedCount++;
        if (checkbox3) checkedCount++;
        if (checkbox4) checkedCount++;

        // Calculate percentage (same as Rescan.java: (checked / 4.0) * 100)
        int progressPercentage = (int) Math.round((checkedCount / 4.0) * 100);

        android.util.Log.d("DashbTreatment", "📊 Progress calculation for index " + historyIndex + ": " +
                checkedCount + "/4 checkboxes = " + progressPercentage + "%");

        return progressPercentage;
    }

    private String getCurrentUserId() {
        // ✅ Unified with ImageSyncManager: Prefer SharedPreferences first, then Firebase, then anonymous
        SharedPreferences prefs = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);
        String userId = prefs.getString("userId", null);
        if (userId != null && !userId.isEmpty()) {
            android.util.Log.d("DashbTreatment", "Using userId from SharedPreferences: " + userId);
            return userId;
        }

        if (currentUser != null) {
            android.util.Log.d("DashbTreatment", "Using Firebase Auth UID: " + currentUser.getUid());
            return currentUser.getUid();
        }

        String androidId = android.provider.Settings.Secure.getString(getContentResolver(), android.provider.Settings.Secure.ANDROID_ID);
        String fallback = "anonymous_" + (androidId != null ? androidId : "unknown");
        android.util.Log.w("DashbTreatment", "⚠️ No userId found, using anonymous: " + fallback);
        return fallback;
    }

    /**
     * Override back button to go directly to Dashboard
     * This prevents going back to Result or Treatment activities
     */
    @Override
    public void onBackPressed() {
        Intent intent = new Intent(Dashb_Treatment.this, Dashboard.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }
}