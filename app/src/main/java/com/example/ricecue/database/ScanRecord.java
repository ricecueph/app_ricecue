package com.example.ricecue.database;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Room entity for storing complete scan records
 * Includes all information about a disease scan
 */
@Entity(tableName = "scan_records")
public class ScanRecord {
    
    @PrimaryKey(autoGenerate = true)
    public int id;
    
    // Farmer information
    public String farmerName;
    public String farmerId;        // Firebase user ID or Farmer's ID number
    public String mobileNumber;
    
    // Disease information
    public String diseaseName;
    public String severity;
    public String treatment;       // Treatment recommendation
    
    // Location information
    public String location;        // Paddy location (Paddy 1, Paddy 2, etc.)
    public String barangay;
    public String municipality;
    public String province;
    public String fullAddress;
    
    // GPS information
    public Double latitude;        // GPS latitude
    public Double longitude;       // GPS longitude
    public Float gpsAccuracy;      // GPS accuracy in meters
    public boolean locationEnabled; // Whether location was enabled during scan
    
    // Scan details
    public long datescanned;       // Timestamp when scanned
    public int confidenceLevel;    // Confidence level percentage (renamed from accuracy)
    public String damagePercentage; // Extent of damage percentage (0-100%)
    
    // Image information
    public String localImagePath;  // Local storage path
    public String firebaseImageUrl; // Firebase Storage URL
    
    // Sync status
    public boolean syncedToFirestore;
    public boolean imagePendingUpload;
    public long lastSyncAttempt;
    
    // Treatment status
    public String status;          // "pending", "treated", "archive"
    
    // Metadata
    public int historyIndex;       // Reference to history index
    public long createdAt;
    public long updatedAt;
    
    public ScanRecord() {
        this.createdAt = System.currentTimeMillis();
        this.updatedAt = System.currentTimeMillis();
        this.syncedToFirestore = false;
        this.imagePendingUpload = true;
    }
    
    // Helper method to get full name
    public String getFullName() {
        return farmerName != null ? farmerName : "Unknown Farmer";
    }
    
    // Helper method to get complete location
    public String getCompleteLocation() {
        StringBuilder loc = new StringBuilder();
        if (location != null) loc.append(location);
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
    
    // Helper method to get GPS coordinates as string
    public String getGpsCoordinatesString() {
        if (hasGpsCoordinates()) {
            return String.format("%.6f, %.6f", latitude, longitude);
        }
        return "No GPS data";
    }
    
    // Helper method to get location accuracy description
    public String getLocationAccuracyDescription() {
        if (gpsAccuracy == null) return "Unknown";
        if (gpsAccuracy < 10) return "Excellent";
        if (gpsAccuracy < 30) return "Good";
        if (gpsAccuracy < 100) return "Fair";
        return "Poor";
    }
}


