package com.example.ricecue;

import android.Manifest;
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
import android.widget.RelativeLayout;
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

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.OrtSession.SessionOptions;
import ai.onnxruntime.OrtSession.SessionOptions.OptLevel;

import com.example.ricecue.R;
import com.example.ricecue.utils.ImageCache;
import com.example.ricecue.utils.LocationCache;
import com.example.ricecue.utils.CustomLocationManager;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.location.Location;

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

    // --- ONNX Model ---
    private OrtEnvironment ortEnvironment;
    private OrtSession ortSession;
    private List<String> labels;
    private int imageSize = 380;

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

    // Executor for running ONNX inference on background thread
    private ExecutorService inferenceExecutor;

    // SharedPreferences for snap tips preference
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

        // ✅ CRITICAL FIX: Clear any stale bitmap from previous sessions
        ImageCache.clearCurrentScan();
        Log.d(TAG, "Btn_Rescan onCreate - cleared any stale image cache from previous session");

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

        // ✅ Start location tracking for rescan
        requestLocationPermissionIfNeeded();

        // Initialize executor for background inference
        inferenceExecutor = Executors.newSingleThreadExecutor();

        // Initialize SharedPreferences for snap tips
        sharedPreferences = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);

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
                    Log.d(TAG, "════════════════════════════════");
                    Log.d(TAG, "📷 Gallery result received");
                    Log.d(TAG, "Result code: " + result.getResultCode() + " (RESULT_OK = " + RESULT_OK + ")");
                    Log.d(TAG, "Data: " + (result.getData() != null ? "NOT NULL" : "NULL"));

                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        try {
                            Uri selectedImageUri = result.getData().getData();
                            Log.d(TAG, "Selected image URI: " + selectedImageUri);

                            if (selectedImageUri == null) {
                                Log.e(TAG, "❌ Selected image URI is null");
                                Toast.makeText(this, "Error: Could not load image", Toast.LENGTH_SHORT).show();
                                return;
                            }

                            // ✅ Load with proper orientation using ImageHelper
                            Log.d(TAG, "🔄 Loading bitmap from URI using ImageHelper...");
                            Bitmap bitmap = com.example.ricecue.utils.ImageHelper.getBitmapFromUri(this, selectedImageUri);

                            // ✅ CRITICAL FIX: Check if bitmap is null before processing
                            if (bitmap == null) {
                                Log.e(TAG, "❌ Bitmap from gallery is null - ImageHelper returned null");
                                Toast.makeText(this, "Error: Could not load image from gallery", Toast.LENGTH_LONG).show();
                                return;
                            }

                            // ✅ CRITICAL FIX: Check if bitmap is recycled
                            if (bitmap.isRecycled()) {
                                Log.e(TAG, "❌ Bitmap from gallery is recycled");
                                Toast.makeText(this, "Error: Image is no longer available", Toast.LENGTH_LONG).show();
                                return;
                            }

                            // ✅ CRITICAL FIX: Check bitmap size to prevent OutOfMemoryError
                            long bitmapSizeMB = (bitmap.getByteCount() / (1024 * 1024));
                            Log.d(TAG, "✅ Gallery bitmap loaded successfully");
                            Log.d(TAG, "  Dimensions: " + bitmap.getWidth() + "x" + bitmap.getHeight());
                            Log.d(TAG, "  Config: " + bitmap.getConfig());
                            Log.d(TAG, "  Mutable: " + bitmap.isMutable());
                            Log.d(TAG, "  Recycled: " + bitmap.isRecycled());
                            Log.d(TAG, "  Size: " + bitmapSizeMB + " MB");

                            // If bitmap is too large (>50MB), compress it before processing
                            if (bitmapSizeMB > 50) {
                                Log.w(TAG, "⚠️ Bitmap is very large (" + bitmapSizeMB + " MB), compressing...");
                                Bitmap compressed = com.example.ricecue.utils.ImageHelper.compressBitmap(bitmap, 4000, 4000);
                                if (compressed != null && compressed != bitmap) {
                                    // Recycle original if we created a new compressed version
                                    if (!bitmap.isRecycled()) {
                                        bitmap.recycle();
                                    }
                                    bitmap = compressed;
                                    Log.d(TAG, "✅ Compressed bitmap: " + bitmap.getWidth() + "x" + bitmap.getHeight());
                                }
                            }

                            Log.d(TAG, "🚀 Calling analyzeImage() with gallery bitmap");
                            analyzeImage(bitmap);

                        } catch (OutOfMemoryError e) {
                            Log.e(TAG, "════════════════════════════════");
                            Log.e(TAG, "❌ OUT OF MEMORY loading image from gallery");
                            Log.e(TAG, "Error: " + e.getMessage());
                            Log.e(TAG, "════════════════════════════════");
                            e.printStackTrace();
                            Toast.makeText(this, "Image is too large. Please try a smaller image.", Toast.LENGTH_LONG).show();
                        } catch (Exception e) {
                            Log.e(TAG, "════════════════════════════════");
                            Log.e(TAG, "❌ EXCEPTION getting bitmap from gallery");
                            Log.e(TAG, "Exception type: " + e.getClass().getName());
                            Log.e(TAG, "Error message: " + e.getMessage());
                            Log.e(TAG, "════════════════════════════════");
                            e.printStackTrace();
                            Toast.makeText(this, "Error loading image: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    } else {
                        Log.w(TAG, "⚠️ Gallery result not OK or data is null");
                    }
                    Log.d(TAG, "════════════════════════════════");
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

                // ✅ CRITICAL FIX: Check if bitmap is null before processing
                if (bitmap == null) {
                    Log.e(TAG, "Bitmap from camera capture is null");
                    Toast.makeText(Btn_Rescan.this, "Error: Could not load captured image", Toast.LENGTH_LONG).show();
                    return;
                }

                // ✅ CRITICAL FIX: Check if bitmap is recycled
                if (bitmap.isRecycled()) {
                    Log.e(TAG, "Bitmap from camera capture is recycled");
                    Toast.makeText(Btn_Rescan.this, "Error: Image is no longer available", Toast.LENGTH_LONG).show();
                    return;
                }

                Log.d(TAG, "✅ Camera bitmap loaded: " + bitmap.getWidth() + "x" + bitmap.getHeight() +
                        ", Config: " + bitmap.getConfig() + ", Mutable: " + bitmap.isMutable());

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
    private void analyzeImage(Bitmap bitmap) {
        Log.d(TAG, "════════════════════════════════");
        Log.d(TAG, "🔍 analyzeImage() ENTRY POINT");
        Log.d(TAG, "ortSession: " + (ortSession != null ? "VALID" : "NULL"));
        Log.d(TAG, "bitmap: " + (bitmap != null ? "VALID" : "NULL"));

        if (ortSession == null || bitmap == null) {
            Log.e(TAG, "❌ Model or image not ready - ortSession: " + (ortSession != null) + ", bitmap: " + (bitmap != null));
            Toast.makeText(this, "Model or image not ready.", Toast.LENGTH_SHORT).show();
            return;
        }

        // ✅ CRITICAL FIX: Check if bitmap is recycled before processing
        if (bitmap.isRecycled()) {
            Log.e(TAG, "❌ Bitmap is recycled - cannot process");
            Toast.makeText(this, "Error: Image is no longer available", Toast.LENGTH_LONG).show();
            return;
        }

        Log.d(TAG, "✅ Bitmap validation passed");
        Log.d(TAG, "Bitmap details: " + bitmap.getWidth() + "x" + bitmap.getHeight() +
                ", Config: " + bitmap.getConfig() + ", Mutable: " + bitmap.isMutable() +
                ", Recycled: " + bitmap.isRecycled());

        // ✅ CRITICAL FIX: Clear old bitmap from cache before storing new one
        ImageCache.clearCurrentScan();
        Log.d(TAG, "✅ Cleared previous image from cache");

        // Store the original bitmap for later use (Firebase upload)
        currentBitmap = bitmap;
        Log.d(TAG, "✅ currentBitmap updated with new bitmap");

        // ✅ CRITICAL FIX: Run inference on background thread to prevent ANR
        if (inferenceExecutor == null || inferenceExecutor.isShutdown()) {
            Log.d(TAG, "🔄 Creating new inference executor");
            inferenceExecutor = Executors.newSingleThreadExecutor();
        } else {
            Log.d(TAG, "✅ Using existing inference executor");
        }

        // ✅ FIX: Create final variable for lambda (must be effectively final)
        final Bitmap originalBitmap = bitmap;
        Log.d(TAG, "✅ Final bitmap variable created for background thread");

        Log.d(TAG, "🚀 Starting background inference thread...");
        inferenceExecutor.execute(() -> {
            Bitmap resizedBitmap = null;
            OnnxTensor inputTensor = null;
            OnnxTensor outputTensor = null;
            OrtSession.Result output = null;
            Bitmap processingBitmap = null; // Use separate variable for processing

            try {
                Log.d(TAG, "════════════════════════════════");
                Log.d(TAG, "📸 analyzeImage() BACKGROUND THREAD STARTED - Rescan Mode");
                Log.d(TAG, "Thread: " + Thread.currentThread().getName());
                Log.d(TAG, "New bitmap received: " + originalBitmap.getWidth() + "x" + originalBitmap.getHeight());
                Log.d(TAG, "Byte count: " + originalBitmap.getByteCount());
                Log.d(TAG, "════════════════════════════════");

                // ✅ CRITICAL FIX: Check if bitmap is recycled (double check in background thread)
                if (originalBitmap.isRecycled()) {
                    Log.e(TAG, "❌ Bitmap is recycled in background thread");
                    runOnUiThread(() -> {
                        Toast.makeText(Btn_Rescan.this, "Error: Image is no longer available", Toast.LENGTH_LONG).show();
                    });
                    return;
                }

                // ✅ CRITICAL FIX: Ensure bitmap is RGB format (matches Nav_Camera exactly)
                if (originalBitmap.getConfig() != Bitmap.Config.ARGB_8888) {
                    Log.d(TAG, "🔄 Converting bitmap to ARGB_8888 format (RGB)");
                    try {
                        processingBitmap = originalBitmap.copy(Bitmap.Config.ARGB_8888, false);
                        Log.d(TAG, "✅ Bitmap copied successfully");
                        // Only recycle if it's not the stored currentBitmap
                        if (originalBitmap != currentBitmap) {
                            originalBitmap.recycle();
                            Log.d(TAG, "✅ Original bitmap recycled (not currentBitmap)");
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "❌ Error copying bitmap: " + e.getMessage(), e);
                        runOnUiThread(() -> {
                            Toast.makeText(Btn_Rescan.this, "Error processing image: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        });
                        return;
                    }
                } else {
                    processingBitmap = originalBitmap;
                    Log.d(TAG, "✅ Bitmap already in ARGB_8888 format, using directly");
                }
                Log.d(TAG, "✅ Bitmap format: " + processingBitmap.getConfig() + " (RGB ready)");

                // Step 1: Resize the image to the model's expected input size.
                Log.d(TAG, "🔄 Step 1: Resizing bitmap to " + imageSize + "x" + imageSize);
                try {
                    resizedBitmap = Bitmap.createScaledBitmap(processingBitmap, imageSize, imageSize, true);
                    Log.d(TAG, "✅ Resized bitmap: " + resizedBitmap.getWidth() + "x" + resizedBitmap.getHeight());
                } catch (Exception e) {
                    Log.e(TAG, "❌ Error resizing bitmap: " + e.getMessage(), e);
                    throw e;
                }

                // Step 2: Convert bitmap to float array with EfficientNet preprocessing
                Log.d(TAG, "🔄 Step 2: Converting bitmap to float array");
                float[] inputBuffer;
                try {
                    inputBuffer = bitmapToFloatArray(resizedBitmap);
                    Log.d(TAG, "✅ Input buffer size: " + inputBuffer.length + " (expected: " + (imageSize * imageSize * 3) + ")");
                } catch (Exception e) {
                    Log.e(TAG, "❌ Error converting bitmap to float array: " + e.getMessage(), e);
                    throw e;
                }

                // Step 3: Get input tensor name from model
                Log.d(TAG, "🔄 Step 3: Getting input tensor name");
                String inputName;
                try {
                    inputName = ortSession.getInputNames().iterator().next();
                    Log.d(TAG, "✅ Input tensor name: " + inputName);
                } catch (Exception e) {
                    Log.e(TAG, "❌ Error getting input tensor name: " + e.getMessage(), e);
                    throw e;
                }

                // Step 4: Use fixed input shape [1, 380, 380, 3] for NHWC format
                // This matches the model's expected input format (EfficientNetB4 uses 380x380)
                long[] inputShape = new long[]{1, imageSize, imageSize, 3}; // NHWC: [batch, height, width, channels]
                Log.d(TAG, "✅ Using input shape: " + java.util.Arrays.toString(inputShape));

                // Step 5: Convert float array to FloatBuffer (required by ONNX Runtime)
                Log.d(TAG, "🔄 Step 5: Creating FloatBuffer");
                FloatBuffer floatBuffer = FloatBuffer.wrap(inputBuffer);
                Log.d(TAG, "✅ FloatBuffer created, capacity: " + floatBuffer.capacity());

                // Step 6: Create ONNX tensor
                Log.d(TAG, "🔄 Step 6: Creating ONNX tensor");
                try {
                    inputTensor = OnnxTensor.createTensor(ortEnvironment, floatBuffer, inputShape);
                    Log.d(TAG, "✅ Input tensor created successfully");
                } catch (Exception e) {
                    Log.e(TAG, "❌ Error creating ONNX tensor: " + e.getMessage(), e);
                    Log.e(TAG, "Tensor details - Shape: " + java.util.Arrays.toString(inputShape) +
                            ", Buffer capacity: " + floatBuffer.capacity());
                    throw e;
                }

                // Step 7: Run inference (now on background thread - prevents ANR)
                Log.d(TAG, "🔄 Step 7: Running ONNX inference...");
                long startTime = System.currentTimeMillis();
                try {
                    output = ortSession.run(Collections.singletonMap(inputName, inputTensor));
                    long inferenceTime = System.currentTimeMillis() - startTime;
                    Log.d(TAG, "✅ Inference completed in " + inferenceTime + "ms");
                } catch (Exception e) {
                    Log.e(TAG, "❌ Error running inference: " + e.getMessage(), e);
                    Log.e(TAG, "Input tensor name: " + inputName);
                    Log.e(TAG, "Input shape: " + java.util.Arrays.toString(inputShape));
                    throw e;
                }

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

            } catch (OutOfMemoryError e) {
                Log.e(TAG, "════════════════════════════════");
                Log.e(TAG, "❌ OUT OF MEMORY ERROR in inference");
                Log.e(TAG, "Error: " + e.getMessage());
                Log.e(TAG, "════════════════════════════════");
                e.printStackTrace();
                runOnUiThread(() -> {
                    Toast.makeText(Btn_Rescan.this, "Out of memory. Image too large. Please try a smaller image.", Toast.LENGTH_LONG).show();
                });
            } catch (Exception e) {
                Log.e(TAG, "════════════════════════════════");
                Log.e(TAG, "❌ EXCEPTION in ONNX model inference");
                Log.e(TAG, "Exception type: " + e.getClass().getName());
                Log.e(TAG, "Error message: " + e.getMessage());
                Log.e(TAG, "════════════════════════════════");
                e.printStackTrace();
                runOnUiThread(() -> {
                    String errorMsg = e.getMessage();
                    if (errorMsg == null || errorMsg.isEmpty()) {
                        errorMsg = "Unknown error during analysis";
                    }
                    Toast.makeText(Btn_Rescan.this, "Error during analysis: " + errorMsg, Toast.LENGTH_LONG).show();
                });
            } finally {
                Log.d(TAG, "🔄 Cleaning up resources...");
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

        // ✅ Check if Healthy - skip assessment and show results directly
        if (predictedLabel.equalsIgnoreCase("Healthy") ||
                predictedLabel.equalsIgnoreCase("healthy_updated")) {
            diseaseName = "Healthy";
            severity = null;
            // Skip assessment for Healthy - show results directly (damage percentage not applicable)
            showResultsPopup(diseaseName, accuracy, severity, 0);
            return;
        }

        // Parse disease name and severity from label
        int lastSpaceIndex = predictedLabel.lastIndexOf(' ');
        if (lastSpaceIndex == -1) {
            diseaseName = predictedLabel;
            severity = "Undefined";
        } else {
            diseaseName = predictedLabel.substring(0, lastSpaceIndex);
            severity = predictedLabel.substring(lastSpaceIndex + 1);
        }

        // ✅ Format disease name for display (remove underscores, capitalize properly)
        diseaseName = formatDiseaseNameForDisplay(diseaseName);

        // ✅ CRITICAL: Validate disease match BEFORE showing popup or saving any data
        if (isRescanMode && originalDisease != null && !originalDisease.isEmpty()) {
            Log.d(TAG, "🔍 Validating rescan disease match:");
            Log.d(TAG, "  Original disease: " + originalDisease);
            Log.d(TAG, "  Detected disease: " + diseaseName);

            if (!isAllowedDiseaseForRescan(diseaseName)) {
                Log.w(TAG, "❌ Disease mismatch - blocking rescan immediately");
                showDiseaseRestrictionDialog(diseaseName);
                return; // ✅ BLOCK: Stop processing - no popup, no save, no navigation, no Firebase upload
            }

            Log.d(TAG, "✅ Disease validation passed - same disease detected");
        }

        // ✅ SKIP PADDY ASSESSMENT - Show results directly with default damage percentage (20%)
        // For rescan, we go directly to alarm results with disease name and extent of damage
        showResultsPopup(diseaseName, accuracy, severity, 20);
    }

    /**
     * Format disease name from label format to display format
     * Removes underscores and capitalizes properly
     */
    private String formatDiseaseNameForDisplay(String diseaseName) {
        if (diseaseName == null) return "Unknown";

        String lower = diseaseName.toLowerCase();

        // Handle common disease name patterns
        if (lower.contains("bacterial") && lower.contains("blight")) {
            return "Bacterial Leaf Blight";
        } else if (lower.contains("brown") && lower.contains("spot")) {
            return "Brown Spot";
        } else if (lower.contains("rice") && lower.contains("blast")) {
            return "Rice Blast";
        } else if (lower.contains("sheath") && lower.contains("blight")) {
            return "Sheath Blight";
        } else if (lower.contains("tungro")) {
            return "Tungro";
        } else if (lower.contains("healthy")) {
            return "Healthy";
        }

        // Fallback: replace underscores with spaces and capitalize words
        String[] words = diseaseName.split("_");
        StringBuilder formatted = new StringBuilder();
        for (String word : words) {
            if (formatted.length() > 0) formatted.append(" ");
            if (word.length() > 0) {
                formatted.append(word.substring(0, 1).toUpperCase());
                if (word.length() > 1) {
                    formatted.append(word.substring(1).toLowerCase());
                }
            }
        }
        return formatted.toString();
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

        return normalized1.equals(normalized2);
    }

    /**
     * Check if the detected disease is allowed for rescan based on original disease
     * Only allows the SAME disease as original, or Healthy
     */
    private boolean isAllowedDiseaseForRescan(String detectedDisease) {
        // Always allow Healthy scans
        if (detectedDisease.equalsIgnoreCase("Healthy")) {
            return true;
        }

        // ✅ CRITICAL: Only allow the SAME disease as original (any severity is OK)
        if (originalDisease != null && !originalDisease.isEmpty()) {
            return isSameDisease(originalDisease, detectedDisease);
        }

        // If no original disease, allow all (shouldn't happen in rescan mode)
        return true;
    }

    /**
     * Show dialog when detected disease is not allowed for rescan
     * This blocks the scan immediately - no data is saved, no navigation, no Firebase upload
     */
    private void showDiseaseRestrictionDialog(String detectedDisease) {
        Log.w(TAG, "⚠️ Disease mismatch - blocking rescan");
        Log.w(TAG, "  Original disease: " + originalDisease);
        Log.w(TAG, "  Detected disease: " + detectedDisease);

        // ✅ CRITICAL: Clear current bitmap to prevent any accidental saving
        if (currentBitmap != null && !currentBitmap.isRecycled()) {
            currentBitmap.recycle();
            currentBitmap = null;
        }
        ImageCache.clearCurrentScan();

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Different Disease Detected")
                .setMessage("You scanned \"" + detectedDisease + "\" but the original disease was \"" + originalDisease + "\".\n\n" +
                        "To successfully monitor your treatment progress, please scan the same disease (" + originalDisease + ") that you originally scanned.\n\n" +
                        "Scanning a different disease will not accurately track the effectiveness of your treatment.\n\n" +
                        "This scan will not be saved.")
                .setPositiveButton("Try Again", (dialog, which) -> {
                    dialog.dismiss();
                    // User stays in Btn_Rescan and can try scanning again
                    // No data saved, no navigation, no Firebase upload
                    Log.d(TAG, "✅ User will try scanning again - staying in Btn_Rescan");
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    dialog.dismiss();
                    // Return to Rescan activity without saving anything
                    finish();
                })
                .setCancelable(false)
                .show();

        Log.d(TAG, "✅ Disease mismatch alert shown - scan blocked, no data saved");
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
    private void showResultsPopup(String diseaseName, int accuracy, String severity, int damagePercentage) {
        Log.d(TAG, "════════════════════════════════");
        Log.d(TAG, "📊 showResultsPopup() called");
        Log.d(TAG, "Disease: " + diseaseName + ", Severity: " + severity + ", Damage: " + damagePercentage + "%");

        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.activity_alarm_results);
        Log.d(TAG, "✅ Dialog created and layout set");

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

        // Initialize dialog views with null checks
        TextView tvDiseaseName = dialog.findViewById(R.id.tv_disease_name);
        TextView tvSeverity = dialog.findViewById(R.id.tv_severity);
        // REMOVED: TextView tvAccuracy - no longer displaying accuracy

        LinearLayout layoutSeverity = dialog.findViewById(R.id.layout_severity);
        TextView labelDamage = dialog.findViewById(R.id.label_damage);
        SeekBar seekbarDamage = dialog.findViewById(R.id.seekbar_damage);
        TextView tvMinLabel = dialog.findViewById(R.id.tv_min_label);
        TextView tvMaxLabel = dialog.findViewById(R.id.tv_max_label);
        Button btnContinue = dialog.findViewById(R.id.btn_continue);

        // ✅ CRITICAL FIX: Add null checks for all views
        if (tvDiseaseName == null) {
            Log.e(TAG, "❌ tv_disease_name not found in layout!");
            Toast.makeText(this, "Error: Dialog layout issue", Toast.LENGTH_SHORT).show();
            return;
        }
        if (btnContinue == null) {
            Log.e(TAG, "❌ btn_continue not found in layout!");
            Toast.makeText(this, "Error: Dialog layout issue", Toast.LENGTH_SHORT).show();
            return;
        }

        // Set the data
        tvDiseaseName.setText(diseaseName);
        // REMOVED: Accuracy display code

        // ✅ Hide severity layout - severity is calculated from damage percentage only
        if (layoutSeverity != null) {
            layoutSeverity.setVisibility(View.GONE);
        }

        // ✅ Check if Healthy by disease name, not by severity (since severity is null for diseases)
        boolean isHealthy = diseaseName != null &&
                (diseaseName.equalsIgnoreCase("Healthy") ||
                        diseaseName.equalsIgnoreCase("healthy_updated"));

        if (isHealthy) { // Healthy Case
            if (labelDamage != null) {
                labelDamage.setVisibility(View.GONE);
            }
            if (seekbarDamage != null) {
                seekbarDamage.setVisibility(View.GONE);
            }
            if (tvMinLabel != null) {
                tvMinLabel.setVisibility(View.GONE);
            }
            if (tvMaxLabel != null) {
                tvMaxLabel.setVisibility(View.GONE);
            }
        } else { // Disease Case
            // ✅ Show damage extent controls from XML layout
            if (labelDamage != null) {
                labelDamage.setVisibility(View.VISIBLE);
            }
            if (seekbarDamage != null) {
                seekbarDamage.setVisibility(View.VISIBLE);
            }
            if (tvMinLabel != null) {
                tvMinLabel.setVisibility(View.VISIBLE);
            }
            if (tvMaxLabel != null) {
                tvMaxLabel.setVisibility(View.VISIBLE);
            }

            // Setup SeekBar for damage percentage
            if (seekbarDamage != null) {
                seekbarDamage.setProgress(damagePercentage);

                // Set initial percentage display
                if (tvMinLabel != null) {
                    tvMinLabel.setText(damagePercentage + "%");
                }

                // SeekBar listener - Update the percentage display dynamically
                final TextView finalTvMinLabel = tvMinLabel;
                seekbarDamage.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                        // Update the percentage label as user moves the slider
                        if (finalTvMinLabel != null) {
                            finalTvMinLabel.setText(progress + "%");
                        }
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar seekBar) {}

                    @Override
                    public void onStopTrackingTouch(SeekBar seekBar) {}
                });
            }
        }

        // Setup continue button to navigate directly to Rescan activity
        // Use final references for lambda
        final boolean finalIsHealthy = isHealthy;
        btnContinue.setOnClickListener(v -> {
            int finalDamagePercentage = finalIsHealthy ? 0 : (seekbarDamage != null ? seekbarDamage.getProgress() : 20);

            // Calculate severity based on damage percentage
            String calculatedSeverity = finalIsHealthy ? null : calculateSeverityFromDamage(finalDamagePercentage);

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
                    intent.putExtra("rescanSeverity", calculatedSeverity != null ? calculatedSeverity : "");
                    intent.putExtra("rescanDamagePercentage", String.valueOf(finalDamagePercentage));
                    intent.putExtra("rescanAccuracy", accuracy); // Still pass for internal storage
                    intent.putExtra("tempImagePath", tempFilePath); // ← Pass temp file path

                    Log.d(TAG, "📊 Returning to Rescan - New Disease: " + diseaseName + " (" + calculatedSeverity + ")");
                    Log.d(TAG, "📍 Same Paddy Location: " + paddyLocation);
                    Log.d(TAG, "🔢 Treatment Index: " + treatmentIndex);
                    Log.d(TAG, "💯 Damage Percentage: " + finalDamagePercentage + "%");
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
    private void loadOnnxModel() throws IOException {
        Log.d(TAG, "════════════════════════════════");
        Log.d(TAG, "🔄 Loading ONNX model...");
        try {
            Log.d(TAG, "Step 1: Getting OrtEnvironment");
            ortEnvironment = OrtEnvironment.getEnvironment();
            Log.d(TAG, "✅ OrtEnvironment obtained");

            Log.d(TAG, "Step 2: Creating SessionOptions");
            SessionOptions sessionOptions = new SessionOptions();

            // Set optimization level for better performance
            sessionOptions.setOptimizationLevel(OptLevel.ALL_OPT);
            Log.d(TAG, "✅ SessionOptions created with optimization level: ALL_OPT");

            Log.d(TAG, "Step 3: Opening model file from assets");
            String modelFileName = "efficientnetb4_rice_fourth20251124_121625.onnx";
            Log.d(TAG, "Model file name: " + modelFileName);

            // Load model from assets - using same model as Nav_Camera
            InputStream modelInputStream = this.getAssets().open(modelFileName);
            Log.d(TAG, "✅ Model file opened from assets");

            int availableBytes = modelInputStream.available();
            Log.d(TAG, "Available bytes: " + availableBytes + " (" + (availableBytes / 1024) + " KB)");

            byte[] modelBytes = new byte[availableBytes];
            int bytesRead = modelInputStream.read(modelBytes);
            modelInputStream.close();
            Log.d(TAG, "Bytes read: " + bytesRead);

            if (bytesRead != modelBytes.length) {
                Log.e(TAG, "❌ Failed to read complete model file - Expected: " + modelBytes.length + ", Read: " + bytesRead);
                throw new IOException("Failed to read complete model file");
            }

            Log.d(TAG, "✅ Model file read completely");
            Log.d(TAG, "Model file size: " + (modelBytes.length / 1024) + " KB (" + (modelBytes.length / (1024 * 1024)) + " MB)");

            // Create ONNX session
            Log.d(TAG, "Step 4: Creating ONNX session...");
            ortSession = ortEnvironment.createSession(modelBytes, sessionOptions);
            Log.d(TAG, "✅ ONNX session created successfully");

            // Log model info
            Log.d(TAG, "════════════════════════════════");
            Log.d(TAG, "📊 Model Information:");
            Log.d(TAG, "Input names: " + ortSession.getInputNames());
            Log.d(TAG, "Output names: " + ortSession.getOutputNames());

            // Log input/output tensor names
            String inputName = ortSession.getInputNames().iterator().next();
            String outputName = ortSession.getOutputNames().iterator().next();
            Log.d(TAG, "Input tensor name: " + inputName);
            Log.d(TAG, "Output tensor name: " + outputName);
            Log.d(TAG, "Expected input shape: [1, 380, 380, 3] (NHWC format)");
            Log.d(TAG, "Expected output shape: [1, 6] or [6] (6 classes)");
            Log.d(TAG, "════════════════════════════════");

        } catch (IOException e) {
            Log.e(TAG, "════════════════════════════════");
            Log.e(TAG, "❌ IOException loading ONNX model file");
            Log.e(TAG, "Error: " + e.getMessage());
            Log.e(TAG, "════════════════════════════════");
            e.printStackTrace();
            throw e;
        } catch (Exception e) {
            Log.e(TAG, "════════════════════════════════");
            Log.e(TAG, "❌ Exception creating ONNX session");
            Log.e(TAG, "Exception type: " + e.getClass().getName());
            Log.e(TAG, "Error: " + e.getMessage());
            Log.e(TAG, "════════════════════════════════");
            e.printStackTrace();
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
        if (locationManager != null) {
            locationManager.stopLocationUpdates();
        }

        // ✅ CRITICAL FIX: Recycle bitmap if still in memory
        if (currentBitmap != null && !currentBitmap.isRecycled()) {
            currentBitmap.recycle();
            currentBitmap = null;
        }

        // ✅ Clear image cache on destroy
        ImageCache.clearCurrentScan();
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
}