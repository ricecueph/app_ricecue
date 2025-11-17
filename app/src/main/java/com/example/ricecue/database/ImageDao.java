package com.example.ricecue.database;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

/**
 * Data Access Object for image metadata
 */
@Dao
public interface ImageDao {
    
    @Insert
    long insert(ImageMetadata imageMetadata);
    
    @Update
    void update(ImageMetadata imageMetadata);
    
    @Query("SELECT * FROM image_metadata WHERE id = :id")
    ImageMetadata getById(int id);
    
    @Query("SELECT * FROM image_metadata WHERE historyIndex = :historyIndex LIMIT 1")
    ImageMetadata getByHistoryIndex(int historyIndex);
    
    @Query("SELECT * FROM image_metadata WHERE pendingUpload = 1 AND uploadFailed = 0 ORDER BY createdAt ASC")
    List<ImageMetadata> getPendingUploads();
    
    @Query("SELECT * FROM image_metadata WHERE uploadFailed = 1 AND retryCount < 3 ORDER BY lastUploadAttempt ASC")
    List<ImageMetadata> getFailedUploads();
    
    @Query("SELECT * FROM image_metadata WHERE firebaseUrl IS NOT NULL ORDER BY createdAt DESC")
    List<ImageMetadata> getUploadedImages();
    
    @Query("SELECT * FROM image_metadata ORDER BY createdAt DESC")
    List<ImageMetadata> getAllImages();
    
    @Query("DELETE FROM image_metadata WHERE id = :id")
    void delete(int id);
    
    @Query("SELECT COUNT(*) FROM image_metadata WHERE pendingUpload = 1")
    int getPendingUploadCount();
}
