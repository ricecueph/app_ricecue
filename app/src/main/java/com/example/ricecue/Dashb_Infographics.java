package com.example.ricecue;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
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

import java.util.ArrayList;
import java.util.List;

public class Dashb_Infographics extends AppCompatActivity {

    private LinearLayout navHome, navHistory, navContact, navProfile;
    private CardView cameraButton;
    private EditText searchEditText;

    // Data structures for search functionality
    private List<SearchableItem> allItems;
    private List<SearchableItem> filteredItems;

    // Card references for filtering
    private CardView brownSpotCard, sheathBlightCard, tungroCard, bacterialLeafBlightCard, leafBlastCard;
    private CardView whiteStemBorerCard, riceBlackBugCard, yellowStemBorerCard, brownPlanthopperCard, whitebackPlanthopperCard, riceBugCard;

    // Section headers for showing/hiding
    private TextView diseasesHeader, insectsHeader;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
//        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_dashb_infographics);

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

        // Initialize data structures
        initializeData();

        // Initialize views
        initializeViews();

        // Back button
        LinearLayout backButton = findViewById(R.id.backButton);
        backButton.setOnClickListener(v -> finish());

        // Setup search functionality
        setupSearchFunctionality();

        // Setup click listeners for all cards
        setupCardClickListeners();

        // Set up navigation listeners
        setupNavigationListeners();
    }

    /**
     * Data class for searchable items
     */
    private static class SearchableItem {
        String name;
        String type; // "disease" or "insect"
        int cardId;
        String[] keywords; // Additional search keywords

        SearchableItem(String name, String type, int cardId, String[] keywords) {
            this.name = name;
            this.type = type;
            this.cardId = cardId;
            this.keywords = keywords;
        }
    }

    private void initializeData() {
        allItems = new ArrayList<>();
        filteredItems = new ArrayList<>();

        // Initialize diseases with additional keywords for better search
        allItems.add(new SearchableItem("Brown Spot", "disease", R.id.brownSpotCard,
                new String[]{"brown", "spot", "fungal", "helminthosporium"}));
        allItems.add(new SearchableItem("Sheath Blight", "disease", R.id.sheathBlightCard,
                new String[]{"sheath", "blight", "rhizoctonia", "fungal"}));
        allItems.add(new SearchableItem("Tungro", "disease", R.id.tungroCard,
                new String[]{"tungro", "virus", "viral", "yellowing"}));
        allItems.add(new SearchableItem("Bacterial Leaf Blight", "disease", R.id.bacterialLeafBlightCard,
                new String[]{"bacterial", "leaf", "blight", "xanthomonas", "bacteria"}));
        allItems.add(new SearchableItem("Rice Blast", "disease", R.id.leafBlastCard,
                new String[]{"blast", "leaf", "fungal", "magnaporthe", "rice"}));

        // Initialize insects/pests with additional keywords
        allItems.add(new SearchableItem("White Stem Borer", "insect", R.id.whiteStemBorerCard,
                new String[]{"white", "stem", "borer", "scirpophaga", "pest", "insect"}));
        allItems.add(new SearchableItem("Rice Black Bug", "insect", R.id.riceBlackBugCard,
                new String[]{"rice", "black", "bug", "scotinophara", "pest", "insect"}));
        allItems.add(new SearchableItem("Yellow Stem Borer", "insect", R.id.yellowStemBorerCard,
                new String[]{"yellow", "stem", "borer", "scirpophaga", "pest", "insect"}));
        allItems.add(new SearchableItem("Brown Planthopper", "insect", R.id.brownPlanthopperCard,
                new String[]{"brown", "planthopper", "nilaparvata", "pest", "insect", "hopper"}));
        allItems.add(new SearchableItem("White Planthopper", "insect", R.id.whitebackPlanthopperCard,
                new String[]{"white", "planthopper", "whiteback", "sogatella", "pest", "insect", "hopper"}));
        allItems.add(new SearchableItem("Rice Bug", "insect", R.id.riceBugCard,
                new String[]{"rice", "bug", "leptocorisa", "pest", "insect"}));

        // Copy all items to filtered list initially
        filteredItems.addAll(allItems);
    }

    private void initializeViews() {
        navHome = findViewById(R.id.nav_home);
        navHistory = findViewById(R.id.nav_history);
        navContact = findViewById(R.id.nav_contact);
        navProfile = findViewById(R.id.nav_profile);
        cameraButton = findViewById(R.id.camera_button);
        searchEditText = findViewById(R.id.searchEditText);

        // Initialize card references
        brownSpotCard = findViewById(R.id.brownSpotCard);
        sheathBlightCard = findViewById(R.id.sheathBlightCard);
        tungroCard = findViewById(R.id.tungroCard);
        bacterialLeafBlightCard = findViewById(R.id.bacterialLeafBlightCard);
        leafBlastCard = findViewById(R.id.leafBlastCard);

        whiteStemBorerCard = findViewById(R.id.whiteStemBorerCard);
        riceBlackBugCard = findViewById(R.id.riceBlackBugCard);
        yellowStemBorerCard = findViewById(R.id.yellowStemBorerCard);
        brownPlanthopperCard = findViewById(R.id.brownPlanthopperCard);
        whitebackPlanthopperCard = findViewById(R.id.whitebackPlanthopperCard);
        riceBugCard = findViewById(R.id.riceBugCard);

        // Initialize section headers (we'll need to add IDs to the layout)
        diseasesHeader = findViewById(R.id.diseases_header);
        insectsHeader = findViewById(R.id.insects_header);
    }

    private void setupCardClickListeners() {
        // Disease cards
        setupCard(R.id.brownSpotCard, "Brown Spot", "disease");
        setupCard(R.id.sheathBlightCard, "Sheath Blight", "disease");
        setupCard(R.id.tungroCard, "Tungro", "disease");
        setupCard(R.id.bacterialLeafBlightCard, "Bacterial Leaf Blight", "disease");
        setupCard(R.id.leafBlastCard, "Rice Blast", "disease");

        // Insect cards
        setupCard(R.id.whiteStemBorerCard, "White Stem Borer", "insect");
        setupCard(R.id.riceBlackBugCard, "Rice Black Bug", "insect");
        setupCard(R.id.yellowStemBorerCard, "Yellow Stem Borer", "insect");
        setupCard(R.id.brownPlanthopperCard, "Brown Planthopper", "insect");
        setupCard(R.id.whitebackPlanthopperCard, "White Planthopper", "insect");
        setupCard(R.id.riceBugCard, "Rice Bug", "insect");
    }

    private void setupCard(int cardId, String name, String type) {
        CardView card = findViewById(cardId);
        if (card != null) {
            card.setOnClickListener(v -> openDetailActivity(name, type));
        }
    }

    private void openDetailActivity(String name, String type) {
        Intent intent = new Intent(this, Infographics_Item.class);
        intent.putExtra("NAME", name);
        intent.putExtra("TYPE", type);
        startActivity(intent);
    }

    /**
     * Setup search functionality with TextWatcher
     */
    private void setupSearchFunctionality() {
        searchEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                // Not needed
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                // Not needed
            }

            @Override
            public void afterTextChanged(Editable s) {
                String query = s.toString().trim().toLowerCase();
                filterItems(query);
            }
        });
    }

    /**
     * Filter items based on search query
     */
    private void filterItems(String query) {
        filteredItems.clear();

        if (query.isEmpty()) {
            // Show all items if search is empty
            filteredItems.addAll(allItems);
        } else {
            // Filter items based on query
            for (SearchableItem item : allItems) {
                if (isItemMatchingQuery(item, query)) {
                    filteredItems.add(item);
                }
            }
        }

        // Update UI visibility
        updateCardVisibility();
    }

    /**
     * Check if an item matches the search query
     */
    private boolean isItemMatchingQuery(SearchableItem item, String query) {
        // Check main name
        if (item.name.toLowerCase().contains(query)) {
            return true;
        }

        // Check keywords
        for (String keyword : item.keywords) {
            if (keyword.toLowerCase().contains(query)) {
                return true;
            }
        }

        // Check type
        if (item.type.toLowerCase().contains(query)) {
            return true;
        }

        return false;
    }

    /**
     * Update card visibility based on filtered results
     */
    private void updateCardVisibility() {
        // Get all card references
        CardView[] allCards = {
                brownSpotCard, sheathBlightCard, tungroCard, bacterialLeafBlightCard, leafBlastCard,
                whiteStemBorerCard, riceBlackBugCard, yellowStemBorerCard, brownPlanthopperCard,
                whitebackPlanthopperCard, riceBugCard
        };

        // Hide all cards first
        for (CardView card : allCards) {
            if (card != null) {
                card.setVisibility(android.view.View.GONE);
            }
        }

        // Show only matching cards
        for (SearchableItem item : filteredItems) {
            CardView card = findViewById(item.cardId);
            if (card != null) {
                card.setVisibility(android.view.View.VISIBLE);
            }
        }

        // Update section headers visibility
        updateSectionHeaders();
    }

    /**
     * Update section headers based on visible items
     */
    private void updateSectionHeaders() {
        // Check if any diseases are visible
        boolean hasVisibleDiseases = false;
        boolean hasVisibleInsects = false;

        for (SearchableItem item : filteredItems) {
            if ("disease".equals(item.type)) {
                hasVisibleDiseases = true;
            } else if ("insect".equals(item.type)) {
                hasVisibleInsects = true;
            }
        }

        // Update section headers visibility
        if (diseasesHeader != null) {
            diseasesHeader.setVisibility(hasVisibleDiseases ? android.view.View.VISIBLE : android.view.View.GONE);
        }

        if (insectsHeader != null) {
            insectsHeader.setVisibility(hasVisibleInsects ? android.view.View.VISIBLE : android.view.View.GONE);
        }
    }

    private void setupNavigationListeners() {
        navHome.setOnClickListener(v -> {
            Intent intent = new Intent(Dashb_Infographics.this, Dashboard.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        navHistory.setOnClickListener(v -> {
            Intent intent = new Intent(Dashb_Infographics.this, Nav_History.class);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        navContact.setOnClickListener(v -> {
            // Already on Contact page – no action or refresh
        });

        navProfile.setOnClickListener(v -> {
            Intent intent = new Intent(Dashb_Infographics.this, Nav_Profile.class);
            startActivity(intent);
            startActivity(intent);
            overridePendingTransition(0, 0);
        });

        cameraButton.setOnClickListener(v -> {
            Intent intent = new Intent(Dashb_Infographics.this, Nav_Camera.class);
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
}