package com.example.ricecue;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.Arrays;
import java.util.List;

public class Dashb_UserManual extends AppCompatActivity {

    private LinearLayout backButton;
    private ViewPager2 manualViewPager;
    private TabLayout pageIndicator;

    // Bottom navigation
    private LinearLayout navHome, navHistory, navContact, navProfile;
    private CardView cameraButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_dashb_user_manual);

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
        // Initialize views
        initializeViews();

        // Setup pager and indicator
        setupManualPager();

    }

    private void initializeViews() {
        backButton = findViewById(R.id.backButton);
        manualViewPager = findViewById(R.id.manualViewPager);
        pageIndicator = findViewById(R.id.pageIndicator);

        backButton.setOnClickListener(v -> finish());

        // Ensure dot icons use their own colors (no theme tinting)
        pageIndicator.setTabIconTint(null);
    }

    private void setupManualPager() {
        List<Integer> images = Arrays.asList(
                R.drawable.usermanual1,
                R.drawable.usermanual2,
                R.drawable.usermanual3,
                R.drawable.usermanual4
        );

        UserManualPagerAdapter adapter = new UserManualPagerAdapter(images);
        manualViewPager.setAdapter(adapter);

        new TabLayoutMediator(pageIndicator, manualViewPager, (tab, position) -> {
            tab.setIcon(R.drawable.dot_indicator);
        }).attach();
    }


    @Override
    public void onBackPressed() {
        super.onBackPressed();
        finish();
    }
}