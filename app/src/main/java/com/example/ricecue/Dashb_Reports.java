package com.example.ricecue;

import android.graphics.Color;
import android.content.res.ColorStateList;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.ricecue.database.ReportDataManager;
import com.example.ricecue.sync.FirestoreToRoomSyncManager;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.Legend;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.formatter.PercentFormatter;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Dashb_Reports extends AppCompatActivity {

    private static final String TAG = "Dashb_Reports";

    private BarChart barChart;
    private PieChart pieChart;
    private LineChart lineChart;
    private LinearLayout diseaseContainer;
    private LinearLayout riskAreasContainer;
    private LinearLayout backButton;

    // Data managers
    private ReportDataManager reportManager;
    private FirestoreToRoomSyncManager syncManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_dashb_reports);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // Initialize views
        initViews();

        // Initialize managers
        reportManager = ReportDataManager.getInstance(this);
        syncManager = FirestoreToRoomSyncManager.getInstance(this);

        // Back button click listener
        backButton.setOnClickListener(v -> finish());

        // Sync data from Firestore if needed, then load reports
        syncAndLoadReports();
    }

    /**
     * Load reports immediately with local data, then sync in background
     * ✅ FIXED: Reports now work offline - no WiFi required
     */
    private void syncAndLoadReports() {
        String userId = getCurrentUserId();

        if (userId == null || userId.isEmpty()) {
            Log.w(TAG, "No user ID found, loading reports with local data only");
            loadRealReportData();
            return;
        }

        // ✅ Load reports IMMEDIATELY with local data (works offline)
        Log.d(TAG, "📊 Loading reports with local data first (works offline)");
        loadRealReportData();

        // ✅ Sync in BACKGROUND (non-blocking) for community-wide statistics
        // This updates Disease Trend, Common Diseases, and Risk Areas when WiFi is available
        Log.d(TAG, "🔄 Starting background sync for community-wide reports...");
        syncManager.syncAllUsersScansFromFirestore(new FirestoreToRoomSyncManager.SyncCallback() {
            @Override
            public void onSuccess(int syncedCount) {
                if (syncedCount > 0) {
                    Log.d(TAG, "✅ Background sync completed: " + syncedCount + " scans synced");
                    // Reload reports with updated data (only community-wide sections will change)
                    runOnUiThread(() -> {
                        // Only reload community-wide sections, user-specific sections already loaded
                        loadDiseaseStats();
                        loadRiskAreas();
                        loadDiseaseTrend();
                    });
                } else {
                    Log.d(TAG, "📊 No new data to sync, using existing local data");
                }
            }

            @Override
            public void onError(String error) {
                Log.w(TAG, "⚠️ Background sync failed (reports still work with local data): " + error);
                // Reports already loaded with local data, so this is fine
            }
        });
    }

    /**
     * Get current user ID from Firebase or SharedPreferences
     */
    private String getCurrentUserId() {
        // Try Firebase Auth first
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            return currentUser.getUid();
        }

        // Fallback to SharedPreferences (for passcode login)
        SharedPreferences prefs = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);
        return prefs.getString("userId", null);
    }

    /**
     * Load all report data from Room database
     */
    private void loadRealReportData() {
        Log.d(TAG, "📊 Loading report data from Room database...");

        String userId = getCurrentUserId();

        // Load all charts in parallel
        // ✅ USER-SPECIFIC SECTIONS (Current user's scans only)
        loadMonthlyDistribution(userId);  // Monthly Disease Distribution - Current user only
        loadStatusBreakdown(userId);      // Case Status Breakdown - Current user only

        // ✅ COMMUNITY-WIDE SECTIONS (All users' scans)
        loadDiseaseStats();               // Common Rice Leaf Disease - ALL users
        loadRiskAreas();                  // High Risk Areas - ALL users
        loadDiseaseTrend();               // Disease Trend Over Time - ALL users
    }

    private void initViews() {
        barChart = findViewById(R.id.barChart);
        pieChart = findViewById(R.id.pieChart);
        lineChart = findViewById(R.id.lineChart);
        diseaseContainer = findViewById(R.id.diseaseContainer);
        riskAreasContainer = findViewById(R.id.riskAreasContainer);
        backButton = findViewById(R.id.backButton);
    }

    // ============= REAL DATA LOADING METHODS =============

    /**
     * Load monthly distribution from Room DB (CURRENT USER ONLY)
     */
    private void loadMonthlyDistribution(String userId) {
        reportManager.getMonthlyDiseaseDistributionForUser(userId, new ReportDataManager.MonthlyDistributionCallback() {
            @Override
            public void onSuccess(float[][] monthlyData, String[] diseaseNames) {
                runOnUiThread(() -> setupBarChartWithData(monthlyData, diseaseNames));
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Error loading monthly data: " + error);
                runOnUiThread(() -> setupBarChartSample()); // Fallback to sample data
            }
        });
    }

    /**
     * Load status breakdown from Room DB (CURRENT USER ONLY)
     */
    private void loadStatusBreakdown(String userId) {
        reportManager.getStatusBreakdownForUser(userId, new ReportDataManager.StatusBreakdownCallback() {
            @Override
            public void onSuccess(Map<String, Integer> statusCounts, int totalCases) {
                runOnUiThread(() -> setupPieChartWithData(statusCounts, totalCases));
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Error loading status data: " + error);
                runOnUiThread(() -> setupPieChartSample()); // Fallback
            }
        });
    }

    /**
     * Load disease statistics from Room DB
     */
    private void loadDiseaseStats() {
        reportManager.getDiseaseStats(new ReportDataManager.DiseaseStatsCallback() {
            @Override
            public void onSuccess(List<ReportDataManager.DiseaseStats> diseaseStats) {
                runOnUiThread(() -> setupCommonDiseasesWithData(diseaseStats));
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Error loading disease stats: " + error);
                runOnUiThread(() -> setupCommonDiseasesSample()); // Fallback
            }
        });
    }

    /**
     * Load risk areas from Room DB
     */
    private void loadRiskAreas() {
        reportManager.getHighRiskAreas(new ReportDataManager.RiskAreasCallback() {
            @Override
            public void onSuccess(List<ReportDataManager.BarangayRisk> riskAreas) {
                runOnUiThread(() -> setupHighRiskAreasWithData(riskAreas));
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Error loading risk areas: " + error);
                runOnUiThread(() -> setupHighRiskAreasSample()); // Fallback
            }
        });
    }

    /**
     * Load disease trend over time from Room DB (ALL users)
     */
    private void loadDiseaseTrend() {
        reportManager.getDiseaseTrendOverTime(new ReportDataManager.DiseaseTrendCallback() {
            @Override
            public void onSuccess(Map<String, List<Entry>> trendData) {
                runOnUiThread(() -> setupLineChartWithData(trendData));
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Error loading disease trend: " + error);
                runOnUiThread(() -> setupLineChart()); // Fallback to sample
            }
        });
    }

    /**
     * Setup bar chart with real data from Room DB
     */
    private void setupBarChartWithData(float[][] monthlyData, String[] diseaseNames) {
        ArrayList<BarEntry> entries = new ArrayList<>();

        for (int i = 0; i < 12; i++) {
            entries.add(new BarEntry(i, monthlyData[i]));
        }

        BarDataSet dataSet = new BarDataSet(entries, "");
        dataSet.setColors(
                Color.parseColor("#2A6F7F"),   // Bacterial Leaf Blight
                Color.parseColor("#3CB794"),   // Brown Spot
                Color.parseColor("#A8D386"),   // Healthy
                Color.parseColor("#F4D35E"),   // Tungro
                Color.parseColor("#F7A36B"),   // Sheath Blight
                Color.parseColor("#F2765D")    // Rice Blast
        );
        dataSet.setStackLabels(diseaseNames);
        dataSet.setDrawValues(false);

        BarData barData = new BarData(dataSet);
        barChart.setData(barData);

        // Configure chart appearance
        barChart.getDescription().setEnabled(false);
        barChart.setDrawGridBackground(false);
        barChart.setDrawBarShadow(false);
        barChart.setTouchEnabled(true);
        barChart.setDragEnabled(false);
        barChart.setScaleEnabled(false);
        barChart.setPinchZoom(false);
        barChart.setExtraBottomOffset(15f); // ✅ More space for 2-row legend

        // X-Axis configuration
        XAxis xAxis = barChart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);
        xAxis.setLabelCount(12); // ✅ Force all 12 labels to show
        xAxis.setAxisMinimum(0f); // ✅ Start from 0
        xAxis.setAxisMaximum(11f); // ✅ End at 11 (for 12 months: 0-11)
        xAxis.setValueFormatter(new IndexAxisValueFormatter(
                new String[]{"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"}
        ));
        xAxis.setTextSize(10f);

        // Y-Axis configuration
        barChart.getAxisLeft().setDrawGridLines(true);
        barChart.getAxisLeft().setAxisMinimum(0f);
        barChart.getAxisLeft().setTextSize(10f);
        barChart.getAxisRight().setEnabled(false);

        // Legend configuration - Force 2 rows layout
        Legend legend = barChart.getLegend();
        legend.setVerticalAlignment(Legend.LegendVerticalAlignment.BOTTOM);
        legend.setHorizontalAlignment(Legend.LegendHorizontalAlignment.CENTER);
        legend.setOrientation(Legend.LegendOrientation.HORIZONTAL);
        legend.setDrawInside(false);
        legend.setForm(Legend.LegendForm.CIRCLE);
        legend.setFormSize(6f); // ✅ Smaller circles
        legend.setTextSize(7f); // ✅ Even smaller text
        legend.setWordWrapEnabled(true); // ✅ Enable wrapping
        legend.setXEntrySpace(2f); // ✅ Even less horizontal space
        legend.setYEntrySpace(1f); // ✅ Even less vertical space
        legend.setMaxSizePercent(0.6f); // ✅ Force wrapping by limiting width even more

        barChart.animateY(1000);
        barChart.invalidate();

        // ✅ DISABLE built-in legend and create custom 2-row legend
        legend.setEnabled(false);
        createCustomLegend(diseaseNames);
    }

    /**
     * Create custom 2-row legend below the chart
     */
    private void createCustomLegend(String[] diseaseNames) {
        // Find the legend container in the layout
        LinearLayout legendContainer = findViewById(R.id.customLegendContainer);
        if (legendContainer == null) {
            Log.w(TAG, "Custom legend container not found in layout");
            return;
        }

        legendContainer.removeAllViews();

        // Disease colors matching the chart
        int[] colors = {
                Color.parseColor("#2A6F7F"),   // Bacterial Leaf Blight
                Color.parseColor("#3CB794"),   // Brown Spot
                Color.parseColor("#A8D386"),   // Healthy
                Color.parseColor("#F4D35E"),   // Tungro
                Color.parseColor("#F7A36B"),   // Sheath Blight
                Color.parseColor("#F2765D")    // Rice Blast
        };

        // Create first row (first 4 diseases)
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(android.view.Gravity.CENTER);

        for (int i = 0; i < 4 && i < diseaseNames.length; i++) {
            View legendItem = createLegendItem(diseaseNames[i], colors[i]);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.setMargins(16, 8, 16, 8);
            legendItem.setLayoutParams(params);
            row1.addView(legendItem);
        }

        // Create second row (remaining diseases)
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(android.view.Gravity.CENTER);

        for (int i = 4; i < diseaseNames.length; i++) {
            View legendItem = createLegendItem(diseaseNames[i], colors[i]);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.setMargins(16, 8, 16, 8);
            legendItem.setLayoutParams(params);
            row2.addView(legendItem);
        }

        legendContainer.addView(row1);
        legendContainer.addView(row2);
    }

    /**
     * Create individual legend item
     */
    private View createLegendItem(String label, int color) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(android.view.Gravity.CENTER_VERTICAL);

        // Color circle
        View circle = new View(this);
        circle.setBackgroundColor(color);
        LinearLayout.LayoutParams circleParams = new LinearLayout.LayoutParams(12, 12);
        circleParams.setMargins(0, 0, 8, 0);
        circle.setLayoutParams(circleParams);

        // Label text
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(10);
        text.setTextColor(Color.parseColor("#333333"));

        item.addView(circle);
        item.addView(text);

        return item;
    }

    /**
     * Setup pie chart with real data from Room DB
     */
    private void setupPieChartWithData(Map<String, Integer> statusCounts, int totalCases) {
        // ✅ Handle empty state: if no cases, show 0 and don't create pie entries
        if (totalCases == 0) {
            pieChart.clear();
            pieChart.setCenterText("0\nTotal Cases");
            pieChart.setCenterTextSize(18f);
            pieChart.setCenterTextColor(Color.parseColor("#333333"));
            pieChart.setDrawEntryLabels(false);
            pieChart.setUsePercentValues(false);
            pieChart.invalidate();
            Log.d(TAG, "No disease cases found for user - showing empty state");
            return;
        }

        // Get counts (handle null values)
        int pendingCount = statusCounts.getOrDefault("Pending", 0);
        int treatedCount = statusCounts.getOrDefault("Treated", 0);
        int archivedCount = statusCounts.getOrDefault("Archived", 0);

        Log.d(TAG, "Pie chart data: Pending=" + pendingCount + ", Treated=" + treatedCount + ", Archived=" + archivedCount + ", Total=" + totalCases);

        // ✅ Always add all three entries so legend shows all statuses
        // Use small value (0.01) for 0 counts so they appear in legend but don't show as slices
        ArrayList<PieEntry> entries = new ArrayList<>();
        entries.add(new PieEntry(pendingCount > 0 ? pendingCount : 0.01f, "Pending"));
        entries.add(new PieEntry(treatedCount > 0 ? treatedCount : 0.01f, "Treated"));
        entries.add(new PieEntry(archivedCount > 0 ? archivedCount : 0.01f, "Archived"));

        // If all entries are 0, show empty state
        if (totalCases == 0) {
            Log.w(TAG, "All status counts are 0, showing empty state");
            pieChart.clear();
            pieChart.setCenterText("0\nTotal Cases");
            pieChart.setCenterTextSize(18f);
            pieChart.setCenterTextColor(Color.parseColor("#333333"));
            pieChart.setDrawEntryLabels(false);
            pieChart.setUsePercentValues(false);
            pieChart.invalidate();
            return;
        }

        PieDataSet dataSet = new PieDataSet(entries, "");

        // ✅ Always assign colors for all three statuses in order: Pending, Treated, Archived
        dataSet.setColors(
                Color.parseColor("#F7A36B"),   // Pending - Orange
                Color.parseColor("#A8D386"),   // Treated - Green
                Color.parseColor("#F2765D")    // Archived - Red
        );

        // ✅ Hide slices with very small values (0.01) so they don't show but appear in legend
        dataSet.setDrawValues(false); // Don't show values on slices
        dataSet.setValueTextSize(12f);
        dataSet.setValueTextColor(Color.WHITE);
        dataSet.setSliceSpace(2f);
        dataSet.setSelectionShift(5f);

        PieData pieData = new PieData(dataSet);
        pieData.setValueFormatter(new PercentFormatter(pieChart));

        pieChart.setData(pieData);
        pieChart.getDescription().setEnabled(false);
        pieChart.setHoleRadius(60f);
        pieChart.setTransparentCircleRadius(65f);
        pieChart.setCenterText(totalCases + "\nTotal Cases");
        pieChart.setCenterTextSize(18f);
        pieChart.setCenterTextColor(Color.parseColor("#333333"));
        pieChart.setDrawEntryLabels(false);
        pieChart.setUsePercentValues(true);
        pieChart.setRotationEnabled(true);
        pieChart.setHighlightPerTapEnabled(true);
        pieChart.setRotationAngle(0f);

        // ✅ Hide very small slices (0.01 values) so they don't show as visible slices
        // But they will still appear in the legend
        pieChart.setMinAngleForSlices(1f); // Minimum 1 degree angle to show a slice

        // Add extra offset to the chart itself to balance the legend
        pieChart.setExtraOffsets(0f, 0f, 0f, 0f);

        // Legend configuration - positioned at the bottom, showing all three statuses
        Legend legend = pieChart.getLegend();
        legend.setEnabled(true); // ✅ Ensure legend is enabled
        legend.setVerticalAlignment(Legend.LegendVerticalAlignment.BOTTOM);
        legend.setHorizontalAlignment(Legend.LegendHorizontalAlignment.CENTER);
        legend.setOrientation(Legend.LegendOrientation.HORIZONTAL);
        legend.setDrawInside(false);
        legend.setForm(Legend.LegendForm.CIRCLE);
        legend.setFormSize(10f);
        legend.setTextSize(12f);
        legend.setXEntrySpace(12f);
        legend.setYEntrySpace(5f);
        legend.setXOffset(0f); // ✅ Reset offset
        legend.setYOffset(10f); // ✅ Add some space below chart

        // ✅ Force legend to show even if some entries have 0 values
        // The legend will automatically show only entries that exist in the data
        // But we ensure it's visible and properly configured

        pieChart.animateY(1000);
        pieChart.invalidate();
    }

    /**
     * Setup disease list with real data from Room DB
     */
    private void setupCommonDiseasesWithData(List<ReportDataManager.DiseaseStats> diseaseStats) {
        diseaseContainer.removeAllViews(); // Clear existing

        if (diseaseStats.isEmpty()) {
            // Show empty state or sample data
            setupCommonDiseasesSample();
            return;
        }

        // Disease colors map
        Map<String, String> diseaseColors = new HashMap<>();
        diseaseColors.put("Rice Blast", "#F2765D");
        diseaseColors.put("Sheath Blight", "#F7A36B");
        diseaseColors.put("Tungro", "#F4D35E");
        diseaseColors.put("Brown Spot", "#3CB794");
        diseaseColors.put("Bacterial Leaf Blight", "#2A6F7F");
        diseaseColors.put("Healthy", "#A8D386");

        for (ReportDataManager.DiseaseStats stats : diseaseStats) {
            String colorHex = diseaseColors.getOrDefault(stats.name, "#999999");
            View diseaseView = createDiseaseItem(
                    stats.name,
                    stats.percentage + "%",
                    Color.parseColor(colorHex)
            );
            diseaseContainer.addView(diseaseView);
        }
    }

    /**
     * Setup risk areas with real data from Room DB
     */
    private void setupHighRiskAreasWithData(List<ReportDataManager.BarangayRisk> riskAreas) {
        riskAreasContainer.removeAllViews(); // Clear existing

        if (riskAreas.isEmpty()) {
            // Show empty state or sample data
            setupHighRiskAreasSample();
            return;
        }

        for (ReportDataManager.BarangayRisk risk : riskAreas) {
            View areaView = createRiskAreaItem(risk.barangay, risk.percentage + "%");
            riskAreasContainer.addView(areaView);
        }
    }

    // ============= SAMPLE DATA FALLBACK METHODS =============

    private void setupBarChartSample() {
        ArrayList<BarEntry> entries = new ArrayList<>();

        // Sample data for 12 months with stacked values for different diseases
        // Order: Bacterial Leaf Blight, Brown Spot, Healthy, Tungro, Sheath Blight, Rice Blast
        float[][] data = {
                {40, 30, 20, 15, 12, 10}, // January
                {35, 35, 25, 18, 14, 12}, // February
                {38, 32, 28, 20, 16, 15}, // March
                {35, 30, 22, 18, 15, 14}, // April
                {37, 33, 25, 20, 17, 15}, // May
                {45, 38, 30, 25, 22, 20}, // June
                {32, 28, 20, 15, 13, 12}, // July
                {38, 32, 25, 20, 16, 15}, // August
                {42, 35, 28, 22, 19, 18}, // September
                {35, 30, 25, 18, 16, 15}, // October
                {40, 35, 28, 22, 19, 18}, // November
                {45, 38, 30, 25, 23, 22}  // December
        };

        for (int i = 0; i < 12; i++) {
            entries.add(new BarEntry(i, data[i]));
        }

        // Define disease names for the legend
        String[] diseaseNames = {"Bacterial Leaf Blight", "Brown Spot", "Healthy", "Tungro", "Sheath Blight", "Rice Blast"};

        BarDataSet dataSet = new BarDataSet(entries, "");
        dataSet.setColors(
                Color.parseColor("#2A6F7F"),   // Bacterial Leaf Blight - Teal
                Color.parseColor("#3CB794"),   // Brown Spot - Green
                Color.parseColor("#A8D386"),   // Healthy - Light Green
                Color.parseColor("#F4D35E"),   // Tungro - Yellow
                Color.parseColor("#F7A36B"),   // Sheath Blight - Orange
                Color.parseColor("#F2765D")    // Rice Blast - Red
        );
        dataSet.setStackLabels(diseaseNames);
        dataSet.setDrawValues(false);

        BarData barData = new BarData(dataSet);
        barChart.setData(barData);

        // Customize chart appearance
        barChart.getDescription().setEnabled(false);
        barChart.setDrawGridBackground(false);
        barChart.setDrawBarShadow(false);
        barChart.setTouchEnabled(true);
        barChart.setDragEnabled(false);
        barChart.setScaleEnabled(false);
        barChart.setPinchZoom(false);
        barChart.setExtraBottomOffset(25f); // ✅ More space for wrapped legend

        // X-Axis configuration
        XAxis xAxis = barChart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);
        xAxis.setValueFormatter(new IndexAxisValueFormatter(
                new String[]{"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"}
        ));
        xAxis.setTextSize(10f);

        // Y-Axis configuration
        barChart.getAxisLeft().setDrawGridLines(true);
        barChart.getAxisLeft().setAxisMinimum(0f);
        barChart.getAxisLeft().setTextSize(10f);
        barChart.getAxisRight().setEnabled(false);

        // Legend configuration - Better wrapping for all labels
        Legend legend = barChart.getLegend();
        legend.setVerticalAlignment(Legend.LegendVerticalAlignment.BOTTOM);
        legend.setHorizontalAlignment(Legend.LegendHorizontalAlignment.CENTER);
        legend.setOrientation(Legend.LegendOrientation.HORIZONTAL);
        legend.setDrawInside(false);
        legend.setForm(Legend.LegendForm.CIRCLE);
        legend.setFormSize(6f); // ✅ Smaller circles
        legend.setTextSize(8f); // ✅ Smaller text
        legend.setWordWrapEnabled(true); // ✅ Enable wrapping
        legend.setXEntrySpace(4f); // ✅ Less horizontal space
        legend.setYEntrySpace(3f); // ✅ Less vertical space
        legend.setMaxSizePercent(0.9f); // ✅ Use 90% of available width

        barChart.animateY(1000);
        barChart.invalidate();

        // ✅ DISABLE built-in legend and create custom 2-row legend
        legend.setEnabled(false);
        createCustomLegend(diseaseNames);
    }

    private void setupPieChartSample() {
        ArrayList<PieEntry> entries = new ArrayList<>();
        entries.add(new PieEntry(40f, "Pending"));
        entries.add(new PieEntry(35f, "Treated"));
        entries.add(new PieEntry(25f, "Archived"));

        PieDataSet dataSet = new PieDataSet(entries, "");
        dataSet.setColors(
                Color.parseColor("#F7A36B"),   // Pending - Orange
                Color.parseColor("#F2765D"),   // Treated - Red
                Color.parseColor("#A8D386")    // Archived - Green
        );
        dataSet.setValueTextSize(12f);
        dataSet.setValueTextColor(Color.WHITE);
        dataSet.setSliceSpace(2f);
        dataSet.setSelectionShift(5f);

        PieData pieData = new PieData(dataSet);
        pieData.setValueFormatter(new PercentFormatter(pieChart));

        pieChart.setData(pieData);
        pieChart.getDescription().setEnabled(false);
        pieChart.setHoleRadius(60f);
        pieChart.setTransparentCircleRadius(65f);
        pieChart.setCenterText("100\nTotal Cases");
        pieChart.setCenterTextSize(18f);
        pieChart.setCenterTextColor(Color.parseColor("#333333"));
        pieChart.setDrawEntryLabels(false);
        pieChart.setUsePercentValues(true);
        pieChart.setRotationEnabled(true);
        pieChart.setHighlightPerTapEnabled(true);

        // Legend configuration
        Legend legend = pieChart.getLegend();
        legend.setVerticalAlignment(Legend.LegendVerticalAlignment.CENTER);
        legend.setHorizontalAlignment(Legend.LegendHorizontalAlignment.RIGHT);
        legend.setOrientation(Legend.LegendOrientation.VERTICAL);
        legend.setDrawInside(false);
        legend.setForm(Legend.LegendForm.CIRCLE);
        legend.setFormSize(10f);
        legend.setTextSize(12f);
        legend.setXEntrySpace(5f);
        legend.setYEntrySpace(5f);

        pieChart.animateY(1000);
        pieChart.invalidate();
    }

    /**
     * Setup line chart with real disease trend data
     */
    private void setupLineChartWithData(Map<String, List<Entry>> trendData) {
        if (trendData == null || trendData.isEmpty()) {
            setupLineChart(); // Fallback to sample
            return;
        }

        List<LineDataSet> dataSets = new ArrayList<>();

        // Disease colors
        Map<String, Integer> diseaseColors = new HashMap<>();
        diseaseColors.put("Brown Spot", Color.parseColor("#3CB794"));
        diseaseColors.put("Bacterial Leaf Blight", Color.parseColor("#2A6F7F"));
        diseaseColors.put("Sheath Blight", Color.parseColor("#F7A36B"));
        diseaseColors.put("Tungro", Color.parseColor("#F4D35E"));
        diseaseColors.put("Leaf Blast", Color.parseColor("#F2765D"));

        // Create dataset for each disease
        for (Map.Entry<String, List<Entry>> entry : trendData.entrySet()) {
            String diseaseName = entry.getKey();
            List<Entry> entries = entry.getValue();

            if (entries != null && !entries.isEmpty()) {
                LineDataSet dataSet = new LineDataSet(entries, diseaseName);
                Integer color = diseaseColors.get(diseaseName);
                if (color != null) {
                    dataSet.setColor(color);
                }
                dataSet.setLineWidth(2f);
                dataSet.setDrawCircles(false);
                dataSet.setDrawValues(false);
                dataSet.setMode(LineDataSet.Mode.CUBIC_BEZIER);
                dataSet.setCubicIntensity(0.2f);

                dataSets.add(dataSet);
            }
        }

        if (dataSets.isEmpty()) {
            setupLineChart(); // Fallback to sample
            return;
        }

        LineData lineData = new LineData(dataSets.toArray(new LineDataSet[0]));
        lineChart.setData(lineData);

        // Customize chart appearance
        lineChart.getDescription().setEnabled(false);
        lineChart.setDrawGridBackground(false);
        lineChart.setTouchEnabled(true);
        lineChart.setDragEnabled(true);
        lineChart.setScaleEnabled(false);
        lineChart.setPinchZoom(false);

        // X-Axis configuration
        XAxis xAxis = lineChart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setGranularity(1f);
        xAxis.setTextSize(10f);
        xAxis.setLabelCount(12); // Force all 12 labels to show
        xAxis.setAxisMinimum(0f); // Start from 0
        xAxis.setAxisMaximum(11f); // End at 11 (for 12 months: 0-11)
        xAxis.setValueFormatter(new IndexAxisValueFormatter(
                new String[]{"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"}
        ));

        // Y-Axis configuration
        lineChart.getAxisLeft().setDrawGridLines(true);
        lineChart.getAxisLeft().setTextSize(10f);
        lineChart.getAxisLeft().setAxisMinimum(0f);
        lineChart.getAxisRight().setEnabled(false);

        // Legend configuration
        Legend legend = lineChart.getLegend();
        legend.setVerticalAlignment(Legend.LegendVerticalAlignment.BOTTOM);
        legend.setHorizontalAlignment(Legend.LegendHorizontalAlignment.CENTER);
        legend.setOrientation(Legend.LegendOrientation.HORIZONTAL);
        legend.setDrawInside(false);
        legend.setForm(Legend.LegendForm.CIRCLE);
        legend.setFormSize(8f);
        legend.setTextSize(9f);
        legend.setWordWrapEnabled(true);
        legend.setXEntrySpace(7f);
        legend.setYEntrySpace(5f);

        lineChart.animateX(1000);
        lineChart.invalidate();
    }

    private void setupLineChart() {
        // Create datasets for multiple diseases
        ArrayList<Entry> brownSpotEntries = new ArrayList<>();
        ArrayList<Entry> bacterialEntries = new ArrayList<>();
        ArrayList<Entry> sheathEntries = new ArrayList<>();
        ArrayList<Entry> tungroEntries = new ArrayList<>();
        ArrayList<Entry> riceBlastEntries = new ArrayList<>();

        // Sample trend data for 12 months - aligned with current month (October = index 9)
        // Data represents: Jan(0), Feb(1), Mar(2), Apr(3), May(4), Jun(5), Jul(6), Aug(7), Sep(😎, Oct(9), Nov(10), Dec(11)
        for (int i = 0; i < 12; i++) {
            brownSpotEntries.add(new Entry(i, 25 + (float)(Math.random() * 10)));
            bacterialEntries.add(new Entry(i, 20 + (float)(Math.random() * 8)));
            sheathEntries.add(new Entry(i, 15 + (float)(Math.random() * 6)));
            tungroEntries.add(new Entry(i, 10 + (float)(Math.random() * 5)));
            riceBlastEntries.add(new Entry(i, 8 + (float)(Math.random() * 4)));
        }

        LineDataSet set1 = new LineDataSet(brownSpotEntries, "Brown Spot");
        set1.setColor(Color.parseColor("#3CB794"));
        set1.setLineWidth(2f);
        set1.setDrawCircles(false);
        set1.setDrawValues(false);
        set1.setMode(LineDataSet.Mode.CUBIC_BEZIER);
        set1.setCubicIntensity(0.2f);

        LineDataSet set2 = new LineDataSet(bacterialEntries, "Bacterial Leaf Blight");
        set2.setColor(Color.parseColor("#2A6F7F"));
        set2.setLineWidth(2f);
        set2.setDrawCircles(false);
        set2.setDrawValues(false);
        set2.setMode(LineDataSet.Mode.CUBIC_BEZIER);
        set2.setCubicIntensity(0.2f);

        LineDataSet set3 = new LineDataSet(sheathEntries, "Sheath Blight");
        set3.setColor(Color.parseColor("#F7A36B"));
        set3.setLineWidth(2f);
        set3.setDrawCircles(false);
        set3.setDrawValues(false);
        set3.setMode(LineDataSet.Mode.CUBIC_BEZIER);
        set3.setCubicIntensity(0.2f);

        LineDataSet set4 = new LineDataSet(tungroEntries, "Tungro");
        set4.setColor(Color.parseColor("#F4D35E"));
        set4.setLineWidth(2f);
        set4.setDrawCircles(false);
        set4.setDrawValues(false);
        set4.setMode(LineDataSet.Mode.CUBIC_BEZIER);
        set4.setCubicIntensity(0.2f);

        LineDataSet set5 = new LineDataSet(riceBlastEntries, "Rice Blast");
        set5.setColor(Color.parseColor("#F2765D"));
        set5.setLineWidth(2f);
        set5.setDrawCircles(false);
        set5.setDrawValues(false);
        set5.setMode(LineDataSet.Mode.CUBIC_BEZIER);
        set5.setCubicIntensity(0.2f);

        LineData lineData = new LineData(set1, set2, set3, set4, set5);
        lineChart.setData(lineData);

        // Customize chart appearance
        lineChart.getDescription().setEnabled(false);
        lineChart.setDrawGridBackground(false);
        lineChart.setTouchEnabled(true);
        lineChart.setDragEnabled(true);
        lineChart.setScaleEnabled(false);
        lineChart.setPinchZoom(false);

        // X-Axis configuration
        XAxis xAxis = lineChart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setGranularity(1f);
        xAxis.setTextSize(10f);
        xAxis.setLabelCount(12); // Force all 12 labels to show
        xAxis.setAxisMinimum(0f); // Start from 0
        xAxis.setAxisMaximum(11f); // End at 11 (for 12 months: 0-11)
        xAxis.setValueFormatter(new IndexAxisValueFormatter(
                new String[]{"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"}
        ));

        // Y-Axis configuration
        lineChart.getAxisLeft().setDrawGridLines(true);
        lineChart.getAxisLeft().setTextSize(10f);
        lineChart.getAxisRight().setEnabled(false);

        // Legend disabled (diseases shown in list below)
        Legend legend = lineChart.getLegend();
        legend.setEnabled(false);

        lineChart.animateX(1000);
        lineChart.invalidate();
    }

    private void setupCommonDiseasesSample() {
        String[][] diseases = {
                {"Rice Blast", "19%", "#F2765D"},
                {"Sheath Blight", "39%", "#F7A36B"},
                {"Tungro", "28%", "#F4D35E"},
                {"Brown Spot", "74%", "#3CB794"},
                {"Bacterial Leaf Blight", "52%", "#2A6F7F"}
        };

        for (String[] disease : diseases) {
            View diseaseView = createDiseaseItem(disease[0], disease[1], Color.parseColor(disease[2]));
            diseaseContainer.addView(diseaseView);
        }
    }

    private View createDiseaseItem(String name, String percentage, int color) {
        View view = LayoutInflater.from(this).inflate(R.layout.activity_item_diseases, diseaseContainer, false);

        View indicator = view.findViewById(R.id.diseaseIndicator);
        TextView tvName = view.findViewById(R.id.tvDiseaseName);
        TextView tvPercentage = view.findViewById(R.id.tvDiseasePercentage);
        ProgressBar progressBar = view.findViewById(R.id.diseaseProgressBar);

        // Color the rounded-square indicator without replacing its drawable
        Drawable indicatorBg = indicator.getBackground();
        if (indicatorBg instanceof GradientDrawable) {
            ((GradientDrawable) indicatorBg.mutate()).setColor(color);
        } else {
            indicator.setBackgroundColor(color);
        }
        tvName.setText(name);
        tvPercentage.setText(percentage);
        tvPercentage.setTextColor(color);

        // IMPORTANT: Set max first, then progress
        progressBar.setMax(100);
        progressBar.setProgress(Integer.parseInt(percentage.replace("%", "")));

        // Tint only the progress layer so the gray track remains visible
        try {
            progressBar.setProgressTintList(ColorStateList.valueOf(color));
            progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#E6E9EE")));
        } catch (Throwable ignored) {
            // Fallback for very old APIs: color just the progress layer inside the LayerDrawable
            Drawable d = progressBar.getProgressDrawable();
            if (d instanceof LayerDrawable) {
                LayerDrawable ld = (LayerDrawable) d.mutate();
                Drawable progressLayer = ld.findDrawableByLayerId(android.R.id.progress);
                if (progressLayer != null) {
                    progressLayer.setTint(color);
                }
            }
        }

        return view;
    }

    private void setupHighRiskAreasSample() {
        String[][] areas = {
                {"Ayaas", "95%"},
                {"Baguio", "89%"},
                {"Lalo", "76%"}
        };

        for (String[] area : areas) {
            View areaView = createRiskAreaItem(area[0], area[1]);
            riskAreasContainer.addView(areaView);
        }
    }

    private View createRiskAreaItem(String name, String percentage) {
        View view = LayoutInflater.from(this).inflate(R.layout.activity_item_risk_area, riskAreasContainer, false);

        View indicator = view.findViewById(R.id.riskIndicator);
        TextView tvName = view.findViewById(R.id.tvAreaName);
        TextView tvPercentage = view.findViewById(R.id.tvAreaPercentage);
        ProgressBar progressBar = view.findViewById(R.id.areaProgressBar);

        // Color the rounded-square indicator without replacing its drawable
        int colorIndicator = Color.parseColor("#F2765D");
        Drawable riskBg = indicator.getBackground();
        if (riskBg instanceof GradientDrawable) {
            ((GradientDrawable) riskBg.mutate()).setColor(colorIndicator);
        } else {
            indicator.setBackgroundColor(colorIndicator);
        }
        tvName.setText(name);
        tvPercentage.setText(percentage);
        tvPercentage.setTextColor(Color.parseColor("#F2765D"));

        // IMPORTANT: Set max first, then progress
        progressBar.setMax(100);
        progressBar.setProgress(Integer.parseInt(percentage.replace("%", "")));

        // Tint only the progress layer so the gray track remains visible
        int color = Color.parseColor("#F2765D");
        try {
            progressBar.setProgressTintList(ColorStateList.valueOf(color));
            progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#E6E9EE")));
        } catch (Throwable ignored) {
            Drawable d = progressBar.getProgressDrawable();
            if (d instanceof LayerDrawable) {
                LayerDrawable ld = (LayerDrawable) d.mutate();
                Drawable progressLayer = ld.findDrawableByLayerId(android.R.id.progress);
                if (progressLayer != null) {
                    progressLayer.setTint(color);
                }
            }
        }

        return view;
    }
}