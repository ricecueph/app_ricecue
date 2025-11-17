package com.example.ricecue.glide;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.bumptech.glide.Glide;
import com.bumptech.glide.GlideBuilder;
import com.bumptech.glide.Registry;
import com.bumptech.glide.annotation.GlideModule;
import com.bumptech.glide.load.DecodeFormat;
import com.bumptech.glide.load.engine.cache.InternalCacheDiskCacheFactory;
import com.bumptech.glide.load.engine.cache.LruResourceCache;
import com.bumptech.glide.module.AppGlideModule;
import com.bumptech.glide.request.RequestOptions;

/**
 * Glide configuration module for optimized image caching
 * Improves image loading performance across the app
 */
@GlideModule
public class RiceCueGlideModule extends AppGlideModule {
    
    private static final String TAG = "RiceCueGlideModule";
    private static final int DISK_CACHE_SIZE = 100 * 1024 * 1024; // 100MB disk cache
    
    @Override
    public void applyOptions(@NonNull Context context, @NonNull GlideBuilder builder) {
        // Set memory cache size (25% of available app memory)
        int memoryCacheSize = (int) (Runtime.getRuntime().maxMemory() / 4);
        builder.setMemoryCache(new LruResourceCache(memoryCacheSize));
        
        Log.d(TAG, "Memory cache size: " + (memoryCacheSize / 1024 / 1024) + "MB");
        
        // Set disk cache size (100MB)
        builder.setDiskCache(new InternalCacheDiskCacheFactory(context, DISK_CACHE_SIZE));
        
        Log.d(TAG, "Disk cache size: " + (DISK_CACHE_SIZE / 1024 / 1024) + "MB");
        
        // Set default request options for better quality
        builder.setDefaultRequestOptions(
            new RequestOptions()
                .format(DecodeFormat.PREFER_RGB_565) // Use less memory for thumbnails
                .encodeQuality(85) // Good quality/size balance
        );
        
        // Enable logging in debug builds
        builder.setLogLevel(Log.DEBUG);
        
        Log.d(TAG, "✅ Glide configuration applied successfully");
    }
    
    @Override
    public void registerComponents(@NonNull Context context, @NonNull Glide glide, @NonNull Registry registry) {
        // Can register custom model loaders here if needed
        super.registerComponents(context, glide, registry);
    }
    
    @Override
    public boolean isManifestParsingEnabled() {
        // We configure everything in code, so disable manifest parsing
        return false;
    }
}

