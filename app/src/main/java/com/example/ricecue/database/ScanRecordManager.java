package com.example.ricecue.database;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Manager class for ScanRecord database operations
 * Provides high-level methods for saving and retrieving scan records
 */
public class ScanRecordManager {

    private static final String TAG = "ScanRecordManager";
    private static ScanRecordManager instance;
    private final AppDatabase database;
    private final ExecutorService executorService;
    private final Context context;

    private ScanRecordManager(Context context) {
        this.context = context.getApplicationContext();
        this.database = AppDatabase.getInstance(context);
        this.executorService = Executors.newSingleThreadExecutor();
    }

    public static synchronized ScanRecordManager getInstance(Context context) {
        if (instance == null) {
            instance = new ScanRecordManager(context);
        }
        return instance;
    }

    /**
     * Save a scan record to the database
     */
    public void saveScanRecord(ScanRecord scanRecord, Bitmap imageBitmap, SaveCallback callback) {
        executorService.execute(() -> {
            try {
                // Ensure farmer data is populated before saving
                populateFarmerDataIfNeeded(scanRecord, () -> {
                    try {
                        // ✅ Log farmerId before saving to debug
                        Log.d(TAG, "💾 Saving scan record - farmerId: '" + scanRecord.farmerId +
                                "', disease: " + scanRecord.diseaseName +
                                ", status: '" + scanRecord.status + "'");

                        // Save the scan record
                        long id = database.scanRecordDao().insert(scanRecord);
                        scanRecord.id = (int) id;

                        Log.d(TAG, "✅ Scan record saved with ID: " + id + ", farmerId: '" + scanRecord.farmerId + "'");

                        // ✅ CRITICAL FIX: Save image if bitmap is provided
                        if (imageBitmap == null) {
                            Log.w(TAG, "⚠️ Image bitmap is NULL for historyIndex: " + scanRecord.historyIndex);
                        } else if (imageBitmap.isRecycled()) {
                            Log.w(TAG, "⚠️ Image bitmap is RECYCLED for historyIndex: " + scanRecord.historyIndex);
                        } else {
                            Log.d(TAG, "✅ Image bitmap provided, saving image file...");
                            Log.d(TAG, "   Bitmap dimensions: " + imageBitmap.getWidth() + "x" + imageBitmap.getHeight());
                            Log.d(TAG, "   historyIndex: " + scanRecord.historyIndex);
                            com.example.ricecue.sync.ImageSyncManager imageSyncManager =
                                    com.example.ricecue.sync.ImageSyncManager.getInstance(context);

                            // Compress bitmap to reduce size
                            android.graphics.Bitmap compressedBitmap =
                                    com.example.ricecue.utils.ImageHelper.compressBitmap(imageBitmap, 1024, 1024);

                            imageSyncManager.saveImage(
                                    compressedBitmap,
                                    scanRecord.diseaseName,
                                    scanRecord.severity,
                                    scanRecord.historyIndex,
                                    new com.example.ricecue.sync.ImageSyncManager.SaveCallback() {
                                        @Override
                                        public void onSuccess(String localPath) {
                                            Log.d(TAG, "✅ Image saved successfully at: " + localPath);
                                            // Update scan record with local path
                                            scanRecord.localImagePath = localPath;
                                            database.scanRecordDao().update(scanRecord);
                                            // Update SharedPreferences with local path
                                            updateSharedPreferencesForInstantUI(scanRecord);
                                        }

                                        @Override
                                        public void onError(String error) {
                                            Log.e(TAG, "❌ Error saving image: " + error);
                                            // Continue anyway - record is saved
                                        }
                                    }
                            );
                        } // End if (imageBitmap != null && !imageBitmap.isRecycled())

                        // ✅ PHASE 5: Update SharedPreferences immediately for instant UI updates
                        // This ensures cards/images display immediately even though Room is primary storage
                        updateSharedPreferencesForInstantUI(scanRecord);

                        if (callback != null) {
                            callback.onSuccess(scanRecord);
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "❌ Error saving scan record: " + e.getMessage(), e);
                        if (callback != null) {
                            callback.onError(e.getMessage());
                        }
                    }
                });

            } catch (Exception e) {
                Log.e(TAG, "❌ Error saving scan record: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }

    /**
     * Populate farmer data from Firestore if not already set
     */
    private void populateFarmerDataIfNeeded(ScanRecord scanRecord, Runnable onComplete) {
        // If farmer data is already set, skip
        if (scanRecord.farmerId != null && scanRecord.farmerName != null) {
            onComplete.run();
            return;
        }

        String userId = getCurrentUserId();
        if (userId == null || userId.isEmpty() || userId.startsWith("anonymous_")) {
            // No user ID or anonymous - save without farmer data
            scanRecord.farmerId = userId;
            onComplete.run();
            return;
        }

        scanRecord.farmerId = userId;

        // Fetch farmer info from Firestore
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users")
                .document(userId)
                .get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists()) {
                        String firstName = documentSnapshot.getString("firstName");
                        String lastName = documentSnapshot.getString("lastName");
                        String middleName = documentSnapshot.getString("middleName");

                        // Format farmer name
                        scanRecord.farmerName = formatFarmerName(firstName, middleName, lastName);

                        // Get location info if not set
                        if (scanRecord.barangay == null) {
                            scanRecord.barangay = documentSnapshot.getString("barangay");
                        }
                        if (scanRecord.municipality == null) {
                            scanRecord.municipality = documentSnapshot.getString("municipality");
                        }
                        if (scanRecord.province == null) {
                            scanRecord.province = documentSnapshot.getString("province");
                        }

                        // Get mobile number
                        try {
                            Long mobileNumberLong = documentSnapshot.getLong("mobileNumber");
                            if (mobileNumberLong != null) {
                                scanRecord.mobileNumber = String.valueOf(mobileNumberLong);
                            }
                        } catch (Exception e) {
                            Log.w(TAG, "Could not get mobileNumber: " + e.getMessage());
                        }

                        Log.d(TAG, "✅ Farmer data populated: " + scanRecord.farmerName);
                    }
                    onComplete.run();
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "⚠️ Could not fetch farmer data: " + e.getMessage());
                    // Continue anyway - save without farmer data
                    onComplete.run();
                });
    }

    /**
     * Format farmer name: "Dela Cruz, Juan M"
     */
    private String formatFarmerName(String firstName, String middleName, String lastName) {
        StringBuilder name = new StringBuilder();

        if (lastName != null && !lastName.isEmpty()) {
            name.append(lastName.trim());
        } else {
            name.append("Unknown");
        }

        name.append(", ");

        if (firstName != null && !firstName.isEmpty()) {
            name.append(firstName.trim());
        }
        if (middleName != null && !middleName.isEmpty()) {
            String initial = middleName.trim().substring(0, 1).toUpperCase();
            name.append(" ").append(initial);
        }

        return name.toString();
    }

    /**
     * Update SharedPreferences immediately after Room save for instant UI updates
     * Phase 5: Gradual migration - still keep SharedPreferences in sync for now
     */
    private void updateSharedPreferencesForInstantUI(ScanRecord scanRecord) {
        try {
            String userId = getCurrentUserId();
            if (userId == null || userId.isEmpty() || scanRecord.historyIndex <= 0) {
                return;
            }

            // Update both history_ and treatment_history SharedPreferences
            android.content.SharedPreferences historyPrefs =
                    context.getSharedPreferences("history_" + userId, android.content.Context.MODE_PRIVATE);
            android.content.SharedPreferences treatmentPrefs =
                    context.getSharedPreferences("treatment_history_" + userId, android.content.Context.MODE_PRIVATE);

            android.content.SharedPreferences.Editor historyEditor = historyPrefs.edit();
            android.content.SharedPreferences.Editor treatmentEditor = treatmentPrefs.edit();

            int index = scanRecord.historyIndex;

            // Update disease info
            if (scanRecord.diseaseName != null) {
                historyEditor.putString("disease_name_" + index, scanRecord.diseaseName);
                treatmentEditor.putString("disease_name_" + index, scanRecord.diseaseName);
            }

            if (scanRecord.severity != null) {
                historyEditor.putString("severity_" + index, scanRecord.severity);
                treatmentEditor.putString("severity_" + index, scanRecord.severity);
            }

            if (scanRecord.damagePercentage != null) {
                historyEditor.putString("damage_percentage_" + index, scanRecord.damagePercentage);
                treatmentEditor.putString("damage_percentage_" + index, scanRecord.damagePercentage);
            }

            if (scanRecord.treatment != null) {
                historyEditor.putString("treatment_text_" + index, scanRecord.treatment);
                treatmentEditor.putString("treatment_text_" + index, scanRecord.treatment);
            }

            // Update timestamps
            historyEditor.putLong("timestamp_" + index, scanRecord.datescanned);
            treatmentEditor.putLong("timestamp_" + index, scanRecord.datescanned);

            // Update other fields
            historyEditor.putInt("accuracy_" + index, scanRecord.confidenceLevel);
            treatmentEditor.putInt("accuracy_" + index, scanRecord.confidenceLevel);

            if (scanRecord.location != null) {
                historyEditor.putString("paddy_location_" + index, scanRecord.location);
                treatmentEditor.putString("paddy_location_" + index, scanRecord.location);
            }

            if (scanRecord.status != null) {
                historyEditor.putString("status_" + index, scanRecord.status);
                treatmentEditor.putString("status_" + index, scanRecord.status);
            }

            // Update image URL if available
            if (scanRecord.firebaseImageUrl != null && !scanRecord.firebaseImageUrl.isEmpty()) {
                historyEditor.putString("firebase_image_url_" + index, scanRecord.firebaseImageUrl);
                treatmentEditor.putString("firebase_image_url_" + index, scanRecord.firebaseImageUrl);
            }

            if (scanRecord.localImagePath != null && !scanRecord.localImagePath.isEmpty()) {
                historyEditor.putString("local_image_path_" + index, scanRecord.localImagePath);
                treatmentEditor.putString("local_image_path_" + index, scanRecord.localImagePath);
            }

            // ✅ Also check ImageMetadata for image paths if not in ScanRecord
            if ((scanRecord.firebaseImageUrl == null || scanRecord.firebaseImageUrl.isEmpty()) &&
                    (scanRecord.localImagePath == null || scanRecord.localImagePath.isEmpty())) {
                try {
                    com.example.ricecue.database.ImageMetadata imageMeta =
                            database.imageDao().getByHistoryIndex(index);
                    if (imageMeta != null) {
                        if (imageMeta.firebaseUrl != null && !imageMeta.firebaseUrl.isEmpty()) {
                            historyEditor.putString("firebase_image_url_" + index, imageMeta.firebaseUrl);
                            treatmentEditor.putString("firebase_image_url_" + index, imageMeta.firebaseUrl);
                        }
                        if (imageMeta.localPath != null && !imageMeta.localPath.isEmpty()) {
                            historyEditor.putString("local_image_path_" + index, imageMeta.localPath);
                            treatmentEditor.putString("local_image_path_" + index, imageMeta.localPath);
                        }
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Could not fetch ImageMetadata: " + e.getMessage());
                }
            }

            // Update counts
            int currentHistoryCount = historyPrefs.getInt("history_count", 0);
            int currentTreatmentCount = treatmentPrefs.getInt("treatment_count", 0);
            if (index > currentHistoryCount) {
                historyEditor.putInt("history_count", index);
            }
            if (index > currentTreatmentCount) {
                treatmentEditor.putInt("treatment_count", index);
            }

            // Apply changes (use apply() for async, but commit() for immediate)
            historyEditor.apply();
            treatmentEditor.apply();

            Log.d(TAG, "✅ SharedPreferences updated for instant UI (index: " + index + ")");

        } catch (Exception e) {
            Log.w(TAG, "⚠️ Could not update SharedPreferences: " + e.getMessage());
        }
    }

    /**
     * Get a scan record by ID
     */
    public void getScanRecord(int id, ScanRecordCallback callback) {
        executorService.execute(() -> {
            try {
                ScanRecord record = database.scanRecordDao().getById(id);
                if (callback != null) {
                    callback.onSuccess(record);
                }
            } catch (Exception e) {
                Log.e(TAG, "❌ Error getting scan record: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }

    /**
     * Get all scan records
     */
    public void getAllScanRecords(ScanRecordsCallback callback) {
        executorService.execute(() -> {
            try {
                List<ScanRecord> records = database.scanRecordDao().getAll();
                if (callback != null) {
                    callback.onSuccess(records);
                }
            } catch (Exception e) {
                Log.e(TAG, "❌ Error getting all scan records: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }

    /**
     * Update a scan record
     */
    public void updateScanRecord(ScanRecord scanRecord, ScanRecordCallback callback) {
        executorService.execute(() -> {
            try {
                database.scanRecordDao().update(scanRecord);
                Log.d(TAG, "✅ Scan record updated");
                if (callback != null) {
                    callback.onSuccess(scanRecord);
                }
            } catch (Exception e) {
                Log.e(TAG, "❌ Error updating scan record: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }

    /**
     * Delete a scan record from Room DB, SharedPreferences, and Firestore
     */
    public void deleteScanRecord(ScanRecord scanRecord, ScanRecordCallback callback) {
        executorService.execute(() -> {
            try {
                int historyIndex = scanRecord.historyIndex;

                // 1. Delete from Room DB
                database.scanRecordDao().delete(scanRecord);
                Log.d(TAG, "✅ Scan record deleted from Room DB");

                // 2. Delete from SharedPreferences (both history and treatment_history)
                deleteFromSharedPreferences(historyIndex);

                // 3. Delete from Firestore if synced
                if (scanRecord.syncedToFirestore && scanRecord.farmerId != null) {
                    deleteFromFirestore(scanRecord.farmerId, historyIndex);
                }

                Log.d(TAG, "✅ Scan record completely deleted (index: " + historyIndex + ")");
                if (callback != null) {
                    callback.onSuccess(null);
                }
            } catch (Exception e) {
                Log.e(TAG, "❌ Error deleting scan record: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }

    /**
     * Delete scan data from SharedPreferences
     */
    private void deleteFromSharedPreferences(int historyIndex) {
        try {
            String userId = getCurrentUserId();

            // Delete from history SharedPreferences
            android.content.SharedPreferences historyPrefs =
                    context.getSharedPreferences("history_" + userId, android.content.Context.MODE_PRIVATE);
            android.content.SharedPreferences.Editor historyEditor = historyPrefs.edit();

            historyEditor.remove("disease_name_" + historyIndex);
            historyEditor.remove("severity_" + historyIndex);
            historyEditor.remove("damage_percentage_" + historyIndex);
            historyEditor.remove("treatment_text_" + historyIndex);
            historyEditor.remove("timestamp_" + historyIndex);
            historyEditor.remove("accuracy_" + historyIndex);
            historyEditor.remove("paddy_location_" + historyIndex);
            historyEditor.remove("status_" + historyIndex);
            historyEditor.remove("firebase_image_url_" + historyIndex);
            historyEditor.apply();

            // Delete from treatment_history SharedPreferences
            android.content.SharedPreferences treatmentPrefs =
                    context.getSharedPreferences("treatment_history_" + userId, android.content.Context.MODE_PRIVATE);
            android.content.SharedPreferences.Editor treatmentEditor = treatmentPrefs.edit();

            treatmentEditor.remove("disease_name_" + historyIndex);
            treatmentEditor.remove("severity_" + historyIndex);
            treatmentEditor.remove("damage_percentage_" + historyIndex);
            treatmentEditor.remove("treatment_text_" + historyIndex);
            treatmentEditor.remove("timestamp_" + historyIndex);
            treatmentEditor.remove("accuracy_" + historyIndex);
            treatmentEditor.remove("paddy_location_" + historyIndex);
            treatmentEditor.remove("status_" + historyIndex);
            treatmentEditor.remove("firebase_image_url_" + historyIndex);
            treatmentEditor.remove("checkbox_1_" + historyIndex);
            treatmentEditor.remove("checkbox_2_" + historyIndex);
            treatmentEditor.remove("checkbox_3_" + historyIndex);
            treatmentEditor.remove("checkbox_4_" + historyIndex);
            treatmentEditor.apply();

            Log.d(TAG, "✅ Deleted from SharedPreferences (index: " + historyIndex + ")");
        } catch (Exception e) {
            Log.e(TAG, "❌ Error deleting from SharedPreferences: " + e.getMessage(), e);
        }
    }

    /**
     * Delete scan from Firestore
     */
    private void deleteFromFirestore(String farmerId, int historyIndex) {
        // Implementation will query Firestore and delete matching scan
        // This is a placeholder - full implementation depends on Firestore structure
        Log.d(TAG, "Firestore deletion for index " + historyIndex + " (farmer: " + farmerId + ")");
    }

    /**
     * Get current user ID from SharedPreferences or Firebase Auth
     * ✅ FIXED: Check SharedPreferences first (for passcode login users)
     */
    private String getCurrentUserId() {
        // ✅ First try SharedPreferences (set during passcode login)
        android.content.SharedPreferences prefs = context.getSharedPreferences("RiceCuePrefs", android.content.Context.MODE_PRIVATE);
        String userId = prefs.getString("userId", null);

        if (userId != null && !userId.isEmpty()) {
            Log.d(TAG, "getCurrentUserId from SharedPreferences: " + userId);
            return userId;
        }

        // Fallback: Try Firebase Auth (for Firebase login users)
        try {
            com.google.firebase.auth.FirebaseUser user =
                    com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
            if (user != null && user.getUid() != null) {
                Log.d(TAG, "getCurrentUserId from Firebase Auth: " + user.getUid());
                return user.getUid();
            }
        } catch (Throwable e) {
            Log.w(TAG, "Error getting Firebase user: " + e.getMessage());
        }

        // Last resort: anonymous (should rarely happen for logged-in users)
        String androidId = android.provider.Settings.Secure.getString(
                context.getContentResolver(),
                android.provider.Settings.Secure.ANDROID_ID
        );
        String anonymousId = "anonymous_" + (androidId != null ? androidId : "unknown");
        Log.w(TAG, "⚠️ No userId found, using anonymous: " + anonymousId);
        return anonymousId;
    }

    /**
     * Get scan records by status
     */
    public void getScanRecordsByStatus(String status, ScanRecordsCallback callback) {
        executorService.execute(() -> {
            try {
                List<ScanRecord> records = database.scanRecordDao().getByStatus(status);
                if (callback != null) {
                    callback.onSuccess(records);
                }
            } catch (Exception e) {
                Log.e(TAG, "❌ Error getting scan records by status: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }

    /**
     * Get scan records with GPS coordinates
     */
    public void getScansWithGpsCoordinates(ScanRecordsCallback callback) {
        executorService.execute(() -> {
            try {
                List<ScanRecord> records = database.scanRecordDao().getScansWithGpsCoordinates();
                if (callback != null) {
                    callback.onSuccess(records);
                }
            } catch (Exception e) {
                Log.e(TAG, "❌ Error getting scans with GPS: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }

    /**
     * Convert scan record to JSON-like format for debugging
     */
    public String scanRecordToJson(ScanRecord record) {
        if (record == null) return "null";

        StringBuilder json = new StringBuilder();
        json.append("{\n");
        json.append("  \"id\": ").append(record.id).append(",\n");
        json.append("  \"diseaseName\": \"").append(record.diseaseName != null ? record.diseaseName : "null").append("\",\n");
        json.append("  \"severity\": \"").append(record.severity != null ? record.severity : "null").append("\",\n");
        json.append("  \"treatment\": \"").append(record.treatment != null ? record.treatment.replace("\"", "\\\"") : "null").append("\",\n");
        json.append("  \"location\": \"").append(record.location != null ? record.location : "null").append("\",\n");
        json.append("  \"datescanned\": ").append(record.datescanned).append(",\n");
        json.append("  \"confidenceLevel\": ").append(record.confidenceLevel).append(",\n");
        json.append("  \"damagePercentage\": \"").append(record.damagePercentage != null ? record.damagePercentage : "null").append("\",\n");
        json.append("  \"status\": \"").append(record.status != null ? record.status : "null").append("\",\n");
        json.append("  \"historyIndex\": ").append(record.historyIndex).append(",\n");
        json.append("  \"localImagePath\": \"").append(record.localImagePath != null ? record.localImagePath : "null").append("\",\n");
        json.append("  \"firebaseImageUrl\": \"").append(record.firebaseImageUrl != null ? record.firebaseImageUrl : "null").append("\",\n");
        json.append("  \"syncedToFirestore\": ").append(record.syncedToFirestore).append(",\n");
        json.append("  \"imagePendingUpload\": ").append(record.imagePendingUpload).append("\n");
        json.append("}");

        return json.toString();
    }

    /**
     * Shutdown the executor service
     */
    public void shutdown() {
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
        }
    }

    // Callback interfaces
    public interface SaveCallback {
        void onSuccess(ScanRecord scanRecord);
        void onError(String error);
    }

    public interface ScanRecordCallback {
        void onSuccess(ScanRecord scanRecord);
        void onError(String error);
    }

    public interface ScanRecordsCallback {
        void onSuccess(List<ScanRecord> scanRecords);
        void onError(String error);
    }
}