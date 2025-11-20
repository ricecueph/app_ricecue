package com.example.ricecue.database;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import androidx.room.Delete;

import java.util.List;

/**
 * Data Access Object for ScanRecord
 */
@Dao
public interface ScanRecordDao {

    @Insert
    long insert(ScanRecord scanRecord);

    @Update
    void update(ScanRecord scanRecord);

    @Delete
    void delete(ScanRecord scanRecord);

    @Query("SELECT * FROM scan_records WHERE id = :id")
    ScanRecord getById(int id);

    @Query("SELECT * FROM scan_records WHERE historyIndex = :historyIndex LIMIT 1")
    ScanRecord getByHistoryIndex(int historyIndex);

    @Query("SELECT * FROM scan_records WHERE farmerId = :farmerId ORDER BY datescanned DESC")
    List<ScanRecord> getByFarmerId(String farmerId);

    @Query("SELECT * FROM scan_records ORDER BY datescanned DESC")
    List<ScanRecord> getAllScans();

    @Query("SELECT * FROM scan_records WHERE syncedToFirestore = 0")
    List<ScanRecord> getPendingSyncRecords();

    /**
     * Get pending sync records filtered by farmerId
     * ✅ CRITICAL: This prevents syncing scans from other accounts when switching users
     */
    @Query("SELECT * FROM scan_records WHERE syncedToFirestore = 0 AND farmerId = :farmerId")
    List<ScanRecord> getPendingSyncRecordsByFarmerId(String farmerId);

    @Query("SELECT * FROM scan_records WHERE imagePendingUpload = 1")
    List<ScanRecord> getPendingImageUploads();

    @Query("SELECT * FROM scan_records WHERE diseaseName = :diseaseName ORDER BY datescanned DESC")
    List<ScanRecord> getByDisease(String diseaseName);

    @Query("SELECT * FROM scan_records WHERE status = :status ORDER BY datescanned DESC")
    List<ScanRecord> getByStatus(String status);

    @Query("SELECT * FROM scan_records WHERE datescanned BETWEEN :startDate AND :endDate ORDER BY datescanned DESC")
    List<ScanRecord> getByDateRange(long startDate, long endDate);

    @Query("SELECT COUNT(*) FROM scan_records WHERE syncedToFirestore = 0")
    int getPendingSyncCount();

    @Query("SELECT COUNT(*) FROM scan_records WHERE imagePendingUpload = 1")
    int getPendingImageUploadCount();

    @Query("DELETE FROM scan_records WHERE id = :id")
    void deleteById(int id);

    @Query("SELECT * FROM scan_records WHERE barangay = :barangay ORDER BY datescanned DESC")
    List<ScanRecord> getByBarangay(String barangay);

    // Additional methods for ScanRecordManager
    @Query("SELECT * FROM scan_records ORDER BY datescanned DESC")
    List<ScanRecord> getAll();

    @Query("SELECT * FROM scan_records WHERE latitude IS NOT NULL AND longitude IS NOT NULL ORDER BY datescanned DESC")
    List<ScanRecord> getScansWithGpsCoordinates();

    @Query("SELECT * FROM scan_records WHERE locationEnabled = 1 ORDER BY datescanned DESC")
    List<ScanRecord> getScansWithLocationEnabled();

    // ============= REPORT AGGREGATION QUERIES =============

    /**
     * Get total count of valid scans (excluding empty disease names)
     */
    @Query("SELECT COUNT(*) FROM scan_records WHERE diseaseName IS NOT NULL AND diseaseName != ''")
    int getTotalScanCount();

    /**
     * Get scans for specific month and year
     */
    @Query("SELECT * FROM scan_records WHERE datescanned >= :startTimestamp AND datescanned < :endTimestamp")
    List<ScanRecord> getScansForMonth(long startTimestamp, long endTimestamp);

    /**
     * Get all scans grouped by disease (for manual processing)
     */
    @Query("SELECT * FROM scan_records WHERE diseaseName IS NOT NULL AND diseaseName != '' ORDER BY diseaseName, datescanned DESC")
    List<ScanRecord> getAllScansGroupedByDisease();

    /**
     * Get all scans grouped by status (for manual processing)
     */
    @Query("SELECT * FROM scan_records WHERE status IS NOT NULL ORDER BY status, datescanned DESC")
    List<ScanRecord> getAllScansGroupedByStatus();

    /**
     * Get all scans grouped by barangay (for manual processing)
     */
    @Query("SELECT * FROM scan_records WHERE barangay IS NOT NULL AND barangay != '' ORDER BY barangay, datescanned DESC")
    List<ScanRecord> getAllScansGroupedByBarangay();

    // ============= USER-SPECIFIC REPORT QUERIES =============

    /**
     * Get scans for specific month and year for a specific user
     */
    @Query("SELECT * FROM scan_records WHERE farmerId = :farmerId AND datescanned >= :startTimestamp AND datescanned < :endTimestamp")
    List<ScanRecord> getScansForMonthByUser(String farmerId, long startTimestamp, long endTimestamp);

    /**
     * Get all scans grouped by status for a specific user (for manual processing)
     * Includes scans with null status (they will be treated as "pending" in the code)
     */
    @Query("SELECT * FROM scan_records WHERE farmerId = :farmerId ORDER BY status, datescanned DESC")
    List<ScanRecord> getAllScansGroupedByStatusForUser(String farmerId);

    /**
     * Update farmerId for scans that have null or anonymous farmerId
     * Used to fix scans saved before the farmerId fix
     */
    @Query("UPDATE scan_records SET farmerId = :newFarmerId WHERE farmerId IS NULL OR farmerId LIKE 'anonymous_%'")
    void updateFarmerIdForAnonymousScans(String newFarmerId);

    /**
     * Get scans with null or anonymous farmerId (for migration)
     */
    @Query("SELECT * FROM scan_records WHERE farmerId IS NULL OR farmerId LIKE 'anonymous_%'")
    List<ScanRecord> getScansWithInvalidFarmerId();
}

