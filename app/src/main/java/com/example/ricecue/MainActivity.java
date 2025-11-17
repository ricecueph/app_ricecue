package com.example.ricecue;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.activity.EdgeToEdge;
import androidx.core.graphics.Insets;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private static final int SPLASH_SCREEN_DURATION = 3000; // 3 seconds
    private static final int NOTIFICATION_PERMISSION_REQUEST_CODE = 1001;

    private FirebaseAuth mAuth;
    private SharedPreferences sharedPreferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        // Initialize Firebase Auth
        mAuth = FirebaseAuth.getInstance();
        sharedPreferences = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);

        // Request notification permission for Android 13+ (API 33+)
        requestNotificationPermission();

        new Handler().postDelayed(() -> {
            checkUserLoginStatus();
        }, SPLASH_SCREEN_DURATION);
    }

    /**
     * Request notification permission for Android 13+ (API 33+)
     * This will show the permission dialog when the app opens
     */
    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) { // API 33
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) 
                    != PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "Requesting notification permission...");
                ActivityCompat.requestPermissions(
                        this,
                        new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                        NOTIFICATION_PERMISSION_REQUEST_CODE
                );
            } else {
                Log.d(TAG, "Notification permission already granted");
            }
        } else {
            Log.d(TAG, "Notification permission not required for Android < 13");
        }
    }

    /**
     * Handle permission request results
     */
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "Notification permission granted");
            } else {
                Log.d(TAG, "Notification permission denied");
                // Permission denied - notifications won't work, but app can continue
            }
        }
    }

    /**
     * ✅ CHECK IF USER IS ALREADY LOGGED IN
     * Uses SharedPreferences to check login state (persistent across app restarts)
     */
    private void checkUserLoginStatus() {
        boolean isLoggedIn = sharedPreferences.getBoolean("isLoggedIn", false);
        String savedUserId = sharedPreferences.getString("userId", null);

        Log.d(TAG, "SharedPreferences isLoggedIn: " + isLoggedIn);
        Log.d(TAG, "Saved userId: " + (savedUserId != null ? savedUserId : "null"));

        // User has logged in before and session is still active
        if (isLoggedIn && savedUserId != null) {
            Log.d(TAG, "User is already logged in. Going to Dashboard.");
            // User is already logged in, go directly to Dashboard
            Intent intent = new Intent(MainActivity.this, Dashboard.class);
            startActivity(intent);
            finish();
        } else {
            Log.d(TAG, "User is not logged in. Going to Login screen.");
            // User is not logged in, go to Login screen
            Intent intent = new Intent(MainActivity.this, Login.class);
            startActivity(intent);
            finish();
        }
    }
}
