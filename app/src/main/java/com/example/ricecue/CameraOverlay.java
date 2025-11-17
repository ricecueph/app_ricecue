package com.example.ricecue;

import android.os.Bundle;
import android.util.Size;
import android.view.View;
import android.widget.ImageButton;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.RectF;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CameraOverlay extends AppCompatActivity {

    private static final String TAG = "CameraOverlay";
    private PreviewView previewView;
    private FocusOverlayView focusOverlayView;
    private ImageButton btnShutter, btnSwitchCamera, btnFlash, btnClose;
    private ImageCapture imageCapture;
    private CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;
    private Camera camera;
    private ExecutorService cameraExecutor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_camera_overlay);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        previewView = findViewById(R.id.previewView);
        focusOverlayView = findViewById(R.id.focusOverlay);
        btnShutter = findViewById(R.id.btnShutter);
        btnSwitchCamera = findViewById(R.id.btnSwitchCamera);
        btnFlash = findViewById(R.id.btnFlash);
        btnClose = findViewById(R.id.btnClose);

        cameraExecutor = Executors.newSingleThreadExecutor();
        startCamera();

        btnShutter.setOnClickListener(v -> takePhoto());
        btnSwitchCamera.setOnClickListener(v -> {
            cameraSelector = cameraSelector == CameraSelector.DEFAULT_BACK_CAMERA
                    ? CameraSelector.DEFAULT_FRONT_CAMERA
                    : CameraSelector.DEFAULT_BACK_CAMERA;
            startCamera();
        });
        btnFlash.setOnClickListener(v -> toggleFlash());
        btnClose.setOnClickListener(v -> finish());
    }

    private void startCamera() {
        final ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                Preview preview = new Preview.Builder()
                        .setTargetResolution(new Size(1080, 1920))
                        .build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder()
                        .setTargetResolution(new Size(1080, 1920))
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();

                cameraProvider.unbindAll();
                camera = cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture);
            } catch (Exception ignored) {}
        }, ContextCompat.getMainExecutor(this));
    }

    private void toggleFlash() {
        if (camera != null && camera.getCameraInfo().hasFlashUnit()) {
            boolean enabled = imageCapture.getFlashMode() == ImageCapture.FLASH_MODE_ON;
            imageCapture.setFlashMode(enabled ? ImageCapture.FLASH_MODE_OFF : ImageCapture.FLASH_MODE_ON);
        }
    }

    private void takePhoto() {
        if (imageCapture == null) return;
        try {
            File outputDir = getExternalFilesDir("Pictures");
            if (outputDir != null && !outputDir.exists()) outputDir.mkdirs();
            File photoFile = File.createTempFile("ID_", ".jpg", outputDir);

            ImageCapture.OutputFileOptions options = new ImageCapture.OutputFileOptions.Builder(photoFile).build();
            imageCapture.takePicture(options, ContextCompat.getMainExecutor(this), new ImageCapture.OnImageSavedCallback() {
                @Override
                public void onImageSaved(ImageCapture.OutputFileResults outputFileResults) {
                    // Crop the image to match the overlay area
                    cropImageToOverlay(photoFile);
                }

                @Override
                public void onError(ImageCaptureException exception) {
                    Log.e(TAG, "Error taking photo", exception);
                    Toast.makeText(CameraOverlay.this, "Error taking photo", Toast.LENGTH_SHORT).show();
                    finish();
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error in takePhoto", e);
            Toast.makeText(this, "Error taking photo", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private void cropImageToOverlay(File originalFile) {
        try {
            // Get the overlay coordinates from FocusOverlayView
            RectF overlayRect = focusOverlayView.getOverlayRect();
            if (overlayRect == null) {
                Log.e(TAG, "Overlay rect is null");
                setResult(RESULT_OK, new android.content.Intent().setData(Uri.fromFile(originalFile)));
                finish();
                return;
            }

            // Load the original image
            Bitmap originalBitmap = BitmapFactory.decodeFile(originalFile.getAbsolutePath());
            if (originalBitmap == null) {
                Log.e(TAG, "Could not decode original image");
                setResult(RESULT_OK, new android.content.Intent().setData(Uri.fromFile(originalFile)));
                finish();
                return;
            }

            // Get preview view dimensions
            int previewWidth = previewView.getWidth();
            int previewHeight = previewView.getHeight();

            Log.d(TAG, "Preview dimensions: " + previewWidth + "x" + previewHeight);
            Log.d(TAG, "Original image dimensions: " + originalBitmap.getWidth() + "x" + originalBitmap.getHeight());
            Log.d(TAG, "Overlay rect: " + overlayRect.toString());

            // Calculate the scale factors
            float scaleX = (float) originalBitmap.getWidth() / previewWidth;
            float scaleY = (float) originalBitmap.getHeight() / previewHeight;

            Log.d(TAG, "Scale factors: scaleX=" + scaleX + ", scaleY=" + scaleY);

            // Convert overlay coordinates to image coordinates using individual scales
            int cropLeft = (int) (overlayRect.left * scaleX);
            int cropTop = (int) (overlayRect.top * scaleY);
            int cropRight = (int) (overlayRect.right * scaleX);
            int cropBottom = (int) (overlayRect.bottom * scaleY);

            Log.d(TAG, "Raw crop coordinates: (" + cropLeft + ", " + cropTop + ", " + cropRight + ", " + cropBottom + ")");

            // Ensure crop coordinates are within image bounds
            cropLeft = Math.max(0, Math.min(cropLeft, originalBitmap.getWidth()));
            cropTop = Math.max(0, Math.min(cropTop, originalBitmap.getHeight()));
            cropRight = Math.max(cropLeft, Math.min(cropRight, originalBitmap.getWidth()));
            cropBottom = Math.max(cropTop, Math.min(cropBottom, originalBitmap.getHeight()));

            // Ensure we have valid dimensions
            if (cropRight <= cropLeft || cropBottom <= cropTop) {
                Log.e(TAG, "Invalid crop dimensions");
                setResult(RESULT_OK, new android.content.Intent().setData(Uri.fromFile(originalFile)));
                finish();
                return;
            }

            Log.d(TAG, "Final crop coordinates: (" + cropLeft + ", " + cropTop + ", " + cropRight + ", " + cropBottom + ")");
            Log.d(TAG, "Crop dimensions: " + (cropRight - cropLeft) + "x" + (cropBottom - cropTop));

            // Crop the bitmap
            Bitmap croppedBitmap = Bitmap.createBitmap(originalBitmap, cropLeft, cropTop, 
                    cropRight - cropLeft, cropBottom - cropTop);

            // Save the cropped image
            File croppedFile = File.createTempFile("ID_CROPPED_", ".jpg", originalFile.getParentFile());
            FileOutputStream fos = new FileOutputStream(croppedFile);
            croppedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos);
            fos.close();

            // Clean up
            originalBitmap.recycle();
            croppedBitmap.recycle();

            // Delete the original file
            originalFile.delete();

            Log.d(TAG, "Image cropped successfully");
            setResult(RESULT_OK, new android.content.Intent().setData(Uri.fromFile(croppedFile)));
            finish();

        } catch (Exception e) {
            Log.e(TAG, "Error cropping image", e);
            Toast.makeText(this, "Error processing image", Toast.LENGTH_SHORT).show();
            setResult(RESULT_OK, new android.content.Intent().setData(Uri.fromFile(originalFile)));
            finish();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cameraExecutor != null) cameraExecutor.shutdown();
    }
}