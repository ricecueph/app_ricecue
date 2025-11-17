package com.example.ricecue;

import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.ricecue.firebase.FcmTokenStore;
import com.example.ricecue.utils.NetworkUtil;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.google.firebase.messaging.FirebaseMessaging;

public class Login extends AppCompatActivity {

    private EditText mobileEditText;
    private Button loginButton;
    private TextView registerHereText;
    private CheckBox rememberMeCheckbox;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private String currentMobileNumber;

    private SharedPreferences sharedPreferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
//        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_login);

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

        // Initialize Firebase Auth and Firestore
        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // SharedPreferences
        sharedPreferences = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);

        mobileEditText = findViewById(R.id.InputMobile);
        loginButton = findViewById(R.id.loginButton);
        registerHereText = findViewById(R.id.RegisterHere);
        rememberMeCheckbox = findViewById(R.id.RememberMeCheckbox);

        // Set input type to accept only numbers
        mobileEditText.setInputType(InputType.TYPE_CLASS_NUMBER);

        // Add input filter to accept only digits and limit to 11 characters
        mobileEditText.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(11), // Limit to 11 digits
                new InputFilter() {
                    @Override
                    public CharSequence filter(CharSequence source, int start, int end, Spanned dest, int dstart, int dend) {
                        // Only allow digits
                        if (source.toString().matches("[0-9]*")) {
                            return null; // Accept the input
                        }
                        return ""; // Reject the input
                    }
                }
        });

        // Auto-fill mobile number if saved
        String savedMobile = sharedPreferences.getString("mobileNumber", null);
        if (savedMobile != null) {
            mobileEditText.setText(savedMobile);
            rememberMeCheckbox.setChecked(true);
        }

        loginButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String mobileNumber = mobileEditText.getText().toString().trim();

                if (!validateMobile(mobileNumber)) return;

                currentMobileNumber = mobileNumber;

                // Save preference before checking user
                if (rememberMeCheckbox.isChecked()) {
                    sharedPreferences.edit()
                            .putBoolean("rememberMe", true)
                            .putString("mobileNumber", mobileNumber)
                            .apply();
                } else {
                    sharedPreferences.edit()
                            .putBoolean("rememberMe", false)
                            .remove("mobileNumber")
                            .remove("passcode")
                            .apply();
                }

                // First check if user exists and get their status
                checkUserExistsAndStatus(mobileNumber);
            }
        });

        registerHereText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(Login.this, Register.class);
                startActivity(intent);
            }
        });
    }

    private void checkUserExistsAndStatus(String mobileNumber) {
        // ✅ CHECK NETWORK FIRST - Login requires internet for security
        if (!NetworkUtil.isNetworkAvailable(Login.this)) {
            Toast.makeText(Login.this,
                    "Internet connection required to login. Please connect and try again.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        // Show loading state
        loginButton.setEnabled(false);
        loginButton.setText("Checking user...");

        // ✅ Query Firestore with Source.SERVER to get real-time data (no cache)
        db.collection("users")
                .whereEqualTo("mobileNumber", Long.parseLong(mobileNumber)) // ✅ Firestore stores as number
                .get(Source.SERVER)  // ← Force server query for security
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        QuerySnapshot querySnapshot = task.getResult();

                        if (querySnapshot != null && !querySnapshot.isEmpty()) {
                            // User exists, get the first document
                            DocumentSnapshot document = querySnapshot.getDocuments().get(0);
                            String userId = document.getId();

                            sharedPreferences.edit()
                                    .putString("userId", userId)
                                    .putBoolean("isLoggedIn", false)
                                    .apply();

                            FcmTokenStore.rememberUserId(Login.this, userId);
                            FcmTokenStore.flushPending(Login.this, userId);

                            FirebaseMessaging.getInstance().getToken()
                                    .addOnSuccessListener(token -> {
                                        if (!TextUtils.isEmpty(token)) {
                                            FcmTokenStore.persistToken(Login.this, userId, token);
                                        }
                                    })
                                    .addOnFailureListener(e -> Log.w("Login", "Unable to fetch FCM token during login check", e));

                            // Check if registration is complete
                            Boolean isRegistrationComplete = document.getBoolean("isRegistrationComplete");
                            if (isRegistrationComplete == null || !isRegistrationComplete) {
                                loginButton.setEnabled(true);
                                loginButton.setText("Login");
                                Toast.makeText(Login.this, "Please complete your registration first.", Toast.LENGTH_LONG).show();
                                return;
                            }

                            // Get real-time user status from server
                            String status = document.getString("status");
                            // Normalize status to lowercase for comparison (handles both old and new formats)
                            String normalizedStatus = status != null ? status.toLowerCase() : "";

                            Log.d("Login", "User account status (from server): " + status + " (normalized: " + normalizedStatus + ")");

                            if ("approved".equals(normalizedStatus) || "active".equals(normalizedStatus)) {
                                // User is active, proceed to passcode screen
                                proceedToPasscode(mobileNumber, document.getId());
                            } else if ("pending".equals(normalizedStatus)) {
                                loginButton.setEnabled(true);
                                loginButton.setText("Login");
                                showStatusPopup(R.layout.user_status_pending);
                            } else if ("rejected".equals(normalizedStatus)) {
                                loginButton.setEnabled(true);
                                loginButton.setText("Login");
                                showStatusPopup(R.layout.user_status_rejected);
                            } else {
                                loginButton.setEnabled(true);
                                loginButton.setText("Login");
                                Toast.makeText(Login.this, "Unknown account status. Contact support.", Toast.LENGTH_LONG).show();
                            }
                        } else {
                            loginButton.setEnabled(true);
                            loginButton.setText("Login");
                            showStatusPopup(R.layout.user_status_register);
                        }
                    } else {
                        loginButton.setEnabled(true);
                        loginButton.setText("Login");
                        Toast.makeText(Login.this, "Error checking user status. Please check your internet and try again.", Toast.LENGTH_SHORT).show();
                        Log.e("Login", "Error checking user status", task.getException());
                    }
                })
                .addOnFailureListener(e -> {
                    loginButton.setEnabled(true);
                    loginButton.setText("Login");
                    Toast.makeText(Login.this, "Connection error. Please check your internet and try again.", Toast.LENGTH_SHORT).show();
                    Log.e("Login", "Firestore query failed", e);
                });
    }

    private void showStatusPopup(int layoutResource) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(layoutResource);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.setCancelable(true);

        // Find the btn_okay button in your layouts
        Button btnOkay = dialog.findViewById(R.id.btn_okay);

        // Handle btn_okay button - dismiss dialog and stay in login
        if (btnOkay != null) {
            btnOkay.setOnClickListener(v -> {
                dialog.dismiss();
                // Already in Login.java, just dismiss the dialog to return to login screen
            });
        }

        // Find other common button IDs that might be in your layouts
        Button registerButton = dialog.findViewById(R.id.btnRegister);

        // Handle Register button (specific to user_status_register.xml)
        if (registerButton != null) {
            registerButton.setOnClickListener(v -> {
                dialog.dismiss();
                Intent intent = new Intent(Login.this, Register.class);
                startActivity(intent);
            });
        }

        dialog.show();
    }

    private void proceedToPasscode(String mobileNumber, String userId) {
        loginButton.setEnabled(true);
        loginButton.setText("Login");

        Intent intent = new Intent(Login.this, Passcode.class);
        intent.putExtra("mobileNumber", mobileNumber);
        intent.putExtra("userId", userId);
        intent.putExtra("loginMode", true);
        startActivity(intent);
        // Don't call finish() - allow user to go back to Login if they press back button
    }

    private boolean validateMobile(String mobileNumber) {
        if (mobileNumber.isEmpty()) {
            mobileEditText.setError("Mobile number is required");
            Toast.makeText(this, "Please enter your mobile number", Toast.LENGTH_SHORT).show();
            return false;
        }

        if (!(mobileNumber.startsWith("09") && mobileNumber.length() == 11)) {
            mobileEditText.setError("Mobile number must start with 09 and be 11 digits long");
            Toast.makeText(this, "Invalid mobile number format. Use 09XXXXXXXXX", Toast.LENGTH_SHORT).show();
            return false;
        }

        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Reset button state (in case user came back from Passcode)
        loginButton.setEnabled(true);
        loginButton.setText("Login");

        // Don't wipe text if Remember Me is active
        boolean rememberMe = sharedPreferences.getBoolean("rememberMe", false);
        if (!rememberMe) {
            mobileEditText.setText("");
            mobileEditText.clearFocus();
        }
    }
}