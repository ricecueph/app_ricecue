package com.example.ricecue;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import com.bumptech.glide.Glide;

public class Nav_Profile extends AppCompatActivity {

    private static final String TAG = "Nav_Profile";

    private LinearLayout navHome, navHistory, navContact, navProfile;
    private LinearLayout menuEditProfile, menuAboutApp, menuTerms, menuLogout;
    private CardView cameraButton;

    // User info views
    private ImageView profileImageView;
    private TextView userNameTextView;
    private TextView mobileNumberTextView;

    // Firebase and SharedPreferences
    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private SharedPreferences sharedPreferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
//        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_nav_profile);

        // Set status bar color to match layout background and use dark icons for contrast
        android.view.Window window = getWindow();
        window.setStatusBarColor(android.graphics.Color.parseColor("#E1EFD8"));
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

        // Initialize Firebase and SharedPreferences
        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        sharedPreferences = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);

        // Initialize navigation elements
        initializeViews();

        // Load and display user profile data
        loadUserProfile();

        // Set up navigation listeners
        setupNavigationListeners();

        // Set up menu listeners
        setupMenuListeners();

        // ✅ Set up logout listener
        setupLogoutListener();

        // Set current page highlight (Profile is active)
        highlightCurrentPage();
    }

    private void initializeViews() {
        navHome = findViewById(R.id.nav_home);
        navHistory = findViewById(R.id.nav_history);
        navContact = findViewById(R.id.nav_contact);
        navProfile = findViewById(R.id.nav_profile);
        cameraButton = findViewById(R.id.camera_button);

        // User info views
        profileImageView = findViewById(R.id.profile_image);
        userNameTextView = findViewById(R.id.userName);
        mobileNumberTextView = findViewById(R.id.mobilenumber);

        // Menu items
        menuEditProfile = findViewById(R.id.menu_edit_profile);
        menuAboutApp = findViewById(R.id.menu_about_app);
        menuTerms = findViewById(R.id.menu_terms);
        menuLogout = findViewById(R.id.menu_logout);
    }

    private void setupNavigationListeners() {
        // Home navigation
        navHome.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_Profile.this, Dashboard.class);
            startActivity(intent);
            overridePendingTransition(0, 0); // No animation for smooth tab switching
        });

        // History navigation
        navHistory.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_Profile.this, Nav_History.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        // Contact navigation
        navContact.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_Profile.this, Nav_Contact.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        // Profile navigation (current page - optional refresh)
        navProfile.setOnClickListener(v -> {
            // Already on profile page, you can add refresh logic here if needed
        });

        // Camera navigation
        cameraButton.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_Profile.this, Nav_Camera.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        // Add hover effects
        setupHoverEffects();
    }

    // Update the setupMenuListeners() method in Nav_Profile.java

    private void setupMenuListeners() {
        // Edit Profile navigation
        menuEditProfile.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_Profile.this, Edit_Profile.class);
            startActivity(intent);
        });

        // About App navigation
        menuAboutApp.setOnClickListener(v -> {
            // TODO: Navigate to About App activity
            Intent intent = new Intent(Nav_Profile.this, About_App.class);
            startActivity(intent);
        });

        // Terms and Conditions navigation
        menuTerms.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_Profile.this, TermsCondition.class);
            startActivity(intent);
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupHoverEffects() {
        // Home hover effect
        setupHoverEffect(navHome);

        // History hover effect
        setupHoverEffect(navHistory);

        // Contact hover effect
        setupHoverEffect(navContact);

        // Profile hover effect (different since it's active)
        setupHoverEffect(navProfile);

        // Camera button hover effect
        cameraButton.setOnTouchListener((v, event) -> {
            CardView card = (CardView) v; // Cast to CardView

            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    card.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100).start();
                    card.setCardElevation(12f); // Shadow pop effect
                    return false;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    card.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                    card.setCardElevation(6f); // Normal elevation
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
                    // Ripple handled by background
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100).start();
                    v.setElevation(8f); // Add shadow feel
                    return false;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (v.getId() == R.id.nav_profile) {
                        text.setTextColor(Color.parseColor("#E1EFD8"));
                        icon.setColorFilter(Color.parseColor("#E1EFD8"));
                    } else {
                        text.setTextColor(Color.parseColor("#151F28"));
                        icon.setColorFilter(Color.parseColor("#151F28"));
                    }
                    v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                    v.setElevation(0f); // Reset shadow
                    return false;
            }
            return false;
        });
    }

    private void highlightCurrentPage() {
        // Highlight the current page (Profile)
        ImageView profileIcon = (ImageView) navProfile.getChildAt(0);
        TextView profileText = (TextView) navProfile.getChildAt(1);

        profileText.setTextColor(Color.parseColor("#E1EFD8"));
        profileIcon.setColorFilter(Color.parseColor("#E1EFD8"));
    }

    /**
     * ✅ LOGOUT FUNCTIONALITY
     * Shows confirmation dialog, then signs out user and returns to Login screen
     */
    private void setupLogoutListener() {
        if (menuLogout == null) {
            return;
        }
        menuLogout.setOnClickListener(v -> {
            // Show confirmation dialog
            new AlertDialog.Builder(this)
                    .setTitle("Sign Out")
                    .setMessage("Are you sure you want to sign out?")
                    .setPositiveButton("Yes", (dialog, which) -> {
                        performLogout();
                    })
                    .setNegativeButton("Cancel", (dialog, which) -> {
                        dialog.dismiss();
                    })
                    .show();
        });
    }

    /**
     * ✅ PERFORM LOGOUT
     * Clears user session and returns to Login screen
     */
    private void performLogout() {
        // Clear SharedPreferences - mark user as logged out
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putBoolean("isLoggedIn", false);
        editor.remove("userId");
        editor.remove("passcode"); // Clear saved passcode
        editor.commit(); // Use commit() instead of apply() to ensure immediate save

        android.util.Log.d("Nav_Profile", "✅ Logout: isLoggedIn set to false");

        // Sign out from Firebase
        if (mAuth != null) {
            mAuth.signOut();
        }

        // Show logout message
        Toast.makeText(this, "You have been signed out", Toast.LENGTH_SHORT).show();

        // Navigate to Login and clear activity stack
        Intent intent = new Intent(Nav_Profile.this, Login.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    /**
     * ✅ LOAD USER PROFILE DATA
     * Fetches user data from Firestore and displays it
     */
    private void loadUserProfile() {
        // Get user ID from SharedPreferences or FirebaseAuth
        String userId = sharedPreferences.getString("userId", null);

        if (userId == null) {
            FirebaseUser currentUser = mAuth.getCurrentUser();
            if (currentUser != null) {
                userId = currentUser.getUid();
            }
        }

        if (userId == null) {
            Log.e(TAG, "No user ID found. Cannot load profile.");
            userNameTextView.setText("User");
            mobileNumberTextView.setText("Not logged in");
            return;
        }

        Log.d(TAG, "Loading profile for user ID: " + userId);

        // Fetch user data from Firestore
        db.collection("users").document(userId).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists()) {
                        // Get user data
                        String firstName = documentSnapshot.getString("firstName");
                        String middleName = documentSnapshot.getString("middleName");
                        String lastName = documentSnapshot.getString("lastName");
                        String suffix = documentSnapshot.getString("suffix");
                        Object mobileNumberObj = documentSnapshot.get("mobileNumber");
                        String profilePictureUrl = documentSnapshot.getString("profilePictureUrl");

                        // Build full name with proper capitalization
                        StringBuilder fullName = new StringBuilder();
                        if (firstName != null && !firstName.isEmpty()) {
                            fullName.append(toTitleCase(firstName));
                        }
                        if (middleName != null && !middleName.isEmpty()) {
                            // For middle name, use initial with period (e.g., "M.")
                            String middleInitial = middleName.trim();
                            if (middleInitial.length() > 0) {
                                fullName.append(" ").append(Character.toUpperCase(middleInitial.charAt(0))).append(".");
                            }
                        }
                        if (lastName != null && !lastName.isEmpty()) {
                            fullName.append(" ").append(toTitleCase(lastName));
                        }
                        if (suffix != null && !suffix.isEmpty() && !suffix.equals("None")) {
                            fullName.append(" ").append(suffix);
                        }

                        // Format mobile number - ensure it starts with 0
                        String mobileNumberStr = "";
                        if (mobileNumberObj instanceof Long) {
                            mobileNumberStr = String.valueOf((Long) mobileNumberObj);
                        } else if (mobileNumberObj instanceof String) {
                            mobileNumberStr = (String) mobileNumberObj;
                        }

                        // Ensure mobile number starts with 0
                        if (!mobileNumberStr.isEmpty()) {
                            mobileNumberStr = formatMobileNumber(mobileNumberStr);
                        }

                        // Display the data
                        if (fullName.length() > 0) {
                            userNameTextView.setText(fullName.toString());
                        } else {
                            userNameTextView.setText("User");
                        }

                        if (!mobileNumberStr.isEmpty()) {
                            mobileNumberTextView.setText(mobileNumberStr);
                        } else {
                            mobileNumberTextView.setText("No mobile number");
                        }

                        // Load profile picture using Glide
                        if (profilePictureUrl != null && !profilePictureUrl.isEmpty() && profileImageView != null) {
                            Log.d(TAG, "Loading profile picture from URL: " + profilePictureUrl);
                            Glide.with(Nav_Profile.this)
                                    .load(profilePictureUrl)
                                    .circleCrop()
                                    .placeholder(R.drawable.default_profile)
                                    .error(R.drawable.default_profile)
                                    .into(profileImageView);
                        } else {
                            Log.d(TAG, "No profile picture URL found, using default");
                            // Set default profile image if no URL
                            if (profileImageView != null) {
                                profileImageView.setImageResource(R.drawable.default_profile);
                            }
                        }

                        Log.d(TAG, "Profile loaded successfully: " + fullName.toString() + " - " + mobileNumberStr);
                    } else {
                        Log.e(TAG, "User document not found in Firestore");
                        userNameTextView.setText("User");
                        mobileNumberTextView.setText("No data");
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error loading user profile", e);
                    userNameTextView.setText("User");
                    mobileNumberTextView.setText("Error loading data");
                    Toast.makeText(this, "Failed to load profile data", Toast.LENGTH_SHORT).show();
                });
    }

    /**
     * Converts a string to Title Case (first letter of each word capitalized)
     * Example: "cielo mae" → "Cielo Mae"
     */
    private String toTitleCase(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }

        StringBuilder titleCase = new StringBuilder();
        boolean nextTitleCase = true;

        for (char c : text.toCharArray()) {
            if (Character.isSpaceChar(c) || c == '-' || c == '\'') {
                nextTitleCase = true;
                titleCase.append(c);
            } else if (nextTitleCase) {
                titleCase.append(Character.toUpperCase(c));
                nextTitleCase = false;
            } else {
                titleCase.append(Character.toLowerCase(c));
            }
        }

        return titleCase.toString();
    }

    /**
     * Formats mobile number to ensure it starts with 0
     * Examples:
     *   "9171234567" → "09171234567"
     *   "09171234567" → "09171234567" (already correct)
     *   "+639171234567" → "09171234567"
     */
    private String formatMobileNumber(String mobileNumber) {
        if (mobileNumber == null || mobileNumber.isEmpty()) {
            return "";
        }

        // Remove all non-digit characters
        String digitsOnly = mobileNumber.replaceAll("[^0-9]", "");

        // Handle different formats
        if (digitsOnly.startsWith("63") && digitsOnly.length() == 12) {
            // Format: 639171234567 → 09171234567
            return "0" + digitsOnly.substring(2);
        } else if (digitsOnly.startsWith("9") && digitsOnly.length() == 10) {
            // Format: 9171234567 → 09171234567
            return "0" + digitsOnly;
        } else if (digitsOnly.startsWith("09") && digitsOnly.length() == 11) {
            // Format: 09171234567 → 09171234567 (already correct)
            return digitsOnly;
        } else if (digitsOnly.length() == 11 && !digitsOnly.startsWith("0")) {
            // Format: 19171234567 → 09171234567 (assume first digit is wrong)
            return "0" + digitsOnly.substring(1);
        }

        // Return as-is if format is unrecognized
        return digitsOnly.isEmpty() ? mobileNumber : digitsOnly;
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Re-highlight current page when returning to this activity
        highlightCurrentPage();

        // Reload user profile in case it was updated
        loadUserProfile();
    }
}