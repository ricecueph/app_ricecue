package com.example.ricecue;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.text.LineBreaker;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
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
import com.example.ricecue.database.ScanRecord;
import com.example.ricecue.database.ScanRecordManager;
import com.example.ricecue.firebase.FirestoreScanManager;

import android.location.Location;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class Result extends AppCompatActivity {

    // UI Components
    private TextView backButton;
    private TextView diseaseTitle;
    private TextView subtitle;
    private TextView dateTime;
    private TextView severityLevel;
    private TextView fieldLocation;
    private LinearLayout severityContainer;
    private Button btDoItLater;
    private Button btStartTreatment;
    private android.widget.ImageView plantImage;

    // Disease information TextViews
    private TextView tvAboutDisease;
    private TextView tvCauseDescription;
    private LinearLayout causeListContainer;

    // Data variables
    private String diseaseName;
    private String severity;
    private String damagePercentage;
    private int accuracy;
    private String selectedPaddy;
    private boolean isFromHistory;
    private long historicalTimestamp;
    private int historyIndexFromHistory = -1;

    // Image data for hybrid storage
    private String tempImagePath;
    private boolean imageSavedPermanently = false;
    private Bitmap scannedImageBitmap;

    // Auth
    private FirebaseAuth mAuth;
    private FirebaseUser currentUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_result);

        android.view.Window window = getWindow();
        window.setStatusBarColor(android.graphics.Color.parseColor("#136232"));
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

        // Get data from intent
        retrieveIntentData();

        // Load image from temp file path
        tempImagePath = getIntent().getStringExtra("tempImagePath");

        Log.d("ResultArchive", "════════════════════════════════");
        Log.d("ResultArchive", "Result onCreate - Loading scanned image");
        Log.d("ResultArchive", "tempImagePath from intent: " + tempImagePath);
        Log.d("ResultArchive", "isFromHistory: " + isFromHistory);
        Log.d("ResultArchive", "historyIndexFromHistory: " + historyIndexFromHistory);

        if (tempImagePath != null && !tempImagePath.isEmpty()) {
            scannedImageBitmap = ImageHelper.getBitmapFromPath(tempImagePath);

            if (scannedImageBitmap != null) {
                Log.d("ResultArchive", "✅ Image loaded from temp file");
                Log.d("ResultArchive", "Bitmap dimensions: " + scannedImageBitmap.getWidth() + "x" + scannedImageBitmap.getHeight());
                Log.d("ResultArchive", "Bitmap recycled: " + scannedImageBitmap.isRecycled());
            } else {
                Log.e("ResultArchive", "❌ Failed to load bitmap from temp file: " + tempImagePath);
            }
        } else {
            // Fallback to ImageCache
            scannedImageBitmap = ImageCache.getCurrentScan();
            Log.d("ResultArchive", "Using ImageCache fallback");

            if (scannedImageBitmap != null) {
                Log.d("ResultArchive", "Bitmap from cache: AVAILABLE");
                Log.d("ResultArchive", "Bitmap dimensions: " + scannedImageBitmap.getWidth() + "x" + scannedImageBitmap.getHeight());
            } else {
                Log.e("ResultArchive", "❌ No bitmap available from cache or file");
            }
        }

        Log.d("ResultArchive", "════════════════════════════════");

        // Display the data
        displayResults();

        // Setup click listeners
        setupClickListeners();
    }

    private void initializeViews() {
        backButton = findViewById(R.id.backButton);
        diseaseTitle = findViewById(R.id.diseaseTitle);
        subtitle = findViewById(R.id.subtitle);
        dateTime = findViewById(R.id.dateTime);
        btDoItLater = findViewById(R.id.btDoItLater);
        btStartTreatment = findViewById(R.id.btStartTreatment);
        plantImage = findViewById(R.id.plantImage);

        // Find severity and location TextViews
        severityLevel = findViewById(R.id.ResultSeverity);
        fieldLocation = findViewById(R.id.ResultLocation);

        // If not found by ID, find by traversing the LinearLayout children
        if (severityLevel == null || fieldLocation == null) {
            LinearLayout infoContainer = findViewById(R.id.infoContainer);

            // Get severity level TextView (second LinearLayout, third TextView)
            LinearLayout secondRow = (LinearLayout) infoContainer.getChildAt(2);
            severityLevel = (TextView) secondRow.getChildAt(2);
            severityContainer = secondRow;

            // Get field location TextView (fourth LinearLayout, third TextView)
            LinearLayout thirdRow = (LinearLayout) infoContainer.getChildAt(4);
            fieldLocation = (TextView) thirdRow.getChildAt(2);
        }

        // Initialize disease information views
        LinearLayout contentContainer = findViewById(R.id.contentContainer);
        if (contentContainer != null) {
            tvAboutDisease = (TextView) contentContainer.getChildAt(1);
            tvCauseDescription = (TextView) contentContainer.getChildAt(3);
            causeListContainer = (LinearLayout) contentContainer.getChildAt(4);
        }
    }

    private void retrieveIntentData() {
        Intent intent = getIntent();
        diseaseName = intent.getStringExtra("diseaseName");
        severity = intent.getStringExtra("severity");
        damagePercentage = intent.getStringExtra("damagePercentage");
        accuracy = intent.getIntExtra("accuracy", 0);
        selectedPaddy = intent.getStringExtra("selectedPaddy");
        isFromHistory = intent.getBooleanExtra("isFromHistory", false);
        historicalTimestamp = intent.getLongExtra("timestamp", System.currentTimeMillis());
        historyIndexFromHistory = intent.getIntExtra("history_index", -1);
    }

    private void displayResults() {
        // Display scanned image
        displayScannedImage();

        // Display disease name
        if (diseaseName != null) {
            diseaseTitle.setText(diseaseName);
        } else {
            diseaseTitle.setText("Unknown Disease");
        }

        // Display date and time
        SimpleDateFormat sdf = new SimpleDateFormat("MMMM d, yyyy - h:mm a", Locale.getDefault());
        if (isFromHistory) {
            dateTime.setText(sdf.format(new Date(historicalTimestamp)));
        } else {
            dateTime.setText(sdf.format(new Date()));
        }

        // Handle severity display - hide if healthy or null
        if (severity == null || diseaseName.equalsIgnoreCase("Healthy")) {
            if (severityContainer != null) {
                severityContainer.setVisibility(View.GONE);
                // Also hide the divider above it
                LinearLayout parent = (LinearLayout) severityContainer.getParent();
                int index = parent.indexOfChild(severityContainer);
                if (index > 0) {
                    parent.getChildAt(index - 1).setVisibility(View.GONE);
                }
            }
        } else {
            if (severityLevel != null) {
                severityLevel.setText(severity.toLowerCase());
                applySeverityColorScheme(severity);
            }
        }

        // Display selected paddy field location
        if (fieldLocation != null) {
            if (selectedPaddy != null) {
                fieldLocation.setText(selectedPaddy);
            } else {
                fieldLocation.setText("Unknown Location");
            }
        }

        // Fetch and display user's registered barangay
        loadUserBarangay();

        // Populate disease information section
        populateDiseaseInformation();

        // Adjust button visibility if viewing from history
        if (isFromHistory) {
            if (btDoItLater != null) {
                btDoItLater.setVisibility(View.GONE);
            }
            if (btStartTreatment != null) {
                btStartTreatment.setText("Start Treatment");

                // ✅ FIX: Make button full width when viewing from history
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) btStartTreatment.getLayoutParams();
                params.width = LinearLayout.LayoutParams.MATCH_PARENT;  // Changed from WRAP_CONTENT
                params.weight = 0;  // Remove weight
                params.setMargins(0, 0, 0, 0);  // Remove margins
                btStartTreatment.setLayoutParams(params);

                // Remove center gravity from parent
                LinearLayout parentLayout = (LinearLayout) btStartTreatment.getParent();
                if (parentLayout != null) {
                    parentLayout.setGravity(Gravity.NO_GRAVITY);  // Changed from CENTER
                }
            }
        }
    }

    private void populateDiseaseInformation() {
        if (tvAboutDisease == null || tvCauseDescription == null || causeListContainer == null) {
            Log.w("Result", "Disease information views not initialized");
            return;
        }

        if (diseaseName == null) {
            tvAboutDisease.setText("Walang available na impormasyon.");
            tvCauseDescription.setText("");
            causeListContainer.removeAllViews();
            return;
        }

        String disease = diseaseName.toLowerCase().trim();
        String aboutText = "";
        String[] causes = new String[0];

        switch (disease) {
            case "healthy":
                aboutText = "Malusog ang inyong mga halaman ng palay! Magpatuloy sa regular na pag-aalaga at pagsubaybay.";
                causes = new String[]{
                        "Tamang pag-aalaga at pagsubaybay",
                        "Sapat na sustansya at tubig",
                        "Malinis na kapaligiran"
                };
                break;

            case "brown spot":
                aboutText = "Ang Brown Spot ay sakit sa palay na dulot ng halamang-singaw na Bipolaris oryzae. Nagdudulot ito ng mga kayumangging batik sa dahon ng palay na nagpapahina sa photosynthesis at nagpapababa ng ani.";
                causes = new String[]{
                        "Madalas itong makita sa tuyong lupa o kulang sa sustansya, at sa lupang may lason o kemikal na naiipon.",
                        "Kailangan ng basa o mamasa-masang dahon sa loob ng 8–24 oras para makapasok ang fungus.",
                        "Ang fungus ay kayang mabuhay sa binhi nang higit sa apat na taon at kumakalat sa hangin."
                };
                break;

            case "sheath blight":
                aboutText = "Ang Sheath Blight ay isang sakit sa palay na sanhi ng halamang-singaw na Rhizoctonia solani. Umaatake ito sa palay sa anumang yugto ng pagtubo, mula sa pagtutubo ng suwi hanggang sa pagbubuo ng butil.";
                causes = new String[]{
                        "Lumalaganap ito kapag mataas ang halumigmig o kapag tag-ulan.",
                        "Mas madaling dapuan ng sakit ang palay kapag siksikan ang tanim, malagong mga dahon, o kapag may natitirang sakit sa lupa at tubig.",
                        "Mas madalas itong mangyari kapag mainit ang panahon (28–32°C) at mataas ang paggamit ng patabang may nitrogen."
                };
                break;

            case "tungro":
                aboutText = "Ang Tungro ay isang sakit sa palay na dulot ng virus at naipapasa ng green leafhopper (maliliit na berdeng insekto). Nagdudulot ito ng pagliit at paninilaw ng tanim. Isa ito sa mga pinakamasamang sakit sa palay na nakakaapekto sa ani.";
                causes = new String[]{
                        "Kapag kumain ang leafhopper sa may sakit na halaman kahit sandali lang, maaari na nitong dalhin at ipasa ang sakit sa ibang tanim sa loob ng 5–7 araw.",
                        "Maaaring dapuan ng Tungro ang palay sa kahit anong yugto ng paglago, pero madalas ito sa panahon ng vegetative stage o paglago ng mga sanga (tillering stage)."
                };
                break;

            case "bacterial leaf blight":
                aboutText = "Ang Bacterial Leaf Blight ay sakit sa palay na dulot ng bakterya na Xanthomonas oryzae pv. oryzae. Nagdudulot ito ng pagkalanta ng mga punla (seedlings) at pagdilaw o pagkatuyo ng mga dahon ng palay.";
                causes = new String[]{
                        "Mas mabilis kumalat sa malalakas na ulan, baha, at sugatang dahon.",
                        "Labis na paggamit ng abono (nitrogen) at mahihinang uri ng palay ay nagpapalala ng impeksyon.",
                        "Mas mabilis kumalat kapag mainit (25–34°C) at mataas ang halumigmig (lagpas 70%)."
                };
                break;

            case "leaf blast":
            case "rice blast":
                aboutText = "Ang Rice Blast ay sanhi ng halamang-singaw na Magnaporthe oryzae at maaaring umatake sa lahat ng parte ng palay na nasa ibabaw ng lupa. Isa ito sa mga karaniwang sakit na nakakapinsala sa ani ng palay.";
                causes = new String[]{
                        "Nangyayari ang sakit kapag may blast spores (mga maliliit na butil ng fungus) sa paligid.",
                        "Madalas itong makita sa mga lugar na may mababang tubig sa lupa at madalas na pag-ulan o ambon.",
                        "Malamig ang panahon sa araw at may hamog sa gabi, lalo na sa mga upland o tuyong taniman, kaya mabilis kumalat ang sakit."
                };
                break;

            default:
                aboutText = "Walang available na impormasyon para sa sakit na ito.";
                causes = new String[0];
                break;
        }

        // Set about disease text with justification
        tvAboutDisease.setText(aboutText);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            tvAboutDisease.setJustificationMode(LineBreaker.JUSTIFICATION_MODE_INTER_WORD);
        }
        tvAboutDisease.setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);

        // Set cause description with justification
        if (causes.length > 0) {
            tvCauseDescription.setText("Ang mga sumusunod ay mga pangunahing sanhi ng sakit na ito:");
        } else {
            tvCauseDescription.setText("");
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            tvCauseDescription.setJustificationMode(LineBreaker.JUSTIFICATION_MODE_INTER_WORD);
        }
        tvCauseDescription.setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);

        // Clear existing cause list
        causeListContainer.removeAllViews();

        // Add cause bullets dynamically
        for (String cause : causes) {
            LinearLayout causeItem = new LinearLayout(this);
            causeItem.setOrientation(LinearLayout.HORIZONTAL);
            causeItem.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            ));

            LinearLayout.LayoutParams itemParams = (LinearLayout.LayoutParams) causeItem.getLayoutParams();
            itemParams.setMargins(0, 0, 0, (int)(5 * getResources().getDisplayMetrics().density));
            causeItem.setLayoutParams(itemParams);

            // Bullet point
            TextView bullet = new TextView(this);
            bullet.setText("○");
            bullet.setTextColor(Color.parseColor("#FFA726"));
            bullet.setTextSize(16);
            LinearLayout.LayoutParams bulletParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            bulletParams.setMargins(0, 0, (int)(8 * getResources().getDisplayMetrics().density), 0);
            bullet.setLayoutParams(bulletParams);

            // Cause text
            TextView causeText = new TextView(this);
            causeText.setText(cause);
            causeText.setTextColor(Color.parseColor("#424242"));
            causeText.setTextSize(14);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                causeText.setJustificationMode(LineBreaker.JUSTIFICATION_MODE_INTER_WORD);
            }
            causeText.setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    causeText.setTypeface(getResources().getFont(R.font.poppins));
                }
            } catch (Exception e) {
                // Fallback if font not found
            }
            LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
            );
            causeText.setLayoutParams(textParams);

            causeItem.addView(bullet);
            causeItem.addView(causeText);
            causeListContainer.addView(causeItem);
        }

        Log.d("Result", "Disease information populated for: " + diseaseName);
    }

    private void loadUserBarangay() {
        if (subtitle == null) {
            Log.w("ResultBarangay", "Subtitle TextView not initialized");
            return;
        }

        Log.d("ResultBarangay", "════════════════════════════════");
        Log.d("ResultBarangay", "loadUserBarangay() called");
        Log.d("ResultBarangay", "mAuth is " + (mAuth != null ? "initialized" : "NULL"));
        Log.d("ResultBarangay", "currentUser is " + (currentUser != null ? "logged in" : "NULL"));

        if (currentUser != null) {
            Log.d("ResultBarangay", "User UID: " + currentUser.getUid());
            Log.d("ResultBarangay", "User email: " + currentUser.getEmail());
        }

        subtitle.setText("Loading...");

        String userId = getCurrentUserId();
        Log.d("ResultBarangay", "getCurrentUserId() returned: " + userId);

        if (userId == null || userId.startsWith("anonymous_")) {
            subtitle.setText("Brgy. Calumpang");
            Log.w("ResultBarangay", "❌ Anonymous user detected - using default barangay");
            Log.d("ResultBarangay", "════════════════════════════════");
            return;
        }

        Log.d("ResultBarangay", "✅ Authenticated user - fetching from Firestore");
        Log.d("ResultBarangay", "Querying: users/" + userId);

        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users")
                .document(userId)
                .get()
                .addOnSuccessListener(documentSnapshot -> {
                    Log.d("ResultBarangay", "Firestore query successful");

                    if (documentSnapshot.exists()) {
                        Log.d("ResultBarangay", "✅ Document exists");

                        String barangay = documentSnapshot.getString("barangay");
                        String firstName = documentSnapshot.getString("firstName");
                        String lastName = documentSnapshot.getString("lastName");

                        Log.d("ResultBarangay", "firstName: " + firstName);
                        Log.d("ResultBarangay", "lastName: " + lastName);
                        Log.d("ResultBarangay", "barangay: " + barangay);

                        if (barangay != null && !barangay.isEmpty()) {
                            subtitle.setText("Brgy. " + barangay);
                            Log.d("ResultBarangay", "✅ User barangay displayed: Brgy. " + barangay);
                        } else {
                            subtitle.setText("Brgy. Calumpang");
                            Log.w("ResultBarangay", "⚠️ No barangay found in user profile");
                        }
                    } else {
                        subtitle.setText("Brgy. Calumpang");
                        Log.w("ResultBarangay", "❌ User document not found in Firestore");
                    }
                    Log.d("ResultBarangay", "════════════════════════════════");
                })
                .addOnFailureListener(e -> {
                    subtitle.setText("Brgy. Calumpang");
                    Log.e("ResultBarangay", "❌ Error loading user barangay from Firestore: " + e.getMessage());
                    Log.e("ResultBarangay", "Error type: " + e.getClass().getSimpleName());
                    e.printStackTrace();
                    Log.d("ResultBarangay", "════════════════════════════════");
                });
    }

    private void applySeverityColorScheme(String severity) {
        if (severityLevel == null) return;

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
                textColor = Color.parseColor("#1E88E5");
                break;
            case "moderate":
                backgroundDrawable = R.drawable.bg_moderate;
                textColor = Color.parseColor("#F49A47");
                break;
            case "severe":
                backgroundDrawable = R.drawable.bg_severe;
                textColor = Color.parseColor("#F54B5F");
                break;
            default:
                backgroundDrawable = R.drawable.bg_moderate;
                textColor = Color.parseColor("#F49A47");
                break;
        }

        severityLevel.setBackgroundResource(backgroundDrawable);
        severityLevel.setTextColor(textColor);
    }

    private void setupClickListeners() {
        backButton.setOnClickListener(v -> {
            if (isFromHistory) {
                // Just finish to go back to existing Nav_History in stack
                finish();
            } else {
                Intent intent = new Intent(Result.this, Nav_Camera.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                finish();
            }
        });

        btDoItLater.setOnClickListener(v -> {
            int historyIndex = getIntent().getIntExtra("history_index", -1);

            if (historyIndex == -1) {
                SharedPreferences historyPrefs = getHistoryPrefs();
                int historyCount = historyPrefs.getInt("history_count", 0);
                historyIndex = historyCount + 1;

                // Save to both history and treatment_history
                SharedPreferences.Editor historyEditor = historyPrefs.edit();
                historyEditor.putString("disease_name_" + historyIndex, diseaseName);
                historyEditor.putString("severity_" + historyIndex, severity);
                historyEditor.putString("damage_percentage_" + historyIndex, damagePercentage);
                historyEditor.putInt("accuracy_" + historyIndex, accuracy);
                historyEditor.putString("paddy_location_" + historyIndex, selectedPaddy);
                historyEditor.putLong("timestamp_" + historyIndex, System.currentTimeMillis());
                historyEditor.putString("status_" + historyIndex, "archive");
                historyEditor.putInt("history_count", historyIndex);
                historyEditor.apply();

                SharedPreferences treatmentPrefs = getTreatmentPrefs();
                SharedPreferences.Editor treatmentEditor = treatmentPrefs.edit();
                treatmentEditor.putString("disease_name_" + historyIndex, diseaseName);
                treatmentEditor.putString("severity_" + historyIndex, severity);
                treatmentEditor.putString("damage_percentage_" + historyIndex, damagePercentage);
                treatmentEditor.putInt("accuracy_" + historyIndex, accuracy);
                treatmentEditor.putString("paddy_location_" + historyIndex, selectedPaddy);
                treatmentEditor.putLong("timestamp_" + historyIndex, System.currentTimeMillis());
                treatmentEditor.putString("status_" + historyIndex, "archive");
                treatmentEditor.putInt("treatment_count", historyIndex);
                treatmentEditor.apply();

                Log.d("ResultArchive", "Saved new item as archive at index: " + historyIndex);

                saveImageForHistory(historyIndex);
                saveScanRecordToDatabase(historyIndex, "archive");

                SharedPreferences uiPrefs = getSharedPreferences("ui_state_" + getCurrentUserId(), MODE_PRIVATE);
                uiPrefs.edit().putInt("last_known_history_count", historyIndex).apply();
            } else {
                SharedPreferences historyPrefs = getHistoryPrefs();
                historyPrefs.edit().putString("status_" + historyIndex, "archive").apply();

                SharedPreferences treatmentPrefs = getTreatmentPrefs();
                treatmentPrefs.edit().putString("status_" + historyIndex, "archive").apply();

                Log.d("ResultArchive", "Updated existing item to archive at index: " + historyIndex);

                saveImageForHistory(historyIndex);
            }

            // Ensure archive filter is enabled
            SharedPreferences filterPrefs = getSharedPreferences("history_filter_preferences_" + getCurrentUserId(), MODE_PRIVATE);
            String statuses = filterPrefs.getString("selected_statuses", "");
            if (!statuses.contains("archive")) {
                if (statuses.isEmpty()) {
                    statuses = "archive,treated,pending";
                } else if (!statuses.endsWith(",")) {
                    statuses += ",archive";
                } else {
                    statuses += "archive";
                }
                filterPrefs.edit().putString("selected_statuses", statuses).apply();
                Log.d("ResultArchive", "Added archive to filter statuses: " + statuses);
            }

            Toast.makeText(this, "Saved to history for later", Toast.LENGTH_SHORT).show();

            Intent intent = new Intent(Result.this, Nav_History.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            finish();
        });

        btStartTreatment.setOnClickListener(v -> {
            Toast.makeText(this, "Starting treatment process...", Toast.LENGTH_SHORT).show();

            saveResult();

            int treatmentIndex;
            if (historyIndexFromHistory > 0) {
                treatmentIndex = historyIndexFromHistory;
            } else {
                SharedPreferences historyPrefs = getHistoryPrefs();
                int historyCount = historyPrefs.getInt("history_count", 0);
                treatmentIndex = historyCount + 1;
                historyPrefs.edit().putInt("history_count", treatmentIndex).apply();
                Log.d("ResultTreatment", "Created new treatment index: " + treatmentIndex);
            }

            Log.d("ResultTreatment", "Navigating to Treatment - image will be saved there");

            Intent treatmentIntent = new Intent(Result.this, Treatment.class);
            treatmentIntent.putExtra("diseaseName", diseaseName);
            treatmentIntent.putExtra("treatmentText", getDiseaseSpecificTreatmentText(diseaseName));
            treatmentIntent.putExtra("severity", severity);
            treatmentIntent.putExtra("damagePercentage", damagePercentage);
            treatmentIntent.putExtra("accuracy", accuracy);
            treatmentIntent.putExtra("selectedPaddy", selectedPaddy);
            treatmentIntent.putExtra("history_index", treatmentIndex);
            if (tempImagePath != null && !tempImagePath.isEmpty()) {
                treatmentIntent.putExtra("tempImagePath", tempImagePath);
            }
            startActivity(treatmentIntent);
        });
    }

    private void saveResult() {
        String resultSummary = buildResultSummary();
        Toast.makeText(this, "Result saved successfully!", Toast.LENGTH_SHORT).show();
    }

    private String buildResultSummary() {
        StringBuilder summary = new StringBuilder();
        summary.append("Disease: ").append(diseaseName).append("\n");
        summary.append("Accuracy: ").append(accuracy).append("%\n");

        if (severity != null && !diseaseName.equalsIgnoreCase("Healthy")) {
            summary.append("Severity: ").append(severity).append("\n");
            summary.append("Extent of Damage: ").append(damagePercentage).append("%\n");
        }

        summary.append("Location: ").append(selectedPaddy != null ? selectedPaddy : "Unknown");
        summary.append("\nDate: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()));

        return summary.toString();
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
        // Check SharedPreferences first (passcode login stores userId here)
        SharedPreferences prefs = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);
        String userId = prefs.getString("userId", null);

        if (userId != null && !userId.isEmpty()) {
            Log.d("Result", "✅ Using userId from SharedPreferences (RiceCuePrefs): " + userId);
            return userId;
        }

        // Fallback: Try FirebaseAuth
        if (currentUser != null) {
            Log.d("Result", "Using userId from Firebase Auth: " + currentUser.getUid());
            return currentUser.getUid();
        }

        // Last resort: use anonymous ID
        String androidId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
        Log.w("Result", "⚠️ No userId found, using anonymous: anonymous_" + androidId);
        return "anonymous_" + (androidId != null ? androidId : "unknown");
    }

    private String getDiseaseSpecificTreatmentText(String diseaseName) {
        if (diseaseName == null) {
            return "Walang available na impormasyon para sa sakit na ito.";
        }

        String disease = diseaseName.toLowerCase().trim();

        switch (disease) {
            case "healthy":
                return "Malusog ang inyong mga halaman ng palay! Magpatuloy sa regular na pag-aalaga at pagsubaybay.";

            case "sheath blight":
                return "SHEATH BLIGHT\n\n" +
                        "• Tungkol sa Sakit na Ito\n" +
                        "Ang Sheath Blight ay isang sakit sa palay na sanhi ng halamang-singaw na Rhizoctonia solani. Umaatake ito sa palay sa anumang yugto ng pagtubo, mula sa pagtutubo ng suwi hanggang sa pagbubuo ng butil.\n\n" +
                        "• Sanhi\n" +
                        "○ Lumalaganap ito kapag mataas ang halumigmig o kapag tag-ulan.\n" +
                        "○ Mas madaling dapuan ng sakit ang palay kapag siksikan ang tanim, malagong mga dahon, o kapag may natitirang sakit sa lupa at tubig.\n" +
                        "○ Mas madalas itong mangyari kapag mainit ang panahon (28–32°C) at mataas ang paggamit ng patabang may nitrogen.";

            case "brown spot":
                return "BROWN SPOT\n\n" +
                        "• Tungkol sa Sakit na Ito\n" +
                        "Ang Brown Spot ay sakit sa palay na dulot ng halamang-singaw na Bipolaris oryzae. Nagdudulot ito ng mga kayumangging batik sa dahon ng palay na nagpapahina sa photosynthesis at nagpapababa ng ani.\n\n" +
                        "• Sanhi\n" +
                        "○ Madalas itong makita sa tuyong lupa o kulang sa sustansya, at sa lupang may lason o kemikal na naiipon.\n" +
                        "○ Kailangan ng basa o mamasa-masang dahon sa loob ng 8–24 oras para makapasok ang fungus.\n" +
                        "○ Ang fungus ay kayang mabuhay sa binhi nang higit sa apat na taon at kumakalat sa hangin.";

            case "bacterial leaf blight":
                return "BACTERIAL LEAF BLIGHT\n\n" +
                        "• Tungkol sa Sakit na Ito\n" +
                        "Ang Bacterial Leaf Blight ay sakit sa palay na dulot ng bakterya na Xanthomonas oryzae pv. oryzae. Nagdudulot ito ng pagkalanta ng mga punla (seedlings) at pagdilaw o pagkatuyo ng mga dahon ng palay.\n\n" +
                        "• Sanhi\n" +
                        "○ Mas mabilis kumalat sa malalakas na ulan, baha, at sugatang dahon.\n" +
                        "○ Labis na paggamit ng abono (nitrogen) at mahihinang uri ng palay ay nagpapalala ng impeksyon.\n" +
                        "○ Mas mabilis kumalat kapag mainit (25–34°C) at mataas ang halumigmig (lagpas 70%).";

            case "leaf blast":
            case "rice blast":
                return "RICE BLAST\n\n" +
                        "• Tungkol sa Sakit na Ito\n" +
                        "Ang Rice Blast ay sanhi ng halamang-singaw na Magnaporthe oryzae at maaaring umatake sa lahat ng parte ng palay na nasa ibabaw ng lupa. Isa ito sa mga karaniwang sakit na nakakapinsala sa ani ng palay.\n\n" +
                        "• Sanhi\n" +
                        "○ Nangyayari ang sakit kapag may blast spores (mga maliliit na butil ng fungus) sa paligid.\n" +
                        "○ Madalas itong makita sa mga lugar na may mababang tubig sa lupa at madalas na pag-ulan o ambon.\n" +
                        "○ Malamig ang panahon sa araw at may hamog sa gabi, lalo na sa mga upland o tuyong taniman, kaya mabilis kumalat ang sakit.";

            case "tungro":
                return "TUNGRO\n\n" +
                        "• Tungkol sa Sakit na Ito\n" +
                        "Ang Tungro ay isang sakit sa palay na dulot ng virus at naipapasa ng green leafhopper (maliliit na berdeng insekto). Nagdudulot ito ng pagliit at paninilaw ng tanim. Isa ito sa mga pinakamasamang sakit sa palay na nakakaapekto sa ani.\n\n" +
                        "• Sanhi\n" +
                        "○ Kapag kumain ang leafhopper sa may sakit na halaman kahit sandali lang, maaari na nitong dalhin at ipasa ang sakit sa ibang tanim sa loob ng 5–7 araw.\n" +
                        "○ Maaaring dapuan ng Tungro ang palay sa kahit anong yugto ng paglago, pero madalas ito sa panahon ng vegetative stage o paglago ng mga sanga (tillering stage).";

            default:
                return "Walang available na impormasyon para sa sakit na ito.";
        }
    }

    private void displayScannedImage() {
        if (plantImage == null) {
            Log.w("ResultArchive", "plantImage ImageView not found!");
            return;
        }

        Log.d("ResultArchive", "════════════════════════════════");
        Log.d("ResultArchive", "Attempting to display scanned image");
        Log.d("ResultArchive", "scannedImageBitmap is " + (scannedImageBitmap != null ? "available" : "NULL"));

        if (scannedImageBitmap != null) {
            Log.d("ResultArchive", "Bitmap dimensions: " + scannedImageBitmap.getWidth() + "x" + scannedImageBitmap.getHeight());
            Log.d("ResultArchive", "Bitmap is recycled: " + scannedImageBitmap.isRecycled());
        }

        if (scannedImageBitmap != null && !scannedImageBitmap.isRecycled()) {
            plantImage.setImageBitmap(scannedImageBitmap);
            Log.d("ResultArchive", "✅ Scanned image displayed successfully");
        } else if (isFromHistory && historyIndexFromHistory > 0) {
            Log.d("ResultArchive", "Loading image from history for index: " + historyIndexFromHistory);
            loadImageFromHistory(historyIndexFromHistory);
        } else {
            if (scannedImageBitmap != null && scannedImageBitmap.isRecycled()) {
                Log.e("ResultArchive", "❌ Bitmap is RECYCLED - cannot display!");
            } else {
                Log.w("ResultArchive", "⚠️ No image bitmap available");
            }
            Log.w("ResultArchive", "Keeping placeholder image");
        }
        Log.d("ResultArchive", "════════════════════════════════");
    }

    private void loadImageFromHistory(int historyIndex) {
        ImageSyncManager syncManager = ImageSyncManager.getInstance(this);
        syncManager.getImageUrl(historyIndex, new ImageSyncManager.ImageUrlCallback() {
            @Override
            public void onFirebaseUrl(String url) {
                loadImageWithGlide(url);
            }

            @Override
            public void onLocalPath(String path) {
                Bitmap bitmap = ImageHelper.getBitmapFromPath(path);
                if (bitmap != null) {
                    runOnUiThread(() -> plantImage.setImageBitmap(bitmap));
                    Log.d("ResultArchive", "✅ Image loaded from local path");
                }
            }

            @Override
            public void onError(String error) {
                Log.e("ResultArchive", "Error loading image: " + error);
            }
        });
    }

    private void loadImageWithGlide(String url) {
        try {
            com.bumptech.glide.Glide.with(this)
                    .load(url)
                    .placeholder(R.drawable.sheath_blight)
                    .error(R.drawable.sheath_blight)
                    .into(plantImage);
            Log.d("ResultArchive", "✅ Image loaded from Firebase URL");
        } catch (Exception e) {
            Log.e("ResultArchive", "Error loading image with Glide", e);
        }
    }

    private void saveImageForHistory(int historyIndex) {
        Bitmap bitmap = scannedImageBitmap;

        Log.d("ResultArchive", "════════════════════════════════");
        Log.d("ResultArchive", "saveImageForHistory called");
        Log.d("ResultArchive", "historyIndex: " + historyIndex);
        Log.d("ResultArchive", "diseaseName: " + diseaseName);
        Log.d("ResultArchive", "severity: " + severity);
        Log.d("ResultArchive", "════════════════════════════════");

        if (bitmap == null) {
            Log.e("ResultArchive", "❌ No image bitmap available to save for index " + historyIndex);
            Toast.makeText(this, "Warning: Image not available for save", Toast.LENGTH_SHORT).show();
            return;
        }

        Log.d("ResultArchive", "✅ Bitmap available for save");
        Log.d("ResultArchive", "Bitmap dimensions: " + bitmap.getWidth() + "x" + bitmap.getHeight());
        Log.d("ResultArchive", "Bitmap recycled: " + bitmap.isRecycled());

        // Compress bitmap to reduce size
        bitmap = ImageHelper.compressBitmap(bitmap, 1024, 1024);

        if (bitmap != null) {
            Log.d("ResultArchive", "Compressed bitmap dimensions: " + bitmap.getWidth() + "x" + bitmap.getHeight());
        }

        ImageSyncManager syncManager = ImageSyncManager.getInstance(this);
        final String tempImagePath = getIntent().getStringExtra("tempImagePath");

        syncManager.saveImage(bitmap, diseaseName, severity, historyIndex,
                new ImageSyncManager.SaveCallback() {
                    @Override
                    public void onSuccess(String localPath) {
                        Log.d("ResultArchive", "✅ Image saved successfully at: " + localPath);
                        Log.d("ResultArchive", "Firebase upload will be attempted if network is available");

                        imageSavedPermanently = true;

                        // Clean up temp file after successful save
                        if (tempImagePath != null && !tempImagePath.isEmpty()) {
                            File tempFile = new File(tempImagePath);
                            if (tempFile.exists()) {
                                boolean deleted = tempFile.delete();
                                Log.d("ResultArchive", deleted ? "✅ Temp file deleted" : "⚠️ Could not delete temp file");
                            }
                        }

                        runOnUiThread(() -> {
                            // Image saved successfully
                        });
                    }

                    @Override
                    public void onError(String error) {
                        Log.e("ResultArchive", "❌ Image save error: " + error);
                        Toast.makeText(Result.this, "Failed to save image: " + error, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void saveScanRecordToDatabase(int historyIndex, String status) {
        // Save to Room Database
        ScanRecord scanRecord = new ScanRecord();
        scanRecord.diseaseName = diseaseName;
        scanRecord.severity = severity;
        scanRecord.treatment = getDiseaseSpecificTreatmentText(diseaseName);
        scanRecord.location = selectedPaddy;
        scanRecord.datescanned = isFromHistory ? historicalTimestamp : System.currentTimeMillis();
        scanRecord.confidenceLevel = accuracy;
        scanRecord.damagePercentage = damagePercentage;
        scanRecord.status = status;
        scanRecord.historyIndex = historyIndex;

        ScanRecordManager manager = ScanRecordManager.getInstance(this);
        manager.saveScanRecord(scanRecord, scannedImageBitmap, new ScanRecordManager.SaveCallback() {
            @Override
            public void onSuccess(ScanRecord record) {
                Log.d("ResultDatabase", "✅ Scan record saved to Room database successfully");
            }

            @Override
            public void onError(String error) {
                Log.e("ResultDatabase", "❌ Error saving scan record to Room: " + error);
            }
        });

        // Save to Firestore with location
        captureLocationAndSaveToFirestore(historyIndex, status);

        // Trigger a one-time background sync to accelerate cross-device availability
        try {
            com.example.ricecue.sync.SyncScheduler.runOneTimeScanSync(this);
        } catch (Exception ignored) {}
    }

    private void captureLocationAndSaveToFirestore(int historyIndex, String status) {
        Log.d("ResultDatabase", "=== Capturing location for Firestore save ===");

        Location cachedLocation = LocationCache.getCachedLocation(this);

        if (cachedLocation != null) {
            Log.d("ResultDatabase", "✅ Using cached GPS location (age: " + LocationCache.getCacheAge(this) + " seconds)");
            saveToFirestoreWithLocation(
                    historyIndex,
                    cachedLocation.getLatitude(),
                    cachedLocation.getLongitude(),
                    cachedLocation.getAccuracy(),
                    true,
                    status
            );
        } else {
            Log.d("ResultDatabase", "No cached location, requesting fresh GPS...");
            CustomLocationManager locationManager = new CustomLocationManager(this);

            if (locationManager.hasLocationPermission() && locationManager.isLocationServicesEnabled()) {
                locationManager.getCurrentLocation(new CustomLocationManager.LocationCallback() {
                    @Override
                    public void onLocationReceived(Location location) {
                        Log.d("ResultDatabase", "✅ Fresh GPS location received");
                        LocationCache.cacheLocation(Result.this, location);

                        saveToFirestoreWithLocation(
                                historyIndex,
                                location.getLatitude(),
                                location.getLongitude(),
                                location.getAccuracy(),
                                true,
                                status
                        );
                    }

                    @Override
                    public void onLocationError(String error) {
                        Log.w("ResultDatabase", "⚠️ GPS unavailable: " + error + ", using registered address");
                        saveToFirestoreWithLocation(historyIndex, null, null, null, false, status);
                    }
                });
            } else {
                Log.d("ResultDatabase", "GPS not available, using registered address");
                saveToFirestoreWithLocation(historyIndex, null, null, null, false, status);
            }
        }
    }

    private void saveToFirestoreWithLocation(
            int historyIndex,
            Double latitude,
            Double longitude,
            Float gpsAccuracy,
            boolean locationEnabled,
            String status
    ) {
        Log.d("ResultDatabase", "=== Saving to Firestore ===");
        Log.d("ResultDatabase", "GPS: " + (latitude != null ? latitude + ", " + longitude : "Using registered address"));

        SharedPreferences riceCuePrefs = getSharedPreferences("RiceCue", MODE_PRIVATE);
        String firebaseImageUrl = riceCuePrefs.getString("firebase_image_url_" + historyIndex, null);

        if (firebaseImageUrl == null || firebaseImageUrl.isEmpty()) {
            SharedPreferences historyPrefs = getHistoryPrefs();
            firebaseImageUrl = historyPrefs.getString("firebase_image_url_" + historyIndex, null);
        }

        Log.d("ResultDatabase", "Firebase image URL: " + (firebaseImageUrl != null ? firebaseImageUrl : "Not uploaded yet"));

        FirestoreScanManager firestoreManager = new FirestoreScanManager(this);
        firestoreManager.saveScanToFirestore(
                historyIndex,
                diseaseName,
                severity,
                getDiseaseSpecificTreatmentText(diseaseName),
                selectedPaddy,
                latitude,
                longitude,
                gpsAccuracy,
                locationEnabled,
                isFromHistory ? historicalTimestamp : System.currentTimeMillis(),
                accuracy,
                damagePercentage,
                status,
                firebaseImageUrl,
                new FirestoreScanManager.SaveCallback() {
                    @Override
                    public void onSuccess(String scanId) {
                        Log.d("ResultDatabase", "✅ Scan saved to Firestore: " + scanId);
                        runOnUiThread(() -> {
                            Toast.makeText(Result.this, "Scan data synced to cloud", Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onError(String error) {
                        Log.e("ResultDatabase", "❌ Firestore save failed: " + error);
                    }
                }
        );
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        // Clean up temp file if user left without saving
        if (tempImagePath != null && !imageSavedPermanently && !isFromHistory) {
            File tempFile = new File(tempImagePath);
            if (tempFile.exists()) {
                boolean deleted = tempFile.delete();
                Log.d("ResultArchive", deleted ?
                        "✅ Cleaned up unsaved temp file" :
                        "⚠️ Could not delete unsaved temp file");
            }
        }

        Log.d("ResultArchive", "onDestroy called - temp files cleaned up");
    }

    @Override
    public void onBackPressed() {
        if (isFromHistory) {
            // Just finish to go back to existing Nav_History in stack
            super.onBackPressed();
        } else {
            super.onBackPressed();
            Intent intent = new Intent(Result.this, Nav_Camera.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            finish();
        }
    }
}