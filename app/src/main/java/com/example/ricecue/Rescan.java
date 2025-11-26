package com.example.ricecue;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.CheckBox;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import android.provider.Settings;

import com.example.ricecue.firebase.FirestoreScanManager;
import com.example.ricecue.utils.ImageCache;

import java.io.File;
import java.io.FileOutputStream;

public class Rescan extends AppCompatActivity {

    private Button buttonRescan;
    private LinearLayout backButton;
    private LinearLayout markTreatedButton;
    private ProgressBar progressBar;
    private TextView progressPercent;
    private TextView diseaseTitle;
    private TextView locationDate;
    private TextView dateTime;
    private ImageView scannedImage;
    private LinearLayout severityScale;
    private TextView tvFromLabel, tvToLabel, tvOldSeverity, tvNewSeverity;
    private CheckBox cb1, cb2, cb3, cb4;
    private TextView tvPrev1, tvPrev2, tvPrev3, tvPrev4;
    private SharedPreferences prefs;
    private int treatmentIndex = -1;
    private com.google.firebase.auth.FirebaseAuth mAuth;
    private com.google.firebase.auth.FirebaseUser currentUser;
    private boolean isTreated = false;
    private boolean isLoadingStates = false;

    // Rescan tracking
    private String originalDisease;
    private String originalSeverity;
    private String paddyLocation;
    private boolean isRescanResult = false;
    private boolean isFromHistory = false;  // ✅ Flag to track if navigated from Nav_History

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_rescan);

        Log.e("Rescan", "════════════════════════════════");
        Log.e("Rescan", "🔵 onCreate() called - ACTIVITY CREATED");

        // Initialize views
        initializeViews();

        // Initialize storage/context
        treatmentIndex = getIntent().getIntExtra("treatment_index", -1);
        isFromHistory = getIntent().getBooleanExtra("isFromHistory", false);  // ✅ Check if navigated from Nav_History
        mAuth = com.google.firebase.auth.FirebaseAuth.getInstance();
        currentUser = mAuth.getCurrentUser();
        prefs = getSharedPreferences("treatment_history_" + getCurrentUserId(), MODE_PRIVATE);

        Log.e("Rescan", "Treatment Index: " + treatmentIndex);
        Log.e("Rescan", "User ID: " + getCurrentUserId());
        Log.e("Rescan", "SharedPreferences: treatment_history_" + getCurrentUserId());
        Log.e("Rescan", "════════════════════════════════");

        // Load original data from SharedPreferences
        loadOriginalData();

        // ✅ CRITICAL: If severity is missing, load it first before proceeding
        if ((originalSeverity == null || originalSeverity.isEmpty()) && treatmentIndex != -1) {
            Log.w("Rescan", "⚠️ Severity missing - loading from database before continuing...");
            loadSeverityAndContinue();
            return;
        }

        // Check if this is a rescan result
        checkIfRescanResult();

        // Check if already treated
        checkTreatmentStatus();

        // Setup click listeners
        setupClickListeners();

        // Populate header fields
        populateHeader();

        // Load and display image
        loadScannedImage();

        // Setup progress logic
        setupProgressLogic();

        // Load disease-specific treatments
        loadDiseaseSpecificTreatments();
    }

    private void initializeViews() {
        buttonRescan = findViewById(R.id.buttonRescan);
        backButton = findViewById(R.id.backButton);
        markTreatedButton = findViewById(R.id.markTreatedButton);
        progressBar = findViewById(R.id.progressBar);
        progressPercent = findViewById(R.id.progressPercent);
        diseaseTitle = findViewById(R.id.diseaseTitle);
        locationDate = findViewById(R.id.locationDate);
        dateTime = findViewById(R.id.dateTime);
        scannedImage = findViewById(R.id.scannedImage);
        severityScale = findViewById(R.id.severityScale);
        tvFromLabel = findViewById(R.id.tvFromLabel);
        tvToLabel = findViewById(R.id.tvToLabel);
        tvOldSeverity = findViewById(R.id.tvOldSeverity);
        tvNewSeverity = findViewById(R.id.tvNewSeverity);
        cb1 = findViewById(R.id.cbPrevention1);
        cb2 = findViewById(R.id.cbPrevention2);
        cb3 = findViewById(R.id.cbPrevention3);
        cb4 = findViewById(R.id.cbPrevention4);
        tvPrev1 = findViewById(R.id.tvPrev1);
        tvPrev2 = findViewById(R.id.tvPrev2);
        tvPrev3 = findViewById(R.id.tvPrev3);
        tvPrev4 = findViewById(R.id.tvPrev4);
    }

    private void loadOriginalData() {
        Log.d("Rescan", "════════════════════════════════");
        Log.d("Rescan", "📂 loadOriginalData()");

        // First, try to load from intent (most reliable source)
        originalDisease = getIntent().getStringExtra("diseaseName");
        originalSeverity = getIntent().getStringExtra("severity");  // ✅ Load from intent
        paddyLocation = getIntent().getStringExtra("paddyLocation");

        Log.d("Rescan", "From Intent:");
        Log.d("Rescan", "  originalDisease: " + originalDisease);
        Log.d("Rescan", "  originalSeverity: " + originalSeverity);
        Log.d("Rescan", "  paddyLocation: " + paddyLocation);

        // If not in intent and we have a valid treatmentIndex, load from SharedPreferences
        if (treatmentIndex != -1 && prefs != null) {
            if (originalDisease == null || originalDisease.isEmpty()) {
                originalDisease = prefs.getString("disease_name_" + treatmentIndex, "");
                Log.d("Rescan", "Loaded originalDisease from SharedPreferences: " + originalDisease);
            }
            if (originalSeverity == null || originalSeverity.isEmpty()) {
                originalSeverity = prefs.getString("severity_" + treatmentIndex, "");
                Log.d("Rescan", "Loaded originalSeverity from SharedPreferences: " + originalSeverity);
            }
            if (paddyLocation == null || paddyLocation.isEmpty()) {
                paddyLocation = prefs.getString("paddy_location_" + treatmentIndex, "");
                Log.d("Rescan", "Loaded paddyLocation from SharedPreferences: " + paddyLocation);
            }
        }

        Log.d("Rescan", "Final loaded values:");
        Log.d("Rescan", "  originalDisease: " + originalDisease);
        Log.d("Rescan", "  originalSeverity: " + originalSeverity);
        Log.d("Rescan", "  paddyLocation: " + paddyLocation);

        // ✅ FALLBACK: If originalSeverity is still empty, try to get from ScanRecord database
        if ((originalSeverity == null || originalSeverity.isEmpty()) && treatmentIndex != -1) {
            Log.w("Rescan", "⚠️ originalSeverity is empty, querying ScanRecord database...");
            loadSeverityFromDatabase();
        }

        Log.d("Rescan", "════════════════════════════════");
    }

    /**
     * Load severity and then continue with initialization
     * This ensures severity is available before any comparisons
     */
    private void loadSeverityAndContinue() {
        new Thread(() -> {
            try {
                // Try ScanRecord database first
                com.example.ricecue.database.AppDatabase db =
                        com.example.ricecue.database.AppDatabase.getInstance(this);

                com.example.ricecue.database.ScanRecord scan =
                        db.scanRecordDao().getByHistoryIndex(treatmentIndex);

                if (scan != null && scan.severity != null && !scan.severity.isEmpty()) {
                    originalSeverity = scan.severity;
                    Log.d("Rescan", "✅ Loaded originalSeverity from DB: " + originalSeverity);

                    // Save to SharedPreferences
                    if (prefs != null) {
                        prefs.edit().putString("severity_" + treatmentIndex, originalSeverity).apply();
                    }

                    // Continue initialization on UI thread
                    runOnUiThread(() -> continueInitialization());
                    return;
                }

                // If not in database, try Firestore
                Log.d("Rescan", "Not in DB, trying Firestore...");
                loadSeverityFromFirestoreAndContinue();

            } catch (Exception e) {
                Log.e("Rescan", "❌ Error loading severity from database", e);
                loadSeverityFromFirestoreAndContinue();
            }
        }).start();
    }

    /**
     * Load severity from Firestore and continue initialization
     */
    private void loadSeverityFromFirestoreAndContinue() {
        String userId = getCurrentUserId();
        Log.d("Rescan", "🔍 Querying Firestore for severity...");

        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users").document(userId).collection("scans")
                .whereEqualTo("historyIndex", treatmentIndex)
                .limit(1)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (!querySnapshot.isEmpty()) {
                        String severity = querySnapshot.getDocuments().get(0).getString("severity");
                        if (severity != null && !severity.isEmpty()) {
                            originalSeverity = severity;
                            Log.d("Rescan", "✅ Loaded originalSeverity from Firestore: " + originalSeverity);

                            // Save to SharedPreferences
                            if (prefs != null) {
                                prefs.edit().putString("severity_" + treatmentIndex, originalSeverity).apply();
                            }
                        } else {
                            Log.e("Rescan", "❌ Severity is null/empty in Firestore");
                        }
                    } else {
                        Log.e("Rescan", "❌ No Firestore document found");
                    }

                    // Continue initialization regardless
                    runOnUiThread(() -> continueInitialization());
                })
                .addOnFailureListener(e -> {
                    Log.e("Rescan", "❌ Failed to load severity from Firestore", e);
                    // Continue anyway
                    runOnUiThread(() -> continueInitialization());
                });
    }

    /**
     * Continue initialization after severity is loaded
     */
    private void continueInitialization() {
        Log.d("Rescan", "🔄 Continuing initialization with severity: " + originalSeverity);

        // Check if this is a rescan result
        checkIfRescanResult();

        // Check if already treated
        checkTreatmentStatus();

        // Setup click listeners
        setupClickListeners();

        // Populate header fields
        populateHeader();

        // Load and display image
        loadScannedImage();

        // Setup progress logic
        setupProgressLogic();

        // Load disease-specific treatments
        loadDiseaseSpecificTreatments();
    }

    /**
     * Fallback: Load severity from ScanRecord database if not in intent/SharedPreferences
     */
    private void loadSeverityFromDatabase() {
        new Thread(() -> {
            try {
                com.example.ricecue.database.AppDatabase db =
                        com.example.ricecue.database.AppDatabase.getInstance(this);

                com.example.ricecue.database.ScanRecord scan =
                        db.scanRecordDao().getByHistoryIndex(treatmentIndex);  // ✅ Correct method name

                if (scan != null && scan.severity != null && !scan.severity.isEmpty()) {
                    originalSeverity = scan.severity;
                    Log.d("Rescan", "✅ Loaded originalSeverity from ScanRecord DB: " + originalSeverity);

                    // ✅ Save to SharedPreferences for future use
                    if (prefs != null) {
                        prefs.edit().putString("severity_" + treatmentIndex, originalSeverity).apply();
                        Log.d("Rescan", "✅ Saved severity to SharedPreferences for future use");
                    }

                    // ✅ Re-trigger comparison if this was a rescan result
                    if (isRescanResult && prefs != null && treatmentIndex != -1) {
                        String newDisease = prefs.getString("rescan_disease_" + treatmentIndex, null);
                        String newSeverity = prefs.getString("rescan_severity_" + treatmentIndex, null);

                        if (newDisease != null && newSeverity != null) {
                            Log.d("Rescan", "🔄 Re-running comparison with loaded severity from DB...");
                            runOnUiThread(() -> {
                                handleDiseaseComparison(originalDisease, newDisease, originalSeverity, newSeverity);
                            });
                        }
                    }
                } else {
                    Log.e("Rescan", "❌ No ScanRecord found or severity empty for historyIndex: " + treatmentIndex);
                    // Try Firestore as last resort
                    loadSeverityFromFirestore();
                }
            } catch (Exception e) {
                Log.e("Rescan", "❌ Error loading severity from database", e);
                // Try Firestore as last resort
                loadSeverityFromFirestore();
            }
        }).start();
    }

    /**
     * Last resort: Load severity from Firestore
     */
    private void loadSeverityFromFirestore() {
        String userId = getCurrentUserId();
        Log.d("Rescan", "🔍 Querying Firestore for severity...");

        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users").document(userId).collection("scans")
                .whereEqualTo("historyIndex", treatmentIndex)
                .limit(1)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (!querySnapshot.isEmpty()) {
                        String severity = querySnapshot.getDocuments().get(0).getString("severity");
                        if (severity != null && !severity.isEmpty()) {
                            originalSeverity = severity;
                            Log.d("Rescan", "✅ Loaded originalSeverity from Firestore: " + originalSeverity);

                            // Save to SharedPreferences
                            if (prefs != null) {
                                prefs.edit().putString("severity_" + treatmentIndex, originalSeverity).apply();
                            }

                            // Re-trigger comparison if needed
                            if (isRescanResult && prefs != null && treatmentIndex != -1) {
                                String newDisease = prefs.getString("rescan_disease_" + treatmentIndex, null);
                                String newSeverity = prefs.getString("rescan_severity_" + treatmentIndex, null);

                                if (newDisease != null && newSeverity != null) {
                                    Log.d("Rescan", "🔄 Re-running comparison with Firestore severity...");
                                    runOnUiThread(() -> {
                                        handleDiseaseComparison(originalDisease, newDisease, originalSeverity, newSeverity);
                                    });
                                }
                            }
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e("Rescan", "❌ Failed to load severity from Firestore", e);
                });
    }

    private String getCurrentDisease() {
        // Check if there's a rescanned disease, use that; otherwise use original
        if (prefs != null && treatmentIndex != -1) {
            boolean hasRescanned = prefs.getBoolean("has_rescanned_" + treatmentIndex, false);
            if (hasRescanned) {
                String rescannedDisease = prefs.getString("rescan_disease_" + treatmentIndex, null);
                if (rescannedDisease != null && !rescannedDisease.isEmpty()) {
                    // ✅ CRITICAL: Validate that saved rescan disease matches original
                    if (originalDisease != null && !originalDisease.isEmpty()) {
                        if (!isSameDisease(originalDisease, rescannedDisease)) {
                            Log.w("Rescan", "⚠️ Found mismatched rescan data - clearing it");
                            Log.w("Rescan", "  Original: " + originalDisease);
                            Log.w("Rescan", "  Saved rescan: " + rescannedDisease);
                            // Clear the mismatched data
                            clearRescanData();
                            // Return original disease instead
                            return originalDisease;
                        }
                    }
                    return rescannedDisease;
                }
            }
        }
        return originalDisease;
    }

    private String getCurrentSeverity() {
        // Check if there's a rescanned severity, use that; otherwise use original
        if (prefs != null && treatmentIndex != -1) {
            boolean hasRescanned = prefs.getBoolean("has_rescanned_" + treatmentIndex, false);
            if (hasRescanned) {
                String rescannedDisease = prefs.getString("rescan_disease_" + treatmentIndex, null);
                String rescannedSeverity = prefs.getString("rescan_severity_" + treatmentIndex, null);

                // ✅ CRITICAL: Validate that saved rescan disease matches original
                if (rescannedDisease != null && !rescannedDisease.isEmpty() &&
                        originalDisease != null && !originalDisease.isEmpty()) {
                    if (!isSameDisease(originalDisease, rescannedDisease)) {
                        Log.w("Rescan", "⚠️ Found mismatched rescan severity data - will use original");
                        // Don't clear here, getCurrentDisease() will handle it
                        return originalSeverity;
                    }
                }

                if (rescannedSeverity != null && !rescannedSeverity.isEmpty()) {
                    return rescannedSeverity;
                }
            }
        }
        return originalSeverity;
    }

    private void checkIfRescanResult() {
        // Check if we're returning from Btn_Rescan with new scan data
        isRescanResult = getIntent().getBooleanExtra("isRescan", false);

        Log.d("Rescan", "════════════════════════════════");
        Log.d("Rescan", "📊 checkIfRescanResult()");
        Log.d("Rescan", "isRescanResult: " + isRescanResult);
        Log.d("Rescan", "════════════════════════════════");

        if (isRescanResult) {
            String newDisease = getIntent().getStringExtra("rescanDiseaseName");
            String newSeverity = getIntent().getStringExtra("rescanSeverity");
            int newAccuracy = getIntent().getIntExtra("rescanAccuracy", 0);
            String damagePercentage = getIntent().getStringExtra("rescanDamagePercentage");

            Log.d("Rescan", "📊 Rescan data received:");
            Log.d("Rescan", "  New Disease: " + newDisease);
            Log.d("Rescan", "  New Severity: " + newSeverity);
            Log.d("Rescan", "  Original Disease: " + originalDisease);
            Log.d("Rescan", "  Original Severity: " + originalSeverity);

            // ✅ Special handling for Healthy result
            if ("Healthy".equalsIgnoreCase(newDisease)) {
                handleHealthyRescanResult(newDisease, newAccuracy, damagePercentage);
                return; // Don't continue with normal disease comparison
            }

            // ✅ NOTE: Disease validation is now done in Btn_Rescan before navigation
            // If we reach here, the disease should already be validated
            // But add a safety check just in case
            if (originalDisease == null || originalDisease.isEmpty()) {
                Log.e("Rescan", "❌ Original disease is null or empty - cannot process rescan");
                Toast.makeText(this, "Error: Original disease information is missing", Toast.LENGTH_LONG).show();
                // Clear intent to prevent re-processing
                getIntent().putExtra("isRescan", false);
                return;
            }

            // ✅ Safety check: If somehow mismatched data got through, block it
            if (!isSameDisease(originalDisease, newDisease)) {
                Log.w("Rescan", "⚠️ Safety check: Disease mismatch detected in Rescan activity!");
                Log.w("Rescan", "  Original: " + originalDisease);
                Log.w("Rescan", "  New: " + newDisease);

                // Clear any existing rescan data
                clearRescanData();

                // Clear intent extras to prevent re-processing
                getIntent().putExtra("isRescan", false);
                getIntent().removeExtra("rescanDiseaseName");
                getIntent().removeExtra("rescanSeverity");
                getIntent().removeExtra("rescanAccuracy");
                getIntent().removeExtra("rescanDamagePercentage");

                Toast.makeText(this, "Different disease detected. Please scan the same disease (" + originalDisease + ").", Toast.LENGTH_LONG).show();
                return; // Don't save or process the rescan
            }

            Log.d("Rescan", "✅ Disease validation passed - rescan disease matches original");

            // Save rescan data to SharedPreferences
            if (treatmentIndex != -1) {
                // ✅ Get CURRENT state before the rescan (could be from previous rescan)
                String previousDisease = getCurrentDisease();
                String previousSeverity = getCurrentSeverity();

                Log.d("Rescan", "Previous state (before this rescan):");
                Log.d("Rescan", "  previousDisease: " + previousDisease);
                Log.d("Rescan", "  previousSeverity: " + previousSeverity);

                SharedPreferences.Editor editor = prefs.edit();
                editor.putString("rescan_disease_" + treatmentIndex, newDisease);
                editor.putString("rescan_severity_" + treatmentIndex, newSeverity);
                editor.putLong("rescan_timestamp_" + treatmentIndex, System.currentTimeMillis());
                editor.putInt("rescan_accuracy_" + treatmentIndex, newAccuracy);
                editor.putString("rescan_damage_percentage_" + treatmentIndex, damagePercentage);
                editor.putBoolean("has_rescanned_" + treatmentIndex, true);
                editor.apply();

                Log.d("Rescan", "✅ Rescan data saved to SharedPreferences");

                // Update disease name if changed
                if (diseaseTitle != null) {
                    diseaseTitle.setText(newDisease);
                    Log.d("Rescan", "✅ Disease title updated to: " + newDisease);
                }

                // ✅ Handle disease and severity comparison (compare against PREVIOUS state, not original)
                Log.d("Rescan", "🔄 Calling handleDiseaseComparison...");
                Log.d("Rescan", "Comparing: " + previousDisease + " (" + previousSeverity + ") → " + newDisease + " (" + newSeverity + ")");
                handleDiseaseComparison(previousDisease, newDisease, previousSeverity, newSeverity);
            }
        } else {
            // No NEW rescan happening - but check if there's a previous rescan saved
            if (prefs != null && treatmentIndex != -1) {
                boolean hasRescanned = prefs.getBoolean("has_rescanned_" + treatmentIndex, false);

                if (hasRescanned) {
                    // ✅ Load comparison data from RescanRecord database (has the correct previous state)
                    Log.d("Rescan", "📊 Loading existing rescan comparison from database...");
                    loadRescanComparisonFromDatabase();
                    return;
                }
            }

            // No rescan at all - show single severity if available
            Log.d("Rescan", "📊 No rescan found - showing single severity badge");

            // ✅ CRITICAL: Hide comparison labels when there's no rescan
            hideComparisonViews();

            String currentSeverity = getCurrentSeverity();
            if (severityScale != null && currentSeverity != null && !currentSeverity.isEmpty()) {
                severityScale.removeAllViews();

                TextView singleSeverity = new TextView(this);
                singleSeverity.setText(currentSeverity.toLowerCase());
                singleSeverity.setPadding(
                        (int)(getResources().getDisplayMetrics().density * 12),
                        (int)(getResources().getDisplayMetrics().density * 4),
                        (int)(getResources().getDisplayMetrics().density * 12),
                        (int)(getResources().getDisplayMetrics().density * 4)
                );
                singleSeverity.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
                applySeverityStyle(singleSeverity, currentSeverity);

                android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                );
                severityScale.addView(singleSeverity, params);
                severityScale.setGravity(android.view.Gravity.CENTER);

                Log.d("Rescan", "✅ Single severity badge displayed: " + currentSeverity);
            }
        }
    }

    /**
     * Hide comparison views (from/to labels and old/new severity)
     * Used when there's no rescan to show
     */
    private void hideComparisonViews() {
        if (tvFromLabel != null) tvFromLabel.setVisibility(View.GONE);
        if (tvToLabel != null) tvToLabel.setVisibility(View.GONE);
        if (tvOldSeverity != null) tvOldSeverity.setVisibility(View.GONE);
        if (tvNewSeverity != null) tvNewSeverity.setVisibility(View.GONE);

        Log.d("Rescan", "✅ Comparison views hidden (no rescan to compare)");
    }

    /**
     * Show comparison views (from/to labels and old/new severity)
     * Used when displaying rescan comparison
     */
    private void showComparisonViews() {
        if (tvFromLabel != null) tvFromLabel.setVisibility(View.VISIBLE);
        if (tvToLabel != null) tvToLabel.setVisibility(View.VISIBLE);
        if (tvOldSeverity != null) tvOldSeverity.setVisibility(View.VISIBLE);
        if (tvNewSeverity != null) tvNewSeverity.setVisibility(View.VISIBLE);

        Log.d("Rescan", "✅ Comparison views shown (rescan comparison active)");
    }

    /**
     * Load rescan comparison data from RescanRecord database
     * This ensures we're comparing against the correct previous state, not always the original
     */
    private void loadRescanComparisonFromDatabase() {
        com.example.ricecue.database.RescanManager rescanManager =
                com.example.ricecue.database.RescanManager.getInstance(this);

        rescanManager.getLatestRescan(treatmentIndex, new com.example.ricecue.database.RescanManager.RescanSingleCallback() {
            @Override
            public void onRescanLoaded(com.example.ricecue.database.RescanRecord latestRescan) {
                if (latestRescan != null) {
                    Log.d("Rescan", "✅ Latest rescan found: Rescan #" + latestRescan.rescanNumber);
                    Log.d("Rescan", "Comparison data from RescanRecord:");
                    Log.d("Rescan", "  Original (before rescan): " + latestRescan.originalDisease + " (" + latestRescan.originalSeverity + ")");
                    Log.d("Rescan", "  New (after rescan): " + latestRescan.newDisease + " (" + latestRescan.newSeverity + ")");

                    // ✅ Check if rescan result is Healthy (persistent state)
                    if ("Healthy".equalsIgnoreCase(latestRescan.newDisease)) {
                        Log.d("Rescan", "🎉 Restoring HEALTHY rescan state from database");
                        restoreHealthyRescanState();
                        return;
                    }

                    // ✅ CRITICAL: Validate that rescan disease matches original disease
                    if (originalDisease != null && !originalDisease.isEmpty() &&
                            latestRescan.newDisease != null && !latestRescan.newDisease.isEmpty()) {
                        if (!isSameDisease(originalDisease, latestRescan.newDisease)) {
                            Log.w("Rescan", "⚠️ Database rescan data has mismatched disease!");
                            Log.w("Rescan", "  Original: " + originalDisease);
                            Log.w("Rescan", "  Database rescan: " + latestRescan.newDisease);
                            // Clear the mismatched data
                            clearRescanData();
                            // Don't display the comparison - show original data only
                            runOnUiThread(() -> {
                                refreshUIAfterMismatch();
                            });
                            return;
                        }
                    }

                    // ✅ Use the RescanRecord's comparison data (correct for multiple rescans)
                    handleDiseaseComparisonWithoutReset(
                            latestRescan.originalDisease,
                            latestRescan.newDisease,
                            latestRescan.originalSeverity,
                            latestRescan.newSeverity
                    );
                } else {
                    Log.e("Rescan", "❌ No rescan found in database, falling back to SharedPreferences");
                    // Fallback to old method - but validate the data
                    String rescannedDisease = prefs.getString("rescan_disease_" + treatmentIndex, null);

                    // ✅ CRITICAL: Validate SharedPreferences rescan data
                    if (rescannedDisease != null && !rescannedDisease.isEmpty() &&
                            originalDisease != null && !originalDisease.isEmpty()) {
                        if (!isSameDisease(originalDisease, rescannedDisease)) {
                            Log.w("Rescan", "⚠️ SharedPreferences rescan data has mismatched disease!");
                            Log.w("Rescan", "  Original: " + originalDisease);
                            Log.w("Rescan", "  SharedPrefs rescan: " + rescannedDisease);
                            // Clear the mismatched data
                            clearRescanData();
                            // Don't display the comparison - show original data only
                            runOnUiThread(() -> {
                                refreshUIAfterMismatch();
                            });
                            return;
                        }
                    }
                    String rescannedSeverity = prefs.getString("rescan_severity_" + treatmentIndex, null);

                    if (rescannedDisease != null) {
                        // ✅ Check if rescan result is Healthy (fallback from SharedPreferences)
                        if ("Healthy".equalsIgnoreCase(rescannedDisease)) {
                            Log.d("Rescan", "🎉 Restoring HEALTHY rescan state from SharedPreferences");
                            restoreHealthyRescanState();
                            return;
                        }

                        // ✅ CRITICAL: Validate that rescan disease matches original disease
                        if (originalDisease != null && !originalDisease.isEmpty()) {
                            if (!isSameDisease(originalDisease, rescannedDisease)) {
                                Log.w("Rescan", "⚠️ SharedPreferences fallback rescan data has mismatched disease!");
                                Log.w("Rescan", "  Original: " + originalDisease);
                                Log.w("Rescan", "  SharedPrefs rescan: " + rescannedDisease);
                                // Clear the mismatched data
                                clearRescanData();
                                // Don't display the comparison - show original data only
                                runOnUiThread(() -> {
                                    refreshUIAfterMismatch();
                                });
                                return;
                            }
                        }

                        if (rescannedSeverity != null) {
                            handleDiseaseComparisonWithoutReset(originalDisease, rescannedDisease, originalSeverity, rescannedSeverity);
                        }
                    }
                }
            }
        });
    }

    private void handleDiseaseComparisonWithoutReset(String oldDisease, String newDisease, String oldSeverity, String newSeverity) {
        // Same as handleDiseaseComparison but WITHOUT resetting progress (for reopening existing rescans)
        Log.d("Rescan", "════════════════════════════════");
        Log.d("Rescan", "🔄 handleDiseaseComparisonWithoutReset() CALLED");
        Log.d("Rescan", "Raw values:");
        Log.d("Rescan", "  oldDisease: " + oldDisease);
        Log.d("Rescan", "  newDisease: " + newDisease);
        Log.d("Rescan", "  oldSeverity: " + oldSeverity);
        Log.d("Rescan", "  newSeverity: " + newSeverity);

        if (severityScale == null) {
            Log.e("Rescan", "❌ severityScale is NULL!");
            Log.d("Rescan", "════════════════════════════════");
            return;
        }

        String oldDis = oldDisease != null ? oldDisease.toLowerCase().trim() : "";
        String newDis = newDisease != null ? newDisease.toLowerCase().trim() : "";
        String oldSev = oldSeverity != null ? oldSeverity.toLowerCase().trim() : "";
        String newSev = newSeverity != null ? newSeverity.toLowerCase().trim() : "";

        Log.d("Rescan", "Normalized values:");
        Log.d("Rescan", "  Old: " + oldDis + " (" + oldSev + ")");
        Log.d("Rescan", "  New: " + newDis + " (" + newSev + ")");
        Log.d("Rescan", "  Severity match: " + oldSev.equals(newSev));
        Log.d("Rescan", "════════════════════════════════");

        // ✅ CRITICAL: Wrap all UI updates in runOnUiThread
        runOnUiThread(() -> {
            // Check if severity is the same
            if (oldSev.equals(newSev)) {
                // Same severity - show single badge
                Log.d("Rescan", "✅ SAME SEVERITY - showing single badge: " + newSev);

                // ✅ Hide comparison views for same severity
                hideComparisonViews();

                // ✅ Remove all views and add single badge
                severityScale.removeAllViews();
                Log.d("Rescan", "✅ severityScale cleared for single badge");

                TextView singleSeverity = new TextView(Rescan.this);
                singleSeverity.setText(newSev);
                singleSeverity.setPadding(
                        (int)(getResources().getDisplayMetrics().density * 12),
                        (int)(getResources().getDisplayMetrics().density * 4),
                        (int)(getResources().getDisplayMetrics().density * 12),
                        (int)(getResources().getDisplayMetrics().density * 4)
                );
                singleSeverity.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
                applySeverityStyle(singleSeverity, newSev);

                android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                );
                severityScale.addView(singleSeverity, params);
                severityScale.setGravity(android.view.Gravity.CENTER);

                Log.d("Rescan", "✅ Single severity badge added and displayed");
            } else {
                // Different severity - show comparison (DON'T removeAllViews!)
                Log.d("Rescan", "🔄 DIFFERENT SEVERITY - showing comparison: " + oldSev + " → " + newSev);

                // ✅ Show comparison views (they're hardcoded in layout)
                showComparisonViews();

                // Debug: Check if comparison views exist
                Log.d("Rescan", "Comparison views status:");
                Log.d("Rescan", "  tvFromLabel: " + (tvFromLabel != null ? "EXISTS" : "NULL"));
                Log.d("Rescan", "  tvToLabel: " + (tvToLabel != null ? "EXISTS" : "NULL"));
                Log.d("Rescan", "  tvOldSeverity: " + (tvOldSeverity != null ? "EXISTS" : "NULL"));
                Log.d("Rescan", "  tvNewSeverity: " + (tvNewSeverity != null ? "EXISTS" : "NULL"));

                // Update severity comparison views (they're already in layout, just update text)
                if (tvOldSeverity != null) {
                    tvOldSeverity.setText(oldSev);
                    applySeverityStyle(tvOldSeverity, oldSev);
                    tvOldSeverity.setVisibility(View.VISIBLE);
                    Log.d("Rescan", "✅ tvOldSeverity updated and visible: " + oldSev);
                } else {
                    Log.e("Rescan", "❌ tvOldSeverity is NULL!");
                }

                if (tvNewSeverity != null) {
                    tvNewSeverity.setText(newSev);
                    applySeverityStyle(tvNewSeverity, newSev);
                    tvNewSeverity.setVisibility(View.VISIBLE);
                    Log.d("Rescan", "✅ tvNewSeverity updated and visible: " + newSev);
                } else {
                    Log.e("Rescan", "❌ tvNewSeverity is NULL!");
                }

                // Show labels
                if (tvFromLabel != null) {
                    tvFromLabel.setVisibility(View.VISIBLE);
                    Log.d("Rescan", "✅ tvFromLabel made VISIBLE");
                }
                if (tvToLabel != null) {
                    tvToLabel.setVisibility(View.VISIBLE);
                    Log.d("Rescan", "✅ tvToLabel made VISIBLE");
                }
            }

            // Load treatments for the NEW disease (but keep checkbox states)
            loadDiseaseSpecificTreatments();
        });
    }

    /**
     * Normalize disease name for comparison (handles variations in formatting)
     */
    private String normalizeDiseaseNameForComparison(String diseaseName) {
        if (diseaseName == null || diseaseName.isEmpty()) {
            return "";
        }

        String normalized = diseaseName.toLowerCase().trim().replaceAll("\\s+", " ");

        // Map common variations to standard names
        if (normalized.contains("bacterial") && normalized.contains("blight")) {
            return "bacterial leaf blight";
        } else if (normalized.contains("brown") && normalized.contains("spot")) {
            return "brown spot";
        } else if ((normalized.contains("rice") || normalized.contains("leaf")) && normalized.contains("blast")) {
            return "rice blast";
        } else if (normalized.contains("sheath") && normalized.contains("blight")) {
            return "sheath blight";
        } else if (normalized.contains("tungro")) {
            return "tungro";
        } else if (normalized.contains("healthy")) {
            return "healthy";
        }

        return normalized;
    }

    /**
     * Check if two disease names refer to the same disease
     */
    private boolean isSameDisease(String disease1, String disease2) {
        if (disease1 == null || disease2 == null) {
            return false;
        }

        // Always allow Healthy
        if ("Healthy".equalsIgnoreCase(disease1) || "Healthy".equalsIgnoreCase(disease2)) {
            return "Healthy".equalsIgnoreCase(disease1) && "Healthy".equalsIgnoreCase(disease2);
        }

        String normalized1 = normalizeDiseaseNameForComparison(disease1);
        String normalized2 = normalizeDiseaseNameForComparison(disease2);

        boolean isSame = normalized1.equals(normalized2);
        Log.d("Rescan", "Disease comparison: '" + disease1 + "' vs '" + disease2 + "' → " +
                "normalized: '" + normalized1 + "' vs '" + normalized2 + "' → " + isSame);

        return isSame;
    }

    /**
     * Clear all rescan data from SharedPreferences
     */
    private void clearRescanData() {
        if (treatmentIndex != -1 && prefs != null) {
            SharedPreferences.Editor editor = prefs.edit();
            editor.remove("rescan_disease_" + treatmentIndex);
            editor.remove("rescan_severity_" + treatmentIndex);
            editor.remove("rescan_timestamp_" + treatmentIndex);
            editor.remove("rescan_accuracy_" + treatmentIndex);
            editor.remove("rescan_damage_percentage_" + treatmentIndex);
            editor.putBoolean("has_rescanned_" + treatmentIndex, false);
            editor.apply();
            Log.d("Rescan", "✅ Cleared all rescan data");
        }
    }

    /**
     * Show alert when rescan disease doesn't match original disease
     */
    private void showDiseaseMismatchAlert(String originalDisease, String newDisease) {
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
        builder.setTitle("Disease Mismatch")
                .setMessage("You scanned \"" + newDisease + "\" but the original disease was \"" + originalDisease + "\".\n\n" +
                        "To successfully monitor your treatment progress, please scan the same disease (" + originalDisease + ") that you originally scanned.\n\n" +
                        "Scanning a different disease will not accurately track the effectiveness of your treatment.")
                .setPositiveButton("OK", (dialog, which) -> {
                    dialog.dismiss();
                    // Refresh the UI to show original data (not the mismatched rescan)
                    refreshUIAfterMismatch();
                })
                .setCancelable(false)
                .show();

        Log.w("Rescan", "⚠️ Disease mismatch alert shown - rescan data NOT saved");
    }

    /**
     * Refresh UI after disease mismatch - show original data, not rescan data
     */
    private void refreshUIAfterMismatch() {
        Log.d("Rescan", "🔄 Refreshing UI after disease mismatch");

        // Clear rescan flag in intent to prevent re-processing
        getIntent().putExtra("isRescan", false);

        // Reload original data display
        if (diseaseTitle != null && originalDisease != null) {
            diseaseTitle.setText(originalDisease);
        }

        // Hide comparison views and show single severity
        hideComparisonViews();

        String currentSeverity = originalSeverity;
        if (severityScale != null && currentSeverity != null && !currentSeverity.isEmpty()) {
            severityScale.removeAllViews();

            TextView singleSeverity = new TextView(this);
            singleSeverity.setText(currentSeverity.toLowerCase());
            singleSeverity.setPadding(
                    (int)(getResources().getDisplayMetrics().density * 12),
                    (int)(getResources().getDisplayMetrics().density * 4),
                    (int)(getResources().getDisplayMetrics().density * 12),
                    (int)(getResources().getDisplayMetrics().density * 4)
            );
            singleSeverity.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
            singleSeverity.setTypeface(getResources().getFont(R.font.poppins));
            singleSeverity.setTypeface(singleSeverity.getTypeface(), android.graphics.Typeface.BOLD);

            // Use applySeverityStyle for consistent styling
            applySeverityStyle(singleSeverity, currentSeverity);

            android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            );
            severityScale.addView(singleSeverity, params);
            severityScale.setGravity(android.view.Gravity.CENTER);
        }

        // Reload treatments for original disease
        loadDiseaseSpecificTreatments();

        Log.d("Rescan", "✅ UI refreshed - showing original data only");
    }

    private void handleDiseaseComparison(String oldDisease, String newDisease, String oldSeverity, String newSeverity) {
        Log.d("Rescan", "════════════════════════════════");
        Log.d("Rescan", "🔄 handleDiseaseComparison() CALLED");
        Log.d("Rescan", "Raw values received:");
        Log.d("Rescan", "  oldDisease: " + oldDisease);
        Log.d("Rescan", "  newDisease: " + newDisease);
        Log.d("Rescan", "  oldSeverity: " + oldSeverity);
        Log.d("Rescan", "  newSeverity: " + newSeverity);

        if (severityScale == null) {
            Log.e("Rescan", "❌ severityScale is NULL! Cannot display severity badges!");
            Log.d("Rescan", "════════════════════════════════");
            return;
        }

        // Normalize disease names for comparison
        String oldDis = oldDisease != null ? oldDisease.toLowerCase().trim() : "";
        String newDis = newDisease != null ? newDisease.toLowerCase().trim() : "";

        // Normalize severities
        String oldSev = oldSeverity != null ? oldSeverity.toLowerCase().trim() : "";
        String newSev = newSeverity != null ? newSeverity.toLowerCase().trim() : "";

        Log.d("Rescan", "Normalized values:");
        Log.d("Rescan", "  Old: " + oldDis + " (" + oldSev + ")");
        Log.d("Rescan", "  New: " + newDis + " (" + newSev + ")");
        Log.d("Rescan", "  Severity match: " + oldSev.equals(newSev));
        Log.d("Rescan", "════════════════════════════════");

        // ✅ Ensure UI updates happen on UI thread
        runOnUiThread(() -> {
            performSeverityComparison(oldSev, newSev, oldDis, newDis);
        });
    }

    /**
     * Perform the actual severity comparison and display
     */
    private void performSeverityComparison(String oldSev, String newSev, String oldDis, String newDis) {
        // ✅ PRIMARY CHECK: Compare severity first
        if (oldSev.equals(newSev)) {
            // ✅ SAME SEVERITY - Show single severity badge (no comparison needed)
            Log.d("Rescan", "✅ SAME SEVERITY: '" + oldSev + "' == '" + newSev + "'");

            // ✅ Hide comparison views for same severity
            hideComparisonViews();

            // ✅ Remove all views and add single badge
            severityScale.removeAllViews();
            Log.d("Rescan", "✅ severityScale cleared for single badge");

            Log.d("Rescan", "Creating single severity badge...");
            Log.d("Rescan", "severityScale exists: " + (severityScale != null));

            if (severityScale != null) {
                TextView singleSeverity = new TextView(Rescan.this);
                singleSeverity.setText(newSev);
                singleSeverity.setPadding(
                        (int)(getResources().getDisplayMetrics().density * 12),
                        (int)(getResources().getDisplayMetrics().density * 4),
                        (int)(getResources().getDisplayMetrics().density * 12),
                        (int)(getResources().getDisplayMetrics().density * 4)
                );
                singleSeverity.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
                applySeverityStyle(singleSeverity, newSev);

                android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                );
                severityScale.addView(singleSeverity, params);
                severityScale.setGravity(android.view.Gravity.CENTER);

                Log.d("Rescan", "✅ Single severity badge added to layout");
            }

            // Now check if disease changed
            if (oldDis.equals(newDis)) {
                // Same disease + same severity
                Toast.makeText(Rescan.this, "Same disease and severity. Continue your treatment.", Toast.LENGTH_LONG).show();
                Log.d("Rescan", "✅ Same disease + same severity - preserving treatment progress");
            } else {
                // Different disease but same severity - reset progress but don't update treatments
                resetTreatmentProgress();
                loadDiseaseSpecificTreatments();
                Toast.makeText(Rescan.this, "Different disease detected: " + newDis + " (same severity). Treatment plan has been reset.", Toast.LENGTH_LONG).show();
                Log.d("Rescan", "🔄 Different disease but same severity - treatment progress RESET");
            }

        } else {
            // ❌ DIFFERENT SEVERITY - Show comparison (DON'T remove views!)
            Log.d("Rescan", "🔄 SEVERITY CHANGED: " + oldSev + " → " + newSev);

            // ✅ Show comparison views (they're already in the layout)
            showComparisonViews();

            // Debug: Check if comparison views exist
            Log.d("Rescan", "Comparison views status:");
            Log.d("Rescan", "  tvFromLabel: " + (tvFromLabel != null ? "EXISTS" : "NULL"));
            Log.d("Rescan", "  tvToLabel: " + (tvToLabel != null ? "EXISTS" : "NULL"));
            Log.d("Rescan", "  tvOldSeverity: " + (tvOldSeverity != null ? "EXISTS" : "NULL"));
            Log.d("Rescan", "  tvNewSeverity: " + (tvNewSeverity != null ? "EXISTS" : "NULL"));

            // Update severity comparison views (don't create new ones)
            if (tvOldSeverity != null) {
                tvOldSeverity.setText(oldSev);
                applySeverityStyle(tvOldSeverity, oldSev);
                tvOldSeverity.setVisibility(View.VISIBLE);
                Log.d("Rescan", "✅ tvOldSeverity updated and visible: " + oldSev);
            } else {
                Log.e("Rescan", "❌ tvOldSeverity is NULL!");
            }

            if (tvNewSeverity != null) {
                tvNewSeverity.setText(newSev);
                applySeverityStyle(tvNewSeverity, newSev);
                tvNewSeverity.setVisibility(View.VISIBLE);
                Log.d("Rescan", "✅ tvNewSeverity updated and visible: " + newSev);
            } else {
                Log.e("Rescan", "❌ tvNewSeverity is NULL!");
            }

            // Show labels
            if (tvFromLabel != null) {
                tvFromLabel.setVisibility(View.VISIBLE);
                Log.d("Rescan", "✅ tvFromLabel made VISIBLE");
            }
            if (tvToLabel != null) {
                tvToLabel.setVisibility(View.VISIBLE);
                Log.d("Rescan", "✅ tvToLabel made VISIBLE");
            }

            // Check if disease also changed
            if (oldDis.equals(newDis)) {
                // ✅ UPDATED: Same disease but different severity - RESET progress and load new treatments
                resetTreatmentProgress();
                loadDiseaseSpecificTreatments();
                Toast.makeText(Rescan.this, "Severity changed from " + oldSev + " to " + newSev + ". Treatment plan updated for new severity.", Toast.LENGTH_LONG).show();
                Log.d("Rescan", "🔄 Same disease but severity changed - treatment progress RESET for new severity");
            } else {
                // Different disease AND different severity - reset progress
                resetTreatmentProgress();
                loadDiseaseSpecificTreatments();
                Toast.makeText(Rescan.this, "Disease changed to " + newDis + " with " + newSev + " severity. Treatment plan has been reset.", Toast.LENGTH_LONG).show();
                Log.d("Rescan", "🔄 Different disease + different severity - treatment progress RESET");
            }
        }
    }

    private void resetTreatmentProgress() {
        Log.e("Rescan", "🔄 RESETTING TREATMENT PROGRESS (New disease detected)");

        // Clear all checkboxes
        if (prefs != null && treatmentIndex != -1) {
            SharedPreferences.Editor editor = prefs.edit();
            editor.putBoolean(getCheckboxKey(1), false);
            editor.putBoolean(getCheckboxKey(2), false);
            editor.putBoolean(getCheckboxKey(3), false);
            editor.putBoolean(getCheckboxKey(4), false);
            editor.commit();  // Use commit for immediate write
            Log.e("Rescan", "✅ All checkboxes cleared in SharedPreferences");
        }

        // Update UI
        if (cb1 != null) cb1.setChecked(false);
        if (cb2 != null) cb2.setChecked(false);
        if (cb3 != null) cb3.setChecked(false);
        if (cb4 != null) cb4.setChecked(false);

        // Reset progress bar
        if (progressBar != null) progressBar.setProgress(0);
        if (progressPercent != null) progressPercent.setText("0% to treatment");

        Log.e("Rescan", "🔄 Reset complete");
    }

    /**
     * Restore healthy rescan state when navigating back
     * Same UI changes as handleHealthyRescanResult but without saving (already saved)
     */
    private void restoreHealthyRescanState() {
        runOnUiThread(() -> {
            Log.d("Rescan", "🔄 Restoring healthy rescan UI state...");

            // Hide treatment checkboxes
            if (cb1 != null) cb1.setVisibility(View.GONE);
            if (cb2 != null) cb2.setVisibility(View.GONE);
            if (cb3 != null) cb3.setVisibility(View.GONE);
            if (cb4 != null) cb4.setVisibility(View.GONE);

            // Hide prevention title and treatment texts
            TextView preventionTitle = findViewById(R.id.preventionTitle);
            if (preventionTitle != null) preventionTitle.setVisibility(View.GONE);

            if (tvPrev1 != null) tvPrev1.setVisibility(View.GONE);
            if (tvPrev2 != null) tvPrev2.setVisibility(View.GONE);
            if (tvPrev3 != null) tvPrev3.setVisibility(View.GONE);
            if (tvPrev4 != null) tvPrev4.setVisibility(View.GONE);

            // Hide severity badges and show "Healthy" badge
            hideComparisonViews();

            if (severityScale != null) {
                severityScale.removeAllViews();
                severityScale.setVisibility(View.VISIBLE);

                TextView healthyBadge = new TextView(Rescan.this);
                healthyBadge.setText("healthy");
                healthyBadge.setPadding(
                        (int)(getResources().getDisplayMetrics().density * 12),
                        (int)(getResources().getDisplayMetrics().density * 4),
                        (int)(getResources().getDisplayMetrics().density * 12),
                        (int)(getResources().getDisplayMetrics().density * 4)
                );
                healthyBadge.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
                healthyBadge.setTextColor(android.graphics.Color.parseColor("#136232"));
                healthyBadge.setBackgroundResource(R.drawable.bg_mild);

                android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                );
                severityScale.addView(healthyBadge, params);
                severityScale.setGravity(android.view.Gravity.CENTER);
            }

            // Update disease title
            if (diseaseTitle != null) {
                diseaseTitle.setText("Healthy");
            }

            Log.d("Rescan", "✅ Healthy rescan UI state restored");
        });
    }

    /**
     * Handle when rescan result is Healthy
     * - Change status to "healthy"
     * - Hide checkboxes
     * - Hide prevention text
     * - Show healthy badge instead of severity
     */
    private void handleHealthyRescanResult(String newDisease, int newAccuracy, String damagePercentage) {
        Log.d("Rescan", "════════════════════════════════");
        Log.d("Rescan", "🎉 HEALTHY RESCAN RESULT!");
        Log.d("Rescan", "════════════════════════════════");

        // 1. Save rescan data but keep status as "pending" (will be "treated" when user marks it)
        if (prefs != null && treatmentIndex != -1) {
            SharedPreferences.Editor editor = prefs.edit();
            // DON'T change status - keep it as "pending" so user can mark as treated later
            editor.putString("rescan_disease_" + treatmentIndex, newDisease);
            editor.putLong("rescan_timestamp_" + treatmentIndex, System.currentTimeMillis());
            editor.putInt("rescan_accuracy_" + treatmentIndex, newAccuracy);
            editor.putString("rescan_damage_percentage_" + treatmentIndex, damagePercentage);
            editor.putBoolean("has_rescanned_" + treatmentIndex, true);
            editor.apply();

            Log.d("Rescan", "✅ Rescan data saved (status remains 'pending')");
        }

        runOnUiThread(() -> {
            // 2. Hide treatment checkboxes
            if (cb1 != null) cb1.setVisibility(View.GONE);
            if (cb2 != null) cb2.setVisibility(View.GONE);
            if (cb3 != null) cb3.setVisibility(View.GONE);
            if (cb4 != null) cb4.setVisibility(View.GONE);
            Log.d("Rescan", "✅ Checkboxes hidden");

            // 3. Hide prevention title and treatment texts
            TextView preventionTitle = findViewById(R.id.preventionTitle);
            if (preventionTitle != null) preventionTitle.setVisibility(View.GONE);

            if (tvPrev1 != null) tvPrev1.setVisibility(View.GONE);
            if (tvPrev2 != null) tvPrev2.setVisibility(View.GONE);
            if (tvPrev3 != null) tvPrev3.setVisibility(View.GONE);
            if (tvPrev4 != null) tvPrev4.setVisibility(View.GONE);
            Log.d("Rescan", "✅ Prevention title and treatment texts hidden");

            // 4. Hide severity badges and show "Healthy" badge
            hideComparisonViews(); // Hide comparison labels

            if (severityScale != null) {
                severityScale.removeAllViews();
                severityScale.setVisibility(View.VISIBLE);

                // Create healthy badge
                TextView healthyBadge = new TextView(Rescan.this);
                healthyBadge.setText("healthy");
                healthyBadge.setPadding(
                        (int)(getResources().getDisplayMetrics().density * 12),
                        (int)(getResources().getDisplayMetrics().density * 4),
                        (int)(getResources().getDisplayMetrics().density * 12),
                        (int)(getResources().getDisplayMetrics().density * 4)
                );
                healthyBadge.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
                healthyBadge.setTextColor(android.graphics.Color.parseColor("#136232"));
                healthyBadge.setBackgroundResource(R.drawable.bg_mild); // Green background

                android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                );
                severityScale.addView(healthyBadge, params);
                severityScale.setGravity(android.view.Gravity.CENTER);

                Log.d("Rescan", "✅ Healthy badge displayed");
            }

            // Update disease title
            if (diseaseTitle != null) {
                diseaseTitle.setText("Healthy");
                Log.d("Rescan", "✅ Disease title updated to 'Healthy'");
            }

            // Show success message
            Toast.makeText(this, "🎉 Great news! Your plant is now healthy!", Toast.LENGTH_LONG).show();

            Log.d("Rescan", "════════════════════════════════");
            Log.d("Rescan", "✅ Healthy rescan handling complete");
            Log.d("Rescan", "════════════════════════════════");
        });
    }

    private void applySeverityStyle(TextView severityText, String severity) {
        String severityLower = severity.toLowerCase().trim();
        int backgroundDrawable;
        int textColor;

        switch (severityLower) {
            case "healthy":
                backgroundDrawable = R.drawable.bg_healthy;
                textColor = Color.parseColor("#5DC486");
                break;
            case "mild":
                backgroundDrawable = R.drawable.bg_mild;
                textColor = Color.parseColor("#136232");
                break;
            case "moderate":
                backgroundDrawable = R.drawable.bg_moderate;
                textColor = Color.parseColor("#FF9800");
                break;
            case "severe":
                backgroundDrawable = R.drawable.bg_severe;
                textColor = Color.parseColor("#B00020");
                break;
            default:
                backgroundDrawable = R.drawable.bg_mild;
                textColor = Color.parseColor("#136232");
                break;
        }

        severityText.setBackgroundResource(backgroundDrawable);
        severityText.setTextColor(textColor);
    }

    /**
     * LOAD SCANNED IMAGE - Smart Image Loading Logic
     *
     * PRIORITY ORDER:
     * 1. NEW rescan from temp file (just came from Btn_Rescan) → Show RESCAN image
     * 2. Existing rescan in database → Show RESCAN image (persistent)
     * 3. No rescan found → Show ORIGINAL image
     *
     * NOTE: Nav_History and Dashb_Treatment ALWAYS show ORIGINAL image.
     * Only Rescan activity shows the rescanned image if available.
     */
    private void loadScannedImage() {
        if (scannedImage == null || treatmentIndex == -1) {
            Log.e("Rescan", "❌ Cannot load image - scannedImage is null or treatmentIndex invalid");
            return;
        }

        Log.d("Rescan", "════════════════════════════════");
        Log.d("Rescan", "🖼️ LOAD SCANNED IMAGE");
        Log.d("Rescan", "isRescanResult: " + isRescanResult);
        Log.d("Rescan", "treatmentIndex: " + treatmentIndex);
        Log.d("Rescan", "════════════════════════════════");

        // ✅ PRIORITY 1: Check for NEW rescan image from temp file (just came from Btn_Rescan)
        String tempImagePath = getIntent().getStringExtra("tempImagePath");
        Log.d("Rescan", "Temp image path from intent: " + tempImagePath);

        if (tempImagePath != null && !tempImagePath.isEmpty() && isRescanResult) {
            Log.d("Rescan", "📸 Loading NEW rescan image from temp file...");

            // Load NEW rescanned image from temp file
            Bitmap rescanBitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromPath(tempImagePath);

            if (rescanBitmap != null) {
                scannedImage.setImageBitmap(rescanBitmap);
                Log.d("Rescan", "✅ NEW rescan image loaded and displayed");

                // Save the rescanned image separately (NOT replacing original!)
                saveRescanImage(rescanBitmap);

                // Clean up temp file after saving
                File tempFile = new File(tempImagePath);
                if (tempFile.exists()) {
                    tempFile.delete();
                    Log.d("Rescan", "✅ Temp rescan file deleted");
                }
                return;
            } else {
                Log.e("Rescan", "❌ Failed to load bitmap from temp file: " + tempImagePath);
            }
        }

        // ✅ PRIORITY 2: Check if there's a rescan in the database
        // If rescan exists, show rescan image; if not, show original
        Log.d("Rescan", "📂 Checking database for existing rescans...");
        checkAndLoadRescanImage();
    }

    /**
     * Check RescanRecord database and load rescan image if exists
     * Otherwise load original image from ImageMetadata
     */
    private void checkAndLoadRescanImage() {
        Log.d("Rescan", "📂 Checking for rescans in database for historyIndex: " + treatmentIndex);

        com.example.ricecue.database.RescanManager rescanManager =
                com.example.ricecue.database.RescanManager.getInstance(this);

        rescanManager.getLatestRescan(treatmentIndex, new com.example.ricecue.database.RescanManager.RescanSingleCallback() {
            @Override
            public void onRescanLoaded(com.example.ricecue.database.RescanRecord latestRescan) {
                if (latestRescan != null) {
                    // ✅ RESCAN EXISTS - Show rescan image
                    Log.d("Rescan", "✅ RESCAN FOUND - Rescan #" + latestRescan.rescanNumber);
                    Log.d("Rescan", "  Disease: " + latestRescan.newDisease + " (" + latestRescan.newSeverity + ")");
                    Log.d("Rescan", "  Firebase URL: " + (latestRescan.firebaseImageUrl != null ? "Available" : "NULL"));
                    Log.d("Rescan", "  Local path: " + latestRescan.localImagePath);
                    loadRescanImageFromRecord(latestRescan);
                } else {
                    // ❌ NO RESCAN - Show original image
                    Log.d("Rescan", "❌ NO RESCAN FOUND - Loading ORIGINAL image");
                    loadOriginalImage();
                }
            }
        });
    }

    /**
     * Load rescan image from RescanRecord
     * Tries local path first (faster), then Firebase URL
     */
    private void loadRescanImageFromRecord(com.example.ricecue.database.RescanRecord rescan) {
        Log.d("Rescan", "📸 Loading RESCAN image from record:");
        Log.d("Rescan", "  Local path: " + rescan.localImagePath);
        Log.d("Rescan", "  Firebase URL: " + (rescan.firebaseImageUrl != null ? "Available" : "NULL"));

        // Try local path first (faster and more reliable)
        if (rescan.localImagePath != null && !rescan.localImagePath.isEmpty()) {
            File localFile = new File(rescan.localImagePath);
            if (localFile.exists()) {
                Log.d("Rescan", "📂 Local rescan file exists, loading...");
                loadRescanFromLocalPath(rescan.localImagePath);
                return;
            } else {
                Log.w("Rescan", "⚠️ Local rescan file doesn't exist: " + rescan.localImagePath);
            }
        }

        // Fallback to Firebase URL if local file not available
        if (rescan.firebaseImageUrl != null && !rescan.firebaseImageUrl.isEmpty()) {
            Log.d("Rescan", "☁️ Loading rescan from Firebase URL...");
            runOnUiThread(() -> {
                try {
                    com.bumptech.glide.Glide.with(Rescan.this)
                            .load(rescan.firebaseImageUrl)
                            .placeholder(R.drawable.placeholder_square)
                            .error(R.drawable.placeholder_square)
                            .centerCrop()
                            .into(scannedImage);
                    Log.d("Rescan", "✅ RESCAN image loaded from Firebase URL");
                } catch (Exception e) {
                    Log.e("Rescan", "❌ Error loading rescan with Glide", e);
                    // Last resort - fallback to original
                    loadOriginalImage();
                }
            });
        } else {
            Log.w("Rescan", "⚠️ Rescan has no image URL or path, falling back to original");
            loadOriginalImage();
        }
    }

    /**
     * Load rescan image from local file path
     */
    private void loadRescanFromLocalPath(String localPath) {
        Log.d("Rescan", "📂 Attempting to load from local path: " + localPath);

        Bitmap bitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromPath(localPath);

        if (bitmap != null) {
            runOnUiThread(() -> {
                scannedImage.setImageBitmap(bitmap);
                Log.d("Rescan", "✅ RESCAN image loaded from local path");
            });
        } else {
            Log.e("Rescan", "❌ Failed to load bitmap from local path");
            Log.d("Rescan", "🔄 Falling back to original image...");
            loadOriginalImage();
        }
    }

    /**
     * Load original image from ImageMetadata
     * Used when there's no rescan, or as fallback
     */
    private void loadOriginalImage() {
        Log.d("Rescan", "🖼️ Loading ORIGINAL image");
        Log.d("Rescan", "treatmentIndex: " + treatmentIndex);

        // ✅ OPTIMIZED: Check local files FIRST for fastest preview
        File imagesDir = new File(getFilesDir(), "rice_scans");
        if (imagesDir.exists()) {
            File[] imageFiles = imagesDir.listFiles((dir, name) ->
                    name.startsWith("scan_" + treatmentIndex + "_") && name.endsWith(".jpg")
            );
            if (imageFiles != null && imageFiles.length > 0 && imageFiles[0].exists()) {
                Log.d("Rescan", "✅ Found local image file - loading directly");
                Bitmap bitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromPath(imageFiles[0].getAbsolutePath());
                if (bitmap != null) {
                    runOnUiThread(() -> {
                        scannedImage.setImageBitmap(bitmap);
                        Log.d("Rescan", "✅ ORIGINAL image loaded from local file");
                    });
                    return;
                }
            }
        }

        // ✅ Check local thumbnail
        File thumbnailsDir = new File(getFilesDir(), "thumbnails");
        if (thumbnailsDir.exists()) {
            File thumbFile = new File(thumbnailsDir, "thumb_" + treatmentIndex + ".jpg");
            if (thumbFile.exists()) {
                Log.d("Rescan", "✅ Found local thumbnail - loading");
                Bitmap bitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromPath(thumbFile.getAbsolutePath());
                if (bitmap != null) {
                    runOnUiThread(() -> {
                        scannedImage.setImageBitmap(bitmap);
                        Log.d("Rescan", "✅ ORIGINAL image loaded from thumbnail");
                    });
                    return;
                }
            }
        }

        // Try to load from SharedPreferences (fallback)
        String userId = getCurrentUserId();
        SharedPreferences historyPrefs = getSharedPreferences("history_" + userId, MODE_PRIVATE);
        SharedPreferences treatmentPrefs = getSharedPreferences("treatment_history_" + userId, MODE_PRIVATE);

        String localPath = historyPrefs.getString("local_image_path_" + treatmentIndex, null);
        if (localPath == null || localPath.isEmpty()) {
            localPath = treatmentPrefs.getString("local_image_path_" + treatmentIndex, null);
        }

        // ✅ Check local path from SharedPreferences FIRST (faster than Firebase)
        if (localPath != null && !localPath.isEmpty()) {
            Log.d("Rescan", "📂 Loading from local path (SharedPreferences)");
            Bitmap bitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromPath(localPath);
            if (bitmap != null) {
                runOnUiThread(() -> {
                    scannedImage.setImageBitmap(bitmap);
                    Log.d("Rescan", "✅ ORIGINAL image loaded from local path");
                });
                return;
            }
        }

        String firebaseUrl = historyPrefs.getString("firebase_image_url_" + treatmentIndex, null);
        if (firebaseUrl == null || firebaseUrl.isEmpty()) {
            firebaseUrl = treatmentPrefs.getString("firebase_image_url_" + treatmentIndex, null);
        }

        Log.d("Rescan", "SharedPreferences check:");
        Log.d("Rescan", "  Firebase URL: " + (firebaseUrl != null ? "Found" : "NULL"));
        Log.d("Rescan", "  Local path: " + (localPath != null ? "Found" : "NULL"));

        // If we found Firebase URL in SharedPreferences, use it directly
        if (firebaseUrl != null && !firebaseUrl.isEmpty()) {
            Log.d("Rescan", "☁️ Loading from Firebase URL (SharedPreferences)");
            final String finalUrl = firebaseUrl;
            runOnUiThread(() -> {
                try {
                    com.bumptech.glide.Glide.with(Rescan.this)
                            .load(finalUrl)
                            .placeholder(R.drawable.placeholder_square)
                            .error(R.drawable.placeholder_square)
                            .centerCrop()
                            .into(scannedImage);
                    Log.d("Rescan", "✅ ORIGINAL image loaded from Firebase URL");
                } catch (Exception e) {
                    Log.e("Rescan", "❌ Error loading with Glide", e);
                    scannedImage.setImageResource(R.drawable.placeholder_square);
                }
            });
            return;
        }

        // If we found local path in SharedPreferences, use it
        if (localPath != null && !localPath.isEmpty()) {
            Log.d("Rescan", "📂 Loading from local path (SharedPreferences)");
            Bitmap bitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromPath(localPath);
            if (bitmap != null) {
                runOnUiThread(() -> {
                    scannedImage.setImageBitmap(bitmap);
                    Log.d("Rescan", "✅ ORIGINAL image loaded from local path");
                });
                return;
            }
        }

        // Fallback to ImageSyncManager
        Log.d("Rescan", "🔄 Falling back to ImageSyncManager...");
        com.example.ricecue.sync.ImageSyncManager syncManager =
                com.example.ricecue.sync.ImageSyncManager.getInstance(this);

        syncManager.getImageUrl(treatmentIndex, new com.example.ricecue.sync.ImageSyncManager.ImageUrlCallback() {
            @Override
            public void onFirebaseUrl(String url) {
                Log.d("Rescan", "☁️ Firebase URL found via ImageSyncManager");
                runOnUiThread(() -> {
                    try {
                        com.bumptech.glide.Glide.with(Rescan.this)
                                .load(url)
                                .placeholder(R.drawable.placeholder_square)
                                .error(R.drawable.placeholder_square)
                                .centerCrop()
                                .into(scannedImage);
                        Log.d("Rescan", "✅ ORIGINAL image loaded from Firebase");
                    } catch (Exception e) {
                        Log.e("Rescan", "❌ Error loading original with Glide", e);
                        scannedImage.setImageResource(R.drawable.placeholder_square);
                    }
                });
            }

            @Override
            public void onLocalPath(String path) {
                Log.d("Rescan", "📂 Local path found via ImageSyncManager: " + path);
                Bitmap bitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromPath(path);
                if (bitmap != null) {
                    runOnUiThread(() -> {
                        scannedImage.setImageBitmap(bitmap);
                        Log.d("Rescan", "✅ ORIGINAL image loaded from local path");
                    });
                } else {
                    Log.e("Rescan", "❌ Failed to load bitmap from local path");
                    runOnUiThread(() -> {
                        scannedImage.setImageResource(R.drawable.placeholder_square);
                    });
                }
            }

            @Override
            public void onError(String error) {
                Log.e("Rescan", "❌ ImageSyncManager error: " + error);
                Log.e("Rescan", "Trying direct Firestore fallback...");
                // Last resort - try loading from Firestore directly
                loadImageFromFirestore();
            }
        });
    }

    /**
     * Fallback: Load image URL directly from Firestore when local sources fail
     */
    private void loadImageFromFirestore() {
        String userId = getCurrentUserId();

        Log.d("Rescan", "☁️ Attempting to load ORIGINAL image from Firestore...");
        Log.d("Rescan", "UserId: " + userId + ", treatmentIndex: " + treatmentIndex);

        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users").document(userId).collection("scans")
                .whereEqualTo("historyIndex", treatmentIndex)
                .limit(1)
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    if (queryDocumentSnapshots.isEmpty()) {
                        Log.e("Rescan", "❌ No Firestore scan document found for treatmentIndex: " + treatmentIndex);
                        runOnUiThread(() -> {
                            scannedImage.setImageResource(R.drawable.placeholder_square);
                            Toast.makeText(Rescan.this, "Original image not found", Toast.LENGTH_SHORT).show();
                        });
                        return;
                    }

                    com.google.firebase.firestore.DocumentSnapshot doc = queryDocumentSnapshots.getDocuments().get(0);
                    String firebaseImageUrl = doc.getString("firebaseImageUrl");

                    Log.d("Rescan", "Firestore document found:");
                    Log.d("Rescan", "  Document ID: " + doc.getId());
                    Log.d("Rescan", "  firebaseImageUrl: " + (firebaseImageUrl != null ? "Available" : "NULL"));

                    if (firebaseImageUrl != null && !firebaseImageUrl.isEmpty()) {
                        Log.d("Rescan", "✅ Found Firebase URL in Firestore!");
                        Log.d("Rescan", "URL preview: " + firebaseImageUrl.substring(0, Math.min(100, firebaseImageUrl.length())));

                        // Save to SharedPreferences for future use
                        SharedPreferences historyPrefs = getSharedPreferences("history_" + userId, MODE_PRIVATE);
                        historyPrefs.edit().putString("firebase_image_url_" + treatmentIndex, firebaseImageUrl).apply();

                        if (prefs != null) {
                            prefs.edit().putString("firebase_image_url_" + treatmentIndex, firebaseImageUrl).apply();
                        }

                        // Load image with Glide
                        runOnUiThread(() -> {
                            try {
                                com.bumptech.glide.Glide.with(Rescan.this)
                                        .load(firebaseImageUrl)
                                        .placeholder(R.drawable.placeholder_square)
                                        .error(R.drawable.placeholder_square)
                                        .centerCrop()
                                        .into(scannedImage);
                                Log.d("Rescan", "✅ ORIGINAL image loaded from Firestore");
                            } catch (Exception e) {
                                Log.e("Rescan", "❌ Error loading image with Glide", e);
                                scannedImage.setImageResource(R.drawable.placeholder_square);
                            }
                        });
                    } else {
                        Log.e("Rescan", "❌ firebaseImageUrl is NULL/EMPTY in Firestore document");
                        Log.e("Rescan", "Checking local files as final fallback before showing error...");

                        // ✅ FINAL CHECK: Try local files one more time before giving up
                        File imagesDir = new File(getFilesDir(), "rice_scans");
                        if (imagesDir.exists()) {
                            File[] imageFiles = imagesDir.listFiles((dir, name) ->
                                    name.startsWith("scan_" + treatmentIndex + "_") && name.endsWith(".jpg")
                            );
                            if (imageFiles != null && imageFiles.length > 0 && imageFiles[0].exists()) {
                                Log.d("Rescan", "✅ Found local image file in final check!");
                                Bitmap bitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromPath(imageFiles[0].getAbsolutePath());
                                if (bitmap != null) {
                                    runOnUiThread(() -> {
                                        scannedImage.setImageBitmap(bitmap);
                                        Log.d("Rescan", "✅ ORIGINAL image loaded from local file (final fallback)");
                                    });
                                    return;
                                }
                            }
                        }

                        // Check thumbnail too
                        File thumbnailsDir = new File(getFilesDir(), "thumbnails");
                        if (thumbnailsDir.exists()) {
                            File thumbFile = new File(thumbnailsDir, "thumb_" + treatmentIndex + ".jpg");
                            if (thumbFile.exists()) {
                                Log.d("Rescan", "✅ Found local thumbnail in final check!");
                                Bitmap bitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromPath(thumbFile.getAbsolutePath());
                                if (bitmap != null) {
                                    runOnUiThread(() -> {
                                        scannedImage.setImageBitmap(bitmap);
                                        Log.d("Rescan", "✅ ORIGINAL image loaded from thumbnail (final fallback)");
                                    });
                                    return;
                                }
                            }
                        }

                        // Only show error if truly no image found
                        Log.e("Rescan", "❌ No image found in Firestore OR local storage");
                        runOnUiThread(() -> {
                            scannedImage.setImageResource(R.drawable.placeholder_square);
                            Toast.makeText(Rescan.this, "Image not found locally or in cloud", Toast.LENGTH_SHORT).show();
                        });
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e("Rescan", "❌ Failed to query Firestore: " + e.getMessage(), e);
                    runOnUiThread(() -> {
                        scannedImage.setImageResource(R.drawable.placeholder_square);
                        Toast.makeText(Rescan.this, "Error loading image from cloud", Toast.LENGTH_SHORT).show();
                    });
                });
    }

    private void saveRescanImage(Bitmap bitmap) {
        // ✅ NEW: Use RescanManager to save rescan data to Room DB, Firestore, and Firebase Storage

        Log.d("Rescan", "════════════════════════════════");
        Log.d("Rescan", "Saving rescan using RescanManager");
        Log.d("Rescan", "treatmentIndex: " + treatmentIndex);
        Log.d("Rescan", "════════════════════════════════");

        // Get rescan data from intent or SharedPreferences
        String newDisease = getCurrentDisease();
        String newSeverity = getCurrentSeverity();
        int confidenceLevel = getIntent().getIntExtra("rescanAccuracy", 0);
        if (confidenceLevel == 0 && prefs != null && treatmentIndex != -1) {
            confidenceLevel = prefs.getInt("rescan_accuracy_" + treatmentIndex, 0);
        }
        String damagePercentage = getIntent().getStringExtra("rescanDamagePercentage");
        if (damagePercentage == null && prefs != null && treatmentIndex != -1) {
            damagePercentage = prefs.getString("rescan_damage_percentage_" + treatmentIndex, "0");
        }

        Log.d("Rescan", "Rescan data - Disease: " + newDisease + ", Severity: " + newSeverity);
        Log.d("Rescan", "Confidence: " + confidenceLevel + "%, Damage: " + damagePercentage + "%");

        // Get parent scan's Firestore ID
        String userId = getCurrentUserId();
        String parentFirestoreScanId = null;

        // First try to get from SharedPreferences (if we saved it earlier)
        if (prefs != null && treatmentIndex != -1) {
            parentFirestoreScanId = prefs.getString("firestore_scan_id_" + treatmentIndex, null);
        }

        // If not in SharedPreferences, we'll need to fetch it from Firestore
        if (parentFirestoreScanId == null || parentFirestoreScanId.isEmpty()) {
            Log.d("Rescan", "Parent scan ID not found in SharedPreferences, will fetch from Firestore");
            fetchParentScanIdAndSaveRescan(bitmap, newDisease, newSeverity, confidenceLevel, damagePercentage, userId);
        } else {
            Log.d("Rescan", "Parent scan ID found: " + parentFirestoreScanId);
            saveRescanWithManager(bitmap, parentFirestoreScanId, newDisease, newSeverity, confidenceLevel, damagePercentage, userId);
        }
    }

    /**
     * Fetch parent scan ID from Firestore and then save rescan
     */
    private void fetchParentScanIdAndSaveRescan(Bitmap bitmap, String newDisease, String newSeverity,
                                                int confidenceLevel, String damagePercentage, String userId) {
        Log.d("Rescan", "Fetching parent scan ID from Firestore for historyIndex: " + treatmentIndex);

        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users")
                .document(userId)
                .collection("scans")
                .whereEqualTo("historyIndex", treatmentIndex)
                .limit(1)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (!querySnapshot.isEmpty()) {
                        String parentScanId = querySnapshot.getDocuments().get(0).getId();
                        Log.d("Rescan", "✅ Parent scan ID found: " + parentScanId);

                        // Save it to SharedPreferences for future use
                        if (prefs != null && treatmentIndex != -1) {
                            prefs.edit()
                                    .putString("firestore_scan_id_" + treatmentIndex, parentScanId)
                                    .apply();
                        }

                        saveRescanWithManager(bitmap, parentScanId, newDisease, newSeverity, confidenceLevel, damagePercentage, userId);
                    } else {
                        Log.e("Rescan", "❌ No parent scan found in Firestore for historyIndex: " + treatmentIndex);
                        Toast.makeText(this, "Error: Parent scan not found", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e("Rescan", "❌ Failed to fetch parent scan ID: " + e.getMessage());
                    Toast.makeText(this, "Error fetching scan data", Toast.LENGTH_SHORT).show();
                });
    }

    /**
     * Save rescan using RescanManager with all required data
     */
    private void saveRescanWithManager(Bitmap bitmap, String parentFirestoreScanId,
                                       String newDisease, String newSeverity,
                                       int confidenceLevel, String damagePercentage, String userId) {
        Log.d("Rescan", "Saving rescan with RescanManager...");

        // Fetch user data from Firestore to get farmer info and location
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users")
                .document(userId)
                .get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists()) {
                        String firstName = documentSnapshot.getString("firstName");
                        String lastName = documentSnapshot.getString("lastName");
                        String middleName = documentSnapshot.getString("middleName");
                        String barangay = documentSnapshot.getString("barangay");
                        String municipality = documentSnapshot.getString("municipality");
                        String province = documentSnapshot.getString("province");

                        // ✅ FIX: mobileNumber is stored as Long in Firestore, not String
                        String mobileNumber = null;
                        try {
                            Long mobileNumberLong = documentSnapshot.getLong("mobileNumber");
                            if (mobileNumberLong != null) {
                                mobileNumber = String.valueOf(mobileNumberLong);
                            }
                        } catch (Exception e) {
                            Log.w("Rescan", "Could not get mobileNumber: " + e.getMessage());
                        }

                        // Format farmer name
                        String farmerName = formatFarmerName(firstName, middleName, lastName);

                        Log.d("Rescan", "User data retrieved: " + farmerName);

                        // ✅ Get location data from LocationCache (newly captured GPS during rescan)
                        Double latitude = null;
                        Double longitude = null;
                        Float gpsAccuracy = null;
                        boolean locationEnabled = false;

                        // Priority 1: Try to get NEW location from LocationCache (from Btn_Rescan)
                        android.location.Location cachedLocation = com.example.ricecue.utils.LocationCache.getCachedLocation(this);
                        if (cachedLocation != null) {
                            latitude = cachedLocation.getLatitude();
                            longitude = cachedLocation.getLongitude();
                            gpsAccuracy = cachedLocation.getAccuracy();
                            locationEnabled = true;

                            Log.d("Rescan", "✅ Using NEW GPS location from LocationCache (from Btn_Rescan):");
                            Log.d("Rescan", "  Latitude: " + latitude);
                            Log.d("Rescan", "  Longitude: " + longitude);
                            Log.d("Rescan", "  Accuracy: " + gpsAccuracy + "m");
                        } else {
                            // Priority 2: Fallback to SharedPreferences (original scan location)
                            Log.d("Rescan", "No cached location from Btn_Rescan, checking SharedPreferences...");
                            if (prefs != null && treatmentIndex != -1) {
                                if (prefs.contains("latitude_" + treatmentIndex)) {
                                    latitude = Double.longBitsToDouble(prefs.getLong("latitude_" + treatmentIndex, 0));
                                    longitude = Double.longBitsToDouble(prefs.getLong("longitude_" + treatmentIndex, 0));
                                    gpsAccuracy = prefs.getFloat("gps_accuracy_" + treatmentIndex, 0f);
                                    locationEnabled = prefs.getBoolean("location_enabled_" + treatmentIndex, false);

                                    Log.d("Rescan", "✅ Using original scan location from SharedPreferences:");
                                    Log.d("Rescan", "  Latitude: " + latitude);
                                    Log.d("Rescan", "  Longitude: " + longitude);
                                } else {
                                    Log.d("Rescan", "⚠️ No location data available (user may have denied permission)");
                                }
                            }
                        }

                        // Use RescanManager to save everything
                        com.example.ricecue.database.RescanManager rescanManager =
                                com.example.ricecue.database.RescanManager.getInstance(this);

                        rescanManager.saveRescan(
                                bitmap,
                                treatmentIndex,
                                parentFirestoreScanId,
                                originalDisease,
                                originalSeverity,
                                newDisease,
                                newSeverity,
                                confidenceLevel,
                                damagePercentage != null ? damagePercentage : "0",
                                farmerName,
                                userId,
                                paddyLocation,
                                barangay,
                                municipality,
                                province,
                                latitude,
                                longitude,
                                gpsAccuracy,
                                locationEnabled,
                                new com.example.ricecue.database.RescanManager.RescanCallback() {
                                    @Override
                                    public void onSuccess(int rescanId, int rescanNumber) {
                                        Log.d("Rescan", "✅ Rescan saved successfully! ID: " + rescanId + ", Number: " + rescanNumber);
                                        runOnUiThread(() -> {
                                            Toast.makeText(Rescan.this, "Rescan saved (Rescan #" + rescanNumber + ")", Toast.LENGTH_SHORT).show();
                                        });

                                        // Also save to SharedPreferences for backward compatibility
                                        if (prefs != null && treatmentIndex != -1) {
                                            prefs.edit()
                                                    .putInt("latest_rescan_id_" + treatmentIndex, rescanId)
                                                    .putInt("latest_rescan_number_" + treatmentIndex, rescanNumber)
                                                    .apply();
                                        }
                                    }

                                    @Override
                                    public void onError(String error) {
                                        Log.e("Rescan", "❌ Failed to save rescan: " + error);
                                        runOnUiThread(() -> {
                                            Toast.makeText(Rescan.this, "Error saving rescan: " + error, Toast.LENGTH_SHORT).show();
                                        });
                                    }
                                }
                        );

                    } else {
                        Log.e("Rescan", "❌ User document not found");
                        Toast.makeText(this, "Error: User data not found", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e("Rescan", "❌ Failed to fetch user data: " + e.getMessage());
                    Toast.makeText(this, "Error fetching user data", Toast.LENGTH_SHORT).show();
                });
    }

    /**
     * Format farmer name: "Lastname, Firstname MiddleInitial"
     */
    private String formatFarmerName(String firstName, String middleName, String lastName) {
        StringBuilder name = new StringBuilder();

        if (lastName != null && !lastName.isEmpty()) {
            name.append(lastName);
        } else {
            name.append("Unknown");
        }

        name.append(", ");

        if (firstName != null && !firstName.isEmpty()) {
            name.append(firstName);
        }

        if (middleName != null && !middleName.isEmpty()) {
            String initial = middleName.substring(0, 1).toUpperCase();
            name.append(" ").append(initial);
        }

        return name.toString();
    }

    private void loadDiseaseSpecificTreatments() {
        // Get current disease and severity (rescanned if available, otherwise original)
        String currentDisease = getCurrentDisease();
        String currentSeverity = getCurrentSeverity();

        Log.d("Rescan", "════════════════════════════════");
        Log.d("Rescan", "📋 loadDiseaseSpecificTreatments()");
        Log.d("Rescan", "Current disease: " + currentDisease);
        Log.d("Rescan", "Current severity: " + currentSeverity);
        Log.d("Rescan", "Original disease: " + originalDisease);
        Log.d("Rescan", "Original severity: " + originalSeverity);

        // Check if rescan exists
        if (prefs != null && treatmentIndex != -1) {
            boolean hasRescanned = prefs.getBoolean("has_rescanned_" + treatmentIndex, false);
            Log.d("Rescan", "Has rescanned: " + hasRescanned);
            if (hasRescanned) {
                String rescanDisease = prefs.getString("rescan_disease_" + treatmentIndex, null);
                String rescanSeverity = prefs.getString("rescan_severity_" + treatmentIndex, null);
                Log.d("Rescan", "Rescan disease: " + rescanDisease);
                Log.d("Rescan", "Rescan severity: " + rescanSeverity);
            }
        }

        // Get treatment steps for this disease and severity
        String[] treatments = getTreatmentSteps(currentDisease, currentSeverity);

        // Update treatment text in TextViews
        if (treatments != null && treatments.length == 4) {
            if (tvPrev1 != null) tvPrev1.setText(treatments[0]);
            if (tvPrev2 != null) tvPrev2.setText(treatments[1]);
            if (tvPrev3 != null) tvPrev3.setText(treatments[2]);
            if (tvPrev4 != null) tvPrev4.setText(treatments[3]);

            Log.d("Rescan", "✅ Treatments updated:");
            Log.d("Rescan", "  1: " + (treatments[0].length() > 50 ? treatments[0].substring(0, 50) + "..." : treatments[0]));
            Log.d("Rescan", "  2: " + (treatments[1].length() > 50 ? treatments[1].substring(0, 50) + "..." : treatments[1]));
            Log.d("Rescan", "  3: " + (treatments[2].length() > 50 ? treatments[2].substring(0, 50) + "..." : treatments[2]));
            Log.d("Rescan", "  4: " + (treatments[3].length() > 50 ? treatments[3].substring(0, 50) + "..." : treatments[3]));
        } else {
            Log.e("Rescan", "❌ No treatments found for: " + currentDisease + " (" + currentSeverity + ")");
        }
        Log.d("Rescan", "════════════════════════════════");
    }

    private String[] getTreatmentSteps(String diseaseName, String severity) {
        if (diseaseName == null || diseaseName.isEmpty()) {
            Log.w("Rescan", "⚠️ Disease name is null or empty, using default treatments");
            return getDefaultTreatments();
        }

        // Normalize severity - handle null, empty, or various formats
        String severityKey = "moderate"; // Default severity
        if (severity != null && !severity.isEmpty()) {
            severityKey = severity.toLowerCase().trim();
            // Handle common variations
            if (severityKey.contains("mild")) {
                severityKey = "mild";
            } else if (severityKey.contains("moderate")) {
                severityKey = "moderate";
            } else if (severityKey.contains("severe")) {
                severityKey = "severe";
            } else {
                // Unknown severity, default to moderate
                Log.w("Rescan", "⚠️ Unknown severity format: '" + severity + "', defaulting to moderate");
                severityKey = "moderate";
            }
        } else {
            Log.w("Rescan", "⚠️ Severity is null or empty, defaulting to moderate");
        }

        // Normalize disease name - remove extra spaces, convert to lowercase
        String diseaseKey = diseaseName.toLowerCase().trim().replaceAll("\\s+", " ");

        // ✅ DEBUG: Log what we're trying to match
        Log.d("Rescan", "════════════════════════════════");
        Log.d("Rescan", "getTreatmentSteps called:");
        Log.d("Rescan", "  Disease: '" + diseaseName + "' → '" + diseaseKey + "'");
        Log.d("Rescan", "  Severity: '" + severity + "' → '" + severityKey + "'");
        Log.d("Rescan", "════════════════════════════════");

        // BACTERIAL LEAF BLIGHT (BLB)
        if (diseaseKey.contains("bacterial") && diseaseKey.contains("blight")) {
            if (severityKey.equals("mild")) {
                return new String[] {
                        "I-spray ng copper hydroxide (2.5 g/L) o Bacillus subtilis kada 7 araw, 2 beses.",
                        "I-spray ng seaweed extract o compost tea (30 mL/L) kada linggo, 2–3 beses.",
                        "Putulin at alisin ang may sakit na dahon kaagad.",
                        "Iwasan ang overhead irrigation; panatilihing may maayos na drainage."
                };
            } else if (severityKey.equals("moderate")) {
                return new String[] {
                        "I-spray ng Bacillus subtilis o copper oxychloride (3 g/L) kada 5–7 araw, 2–3 beses.",
                        "Kung hindi humupa, mag-spray ng streptomycin + tetracycline (200 ppm) isang beses lang.",
                        "Maglagay ng zinc sulfate (25 kg/ha) minsan sa gitnang bahagi ng paglaki.",
                        "Linisin ang damo at ayusin ang kanal palagi."
                };
            } else if (severityKey.equals("severe")) {
                return new String[] {
                        "Mag-spray ng streptocycline (200 ppm) + copper oxychloride (3 g/L) kada 7 araw hanggang 3 beses.",
                        "Itigil muna ang pagbibigay ng urea o nitrogen.",
                        "Putulin at alisin ang malalang tanim.",
                        "Sa susunod, Gumamit ng resistant varieties (IR64, PSB Rc82, NSIC Rc222), at gamitan ng Bacillus subtilis sa binhi bago itanim."
                };
            }
        }

        // BROWN SPOT
        if (diseaseKey.contains("brown") && diseaseKey.contains("spot")) {
            if (severityKey.equals("mild")) {
                return new String[] {
                        "I-spray ng 2% silicon solution o rice hull ash extract para patigasin ang dahoon kada 7 araw, 2–3 beses.",
                        "Gumamit ng neem oil (3 mL/L) kada 7 araw, 2 beses.",
                        "Panatilihin ang balanseng abono – iwasan ang sobrang nitrogen; dagdagan ng K₂O at P₂O₅.",
                        "Maayos na pagitan ng tanim para may sapat na sirkulasyon ng hangin."
                };
            } else if (severityKey.equals("moderate")) {
                return new String[] {
                        "I-spray ng Trichoderma o Bacillus (10⁸ CFU/mL) kada 7 araw, 3 beses.",
                        "Mag-spray ng zinc sulfate (0.5%) kada 10 araw, 2 beses.",
                        "Alternate Wetting and Drying (AWD) na irigasyon at alisin ang mga tirang tanim.",
                        "Kung patuloy ang sintomas, maaaring isang beses mag-spray ng mancozeb (2.5 g/L)."
                };
            } else if (severityKey.equals("severe")) {
                return new String[] {
                        "Magpalit-palit ng biofungicide (Trichoderma + Bacillus) tuwing 10 araw.",
                        "I-spray ng micronutrients (Fe, Zn, Mn) kada 10 araw, 2–3 beses.",
                        "Alisin ang mga dayami pagkatapos ng anihan.",
                        "Bago itanim, gamitan ng Trichoderma (10 g/kg binhi) bilang seed treatment."
                };
            }
        }

        // RICE BLAST / LEAF BLAST
        if ((diseaseKey.contains("rice") && diseaseKey.contains("blast")) ||
                (diseaseKey.contains("leaf") && diseaseKey.contains("blast"))) {
            if (severityKey.equals("mild")) {
                return new String[] {
                        "I-spray ng potassium silicate (2%) o compost tea kada 7 araw, 3 beses.",
                        "Panatilihin ang 3–5 cm lalim ng tubig para hindi ma-stress ang halaman.",
                        "I-spray ng Trichoderma (10⁸ CFU/mL) kada 10 araw, 2–3 beses.",
                        "Bawasan ang nitrogen fertilizer."
                };
            } else if (severityKey.equals("moderate")) {
                return new String[] {
                        "I-spray ng Trichoderma + Bacillus kada 7–10 araw, 2–3 beses.",
                        "Gamitin ang balanseng NPK; iwasan ang sobrang urea.",
                        "Panatilihin ang 5 cm lalim ng tubig hanggang mawala ang sintomas.",
                        "Kung matindi, mag-spray ng tricyclazole (0.6 g/L) isang beses."
                };
            } else if (severityKey.equals("severe")) {
                return new String[] {
                        "Salitan ang Trichoderma spray at tricyclazole o azoxystrobin kada 7 araw.",
                        "Magdagdag ng micronutrients (Fe + Mn + Zn) kada 10 araw.",
                        "Alisin ang mga apektadong bahagi.",
                        "Sa susunod, gumamit ng resistant varieties (Rc160, Rc82, NSIC Rc152)."
                };
            }
        }

        // SHEATH BLIGHT
        if (diseaseKey.contains("sheath") && diseaseKey.contains("blight")) {
            Log.d("Rescan", "✅ Matched SHEATH BLIGHT! Checking severity: '" + severityKey + "'");
            if (severityKey.equals("mild")) {
                Log.d("Rescan", "✅ Matched MILD severity for Sheath Blight");
                return new String[] {
                        "Magtanim nang may pagitan (25×25 cm) para makahinga ang halaman.",
                        "Maglagay ng Trichoderma sa ugat (10 g/m²) sa paglipat-tanim.",
                        "I-spray ng 2% silicon solution (mula sa rice hull ash extract).",
                        "Patuyuin ang palayan kada 7–10 araw."
                };
            } else if (severityKey.equals("moderate")) {
                Log.d("Rescan", "✅ Matched MODERATE severity for Sheath Blight");
                return new String[] {
                        "I-spray ng Trichoderma + Bacillus kada 7 araw, 3 beses.",
                        "Maglagay ng potash (K₂O 40–60 kg/ha) minsan sa gitnang bahagi ng paglaki.",
                        "Bawasan ang nitrogen fertilizer.",
                        "Magpatuyo ng lupa paminsan-minsan."
                };
            } else if (severityKey.equals("severe")) {
                Log.d("Rescan", "✅ Matched SEVERE severity for Sheath Blight");
                return new String[] {
                        "I-spray ng Trichoderma at neem extract salitan kada 7 araw.",
                        "Putulin at sunugin ang matinding apektado.",
                        "Gumamit ng resistant varieties (IR72, TKM6).",
                        "Bago itanim, seed treatment gamit Trichoderma (10 g/kg binhi)."
                };
            } else {
                Log.w("Rescan", "⚠️ Sheath Blight matched but severity '" + severityKey + "' not recognized!");
                // Fallback to moderate for unknown severity
                return new String[] {
                        "I-spray ng Trichoderma + Bacillus kada 7 araw, 3 beses.",
                        "Maglagay ng potash (K₂O 40–60 kg/ha) minsan sa gitnang bahagi ng paglaki.",
                        "Bawasan ang nitrogen fertilizer.",
                        "Magpatuyo ng lupa paminsan-minsan."
                };
            }
        }

        // TUNGRO DISEASE
        if (diseaseKey.contains("tungro")) {
            if (severityKey.equals("mild")) {
                return new String[] {
                        "Agad alisin at ilibing ang may sakit na halaman.",
                        "Panatilihin ang mga natural predators gaya ng gagamba at tutubi.",
                        "I-spray ng neem seed kernel extract (5%) kada 7 araw, 3–4 beses.",
                        "Gumamit ng resistant varieties (NSIC Rc222, PSB Rc68)."
                };
            } else if (severityKey.equals("moderate")) {
                return new String[] {
                        "I-spray ng neem oil (5 mL/L) o Beauveria bassiana kada 7 araw, 2–3 beses.",
                        "Magtanim nang sabay-sabay (synchronous planting).",
                        "Panatilihing basa ang palayan hanggang pamumulaklak.",
                        "Iwasan ang ratoon crop at maglagay ng windbreaks."
                };
            } else if (severityKey.equals("severe")) {
                return new String[] {
                        "Putulin at ilibing kaagad ang mga may sakit.",
                        "Itigil muna ang abono, lalo na ang nitrogen.",
                        "Magpahinga ng lupa o magtanim ng legume 3–4 linggo bago ulit magtanim.",
                        "Protektahan ang punlaan ng insect net at neem spray (5 mL/L) kada 5–7 araw."
                };
            }
        }

        // Default treatments if disease not found
        Log.w("Rescan", "⚠️ No matching disease found! Showing default treatments.");
        Log.w("Rescan", "Disease key was: '" + diseaseKey + "'");
        Log.w("Rescan", "Severity key was: '" + severityKey + "'");
        return getDefaultTreatments();
    }

    private String[] getDefaultTreatments() {
        return new String[] {
                "Kumonsulta sa lokal na agricultural extension officer para sa tamang gamot.",
                "Bantayan araw-araw ang apektadong lugar at itala ang mga pagbabago.",
                "Panatilihing malinis ang palayan at ayusin ang tubig.",
                "Gumamit ng resistant varieties sa susunod na pagtatanim."
        };
    }

    private void checkTreatmentStatus() {
        if (treatmentIndex != -1 && prefs != null) {
            String status = prefs.getString("status_" + treatmentIndex, "pending");
            isTreated = "treated".equalsIgnoreCase(status);

            Log.d("Rescan", "📊 checkTreatmentStatus: status='" + status + "', isTreated=" + isTreated);

            if (isTreated) {
                disableCheckboxes();
                if (markTreatedButton != null) {
                    markTreatedButton.setEnabled(false);
                    markTreatedButton.setAlpha(0.5f);
                }
                if (buttonRescan != null) {
                    buttonRescan.setEnabled(false);
                    buttonRescan.setAlpha(0.5f);
                }
                Log.d("Rescan", "✅ Already treated - buttons disabled");
            }
        }
    }

    private void disableCheckboxes() {
        if (cb1 != null) cb1.setEnabled(false);
        if (cb2 != null) cb2.setEnabled(false);
        if (cb3 != null) cb3.setEnabled(false);
        if (cb4 != null) cb4.setEnabled(false);
    }

    private void setupClickListeners() {
        // Re-scan button - navigate to Btn_Rescan with treatment data
        buttonRescan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // ✅ FIX: Use CURRENT disease/severity (from latest rescan if exists, otherwise original)
                String currentDisease = getCurrentDisease();
                String currentSeverity = getCurrentSeverity();

                Log.d("Rescan", "════════════════════════════════");
                Log.d("Rescan", "🔄 Rescan button clicked");
                Log.d("Rescan", "Passing to Btn_Rescan:");
                Log.d("Rescan", "  currentDisease: " + currentDisease);
                Log.d("Rescan", "  currentSeverity: " + currentSeverity);
                Log.d("Rescan", "  (This will be the 'original' for the next rescan)");
                Log.d("Rescan", "════════════════════════════════");

                Intent intent = new Intent(Rescan.this, Btn_Rescan.class);
                intent.putExtra("treatmentIndex", treatmentIndex);
                intent.putExtra("paddyLocation", paddyLocation);
                intent.putExtra("originalDisease", currentDisease);     // ✅ Use current disease
                intent.putExtra("originalSeverity", currentSeverity);   // ✅ Use current severity
                intent.putExtra("isRescanMode", true);
                startActivity(intent);
                finish(); // Close current activity to receive result on return
            }
        });

        // Back button
        backButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isFromHistory) {
                    // Just finish to go back to existing Nav_History in stack
                    finish();
                } else {
                    // Navigate to Dashb_Treatment if came from there
                    Intent intent = new Intent(Rescan.this, Dashb_Treatment.class);
                    startActivity(intent);
                    finish();
                }
            }
        });

        // Mark as Treated button
        markTreatedButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Log.e("Rescan", "════════════════════════════════");
                Log.e("Rescan", "🔘 MARK AS TREATED BUTTON CLICKED");
                Log.e("Rescan", "treatmentIndex: " + treatmentIndex);
                Log.e("Rescan", "isTreated: " + isTreated);
                Log.e("Rescan", "Current User ID: " + getCurrentUserId());

                if (treatmentIndex != -1 && !isTreated) {
                    // Get current disease and status
                    String currentStatus = prefs.getString("status_" + treatmentIndex, "pending");
                    String currentDisease = getCurrentDisease();
                    String currentSeverity = getCurrentSeverity();

                    Log.e("Rescan", "Current status BEFORE update: '" + currentStatus + "'");
                    Log.e("Rescan", "Current disease: '" + currentDisease + "'");
                    Log.e("Rescan", "Current severity: '" + currentSeverity + "'");

                    // ✅ CHECK: Is this a HEALTHY rescan?
                    boolean isHealthyRescan = "Healthy".equalsIgnoreCase(currentDisease);
                    String finalStatus = isHealthyRescan ? "healthy" : "treated";

                    Log.e("Rescan", "Is Healthy Rescan: " + isHealthyRescan);
                    Log.e("Rescan", "Final status will be: '" + finalStatus + "'");

                    // ✅ STEP 1: Update treatment_history SharedPreferences
                    Log.e("Rescan", "📝 Step 1: Updating treatment_history_" + getCurrentUserId());
                    SharedPreferences.Editor treatmentEditor = prefs.edit();
                    treatmentEditor.putString("status_" + treatmentIndex, finalStatus);

                    // ✅ CRITICAL: If healthy rescan, update disease name to "Healthy"
                    if (isHealthyRescan) {
                        treatmentEditor.putString("disease_name_" + treatmentIndex, "Healthy");
                        treatmentEditor.putString("severity_" + treatmentIndex, ""); // Clear severity for healthy
                        Log.e("Rescan", "✅ Updated disease to 'Healthy' and cleared severity");
                    } else {
                        // Ensure other critical fields are present for normal diseases
                        String diseaseName = prefs.getString("disease_name_" + treatmentIndex, originalDisease);
                        String severity = prefs.getString("severity_" + treatmentIndex, originalSeverity);
                        if (diseaseName == null || diseaseName.isEmpty()) {
                            treatmentEditor.putString("disease_name_" + treatmentIndex, currentDisease);
                        }
                        if (severity == null || severity.isEmpty()) {
                            treatmentEditor.putString("severity_" + treatmentIndex, currentSeverity);
                        }
                    }

                    boolean success = treatmentEditor.commit(); // Use commit for immediate write
                    Log.e("Rescan", "✅ Status updated to 'treated' in treatment_history (success: " + success + ")");

                    // Verify the update
                    String verifyStatus = prefs.getString("status_" + treatmentIndex, "ERROR");
                    Log.e("Rescan", "Status AFTER update in treatment_history: '" + verifyStatus + "'");

                    // ✅ STEP 2: Update history SharedPreferences (CRITICAL for Nav_History)
                    Log.e("Rescan", "📝 Step 2: Updating history_" + getCurrentUserId());
                    SharedPreferences historyPrefs = getSharedPreferences("history_" + getCurrentUserId(), MODE_PRIVATE);

                    // Copy ALL data from treatment_history to history
                    SharedPreferences.Editor historyEditor = historyPrefs.edit();

                    // ✅ CRITICAL: Update disease and severity based on rescan result
                    if (isHealthyRescan) {
                        historyEditor.putString("disease_name_" + treatmentIndex, "Healthy");
                        historyEditor.putString("severity_" + treatmentIndex, ""); // Clear severity for healthy
                        historyEditor.putString("status_" + treatmentIndex, "healthy");
                    } else {
                        historyEditor.putString("disease_name_" + treatmentIndex, prefs.getString("disease_name_" + treatmentIndex, currentDisease));
                        historyEditor.putString("severity_" + treatmentIndex, prefs.getString("severity_" + treatmentIndex, currentSeverity));
                        historyEditor.putString("status_" + treatmentIndex, "treated");
                    }

                    historyEditor.putString("damage_percentage_" + treatmentIndex, prefs.getString("damage_percentage_" + treatmentIndex, "0"));
                    historyEditor.putString("treatment_text_" + treatmentIndex, prefs.getString("treatment_text_" + treatmentIndex, ""));

                    // ✅ Preserve existing timestamp from history if treatment doesn't have one
                    long existingTimestamp = historyPrefs.getLong("timestamp_" + treatmentIndex, 0);
                    long treatmentTimestamp = prefs.getLong("timestamp_" + treatmentIndex, 0);
                    long finalTimestamp = (treatmentTimestamp > 0) ? treatmentTimestamp :
                            (existingTimestamp > 0) ? existingTimestamp : System.currentTimeMillis();
                    historyEditor.putLong("timestamp_" + treatmentIndex, finalTimestamp);

                    historyEditor.putInt("accuracy_" + treatmentIndex, prefs.getInt("accuracy_" + treatmentIndex, 0));
                    historyEditor.putString("paddy_location_" + treatmentIndex, prefs.getString("paddy_location_" + treatmentIndex, paddyLocation));

                    // ✅ CRITICAL: Preserve original image URLs - DO NOT overwrite with rescan images
                    // Only copy image URLs if they don't exist in history yet (new item)
                    String existingFirebaseUrl = historyPrefs.getString("firebase_image_url_" + treatmentIndex, "");
                    String existingLocalPath = historyPrefs.getString("local_image_path_" + treatmentIndex, "");

                    if (existingFirebaseUrl.isEmpty()) {
                        // No existing image - copy from treatment (this is a new item)
                        historyEditor.putString("firebase_image_url_" + treatmentIndex, prefs.getString("firebase_image_url_" + treatmentIndex, ""));
                    }
                    // else: Keep existing firebase_image_url (original image)

                    if (existingLocalPath.isEmpty()) {
                        // No existing local path - copy from treatment (this is a new item)
                        historyEditor.putString("local_image_path_" + treatmentIndex, prefs.getString("local_image_path_" + treatmentIndex, ""));
                    }
                    // else: Keep existing local_image_path (original image)

                    Log.e("Rescan", "✅ Original image URLs preserved (not overwritten by rescan)");

                    // Sync checkboxes
                    historyEditor.putBoolean("checkbox_1_" + treatmentIndex, prefs.getBoolean("checkbox_1_" + treatmentIndex, false));
                    historyEditor.putBoolean("checkbox_2_" + treatmentIndex, prefs.getBoolean("checkbox_2_" + treatmentIndex, false));
                    historyEditor.putBoolean("checkbox_3_" + treatmentIndex, prefs.getBoolean("checkbox_3_" + treatmentIndex, false));
                    historyEditor.putBoolean("checkbox_4_" + treatmentIndex, prefs.getBoolean("checkbox_4_" + treatmentIndex, false));

                    // Sync rescan data if exists
                    if (prefs.getBoolean("has_rescanned_" + treatmentIndex, false)) {
                        historyEditor.putBoolean("has_rescanned_" + treatmentIndex, true);
                        historyEditor.putString("rescan_disease_" + treatmentIndex, prefs.getString("rescan_disease_" + treatmentIndex, ""));
                        historyEditor.putString("rescan_severity_" + treatmentIndex, prefs.getString("rescan_severity_" + treatmentIndex, ""));
                        historyEditor.putLong("rescan_timestamp_" + treatmentIndex, prefs.getLong("rescan_timestamp_" + treatmentIndex, 0));
                        historyEditor.putInt("rescan_accuracy_" + treatmentIndex, prefs.getInt("rescan_accuracy_" + treatmentIndex, 0));
                    }

                    // Update history_count if needed
                    int currentHistoryCount = historyPrefs.getInt("history_count", 0);
                    if (treatmentIndex > currentHistoryCount) {
                        historyEditor.putInt("history_count", treatmentIndex);
                        Log.e("Rescan", "Updated history_count to: " + treatmentIndex);
                    }

                    boolean historySyncSuccess = historyEditor.commit();
                    Log.e("Rescan", "✅ Sync to history (success: " + historySyncSuccess + ")");

                    // Verify sync worked
                    String verifyHistoryDisease = historyPrefs.getString("disease_name_" + treatmentIndex, "NOT_FOUND");
                    String verifyHistoryStatus = historyPrefs.getString("status_" + treatmentIndex, "NOT_FOUND");
                    Log.e("Rescan", "History verification: disease='" + verifyHistoryDisease + "', status='" + verifyHistoryStatus + "'");

                    // ✅ STEP 3: Update UI state
                    isTreated = true;
                    disableCheckboxes();

                    // ✅ STEP 4: Update Firestore (for cloud sync)
                    Log.e("Rescan", "📝 Step 3: Updating Firestore");
                    updateFirestoreStatus(treatmentIndex, finalStatus);

                    // ✅ STEP 5: Update latest rescan status if there is a rescan
                    Log.e("Rescan", "📝 Step 4: Checking for rescans to update");
                    updateLatestRescanStatus(treatmentIndex, finalStatus);

                    // ✅ STEP 6: Update Room database status
                    Log.e("Rescan", "📝 Step 5: Updating Room database");
                    updateRoomDatabaseStatus(treatmentIndex, finalStatus);

                    // ✅ STEP 7: Verify the final status and auto-correct if needed
                    v.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            // Final verification before navigating
                            String finalTreatmentStatus = prefs.getString("status_" + treatmentIndex, "ERROR");
                            String finalHistoryStatus = getSharedPreferences("history_" + getCurrentUserId(), MODE_PRIVATE)
                                    .getString("status_" + treatmentIndex, "ERROR");
                            String finalDisease = getSharedPreferences("history_" + getCurrentUserId(), MODE_PRIVATE)
                                    .getString("disease_name_" + treatmentIndex, "ERROR");

                            Log.e("Rescan", "════════════════════════════════");
                            Log.e("Rescan", "📊 FINAL STATUS VERIFICATION:");
                            Log.e("Rescan", "  treatment_history status: '" + finalTreatmentStatus + "'");
                            Log.e("Rescan", "  history status: '" + finalHistoryStatus + "'");
                            Log.e("Rescan", "  history disease: '" + finalDisease + "'");

                            // Check if status matches expected finalStatus
                            if (finalStatus.equals(finalTreatmentStatus) && finalStatus.equals(finalHistoryStatus)) {
                                Log.e("Rescan", "✅ ALL UPDATES COMPLETED SUCCESSFULLY");
                            } else {
                                Log.e("Rescan", "⚠️ WARNING: Status mismatch detected!");
                                // Force one more update with correct status
                                SharedPreferences.Editor quickFix = prefs.edit();
                                quickFix.putString("status_" + treatmentIndex, finalStatus);
                                if (isHealthyRescan) {
                                    quickFix.putString("disease_name_" + treatmentIndex, "Healthy");
                                    quickFix.putString("severity_" + treatmentIndex, "");
                                }
                                quickFix.commit();

                                SharedPreferences historyPrefs = getSharedPreferences("history_" + getCurrentUserId(), MODE_PRIVATE);
                                SharedPreferences.Editor historyQuickFix = historyPrefs.edit();
                                historyQuickFix.putString("status_" + treatmentIndex, finalStatus);
                                if (isHealthyRescan) {
                                    historyQuickFix.putString("disease_name_" + treatmentIndex, "Healthy");
                                    historyQuickFix.putString("severity_" + treatmentIndex, "");
                                }
                                historyQuickFix.commit();

                                Log.e("Rescan", "✅ Status corrected with quick fix");
                            }
                            Log.e("Rescan", "════════════════════════════════");

                            // ✅ Different message and navigation based on result
                            if (isHealthyRescan) {
                                Toast.makeText(Rescan.this, "🎉 Great news! Plant is now healthy!", Toast.LENGTH_LONG).show();
                            } else {
                                Toast.makeText(Rescan.this, "✅ Marked as treated! Moving to Completed section.", Toast.LENGTH_LONG).show();
                            }

                            // Navigate
                            Intent intent = new Intent(Rescan.this, Dashb_Treatment.class);
                            intent.putExtra("show_completed_tab", true);
                            intent.putExtra("reload_data", true); // Signal to reload data
                            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(intent);
                            finish();
                        }
                    }, 500); // Increased delay to 500ms to ensure writes complete

                } else {
                    Log.e("Rescan", "❌ Cannot mark as treated - treatmentIndex=" + treatmentIndex + ", isTreated=" + isTreated);
                    Log.e("Rescan", "════════════════════════════════");

                    // Still navigate even if already treated
                    Intent intent = new Intent(Rescan.this, Dashb_Treatment.class);
                    intent.putExtra("show_completed_tab", true);
                    startActivity(intent);
                    finish();
                }
            }
        });
    }

    /**
     * Update scan status in Room database (ScanRecord)
     */
    private void updateRoomDatabaseStatus(int treatmentIndex, String newStatus) {
        new Thread(() -> {
            try {
                com.example.ricecue.database.AppDatabase db =
                        com.example.ricecue.database.AppDatabase.getInstance(this);

                com.example.ricecue.database.ScanRecord scan =
                        db.scanRecordDao().getByHistoryIndex(treatmentIndex);

                if (scan != null) {
                    scan.status = newStatus;
                    scan.updatedAt = System.currentTimeMillis();
                    db.scanRecordDao().update(scan);

                    Log.d("Rescan", "✅ ScanRecord status updated to '" + newStatus + "' in Room DB");
                } else {
                    Log.w("Rescan", "⚠️ No ScanRecord found for treatmentIndex: " + treatmentIndex);
                }
            } catch (Exception e) {
                Log.e("Rescan", "❌ Error updating ScanRecord status", e);
            }
        }).start();
    }

    /**
     * Update the latest rescan status to "treated" in both Room DB and Firestore
     */
    private void updateLatestRescanStatus(int treatmentIndex, String newStatus) {
        Log.d("Rescan", "=== Checking for rescan to update status ===");

        com.example.ricecue.database.RescanManager rescanManager =
                com.example.ricecue.database.RescanManager.getInstance(this);

        rescanManager.getLatestRescan(treatmentIndex, new com.example.ricecue.database.RescanManager.RescanSingleCallback() {
            @Override
            public void onRescanLoaded(com.example.ricecue.database.RescanRecord latestRescan) {
                if (latestRescan != null) {
                    Log.d("Rescan", "✅ Found rescan #" + latestRescan.rescanNumber + " - updating status to: " + newStatus);

                    // Update RescanRecord in Room DB
                    new Thread(() -> {
                        try {
                            com.example.ricecue.database.AppDatabase db =
                                    com.example.ricecue.database.AppDatabase.getInstance(Rescan.this);

                            latestRescan.status = newStatus;
                            latestRescan.updatedAt = System.currentTimeMillis();
                            db.rescanRecordDao().update(latestRescan);

                            Log.d("Rescan", "✅ RescanRecord status updated in Room DB");

                            // Update Firestore rescan document
                            if (latestRescan.parentFirestoreScanId != null && latestRescan.firestoreRescanId != null) {
                                updateRescanFirestoreStatus(
                                        latestRescan.parentFirestoreScanId,
                                        latestRescan.firestoreRescanId,
                                        newStatus
                                );
                            }

                        } catch (Exception e) {
                            Log.e("Rescan", "❌ Error updating rescan status: " + e.getMessage());
                        }
                    }).start();

                } else {
                    Log.d("Rescan", "No rescan found for treatmentIndex: " + treatmentIndex + " - only original scan updated");
                }
            }
        });
    }

    /**
     * Update rescan status in Firestore
     */
    private void updateRescanFirestoreStatus(String parentScanId, String rescanId, String newStatus) {
        Log.d("Rescan", "Updating Firestore rescan status: " + rescanId + " -> " + newStatus);

        String userId = getCurrentUserId();

        java.util.Map<String, Object> updates = new java.util.HashMap<>();
        updates.put("status", newStatus);
        updates.put("updatedAt", com.google.firebase.Timestamp.now());

        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users")
                .document(userId)
                .collection("scans")
                .document(parentScanId)
                .collection("rescans")
                .document(rescanId)
                .update(updates)
                .addOnSuccessListener(aVoid -> {
                    Log.d("Rescan", "✅ Firestore rescan status updated: " + rescanId + " -> " + newStatus);
                })
                .addOnFailureListener(e -> {
                    Log.e("Rescan", "❌ Failed to update Firestore rescan status: " + e.getMessage());
                });
    }

    private void populateHeader() {
        // Get current disease (rescanned if available, otherwise original)
        String currentDisease = getCurrentDisease();
        long displayTimestamp = getIntent().getLongExtra("timestamp", System.currentTimeMillis());

        // Check if there's a rescan timestamp
        if (prefs != null && treatmentIndex != -1) {
            boolean hasRescanned = prefs.getBoolean("has_rescanned_" + treatmentIndex, false);
            if (hasRescanned) {
                long rescanTimestamp = prefs.getLong("rescan_timestamp_" + treatmentIndex, 0);
                if (rescanTimestamp > 0) {
                    displayTimestamp = rescanTimestamp;
                    Log.d("Rescan", "📊 Displaying rescan data - Disease: " + currentDisease);
                }
            } else {
                Log.d("Rescan", "📊 Displaying original data - Disease: " + currentDisease);
            }
        }

        // Set disease name
        if (diseaseTitle != null && currentDisease != null) {
            diseaseTitle.setText(currentDisease);
        }

        // Set paddy location (ALWAYS use original paddy location)
        if (locationDate != null && paddyLocation != null) {
            locationDate.setText(paddyLocation);
        }

        // Set timestamp
        if (dateTime != null) {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("MMMM d, yyyy - h:mm a", java.util.Locale.getDefault());
            dateTime.setText(sdf.format(new java.util.Date(displayTimestamp)));
        }
    }

    private void setupProgressLogic() {
        // Load saved checkbox states (this will also setup listeners)
        loadCheckboxStates();
        updateProgress();
    }

    private void updateProgress() {
        int checked = 0;
        if (cb1 != null && cb1.isChecked()) checked++;
        if (cb2 != null && cb2.isChecked()) checked++;
        if (cb3 != null && cb3.isChecked()) checked++;
        if (cb4 != null && cb4.isChecked()) checked++;

        int percent = (int) Math.round((checked / 4.0) * 100);
        if (progressBar != null) progressBar.setProgress(percent);
        if (progressPercent != null) progressPercent.setText(percent + "% to treatment");
    }

    private String getCheckboxKey(int index) {
        String scope = (treatmentIndex == -1) ? "global" : String.valueOf(treatmentIndex);
        return "checkbox_" + index + "_" + scope;
    }

    private void loadCheckboxStates() {
        if (prefs == null) {
            Log.e("Rescan", "❌ Cannot load - prefs is null!");
            return;
        }

        isLoadingStates = true;
        Log.e("Rescan", "════════════════════════════════");
        Log.e("Rescan", "📂 LOADING CHECKBOX STATES");
        Log.e("Rescan", "Treatment Index: " + treatmentIndex);

        // Temporarily remove listeners to prevent interference during loading
        int checkedCount = 0;
        if (cb1 != null) {
            cb1.setOnCheckedChangeListener(null);
            boolean state = prefs.getBoolean(getCheckboxKey(1), false);
            cb1.setChecked(state);
            if (state) checkedCount++;
            Log.e("Rescan", "Checkbox 1: " + state + " | Key: " + getCheckboxKey(1));
        }
        if (cb2 != null) {
            cb2.setOnCheckedChangeListener(null);
            boolean state = prefs.getBoolean(getCheckboxKey(2), false);
            cb2.setChecked(state);
            if (state) checkedCount++;
            Log.e("Rescan", "Checkbox 2: " + state + " | Key: " + getCheckboxKey(2));
        }
        if (cb3 != null) {
            cb3.setOnCheckedChangeListener(null);
            boolean state = prefs.getBoolean(getCheckboxKey(3), false);
            cb3.setChecked(state);
            if (state) checkedCount++;
            Log.e("Rescan", "Checkbox 3: " + state + " | Key: " + getCheckboxKey(3));
        }
        if (cb4 != null) {
            cb4.setOnCheckedChangeListener(null);
            boolean state = prefs.getBoolean(getCheckboxKey(4), false);
            cb4.setChecked(state);
            if (state) checkedCount++;
            Log.e("Rescan", "Checkbox 4: " + state + " | Key: " + getCheckboxKey(4));
        }

        // Re-attach listeners after loading
        setupCheckboxListeners();
        isLoadingStates = false;
        Log.e("Rescan", "✅ Loaded " + checkedCount + " checked boxes");
        Log.e("Rescan", "════════════════════════════════");

        // Show toast for visibility
        if (checkedCount > 0) {
            Toast.makeText(this, "Loaded: " + checkedCount + " treatment steps completed", Toast.LENGTH_SHORT).show();
        }
    }

    private void setupCheckboxListeners() {
        // Custom listener with confirmation dialog
        android.widget.CompoundButton.OnCheckedChangeListener listener = new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                // Don't do anything if we're currently loading states
                if (isLoadingStates) {
                    Log.d("Rescan", "Ignoring checkbox change during state loading");
                    return;
                }

                if (!isTreated) {
                    // If trying to uncheck, prevent it
                    if (!isChecked) {
                        Log.d("Rescan", "Preventing checkbox uncheck");
                        buttonView.setChecked(true);
                        Toast.makeText(Rescan.this, "Treatment steps cannot be unchecked once completed", Toast.LENGTH_SHORT).show();
                    } else {
                        // User is trying to check - show confirmation dialog
                        showCheckboxConfirmationDialog(buttonView);
                    }
                }
            }
        };

        if (cb1 != null) cb1.setOnCheckedChangeListener(listener);
        if (cb2 != null) cb2.setOnCheckedChangeListener(listener);
        if (cb3 != null) cb3.setOnCheckedChangeListener(listener);
        if (cb4 != null) cb4.setOnCheckedChangeListener(listener);
        Log.d("Rescan", "✅ Checkbox listeners attached");
    }

    /**
     * Show confirmation dialog before marking a treatment step as complete
     */
    private void showCheckboxConfirmationDialog(android.widget.CompoundButton checkbox) {
        // Get the treatment step text
        String stepText = "";
        int stepNumber = 0;

        if (checkbox == cb1 && tvPrev1 != null) {
            stepText = tvPrev1.getText().toString();
            stepNumber = 1;
        } else if (checkbox == cb2 && tvPrev2 != null) {
            stepText = tvPrev2.getText().toString();
            stepNumber = 2;
        } else if (checkbox == cb3 && tvPrev3 != null) {
            stepText = tvPrev3.getText().toString();
            stepNumber = 3;
        } else if (checkbox == cb4 && tvPrev4 != null) {
            stepText = tvPrev4.getText().toString();
            stepNumber = 4;
        }

        // Make final copies for use in lambda
        final String finalStepText = stepText;
        final int finalStepNumber = stepNumber;

        // Temporarily remove the checkbox listener to prevent recursion
        checkbox.setOnCheckedChangeListener(null);

        // Uncheck the box first (will be checked if user confirms)
        checkbox.setChecked(false);

        // Build confirmation dialog
        new android.app.AlertDialog.Builder(this)
                .setTitle("Mark Treatment Step as Complete?")
                .setMessage("Step " + finalStepNumber + ": " + finalStepText + "\n\n⚠️ Warning: Hindi na ito puwedeng maibalik at mabago. Sigurado ka bang tapos mo na ang hakbang na ito sa paggamot?")
                .setPositiveButton("Oo, nagawa na", (dialog, which) -> {
                    // User confirmed - check the box
                    checkbox.setChecked(true);

                    // Reattach listener after checking
                    reattachSingleCheckboxListener(checkbox);

                    // Update progress and save
                    Log.d("Rescan", "✅ User confirmed treatment step " + finalStepNumber);
                    updateProgress();
                    saveCheckboxStates();
                    Toast.makeText(Rescan.this, "Treatment step " + finalStepNumber + " marked as complete", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    // User cancelled - keep unchecked
                    checkbox.setChecked(false);

                    // Reattach listener
                    reattachSingleCheckboxListener(checkbox);

                    Log.d("Rescan", "User cancelled checkbox confirmation");
                })
                .setOnCancelListener(dialog -> {
                    // Dialog dismissed - keep unchecked
                    checkbox.setChecked(false);

                    // Reattach listener
                    reattachSingleCheckboxListener(checkbox);
                })
                .setCancelable(true)
                .show();
    }

    /**
     * Reattach listener to a single checkbox after dialog interaction
     */
    private void reattachSingleCheckboxListener(android.widget.CompoundButton checkbox) {
        android.widget.CompoundButton.OnCheckedChangeListener listener = new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                if (isLoadingStates) return;

                if (!isTreated) {
                    if (!isChecked) {
                        buttonView.setChecked(true);
                        Toast.makeText(Rescan.this, "Treatment steps cannot be unchecked once completed", Toast.LENGTH_SHORT).show();
                    } else {
                        showCheckboxConfirmationDialog(buttonView);
                    }
                }
            }
        };

        checkbox.setOnCheckedChangeListener(listener);
    }

    private void saveCheckboxStates() {
        if (prefs == null || isTreated) {
            Log.e("Rescan", "⚠️ Cannot save - prefs is null: " + (prefs == null) + ", isTreated: " + isTreated);
            return;
        }

        Log.e("Rescan", "════════════════════════════════");
        Log.e("Rescan", "💾 SAVING CHECKBOX STATES");
        Log.e("Rescan", "Treatment Index: " + treatmentIndex);

        int checkedCount = 0;
        SharedPreferences.Editor editor = prefs.edit();
        if (cb1 != null) {
            editor.putBoolean(getCheckboxKey(1), cb1.isChecked());
            if (cb1.isChecked()) checkedCount++;
            Log.e("Rescan", "Saving " + getCheckboxKey(1) + " = " + cb1.isChecked());
        }
        if (cb2 != null) {
            editor.putBoolean(getCheckboxKey(2), cb2.isChecked());
            if (cb2.isChecked()) checkedCount++;
            Log.e("Rescan", "Saving " + getCheckboxKey(2) + " = " + cb2.isChecked());
        }
        if (cb3 != null) {
            editor.putBoolean(getCheckboxKey(3), cb3.isChecked());
            if (cb3.isChecked()) checkedCount++;
            Log.e("Rescan", "Saving " + getCheckboxKey(3) + " = " + cb3.isChecked());
        }
        if (cb4 != null) {
            editor.putBoolean(getCheckboxKey(4), cb4.isChecked());
            if (cb4.isChecked()) checkedCount++;
            Log.e("Rescan", "Saving " + getCheckboxKey(4) + " = " + cb4.isChecked());
        }
        editor.commit();  // Use commit instead of apply for immediate write

        SharedPreferences historyPrefs = getSharedPreferences("history_" + getCurrentUserId(), MODE_PRIVATE);
        SharedPreferences.Editor historyEditor = historyPrefs.edit();
        if (cb1 != null) historyEditor.putBoolean(getCheckboxKey(1), cb1.isChecked());
        if (cb2 != null) historyEditor.putBoolean(getCheckboxKey(2), cb2.isChecked());
        if (cb3 != null) historyEditor.putBoolean(getCheckboxKey(3), cb3.isChecked());
        if (cb4 != null) historyEditor.putBoolean(getCheckboxKey(4), cb4.isChecked());
        historyEditor.commit();  // Use commit instead of apply for immediate write

        Log.e("Rescan", "✅ Saved " + checkedCount + " checked boxes successfully");
        Log.e("Rescan", "════════════════════════════════");
    }

    @Override
    public void onBackPressed() {
        Log.e("Rescan", "🔙 onBackPressed() - Saving and finishing activity");
        if (!isTreated) {
            saveCheckboxStates();
        }

        if (isFromHistory) {
            // Just finish to go back to existing Nav_History in stack
            super.onBackPressed();
        } else {
            super.onBackPressed();
            // Navigate to Dashb_Treatment if came from there
            Intent intent = new Intent(Rescan.this, Dashb_Treatment.class);
            startActivity(intent);
            finish();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        Log.e("Rescan", "⏸️ onPause() - Activity pausing");
        if (!isTreated) {
            saveCheckboxStates();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Log.e("Rescan", "▶️ onResume() - Activity resuming");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Log.e("Rescan", "💀 onDestroy() - Activity destroyed");
    }

    @Override
    protected void onStart() {
        super.onStart();
        Log.e("Rescan", "🟢 onStart() - Activity starting");
    }

    @Override
    protected void onStop() {
        super.onStop();
        Log.e("Rescan", "🔴 onStop() - Activity stopping");
    }

    private String getCurrentUserId() {
        // ✅ UPDATED: Now properly checks Firebase Auth AND SharedPreferences

        // Try Firebase Auth first (will work after new auth implementation)
        if (currentUser != null) {
            Log.d("Rescan", "Using Firebase Auth UID: " + currentUser.getUid());

            // Get the mapped Firestore userId from SharedPreferences
            SharedPreferences authPrefs = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);
            String firestoreUserId = authPrefs.getString("userId", null);

            if (firestoreUserId != null && !firestoreUserId.isEmpty()) {
                Log.d("Rescan", "Mapped to Firestore userId: " + firestoreUserId);
                return firestoreUserId;  // Return Firestore ID for data operations
            }
        }

        // Fallback to SharedPreferences (for users who logged in before auth update)
        SharedPreferences authPrefs = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);
        String userId = authPrefs.getString("userId", null);

        if (userId != null && !userId.isEmpty()) {
            Log.d("Rescan", "Using userId from SharedPreferences: " + userId);
            return userId;
        }

        // Last resort - should not happen for logged-in users
        Log.w("Rescan", "⚠️ No valid user ID found - user may need to log in again");
        String androidId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
        return "anonymous_" + (androidId != null ? androidId : "unknown");
    }

    private void updateFirestoreStatus(int treatmentIndex, String newStatus) {
        Log.d("Rescan", "=== Updating Firestore status ===");
        Log.d("Rescan", "Treatment index: " + treatmentIndex + ", New status: " + newStatus);

        FirestoreScanManager firestoreManager = new FirestoreScanManager(this);

        firestoreManager.findScanByIndex(treatmentIndex, "pending", new FirestoreScanManager.FindScanCallback() {
            @Override
            public void onScanFound(String existingScanId) {
                if (existingScanId != null) {
                    Log.d("Rescan", "🔄 Found pending scan, updating status: " + existingScanId);
                    firestoreManager.updateScanStatus(existingScanId, newStatus, new FirestoreScanManager.SaveCallback() {
                        @Override
                        public void onSuccess(String scanId) {
                            Log.d("Rescan", "✅ Firestore status updated: " + scanId + " -> " + newStatus);
                            runOnUiThread(() -> {
                                Toast.makeText(Rescan.this, "Treatment marked as completed!", Toast.LENGTH_SHORT).show();
                            });
                        }

                        @Override
                        public void onError(String error) {
                            Log.e("Rescan", "❌ Failed to update Firestore status: " + error);
                            runOnUiThread(() -> {
                                Toast.makeText(Rescan.this, "Failed to sync with cloud: " + error, Toast.LENGTH_SHORT).show();
                            });
                        }
                    });
                } else {
                    Log.d("Rescan", "⚠️ No pending scan found, checking other statuses...");
                    findAndUpdateScanWithAnyStatus(treatmentIndex, newStatus);
                }
            }
        });
    }

    private void findAndUpdateScanWithAnyStatus(int treatmentIndex, String newStatus) {
        FirestoreScanManager firestoreManager = new FirestoreScanManager(this);
        String[] statusesToCheck = {"archive", "treated"};

        checkScanWithMultipleStatuses(treatmentIndex, newStatus, statusesToCheck, 0);
    }

    private void checkScanWithMultipleStatuses(int treatmentIndex, String newStatus, String[] statusesToCheck, int currentIndex) {
        if (currentIndex >= statusesToCheck.length) {
            Log.w("Rescan", "⚠️ No scan found in Firestore with index: " + treatmentIndex);
            runOnUiThread(() -> {
                Toast.makeText(Rescan.this, "Treatment marked locally (no cloud record found)", Toast.LENGTH_SHORT).show();
            });
            return;
        }

        String statusToCheck = statusesToCheck[currentIndex];
        FirestoreScanManager firestoreManager = new FirestoreScanManager(this);

        firestoreManager.findScanByIndex(treatmentIndex, statusToCheck, new FirestoreScanManager.FindScanCallback() {
            @Override
            public void onScanFound(String existingScanId) {
                if (existingScanId != null) {
                    Log.d("Rescan", "🔄 Found " + statusToCheck + " scan, updating status: " + existingScanId);
                    firestoreManager.updateScanStatus(existingScanId, newStatus, new FirestoreScanManager.SaveCallback() {
                        @Override
                        public void onSuccess(String scanId) {
                            Log.d("Rescan", "✅ Firestore status updated: " + scanId + " -> " + newStatus);
                            runOnUiThread(() -> {
                                Toast.makeText(Rescan.this, "Treatment marked as completed!", Toast.LENGTH_SHORT).show();
                            });
                        }

                        @Override
                        public void onError(String error) {
                            Log.e("Rescan", "❌ Failed to update Firestore status: " + error);
                        }
                    });
                } else {
                    checkScanWithMultipleStatuses(treatmentIndex, newStatus, statusesToCheck, currentIndex + 1);
                }
            }
        });
    }
}
