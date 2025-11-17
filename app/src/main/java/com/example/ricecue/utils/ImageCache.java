package com.example.ricecue.utils;

import android.graphics.Bitmap;
import android.util.Log;

/**
 * Simple static cache for passing bitmap between activities
 * Alternative to saving to temp files
 * 
 * ✅ CRITICAL FIX: Creates immutable copy of bitmap to prevent recycling
 */
public class ImageCache {
    
    private static final String TAG = "ImageCache";
    private static Bitmap currentScanBitmap;
    
    /**
     * Store the current scanned bitmap
     * ✅ CRITICAL: Creates a copy to prevent recycling bimap gc issues
     * The original bitmap can be recycled but our copy remains safe
     */
    public static void setCurrentScan(Bitmap bitmap) {
        // Clear previous bitmap to avoid memory leaks
        clearCurrentScan();
        
        if (bitmap != null && !bitmap.isRecycled()) {
            try {
                // ✅ CRITICAL FIX: Create an immutable copy to prevent recycling
                // This ensures the cached bitmap won't be affected if the original is recycled
                currentScanBitmap = bitmap.copy(bitmap.getConfig(), false);
                Log.d(TAG, "✅ Bitmap cached successfully (immutable copy created)");
                Log.d(TAG, "   Original: " + bitmap.getWidth() + "x" + bitmap.getHeight());
                Log.d(TAG, "   Copy: " + currentScanBitmap.getWidth() + "x" + currentScanBitmap.getHeight());
            } catch (Exception e) {
                Log.e(TAG, "❌ Error creating bitmap copy: " + e.getMessage(), e);
                // Fallback: store reference (less safe but better than nothing)
                currentScanBitmap = bitmap;
                Log.w(TAG, "⚠️ Storing bitmap reference instead of copy");
            }
        } else {
            Log.w(TAG, "⚠️ Cannot cache bitmap: " + (bitmap == null ? "NULL" : "RECYCLED"));
            currentScanBitmap = null;
        }
    }
    
    /**
     * Get the current scanned bitmap
     * ✅ Returns a copy to ensure the cached version isn't modified
     */
    public static Bitmap getCurrentScan() {
        if (currentScanBitmap != null && !currentScanBitmap.isRecycled()) {
            try {
                // ✅ Return a copy to prevent external modification
                Bitmap copy = currentScanBitmap.copy(currentScanBitmap.getConfig(), false);
                Log.d(TAG, "✅ Retrieved bitmap copy from cache");
                return copy;
            } catch (Exception e) {
                Log.e(TAG, "❌ Error creating bitmap copy from cache: " + e.getMessage(), e);
                // Fallback: return reference
                return currentScanBitmap;
            }
        }
        Log.w(TAG, "⚠️ No valid bitmap in cache");
        return null;
    }
    
    /**
     * Get the cached bitmap without copying (use with caution)
     * Only use this if you need the original reference and won't modify it
     */
    public static Bitmap getCurrentScanReference() {
        return currentScanBitmap;
    }
    
    /**
     * Check if bitmap is available and valid
     */
    public static boolean hasBitmap() {
        boolean available = currentScanBitmap != null && !currentScanBitmap.isRecycled();
        if (!available && currentScanBitmap != null) {
            Log.w(TAG, "⚠️ Bitmap in cache is RECYCLED!");
        }
        return available;
    }
    
    /**
     * Clear the cached bitmap
     */
    public static void clearCurrentScan() {
        if (currentScanBitmap != null) {
            try {
                if (!currentScanBitmap.isRecycled()) {
                    currentScanBitmap.recycle();
                }
            } catch (Exception e) {
                Log.w(TAG, "Error recycling cached bitmap: " + e.getMessage());
            }
            Log.d(TAG, "✅ Cached bitmap cleared and recycled");
        }
        currentScanBitmap = null;
    }
}
