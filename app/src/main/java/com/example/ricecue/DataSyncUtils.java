package com.example.ricecue;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * Utility class for synchronizing data between treatment_history and history SharedPreferences
 * This ensures that status changes and other updates are reflected across both data stores
 */
public class DataSyncUtils {
    
    private static final String TAG = "DataSyncUtils";
    private static final String TREATMENT_PREFS = "treatment_history"; // base, we suffix per-user
    private static final String HISTORY_PREFS = "history"; // base, we suffix per-user
    
    /**
     * Synchronizes all treatment data from treatment_history to history SharedPreferences
     * This should be called whenever there are changes to ensure both stores are in sync
     * Preserves existing statuses and only updates missing or newer data
     */
    public static void syncTreatmentToHistory(Context context) {
        try {
            String userId = resolveUserId(context);
            SharedPreferences treatmentPrefs = context.getSharedPreferences(TREATMENT_PREFS + "_" + userId, Context.MODE_PRIVATE);
            SharedPreferences historyPrefs = context.getSharedPreferences(HISTORY_PREFS + "_" + userId, Context.MODE_PRIVATE);

            int treatmentCount = treatmentPrefs.getInt("treatment_count", 0);
            SharedPreferences.Editor historyEditor = historyPrefs.edit();

            // Sync all treatment data to history, but PRESERVE archive status
            for (int i = 1; i <= treatmentCount; i++) {
                String diseaseName = treatmentPrefs.getString("disease_name_" + i, "");
                if (!diseaseName.isEmpty()) {
                    // Get existing status from history
                    String existingStatus = historyPrefs.getString("status_" + i, "");
                    String treatmentStatus = treatmentPrefs.getString("status_" + i, "pending");

                    // CRITICAL: Status update logic
                    String finalStatus;
                    if ("treated".equals(treatmentStatus)) {
                        // ALWAYS update to treated if treatment says treated
                        // This allows users to mark archive items as treated
                        finalStatus = "treated";
                        Log.d(TAG, "Updating to treated status for index " + i + " (was: " + existingStatus + ")");
                    } else if ("archive".equalsIgnoreCase(existingStatus) && "pending".equals(treatmentStatus)) {
                        // Keep as archive if treatment is still pending
                        // User explicitly saved it for later, don't downgrade
                        finalStatus = "archive";
                        Log.d(TAG, "Preserving archive status for index " + i);
                    } else if (existingStatus.isEmpty()) {
                        // New item, use treatment status
                        finalStatus = treatmentStatus;
                    } else {
                        // Keep existing status for other cases
                        finalStatus = existingStatus;
                    }

                    // Copy all treatment data to history
                    historyEditor.putString("disease_name_" + i, diseaseName);
                    historyEditor.putString("severity_" + i, treatmentPrefs.getString("severity_" + i, "Unknown"));
                    historyEditor.putString("trees_count_" + i, treatmentPrefs.getString("trees_count_" + i, "0"));
                    historyEditor.putString("treatment_text_" + i, treatmentPrefs.getString("treatment_text_" + i, ""));
                    historyEditor.putLong("timestamp_" + i, treatmentPrefs.getLong("timestamp_" + i, System.currentTimeMillis()));
                    historyEditor.putInt("accuracy_" + i, treatmentPrefs.getInt("accuracy_" + i, 0));
                    historyEditor.putString("paddy_location_" + i, treatmentPrefs.getString("paddy_location_" + i, "Unknown Location"));
                    historyEditor.putString("status_" + i, finalStatus);

                    // Sync checkbox states
                    historyEditor.putBoolean("checkbox_1_" + i, treatmentPrefs.getBoolean("checkbox_1_" + i, false));
                    historyEditor.putBoolean("checkbox_2_" + i, treatmentPrefs.getBoolean("checkbox_2_" + i, false));
                    historyEditor.putBoolean("checkbox_3_" + i, treatmentPrefs.getBoolean("checkbox_3_" + i, false));
                    historyEditor.putBoolean("checkbox_4_" + i, treatmentPrefs.getBoolean("checkbox_4_" + i, false));
                }
            }

            // Update history count to match treatment count
            historyEditor.putInt("history_count", treatmentCount);
            historyEditor.apply();

            Log.d(TAG, "Successfully synchronized all treatment data to history with preserved archive statuses");
        } catch (Exception e) {
            Log.e(TAG, "Error synchronizing treatment data to history", e);
        }
    }
    
    /**
     * Synchronizes a specific treatment item from treatment_history to history
     * This is more efficient when only one item needs to be updated
     * Preserves existing statuses and only updates when necessary
     */
    public static void syncSpecificTreatmentToHistory(Context context, int treatmentIndex) {
        try {
            String userId = resolveUserId(context);
            SharedPreferences treatmentPrefs = context.getSharedPreferences(TREATMENT_PREFS + "_" + userId, Context.MODE_PRIVATE);
            SharedPreferences historyPrefs = context.getSharedPreferences(HISTORY_PREFS + "_" + userId, Context.MODE_PRIVATE);

            String diseaseName = treatmentPrefs.getString("disease_name_" + treatmentIndex, "");
            if (!diseaseName.isEmpty()) {
                SharedPreferences.Editor historyEditor = historyPrefs.edit();

                // Get existing status from history
                String existingStatus = historyPrefs.getString("status_" + treatmentIndex, "");
                String treatmentStatus = treatmentPrefs.getString("status_" + treatmentIndex, "pending");

                // CRITICAL: Status update logic
                String finalStatus;
                if ("treated".equals(treatmentStatus)) {
                    // ALWAYS update to treated if treatment says treated
                    // This allows users to mark archive items as treated
                    finalStatus = "treated";
                    Log.d(TAG, "Updating to treated status for index " + treatmentIndex + " (was: " + existingStatus + ")");
                } else if ("archive".equalsIgnoreCase(existingStatus) && "pending".equals(treatmentStatus)) {
                    // Keep as archive if treatment is still pending
                    // User explicitly saved it for later, don't downgrade
                    finalStatus = "archive";
                    Log.d(TAG, "Preserving archive status for index " + treatmentIndex);
                } else if (existingStatus.isEmpty()) {
                    // New item, use treatment status
                    finalStatus = treatmentStatus;
                } else {
                    // Keep existing status for other cases
                    finalStatus = existingStatus;
                }

                // Copy all treatment data to history
                historyEditor.putString("disease_name_" + treatmentIndex, diseaseName);
                historyEditor.putString("severity_" + treatmentIndex, treatmentPrefs.getString("severity_" + treatmentIndex, "Unknown"));
                historyEditor.putString("trees_count_" + treatmentIndex, treatmentPrefs.getString("trees_count_" + treatmentIndex, "0"));
                historyEditor.putString("treatment_text_" + treatmentIndex, treatmentPrefs.getString("treatment_text_" + treatmentIndex, ""));
                historyEditor.putLong("timestamp_" + treatmentIndex, treatmentPrefs.getLong("timestamp_" + treatmentIndex, System.currentTimeMillis()));
                historyEditor.putInt("accuracy_" + treatmentIndex, treatmentPrefs.getInt("accuracy_" + treatmentIndex, 0));
                historyEditor.putString("paddy_location_" + treatmentIndex, treatmentPrefs.getString("paddy_location_" + treatmentIndex, "Unknown Location"));
                historyEditor.putString("status_" + treatmentIndex, finalStatus);

                // Sync checkbox states
                historyEditor.putBoolean("checkbox_1_" + treatmentIndex, treatmentPrefs.getBoolean("checkbox_1_" + treatmentIndex, false));
                historyEditor.putBoolean("checkbox_2_" + treatmentIndex, treatmentPrefs.getBoolean("checkbox_2_" + treatmentIndex, false));
                historyEditor.putBoolean("checkbox_3_" + treatmentIndex, treatmentPrefs.getBoolean("checkbox_3_" + treatmentIndex, false));
                historyEditor.putBoolean("checkbox_4_" + treatmentIndex, treatmentPrefs.getBoolean("checkbox_4_" + treatmentIndex, false));

                historyEditor.apply();

                Log.d(TAG, "Successfully synchronized treatment " + treatmentIndex + " to history with preserved archive status");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error synchronizing specific treatment to history", e);
        }
    }
    
    /**
     * Updates the status of a specific treatment in both SharedPreferences
     * This ensures consistency across both data stores
     */
    public static void updateTreatmentStatus(Context context, int treatmentIndex, String newStatus) {
        try {
            // Update treatment_history
            String userId = resolveUserId(context);
            SharedPreferences treatmentPrefs = context.getSharedPreferences(TREATMENT_PREFS + "_" + userId, Context.MODE_PRIVATE);
            SharedPreferences.Editor treatmentEditor = treatmentPrefs.edit();
            treatmentEditor.putString("status_" + treatmentIndex, newStatus);
            treatmentEditor.apply();
            
            // Update history
            SharedPreferences historyPrefs = context.getSharedPreferences(HISTORY_PREFS + "_" + userId, Context.MODE_PRIVATE);
            SharedPreferences.Editor historyEditor = historyPrefs.edit();
            historyEditor.putString("status_" + treatmentIndex, newStatus);
            historyEditor.apply();
            
            Log.d(TAG, "Successfully updated status for treatment " + treatmentIndex + " to " + newStatus);
        } catch (Exception e) {
            Log.e(TAG, "Error updating treatment status", e);
        }
    }
    
    /**
     * Checks if both SharedPreferences are in sync
     * Returns true if they have the same data, false otherwise
     */
    public static boolean areDataStoresInSync(Context context) {
        try {
            String userId = resolveUserId(context);
            SharedPreferences treatmentPrefs = context.getSharedPreferences(TREATMENT_PREFS + "_" + userId, Context.MODE_PRIVATE);
            SharedPreferences historyPrefs = context.getSharedPreferences(HISTORY_PREFS + "_" + userId, Context.MODE_PRIVATE);
            
            int treatmentCount = treatmentPrefs.getInt("treatment_count", 0);
            int historyCount = historyPrefs.getInt("history_count", 0);
            
            if (treatmentCount != historyCount) {
                Log.d(TAG, "Data stores out of sync: treatment count = " + treatmentCount + ", history count = " + historyCount);
                return false;
            }
            
            // Check if all treatment data matches (but allow status differences for preserved items)
            for (int i = 1; i <= treatmentCount; i++) {
                String treatmentDisease = treatmentPrefs.getString("disease_name_" + i, "");
                String historyDisease = historyPrefs.getString("disease_name_" + i, "");
                String treatmentStatus = treatmentPrefs.getString("status_" + i, "");
                String historyStatus = historyPrefs.getString("status_" + i, "");
                
                // Check if disease names match
                if (!treatmentDisease.equals(historyDisease)) {
                    Log.d(TAG, "Data stores out of sync at index " + i + " - disease names differ");
                    return false;
                }
                
                // For status, only check if there's a meaningful difference that needs syncing
                // Allow history to have "treated" or "archive" while treatment has "pending" (this is preserved)
                if (!treatmentStatus.equals(historyStatus)) {
                    // Only consider it out of sync if treatment has "treated" or "archive" and history doesn't
                    if ((treatmentStatus.equals("treated") && !historyStatus.equals("treated")) ||
                        (treatmentStatus.equals("archive") && !historyStatus.equals("archive"))) {
                        Log.d(TAG, "Data stores out of sync at index " + i + " - status needs update");
                        return false;
                    }
                }
            }
            
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error checking data store sync", e);
            return false;
        }
    }
    
    /**
     * Syncs only new items from treatment_history to history without affecting existing statuses
     * This is safer for preserving existing "treated" and "archive" statuses
     * CRITICAL: Will NEVER overwrite existing history items, only adds truly new ones
     */
    public static void syncOnlyNewItems(Context context) {
        try {
            String userId = resolveUserId(context);
            SharedPreferences treatmentPrefs = context.getSharedPreferences(TREATMENT_PREFS + "_" + userId, Context.MODE_PRIVATE);
            SharedPreferences historyPrefs = context.getSharedPreferences(HISTORY_PREFS + "_" + userId, Context.MODE_PRIVATE);
            
            int treatmentCount = treatmentPrefs.getInt("treatment_count", 0);
            int historyCount = historyPrefs.getInt("history_count", 0);
            SharedPreferences.Editor historyEditor = historyPrefs.edit();
            
            int newItemsAdded = 0;
            
            // Only sync items that don't exist in history yet
            for (int i = historyCount + 1; i <= treatmentCount; i++) {
                // CRITICAL CHECK: Verify the item doesn't already exist in history
                String existingDiseaseName = historyPrefs.getString("disease_name_" + i, "");
                if (!existingDiseaseName.isEmpty()) {
                    // Item already exists in history - DO NOT OVERWRITE!
                    Log.d(TAG, "Item " + i + " already exists in history - preserving existing data");
                    continue;
                }
                
                String diseaseName = treatmentPrefs.getString("disease_name_" + i, "");
                if (!diseaseName.isEmpty()) {
                    // This is a truly new item, copy all data as-is
                    historyEditor.putString("disease_name_" + i, diseaseName);
                    historyEditor.putString("severity_" + i, treatmentPrefs.getString("severity_" + i, "Unknown"));
                    historyEditor.putString("trees_count_" + i, treatmentPrefs.getString("trees_count_" + i, "0"));
                    historyEditor.putString("treatment_text_" + i, treatmentPrefs.getString("treatment_text_" + i, ""));
                    historyEditor.putLong("timestamp_" + i, treatmentPrefs.getLong("timestamp_" + i, System.currentTimeMillis()));
                    historyEditor.putInt("accuracy_" + i, treatmentPrefs.getInt("accuracy_" + i, 0));
                    historyEditor.putString("paddy_location_" + i, treatmentPrefs.getString("paddy_location_" + i, "Unknown Location"));
                    historyEditor.putString("status_" + i, treatmentPrefs.getString("status_" + i, "pending"));
                    
                    // Sync checkbox states if they exist
                    historyEditor.putBoolean("checkbox_1_" + i, treatmentPrefs.getBoolean("checkbox_1_" + i, false));
                    historyEditor.putBoolean("checkbox_2_" + i, treatmentPrefs.getBoolean("checkbox_2_" + i, false));
                    historyEditor.putBoolean("checkbox_3_" + i, treatmentPrefs.getBoolean("checkbox_3_" + i, false));
                    historyEditor.putBoolean("checkbox_4_" + i, treatmentPrefs.getBoolean("checkbox_4_" + i, false));
                    
                    newItemsAdded++;
                    Log.d(TAG, "Added new item " + i + " from treatment_history to history");
                }
            }
            
            // CRITICAL: Only update history count if we have more items now
            // Never decrease the count
            if (treatmentCount > historyCount) {
                historyEditor.putInt("history_count", treatmentCount);
            }
            
            historyEditor.apply();
            
            Log.d(TAG, "Successfully synced " + newItemsAdded + " new items to history (treatment_count=" + treatmentCount + ", history_count=" + historyCount + ")");
        } catch (Exception e) {
            Log.e(TAG, "Error syncing new items to history", e);
        }
    }

    private static String resolveUserId(Context context) {
        try {
            com.google.firebase.auth.FirebaseUser user = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
            if (user != null && user.getUid() != null) {
                return user.getUid();
            }
        } catch (Throwable ignored) {}
        String androidId = android.provider.Settings.Secure.getString(context.getContentResolver(), android.provider.Settings.Secure.ANDROID_ID);
        return "anonymous_" + (androidId != null ? androidId : "unknown");
    }
}
