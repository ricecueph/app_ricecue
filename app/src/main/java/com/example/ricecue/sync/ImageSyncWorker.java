package com.example.ricecue.sync;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.ricecue.utils.NetworkUtil;

/**
 * WorkManager Worker for background image sync
 * Runs periodically to upload pending images when online
 */
public class ImageSyncWorker extends Worker {
    
    private static final String TAG = "ImageSyncWorker";
    
    public ImageSyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }
    
    @NonNull
    @Override
    public Result doWork() {
        Log.d(TAG, "ImageSyncWorker started");
        
        try {
            // Check network connectivity
            if (!NetworkUtil.isNetworkAvailable(getApplicationContext())) {
                Log.d(TAG, "No network available, will retry later");
                return Result.retry();
            }
            
            // Trigger sync
            ImageSyncManager syncManager = ImageSyncManager.getInstance(getApplicationContext());
            syncManager.syncPendingUploads();
            
            Log.d(TAG, "Sync completed successfully");
            return Result.success();
            
        } catch (Exception e) {
            Log.e(TAG, "Error during sync", e);
            return Result.retry();
        }
    }
}
