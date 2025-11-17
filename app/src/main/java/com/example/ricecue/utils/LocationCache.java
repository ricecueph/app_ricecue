package com.example.ricecue.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import android.util.Log;

/**
 * Utility class for caching GPS location data
 * Allows quick access to recent location without requesting GPS again
 */
public class LocationCache {
    
    private static final String TAG = "LocationCache";
    private static final String PREFS_NAME = "LocationCache";
    private static final long LOCATION_VALID_DURATION = 5 * 60 * 1000; // 5 minutes
    
    /**
     * Cache location for quick access
     */
    public static void cacheLocation(Context context, Location location) {
        if (location == null) {
            Log.w(TAG, "Cannot cache null location");
            return;
        }
        
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
            .putLong("last_location_time", System.currentTimeMillis())
            .putFloat("latitude", (float) location.getLatitude())
            .putFloat("longitude", (float) location.getLongitude())
            .putFloat("accuracy", location.getAccuracy())
            .apply();
        
        Log.d(TAG, "✅ Location cached: " + location.getLatitude() + ", " + location.getLongitude() + 
                   " (accuracy: " + location.getAccuracy() + "m)");
    }
    
    /**
     * Get cached location if still valid (< 5 minutes old)
     */
    public static Location getCachedLocation(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long cacheTime = prefs.getLong("last_location_time", 0);
        
        if (cacheTime == 0) {
            Log.d(TAG, "No cached location found");
            return null;
        }
        
        // Check if cache is still valid (< 5 minutes old)
        long age = System.currentTimeMillis() - cacheTime;
        if (age > LOCATION_VALID_DURATION) {
            Log.d(TAG, "Cached location expired (age: " + (age / 1000) + " seconds)");
            return null; // Cache expired
        }
        
        float latitude = prefs.getFloat("latitude", 0);
        float longitude = prefs.getFloat("longitude", 0);
        float accuracy = prefs.getFloat("accuracy", 0);
        
        if (latitude == 0 && longitude == 0) {
            Log.d(TAG, "Invalid cached location (0, 0)");
            return null; // No valid cached location
        }
        
        Location location = new Location("cache");
        location.setLatitude(latitude);
        location.setLongitude(longitude);
        location.setAccuracy(accuracy);
        location.setTime(cacheTime);
        
        Log.d(TAG, "✅ Retrieved cached location: " + latitude + ", " + longitude + 
                   " (age: " + (age / 1000) + " seconds)");
        
        return location;
    }
    
    /**
     * Check if cached location is valid
     */
    public static boolean hasCachedLocation(Context context) {
        return getCachedLocation(context) != null;
    }
    
    /**
     * Clear cached location
     */
    public static void clearCache(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().clear().apply();
        Log.d(TAG, "Location cache cleared");
    }
    
    /**
     * Get age of cached location in seconds
     */
    public static long getCacheAge(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long cacheTime = prefs.getLong("last_location_time", 0);
        
        if (cacheTime == 0) {
            return -1; // No cache
        }
        
        return (System.currentTimeMillis() - cacheTime) / 1000; // Return age in seconds
    }
}

