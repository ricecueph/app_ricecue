package com.example.ricecue;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.EditText;
import android.widget.Button;
import android.text.TextWatcher;
import android.text.Editable;
import android.app.DatePickerDialog;
import android.widget.DatePicker;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;

public class Nav_History extends AppCompatActivity {

    private LinearLayout navHome, navHistory, navContact, navProfile;
    private CardView cameraButton;
    private android.view.ViewGroup historyContainer;
    private EditText searchEditText;
    private String currentQuery = "";
    private ImageView filterIcon;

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
//        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_nav_history);

        android.view.Window window = getWindow();
        window.setStatusBarColor(android.graphics.Color.parseColor("#E1EFD8"));
        WindowInsetsControllerCompat controller = new WindowInsetsControllerCompat(window, window.getDecorView());
        controller.setAppearanceLightStatusBars(true);

        View mainView = findViewById(R.id.main);
        ViewCompat.setOnApplyWindowInsetsListener(mainView, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());

            // Apply system bars padding (status bar, navigation bar)
            v.setPadding(
                    systemBars.left,
                    systemBars.top,
                    systemBars.right,
                    Math.max(systemBars.bottom, ime.bottom)
            );

            return WindowInsetsCompat.CONSUMED;
        });


        // Initialize auth
        mAuth = FirebaseAuth.getInstance();
        currentUser = mAuth.getCurrentUser();

        // Initialize views
        initializeViews();

        // 🆕 Sync Firestore data to local storage, then display
        syncFirestoreDataToLocal(() -> {
            com.example.ricecue.sync.ImageSyncManager syncManager =
                    com.example.ricecue.sync.ImageSyncManager.getInstance(this);

            // Temporarily disabled: cleanup was removing recently saved images before UI could load them
            // syncManager.cleanupOrphanedImages();

            // Migrate legacy images to Room database (one-time migration)
            syncManager.migrateLegacyImages();

            // After sync completes, load and display
            loadAndDisplayHistory();
            highlightCurrentPage();

            // ✅ ADD: Sync deletions when app opens (runs in background, doesn't block UI)
            String userId = getCurrentUserId();
            if (userId != null && !userId.isEmpty()) {
                com.example.ricecue.sync.FirestoreToRoomSyncManager deletionSyncManager =
                        com.example.ricecue.sync.FirestoreToRoomSyncManager.getInstance(this);

                deletionSyncManager.syncDeletionsFromSharedPreferences(userId, new com.example.ricecue.sync.FirestoreToRoomSyncManager.SyncCallback() {
                    @Override
                    public void onSuccess(int deletedCount) {
                        if (deletedCount > 0) {
                            Log.d("NavHistory", "✅ Removed " + deletedCount + " deleted scans on startup");
                            runOnUiThread(() -> {
                                loadAndDisplayHistory(); // Refresh UI if deletions occurred
                                highlightCurrentPage();
                            });
                        }
                    }

                    @Override
                    public void onError(String error) {
                        Log.e("NavHistory", "❌ Deletion sync error on startup: " + error);
                        // Don't refresh on error - keep current display
                    }
                });
            }
        });

        // Set up navigation listeners
        setupNavigationListeners();

        // Setup search listener
        setupSearchListener();

        // Setup filter icon listener to show filter dialog
        if (filterIcon != null) {
            filterIcon.setOnClickListener(v -> showFilterDialog());
        }
    }

    private void initializeViews() {
        navHome = findViewById(R.id.nav_home);
        navHistory = findViewById(R.id.nav_history);
        navContact = findViewById(R.id.nav_contact);
        navProfile = findViewById(R.id.nav_profile);
        cameraButton = findViewById(R.id.camera_button);

        // Get the history container from the ScrollView
        View scrollView = findViewById(R.id.main_content);
        if (scrollView instanceof android.widget.ScrollView) {
            View child = ((android.widget.ScrollView) scrollView).getChildAt(0);
            if (child instanceof LinearLayout) {
                historyContainer = (android.view.ViewGroup) child;
            }
        }

        // Search input
        searchEditText = findViewById(R.id.searchEditText);

        // Filter icon
        filterIcon = findViewById(R.id.filter_icon);
    }

    private void setupSearchListener() {
        if (searchEditText == null) return;
        searchEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s != null ? s.toString().trim().toLowerCase() : "";
                loadAndDisplayHistory();
            }

            @Override
            public void afterTextChanged(Editable s) { }
        });
    }

    private void setupNavigationListeners() {
        navHome.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_History.this, Dashboard.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        navHistory.setOnClickListener(v -> {
            // Already on History page
        });

        navContact.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_History.this, Nav_Contact.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        navProfile.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_History.this, Nav_Profile.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        cameraButton.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_History.this, Nav_Camera.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });
    }

    private void loadAndDisplayHistory() {
        Log.e("NavHistory", "════════════════════════════════");
        Log.e("NavHistory", "🔄 loadAndDisplayHistory() CALLED");

        String userId = getCurrentUserId();
        Log.e("NavHistory", "🔍 DEBUG: Using userId: " + userId);

        SharedPreferences historyPrefs = getHistoryPrefs();
        SharedPreferences treatmentPrefs = getTreatmentPrefs();

        // ✅ ADD: Get the set of locally deleted indices
        Set<String> locallyDeletedIndices = historyPrefs.getStringSet("locally_deleted_indices", new HashSet<>());
        if (locallyDeletedIndices == null) {
            locallyDeletedIndices = new HashSet<>();
        }
        Log.d("NavHistory", "📋 Locally deleted indices (will not display): " + locallyDeletedIndices);

        Log.e("NavHistory", "🔍 DEBUG: Reading from history_" + userId);
        Log.e("NavHistory", "🔍 DEBUG: Reading from treatment_history_" + userId);

        int historyCount = historyPrefs.getInt("history_count", 0);
        int treatmentCount = treatmentPrefs.getInt("treatment_count", 0);
        int maxCount = Math.max(historyCount, treatmentCount);

        Log.e("NavHistory", "📊 Count Summary:");
        Log.e("NavHistory", "  historyCount: " + historyCount);
        Log.e("NavHistory", "  treatmentCount: " + treatmentCount);
        Log.e("NavHistory", "  maxCount: " + maxCount);
        Log.e("NavHistory", "  Will load indices 1 to " + maxCount);
        Log.e("NavHistory", "════════════════════════════════");

        // CRITICAL FIX: If count is 0 but we have data, scan up to index 20
        if (maxCount == 0) {
            // Check if there's any data by scanning first few indexes
            for (int i = 1; i <= 20; i++) {
                if (historyPrefs.contains("disease_name_" + i) ||
                        treatmentPrefs.contains("disease_name_" + i)) {
                    maxCount = i;
                }
            }
            android.util.Log.e("NavHistory", "Count was 0, scanned and found maxCount: " + maxCount);
        }

        // Clear container and rebuild
        if (historyContainer != null) {
            historyContainer.removeAllViews();
        }

        int displayedCount = 0;

        // ✅ STEP 1: Collect all records with their timestamps
        java.util.List<HistoryRecord> allRecords = new java.util.ArrayList<>();

        for (int i = 1; i <= maxCount; i++) {
            final int historyIndex = i;

            // ✅ ADD: Skip if this index was locally deleted
            if (locallyDeletedIndices.contains(String.valueOf(historyIndex))) {
                Log.d("NavHistory", "⏭️ Skipping index " + historyIndex + " - locally deleted by user");
                continue;
            }

            // Get data from history SharedPreferences
            String historyDiseaseName = historyPrefs.getString("disease_name_" + historyIndex, "");
            String historySeverity = historyPrefs.getString("severity_" + historyIndex, "Unknown");
            long historyTimestamp = historyPrefs.getLong("timestamp_" + historyIndex, 0);
            String historyStatus = historyPrefs.getString("status_" + historyIndex, "archived");
            String historyPaddyLocation = historyPrefs.getString("paddy_location_" + historyIndex, "");

            // Get data from treatment SharedPreferences
            String treatmentDiseaseName = treatmentPrefs.getString("disease_name_" + historyIndex, "");
            String treatmentSeverity = treatmentPrefs.getString("severity_" + historyIndex, "Unknown");
            long treatmentTimestamp = treatmentPrefs.getLong("timestamp_" + historyIndex, 0);
            String treatmentStatus = treatmentPrefs.getString("status_" + historyIndex, "");
            String treatmentPaddyLocation = treatmentPrefs.getString("paddy_location_" + historyIndex, "");

            // ✅ DEBUG: Log status values for recent items
            if (historyIndex >= maxCount - 2) {
                Log.e("NavHistory", "🔍 DEBUG Index " + historyIndex + ":");
                Log.e("NavHistory", "  History status: '" + historyStatus + "'");
                Log.e("NavHistory", "  Treatment status: '" + treatmentStatus + "'");
                Log.e("NavHistory", "  History disease: '" + historyDiseaseName + "'");
                Log.e("NavHistory", "  Treatment disease: '" + treatmentDiseaseName + "'");
            }

            // 🐛 DEBUG: Log raw data for Healthy records
            if ("Healthy".equalsIgnoreCase(historyDiseaseName) || "Healthy".equalsIgnoreCase(treatmentDiseaseName)) {
                Log.e("NavHistory", "════════════════════════════════");
                Log.e("NavHistory", "🌱 RAW HEALTHY DATA at index " + historyIndex);
                Log.e("NavHistory", "FROM history_" + getCurrentUserId() + ":");
                Log.e("NavHistory", "  disease_name: '" + historyDiseaseName + "'");
                Log.e("NavHistory", "  severity: '" + historySeverity + "'");
                Log.e("NavHistory", "  status: '" + historyStatus + "'");
                Log.e("NavHistory", "  timestamp: " + historyTimestamp);
                Log.e("NavHistory", "  paddy_location: '" + historyPaddyLocation + "'");
                Log.e("NavHistory", "FROM treatment_history_" + getCurrentUserId() + ":");
                Log.e("NavHistory", "  disease_name: '" + treatmentDiseaseName + "'");
                Log.e("NavHistory", "  severity: '" + treatmentSeverity + "'");
                Log.e("NavHistory", "  status: '" + treatmentStatus + "'");
                Log.e("NavHistory", "════════════════════════════════");
            }

            // ✅ MERGE LOGIC: Use the most recent/complete data
            // Use data from the source that has non-empty values, preferring treatment over history
            String finalDiseaseName = !treatmentDiseaseName.isEmpty() ? treatmentDiseaseName : historyDiseaseName;
            String finalSeverity = !treatmentSeverity.isEmpty() && !"Unknown".equals(treatmentSeverity) ? treatmentSeverity : historySeverity;
            long finalTimestamp = resolveTimestamp(historyIndex, historyTimestamp, treatmentTimestamp);
            String finalStatus = getFinalStatus(historyStatus, treatmentStatus);
            String finalPaddyLocation = !treatmentPaddyLocation.isEmpty() ? treatmentPaddyLocation : historyPaddyLocation;

            // 🐛 DEBUG: Log final merged data for Healthy records
            if ("Healthy".equalsIgnoreCase(finalDiseaseName)) {
                Log.e("NavHistory", "🌱 FINAL MERGED DATA for Healthy at index " + historyIndex);
                Log.e("NavHistory", "  finalDiseaseName: '" + finalDiseaseName + "'");
                Log.e("NavHistory", "  finalSeverity: '" + finalSeverity + "'");
                Log.e("NavHistory", "  finalStatus: '" + finalStatus + "'");
                Log.e("NavHistory", "  finalTimestamp: " + finalTimestamp);
                Log.e("NavHistory", "  finalPaddyLocation: '" + finalPaddyLocation + "'");
            }

            // Skip empty entries
            if (finalDiseaseName == null || finalDiseaseName.trim().isEmpty()) {
                if (i == 10) { // Debug specific index
                    Log.e("NavHistory", "❌ Index " + i + " SKIPPED - finalDiseaseName is empty!");
                    Log.e("NavHistory", "  historyDiseaseName: '" + historyDiseaseName + "'");
                    Log.e("NavHistory", "  treatmentDiseaseName: '" + treatmentDiseaseName + "'");
                }
                continue;
            }

            // Debug logging for all records to track index usage
            Log.d("NavHistory", "📋 Index " + historyIndex + ": " + finalDiseaseName +
                    " (history: '" + historyDiseaseName + "', treatment: '" + treatmentDiseaseName + "')");

            // Add to list for sorting
            allRecords.add(new HistoryRecord(
                    historyIndex,
                    finalDiseaseName,
                    finalSeverity,
                    finalTimestamp,
                    finalStatus,
                    finalPaddyLocation
            ));
        }

        // ✅ STEP 2: Sort by timestamp (newest first)
        java.util.Collections.sort(allRecords, (r1, r2) -> Long.compare(r2.timestamp, r1.timestamp));

        Log.d("NavHistory", "📊 Sorted " + allRecords.size() + " records by timestamp");

        // ✅ STEP 3: Build cards in chronological order (newest first)
        for (HistoryRecord record : allRecords) {
            // Debug logging for ALL records to track Healthy cards
            Log.d("NavHistory", "📋 Processing record at index " + record.index +
                    ": " + record.diseaseName + " (status: " + record.status + ")");

            if ("Healthy".equalsIgnoreCase(record.diseaseName)) {
                Log.d("NavHistory", "🌱 HEALTHY record at index " + record.index +
                        " - Status: " + record.status + " - Timestamp: " + record.timestamp);
            }

            // Apply filters
            if (!passesFilters(record.diseaseName, record.severity, record.status, record.timestamp)) {
                Log.d("NavHistory", "  ❌ Filtered out (didn't pass filters)");
                continue;
            }

            // Create card dynamically using merged data
            CardView card = createHistoryCard(record.diseaseName, record.severity, record.timestamp,
                    record.status, record.paddyLocation, record.index, historyPrefs);

            if (historyContainer != null) {
                historyContainer.addView(card);
                displayedCount++;

                // Debug logging for Healthy cards
                if ("Healthy".equalsIgnoreCase(record.diseaseName)) {
                    Log.d("NavHistory", "✅ HEALTHY card ADDED at index " + record.index +
                            " - Total cards: " + historyContainer.getChildCount());
                }
            } else {
                Log.e("NavHistory", "❌ historyContainer is NULL! Cannot add card.");
            }
        }

        // Final summary
        Log.d("NavHistory", "════════════════════════════════");
        Log.d("NavHistory", "📊 HISTORY DISPLAY SUMMARY");
        Log.d("NavHistory", "Total cards displayed: " + displayedCount);
        Log.d("NavHistory", "Container child count: " + (historyContainer != null ? historyContainer.getChildCount() : "NULL"));
        Log.d("NavHistory", "════════════════════════════════");
    }

    /**
     * Determine final status by merging history and treatment statuses
     * Priority: healthy > treated > pending > archive
     */
    private String getFinalStatus(String historyStatus, String treatmentStatus) {
        // HIGHEST PRIORITY: Healthy status should never be overridden
        if ("healthy".equalsIgnoreCase(historyStatus)) {
            return "healthy";
        }
        if ("healthy".equalsIgnoreCase(treatmentStatus)) {
            return "healthy";
        }

        // If treatment status is "treated", always use "treated"
        if ("treated".equalsIgnoreCase(treatmentStatus)) {
            return "treated";
        }

        // If treatment status is "pending" and history is "archive", use "pending"
        // This handles the case where archive items are moved to pending
        if ("pending".equalsIgnoreCase(treatmentStatus) && "archive".equalsIgnoreCase(historyStatus)) {
            return "pending";
        }

        // If treatment status is "pending" and history is empty/new, use "pending"
        if ("pending".equalsIgnoreCase(treatmentStatus) && (historyStatus.isEmpty() || "archived".equalsIgnoreCase(historyStatus))) {
            return "pending";
        }

        // Default to history status if it exists, otherwise use treatment status
        return !historyStatus.isEmpty() ? historyStatus : treatmentStatus;
    }

    private long resolveTimestamp(int historyIndex, long historyTs, long treatmentTs) {
        long best = Math.max(historyTs, treatmentTs);
        if (best > 0) return best;

        try {
            long candidate = 0L;

            java.io.File imagesDir = new java.io.File(getFilesDir(), "rice_scans");
            if (imagesDir.exists()) {
                java.io.File[] files = imagesDir.listFiles((dir, name) ->
                        name.startsWith("scan_" + historyIndex + "_") && name.endsWith(".jpg"));
                if (files != null) {
                    for (java.io.File f : files) {
                        candidate = Math.max(candidate, f.lastModified());
                    }
                }
            }

            if (candidate == 0L) {
                java.io.File thumb = new java.io.File(new java.io.File(getFilesDir(), "thumbnails"),
                        "thumb_" + historyIndex + ".jpg");
                if (thumb.exists()) {
                    candidate = thumb.lastModified();
                }
            }

            return candidate;
        } catch (Exception e) {
            return 0L;
        }
    }

    private CardView createHistoryCard(String diseaseName, String severity, long timestamp,
                                       String status, String paddyLocation, int historyIndex,
                                       SharedPreferences prefs) {
        CardView card = new CardView(this);
        android.widget.LinearLayout.LayoutParams cardLp = new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        );
        int mb16 = (int) (getResources().getDisplayMetrics().density * 16);
        cardLp.bottomMargin = mb16;
        card.setLayoutParams(cardLp);
        card.setCardBackgroundColor(android.graphics.Color.parseColor("#FFFFFF"));
        card.setRadius((int) (getResources().getDisplayMetrics().density * 12));
        card.setCardElevation((int) (getResources().getDisplayMetrics().density * 2));

        android.widget.LinearLayout root = new android.widget.LinearLayout(this);
        root.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        int pd13 = (int) (getResources().getDisplayMetrics().density * 13);
        root.setPadding(pd13, pd13, pd13, pd13);
        card.addView(root, new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        // Left column: image + time/date
        android.widget.LinearLayout leftCol = new android.widget.LinearLayout(this);
        leftCol.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams leftLp = new android.widget.LinearLayout.LayoutParams(
                (int) (getResources().getDisplayMetrics().density * 90),
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        );
        leftLp.rightMargin = (int) (getResources().getDisplayMetrics().density * 16);
        root.addView(leftCol, leftLp);

        ImageView image = new ImageView(this);
        android.widget.LinearLayout.LayoutParams imgLp = new android.widget.LinearLayout.LayoutParams(
                (int) (getResources().getDisplayMetrics().density * 100),
                (int) (getResources().getDisplayMetrics().density * 80)
        );
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImageResource(R.drawable.placeholder_square);
        image.setBackgroundResource(R.drawable.rounded_image);
        leftCol.addView(image, imgLp);

        // ✅ Load scanned image from local or Firebase
        loadImageForCard(image, historyIndex);

        android.widget.LinearLayout timeDateRow = new android.widget.LinearLayout(this);
        timeDateRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        leftCol.addView(timeDateRow);

        if (timestamp > 0) {
            TextView timeTv = new TextView(this);
            timeTv.setTextColor(android.graphics.Color.parseColor("#757575"));
            timeTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 9);
            timeTv.setText(new java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(new java.util.Date(timestamp)));
            timeDateRow.addView(timeTv);

            TextView dateTv = new TextView(this);
            android.widget.LinearLayout.LayoutParams dateLp = new android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            );
            dateLp.leftMargin = (int) (getResources().getDisplayMetrics().density * 4);
            dateTv.setLayoutParams(dateLp);
            dateTv.setTextColor(android.graphics.Color.parseColor("#757575"));
            dateTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 9);
            dateTv.setText(new java.text.SimpleDateFormat("MM/dd/yyyy", java.util.Locale.getDefault()).format(new java.util.Date(timestamp)));
            timeDateRow.addView(dateTv);
        } else {
            timeDateRow.setVisibility(View.GONE);
        }

        // Right column: title + severity/status rows
        android.widget.LinearLayout rightCol = new android.widget.LinearLayout(this);
        rightCol.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams rightLp = new android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        root.addView(rightCol, rightLp);

        android.widget.LinearLayout titleRow = new android.widget.LinearLayout(this);
        titleRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        titleRow.setPadding(0, 0, 0, (int) (getResources().getDisplayMetrics().density * 8));
        rightCol.addView(titleRow);

        TextView title = new TextView(this);
        android.widget.LinearLayout.LayoutParams titleLp = new android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        title.setLayoutParams(titleLp);
        title.setTextColor(android.graphics.Color.parseColor("#FF9800"));
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(android.graphics.Typeface.create("poppins", android.graphics.Typeface.BOLD));
        title.setText(diseaseName);
        titleRow.addView(title);

        ImageView menuDots = new ImageView(this);
        android.widget.LinearLayout.LayoutParams dotsLp = new android.widget.LinearLayout.LayoutParams(
                (int) (getResources().getDisplayMetrics().density * 30),
                (int) (getResources().getDisplayMetrics().density * 30)
        );
        dotsLp.rightMargin = (int) (-10 * getResources().getDisplayMetrics().density);
        menuDots.setLayoutParams(dotsLp);
        menuDots.setImageResource(R.drawable.ic_menu_dots);
        menuDots.setColorFilter(android.graphics.Color.parseColor("#757575"));

        // ✅ ADD: Make menu dots clickable with delete functionality
        menuDots.setOnClickListener(v -> {
            // Consume the click event to prevent card click
            v.setTag("menu_clicked");
            // Show delete confirmation dialog
            showDeleteDialog(historyIndex, diseaseName);
        });

        // ✅ ADD: Prevent card click when menu dots are clicked
        menuDots.setClickable(true);
        menuDots.setFocusable(true);

        // ✅ ADD: Set tag on menuDots for easy identification
        menuDots.setTag("menu_dots_" + historyIndex);

        titleRow.addView(menuDots);

        // Severity row - Hide for Healthy records
        if (!"healthy".equalsIgnoreCase(status) && !"Healthy".equalsIgnoreCase(diseaseName) &&
                severity != null && !severity.trim().isEmpty()) {
            android.widget.LinearLayout severityRow = new android.widget.LinearLayout(this);
            severityRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            severityRow.setPadding(0, 0, 0, (int) (getResources().getDisplayMetrics().density * 4));
            rightCol.addView(severityRow);

            TextView sevLabel = new TextView(this);
            sevLabel.setText("Severity: ");
            sevLabel.setTextColor(android.graphics.Color.parseColor("#757575"));
            sevLabel.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
            severityRow.addView(sevLabel);

            TextView sevBadge = new TextView(this);
            sevBadge.setText(severity.toLowerCase());
            sevBadge.setPadding(
                    (int)(getResources().getDisplayMetrics().density*12),
                    (int)(getResources().getDisplayMetrics().density*4),
                    (int)(getResources().getDisplayMetrics().density*12),
                    (int)(getResources().getDisplayMetrics().density*4)
            );
            sevBadge.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
            applySeverityStyle(sevBadge, severity);
            severityRow.addView(sevBadge);
        }

        // Status row
        android.widget.LinearLayout statusRow = new android.widget.LinearLayout(this);
        statusRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        rightCol.addView(statusRow);

        TextView statusLabel = new TextView(this);
        statusLabel.setText("Status: ");
        statusLabel.setTextColor(android.graphics.Color.parseColor("#757575"));
        statusLabel.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        statusRow.addView(statusLabel);

        TextView statusBadge = new TextView(this);
        statusBadge.setPadding(
                (int)(getResources().getDisplayMetrics().density*12),
                (int)(getResources().getDisplayMetrics().density*4),
                (int)(getResources().getDisplayMetrics().density*12),
                (int)(getResources().getDisplayMetrics().density*4)
        );
        statusBadge.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        statusBadge.setTypeface(android.graphics.Typeface.create("poppins", android.graphics.Typeface.BOLD));

        String normalized = status != null ? status.toLowerCase() : "archived";
        statusBadge.setText(normalized);

// Create rounded background drawable
        android.graphics.drawable.GradientDrawable background = new android.graphics.drawable.GradientDrawable();
        background.setCornerRadius(getResources().getDisplayMetrics().density * 12);

        if ("treated".equals(normalized)) {
            background.setColor(android.graphics.Color.parseColor("#CCFFEA"));
            statusBadge.setTextColor(android.graphics.Color.parseColor("#5DC486"));
        } else if ("pending".equals(normalized)) {
            background.setColor(android.graphics.Color.parseColor("#FFF1CC"));
            statusBadge.setTextColor(android.graphics.Color.parseColor("#F49A47"));
        } else if ("healthy".equals(normalized)) {
            background.setColor(android.graphics.Color.parseColor("#CCFFEA"));
            statusBadge.setTextColor(android.graphics.Color.parseColor("#5DC486"));
            statusBadge.setText("Healthy");
        } else if ("archived".equals(normalized) || "archive".equals(normalized)) {
            background.setColor(android.graphics.Color.parseColor("#CED0D2"));
            statusBadge.setTextColor(android.graphics.Color.parseColor("#6B7280"));
            statusBadge.setText("archive");
        } else {
            // Default fallback
            background.setColor(android.graphics.Color.parseColor("#DEEFF5"));
            statusBadge.setTextColor(android.graphics.Color.parseColor("#1E88E5"));
        }

        statusBadge.setBackground(background);
        statusRow.addView(statusBadge);

        // Click behavior - Healthy records are non-clickable
        if ("healthy".equalsIgnoreCase(status) || "Healthy".equalsIgnoreCase(diseaseName)) {
            // Healthy records are non-clickable - no click listener
            Log.d("NavHistory", "🌱 Healthy record at index " + historyIndex + " - non-clickable");
        } else {
            // Normal disease records are clickable
            card.setOnClickListener(v -> {
                // ✅ ADD: Don't navigate if menu dots were clicked
                // Check if any child view has the menu_clicked tag
                if (v instanceof CardView) {
                    View rootView = ((CardView) v).getChildAt(0);
                    if (rootView != null) {
                        View menuDotsView = rootView.findViewWithTag("menu_dots_" + historyIndex);
                        if (menuDotsView != null && "menu_clicked".equals(menuDotsView.getTag())) {
                            // Menu dots was clicked, don't navigate
                            // Reset the tag for next time
                            menuDotsView.setTag("menu_dots_" + historyIndex);
                            return;
                        }
                    }
                }

                String damagePercentage = prefs.getString("damage_percentage_" + historyIndex, "0");
                int accuracy = prefs.getInt("accuracy_" + historyIndex, 0);

                if ("pending".equalsIgnoreCase(status) || "treated".equalsIgnoreCase(status)) {
                    Intent intent = new Intent(Nav_History.this, Rescan.class);
                    intent.putExtra("treatment_index", historyIndex);
                    intent.putExtra("diseaseName", diseaseName);
                    intent.putExtra("severity", severity);  // ✅ ADDED: Pass severity
                    intent.putExtra("paddyLocation", paddyLocation);
                    intent.putExtra("timestamp", timestamp);
                    intent.putExtra("isFromHistory", true);  // ✅ Flag to indicate navigation from Nav_History
                    startActivity(intent);
                } else {
                    Intent intent = new Intent(Nav_History.this, Result.class);
                    intent.putExtra("diseaseName", diseaseName);
                    intent.putExtra("severity", severity);
                    intent.putExtra("damagePercentage", damagePercentage);
                    intent.putExtra("accuracy", accuracy);
                    intent.putExtra("selectedPaddy", paddyLocation);
                    intent.putExtra("isFromHistory", true);
                    intent.putExtra("timestamp", timestamp);
                    intent.putExtra("history_index", historyIndex);
                    startActivity(intent);
                }
            });
        }

        return card;
    }

    /**
     * Load scanned image for history card
     */
    private void loadImageForCard(ImageView imageView, int historyIndex) {
        Log.d("NavHistory", "════════════════════════════════");
        Log.d("NavHistory", "Loading THUMBNAIL for card preview");
        Log.d("NavHistory", "historyIndex: " + historyIndex);
        // Debug: list files in rice_scans to verify expected naming
        try {
            java.io.File debugDir = new java.io.File(getFilesDir(), "rice_scans");
            String expectedPrefix = "scan_" + historyIndex + "_";
            if (debugDir.exists()) {
                java.io.File[] all = debugDir.listFiles((dir, name) -> name.endsWith(".jpg"));
                Log.d("NavHistory", "📂 rice_scans exists. Total JPG files: " + (all != null ? all.length : 0));
                if (all != null && all.length > 0) {
                    int sample = Math.min(5, all.length);
                    for (int i = 0; i < sample; i++) {
                        Log.d("NavHistory", "   • " + all[i].getName());
                    }
                }
                Log.d("NavHistory", "Expected prefix for this card: " + expectedPrefix);
            } else {
                Log.d("NavHistory", "📂 rice_scans directory does NOT exist yet");
            }
        } catch (Exception e) {
            Log.w("NavHistory", "Debug listing error: " + e.getMessage());
        }

        // First check SharedPreferences directly to see if Firebase URL exists
        SharedPreferences historyPrefs = getHistoryPrefs();
        String firebaseUrlFromPrefs = historyPrefs.getString("firebase_image_url_" + historyIndex, null);
        Log.d("NavHistory", "Firebase URL in SharedPrefs: " + (firebaseUrlFromPrefs != null && !firebaseUrlFromPrefs.isEmpty() ? "FOUND" : "NULL/EMPTY"));
        if (firebaseUrlFromPrefs != null && !firebaseUrlFromPrefs.isEmpty()) {
            Log.d("NavHistory", "URL: " + firebaseUrlFromPrefs.substring(0, Math.min(100, firebaseUrlFromPrefs.length())));
        }
        Log.d("NavHistory", "════════════════════════════════");

        // ✅ STEP 1: Check local files FIRST for instant preview (fastest)
        java.io.File imagesDir = new java.io.File(getFilesDir(), "rice_scans");
        if (imagesDir.exists()) {
            java.io.File[] imageFiles = imagesDir.listFiles((dir, name) ->
                    name.startsWith("scan_" + historyIndex + "_") && name.endsWith(".jpg")
            );
            if (imageFiles != null && imageFiles.length > 0 && imageFiles[0].exists()) {
                Log.d("NavHistory", "✅ Found local image file directly for index " + historyIndex);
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
                    Log.e("NavHistory", "Error loading local file", e);
                }
            }
        }

        // ✅ STEP 2: Check local thumbnail
        java.io.File thumbnailsDir = new java.io.File(getFilesDir(), "thumbnails");
        if (thumbnailsDir.exists()) {
            java.io.File thumbFile = new java.io.File(thumbnailsDir, "thumb_" + historyIndex + ".jpg");
            if (thumbFile.exists()) {
                Log.d("NavHistory", "✅ Found local thumbnail for index " + historyIndex);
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
                    Log.e("NavHistory", "Error loading thumbnail", e);
                }
            }
        }

        // ✅ STEP 3: Check SharedPreferences for local path
        SharedPreferences historyPrefsLocal = getHistoryPrefs();
        String debugLocalPath = historyPrefsLocal.getString("local_image_path_" + historyIndex, null);
        Log.d("NavHistory", "🔍 SP local_image_path_" + historyIndex + ": " + (debugLocalPath != null ? debugLocalPath : "NULL"));
        String localPathFromPrefs = historyPrefsLocal.getString("local_image_path_" + historyIndex, null);
        if (localPathFromPrefs != null && !localPathFromPrefs.isEmpty()) {
            java.io.File localFile = new java.io.File(localPathFromPrefs);
            Log.d("NavHistory", "🔍 SP path exists? " + localFile.exists());
            if (localFile.exists()) {
                Log.d("NavHistory", "✅ Found local path in SharedPreferences for index " + historyIndex);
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
                    Log.e("NavHistory", "Error loading from SharedPrefs local path", e);
                }
            }
        }

        com.example.ricecue.sync.ImageSyncManager syncManager =
                com.example.ricecue.sync.ImageSyncManager.getInstance(this);

        // ✅ STEP 4: Use getThumbnailUrl for Room DB and Firebase (fallback)
        syncManager.getThumbnailUrl(historyIndex, new com.example.ricecue.sync.ImageSyncManager.ImageUrlCallback() {
            @Override
            public void onFirebaseUrl(String url) {
                Log.e("NavHistory", "════════════════════════════════");
                Log.e("NavHistory", "📍 onFirebaseUrl CALLBACK TRIGGERED");
                Log.e("NavHistory", "Index: " + historyIndex);

                // Check if URL is valid
                if (url == null || url.isEmpty()) {
                    Log.e("NavHistory", "❌ Firebase URL is NULL or EMPTY!");
                    Log.e("NavHistory", "════════════════════════════════");
                    // Keep placeholder image
                    return;
                }

                Log.e("NavHistory", "URL: " + url.substring(0, Math.min(100, url.length())));
                Log.e("NavHistory", "════════════════════════════════");

                // Sanitize legacy URLs (wrong domain)
                final String safeUrl = sanitizeFirebaseUrl(url);

                // Load from Firebase using Glide with optimizations
                runOnUiThread(() -> {
                    try {
                        Log.e("NavHistory", "🖼️ Starting Glide load for index: " + historyIndex);
                        com.bumptech.glide.Glide.with(Nav_History.this)
                                .load(safeUrl)
                                .thumbnail(0.1f) // Show low-res preview while loading
                                .placeholder(R.drawable.placeholder_square)
                                .error(R.drawable.placeholder_square)
                                .override(200, 200) // Resize to thumbnail size
                                .centerCrop()
                                .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.ALL)
                                .listener(new com.bumptech.glide.request.RequestListener<android.graphics.drawable.Drawable>() {
                                    @Override
                                    public boolean onLoadFailed(com.bumptech.glide.load.engine.GlideException e, Object model, com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target, boolean isFirstResource) {
                                        Log.e("NavHistory", "❌ Glide LOAD FAILED for index " + historyIndex);
                                        Log.e("NavHistory", "Error: " + (e != null ? e.getMessage() : "unknown"));
                                        if (e != null) e.printStackTrace();
                                        return false;
                                    }

                                    @Override
                                    public boolean onResourceReady(android.graphics.drawable.Drawable resource, Object model, com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target, com.bumptech.glide.load.DataSource dataSource, boolean isFirstResource) {
                                        Log.e("NavHistory", "✅ Glide LOAD SUCCESS for index " + historyIndex);
                                        Log.e("NavHistory", "Data source: " + dataSource);
                                        return false;
                                    }
                                })
                                .into(imageView);
                        Log.e("NavHistory", "Glide.into() called for ImageView");
                    } catch (Exception e) {
                        Log.e("NavHistory", "❌ Exception during Glide setup for index " + historyIndex, e);
                        e.printStackTrace();
                    }
                });
            }

            @Override
            public void onLocalPath(String path) {
                Log.d("NavHistory", "📁 Local thumbnail path for index " + historyIndex);
                Log.d("NavHistory", "Path: " + path);

                // Load thumbnail using Glide for better memory management
                runOnUiThread(() -> {
                    try {
                        java.io.File thumbFile = new java.io.File(path);
                        com.bumptech.glide.Glide.with(Nav_History.this)
                                .load(thumbFile)
                                .placeholder(R.drawable.placeholder_square)
                                .error(R.drawable.placeholder_square)
                                .override(200, 200) // Resize to thumbnail size
                                .centerCrop()
                                .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.ALL)
                                .into(imageView);
                        Log.d("NavHistory", "✅ Glide loading local thumbnail for index: " + historyIndex);
                    } catch (Exception e) {
                        Log.e("NavHistory", "❌ Error loading local thumbnail for index " + historyIndex, e);
                    }
                });
            }

            @Override
            public void onError(String error) {
                Log.e("NavHistory", "❌ Could not load image for index " + historyIndex);
                Log.e("NavHistory", "Error: " + error);
                Log.e("NavHistory", "Attempting to load directly from Firestore as fallback...");

                // Fallback: Try to get Firebase URL directly from Firestore
                loadImageFromFirestore(imageView, historyIndex);
            }
        });
    }

    /**
     * Fallback: Load image URL directly from Firestore when local sources fail
     */
    private void loadImageFromFirestore(ImageView imageView, int historyIndex) {
        String userId = getCurrentUserId();

        // Check SharedPreferences for userId (passcode login)
        SharedPreferences riceCuePrefs = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);
        String savedUserId = riceCuePrefs.getString("userId", null);
        final String finalUserId = (savedUserId != null && !savedUserId.isEmpty()) ? savedUserId : userId;

        Log.d("NavHistory", "🔍 Querying Firestore for image URL...");
        Log.d("NavHistory", "UserId: " + finalUserId + ", historyIndex: " + historyIndex);

        FirebaseFirestore.getInstance()
                .collection("users").document(finalUserId).collection("scans")
                .whereEqualTo("historyIndex", historyIndex)
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    if (queryDocumentSnapshots.isEmpty()) {
                        Log.w("NavHistory", "⚠️ No Firestore document found for historyIndex: " + historyIndex);
                        return;
                    }

                    DocumentSnapshot doc = queryDocumentSnapshots.getDocuments().get(0);
                    String firebaseImageUrl = doc.getString("firebaseImageUrl");
                    final String safeUrl = sanitizeFirebaseUrl(firebaseImageUrl);

                    if (safeUrl != null && !safeUrl.isEmpty()) {
                        Log.d("NavHistory", "✅ Found Firebase URL in Firestore!");
                        Log.d("NavHistory", "URL: " + safeUrl.substring(0, Math.min(100, safeUrl.length())));

                        // Save to SharedPreferences for future use
                        SharedPreferences historyPrefs = getHistoryPrefs();
                        historyPrefs.edit().putString("firebase_image_url_" + historyIndex, safeUrl).apply();

                        // Load image with Glide
                        runOnUiThread(() -> {
                            com.bumptech.glide.Glide.with(Nav_History.this)
                                    .load(safeUrl)
                                    .placeholder(R.drawable.placeholder_square)
                                    .error(R.drawable.placeholder_square)
                                    .override(200, 200)
                                    .centerCrop()
                                    .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.ALL)
                                    .into(imageView);
                            Log.d("NavHistory", "✅ Loading image from Firestore fallback");
                        });
                    } else {
                        Log.e("NavHistory", "❌ firebaseImageUrl is null/empty in Firestore document");
                        Log.e("NavHistory", "This means the image was never uploaded to Firebase Storage");
                        Log.e("NavHistory", "or the Firestore document wasn't updated after upload");
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e("NavHistory", "❌ Failed to query Firestore: " + e.getMessage());
                });
    }

    private void applySeverityStyle(TextView severityText, String severity) {
        try {
            if (severity == null || severityText == null) {
                return;
            }
            
            String severityLower = severity.toLowerCase().trim();
            int backgroundColor;
            int textColor;

            switch (severityLower) {
                case "healthy":
                    backgroundColor = Color.parseColor("#CCFFEA");
                    textColor = Color.parseColor("#5DC486");
                    break;
                case "mild":
                    backgroundColor = Color.parseColor("#DEEFF5");  // Light blue background
                    textColor = Color.parseColor("#1E88E5");        // Dark blue text
                    break;
                case "moderate":
                    backgroundColor = Color.parseColor("#FFF1CC");   // Light orange background
                    textColor = Color.parseColor("#F49A47");        // Orange text
                    break;
                case "severe":
                    backgroundColor = Color.parseColor("#FDDBDB");   // Light red background
                    textColor = Color.parseColor("#F54B5F");        // Red text
                    break;
                default:
                    backgroundColor = Color.parseColor("#DEEFF5");   // Default to mild
                    textColor = Color.parseColor("#1E88E5");
                    break;
            }

            // Set background color with rounded corners
            android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
            drawable.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            float cornerRadius = 16 * getResources().getDisplayMetrics().density;
            drawable.setCornerRadius(cornerRadius > 0 ? cornerRadius : 16f);
            drawable.setColor(backgroundColor);
            
            // Apply background on UI thread to prevent potential issues
            severityText.post(() -> {
                try {
                    severityText.setBackground(drawable);
                } catch (Exception e) {
                    // Fallback to default background if there's an error
                    severityText.setBackgroundColor(backgroundColor);
                }
            });
            
            // Set text properties on UI thread
            severityText.post(() -> {
                try {
                    severityText.setTextColor(textColor);
                    // Try to load Poppins font, fallback to default bold if it fails
                    try {
                        android.graphics.Typeface typeface = android.graphics.Typeface.createFromAsset(getAssets(), "fonts/poppins.ttf");
                        if (typeface != null) {
                            severityText.setTypeface(typeface, android.graphics.Typeface.BOLD);
                        } else {
                            severityText.setTypeface(null, android.graphics.Typeface.BOLD);
                        }
                    } catch (Exception e) {
                        severityText.setTypeface(null, android.graphics.Typeface.BOLD);
                    }
                    severityText.setAllCaps(false);

                    // Add padding
                    int padding = (int) (8 * getResources().getDisplayMetrics().density);
                    severityText.setPadding(padding, padding/2, padding, padding/2);
                } catch (Exception e) {
                    Log.e("NavHistory", "Error applying text styles: " + e.getMessage());
                }
            });
            
        } catch (Exception e) {
            Log.e("NavHistory", "Error in applySeverityStyle: " + e.getMessage());
            // Set default styling if something goes wrong
            try {
                severityText.setBackgroundColor(Color.LTGRAY);
                severityText.setTextColor(Color.BLACK);
                severityText.setTypeface(null, android.graphics.Typeface.BOLD);
            } catch (Exception ex) {
                // Last resort
            }
        }
    }

    /**
     * Shows the filter dialog using activity_filter_history.xml layout
     */
    private void showFilterDialog() {
        View filterView = getLayoutInflater().inflate(R.layout.activity_filter_history, null);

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

            // Clear date text fields
            TextView startDateText = filterView.findViewById(R.id.start_date_text);
            TextView endDateText = filterView.findViewById(R.id.end_date_text);
            if (startDateText != null) startDateText.setText("MM/DD/YYYY");
            if (endDateText != null) endDateText.setText("MM/DD/YYYY");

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
            loadAndDisplayHistory();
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
        int[] statusIds = {R.id.tvStatusTreated, R.id.tvStatusPending, R.id.tvStatusArchive};
        String[] statusNames = {"treated", "pending", "archived"};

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
                // Period filters should be mutually exclusive (like radio buttons)
                if (selectedPeriods.contains(periodName)) {
                    // Deselect if already selected
                    selectedPeriods.remove(periodName);
                    // Clear date range when period is deselected
                    startDate = 0;
                    endDate = 0;

                    // Clear date text fields
                    TextView startDateText = filterView.findViewById(R.id.start_date_text);
                    TextView endDateText = filterView.findViewById(R.id.end_date_text);
                    if (startDateText != null) startDateText.setText("MM/DD/YYYY");
                    if (endDateText != null) endDateText.setText("MM/DD/YYYY");
                } else {
                    // Clear all other periods and select this one
                    selectedPeriods.clear();
                    selectedPeriods.add(periodName);

                    // Calculate and set date range based on period
                    Calendar now = Calendar.getInstance();
                    Calendar start = Calendar.getInstance();
                    Calendar end = Calendar.getInstance();

                    switch (periodName) {
                        case "Today":
                            start.set(Calendar.HOUR_OF_DAY, 0);
                            start.set(Calendar.MINUTE, 0);
                            start.set(Calendar.SECOND, 0);
                            start.set(Calendar.MILLISECOND, 0);
                            end.set(Calendar.HOUR_OF_DAY, 23);
                            end.set(Calendar.MINUTE, 59);
                            end.set(Calendar.SECOND, 59);
                            end.set(Calendar.MILLISECOND, 999);
                            break;

                        case "This Week":
                            start.set(Calendar.DAY_OF_WEEK, start.getFirstDayOfWeek());
                            start.set(Calendar.HOUR_OF_DAY, 0);
                            start.set(Calendar.MINUTE, 0);
                            start.set(Calendar.SECOND, 0);
                            start.set(Calendar.MILLISECOND, 0);
                            end.set(Calendar.DAY_OF_WEEK, start.getFirstDayOfWeek());
                            end.add(Calendar.DAY_OF_WEEK, 6);
                            end.set(Calendar.HOUR_OF_DAY, 23);
                            end.set(Calendar.MINUTE, 59);
                            end.set(Calendar.SECOND, 59);
                            end.set(Calendar.MILLISECOND, 999);
                            break;

                        case "This Month":
                            start.set(Calendar.DAY_OF_MONTH, 1);
                            start.set(Calendar.HOUR_OF_DAY, 0);
                            start.set(Calendar.MINUTE, 0);
                            start.set(Calendar.SECOND, 0);
                            start.set(Calendar.MILLISECOND, 0);
                            end.set(Calendar.DAY_OF_MONTH, end.getActualMaximum(Calendar.DAY_OF_MONTH));
                            end.set(Calendar.HOUR_OF_DAY, 23);
                            end.set(Calendar.MINUTE, 59);
                            end.set(Calendar.SECOND, 59);
                            end.set(Calendar.MILLISECOND, 999);
                            break;

                        case "Previous Month":
                            start.add(Calendar.MONTH, -1);
                            start.set(Calendar.DAY_OF_MONTH, 1);
                            start.set(Calendar.HOUR_OF_DAY, 0);
                            start.set(Calendar.MINUTE, 0);
                            start.set(Calendar.SECOND, 0);
                            start.set(Calendar.MILLISECOND, 0);
                            end.add(Calendar.MONTH, -1);
                            end.set(Calendar.DAY_OF_MONTH, end.getActualMaximum(Calendar.DAY_OF_MONTH));
                            end.set(Calendar.HOUR_OF_DAY, 23);
                            end.set(Calendar.MINUTE, 59);
                            end.set(Calendar.SECOND, 59);
                            end.set(Calendar.MILLISECOND, 999);
                            break;

                        case "This Year":
                            start.set(Calendar.DAY_OF_YEAR, 1);
                            start.set(Calendar.HOUR_OF_DAY, 0);
                            start.set(Calendar.MINUTE, 0);
                            start.set(Calendar.SECOND, 0);
                            start.set(Calendar.MILLISECOND, 0);
                            end.set(Calendar.DAY_OF_YEAR, end.getActualMaximum(Calendar.DAY_OF_YEAR));
                            end.set(Calendar.HOUR_OF_DAY, 23);
                            end.set(Calendar.MINUTE, 59);
                            end.set(Calendar.SECOND, 59);
                            end.set(Calendar.MILLISECOND, 999);
                            break;
                    }

                    startDate = start.getTimeInMillis();
                    endDate = end.getTimeInMillis();

                    // Update date text fields to show selected period range
                    TextView startDateText = filterView.findViewById(R.id.start_date_text);
                    TextView endDateText = filterView.findViewById(R.id.end_date_text);
                    java.text.SimpleDateFormat dateFormat = new java.text.SimpleDateFormat("MM/dd/yyyy", java.util.Locale.getDefault());
                    if (startDateText != null) startDateText.setText(dateFormat.format(start.getTime()));
                    if (endDateText != null) endDateText.setText(dateFormat.format(end.getTime()));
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

        DatePickerDialog datePickerDialog = new DatePickerDialog(this,
                (view, year, month, dayOfMonth) -> {
                    Calendar selectedDate = Calendar.getInstance();
                    selectedDate.set(year, month, dayOfMonth);

                    if (isStartDate) {
                        // Set to start of day (00:00:00.000)
                        selectedDate.set(Calendar.HOUR_OF_DAY, 0);
                        selectedDate.set(Calendar.MINUTE, 0);
                        selectedDate.set(Calendar.SECOND, 0);
                        selectedDate.set(Calendar.MILLISECOND, 0);
                        startDate = selectedDate.getTimeInMillis();
                        dateText.setText(new java.text.SimpleDateFormat("MM/dd/yyyy", java.util.Locale.getDefault()).format(selectedDate.getTime()));
                        // Clear period selections when custom date range is used
                        selectedPeriods.clear();
                    } else {
                        // Set to end of day (23:59:59.999)
                        selectedDate.set(Calendar.HOUR_OF_DAY, 23);
                        selectedDate.set(Calendar.MINUTE, 59);
                        selectedDate.set(Calendar.SECOND, 59);
                        selectedDate.set(Calendar.MILLISECOND, 999);
                        endDate = selectedDate.getTimeInMillis();
                        dateText.setText(new java.text.SimpleDateFormat("MM/dd/yyyy", java.util.Locale.getDefault()).format(selectedDate.getTime()));
                        // Clear period selections when custom date range is used
                        selectedPeriods.clear();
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
        int[] statusIds = {R.id.tvStatusTreated, R.id.tvStatusPending, R.id.tvStatusArchive};
        String[] statusNames = {"treated", "pending", "archived"};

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

    private boolean passesFilters(String diseaseName, String severity, String status, long timestamp) {
        // Debug logging for Healthy records
        if ("Healthy".equalsIgnoreCase(diseaseName)) {
            Log.e("NavHistory", "════════════════════════════════");
            Log.e("NavHistory", "🌱 FILTERING Healthy record");
            Log.e("NavHistory", "  diseaseName: " + diseaseName);
            Log.e("NavHistory", "  status: " + status);
            Log.e("NavHistory", "  selectedCategories: " + selectedCategories);
            Log.e("NavHistory", "  selectedStatuses: " + selectedStatuses);
            Log.e("NavHistory", "  currentQuery: '" + currentQuery + "'");
        }

        // Text search filter
        if (currentQuery != null && !currentQuery.isEmpty()) {
            String timeStr = new java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(new java.util.Date(timestamp));
            String dateStr = new java.text.SimpleDateFormat("MM/dd/yyyy", java.util.Locale.getDefault()).format(new java.util.Date(timestamp));
            String haystack = (diseaseName + " " + severity + " " + status + " " + timeStr + " " + dateStr).toLowerCase();
            if (!haystack.contains(currentQuery)) {
                if ("Healthy".equalsIgnoreCase(diseaseName)) {
                    Log.e("NavHistory", "❌ Healthy FILTERED OUT by search query: '" + currentQuery + "'");
                    Log.e("NavHistory", "════════════════════════════════");
                }
                return false;
            }
        }

        // Category filter
        if (!selectedCategories.isEmpty() && !selectedCategories.contains("All")) {
            boolean categoryMatch = false;
            for (String category : selectedCategories) {
                if (diseaseName.toLowerCase().contains(category.toLowerCase())) {
                    categoryMatch = true;
                    break;
                }
            }
            if (!categoryMatch) {
                if ("Healthy".equalsIgnoreCase(diseaseName)) {
                    Log.e("NavHistory", "❌ Healthy FILTERED OUT by category filter");
                    Log.e("NavHistory", "  selectedCategories: " + selectedCategories);
                    Log.e("NavHistory", "  diseaseName: " + diseaseName);
                    Log.e("NavHistory", "════════════════════════════════");
                }
                return false;
            }
        }

        // Status filter
        if (!selectedStatuses.isEmpty()) {
            // Special handling for "healthy" status - treat it as "archived" for filtering
            String filterStatus = status.toLowerCase();
            if ("healthy".equals(filterStatus)) {
                filterStatus = "archived"; // Healthy records should show when "archived" is selected
            }

            if (!selectedStatuses.contains(filterStatus)) {
                if ("Healthy".equalsIgnoreCase(diseaseName)) {
                    Log.e("NavHistory", "❌ Healthy FILTERED OUT by status filter");
                    Log.e("NavHistory", "  Original status: " + status);
                    Log.e("NavHistory", "  Filter status (mapped): " + filterStatus);
                    Log.e("NavHistory", "  selectedStatuses: " + selectedStatuses);
                    Log.e("NavHistory", "════════════════════════════════");
                }
                return false;
            }
        }

        // Date range filter (periods are converted to date ranges automatically)
        if (startDate != 0 && timestamp < startDate) {
            if ("Healthy".equalsIgnoreCase(diseaseName)) {
                Log.e("NavHistory", "❌ Healthy FILTERED OUT by start date");
                Log.e("NavHistory", "════════════════════════════════");
            }
            return false;
        }
        if (endDate != 0 && timestamp > endDate) {
            if ("Healthy".equalsIgnoreCase(diseaseName)) {
                Log.e("NavHistory", "❌ Healthy FILTERED OUT by end date");
                Log.e("NavHistory", "════════════════════════════════");
            }
            return false;
        }

        if ("Healthy".equalsIgnoreCase(diseaseName)) {
            Log.e("NavHistory", "✅ Healthy PASSED all filters!");
            Log.e("NavHistory", "════════════════════════════════");
        }

        return true;
    }

    private void highlightCurrentPage() {
        ImageView historyIcon = (ImageView) navHistory.getChildAt(0);
        TextView historyText = (TextView) navHistory.getChildAt(1);

        historyText.setTextColor(Color.parseColor("#E1EFD8"));
        historyIcon.setColorFilter(Color.parseColor("#E1EFD8"));
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Ensure any pending image uploads are pushed when returning to this screen
        try {
            com.example.ricecue.sync.ImageSyncManager.getInstance(this).syncPendingUploads();
        } catch (Exception ignored) {}

        // ✅ STEP 1: Load and display first (maintains sequence)
        loadAndDisplayHistory();
        highlightCurrentPage();

        // ✅ STEP 2: Then sync deletions in background (doesn't affect current display)
        String userId = getCurrentUserId();
        if (userId != null && !userId.isEmpty()) {
            com.example.ricecue.sync.FirestoreToRoomSyncManager syncManager =
                    com.example.ricecue.sync.FirestoreToRoomSyncManager.getInstance(this);

            // Sync deletions from Room DB first
            syncManager.syncDeletionsFromFirestore(userId, new com.example.ricecue.sync.FirestoreToRoomSyncManager.SyncCallback() {
                @Override
                public void onSuccess(int deletedCount) {
                    Log.d("NavHistory", "✅ Room DB deletion sync complete: " + deletedCount + " scans removed");

                    // ✅ SYNC 2: Delete from SharedPreferences (this is the key fix!)
                    syncManager.syncDeletionsFromSharedPreferences(userId, new com.example.ricecue.sync.FirestoreToRoomSyncManager.SyncCallback() {
                        @Override
                        public void onSuccess(int deletedCount) {
                            Log.d("NavHistory", "✅ SharedPreferences deletion sync complete: " + deletedCount + " entries removed");
                            // ✅ Only refresh if deletions occurred (preserves current view if no changes)
                            if (deletedCount > 0) {
                                runOnUiThread(() -> {
                                    android.widget.Toast.makeText(Nav_History.this,
                                            "Removed " + deletedCount + " deleted scan(s)",
                                            android.widget.Toast.LENGTH_SHORT).show();
                                    loadAndDisplayHistory(); // Refresh after deletion
                                    highlightCurrentPage();
                                });
                            }
                        }

                        @Override
                        public void onError(String error) {
                            Log.e("NavHistory", "❌ SharedPreferences deletion sync error: " + error);
                            // Don't refresh on error - keep current display
                        }
                    });
                }

                @Override
                public void onError(String error) {
                    Log.e("NavHistory", "❌ Room DB deletion sync error: " + error);
                    // Don't refresh on error - keep current display
                }
            });
        }
    }

    private SharedPreferences getHistoryPrefs() {
        String userId = getCurrentUserId();
        String name = "history_" + userId;
        return getSharedPreferences(name, MODE_PRIVATE);
    }

    private SharedPreferences getTreatmentPrefs() {
        String userId = getCurrentUserId();
        String name = "treatment_history_" + userId;
        return getSharedPreferences(name, MODE_PRIVATE);
    }

    // Sanitize historical Firebase URLs that used an invalid domain
    private String sanitizeFirebaseUrl(String url) {
        if (url == null) return null;
        if (url.contains("firebasestorage.app")) {
            // Older documents may contain this wrong host; switch to appspot.com bucket domain
            return url.replace("firebasestorage.app", "appspot.com");
        }
        return url;
    }

    /**
     * Sync Firestore data to local SharedPreferences
     * This ensures data persists across app reinstalls
     */
    private void syncFirestoreDataToLocal(Runnable onComplete) {
        String userId = getCurrentUserId();
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        Log.d("NavHistory", "=== Syncing Firestore data to local storage ===");
        Log.d("NavHistory", "User ID from getCurrentUserId(): " + userId);

        // Also check what's in SharedPreferences
        SharedPreferences riceCuePrefs = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);
        String savedUserId = riceCuePrefs.getString("userId", null);
        Log.d("NavHistory", "User ID from RiceCuePrefs: " + savedUserId);

        // ✅ PROPER FIX: Use the saved userId from SharedPreferences (for passcode login)
        final String finalUserId;
        if (savedUserId != null && !savedUserId.isEmpty()) {
            finalUserId = savedUserId;
            Log.d("NavHistory", "✅ Using saved userId from SharedPreferences: " + finalUserId);
        } else {
            finalUserId = userId;
            Log.d("NavHistory", "⚠️ Using getCurrentUserId() fallback: " + finalUserId);
        }

        db.collection("users").document(finalUserId).collection("scans")
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    Log.d("NavHistory", "Firestore query successful");
                    Log.d("NavHistory", "Number of documents found: " + queryDocumentSnapshots.size());

                    SharedPreferences historyPrefs = getHistoryPrefs();
                    SharedPreferences treatmentPrefs = getTreatmentPrefs();

                    // ✅ ADD: Get the set of locally deleted indices
                    Set<String> locallyDeletedIndices = historyPrefs.getStringSet("locally_deleted_indices", new HashSet<>());
                    if (locallyDeletedIndices == null) {
                        locallyDeletedIndices = new HashSet<>();
                    }
                    Log.d("NavHistory", "📋 Locally deleted indices (will skip sync): " + locallyDeletedIndices);

                    // DON'T clear - just overwrite/merge data from Firestore
                    // Clearing causes data loss and race conditions
                    Log.e("NavHistory", "📝 Merging Firestore data with local SharedPreferences (NOT clearing)");
                    SharedPreferences.Editor historyEditor = historyPrefs.edit();
                    SharedPreferences.Editor treatmentEditor = treatmentPrefs.edit();

                    int maxIndex = 0;
                    int syncedCount = 0;

                    for (DocumentSnapshot doc : queryDocumentSnapshots) {
                        try {
                            // ✅ ADD: Skip if marked as deleted in Firestore
                            Boolean isDeleted = doc.getBoolean("isDeleted");
                            if (isDeleted != null && isDeleted) {
                                Long indexLong = doc.getLong("historyIndex");
                                Log.d("NavHistory", "⏭️ Skipping index " + (indexLong != null ? indexLong.intValue() : "unknown") + " - marked as deleted in Firestore");
                                continue;
                            }

                            // Get historyIndex from Firestore
                            Long indexLong = doc.getLong("historyIndex");
                            if (indexLong == null) {
                                Log.w("NavHistory", "Skipping document without historyIndex: " + doc.getId());
                                continue;
                            }
                            int historyIndex = indexLong.intValue();

                            // ✅ ADD: Skip if this index was locally deleted by user
                            if (locallyDeletedIndices.contains(String.valueOf(historyIndex))) {
                                Log.d("NavHistory", "⏭️ Skipping index " + historyIndex + " - locally deleted by user");
                                if (historyIndex > maxIndex) {
                                    maxIndex = historyIndex; // Still track max index for count
                                }
                                continue; // Don't sync this card back
                            }

                            if (historyIndex > maxIndex) {
                                maxIndex = historyIndex;
                            }

                            String status = doc.getString("status");
                            String diseaseName = doc.getString("diseaseName");
                            String severity = doc.getString("severity");
                            String paddyLocation = doc.getString("paddyLocation");

                            // Handle Firestore Timestamp correctly
                            long datescanned;
                            try {
                                com.google.firebase.Timestamp timestamp = doc.getTimestamp("datescanned");
                                if (timestamp != null) {
                                    datescanned = timestamp.getSeconds() * 1000; // Convert to milliseconds
                                } else {
                                    datescanned = System.currentTimeMillis();
                                }
                            } catch (Exception e) {
                                Log.w("NavHistory", "Error reading datescanned timestamp: " + e.getMessage());
                                datescanned = System.currentTimeMillis();
                            }

                            Long confidenceLevel = doc.getLong("confidenceLevel");
                            String damagePercentage = doc.getString("damagePercentage");
                            String treatment = doc.getString("treatment");
                            String firebaseImageUrl = doc.getString("firebaseImageUrl");
                            Log.d("NavHistory", "📄 Document " + doc.getId() + " (historyIndex=" + historyIndex + ") firebaseImageUrl: " + (firebaseImageUrl != null && !firebaseImageUrl.isEmpty() ? "FOUND" : "EMPTY"));

                            // ✅ CRITICAL FIX: Check if local data exists before overwriting
                            String existingLocalDisease = historyPrefs.getString("disease_name_" + historyIndex, "");
                            long existingLocalTimestamp = historyPrefs.getLong("timestamp_" + historyIndex, 0);

                            String diseaseNameToSave = diseaseName != null ? diseaseName : "";

                            // 🚨 CRITICAL: Never let Healthy records overwrite disease records
                            if (!existingLocalDisease.isEmpty() &&
                                    !"Healthy".equalsIgnoreCase(existingLocalDisease) &&
                                    "Healthy".equalsIgnoreCase(diseaseNameToSave)) {
                                Log.e("NavHistory", "❌ BLOCKED: Healthy record trying to overwrite disease at index " + historyIndex);
                                Log.e("NavHistory", "   Existing disease: " + existingLocalDisease);
                                Log.e("NavHistory", "   This is likely a Firestore index collision bug!");
                                maxIndex = Math.max(maxIndex, historyIndex);
                                continue; // Skip this Healthy record, keep disease data
                            }

                            // Only sync if:
                            // 1. No local data exists at this index, OR
                            // 2. Firestore data is newer (later timestamp), OR
                            // 3. Local data is empty/incomplete
                            boolean shouldSync = existingLocalDisease.isEmpty() ||
                                    datescanned > existingLocalTimestamp ||
                                    existingLocalTimestamp == 0;

                            if (!shouldSync) {
                                Log.d("NavHistory", "⏭️ Skipping index " + historyIndex + " - local data is newer/complete");
                                Log.d("NavHistory", "   Local: " + existingLocalDisease + " @ " + existingLocalTimestamp);
                                Log.d("NavHistory", "   Firestore: " + diseaseNameToSave + " @ " + datescanned);
                                continue; // Skip this record, keep local data
                            }

                            // Sync from Firestore to local
                            historyEditor.putString("disease_name_" + historyIndex, diseaseNameToSave);
                            historyEditor.putString("severity_" + historyIndex, severity != null ? severity : "Unknown");
                            historyEditor.putString("status_" + historyIndex, status != null ? status : "archive");
                            historyEditor.putString("paddy_location_" + historyIndex, paddyLocation != null ? paddyLocation : "");
                            historyEditor.putLong("timestamp_" + historyIndex, datescanned);
                            historyEditor.putInt("accuracy_" + historyIndex, confidenceLevel != null ? confidenceLevel.intValue() : 0);

                            Log.e("NavHistory", "✅ Syncing index " + historyIndex + ": " + diseaseNameToSave +
                                    " (status: " + status + ", hasImage: " + (firebaseImageUrl != null && !firebaseImageUrl.isEmpty()) + ")");
                            historyEditor.putString("damage_percentage_" + historyIndex, damagePercentage != null ? damagePercentage : "0");
                            historyEditor.putString("treatment_text_" + historyIndex, treatment != null ? treatment : "");
                            String urlToSave = firebaseImageUrl != null ? firebaseImageUrl : "";
                            historyEditor.putString("firebase_image_url_" + historyIndex, urlToSave);
                            Log.d("NavHistory", "🔥 Syncing firebase_image_url_" + historyIndex + ": " + (urlToSave.isEmpty() ? "EMPTY" : "FOUND"));

                            // Also save to treatment SharedPreferences if pending or treated
                            if ("pending".equals(status) || "treated".equals(status)) {
                                treatmentEditor.putString("disease_name_" + historyIndex, diseaseName != null ? diseaseName : "");
                                treatmentEditor.putString("severity_" + historyIndex, severity != null ? severity : "Unknown");
                                treatmentEditor.putString("status_" + historyIndex, status);
                                treatmentEditor.putString("paddy_location_" + historyIndex, paddyLocation != null ? paddyLocation : "");
                                treatmentEditor.putLong("timestamp_" + historyIndex, datescanned);
                                treatmentEditor.putInt("accuracy_" + historyIndex, confidenceLevel != null ? confidenceLevel.intValue() : 0);
                                treatmentEditor.putString("damage_percentage_" + historyIndex, damagePercentage != null ? damagePercentage : "0");
                                treatmentEditor.putString("treatment_text_" + historyIndex, treatment != null ? treatment : "");
                                treatmentEditor.putString("firebase_image_url_" + historyIndex, firebaseImageUrl != null ? firebaseImageUrl : "");
                            }

                            syncedCount++;
                        } catch (Exception e) {
                            Log.e("NavHistory", "Error syncing document: " + doc.getId(), e);
                        }
                    }

                    // ✅ FIX: DON'T remove local-only data (like fresh Healthy scans that haven't synced yet)
                    // Only update maxIndex if Firestore has MORE data than local
                    int oldCount = historyPrefs.getInt("history_count", 0);
                    int finalCount = Math.max(maxIndex, oldCount);

                    Log.d("NavHistory", "Count reconciliation:");
                    Log.d("NavHistory", "  Old local count: " + oldCount);
                    Log.d("NavHistory", "  Max Firestore index: " + maxIndex);
                    Log.d("NavHistory", "  Final count: " + finalCount);

                    // ✅ CRITICAL: Check if there are local-only records beyond Firestore's maxIndex
                    boolean hasLocalOnlyData = false;
                    for (int i = maxIndex + 1; i <= oldCount; i++) {
                        String localDisease = historyPrefs.getString("disease_name_" + i, "");
                        if (!localDisease.isEmpty()) {
                            hasLocalOnlyData = true;
                            Log.d("NavHistory", "  Found local-only data at index " + i + ": " + localDisease);
                        }
                    }

                    if (hasLocalOnlyData) {
                        Log.d("NavHistory", "✅ Preserving local-only data (e.g., Healthy scans pending upload)");
                    }

                    // Update counts (keep the higher count to preserve local data)
                    historyEditor.putInt("history_count", finalCount);
                    treatmentEditor.putInt("treatment_count", finalCount);
                    historyEditor.apply();
                    treatmentEditor.apply();

                    Log.e("NavHistory", "════════════════════════════════");
                    Log.e("NavHistory", "✅ FIRESTORE SYNC COMPLETE");
                    Log.e("NavHistory", "Documents found: " + queryDocumentSnapshots.size());
                    Log.e("NavHistory", "Synced count: " + syncedCount);
                    Log.e("NavHistory", "Max index: " + maxIndex);
                    Log.e("NavHistory", "history_count set to: " + maxIndex);
                    Log.e("NavHistory", "treatment_count set to: " + maxIndex);
                    Log.e("NavHistory", "════════════════════════════════");

                    // ✅ NEW: Sync rescans from Firestore to RescanRecord table
                    syncAllRescansFromFirestore(finalUserId, queryDocumentSnapshots, onComplete);
                })
                .addOnFailureListener(e -> {
                    Log.e("NavHistory", "❌ Failed to sync from Firestore: " + e.getMessage(), e);

                    // Still show local data if sync fails
                    if (onComplete != null) {
                        runOnUiThread(onComplete);
                    }
                });
    }

    /**
     * Sync all rescans from Firestore rescans subcollections to RescanRecord table
     * Called after regular scans are synced
     */
    private void syncAllRescansFromFirestore(String userId, com.google.firebase.firestore.QuerySnapshot scansSnapshot, Runnable onComplete) {
        Log.d("NavHistory", "=== Syncing rescans from Firestore ===");

        if (scansSnapshot.isEmpty()) {
            Log.d("NavHistory", "No scans to sync rescans for");
            if (onComplete != null) {
                runOnUiThread(onComplete);
            }
            return;
        }

        // Use executor for database operations
        java.util.concurrent.Executor executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        final int totalScans = scansSnapshot.size();
        final java.util.concurrent.atomic.AtomicInteger completedScans = new java.util.concurrent.atomic.AtomicInteger(0);
        final java.util.concurrent.atomic.AtomicInteger totalRescansSynced = new java.util.concurrent.atomic.AtomicInteger(0);

        for (com.google.firebase.firestore.DocumentSnapshot scanDoc : scansSnapshot.getDocuments()) {
            String scanId = scanDoc.getId();
            Long historyIndexLong = scanDoc.getLong("historyIndex");

            if (historyIndexLong == null) {
                completedScans.incrementAndGet();
                continue;
            }

            int historyIndex = historyIndexLong.intValue();

            // Fetch rescans subcollection for this scan
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("users").document(userId)
                    .collection("scans").document(scanId)
                    .collection("rescans")
                    .get()
                    .addOnSuccessListener(rescansSnapshot -> {
                        if (!rescansSnapshot.isEmpty()) {
                            Log.d("NavHistory", "📊 Found " + rescansSnapshot.size() + " rescans for scan " + historyIndex);

                            // Save each rescan to Room database
                            executor.execute(() -> {
                                com.example.ricecue.database.AppDatabase db =
                                        com.example.ricecue.database.AppDatabase.getInstance(Nav_History.this);
                                com.example.ricecue.database.RescanRecordDao rescanDao = db.rescanRecordDao();

                                for (com.google.firebase.firestore.DocumentSnapshot rescanDoc : rescansSnapshot.getDocuments()) {
                                    try {
                                        // Check if rescan already exists
                                        Long rescanNumberLong = rescanDoc.getLong("rescanNumber");
                                        if (rescanNumberLong == null) continue;

                                        int rescanNumber = rescanNumberLong.intValue();

                                        // Check if already in database
                                        java.util.List<com.example.ricecue.database.RescanRecord> existing =
                                                rescanDao.getRescansByHistoryIndex(historyIndex);
                                        boolean alreadyExists = false;
                                        for (com.example.ricecue.database.RescanRecord r : existing) {
                                            if (r.rescanNumber == rescanNumber) {
                                                alreadyExists = true;
                                                Log.d("NavHistory", "  Rescan #" + rescanNumber + " already exists, skipping");
                                                break;
                                            }
                                        }

                                        if (alreadyExists) continue;

                                        // Create RescanRecord from Firestore data
                                        com.example.ricecue.database.RescanRecord rescan = new com.example.ricecue.database.RescanRecord();
                                        rescan.parentHistoryIndex = historyIndex;
                                        rescan.parentFirestoreScanId = scanId;
                                        rescan.firestoreRescanId = rescanDoc.getId();
                                        rescan.rescanNumber = rescanNumber;

                                        // Disease data
                                        rescan.originalDisease = rescanDoc.getString("originalDisease");
                                        rescan.originalSeverity = rescanDoc.getString("originalSeverity");
                                        rescan.newDisease = rescanDoc.getString("newDisease");
                                        rescan.newSeverity = rescanDoc.getString("newSeverity");

                                        // Scan details
                                        Long confidenceLong = rescanDoc.getLong("confidenceLevel");
                                        rescan.confidenceLevel = confidenceLong != null ? confidenceLong.intValue() : 0;
                                        rescan.damagePercentage = rescanDoc.getString("damagePercentage");
                                        rescan.status = rescanDoc.getString("status");

                                        // Location data
                                        rescan.paddyLocation = rescanDoc.getString("paddyLocation");

                                        // GPS data
                                        rescan.latitude = rescanDoc.getDouble("latitude");
                                        rescan.longitude = rescanDoc.getDouble("longitude");
                                        Double gpsAccuracyDouble = rescanDoc.getDouble("gpsAccuracy");
                                        rescan.gpsAccuracy = gpsAccuracyDouble != null ? gpsAccuracyDouble.floatValue() : null;
                                        Boolean locationEnabledBool = rescanDoc.getBoolean("locationEnabled");
                                        rescan.locationEnabled = locationEnabledBool != null ? locationEnabledBool : false;

                                        // Image URL
                                        rescan.firebaseImageUrl = rescanDoc.getString("firebaseImageUrl");
                                        rescan.imagePendingUpload = (rescan.firebaseImageUrl == null || rescan.firebaseImageUrl.isEmpty());

                                        // Timestamps
                                        com.google.firebase.Timestamp rescanTimestamp = rescanDoc.getTimestamp("rescanDate");
                                        if (rescanTimestamp != null) {
                                            rescan.rescanDate = rescanTimestamp.getSeconds() * 1000;
                                        } else {
                                            rescan.rescanDate = System.currentTimeMillis();
                                        }

                                        rescan.syncedToFirestore = true;

                                        // Insert into database
                                        long insertedId = rescanDao.insert(rescan);
                                        totalRescansSynced.incrementAndGet();

                                        Log.d("NavHistory", "  ✅ Rescan #" + rescanNumber + " synced to Room DB (ID: " + insertedId + ")");

                                    } catch (Exception e) {
                                        Log.e("NavHistory", "❌ Error syncing rescan: " + e.getMessage(), e);
                                    }
                                }
                            });
                        }

                        // Track completion
                        int completed = completedScans.incrementAndGet();
                        if (completed == totalScans) {
                            // All scans processed
                            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                                Log.e("NavHistory", "════════════════════════════════");
                                Log.e("NavHistory", "✅ RESCAN SYNC COMPLETE");
                                Log.e("NavHistory", "Total rescans synced: " + totalRescansSynced.get());
                                Log.e("NavHistory", "════════════════════════════════");

                                if (onComplete != null) {
                                    runOnUiThread(onComplete);
                                }
                            }, 1000); // Small delay to ensure DB operations complete
                        }
                    })
                    .addOnFailureListener(e -> {
                        Log.e("NavHistory", "❌ Failed to fetch rescans for scan " + scanId + ": " + e.getMessage());

                        // Track completion even on failure
                        int completed = completedScans.incrementAndGet();
                        if (completed == totalScans && onComplete != null) {
                            runOnUiThread(onComplete);
                        }
                    });
        }
    }

    private void syncRescansForScan(String userId, String scanId, int historyIndex, Runnable onScanComplete) {
        // This method is kept for potential future use or individual scan rescan sync
        Log.d("NavHistory", "Syncing rescans for scan: " + scanId + " (historyIndex: " + historyIndex + ")");

        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users").document(userId)
                .collection("scans").document(scanId)
                .collection("rescans")
                .get()
                .addOnSuccessListener(rescansSnapshot -> {
                    if (rescansSnapshot.isEmpty()) {
                        Log.d("NavHistory", "No rescans for scan " + historyIndex);
                        if (onScanComplete != null) onScanComplete.run();
                        return;
                    }

                    Log.d("NavHistory", "Found " + rescansSnapshot.size() + " rescans for scan " + historyIndex);

                    // Process rescans in background
                    new Thread(() -> {
                        com.example.ricecue.database.AppDatabase db =
                                com.example.ricecue.database.AppDatabase.getInstance(Nav_History.this);

                        for (com.google.firebase.firestore.DocumentSnapshot rescanDoc : rescansSnapshot.getDocuments()) {
                            // Similar processing as above
                            // (code already included in syncAllRescansFromFirestore)
                        }

                        if (onScanComplete != null) {
                            runOnUiThread(onScanComplete);
                        }
                    }).start();
                })
                .addOnFailureListener(e -> {
                    Log.e("NavHistory", "Failed to fetch rescans: " + e.getMessage());
                    if (onScanComplete != null) onScanComplete.run();
                });
    }

    /**
     * Show delete confirmation dialog for a history card
     */
    private void showDeleteDialog(int historyIndex, String diseaseName) {
        androidx.appcompat.app.AlertDialog.Builder builder = new androidx.appcompat.app.AlertDialog.Builder(this);
        builder.setTitle("Delete Scan");
        builder.setMessage("Are you sure you want to delete this scan?");
        builder.setPositiveButton("Delete", (dialog, which) -> {
            deleteCardLocally(historyIndex);
        });
        builder.setNegativeButton("Cancel", (dialog, which) -> {
            dialog.dismiss();
        });
        builder.setCancelable(true);
        builder.show();
    }

    /**
     * Delete card data from local SharedPreferences only (not from database)
     * Also marks the Firestore document as deleted so web won't show it
     */
    private void deleteCardLocally(int historyIndex) {
        try {
            String userId = getCurrentUserId();
            SharedPreferences historyPrefs = getHistoryPrefs();
            SharedPreferences treatmentPrefs = getTreatmentPrefs();

            // ✅ ADD: Get the set of locally deleted indices
            Set<String> deletedIndices = historyPrefs.getStringSet("locally_deleted_indices", new HashSet<>());
            if (deletedIndices == null) {
                deletedIndices = new HashSet<>();
            }
            // Create a mutable copy (SharedPreferences returns immutable set)
            Set<String> mutableDeletedIndices = new HashSet<>(deletedIndices);
            mutableDeletedIndices.add(String.valueOf(historyIndex));

            // Delete from history SharedPreferences
            SharedPreferences.Editor historyEditor = historyPrefs.edit();
            historyEditor.remove("disease_name_" + historyIndex);
            historyEditor.remove("severity_" + historyIndex);
            historyEditor.remove("damage_percentage_" + historyIndex);
            historyEditor.remove("treatment_text_" + historyIndex);
            historyEditor.remove("timestamp_" + historyIndex);
            historyEditor.remove("accuracy_" + historyIndex);
            historyEditor.remove("paddy_location_" + historyIndex);
            historyEditor.remove("status_" + historyIndex);
            historyEditor.remove("firebase_image_url_" + historyIndex);
            historyEditor.remove("local_image_path_" + historyIndex);

            // ✅ ADD: Save the updated deleted indices set
            historyEditor.putStringSet("locally_deleted_indices", mutableDeletedIndices);
            historyEditor.apply();

            // Delete from treatment SharedPreferences
            SharedPreferences.Editor treatmentEditor = treatmentPrefs.edit();
            treatmentEditor.remove("disease_name_" + historyIndex);
            treatmentEditor.remove("severity_" + historyIndex);
            treatmentEditor.remove("damage_percentage_" + historyIndex);
            treatmentEditor.remove("treatment_text_" + historyIndex);
            treatmentEditor.remove("timestamp_" + historyIndex);
            treatmentEditor.remove("accuracy_" + historyIndex);
            treatmentEditor.remove("paddy_location_" + historyIndex);
            treatmentEditor.remove("status_" + historyIndex);
            treatmentEditor.remove("firebase_image_url_" + historyIndex);
            treatmentEditor.remove("local_image_path_" + historyIndex);
            treatmentEditor.remove("checkbox_1_" + historyIndex);
            treatmentEditor.remove("checkbox_2_" + historyIndex);
            treatmentEditor.remove("checkbox_3_" + historyIndex);
            treatmentEditor.remove("checkbox_4_" + historyIndex);
            treatmentEditor.apply();

            Log.d("NavHistory", "✅ Deleted card locally from SharedPreferences: index " + historyIndex);
            Log.d("NavHistory", "✅ Added to locally_deleted_indices set (will not sync from Firestore)");

            // ✅ ADD: Mark as deleted in Firestore (so web won't show it)
            markScanAsDeletedInFirestore(userId, historyIndex);

            // Refresh the display
            runOnUiThread(() -> {
                loadAndDisplayHistory();
                android.widget.Toast.makeText(Nav_History.this,
                        "Scan deleted locally",
                        android.widget.Toast.LENGTH_SHORT).show();
            });

        } catch (Exception e) {
            Log.e("NavHistory", "❌ Error deleting card locally: " + e.getMessage(), e);
            runOnUiThread(() -> {
                android.widget.Toast.makeText(Nav_History.this,
                        "Error deleting scan",
                        android.widget.Toast.LENGTH_SHORT).show();
            });
        }
    }

    /**
     * Mark scan as deleted in Firestore (adds isDeleted flag)
     * This prevents the web from displaying it, but keeps data in database
     */
    private void markScanAsDeletedInFirestore(String userId, int historyIndex) {
        if (userId == null || userId.isEmpty()) {
            Log.w("NavHistory", "⚠️ Cannot mark as deleted in Firestore - no userId");
            return;
        }

        FirebaseFirestore db = FirebaseFirestore.getInstance();

        // Find the scan document by historyIndex
        db.collection("users")
                .document(userId)
                .collection("scans")
                .whereEqualTo("historyIndex", historyIndex)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (!querySnapshot.isEmpty()) {
                        // Update all matching documents (should only be one)
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            Map<String, Object> updates = new HashMap<>();
                            updates.put("isDeleted", true);
                            updates.put("deletedAt", com.google.firebase.Timestamp.now());
                            updates.put("updatedAt", com.google.firebase.Timestamp.now());

                            doc.getReference().update(updates)
                                    .addOnSuccessListener(aVoid -> {
                                        Log.d("NavHistory", "✅ Marked scan as deleted in Firestore: " + doc.getId());
                                    })
                                    .addOnFailureListener(e -> {
                                        Log.e("NavHistory", "❌ Failed to mark as deleted in Firestore: " + e.getMessage());
                                    });
                        }
                    } else {
                        Log.d("NavHistory", "⚠️ Scan not found in Firestore (may not be synced yet): index " + historyIndex);
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e("NavHistory", "❌ Error querying Firestore for deletion: " + e.getMessage());
                });
    }

    private String getCurrentUserId() {
        // ✅ Unified with ImageSyncManager: Prefer SharedPreferences first, then Firebase, then anonymous
        SharedPreferences prefs = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);
        String userId = prefs.getString("userId", null);
        if (userId != null && !userId.isEmpty()) {
            Log.d("NavHistory", "Using userId from SharedPreferences: " + userId);
            return userId;
        }

        if (currentUser != null) {
            Log.d("NavHistory", "Using Firebase Auth UID: " + currentUser.getUid());
            return currentUser.getUid();
        }

        String androidId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
        String fallback = "anonymous_" + (androidId != null ? androidId : "unknown");
        Log.w("NavHistory", "⚠️ No userId found, using anonymous: " + fallback);
        return fallback;
    }

    /**
     * Override back button to go directly to Dashboard
     * This prevents multiple Nav_History instances in the stack
     */
    @Override
    public void onBackPressed() {
        Intent intent = new Intent(Nav_History.this, Dashboard.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }

    /**
     * Helper class to hold history record data for sorting
     */
    private static class HistoryRecord {
        int index;
        String diseaseName;
        String severity;
        long timestamp;
        String status;
        String paddyLocation;

        HistoryRecord(int index, String diseaseName, String severity, long timestamp,
                      String status, String paddyLocation) {
            this.index = index;
            this.diseaseName = diseaseName;
            this.severity = severity;
            this.timestamp = timestamp;
            this.status = status;
            this.paddyLocation = paddyLocation;
        }
    }
}