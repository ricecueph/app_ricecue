package com.example.ricecue;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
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
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.OrtSession.SessionOptions;
import ai.onnxruntime.OrtSession.SessionOptions.OptLevel;

import com.example.ricecue.utils.ImageCache;
import com.example.ricecue.utils.LocationCache;
import com.example.ricecue.utils.CustomLocationManager;

import android.app.AlertDialog;
import android.location.Location;
import android.content.SharedPreferences;
import android.widget.GridLayout;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Nav_Camera extends AppCompatActivity {

    private static final String TAG = "Nav_Camera";
    private static final int REQUEST_CODE_PERMISSIONS = 1001;
    private static final String[] REQUIRED_PERMISSIONS = {Manifest.permission.CAMERA};

    // --- UI and CameraX ---
    private PreviewView previewView;
    private ImageCapture imageCapture;
    private ImageButton btnCapture, btnFlash, btnGallery, btnHelp;
    private Camera camera;
    private boolean isFlashOn = false;

    // --- ONNX Model ---
    private OrtEnvironment ortEnvironment;
    private OrtSession ortSession;
    private List<String> labels;
    private int imageSize = 380;

    // Store the current bitmap for later use
    private Bitmap currentBitmap;

    private ActivityResultLauncher<Intent> galleryLauncher;

    // Location manager for GPS tracking
    private CustomLocationManager locationManager;

    // Firebase and user data
    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private SharedPreferences sharedPreferences;
    private int numberOfFields = 3; // Default to 3 if not found

    // Executor for running ONNX inference on background thread
    private ExecutorService inferenceExecutor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_nav_camera);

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


        // ✅ CRITICAL FIX: Clear any stale bitmap from previous sessions
        ImageCache.clearCurrentScan();
        Log.d(TAG, "Nav_Camera onCreate - cleared any stale image cache from previous session");

        initializeViews();
        setupClickListeners();
        setupGalleryLauncher();

        try {
            loadOnnxModel();
            labels = loadLabels();
        } catch (IOException e) {
            Log.e(TAG, "Error loading ONNX model or labels.", e);
            Toast.makeText(this, "Could not load model. Check file names and location.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        if (allPermissionsGranted()) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS);
        }

        // Initialize Firebase and SharedPreferences
        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        sharedPreferences = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);

        // Load user's number of fields
        loadUserFieldsCount();

        // Initialize executor for background inference
        inferenceExecutor = Executors.newSingleThreadExecutor();

        // 🆕 Request location permission for disease tracking
        requestLocationPermissionIfNeeded();

        // Show snap tips dialog (unless user disabled it)
        showSnapTipsDialogIfNeeded();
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

    // --- Image Analysis using ONNX Runtime ---
    // --- Image Analysis using ONNX Runtime ---
    // --- Image Analysis using ONNX Runtime ---
    private void analyzeImage(Bitmap bitmap) {
        if (ortSession == null || bitmap == null) {
            Toast.makeText(this, "Model or image not ready.", Toast.LENGTH_SHORT).show();
            return;
        }

        // ✅ CRITICAL FIX: Clear old bitmap from cache before storing new one
        ImageCache.clearCurrentScan();
        Log.d(TAG, "Cleared previous image from cache");

        // Store the original bitmap for later use (Firebase upload)
        currentBitmap = bitmap;
        Log.d(TAG, "✅ currentBitmap updated with new bitmap");

        // ✅ CRITICAL FIX: Run inference on background thread to prevent ANR
        if (inferenceExecutor == null || inferenceExecutor.isShutdown()) {
            inferenceExecutor = Executors.newSingleThreadExecutor();
        }

        // ✅ FIX: Create final variable for lambda (must be effectively final)
        final Bitmap originalBitmap = bitmap;

        inferenceExecutor.execute(() -> {
            Bitmap resizedBitmap = null;
            OnnxTensor inputTensor = null;
            OnnxTensor outputTensor = null;
            OrtSession.Result output = null;
            Bitmap processingBitmap = null; // Use separate variable for processing

            try {
                Log.d(TAG, "════════════════════════════════");
                Log.d(TAG, "📸 analyzeImage() CALLED (ONNX)");
                Log.d(TAG, "New bitmap received: " + originalBitmap.getWidth() + "x" + originalBitmap.getHeight());
                Log.d(TAG, "Byte count: " + originalBitmap.getByteCount());
                Log.d(TAG, "════════════════════════════════");

                // ✅ CRITICAL FIX: Ensure bitmap is RGB format (matches sample code)
                if (originalBitmap.getConfig() != Bitmap.Config.ARGB_8888) {
                    Log.d(TAG, "Converting bitmap to ARGB_8888 format (RGB)");
                    processingBitmap = originalBitmap.copy(Bitmap.Config.ARGB_8888, false);
                    // Only recycle if it's not the stored currentBitmap
                    if (originalBitmap != currentBitmap) {
                        originalBitmap.recycle();
                    }
                } else {
                    processingBitmap = originalBitmap;
                }
                Log.d(TAG, "✅ Bitmap format: " + processingBitmap.getConfig() + " (RGB ready)");

                // Step 1: Resize the image to the model's expected input size.
                resizedBitmap = Bitmap.createScaledBitmap(processingBitmap, imageSize, imageSize, true);
                Log.d(TAG, "Resized bitmap: " + resizedBitmap.getWidth() + "x" + resizedBitmap.getHeight());

                // Step 2: Convert bitmap to float array with EfficientNet preprocessing
                float[] inputBuffer = bitmapToFloatArray(resizedBitmap);
                Log.d(TAG, "Input buffer size: " + inputBuffer.length + " (expected: " + (imageSize * imageSize * 3) + ")");

                // Step 3: Get input tensor name from model
                String inputName = ortSession.getInputNames().iterator().next();
                Log.d(TAG, "Input tensor name: " + inputName);

                // Step 4: Use fixed input shape [1, 380, 380, 3] for NHWC format
                // This matches the model's expected input format (EfficientNetB4 uses 380x380)
                long[] inputShape = new long[]{1, imageSize, imageSize, 3}; // NHWC: [batch, height, width, channels]
                Log.d(TAG, "Using input shape: " + java.util.Arrays.toString(inputShape));

                // Step 5: Convert float array to FloatBuffer (required by ONNX Runtime)
                FloatBuffer floatBuffer = FloatBuffer.wrap(inputBuffer);

                // Step 6: Create ONNX tensor
                inputTensor = OnnxTensor.createTensor(ortEnvironment, floatBuffer, inputShape);
                Log.d(TAG, "✅ Input tensor created");

                // Step 7: Run inference (now on background thread - prevents ANR)
                long startTime = System.currentTimeMillis();
                output = ortSession.run(Collections.singletonMap(inputName, inputTensor));
                long inferenceTime = System.currentTimeMillis() - startTime;
                Log.d(TAG, "✅ Inference completed in " + inferenceTime + "ms");

                // Step 8: Extract results
                outputTensor = (OnnxTensor) output.get(0);

                // ✅ CRITICAL: Handle output tensor shape - might be [1, 6] or [6]
                long[] outputShape = outputTensor.getInfo().getShape();
                Log.d(TAG, "Output tensor shape: " + java.util.Arrays.toString(outputShape));

                FloatBuffer outputFloatBuffer = outputTensor.getFloatBuffer();
                float[] scores = new float[(int) outputTensor.getInfo().getShape()[outputShape.length - 1]];
                outputFloatBuffer.get(scores);

                // ✅ CRITICAL: Verify output matches expected 6 classes
                int expectedClasses = 6; // Your model has 6 classes
                int actualOutputSize = scores.length;

                Log.d(TAG, "Output scores length: " + actualOutputSize);
                Log.d(TAG, "Expected classes: " + expectedClasses);
                Log.d(TAG, "Labels count: " + labels.size());

                // Verify output array length matches expected classes
                if (actualOutputSize == expectedClasses) {
                    Log.d(TAG, "✅ Output size matches expected 6 classes");
                } else {
                    Log.w(TAG, "⚠️ Output size: " + actualOutputSize + ", Expected: " + expectedClasses);
                    Log.w(TAG, "⚠️ This may cause issues - verify model conversion");
                }

                // Verify labels count matches
                if (labels.size() != expectedClasses) {
                    Log.w(TAG, "⚠️ Labels count (" + labels.size() + ") doesn't match expected classes (" + expectedClasses + ")");
                }

                // Log all scores for debugging
                Log.d(TAG, "════════════════════════════════");
                Log.d(TAG, "All class scores:");
                for (int i = 0; i < Math.min(scores.length, labels.size()); i++) {
                    String labelName = i < labels.size() ? labels.get(i) : "Unknown";
                    Log.d(TAG, "  [" + i + "] " + labelName + ": " + scores[i] + " (" + (scores[i] * 100) + "%)");
                }
                Log.d(TAG, "════════════════════════════════");

                // Find max score
                float maxScore = scores[0];
                int maxIndex = 0;
                for (int i = 1; i < Math.min(scores.length, labels.size()); i++) {
                    if (scores[i] > maxScore) {
                        maxScore = scores[i];
                        maxIndex = i;
                    }
                }
                Log.d(TAG, "✅ Predicted class: [" + maxIndex + "] " + labels.get(maxIndex) + " (confidence: " + (maxScore * 100) + "%)");

                // Step 9: Process results on UI thread
                float[] finalScores = scores.clone(); // Clone array for UI thread
                runOnUiThread(() -> processResult(finalScores));

                Log.d(TAG, "✅ Resources cleaned up");

            } catch (Exception e) {
                Log.e(TAG, "❌ Error running ONNX model inference.", e);
                e.printStackTrace();
                runOnUiThread(() -> {
                    Toast.makeText(Nav_Camera.this, "Error during analysis: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            } finally {
                // ✅ CRITICAL FIX: Always clean up resources, even if exception occurs
                try {
                    if (inputTensor != null) {
                        inputTensor.close();
                    }
                    if (outputTensor != null) {
                        outputTensor.close();
                    }
                    if (output != null) {
                        output.close();
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error cleaning up ONNX resources", e);
                }

                // ✅ CRITICAL FIX: Recycle resized bitmap to free memory
                if (resizedBitmap != null && !resizedBitmap.isRecycled()) {
                    resizedBitmap.recycle();
                    Log.d(TAG, "✅ Resized bitmap recycled");
                }

                // ✅ FIX: Recycle processingBitmap if it was created (copied)
                if (processingBitmap != null && processingBitmap != originalBitmap && !processingBitmap.isRecycled()) {
                    processingBitmap.recycle();
                    Log.d(TAG, "✅ Processing bitmap recycled");
                }
            }
        });
    }

    /**
     * Convert Bitmap to float array normalized to [0, 1]
     * Matches TFLite TensorImage.load() behavior exactly
     * Format: NHWC [batch, height, width, channels] = [1, 380, 380, 3]
     */
    /**
     * Convert Bitmap to float array with RAW pixel values [0, 255]
     * CRITICAL: The ONNX model already contains preprocess_input layer inside it!
     * Therefore, we must send RAW pixel values [0, 255], NOT preprocessed values.
     *
     * The model expects:
     * - Raw pixel values: [0.0, 255.0] (NOT normalized, NOT scaled)
     * - RGB channel order
     * - NHWC format: [batch, height, width, channels]
     */
    private float[] bitmapToFloatArray(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int pixelsCount = width * height;
        float[] floatArray = new float[pixelsCount * 3]; // RGB = 3 channels

        int[] pixels = new int[pixelsCount];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);

        // Convert to float array in NHWC format with RAW pixel values
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int pixel = pixels[y * width + x];

                // Extract RGB values (0-255 range) - keep as RAW values, NO preprocessing!
                // The ONNX model has preprocess_input layer built-in, so it expects [0, 255]
                float r = ((pixel >> 16) & 0xFF);
                float g = ((pixel >> 8) & 0xFF);
                float b = (pixel & 0xFF);

                // ✅ CRITICAL: NO preprocessing! Send raw pixel values [0, 255]
                // The model's preprocess_input layer will handle normalization

                // Store in RGB order, NHWC format: [batch, height, width, channel]
                int index = (y * width + x) * 3;
                floatArray[index] = r;     // R (first channel)
                floatArray[index + 1] = g; // G (second channel)
                floatArray[index + 2] = b; // B (third channel)
            }
        }

        // Log sample values from different parts of the image
        int sampleIndex1 = 0; // First pixel
        int sampleIndex2 = (height / 2 * width + width / 2) * 3; // Center pixel
        Log.d(TAG, "✅ Raw pixel values sent to model (NO preprocessing - model has preprocess_input layer)");
        Log.d(TAG, "Expected range: [0.0, 255.0] (raw pixel values)");
        Log.d(TAG, "Sample pixel [0,0]: R=" + floatArray[sampleIndex1] +
                ", G=" + floatArray[sampleIndex1 + 1] + ", B=" + floatArray[sampleIndex1 + 2]);
        Log.d(TAG, "Sample pixel [center]: R=" + floatArray[sampleIndex2] +
                ", G=" + floatArray[sampleIndex2 + 1] + ", B=" + floatArray[sampleIndex2 + 2]);
        Log.d(TAG, "Channel order: RGB");

        return floatArray;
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

        // ✅ Check for healthy (handle both "Healthy" and "healthy_updated")
        if (predictedLabel.equalsIgnoreCase("Healthy") ||
                predictedLabel.equalsIgnoreCase("healthy_updated")) {
            diseaseName = "Healthy";
            severity = null;
        } else {
            // ✅ Labels don't have severity, so disease name is the full label
            diseaseName = predictedLabel;
            severity = null; // Severity will be calculated from damage percentage
        }

        // ✅ Format disease name from underscore format to proper display format
        diseaseName = formatDiseaseNameForDisplay(diseaseName);

        // Show popup dialog instead of launching new activity
        showResultsPopup(diseaseName, accuracy, severity);
    }

    /**
     * Format disease name from label format (with underscores) to display format
     * Examples:
     * - bacterial_leaf_blight → Bacterial Leaf Blight
     * - brown_spot → Brown Spot
     * - sheath_blight → Sheath Blight
     * - rice_blast → Rice Blast
     * - tungro → Tungro
     */
    private String formatDiseaseNameForDisplay(String diseaseName) {
        if (diseaseName == null) return "Unknown";

        // Handle healthy cases
        if (diseaseName.equalsIgnoreCase("Healthy") ||
                diseaseName.equalsIgnoreCase("healthy_updated")) {
            return "Healthy";
        }

        // Replace underscores with spaces and capitalize words
        String[] words = diseaseName.split("_");
        StringBuilder formatted = new StringBuilder();

        for (int i = 0; i < words.length; i++) {
            if (words[i].trim().isEmpty()) continue;

            if (formatted.length() > 0) {
                formatted.append(" ");
            }

            // Capitalize first letter, lowercase the rest
            String word = words[i].trim();
            if (word.length() > 0) {
                formatted.append(word.substring(0, 1).toUpperCase());
                if (word.length() > 1) {
                    formatted.append(word.substring(1).toLowerCase());
                }
            }
        }

        return formatted.toString();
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

    /**
     * Update severity TextView display based on damage percentage
     */
    private void updateSeverityFromDamage(TextView tvSeverity, int damagePercentage) {
        if (tvSeverity == null) return;

        String calculatedSeverity = calculateSeverityFromDamage(damagePercentage);
        String severityLower = calculatedSeverity.toLowerCase();

        // Update severity text
        tvSeverity.setText(severityLower);

        // Style severity badge based on calculated level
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
        // REMOVED: TextView tvAccuracy = dialog.findViewById(R.id.tv_accuracy);

        LinearLayout layoutSeverity = dialog.findViewById(R.id.layout_severity);
        TextView labelDamage = dialog.findViewById(R.id.label_damage);

        SeekBar seekbarDamage = dialog.findViewById(R.id.seekbar_damage);
        TextView tvMinLabel = dialog.findViewById(R.id.tv_min_label);
        TextView tvMaxLabel = dialog.findViewById(R.id.tv_max_label);
        Button btnContinue = dialog.findViewById(R.id.btn_continue);

        // Set the data
        tvDiseaseName.setText(diseaseName);
        // REMOVED: Accuracy display code

        // ✅ Hide severity layout - severity is calculated from damage percentage only
        layoutSeverity.setVisibility(View.GONE);

        // ✅ Check if Healthy by disease name, not by severity (since severity is null for diseases)
        boolean isHealthy = diseaseName != null &&
                (diseaseName.equalsIgnoreCase("Healthy") ||
                        diseaseName.equalsIgnoreCase("healthy_updated"));

        if (isHealthy) { // Healthy Case
            labelDamage.setVisibility(View.GONE);
            seekbarDamage.setVisibility(View.GONE);
            if (tvMinLabel != null) {
                tvMinLabel.setVisibility(View.GONE);
            }
            if (tvMaxLabel != null) {
                tvMaxLabel.setVisibility(View.GONE);
            }
        } else { // Disease Case
            // ✅ Show damage-related views for disease cases
            labelDamage.setVisibility(View.VISIBLE);
            seekbarDamage.setVisibility(View.VISIBLE);
            if (tvMinLabel != null) {
                tvMinLabel.setVisibility(View.VISIBLE);
            }
            if (tvMaxLabel != null) {
                tvMaxLabel.setVisibility(View.VISIBLE);
            }

            // Setup SeekBar for damage percentage
            seekbarDamage.setProgress(20); // Default to 20%

            // Set initial percentage display
            if (tvMinLabel != null) {
                tvMinLabel.setText("20%");
            }

            // ✅ Helper method to update severity display based on damage percentage
            final TextView finalTvSeverity = tvSeverity;

            // ✅ Set initial severity based on default 20% damage
            updateSeverityFromDamage(finalTvSeverity, 20);

            // ✅ SeekBar listener - Update both percentage AND severity display dynamically
            seekbarDamage.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    // Update percentage display
                    if (tvMinLabel != null) {
                        tvMinLabel.setText(progress + "%");
                    }

                    // ✅ Update severity badge based on damage percentage
                    if (fromUser) {
                        updateSeverityFromDamage(finalTvSeverity, progress);
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {}

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    // ✅ Update severity when user releases the SeekBar
                    int progress = seekBar.getProgress();
                    updateSeverityFromDamage(finalTvSeverity, progress);
                }
            });
        }

        // Setup continue button to open paddy selection popup
        btnContinue.setOnClickListener(v -> {
            int damagePercentage = seekbarDamage.getProgress();

            // Calculate severity based on damage percentage
            String calculatedSeverity = calculateSeverityFromDamage(damagePercentage);

            // Close current dialog
            dialog.dismiss();

            // Show paddy selection popup with calculated severity
            showPaddySelectionPopup(diseaseName, calculatedSeverity, String.valueOf(damagePercentage), accuracy);
        });

        // Make dialog cancelable by touching outside
        dialog.setCancelable(true);
        dialog.show();
    }

    // NEW: Show paddy selection popup with dynamic paddy creation
    @SuppressLint("NewApi")
    private void showPaddySelectionPopup(String diseaseName, String severity, String damagePercentage, int accuracy) {
        Dialog paddyDialog = new Dialog(this);
        paddyDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        paddyDialog.setContentView(R.layout.activity_paddy_results);

        // Make dialog background transparent and set custom width
        Window window = paddyDialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            // Set custom width (85% of screen width)
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.85);
            params.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(params);
        }

        // Get the GridLayout container
        GridLayout paddyContainer = paddyDialog.findViewById(R.id.paddy_container);

        // Clear existing hardcoded views (remove the 3 default paddies)
        paddyContainer.removeAllViews();

        // Set column count based on number of fields (3 columns max for better layout)
        paddyContainer.setColumnCount(3);

        // Dynamically create paddy items based on numberOfFields
        for (int i = 1; i <= numberOfFields; i++) {
            final int paddyNumber = i;
            final String paddyName = "Paddy " + paddyNumber;

            // Create LinearLayout for each paddy item
            LinearLayout paddyItem = new LinearLayout(this);
            GridLayout.LayoutParams layoutParams = new GridLayout.LayoutParams();
            layoutParams.width = 0;
            layoutParams.height = GridLayout.LayoutParams.WRAP_CONTENT;
            layoutParams.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            layoutParams.setMargins(
                    (int) (8 * getResources().getDisplayMetrics().density),
                    (int) (8 * getResources().getDisplayMetrics().density),
                    (int) (8 * getResources().getDisplayMetrics().density),
                    (int) (8 * getResources().getDisplayMetrics().density)
            );
            paddyItem.setLayoutParams(layoutParams);
            paddyItem.setOrientation(LinearLayout.VERTICAL);
            paddyItem.setGravity(android.view.Gravity.CENTER);

            // Create ImageView for paddy icon
            ImageView paddyImage = new ImageView(this);
            LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(
                    (int) (80 * getResources().getDisplayMetrics().density),
                    (int) (80 * getResources().getDisplayMetrics().density)
            );
            paddyImage.setLayoutParams(imageParams);
            paddyImage.setImageResource(R.drawable.paddy123);
            paddyImage.setBackgroundResource(R.drawable.paddy_selector_background);
            int padding = (int) (8 * getResources().getDisplayMetrics().density);
            paddyImage.setPadding(padding, padding, padding, padding);
            paddyImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
            paddyImage.setClickable(true);
            paddyImage.setFocusable(true);
            paddyImage.setContentDescription(paddyName);

            // Create TextView for paddy label
            TextView paddyLabel = new TextView(this);
            LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            textParams.topMargin = (int) (8 * getResources().getDisplayMetrics().density);
            paddyLabel.setLayoutParams(textParams);
            paddyLabel.setText(paddyName);
            paddyLabel.setTypeface(getResources().getFont(R.font.poppins));
            paddyLabel.setTextSize(14);
            paddyLabel.setTextColor(Color.parseColor("#136232"));
            paddyLabel.setTypeface(paddyLabel.getTypeface(), android.graphics.Typeface.BOLD);
            paddyLabel.setGravity(android.view.Gravity.CENTER);

            // Add click listener
            View.OnClickListener paddyClickListener = v -> {
                // Reset all selections in the container
                for (int j = 0; j < paddyContainer.getChildCount(); j++) {
                    View child = paddyContainer.getChildAt(j);
                    if (child instanceof LinearLayout) {
                        LinearLayout item = (LinearLayout) child;
                        if (item.getChildCount() > 0 && item.getChildAt(0) instanceof ImageView) {
                            ((ImageView) item.getChildAt(0)).setSelected(false);
                        }
                    }
                }

                // Set selected paddy
                paddyImage.setSelected(true);
                Toast.makeText(Nav_Camera.this, paddyName + " selected", Toast.LENGTH_SHORT).show();

                // Close the paddy dialog
                paddyDialog.dismiss();

                // ✅ SPECIAL HANDLING FOR HEALTHY CASES
                if (diseaseName != null && diseaseName.equalsIgnoreCase("Healthy")) {
                    Log.d(TAG, "🌱 Healthy case detected - saving to history and going to dashboard");
                    Log.d(TAG, "currentBitmap state: " +
                            (currentBitmap == null ? "NULL" :
                                    (currentBitmap.isRecycled() ? "RECYCLED" :
                                            "VALID (" + currentBitmap.getWidth() + "x" + currentBitmap.getHeight() + ")")));

                    // ✅ CRITICAL: Ensure bitmap is still valid before saving
                    if (currentBitmap != null && !currentBitmap.isRecycled()) {
                        Log.d(TAG, "✅ currentBitmap is VALID for Healthy scan");
                        Log.d(TAG, "Bitmap dimensions: " + currentBitmap.getWidth() + "x" + currentBitmap.getHeight());
                        Log.d(TAG, "Bitmap config: " + currentBitmap.getConfig());
                        Log.d(TAG, "Bitmap hashCode: " + currentBitmap.hashCode());

                        // Save Healthy record to history (non-clickable)
                        saveHealthyToHistory(paddyName, accuracy);

                        // Show success message
                        Toast.makeText(Nav_Camera.this, "✅ Healthy rice detected! Record saved.", Toast.LENGTH_LONG).show();
                    } else {
                        Log.e(TAG, "❌ currentBitmap is null or recycled - cannot save Healthy scan!");
                        Log.e(TAG, "currentBitmap: " + (currentBitmap == null ? "NULL" : "RECYCLED"));
                        Toast.makeText(Nav_Camera.this, "⚠️ Error: Image lost. Please try again.", Toast.LENGTH_LONG).show();
                    }

                    // Navigate directly to main dashboard (Dashboard.class, not Dashb_Treatment)
                    Intent dashboardIntent = new Intent(Nav_Camera.this, Dashboard.class);
                    dashboardIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(dashboardIntent);
                    finish();

                    return; // Exit early for Healthy cases
                }

                // ✅ NORMAL DISEASE CASES - Save image and go to Result
                if (currentBitmap != null && !currentBitmap.isRecycled()) {
                    // Save to temporary storage right now
                    String tempFilePath = saveTempImage(currentBitmap);

                    if (tempFilePath != null) {
                        Log.d(TAG, "✅ Image saved to temp storage: " + tempFilePath);
                        Log.d(TAG, "Image dimensions: " + currentBitmap.getWidth() + "x" + currentBitmap.getHeight());

                        // Also set in ImageCache as fallback (for backward compatibility)
                        ImageCache.setCurrentScan(currentBitmap);

                        // Navigate to Result activity with file path
                        Intent intent = new Intent(Nav_Camera.this, Result.class);
                        intent.putExtra("diseaseName", diseaseName);
                        intent.putExtra("severity", severity);
                        intent.putExtra("damagePercentage", damagePercentage);
                        intent.putExtra("accuracy", accuracy);
                        intent.putExtra("selectedPaddy", paddyName);
                        intent.putExtra("tempImagePath", tempFilePath);  // ← Pass file path

                        startActivity(intent);

                        // Clear cache after navigation
                        currentBitmap = null;
                    } else {
                        Log.e(TAG, "❌ Failed to save temp image");
                        Toast.makeText(Nav_Camera.this, "Error saving image", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    Log.e(TAG, "❌ No valid bitmap available! " +
                            (currentBitmap == null ? "Bitmap is null" : "Bitmap is recycled"));
                    Toast.makeText(Nav_Camera.this, "Error: No image available", Toast.LENGTH_SHORT).show();
                }
            };

            paddyImage.setOnClickListener(paddyClickListener);
            paddyItem.setOnClickListener(paddyClickListener);

            // Add ImageView and TextView to the LinearLayout
            paddyItem.addView(paddyImage);
            paddyItem.addView(paddyLabel);

            // Add the paddy item to the container
            paddyContainer.addView(paddyItem);
        }

        // Handle "Add Paddy" button - dynamically add new paddy field
        LinearLayout btnAddPaddy = paddyDialog.findViewById(R.id.btn_add_paddy);
        if (btnAddPaddy != null) {
            btnAddPaddy.setOnClickListener(v -> {
                // Check if we're at the maximum (20 fields)
                if (numberOfFields >= 20) {
                    Toast.makeText(this, "Maximum 20 paddy fields allowed", Toast.LENGTH_SHORT).show();
                    return;
                }

                // Show confirmation dialog
                new AlertDialog.Builder(this)
                        .setTitle("Add New Paddy Field")
                        .setMessage("Add Paddy " + (numberOfFields + 1) + " to your field list?\n\nThis will be saved to your profile.")
                        .setPositiveButton("Add", (dialog, which) -> {
                            addNewPaddyField(paddyDialog, diseaseName, severity, damagePercentage, accuracy);
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        }

        // Make dialog cancelable by touching outside
        paddyDialog.setCancelable(true);
        paddyDialog.show();
    }

    /**
     * Add a new paddy field to the user's profile
     */
    private void addNewPaddyField(Dialog currentDialog, String diseaseName, String severity, String damagePercentage, int accuracy) {
        // Get user ID from SharedPreferences or FirebaseAuth
        String userId = sharedPreferences.getString("userId", null);
        if (userId == null) {
            FirebaseUser currentUser = mAuth.getCurrentUser();
            if (currentUser != null) {
                userId = currentUser.getUid();
            }
        }

        if (userId == null) {
            Toast.makeText(this, "Error: User not logged in", Toast.LENGTH_SHORT).show();
            return;
        }

        // Increment the field count
        int newFieldCount = numberOfFields + 1;

        // Show progress toast
        Toast.makeText(this, "Adding Paddy " + newFieldCount + "...", Toast.LENGTH_SHORT).show();

        // Update Firestore
        db.collection("users").document(userId)
                .update("numberOfFields", String.valueOf(newFieldCount))
                .addOnSuccessListener(aVoid -> {
                    // Update local variable
                    numberOfFields = newFieldCount;

                    // Close current dialog
                    currentDialog.dismiss();

                    // Recreate the dialog with new field
                    showPaddySelectionPopup(diseaseName, severity, damagePercentage, accuracy);

                    // Show success message
                    Toast.makeText(this, "✅ Paddy " + newFieldCount + " added successfully!", Toast.LENGTH_SHORT).show();

                    Log.d(TAG, "✅ Field count updated to: " + newFieldCount);
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "❌ Failed to add paddy: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    Log.e(TAG, "Error updating numberOfFields", e);
                });
    }

    // --- Helper methods for loading model and permissions ---
    private void loadOnnxModel() throws IOException {
        try {
            ortEnvironment = OrtEnvironment.getEnvironment();
            SessionOptions sessionOptions = new SessionOptions();

            // Set optimization level for better performance
            sessionOptions.setOptimizationLevel(OptLevel.ALL_OPT);

            Log.d(TAG, "Loading ONNX model from assets...");

            // Load model from assets
            InputStream modelInputStream = this.getAssets().open("efficientnetb4_rice_fourth20251124_121625.onnx");
            byte[] modelBytes = new byte[modelInputStream.available()];
            int bytesRead = modelInputStream.read(modelBytes);
            modelInputStream.close();

            if (bytesRead != modelBytes.length) {
                throw new IOException("Failed to read complete model file");
            }

            Log.d(TAG, "Model file size: " + (modelBytes.length / 1024) + " KB");

            // Create ONNX session
            ortSession = ortEnvironment.createSession(modelBytes, sessionOptions);

            // Log model info
            Log.d(TAG, "✅ ONNX model loaded successfully");
            Log.d(TAG, "Input names: " + ortSession.getInputNames());
            Log.d(TAG, "Output names: " + ortSession.getOutputNames());

            // Log input/output tensor names
            String inputName = ortSession.getInputNames().iterator().next();
            String outputName = ortSession.getOutputNames().iterator().next();
            Log.d(TAG, "Input tensor name: " + inputName);
            Log.d(TAG, "Output tensor name: " + outputName);
            Log.d(TAG, "Expected input shape: [1, 380, 380, 3] (NHWC format)");
            Log.d(TAG, "Expected output shape: [1, 6] or [6] (6 classes)");

        } catch (IOException e) {
            Log.e(TAG, "❌ Error loading ONNX model file", e);
            throw e;
        } catch (Exception e) {
            Log.e(TAG, "❌ Error creating ONNX session", e);
            throw new IOException("Failed to create ONNX session: " + e.getMessage(), e);
        }
    }

    private List<String> loadLabels() throws IOException {
        List<String> labelList = new ArrayList<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(this.getAssets().open("labels_onnxfirst.txt")));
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
     * Save bitmap to temporary storage immediately after capture
     * This prevents memory issues with ImageCache and ensures each scan has a unique file
     */
    private String saveTempImage(Bitmap bitmap) {
        try {
            // Create temp directory
            File tempDir = new File(getFilesDir(), "temp_scans");
            if (!tempDir.exists()) {
                boolean created = tempDir.mkdirs();
                Log.d(TAG, "Temp directory created: " + created);
            }

            // Create unique filename with timestamp
            String fileName = "temp_scan_" + System.currentTimeMillis() + ".jpg";
            File tempFile = new File(tempDir, fileName);

            // Save bitmap to file with high quality
            FileOutputStream fos = new FileOutputStream(tempFile);
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos);
            fos.close();

            Log.d(TAG, "✅ Temp image saved successfully");
            Log.d(TAG, "File path: " + tempFile.getAbsolutePath());
            Log.d(TAG, "File size: " + (tempFile.length() / 1024) + " KB");

            return tempFile.getAbsolutePath();

        } catch (IOException e) {
            Log.e(TAG, "❌ Error saving temp image", e);
            e.printStackTrace();
            return null;
        }
    }

    /**
     * Load the user's number of fields from Firestore
     */
    private void loadUserFieldsCount() {
        // Get user ID from SharedPreferences or FirebaseAuth
        String userId = sharedPreferences.getString("userId", null);

        if (userId == null) {
            FirebaseUser currentUser = mAuth.getCurrentUser();
            if (currentUser != null) {
                userId = currentUser.getUid();
            }
        }

        if (userId == null) {
            Log.w(TAG, "No user ID found. Using default number of fields (3)");
            return;
        }

        // Fetch user data from Firestore
        db.collection("users").document(userId).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists()) {
                        String numFieldsStr = documentSnapshot.getString("numberOfFields");
                        if (numFieldsStr != null && !numFieldsStr.isEmpty()) {
                            try {
                                // Handle "10+" case
                                if (numFieldsStr.equals("10+")) {
                                    numberOfFields = 10;
                                } else {
                                    numberOfFields = Integer.parseInt(numFieldsStr);
                                }
                                Log.d(TAG, "✅ User has " + numberOfFields + " fields registered");
                            } catch (NumberFormatException e) {
                                Log.w(TAG, "Invalid numberOfFields format: " + numFieldsStr);
                            }
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error loading user fields count", e);
                });
    }

    /**
     * Request location permission for precise disease tracking
     */
    private void requestLocationPermissionIfNeeded() {
        locationManager = new CustomLocationManager(this);

        if (!locationManager.hasLocationPermission()) {
            // Show explanation dialog
            new AlertDialog.Builder(this)
                    .setTitle("Location Permission Needed")
                    .setMessage("RiceCue needs your location to track disease outbreaks and help identify affected areas.\n\nYour location will only be used when you scan diseases.")
                    .setPositiveButton("Allow", (dialog, which) -> {
                        locationManager.requestLocationPermission();
                    })
                    .setNegativeButton("Skip", (dialog, which) -> {
                        Toast.makeText(this, "Disease location will be based on your registered address", Toast.LENGTH_LONG).show();
                    })
                    .setCancelable(false)
                    .show();
        } else if (locationManager.hasLocationPermission() && !locationManager.isLocationServicesEnabled()) {
            // Permission granted but GPS is off
            new AlertDialog.Builder(this)
                    .setTitle("Enable GPS")
                    .setMessage("GPS is currently disabled. Enable it for precise disease location tracking?")
                    .setPositiveButton("Enable", (dialog, which) -> {
                        Intent intent = new Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS);
                        startActivity(intent);
                    })
                    .setNegativeButton("Skip", (dialog, which) -> {
                        Toast.makeText(this, "Will use registered address for location", Toast.LENGTH_SHORT).show();
                    })
                    .show();
        } else {
            // Permission granted and GPS enabled
            Log.d(TAG, "✅ Location permission granted and GPS enabled");
            // Start location tracking to warm up GPS
            startLocationTracking();
        }
    }

    /**
     * Start location tracking to warm up GPS for later use
     */
    private void startLocationTracking() {
        if (locationManager != null) {
            locationManager.getCurrentLocation(new CustomLocationManager.LocationCallback() {
                @Override
                public void onLocationReceived(Location location) {
                    // Cache the location for later use in Result.java and Treatment.java
                    LocationCache.cacheLocation(Nav_Camera.this, location);
                    Log.d(TAG, "✅ GPS location cached: " + location.getLatitude() + ", " + location.getLongitude() +
                            " (accuracy: " + location.getAccuracy() + "m)");
                }

                @Override
                public void onLocationError(String error) {
                    Log.w(TAG, "⚠️ GPS unavailable: " + error);
                    Toast.makeText(Nav_Camera.this, "GPS unavailable. Will use registered address.", Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    /**
     * Save Healthy record to history as non-clickable
     */
    private void saveHealthyToHistory(String paddyName, int accuracy) {
        Log.d(TAG, "=== Saving Healthy record to history ===");

        // Get user ID
        String userId = sharedPreferences.getString("userId", null);
        if (userId == null) {
            FirebaseUser currentUser = mAuth.getCurrentUser();
            if (currentUser != null) {
                userId = currentUser.getUid();
            }
        }

        if (userId == null) {
            Log.e(TAG, "❌ No user ID found for saving Healthy record");
            return;
        }

        // Get BOTH history and treatment counts to find the true maximum index
        SharedPreferences historyPrefs = getSharedPreferences("history_" + userId, MODE_PRIVATE);
        SharedPreferences treatmentPrefs = getSharedPreferences("treatment_history_" + userId, MODE_PRIVATE);

        int historyCount = historyPrefs.getInt("history_count", 0);
        int treatmentCount = treatmentPrefs.getInt("treatment_count", 0);

        // Use the MAXIMUM of both counts to avoid index collisions
        int maxCount = Math.max(historyCount, treatmentCount);
        int newIndex = maxCount + 1;

        Log.d(TAG, "════════════════════════════════");
        Log.d(TAG, "🌱 Saving HEALTHY record");
        Log.d(TAG, "history_count: " + historyCount);
        Log.d(TAG, "treatment_count: " + treatmentCount);
        Log.d(TAG, "maxCount: " + maxCount);
        Log.d(TAG, "Initial newIndex for Healthy: " + newIndex);

        // ✅ CRITICAL SAFETY CHECK: Find the first truly empty index
        // Check BOTH history and treatment prefs to ensure no collision
        int searchIndex = newIndex;
        int maxSearchAttempts = 100; // Safety limit to prevent infinite loops
        int attempts = 0;

        while (attempts < maxSearchAttempts) {
            String existingHistoryDisease = historyPrefs.getString("disease_name_" + searchIndex, "");
            String existingTreatmentDisease = treatmentPrefs.getString("disease_name_" + searchIndex, "");

            // Index is truly empty only if BOTH prefs have no data at this index
            if (existingHistoryDisease.isEmpty() && existingTreatmentDisease.isEmpty()) {
                newIndex = searchIndex;
                Log.d(TAG, "✅ Found empty index: " + newIndex);
                break;
            }

            // Index is occupied
            Log.w(TAG, "⚠️ Index " + searchIndex + " is occupied:");
            if (!existingHistoryDisease.isEmpty()) {
                Log.w(TAG, "  history_: " + existingHistoryDisease);
            }
            if (!existingTreatmentDisease.isEmpty()) {
                Log.w(TAG, "  treatment_history_: " + existingTreatmentDisease);
            }

            searchIndex++;
            attempts++;
        }

        if (attempts >= maxSearchAttempts) {
            Log.e(TAG, "❌ ERROR: Could not find empty index after " + maxSearchAttempts + " attempts!");
            Toast.makeText(this, "Error: Too many scan records. Please contact support.", Toast.LENGTH_LONG).show();
            return;
        }

        Log.d(TAG, "Final index for Healthy: " + newIndex);
        Log.d(TAG, "════════════════════════════════");

        long timestamp = System.currentTimeMillis();

        // Save Healthy record to history SharedPreferences ONLY (not treatment_history)
        SharedPreferences.Editor historyEditor = historyPrefs.edit();
        historyEditor.putString("disease_name_" + newIndex, "Healthy");
        historyEditor.putString("severity_" + newIndex, ""); // No severity for Healthy
        historyEditor.putString("damage_percentage_" + newIndex, "0"); // No damage for Healthy
        historyEditor.putString("treatment_text_" + newIndex, ""); // No treatment needed
        historyEditor.putLong("timestamp_" + newIndex, timestamp);
        historyEditor.putInt("accuracy_" + newIndex, accuracy);
        historyEditor.putString("paddy_location_" + newIndex, paddyName);
        historyEditor.putString("status_" + newIndex, "healthy"); // Special status for Healthy
        historyEditor.putInt("history_count", newIndex);
        historyEditor.apply();

        Log.d(TAG, "✅ Healthy record saved to history_" + userId + " at index: " + newIndex);
        Log.d(TAG, "Updated history_count to: " + newIndex);

        // ❌ DO NOT save Healthy records to treatment_history (they don't need treatment!)
        // Update treatment_count to match history_count to prevent future index conflicts
        treatmentPrefs.edit().putInt("treatment_count", newIndex).apply();
        Log.d(TAG, "✅ Updated treatment_count to: " + newIndex + " (synchronized with history)");

        // 🔥 Upload Healthy record to Firestore
        saveHealthyToFirestore(newIndex, paddyName, accuracy, timestamp, userId);
    }

    /**
     * Upload Healthy record to Firestore for cloud sync
     */
    private void saveHealthyToFirestore(int historyIndex, String paddyName, int accuracy, long timestamp, String userId) {
        Log.d(TAG, "════════════════════════════════");
        Log.d(TAG, "🔥 Uploading Healthy record to Firestore");
        Log.d(TAG, "historyIndex: " + historyIndex);
        Log.d(TAG, "paddyName: " + paddyName);
        Log.d(TAG, "userId: " + userId);

        // First, save the image to local storage and upload to Firebase Storage
        if (currentBitmap != null && !currentBitmap.isRecycled()) {
            Log.d(TAG, "📸 currentBitmap is VALID for saving Healthy image");
            Log.d(TAG, "Bitmap hashCode: " + currentBitmap.hashCode());
            Log.d(TAG, "Dimensions: " + currentBitmap.getWidth() + "x" + currentBitmap.getHeight());
            Log.d(TAG, "Byte count: " + currentBitmap.getByteCount());
            Log.d(TAG, "Config: " + currentBitmap.getConfig());
            Log.d(TAG, "Saving to historyIndex: " + historyIndex);

            com.example.ricecue.sync.ImageSyncManager syncManager =
                    com.example.ricecue.sync.ImageSyncManager.getInstance(this);

            // Use saveImage() which handles both local storage and Firebase upload
            syncManager.saveImage(currentBitmap, "Healthy", "", historyIndex,
                    new com.example.ricecue.sync.ImageSyncManager.SaveCallback() {
                        @Override
                        public void onSuccess(String localPath) {
                            Log.d(TAG, "════════════════════════════════");
                            Log.d(TAG, "✅ Healthy image saved SUCCESSFULLY");
                            Log.d(TAG, "historyIndex: " + historyIndex);
                            Log.d(TAG, "Local path: " + localPath);
                            Log.d(TAG, "File exists: " + new java.io.File(localPath).exists());
                            Log.d(TAG, "File size: " + new java.io.File(localPath).length() + " bytes");
                            Log.d(TAG, "Firebase upload will be attempted automatically");
                            Log.d(TAG, "════════════════════════════════");

                            // The image will be uploaded to Firebase automatically by ImageSyncManager
                            // We can proceed to save to Firestore now, and the Firebase URL will be updated later
                            captureLocationAndSaveHealthyToFirestore(historyIndex, paddyName, accuracy, timestamp, userId, null);
                        }

                        @Override
                        public void onError(String error) {
                            Log.e(TAG, "════════════════════════════════");
                            Log.e(TAG, "❌ Failed to save Healthy image");
                            Log.e(TAG, "historyIndex: " + historyIndex);
                            Log.e(TAG, "Error: " + error);
                            Log.e(TAG, "════════════════════════════════");
                            // Still save to Firestore without image
                            captureLocationAndSaveHealthyToFirestore(historyIndex, paddyName, accuracy, timestamp, userId, null);
                        }
                    });
        } else {
            Log.e(TAG, "════════════════════════════════");
            Log.e(TAG, "❌ NO BITMAP AVAILABLE for Healthy record!");
            Log.e(TAG, "historyIndex: " + historyIndex);
            Log.e(TAG, "currentBitmap: " + (currentBitmap == null ? "NULL" : "RECYCLED"));
            Log.e(TAG, "This means the image preview will not work for this Healthy scan!");
            Log.e(TAG, "════════════════════════════════");
            captureLocationAndSaveHealthyToFirestore(historyIndex, paddyName, accuracy, timestamp, userId, null);
        }
    }

    /**
     * Capture GPS location and save Healthy record to Firestore
     */
    private void captureLocationAndSaveHealthyToFirestore(int historyIndex, String paddyName,
                                                          int accuracy, long timestamp,
                                                          String userId, String firebaseImageUrl) {
        // Try to get cached location first
        android.location.Location cachedLocation = com.example.ricecue.utils.LocationCache.getCachedLocation(this);

        if (cachedLocation != null) {
            Log.d(TAG, "✅ Using cached GPS location for Healthy record");
            saveHealthyRecordToFirestore(historyIndex, paddyName, accuracy, timestamp, userId,
                    firebaseImageUrl, cachedLocation.getLatitude(),
                    cachedLocation.getLongitude(), cachedLocation.getAccuracy(), true);
        } else {
            Log.d(TAG, "⚠️ No cached location, saving Healthy record without GPS");
            saveHealthyRecordToFirestore(historyIndex, paddyName, accuracy, timestamp, userId,
                    firebaseImageUrl, null, null, null, false);
        }
    }

    /**
     * Save Healthy record to Firestore with all details
     */
    private void saveHealthyRecordToFirestore(int historyIndex, String paddyName, int accuracy,
                                              long timestamp, String userId, String firebaseImageUrl,
                                              Double latitude, Double longitude, Float gpsAccuracy,
                                              boolean locationEnabled) {
        com.example.ricecue.firebase.FirestoreScanManager firestoreManager =
                new com.example.ricecue.firebase.FirestoreScanManager(this);

        firestoreManager.saveScanToFirestore(
                historyIndex,
                "Healthy",          // diseaseName
                "",                 // severity (empty for healthy)
                "",                 // treatment (no treatment needed)
                paddyName,          // paddyLocation
                latitude,
                longitude,
                gpsAccuracy,
                locationEnabled,
                timestamp,
                accuracy,           // confidenceLevel
                "0",                // damagePercentage (0 for healthy)
                "healthy",          // status
                firebaseImageUrl,
                new com.example.ricecue.firebase.FirestoreScanManager.SaveCallback() {
                    @Override
                    public void onSuccess(String scanId) {
                        Log.d(TAG, "✅ Healthy record saved to Firestore: " + scanId);
                        runOnUiThread(() -> {
                            Toast.makeText(Nav_Camera.this, "Healthy scan synced to cloud", Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onError(String error) {
                        Log.e(TAG, "❌ Failed to save Healthy record to Firestore: " + error);
                        // Continue anyway - data is saved locally
                    }
                }
        );
    }

    /**
     * Show snap tips dialog only if user hasn't disabled it
     */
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

        // ✅ CRITICAL FIX: Shutdown executor to prevent memory leaks
        if (inferenceExecutor != null && !inferenceExecutor.isShutdown()) {
            inferenceExecutor.shutdown();
            try {
                if (!inferenceExecutor.awaitTermination(2, java.util.concurrent.TimeUnit.SECONDS)) {
                    inferenceExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                inferenceExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }

        if (ortSession != null) {
            try {
                ortSession.close();
            } catch (Exception e) {
                Log.e(TAG, "Error closing ONNX session", e);
            }
        }
        if (ortEnvironment != null) {
            try {
                ortEnvironment.close();
            } catch (Exception e) {
                Log.e(TAG, "Error closing ONNX environment", e);
            }
        }
        // Clean up location manager
        if (locationManager != null) {
            locationManager.stopLocationUpdates();
        }

        // ✅ CRITICAL FIX: Recycle bitmap if still in memory
        if (currentBitmap != null && !currentBitmap.isRecycled()) {
            currentBitmap.recycle();
            currentBitmap = null;
        }
    }
}