package com.example.ricecue;

import static android.content.ContentValues.TAG;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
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
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.PhoneAuthCredential;
import com.google.firebase.auth.PhoneAuthOptions;
import com.google.firebase.auth.PhoneAuthProvider;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class Authentication extends AppCompatActivity {

    // UI Components
    EditText otp1, otp2, otp3, otp4, otp5, otp6;
    Button verifyBtn;
    TextView resendCode, textCode;

    // Firebase Services
    private FirebaseFirestore db;
    private FirebaseStorage storage;
    private FirebaseAuth mAuth;
    private SharedPreferences sharedPreferences;

    // Data received from Register2
    private String mVerificationId;
    private PhoneAuthProvider.ForceResendingToken mResendToken;
    private boolean isRegistrationFlow;
    private boolean isForgotPasswordFlow;
    private Register.UserData userData;
    private String farmersIdType, landSize, numFields, mobileNumber, passcode;
    private boolean termsAccepted;
    private Uri imageToUploadUri;

    // Add countdown handler for resend button
    private Handler resendHandler = new Handler();
    private Runnable resendRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
//        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_authentication);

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


        // Initialize Firebase services
        try {
            mAuth = FirebaseAuth.getInstance();
            db = FirebaseFirestore.getInstance();
            storage = FirebaseStorage.getInstance();
            
            // Verify Firebase services are initialized
            if (mAuth == null) {
                Log.e(TAG, "Firebase Auth is null!");
                Toast.makeText(this, "Firebase initialization error. Please restart the app.", Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            if (db == null) {
                Log.e(TAG, "Firestore is null!");
                Toast.makeText(this, "Firestore initialization error. Please restart the app.", Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            Log.d(TAG, "Firebase services initialized successfully");
        } catch (Exception e) {
            Log.e(TAG, "Error initializing Firebase services: " + e.getMessage(), e);
            Toast.makeText(this, "Firebase initialization error: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        sharedPreferences = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);

        // Initialize UI components
        otp1 = findViewById(R.id.otp1);
        otp2 = findViewById(R.id.otp2);
        otp3 = findViewById(R.id.otp3);
        otp4 = findViewById(R.id.otp4);
        otp5 = findViewById(R.id.otp5);
        otp6 = findViewById(R.id.otp6);
        verifyBtn = findViewById(R.id.verifyBtn);
        resendCode = findViewById(R.id.ResendCode);
        textCode = findViewById(R.id.TextCode);

        // --- RECEIVE ALL DATA FROM REGISTER2 OR FORGOT PASSWORD ---
        Intent intent = getIntent();
        mVerificationId = intent.getStringExtra("verification_id");
        mobileNumber = intent.getStringExtra("mobile_number"); // stored/displayed as 09xxxxxxxxx
        String autoCode = intent.getStringExtra("auto_code");
        isRegistrationFlow = intent.getBooleanExtra("is_registration_flow", false);
        isForgotPasswordFlow = intent.getBooleanExtra("is_forgot_password_flow", false);

        // Get resend token from intent if available
        mResendToken = (PhoneAuthProvider.ForceResendingToken) intent.getSerializableExtra("resend_token");

        userData = (Register.UserData) intent.getSerializableExtra("userData");
        farmersIdType = intent.getStringExtra("idType"); // Farmers ID Type (e.g., "National ID", "Driver's License")
        landSize = intent.getStringExtra("landSize");
        numFields = intent.getStringExtra("numFields");
        passcode = intent.getStringExtra("passcode");
        termsAccepted = intent.getBooleanExtra("termsAccepted", false);
        String imageUriString = intent.getStringExtra("imageUriString");

        // Log all received data for debugging
        Log.d(TAG, "=== Received Data from Register2 ===");
        Log.d(TAG, "Verification ID: " + (mVerificationId != null ? mVerificationId : "NULL"));
        Log.d(TAG, "Mobile Number: " + (mobileNumber != null ? mobileNumber : "NULL"));
        Log.d(TAG, "Is Registration Flow: " + isRegistrationFlow);
        Log.d(TAG, "Is Forgot Password Flow: " + isForgotPasswordFlow);
        Log.d(TAG, "UserData: " + (userData != null ? "Present" : "NULL"));
        if (userData != null) {
            Log.d(TAG, "  - First Name: " + userData.firstName);
            Log.d(TAG, "  - Last Name: " + userData.lastName);
        }
        Log.d(TAG, "Farmers ID Type: " + (farmersIdType != null ? farmersIdType : "NULL"));
        Log.d(TAG, "Land Size: " + (landSize != null ? landSize : "NULL"));
        Log.d(TAG, "Number of Fields: " + (numFields != null ? numFields : "NULL"));
        Log.d(TAG, "Passcode: " + (passcode != null ? "***" : "NULL"));
        Log.d(TAG, "Terms Accepted: " + termsAccepted);
        Log.d(TAG, "Image URI String: " + (imageUriString != null ? imageUriString : "NULL"));
        Log.d(TAG, "====================================");

        // Validate critical data for registration flow
        if (isRegistrationFlow) {
            if (mVerificationId == null || mVerificationId.isEmpty()) {
                Log.e(TAG, "CRITICAL: Verification ID is missing!");
                Toast.makeText(this, "Error: Verification session expired. Please restart registration.", Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            if (mobileNumber == null || mobileNumber.isEmpty()) {
                Log.e(TAG, "CRITICAL: Mobile number is missing!");
            }
            if (userData == null) {
                Log.w(TAG, "WARNING: UserData is null - registration may fail");
            }
        }

        if (imageUriString != null && !imageUriString.isEmpty()) {
            try {
                imageToUploadUri = Uri.parse(imageUriString);
                Log.d(TAG, "Image URI parsed successfully: " + imageToUploadUri.toString());
            } catch (Exception e) {
                Log.e(TAG, "Error parsing image URI: " + e.getMessage());
                imageToUploadUri = null;
            }
        }

        if (autoCode != null && autoCode.length() == 6) {
            fillOTPFields(autoCode);
        }

        // Update the TextCode TextView with the mobile number
        updateTextCodeWithMobileNumber();

        setupOtpTextWatchers();

        verifyBtn.setOnClickListener(v -> {
            String enteredOtp = otp1.getText().toString() +
                    otp2.getText().toString() +
                    otp3.getText().toString() +
                    otp4.getText().toString() +
                    otp5.getText().toString() +
                    otp6.getText().toString();

            if (enteredOtp.length() == 6) {
                verifyBtn.setEnabled(false);
                verifyBtn.setText("Verifying...");
                verifyPhoneNumberWithCode(enteredOtp);
            } else {
                Toast.makeText(Authentication.this, "Please enter all 6 digits.", Toast.LENGTH_SHORT).show();
            }
        });

        // Handle resend code - FIXED VERSION
        resendCode.setOnClickListener(v -> {
            if (mobileNumber != null && !mobileNumber.isEmpty()) {
                resendCode.setEnabled(false);
                resendCode.setText("Sending...");
                resendVerificationCode(mobileNumber);
                startResendCountdown(); // Start new countdown after resend
            } else {
                Toast.makeText(Authentication.this, "Mobile number not found.", Toast.LENGTH_SHORT).show();
            }
        });

        // ✅ START COUNTDOWN IMMEDIATELY when screen loads
        startInitialResendCountdown();
    }

    // ✅ Method to update TextCode TextView with formatted mobile number
    private void updateTextCodeWithMobileNumber() {
        if (mobileNumber != null && !mobileNumber.isEmpty()) {
            String formattedNumber = formatMobileNumberForDisplay(mobileNumber);
            textCode.setText("A code was sent to " + formattedNumber);
        } else {
            textCode.setText("A code was sent to your mobile number");
        }
    }

    // ✅ Format mobile number for display (e.g., 09123456789 -> 0912 345 6789)
    private String formatMobileNumberForDisplay(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.isEmpty()) {
            return "";
        }

        // Remove all non-digit characters
        String cleanNumber = phoneNumber.replaceAll("[^0-9]", "");

        // Format Philippine mobile numbers (09xxxxxxxxx)
        if (cleanNumber.startsWith("09") && cleanNumber.length() == 11) {
            return cleanNumber.substring(0, 4) + " " +
                    cleanNumber.substring(4, 7) + " " +
                    cleanNumber.substring(7);
        }

        // Format other numbers with spaces every 3 digits
        if (cleanNumber.length() >= 10) {
            StringBuilder formatted = new StringBuilder();
            for (int i = 0; i < cleanNumber.length(); i++) {
                if (i > 0 && i % 3 == 0) {
                    formatted.append(" ");
                }
                formatted.append(cleanNumber.charAt(i));
            }
            return formatted.toString();
        }

        return cleanNumber;
    }

    // ✅ Improved phone number formatting with validation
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

    private void fillOTPFields(String code) {
        otp1.setText(String.valueOf(code.charAt(0)));
        otp2.setText(String.valueOf(code.charAt(1)));
        otp3.setText(String.valueOf(code.charAt(2)));
        otp4.setText(String.valueOf(code.charAt(3)));
        otp5.setText(String.valueOf(code.charAt(4)));
        otp6.setText(String.valueOf(code.charAt(5)));
    }

    private void verifyPhoneNumberWithCode(String code) {
        if (mVerificationId != null) {
            PhoneAuthCredential credential = PhoneAuthProvider.getCredential(mVerificationId, code);
            signInWithPhoneAuthCredential(credential);
        } else {
            Toast.makeText(this, "Verification session expired. Please go back and try again.", Toast.LENGTH_LONG).show();
            verifyBtn.setEnabled(true);
            verifyBtn.setText("Verify");
        }
    }

    private void signInWithPhoneAuthCredential(PhoneAuthCredential credential) {
        mAuth.signInWithCredential(credential)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        Toast.makeText(Authentication.this, "OTP Verified Successfully!", Toast.LENGTH_SHORT).show();

                        if (isForgotPasswordFlow) {
                            // Handle forgot password flow - navigate to ForgotPin
                            navigateToForgotPin();
                        } else {
                            // Handle registration flow
                            if (task.getResult() != null && task.getResult().getUser() != null) {
                                String finalUserId = task.getResult().getUser().getUid();
                                if (finalUserId != null && !finalUserId.isEmpty()) {
                                    Log.d(TAG, "User authenticated successfully. UID: " + finalUserId);
                                    Log.d(TAG, "Current authenticated user: " + mAuth.getCurrentUser().getUid());
                                    
                                    // Wait a moment to ensure authentication is fully processed by Firebase
                                    // This helps avoid race conditions with Firestore security rules
                                    // Increased delay to 1 second to ensure token is properly validated
                                    new Handler().postDelayed(() -> {
                                        // Double-check that user is still authenticated
                                        if (mAuth.getCurrentUser() != null && mAuth.getCurrentUser().getUid().equals(finalUserId)) {
                                            Log.d(TAG, "User authenticated. UID: " + finalUserId);
                                            Log.d(TAG, "Proceeding with data save after authentication delay");
                                            if (imageToUploadUri != null) {
                                                uploadImageAndSaveData(finalUserId, imageToUploadUri);
                                            } else {
                                                saveAllDataToFirestore(finalUserId, null);
                                            }
                                        } else {
                                            Log.e(TAG, "User authentication lost after delay");
                                            Toast.makeText(Authentication.this, "Authentication error. Please try again.", Toast.LENGTH_LONG).show();
                                            verifyBtn.setEnabled(true);
                                            verifyBtn.setText("Verify");
                                        }
                                    }, 1000); // 1 second delay to ensure auth is fully processed
                                } else {
                                    Log.e(TAG, "User UID is null or empty");
                                    Toast.makeText(Authentication.this, "Error: User ID is missing. Please try again.", Toast.LENGTH_LONG).show();
                                    verifyBtn.setEnabled(true);
                                    verifyBtn.setText("Verify");
                                }
                            } else {
                                Log.e(TAG, "Task result or user is null");
                                Toast.makeText(Authentication.this, "Error: Authentication failed. Please try again.", Toast.LENGTH_LONG).show();
                                verifyBtn.setEnabled(true);
                                verifyBtn.setText("Verify");
                            }
                        }
                    } else {
                        Log.e(TAG, "OTP verification failed: " + (task.getException() != null ? task.getException().getMessage() : "Unknown error"));
                        String errorMessage = "Invalid OTP. Please try again.";
                        if (task.getException() != null && task.getException().getMessage() != null) {
                            errorMessage = task.getException().getMessage();
                            Log.e(TAG, "Error details: " + errorMessage);
                        }
                        Toast.makeText(Authentication.this, errorMessage, Toast.LENGTH_SHORT).show();
                        verifyBtn.setEnabled(true);
                        verifyBtn.setText("Verify");
                        clearOTPFields();
                    }
                });
    }

    private void uploadImageAndSaveData(String userId, Uri imageUri) {
        verifyBtn.setText("Uploading Image...");
        String farmerLastName = (userData != null && userData.lastName != null && !userData.lastName.isEmpty())
                ? userData.lastName.replaceAll("\\s+", "_") : "farmer";
        String fileName = farmerLastName + "" + userId + "" + System.currentTimeMillis() + ".jpg";
        StorageReference imageRef = storage.getReference().child("farmers/Farmers_ID_Photos/" + fileName);

        imageRef.putFile(imageUri)
                .addOnSuccessListener(taskSnapshot -> imageRef.getDownloadUrl()
                        .addOnSuccessListener(downloadUri -> {
                            Log.d(TAG, "Image uploaded successfully. URL: " + downloadUri.toString());
                            saveAllDataToFirestore(userId, downloadUri.toString());
                        }))
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Image upload failed", e);
                    Toast.makeText(this, "Image upload failed. Saving data without image.", Toast.LENGTH_SHORT).show();
                    saveAllDataToFirestore(userId, null);
                });
    }

    private void saveAllDataToFirestore(String userId, String imageUrl) {
        // Validate userId first
        if (userId == null || userId.isEmpty()) {
            Log.e(TAG, "Cannot save to Firestore: userId is null or empty");
            Toast.makeText(this, "Error: User ID is missing. Please try again.", Toast.LENGTH_LONG).show();
            verifyBtn.setEnabled(true);
            verifyBtn.setText("Verify");
            return;
        }

        verifyBtn.setText("Saving Profile...");
        Map<String, Object> fullUserData = new HashMap<>();

        // Validate and add userData fields
        if (userData != null) {
            fullUserData.put("firstName", userData.firstName != null ? userData.firstName : "");
            fullUserData.put("middleName", userData.middleName != null ? userData.middleName : "");
            fullUserData.put("lastName", userData.lastName != null ? userData.lastName : "");
            fullUserData.put("suffix", userData.suffix != null ? userData.suffix : "");
            fullUserData.put("sex", userData.sex != null ? userData.sex : "");
            fullUserData.put("birthMonth", userData.birthMonth);
            fullUserData.put("birthDay", userData.birthDay);
            fullUserData.put("birthYear", userData.birthYear);
            fullUserData.put("age", userData.age);
            fullUserData.put("street", userData.street != null ? userData.street : "");
            fullUserData.put("barangay", userData.barangay != null ? userData.barangay : "");
            fullUserData.put("municipality", userData.municipality != null ? userData.municipality : "");
            fullUserData.put("province", userData.province != null ? userData.province : "");
            fullUserData.put("fullName", userData.getFullName() != null ? userData.getFullName() : "");
            fullUserData.put("fullAddress", userData.getFullAddress() != null ? userData.getFullAddress() : "");
        } else {
            Log.w(TAG, "userData is null - saving with empty user fields");
            fullUserData.put("firstName", "");
            fullUserData.put("middleName", "");
            fullUserData.put("lastName", "");
            fullUserData.put("suffix", "");
            fullUserData.put("sex", "");
            fullUserData.put("street", "");
            fullUserData.put("barangay", "");
            fullUserData.put("municipality", "");
            fullUserData.put("province", "");
            fullUserData.put("fullName", "");
            fullUserData.put("fullAddress", "");
        }

        // Validate and add registration-specific fields
        fullUserData.put("farmersIdType", farmersIdType != null ? farmersIdType : "");
        fullUserData.put("landSize", landSize != null ? landSize : "");
        fullUserData.put("numberOfFields", numFields != null ? numFields : "");
        fullUserData.put("passcode", passcode != null ? passcode : "");

        // Log data being saved for debugging
        Log.d(TAG, "Saving to Firestore - UserId: " + userId);
        Log.d(TAG, "Farmers ID Type: " + farmersIdType);
        Log.d(TAG, "Land Size: " + landSize);
        Log.d(TAG, "Number of Fields: " + numFields);
        Log.d(TAG, "Mobile Number: " + mobileNumber);

        // Handle mobile number
        if (mobileNumber != null && !mobileNumber.isEmpty()) {
            try {
                long mobile = Long.parseLong(mobileNumber.replaceAll("[^0-9]", ""));
                fullUserData.put("mobileNumber", mobile);
            } catch (Exception e) {
                Log.w(TAG, "Could not parse mobile number as long, saving as string: " + e.getMessage());
                fullUserData.put("mobileNumber", mobileNumber);
            }
        } else {
            Log.w(TAG, "Mobile number is null or empty");
            fullUserData.put("mobileNumber", "");
        }

        if (imageUrl != null && !imageUrl.isEmpty()) {
            fullUserData.put("farmersIdImageUrl", imageUrl);
        }

        fullUserData.put("status", "pending");
        fullUserData.put("isRegistrationComplete", true);
        fullUserData.put("registrationCompletedDate", Timestamp.now());
        fullUserData.put("termsAccepted", termsAccepted);

        // Validate document ID format (Firestore document IDs must be valid)
        if (userId.contains("/") || userId.contains("..") || userId.length() == 0) {
            Log.e(TAG, "Invalid document ID format: " + userId);
            Toast.makeText(this, "Error: Invalid user ID format. Please try again.", Toast.LENGTH_LONG).show();
            verifyBtn.setEnabled(true);
            verifyBtn.setText("Verify");
            return;
        }

        // Log the full data map for debugging
        Log.d(TAG, "Saving user data to Firestore with document ID: " + userId);
        Log.d(TAG, "Data map size: " + fullUserData.size());
        Log.d(TAG, "Firestore instance: " + (db != null ? "Initialized" : "NULL"));

        // Ensure we're authenticated before saving
        if (mAuth.getCurrentUser() == null) {
            Log.e(TAG, "Current user is null - cannot save to Firestore");
            Toast.makeText(this, "Error: User not authenticated. Please try again.", Toast.LENGTH_LONG).show();
            verifyBtn.setEnabled(true);
            verifyBtn.setText("Verify");
            return;
        }

        // Use final variable for lambda expression
        final String finalUserId;
        String currentUserId = mAuth.getCurrentUser().getUid();
        if (!userId.equals(currentUserId)) {
            Log.w(TAG, "User ID mismatch - using: " + userId + ", but current user is: " + currentUserId);
            // Use the current authenticated user's ID instead
            finalUserId = currentUserId;
        } else {
            finalUserId = userId;
        }

        // Ensure all required fields have non-null values (Firestore doesn't accept null for some fields)
        // Remove any null values and replace with empty strings or default values
        Map<String, Object> sanitizedData = new HashMap<>();
        for (Map.Entry<String, Object> entry : fullUserData.entrySet()) {
            Object value = entry.getValue();
            if (value == null) {
                // Replace null with appropriate default based on expected type
                sanitizedData.put(entry.getKey(), "");
                Log.w(TAG, "Replaced null value for field: " + entry.getKey());
            } else {
                sanitizedData.put(entry.getKey(), value);
            }
        }

        // Add userId as a field in the document (some Firestore rules might require this)
        sanitizedData.put("userId", finalUserId);
        sanitizedData.put("firebaseUid", finalUserId); // Also add as firebaseUid for consistency

        // Verify authentication and proceed with Firestore save
        // Since security rules allow everything, we can proceed directly
        Log.d(TAG, "Verifying authentication before Firestore write...");
        
        // Verify the user ID matches
        if (mAuth.getCurrentUser() == null) {
            Log.e(TAG, "CRITICAL: User is not authenticated!");
            Toast.makeText(this, "Authentication error. Please try again.", Toast.LENGTH_LONG).show();
            verifyBtn.setEnabled(true);
            verifyBtn.setText("Verify");
            return;
        }
        
        if (!finalUserId.equals(mAuth.getCurrentUser().getUid())) {
            Log.e(TAG, "CRITICAL: User ID mismatch! Document ID: " + finalUserId + ", Auth UID: " + mAuth.getCurrentUser().getUid());
            Toast.makeText(this, "Authentication error. User ID mismatch.", Toast.LENGTH_LONG).show();
            verifyBtn.setEnabled(true);
            verifyBtn.setText("Verify");
            return;
        }
        
        Log.d(TAG, "✅ Authentication verified. User UID: " + mAuth.getCurrentUser().getUid());
        Log.d(TAG, "Proceeding with Firestore save directly...");
        
        // Get ID token (without forcing refresh) to ensure token is available
        mAuth.getCurrentUser().getIdToken(false)
                .addOnCompleteListener(tokenTask -> {
                    if (tokenTask.isSuccessful()) {
                        String idToken = tokenTask.getResult().getToken();
                        Log.d(TAG, "✅ ID token available (length: " + (idToken != null ? idToken.length() : 0) + ")");
                        proceedWithFirestoreSave(finalUserId, sanitizedData);
                    } else {
                        // Even if token retrieval fails, try to proceed (rules allow everything)
                        Log.w(TAG, "⚠️ Could not get ID token, but proceeding anyway since rules allow everything: " + 
                            (tokenTask.getException() != null ? tokenTask.getException().getMessage() : "Unknown"));
                        proceedWithFirestoreSave(finalUserId, sanitizedData);
                    }
                });
    }

    private void proceedWithFirestoreSave(String finalUserId, Map<String, Object> sanitizedData) {
        // Log the data being saved (excluding sensitive info)
        Log.d(TAG, "═══════════════════════════════════════════════════════════");
        Log.d(TAG, "Attempting to save to Firestore");
        Log.d(TAG, "Document path: users/" + finalUserId);
        Log.d(TAG, "Authenticated user UID: " + (mAuth.getCurrentUser() != null ? mAuth.getCurrentUser().getUid() : "null"));
        Log.d(TAG, "Number of fields: " + sanitizedData.size());
        Log.d(TAG, "═══════════════════════════════════════════════════════════");
        
        // Log all fields being saved (for debugging)
        for (String key : sanitizedData.keySet()) {
            Object value = sanitizedData.get(key);
            if (key.equals("passcode")) {
                Log.d(TAG, "  " + key + ": ***");
            } else {
                String valueStr = value != null ? value.toString() : "null";
                // Truncate long values for logging
                if (valueStr.length() > 100) {
                    valueStr = valueStr.substring(0, 100) + "...";
                }
                Log.d(TAG, "  " + key + ": " + valueStr);
            }
        }

        // Directly use set() to create/overwrite the document
        // Since security rules allow everything, we don't need to check existence first
        Log.d(TAG, "Using set() to save document directly...");
        
        db.collection("users").document(finalUserId).set(sanitizedData)
                .addOnSuccessListener(aVoid -> {
                    Log.d(TAG, "═══════════════════════════════════════════════════════════");
                    Log.d(TAG, "✅ SUCCESS: User profile saved to Firestore!");
                    Log.d(TAG, "Document ID: " + finalUserId);
                    Log.d(TAG, "═══════════════════════════════════════════════════════════");
                    sharedPreferences.edit()
                            .putString("userId", finalUserId)
                            .putBoolean("isLoggedIn", false)
                            .apply();
                    FcmTokenStore.rememberUserId(Authentication.this, finalUserId);
                    FcmTokenStore.flushPending(Authentication.this, finalUserId);
                    showAdminReviewMessage();
                    saveFCMToken(finalUserId);
                })
                .addOnFailureListener(e -> handleFirestoreError(e, finalUserId, sanitizedData));
    }

    private void saveFCMToken(String userId) {
        FcmTokenStore.flushPending(this, userId);

        com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken()
                .addOnSuccessListener(token -> {
                    if (token != null && !token.isEmpty()) {
                        FcmTokenStore.persistToken(Authentication.this, userId, token);
                    }
                })
                .addOnFailureListener(e -> Log.w(TAG, "Unable to fetch FCM token after registration", e));
    }
    
    private void handleFirestoreError(Exception e, String finalUserId, Map<String, Object> sanitizedData) {
        Log.e(TAG, "═══════════════════════════════════════════════════════════");
        Log.e(TAG, "❌ FAILED: Could not save to Firestore");
        Log.e(TAG, "═══════════════════════════════════════════════════════════");
        Log.e(TAG, "Document path: users/" + finalUserId);
        Log.e(TAG, "Error type: " + e.getClass().getSimpleName());
        Log.e(TAG, "Error message: " + e.getMessage());
        
        // Check for specific Firebase error codes
        String errorCode = "";
        String fullErrorMessage = "";
        if (e instanceof com.google.firebase.firestore.FirebaseFirestoreException) {
            com.google.firebase.firestore.FirebaseFirestoreException firestoreException = 
                (com.google.firebase.firestore.FirebaseFirestoreException) e;
            errorCode = firestoreException.getCode().name();
            fullErrorMessage = firestoreException.getMessage();
            Log.e(TAG, "Firestore error code: " + errorCode);
            Log.e(TAG, "Full error message: " + fullErrorMessage);
        } else {
            fullErrorMessage = e.getMessage();
        }
        
        // Log authentication status
        Log.e(TAG, "Authentication status:");
        Log.e(TAG, "  - Current user: " + (mAuth.getCurrentUser() != null ? "Authenticated" : "NOT AUTHENTICATED"));
        if (mAuth.getCurrentUser() != null) {
            Log.e(TAG, "  - User UID: " + mAuth.getCurrentUser().getUid());
            Log.e(TAG, "  - User email: " + mAuth.getCurrentUser().getEmail());
            Log.e(TAG, "  - User phone: " + mAuth.getCurrentUser().getPhoneNumber());
        }
        Log.e(TAG, "  - Document ID: " + finalUserId);
        Log.e(TAG, "  - UID matches: " + (mAuth.getCurrentUser() != null && finalUserId.equals(mAuth.getCurrentUser().getUid())));
        
        // Log stack trace
        e.printStackTrace();
        
        // Provide user-friendly error message
        String errorMsg = "Error saving profile";
        if (errorCode != null && !errorCode.isEmpty()) {
            if (errorCode.equals("PERMISSION_DENIED")) {
                errorMsg = "Permission denied. Please check Firestore security rules in Firebase Console.";
                Log.e(TAG, "");
                Log.e(TAG, "⚠️ PERMISSION_DENIED detected!");
                Log.e(TAG, "Even though your rules allow everything, this error suggests:");
                Log.e(TAG, "  1. Rules might not have propagated yet (wait 2-3 minutes)");
                Log.e(TAG, "  2. There might be a syntax error in your rules");
                Log.e(TAG, "  3. Authentication token might not be properly validated");
                Log.e(TAG, "");
                Log.e(TAG, "Try publishing your rules again in Firebase Console.");
            } else if (errorCode.equals("UNAVAILABLE")) {
                errorMsg = "Service temporarily unavailable. Please check your internet connection.";
            } else if (errorCode.equals("DEADLINE_EXCEEDED")) {
                errorMsg = "Request timed out. Please check your internet connection.";
            } else {
                errorMsg = "Error (" + errorCode + "): " + (fullErrorMessage != null ? fullErrorMessage : "Unknown error");
            }
        } else if (fullErrorMessage != null) {
            String msg = fullErrorMessage.toLowerCase();
            if (msg.contains("permission") || msg.contains("denied")) {
                errorMsg = "Permission denied. Check Firestore rules and try again.";
            } else if (msg.contains("network") || msg.contains("unavailable")) {
                errorMsg = "Network error. Please check your internet connection.";
            } else {
                errorMsg = "Error: " + fullErrorMessage;
            }
        }
        
        Log.e(TAG, "═══════════════════════════════════════════════════════════");
        Toast.makeText(this, errorMsg, Toast.LENGTH_LONG).show();
        verifyBtn.setEnabled(true);
        verifyBtn.setText("Verify");
    }


    private void showAdminReviewMessage() {
        Toast.makeText(this, "Your account is under review by the admin. You will be notified through text once approved.", Toast.LENGTH_LONG).show();
        FirebaseAuth.getInstance().signOut();
        new Handler().postDelayed(this::navigateToLogin, 3000);
    }

    private void navigateToLogin() {
        Intent intent = new Intent(Authentication.this, Login.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void navigateToForgotPin() {
        Intent intent = new Intent(Authentication.this, ForgotPin.class);
        intent.putExtra("mobile_number", mobileNumber);
        startActivity(intent);
        finish();
    }

    private void clearOTPFields() {
        otp1.setText("");
        otp2.setText("");
        otp3.setText("");
        otp4.setText("");
        otp5.setText("");
        otp6.setText("");
        otp1.requestFocus();
    }

    private void setupOtpTextWatchers() {
        otp1.addTextChangedListener(new GenericTextWatcher(otp1, otp2, null));
        otp2.addTextChangedListener(new GenericTextWatcher(otp2, otp3, otp1));
        otp3.addTextChangedListener(new GenericTextWatcher(otp3, otp4, otp2));
        otp4.addTextChangedListener(new GenericTextWatcher(otp4, otp5, otp3));
        otp5.addTextChangedListener(new GenericTextWatcher(otp5, otp6, otp4));
        otp6.addTextChangedListener(new GenericTextWatcher(otp6, null, otp5));
    }

    // ✅ COMPLETELY FIXED resend verification code method
    private void resendVerificationCode(String phoneNumber) {
        String e164Number = formatToE164(phoneNumber);

        if (e164Number == null) {
            Toast.makeText(this, "Invalid phone number format", Toast.LENGTH_SHORT).show();
            resetResendButton();
            return;
        }

        Log.d(TAG, "Attempting to resend OTP to: " + e164Number);

        PhoneAuthOptions.Builder optionsBuilder = PhoneAuthOptions.newBuilder(mAuth)
                .setPhoneNumber(e164Number)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(this)
                .setCallbacks(new PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                    @Override
                    public void onVerificationCompleted(@NonNull PhoneAuthCredential credential) {
                        Log.d(TAG, "Verification completed automatically");
                        // Auto verification (rare case)
                        String smsCode = credential.getSmsCode();
                        if (smsCode != null && smsCode.length() == 6) {
                            fillOTPFields(smsCode);
                        }
                    }

                    @Override
                    public void onVerificationFailed(@NonNull FirebaseException e) {
                        Log.e(TAG, "Verification failed: " + e.getMessage(), e);
                        Toast.makeText(Authentication.this,
                                "Failed to resend OTP: " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                        resetResendButton();
                    }

                    @Override
                    public void onCodeSent(@NonNull String verificationId,
                                           @NonNull PhoneAuthProvider.ForceResendingToken newToken) {
                        super.onCodeSent(verificationId, newToken);
                        Log.d(TAG, "New verification code sent. ID: " + verificationId);

                        // Update verification ID and resend token
                        mVerificationId = verificationId;
                        mResendToken = newToken;

                        Toast.makeText(Authentication.this, "OTP has been resent to your phone", Toast.LENGTH_SHORT).show();
                        clearOTPFields(); // Clear previous OTP input

                        // Don't call startResendCountdown() here - it's called from onClick
                    }
                });

        // Use existing resend token if available
        if (mResendToken != null) {
            optionsBuilder.setForceResendingToken(mResendToken);
        }

        // Actually send the verification code
        PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build());
    }

    // ✅ Start countdown immediately when screen loads (initial 60s wait)
    private void startInitialResendCountdown() {
        resendCode.setEnabled(false);
        final int[] secondsLeft = {60}; // 60 seconds countdown

        resendRunnable = new Runnable() {
            @Override
            public void run() {
                if (secondsLeft[0] > 0) {
                    resendCode.setText("Resend in " + secondsLeft[0] + "s");
                    secondsLeft[0]--;
                    resendHandler.postDelayed(this, 1000);
                } else {
                    // Enable resend after countdown
                    resendCode.setEnabled(true);
                    resendCode.setText("Resend Code");
                }
            }
        };

        resendHandler.post(resendRunnable);
    }

    // ✅ Countdown after manual resend (also 60s wait)
    private void startResendCountdown() {
        final int[] secondsLeft = {60}; // 60 seconds countdown

        resendRunnable = new Runnable() {
            @Override
            public void run() {
                if (secondsLeft[0] > 0) {
                    resendCode.setText("Resend in " + secondsLeft[0] + "s");
                    secondsLeft[0]--;
                    resendHandler.postDelayed(this, 1000);
                } else {
                    resetResendButton();
                }
            }
        };

        resendHandler.post(resendRunnable);
    }

    // ✅ Helper method to reset resend button
    private void resetResendButton() {
        resendCode.setEnabled(true);
        resendCode.setText("Resend Code");
        if (resendRunnable != null) {
            resendHandler.removeCallbacks(resendRunnable);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Clean up handler to prevent memory leaks
        if (resendHandler != null && resendRunnable != null) {
            resendHandler.removeCallbacks(resendRunnable);
        }
    }

    // Inner class
    public class GenericTextWatcher implements TextWatcher {
        private final EditText currentView;
        private final EditText nextView;
        private final EditText previousView;

        public GenericTextWatcher(EditText currentView, EditText nextView, EditText previousView) {
            this.currentView = currentView;
            this.nextView = nextView;
            this.previousView = previousView;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
            if (s.length() == 1 && nextView != null) {
                nextView.requestFocus();
            } else if (s.length() == 0 && previousView != null) {
                previousView.requestFocus();
            }
        }

        @Override
        public void afterTextChanged(Editable s) {}
    }
}