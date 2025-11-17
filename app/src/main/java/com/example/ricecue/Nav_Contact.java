package com.example.ricecue;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;
import android.view.animation.Transformation;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class Nav_Contact extends AppCompatActivity {

    private static final String TAG = "Nav_Contact";

    private LinearLayout navHome, navHistory, navContact, navProfile;
    private CardView cameraButton;
    private View profileContainer;

    // Firebase
    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private SharedPreferences sharedPreferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
//        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_nav_contact);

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

        // Initialize Firebase
        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        sharedPreferences = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);

        // Initialize navigation elements
        initializeViews();

        // Set up navigation listeners
        setupNavigationListeners();

        // Set current page highlight (Contact is active)
        highlightCurrentPage();

        // Initialize profile container
        setupProfileContainer();

        // Load user's barangay and update contact card
        loadUserBarangayAndUpdateContact();
    }

    private void initializeViews() {
        navHome = findViewById(R.id.nav_home);
        navHistory = findViewById(R.id.nav_history);
        navContact = findViewById(R.id.nav_contact);
        navProfile = findViewById(R.id.nav_profile);
        cameraButton = findViewById(R.id.camera_button);
        profileContainer = findViewById(R.id.profile_container);

        Log.d(TAG, "profileContainer initialized: " + (profileContainer != null));

        if (profileContainer != null) {
            Log.d(TAG, "profileContainer class: " + profileContainer.getClass().getName());
        }
    }

    private void setupNavigationListeners() {
        navHome.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_Contact.this, Dashboard.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        navHistory.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_Contact.this, Nav_History.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        navContact.setOnClickListener(v -> {
            // Already on Contact page – no action or refresh
        });

        navProfile.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_Contact.this, Nav_Profile.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        cameraButton.setOnClickListener(v -> {
            Intent intent = new Intent(Nav_Contact.this, Nav_Camera.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        setupHoverEffects();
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
                    if (v.getId() == R.id.nav_contact) {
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
        ImageView contactIcon = (ImageView) navContact.getChildAt(0);
        TextView contactText = (TextView) navContact.getChildAt(1);

        contactText.setTextColor(Color.parseColor("#E1EFD8"));
        contactIcon.setColorFilter(Color.parseColor("#E1EFD8"));
    }

    private void setupProfileContainer() {
        // Set up click listeners for expandable contact items
        setupContactItem(profileContainer, 1);
        setupContactItem(profileContainer, 2);
        setupContactItem(profileContainer, 3);
        setupContactItem(profileContainer, 4);
        setupContactItem(profileContainer, 5);
        setupContactItem(profileContainer, 6);
        setupContactItem(profileContainer, 7);
    }

    // Setup dropdown functionality for contact items
    public void setupContactItem(View parentView, int itemNumber) {
        int contactItemId = getResources().getIdentifier("contact_item_" + itemNumber, "id", getPackageName());
        int detailsId = getResources().getIdentifier("contact_details_" + itemNumber, "id", getPackageName());
        int iconId = getResources().getIdentifier("expand_icon_" + itemNumber, "id", getPackageName());

        CardView contactItem = parentView.findViewById(contactItemId);
        LinearLayout contactDetails = parentView.findViewById(detailsId);
        TextView expandIcon = parentView.findViewById(iconId);

        if (contactItem != null && contactDetails != null && expandIcon != null) {
            contactItem.setOnClickListener(v -> {
                if (contactDetails.getVisibility() == View.GONE) {
                    // Expand
                    expand(contactDetails);
                    expandIcon.setText("−");
                } else {
                    // Collapse
                    collapse(contactDetails);
                    expandIcon.setText("+");
                }
            });
        }
    }

    // Setup dropdown functionality for barangay items
    public void setupBarangayItem(View parentView, int itemNumber) {
        int barangayItemId = getResources().getIdentifier("barangay_item_" + itemNumber, "id", getPackageName());
        int detailsId = getResources().getIdentifier("barangay_details_" + itemNumber, "id", getPackageName());
        int iconId = getResources().getIdentifier("expand_icon_" + itemNumber, "id", getPackageName());

        CardView barangayItem = parentView.findViewById(barangayItemId);
        LinearLayout barangayDetails = parentView.findViewById(detailsId);
        TextView expandIcon = parentView.findViewById(iconId);

        if (barangayItem != null && barangayDetails != null && expandIcon != null) {
            barangayItem.setOnClickListener(v -> {
                if (barangayDetails.getVisibility() == View.GONE) {
                    // Expand
                    expand(barangayDetails);
                    expandIcon.setText("−");
                } else {
                    // Collapse
                    collapse(barangayDetails);
                    expandIcon.setText("+");
                }
            });
        }
    }

    // Expand animation
    private void expand(final View v) {
        v.measure(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        final int targetHeight = v.getMeasuredHeight();

        v.getLayoutParams().height = 0;
        v.setVisibility(View.VISIBLE);

        Animation animation = new Animation() {
            @Override
            protected void applyTransformation(float interpolatedTime, Transformation t) {
                v.getLayoutParams().height = interpolatedTime == 1
                        ? ViewGroup.LayoutParams.WRAP_CONTENT
                        : (int) (targetHeight * interpolatedTime);
                v.requestLayout();
            }

            @Override
            public boolean willChangeBounds() {
                return true;
            }
        };

        animation.setDuration(300);
        v.startAnimation(animation);
    }

    // Collapse animation
    private void collapse(final View v) {
        final int initialHeight = v.getMeasuredHeight();

        Animation animation = new Animation() {
            @Override
            protected void applyTransformation(float interpolatedTime, Transformation t) {
                if (interpolatedTime == 1) {
                    v.setVisibility(View.GONE);
                } else {
                    v.getLayoutParams().height = initialHeight - (int) (initialHeight * interpolatedTime);
                    v.requestLayout();
                }
            }

            @Override
            public boolean willChangeBounds() {
                return true;
            }
        };

        animation.setDuration(300);
        v.startAnimation(animation);
    }

    @Override
    protected void onResume() {
        super.onResume();
        highlightCurrentPage();
    }

    /**
     * Load user's barangay from Firestore and update contact card
     */
    private void loadUserBarangayAndUpdateContact() {
        Log.d(TAG, "====== loadUserBarangayAndUpdateContact started ======");

        // Get user ID from SharedPreferences or FirebaseAuth
        String userId = sharedPreferences.getString("userId", null);
        Log.d(TAG, "userId from SharedPreferences: " + userId);

        if (userId == null) {
            FirebaseUser currentUser = mAuth.getCurrentUser();
            if (currentUser != null) {
                userId = currentUser.getUid();
                Log.d(TAG, "userId from FirebaseAuth: " + userId);
            }
        }

        if (userId == null) {
            Log.e(TAG, "No user ID found. Cannot load barangay.");
            return;
        }

        Log.d(TAG, "Loading barangay for user ID: " + userId);

        // Fetch user data from Firestore
        db.collection("users").document(userId).get()
                .addOnSuccessListener(documentSnapshot -> {
                    Log.d(TAG, "Firestore query successful");
                    Log.d(TAG, "Document exists: " + documentSnapshot.exists());

                    if (documentSnapshot.exists()) {
                        String barangay = documentSnapshot.getString("barangay");
                        Log.d(TAG, "User barangay retrieved: " + barangay);

                        if (barangay != null && !barangay.isEmpty()) {
                            Log.d(TAG, "Calling updateContactCardWithTechnician with: " + barangay);
                            updateContactCardWithTechnician(barangay);
                        } else {
                            Log.w(TAG, "Barangay is empty or null");
                        }
                    } else {
                        Log.e(TAG, "User document does not exist in Firestore");
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to load user barangay from Firestore", e);
                });
    }

    /**
     * Update the contact card with the appropriate rice technician based on barangay
     */
    private void updateContactCardWithTechnician(String barangay) {
        Log.d(TAG, "updateContactCardWithTechnician called with barangay: " + barangay);

        RiceTechnician technician = getTechnicianForBarangay(barangay);

        if (technician == null) {
            Log.e(TAG, "❌ No technician found for barangay: " + barangay);
            return;
        }

        Log.d(TAG, "✅ Assigned technician: " + technician.name + " (" + technician.phone + ") for barangay: " + barangay);

        // Update the contact card views
        updateContactCardViews(technician, barangay);
    }

    /**
     * Update contact card views with technician information
     */
    private void updateContactCardViews(RiceTechnician technician, String barangay) {
        if (profileContainer == null) {
            Log.e(TAG, "profileContainer is null!");
            return;
        }

        Log.d(TAG, "Updating views with: " + technician.name + ", " + technician.phone + ", Brgy. " + barangay);

        // Make sure we're on the UI thread
        runOnUiThread(() -> {
            TextView nameTextView = profileContainer.findViewById(R.id.name_rice_technician);
            TextView numberTextView = profileContainer.findViewById(R.id.number);
            TextView locationTextView = profileContainer.findViewById(R.id.location);

            Log.d(TAG, "nameTextView found: " + (nameTextView != null));
            Log.d(TAG, "numberTextView found: " + (numberTextView != null));
            Log.d(TAG, "locationTextView found: " + (locationTextView != null));

            if (nameTextView != null) {
                nameTextView.setText(technician.name);
                Log.d(TAG, "Name updated to: " + technician.name);
            } else {
                Log.e(TAG, "nameTextView is null!");
            }

            if (numberTextView != null) {
                numberTextView.setText(technician.phone);
                Log.d(TAG, "Number updated to: " + technician.phone);
            } else {
                Log.e(TAG, "numberTextView is null!");
            }

            if (locationTextView != null) {
                locationTextView.setText("Brgy. " + barangay);
                Log.d(TAG, "Location updated to: Brgy. " + barangay);
            } else {
                Log.e(TAG, "locationTextView is null!");
            }

            // Update profile image
            updateProfileImage(technician.name);

            // Hide the matching contact card from the expandable list
            hideMatchingContactCard(technician.name);
        });
    }

    /**
     * Update the profile image based on the technician's name
     */
    private void updateProfileImage(String technicianName) {
        // Find the profile container's parent (the RelativeLayout in profile_page_1.xml)
        View rootView = findViewById(R.id.profile_container);
        if (rootView == null) {
            Log.e(TAG, "Root view is null!");
            return;
        }

        // The ImageView is actually in the parent of profile_container
        // We need to find it in activity_nav_contact.xml
        View mainContentView = findViewById(R.id.main_content);
        if (mainContentView == null) {
            Log.e(TAG, "Main content view is null!");
            return;
        }

        // Find the profile avatar ImageView
        // It's in a CardView that's a sibling of profile_card_1 in profile_page_1.xml
        ImageView profileImageView = findProfileImageView(rootView.getRootView());

        if (profileImageView == null) {
            Log.e(TAG, "Profile ImageView not found!");
            return;
        }

        int imageResource = getImageResourceForTechnician(technicianName);

        if (imageResource != 0) {
            profileImageView.setImageResource(imageResource);
            Log.d(TAG, "✅ Profile image updated for: " + technicianName);
        } else {
            Log.w(TAG, "No image resource found for: " + technicianName);
        }
    }

    /**
     * Find the profile ImageView in the layout hierarchy
     */
    private ImageView findProfileImageView(View rootView) {
        // The ImageView is inside a CardView in profile_page_1.xml
        // Let's search for it by traversing the view hierarchy
        if (rootView instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup) rootView;
            for (int i = 0; i < viewGroup.getChildCount(); i++) {
                View child = viewGroup.getChildAt(i);

                // Check if this is the ImageView we're looking for
                if (child instanceof ImageView) {
                    // Check if it has the right content description
                    CharSequence desc = child.getContentDescription();
                    if (desc != null && desc.toString().equals("Profile Picture")) {
                        return (ImageView) child;
                    }
                }

                // Recursively search in child ViewGroups
                if (child instanceof ViewGroup) {
                    ImageView found = findProfileImageView(child);
                    if (found != null) {
                        return found;
                    }
                }
            }
        }
        return null;
    }

    /**
     * Get the drawable resource ID for a technician's profile image
     */
    private int getImageResourceForTechnician(String technicianName) {
        switch (technicianName) {
            case "Evangeline R. Daluraya":
                return R.drawable.contact_evangeline;
            case "Gian D. Nanea":
                return R.drawable.contact_gian;
            case "Daniel A. Lavado":
                return R.drawable.contact_daniel;
            case "Herminia V. Ladines":
                return R.drawable.contact_herminia;
            case "Rico Cabriga":
                return R.drawable.contact_rico;
            case "Andrea Monique P. Villa":
                return R.drawable.contact_andrea;
            case "Leovina C. Flores":
                return R.drawable.contact_leovina;
            default:
                Log.w(TAG, "Unknown technician for image: " + technicianName);
                return 0;
        }
    }

    /**
     * Hide the contact card that matches the displayed technician
     */
    private void hideMatchingContactCard(String technicianName) {
        Log.d(TAG, "Hiding contact card for: " + technicianName);

        // Map technician names to their contact item IDs
        int contactItemId = getContactItemIdForTechnician(technicianName);

        if (contactItemId != 0 && profileContainer != null) {
            CardView contactCard = profileContainer.findViewById(contactItemId);
            if (contactCard != null) {
                contactCard.setVisibility(View.GONE);
                Log.d(TAG, "✅ Hidden contact card for: " + technicianName);
            } else {
                Log.w(TAG, "Contact card not found for: " + technicianName);
            }
        }
    }

    /**
     * Get the contact item ID for a specific technician name
     */
    private int getContactItemIdForTechnician(String technicianName) {
        switch (technicianName) {
            case "Evangeline R. Daluraya":
                return R.id.contact_item_1;
            case "Gian D. Nanea":
                return R.id.contact_item_2;
            case "Daniel A. Lavado":
                return R.id.contact_item_3;
            case "Herminia V. Ladines":
            case "Herminia D. Ladines":
                return R.id.contact_item_4;
            case "Rico Cabriga":
                return R.id.contact_item_5;
            case "Andrea Monique P. Villa":
                return R.id.contact_item_6;
            case "Leovina C. Flores":
                return R.id.contact_item_7;
            default:
                Log.w(TAG, "Unknown technician: " + technicianName);
                return 0;
        }
    }

    /**
     * Get the rice technician assigned to a specific barangay
     */
    private RiceTechnician getTechnicianForBarangay(String barangay) {
        Log.d(TAG, "getTechnicianForBarangay called with: " + barangay);

        // Create mapping of barangays to technicians
        Map<String, RiceTechnician> barangayToTechnician = createBarangayTechnicianMapping();
        Log.d(TAG, "Mapping created with " + barangayToTechnician.size() + " entries");

        // Normalize barangay name (remove "Brgy." prefix if present and trim)
        String normalizedBarangay = barangay.replace("Brgy.", "").replace("brgy.", "").trim();
        Log.d(TAG, "Normalized barangay: '" + normalizedBarangay + "'");

        RiceTechnician result = barangayToTechnician.get(normalizedBarangay);
        Log.d(TAG, "Lookup result: " + (result != null ? result.name : "NULL"));

        return result;
    }

    /**
     * Create complete mapping of all barangays to their assigned rice technicians
     */
    private Map<String, RiceTechnician> createBarangayTechnicianMapping() {
        Map<String, RiceTechnician> mapping = new HashMap<>();

        // Evangeline R. Daluraya (09466447985)
        RiceTechnician evangeline = new RiceTechnician(
                "Evangeline R. Daluraya",
                "09466447985"
        );
        mapping.put("Anos", evangeline);
        mapping.put("Gibanga", evangeline);
        mapping.put("Ibabang Bukal", evangeline);
        mapping.put("Bukal Ibaba", evangeline);
        mapping.put("Malaoa", evangeline);
        mapping.put("Tongko", evangeline);
        mapping.put("Potol", evangeline);
        mapping.put("Silangan Domoit", evangeline);
        mapping.put("Domoit Silangan", evangeline);
        mapping.put("Calantas", evangeline);

        // Rico Cabriga (09108024479)
        RiceTechnician rico = new RiceTechnician(
                "Rico Cabriga",
                "09108024479"
        );
        mapping.put("Ayaas", rico);
        mapping.put("Banilad", rico);
        mapping.put("Pook", rico);
        mapping.put("Pandakaki", rico);
        mapping.put("Ibaba Nangka", rico);
        mapping.put("Nangka Ibaba", rico);
        mapping.put("Ibaba Alsam", rico);
        mapping.put("Alsam Ibaba", rico);
        mapping.put("Kanluran Katigan", rico);
        mapping.put("Katigan Kanluran", rico);
        mapping.put("Tamlong", rico);

        // Herminia V. Ladines (09499148384)
        RiceTechnician herminia = new RiceTechnician(
                "Herminia V. Ladines",
                "09499148384"
        );
        mapping.put("Ilayang Palale", herminia);
        mapping.put("Palale Ilaya", herminia);
        mapping.put("Lawigue", herminia);
        mapping.put("Kanluran Palale", herminia);
        mapping.put("Kanlurang Palale", herminia);
        mapping.put("Palale Kanluran", herminia);
        mapping.put("Silangan Palale", herminia);
        mapping.put("Silangang Palale", herminia);
        mapping.put("Palale Silangan", herminia);
        mapping.put("Talolong", herminia);
        mapping.put("Silangan Katigan", herminia);
        mapping.put("Silangang Katigan", herminia);
        mapping.put("Katigan Silangan", herminia);

        // Leovina C. Flores (09398987850)
        RiceTechnician leovina = new RiceTechnician(
                "Leovina C. Flores",
                "09398987850"
        );
        mapping.put("Wakas", leovina);
        mapping.put("Ilayang Nangka", leovina);
        mapping.put("Nangka Ilaya", leovina);
        mapping.put("Alupay", leovina);
        mapping.put("Ibabang Palale", leovina);
        mapping.put("Palale Ibaba", leovina);
        mapping.put("Lakawan", leovina);

        // Andrea Monique P. Villa (09284560690)
        RiceTechnician andrea = new RiceTechnician(
                "Andrea Monique P. Villa",
                "09284560690"
        );
        mapping.put("Baguio", andrea);
        mapping.put("Camaysa", andrea);
        mapping.put("Dapdap", andrea);
        mapping.put("Ilayang Bukal", andrea);
        mapping.put("Bukal Ilaya", andrea);
        mapping.put("Mate", andrea);
        mapping.put("Mateuna", andrea);

        // Gian D. Nanea (09482421225)
        RiceTechnician gian = new RiceTechnician(
                "Gian D. Nanea",
                "09482421225"
        );
        mapping.put("Alitao", gian);
        mapping.put("Ibas", gian);
        mapping.put("Ipilan", gian);
        mapping.put("Lalo", gian);
        mapping.put("Opias", gian);

        // Daniel A. Lavado (09234272219)
        RiceTechnician daniel = new RiceTechnician(
                "Daniel A. Lavado",
                "09234272219"
        );
        mapping.put("Valencia", daniel);
        mapping.put("Masin", daniel);
        mapping.put("Ibaba Ilasan", daniel);
        mapping.put("Ibabang Ilasan", daniel);
        mapping.put("Ilasan Ibaba", daniel);
        mapping.put("Ilayang Ilasan", daniel);
        mapping.put("Ilasan Ilaya", daniel);
        mapping.put("Ilayang Alsam", daniel);
        mapping.put("Alsam Ilaya", daniel);

        return mapping;
    }

    /**
     * Inner class to hold rice technician data
     */
    public static class RiceTechnician {
        public String name;
        public String phone;

        public RiceTechnician(String name, String phone) {
            this.name = name;
            this.phone = phone;
        }
    }
}