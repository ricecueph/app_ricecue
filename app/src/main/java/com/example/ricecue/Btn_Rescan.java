package com.example.ricecue;

import android.Manifest;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.content.SharedPreferences;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.tensorflow.lite.DataType;
import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.support.image.TensorImage;
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer;

import com.example.ricecue.R;
import com.example.ricecue.utils.ImageCache;
import com.example.ricecue.utils.LocationCache;
import com.example.ricecue.utils.CustomLocationManager;

import android.app.AlertDialog;
import android.location.Location;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;


public class Btn_Rescan extends AppCompatActivity {


    private static final String TAG = "Btn_Rescan";
    private static final int REQUEST_CODE_PERMISSIONS = 1001;
    private static final String[] REQUIRED_PERMISSIONS = {android.Manifest.permission.CAMERA};

    // --- UI and CameraX ---
    private PreviewView previewView;
    private ImageCapture imageCapture;
    private ImageButton btnCapture, btnFlash, btnGallery, btnHelp;
    private Camera camera;
    private boolean isFlashOn = false;

    // --- TFLite Model ---
    private Interpreter tflite;
    private List<String> labels;
    private int imageSize = 224;

    // Store the current bitmap for later use
    private Bitmap currentBitmap;

    private ActivityResultLauncher<Intent> galleryLauncher;

    // Rescan mode tracking
    private boolean isRescanMode = false;
    private int treatmentIndex = -1;
    private String paddyLocation = "";
    private String originalDisease = "";
    private String originalSeverity = "";

    // Location manager for GPS tracking
    private CustomLocationManager locationManager;
    private SharedPreferences sharedPreferences;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_btn_rescan);

        // Check if we're in rescan mode
        isRescanMode = getIntent().getBooleanExtra("isRescanMode", false);
        treatmentIndex = getIntent().getIntExtra("treatmentIndex", -1);
        paddyLocation = getIntent().getStringExtra("paddyLocation");
        originalDisease = getIntent().getStringExtra("originalDisease");
        originalSeverity = getIntent().getStringExtra("originalSeverity");

        if (isRescanMode) {
            Log.d(TAG, "🔄 RESCAN MODE - Treatment index: " + treatmentIndex + ", Paddy: " + paddyLocation);
        }

        initializeViews();
        setupClickListeners();
        setupGalleryLauncher();

        try {
            tflite = new Interpreter(loadModelFile());
            labels = loadLabels();
        } catch (IOException e) {
            Log.e(TAG, "Error loading TFLite model or labels.", e);
            Toast.makeText(this, "Could not load model. Check file names and location.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        if (allPermissionsGranted()) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS);
        }

        // ✅ Start location tracking for rescan
        requestLocationPermissionIfNeeded();
    }

    private void initializeViews() {
        previewView = findViewById(R.id.camera_preview);
        btnCapture = findViewById(R.id.btn_capture);
        btnFlash = findViewById(R.id.btn_flash);
        btnGallery = findViewById(R.id.btn_gallery);
        btnHelp = findViewById(R.id.btn_help);
    }

    private void setupClickListeners() {
        btnCapture.setOnClickListener(v -> captureAndAnalyzePhoto());
        btnGallery.setOnClickListener(v -> openGallery());
        btnFlash.setOnClickListener(v -> toggleFlash());
        btnHelp.setOnClickListener(v -> showSnapTipsDialog(false)); // Always show when help button clicked
    }

    private void setupGalleryLauncher() {
        galleryLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        try {
                            Uri selectedImageUri = result.getData().getData();
                            // ✅ Load with proper orientation using ImageHelper
                            Bitmap bitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromUri(this, selectedImageUri);
                            analyzeImage(bitmap);
                        } catch (Exception e) {
                            Log.e(TAG, "Error getting bitmap from gallery", e);
                        }
                    }
                });
    }

    private void startCamera() {
        com.google.common.util.concurrent.ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                bindPreview(cameraProvider);
            } catch (ExecutionException | InterruptedException e) {
                Log.e(TAG, "Error starting camera", e);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindPreview(@NonNull ProcessCameraProvider cameraProvider) {
        Preview preview = new Preview.Builder().build();
        imageCapture = new ImageCapture.Builder().build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());
        CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;
        try {
            cameraProvider.unbindAll();
            this.camera = cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture);
        } catch (Exception e) {
            Log.e(TAG, "Use case binding failed", e);
        }
    }

    private void toggleFlash() {
        if (camera != null && camera.getCameraInfo().hasFlashUnit()) {
            isFlashOn = !isFlashOn;
            camera.getCameraControl().enableTorch(isFlashOn);
            Toast.makeText(this, isFlashOn ? "Flash ON" : "Flash OFF", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Flash is not available on this device.", Toast.LENGTH_SHORT).show();
        }
    }

    private void captureAndAnalyzePhoto() {
        if (imageCapture == null) return;
        File photoFile = new File(getExternalFilesDir(null), "capture.jpg");
        ImageCapture.OutputFileOptions outputFileOptions = new ImageCapture.OutputFileOptions.Builder(photoFile).build();
        imageCapture.takePicture(outputFileOptions, ContextCompat.getMainExecutor(this), new ImageCapture.OnImageSavedCallback() {
            @Override
            public void onImageSaved(@NonNull ImageCapture.OutputFileResults output) {
                // ✅ Load with proper orientation using ImageHelper
                Bitmap bitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromPath(photoFile.getAbsolutePath());
                analyzeImage(bitmap);
            }
            @Override
            public void onError(@NonNull ImageCaptureException exception) {
                Log.e(TAG, "Photo capture failed: " + exception.getMessage(), exception);
            }
        });
    }

    private void openGallery() {
        Intent galleryIntent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        galleryLauncher.launch(galleryIntent);
    }

    // --- Image Analysis using the TFLite Support Library ---
    private void analyzeImage(Bitmap bitmap) {
        if (tflite == null || bitmap == null) {
            Toast.makeText(this, "Model or image not ready.", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            // CRITICAL FIX: Store the original bitmap for later use (Firebase upload)
            currentBitmap = bitmap;

            // Step 1: Resize the image to the model's expected input size.
            Bitmap resizedBitmap = Bitmap.createScaledBitmap(bitmap, imageSize, imageSize, true);

            // Step 2: Create a TensorImage object from the bitmap.
            TensorImage tensorImage = new TensorImage(DataType.FLOAT32);
            tensorImage.load(resizedBitmap);

            // Step 3: Create a buffer for the model's output.
            int[] outputShape = tflite.getOutputTensor(0).shape(); // e.g., [1, 16]
            DataType outputType = tflite.getOutputTensor(0).dataType();
            TensorBuffer outputBuffer = TensorBuffer.createFixedSize(outputShape, outputType);

            // Step 4: Run the model.
            tflite.run(tensorImage.getBuffer(), outputBuffer.getBuffer().rewind());

            // Step 5: Get the results.
            float[] scores = outputBuffer.getFloatArray();
            processResult(scores);

        } catch (Exception e) {
            Log.e(TAG, "Error running model inference.", e);
            Toast.makeText(this, "Error during analysis: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // This method correctly parses the results and remains the same.
    private void processResult(float[] probabilities) {
        int maxPos = 0;
        for (int i = 1; i < probabilities.length; i++) {
            if (probabilities[i] > probabilities[maxPos]) {
                maxPos = i;
            }
        }
        String predictedLabel = labels.get(maxPos);
        int accuracy = (int) (probabilities[maxPos] * 100);

        String diseaseName;
        String severity;

        if (predictedLabel.equalsIgnoreCase("Healthy")) {
            diseaseName = "Healthy";
            severity = null;
        } else {
            int lastSpaceIndex = predictedLabel.lastIndexOf(' ');
            if (lastSpaceIndex == -1) {
                diseaseName = predictedLabel;
                severity = "Undefined";
            } else {
                diseaseName = predictedLabel.substring(0, lastSpaceIndex);
                severity = predictedLabel.substring(lastSpaceIndex + 1);
            }
        }

        // ✅ NEW: Add disease restriction check for rescan mode
        if (isRescanMode && originalDisease != null && !originalDisease.isEmpty()) {
            if (!isAllowedDiseaseForRescan(diseaseName)) {
                showDiseaseRestrictionDialog(diseaseName);
                return; // Stop processing - don't show results popup
            }
        }

        // Show popup dialog instead of launching new activity
        showResultsPopup(diseaseName, accuracy, severity);
    }

    /**
     * Check if the detected disease is allowed for rescan based on original disease
     */
    private boolean isAllowedDiseaseForRescan(String detectedDisease) {
        // Always allow Healthy scans
        if (detectedDisease.equalsIgnoreCase("Healthy")) {
            return true;
        }

        // If original disease is Sheath Blight, only allow Sheath Blight (any severity) and Healthy
        if (originalDisease.equalsIgnoreCase("Sheath Blight")) {
            return detectedDisease.equalsIgnoreCase("Sheath Blight");
        }

        // For other original diseases, you can add more restrictions here
        // For now, allow all diseases for other original diseases
        return true;
    }

    /**
     * Show dialog when detected disease is not allowed for rescan
     */
    private void showDiseaseRestrictionDialog(String detectedDisease) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Disease Mismatch")
                .setMessage("This scan detected \"" + detectedDisease + "\" but the original disease was \"" + originalDisease + "\". " +
                        "For rescan, only \"" + originalDisease + "\" (any severity) or \"Healthy\" scans are allowed. " +
                        "Please try scanning again.")
                .setPositiveButton("Try Again", (dialog, which) -> {
                    dialog.dismiss();
                    // User can try scanning again
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    dialog.dismiss();
                    // Return to previous screen or close camera
                    finish();
                })
                .setCancelable(false)
                .show();
    }

    // Calculate severity based on damage percentage
    private String calculateSeverityFromDamage(int damagePercentage) {
        if (damagePercentage < 30) {
            return "mild";
        } else if (damagePercentage >= 30 && damagePercentage <= 60) {
            return "moderate";
        } else {
            return "severe";
        }
    }

    // Show results as popup dialog
    private void showResultsPopup(String diseaseName, int accuracy, String severity) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.activity_alarm_results);

        // Make dialog background transparent and set custom width
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            // Set custom width (85% of screen width)
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.85);
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(params);
        }

        // Initialize dialog views
        TextView tvDiseaseName = dialog.findViewById(R.id.tv_disease_name);
        TextView tvSeverity = dialog.findViewById(R.id.tv_severity);
        // REMOVED: TextView tvAccuracy - no longer displaying accuracy

        LinearLayout layoutSeverity = dialog.findViewById(R.id.layout_severity);
        TextView labelDamage = dialog.findViewById(R.id.label_damage);

        SeekBar seekbarDamage = dialog.findViewById(R.id.seekbar_damage);
        TextView tvMinLabel = dialog.findViewById(R.id.tv_min_label);
        TextView tvMaxLabel = dialog.findViewById(R.id.tv_max_label);
        Button btnContinue = dialog.findViewById(R.id.btn_continue);

        // Set the data
        tvDiseaseName.setText(diseaseName);
        // REMOVED: Accuracy display code

        if (severity == null) { // Healthy Case
            layoutSeverity.setVisibility(View.GONE);
            labelDamage.setVisibility(View.GONE);
            seekbarDamage.setVisibility(View.GONE);
            if (tvMinLabel != null) {
                tvMinLabel.setVisibility(View.GONE);
            }
            if (tvMaxLabel != null) {
                tvMaxLabel.setVisibility(View.GONE);
            }
        } else { // Disease Case
            // Normalize and display severity
            String severityLower = severity.toLowerCase();
            tvSeverity.setText(severityLower);

            // Style severity badge based on level
            int backgroundRes = R.drawable.bg_moderate;
            int textColor = Color.parseColor("#F49A47");
            if (severityLower.contains("mild")) {
                backgroundRes = R.drawable.bg_mild;
                textColor = Color.parseColor("#136232");
            } else if (severityLower.contains("moderate")) {
                backgroundRes = R.drawable.bg_moderate;
                textColor = Color.parseColor("#F49A47");
            } else if (severityLower.contains("severe")) {
                backgroundRes = R.drawable.bg_severe;
                textColor = Color.parseColor("#B00020");
            }
            tvSeverity.setBackgroundResource(backgroundRes);
            tvSeverity.setTextColor(textColor);

            // Setup SeekBar for damage percentage
            seekbarDamage.setProgress(20); // Default to 20%

            // Set initial percentage display
            if (tvMinLabel != null) {
                tvMinLabel.setText("20%");
            }

            // SeekBar listener - Update the percentage display dynamically
            seekbarDamage.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    // Update the percentage label as user moves the slider
                    if (tvMinLabel != null) {
                        tvMinLabel.setText(progress + "%");
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {}

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {}
            });
        }

        // Setup continue button to navigate directly to Rescan activity
        btnContinue.setOnClickListener(v -> {
            int damagePercentage = seekbarDamage.getProgress();

            // Calculate severity based on damage percentage
            String calculatedSeverity = calculateSeverityFromDamage(damagePercentage);

            // Close current dialog
            dialog.dismiss();

            // ✅ NEW APPROACH: Save image to temp storage immediately
            if (currentBitmap != null && !currentBitmap.isRecycled()) {
                // Save to temporary storage
                String tempFilePath = saveTempRescanImage(currentBitmap);

                if (tempFilePath != null) {
                    Log.d(TAG, "✅ Rescan image saved to temp storage: " + tempFilePath);

                    // Also set in ImageCache as fallback
                    ImageCache.setCurrentScan(currentBitmap);

                    // Navigate back to Rescan activity with rescan results
                    Intent intent = new Intent(Btn_Rescan.this, Rescan.class);

                    // ✅ RESCAN MODE - Pass rescan data back to Rescan activity
                    intent.putExtra("treatment_index", treatmentIndex);
                    intent.putExtra("paddyLocation", paddyLocation); // Keep SAME paddy location
                    intent.putExtra("diseaseName", originalDisease); // Pass original for reference
                    intent.putExtra("isRescan", true); // Flag that this is a rescan result

                    // New rescan data
                    intent.putExtra("rescanDiseaseName", diseaseName);
                    intent.putExtra("rescanSeverity", calculatedSeverity);
                    intent.putExtra("rescanDamagePercentage", String.valueOf(damagePercentage));
                    intent.putExtra("rescanAccuracy", accuracy); // Still pass for internal storage
                    intent.putExtra("tempImagePath", tempFilePath); // ← Pass temp file path

                    Log.d(TAG, "📊 Returning to Rescan - New Disease: " + diseaseName + " (" + calculatedSeverity + ")");
                    Log.d(TAG, "📍 Same Paddy Location: " + paddyLocation);
                    Log.d(TAG, "🔢 Treatment Index: " + treatmentIndex);
                    Log.d(TAG, "💯 Damage Percentage: " + damagePercentage + "%");
                    Log.d(TAG, "📸 Temp image path: " + tempFilePath);

                    startActivity(intent);
                    finish(); // Close Btn_Rescan to return to Rescan
                } else {
                    Log.e(TAG, "❌ Failed to save temp rescan image");
                    Toast.makeText(Btn_Rescan.this, "Error saving image", Toast.LENGTH_SHORT).show();
                }
            } else {
                Log.e(TAG, "❌ No valid bitmap available for rescan!");
                Toast.makeText(Btn_Rescan.this, "Error: No image available", Toast.LENGTH_SHORT).show();
            }
        });

        // Make dialog cancelable by touching outside
        dialog.setCancelable(true);
        dialog.show();
    }

    /**
     * Save bitmap to temporary storage for rescan
     */
    private String saveTempRescanImage(Bitmap bitmap) {
        try {
            File tempDir = new File(getFilesDir(), "temp_scans");
            if (!tempDir.exists()) {
                boolean created = tempDir.mkdirs();
                Log.d(TAG, "Temp directory created: " + created);
            }

            String fileName = "temp_rescan_" + System.currentTimeMillis() + ".jpg";
            File tempFile = new File(tempDir, fileName);

            FileOutputStream fos = new FileOutputStream(tempFile);
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos);
            fos.close();

            Log.d(TAG, "✅ Temp rescan image saved");
            Log.d(TAG, "File path: " + tempFile.getAbsolutePath());
            Log.d(TAG, "File size: " + (tempFile.length() / 1024) + " KB");

            return tempFile.getAbsolutePath();

        } catch (IOException e) {
            Log.e(TAG, "❌ Error saving temp rescan image", e);
            e.printStackTrace();
            return null;
        }
    }

    // --- Helper methods for loading model and permissions ---
    private MappedByteBuffer loadModelFile() throws IOException {
        AssetFileDescriptor fileDescriptor = this.getAssets().openFd("rice_disease_resnet50_fp16.tflite");
        FileInputStream inputStream = new FileInputStream(fileDescriptor.getFileDescriptor());
        FileChannel fileChannel = inputStream.getChannel();
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, fileDescriptor.getStartOffset(), fileDescriptor.getDeclaredLength());
    }

    private List<String> loadLabels() throws IOException {
        List<String> labelList = new ArrayList<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(this.getAssets().open("labels_resnet50.txt")));
        String line;
        while ((line = reader.readLine()) != null) {
            if (!line.trim().isEmpty()) { // Robustness check from your code
                labelList.add(line.trim());
            }
        }
        reader.close();
        return labelList;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CODE_PERMISSIONS) {
            if (!allPermissionsGranted()) {
                Toast.makeText(this, "Camera permission is required.", Toast.LENGTH_SHORT).show();
                finish();
            } else {
                startCamera();
            }
        }
    }

    private boolean allPermissionsGranted() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Request location permission and start tracking
     */
    private void requestLocationPermissionIfNeeded() {
        locationManager = new CustomLocationManager(this);

        if (!locationManager.hasLocationPermission()) {
            // Show explanation dialog
            new AlertDialog.Builder(this)
                    .setTitle("Location Permission Needed")
                    .setMessage("This app needs location access to record where the scan was taken. This helps track disease spread across your fields.")
                    .setPositiveButton("Grant Permission", (dialog, which) -> {
                        locationManager.requestLocationPermission();
                    })
                    .setNegativeButton("Skip", (dialog, which) -> {
                        Log.d(TAG, "User declined location permission for rescan");
                        // Continue without location
                    })
                    .setCancelable(false)
                    .show();
        } else {
            // Permission already granted, start tracking
            startLocationTracking();
        }
    }

    /**
     * Start getting current GPS location
     */
    private void startLocationTracking() {
        if (locationManager != null) {
            locationManager.getCurrentLocation(new CustomLocationManager.LocationCallback() {
                @Override
                public void onLocationReceived(Location location) {
                    // Cache the location for later use when returning to Rescan
                    LocationCache.cacheLocation(Btn_Rescan.this, location);
                    Log.d(TAG, "✅ GPS location cached for rescan: " + location.getLatitude() + ", " + location.getLongitude() +
                            " (accuracy: " + location.getAccuracy() + "m)");
                }

                @Override
                public void onLocationError(String error) {
                    Log.w(TAG, "⚠️ Location error for rescan: " + error);
                    // Continue without location - not critical
                }
            });
        }
    }

    private void showSnapTipsDialogIfNeeded() {
        // Check if user has disabled snap tips
        boolean dontShowAgain = sharedPreferences.getBoolean("dont_show_snap_tips", false);

        if (!dontShowAgain) {
            showSnapTipsDialog(true); // Show with "Don't show again" option
        } else {
            Log.d(TAG, "Snap tips dialog disabled by user preference");
        }
    }

    /**
     * Show snap tips dialog with correct/incorrect capture examples
     * @param showDontShowAgain Whether to show the "Don't show again" button
     */
    private void showSnapTipsDialog(boolean showDontShowAgain) {
        Dialog tipsDialog = new Dialog(this);
        tipsDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        tipsDialog.setContentView(R.layout.activity_snaptips);

        // Make dialog background transparent
        Window window = tipsDialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            // Set dialog to match parent width with some padding
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = WindowManager.LayoutParams.MATCH_PARENT;
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(params);
        }

        // Find the "Okay" button and set click listener
        TextView btnGotIt = tipsDialog.findViewById(R.id.btn_got_it);
        if (btnGotIt != null) {
            btnGotIt.setOnClickListener(v -> {
                tipsDialog.dismiss();
                Log.d(TAG, "Snap tips dialog closed");
            });
        }

        // Find the "Don't show again" button
        TextView btnDontShow = tipsDialog.findViewById(R.id.btn_dont_show);
        if (btnDontShow != null) {
            if (showDontShowAgain) {
                // Show the button
                btnDontShow.setVisibility(View.VISIBLE);
                btnDontShow.setOnClickListener(v -> {
                    // Save preference
                    sharedPreferences.edit().putBoolean("dont_show_snap_tips", true).apply();
                    tipsDialog.dismiss();
                    Toast.makeText(this, "Snap tips won't show automatically. Access via help button.", Toast.LENGTH_LONG).show();
                    Log.d(TAG, "User disabled snap tips auto-display");
                });
            } else {
                // Hide the button when opened via help button
                btnDontShow.setVisibility(View.GONE);
            }
        }

        // Allow dismissing by touching outside
        tipsDialog.setCancelable(true);

        tipsDialog.show();
        Log.d(TAG, "Snap tips dialog displayed (showDontShowAgain: " + showDontShowAgain + ")");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (tflite != null) {
            tflite.close();
        }
        if (locationManager != null) {
            locationManager.stopLocationUpdates();
        }
    }
}