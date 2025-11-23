package com.example.ricecue;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import android.provider.Settings;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import com.example.ricecue.sync.ImageSyncManager;
import com.example.ricecue.utils.ImageCache;
import com.example.ricecue.utils.ImageHelper;
import com.example.ricecue.utils.LocationCache;
import com.example.ricecue.utils.CustomLocationManager;
import com.example.ricecue.firebase.FirestoreScanManager;

import android.location.Location;

import java.io.File;

public class Treatment extends AppCompatActivity {

    private LinearLayout btSaveTreatment;
    private TextView btDoItLater;
    private TextView treatmentTextView;
    private TextView diseaseLabel;
    private TextView treatmentTitle;
    private TextView treatmentFrequency;
    private TextView dosageBadge;
    private TextView paddyTreatment1;
    private TextView paddyTreatment2;
    private TextView paddyTreatment3;
    private android.widget.ImageView diseaseImage;

    // Data variables
    private String diseaseName;
    private String treatmentText;
    private String severity;
    private String damagePercentage;
    private int accuracy;
    private String selectedPaddy;
    private int historyIndexFromHistory = -1;

    // Image data for hybrid storage
    private Bitmap scannedImageBitmap;

    // Auth
    private com.google.firebase.auth.FirebaseAuth mAuth;
    private com.google.firebase.auth.FirebaseUser currentUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_treatment);

        // Set status bar color to match layout background and use dark icons for contrast
        android.view.Window window = getWindow();
        window.setStatusBarColor(android.graphics.Color.parseColor("#F9FBFB"));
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


        try {
            Log.d("Treatment", "=== onCreate START ===");

            EdgeToEdge.enable(this);
            setContentView(R.layout.activity_treatment);
            Log.d("Treatment", "✅ Layout set");

            // Initialize auth
            mAuth = com.google.firebase.auth.FirebaseAuth.getInstance();
            currentUser = mAuth.getCurrentUser();
            Log.d("Treatment", "✅ Auth initialized");

            // Get data from intent
            retrieveIntentData();
            Log.d("Treatment", "✅ Intent data retrieved: " + diseaseName);

            // ✅ CRITICAL FIX: Load and cache bitmap properly to prevent recycling
            String tempImagePath = getIntent().getStringExtra("tempImagePath");
            Bitmap loadedBitmap = null;

            // Step 1: Try loading from temp file first (most reliable)
            if (tempImagePath != null && !tempImagePath.isEmpty()) {
                Log.d("TreatmentArchive", "🔄 Attempting to load from temp file: " + tempImagePath);
                loadedBitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromPath(tempImagePath);

                if (loadedBitmap != null && !loadedBitmap.isRecycled()) {
                    Log.d("TreatmentArchive", "✅ Image loaded from temp file");
                    Log.d("TreatmentArchive", "   Dimensions: " + loadedBitmap.getWidth() + "x" + loadedBitmap.getHeight());
                } else {
                    Log.e("TreatmentArchive", "❌ Failed to load from temp file or bitmap is recycled");
                    loadedBitmap = null;
                }
            }

            // Step 2: Fallback to ImageCache if temp file failed
            if (loadedBitmap == null) {
                Log.d("TreatmentArchive", "🔄 Attempting to load from ImageCache...");
                if (ImageCache.hasBitmap()) {
                    loadedBitmap = ImageCache.getCurrentScan(); // This returns a copy
                    if (loadedBitmap != null && !loadedBitmap.isRecycled()) {
                        Log.d("TreatmentArchive", "✅ Image loaded from ImageCache");
                        Log.d("TreatmentArchive", "   Dimensions: " + loadedBitmap.getWidth() + "x" + loadedBitmap.getHeight());
                    } else {
                        Log.e("TreatmentArchive", "❌ ImageCache bitmap is invalid or recycled");
                        loadedBitmap = null;
                    }
                } else {
                    Log.w("TreatmentArchive", "⚠️ ImageCache has no valid bitmap");
                }
            }

            // Step 3: ✅ CRITICAL FIX - Create a safe copy and cache it locally
            if (loadedBitmap != null && !loadedBitmap.isRecycled()) {
                try {
                    // Create an immutable copy to prevent recycling during async operations
                    scannedImageBitmap = loadedBitmap.copy(loadedBitmap.getConfig(), false);
                    // Also cache it in ImageCache for future use
                    ImageCache.setCurrentScan(scannedImageBitmap);
                    Log.d("TreatmentArchive", "✅✅✅ Bitmap cached safely (immutable copy created)");
                    Log.d("TreatmentArchive", "   Cached dimensions: " + scannedImageBitmap.getWidth() + "x" + scannedImageBitmap.getHeight());
                } catch (Exception e) {
                    Log.e("TreatmentArchive", "❌ Error creating bitmap copy: " + e.getMessage(), e);
                    // Fallback: use reference (less safe)
                    scannedImageBitmap = loadedBitmap;
                    ImageCache.setCurrentScan(loadedBitmap);
                    Log.w("TreatmentArchive", "⚠️ Using bitmap reference (fallback)");
                }
            } else {
                Log.e("TreatmentArchive", "❌❌❌ FATAL: No valid bitmap could be loaded!");
                scannedImageBitmap = null;
            }

            // Initialize views
            btSaveTreatment = findViewById(R.id.btSaveTreatment);
            btDoItLater = findViewById(R.id.btDoItLater);
            diseaseImage = findViewById(R.id.diseaseImage);
            Log.d("Treatment", "✅ Buttons initialized");

            // Initialize TextViews
            treatmentTextView = findViewById(R.id.treatmentText);
            diseaseLabel = findViewById(R.id.diseaseLabel);
            treatmentTitle = findViewById(R.id.treatmentTitle);
            treatmentFrequency = findViewById(R.id.treatmentFrequency);
            dosageBadge = findViewById(R.id.dosageBadge);
            paddyTreatment1 = findViewById(R.id.paddyTreatment1);
            paddyTreatment2 = findViewById(R.id.paddyTreatment2);
            paddyTreatment3 = findViewById(R.id.paddyTreatment3);
            Log.d("Treatment", "✅ TextViews initialized");

            // Display scanned image
            displayScannedImage();
            Log.d("Treatment", "✅ Image displayed");

            // Display treatment information if available
            displayTreatmentInfo();
            Log.d("Treatment", "✅ Treatment info displayed");

            // Set click listeners
            btSaveTreatment.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    // Show toast message
                    Toast.makeText(Treatment.this, "Treatments are now saved! You can check them in the treatment section.", Toast.LENGTH_LONG).show();

                    // ✅ Use existing history index instead of creating new treatmentCount
                    int treatmentIndex;
                    if (historyIndexFromHistory > 0) {
                        // Use existing history index from Result.java
                        treatmentIndex = historyIndexFromHistory;
                    } else {
                        // Get from intent if coming from Dashb_Treatment or Nav_History
                        treatmentIndex = getIntent().getIntExtra("treatment_index", -1);
                        if (treatmentIndex <= 0) {
                            // Fallback: get or create new index
                            SharedPreferences prefs = getTreatmentPrefs();
                            int treatmentCount = prefs.getInt("treatment_count", 0);
                            treatmentIndex = treatmentCount + 1;
                        }
                    }

                    // ✅ OPTIMIZED ORDER: Save SharedPreferences FIRST for instant UI, then Room + Firestore
                    // Save treatment data to SharedPreferences using existing index
                    saveTreatmentToHistoryWithIndex(treatmentIndex);

                    // ✅ CRITICAL FIX: Save image FIRST and wait for completion before navigating
                    // This ensures image files and paths are available when Dashb_Treatment loads
                    saveImageForTreatmentAndNavigate(treatmentIndex);
                }
            });

            btDoItLater.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    // Get treatment index from intent, or create new if not exists
                    int treatmentIndex = getIntent().getIntExtra("treatment_index", -1);

                    // Get history index if coming from Result
                    int historyIndex = historyIndexFromHistory;

                    if (treatmentIndex > 0) {
                        // Update existing treatment to archive status
                        SharedPreferences treatmentPrefs = getTreatmentPrefs();
                        SharedPreferences historyPrefs = getHistoryPrefs();

                        // Update treatment_history
                        SharedPreferences.Editor treatmentEditor = treatmentPrefs.edit();
                        treatmentEditor.putString("status_" + treatmentIndex, "archive");
                        treatmentEditor.apply();

                        // Update history (this is the important part)
                        SharedPreferences.Editor historyEditor = historyPrefs.edit();
                        historyEditor.putString("status_" + treatmentIndex, "archive");
                        historyEditor.apply();

                        Log.d("TreatmentArchive", "Set status to archive for existing treatment index: " + treatmentIndex);
                    } else if (historyIndex > 0) {
                        // Update existing history item to archive in BOTH SharedPreferences
                        SharedPreferences historyPrefs = getHistoryPrefs();
                        SharedPreferences.Editor historyEditor = historyPrefs.edit();
                        historyEditor.putString("status_" + historyIndex, "archive");
                        historyEditor.apply();

                        // ALSO update in treatment_history
                        SharedPreferences treatmentPrefs = getTreatmentPrefs();
                        SharedPreferences.Editor treatmentEditor = treatmentPrefs.edit();
                        treatmentEditor.putString("status_" + historyIndex, "archive");
                        treatmentEditor.apply();

                        Log.d("TreatmentArchive", "Set status to archive for history index: " + historyIndex + " in BOTH SharedPreferences");
                    } else {
                        // Create new archive item in BOTH history and treatment_history
                        SharedPreferences historyPrefs = getHistoryPrefs();
                        int historyCount = historyPrefs.getInt("history_count", 0);
                        int newIndex = historyCount + 1;

                        // CRITICAL FIX: Save to history
                        SharedPreferences.Editor historyEditor = historyPrefs.edit();
                        historyEditor.putString("disease_name_" + newIndex, diseaseName);
                        historyEditor.putString("severity_" + newIndex, severity != null ? severity : "Unknown");
                        historyEditor.putString("damage_percentage_" + newIndex, damagePercentage != null ? damagePercentage : "0");
                        historyEditor.putString("treatment_text_" + newIndex, treatmentText != null ? treatmentText : "");
                        historyEditor.putLong("timestamp_" + newIndex, System.currentTimeMillis());
                        historyEditor.putInt("accuracy_" + newIndex, accuracy);
                        historyEditor.putString("paddy_location_" + newIndex, selectedPaddy != null ? selectedPaddy : "Unknown Location");
                        historyEditor.putString("status_" + newIndex, "archive");
                        historyEditor.putInt("history_count", newIndex);
                        historyEditor.apply();

                        // ALSO save to treatment_history to prevent DataSyncUtils from overwriting
                        SharedPreferences treatmentPrefs = getTreatmentPrefs();
                        SharedPreferences.Editor treatmentEditor = treatmentPrefs.edit();
                        treatmentEditor.putString("disease_name_" + newIndex, diseaseName);
                        treatmentEditor.putString("severity_" + newIndex, severity != null ? severity : "Unknown");
                        treatmentEditor.putString("damage_percentage_" + newIndex, damagePercentage != null ? damagePercentage : "0");
                        treatmentEditor.putString("treatment_text_" + newIndex, treatmentText != null ? treatmentText : "");
                        treatmentEditor.putLong("timestamp_" + newIndex, System.currentTimeMillis());
                        treatmentEditor.putInt("accuracy_" + newIndex, accuracy);
                        treatmentEditor.putString("paddy_location_" + newIndex, selectedPaddy != null ? selectedPaddy : "Unknown Location");
                        treatmentEditor.putString("status_" + newIndex, "archive");
                        treatmentEditor.putInt("treatment_count", newIndex);
                        treatmentEditor.apply();

                        Log.d("TreatmentArchive", "Created new archive item at index: " + newIndex + " in BOTH SharedPreferences");

                        // Save image for new archive item
                        saveImageForTreatment(newIndex);

                        // 🆕 Save to Firestore with location (status: "archive")
                        saveTreatmentToFirestore(newIndex, "archive");

                        // Update UI state to recognize the new item
                        SharedPreferences uiPrefs = getSharedPreferences("ui_state_" + getCurrentUserId(), MODE_PRIVATE);
                        uiPrefs.edit().putInt("last_known_history_count", newIndex).apply();
                    }

                    // Ensure archive filter is enabled in history filters
                    SharedPreferences filterPrefs = getSharedPreferences("history_filter_preferences_" + getCurrentUserId(), MODE_PRIVATE);
                    String statuses = filterPrefs.getString("selected_statuses", "");
                    if (!statuses.contains("archive")) {
                        // Add archive to the filter
                        if (statuses.isEmpty()) {
                            statuses = "archive,treated,pending";
                        } else if (!statuses.endsWith(",")) {
                            statuses += ",archive";
                        } else {
                            statuses += "archive";
                        }
                        filterPrefs.edit().putString("selected_statuses", statuses).apply();
                        Log.d("TreatmentArchive", "Added archive to filter statuses: " + statuses);
                    }

                    Toast.makeText(Treatment.this, "Saved to history for later", Toast.LENGTH_SHORT).show();

                    // Navigate to Nav_History
                    Intent intent = new Intent(Treatment.this, Nav_History.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                    finish();
                }
            });

            Log.d("Treatment", "=== onCreate COMPLETE ===");

        } catch (Exception e) {
            Log.e("Treatment", "❌ FATAL ERROR in onCreate: " + e.getMessage(), e);
            e.printStackTrace();
            Toast.makeText(this, "Error loading treatment: " + e.getMessage(), Toast.LENGTH_LONG).show();
            // Go back to previous screen
            finish();
        }
    }

    private void retrieveIntentData() {
        Intent intent = getIntent();
        diseaseName = intent.getStringExtra("diseaseName");
        treatmentText = intent.getStringExtra("treatmentText");
        severity = intent.getStringExtra("severity");
        damagePercentage = intent.getStringExtra("damagePercentage");
        accuracy = intent.getIntExtra("accuracy", 0);
        selectedPaddy = intent.getStringExtra("selectedPaddy");
        historyIndexFromHistory = intent.getIntExtra("history_index", -1);
    }

    /**
     * Display the scanned image in the ImageView
     */
    private void displayScannedImage() {
        if (diseaseImage == null) {
            Log.w("TreatmentArchive", "diseaseImage ImageView not found!");
            return;
        }

        if (scannedImageBitmap != null) {
            // Display image from cache
            diseaseImage.setImageBitmap(scannedImageBitmap);
            Log.d("TreatmentArchive", "✅ Scanned image displayed in Treatment");
        } else if (historyIndexFromHistory > 0) {
            // If viewing from history, try to load image from ImageSyncManager
            loadImageFromHistory(historyIndexFromHistory);
        } else {
            Log.w("TreatmentArchive", "⚠️ No image available to display");
            // Keep default placeholder image
        }
    }

    /**
     * Load image from history (local or Firebase)
     */
    private void loadImageFromHistory(int historyIndex) {
        ImageSyncManager syncManager = ImageSyncManager.getInstance(this);
        syncManager.getImageUrl(historyIndex, new ImageSyncManager.ImageUrlCallback() {
            @Override
            public void onFirebaseUrl(String url) {
                // Load from Firebase URL using Glide
                loadImageWithGlide(url);
            }

            @Override
            public void onLocalPath(String path) {
                // Load from local file
                Bitmap bitmap = ImageHelper.getBitmapFromPath(path);
                if (bitmap != null) {
                    runOnUiThread(() -> diseaseImage.setImageBitmap(bitmap));
                    Log.d("TreatmentArchive", "✅ Image loaded from local path");
                }
            }

            @Override
            public void onError(String error) {
                Log.e("TreatmentArchive", "Error loading image: " + error);
            }
        });
    }

    /**
     * Load image from URL using Glide
     */
    private void loadImageWithGlide(String url) {
        try {
            com.bumptech.glide.Glide.with(this)
                    .load(url)
                    .placeholder(R.drawable.sheath_blight) // Default placeholder
                    .error(R.drawable.sheath_blight) // Error placeholder
                    .into(diseaseImage);
            Log.d("TreatmentArchive", "✅ Image loaded from Firebase URL");
        } catch (Exception e) {
            Log.e("TreatmentArchive", "Error loading image with Glide", e);
        }
    }

    private void displayTreatmentInfo() {
        // Display disease name
        if (diseaseLabel != null && diseaseName != null) {
            diseaseLabel.setText(diseaseName);
        }

        // Get Tagalog treatments based on disease and severity
        String[] treatments = getTagalogTreatments(diseaseName, severity);

        if (treatments != null && treatments.length >= 4) {
            // Extract frequency and dosage from first treatment
            String firstTreatment = treatments[0];
            String frequency = extractFrequency(firstTreatment);
            String dosage = extractDosage(firstTreatment);

            // Display first treatment as main recommendation (without frequency/dosage)
            if (treatmentTitle != null) {
                treatmentTitle.setText(removeFrequencyAndDosage(firstTreatment));
            }

            // Display frequency
            if (treatmentFrequency != null && frequency != null && !frequency.isEmpty()) {
                treatmentFrequency.setText(frequency);
            }

            // Display dosage badge if available
            if (dosageBadge != null) {
                if (dosage != null && !dosage.isEmpty()) {
                    dosageBadge.setText("Dosage: " + dosage);
                    dosageBadge.setVisibility(android.view.View.VISIBLE);
                } else {
                    dosageBadge.setVisibility(android.view.View.GONE);
                }
            }

            // Display remaining 3 treatments in Paddy Treatment section
            if (paddyTreatment1 != null) {
                paddyTreatment1.setText(treatments[1]);
            }
            if (paddyTreatment2 != null) {
                paddyTreatment2.setText(treatments[2]);
            }
            if (paddyTreatment3 != null) {
                paddyTreatment3.setText(treatments[3]);
            }

            Log.d("Treatment", "✅ Displaying Tagalog treatments for: " + diseaseName + " (" + severity + ")");
        } else {
            Log.w("Treatment", "⚠️ No treatments found for: " + diseaseName + " (" + severity + ")");
        }
    }

    /**
     * Extract frequency information from treatment text (e.g., "kada 7 araw, 3 beses")
     */
    private String extractFrequency(String treatment) {
        if (treatment == null) return null;

        // Look for frequency patterns
        String[] frequencyPatterns = {
                "kada \\d+ araw, \\d+ beses",  // "kada 7 araw, 3 beses"
                "kada \\d+ araw",              // "kada 7 araw"
                "kada linggo",                 // "kada linggo"
                "tuwing \\d+ araw",            // "tuwing 10 araw"
                "isang beses",                 // "isang beses"
                "minsan"                       // "minsan"
        };

        for (String pattern : frequencyPatterns) {
            java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern, java.util.regex.Pattern.CASE_INSENSITIVE);
            java.util.regex.Matcher m = p.matcher(treatment);
            if (m.find()) {
                return m.group();
            }
        }

        return null;
    }

    /**
     * Extract dosage/measurement information from treatment text
     */
    private String extractDosage(String treatment) {
        if (treatment == null) return null;

        // Look for dosage patterns
        String[] dosagePatterns = {
                "\\(\\d+\\.?\\d* g/L\\)",      // "(2.5 g/L)"
                "\\(\\d+\\.?\\d* mL/L\\)",     // "(30 mL/L)"
                "\\(\\d+\\.?\\d* ppm\\)",      // "(200 ppm)"
                "\\(\\d+\\.?\\d* kg/ha\\)",    // "(25 kg/ha)"
                "\\(\\d+\\.?\\d* g/m²\\)",     // "(10 g/m²)"
                "\\(\\d+\\.?\\d* g/kg\\)",     // "(10 g/kg)"
                "\\(\\d+\\.?\\d*%\\)",         // "(2%)"
                "\\d+\\.?\\d* g/L",            // "2.5 g/L"
                "\\d+\\.?\\d* mL/L",           // "30 mL/L"
                "\\d+\\.?\\d* ppm",            // "200 ppm"
                "\\d+\\.?\\d* kg/ha",          // "25 kg/ha"
                "\\d+\\.?\\d* g/m²",           // "10 g/m²"
                "\\d+\\.?\\d* g/kg",           // "10 g/kg"
                "\\d+\\.?\\d*%"                // "2%"
        };

        for (String pattern : dosagePatterns) {
            java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern, java.util.regex.Pattern.CASE_INSENSITIVE);
            java.util.regex.Matcher m = p.matcher(treatment);
            if (m.find()) {
                return m.group().replaceAll("[()]", ""); // Remove parentheses
            }
        }

        return null;
    }

    /**
     * Remove frequency and dosage information from treatment text for clean display
     */
    private String removeFrequencyAndDosage(String treatment) {
        if (treatment == null) return "";

        String cleaned = treatment;

        // Remove frequency patterns
        cleaned = cleaned.replaceAll("kada \\d+ araw, \\d+ beses", "");
        cleaned = cleaned.replaceAll("kada \\d+ araw", "");
        cleaned = cleaned.replaceAll("kada linggo", "");
        cleaned = cleaned.replaceAll("tuwing \\d+ araw", "");
        cleaned = cleaned.replaceAll("isang beses", "");
        cleaned = cleaned.replaceAll("minsan", "");

        // Remove dosage patterns
        cleaned = cleaned.replaceAll("\\([^)]*\\)", ""); // Remove anything in parentheses
        cleaned = cleaned.replaceAll("\\d+\\.?\\d* g/L", "");
        cleaned = cleaned.replaceAll("\\d+\\.?\\d* mL/L", "");
        cleaned = cleaned.replaceAll("\\d+\\.?\\d* ppm", "");
        cleaned = cleaned.replaceAll("\\d+\\.?\\d* kg/ha", "");
        cleaned = cleaned.replaceAll("\\d+\\.?\\d* g/m²", "");
        cleaned = cleaned.replaceAll("\\d+\\.?\\d* g/kg", "");
        cleaned = cleaned.replaceAll("\\d+\\.?\\d*%", "");

        // Clean up extra spaces and punctuation
        cleaned = cleaned.replaceAll("\\s+", " ").trim();
        cleaned = cleaned.replaceAll("\\s+[.,]", ".");
        cleaned = cleaned.replaceAll("^[.,]\\s*", "");

        return cleaned;
    }

    private String getDiseaseSpecificTreatmentTitle(String diseaseName) {
        if (diseaseName == null) {
            return "Treatment Recommendation";
        }

        String disease = diseaseName.toLowerCase().trim();

        switch (disease) {
            case "healthy":
                return "No Treatment Needed";

            case "sheath blight":
                return "Copper-Based Fungicide";

            case "bacterial leaf blight":
                return "Streptomycin Sulfate";

            case "brown spot":
                return "Mancozeb or Carbendazim Fungicide";

            case "tungro":
                return "Insecticide for Vector Control";

            case "leaf blast":
                return "Tricyclazole or Isoprothiolane Fungicide";

            default:
                return "Treatment Recommendation";
        }
    }

    /**
     * Save treatment to history using EXISTING index (updates, not creates)
     */
    private void saveTreatmentToHistoryWithIndex(int treatmentIndex) {
        if (diseaseName == null) return;

        // Save to BOTH SharedPreferences to keep them in sync
        SharedPreferences treatmentPrefs = getTreatmentPrefs();
        SharedPreferences historyPrefs = getHistoryPrefs();

        // Save to treatment_history
        SharedPreferences.Editor treatmentEditor = treatmentPrefs.edit();
        treatmentEditor.putString("disease_name_" + treatmentIndex, diseaseName);
        treatmentEditor.putString("severity_" + treatmentIndex, severity != null ? severity : "Unknown");
        treatmentEditor.putString("damage_percentage_" + treatmentIndex, damagePercentage != null ? damagePercentage : "0");
        treatmentEditor.putString("treatment_text_" + treatmentIndex, treatmentText != null ? treatmentText : "");
        treatmentEditor.putLong("timestamp_" + treatmentIndex, System.currentTimeMillis());
        treatmentEditor.putInt("accuracy_" + treatmentIndex, accuracy);
        treatmentEditor.putString("paddy_location_" + treatmentIndex, selectedPaddy != null ? selectedPaddy : "Unknown Location");
        treatmentEditor.putString("status_" + treatmentIndex, "pending");  // Status: "pending" for Save Treatment

        // Update treatment_count if this is a new index
        int currentTreatmentCount = treatmentPrefs.getInt("treatment_count", 0);
        if (treatmentIndex > currentTreatmentCount) {
            treatmentEditor.putInt("treatment_count", treatmentIndex);
        }
        treatmentEditor.commit();

        // ALSO save to history_ to keep them in sync
        SharedPreferences.Editor historyEditor = historyPrefs.edit();
        historyEditor.putString("disease_name_" + treatmentIndex, diseaseName);
        historyEditor.putString("severity_" + treatmentIndex, severity != null ? severity : "Unknown");
        historyEditor.putString("damage_percentage_" + treatmentIndex, damagePercentage != null ? damagePercentage : "0");
        historyEditor.putString("treatment_text_" + treatmentIndex, treatmentText != null ? treatmentText : "");
        historyEditor.putLong("timestamp_" + treatmentIndex, System.currentTimeMillis());
        historyEditor.putInt("accuracy_" + treatmentIndex, accuracy);
        historyEditor.putString("paddy_location_" + treatmentIndex, selectedPaddy != null ? selectedPaddy : "Unknown Location");
        historyEditor.putString("status_" + treatmentIndex, "pending");  // Status: "pending" for Save Treatment

        // Update history_count if this is a new index
        int currentHistoryCount = historyPrefs.getInt("history_count", 0);
        if (treatmentIndex > currentHistoryCount) {
            historyEditor.putInt("history_count", treatmentIndex);
        }
        historyEditor.commit();

        Log.d("Treatment", "✅ Saved treatment with status 'pending' at index: " + treatmentIndex + " to BOTH SharedPreferences");
    }

    /**
     * @deprecated Use saveTreatmentToHistoryWithIndex() instead
     */
    private void saveTreatmentToHistory() {
        if (diseaseName == null) return;

        SharedPreferences prefs = getTreatmentPrefs();
        SharedPreferences.Editor editor = prefs.edit();

        // Get current treatment count
        int treatmentCount = prefs.getInt("treatment_count", 0);
        treatmentCount++;

        // Save treatment data with "pending" status (since this is "Save Treatment" button)
        editor.putString("disease_name_" + treatmentCount, diseaseName);
        editor.putString("severity_" + treatmentCount, severity != null ? severity : "Unknown");
        editor.putString("damage_percentage_" + treatmentCount, damagePercentage != null ? damagePercentage : "0");
        editor.putString("treatment_text_" + treatmentCount, treatmentText != null ? treatmentText : "");
        editor.putLong("timestamp_" + treatmentCount, System.currentTimeMillis());
        editor.putInt("accuracy_" + treatmentCount, accuracy);
        editor.putString("paddy_location_" + treatmentCount, selectedPaddy != null ? selectedPaddy : "Unknown Location");
        editor.putString("status_" + treatmentCount, "pending");  // 🆕 FIXED: "pending" for Save Treatment
        editor.putInt("treatment_count", treatmentCount);

        editor.apply();
    }

    private void saveToHistory() {
        if (diseaseName == null) return;

        SharedPreferences prefs = getHistoryPrefs();
        SharedPreferences.Editor editor = prefs.edit();

        // If coming from an existing history entry, update it instead of creating a new one
        int historyIndex = historyIndexFromHistory;
        if (historyIndex <= 0) {
            int historyCount = prefs.getInt("history_count", 0);
            historyIndex = historyCount + 1;
            editor.putInt("history_count", historyIndex);
        }

        // Save to history with archive status
        editor.putString("disease_name_" + historyIndex, diseaseName);
        editor.putString("severity_" + historyIndex, severity != null ? severity : "Unknown");
        editor.putString("damage_percentage_" + historyIndex, damagePercentage != null ? damagePercentage : "0");
        editor.putString("treatment_text_" + historyIndex, treatmentText != null ? treatmentText : "");
        editor.putLong("timestamp_" + historyIndex, System.currentTimeMillis());
        editor.putInt("accuracy_" + historyIndex, accuracy);
        editor.putString("paddy_location_" + historyIndex, selectedPaddy != null ? selectedPaddy : "Unknown Location");
        editor.putString("status_" + historyIndex, "archive");

        editor.apply();
    }

    private void saveToHistoryAsPending() {
        if (diseaseName == null) return;

        SharedPreferences prefs = getHistoryPrefs();
        SharedPreferences.Editor editor = prefs.edit();

        // If coming from an existing history entry, update it instead of creating a new one
        int historyIndex = historyIndexFromHistory;
        if (historyIndex <= 0) {
            int historyCount = prefs.getInt("history_count", 0);
            historyIndex = historyCount + 1;
            editor.putInt("history_count", historyIndex);
        }

        // Save to history with "pending" status (synced with treatment dashboard)
        editor.putString("disease_name_" + historyIndex, diseaseName);
        editor.putString("severity_" + historyIndex, severity != null ? severity : "Unknown");
        editor.putString("damage_percentage_" + historyIndex, damagePercentage != null ? damagePercentage : "0");
        editor.putString("treatment_text_" + historyIndex, treatmentText != null ? treatmentText : "");
        editor.putLong("timestamp_" + historyIndex, System.currentTimeMillis());
        editor.putInt("accuracy_" + historyIndex, accuracy);
        editor.putString("paddy_location_" + historyIndex, selectedPaddy != null ? selectedPaddy : "Unknown Location");
        editor.putString("status_" + historyIndex, "pending"); // Status is "pending" to sync with treatment dashboard

        editor.apply();
    }

    private void saveTreatmentToHistoryAsArchived() {
        if (diseaseName == null) return;

        SharedPreferences prefs = getTreatmentPrefs();
        SharedPreferences.Editor editor = prefs.edit();

        // Get current treatment count
        int treatmentCount = prefs.getInt("treatment_count", 0);
        treatmentCount++;

        // Save treatment data with archived status
        editor.putString("disease_name_" + treatmentCount, diseaseName);
        editor.putString("severity_" + treatmentCount, severity != null ? severity : "Unknown");
        editor.putString("damage_percentage_" + treatmentCount, damagePercentage != null ? damagePercentage : "0");
        editor.putString("treatment_text_" + treatmentCount, treatmentText != null ? treatmentText : "");
        editor.putLong("timestamp_" + treatmentCount, System.currentTimeMillis());
        editor.putInt("accuracy_" + treatmentCount, accuracy);
        editor.putString("paddy_location_" + treatmentCount, selectedPaddy != null ? selectedPaddy : "Unknown Location");
        editor.putString("status_" + treatmentCount, "archive"); // Status is "archive" for do it later
        editor.putInt("treatment_count", treatmentCount);

        editor.apply();
    }

    // ✅ Add duplicate prevention flag
    private boolean imageSavedPermanently = false;

    /**
     * Save treatment image (hybrid: local + Firebase sync)
     */
    private void saveImageForTreatment(int treatmentIndex) {
        // ✅ CRITICAL FIX: Prevent duplicate saves
        if (imageSavedPermanently) {
            Log.d("TreatmentArchive", "⚠️ Image already saved permanently, skipping duplicate save");
            return;
        }

        Bitmap bitmap = scannedImageBitmap;

        if (bitmap == null) {
            Log.w("TreatmentArchive", "No image bitmap available to save for index " + treatmentIndex);
            Log.w("TreatmentArchive", "This likely means the bitmap was not cached in Nav_Camera before navigation");
            Toast.makeText(this, "Warning: Image not available for Firebase upload", Toast.LENGTH_SHORT).show();
            return;
        }

        // ✅ Set flag immediately to prevent duplicate calls
        imageSavedPermanently = true;

        Log.d("TreatmentArchive", "Starting image save for treatment index: " + treatmentIndex);
        Log.d("TreatmentArchive", "Bitmap dimensions: " + bitmap.getWidth() + "x" + bitmap.getHeight());

        // Compress bitmap to reduce size (max 1024x1024)
        bitmap = ImageHelper.compressBitmap(bitmap, 1024, 1024);

        if (bitmap != null) {
            Log.d("TreatmentArchive", "Compressed bitmap dimensions: " + bitmap.getWidth() + "x" + bitmap.getHeight());
        }

        // Save using ImageSyncManager (handles local + Firebase)
        ImageSyncManager syncManager = ImageSyncManager.getInstance(this);

        // Get temp file path for cleanup
        final String tempImagePath = getIntent().getStringExtra("tempImagePath");

        syncManager.saveImage(bitmap, diseaseName, severity, treatmentIndex,
                new ImageSyncManager.SaveCallback() {
                    @Override
                    public void onSuccess(String localPath) {
                        Log.d("TreatmentArchive", "✅ Image saved successfully at: " + localPath);
                        Log.d("TreatmentArchive", "Firebase upload will be attempted if network is available");

                        // ✅ Clean up temp file after successful save
                        if (tempImagePath != null && !tempImagePath.isEmpty()) {
                            File tempFile = new File(tempImagePath);
                            if (tempFile.exists()) {
                                boolean deleted = tempFile.delete();
                                Log.d("TreatmentArchive", deleted ? "✅ Temp file deleted" : "⚠️ Could not delete temp file");
                            }
                        }

                        // Flag already set to true before this callback
                        // ✅ Image saved - done (no navigation for this method, used by "Do It Later")
                    }

                    @Override
                    public void onError(String error) {
                        Log.e("TreatmentArchive", "❌ Image save error: " + error);

                        // ✅ Reset flag on error so user can retry
                        imageSavedPermanently = false;

                        // ✅ FIX: Show Toast on UI thread
                        runOnUiThread(() -> {
                            Toast.makeText(Treatment.this, "Failed to save image: " + error, Toast.LENGTH_SHORT).show();
                        });
                    }
                });
    }
    
    /**
     * Continue saving to Room and Firestore, then navigate after image is saved
     * ✅ CRITICAL: Must be called from UI thread (or wrap UI operations in runOnUiThread)
     */
    private void continueAfterImageSave(int treatmentIndex, String localImagePath) {
        // ✅ Save to Room Database (will also update SharedPreferences for consistency)
        // Pass the local image path directly to avoid race conditions
        saveTreatmentScanToRoom(treatmentIndex, localImagePath, () -> {
            // 🆕 Save to Firestore with location (status: "pending")
            // This will either update existing scan OR create new "pending" scan
            saveTreatmentToFirestore(treatmentIndex, "pending");

            // Trigger background sync for cross-device availability
            try {
                com.example.ricecue.sync.SyncScheduler.runOneTimeScanSync(Treatment.this);
            } catch (Exception ignored) {}

            // ✅ CRITICAL FIX: Navigate ONLY AFTER Room + SharedPreferences are updated
            runOnUiThread(() -> {
                Toast.makeText(Treatment.this, "Treatment saved!", Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(Treatment.this, Dashb_Treatment.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                intent.putExtra("show_completed_tab", false);
                intent.putExtra("reload_data", true);
                startActivity(intent);
                finish();
            });
        });
    }
    
    /**
     * Helper method to find saved image path from various sources
     */
    private String findSavedImagePath(int treatmentIndex) {
        try {
            // Check ImageMetadata first
            com.example.ricecue.database.AppDatabase db = com.example.ricecue.database.AppDatabase.getInstance(this);
            com.example.ricecue.database.ImageMetadata metadata = db.imageDao().getByHistoryIndex(treatmentIndex);
            if (metadata != null && metadata.localPath != null) {
                java.io.File metaFile = new java.io.File(metadata.localPath);
                if (metaFile.exists()) {
                    Log.d("Treatment", "✅ Found image path from ImageMetadata: " + metadata.localPath);
                    return metadata.localPath;
                }
            }
            
            // Check local files directory
            java.io.File imagesDir = new java.io.File(getFilesDir(), "rice_scans");
            if (imagesDir.exists()) {
                java.io.File[] imageFiles = imagesDir.listFiles((dir, name) ->
                    name.startsWith("scan_" + treatmentIndex + "_") && name.endsWith(".jpg")
                );
                if (imageFiles != null && imageFiles.length > 0 && imageFiles[0].exists()) {
                    Log.d("Treatment", "✅ Found image path from file system: " + imageFiles[0].getAbsolutePath());
                    return imageFiles[0].getAbsolutePath();
                }
            }
            
            Log.w("Treatment", "⚠️ Could not find saved image path for index: " + treatmentIndex);
            return null;
        } catch (Exception e) {
            Log.e("Treatment", "⚠️ Error finding saved image path: " + e.getMessage());
            return null;
        }
    }
    
    /**
     * Save image and then navigate (ensures image is saved before navigation)
     */
    private void saveImageForTreatmentAndNavigate(int treatmentIndex) {
        if (imageSavedPermanently) {
            Log.d("TreatmentArchive", "⚠️ Image already saved permanently, continuing with navigation");
            String savedPath = findSavedImagePath(treatmentIndex);
            continueAfterImageSave(treatmentIndex, savedPath);
            return;
        }

        // ✅ CRITICAL: Get fresh bitmap reference
        Bitmap bitmap = scannedImageBitmap;

        Log.d("TreatmentArchive", "════════════════════════════════");
        Log.d("TreatmentArchive", "🖼️ saveImageForTreatmentAndNavigate() - Index: " + treatmentIndex);
        Log.d("TreatmentArchive", "   scannedImageBitmap: " + (bitmap != null ? "NOT NULL" : "NULL"));
        if (bitmap != null) {
            Log.d("TreatmentArchive", "   Bitmap isRecycled: " + bitmap.isRecycled());
            Log.d("TreatmentArchive", "   Bitmap dimensions: " + bitmap.getWidth() + "x" + bitmap.getHeight());
        }

        // ✅ TRIPLE RECOVERY MECHANISM
        if (bitmap == null || bitmap.isRecycled()) {
            Log.e("TreatmentArchive", "❌ Bitmap is NULL or RECYCLED! Attempting recovery...");

            // Recovery 1: Temp file
            String tempImagePath = getIntent().getStringExtra("tempImagePath");
            if (tempImagePath != null && !tempImagePath.isEmpty()) {
                File tempFile = new File(tempImagePath);
                if (tempFile.exists()) {
                    bitmap = ImageHelper.getBitmapFromPath(tempImagePath);
                    if (bitmap != null && !bitmap.isRecycled()) {
                        scannedImageBitmap = bitmap;
                        Log.d("TreatmentArchive", "✅ Recovered from temp file!");
                    }
                }
            }

            // Recovery 2: ImageCache
            if (bitmap == null || bitmap.isRecycled()) {
                bitmap = ImageCache.getCurrentScan();
                if (bitmap != null && !bitmap.isRecycled()) {
                    scannedImageBitmap = bitmap;
                    Log.d("TreatmentArchive", "✅ Recovered from ImageCache!");
                }
            }

            // Recovery 3: Existing saved file (if user reopened Treatment)
            if (bitmap == null || bitmap.isRecycled()) {
                ImageSyncManager syncManager = ImageSyncManager.getInstance(this);
                // Check if image was already saved in previous attempt
                syncManager.getImageUrl(treatmentIndex, new ImageSyncManager.ImageUrlCallback() {
                    @Override
                    public void onFirebaseUrl(String url) {
                        Log.d("TreatmentArchive", "✅ Image already exists in Firebase, continuing");
                        imageSavedPermanently = true;
                        continueAfterImageSave(treatmentIndex, null);
                    }

                    @Override
                    public void onLocalPath(String path) {
                        Log.d("TreatmentArchive", "✅ Image already exists locally, continuing");
                        imageSavedPermanently = true;
                        continueAfterImageSave(treatmentIndex, path);
                    }

                    @Override
                    public void onError(String error) {
                        // No existing image and can't recover bitmap
                        Log.e("TreatmentArchive", "❌ FATAL: No bitmap and no existing image!");
                        runOnUiThread(() -> {
                            Toast.makeText(Treatment.this,
                                    "Cannot save image - please take a new scan",
                                    Toast.LENGTH_LONG).show();
                        });
                        // Continue without image (better than blocking user)
                        continueAfterImageSave(treatmentIndex, null);
                    }
                });
                return; // Exit early, callbacks will handle continuation
            }
        }

        // ✅ Final validation before save
        if (bitmap == null || bitmap.isRecycled()) {
            Log.e("TreatmentArchive", "❌ FATAL: All recovery attempts failed!");
            runOnUiThread(() -> {
                Toast.makeText(this, "Image cannot be saved - will save data without image",
                        Toast.LENGTH_LONG).show();
            });
            continueAfterImageSave(treatmentIndex, null);
            return;
        }

        // ✅ VALID BITMAP - Proceed with save
        imageSavedPermanently = true;
        Log.d("TreatmentArchive", "✅ Valid bitmap found, starting save...");
        Log.d("TreatmentArchive", "   Original dimensions: " + bitmap.getWidth() + "x" + bitmap.getHeight());

        // Compress bitmap
        final Bitmap compressedBitmap = ImageHelper.compressBitmap(bitmap, 1024, 1024);

        if (compressedBitmap != null) {
            Log.d("TreatmentArchive", "   Compressed dimensions: " +
                    compressedBitmap.getWidth() + "x" + compressedBitmap.getHeight());
        }

        // ✅ CRITICAL: Save synchronously with timeout
        final String tempImagePath = getIntent().getStringExtra("tempImagePath");
        ImageSyncManager syncManager = ImageSyncManager.getInstance(this);

        // ✅ NEW: Add loading indicator
        runOnUiThread(() -> {
            // Show progress to user
            btSaveTreatment.setEnabled(false);
            btSaveTreatment.setAlpha(0.5f);
            Toast.makeText(this, "Saving image, please wait...", Toast.LENGTH_SHORT).show();
        });

        syncManager.saveImage(compressedBitmap, diseaseName, severity, treatmentIndex,
                new ImageSyncManager.SaveCallback() {
                    @Override
                    public void onSuccess(String localPath) {
                        Log.e("TreatmentArchive", "════════════════════════════════");
                        Log.e("TreatmentArchive", "✅✅✅ IMAGE SAVED SUCCESSFULLY! ✅✅✅");
                        Log.e("TreatmentArchive", "   Local path: " + localPath);
                        Log.e("TreatmentArchive", "   Index: " + treatmentIndex);
                        Log.e("TreatmentArchive", "════════════════════════════════");

                        // Verify file exists
                        File savedFile = new File(localPath);
                        if (!savedFile.exists()) {
                            Log.e("TreatmentArchive", "❌ ERROR: File does not exist after save!");
                        } else {
                            Log.d("TreatmentArchive", "   File size: " + savedFile.length() + " bytes");
                        }

                        // Clean up temp file
                        if (tempImagePath != null && !tempImagePath.isEmpty()) {
                            File tempFile = new File(tempImagePath);
                            if (tempFile.exists()) {
                                boolean deleted = tempFile.delete();
                                Log.d("TreatmentArchive", deleted ?
                                        "✅ Temp file deleted" : "⚠️ Could not delete temp file");
                            }
                        }

                        // ✅ Continue with Room/Firestore save and navigation
                        continueAfterImageSave(treatmentIndex, localPath);
                    }

                    @Override
                    public void onError(String error) {
                        Log.e("TreatmentArchive", "════════════════════════════════");
                        Log.e("TreatmentArchive", "❌❌❌ IMAGE SAVE FAILED! ❌❌❌");
                        Log.e("TreatmentArchive", "   Index: " + treatmentIndex);
                        Log.e("TreatmentArchive", "   Error: " + error);
                        Log.e("TreatmentArchive", "════════════════════════════════");

                        imageSavedPermanently = false; // Allow retry

                        runOnUiThread(() -> {
                            btSaveTreatment.setEnabled(true);
                            btSaveTreatment.setAlpha(1.0f);
                            Toast.makeText(Treatment.this,
                                    "Image save failed: " + error + ". Saving data without image...",
                                    Toast.LENGTH_LONG).show();
                        });

                        // Continue anyway (data is more important than image)
                        continueAfterImageSave(treatmentIndex, null);
                    }
                });

        Log.d("TreatmentArchive", "🔄 ImageSyncManager.saveImage() call initiated");
        Log.d("TreatmentArchive", "════════════════════════════════");
    }

    private SharedPreferences getHistoryPrefs() {
        String userId = getCurrentUserId();
        return getSharedPreferences("history_" + userId, MODE_PRIVATE);
    }

    private SharedPreferences getTreatmentPrefs() {
        String userId = getCurrentUserId();
        return getSharedPreferences("treatment_history_" + userId, MODE_PRIVATE);
    }

    private String getCurrentUserId() {
        // Prefer mapped Firestore userId stored in RiceCuePrefs
        SharedPreferences prefs = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);
        String userId = prefs.getString("userId", null);
        if (userId != null && !userId.isEmpty()) {
            return userId;
        }
        // Fallback to Firebase Auth UID
        if (currentUser != null) {
            return currentUser.getUid();
        }
        // Last resort: anonymous
        String androidId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
        return "anonymous_" + (androidId != null ? androidId : "unknown");
    }

    /**
     * Save treatment scan to Firestore with location
     * This will either create a new scan OR update existing scan status
     */
    private void saveTreatmentToFirestore(int treatmentIndex, String status) {
        Log.d("Treatment", "=== Saving treatment to Firestore ===");
        Log.d("Treatment", "Treatment index: " + treatmentIndex + ", Status: " + status);

        // 🔍 Check if scan already exists (from Result.java "Start Treatment")
        // First check for "pending" status, then check for any status with same index
        FirestoreScanManager firestoreManager = new FirestoreScanManager(this);

        // Check for existing "pending" scan first
        firestoreManager.findScanByIndex(treatmentIndex, "pending", new FirestoreScanManager.FindScanCallback() {
            @Override
            public void onScanFound(String existingScanId) {
                if (existingScanId != null) {
                    // ✅ Found existing "pending" scan - UPDATE STATUS to "treated"
                    Log.d("Treatment", "🔄 Found existing pending scan, updating status: " + existingScanId);
                    firestoreManager.updateScanStatus(existingScanId, status, new FirestoreScanManager.SaveCallback() {
                        @Override
                        public void onSuccess(String scanId) {
                            Log.d("Treatment", "✅ Scan status updated: " + scanId + " -> " + status);
                            runOnUiThread(() -> {
                                Toast.makeText(Treatment.this, "Treatment status updated", Toast.LENGTH_SHORT).show();
                            });
                        }

                        @Override
                        public void onError(String error) {
                            Log.e("Treatment", "❌ Failed to update scan status: " + error);
                        }
                    });
                } else {
                    // No "pending" scan found, check for any existing scan with same index
                    checkForAnyExistingScan(treatmentIndex, status);
                }
            }
        });
    }

    /**
     * Check for any existing scan with same index (any status)
     */
    private void checkForAnyExistingScan(int treatmentIndex, String status) {
        FirestoreScanManager firestoreManager = new FirestoreScanManager(this);

        // Try to find any scan with this index (any status)
        // We'll use a broader query by checking multiple statuses
        String[] statusesToCheck = {"archive", "treated", "pending"};
        checkScanWithMultipleStatuses(treatmentIndex, status, statusesToCheck, 0);
    }

    /**
     * Recursively check multiple statuses to find existing scan
     */
    private void checkScanWithMultipleStatuses(int treatmentIndex, String newStatus, String[] statusesToCheck, int currentIndex) {
        if (currentIndex >= statusesToCheck.length) {
            // No existing scan found with any status - CREATE NEW SCAN
            Log.d("Treatment", "🆕 No existing scan found with any status, creating new scan");
            createNewScanWithLocation(treatmentIndex, newStatus);
            return;
        }

        String statusToCheck = statusesToCheck[currentIndex];
        FirestoreScanManager firestoreManager = new FirestoreScanManager(this);

        firestoreManager.findScanByIndex(treatmentIndex, statusToCheck, new FirestoreScanManager.FindScanCallback() {
            @Override
            public void onScanFound(String existingScanId) {
                if (existingScanId != null) {
                    // ✅ Found existing scan - UPDATE STATUS
                    Log.d("Treatment", "🔄 Found existing " + statusToCheck + " scan, updating status: " + existingScanId);
                    firestoreManager.updateScanStatus(existingScanId, newStatus, new FirestoreScanManager.SaveCallback() {
                        @Override
                        public void onSuccess(String scanId) {
                            Log.d("Treatment", "✅ Scan status updated: " + scanId + " -> " + newStatus);
                            runOnUiThread(() -> {
                                Toast.makeText(Treatment.this, "Treatment status updated", Toast.LENGTH_SHORT).show();
                            });
                        }

                        @Override
                        public void onError(String error) {
                            Log.e("Treatment", "❌ Failed to update scan status: " + error);
                        }
                    });
                } else {
                    // Try next status
                    checkScanWithMultipleStatuses(treatmentIndex, newStatus, statusesToCheck, currentIndex + 1);
                }
            }
        });
    }

    /**
     * Create new scan with location (when no existing scan found)
     */
    private void createNewScanWithLocation(int treatmentIndex, String status) {
        // First try cached location (from Nav_Camera)
        Location cachedLocation = LocationCache.getCachedLocation(this);

        if (cachedLocation != null) {
            Log.d("Treatment", "✅ Using cached GPS location (age: " + LocationCache.getCacheAge(this) + " seconds)");
            createNewScanWithGPS(
                    treatmentIndex,
                    cachedLocation.getLatitude(),
                    cachedLocation.getLongitude(),
                    cachedLocation.getAccuracy(),
                    true,
                    status
            );
        } else {
            // No cached location, try to get fresh location
            Log.d("Treatment", "No cached location, requesting fresh GPS...");
            CustomLocationManager locationManager = new CustomLocationManager(this);

            if (locationManager.hasLocationPermission() && locationManager.isLocationServicesEnabled()) {
                locationManager.getCurrentLocation(new CustomLocationManager.LocationCallback() {
                    @Override
                    public void onLocationReceived(Location location) {
                        Log.d("Treatment", "✅ Fresh GPS location received");
                        // Cache for future use
                        LocationCache.cacheLocation(Treatment.this, location);

                        createNewScanWithGPS(
                                treatmentIndex,
                                location.getLatitude(),
                                location.getLongitude(),
                                location.getAccuracy(),
                                true,
                                status
                        );
                    }

                    @Override
                    public void onLocationError(String error) {
                        Log.w("Treatment", "⚠️ GPS unavailable: " + error + ", using registered address");
                        // Use registered address (GPS coordinates will be null)
                        createNewScanWithGPS(treatmentIndex, null, null, null, false, status);
                    }
                });
            } else {
                // No GPS permission or disabled, use registered address
                Log.d("Treatment", "GPS not available, using registered address");
                createNewScanWithGPS(treatmentIndex, null, null, null, false, status);
            }
        }
    }

    /**
     * Create new scan in Firestore with GPS coordinates or registered address
     */
    private void createNewScanWithGPS(
            int treatmentIndex,
            Double latitude,
            Double longitude,
            Float gpsAccuracy,
            boolean locationEnabled,
            String status
    ) {
        Log.d("Treatment", "=== Creating new scan in Firestore ===");
        Log.d("Treatment", "GPS: " + (latitude != null ? latitude + ", " + longitude : "Using registered address"));

        // Get Firebase image URL from SharedPreferences (saved after upload)
        // Look in both RiceCue (old) and user-specific history (new) SharedPreferences
        SharedPreferences riceCuePrefs = getSharedPreferences("RiceCue", MODE_PRIVATE);
        String firebaseImageUrl = riceCuePrefs.getString("firebase_image_url_" + treatmentIndex, null);

        // If not found in RiceCue, check user-specific history SharedPreferences
        if (firebaseImageUrl == null || firebaseImageUrl.isEmpty()) {
            SharedPreferences historyPrefs = getHistoryPrefs();
            firebaseImageUrl = historyPrefs.getString("firebase_image_url_" + treatmentIndex, null);
        }

        Log.d("Treatment", "Firebase image URL: " + (firebaseImageUrl != null ? firebaseImageUrl : "Not uploaded yet"));

        // Get treatment text
        String treatment = treatmentText != null ? treatmentText : getDiseaseSpecificTreatmentText(diseaseName);

        // Create new scan in Firestore
        FirestoreScanManager firestoreManager = new FirestoreScanManager(this);
        firestoreManager.saveScanToFirestore(
                treatmentIndex,
                diseaseName,
                severity,
                treatment,
                selectedPaddy,
                latitude,
                longitude,
                gpsAccuracy,
                locationEnabled,
                System.currentTimeMillis(),
                accuracy,
                damagePercentage,
                status,
                firebaseImageUrl,
                new FirestoreScanManager.SaveCallback() {
                    @Override
                    public void onSuccess(String scanId) {
                        Log.d("Treatment", "✅ Treatment saved to Firestore: " + scanId);
                        runOnUiThread(() -> {
                            Toast.makeText(Treatment.this, "Treatment synced to cloud", Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onError(String error) {
                        Log.e("Treatment", "❌ Firestore save failed: " + error);
                        // Continue anyway - data is saved locally
                    }
                }
        );
    }

    /**
     * Save treatment scan to Room Database (Option 1: Room-first architecture)
     * ✅ CRITICAL: Image is already saved by saveImageForTreatmentAndNavigate(), so we link it here
     */
    private void saveTreatmentScanToRoom(int treatmentIndex, String knownLocalPath) {
        // Backwards-compat wrapper (no-op onComplete)
        saveTreatmentScanToRoom(treatmentIndex, knownLocalPath, null);
    }

    // New variant with completion callback to avoid race conditions with navigation
    private void saveTreatmentScanToRoom(int treatmentIndex, String knownLocalPath, Runnable onComplete) {
        Log.d("Treatment", "=== Saving treatment scan to Room Database ===");
        Log.d("Treatment", "⚠️ NOTE: Image should already be saved, linking existing image to ScanRecord");
        Log.d("Treatment", "   Known local path: " + (knownLocalPath != null ? knownLocalPath : "NULL"));
        
        com.example.ricecue.database.ScanRecord scanRecord = new com.example.ricecue.database.ScanRecord();
        scanRecord.diseaseName = diseaseName;
        scanRecord.severity = severity != null ? severity : "Unknown";
        scanRecord.treatment = treatmentText != null ? treatmentText : getDiseaseSpecificTreatmentText(diseaseName);
        scanRecord.location = selectedPaddy != null ? selectedPaddy : "Unknown Location";
        scanRecord.datescanned = System.currentTimeMillis();
        scanRecord.confidenceLevel = accuracy;
        scanRecord.damagePercentage = damagePercentage != null ? damagePercentage : "0";
        scanRecord.status = "pending";
        scanRecord.historyIndex = treatmentIndex;
        scanRecord.syncedToFirestore = false;  // Will be marked true after Firestore sync
        
        // ✅ CRITICAL FIX: Image was already saved by saveImageForTreatmentAndNavigate()
        // So we need to link the existing ImageMetadata to this ScanRecord instead of saving again
        // Check if image metadata exists and link it
        com.example.ricecue.database.AppDatabase db = com.example.ricecue.database.AppDatabase.getInstance(this);
        java.util.concurrent.Executor executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        executor.execute(() -> {
            try {
                // ✅ PRIORITY 1: Use the known local path if provided (most reliable)
                if (knownLocalPath != null && !knownLocalPath.isEmpty()) {
                    java.io.File knownFile = new java.io.File(knownLocalPath);
                    if (knownFile.exists()) {
                        scanRecord.localImagePath = knownLocalPath;
                        Log.d("Treatment", "✅ Using provided local path: " + knownLocalPath);
                    } else {
                        Log.w("Treatment", "⚠️ Provided local path does not exist: " + knownLocalPath);
                    }
                }
                
                // ✅ PRIORITY 2: If no known path, check ImageMetadata
                if (scanRecord.localImagePath == null || scanRecord.localImagePath.isEmpty()) {
                    com.example.ricecue.database.ImageMetadata existingImage = db.imageDao().getByHistoryIndex(treatmentIndex);
                    if (existingImage != null && existingImage.localPath != null) {
                        java.io.File metaFile = new java.io.File(existingImage.localPath);
                        if (metaFile.exists()) {
                            scanRecord.localImagePath = existingImage.localPath;
                            if (existingImage.firebaseUrl != null) {
                                scanRecord.firebaseImageUrl = existingImage.firebaseUrl;
                            }
                            Log.d("Treatment", "✅ Found existing image metadata, linking to ScanRecord");
                            Log.d("Treatment", "   localImagePath: " + existingImage.localPath);
                        } else {
                            Log.w("Treatment", "⚠️ ImageMetadata.localPath exists but file not found: " + existingImage.localPath);
                        }
                    }
                }
                
                // ✅ PRIORITY 3: Fallback - scan directory for matching files
                if (scanRecord.localImagePath == null || scanRecord.localImagePath.isEmpty()) {
                    java.io.File imagesDir = new java.io.File(getFilesDir(), "rice_scans");
                    if (imagesDir.exists()) {
                        java.io.File[] imageFiles = imagesDir.listFiles((dir, name) ->
                            name.startsWith("scan_" + treatmentIndex + "_") && name.endsWith(".jpg")
                        );
                        if (imageFiles != null && imageFiles.length > 0 && imageFiles[0].exists()) {
                            scanRecord.localImagePath = imageFiles[0].getAbsolutePath();
                            Log.d("Treatment", "✅ Found existing local image file, linking to ScanRecord: " + scanRecord.localImagePath);
                        } else {
                            Log.w("Treatment", "⚠️ No image files found in directory for index: " + treatmentIndex);
                        }
                    } else {
                        Log.w("Treatment", "⚠️ Images directory does not exist");
                    }
                }
                
                // Log final result
                if (scanRecord.localImagePath != null && !scanRecord.localImagePath.isEmpty()) {
                    Log.d("Treatment", "✅✅✅ Image path linked successfully: " + scanRecord.localImagePath);
                } else {
                    Log.e("Treatment", "❌❌❌ NO IMAGE PATH FOUND! Scan will be saved without image path.");
                }
            } catch (Exception e) {
                Log.e("Treatment", "⚠️ Error checking for existing image: " + e.getMessage(), e);
            }
            
            // Save using ScanRecordManager (will populate farmer data from Firestore)
            // ✅ Do NOT pass bitmap - image is already saved, just link the path
            com.example.ricecue.database.ScanRecordManager manager = 
                com.example.ricecue.database.ScanRecordManager.getInstance(Treatment.this);
            manager.saveScanRecord(scanRecord, null, new com.example.ricecue.database.ScanRecordManager.SaveCallback() {
                @Override
                public void onSuccess(com.example.ricecue.database.ScanRecord record) {
                    Log.d("Treatment", "✅ Treatment scan saved to Room database successfully");
                    Log.d("Treatment", "   localImagePath: " + (record.localImagePath != null ? record.localImagePath : "NULL"));
                    Log.d("Treatment", "   firebaseImageUrl: " + (record.firebaseImageUrl != null ? "EXISTS" : "NULL"));
                    
                    // ✅ CRITICAL: If localImagePath was set, update SharedPreferences
                    if (record.localImagePath != null && !record.localImagePath.isEmpty()) {
                        String userId = getCurrentUserId();
                        SharedPreferences historyPrefs = getSharedPreferences("history_" + userId, MODE_PRIVATE);
                        SharedPreferences treatmentPrefs = getSharedPreferences("treatment_history_" + userId, MODE_PRIVATE);
                        historyPrefs.edit().putString("local_image_path_" + treatmentIndex, record.localImagePath).commit();
                        treatmentPrefs.edit().putString("local_image_path_" + treatmentIndex, record.localImagePath).commit();
                        Log.d("Treatment", "✅ SharedPreferences updated with local_image_path");
                    }

                    // Signal completion so caller can navigate only after SP/Room are updated
                    if (onComplete != null) {
                        onComplete.run();
                    }
                }
                
                @Override
                public void onError(String error) {
                    Log.e("Treatment", "❌ Error saving treatment scan to Room: " + error);
                    if (onComplete != null) {
                        onComplete.run();
                    }
                }
            });
        });
    }
    
    /**
     * Get disease-specific treatment text
     */
    private String getDiseaseSpecificTreatmentText(String diseaseName) {
        if (diseaseName == null) {
            return "No treatment information available";
        }

        String disease = diseaseName.toLowerCase().trim();
        String severity = this.severity != null ? this.severity.toLowerCase().trim() : "mild";

        // Get Tagalog treatments based on disease and severity
        String[] treatments = getTagalogTreatments(disease, severity);

        if (treatments != null && treatments.length >= 4) {
            // Format: First treatment as main recommendation, rest as additional treatments
            StringBuilder treatmentText = new StringBuilder();
            treatmentText.append(treatments[0]); // First treatment (main recommendation)
            treatmentText.append("\n\n");
            treatmentText.append("Additional Treatments:\n");
            treatmentText.append("• ").append(treatments[1]).append("\n");
            treatmentText.append("• ").append(treatments[2]).append("\n");
            treatmentText.append("• ").append(treatments[3]);
            return treatmentText.toString();
        }

        // Fallback for unknown diseases
        return "Treatment information not available. Please consult with an agricultural expert.";
    }

    private String[] getTagalogTreatments(String diseaseName, String severity) {
        if (diseaseName == null || severity == null) {
            return null;
        }

        String diseaseKey = diseaseName.toLowerCase().trim();
        String severityKey = severity.toLowerCase().trim();

        // ✅ DEBUG: Log what we're trying to match
        Log.d("Treatment", "════════════════════════════════");
        Log.d("Treatment", "getTagalogTreatments called:");
        Log.d("Treatment", "  Disease: '" + diseaseName + "' → '" + diseaseKey + "'");
        Log.d("Treatment", "  Severity: '" + severity + "' → '" + severityKey + "'");
        Log.d("Treatment", "════════════════════════════════");

        // BACTERIAL LEAF BLIGHT (BLB)
        if (diseaseKey.contains("bacterial") && diseaseKey.contains("blight")) {
            Log.d("Treatment", "✅ Matched BACTERIAL LEAF BLIGHT! Severity: " + severityKey);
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
            Log.d("Treatment", "✅ Matched BROWN SPOT! Severity: " + severityKey);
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

        // LEAF BLAST
        if (diseaseKey.contains("leaf") && diseaseKey.contains("blast")) {
            Log.d("Treatment", "✅ Matched LEAF BLAST! Severity: " + severityKey);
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
            Log.d("Treatment", "✅ Matched SHEATH BLIGHT! Severity: " + severityKey);
            if (severityKey.equals("mild")) {
                return new String[] {
                        "Magtanim nang may pagitan (25×25 cm) para makahinga ang halaman.",
                        "Maglagay ng Trichoderma sa ugat (10 g/m²) sa paglipat-tanim.",
                        "I-spray ng 2% silicon solution (mula sa rice hull ash extract).",
                        "Patuyuin ang palayan kada 7–10 araw."
                };
            } else if (severityKey.equals("moderate")) {
                return new String[] {
                        "I-spray ng Trichoderma + Bacillus kada 7 araw, 3 beses.",
                        "Maglagay ng potash (K₂O 40–60 kg/ha) minsan sa gitnang bahagi ng paglaki.",
                        "Bawasan ang nitrogen fertilizer.",
                        "Magpatuyo ng lupa paminsan-minsan."
                };
            } else if (severityKey.equals("severe")) {
                return new String[] {
                        "I-spray ng Trichoderma at neem extract salitan kada 7 araw.",
                        "Putulin at sunugin ang matinding apektado.",
                        "Gumamit ng resistant varieties (IR72, TKM6).",
                        "Bago itanim, seed treatment gamit Trichoderma (10 g/kg binhi)."
                };
            }
        }

        // TUNGRO DISEASE
        if (diseaseKey.contains("tungro")) {
            Log.d("Treatment", "✅ Matched TUNGRO! Severity: " + severityKey);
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
        Log.w("Treatment", "⚠️ No matching disease found! Using default treatments.");
        Log.w("Treatment", "Disease key was: '" + diseaseKey + "'");
        Log.w("Treatment", "Severity key was: '" + severityKey + "'");
        return new String[] {
                "Kumonsulta sa lokal na agricultural extension officer para sa tamang gamot.",
                "Bantayan araw-araw ang apektadong lugar at itala ang mga pagbabago.",
                "Panatilihing malinis ang palayan at ayusin ang tubig.",
                "Gumamit ng resistant varieties sa susunod na pagtatanim."
        };
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        // ✅ Clean up temp file if user left without saving
        String tempImagePath = getIntent().getStringExtra("tempImagePath");
        if (tempImagePath != null && !imageSavedPermanently) {
            File tempFile = new File(tempImagePath);
            if (tempFile.exists()) {
                boolean deleted = tempFile.delete();
                Log.d("TreatmentArchive", deleted ?
                        "✅ Cleaned up unsaved temp file" :
                        "⚠️ Could not delete unsaved temp file");
            }
        }

        // Clear bitmap cache when leaving Treatment activity
        if (isFinishing()) {
            ImageCache.clearCurrentScan();
            Log.d("TreatmentArchive", "Bitmap cache cleared on activity finish");
        }
    }
}