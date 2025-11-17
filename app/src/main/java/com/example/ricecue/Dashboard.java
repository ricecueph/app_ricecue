package com.example.ricecue;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.List;

public class Dashboard extends AppCompatActivity {

    private static final String TAG = "Dashboard";

    private LinearLayout navHome, navHistory, navContact, navProfile;
    private CardView cameraButton;
    private ImageButton treatmentButton, reportsButton, infoButton, userManualButton;
    private ImageButton currentSelectedButton = null;
    private TextView viewAllText;

    // Firebase and Announcements
    private FirebaseFirestore db;
    private LinearLayout announcementContainer;
    private List<Announcement> announcementsList = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
//        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_dashboard);

        // Set status bar color to match layout background and use dark icons for contrast
        android.view.Window window = getWindow();
        window.setStatusBarColor(android.graphics.Color.parseColor("#F9FBFB"));
        WindowInsetsControllerCompat controller = new WindowInsetsControllerCompat(window, window.getDecorView());
        controller.setAppearanceLightStatusBars(true);

        View mainView = findViewById(R.id.main);
        ViewCompat.setOnApplyWindowInsetsListener(mainView, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());

            // Apply system bars padding (status bar, navigation bar)
            v.setPadding(
                    systemBars.left,
                    systemBars.top,
                    systemBars.right,
                    Math.max(systemBars.bottom, ime.bottom)
            );

            return WindowInsetsCompat.CONSUMED;
        });


        // Initialize Firebase
        db = FirebaseFirestore.getInstance();

        initializeViews();
        setupNavigationListeners();
        setupButtonListeners();
        highlightCurrentPage();

        // Load announcements from Firebase
        loadAnnouncementsFromFirebase();
    }

    private void initializeViews() {
        navHome = findViewById(R.id.nav_home);
        navHistory = findViewById(R.id.nav_history);
        navContact = findViewById(R.id.nav_contact);
        navProfile = findViewById(R.id.nav_profile);
        cameraButton = findViewById(R.id.camera_button);

        // Initialize dashboard buttons
        treatmentButton = findViewById(R.id.icon_treatment);
        reportsButton = findViewById(R.id.icon_reports);
        infoButton = findViewById(R.id.icon_info);
        userManualButton = findViewById(R.id.icon_usermanual);

        // Initialize View All text
        viewAllText = findViewById(R.id.ViewAll);

        // Initialize announcement container
        announcementContainer = findViewById(R.id.announcementContainer);
    }

    private void setupNavigationListeners() {
        navHome.setOnClickListener(v -> {
            // Already on Dashboard
        });

        navHistory.setOnClickListener(v -> {
            Intent intent = new Intent(Dashboard.this, Nav_History.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        navContact.setOnClickListener(v -> {
            Intent intent = new Intent(Dashboard.this, Nav_Contact.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        navProfile.setOnClickListener(v -> {
            Intent intent = new Intent(Dashboard.this, Nav_Profile.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        cameraButton.setOnClickListener(v -> {
            Intent intent = new Intent(Dashboard.this, Nav_Camera.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        // View All Announcements click listener
        viewAllText.setOnClickListener(v -> {
            Intent intent = new Intent(Dashboard.this, Announcements.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        setupHoverEffects();
    }

    private void setupButtonListeners() {
        // Reports button click listener
        reportsButton.setOnClickListener(v -> {
            selectButton(reportsButton);
            Intent intent = new Intent(Dashboard.this, Dashb_Reports.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        // Treatment button click listener
        treatmentButton.setOnClickListener(v -> {
            selectButton(treatmentButton);
            Intent intent = new Intent(Dashboard.this, Dashb_Treatment.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        // Info button click listener
        infoButton.setOnClickListener(v -> {
            selectButton(infoButton);
            Intent intent = new Intent(Dashboard.this, Dashb_Infographics.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        // User Manual button click listener
        userManualButton.setOnClickListener(v -> {
            selectButton(userManualButton);
            Intent intent = new Intent(Dashboard.this, Dashb_UserManual.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });
    }

    private void selectButton(ImageButton selectedButton) {
        // Deselect previous button
        if (currentSelectedButton != null) {
            currentSelectedButton.setSelected(false);
        }

        // Select new button
        selectedButton.setSelected(true);
        currentSelectedButton = selectedButton;

        // Optional: Add visual feedback with brief animation
        selectedButton.animate()
                .scaleX(0.95f)
                .scaleY(0.95f)
                .setDuration(100)
                .withEndAction(() -> {
                    selectedButton.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(100)
                            .start();
                })
                .start();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupHoverEffects() {
        setupHoverEffect(navHome);
        setupHoverEffect(navHistory);
        setupHoverEffect(navContact);
        setupHoverEffect(navProfile);

        cameraButton.setOnTouchListener((v, event) -> {
            CardView card = (CardView) v;
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    card.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100).start();
                    card.setCardElevation(12f);
                    return false;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    card.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                    card.setCardElevation(6f);
                    return false;
            }
            return false;
        });

        // Add hover effects for all dashboard buttons
        setupImageButtonHoverEffect(treatmentButton);
        setupImageButtonHoverEffect(reportsButton);
        setupImageButtonHoverEffect(infoButton);
        setupImageButtonHoverEffect(userManualButton);

        // Add hover effect for View All text
        setupTextViewHoverEffect(viewAllText);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupImageButtonHoverEffect(ImageButton button) {
        button.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    // Only apply hover effect if button is not selected
                    if (!v.isSelected()) {
                        v.animate().scaleX(0.98f).scaleY(0.98f).setDuration(50).start();
                        v.setAlpha(0.9f);
                    }
                    return false;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    // Reset hover effect if button is not selected
                    if (!v.isSelected()) {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(50).start();
                        v.setAlpha(1f);
                    }
                    return false;
            }
            return false;
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupTextViewHoverEffect(TextView textView) {
        final int originalColor = textView.getCurrentTextColor();

        textView.setOnTouchListener((v, event) -> {
            TextView tv = (TextView) v;
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    // Scale down effect
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100).start();
                    // Change opacity and color on press
                    tv.setAlpha(0.7f);
                    tv.setTextColor(Color.parseColor("#136232")); // Darker green shade
                    return false;
                case MotionEvent.ACTION_UP:
                    // Scale back with slight bounce
                    v.animate()
                            .scaleX(1.05f)
                            .scaleY(1.05f)
                            .setDuration(100)
                            .withEndAction(() -> {
                                v.animate()
                                        .scaleX(1f)
                                        .scaleY(1f)
                                        .setDuration(100)
                                        .start();
                            })
                            .start();
                    // Restore original appearance
                    tv.setAlpha(1f);
                    tv.setTextColor(originalColor);
                    return false;
                case MotionEvent.ACTION_CANCEL:
                    // Reset to original state
                    v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                    tv.setAlpha(1f);
                    tv.setTextColor(originalColor);
                    return false;
            }
            return false;
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupHoverEffect(LinearLayout navItem) {
        navItem.setOnTouchListener((v, event) -> {
            ImageView icon = (ImageView) ((LinearLayout) v).getChildAt(0);
            TextView text = (TextView) ((LinearLayout) v).getChildAt(1);

            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100).start();
                    v.setElevation(8f);
                    return false;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (v.getId() == R.id.nav_home) {
                        text.setTextColor(Color.parseColor("#E1EFD8"));
                        icon.setColorFilter(Color.parseColor("#E1EFD8"));
                    } else {
                        text.setTextColor(Color.parseColor("#151F28"));
                        icon.setColorFilter(Color.parseColor("#151F28"));
                    }
                    v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                    v.setElevation(0f);
                    return false;
            }
            return false;
        });
    }

    private void highlightCurrentPage() {
        ImageView homeIcon = (ImageView) navHome.getChildAt(0);
        TextView homeText = (TextView) navHome.getChildAt(1);

        homeText.setTextColor(Color.parseColor("#E1EFD8"));
        homeIcon.setColorFilter(Color.parseColor("#E1EFD8"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        highlightCurrentPage();

        // Reset all dashboard button selections when returning to dashboard
        if (currentSelectedButton != null) {
            currentSelectedButton.setSelected(false);
            currentSelectedButton = null;
        }

        // Reload announcements when returning to dashboard
        loadAnnouncementsFromFirebase();
    }

    /**
     * Load announcements from Firebase Firestore
     */
    private void loadAnnouncementsFromFirebase() {
        Log.d(TAG, "Loading announcements from Firebase...");

        // Try to load with ordering, fallback to unordered if it fails
        db.collection("announcements")
                .orderBy("timestamp", Query.Direction.DESCENDING) // Most recent first
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    announcementsList.clear();

                    if (queryDocumentSnapshots.isEmpty()) {
                        Log.w(TAG, "No announcements found in Firebase");
                        return;
                    }

                    for (QueryDocumentSnapshot document : queryDocumentSnapshots) {
                        try {
                            String title = document.getString("title");
                            String content = document.getString("content");
                            String imageUrl = document.getString("imageUrl");
                            Object timestampObj = document.get("timestamp");

                            // Validate required fields
                            if (title == null || title.isEmpty()) {
                                Log.w(TAG, "Skipping announcement with missing title");
                                continue;
                            }

                            long timestamp = 0;
                            if (timestampObj instanceof Long) {
                                timestamp = (Long) timestampObj;
                            } else if (timestampObj instanceof com.google.firebase.Timestamp) {
                                timestamp = ((com.google.firebase.Timestamp) timestampObj).toDate().getTime();
                            }

                            // Use empty string if content is null
                            if (content == null) content = "";
                            if (imageUrl == null) imageUrl = "";

                            Announcement announcement = new Announcement(title, content, imageUrl, timestamp);
                            announcementsList.add(announcement);

                            Log.d(TAG, "Loaded announcement: " + title);

                        } catch (Exception e) {
                            Log.e(TAG, "Error parsing announcement document: " + e.getMessage(), e);
                        }
                    }

                    // Display announcements in horizontal scroll
                    displayAnnouncementsInDashboard();

                    Log.d(TAG, "✅ Successfully loaded " + announcementsList.size() + " announcements");
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "❌ Failed to load announcements with ordering: " + e.getMessage(), e);

                    // Try without ordering as fallback
                    Log.d(TAG, "Attempting to load announcements without ordering...");
                    db.collection("announcements")
                            .get()
                            .addOnSuccessListener(queryDocumentSnapshots -> {
                                announcementsList.clear();

                                if (queryDocumentSnapshots.isEmpty()) {
                                    Log.w(TAG, "No announcements found in Firebase");
                                    return;
                                }

                                for (QueryDocumentSnapshot document : queryDocumentSnapshots) {
                                    try {
                                        String title = document.getString("title");
                                        String content = document.getString("content");
                                        String imageUrl = document.getString("imageUrl");
                                        Object timestampObj = document.get("timestamp");

                                        if (title == null || title.isEmpty()) {
                                            Log.w(TAG, "Skipping announcement with missing title");
                                            continue;
                                        }

                                        long timestamp = 0;
                                        if (timestampObj instanceof Long) {
                                            timestamp = (Long) timestampObj;
                                        } else if (timestampObj instanceof com.google.firebase.Timestamp) {
                                            timestamp = ((com.google.firebase.Timestamp) timestampObj).toDate().getTime();
                                        }

                                        if (content == null) content = "";
                                        if (imageUrl == null) imageUrl = "";

                                        Announcement announcement = new Announcement(title, content, imageUrl, timestamp);
                                        announcementsList.add(announcement);

                                        Log.d(TAG, "Loaded announcement: " + title);
                                    } catch (Exception ex) {
                                        Log.e(TAG, "Error parsing announcement: " + ex.getMessage(), ex);
                                    }
                                }

                                displayAnnouncementsInDashboard();
                                Log.d(TAG, "✅ Successfully loaded " + announcementsList.size() + " announcements (unordered)");
                            })
                            .addOnFailureListener(ex -> {
                                Log.e(TAG, "❌ Failed to load announcements even without ordering", ex);
                                Toast.makeText(Dashboard.this, "Unable to load announcements", Toast.LENGTH_SHORT).show();
                            });
                });
    }

    /**
     * Display announcements in the horizontal scroll view
     */
    private void displayAnnouncementsInDashboard() {
        if (announcementContainer == null) {
            Log.e(TAG, "Announcement container is null");
            return;
        }

        // Run on UI thread to ensure we're on the main thread
        runOnUiThread(() -> {
            try {
                // Clear existing hardcoded cards
                announcementContainer.removeAllViews();

                if (announcementsList.isEmpty()) {
                    Log.w(TAG, "No announcements to display");
                    // Optionally show a default message or keep empty
                    return;
                }

                // Create a card for each announcement
                for (Announcement announcement : announcementsList) {
                    if (announcement != null) {
                        CardView announcementCard = createAnnouncementCard(announcement);
                        announcementContainer.addView(announcementCard);
                    }
                }

                Log.d(TAG, "✅ Successfully displayed " + announcementsList.size() + " announcement cards");
            } catch (Exception e) {
                Log.e(TAG, "❌ Error displaying announcements", e);
            }
        });
    }

    /**
     * Create an announcement card for the horizontal scroll
     */
    private CardView createAnnouncementCard(Announcement announcement) {
        // Create CardView
        CardView cardView = new CardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                dpToPx(280), // Width: 280dp
                dpToPx(210)  // Height: 210dp
        );
        cardParams.setMargins(0, 0, dpToPx(12), 0); // 12dp margin at the end
        cardView.setLayoutParams(cardParams);
        cardView.setRadius(dpToPx(16));
        cardView.setCardElevation(dpToPx(6));
        cardView.setClickable(true);

        // Set ripple effect (foreground) properly
        try {
            int[] attrs = new int[]{android.R.attr.selectableItemBackground};
            android.content.res.TypedArray ta = obtainStyledAttributes(attrs);
            android.graphics.drawable.Drawable drawable = ta.getDrawable(0);
            ta.recycle();
            if (drawable != null) {
                cardView.setForeground(drawable);
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not set foreground ripple effect");
        }

        // Create ImageView for the announcement image
        ImageView imageView = new ImageView(this);
        imageView.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
        ));
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);

        // Load image with Glide
        if (announcement.imageUrl != null && !announcement.imageUrl.isEmpty()) {
            try {
                Glide.with(this)
                        .load(announcement.imageUrl)
                        .placeholder(R.drawable.article1) // Default placeholder
                        .error(R.drawable.article1) // Error fallback
                        .diskCacheStrategy(DiskCacheStrategy.ALL)
                        .into(imageView);
            } catch (Exception e) {
                Log.e(TAG, "Error loading image with Glide", e);
                imageView.setImageResource(R.drawable.article1); // Fallback to default
            }
        } else {
            imageView.setImageResource(R.drawable.article1); // Default image
        }

        cardView.addView(imageView);

        // Add click listener to open Announcements activity
        cardView.setOnClickListener(v -> {
            Intent intent = new Intent(Dashboard.this, Announcements.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        // Add touch effect
        setupCardTouchEffect(cardView);

        return cardView;
    }

    /**
     * Add touch effect to announcement cards
     */
    @SuppressLint("ClickableViewAccessibility")
    private void setupCardTouchEffect(CardView card) {
        card.setOnTouchListener((v, event) -> {
            CardView cardView = (CardView) v;
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    cardView.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100).start();
                    cardView.setCardElevation(dpToPx(12));
                    return false;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    cardView.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                    cardView.setCardElevation(dpToPx(6));
                    return false;
            }
            return false;
        });
    }

    /**
     * Convert dp to pixels
     */
    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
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