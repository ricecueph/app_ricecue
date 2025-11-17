package com.example.ricecue;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.ricecue.firebase.FcmTokenStore;
import com.google.firebase.FirebaseException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.PhoneAuthCredential;
import com.google.firebase.auth.PhoneAuthOptions;
import com.google.firebase.auth.PhoneAuthProvider;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;

import com.example.ricecue.utils.NetworkUtil;
import com.example.ricecue.sync.FirestoreToRoomSyncManager;

import java.util.concurrent.TimeUnit;

public class Passcode extends AppCompatActivity {

    EditText code1, code2, code3, code4;
    Button loginButton;
    TextView forgotPinText, registerHere; // Added TextViews for clickable links
    private ImageView passcodeEyeIcon;
    private boolean isPasswordVisible = false;

    private SharedPreferences sharedPreferences;
    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private String mobileNumber;
    private String userId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
//        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_passcode);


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

        // SharedPreferences
        sharedPreferences = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);

        // Initialize Firebase services
        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Note: Notification permission is now requested in MainActivity when app opens

        // Get mobile number and user ID from intent
        mobileNumber = getIntent().getStringExtra("mobileNumber");
        userId = getIntent().getStringExtra("userId");

        // Initialize UI components
        code1 = findViewById(R.id.code1);
        code2 = findViewById(R.id.code2);
        code3 = findViewById(R.id.code3);
        code4 = findViewById(R.id.code4);
        loginButton = findViewById(R.id.loginButton);

        // Initialize clickable TextViews and icons
        forgotPinText = findViewById(R.id.forgotPinText);
        passcodeEyeIcon = findViewById(R.id.passcode_eyecon);
        
        // Set up eye icon click listener
        passcodeEyeIcon.setOnClickListener(v -> togglePasswordVisibility());
        registerHere = findViewById(R.id.RegisterHere); // or whatever your XML ID is

        // Auto-fill passcode if Remember Me was enabled
        boolean rememberMe = sharedPreferences.getBoolean("rememberMe", false);
        if (rememberMe) {
            String savedPasscode = sharedPreferences.getString("passcode", null);
            if (savedPasscode != null && savedPasscode.length() == 4) {
                code1.setText(String.valueOf(savedPasscode.charAt(0)));
                code2.setText(String.valueOf(savedPasscode.charAt(1)));
                code3.setText(String.valueOf(savedPasscode.charAt(2)));
                code4.setText(String.valueOf(savedPasscode.charAt(3)));
            }
        }

        // Set onClick to verify passcode and go to Dashboard.java
        loginButton.setOnClickListener(v -> {
            // ✅ CHECK NETWORK FIRST - Passcode verification requires internet for security
            if (!NetworkUtil.isNetworkAvailable(Passcode.this)) {
                Toast.makeText(Passcode.this,
                        "Internet connection required to verify passcode. Please connect and try again.",
                        Toast.LENGTH_LONG).show();
                return;
            }

            String enteredPasscode = code1.getText().toString() +
                    code2.getText().toString() +
                    code3.getText().toString() +
                    code4.getText().toString();

            if (enteredPasscode.length() == 4) {
                verifyPasscode(enteredPasscode, rememberMe);
            } else {
                Toast.makeText(Passcode.this, "Please enter a 4-digit passcode", Toast.LENGTH_SHORT).show();
            }
        });

        // ✅ Forgot Pin click handler - Send OTP to registered number
        forgotPinText.setOnClickListener(v -> {
            // Get mobile number from intent or SharedPreferences
            String mobileNumber = getIntent().getStringExtra("mobileNumber");
            if (mobileNumber == null) {
                mobileNumber = sharedPreferences.getString("mobileNumber", null);
            }

            if (mobileNumber != null && !mobileNumber.isEmpty()) {
                // Send OTP for forgot password flow
                sendOTPForForgotPassword(mobileNumber);
            } else {
                Toast.makeText(Passcode.this, "Mobile number not found. Please login again.", Toast.LENGTH_SHORT).show();
            }
        });

        // ✅ Register Here click handler - Navigate to Register.java
        registerHere.setOnClickListener(v -> {
            Intent intent = new Intent(Passcode.this, Register.class);
            startActivity(intent);
        });

        setupPasscodeNavigation();
    }

    private void setupPasscodeNavigation() {
        setupPasscodeField(code1, code2, null);
        setupPasscodeField(code2, code3, code1);
        setupPasscodeField(code3, code4, code2);
        setupPasscodeField(code4, null, code3);
    }

    private void setupPasscodeField(EditText currentField, EditText nextField, EditText previousField) {
        currentField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.length() == 1 && nextField != null) {
                    nextField.requestFocus();
                } else if (s.length() == 0 && previousField != null) {
                    previousField.requestFocus();
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void sendOTPForForgotPassword(String mobileNumber) {
        // Show loading state
        forgotPinText.setEnabled(false);
        forgotPinText.setText("Sending OTP...");

        String e164Number = formatToE164(mobileNumber);

        if (e164Number == null) {
            Toast.makeText(this, "Invalid phone number format", Toast.LENGTH_SHORT).show();
            resetForgotPinButton();
            return;
        }

        Log.d("Passcode", "Sending OTP for forgot password to: " + e164Number);

        PhoneAuthOptions.Builder optionsBuilder = PhoneAuthOptions.newBuilder(mAuth)
                .setPhoneNumber(e164Number)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(this)
                .setCallbacks(new PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                    @Override
                    public void onVerificationCompleted(@NonNull PhoneAuthCredential credential) {
                        Log.d("Passcode", "Verification completed automatically");
                        // Auto verification (rare case)
                        String smsCode = credential.getSmsCode();
                        if (smsCode != null && smsCode.length() == 6) {
                            // Navigate to Authentication with auto-filled OTP
                            Intent intent = new Intent(Passcode.this, Authentication.class);
                            intent.putExtra("verification_id", "auto_verification");
                            intent.putExtra("mobile_number", mobileNumber);
                            intent.putExtra("auto_code", smsCode);
                            intent.putExtra("is_forgot_password_flow", true);
                            startActivity(intent);
                        }
                    }

                    @Override
                    public void onVerificationFailed(@NonNull FirebaseException e) {
                        Log.e("Passcode", "Verification failed: " + e.getMessage(), e);
                        Toast.makeText(Passcode.this,
                                "Failed to send OTP: " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                        resetForgotPinButton();
                    }

                    @Override
                    public void onCodeSent(@NonNull String verificationId,
                                           @NonNull PhoneAuthProvider.ForceResendingToken token) {
                        super.onCodeSent(verificationId, token);
                        Log.d("Passcode", "Verification code sent. ID: " + verificationId);

                        Toast.makeText(Passcode.this, "OTP has been sent to your phone", Toast.LENGTH_SHORT).show();

                        // Navigate to Authentication for OTP verification
                        Intent intent = new Intent(Passcode.this, Authentication.class);
                        intent.putExtra("verification_id", verificationId);
                        intent.putExtra("mobile_number", mobileNumber);
                        intent.putExtra("resend_token", token);
                        intent.putExtra("is_forgot_password_flow", true);
                        startActivity(intent);
                        finish();
                    }
                });

        // Send the verification code
        PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build());
    }

    private String formatToE164(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.isEmpty()) {
            return null;
        }

        // Remove all non-digit characters
        String cleanNumber = phoneNumber.replaceAll("[^0-9]", "");

        // Handle Philippine numbers
        if (cleanNumber.startsWith("09") && cleanNumber.length() == 11) {
            // Convert 09xxxxxxxxx to +639xxxxxxxxx
            return "+63" + cleanNumber.substring(1);
        } else if (cleanNumber.startsWith("639") && cleanNumber.length() == 12) {
            // Add + if missing from 639xxxxxxxxx
            return "+" + cleanNumber;
        } else if (cleanNumber.startsWith("63") && cleanNumber.length() == 12) {
            // Add + if missing from 63xxxxxxxxx
            return "+" + cleanNumber;
        }

        // If already in E.164 format or other format, return as is
        return phoneNumber.startsWith("+") ? phoneNumber : "+" + cleanNumber;
    }

    private void resetForgotPinButton() {
        forgotPinText.setEnabled(true);
        forgotPinText.setText("Forgot PIN?");
    }
    
    private void togglePasswordVisibility() {
        isPasswordVisible = !isPasswordVisible;
        
        // Toggle the eye icon
        if (isPasswordVisible) {
            passcodeEyeIcon.setImageResource(R.drawable.ic_eye_off);
            // Show password
            setPasswordVisibility(true);
        } else {
            passcodeEyeIcon.setImageResource(R.drawable.ic_eye);
            // Hide password
            setPasswordVisibility(false);
        }
    }
    
    private void setPasswordVisibility(boolean isVisible) {
        int inputType = isVisible ? 
            android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_NORMAL :
            android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD;
            
        code1.setInputType(inputType);
        code2.setInputType(inputType);
        code3.setInputType(inputType);
        code4.setInputType(inputType);
        
        // Move cursor to the end after changing input type
        code1.setSelection(code1.getText().length());
        code2.setSelection(code2.getText().length());
        code3.setSelection(code3.getText().length());
        code4.setSelection(code4.getText().length());
    }

    private void verifyPasscode(String enteredPasscode, boolean rememberMe) {
        loginButton.setEnabled(false);
        loginButton.setText("Verifying...");

        // If we have userId, verify directly
        if (userId != null) {
            verifyPasscodeWithUserId(enteredPasscode, rememberMe);
        } else if (mobileNumber != null) {
            // If we only have mobile number, find user first
            findUserAndVerifyPasscode(enteredPasscode, rememberMe);
        } else {
            Toast.makeText(this, "User information not found. Please login again.", Toast.LENGTH_SHORT).show();
            loginButton.setEnabled(true);
            loginButton.setText("Login");
        }
    }

    private void verifyPasscodeWithUserId(String enteredPasscode, boolean rememberMe) {
        // ✅ Force server query to get real-time passcode (no cache)
        db.collection("users").document(userId)
                .get(Source.SERVER)  // ← Force server query for security
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        DocumentSnapshot document = task.getResult();
                        if (document.exists()) {
                            String storedPasscode = document.getString("passcode");
                            if (enteredPasscode.equals(storedPasscode)) {
                                // ✅ Passcode verified against real-time server data
                                Log.d("Passcode", "✅ Passcode verified successfully from server");
                                proceedToDashboard(userId, enteredPasscode, rememberMe);
                            } else {
                                Toast.makeText(Passcode.this, "Incorrect passcode. Please try again.", Toast.LENGTH_SHORT).show();
                                clearPasscodeFields();
                            }
                        } else {
                            Toast.makeText(Passcode.this, "User not found. Please login again.", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        Toast.makeText(Passcode.this, "Connection error. Please check your internet and try again.", Toast.LENGTH_SHORT).show();
                    }
                    loginButton.setEnabled(true);
                    loginButton.setText("Login");
                });
    }

    private void findUserAndVerifyPasscode(String enteredPasscode, boolean rememberMe) {
        // ✅ Force server query to get real-time passcode (no cache)
        db.collection("users")
                .whereEqualTo("mobileNumber", Long.parseLong(mobileNumber))
                .get(Source.SERVER)  // ← Force server query for security
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        QuerySnapshot querySnapshot = task.getResult();
                        if (querySnapshot != null && !querySnapshot.isEmpty()) {
                            DocumentSnapshot document = querySnapshot.getDocuments().get(0);
                            String storedPasscode = document.getString("passcode");
                            String documentId = document.getId();
                            if (enteredPasscode.equals(storedPasscode)) {
                                // ✅ Passcode verified against real-time server data
                                Log.d("Passcode", "✅ Passcode verified successfully from server");
                                proceedToDashboard(documentId, enteredPasscode, rememberMe);
                            } else {
                                Toast.makeText(Passcode.this, "Incorrect passcode. Please try again.", Toast.LENGTH_SHORT).show();
                                clearPasscodeFields();
                            }
                        } else {
                            Toast.makeText(Passcode.this, "User not found. Please login again.", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        Toast.makeText(Passcode.this, "Connection error. Please check your internet and try again.", Toast.LENGTH_SHORT).show();
                    }
                    loginButton.setEnabled(true);
                    loginButton.setText("Login");
                });
    }

    /**
     * Helper method to proceed to Dashboard after successful passcode verification
     * ✅ NOW INCLUDES FIREBASE AUTH SIGN-IN
     */
    private void proceedToDashboard(String userId, String enteredPasscode, boolean rememberMe) {
        Log.d("Passcode", "=== Starting Firebase Auth sign-in ===");

        // ✅ STEP 1: Sign in to Firebase Auth anonymously to get a Firebase User object
        // This allows FirebaseAuth.getCurrentUser() to work throughout the app
        mAuth.signInAnonymously()
                .addOnSuccessListener(authResult -> {
                    Log.d("Passcode", "✅ Firebase Auth sign-in successful");
                    Log.d("Passcode", "Firebase UID: " + authResult.getUser().getUid());

                    // ✅ STEP 2: Save session data to SharedPreferences
                    SharedPreferences.Editor editor = sharedPreferences.edit();

                    if (rememberMe) {
                        editor.putString("passcode", enteredPasscode);
                    }

                    // Save login status
                    editor.putBoolean("isLoggedIn", true);
                    editor.putString("userId", userId);  // Your Firestore user ID
                    editor.putString("firebaseUid", authResult.getUser().getUid());  // Firebase Auth UID
                    editor.commit();

                    FcmTokenStore.rememberUserId(Passcode.this, userId);

                    Log.d("Passcode", "✅ Login state saved:");
                    Log.d("Passcode", "  - isLoggedIn: true");
                    Log.d("Passcode", "  - userId (Firestore): " + userId);
                    Log.d("Passcode", "  - firebaseUid: " + authResult.getUser().getUid());

                    // ✅ STEP 3: Update Firestore user document with Firebase UID (for linking)
                    db.collection("users").document(userId)
                            .update("firebaseUid", authResult.getUser().getUid())
                            .addOnSuccessListener(aVoid -> {
                                Log.d("Passcode", "✅ Firestore user document updated with Firebase UID");
                            })
                            .addOnFailureListener(e -> {
                                Log.w("Passcode", "⚠️ Could not update Firestore with Firebase UID: " + e.getMessage());
                            });

                    // ✅ STEP 4: Sync Firestore data to Room DB (for offline reports)
                    Log.d("Passcode", "🔄 Syncing Firestore data to Room DB...");
                    FirestoreToRoomSyncManager syncManager = FirestoreToRoomSyncManager.getInstance(Passcode.this);
                    syncManager.syncIfNeeded(userId, new FirestoreToRoomSyncManager.SyncCallback() {
                        @Override
                        public void onSuccess(int syncedCount) {
                            if (syncedCount > 0) {
                                Log.d("Passcode", "✅ Synced " + syncedCount + " scans from Firestore to Room DB");
                            } else {
                                Log.d("Passcode", "✅ Room DB already populated, no sync needed");
                            }
                            // Navigate to Dashboard
                            saveFCMToken(userId);
                            navigateToDashboard();
                        }

                        @Override
                        public void onError(String error) {
                            Log.e("Passcode", "⚠️ Sync error (continuing anyway): " + error);
                            // Still navigate to Dashboard even if sync fails
                            saveFCMToken(userId);
                            navigateToDashboard();
                        }
                    });
                })
                .addOnFailureListener(e -> {
                    Log.e("Passcode", "❌ Firebase Auth sign-in failed: " + e.getMessage());

                    // Fallback: Save to SharedPreferences anyway and proceed
                    // (App will work but Firebase features requiring auth won't)
                    SharedPreferences.Editor editor = sharedPreferences.edit();

                    if (rememberMe) {
                        editor.putString("passcode", enteredPasscode);
                    }

                    editor.putBoolean("isLoggedIn", true);
                    editor.putString("userId", userId);
                    editor.commit();

                    FcmTokenStore.rememberUserId(Passcode.this, userId);

//                    Toast.makeText(Passcode.this,
//                            "Login successful but cloud sync may be limited",
//                            Toast.LENGTH_SHORT).show();

                    saveFCMToken(userId);
                    navigateToDashboard();
                });
    }

    private void saveFCMToken(String userId) {
        FcmTokenStore.rememberUserId(this, userId);
        FcmTokenStore.flushPending(this, userId);

        com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken()
                .addOnSuccessListener(token -> {
                    if (token != null && !token.isEmpty()) {
                        FcmTokenStore.persistToken(Passcode.this, userId, token);
                    }
                })
                .addOnFailureListener(e -> Log.w("Passcode", "Unable to fetch FCM token after login", e));
    }

    /**
     * Navigate to Dashboard activity
     */
    private void navigateToDashboard() {
        Intent intent = new Intent(Passcode.this, Dashboard.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void clearPasscodeFields() {
        code1.setText("");
        code2.setText("");
        code3.setText("");
        code4.setText("");
        code1.requestFocus();
    }

    @Override
    public void onBackPressed() {
        // Allow user to go back to Login screen
        super.onBackPressed();
        finish();
    }
}