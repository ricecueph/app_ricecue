package com.example.ricecue.database;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

/**
 * Data Access Object for RescanRecord
 */
@Dao
public interface RescanRecordDao {
    
    @Insert
    long insert(RescanRecord rescanRecord);
    
    @Update
    void update(RescanRecord rescanRecord);
    
    @Delete
    void delete(RescanRecord rescanRecord);
    
    /**
     * Get all rescans
     */
    @Query("SELECT * FROM rescan_records ORDER BY rescanDate DESC")
    List<RescanRecord> getAllRescans();
    
    /**
     * Get rescan by ID
     */
    @Query("SELECT * FROM rescan_records WHERE id = :id")
    RescanRecord getById(int id);
    
    /**
     * Get all rescans for a specific parent scan
     */
    @Query("SELECT * FROM rescan_records WHERE parentHistoryIndex = :historyIndex ORDER BY rescanNumber ASC")
    List<RescanRecord> getRescansByHistoryIndex(int historyIndex);
    
    /**
     * Get all rescans for a specific parent scan by Firestore ID
     */
    @Query("SELECT * FROM rescan_records WHERE parentFirestoreScanId = :firestoreScanId ORDER BY rescanNumber ASC")
    List<RescanRecord> getRescansByFirestoreScanId(String firestoreScanId);
    
    /**
     * Get latest rescan for a specific parent scan
     */
    @Query("SELECT * FROM rescan_records WHERE parentHistoryIndex = :historyIndex ORDER BY rescanNumber DESC LIMIT 1")
    RescanRecord getLatestRescanByHistoryIndex(int historyIndex);
    
    /**
     * Get next rescan number for a parent scan
     */
    @Query("SELECT MAX(rescanNumber) FROM rescan_records WHERE parentHistoryIndex = :historyIndex")
    Integer getMaxRescanNumber(int historyIndex);
    
    /**
     * Get all rescans pending upload
     */
    @Query("SELECT * FROM rescan_records WHERE imagePendingUpload = 1")
    List<RescanRecord> getPendingUploads();
    
    /**
     * Get all rescans not synced to Firestore
     */
    @Query("SELECT * FROM rescan_records WHERE syncedToFirestore = 0")
    List<RescanRecord> getUnsyncedRescans();
    
    /**
     * Get rescans by farmer ID
     */
    @Query("SELECT * FROM rescan_records WHERE farmerId = :farmerId ORDER BY rescanDate DESC")
    List<RescanRecord> getRescansByFarmerId(String farmerId);
    
    /**
     * Get rescans with improved severity
     */
    @Query("SELECT * FROM rescan_records WHERE originalSeverity != newSeverity ORDER BY rescanDate DESC")
    List<RescanRecord> getRescansWithSeverityChange();
    
    /**
     * Count rescans for a parent scan
     */
    @Query("SELECT COUNT(*) FROM rescan_records WHERE parentHistoryIndex = :historyIndex")
    int getRescanCount(int historyIndex);
    
    /**
     * Delete all rescans for a specific parent scan
     */
    @Query("DELETE FROM rescan_records WHERE parentHistoryIndex = :historyIndex")
    void deleteRescansByHistoryIndex(int historyIndex);
    
    /**
     * Delete all rescans
     */
    @Query("DELETE FROM rescan_records")
    void deleteAll();
}

