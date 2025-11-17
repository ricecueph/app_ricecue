package com.example.ricecue.database;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Room entity for storing image metadata
 * Tracks both local and Firebase Storage information
 */
@Entity(tableName = "image_metadata")
public class ImageMetadata {
    
    @PrimaryKey(autoGenerate = true)
    public int id;
    
    // Local storage path
    public String localPath;
    
    // Thumbnail path (for fast preview loading)
    public String thumbnailPath;
    
    // Firebase Storage URL (null if not uploaded yet)
    public String firebaseUrl;
    
    // Firebase thumbnail URL (for fast preview loading)
    public String firebaseThumbnailUrl;
    
    // Upload status
    public boolean pendingUpload;
    public boolean uploadFailed;
    public int retryCount;
    
    // Associated scan data
    public String diseaseName;
    public String severity;
    public long timestamp;
    public int historyIndex;
    
    // User ID for Firebase path
    public String userId;
    
    // Metadata
    public long createdAt;
    public long lastUploadAttempt;
    public String errorMessage;
    
    public ImageMetadata() {
        this.createdAt = System.currentTimeMillis();
        this.pendingUpload = true;
        this.uploadFailed = false;
        this.retryCount = 0;
    }
}
