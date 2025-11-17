package com.example.ricecue.database;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import com.example.ricecue.firebase.FirestoreScanManager;
import com.example.ricecue.sync.ImageSyncManager;
import com.example.ricecue.utils.NetworkUtil;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Manager for handling rescan operations
 * Coordinates between Room DB, Firestore, and Firebase Storage
 */
public class RescanManager {
    
    private static final String TAG = "RescanManager";
    private static RescanManager instance;
    private final AppDatabase database;
    private final RescanRecordDao rescanDao;
    private final Executor executor;
    private final Context context;
    
    private RescanManager(Context context) {
        this.context = context.getApplicationContext();
        this.database = AppDatabase.getInstance(context);
        this.rescanDao = database.rescanRecordDao();
        this.executor = Executors.newSingleThreadExecutor();
    }
    
    public static synchronized RescanManager getInstance(Context context) {
        if (instance == null) {
            instance = new RescanManager(context);
        }
        return instance;
    }
    
    /**
     * Save a rescan with complete data
     */
    public void saveRescan(
        Bitmap rescanImage,
        int parentHistoryIndex,
        String parentFirestoreScanId,
        String originalDisease,
        String originalSeverity,
        String newDisease,
        String newSeverity,
        int confidenceLevel,
        String damagePercentage,
        String farmerName,
        String farmerId,
        String paddyLocation,
        String barangay,
        String municipality,
        String province,
        Double latitude,
        Double longitude,
        Float gpsAccuracy,
        boolean locationEnabled,
        RescanCallback callback
    ) {
        Log.d(TAG, "=== Saving rescan ===");
        Log.d(TAG, "Parent history index: " + parentHistoryIndex);
        Log.d(TAG, "Original: " + originalDisease + " (" + originalSeverity + ")");
        Log.d(TAG, "New: " + newDisease + " (" + newSeverity + ")");
        
        executor.execute(() -> {
            try {
                // 1. Get next rescan number based on COUNT (not MAX)
                // This ensures if rescans are deleted, numbering restarts from 1
                int existingCount = rescanDao.getRescanCount(parentHistoryIndex);
                
                // ✅ DIAGNOSTIC: List all existing rescans for debugging
                java.util.List<RescanRecord> existingRescans = rescanDao.getRescansByHistoryIndex(parentHistoryIndex);
                Log.d(TAG, "════════════════════════════════");
                Log.d(TAG, "RESCAN NUMBERING DIAGNOSTIC");
                Log.d(TAG, "Parent history index: " + parentHistoryIndex);
                Log.d(TAG, "COUNT query result: " + existingCount);
                Log.d(TAG, "Existing rescans in database:");
                if (existingRescans != null && !existingRescans.isEmpty()) {
                    for (RescanRecord r : existingRescans) {
                        Log.d(TAG, "  - Rescan #" + r.rescanNumber + " (ID: " + r.id + ", Status: " + r.status + ")");
                    }
                } else {
                    Log.d(TAG, "  (No rescans found)");
                }
                Log.d(TAG, "════════════════════════════════");
                
                int nextRescanNumber = existingCount + 1;
                Log.d(TAG, "Next rescan will be #" + nextRescanNumber);
                
                // 2. Create RescanRecord
                RescanRecord rescan = new RescanRecord();
                rescan.parentHistoryIndex = parentHistoryIndex;
                rescan.parentFirestoreScanId = parentFirestoreScanId;
                rescan.rescanNumber = nextRescanNumber;
                
                rescan.originalDisease = originalDisease;
                rescan.originalSeverity = originalSeverity;
                rescan.newDisease = newDisease;
                rescan.newSeverity = newSeverity;
                rescan.confidenceLevel = confidenceLevel;
                rescan.damagePercentage = damagePercentage;
                
                rescan.farmerName = farmerName;
                rescan.farmerId = farmerId;
                rescan.paddyLocation = paddyLocation;
                rescan.barangay = barangay;
                rescan.municipality = municipality;
                rescan.province = province;
                
                rescan.latitude = latitude;
                rescan.longitude = longitude;
                rescan.gpsAccuracy = gpsAccuracy;
                rescan.locationEnabled = locationEnabled;
                
                rescan.rescanDate = System.currentTimeMillis();
                rescan.syncedToFirestore = false;
                rescan.imagePendingUpload = true;
                
                // 3. Insert into database and get ID
                long rescanId = rescanDao.insert(rescan);
                Log.d(TAG, "✅ Rescan saved to Room DB with ID: " + rescanId);
                
                // 4. Save image using ImageSyncManager with rescan naming
                if (rescanImage != null) {
                    ImageSyncManager imageSyncManager = ImageSyncManager.getInstance(context);
                    
                    imageSyncManager.saveRescanImage(
                        rescanImage,
                        newDisease,
                        newSeverity,
                        parentHistoryIndex,
                        nextRescanNumber,
                        new ImageSyncManager.SaveCallback() {
                            @Override
                            public void onSuccess(String localPath) {
                                Log.d(TAG, "✅ Rescan image saved locally: " + localPath);
                                
                                // Update rescan record with local path
                                executor.execute(() -> {
                                    RescanRecord updated = rescanDao.getById((int) rescanId);
                                    if (updated != null) {
                                        updated.localImagePath = localPath;
                                        rescanDao.update(updated);
                                        Log.d(TAG, "✅ Updated rescan with local image path");
                                        
                                        // ✅ Now upload to Firebase Storage
                                        if (NetworkUtil.isNetworkAvailable(context)) {
                                            Log.d(TAG, "✅ Network available, uploading rescan image");
                                            imageSyncManager.uploadRescanImage((int) rescanId, parentHistoryIndex, nextRescanNumber);
                                        } else {
                                            Log.w(TAG, "⚠️ Offline - rescan image will sync later");
                                        }
                                    }
                                });
                            }
                            
                            @Override
                            public void onError(String error) {
                                Log.e(TAG, "❌ Failed to save rescan image: " + error);
                            }
                        }
                    );
                }
                
                // 5. Save to Firestore (as subcollection)
                if (parentFirestoreScanId != null && !parentFirestoreScanId.isEmpty()) {
                    FirestoreScanManager firestoreManager = new FirestoreScanManager(context);
                    firestoreManager.saveRescanToFirestore(
                        parentFirestoreScanId,
                        nextRescanNumber,
                        originalDisease,
                        originalSeverity,
                        newDisease,
                        newSeverity,
                        confidenceLevel,
                        damagePercentage,
                        paddyLocation,
                        latitude,
                        longitude,
                        gpsAccuracy,
                        locationEnabled,
                        rescan.rescanDate,
                        null, // Firebase image URL will be updated later after upload
                        new FirestoreScanManager.SaveCallback() {
                            @Override
                            public void onSuccess(String firestoreRescanId) {
                                Log.d(TAG, "✅ Rescan saved to Firestore: " + firestoreRescanId);
                                
                                // Update rescan record with Firestore ID
                                executor.execute(() -> {
                                    RescanRecord updated = rescanDao.getById((int) rescanId);
                                    if (updated != null) {
                                        updated.firestoreRescanId = firestoreRescanId;
                                        updated.syncedToFirestore = true;
                                        rescanDao.update(updated);
                                        Log.d(TAG, "✅ Updated rescan with Firestore ID");
                                    }
                                });
                            }
                            
                            @Override
                            public void onError(String error) {
                                Log.e(TAG, "❌ Failed to save rescan to Firestore: " + error);
                            }
                        }
                    );
                }
                
                if (callback != null) {
                    callback.onSuccess((int) rescanId, nextRescanNumber);
                }
                
            } catch (Exception e) {
                Log.e(TAG, "❌ Error saving rescan", e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }
    
    /**
     * Get all rescans for a specific scan
     */
    public void getRescansForScan(int historyIndex, RescansCallback callback) {
        executor.execute(() -> {
            try {
                List<RescanRecord> rescans = rescanDao.getRescansByHistoryIndex(historyIndex);
                if (callback != null) {
                    callback.onRescansLoaded(rescans);
                }
            } catch (Exception e) {
                Log.e(TAG, "❌ Error getting rescans: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onRescansLoaded(null);
                }
            }
        });
    }
    
    /**
     * Get latest rescan for a scan
     */
    public void getLatestRescan(int historyIndex, RescanSingleCallback callback) {
        executor.execute(() -> {
            try {
                RescanRecord rescan = rescanDao.getLatestRescanByHistoryIndex(historyIndex);
                if (callback != null) {
                    callback.onRescanLoaded(rescan);
                }
            } catch (Exception e) {
                Log.e(TAG, "❌ Error getting latest rescan: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onRescanLoaded(null);
                }
            }
        });
    }
    
    /**
     * Get rescan count for a scan
     */
    public void getRescanCount(int historyIndex, CountCallback callback) {
        executor.execute(() -> {
            try {
                int count = rescanDao.getRescanCount(historyIndex);
                if (callback != null) {
                    callback.onCountLoaded(count);
                }
            } catch (Exception e) {
                Log.e(TAG, "❌ Error getting rescan count: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onCountLoaded(0);
                }
            }
        });
    }
    
    /**
     * Update rescan with Firebase image URL
     */
    public void updateRescanImageUrl(int rescanId, String firebaseUrl) {
        executor.execute(() -> {
            try {
                RescanRecord rescan = rescanDao.getById(rescanId);
                if (rescan != null) {
                    rescan.firebaseImageUrl = firebaseUrl;
                    rescan.imagePendingUpload = false;
                    rescan.updatedAt = System.currentTimeMillis();
                    rescanDao.update(rescan);
                    Log.d(TAG, "✅ Updated rescan with Firebase URL");
                }
            } catch (Exception e) {
                Log.e(TAG, "❌ Error updating rescan image URL: " + e.getMessage(), e);
            }
        });
    }
    
    /**
     * Callback interface for save operations
     */
    public interface RescanCallback {
        void onSuccess(int rescanId, int rescanNumber);
        void onError(String error);
    }
    
    /**
     * Callback interface for loading multiple rescans
     */
    public interface RescansCallback {
        void onRescansLoaded(List<RescanRecord> rescans);
    }
    
    /**
     * Callback interface for loading a single rescan
     */
    public interface RescanSingleCallback {
        void onRescanLoaded(RescanRecord rescan);
    }
    
    /**
     * Callback interface for count operations
     */
    public interface CountCallback {
        void onCountLoaded(int count);
    }
    
    /**
     * Delete a specific rescan from both Room DB and Firestore
     */
    public void deleteRescan(int rescanId, DeleteCallback callback) {
        executor.execute(() -> {
            try {
                RescanRecord rescan = rescanDao.getById(rescanId);
                if (rescan == null) {
                    Log.e(TAG, "❌ Rescan not found: " + rescanId);
                    if (callback != null) callback.onError("Rescan not found");
                    return;
                }
                
                Log.d(TAG, "Deleting rescan #" + rescan.rescanNumber + " (ID: " + rescanId + ")");
                
                // 1. Delete from Room DB
                rescanDao.delete(rescan);
                Log.d(TAG, "✅ Deleted from Room DB");
                
                // 2. Delete local image file
                if (rescan.localImagePath != null) {
                    java.io.File localFile = new java.io.File(rescan.localImagePath);
                    if (localFile.exists()) {
                        localFile.delete();
                        Log.d(TAG, "✅ Deleted local image file");
                    }
                }
                
                // 3. Delete from Firestore
                if (rescan.parentFirestoreScanId != null && rescan.firestoreRescanId != null) {
                    deleteRescanFromFirestore(rescan.parentFirestoreScanId, rescan.firestoreRescanId);
                }
                
                // 4. Delete from Firebase Storage
                if (rescan.firebaseImageUrl != null && !rescan.firebaseImageUrl.isEmpty()) {
                    deleteRescanFromStorage(rescan.firebaseImageUrl);
                }
                
                if (callback != null) {
                    callback.onSuccess();
                }
                
            } catch (Exception e) {
                Log.e(TAG, "❌ Error deleting rescan: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }
    
    /**
     * Delete all rescans for a specific parent scan
     */
    public void deleteAllRescans(int parentHistoryIndex, DeleteCallback callback) {
        executor.execute(() -> {
            try {
                java.util.List<RescanRecord> rescans = rescanDao.getRescansByHistoryIndex(parentHistoryIndex);
                
                if (rescans == null || rescans.isEmpty()) {
                    Log.d(TAG, "No rescans to delete for historyIndex: " + parentHistoryIndex);
                    if (callback != null) callback.onSuccess();
                    return;
                }
                
                Log.d(TAG, "Deleting " + rescans.size() + " rescans for historyIndex: " + parentHistoryIndex);
                
                for (RescanRecord rescan : rescans) {
                    // Delete from Room DB
                    rescanDao.delete(rescan);
                    
                    // Delete local file
                    if (rescan.localImagePath != null) {
                        java.io.File localFile = new java.io.File(rescan.localImagePath);
                        if (localFile.exists()) {
                            localFile.delete();
                        }
                    }
                    
                    // Delete from Firestore
                    if (rescan.parentFirestoreScanId != null && rescan.firestoreRescanId != null) {
                        deleteRescanFromFirestore(rescan.parentFirestoreScanId, rescan.firestoreRescanId);
                    }
                    
                    // Delete from Firebase Storage
                    if (rescan.firebaseImageUrl != null) {
                        deleteRescanFromStorage(rescan.firebaseImageUrl);
                    }
                }
                
                Log.d(TAG, "✅ All rescans deleted");
                if (callback != null) {
                    callback.onSuccess();
                }
                
            } catch (Exception e) {
                Log.e(TAG, "❌ Error deleting rescans: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }
    
    /**
     * Delete rescan from Firestore
     */
    private void deleteRescanFromFirestore(String parentScanId, String rescanId) {
        android.content.SharedPreferences prefs = context.getSharedPreferences("RiceCuePrefs", android.content.Context.MODE_PRIVATE);
        String userId = prefs.getString("userId", null);
        
        if (userId == null) {
            Log.e(TAG, "Cannot delete from Firestore - no userId");
            return;
        }
        
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
            .collection("users")
            .document(userId)
            .collection("scans")
            .document(parentScanId)
            .collection("rescans")
            .document(rescanId)
            .delete()
            .addOnSuccessListener(aVoid -> {
                Log.d(TAG, "✅ Deleted rescan from Firestore: " + rescanId);
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "❌ Failed to delete from Firestore: " + e.getMessage());
            });
    }
    
    /**
     * Delete rescan image from Firebase Storage
     */
    private void deleteRescanFromStorage(String firebaseUrl) {
        try {
            com.google.firebase.storage.StorageReference storageRef = 
                com.google.firebase.storage.FirebaseStorage.getInstance().getReferenceFromUrl(firebaseUrl);
            
            storageRef.delete()
                .addOnSuccessListener(aVoid -> {
                    Log.d(TAG, "✅ Deleted rescan image from Firebase Storage");
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "❌ Failed to delete from Storage: " + e.getMessage());
                });
        } catch (Exception e) {
            Log.e(TAG, "❌ Error deleting from Storage: " + e.getMessage());
        }
    }
    
    /**
     * Callback interface for delete operations
     */
    public interface DeleteCallback {
        void onSuccess();
        void onError(String error);
    }
}

