package com.example.ricecue;

import android.app.Application;
import android.util.Log;

import com.example.ricecue.sync.SyncScheduler;

/**
 * Custom Application class for RiceCue
 * Initializes background sync on app startup
 */
public class RiceCueApplication extends Application {
    
    private static final String TAG = "RiceCueApplication";
    
    @Override
    public void onCreate() {
        super.onCreate();
        
        Log.d(TAG, "Application starting - initializing background sync");
        
        // Schedule periodic image sync to Firebase
        // Runs every 15 minutes when network is available
        SyncScheduler.schedulePeriodicSync(this);
        
        Log.d(TAG, "Background sync scheduled");
    }
}
