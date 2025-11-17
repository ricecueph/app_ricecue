package com.example.ricecue.sync;

import android.content.Context;
import android.util.Log;

import com.example.ricecue.database.AppDatabase;
import com.example.ricecue.database.ScanRecord;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manager for syncing Firestore data to Room database
 * Ensures reports can work offline with historical data
 */
public class FirestoreToRoomSyncManager {
    private static final String TAG = "FirestoreRoomSync";
    private static FirestoreToRoomSyncManager instance;
    private final Context context;
    private final ExecutorService executorService;
    
    private FirestoreToRoomSyncManager(Context context) {
        this.context = context.getApplicationContext();
        this.executorService = Executors.newSingleThreadExecutor();
    }
    
    public static synchronized FirestoreToRoomSyncManager getInstance(Context context) {
        if (instance == null) {
            instance = new FirestoreToRoomSyncManager(context);
        }
        return instance;
    }
    
    public interface SyncCallback {
        void onSuccess(int syncedCount);
        void onError(String error);
    }
    
    /**
     * Sync all scans from Firestore to Room DB
     * Call this on login or when opening reports
     */
    public void syncAllScansFromFirestore(String userId, SyncCallback callback) {
        Log.d(TAG, "🔄 Starting Firestore → Room DB sync for user: " + userId);
        
        if (userId == null || userId.isEmpty()) {
            Log.e(TAG, "❌ Invalid userId, cannot sync");
            if (callback != null) callback.onError("Invalid user ID");
            return;
        }
        
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        
        db.collection("users")
            .document(userId)
            .collection("scans")
            .get()
            .addOnSuccessListener(querySnapshot -> {
                if (querySnapshot.isEmpty()) {
                    Log.d(TAG, "📭 No scans found in Firestore");
                    if (callback != null) callback.onSuccess(0);
                    return;
                }
                
                Log.d(TAG, "📦 Found " + querySnapshot.size() + " scans in Firestore");
                
                executorService.execute(() -> {
                    try {
                        int syncedCount = 0;
                        int skippedCount = 0;
                        int errorCount = 0;
                        AppDatabase db_room = AppDatabase.getInstance(context);
                        
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            try {
                                // Get disease name and timestamp for duplicate check
                                String diseaseName = doc.getString("diseaseName");
                                Timestamp fsTimestamp = doc.getTimestamp("datescanned");
                                long timestamp = fsTimestamp != null ? fsTimestamp.toDate().getTime() : System.currentTimeMillis();
                                
                                // Check if already exists (by timestamp range and disease)
                                List<ScanRecord> existing = db_room.scanRecordDao()
                                    .getByDateRange(timestamp - 3000, timestamp + 3000);
                                
                                boolean alreadyExists = false;
                                for (ScanRecord existingRecord : existing) {
                                    if (existingRecord.diseaseName != null && 
                                        existingRecord.diseaseName.equals(diseaseName) &&
                                        Math.abs(existingRecord.datescanned - timestamp) < 3000) {
                                        alreadyExists = true;
                                        break;
                                    }
                                }
                                
                                if (alreadyExists) {
                                    skippedCount++;
                                    continue;
                                }
                                
                                // Create new ScanRecord from Firestore data
                                ScanRecord scanRecord = new ScanRecord();
                                
                                // Disease info
                                scanRecord.diseaseName = diseaseName;
                                scanRecord.severity = doc.getString("severity");
                                scanRecord.treatment = doc.getString("treatment");
                                
                                // Location info
                                scanRecord.location = doc.getString("location");
                                scanRecord.barangay = doc.getString("barangay");
                                scanRecord.municipality = doc.getString("municipality");
                                scanRecord.province = doc.getString("province");
                                
                                // Timestamp
                                scanRecord.datescanned = timestamp;
                                
                                // Scan details
                                Long confidenceLong = doc.getLong("confidenceLevel");
                                scanRecord.confidenceLevel = confidenceLong != null ? confidenceLong.intValue() : 0;
                                scanRecord.damagePercentage = doc.getString("damagePercentage");
                                scanRecord.status = doc.getString("status");
                                
                                // GPS data
                                scanRecord.latitude = doc.getDouble("latitude");
                                scanRecord.longitude = doc.getDouble("longitude");
                                Double gpsAcc = doc.getDouble("gpsAccuracy");
                                scanRecord.gpsAccuracy = gpsAcc != null ? gpsAcc.floatValue() : null;
                                scanRecord.locationEnabled = Boolean.TRUE.equals(doc.getBoolean("locationEnabled"));
                                
                                // Farmer info
                                scanRecord.farmerName = doc.getString("farmerName");
                                scanRecord.farmerId = userId;
                                
                                // Mobile number (handle both String and Long types)
                                Object mobileObj = doc.get("mobileNumber");
                                if (mobileObj instanceof String) {
                                    scanRecord.mobileNumber = (String) mobileObj;
                                } else if (mobileObj instanceof Long) {
                                    scanRecord.mobileNumber = String.valueOf(mobileObj);
                                }
                                
                                // Image URL
                                scanRecord.firebaseImageUrl = doc.getString("firebaseImageUrl");
                                
                                // Sync status (already synced since it's from Firestore)
                                scanRecord.syncedToFirestore = true;
                                scanRecord.imagePendingUpload = false;
                                
                                // History index (if available)
                                Long historyIndexLong = doc.getLong("historyIndex");
                                scanRecord.historyIndex = historyIndexLong != null ? historyIndexLong.intValue() : 0;
                                
                                // Insert into Room DB
                                long insertedId = db_room.scanRecordDao().insert(scanRecord);
                                Log.d(TAG, "✅ Synced: " + diseaseName + " (ID: " + insertedId + ")");
                            
                                syncedCount++;
                                
                            } catch (Exception e) {
                                Log.e(TAG, "❌ Error syncing individual scan: " + e.getMessage(), e);
                                errorCount++;
                            }
                        }
                        
                        Log.d(TAG, "════════════════════════════════");
                        Log.d(TAG, "✅ SYNC COMPLETE");
                        Log.d(TAG, "Synced: " + syncedCount);
                        Log.d(TAG, "Skipped (duplicates): " + skippedCount);
                        Log.d(TAG, "Errors: " + errorCount);
                        Log.d(TAG, "════════════════════════════════");
                        
                        final int finalSyncedCount = syncedCount;
                        if (callback != null) {
                            callback.onSuccess(finalSyncedCount);
                        }
                        
                    } catch (Exception e) {
                        Log.e(TAG, "❌ Sync error: " + e.getMessage(), e);
                        if (callback != null) {
                            callback.onError(e.getMessage());
                        }
                    }
                });
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "❌ Firestore query failed: " + e.getMessage());
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            });
    }
    
    /**
     * Check if Room DB is empty and needs sync
     * Only syncs if database has no records
     */
    public void syncIfNeeded(String userId, SyncCallback callback) {
        executorService.execute(() -> {
            try {
                AppDatabase db = AppDatabase.getInstance(context);
                int recordCount = db.scanRecordDao().getTotalScanCount();
                
                if (recordCount == 0) {
                    Log.d(TAG, "📭 Room DB is empty, triggering sync...");
                    syncAllScansFromFirestore(userId, callback);
                } else {
                    Log.d(TAG, "✅ Room DB has " + recordCount + " records, no sync needed");
                    if (callback != null) callback.onSuccess(0);
                }
            } catch (Exception e) {
                Log.e(TAG, "❌ Error checking sync status: " + e.getMessage(), e);
                if (callback != null) callback.onError(e.getMessage());
            }
        });
    }
    
    /**
     * Force sync regardless of database state
     * Useful for manual refresh
     */
    public void forceSyncFromFirestore(String userId, SyncCallback callback) {
        Log.d(TAG, "🔄 Force sync requested");
        syncAllScansFromFirestore(userId, callback);
    }
    
    /**
     * Sync ALL scans from ALL users (for community-wide reports)
     * Uses collectionGroup to query all "scans" subcollections across all users
     */
    public void syncAllUsersScansFromFirestore(SyncCallback callback) {
        Log.d(TAG, "🔄 Starting Firestore → Room DB sync for ALL USERS");
        
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        
        // ✅ Query ALL scans from ALL users using collectionGroup
        db.collectionGroup("scans")
            .get()
            .addOnSuccessListener(querySnapshot -> {
                if (querySnapshot.isEmpty()) {
                    Log.d(TAG, "📭 No scans found in Firestore");
                    if (callback != null) callback.onSuccess(0);
                    return;
                }
                
                Log.d(TAG, "📦 Found " + querySnapshot.size() + " scans from ALL users");
                
                executorService.execute(() -> {
                    try {
                        int syncedCount = 0;
                        int skippedCount = 0;
                        int errorCount = 0;
                        AppDatabase db_room = AppDatabase.getInstance(context);
                        
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            try {
                                // Get disease name and timestamp for duplicate check
                                String diseaseName = doc.getString("diseaseName");
                                Timestamp fsTimestamp = doc.getTimestamp("datescanned");
                                long timestamp = fsTimestamp != null ? fsTimestamp.toDate().getTime() : System.currentTimeMillis();
                                
                                // Check if already exists (by timestamp range and disease)
                                List<ScanRecord> existing = db_room.scanRecordDao()
                                    .getByDateRange(timestamp - 3000, timestamp + 3000);
                                
                                boolean alreadyExists = false;
                                for (ScanRecord existingRecord : existing) {
                                    if (existingRecord.diseaseName != null && 
                                        existingRecord.diseaseName.equals(diseaseName) &&
                                        Math.abs(existingRecord.datescanned - timestamp) < 3000) {
                                        alreadyExists = true;
                                        break;
                                    }
                                }
                                
                                if (alreadyExists) {
                                    skippedCount++;
                                    continue;
                                }
                                
                                // Create new ScanRecord from Firestore data
                                ScanRecord scanRecord = new ScanRecord();
                                
                                // Disease info
                                scanRecord.diseaseName = diseaseName;
                                scanRecord.severity = doc.getString("severity");
                                scanRecord.treatment = doc.getString("treatment");
                                
                                // Location info
                                scanRecord.location = doc.getString("paddyLocation");
                                scanRecord.barangay = doc.getString("barangay");
                                scanRecord.municipality = doc.getString("municipality");
                                scanRecord.province = doc.getString("province");
                                
                                // Timestamp
                                scanRecord.datescanned = timestamp;
                                
                                // Scan details
                                Long confidenceLong = doc.getLong("confidenceLevel");
                                scanRecord.confidenceLevel = confidenceLong != null ? confidenceLong.intValue() : 0;
                                scanRecord.damagePercentage = doc.getString("damagePercentage");
                                scanRecord.status = doc.getString("status");
                                
                                // GPS data
                                scanRecord.latitude = doc.getDouble("latitude");
                                scanRecord.longitude = doc.getDouble("longitude");
                                Double gpsAcc = doc.getDouble("gpsAccuracy");
                                scanRecord.gpsAccuracy = gpsAcc != null ? gpsAcc.floatValue() : null;
                                scanRecord.locationEnabled = Boolean.TRUE.equals(doc.getBoolean("locationEnabled"));
                                
                                // Farmer info
                                scanRecord.farmerName = doc.getString("farmerName");
                                scanRecord.farmerId = doc.getString("farmerId");
                                
                                // Mobile number (handle both String and Long types)
                                Object mobileObj = doc.get("mobileNumber");
                                if (mobileObj instanceof String) {
                                    scanRecord.mobileNumber = (String) mobileObj;
                                } else if (mobileObj instanceof Long) {
                                    scanRecord.mobileNumber = String.valueOf(mobileObj);
                                }
                                
                                // Image URL
                                scanRecord.firebaseImageUrl = doc.getString("firebaseImageUrl");
                                
                                // Sync status
                                scanRecord.syncedToFirestore = true;
                                scanRecord.imagePendingUpload = false;
                                
                                // History index (if available)
                                Long historyIndexLong = doc.getLong("historyIndex");
                                scanRecord.historyIndex = historyIndexLong != null ? historyIndexLong.intValue() : 0;
                                
                                // Insert into Room DB
                                long insertedId = db_room.scanRecordDao().insert(scanRecord);
                                syncedCount++;
                                
                            } catch (Exception e) {
                                Log.e(TAG, "❌ Error syncing individual scan: " + e.getMessage(), e);
                                errorCount++;
                            }
                        }
                        
                        Log.d(TAG, "════════════════════════════════");
                        Log.d(TAG, "✅ ALL USERS SYNC COMPLETE");
                        Log.d(TAG, "Synced: " + syncedCount);
                        Log.d(TAG, "Skipped (duplicates): " + skippedCount);
                        Log.d(TAG, "Errors: " + errorCount);
                        Log.d(TAG, "════════════════════════════════");
                        
                        final int finalSyncedCount = syncedCount;
                        if (callback != null) {
                            callback.onSuccess(finalSyncedCount);
                        }
                        
                    } catch (Exception e) {
                        Log.e(TAG, "❌ Sync error: " + e.getMessage(), e);
                        if (callback != null) {
                            callback.onError(e.getMessage());
                        }
                    }
                });
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "❌ Firestore query failed: " + e.getMessage());
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            });
    }
    
    /**
     * Sync deletions from Firestore to local storage
     * Removes local scans that don't exist in Firestore anymore
     */
    public void syncDeletionsFromFirestore(String userId, SyncCallback callback) {
        Log.e(TAG, "════════════════════════════════");
        Log.e(TAG, "🗑️ Syncing deletions from Firestore");
        Log.e(TAG, "User ID: " + userId);
        
        if (userId == null || userId.isEmpty()) {
            Log.e(TAG, "❌ Invalid userId, cannot sync deletions");
            if (callback != null) callback.onError("Invalid user ID");
            return;
        }
        
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        
        // 1. Get all scan historyIndex values from Firestore
        db.collection("users")
            .document(userId)
            .collection("scans")
            .get()
            .addOnSuccessListener(querySnapshot -> {
                // Build set of valid indices from Firestore
                java.util.Set<Integer> firestoreIndices = new java.util.HashSet<>();
                for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                    Long historyIndex = doc.getLong("historyIndex");
                    if (historyIndex != null) {
                        firestoreIndices.add(historyIndex.intValue());
                    }
                }
                
                Log.e(TAG, "📊 Found " + firestoreIndices.size() + " scans in Firestore");
                Log.d(TAG, "Valid Firestore indices: " + firestoreIndices);
                
                // 2. Delete local scans that don't exist in Firestore
                executorService.execute(() -> {
                    try {
                        AppDatabase db_room = AppDatabase.getInstance(context);
                        List<ScanRecord> allLocalScans = db_room.scanRecordDao().getAllScans();
                        
                        Log.e(TAG, "📊 Found " + allLocalScans.size() + " local scans in Room DB");
                        
                        int deletedCount = 0;
                        long now = System.currentTimeMillis();
                        for (ScanRecord scan : allLocalScans) {
                            if (firestoreIndices.contains(scan.historyIndex)) {
                                continue; // exists in cloud → keep
                            }

                            // ✅ CRITICAL FIX: Check if scan was previously synced (has firebaseImageUrl)
                            // If it has firebaseImageUrl, it was synced before, even if syncedToFirestore flag is false
                            boolean wasPreviouslySynced = (scan.firebaseImageUrl != null && !scan.firebaseImageUrl.isEmpty());
                            
                            // SAFETY GUARDS: Never delete newly created or unsynced local scans
                            boolean isUnsyncedLocal = (scan.syncedToFirestore == false && !wasPreviouslySynced);

                            // Check image metadata for pending upload or recent creation
                            com.example.ricecue.database.ImageMetadata meta = null;
                            try {
                                meta = db_room.imageDao().getByHistoryIndex(scan.historyIndex);
                            } catch (Exception ignored) {}

                            boolean pendingUpload = meta != null && (meta.pendingUpload || meta.firebaseUrl == null || meta.firebaseUrl.isEmpty());
                            boolean veryRecent = meta != null && (now - meta.timestamp) < (5 * 60 * 1000); // 5 min grace

                            // ✅ FIX: If scan was previously synced (has firebaseImageUrl) but missing in Firestore, delete it
                            // This handles the case where scans were deleted from Firebase but still exist locally
                            if (wasPreviouslySynced) {
                                // Was synced before but now missing in Firestore = was deleted, so delete locally too
                                Log.e(TAG, "🗑️ Deleting local scan at index " + scan.historyIndex + 
                                        " (was synced before with firebaseImageUrl, now missing in Firestore - was deleted)");
                            } else if (isUnsyncedLocal || pendingUpload || veryRecent) {
                                Log.w(TAG, "⏳ SKIP deletion for index " + scan.historyIndex +
                                        " (unsyncedLocal=" + isUnsyncedLocal + ", pendingUpload=" + pendingUpload + ", veryRecent=" + veryRecent + ")");
                                continue;
                            } else {
                                // Only delete if we know it had been synced before but is now missing in Firestore
                                Log.e(TAG, "🗑️ Deleting local scan at index " + scan.historyIndex + " (synced before, missing in Firestore)");
                            }

                            // Delete from Room DB
                            db_room.scanRecordDao().delete(scan);

                            // Delete from SharedPreferences
                            deleteFromSharedPreferences(userId, scan.historyIndex);

                            // Delete local image files
                            deleteLocalImageFiles(scan.historyIndex);

                            deletedCount++;
                        }
                        
                        Log.e(TAG, "✅ DELETION SYNC COMPLETE");
                        Log.e(TAG, "Deleted " + deletedCount + " local scans");
                        Log.e(TAG, "════════════════════════════════");
                        
                        final int finalDeletedCount = deletedCount;
                        if (callback != null) {
                            callback.onSuccess(finalDeletedCount);
                        }
                        
                    } catch (Exception e) {
                        Log.e(TAG, "❌ Error during deletion sync: " + e.getMessage(), e);
                        if (callback != null) {
                            callback.onError(e.getMessage());
                        }
                    }
                });
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "❌ Failed to query Firestore for deletion sync: " + e.getMessage());
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            });
    }

    
    /**
     * Delete scan data from SharedPreferences
     */
    private void deleteFromSharedPreferences(String userId, int historyIndex) {
        try {
            android.content.SharedPreferences historyPrefs = 
                context.getSharedPreferences("history_" + userId, android.content.Context.MODE_PRIVATE);
            android.content.SharedPreferences treatmentPrefs = 
                context.getSharedPreferences("treatment_history_" + userId, android.content.Context.MODE_PRIVATE);
            
            // Delete from history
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
            historyEditor.commit();
            
            // Delete from treatment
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
            treatmentEditor.commit();
            
            Log.d(TAG, "✅ Deleted from SharedPreferences: index " + historyIndex);
        } catch (Exception e) {
            Log.e(TAG, "❌ Error deleting from SharedPreferences: " + e.getMessage(), e);
        }
    }
    
    /**
     * Delete local image files for a scan
     */
    private void deleteLocalImageFiles(int historyIndex) {
        try {
            // Delete from ImageSyncManager
            ImageSyncManager imageManager = ImageSyncManager.getInstance(context);
            imageManager.deleteImage(historyIndex, new ImageSyncManager.DeleteCallback() {
                @Override
                public void onSuccess() {
                    Log.d(TAG, "✅ Local images deleted for index: " + historyIndex);
                }
                
                @Override
                public void onError(String error) {
                    Log.w(TAG, "⚠️ Could not delete local images: " + error);
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "❌ Error deleting local images: " + e.getMessage());
        }
    }

    /**
     * Sync deletions from Firestore to SharedPreferences
     * SAFE: Only removes data, preserves indices and counts to maintain display sequence
     * This handles cases where records exist in SharedPreferences but not in Firestore
     */
    public void syncDeletionsFromSharedPreferences(String userId, SyncCallback callback) {
        Log.e(TAG, "════════════════════════════════");
        Log.e(TAG, "🗑️ Syncing deletions from SharedPreferences (SAFE MODE)");
        Log.e(TAG, "User ID: " + userId);
        
        if (userId == null || userId.isEmpty()) {
            Log.e(TAG, "❌ Invalid userId, cannot sync deletions");
            if (callback != null) callback.onError("Invalid user ID");
            return;
        }
        
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        
        // 1. Get all scan historyIndex values from Firestore
        db.collection("users")
            .document(userId)
            .collection("scans")
            .get()
            .addOnSuccessListener(querySnapshot -> {
                // Build set of valid indices from Firestore
                java.util.Set<Integer> firestoreIndices = new java.util.HashSet<>();
                for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                    Long historyIndex = doc.getLong("historyIndex");
                    if (historyIndex != null) {
                        firestoreIndices.add(historyIndex.intValue());
                    }
                }
                
                Log.e(TAG, "📊 Found " + firestoreIndices.size() + " scans in Firestore");
                
                // 2. Check SharedPreferences and delete entries not in Firestore
                executorService.execute(() -> {
                    try {
                        android.content.SharedPreferences historyPrefs = 
                            context.getSharedPreferences("history_" + userId, android.content.Context.MODE_PRIVATE);
                        android.content.SharedPreferences treatmentPrefs = 
                            context.getSharedPreferences("treatment_history_" + userId, android.content.Context.MODE_PRIVATE);
                        
                        // ✅ SAFE: Get counts but DON'T modify them (preserves display sequence)
                        int historyCount = historyPrefs.getInt("history_count", 0);
                        int treatmentCount = treatmentPrefs.getInt("treatment_count", 0);
                        int maxCount = Math.max(historyCount, treatmentCount);
                        
                        int deletedCount = 0;
                        
                        // ✅ SAFE: Only check indices that might have data
                        for (int i = 1; i <= maxCount; i++) {
                            final int historyIndex = i;
                            
                            // Check if this index exists in SharedPreferences
                            String diseaseName = historyPrefs.getString("disease_name_" + historyIndex, "");
                            if (diseaseName.isEmpty()) {
                                diseaseName = treatmentPrefs.getString("disease_name_" + historyIndex, "");
                            }
                            
                            // Skip if no data exists (already empty - no action needed)
                            if (diseaseName.isEmpty()) {
                                continue;
                            }
                            
                            // Check if this index exists in Firestore
                            if (firestoreIndices.contains(historyIndex)) {
                                continue; // exists in Firestore → keep
                            }
                            
                            // ✅ SAFETY CHECK: Only delete if it was previously synced (has Firebase URL)
                            // This prevents deleting local-only data that hasn't been synced yet
                            String firebaseUrl = historyPrefs.getString("firebase_image_url_" + historyIndex, "");
                            if (firebaseUrl.isEmpty()) {
                                firebaseUrl = treatmentPrefs.getString("firebase_image_url_" + historyIndex, "");
                            }
                            
                            // Only delete if it was synced before but now missing in Firestore
                            if (!firebaseUrl.isEmpty()) {
                                Log.e(TAG, "🗑️ Deleting SharedPreferences entry at index " + historyIndex + 
                                        " (was synced, now missing in Firestore)");
                                
                                // ✅ SAFE: Delete data but preserve index structure
                                // This creates an empty slot that will be skipped during display
                                deleteFromSharedPreferences(userId, historyIndex);
                                
                                // Delete local image files
                                deleteLocalImageFiles(historyIndex);
                                
                                deletedCount++;
                            } else {
                                Log.d(TAG, "⏳ SKIP deletion for index " + historyIndex + 
                                        " (never synced to Firestore, might be local-only)");
                            }
                        }
                        
                        // ✅ CRITICAL: DO NOT update counts - this preserves the display sequence
                        // Empty slots will be automatically skipped by existing display logic
                        
                        Log.e(TAG, "✅ SHAREDPREFERENCES DELETION SYNC COMPLETE");
                        Log.e(TAG, "Deleted " + deletedCount + " entries from SharedPreferences");
                        Log.e(TAG, "⚠️ Counts preserved - display sequence maintained");
                        Log.e(TAG, "════════════════════════════════");
                        
                        final int finalDeletedCount = deletedCount;
                        if (callback != null) {
                            callback.onSuccess(finalDeletedCount);
                        }
                        
                    } catch (Exception e) {
                        Log.e(TAG, "❌ Error during SharedPreferences deletion sync: " + e.getMessage(), e);
                        if (callback != null) {
                            callback.onError(e.getMessage());
                        }
                    }
                });
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "❌ Failed to query Firestore for SharedPreferences deletion sync: " + e.getMessage());
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            });
    }
}

