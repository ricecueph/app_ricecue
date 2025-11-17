package com.example.ricecue.utils;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.os.Bundle;
import android.os.Looper;
import android.util.Log;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

/**
 * Custom location manager for handling GPS permissions and location services
 * Provides precise location for disease scanning
 */
public class CustomLocationManager implements LocationListener {
    
    private static final String TAG = "LocationManager";
    private static final int LOCATION_PERMISSION_REQUEST_CODE = 1001;
    private static final long MIN_TIME_BETWEEN_UPDATES = 10000; // 10 seconds
    private static final float MIN_DISTANCE_BETWEEN_UPDATES = 10; // 10 meters
    
    private final Activity activity;
    private final android.location.LocationManager systemLocationManager;
    private LocationCallback callback;
    private Location currentLocation;
    private boolean isLocationEnabled = false;
    
    public CustomLocationManager(Activity activity) {
        this.activity = activity;
        this.systemLocationManager = (android.location.LocationManager) activity.getSystemService(Context.LOCATION_SERVICE);
    }
    
    /**
     * Check if location permissions are granted
     */
    public boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED &&
               ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
    
    /**
     * Request location permissions
     */
    public void requestLocationPermission() {
        if (!hasLocationPermission()) {
            ActivityCompat.requestPermissions(activity,
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    LOCATION_PERMISSION_REQUEST_CODE);
        }
    }
    
    /**
     * Check if location services are enabled
     */
    public boolean isLocationServicesEnabled() {
        return systemLocationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) ||
               systemLocationManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER);
    }
    
    /**
     * Get current location
     */
    public void getCurrentLocation(LocationCallback callback) {
        this.callback = callback;
        
        if (!hasLocationPermission()) {
            Log.w(TAG, "⚠️ Location permission not granted");
            if (callback != null) {
                callback.onLocationError("Location permission not granted");
            }
            return;
        }
        
        if (!isLocationServicesEnabled()) {
            Log.w(TAG, "⚠️ Location services not enabled");
            if (callback != null) {
                callback.onLocationError("Location services not enabled");
            }
            return;
        }
        
        try {
            // Try to get last known location first
            Location lastKnownLocation = getLastKnownLocation();
            if (lastKnownLocation != null && isLocationRecent(lastKnownLocation)) {
                Log.d(TAG, "✅ Using recent last known location");
                this.currentLocation = lastKnownLocation;
                if (callback != null) {
                    callback.onLocationReceived(lastKnownLocation);
                }
                return;
            }
            
            // Request location updates
            requestLocationUpdates();
            
        } catch (SecurityException e) {
            Log.e(TAG, "❌ Security exception while getting location", e);
            if (callback != null) {
                callback.onLocationError("Permission denied for location access");
            }
        }
    }
    
    /**
     * Get last known location
     */
    private Location getLastKnownLocation() {
        if (!hasLocationPermission()) {
            return null;
        }
        
        Location gpsLocation = null;
        Location networkLocation = null;
        
        try {
            if (systemLocationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)) {
                gpsLocation = systemLocationManager.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER);
            }
            
            if (systemLocationManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)) {
                networkLocation = systemLocationManager.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER);
            }
        } catch (SecurityException e) {
            Log.e(TAG, "Security exception getting last known location", e);
            return null;
        }
        
        // Return the more accurate location
        if (gpsLocation != null && networkLocation != null) {
            return gpsLocation.getAccuracy() < networkLocation.getAccuracy() ? gpsLocation : networkLocation;
        } else if (gpsLocation != null) {
            return gpsLocation;
        } else {
            return networkLocation;
        }
    }
    
    /**
     * Check if location is recent (within 5 minutes)
     */
    private boolean isLocationRecent(Location location) {
        long timeDiff = System.currentTimeMillis() - location.getTime();
        return timeDiff < 300000; // 5 minutes
    }
    
    /**
     * Request location updates
     */
    private void requestLocationUpdates() {
        try {
            if (systemLocationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)) {
                systemLocationManager.requestLocationUpdates(
                        android.location.LocationManager.GPS_PROVIDER,
                        MIN_TIME_BETWEEN_UPDATES,
                        MIN_DISTANCE_BETWEEN_UPDATES,
                        this,
                        Looper.getMainLooper()
                );
                Log.d(TAG, "📍 Requesting GPS location updates");
            }
            
            if (systemLocationManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)) {
                systemLocationManager.requestLocationUpdates(
                        android.location.LocationManager.NETWORK_PROVIDER,
                        MIN_TIME_BETWEEN_UPDATES,
                        MIN_DISTANCE_BETWEEN_UPDATES,
                        this,
                        Looper.getMainLooper()
                );
                Log.d(TAG, "📍 Requesting network location updates");
            }
            
            isLocationEnabled = true;
            
        } catch (SecurityException e) {
            Log.e(TAG, "Security exception requesting location updates", e);
            if (callback != null) {
                callback.onLocationError("Permission denied for location access");
            }
        }
    }
    
    /**
     * Stop location updates
     */
    public void stopLocationUpdates() {
        if (isLocationEnabled) {
            systemLocationManager.removeUpdates(this);
            isLocationEnabled = false;
            Log.d(TAG, "📍 Stopped location updates");
        }
    }
    
    /**
     * Get current cached location
     */
    public Location getCachedLocation() {
        return currentLocation;
    }
    
    // LocationListener methods
    @Override
    public void onLocationChanged(Location location) {
        Log.d(TAG, "📍 Location updated: " + location.getLatitude() + ", " + location.getLongitude() + 
              " (accuracy: " + location.getAccuracy() + "m)");
        
        this.currentLocation = location;
        
        if (callback != null) {
            callback.onLocationReceived(location);
        }
        
        // Stop updates after getting a good location
        if (location.getAccuracy() < 50) { // Less than 50 meters accuracy
            stopLocationUpdates();
        }
    }
    
    @Override
    public void onProviderEnabled(String provider) {
        Log.d(TAG, "📍 Provider enabled: " + provider);
    }
    
    @Override
    public void onProviderDisabled(String provider) {
        Log.d(TAG, "📍 Provider disabled: " + provider);
    }
    
    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) {
        Log.d(TAG, "📍 Provider status changed: " + provider + " -> " + status);
    }
    
    // Callback interface
    public interface LocationCallback {
        void onLocationReceived(Location location);
        void onLocationError(String error);
    }
    
    /**
     * Check if the permission request code matches
     */
    public static boolean isLocationPermissionRequestCode(int requestCode) {
        return requestCode == LOCATION_PERMISSION_REQUEST_CODE;
    }
    
    /**
     * Get location permission request code
     */
    public static int getLocationPermissionRequestCode() {
        return LOCATION_PERMISSION_REQUEST_CODE;
    }
}
