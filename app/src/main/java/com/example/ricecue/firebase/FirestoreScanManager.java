package com.example.ricecue.firebase;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * Manager for saving disease scan data to Firebase Firestore
 * Triggered when user clicks "Do It Later" or "Save Treatment"
 */
public class FirestoreScanManager {
    
    private static final String TAG = "FirestoreScanManager";
    private final FirebaseFirestore firestore;
    private final Context context;
    
    public FirestoreScanManager(Context context) {
        this.context = context;
        this.firestore = FirebaseFirestore.getInstance();
    }
    
    /**
     * Save scan to Firestore
     * Collection structure: users/{userId}/scans/{scanId}
     */
    public void saveScanToFirestore(
        int historyIndex,
        String diseaseName,
        String severity,
        String treatment,
        String paddyLocation,
        Double latitude,
        Double longitude,
        Float gpsAccuracy,
        boolean locationEnabled,
        long datescanned,
        int confidenceLevel,
        String damagePercentage,
        String status,
        String firebaseImageUrl,
        SaveCallback callback
    ) {
        Log.d(TAG, "=== Starting Firestore save ===");
        
        // Get userId from SharedPreferences
        SharedPreferences prefs = context.getSharedPreferences("RiceCuePrefs", Context.MODE_PRIVATE);
        String userId = prefs.getString("userId", null);
        
        if (userId == null || userId.isEmpty()) {
            Log.e(TAG, "❌ User ID not found in SharedPreferences");
            if (callback != null) {
                callback.onError("User not logged in");
            }
            return;
        }
        
        Log.d(TAG, "Saving scan for userId: " + userId);
        Log.d(TAG, "History Index: " + historyIndex);
        Log.d(TAG, "Disease: " + diseaseName + ", Severity: " + severity);
        Log.d(TAG, "Status: " + status + ", Location enabled: " + locationEnabled);
        
        // Fetch farmer info from Firestore
        firestore.collection("users").document(userId).get()
            .addOnSuccessListener(documentSnapshot -> {
                if (documentSnapshot.exists()) {
                    String firstName = documentSnapshot.getString("firstName");
                    String lastName = documentSnapshot.getString("lastName");
                    String middleName = documentSnapshot.getString("middleName");
                    String barangay = documentSnapshot.getString("barangay");
                    String municipality = documentSnapshot.getString("municipality");
                    String province = documentSnapshot.getString("province");
                    
                    Log.d(TAG, "Farmer info retrieved: " + firstName + " " + lastName);
                    Log.d(TAG, "Address: " + barangay + ", " + municipality + ", " + province);
                    
                    // Format farmer name
                    String farmerName = formatFarmerName(firstName, middleName, lastName);
                    
                    // Generate unique scan ID
                    String scanId = generateScanId();
                    
                    // Create scan document
                    Map<String, Object> scanData = new HashMap<>();
                    scanData.put("scanId", scanId);
                    scanData.put("historyIndex", historyIndex);  // 🆕 Track which scan this is
                    scanData.put("farmerId", userId);
                    scanData.put("farmerName", farmerName);
                    scanData.put("diseaseName", diseaseName != null ? diseaseName : "Unknown");
                    scanData.put("severity", severity != null ? severity : "Unknown");
                    scanData.put("treatment", treatment != null ? treatment : "No treatment specified");
                    scanData.put("paddyLocation", paddyLocation != null ? paddyLocation : "Unknown");
                    scanData.put("barangay", barangay != null ? barangay : "Unknown");
                    scanData.put("municipality", municipality != null ? municipality : "Unknown");
                    scanData.put("province", province != null ? province : "Unknown");
                    
                    // GPS data (null if offline or no permission)
                    scanData.put("latitude", latitude);
                    scanData.put("longitude", longitude);
                    scanData.put("gpsAccuracy", gpsAccuracy);
                    scanData.put("locationEnabled", locationEnabled);
                    
                    // Scan details
                    scanData.put("datescanned", new Timestamp(datescanned / 1000, 0));
                    scanData.put("confidenceLevel", confidenceLevel);
                    scanData.put("damagePercentage", damagePercentage != null ? damagePercentage : "0");
                    scanData.put("status", status != null ? status : "pending");
                    scanData.put("firebaseImageUrl", firebaseImageUrl);
                    scanData.put("createdAt", Timestamp.now());
                    scanData.put("updatedAt", Timestamp.now());
                    
                    Log.d(TAG, "Scan data prepared, saving to Firestore...");
                    
                    // Save to Firestore: users/{userId}/scans/{scanId}
                    firestore.collection("users")
                        .document(userId)
                        .collection("scans")
                        .document(scanId)
                        .set(scanData)
                        .addOnSuccessListener(aVoid -> {
                            Log.d(TAG, "✅ Scan saved successfully to Firestore");
                            Log.d(TAG, "Path: users/" + userId + "/scans/" + scanId);
                            // Mark Room record as synced
                            try {
                                com.example.ricecue.database.AppDatabase db = com.example.ricecue.database.AppDatabase.getInstance(context);
                                com.example.ricecue.database.ScanRecord local = db.scanRecordDao().getByHistoryIndex(historyIndex);
                                if (local != null) {
                                    local.syncedToFirestore = true;
                                    local.updatedAt = System.currentTimeMillis();
                                    // If we just saved with an image URL, update it locally too
                                    if (firebaseImageUrl != null && !firebaseImageUrl.isEmpty()) {
                                        local.firebaseImageUrl = firebaseImageUrl;
                                    }
                                    db.scanRecordDao().update(local);
                                }
                            } catch (Exception e) {
                                Log.w(TAG, "⚠️ Could not mark local record as synced: " + e.getMessage());
                            }
                            if (callback != null) {
                                callback.onSuccess(scanId);
                            }
                        })
                        .addOnFailureListener(e -> {
                            Log.e(TAG, "❌ Failed to save scan to Firestore: " + e.getMessage());
                            e.printStackTrace();
                            if (callback != null) {
                                callback.onError(e.getMessage());
                            }
                        });
                    
                } else {
                    Log.e(TAG, "❌ User document not found for userId: " + userId);
                    if (callback != null) {
                        callback.onError("User profile not found");
                    }
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "❌ Failed to fetch user data: " + e.getMessage());
                e.printStackTrace();
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            });
    }
    
    /**
     * Format farmer name: "Dela Cruz, Juan M"
     */
    private String formatFarmerName(String firstName, String middleName, String lastName) {
        StringBuilder name = new StringBuilder();
        
        if (lastName != null && !lastName.isEmpty()) {
            name.append(lastName);
        } else {
            name.append("Unknown");
        }
        
        name.append(", ");
        
        if (firstName != null && !firstName.isEmpty()) {
            name.append(firstName);
        }
        
        if (middleName != null && !middleName.isEmpty()) {
            String initial = middleName.substring(0, 1).toUpperCase();
            name.append(" ").append(initial);
        }
        
        return name.toString();
    }
    
    /**
     * Generate unique scan ID
     */
    private String generateScanId() {
        return "scan_" + System.currentTimeMillis();
    }
    
    /**
     * Update existing scan status in Firestore
     * This prevents creating multiple documents for the same scan
     */
    public void updateScanStatus(String scanId, String newStatus, SaveCallback callback) {
        Log.d(TAG, "=== Updating scan status ===");
        Log.d(TAG, "Scan ID: " + scanId + ", New Status: " + newStatus);
        
        // Get userId from SharedPreferences
        SharedPreferences prefs = context.getSharedPreferences("RiceCuePrefs", Context.MODE_PRIVATE);
        String userId = prefs.getString("userId", null);
        
        if (userId == null || userId.isEmpty()) {
            Log.e(TAG, "❌ User ID not found in SharedPreferences");
            if (callback != null) {
                callback.onError("User not logged in");
            }
            return;
        }
        
        // Update the scan document
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", newStatus);
        updates.put("updatedAt", Timestamp.now());
        
        firestore.collection("users")
            .document(userId)
            .collection("scans")
            .document(scanId)
            .update(updates)
            .addOnSuccessListener(aVoid -> {
                Log.d(TAG, "✅ Scan status updated successfully: " + scanId + " -> " + newStatus);
                if (callback != null) {
                    callback.onSuccess(scanId);
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "❌ Failed to update scan status: " + e.getMessage());
                e.printStackTrace();
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            });
    }
    
    /**
     * Find existing scan by history/treatment index
     * Returns scanId if found, null if not found
     */
    public void findScanByIndex(int index, String status, FindScanCallback callback) {
        Log.d(TAG, "=== Finding scan by index ===");
        Log.d(TAG, "Index: " + index + ", Status: " + status);
        
        // Get userId from SharedPreferences
        SharedPreferences prefs = context.getSharedPreferences("RiceCuePrefs", Context.MODE_PRIVATE);
        String userId = prefs.getString("userId", null);
        
        if (userId == null || userId.isEmpty()) {
            Log.e(TAG, "❌ User ID not found in SharedPreferences");
            if (callback != null) {
                callback.onScanFound(null);
            }
            return;
        }
        
        // Query for scan with matching index and status
        firestore.collection("users")
            .document(userId)
            .collection("scans")
            .whereEqualTo("historyIndex", index)
            .whereEqualTo("status", status)
            .limit(1)
            .get()
            .addOnSuccessListener(querySnapshot -> {
                if (!querySnapshot.isEmpty()) {
                    String scanId = querySnapshot.getDocuments().get(0).getId();
                    Log.d(TAG, "✅ Found existing scan: " + scanId);
                    if (callback != null) {
                        callback.onScanFound(scanId);
                    }
                } else {
                    Log.d(TAG, "No existing scan found for index: " + index);
                    if (callback != null) {
                        callback.onScanFound(null);
                    }
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "❌ Error finding scan: " + e.getMessage());
                if (callback != null) {
                    callback.onScanFound(null);
                }
            });
    }
    
    /**
     * Callback interface for save operations
     */
    public interface SaveCallback {
        void onSuccess(String scanId);
        void onError(String error);
    }
    
    /**
     * Callback interface for finding scans
     */
    public interface FindScanCallback {
        void onScanFound(String scanId);
    }
    
    /**
     * Save rescan to Firestore as a subcollection
     * Collection structure: users/{userId}/scans/{parentScanId}/rescans/{rescanId}
     */
    public void saveRescanToFirestore(
        String parentScanId,
        int rescanNumber,
        String originalDisease,
        String originalSeverity,
        String newDisease,
        String newSeverity,
        int confidenceLevel,
        String damagePercentage,
        String paddyLocation,
        Double latitude,
        Double longitude,
        Float gpsAccuracy,
        boolean locationEnabled,
        long rescanDate,
        String firebaseImageUrl,
        SaveCallback callback
    ) {
        Log.d(TAG, "=== Saving rescan to Firestore ===");
        Log.d(TAG, "Parent scan ID: " + parentScanId);
        Log.d(TAG, "Rescan number: " + rescanNumber);
        
        // Get userId from SharedPreferences
        SharedPreferences prefs = context.getSharedPreferences("RiceCuePrefs", Context.MODE_PRIVATE);
        String userId = prefs.getString("userId", null);
        
        if (userId == null || userId.isEmpty()) {
            Log.e(TAG, "❌ User ID not found in SharedPreferences");
            if (callback != null) {
                callback.onError("User not logged in");
            }
            return;
        }
        
        // Generate unique rescan ID
        String rescanId = "rescan_" + rescanNumber + "_" + System.currentTimeMillis();
        
        // Create rescan document
        Map<String, Object> rescanData = new HashMap<>();
        rescanData.put("rescanId", rescanId);
        rescanData.put("parentScanId", parentScanId);
        rescanData.put("rescanNumber", rescanNumber);
        
        // Original scan data
        rescanData.put("originalDisease", originalDisease != null ? originalDisease : "Unknown");
        rescanData.put("originalSeverity", originalSeverity != null ? originalSeverity : "Unknown");
        
        // New scan data
        rescanData.put("newDisease", newDisease != null ? newDisease : "Unknown");
        rescanData.put("newSeverity", newSeverity != null ? newSeverity : "Unknown");
        rescanData.put("confidenceLevel", confidenceLevel);
        rescanData.put("damagePercentage", damagePercentage != null ? damagePercentage : "0");
        
        // Location data
        rescanData.put("paddyLocation", paddyLocation != null ? paddyLocation : "Unknown");
        
        // GPS data
        rescanData.put("latitude", latitude);
        rescanData.put("longitude", longitude);
        rescanData.put("gpsAccuracy", gpsAccuracy);
        rescanData.put("locationEnabled", locationEnabled);
        
        // Timestamps
        rescanData.put("rescanDate", new Timestamp(rescanDate / 1000, 0));
        rescanData.put("createdAt", Timestamp.now());
        rescanData.put("updatedAt", Timestamp.now());
        
        // Image URL (may be null initially, updated later)
        rescanData.put("firebaseImageUrl", firebaseImageUrl);
        
        // Calculate and add status
        rescanData.put("diseaseChanged", !originalDisease.equalsIgnoreCase(newDisease));
        rescanData.put("severityChanged", !originalSeverity.equalsIgnoreCase(newSeverity));
        rescanData.put("severityChangeStatus", calculateSeverityChangeStatus(originalSeverity, newSeverity));
        
        // Treatment status - always starts as "pending"
        rescanData.put("status", "pending");
        
        Log.d(TAG, "Rescan data prepared, saving to Firestore subcollection...");
        
        // Save to Firestore: users/{userId}/scans/{parentScanId}/rescans/{rescanId}
        firestore.collection("users")
            .document(userId)
            .collection("scans")
            .document(parentScanId)
            .collection("rescans")
            .document(rescanId)
            .set(rescanData)
            .addOnSuccessListener(aVoid -> {
                Log.d(TAG, "✅ Rescan saved successfully to Firestore");
                Log.d(TAG, "Path: users/" + userId + "/scans/" + parentScanId + "/rescans/" + rescanId);
                
                // Also update parent scan with rescan info
                updateParentScanWithRescanInfo(userId, parentScanId, rescanNumber);
                
                if (callback != null) {
                    callback.onSuccess(rescanId);
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "❌ Failed to save rescan to Firestore: " + e.getMessage());
                e.printStackTrace();
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            });
    }
    
    /**
     * Update parent scan document with latest rescan information
     */
    private void updateParentScanWithRescanInfo(String userId, String parentScanId, int rescanNumber) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("lastRescanDate", Timestamp.now());
        updates.put("rescanCount", rescanNumber);
        updates.put("updatedAt", Timestamp.now());
        
        firestore.collection("users")
            .document(userId)
            .collection("scans")
            .document(parentScanId)
            .update(updates)
            .addOnSuccessListener(aVoid -> {
                Log.d(TAG, "✅ Parent scan updated with rescan info");
            })
            .addOnFailureListener(e -> {
                Log.w(TAG, "⚠️ Could not update parent scan: " + e.getMessage());
            });
    }
    
    /**
     * Calculate severity change status
     */
    private String calculateSeverityChangeStatus(String originalSeverity, String newSeverity) {
        if (originalSeverity == null || newSeverity == null) return "Unknown";
        
        if (originalSeverity.equalsIgnoreCase(newSeverity)) {
            return "Same";
        }
        
        int oldLevel = getSeverityLevel(originalSeverity);
        int newLevel = getSeverityLevel(newSeverity);
        
        if (newLevel < oldLevel) return "Improved";
        if (newLevel > oldLevel) return "Worsened";
        
        return "Changed";
    }
    
    private int getSeverityLevel(String severity) {
        String sev = severity.toLowerCase().trim();
        if (sev.contains("severe")) return 3;
        if (sev.contains("moderate")) return 2;
        if (sev.contains("mild")) return 1;
        return 0;
    }
    
    /**
     * Update rescan document with Firebase image URL
     */
    public void updateRescanImageUrl(String parentScanId, String rescanId, String imageUrl, SaveCallback callback) {
        Log.d(TAG, "=== Updating rescan image URL ===");
        Log.d(TAG, "Rescan ID: " + rescanId + ", URL: " + imageUrl);
        
        SharedPreferences prefs = context.getSharedPreferences("RiceCuePrefs", Context.MODE_PRIVATE);
        String userId = prefs.getString("userId", null);
        
        if (userId == null || userId.isEmpty()) {
            Log.e(TAG, "❌ User ID not found");
            if (callback != null) {
                callback.onError("User not logged in");
            }
            return;
        }
        
        Map<String, Object> updates = new HashMap<>();
        updates.put("firebaseImageUrl", imageUrl);
        updates.put("updatedAt", Timestamp.now());
        
        firestore.collection("users")
            .document(userId)
            .collection("scans")
            .document(parentScanId)
            .collection("rescans")
            .document(rescanId)
            .update(updates)
            .addOnSuccessListener(aVoid -> {
                Log.d(TAG, "✅ Rescan image URL updated");
                if (callback != null) {
                    callback.onSuccess(rescanId);
                }
            })
            .addOnFailureListener(e -> {
                Log.e(TAG, "❌ Failed to update rescan image URL: " + e.getMessage());
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            });
    }
}

