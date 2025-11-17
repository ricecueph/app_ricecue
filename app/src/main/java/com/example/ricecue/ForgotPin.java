package com.example.ricecue;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

public class ForgotPin extends AppCompatActivity {

    // UI Components
    EditText code1, code2, code3, code4;
    EditText ccode1, ccode2, ccode3, ccode4;
    Button resetButton;

    // Firebase Services
    private FirebaseFirestore db;
    private FirebaseAuth mAuth;
    private String mobileNumber;
    private String userId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_forgot_pin);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // Initialize Firebase services
        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Get mobile number from intent
        mobileNumber = getIntent().getStringExtra("mobile_number");
        if (mobileNumber == null) {
            Toast.makeText(this, "Mobile number not found. Please try again.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Initialize UI components
        code1 = findViewById(R.id.code1);
        code2 = findViewById(R.id.code2);
        code3 = findViewById(R.id.code3);
        code4 = findViewById(R.id.code4);
        ccode1 = findViewById(R.id.ccode1);
        ccode2 = findViewById(R.id.ccode2);
        ccode3 = findViewById(R.id.ccode3);
        ccode4 = findViewById(R.id.ccode4);
        resetButton = findViewById(R.id.loginButton);

        // Setup passcode navigation
        setupPasscodeNavigation();

        // Reset button click handler
        resetButton.setOnClickListener(v -> {
            String newPasscode = code1.getText().toString() +
                    code2.getText().toString() +
                    code3.getText().toString() +
                    code4.getText().toString();

            String confirmPasscode = ccode1.getText().toString() +
                    ccode2.getText().toString() +
                    ccode3.getText().toString() +
                    ccode4.getText().toString();

            if (newPasscode.length() != 4) {
                Toast.makeText(this, "Please enter a 4-digit passcode", Toast.LENGTH_SHORT).show();
                return;
            }

            if (confirmPasscode.length() != 4) {
                Toast.makeText(this, "Please confirm your passcode", Toast.LENGTH_SHORT).show();
                return;
            }

            if (!newPasscode.equals(confirmPasscode)) {
                Toast.makeText(this, "Passcodes do not match", Toast.LENGTH_SHORT).show();
                return;
            }

            // Find user and update passcode
            updateUserPasscode(newPasscode);
        });
    }

    private void setupPasscodeNavigation() {
        setupPasscodeField(code1, code2, null);
        setupPasscodeField(code2, code3, code1);
        setupPasscodeField(code3, code4, code2);
        setupPasscodeField(code4, ccode1, code3);

        setupPasscodeField(ccode1, ccode2, code4);
        setupPasscodeField(ccode2, ccode3, ccode1);
        setupPasscodeField(ccode3, ccode4, ccode2);
        setupPasscodeField(ccode4, null, ccode3);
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

    private void updateUserPasscode(String newPasscode) {
        resetButton.setEnabled(false);
        resetButton.setText("Updating...");

        // Find user by mobile number
        db.collection("users")
                .whereEqualTo("mobileNumber", Long.parseLong(mobileNumber))
                .get()
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        QuerySnapshot querySnapshot = task.getResult();
                        if (querySnapshot != null && !querySnapshot.isEmpty()) {
                            DocumentSnapshot document = querySnapshot.getDocuments().get(0);
                            userId = document.getId();

                            // Update passcode in Firestore
                            db.collection("users").document(userId)
                                    .update("passcode", newPasscode)
                                    .addOnSuccessListener(aVoid -> {
                                        Log.d("ForgotPin", "Passcode updated successfully");
                                        Toast.makeText(ForgotPin.this, "Passcode updated successfully!", Toast.LENGTH_SHORT).show();

                                        // Navigate to login
                                        Intent intent = new Intent(ForgotPin.this, Login.class);
                                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                        startActivity(intent);
                                        finish();
                                    })
                                    .addOnFailureListener(e -> {
                                        Log.e("ForgotPin", "Failed to update passcode", e);
                                        Toast.makeText(ForgotPin.this, "Failed to update passcode. Please try again.", Toast.LENGTH_SHORT).show();
                                        resetButton.setEnabled(true);
                                        resetButton.setText("Reset PIN");
                                    });
                        } else {
                            Toast.makeText(ForgotPin.this, "User not found. Please try again.", Toast.LENGTH_SHORT).show();
                            resetButton.setEnabled(true);
                            resetButton.setText("Reset PIN");
                        }
                    } else {
                        Log.e("ForgotPin", "Error finding user", task.getException());
                        Toast.makeText(ForgotPin.this, "Error finding user. Please try again.", Toast.LENGTH_SHORT).show();
                        resetButton.setEnabled(true);
                        resetButton.setText("Reset PIN");
                    }
                });
    }
}