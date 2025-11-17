package com.example.ricecue.database;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Room entity for storing rescan records
 * Tracks rescans of existing disease scans to monitor disease progression
 */
@Entity(tableName = "rescan_records")
public class RescanRecord {
    
    @PrimaryKey(autoGenerate = true)
    public int id;
    
    // Link to parent scan
    public int parentScanId;           // Links to original ScanRecord.id (Room DB)
    public int parentHistoryIndex;     // Original history index from SharedPreferences
    public String parentFirestoreScanId; // Firestore document ID of parent scan
    public int rescanNumber;           // Sequential number: 1, 2, 3...
    
    // Original scan data (for comparison)
    public String originalDisease;
    public String originalSeverity;
    
    // New scan data (rescan results)
    public String newDisease;
    public String newSeverity;
    public int confidenceLevel;        // Confidence level percentage
    public String damagePercentage;    // Extent of damage percentage (0-100%)
    
    // Farmer information (copied from parent for convenience)
    public String farmerName;
    public String farmerId;
    public String mobileNumber;
    
    // Location information (copied from parent)
    public String paddyLocation;
    public String barangay;
    public String municipality;
    public String province;
    
    // GPS information
    public Double latitude;
    public Double longitude;
    public Float gpsAccuracy;
    public boolean locationEnabled;
    
    // Image information
    public String localImagePath;      // Local storage path
    public String firebaseImageUrl;    // Firebase Storage URL
    
    // Sync status
    public boolean syncedToFirestore;
    public boolean imagePendingUpload;
    public long lastSyncAttempt;
    
    // Treatment status
    public String status;              // "pending", "treated", "archive"
    
    // Metadata
    public long rescanDate;            // When the rescan was performed
    public long createdAt;
    public long updatedAt;
    public String firestoreRescanId;   // Firestore document ID for this rescan
    
    public RescanRecord() {
        this.createdAt = System.currentTimeMillis();
        this.updatedAt = System.currentTimeMillis();
        this.syncedToFirestore = false;
        this.imagePendingUpload = true;
        this.rescanDate = System.currentTimeMillis();
        this.status = "pending";  // Default status
    }
    
    // Helper method to check if disease changed
    public boolean isDiseaseChanged() {
        if (originalDisease == null || newDisease == null) return false;
        return !originalDisease.equalsIgnoreCase(newDisease);
    }
    
    // Helper method to check if severity changed
    public boolean isSeverityChanged() {
        if (originalSeverity == null || newSeverity == null) return false;
        return !originalSeverity.equalsIgnoreCase(newSeverity);
    }
    
    // Helper method to get severity improvement status
    public String getSeverityChangeStatus() {
        if (originalSeverity == null || newSeverity == null) return "Unknown";
        if (isSeverityChanged()) {
            // Check if severity improved (severe -> moderate -> mild)
            int oldLevel = getSeverityLevel(originalSeverity);
            int newLevel = getSeverityLevel(newSeverity);
            if (newLevel < oldLevel) return "Improved";
            if (newLevel > oldLevel) return "Worsened";
        }
        return "Same";
    }
    
    private int getSeverityLevel(String severity) {
        String sev = severity.toLowerCase().trim();
        if (sev.contains("severe")) return 3;
        if (sev.contains("moderate")) return 2;
        if (sev.contains("mild")) return 1;
        return 0;
    }
    
    // Helper method to get complete location
    public String getCompleteLocation() {
        StringBuilder loc = new StringBuilder();
        if (paddyLocation != null) loc.append(paddyLocation);
        if (barangay != null) {
            if (loc.length() > 0) loc.append(", ");
            loc.append(barangay);
        }
        if (municipality != null) {
            if (loc.length() > 0) loc.append(", ");
            loc.append(municipality);
        }
        return loc.toString();
    }
    
    // Helper method to check if GPS coordinates are available
    public boolean hasGpsCoordinates() {
        return latitude != null && longitude != null;
    }
}

