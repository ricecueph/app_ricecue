package com.example.ricecue.utils;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.util.Log;
import android.widget.ImageView;

import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Helper class for image operations
 */
public class ImageHelper {
    
    private static final String TAG = "ImageHelper";
    
    /**
     * Get bitmap from ImageView
     */
    public static Bitmap getBitmapFromImageView(ImageView imageView) {
        if (imageView != null && imageView.getDrawable() != null) {
            try {
                return ((BitmapDrawable) imageView.getDrawable()).getBitmap();
            } catch (Exception e) {
                Log.e(TAG, "Error getting bitmap from ImageView", e);
            }
        }
        return null;
    }
    
    /**
     * Get bitmap from file path with proper orientation
     */
    public static Bitmap getBitmapFromPath(String path) {
        if (path == null || path.isEmpty()) {
            return null;
        }
        
        try {
            Bitmap bitmap = BitmapFactory.decodeFile(path);
            if (bitmap == null) {
                return null;
            }
            
            // Apply EXIF orientation to fix rotation
            return applyExifOrientation(bitmap, path);
        } catch (Exception e) {
            Log.e(TAG, "Error loading bitmap from path: " + path, e);
            return null;
        }
    }
    
    /**
     * Get bitmap from Uri with proper orientation
     */
    public static Bitmap getBitmapFromUri(Context context, Uri uri) {
        try {
            InputStream inputStream = context.getContentResolver().openInputStream(uri);
            Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
            if (inputStream != null) {
                inputStream.close();
            }
            
            if (bitmap == null) {
                return null;
            }
            
            // Apply EXIF orientation to fix rotation
            return applyExifOrientationFromUri(context, bitmap, uri);
        } catch (Exception e) {
            Log.e(TAG, "Error loading bitmap from URI", e);
            return null;
        }
    }
    
    /**
     * Save bitmap to temporary cache for passing between activities
     */
    public static String saveTempBitmap(Context context, Bitmap bitmap, int historyIndex) {
        try {
            File tempDir = new File(context.getCacheDir(), "temp_images");
            if (!tempDir.exists()) {
                tempDir.mkdirs();
            }
            
            String fileName = "temp_scan_" + historyIndex + ".jpg";
            File tempFile = new File(tempDir, fileName);
            
            FileOutputStream fos = new FileOutputStream(tempFile);
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos);
            fos.close();
            
            return tempFile.getAbsolutePath();
        } catch (IOException e) {
            Log.e(TAG, "Error saving temp bitmap", e);
            return null;
        }
    }
    
    /**
     * Delete temporary bitmap
     */
    public static void deleteTempBitmap(String path) {
        if (path != null) {
            File file = new File(path);
            if (file.exists()) {
                file.delete();
            }
        }
    }
    
    /**
     * Compress bitmap to reduce size
     */
    public static Bitmap compressBitmap(Bitmap bitmap, int maxWidth, int maxHeight) {
        if (bitmap == null) {
            return null;
        }
        
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        
        if (width <= maxWidth && height <= maxHeight) {
            return bitmap;
        }
        
        float scale = Math.min(
            (float) maxWidth / width,
            (float) maxHeight / height
        );
        
        int newWidth = Math.round(width * scale);
        int newHeight = Math.round(height * scale);
        
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true);
    }
    
    /**
     * Apply EXIF orientation to bitmap from file path
     */
    public static Bitmap applyExifOrientation(Bitmap bitmap, String path) {
        if (bitmap == null || path == null) {
            return bitmap;
        }
        
        try {
            ExifInterface exif = new ExifInterface(path);
            int orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION, 
                ExifInterface.ORIENTATION_NORMAL
            );
            
            return rotateBitmap(bitmap, orientation);
        } catch (IOException e) {
            Log.e(TAG, "Error reading EXIF data from: " + path, e);
            return bitmap;
        }
    }
    
    /**
     * Apply EXIF orientation to bitmap from Uri
     */
    public static Bitmap applyExifOrientationFromUri(Context context, Bitmap bitmap, Uri uri) {
        if (bitmap == null || uri == null) {
            return bitmap;
        }
        
        try {
            InputStream inputStream = context.getContentResolver().openInputStream(uri);
            if (inputStream == null) {
                return bitmap;
            }
            
            ExifInterface exif = new ExifInterface(inputStream);
            int orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION, 
                ExifInterface.ORIENTATION_NORMAL
            );
            
            inputStream.close();
            
            return rotateBitmap(bitmap, orientation);
        } catch (IOException e) {
            Log.e(TAG, "Error reading EXIF data from Uri", e);
            return bitmap;
        }
    }
    
    /**
     * Rotate bitmap based on EXIF orientation
     */
    private static Bitmap rotateBitmap(Bitmap bitmap, int orientation) {
        Matrix matrix = new Matrix();
        
        switch (orientation) {
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.postRotate(90);
                Log.d(TAG, "Rotating image 90 degrees");
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.postRotate(180);
                Log.d(TAG, "Rotating image 180 degrees");
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.postRotate(270);
                Log.d(TAG, "Rotating image 270 degrees");
                break;
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.preScale(-1.0f, 1.0f);
                Log.d(TAG, "Flipping image horizontally");
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.preScale(1.0f, -1.0f);
                Log.d(TAG, "Flipping image vertically");
                break;
            case ExifInterface.ORIENTATION_NORMAL:
            default:
                Log.d(TAG, "Image orientation is normal, no rotation needed");
                return bitmap;
        }
        
        try {
            Bitmap rotatedBitmap = Bitmap.createBitmap(
                bitmap, 0, 0, 
                bitmap.getWidth(), bitmap.getHeight(), 
                matrix, true
            );
            
            // ✅ FIXED: DON'T recycle the original bitmap
            // Let garbage collection handle it when all references are gone
            // Recycling here breaks ImageCache references that other activities might be using
            // The bitmap might be cached and used in Result.java, Treatment.java, etc.
            /*
            if (rotatedBitmap != bitmap) {
                bitmap.recycle();  // ← REMOVED: This causes null/recycled bitmap errors
            }
            */
            
            return rotatedBitmap;
        } catch (OutOfMemoryError e) {
            Log.e(TAG, "Out of memory when rotating bitmap", e);
            return bitmap;
        }
    }
}
