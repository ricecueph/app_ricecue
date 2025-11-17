package com.example.ricecue.database;

import android.content.Context;
import android.util.Log;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manager for processing report data from Room database
 * Provides aggregated statistics for charts and reports
 */
public class ReportDataManager {
    private static final String TAG = "ReportDataManager";
    private static ReportDataManager instance;
    private AppDatabase database;
    private ExecutorService executorService;

    private ReportDataManager(Context context) {
        this.database = AppDatabase.getInstance(context);
        this.executorService = Executors.newSingleThreadExecutor();
    }

    public static synchronized ReportDataManager getInstance(Context context) {
        if (instance == null) {
            instance = new ReportDataManager(context);
        }
        return instance;
    }

    // ================== CALLBACK INTERFACES ==================

    public interface MonthlyDistributionCallback {
        void onSuccess(float[][] monthlyData, String[] diseaseNames);
        void onError(String error);
    }

    public interface StatusBreakdownCallback {
        void onSuccess(Map<String, Integer> statusCounts, int totalCases);
        void onError(String error);
    }

    public interface DiseaseStatsCallback {
        void onSuccess(List<DiseaseStats> diseaseStats);
        void onError(String error);
    }

    public interface RiskAreasCallback {
        void onSuccess(List<BarangayRisk> riskAreas);
        void onError(String error);
    }

    public interface DiseaseTrendCallback {
        void onSuccess(Map<String, List<com.github.mikephil.charting.data.Entry>> trendData);
        void onError(String error);
    }

    // ================== DATA RETRIEVAL METHODS ==================

    /**
     * Get monthly disease distribution for bar chart (last 12 months) - CURRENT USER ONLY
     * Returns stacked data for multiple diseases per month
     */
    public void getMonthlyDiseaseDistributionForUser(String userId, MonthlyDistributionCallback callback) {
        executorService.execute(() -> {
            try {
                Log.d(TAG, "📊 Calculating monthly disease distribution for user: " + userId);

                // ✅ AUTO-FIX: Fix scans with invalid farmerId before querying
                List<ScanRecord> invalidFarmerIdScans = database.scanRecordDao().getScansWithInvalidFarmerId();
                if (invalidFarmerIdScans.size() > 0 && userId != null && !userId.isEmpty()) {
                    Log.w(TAG, "🔧 Found " + invalidFarmerIdScans.size() + " scans with invalid farmerId in monthly dist, fixing...");
                    database.scanRecordDao().updateFarmerIdForAnonymousScans(userId);
                    Log.d(TAG, "✅ Fixed " + invalidFarmerIdScans.size() + " scans for monthly distribution");
                }

                // Define disease names matching your TFLite labels
                String[] diseases = {
                        "Bacterial Leaf Blight",
                        "Brown Spot",
                        "Healthy",
                        "Tungro",
                        "Sheath Blight",
                        "Rice Blast"
                };

                // Initialize 12 months x 6 diseases
                float[][] monthlyData = new float[12][6];

                // Calculate timestamps for current year (January to December)
                Calendar calendar = Calendar.getInstance();
                int currentYear = calendar.get(Calendar.YEAR);
                calendar.set(Calendar.YEAR, currentYear);
                calendar.set(Calendar.MONTH, 0); // Set to January
                calendar.set(Calendar.DAY_OF_MONTH, 1);
                calendar.set(Calendar.HOUR_OF_DAY, 0);
                calendar.set(Calendar.MINUTE, 0);
                calendar.set(Calendar.SECOND, 0);
                calendar.set(Calendar.MILLISECOND, 0);

                Log.d(TAG, "📅 Calculating for year: " + currentYear);

                // Start from January and go to December
                for (int monthOffset = 0; monthOffset < 12; monthOffset++) {
                    // Calculate the month index (0 = January, 11 = December)
                    int monthIndex = monthOffset;

                    // Set calendar to the target month (January + monthOffset)
                    Calendar targetMonth = (Calendar) calendar.clone();
                    targetMonth.add(Calendar.MONTH, monthOffset); // Add monthOffset to January

                    long startTimestamp = targetMonth.getTimeInMillis();

                    targetMonth.add(Calendar.MONTH, 1);
                    long endTimestamp = targetMonth.getTimeInMillis();

                    // Get scans for this month - FILTER BY CURRENT USER (optimized query)
                    List<ScanRecord> monthScans;
                    if (userId != null && !userId.isEmpty()) {
                        // ✅ Use optimized query that filters by userId at database level
                        monthScans = database.scanRecordDao()
                                .getScansForMonthByUser(userId, startTimestamp, endTimestamp);

                        // ✅ DEBUG: Log query details for November (month 10)
                        if (monthIndex == 10) { // November
                            Log.d(TAG, "🔍 DEBUG November query: start=" + new java.util.Date(startTimestamp) +
                                    ", end=" + new java.util.Date(endTimestamp) +
                                    ", found " + monthScans.size() + " scans");
                            for (ScanRecord scan : monthScans) {
                                Log.d(TAG, "  - Scan date: " + new java.util.Date(scan.datescanned) +
                                        ", disease: " + scan.diseaseName);
                            }
                        }
                    } else {
                        // Fallback: empty list if no userId
                        monthScans = new ArrayList<>();
                    }

                    // Count diseases for current user only
                    int userScanCount = 0;
                    Map<String, Integer> diseaseCounts = new HashMap<>();
                    for (ScanRecord scan : monthScans) {
                        String disease = scan.diseaseName;
                        if (disease != null && !disease.trim().isEmpty()) {
                            diseaseCounts.put(disease, diseaseCounts.getOrDefault(disease, 0) + 1);
                            userScanCount++;
                        }
                    }

                    String[] monthNames = {"Jan", "Feb", "Mar", "Apr", "May", "Jun",
                            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
                    Log.d(TAG, monthNames[monthIndex] + " (index " + monthIndex + "): " + userScanCount + " scans from user " + userId);

                    // Map counts to array
                    for (int i = 0; i < diseases.length; i++) {
                        monthlyData[monthIndex][i] = diseaseCounts.getOrDefault(diseases[i], 0);
                    }
                }

                Log.d(TAG, "✅ Monthly distribution calculated");

                if (callback != null) {
                    callback.onSuccess(monthlyData, diseases);
                }

            } catch (Exception e) {
                Log.e(TAG, "❌ Error getting monthly distribution: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }

    /**
     * Get case status breakdown for pie chart - CURRENT USER ONLY
     * Returns counts for Pending, Treated, Archived
     * EXCLUDES cases with status "healthy" - only counts cases with status: pending, treated, or archived
     */
    public void getStatusBreakdownForUser(String userId, StatusBreakdownCallback callback) {
        executorService.execute(() -> {
            try {
                Log.d(TAG, "📊 Calculating status breakdown for user: " + userId);

                // ✅ DEBUG: Check ALL scans in database (regardless of farmerId) to see what exists
                List<ScanRecord> allScansInDb = database.scanRecordDao().getAll();
                Log.d(TAG, "🔍 DEBUG: Total scans in database: " + allScansInDb.size());
                if (allScansInDb.size() > 0) {
                    Log.d(TAG, "🔍 DEBUG: Sample of scans in database:");
                    int count = 0;
                    for (ScanRecord scan : allScansInDb) {
                        if (count++ < 10) { // Show first 10 scans
                            Log.d(TAG, "  - Scan ID: " + scan.id +
                                    ", farmerId: '" + scan.farmerId + "'" +
                                    ", disease: " + scan.diseaseName +
                                    ", status: '" + scan.status + "'" +
                                    ", date: " + new java.util.Date(scan.datescanned));
                        }
                    }

                    // ✅ AUTO-FIX: Check for scans with null or anonymous farmerId and fix them
                    List<ScanRecord> invalidFarmerIdScans = database.scanRecordDao().getScansWithInvalidFarmerId();
                    if (invalidFarmerIdScans.size() > 0 && userId != null && !userId.isEmpty()) {
                        Log.w(TAG, "🔧 Found " + invalidFarmerIdScans.size() + " scans with invalid farmerId, fixing...");
                        database.scanRecordDao().updateFarmerIdForAnonymousScans(userId);
                        Log.d(TAG, "✅ Fixed " + invalidFarmerIdScans.size() + " scans with invalid farmerId");
                    }
                }

                // ✅ First, check all scans for this user (including null status) for debugging
                List<ScanRecord> allUserScans = database.scanRecordDao().getByFarmerId(userId);
                Log.d(TAG, "🔍 DEBUG: Found " + allUserScans.size() + " total scans for user " + userId);
                for (ScanRecord scan : allUserScans) {
                    Log.d(TAG, "  - Scan ID: " + scan.id + ", disease: " + scan.diseaseName +
                            ", status: '" + scan.status + "', date: " + new java.util.Date(scan.datescanned));
                }

                // ✅ Use optimized query that filters by userId at database level
                // Note: This query requires status IS NOT NULL, so scans without status won't be included
                List<ScanRecord> userScans;
                if (userId != null && !userId.isEmpty()) {
                    userScans = database.scanRecordDao().getAllScansGroupedByStatusForUser(userId);
                    Log.d(TAG, "🔍 DEBUG: Query with status filter returned " + userScans.size() + " scans");
                } else {
                    // Fallback: empty list if no userId
                    userScans = new ArrayList<>();
                }

                Map<String, Integer> statusMap = new HashMap<>();
                statusMap.put("Pending", 0);
                statusMap.put("Treated", 0);
                statusMap.put("Archived", 0);

                int total = 0;

                Log.d(TAG, "Processing " + userScans.size() + " scans for user: " + userId);

                for (ScanRecord scan : userScans) {
                    // Skip empty disease names
                    if (scan.diseaseName == null || scan.diseaseName.trim().isEmpty()) {
                        Log.d(TAG, "Skipping scan - empty disease name");
                        continue;
                    }

                    String status = scan.status;
                    if (status == null || status.trim().isEmpty()) {
                        status = "pending"; // Default to pending if null or empty
                        Log.d(TAG, "Scan has null/empty status, defaulting to 'pending': disease=" + scan.diseaseName);
                    } else {
                        status = status.trim();
                    }

                    // ✅ EXCLUDE CASES WITH STATUS "healthy" - Only count pending, treated, and archived
                    // The Case Status Breakdown should only show cases with these three statuses
                    if ("healthy".equalsIgnoreCase(status)) {
                        Log.d(TAG, "Skipping case with 'healthy' status: disease=" + scan.diseaseName + ", status=" + status);
                        continue;
                    }

                    // Only count cases with status: pending, treated, or archived
                    // Normalize status names
                    if ("archive".equalsIgnoreCase(status) || "archived".equalsIgnoreCase(status)) {
                        statusMap.put("Archived", statusMap.get("Archived") + 1);
                        Log.d(TAG, "✅ Counting Archived case: disease=" + scan.diseaseName.trim() + ", status=" + status);
                    } else if ("treated".equalsIgnoreCase(status)) {
                        statusMap.put("Treated", statusMap.get("Treated") + 1);
                        Log.d(TAG, "✅ Counting Treated case: disease=" + scan.diseaseName.trim() + ", status=" + status);
                    } else if ("pending".equalsIgnoreCase(status)) {
                        statusMap.put("Pending", statusMap.get("Pending") + 1);
                        Log.d(TAG, "✅ Counting Pending case: disease=" + scan.diseaseName.trim() + ", status=" + status);
                    } else {
                        // Unknown status - skip it
                        Log.w(TAG, "⚠️ Skipping case with unknown status: disease=" + scan.diseaseName + ", status='" + status + "'");
                        continue;
                    }

                    total++;
                }

                Log.d(TAG, "✅ Status breakdown (excluding healthy cases): Pending=" + statusMap.get("Pending") +
                        ", Treated=" + statusMap.get("Treated") +
                        ", Archived=" + statusMap.get("Archived") +
                        ", Total=" + total);

                // ✅ Return actual total (can be 0 if user has no disease cases)
                if (callback != null) {
                    callback.onSuccess(statusMap, total);
                }

            } catch (Exception e) {
                Log.e(TAG, "❌ Error getting status breakdown: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }

    /**
     * Get disease statistics with percentages for the list
     * Sorted by percentage descending
     */
    public void getDiseaseStats(DiseaseStatsCallback callback) {
        executorService.execute(() -> {
            try {
                Log.d(TAG, "📊 Calculating disease statistics...");

                List<ScanRecord> allScans = database.scanRecordDao().getAllScansGroupedByDisease();

                int totalScans = database.scanRecordDao().getTotalScanCount();
                if (totalScans == 0) totalScans = 1; // Avoid division by zero

                Map<String, Integer> diseaseCounts = new HashMap<>();

                for (ScanRecord scan : allScans) {
                    String disease = scan.diseaseName;
                    if (disease != null && !disease.trim().isEmpty()) {
                        diseaseCounts.put(disease, diseaseCounts.getOrDefault(disease, 0) + 1);
                    }
                }

                List<DiseaseStats> statsList = new ArrayList<>();
                for (Map.Entry<String, Integer> entry : diseaseCounts.entrySet()) {
                    int percentage = (int) ((entry.getValue() * 100.0) / totalScans);
                    statsList.add(new DiseaseStats(entry.getKey(), percentage, entry.getValue()));
                }

                // Sort by percentage descending
                statsList.sort((a, b) -> Integer.compare(b.percentage, a.percentage));

                Log.d(TAG, "✅ Disease stats calculated: " + statsList.size() + " diseases");

                if (callback != null) {
                    callback.onSuccess(statsList);
                }

            } catch (Exception e) {
                Log.e(TAG, "❌ Error getting disease stats: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }

    /**
     * Get high-risk areas (barangays with most cases)
     * Returns top 3 barangays by case count
     */
    public void getHighRiskAreas(RiskAreasCallback callback) {
        executorService.execute(() -> {
            try {
                Log.d(TAG, "📊 Calculating high-risk areas...");

                List<ScanRecord> allScans = database.scanRecordDao().getAllScansGroupedByBarangay();

                int totalScans = database.scanRecordDao().getTotalScanCount();
                if (totalScans == 0) totalScans = 1;

                Map<String, Integer> barangayCounts = new HashMap<>();

                for (ScanRecord scan : allScans) {
                    // Skip scans without disease name
                    if (scan.diseaseName == null || scan.diseaseName.trim().isEmpty()) {
                        continue;
                    }

                    String barangay = scan.barangay;
                    if (barangay != null && !barangay.trim().isEmpty()) {
                        barangayCounts.put(barangay, barangayCounts.getOrDefault(barangay, 0) + 1);
                    }
                }

                List<BarangayRisk> riskList = new ArrayList<>();
                for (Map.Entry<String, Integer> entry : barangayCounts.entrySet()) {
                    int percentage = (int) ((entry.getValue() * 100.0) / totalScans);
                    riskList.add(new BarangayRisk(entry.getKey(), percentage, entry.getValue()));
                }

                // Sort by count descending
                riskList.sort((a, b) -> Integer.compare(b.count, a.count));

                // Take top 3
                if (riskList.size() > 3) {
                    riskList = riskList.subList(0, 3);
                }

                Log.d(TAG, "✅ Risk areas calculated: " + riskList.size() + " areas");

                if (callback != null) {
                    callback.onSuccess(riskList);
                }

            } catch (Exception e) {
                Log.e(TAG, "❌ Error getting risk areas: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }

    /**
     * Get disease trend over time for line chart (last 12 months)
     * Returns data for multiple diseases showing trend from ALL users
     */
    public void getDiseaseTrendOverTime(DiseaseTrendCallback callback) {
        executorService.execute(() -> {
            try {
                Log.d(TAG, "📊 Calculating disease trend over time...");

                String[] diseases = {
                        "Brown Spot",
                        "Bacterial Leaf Blight",
                        "Sheath Blight",
                        "Tungro",
                        "Leaf Blast"
                };

                Map<String, List<com.github.mikephil.charting.data.Entry>> trendData = new HashMap<>();

                // Calculate for last 12 months
                Calendar calendar = Calendar.getInstance();
                calendar.set(Calendar.DAY_OF_MONTH, 1);
                calendar.set(Calendar.HOUR_OF_DAY, 0);
                calendar.set(Calendar.MINUTE, 0);
                calendar.set(Calendar.SECOND, 0);
                calendar.set(Calendar.MILLISECOND, 0);

                for (String disease : diseases) {
                    List<com.github.mikephil.charting.data.Entry> entries = new ArrayList<>();

                    // Go through last 12 months (January to December)
                    for (int monthIndex = 0; monthIndex < 12; monthIndex++) {
                        Calendar targetMonth = (Calendar) calendar.clone();
                        // Set to January + monthIndex (0=Jan, 1=Feb, ..., 9=Oct, 10=Nov, 11=Dec)
                        targetMonth.set(Calendar.MONTH, monthIndex);

                        long startTime = targetMonth.getTimeInMillis();
                        targetMonth.add(Calendar.MONTH, 1);
                        long endTime = targetMonth.getTimeInMillis();

                        // Get scans for this month
                        List<ScanRecord> monthScans = database.scanRecordDao()
                                .getByDateRange(startTime, endTime);

                        // Count scans for this specific disease
                        int count = 0;
                        for (ScanRecord scan : monthScans) {
                            if (disease.equalsIgnoreCase(scan.diseaseName)) {
                                count++;
                            }
                        }

                        // Add entry (x = month index 0-11, y = count)
                        // monthIndex=0 (Jan) -> x=0, monthIndex=1 (Feb) -> x=1, ..., monthIndex=9 (Oct) -> x=9
                        entries.add(new com.github.mikephil.charting.data.Entry(monthIndex, count));
                    }

                    trendData.put(disease, entries);
                }

                Log.d(TAG, "✅ Disease trend calculated for " + diseases.length + " diseases");

                if (callback != null) {
                    callback.onSuccess(trendData);
                }

            } catch (Exception e) {
                Log.e(TAG, "❌ Error getting disease trend: " + e.getMessage(), e);
                if (callback != null) {
                    callback.onError(e.getMessage());
                }
            }
        });
    }

    // ================== DATA CLASSES ==================

    public static class DiseaseStats {
        public String name;
        public int percentage;
        public int count;

        public DiseaseStats(String name, int percentage, int count) {
            this.name = name;
            this.percentage = percentage;
            this.count = count;
        }
    }

    public static class BarangayRisk {
        public String barangay;
        public int percentage;
        public int count;

        public BarangayRisk(String barangay, int percentage, int count) {
            this.barangay = barangay;
            this.percentage = percentage;
            this.count = count;
        }
    }
}
