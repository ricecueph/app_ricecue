package com.example.ricecue.sync;

import android.content.Context;
import android.util.Log;

import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/**
 * Scheduler for periodic background image sync
 */
public class SyncScheduler {
    
    private static final String TAG = "SyncScheduler";
    private static final String WORK_NAME = "ImageSyncWork";
    private static final String SCAN_WORK_NAME = "ScanSyncWork";
    
    /**
     * Schedule periodic background sync
     * Runs every 15 minutes when network is available
     */
    public static void schedulePeriodicSync(Context context) {
        Log.d(TAG, "Scheduling periodic image sync");
        
        // Define constraints: only run when network is available
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        
        // Create periodic work request (minimum interval is 15 minutes)
        PeriodicWorkRequest imageSyncWork = new PeriodicWorkRequest.Builder(
                ImageSyncWorker.class,
                15, TimeUnit.MINUTES
        )
        .setConstraints(constraints)
        .build();

        // Create periodic scan data sync work (Room <-> Firestore)
        PeriodicWorkRequest scanSyncWork = new PeriodicWorkRequest.Builder(
                ScanSyncWorker.class,
                15, TimeUnit.MINUTES
        )
        .setConstraints(constraints)
        .build();
        
        // Schedule work (replace existing work if already scheduled)
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                imageSyncWork
        );

        // Schedule scan sync
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                SCAN_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                scanSyncWork
        );
        
        Log.d(TAG, "Periodic sync scheduled");
    }
    
    /**
     * Cancel scheduled sync
     */
    public static void cancelPeriodicSync(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME);
        WorkManager.getInstance(context).cancelUniqueWork(SCAN_WORK_NAME);
        Log.d(TAG, "Periodic sync cancelled");
    }

    /**
     * Enqueue a one-time scan sync to run ASAP (Room <-> Firestore)
     */
    public static void runOneTimeScanSync(Context context) {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        OneTimeWorkRequest req = new OneTimeWorkRequest.Builder(ScanSyncWorker.class)
                .setConstraints(constraints)
                .build();
        WorkManager.getInstance(context).enqueueUniqueWork(
                SCAN_WORK_NAME + "_one_time",
                ExistingWorkPolicy.REPLACE,
                req
        );
        Log.d(TAG, "One-time scan sync enqueued");
    }
}
