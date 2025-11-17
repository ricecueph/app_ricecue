package com.example.ricecue.sync;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;

import com.example.ricecue.database.AppDatabase;
import com.example.ricecue.database.ImageDao;
import com.example.ricecue.database.ImageMetadata;
import com.example.ricecue.database.RescanRecordDao;
import com.example.ricecue.database.RescanRecord;
import com.example.ricecue.firebase.FirestoreScanManager;
import com.example.ricecue.utils.NetworkUtil;
import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.UploadTask;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Main manager class for hybrid image storage
 * Handles both local storage and Firebase sync
 */
public class ImageSyncManager {
    
    private static final String TAG = "ImageSyncManager";
    private static ImageSyncManager instance;
    
    private Context context;
    private ImageDao imageDao;
    private RescanRecordDao rescanDao;
    private FirebaseStorage storage;
    private FirebaseFirestore firestore;
    private Executor executor;
    
    private ImageSyncManager(Context context) {
        this.context = context.getApplicationContext();
        AppDatabase db = AppDatabase.getInstance(context);
        this.imageDao = db.imageDao();
        this.rescanDao = db.rescanRecordDao();
        this.storage = FirebaseStorage.getInstance();
        this.firestore = FirebaseFirestore.getInstance();
        this.executor = Executors.newSingleThreadExecutor();
    }
    
    public static synchronized ImageSyncManager getInstance(Context context) {
        if (instance == null) {
            instance = new ImageSyncManager(context);
        }
        return instance;
    }
    
    /**
     * Save image locally and schedule upload to Firebase
     * Called when user clicks "Do it later" or saves treatment
     * 
     * CRITICAL FIX: Check if image already exists for this historyIndex to prevent duplicates
     */
    public void saveImage(Bitmap bitmap, String diseaseName, String severity, 
                         int historyIndex, SaveCallback callback) {
        // ✅ CRITICAL: Use Log.e() for visibility - this confirms the method is being called
        Log.e(TAG, "════════════════════════════════════════");
        Log.e(TAG, "🎯🎯🎯 ImageSyncManager.saveImage() CALLED 🎯🎯🎯");
        Log.e(TAG, "   historyIndex: " + historyIndex);
        Log.e(TAG, "   diseaseName: " + diseaseName);
        Log.e(TAG, "   severity: " + severity);
        Log.e(TAG, "   bitmap: " + (bitmap != null ? "NOT NULL" : "❌ NULL"));
        if (bitmap != null) {
            try {
                Log.e(TAG, "   bitmap.isRecycled(): " + bitmap.isRecycled());
                Log.e(TAG, "   bitmap dimensions: " + bitmap.getWidth() + "x" + bitmap.getHeight());
            } catch (Exception e) {
                Log.e(TAG, "   ❌ ERROR accessing bitmap: " + e.getMessage());
            }
        }
        Log.e(TAG, "════════════════════════════════════════");
        
        // ✅ CRITICAL: Check bitmap validity BEFORE executing
        if (bitmap == null) {
            Log.e(TAG, "❌❌❌ FATAL ERROR: Bitmap is NULL! Cannot save image.");
            if (callback != null) {
                callback.onError("Bitmap is null");
            }
            return;
        }
        
        if (bitmap.isRecycled()) {
            Log.e(TAG, "❌❌❌ FATAL ERROR: Bitmap is RECYCLED! Cannot save image.");
            if (callback != null) {
                callback.onError("Bitmap is recycled");
            }
            return;
        }
        
        executor.execute(() -> {
            try {
                // Check if image already exists for this historyIndex
                ImageMetadata existingMetadata = imageDao.getByHistoryIndex(historyIndex);
                
                if (existingMetadata != null) {
                    // ✅ FIXED: Update existing image instead of skipping
                    Log.d(TAG, "⚠️ Image already exists for historyIndex " + historyIndex);
                    Log.d(TAG, "Old image path: " + existingMetadata.localPath);
                    Log.d(TAG, "Updating with new image...");
                    
                    // Delete old local file if it exists
                    try {
                        File oldFile = new File(existingMetadata.localPath);
                        if (oldFile.exists()) {
                            boolean deleted = oldFile.delete();
                            Log.d(TAG, deleted ? "✅ Deleted old image file" : "⚠️ Could not delete old image file");
                        }
                    } catch (Exception e) {
                        Log.w(TAG, "Error deleting old image file: " + e.getMessage());
                    }
                    
                    // Save new bitmap to local storage (also generates thumbnail)
                    String newLocalPath = saveToLocalStorage(bitmap, historyIndex);
                    Log.d(TAG, "✅ New image saved locally: " + newLocalPath);
                    
                    // Get new thumbnail path
                    String newThumbnailPath = context.getFilesDir() + "/thumbnails/thumb_" + historyIndex + ".jpg";
                    
                    // Update existing metadata with new data
                    existingMetadata.localPath = newLocalPath;
                    existingMetadata.thumbnailPath = newThumbnailPath;
                    existingMetadata.diseaseName = diseaseName;
                    existingMetadata.severity = severity;
                    existingMetadata.timestamp = System.currentTimeMillis();
                    existingMetadata.pendingUpload = true;
                    existingMetadata.firebaseUrl = null; // Clear old Firebase URL to force re-upload
                    existingMetadata.firebaseThumbnailUrl = null; // Clear old thumbnail URL
                    existingMetadata.uploadFailed = false;
                    existingMetadata.errorMessage = null;
                    
                    // Update in database
                    imageDao.update(existingMetadata);
                    Log.d(TAG, "✅ Metadata updated in database");
                    
                    // ✅ Update SharedPreferences immediately for instant UI
                    try {
                        String userId = getCurrentUserId();
                        android.content.SharedPreferences historyPrefs = context.getSharedPreferences("history_" + userId, Context.MODE_PRIVATE);
                        android.content.SharedPreferences treatmentPrefs = context.getSharedPreferences("treatment_history_" + userId, Context.MODE_PRIVATE);
                        historyPrefs.edit()
                            .putString("local_image_path_" + historyIndex, newLocalPath)
                            .apply();
                        treatmentPrefs.edit()
                            .putString("local_image_path_" + historyIndex, newLocalPath)
                            .apply();
                        Log.d(TAG, "✅ SharedPreferences updated with new local path for existing image");
                    } catch (Exception e) {
                        Log.w(TAG, "⚠️ Could not update SharedPreferences: " + e.getMessage());
                    }
                    
                    // ✅ CRITICAL: Update ScanRecord.localImagePath if ScanRecord exists
                    try {
                        com.example.ricecue.database.AppDatabase db = com.example.ricecue.database.AppDatabase.getInstance(context);
                        com.example.ricecue.database.ScanRecord scanRecord = db.scanRecordDao().getByHistoryIndex(historyIndex);
                        if (scanRecord != null) {
                            scanRecord.localImagePath = newLocalPath;
                            scanRecord.updatedAt = System.currentTimeMillis();
                            db.scanRecordDao().update(scanRecord);
                            Log.d(TAG, "✅ ScanRecord.localImagePath updated for existing image, index " + historyIndex);
                        }
                    } catch (Exception e) {
                        Log.w(TAG, "⚠️ Could not update ScanRecord: " + e.getMessage());
                    }
                    
                    // Try immediate upload if online
                    if (NetworkUtil.isNetworkAvailable(context)) {
                        Log.d(TAG, "✅ Network available, attempting upload of new image");
                        uploadImage(existingMetadata.id);
                    } else {
                        Log.w(TAG, "⚠️ Offline - new image will sync later");
                    }
                    
                    if (callback != null) {
                        callback.onSuccess(newLocalPath);
                    }
                    return;
                }
                
                Log.e(TAG, "No existing image found, proceeding with new save...");
                
                // 1. Save bitmap to local storage (also generates thumbnail)
                Log.e(TAG, "🔄 Calling saveToLocalStorage() for index: " + historyIndex);
                String localPath = saveToLocalStorage(bitmap, historyIndex);
                Log.e(TAG, "✅✅✅ Image saved locally successfully! Path: " + localPath);
                
                // 2. Get thumbnail path
                String thumbnailPath = context.getFilesDir() + "/thumbnails/thumb_" + historyIndex + ".jpg";
                
                // 3. Create metadata entry
                ImageMetadata metadata = new ImageMetadata();
                metadata.localPath = localPath;
                metadata.thumbnailPath = thumbnailPath;
                metadata.diseaseName = diseaseName;
                metadata.severity = severity;
                metadata.historyIndex = historyIndex;
                metadata.timestamp = System.currentTimeMillis();
                metadata.userId = getCurrentUserId();
                metadata.pendingUpload = true;
                
                Log.d(TAG, "Creating metadata for userId: " + metadata.userId);
                Log.d(TAG, "Thumbnail path: " + thumbnailPath);
                
                // 3. Insert into database
                long id = imageDao.insert(metadata);
                Log.d(TAG, "✅ Metadata saved with ID: " + id);
                
                // 4. Update SharedPreferences immediately for instant UI (local path + thumbnail)
                try {
                    String userId = getCurrentUserId();
                    android.content.SharedPreferences historyPrefs = context.getSharedPreferences("history_" + userId, Context.MODE_PRIVATE);
                    android.content.SharedPreferences treatmentPrefs = context.getSharedPreferences("treatment_history_" + userId, Context.MODE_PRIVATE);
                    historyPrefs.edit()
                        .putString("local_image_path_" + historyIndex, localPath)
                        .apply();
                    treatmentPrefs.edit()
                        .putString("local_image_path_" + historyIndex, localPath)
                        .apply();
                    Log.d(TAG, "✅ SharedPreferences updated with local path");
                } catch (Exception e) {
                    Log.w(TAG, "⚠️ Could not write local_image_path to SharedPreferences: " + e.getMessage());
                }

                // 4.5. ✅ CRITICAL: Update ScanRecord.localImagePath if ScanRecord exists
                try {
                    com.example.ricecue.database.AppDatabase db = com.example.ricecue.database.AppDatabase.getInstance(context);
                    com.example.ricecue.database.ScanRecord scanRecord = db.scanRecordDao().getByHistoryIndex(historyIndex);
                    if (scanRecord != null) {
                        scanRecord.localImagePath = localPath;
                        scanRecord.updatedAt = System.currentTimeMillis();
                        db.scanRecordDao().update(scanRecord);
                        Log.d(TAG, "✅ ScanRecord.localImagePath updated for index " + historyIndex);
                    } else {
                        Log.d(TAG, "ℹ️ No ScanRecord found for index " + historyIndex + " (will be created when saving scan)");
                    }
                } catch (Exception e) {
                    Log.w(TAG, "⚠️ Could not update ScanRecord: " + e.getMessage());
                }

                // 5. Try immediate upload if online
                if (NetworkUtil.isNetworkAvailable(context)) {
                    Log.d(TAG, "✅ Network available, attempting immediate upload");
                    uploadImage((int) id);
                } else {
                    Log.w(TAG, "⚠️ Offline - image will sync later");
                }
                
                if (callback != null) {
                    callback.onSuccess(localPath);
                }
                
            } catch (Exception e) {
                Log.e(TAG, "❌ ERROR saving image", e);
                Log.e(TAG, "Error details: " + e.getMessage());
                e.printStackTrace();
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }
    
    /**
     * Save rescan image locally and schedule upload to Firebase
     * ✅ CRITICAL: Rescans should NOT use ImageMetadata - only RescanRecord
     * This prevents rescan images from replacing the original in Nav_History
     */
    public void saveRescanImage(Bitmap bitmap, String diseaseName, String severity,
                                int parentHistoryIndex, int rescanNumber, SaveCallback callback) {
        Log.d(TAG, "=== saveRescanImage called ===");
        Log.d(TAG, "parentHistoryIndex: " + parentHistoryIndex);
        Log.d(TAG, "rescanNumber: " + rescanNumber);
        Log.d(TAG, "diseaseName: " + diseaseName);
        Log.d(TAG, "severity: " + severity);
        
        executor.execute(() -> {
            try {
                // 1. Save bitmap to local storage with rescan naming
                String localPath = saveRescanToLocalStorage(bitmap, parentHistoryIndex, rescanNumber);
                Log.d(TAG, "✅ Rescan image saved locally: " + localPath);
                
                // 2. Generate thumbnail for fast preview loading
                String thumbnailPath = context.getFilesDir() + "/thumbnails/thumb_rescan_" 
                    + parentHistoryIndex + "_" + rescanNumber + ".jpg";
                
                Log.d(TAG, "✅ Rescan saved (local only, no ImageMetadata entry)");
                Log.d(TAG, "✅ Original image in ImageMetadata preserved");
                
                // ✅ NOTE: We do NOT create ImageMetadata for rescans!
                // Rescan images are ONLY stored in RescanRecord
                // This prevents Nav_History from showing rescan images instead of originals
                
                // 3. Return success - RescanManager will handle the rest
                if (callback != null) {
                    callback.onSuccess(localPath);
                }
                
            } catch (Exception e) {
                Log.e(TAG, "❌ ERROR saving rescan image", e);
                Log.e(TAG, "Error details: " + e.getMessage());
                e.printStackTrace();
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }
    
    /**
     * Save rescan bitmap to app's internal storage with thumbnail generation
     * Uses special naming convention: scan_{historyIndex}_rescan{number}_{timestamp}.jpg
     */
    private String saveRescanToLocalStorage(Bitmap bitmap, int historyIndex, int rescanNumber) throws IOException {
        // Create directory if it doesn't exist
        File imagesDir = new File(context.getFilesDir(), "rice_scans");
        if (!imagesDir.exists()) {
            imagesDir.mkdirs();
        }
        
        // Create filename with rescan naming
        String fileName = "scan_" + historyIndex + "_rescan" + rescanNumber + "_" + System.currentTimeMillis() + ".jpg";
        File imageFile = new File(imagesDir, fileName);
        
        // Save bitmap to file with compression (85% quality)
        FileOutputStream fos = new FileOutputStream(imageFile);
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos);
        fos.close();
        
        Log.d(TAG, "✅ Rescan image saved to: " + imageFile.getAbsolutePath());
        Log.d(TAG, "Original size: " + bitmap.getWidth() + "x" + bitmap.getHeight());
        
        // Generate thumbnail for fast preview loading
        generateRescanThumbnail(bitmap, historyIndex, rescanNumber);
        
        return imageFile.getAbsolutePath();
    }
    
    /**
     * Generate thumbnail for rescan image
     */
    private String generateRescanThumbnail(Bitmap originalBitmap, int historyIndex, int rescanNumber) {
        try {
            // Create thumbnails directory
            File thumbnailsDir = new File(context.getFilesDir(), "thumbnails");
            if (!thumbnailsDir.exists()) {
                thumbnailsDir.mkdirs();
            }
            
            String thumbFileName = "thumb_rescan_" + historyIndex + "_" + rescanNumber + ".jpg";
            File thumbFile = new File(thumbnailsDir, thumbFileName);
            
            // Calculate thumbnail dimensions (maintain aspect ratio)
            int thumbSize = 200; // 200px for thumbnail
            float aspectRatio = (float) originalBitmap.getHeight() / originalBitmap.getWidth();
            int thumbWidth = thumbSize;
            int thumbHeight = (int) (thumbSize * aspectRatio);
            
            // Create scaled bitmap for thumbnail
            Bitmap thumbnail = Bitmap.createScaledBitmap(
                originalBitmap,
                thumbWidth,
                thumbHeight,
                true
            );
            
            // Save thumbnail with compression
            FileOutputStream thumbFos = new FileOutputStream(thumbFile);
            thumbnail.compress(Bitmap.CompressFormat.JPEG, 80, thumbFos);
            thumbFos.close();
            
            // Free memory
            if (thumbnail != originalBitmap) {
                thumbnail.recycle();
            }
            
            Log.d(TAG, "✅ Rescan thumbnail generated: " + thumbFile.getAbsolutePath());
            
            return thumbFile.getAbsolutePath();
            
        } catch (Exception e) {
            Log.e(TAG, "❌ Error generating rescan thumbnail", e);
            return null;
        }
    }
    
    /**
     * Upload rescan image to Firebase Storage
     * ✅ UPDATED: Works directly with RescanRecord, not ImageMetadata
     */
    public void uploadRescanImage(int rescanId, int parentHistoryIndex, int rescanNumber) {
        Log.d(TAG, "=== uploadRescanImage called for rescan ID: " + rescanId + " ===");
        
        executor.execute(() -> {
            RescanRecord rescan = rescanDao.getById(rescanId);
            if (rescan == null) {
                Log.e(TAG, "❌ RescanRecord not found for ID: " + rescanId);
                return;
            }
            
            Log.d(TAG, "Rescan retrieved: parentHistoryIndex=" + rescan.parentHistoryIndex 
                + ", rescanNumber=" + rescan.rescanNumber + ", localPath=" + rescan.localImagePath);
            
            // Skip if already uploaded
            if (rescan.firebaseImageUrl != null && !rescan.firebaseImageUrl.isEmpty()) {
                Log.d(TAG, "⚠️ Rescan image already uploaded: " + rescanId);
                return;
            }
            
            // Check network
            if (!NetworkUtil.isNetworkAvailable(context)) {
                Log.w(TAG, "⚠️ No network, skipping rescan upload for: " + rescanId);
                return;
            }
            
            Log.d(TAG, "✅ Network available, proceeding with rescan upload");
            
            // Get local file
            File localFile = new File(rescan.localImagePath);
            if (!localFile.exists()) {
                Log.e(TAG, "❌ Local rescan file not found: " + rescan.localImagePath);
                rescan.imagePendingUpload = false;
                rescanDao.update(rescan);
                return;
            }
            
            Log.d(TAG, "✅ Local rescan file exists: " + localFile.getAbsolutePath() 
                + " (size: " + localFile.length() + " bytes)");
            
            // Create Firebase Storage reference with rescan naming
            String userId = getCurrentUserId();
            String fileName = "scan_" + rescan.parentHistoryIndex + "_rescan" + rescan.rescanNumber 
                + "_" + rescan.rescanDate + ".jpg";
            
            Log.d(TAG, "Preparing rescan upload: userId=" + userId + ", fileName=" + fileName);
            
            // Fetch farmer name and upload
            fetchFarmerNameAndUploadRescan(rescanId, rescan, userId, fileName);
        });
    }
    
    /**
     * Fetch farmer's name and upload rescan image
     * ✅ UPDATED: Works with RescanRecord instead of ImageMetadata
     */
    private void fetchFarmerNameAndUploadRescan(int rescanId, RescanRecord rescan, String userId, String fileName) {
        // Verify user is authenticated
        if (userId.startsWith("anonymous_")) {
            Log.e(TAG, "❌ ERROR: Anonymous user trying to upload rescan.");
            executor.execute(() -> {
                RescanRecord updated = rescanDao.getById(rescanId);
                if (updated != null) {
                    updated.imagePendingUpload = false;
                    rescanDao.update(updated);
                }
            });
            return;
        }
        
        // Fetch authenticated user's name from Firestore
        Log.d(TAG, "Fetching user data from Firestore for rescan upload: " + userId);
        
        firestore.collection("users").document(userId).get()
            .addOnSuccessListener(documentSnapshot -> {
                if (documentSnapshot.exists()) {
                    String firstName = documentSnapshot.getString("firstName");
                    String middleName = documentSnapshot.getString("middleName");
                    String lastName = documentSnapshot.getString("lastName");
                    
                    Log.d(TAG, "User data retrieved for rescan - firstName: " + firstName + ", lastName: " + lastName);
                    
                    // Format: "Lastname, Firstname MiddleInitial"
                    String folderName = formatFarmerName(lastName, firstName, middleName);
                    
                    Log.d(TAG, "Uploading rescan to folder: " + folderName);
                    
                    // Upload to: rice_scans/{FarmerName}/scan_{index}_rescan{N}_{timestamp}.jpg
                    com.google.firebase.storage.StorageReference storageRef = storage.getReference()
                        .child("rice_scans")
                        .child(folderName)
                        .child(fileName);
                    
                    uploadRescanToFirebase(rescanId, rescan, storageRef, fileName);
                    
                } else {
                    Log.e(TAG, "❌ User document not found for userId: " + userId);
                    executor.execute(() -> {
                        RescanRecord updated = rescanDao.getById(rescanId);
                        if (updated != null) {
                            updated.imagePendingUpload = false;
                            rescanDao.update(updated);
                        }
                    });
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "❌ Failed to fetch user data for rescan: " + e.getMessage());
                executor.execute(() -> {
                    RescanRecord updated = rescanDao.getById(rescanId);
                    if (updated != null) {
                        updated.imagePendingUpload = false;
                        rescanDao.update(updated);
                    }
                });
            });
    }
    
    /**
     * Upload rescan file to Firebase Storage
     * ✅ NEW: Works with RescanRecord instead of ImageMetadata
     */
    private void uploadRescanToFirebase(int rescanId, RescanRecord rescan, StorageReference storageRef, String fileName) {
        Log.d(TAG, "=== uploadRescanToFirebase called ===");
        Log.d(TAG, "Storage path: " + storageRef.getPath());
        Log.d(TAG, "fileName: " + fileName);
        
        executor.execute(() -> {
            File localFile = new File(rescan.localImagePath);
            if (!localFile.exists()) {
                Log.e(TAG, "❌ Local file not found during rescan upload: " + rescan.localImagePath);
                return;
            }
            
            Log.d(TAG, "Starting rescan upload of file: " + localFile.length() + " bytes");
            
            // Update attempt tracking
            rescan.lastSyncAttempt = System.currentTimeMillis();
            rescanDao.update(rescan);
            
            // Upload file
            UploadTask uploadTask = storageRef.putFile(Uri.fromFile(localFile));
            
            uploadTask.addOnSuccessListener(taskSnapshot -> {
                Log.d(TAG, "🎉 Rescan upload successful: " + fileName);
                Log.d(TAG, "Upload path: " + storageRef.getPath());
                
                // Get download URL
                storageRef.getDownloadUrl().addOnSuccessListener(uri -> {
                    Log.d(TAG, "✅ Rescan download URL retrieved: " + uri.toString());
                    
                    executor.execute(() -> {
                        // Update RescanRecord with Firebase URL
                        RescanRecord updated = rescanDao.getById(rescanId);
                        if (updated != null) {
                            updated.firebaseImageUrl = uri.toString();
                            updated.imagePendingUpload = false;
                            rescanDao.update(updated);
                            
                            Log.d(TAG, "✅ RescanRecord updated with Firebase URL");
                            
                            // Update Firestore rescan document
                            if (updated.parentFirestoreScanId != null && updated.firestoreRescanId != null) {
                                updateRescanFirestoreUrl(updated.parentFirestoreScanId, updated.firestoreRescanId, uri.toString());
                            }
                        }
                    });
                }).addOnFailureListener(e -> {
                    Log.e(TAG, "❌ Failed to get rescan download URL", e);
                });
            }).addOnFailureListener(e -> {
                Log.e(TAG, "❌ Rescan upload failed: " + fileName);
                Log.e(TAG, "Error: " + e.getMessage());
                e.printStackTrace();
                
                executor.execute(() -> {
                    RescanRecord updated = rescanDao.getById(rescanId);
                    if (updated != null) {
                        updated.imagePendingUpload = false;
                        rescanDao.update(updated);
                    }
                });
            });
        });
    }
    
    /**
     * Save bitmap to app's internal storage with thumbnail generation
     */
    private String saveToLocalStorage(Bitmap bitmap, int historyIndex) throws IOException {
        Log.d(TAG, "════════════════════════════════");
        Log.d(TAG, "🔄 saveToLocalStorage() called");
        Log.d(TAG, "historyIndex: " + historyIndex);
        Log.d(TAG, "bitmap: " + (bitmap != null ? "NOT NULL" : "NULL"));
        if (bitmap != null) {
            Log.d(TAG, "bitmap.isRecycled(): " + bitmap.isRecycled());
            Log.d(TAG, "bitmap dimensions: " + bitmap.getWidth() + "x" + bitmap.getHeight());
        }
        
        // ✅ CRITICAL: Validate bitmap before saving
        if (bitmap == null) {
            throw new IOException("Bitmap is null - cannot save to local storage");
        }
        if (bitmap.isRecycled()) {
            throw new IOException("Bitmap is recycled - cannot save to local storage");
        }
        
        // Create directory if it doesn't exist
        File imagesDir = new File(context.getFilesDir(), "rice_scans");
        Log.d(TAG, "Images directory: " + imagesDir.getAbsolutePath());
        if (!imagesDir.exists()) {
            boolean created = imagesDir.mkdirs();
            Log.d(TAG, "Directory created: " + created);
        } else {
            Log.d(TAG, "Directory already exists");
        }
        
        if (!imagesDir.exists() || !imagesDir.isDirectory()) {
            throw new IOException("Failed to create images directory: " + imagesDir.getAbsolutePath());
        }
        
        // Create filename
        String fileName = "scan_" + historyIndex + "_" + System.currentTimeMillis() + ".jpg";
        File imageFile = new File(imagesDir, fileName);
        Log.d(TAG, "Target file: " + imageFile.getAbsolutePath());
        
        // Save bitmap to file with compression (85% quality - good balance)
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(imageFile);
            boolean compressed = bitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos);
            fos.flush();
            fos.close();
            fos = null; // Set to null so finally block doesn't try to close again
            
            if (!compressed) {
                throw new IOException("Bitmap compression failed");
            }
            
            // Verify file was created and has content
            if (!imageFile.exists()) {
                throw new IOException("File was not created: " + imageFile.getAbsolutePath());
            }
            
            long fileSize = imageFile.length();
            if (fileSize == 0) {
                throw new IOException("File is empty: " + imageFile.getAbsolutePath());
            }
            
            Log.d(TAG, "✅ Image saved successfully!");
            Log.d(TAG, "File path: " + imageFile.getAbsolutePath());
            Log.d(TAG, "File size: " + fileSize + " bytes");
            Log.d(TAG, "Original size: " + bitmap.getWidth() + "x" + bitmap.getHeight());
            
        } catch (IOException e) {
            Log.e(TAG, "❌ Error saving bitmap to file: " + e.getMessage(), e);
            if (fos != null) {
                try {
                    fos.close();
                } catch (IOException ignored) {}
            }
            // Also delete partially created file if it exists
            if (imageFile.exists() && imageFile.length() == 0) {
                boolean deleted = imageFile.delete();
                Log.d(TAG, deleted ? "Deleted empty file" : "Could not delete empty file");
            }
            throw e; // Re-throw to be handled by caller
        }
        
        // Generate thumbnail for fast preview loading
        try {
            generateThumbnail(bitmap, historyIndex);
        } catch (Exception e) {
            Log.e(TAG, "⚠️ Error generating thumbnail (non-fatal): " + e.getMessage(), e);
            // Don't throw - thumbnail failure shouldn't prevent main image save
        }
        
        Log.d(TAG, "════════════════════════════════");
        return imageFile.getAbsolutePath();
    }
    
    /**
     * Generate thumbnail (200x200) for fast preview loading
     */
    private String generateThumbnail(Bitmap originalBitmap, int historyIndex) {
        try {
            // Create thumbnails directory
            File thumbnailsDir = new File(context.getFilesDir(), "thumbnails");
            if (!thumbnailsDir.exists()) {
                thumbnailsDir.mkdirs();
            }
            
            String thumbFileName = "thumb_" + historyIndex + ".jpg";
            File thumbFile = new File(thumbnailsDir, thumbFileName);
            
            // Calculate thumbnail dimensions (maintain aspect ratio)
            int thumbSize = 200; // 200px for thumbnail
            float aspectRatio = (float) originalBitmap.getHeight() / originalBitmap.getWidth();
            int thumbWidth = thumbSize;
            int thumbHeight = (int) (thumbSize * aspectRatio);
            
            // Create scaled bitmap for thumbnail
            Bitmap thumbnail = Bitmap.createScaledBitmap(
                originalBitmap,
                thumbWidth,
                thumbHeight,
                true // Use bilinear filtering for better quality
            );
            
            // Save thumbnail with compression
            FileOutputStream thumbFos = new FileOutputStream(thumbFile);
            thumbnail.compress(Bitmap.CompressFormat.JPEG, 80, thumbFos);
            thumbFos.close();
            
            // Free memory
            if (thumbnail != originalBitmap) {
                thumbnail.recycle();
            }
            
            Log.d(TAG, "✅ Thumbnail generated: " + thumbFile.getAbsolutePath());
            Log.d(TAG, "Thumbnail size: " + thumbWidth + "x" + thumbHeight);
            Log.d(TAG, "Thumbnail file size: " + thumbFile.length() + " bytes");
            
            return thumbFile.getAbsolutePath();
            
        } catch (Exception e) {
            Log.e(TAG, "❌ Error generating thumbnail", e);
            return null;
        }
    }
    
    /**
     * Upload a specific image to Firebase Storage
     */
    public void uploadImage(int imageId) {
        Log.d(TAG, "=== uploadImage called for ID: " + imageId + " ===");
        
        executor.execute(() -> {
            ImageMetadata metadata = imageDao.getById(imageId);
            if (metadata == null) {
                Log.e(TAG, "❌ Image metadata not found for ID: " + imageId);
                return;
            }
            
            Log.d(TAG, "Metadata retrieved: historyIndex=" + metadata.historyIndex + ", localPath=" + metadata.localPath);
            
            // Skip if already uploaded
            if (metadata.firebaseUrl != null && !metadata.firebaseUrl.isEmpty()) {
                Log.d(TAG, "⚠️ Image already uploaded: " + imageId + ", URL: " + metadata.firebaseUrl);
                return;
            }
            
            // Check network
            if (!NetworkUtil.isNetworkAvailable(context)) {
                Log.w(TAG, "⚠️ No network, skipping upload for: " + imageId);
                return;
            }
            
            Log.d(TAG, "✅ Network available, proceeding with upload");
            
            // Get local file
            File localFile = new File(metadata.localPath);
            if (!localFile.exists()) {
                Log.e(TAG, "❌ Local file not found: " + metadata.localPath);
                metadata.uploadFailed = true;
                metadata.errorMessage = "Local file not found";
                imageDao.update(metadata);
                return;
            }
            
            Log.d(TAG, "✅ Local file exists: " + localFile.getAbsolutePath() + " (size: " + localFile.length() + " bytes)");
            
            // Create Firebase Storage reference
            String userId = getCurrentUserId();
            String fileName = "scan_" + metadata.historyIndex + "_" + metadata.timestamp + ".jpg";
            
            Log.d(TAG, "Preparing upload: userId=" + userId + ", fileName=" + fileName);
            
            // SIMPLIFIED: Always use rice_scans folder, fetch farmer name for all users
            fetchFarmerNameAndUpload(imageId, metadata, userId, fileName);

        });
    }
    
    /**
     * Fetch farmer's name from Firestore and upload to formatted folder
     * ALL users must be authenticated - no guest/anonymous uploads
     */
    private void fetchFarmerNameAndUpload(int imageId, ImageMetadata metadata, String userId, String fileName) {
        // Verify user is authenticated
        if (userId.startsWith("anonymous_")) {
            Log.e(TAG, "❌ ERROR: Anonymous user trying to upload. All users must be authenticated!");
            
            // Update metadata to show error
            executor.execute(() -> {
                ImageMetadata updated = imageDao.getById(imageId);
                if (updated != null) {
                    updated.uploadFailed = true;
                    updated.errorMessage = "User must be authenticated to upload images";
                    imageDao.update(updated);
                }
            });
            return;
        }
        
        // Fetch authenticated user's name from Firestore
        Log.d(TAG, "Fetching user data from Firestore for userId: " + userId);
        
        firestore.collection("users").document(userId).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists()) {
                        String firstName = documentSnapshot.getString("firstName");
                        String middleName = documentSnapshot.getString("middleName");
                        String lastName = documentSnapshot.getString("lastName");
                        
                        Log.d(TAG, "User data retrieved - firstName: " + firstName + ", lastName: " + lastName);
                        
                        // Format: "Lastname, Firstname MiddleInitial"
                        String folderName = formatFarmerName(lastName, firstName, middleName);
                        
                        // Create storage reference with formatted folder name
                        StorageReference storageRef = storage.getReference()
                                .child("rice_scans")
                                .child(folderName)
                                .child(fileName);
                        
                        Log.d(TAG, "✅ Uploading to Firebase folder: " + folderName);
                        uploadToFirebase(imageId, metadata, storageRef, fileName);
                    } else {
                        // User document doesn't exist in Firestore - fallback to generic folder
                        Log.w(TAG, "⚠️ User document not found. Uploading to fallback folder 'Unknown'.");
                        StorageReference storageRef = storage.getReference()
                                .child("rice_scans")
                                .child("Unknown")
                                .child(fileName);
                        uploadToFirebase(imageId, metadata, storageRef, fileName);
                    }
                })
                .addOnFailureListener(e -> {
                    // Error fetching from Firestore - fallback to generic folder and proceed
                    Log.w(TAG, "⚠️ Failed to fetch user data (" + e.getMessage() + "). Uploading to fallback folder 'Unknown'.");
                    StorageReference storageRef = storage.getReference()
                            .child("rice_scans")
                            .child("Unknown")
                            .child(fileName);
                    uploadToFirebase(imageId, metadata, storageRef, fileName);
                });
    }
    
    /**
     * Format farmer name as "Lastname, Firstname MiddleInitial"
     */
    private String formatFarmerName(String lastName, String firstName, String middleName) {
        StringBuilder formattedName = new StringBuilder();
        
        // Start with last name
        if (lastName != null && !lastName.trim().isEmpty()) {
            formattedName.append(lastName.trim());
        } else {
            formattedName.append("Unknown");
        }
        
        formattedName.append(", ");
        
        // Add first name
        if (firstName != null && !firstName.trim().isEmpty()) {
            formattedName.append(firstName.trim());
        }
        
        // Add middle initial
        if (middleName != null && !middleName.trim().isEmpty()) {
            String initial = middleName.trim().substring(0, 1).toUpperCase();
            formattedName.append(" ").append(initial);
        }
        
        return formattedName.toString();
    }
    
    /**
     * Perform the actual Firebase upload
     */
    private void uploadToFirebase(int imageId, ImageMetadata metadata, StorageReference storageRef, String fileName) {
        Log.d(TAG, "=== uploadToFirebase called ===");
        Log.d(TAG, "Storage path: " + storageRef.getPath());
        Log.d(TAG, "fileName: " + fileName);
        
        executor.execute(() -> {
            File localFile = new File(metadata.localPath);
            if (!localFile.exists()) {
                Log.e(TAG, "❌ Local file not found during upload: " + metadata.localPath);
                return;
            }
            
            Log.d(TAG, "Starting upload of file: " + localFile.length() + " bytes");
            
            // Update attempt tracking
            metadata.lastUploadAttempt = System.currentTimeMillis();
            metadata.retryCount++;
            imageDao.update(metadata);
            
            Log.d(TAG, "Upload attempt #" + metadata.retryCount);
            
            // Upload file
            UploadTask uploadTask = storageRef.putFile(Uri.fromFile(localFile));
            
            uploadTask.addOnSuccessListener(taskSnapshot -> {
                Log.d(TAG, "🎉 Upload successful: " + fileName);
                Log.d(TAG, "Upload path: " + storageRef.getPath());
                
                // Get download URL
                storageRef.getDownloadUrl().addOnSuccessListener(uri -> {
                    Log.d(TAG, "✅ Download URL retrieved: " + uri.toString());
                    
                    executor.execute(() -> {
                        // Update metadata with Firebase URL
                        ImageMetadata updated = imageDao.getById(imageId);
                        if (updated != null) {
                            updated.firebaseUrl = uri.toString();
                            updated.pendingUpload = false;
                            updated.uploadFailed = false;
                            updated.errorMessage = null;
                            imageDao.update(updated);
                            
                            // ✅ CRITICAL FIX: Update ScanRecord.firebaseImageUrl in Room DB
                            try {
                                com.example.ricecue.database.AppDatabase db = com.example.ricecue.database.AppDatabase.getInstance(context);
                                com.example.ricecue.database.ScanRecord scanRecord = db.scanRecordDao().getByHistoryIndex(updated.historyIndex);
                                if (scanRecord != null) {
                                    scanRecord.firebaseImageUrl = uri.toString();
                                    scanRecord.updatedAt = System.currentTimeMillis();
                                    db.scanRecordDao().update(scanRecord);
                                    Log.d(TAG, "✅ ScanRecord.firebaseImageUrl updated in Room DB for index " + updated.historyIndex);
                                } else {
                                    Log.d(TAG, "ℹ️ No ScanRecord found for index " + updated.historyIndex + " (will be created when scan is saved)");
                                }
                            } catch (Exception e) {
                                Log.w(TAG, "⚠️ Could not update ScanRecord.firebaseImageUrl: " + e.getMessage());
                            }
                            
                            // CRITICAL FIX: Save Firebase URL to SharedPreferences IMMEDIATELY
                            saveFirebaseUrlToHistory(updated.historyIndex, uri.toString());
                            Log.d(TAG, "✅ Firebase URL saved to SharedPreferences immediately");
                            
                            // CRITICAL FIX: Update Firestore document with Firebase URL
                            // Note: Rescans use uploadRescanToFirebase() instead, not this path
                            updateFirestoreWithImageUrl(updated.historyIndex, uri.toString());
                            
                            Log.d(TAG, "✅ Firebase URL saved to database (ImageMetadata + ScanRecord), SharedPreferences, and Firestore");
                        }
                    });
                }).addOnFailureListener(e -> {
                    Log.e(TAG, "❌ Failed to get download URL", e);
                });
            }).addOnFailureListener(e -> {
                Log.e(TAG, "❌ Upload failed: " + fileName);
                Log.e(TAG, "Error: " + e.getMessage());
                e.printStackTrace();
                
                executor.execute(() -> {
                    ImageMetadata updated = imageDao.getById(imageId);
                    if (updated != null) {
                        updated.uploadFailed = true;
                        updated.errorMessage = e.getMessage();
                        imageDao.update(updated);
                        Log.d(TAG, "Upload failure recorded in database");
                    }
                });
            });
        });
    }
    
    /**
     * Sync all pending uploads to Firebase
     */
    public void syncPendingUploads() {
        executor.execute(() -> {
            if (!NetworkUtil.isNetworkAvailable(context)) {
                Log.d(TAG, "No network available for sync");
                return;
            }
            
            List<ImageMetadata> pending = imageDao.getPendingUploads();
            Log.d(TAG, "Syncing " + pending.size() + " pending uploads");
            
            for (ImageMetadata metadata : pending) {
                uploadImage(metadata.id);
            }
        });
    }
    
    /**
     * Get image URL (local or Firebase)
     * ✅ OPTIMIZED: Prioritizes local paths for fast instant display
     * CRITICAL FIX: Check local files FIRST before Firebase
     */
    public void getImageUrl(int historyIndex, ImageUrlCallback callback) {
        executor.execute(() -> {
            // ✅ STEP 1: Check local files directory directly FIRST (fastest)
            File imagesDir = new File(context.getFilesDir(), "rice_scans");
            if (imagesDir.exists()) {
                File[] imageFiles = imagesDir.listFiles((dir, name) -> 
                    name.startsWith("scan_" + historyIndex + "_") && name.endsWith(".jpg")
                );
                if (imageFiles != null && imageFiles.length > 0 && imageFiles[0].exists()) {
                    Log.d(TAG, "✅ Found local image file directly for index " + historyIndex);
                    callback.onLocalPath(imageFiles[0].getAbsolutePath());
                    return;
                }
            }
            
            // ✅ STEP 2: Check SharedPreferences for local path (fast)
            String userId = getCurrentUserId();
            android.content.SharedPreferences historyPrefs = context.getSharedPreferences("history_" + userId, Context.MODE_PRIVATE);
            String localPathFromPrefs = historyPrefs.getString("local_image_path_" + historyIndex, null);
            if (localPathFromPrefs != null && !localPathFromPrefs.isEmpty()) {
                File localFile = new File(localPathFromPrefs);
                if (localFile.exists()) {
                    Log.d(TAG, "✅ Found local path in SharedPreferences for index " + historyIndex);
                    callback.onLocalPath(localPathFromPrefs);
                    return;
                }
            }
            
            // ✅ STEP 3: Check Room database ImageMetadata
            ImageMetadata metadata = imageDao.getByHistoryIndex(historyIndex);
            
            if (metadata != null && metadata.localPath != null) {
                File localFile = new File(metadata.localPath);
                if (localFile.exists()) {
                    Log.d(TAG, "✅ Found local path in Room DB (ImageMetadata) for index " + historyIndex);
                    callback.onLocalPath(metadata.localPath);
                    return;
                } else {
                    Log.d(TAG, "⚠️ ImageMetadata.localPath exists but file not found: " + metadata.localPath);
                }
            } else {
                Log.d(TAG, "🔍 No ImageMetadata found in Room DB for index " + historyIndex);
            }
            
            // ✅ STEP 3.5: Check Room database ScanRecord.localImagePath (may exist if saved via ScanRecordManager)
            Log.d(TAG, "🔍 STEP 3.5: Checking ScanRecord in Room DB for index " + historyIndex);
            try {
                com.example.ricecue.database.AppDatabase db = com.example.ricecue.database.AppDatabase.getInstance(context);
                com.example.ricecue.database.ScanRecord scanRecord = db.scanRecordDao().getByHistoryIndex(historyIndex);
                if (scanRecord != null) {
                    Log.d(TAG, "🔍 Checking ScanRecord for index " + historyIndex + " - localImagePath: " + 
                        (scanRecord.localImagePath != null ? scanRecord.localImagePath : "NULL") + 
                        ", firebaseImageUrl: " + (scanRecord.firebaseImageUrl != null ? "EXISTS" : "NULL"));
                    
                    if (scanRecord.localImagePath != null && !scanRecord.localImagePath.isEmpty()) {
                        File localFile = new File(scanRecord.localImagePath);
                        if (localFile.exists()) {
                            Log.d(TAG, "✅ Found local path in Room DB (ScanRecord) for index " + historyIndex);
                            callback.onLocalPath(scanRecord.localImagePath);
                            return;
                        } else {
                            Log.w(TAG, "⚠️ ScanRecord.localImagePath exists but file not found: " + scanRecord.localImagePath);
                        }
                    }
                    // Also check ScanRecord.firebaseImageUrl
                    if (scanRecord.firebaseImageUrl != null && !scanRecord.firebaseImageUrl.isEmpty()) {
                        Log.d(TAG, "✅ Found Firebase URL in Room DB (ScanRecord) for index " + historyIndex);
                        saveFirebaseUrlToHistory(historyIndex, scanRecord.firebaseImageUrl);
                        callback.onFirebaseUrl(scanRecord.firebaseImageUrl);
                        return;
                    }
                } else {
                    Log.d(TAG, "🔍 No ScanRecord found in Room DB for index " + historyIndex);
                }
            } catch (Exception e) {
                Log.w(TAG, "❌ Error checking ScanRecord: " + e.getMessage(), e);
            }
            
            // ✅ STEP 4: Check SharedPreferences for Firebase URL (slower, but works offline)
            String firebaseUrlFromPrefs = getFirebaseUrlFromHistory(historyIndex);
            if (firebaseUrlFromPrefs != null && !firebaseUrlFromPrefs.isEmpty()) {
                Log.d(TAG, "✅ Found Firebase URL in SharedPreferences for index " + historyIndex);
                callback.onFirebaseUrl(firebaseUrlFromPrefs);
                return;
            }
            
            // ✅ STEP 5: Check Room DB ImageMetadata for Firebase URL
            if (metadata != null && metadata.firebaseUrl != null && !metadata.firebaseUrl.isEmpty()) {
                Log.d(TAG, "✅ Found Firebase URL in database (ImageMetadata) for index " + historyIndex);
                saveFirebaseUrlToHistory(historyIndex, metadata.firebaseUrl);
                callback.onFirebaseUrl(metadata.firebaseUrl);
                return;
            }
            
            // ✅ STEP 6: Final fallback - check legacy system
            Log.w(TAG, "⚠️ No image found in optimized paths, checking legacy system for index " + historyIndex);
            getImageUrlFromLegacySystem(historyIndex, callback);
        });
    }
    
    /**
     * Get thumbnail URL (local or Firebase) for fast preview loading
     * Falls back to full image if thumbnail not available
     * HANDLES LEGACY IMAGES from SharedPreferences
     */
    public void getThumbnailUrl(int historyIndex, ImageUrlCallback callback) {
        executor.execute(() -> {
            Log.d(TAG, "🔍 getThumbnailUrl() called for index: " + historyIndex);
            
            // ✅ STEP 1: Check local file system FIRST (fastest, works immediately after save)
            // This MUST be checked BEFORE Room DB to catch images that were just saved
            File thumbnailsDir = new File(context.getFilesDir(), "thumbnails");
            if (thumbnailsDir.exists()) {
                File thumbFile = new File(thumbnailsDir, "thumb_" + historyIndex + ".jpg");
                if (thumbFile.exists()) {
                    Log.d(TAG, "✅✅✅ FOUND LOCAL THUMBNAIL FILE FIRST! Index: " + historyIndex);
                    callback.onLocalPath(thumbFile.getAbsolutePath());
                    return;
                }
            }
            
            // ✅ STEP 2: Check local full image files directory (can use as thumbnail)
            File imagesDir = new File(context.getFilesDir(), "rice_scans");
            if (imagesDir.exists()) {
                File[] imageFiles = imagesDir.listFiles((dir, name) -> 
                    name.startsWith("scan_" + historyIndex + "_") && name.endsWith(".jpg")
                );
                if (imageFiles != null && imageFiles.length > 0 && imageFiles[0].exists()) {
                    Log.d(TAG, "✅✅✅ FOUND LOCAL IMAGE FILE! Index: " + historyIndex);
                    callback.onLocalPath(imageFiles[0].getAbsolutePath());
                    return;
                } else {
                    Log.d(TAG, "⚠️ No local image files found for index " + historyIndex + " (Files found: " + (imageFiles != null ? imageFiles.length : 0) + ")");
                }
            }
            
            // ✅ STEP 3: Check SharedPreferences for local path
            String userId = getCurrentUserId();
            android.content.SharedPreferences historyPrefs = context.getSharedPreferences("history_" + userId, Context.MODE_PRIVATE);
            String localPathFromPrefs = historyPrefs.getString("local_image_path_" + historyIndex, null);
            if (localPathFromPrefs != null && !localPathFromPrefs.isEmpty()) {
                File localFile = new File(localPathFromPrefs);
                if (localFile.exists()) {
                    Log.d(TAG, "✅ Found local path in SharedPreferences for index " + historyIndex);
                    callback.onLocalPath(localPathFromPrefs);
                    return;
                }
            }
            
            // ✅ STEP 4: Check Room DB ImageMetadata (secondary check after file system)
            ImageMetadata metadata = imageDao.getByHistoryIndex(historyIndex);
            
            if (metadata != null && metadata.thumbnailPath != null) {
                File thumbFile = new File(metadata.thumbnailPath);
                if (thumbFile.exists()) {
                    Log.d(TAG, "✅ Found local thumbnail in Room DB (ImageMetadata) for index " + historyIndex);
                    callback.onLocalPath(metadata.thumbnailPath);
                    return;
                }
            }
            
            // ✅ STEP 1.5: Check ScanRecord for local image path (can use as thumbnail)
            Log.d(TAG, "🔍 STEP 1.5: Checking ScanRecord in Room DB for thumbnail, index " + historyIndex);
            try {
                com.example.ricecue.database.AppDatabase db = com.example.ricecue.database.AppDatabase.getInstance(context);
                com.example.ricecue.database.ScanRecord scanRecord = db.scanRecordDao().getByHistoryIndex(historyIndex);
                if (scanRecord != null) {
                    Log.d(TAG, "🔍 ScanRecord found for thumbnail - localImagePath: " + 
                        (scanRecord.localImagePath != null ? scanRecord.localImagePath : "NULL") + 
                        ", firebaseImageUrl: " + (scanRecord.firebaseImageUrl != null ? "EXISTS" : "NULL"));
                    
                    if (scanRecord.localImagePath != null && !scanRecord.localImagePath.isEmpty()) {
                        File localFile = new File(scanRecord.localImagePath);
                        if (localFile.exists()) {
                            Log.d(TAG, "✅ Found local image in Room DB (ScanRecord) for index " + historyIndex + " (using as thumbnail)");
                            callback.onLocalPath(scanRecord.localImagePath);
                            return;
                        } else {
                            Log.w(TAG, "⚠️ ScanRecord.localImagePath exists but file not found: " + scanRecord.localImagePath);
                        }
                    }
                    // Also check ScanRecord.firebaseImageUrl for thumbnail
                    if (scanRecord.firebaseImageUrl != null && !scanRecord.firebaseImageUrl.isEmpty()) {
                        Log.d(TAG, "✅ Found Firebase URL in Room DB (ScanRecord) for index " + historyIndex + " (thumbnail)");
                        saveFirebaseUrlToHistory(historyIndex, scanRecord.firebaseImageUrl);
                        callback.onFirebaseUrl(scanRecord.firebaseImageUrl);
                        return;
                    }
                } else {
                    Log.d(TAG, "🔍 No ScanRecord found in Room DB for index " + historyIndex + " (thumbnail)");
                }
            } catch (Exception e) {
                Log.w(TAG, "❌ Error checking ScanRecord for thumbnail: " + e.getMessage(), e);
            }
            
            // ✅ STEP 5: Check SharedPreferences for Firebase URL (legacy) - ONLY if no local files found
            String firebaseUrl = getFirebaseUrlFromHistory(historyIndex);
            if (firebaseUrl != null && !firebaseUrl.isEmpty()) {
                Log.d(TAG, "✅ Found Firebase URL in SharedPreferences for index " + historyIndex);
                callback.onFirebaseUrl(firebaseUrl);
                return;
            }
            
            // ✅ STEP 6: Check Room DB for Firebase URL
            if (metadata != null) {
                if (metadata.firebaseThumbnailUrl != null && !metadata.firebaseThumbnailUrl.isEmpty()) {
                    Log.d(TAG, "✅ Found Firebase thumbnail URL in Room DB for index " + historyIndex);
                    callback.onFirebaseUrl(metadata.firebaseThumbnailUrl);
                    return;
                }
                if (metadata.firebaseUrl != null && !metadata.firebaseUrl.isEmpty()) {
                    Log.d(TAG, "✅ Found Firebase URL in Room DB for index " + historyIndex);
                    callback.onFirebaseUrl(metadata.firebaseUrl);
                    return;
                }
            }
            
            // ✅ STEP 7: Final fallback - legacy system
            Log.w(TAG, "⚠️ No image found, checking legacy system for index " + historyIndex);
            getImageUrlFromLegacySystem(historyIndex, callback);
        });
    }
    
    /**
     * Get image from legacy SharedPreferences system (for backward compatibility)
     */
    private void getImageUrlFromLegacySystem(int historyIndex, ImageUrlCallback callback) {
        Log.d(TAG, "════════════════════════════════");
        Log.d(TAG, "🔍 Searching legacy system for index: " + historyIndex);
        
        // Check SharedPreferences for Firebase URL (old system)
        String firebaseUrl = getFirebaseUrlFromHistory(historyIndex);
        
        if (firebaseUrl != null && !firebaseUrl.isEmpty()) {
            Log.d(TAG, "✅ Found Firebase URL in legacy SharedPreferences for index " + historyIndex);
            Log.d(TAG, "URL: " + firebaseUrl);
            Log.d(TAG, "════════════════════════════════");
            callback.onFirebaseUrl(firebaseUrl);
            return;
        }
        
        Log.d(TAG, "No Firebase URL in SharedPreferences, checking local files...");
        
        // Check local files directory (old system)
        File imagesDir = new File(context.getFilesDir(), "rice_scans");
        Log.d(TAG, "Images directory: " + imagesDir.getAbsolutePath());
        Log.d(TAG, "Directory exists: " + imagesDir.exists());
        
        if (imagesDir.exists()) {
            // Try to find image file for this index
            File[] files = imagesDir.listFiles((dir, name) -> 
                name.startsWith("scan_" + historyIndex + "_") && name.endsWith(".jpg")
            );
            
            Log.d(TAG, "Files found: " + (files != null ? files.length : 0));
            
            if (files != null && files.length > 0) {
                // Use the most recent file if multiple exist
                File mostRecent = files[0];
                for (File f : files) {
                    if (f.lastModified() > mostRecent.lastModified()) {
                        mostRecent = f;
                    }
                }
                Log.d(TAG, "✅ Found legacy local image for index " + historyIndex);
                Log.d(TAG, "Path: " + mostRecent.getAbsolutePath());
                Log.d(TAG, "════════════════════════════════");
                callback.onLocalPath(mostRecent.getAbsolutePath());
                return;
            }
        }
        
        Log.e(TAG, "❌ No image found in legacy system for index: " + historyIndex);
        Log.e(TAG, "Checked:");
        Log.e(TAG, "  - SharedPreferences (history, treatment_history, RiceCue)");
        Log.e(TAG, "  - Local files: " + imagesDir.getAbsolutePath());
        Log.e(TAG, "════════════════════════════════");
        callback.onError("No image found for history index: " + historyIndex);
    }
    
    /**
     * Save Firebase URL to SharedPreferences (persists across app sessions)
     * CRITICAL FIX: Save to user-specific SharedPreferences that getFirebaseUrlFromHistory() reads from
     */
    private void saveFirebaseUrlToHistory(int historyIndex, String firebaseUrl) {
        // Get userId from RiceCuePrefs (for passcode login)
        android.content.SharedPreferences riceCuePrefs = context.getSharedPreferences("RiceCuePrefs", Context.MODE_PRIVATE);
        String userId = riceCuePrefs.getString("userId", null);
        
        if (userId != null && !userId.isEmpty()) {
            // Save to user-specific history SharedPreferences (where sync reads from)
            android.content.SharedPreferences historyPrefs = context.getSharedPreferences("history_" + userId, Context.MODE_PRIVATE);
            historyPrefs.edit().putString("firebase_image_url_" + historyIndex, firebaseUrl).commit();
            // Also mirror to treatment_history for dashboards that read there first
            android.content.SharedPreferences treatmentPrefs = context.getSharedPreferences("treatment_history_" + userId, Context.MODE_PRIVATE);
            treatmentPrefs.edit().putString("firebase_image_url_" + historyIndex, firebaseUrl).commit();
            Log.d(TAG, "✅ Firebase URL saved to user-specific SharedPreferences (history_" + userId + ") for index: " + historyIndex);
        } else {
            // Fallback to old RiceCue SharedPreferences
            android.content.SharedPreferences prefs = context.getSharedPreferences("RiceCue", Context.MODE_PRIVATE);
            prefs.edit().putString("firebase_image_url_" + historyIndex, firebaseUrl).commit();
            Log.d(TAG, "✅ Firebase URL saved to fallback SharedPreferences (RiceCue) for index: " + historyIndex);
        }
    }
    
    /**
     * Get Firebase URL from SharedPreferences (checks multiple sources)
     */
    private String getFirebaseUrlFromHistory(int historyIndex) {
        String userId = getCurrentUserId();
        
        Log.d(TAG, "Getting Firebase URL from SharedPreferences for index: " + historyIndex);
        Log.d(TAG, "Current userId: " + userId);
        
        // Try 1: Check user-specific history SharedPreferences
        android.content.SharedPreferences historyPrefs = context.getSharedPreferences("history_" + userId, Context.MODE_PRIVATE);
        String firebaseUrl = historyPrefs.getString("firebase_image_url_" + historyIndex, null);
        if (firebaseUrl != null && !firebaseUrl.isEmpty()) {
            Log.d(TAG, "✅ Found in history_" + userId);
            return firebaseUrl;
        }
        
        // Try 2: Check treatment_history SharedPreferences
        android.content.SharedPreferences treatmentPrefs = context.getSharedPreferences("treatment_history_" + userId, Context.MODE_PRIVATE);
        firebaseUrl = treatmentPrefs.getString("firebase_image_url_" + historyIndex, null);
        if (firebaseUrl != null && !firebaseUrl.isEmpty()) {
            Log.d(TAG, "✅ Found in treatment_history_" + userId);
            return firebaseUrl;
        }
        
        // Try 3: Check old RiceCue SharedPreferences
        android.content.SharedPreferences prefs = context.getSharedPreferences("RiceCue", Context.MODE_PRIVATE);
        firebaseUrl = prefs.getString("firebase_image_url_" + historyIndex, null);
        if (firebaseUrl != null && !firebaseUrl.isEmpty()) {
            Log.d(TAG, "✅ Found in RiceCue SharedPreferences");
            return firebaseUrl;
        }
        
        Log.d(TAG, "⚠️ No Firebase URL found in any SharedPreferences for index: " + historyIndex);
        return null;
    }
    
    /**
     * Clean up Room database entries that don't exist in Firestore
     * Prevents orphaned data from appearing after Firestore deletions
     * 
     * CRITICAL FIX: Add delay to prevent race condition with uploads
     */
    public void cleanupOrphanedImages() {
        // Add a delay to prevent cleanup from running immediately after upload
        executor.execute(() -> {
            try {
                Thread.sleep(2000); // Wait 2 seconds to allow upload to complete
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            
            Log.d(TAG, "════════════════════════════════");
            Log.d(TAG, "🧹 Cleaning up orphaned images (delayed)");
            
            String userId = getCurrentUserId();
            android.content.SharedPreferences historyPrefs = context.getSharedPreferences("history_" + userId, Context.MODE_PRIVATE);
            android.content.SharedPreferences treatmentPrefs = context.getSharedPreferences("treatment_history_" + userId, Context.MODE_PRIVATE);
            
            // Get all images from Room database
            java.util.List<ImageMetadata> allImages = imageDao.getAllImages();
            Log.d(TAG, "Found " + allImages.size() + " images in Room database");
            
            int deleted = 0;
            for (ImageMetadata img : allImages) {
                // Check if this image still exists in SharedPreferences (synced from Firestore)
                boolean existsInHistory = historyPrefs.contains("disease_name_" + img.historyIndex);
                boolean existsInTreatment = treatmentPrefs.contains("disease_name_" + img.historyIndex);
                
                // CRITICAL FIX: Don't delete images that are currently being uploaded
                boolean isCurrentlyUploading = img.pendingUpload && !img.uploadFailed;
                
                if (!existsInHistory && !existsInTreatment && !isCurrentlyUploading) {
                    // This entry no longer exists in Firestore AND is not being uploaded - delete it
                    Log.e(TAG, "🗑️ Deleting orphaned entry: index " + img.historyIndex);
                    
                    // Delete local files
                    if (img.localPath != null) {
                        File localFile = new File(img.localPath);
                        if (localFile.exists() && localFile.delete()) {
                            Log.d(TAG, "   Deleted local file");
                        }
                    }
                    if (img.thumbnailPath != null) {
                        File thumbFile = new File(img.thumbnailPath);
                        if (thumbFile.exists() && thumbFile.delete()) {
                            Log.d(TAG, "   Deleted thumbnail file");
                        }
                    }
                    
                    // Delete from database
                    imageDao.delete(img.id);
                    deleted++;
                } else if (isCurrentlyUploading) {
                    Log.d(TAG, "⏳ Skipping index " + img.historyIndex + " (currently uploading)");
                } else {
                    Log.d(TAG, "✅ Keeping index " + img.historyIndex + " (exists in SharedPreferences)");
                }
            }
            
            Log.e(TAG, "✅ Cleanup complete: " + deleted + " orphaned entries removed");
            Log.d(TAG, "════════════════════════════════");
        });
    }
    
    /**
     * Migrate legacy images to Room database
     * Call this once to create database entries for existing images
     */
    public void migrateLegacyImages() {
        executor.execute(() -> {
            Log.d(TAG, "════════════════════════════════");
            Log.d(TAG, "🔄 Starting legacy image migration");
            
            String userId = getCurrentUserId();
            
            // Check both history and treatment_history SharedPreferences
            android.content.SharedPreferences historyPrefs = context.getSharedPreferences("history_" + userId, Context.MODE_PRIVATE);
            android.content.SharedPreferences treatmentPrefs = context.getSharedPreferences("treatment_history_" + userId, Context.MODE_PRIVATE);
            
            // Get count from treatment_history to know how many to check
            int treatmentCount = treatmentPrefs.getInt("count", 0);
            int historyCount = historyPrefs.getInt("count", 0);
            int maxCount = Math.max(treatmentCount, historyCount);
            
            // If count is 0, try scanning up to index 10 to find any existing images
            if (maxCount == 0) {
                Log.d(TAG, "Count is 0 in SharedPreferences, scanning up to index 10 for existing images");
                maxCount = 10;
            }
            
            Log.d(TAG, "Treatment count: " + treatmentCount + ", History count: " + historyCount);
            Log.d(TAG, "Checking up to index: " + maxCount);
            
            int migrated = 0;
            for (int i = 0; i < maxCount; i++) {
                final int index = i; // Make final for lambda expression
                
                Log.d(TAG, "Checking index " + index + "...");
                
                // Check if already in database
                ImageMetadata existing = imageDao.getByHistoryIndex(index);
                if (existing != null) {
                    Log.d(TAG, "  Already in database, skipping");
                    continue;
                }
                
                // Check if Firebase URL exists in SharedPreferences
                String firebaseUrl = historyPrefs.getString("firebase_image_url_" + index, null);
                Log.d(TAG, "  Firebase URL in history: " + (firebaseUrl != null ? "Found" : "Not found"));
                
                if (firebaseUrl == null) {
                    firebaseUrl = treatmentPrefs.getString("firebase_image_url_" + index, null);
                    Log.d(TAG, "  Firebase URL in treatment: " + (firebaseUrl != null ? "Found" : "Not found"));
                }
                
                // Check if local file exists
                File imagesDir = new File(context.getFilesDir(), "rice_scans");
                File[] files = imagesDir.listFiles((dir, name) -> 
                    name.startsWith("scan_" + index + "_") && name.endsWith(".jpg")
                );
                
                String localPath = null;
                if (files != null && files.length > 0) {
                    localPath = files[0].getAbsolutePath();
                    Log.d(TAG, "  Local file: Found (" + files.length + " files)");
                } else {
                    Log.d(TAG, "  Local file: Not found");
                }
                
                // Create database entry if we have either Firebase URL or local file
                if (firebaseUrl != null || localPath != null) {
                    Log.d(TAG, "  Creating database entry for index " + index);
                    ImageMetadata metadata = new ImageMetadata();
                    metadata.historyIndex = index;
                    metadata.userId = userId;
                    metadata.localPath = localPath;
                    metadata.firebaseUrl = firebaseUrl;
                    metadata.diseaseName = treatmentPrefs.getString("disease_name_" + index, "");
                    metadata.severity = treatmentPrefs.getString("severity_" + index, "");
                    metadata.timestamp = treatmentPrefs.getLong("timestamp_" + index, System.currentTimeMillis());
                    metadata.pendingUpload = (firebaseUrl == null); // Need to upload if no Firebase URL
                    metadata.uploadFailed = false;
                    
                    // Generate thumbnail from local file if exists
                    if (localPath != null) {
                        File localFile = new File(localPath);
                        if (localFile.exists()) {
                            try {
                                // Load bitmap and generate thumbnail
                                android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeFile(localPath);
                                if (bitmap != null) {
                                    String thumbPath = generateThumbnail(bitmap, index);
                                    metadata.thumbnailPath = thumbPath;
                                    bitmap.recycle();
                                    Log.d(TAG, "   Generated thumbnail for legacy image");
                                }
                            } catch (Exception e) {
                                Log.w(TAG, "   Could not generate thumbnail: " + e.getMessage());
                            }
                        }
                    }
                    
                    long insertedId = imageDao.insert(metadata);
                    migrated++;
                    
                    Log.e(TAG, "✅ Migrated index " + index + " to database (DB ID: " + insertedId + ")");
                    Log.e(TAG, "   Disease: " + metadata.diseaseName);
                    Log.e(TAG, "   Local: " + (localPath != null ? "Yes" : "No"));
                    Log.e(TAG, "   Firebase: " + (firebaseUrl != null ? "Yes" : "No"));
                    Log.e(TAG, "   Thumbnail: " + (metadata.thumbnailPath != null ? "Yes" : "No"));
                    if (firebaseUrl != null) {
                        Log.e(TAG, "   URL: " + firebaseUrl.substring(0, Math.min(100, firebaseUrl.length())));
                    }
                } else {
                    Log.d(TAG, "  Skipping index " + index + " (no Firebase URL or local file)");
                }
            }
            
            Log.d(TAG, "✅ Migration complete: " + migrated + " images migrated");
            Log.d(TAG, "════════════════════════════════");
        });
    }
    
    /**
     * Diagnostic method to check all images in database
     */
    public void debugPrintAllImages() {
        executor.execute(() -> {
            java.util.List<ImageMetadata> allImages = imageDao.getAllImages();
            Log.e(TAG, "════════════════════════════════");
            Log.e(TAG, "📊 ALL IMAGES IN DATABASE");
            Log.e(TAG, "Total count: " + allImages.size());
            Log.e(TAG, "════════════════════════════════");
            
            for (ImageMetadata img : allImages) {
                Log.e(TAG, "Index " + img.historyIndex + ":");
                Log.e(TAG, "  Disease: " + img.diseaseName);
                Log.e(TAG, "  Local: " + (img.localPath != null ? "✓" : "✗"));
                Log.e(TAG, "  Thumbnail: " + (img.thumbnailPath != null ? "✓" : "✗"));
                Log.e(TAG, "  Firebase: " + (img.firebaseUrl != null ? "✓" : "✗"));
                if (img.firebaseUrl != null) {
                    Log.e(TAG, "  URL: " + img.firebaseUrl.substring(0, Math.min(80, img.firebaseUrl.length())) + "...");
                }
                Log.e(TAG, "  ---");
            }
            Log.e(TAG, "════════════════════════════════");
        });
    }
    
    /**
     * Completely delete an image (Room DB + local files + Firebase Storage)
     * Call this when user deletes a scan to ensure complete removal
     */
    public void deleteImage(int historyIndex, DeleteCallback callback) {
        executor.execute(() -> {
            Log.e(TAG, "════════════════════════════════");
            Log.e(TAG, "🗑️ DELETING IMAGE: index " + historyIndex);
            
            ImageMetadata metadata = imageDao.getByHistoryIndex(historyIndex);
            
            if (metadata == null) {
                Log.w(TAG, "No image metadata found for index: " + historyIndex);
                if (callback != null) callback.onSuccess();
                return;
            }
            
            // 1. Delete from Firebase Storage if URL exists
            if (metadata.firebaseUrl != null && !metadata.firebaseUrl.isEmpty()) {
                try {
                    com.google.firebase.storage.StorageReference storageRef = 
                        com.google.firebase.storage.FirebaseStorage.getInstance().getReferenceFromUrl(metadata.firebaseUrl);
                    
                    storageRef.delete()
                        .addOnSuccessListener(aVoid -> {
                            Log.e(TAG, "✅ Deleted from Firebase Storage");
                        })
                        .addOnFailureListener(e -> {
                            Log.w(TAG, "⚠️ Could not delete from Firebase Storage: " + e.getMessage());
                        });
                } catch (Exception e) {
                    Log.w(TAG, "Error deleting from Firebase Storage: " + e.getMessage());
                }
            }
            
            // 2. Delete local files
            int filesDeleted = 0;
            if (metadata.localPath != null) {
                File localFile = new File(metadata.localPath);
                if (localFile.exists() && localFile.delete()) {
                    Log.d(TAG, "✅ Deleted local file");
                    filesDeleted++;
                }
            }
            
            if (metadata.thumbnailPath != null) {
                File thumbFile = new File(metadata.thumbnailPath);
                if (thumbFile.exists() && thumbFile.delete()) {
                    Log.d(TAG, "✅ Deleted thumbnail file");
                    filesDeleted++;
                }
            }
            
            // 3. Delete from Room database
            imageDao.delete(metadata.id);
            Log.e(TAG, "✅ Deleted from Room database");
            
            // 4. Clear from SharedPreferences
            String userId = getCurrentUserId();
            android.content.SharedPreferences historyPrefs = context.getSharedPreferences("history_" + userId, Context.MODE_PRIVATE);
            android.content.SharedPreferences treatmentPrefs = context.getSharedPreferences("treatment_history_" + userId, Context.MODE_PRIVATE);
            
            historyPrefs.edit().remove("firebase_image_url_" + historyIndex).apply();
            treatmentPrefs.edit().remove("firebase_image_url_" + historyIndex).apply();
            Log.d(TAG, "✅ Cleared from SharedPreferences");
            
            Log.e(TAG, "✅ IMAGE DELETION COMPLETE");
            Log.e(TAG, "   Files deleted: " + filesDeleted);
            Log.e(TAG, "════════════════════════════════");
            
            if (callback != null) callback.onSuccess();
        });
    }
    
    /**
     * Get pending upload count
     */
    public void getPendingUploadCount(CountCallback callback) {
        executor.execute(() -> {
            int count = imageDao.getPendingUploadCount();
            callback.onCount(count);
        });
    }
    
    /**
     * Update Firestore document with Firebase Storage URL after successful upload
     */
    private void updateFirestoreWithImageUrl(int historyIndex, String firebaseUrl) {
        // Get userId from RiceCuePrefs (for passcode login)
        android.content.SharedPreferences riceCuePrefs = context.getSharedPreferences("RiceCuePrefs", Context.MODE_PRIVATE);
        String userId = riceCuePrefs.getString("userId", null);
        if (userId == null || userId.isEmpty()) {
            Log.w(TAG, "⚠️ No userId found in RiceCuePrefs, cannot update Firestore");
            return;
        }

        Log.d(TAG, "🔄 Updating Firestore document with Firebase URL for historyIndex: " + historyIndex);

        final int maxAttempts = 3;
        final int[] attempt = {0};

        Runnable tryUpdate = new Runnable() {
            @Override
            public void run() {
                firestore.collection("users").document(userId).collection("scans")
                        .whereEqualTo("historyIndex", historyIndex)
                        .limit(1)
                        .get()
                        .addOnSuccessListener(queryDocumentSnapshots -> {
                            if (queryDocumentSnapshots.isEmpty()) {
                                attempt[0]++;
                                if (attempt[0] < maxAttempts) {
                                    long delayMs = attempt[0] * 1000L; // 1s, 2s backoff
                                    Log.w(TAG, "⚠️ No Firestore document yet for index " + historyIndex + ". Retrying in " + delayMs + "ms...");
                                    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(this, delayMs);
                                } else {
                                    Log.w(TAG, "⚠️ No Firestore document found after retries for index: " + historyIndex);
                                }
                                return;
                            }

                            DocumentSnapshot document = queryDocumentSnapshots.getDocuments().get(0);
                            document.getReference().update("firebaseImageUrl", firebaseUrl)
                                    .addOnSuccessListener(aVoid -> Log.d(TAG, "✅ Firestore document updated with Firebase URL: " + document.getId()))
                                    .addOnFailureListener(e -> Log.e(TAG, "❌ Failed to update Firestore document URL: " + e.getMessage()));
                        })
                        .addOnFailureListener(e -> Log.e(TAG, "❌ Failed querying document for index " + historyIndex + ": " + e.getMessage()));
            }
        };

        tryUpdate.run();
    }
    
    /**
     * Get current user ID
     * FIXED: Check SharedPreferences first (passcode login doesn't use Firebase Auth)
     */
    private String getCurrentUserId() {
        // First try SharedPreferences (set during passcode login)
        android.content.SharedPreferences prefs = context.getSharedPreferences("RiceCuePrefs", Context.MODE_PRIVATE);
        String userId = prefs.getString("userId", null);
        
        if (userId != null && !userId.isEmpty()) {
            Log.d(TAG, "getUserId from SharedPreferences: " + userId);
            return userId;
        }
        
        // Fallback: Try Firebase Auth (for registration flow)
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            Log.d(TAG, "getUserId from Firebase Auth: " + user.getUid());
            return user.getUid();
        }
        
        // Last resort: anonymous (should never happen now)
        String anonymousId = "anonymous_" + android.provider.Settings.Secure.getString(
                context.getContentResolver(), 
                android.provider.Settings.Secure.ANDROID_ID
        );
        Log.w(TAG, "No userId found, using anonymous: " + anonymousId);
        return anonymousId;
    }
    
    // Callback interfaces
    public interface SaveCallback {
        void onSuccess(String localPath);
        void onError(String error);
    }
    
    public interface ImageUrlCallback {
        void onFirebaseUrl(String url);
        void onLocalPath(String path);
        void onError(String error);
    }
    
    public interface CountCallback {
        void onCount(int count);
    }
    
    public interface DeleteCallback {
        void onSuccess();
        void onError(String error);
    }
    
    /**
     * Update Firebase URL for rescan images
     * Parses filename to extract parentHistoryIndex and rescanNumber
     */
    private void updateRescanFirebaseUrl(String fileName, String firebaseUrl) {
        Log.d(TAG, "=== Updating rescan Firebase URL ===");
        Log.d(TAG, "FileName: " + fileName);
        Log.d(TAG, "URL: " + firebaseUrl);
        
        try {
            // Parse filename: scan_5_rescan1_1697654321.jpg
            // Extract parentHistoryIndex and rescanNumber
            String[] parts = fileName.split("_");
            if (parts.length < 4 || !parts[2].startsWith("rescan")) {
                Log.e(TAG, "❌ Invalid rescan filename format: " + fileName);
                return;
            }
            
            int parentHistoryIndex = Integer.parseInt(parts[1]);
            String rescanNumberStr = parts[2].replace("rescan", "");
            int rescanNumber = Integer.parseInt(rescanNumberStr);
            
            Log.d(TAG, "Parsed: parentHistoryIndex=" + parentHistoryIndex + ", rescanNumber=" + rescanNumber);
            
            executor.execute(() -> {
                // Update RescanRecord in Room DB
                java.util.List<RescanRecord> rescans = rescanDao.getRescansByHistoryIndex(parentHistoryIndex);
                if (rescans != null && !rescans.isEmpty()) {
                    for (RescanRecord rescan : rescans) {
                        if (rescan.rescanNumber == rescanNumber) {
                            rescan.firebaseImageUrl = firebaseUrl;
                            rescan.imagePendingUpload = false;
                            rescanDao.update(rescan);
                            Log.d(TAG, "✅ RescanRecord updated with Firebase URL");
                            
                            // Update Firestore rescan document
                            if (rescan.parentFirestoreScanId != null && rescan.firestoreRescanId != null) {
                                updateRescanFirestoreUrl(rescan.parentFirestoreScanId, rescan.firestoreRescanId, firebaseUrl);
                            }
                            break;
                        }
                    }
                } else {
                    Log.w(TAG, "⚠️ No rescans found for parentHistoryIndex: " + parentHistoryIndex);
                }
            });
            
        } catch (Exception e) {
            Log.e(TAG, "❌ Error parsing rescan filename: " + fileName, e);
        }
    }
    
    /**
     * Update Firebase URL in Firestore rescan document
     */
    private void updateRescanFirestoreUrl(String parentScanId, String rescanId, String firebaseUrl) {
        FirestoreScanManager firestoreManager = new FirestoreScanManager(context);
        firestoreManager.updateRescanImageUrl(parentScanId, rescanId, firebaseUrl, new FirestoreScanManager.SaveCallback() {
            @Override
            public void onSuccess(String id) {
                Log.d(TAG, "✅ Firestore rescan document updated with image URL");
            }
            
            @Override
            public void onError(String error) {
                Log.e(TAG, "❌ Failed to update Firestore rescan: " + error);
            }
        });
    }
}
