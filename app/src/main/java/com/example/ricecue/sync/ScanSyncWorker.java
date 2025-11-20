package com.example.ricecue.sync;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.ricecue.database.AppDatabase;
import com.example.ricecue.database.ScanRecord;
import com.example.ricecue.firebase.FirestoreScanManager;
import com.example.ricecue.utils.NetworkUtil;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * WorkManager Worker for background scan data sync (Room <-> Firestore)
 * - Pushes unsynced ScanRecord rows to Firestore
 * - Pulls Firestore scans down to Room for cross-device consistency
 */
public class ScanSyncWorker extends Worker {

    private static final String TAG = "ScanSyncWorker";

    public ScanSyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Log.d(TAG, "ScanSyncWorker started");

        if (!NetworkUtil.isNetworkAvailable(getApplicationContext())) {
            Log.d(TAG, "No network available, will retry later");
            return Result.retry();
        }

        try {
            // 1) Push Room -> Firestore (unsynced scans)
            pushUnsyncedScans();

            // 2) Pull Firestore -> Room (ensure cross-device availability)
            pullFromFirestore();

            Log.d(TAG, "Scan sync completed successfully");
            return Result.success();
        } catch (Exception e) {
            Log.e(TAG, "Error during scan sync", e);
            return Result.retry();
        }
    }

    private void pushUnsyncedScans() {
        // ✅ CRITICAL FIX: Get current userId first to filter scans
        String userId = getCurrentUserId();
        if (userId == null || userId.isEmpty()) {
            Log.d(TAG, "No userId available, skipping sync");
            return;
        }

        AppDatabase db = AppDatabase.getInstance(getApplicationContext());
        // ✅ CRITICAL FIX: Get pending sync records filtered by current userId
        // This prevents syncing scans from other accounts when switching users
        List<ScanRecord> pending = db.scanRecordDao().getPendingSyncRecordsByFarmerId(userId);
        Log.d(TAG, "Pending ScanRecord uploads for userId " + userId + ": " + pending.size());

        if (pending.isEmpty()) return;

        // ✅ CRITICAL FIX: Get list of scans that exist in Firestore to avoid re-uploading deleted ones
        java.util.Set<Integer> firestoreIndices = new java.util.HashSet<>();
        try {
            CountDownLatch firestoreCheckLatch = new CountDownLatch(1);
            com.google.firebase.firestore.FirebaseFirestore firestoreDb = com.google.firebase.firestore.FirebaseFirestore.getInstance();
            firestoreDb.collection("users")
                    .document(userId)
                    .collection("scans")
                    .get()
                    .addOnSuccessListener(querySnapshot -> {
                        for (com.google.firebase.firestore.DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            Long historyIndex = doc.getLong("historyIndex");
                            if (historyIndex != null) {
                                firestoreIndices.add(historyIndex.intValue());
                            }
                        }
                        Log.d(TAG, "Found " + firestoreIndices.size() + " scans in Firestore");
                        firestoreCheckLatch.countDown();
                    })
                    .addOnFailureListener(e -> {
                        Log.w(TAG, "Could not check Firestore indices: " + e.getMessage());
                        firestoreCheckLatch.countDown();
                    });

            // Wait for Firestore check to complete (with timeout)
            try {
                firestoreCheckLatch.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                Log.w(TAG, "Firestore check interrupted");
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not check Firestore indices: " + e.getMessage());
        }

        FirestoreScanManager firestore = new FirestoreScanManager(getApplicationContext());

        for (ScanRecord scan : pending) {
            // ✅ CRITICAL FIX: Skip scans that were previously synced (have firebaseImageUrl) but missing in Firestore
            // This prevents re-uploading scans that were deleted from Firebase
            boolean hasFirebaseImageUrl = (scan.firebaseImageUrl != null && !scan.firebaseImageUrl.isEmpty());
            boolean existsInFirestore = firestoreIndices.contains(scan.historyIndex);

            if (hasFirebaseImageUrl && !existsInFirestore) {
                Log.w(TAG, "⏳ SKIP re-uploading scan index=" + scan.historyIndex +
                        " (was synced before but missing in Firestore - was deleted, don't re-upload)");
                continue;
            }

            // Prepare countdown to block the worker until each async save finishes (with timeout)
            CountDownLatch latch = new CountDownLatch(1);

            firestore.saveScanToFirestore(
                    scan.historyIndex,
                    scan.diseaseName,
                    scan.severity,
                    scan.treatment,
                    scan.location,
                    scan.latitude,
                    scan.longitude,
                    scan.gpsAccuracy,
                    scan.locationEnabled,
                    scan.datescanned,
                    scan.confidenceLevel,
                    scan.damagePercentage,
                    scan.status,
                    scan.firebaseImageUrl,
                    new FirestoreScanManager.SaveCallback() {
                        @Override
                        public void onSuccess(String scanId) {
                            Log.d(TAG, "Pushed scan index=" + scan.historyIndex + " to Firestore (" + scanId + ")");
                            latch.countDown();
                        }

                        @Override
                        public void onError(String error) {
                            Log.w(TAG, "Failed to push scan index=" + scan.historyIndex + ": " + error);
                            latch.countDown();
                        }
                    }
            );

            try {
                // Wait up to 10 seconds for each save to complete to avoid long blocking
                latch.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void pullFromFirestore() {
        String userId = getCurrentUserId();
        if (userId == null || userId.isEmpty()) {
            Log.d(TAG, "No userId for pull sync");
            return;
        }

        CountDownLatch latch = new CountDownLatch(1);
        FirestoreToRoomSyncManager.getInstance(getApplicationContext())
                .syncAllScansFromFirestore(userId, new FirestoreToRoomSyncManager.SyncCallback() {
                    @Override
                    public void onSuccess(int syncedCount) {
                        Log.d(TAG, "Pulled " + syncedCount + " scans from Firestore");
                        latch.countDown();
                    }

                    @Override
                    public void onError(String error) {
                        Log.w(TAG, "Pull sync error: " + error);
                        latch.countDown();
                    }
                });

        try {
            // Wait up to 15 seconds for pull
            latch.await(15, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private String getCurrentUserId() {
        // Try SharedPreferences first (supports passcode login)
        android.content.SharedPreferences prefs = getApplicationContext().getSharedPreferences("RiceCuePrefs", Context.MODE_PRIVATE);
        String userId = prefs.getString("userId", null);
        if (userId != null && !userId.isEmpty()) return userId;

        // Fallback to Firebase Auth
        try {
            com.google.firebase.auth.FirebaseUser user = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
            if (user != null) return user.getUid();
        } catch (Throwable ignored) {}

        return null;
    }
}




