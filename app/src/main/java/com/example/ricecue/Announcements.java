package com.example.ricecue;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class Announcements extends AppCompatActivity {

    private static final String TAG = "Announcements";

    private LinearLayout backButton;
    private LinearLayout announcementsContainer;
    private ProgressBar loadingProgress;
    private TextView emptyStateText;

    private FirebaseFirestore db;
    private List<Announcement> announcementsList = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_announcements);

        // Initialize Firebase
        db = FirebaseFirestore.getInstance();

        initializeViews();
        setupListeners();

        // Load announcements from Firebase
        loadAnnouncementsFromFirebase();
    }

    private void initializeViews() {
        backButton = findViewById(R.id.backButton);

        // Find the ScrollView and get the LinearLayout container inside it
        ScrollView scrollView = findViewById(R.id.announcements_scroll);
        if (scrollView != null) {
            announcementsContainer = (LinearLayout) scrollView.getChildAt(0);
        }

        // Create loading indicator if it doesn't exist in XML
        // We'll add it programmatically to the container
    }

    private void setupListeners() {
        // Back button navigation
        backButton.setOnClickListener(v -> {
            finish();
            overridePendingTransition(0, 0);
        });

        // Add hover effect to back button
        setupHoverEffect(backButton);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupHoverEffect(LinearLayout button) {
        button.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100).start();
                    v.setAlpha(0.7f);
                    return false;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                    v.setAlpha(1f);
                    return false;
            }
            return false;
        });
    }

    /**
     * Load announcements from Firebase Firestore
     */
    private void loadAnnouncementsFromFirebase() {
        Log.d(TAG, "Loading announcements from Firebase...");

        // Show loading state
        showLoadingState();

        db.collection("announcements")
                .orderBy("timestamp", Query.Direction.DESCENDING) // Most recent first
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    announcementsList.clear();

                    if (queryDocumentSnapshots.isEmpty()) {
                        Log.w(TAG, "No announcements found in Firebase");
                        showEmptyState();
                        return;
                    }

                    for (QueryDocumentSnapshot document : queryDocumentSnapshots) {
                        try {
                            String title = document.getString("title");
                            String content = document.getString("content");
                            String imageUrl = document.getString("imageUrl");
                            Object timestampObj = document.get("timestamp");

                            long timestamp = 0;
                            if (timestampObj instanceof Long) {
                                timestamp = (Long) timestampObj;
                            } else if (timestampObj instanceof com.google.firebase.Timestamp) {
                                timestamp = ((com.google.firebase.Timestamp) timestampObj).toDate().getTime();
                            }

                            Announcement announcement = new Announcement(title, content, imageUrl, timestamp);
                            announcementsList.add(announcement);

                            Log.d(TAG, "Loaded announcement: " + title);

                        } catch (Exception e) {
                            Log.e(TAG, "Error parsing announcement document", e);
                        }
                    }

                    // Display announcements
                    displayAnnouncements();

                    Log.d(TAG, "✅ Successfully loaded " + announcementsList.size() + " announcements");
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "❌ Failed to load announcements from Firebase", e);
                    Toast.makeText(this, "Failed to load announcements", Toast.LENGTH_SHORT).show();
                    showEmptyState();
                });
    }

    /**
     * Display announcements in the container
     */
    private void displayAnnouncements() {
        if (announcementsContainer == null) {
            Log.e(TAG, "Announcements container is null");
            return;
        }

        // Clear existing views (hardcoded cards)
        announcementsContainer.removeAllViews();

        if (announcementsList.isEmpty()) {
            showEmptyState();
            return;
        }

        // Create a card for each announcement
        for (Announcement announcement : announcementsList) {
            View announcementCard = createAnnouncementCard(announcement);
            announcementsContainer.addView(announcementCard);
        }
    }

    /**
     * Create an announcement card view dynamically
     */
    private View createAnnouncementCard(Announcement announcement) {
        // Inflate or create the card programmatically
        CardView cardView = new CardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.setMargins(0, 0, 0, dpToPx(16));
        cardView.setLayoutParams(cardParams);
        cardView.setRadius(dpToPx(16));
        cardView.setCardElevation(dpToPx(4));
        cardView.setCardBackgroundColor(Color.WHITE);

        // Create vertical LinearLayout for card content
        LinearLayout cardContent = new LinearLayout(this);
        cardContent.setOrientation(LinearLayout.VERTICAL);
        cardContent.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        // Create ImageView for announcement image with fixed height
        ImageView imageView = new ImageView(this);
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dpToPx(300) // Fixed height of 300dp for consistency
        );
        imageView.setLayoutParams(imageParams);
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP); // Crop to fill the space consistently

        // Load image with Glide
        if (announcement.imageUrl != null && !announcement.imageUrl.isEmpty()) {
            Glide.with(this)
                    .load(announcement.imageUrl)
                    .placeholder(R.drawable.announcement1) // Default placeholder
                    .error(R.drawable.announcement1) // Error fallback
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .into(imageView);
        } else {
            imageView.setImageResource(R.drawable.announcement1); // Default image
        }

        cardContent.addView(imageView);

        // Create text content container
        LinearLayout textContainer = new LinearLayout(this);
        textContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        int padding = dpToPx(16);
        textContainer.setPadding(padding, padding, padding, padding);
        textContainer.setLayoutParams(textParams);

        // Title TextView
        TextView titleView = new TextView(this);
        titleView.setText(announcement.title);
        titleView.setTextSize(16);
        titleView.setTextColor(Color.parseColor("#136232"));
        titleView.setTypeface(null, android.graphics.Typeface.BOLD);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                titleView.setTypeface(getResources().getFont(R.font.poppins));
            }
        } catch (Exception e) {
            Log.w(TAG, "Poppins font not found");
        }
        textContainer.addView(titleView);

        // Description TextView
        TextView descView = new TextView(this);
        descView.setText(announcement.content);
        descView.setTextSize(12);
        descView.setTextColor(Color.parseColor("#666666"));
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        descParams.topMargin = dpToPx(4);
        descView.setLayoutParams(descParams);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                descView.setTypeface(getResources().getFont(R.font.poppins));
            }
        } catch (Exception e) {
            Log.w(TAG, "Poppins font not found");
        }
        textContainer.addView(descView);

        // Date container (at the end, aligned to the right)
        LinearLayout dateContainer = new LinearLayout(this);
        dateContainer.setOrientation(LinearLayout.HORIZONTAL);
        dateContainer.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams dateContainerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        dateContainerParams.topMargin = dpToPx(8);
        dateContainerParams.gravity = android.view.Gravity.END; // Align to the right
        dateContainer.setLayoutParams(dateContainerParams);

        // Clock icon
        ImageView clockIcon = new ImageView(this);
        clockIcon.setImageResource(R.drawable.ic_clock);
        LinearLayout.LayoutParams clockParams = new LinearLayout.LayoutParams(
                dpToPx(11), dpToPx(11)
        );
        clockParams.rightMargin = dpToPx(3);
        clockIcon.setLayoutParams(clockParams);
        clockIcon.setColorFilter(Color.parseColor("#999999"));
        dateContainer.addView(clockIcon);

        // Date TextView
        TextView dateView = new TextView(this);
        dateView.setText(formatDate(announcement.timestamp));
        dateView.setTextSize(11);
        dateView.setTextColor(Color.parseColor("#999999"));
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                dateView.setTypeface(getResources().getFont(R.font.poppins));
            }
        } catch (Exception e) {
            Log.w(TAG, "Poppins font not found");
        }
        dateContainer.addView(dateView);

        textContainer.addView(dateContainer);
        cardContent.addView(textContainer);
        cardView.addView(cardContent);

        return cardView;
    }

    /**
     * Format timestamp to readable date
     */
    private String formatDate(long timestamp) {
        if (timestamp == 0) {
            return "Recently";
        }
        SimpleDateFormat sdf = new SimpleDateFormat("MMMM dd, yyyy", Locale.ENGLISH);
        return sdf.format(new Date(timestamp));
    }

    /**
     * Convert dp to pixels
     */
    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }

    /**
     * Show loading state
     */
    private void showLoadingState() {
        if (announcementsContainer != null) {
            announcementsContainer.removeAllViews();

            // Create loading indicator
            ProgressBar progressBar = new ProgressBar(this);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.topMargin = dpToPx(50);
            params.gravity = android.view.Gravity.CENTER_HORIZONTAL;
            progressBar.setLayoutParams(params);

            announcementsContainer.addView(progressBar);
        }
    }

    /**
     * Show empty state when no announcements
     */
    private void showEmptyState() {
        if (announcementsContainer != null) {
            announcementsContainer.removeAllViews();

            TextView emptyText = new TextView(this);
            emptyText.setText("No announcements available");
            emptyText.setTextSize(16);
            emptyText.setTextColor(Color.parseColor("#999999"));
            emptyText.setGravity(android.view.Gravity.CENTER);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.topMargin = dpToPx(50);
            emptyText.setLayoutParams(params);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    emptyText.setTypeface(getResources().getFont(R.font.poppins));
                }
            } catch (Exception e) {
                Log.w(TAG, "Poppins font not found");
            }

            announcementsContainer.addView(emptyText);
        }
    }

    /**
     * Data model for Announcement
     */
    private static class Announcement {
        String title;
        String content;
        String imageUrl;
        long timestamp;

        Announcement(String title, String content, String imageUrl, long timestamp) {
            this.title = title;
            this.content = content;
            this.imageUrl = imageUrl;
            this.timestamp = timestamp;
        }
    }
}