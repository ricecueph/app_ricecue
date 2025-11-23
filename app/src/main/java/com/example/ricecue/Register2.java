package com.example.ricecue;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.graphics.Color;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.StyleSpan;
import android.text.TextPaint;
import android.graphics.Typeface;
import android.graphics.Color;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.provider.MediaStore;
import android.widget.ImageView;

// Add these new imports
import android.graphics.Matrix;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

import java.util.HashMap;
import java.util.Map;

import com.google.firebase.FirebaseException;
import com.google.firebase.auth.PhoneAuthCredential;
import com.google.firebase.auth.PhoneAuthOptions;
import com.google.firebase.auth.PhoneAuthProvider;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.auth.FirebaseAuth;

import java.io.ByteArrayOutputStream;
import java.util.concurrent.TimeUnit;

import android.content.pm.PackageManager;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import android.Manifest;
import com.google.firebase.firestore.SetOptions;

public class Register2 extends AppCompatActivity {

    private static final String TAG = "Register2Activity";
    private static final int REQUEST_IMAGE_CAPTURE = 1;

    // UI Components

    private ImageView passcodeEyeIcon;
    private ImageView cpasscodeEyeIcon;
    private boolean isPasscodeVisible = false;
    private boolean isConfirmPasscodeVisible = false;

    private CardView uploadCardView;
    private AutoCompleteTextView actvFarmersID;
    private EditText etLandSize;
    private AutoCompleteTextView actvNumFields;
    private EditText etMobileNumber;
    private EditText passcode1, passcode2, passcode3, passcode4;
    private EditText cpasscode1, cpasscode2, cpasscode3, cpasscode4;
    private CheckBox termsTextView;
    private Button btnRegister;
    private ImageView previewImageView;
    private LinearLayout uploadInstructionsLayout;

    // Firebase instances
    private FirebaseFirestore db;
    private FirebaseStorage storage;
    private StorageReference storageRef;
    private FirebaseAuth mAuth;

    // ADD THESE MISSING VARIABLES
    private String mVerificationId;
    private PhoneAuthProvider.ForceResendingToken mResendToken;

    // Data storage
    private SharedPreferences sharedPreferences;
    private Uri selectedImageUri;
    private Bitmap capturedImageBitmap;
    private String userId;
    private Register.UserData userData;

    // Activity result launcher for image picker
    private ActivityResultLauncher<Intent> imagePickerLauncher;
    private static final int PERMISSION_REQUEST_CODE = 100;
    private File photoFile;
    private Uri photoUri;
    private static final String KEY_PHOTO_URI = "com.example.ricecue.photo_uri";


    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (photoUri != null) {
            // CORRECTED LINE: Save the photoUri, not the outState bundle
            outState.putParcelable(KEY_PHOTO_URI, photoUri);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_register2);


        // ADD THIS BLOCK TO RESTORE THE URI
        if (savedInstanceState != null) {
            photoUri = savedInstanceState.getParcelable(KEY_PHOTO_URI);
        }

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

//        // Handle window insets
//        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
//            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
//            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
//            return insets;
//        });

        // Initialize Firebase
        db = FirebaseFirestore.getInstance();
        storage = FirebaseStorage.getInstance();
        storageRef = storage.getReference();
        mAuth = FirebaseAuth.getInstance();

        // Get data from previous activity
        Intent intent = getIntent();
        userData = (Register.UserData) intent.getSerializableExtra("userData");
        userId = intent.getStringExtra("userId");

        // Initialize SharedPreferences
        sharedPreferences = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);

        // Initialize UI components
        initializeViews();

        // Setup passcode navigation
        setupPasscodeNavigation();

        // Setup Farmers ID dropdown
        setupFarmersIdDropdown();

        // Setup mobile number formatting
        setupMobileNumberFormatting();

        // Setup dropdown adapters
        setupDropdowns();

        // Setup image picker
        setupImagePicker();

        // Setup passcode navigation
        setupPasscodeNavigation();

        // Setup click listeners
        setupClickListeners();

        setupPasswordVisibilityToggles();

    }

    private void initializeViews() {
        uploadCardView = findViewById(R.id.uploadCardView);
        actvFarmersID = findViewById(R.id.actvFarmersID);
        etLandSize = findViewById(R.id.etLandSize);
        actvNumFields = findViewById(R.id.actvNumFields);
        etMobileNumber = findViewById(R.id.etMobileNumber);

        passcode1 = findViewById(R.id.passcode1);
        passcode2 = findViewById(R.id.passcode2);
        passcode3 = findViewById(R.id.passcode3);
        passcode4 = findViewById(R.id.passcode4);

        cpasscode1 = findViewById(R.id.cpasscode1);
        cpasscode2 = findViewById(R.id.cpasscode2);
        cpasscode3 = findViewById(R.id.cpasscode3);
        cpasscode4 = findViewById(R.id.cpasscode4);

        passcodeEyeIcon = findViewById(R.id.passcode_eyecon);
        cpasscodeEyeIcon = findViewById(R.id.cpasscode_eyecon);

        termsTextView = findViewById(R.id.termsTextView);
        btnRegister = findViewById(R.id.btnRegister);
        previewImageView = findViewById(R.id.previewImageView);
        uploadInstructionsLayout = findViewById(R.id.uploadInstructionsLayout);

        setupClickableTerms();

        setInitialPasscodeState();

        // Initialize upload card view state
        resetUploadCardView();
    }

    private void resetUploadCardView() {
        previewImageView.setVisibility(View.GONE);
        uploadInstructionsLayout.setVisibility(View.VISIBLE);
    }

    private void setupMobileNumberFormatting() {
        etMobileNumber.addTextChangedListener(new TextWatcher() {
            private boolean isFormatting = false;

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (isFormatting) return;

                isFormatting = true;
                String input = s.toString();

                // Remove all non-digit characters
                String digitsOnly = input.replaceAll("[^0-9]", "");

                // Remove +63 prefix if present and replace with 09
                if (digitsOnly.startsWith("63") && digitsOnly.length() >= 3) {
                    // Remove the 63 prefix and add 09
                    String withoutCountryCode = digitsOnly.substring(2);
                    // Check if it doesn't already start with 09
                    if (!withoutCountryCode.startsWith("09")) {
                        digitsOnly = "09" + withoutCountryCode;
                    } else {
                        digitsOnly = withoutCountryCode;
                    }
                }

                // Ensure it starts with 09
                if (!digitsOnly.isEmpty() && !digitsOnly.startsWith("09")) {
                    if (digitsOnly.startsWith("9")) {
                        digitsOnly = "0" + digitsOnly;
                    } else if (!digitsOnly.startsWith("0")) {
                        digitsOnly = "09" + digitsOnly;
                    }
                }

                // Limit to 11 digits maximum
                if (digitsOnly.length() > 11) {
                    digitsOnly = digitsOnly.substring(0, 11);
                }

                // Get current cursor position
                int cursorPosition = etMobileNumber.getSelectionStart();

                // Set the formatted text
                etMobileNumber.setText(digitsOnly);

                // Set cursor position to the end
                try {
                    etMobileNumber.setSelection(Math.min(cursorPosition, digitsOnly.length()));
                } catch (Exception e) {
                    etMobileNumber.setSelection(digitsOnly.length());
                }

                isFormatting = false;
            }
        });
    }

    private void setupFarmersIdDropdown() {
        String[] idTypeOptions = {
                "National ID",
                "ePhilID",
                "Senior Citizens ID",
                "Persons with Disability (PWD) ID",
                "Driver's License",
                "PhilHealth Card",
                "Pag-IBIG ID",
                "UMID",
                "Voter's ID/Certificate",
                "SSS ID",
                "TIN ID",
                "PRC ID",
                "Postal ID",
                "Passport",
                "Others"
        };
        ArrayAdapter<String> idTypeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, idTypeOptions);
        actvFarmersID.setAdapter(idTypeAdapter);
    }

    private void setInitialPasscodeState() {
        // Set icons to closed eye
        passcodeEyeIcon.setImageResource(R.drawable.ic_eye_off);
        cpasscodeEyeIcon.setImageResource(R.drawable.ic_eye_off);

        // Set input type to number (visible) by default
        int visibleInputType = android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_NORMAL;
        passcode1.setInputType(visibleInputType);
        passcode2.setInputType(visibleInputType);
        passcode3.setInputType(visibleInputType);
        passcode4.setInputType(visibleInputType);

        cpasscode1.setInputType(visibleInputType);
        cpasscode2.setInputType(visibleInputType);
        cpasscode3.setInputType(visibleInputType);
        cpasscode4.setInputType(visibleInputType);
        
        // Initially show the passcodes as visible
        isPasscodeVisible = true;
        isConfirmPasscodeVisible = true;
    }
    private void setupPasswordVisibilityToggles() {
        // Toggle for main passcode
        passcodeEyeIcon.setOnClickListener(v -> {
            isPasscodeVisible = !isPasscodeVisible;
            togglePasscodeVisibility(isPasscodeVisible, passcode1, passcode2, passcode3, passcode4, passcodeEyeIcon);
        });

        // Toggle for confirm passcode
        cpasscodeEyeIcon.setOnClickListener(v -> {
            isConfirmPasscodeVisible = !isConfirmPasscodeVisible;
            togglePasscodeVisibility(isConfirmPasscodeVisible, cpasscode1, cpasscode2, cpasscode3, cpasscode4, cpasscodeEyeIcon);
        });
    }

    private void togglePasscodeVisibility(boolean isVisible, EditText field1, EditText field2, EditText field3, EditText field4, ImageView eyeIcon) {
        int inputType = isVisible ?
                android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_NORMAL :
                android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD;

        // Update icon
        int iconResource = isVisible ? R.drawable.ic_eye : R.drawable.ic_eye_off;
        eyeIcon.setImageResource(iconResource);

        // Get current text for each field
        String text1 = field1.getText().toString();
        String text2 = field2.getText().toString();
        String text3 = field3.getText().toString();
        String text4 = field4.getText().toString();

        // Update input type for all fields
        field1.setInputType(inputType);
        field2.setInputType(inputType);
        field3.setInputType(inputType);
        field4.setInputType(inputType);

        // Set the text again to ensure proper display
        field1.setText(text1);
        field2.setText(text2);
        field3.setText(text3);
        field4.setText(text4);

        // Move cursor to the end of each field
        field1.setSelection(field1.getText().length());
        field2.setSelection(field2.getText().length());
        field3.setSelection(field3.getText().length());
        field4.setSelection(field4.getText().length());
    }

    // Enhanced image picker with better options
    private void openImagePicker() {
        // For debugging - let's try to proceed even if permission check fails
        Log.d(TAG, "Opening image picker...");

        String[] options = {"Take Photo", "Choose from Gallery", "Cancel"};

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Select Farmers ID Image")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0: // Camera
                            Log.d(TAG, "Camera option selected");
                            // Launch custom CameraOverlay instead of default camera
                            Intent overlayIntent = new Intent(Register2.this, CameraOverlay.class);
                            imagePickerLauncher.launch(overlayIntent);
                            break;

                        case 1: // Gallery
                            Log.d(TAG, "Gallery option selected");
                            openGallery();
                            break;

                        case 2: // Cancel
                            dialog.dismiss();
                            break;
                    }
                })
                .show();
    }

    private void testDirectAccess() {
        Log.d(TAG, "Testing direct camera/gallery access...");

        // Test camera
        Intent cameraIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (cameraIntent.resolveActivity(getPackageManager()) != null) {
            Log.d(TAG, "Camera intent is available");
            imagePickerLauncher.launch(cameraIntent);
        } else {
            Log.e(TAG, "Camera intent not available");

            // Test gallery instead
            Intent galleryIntent = new Intent(Intent.ACTION_GET_CONTENT);
            galleryIntent.setType("image/*");
            if (galleryIntent.resolveActivity(getPackageManager()) != null) {
                Log.d(TAG, "Gallery intent is available");
                imagePickerLauncher.launch(galleryIntent);
            } else {
                Log.e(TAG, "Gallery intent not available");
                Toast.makeText(this, "Neither camera nor gallery is available", Toast.LENGTH_LONG).show();
            }
        }
    }

    private boolean hasRequiredPermissions() {
        // For Android 6.0 and above, check runtime permissions
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            boolean cameraPermission = ContextCompat.checkSelfPermission(this, "android.permission.CAMERA") == PackageManager.PERMISSION_GRANTED;

            // For Android 13+ (API 33+), we don't need READ_EXTERNAL_STORAGE for gallery
            boolean storagePermission = true;
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
                storagePermission = ContextCompat.checkSelfPermission(this, "android.permission.READ_EXTERNAL_STORAGE") == PackageManager.PERMISSION_GRANTED;
            }

            Log.d(TAG, "Camera permission: " + cameraPermission);
            Log.d(TAG, "Storage permission: " + storagePermission);
            Log.d(TAG, "Android version: " + android.os.Build.VERSION.SDK_INT);

            return cameraPermission && storagePermission;
        } else {
            // For Android 5.x and below, permissions are granted at install time
            return true;
        }
    }

    private void requestPermissions() {
        // Determine which permissions we need based on Android version
        String[] permissionsToRequest;

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            // Android 13+: Only need camera permission for gallery access
            permissionsToRequest = new String[]{"android.permission.CAMERA"};
        } else {
            // Android 12 and below: Need both camera and storage
            permissionsToRequest = new String[]{
                    "android.permission.CAMERA",
                    "android.permission.READ_EXTERNAL_STORAGE"
            };
        }

        // Show explanation dialog first
        new AlertDialog.Builder(this)
                .setTitle("Permissions Required")
                .setMessage("This app needs permissions to:\n\n• Take photos of your Farmers ID\n• Select images from gallery\n\nPlease grant these permissions to continue.")
                .setPositiveButton("Grant Permissions", (dialog, which) -> {
                    ActivityCompat.requestPermissions(this, permissionsToRequest, PERMISSION_REQUEST_CODE);
                })
                .setNegativeButton("Skip Image Upload", (dialog, which) -> {
                    Toast.makeText(this, "You can register without uploading Farmers ID image", Toast.LENGTH_LONG).show();
                })
                .setCancelable(false)
                .show();
    }

    // A MORE ROBUST PERMISSION RESULT HANDLER
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == PERMISSION_REQUEST_CODE) {
            boolean allPermissionsGranted = true;
            for (int grantResult : grantResults) {
                if (grantResult != PackageManager.PERMISSION_GRANTED) {
                    allPermissionsGranted = false;
                    break;
                }
            }

            if (allPermissionsGranted) {
                Toast.makeText(this, "Permissions granted! You can now select an image.", Toast.LENGTH_SHORT).show();
                // Automatically open image picker after permissions are granted
                openImagePicker();
            } else {
                new AlertDialog.Builder(this)
                        .setTitle("Permissions Denied")
                        .setMessage("Camera or storage permission was denied. You can grant it in the app settings to use this feature.")
                        .setPositiveButton("Open Settings", (dialog, which) -> {
                            Intent intent = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                            intent.setData(Uri.fromParts("package", getPackageName(), null));
                            startActivity(intent);
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        }
    }

    private void openCamera() {
        Intent cameraIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (cameraIntent.resolveActivity(getPackageManager()) != null) {
            // Create the File where the photo should go
            photoFile = null;
            try {
                photoFile = createImageFile();
            } catch (IOException ex) {
                Log.e(TAG, "Error creating image file", ex);
                Toast.makeText(this, "Error creating image file.", Toast.LENGTH_SHORT).show();
                return; // Exit if file creation fails
            }

            // Continue only if the File was successfully created
            if (photoFile != null) {
                // Get the URI for the file and STORE IT in our instance variable
                photoUri = FileProvider.getUriForFile(this,
                        getPackageName() + ".fileprovider",
                        photoFile);

                cameraIntent.putExtra(MediaStore.EXTRA_OUTPUT, photoUri);
                imagePickerLauncher.launch(cameraIntent);
            }
        } else {
            Toast.makeText(this, "Camera not available", Toast.LENGTH_SHORT).show();
        }
    }

    private void openGallery() {
        Intent galleryIntent = new Intent(Intent.ACTION_GET_CONTENT);
        galleryIntent.setType("image/*");
        galleryIntent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/jpeg", "image/jpg", "image/png"});

        if (galleryIntent.resolveActivity(getPackageManager()) != null) {
            imagePickerLauncher.launch(galleryIntent);
        } else {
            Toast.makeText(this, "Gallery not available", Toast.LENGTH_SHORT).show();
        }
    }

    private File createImageFile() throws IOException {
        // Create an image file name
        String timeStamp = String.valueOf(System.currentTimeMillis());
        String imageFileName = "JPEG_" + timeStamp + "_";
        File storageDir = getExternalFilesDir("Pictures");

        if (storageDir != null && !storageDir.exists()) {
            storageDir.mkdirs();
        }

        return File.createTempFile(
                imageFileName,  /* prefix */
                ".jpg",         /* suffix */
                storageDir      /* directory */
        );
    }
    private void setupClickableTerms() {
        String fullText = "By creating an account you agree to the Terms and Conditions, and our Privacy Policy";
        SpannableString spannableString = new SpannableString(fullText);

        int termsStart = fullText.indexOf("Terms and Conditions");
        int termsEnd = termsStart + "Terms and Conditions".length();

        int privacyStart = fullText.indexOf("Privacy Policy");
        int privacyEnd = privacyStart + "Privacy Policy".length();

        spannableString.setSpan(new StyleSpan(Typeface.BOLD), termsStart, termsEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        spannableString.setSpan(new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                openTermsAndConditions();
            }

            @Override
            public void updateDrawState(TextPaint ds) {
                super.updateDrawState(ds);
                ds.setUnderlineText(false);
                ds.setColor(Color.parseColor("#136232"));
            }
        }, termsStart, termsEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        spannableString.setSpan(new StyleSpan(Typeface.BOLD), privacyStart, privacyEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        spannableString.setSpan(new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                openPrivacyPolicy();
            }

            @Override
            public void updateDrawState(TextPaint ds) {
                super.updateDrawState(ds);
                ds.setUnderlineText(false);
                ds.setColor(Color.parseColor("#136232"));
            }
        }, privacyStart, privacyEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        termsTextView.setText(spannableString);
        termsTextView.setMovementMethod(LinkMovementMethod.getInstance());
    }

    private void openTermsAndConditions() {
        // Show terms popup dialog
        showTermsPopup();
    }

    private void openPrivacyPolicy() {
        Toast.makeText(this, "Opening Privacy Policy", Toast.LENGTH_SHORT).show();
    }

    private void showTermsPopup() {
        // Create custom dialog
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
        View dialogView = getLayoutInflater().inflate(R.layout.activity_terms_popup, null);
        builder.setView(dialogView);

        android.app.AlertDialog dialog = builder.create();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        // Initialize views in popup
        TextView tvTitle = dialogView.findViewById(R.id.title);
        TextView tvAcceptanceContent = dialogView.findViewById(R.id.tvAcceptanceContent);
        TextView tvDescriptionContent = dialogView.findViewById(R.id.tvDescriptionContent);
        TextView tvObligationsContent = dialogView.findViewById(R.id.tvObligationsContent);
        TextView tvDataCollectionContent = dialogView.findViewById(R.id.tvDataCollectionContent);
        TextView tvStorageContent = dialogView.findViewById(R.id.tvStorageContent);
        TextView tvUserRightsContent = dialogView.findViewById(R.id.tvUserRightsContent);
        TextView tvIntellectualContent = dialogView.findViewById(R.id.tvIntellectualContent);
        TextView tvLiabilityContent = dialogView.findViewById(R.id.tvLiabilityContent);
        TextView tvContactIntro = dialogView.findViewById(R.id.tvContactIntro);

        CheckBox cbAgree = dialogView.findViewById(R.id.cbAgree);
        LinearLayout btnContinue = dialogView.findViewById(R.id.btnContinue);

        // Apply justified text to paragraph TextViews
        TextView[] paragraphs = new TextView[] {
                tvAcceptanceContent,
                tvDescriptionContent,
                tvObligationsContent,
                tvDataCollectionContent,
                tvStorageContent,
                tvUserRightsContent,
                tvIntellectualContent,
                tvLiabilityContent,
                tvContactIntro
        };

        for (TextView tv : paragraphs) {
            if (tv == null) continue;
            ViewGroup parent = (ViewGroup) tv.getParent();
            if (parent == null) continue;
            int index = parent.indexOfChild(tv);
            ViewGroup.LayoutParams lp = tv.getLayoutParams();
            WebView wv = createJustifiedWebView(tv.getText().toString());
            wv.setLayoutParams(lp);
            parent.removeViewAt(index);
            parent.addView(wv, index);
        }

        // Set up continue button
        btnContinue.setOnClickListener(v -> {
            if (cbAgree.isChecked()) {
                // Update the main checkbox
                termsTextView.setChecked(true);
                dialog.dismiss();
                Toast.makeText(this, "Terms accepted", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Please agree to the Terms and Conditions", Toast.LENGTH_SHORT).show();
            }
        });

        dialog.show();
    }

    private WebView createJustifiedWebView(String text) {
        WebView webView = new WebView(this);
        webView.setBackgroundColor(Color.TRANSPARENT);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(false);
        settings.setDefaultTextEncodingName("utf-8");
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(false);

        // Match TextView look-and-feel (font, color, size)
        String html = "<html><head>" +
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\" />" +
                "<style>" +
                "body{margin:0;padding:0;font-family:'Poppins', Arial, sans-serif;color:#333333;line-height:1.4;font-size:14px;text-align:justify;}" +
                "</style></head><body>" +
                text.replace("\n", "<br/>") +
                "</body></html>";
        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);

        // Layout params to match the original TextView
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        webView.setLayoutParams(lp);
        return webView;
    }

    private void setupDropdowns() {
        String[] numFieldsOptions = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "10+"};
        ArrayAdapter<String> numFieldsAdapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, numFieldsOptions);
        actvNumFields.setAdapter(numFieldsAdapter);
    }

    // REPLACE YOUR ENTIRE setupImagePicker METHOD WITH THIS
    private void setupImagePicker() {
        imagePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() != RESULT_OK) {
                        Log.d(TAG, "Image selection/capture was cancelled.");
                        photoUri = null; // Clear the URI if the user cancelled
                        return;
                    }

                    Uri imageUriResult = null;
                    Bitmap imageBitmapResult = null;
                    Intent data = result.getData();

                    // CASE 1: CAMERA OVERLAY - The URI will be in the result intent data.
                    if (data != null && data.getData() != null) {
                        imageUriResult = data.getData();
                        Log.d(TAG, "Image captured using CameraOverlay. URI: " + imageUriResult.toString());
                    }
                    // CASE 2: OLD CAMERA - The most reliable check is our restored photoUri.
                    else if (photoUri != null) {
                        imageUriResult = photoUri;
                        Log.d(TAG, "Image captured using old camera. URI: " + imageUriResult.toString());
                    }
                    // CASE 3: GALLERY - The URI will be in the result intent data.
                    else if (data != null && data.getData() != null) {
                        imageUriResult = data.getData();
                        Log.d(TAG, "Image selected from gallery. URI: " + imageUriResult.toString());
                    }
                    // CASE 3: FALLBACK (old camera apps) - A thumbnail bitmap is returned.
                    else if (data != null && data.getExtras() != null && data.getExtras().get("data") instanceof Bitmap) {
                        imageBitmapResult = (Bitmap) data.getExtras().get("data");
                        Log.d(TAG, "Image captured as thumbnail bitmap.");
                    }

                    // --- Now process the final result ---
                    if (imageUriResult != null) {
                        // For CameraOverlay images, skip validation since we know they're valid JPEGs
                        boolean isValid = true;
                        if (photoUri != null) { // Only validate old camera images, not CameraOverlay images
                            isValid = isValidImageType(imageUriResult) && isValidImageSize(imageUriResult);
                        }

                        if (isValid) {
                            this.selectedImageUri = imageUriResult; // Set class variable for upload
                            this.capturedImageBitmap = null;
                            previewImageView.setImageURI(this.selectedImageUri);
                            previewImageView.setVisibility(View.VISIBLE);
                            uploadInstructionsLayout.setVisibility(View.GONE);
                            Toast.makeText(this, "Image loaded successfully", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(this, "Invalid file type or size. Please select a JPEG/PNG image.", Toast.LENGTH_LONG).show();
                            this.selectedImageUri = null;
                        }
                    } else if (imageBitmapResult != null) {
                        this.capturedImageBitmap = compressBitmap(imageBitmapResult, 1024, 1024); // Set class variable
                        this.selectedImageUri = null;
                        previewImageView.setImageBitmap(this.capturedImageBitmap);
                        previewImageView.setVisibility(View.VISIBLE);
                        uploadInstructionsLayout.setVisibility(View.GONE);
                        Toast.makeText(this, "Image captured successfully", Toast.LENGTH_SHORT).show();
                    } else {
                        Log.w(TAG, "Could not resolve image from result.");
                        Toast.makeText(this, "Failed to load image.", Toast.LENGTH_SHORT).show();
                    }

                    // IMPORTANT: Clear the temporary photoUri after it has been processed.
                    photoUri = null;
                }
        );
    }

    private void setupPasscodeNavigation() {
        setupPasscodeField(passcode1, passcode2, null);
        setupPasscodeField(passcode2, passcode3, passcode1);
        setupPasscodeField(passcode3, passcode4, passcode2);
        setupPasscodeField(passcode4, null, passcode3);

        setupPasscodeField(cpasscode1, cpasscode2, null);
        setupPasscodeField(cpasscode2, cpasscode3, cpasscode1);
        setupPasscodeField(cpasscode3, cpasscode4, cpasscode2);
        setupPasscodeField(cpasscode4, null, cpasscode3);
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

    private void startImageSelectionFlow() {
        if (hasRequiredPermissions()) {
            // If we already have permissions, open the picker directly
            openImagePicker();
        } else {
            // Otherwise, request permissions from the user
            requestPermissions();
        }
    }

    private void handleRegistration() {
        if (validateInputs()) {
            btnRegister.setEnabled(false);
            btnRegister.setText("Sending Code...");

            String phoneNumber = etMobileNumber.getText().toString().trim();

            // Format the number to E.164 format for Firebase (e.g., +639171234567)
            String formattedPhoneNumber = formatMobileNumber(phoneNumber);

            Log.d(TAG, "Starting phone verification for: " + formattedPhoneNumber);

            startPhoneNumberVerification(formattedPhoneNumber);
        }
    }

    private void startPhoneNumberVerification(String phoneNumber) {
        try {
            Log.d(TAG, "Building PhoneAuthOptions for: " + phoneNumber);
            PhoneAuthOptions options =
                    PhoneAuthOptions.newBuilder(mAuth)
                            .setPhoneNumber(phoneNumber)
                            .setTimeout(60L, TimeUnit.SECONDS)
                            .setActivity(this)
                            .setCallbacks(mVerificationCallbacks)
                            .build();
            PhoneAuthProvider.verifyPhoneNumber(options);
            Log.d(TAG, "Phone verification initiated");
        } catch (Exception e) {
            Log.e(TAG, "Error starting phone verification", e);
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
            btnRegister.setEnabled(true);
            btnRegister.setText("Register");
        }
    }

    private final PhoneAuthProvider.OnVerificationStateChangedCallbacks mVerificationCallbacks =
            new PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

                @Override
                public void onVerificationCompleted(@NonNull PhoneAuthCredential credential) {
                    Log.d(TAG, "onVerificationCompleted - Auto verification successful");
                    // For instant verification (won't happen often in test environment)
                    Toast.makeText(Register2.this, "Phone verified automatically!", Toast.LENGTH_SHORT).show();
                }

                @Override
                public void onVerificationFailed(@NonNull FirebaseException e) {
                    Log.e(TAG, "═══════════════════════════════════════════════════════════");
                    Log.e(TAG, "Phone Verification Failed");
                    Log.e(TAG, "═══════════════════════════════════════════════════════════");
                    Log.e(TAG, "Error class: " + e.getClass().getSimpleName());
                    Log.e(TAG, "Error message: " + e.getMessage());
                    Log.e(TAG, "Full error: ", e);

                    String errorMessage = "Verification failed. ";
                    String errorMsg = e.getMessage() != null ? e.getMessage() : "";

                    // Check error message for specific Firebase error patterns
                    if (errorMsg != null && !errorMsg.isEmpty()) {
                        String lowerMsg = errorMsg.toLowerCase();

                        // Check for blocked device/IP errors
                        if (lowerMsg.contains("blocked") || lowerMsg.contains("block") ||
                                lowerMsg.contains("we have blocked") || lowerMsg.contains("your device")) {
                            errorMessage = "Device/IP blocked due to too many requests. Please wait 24 hours or try using a different network.";
                            Log.e(TAG, "⚠️ DEVICE BLOCKED: Firebase has blocked this device/IP");
                            Log.e(TAG, "SOLUTION: Wait 24 hours, use a different network, or contact Firebase support");
                        }
                        // Check for quota exceeded errors
                        else if (lowerMsg.contains("quota") || lowerMsg.contains("exceeded") ||
                                lowerMsg.contains("quota_exceeded")) {
                            errorMessage = "SMS quota exceeded. Please try again later or contact support.";
                            Log.e(TAG, "⚠️ QUOTA EXCEEDED: Firebase SMS quota has been exceeded");
                            Log.e(TAG, "SOLUTION: Wait for quota to reset or upgrade Firebase plan");
                        }
                        // Check for too many requests errors
                        else if (lowerMsg.contains("too_many_requests") ||
                                lowerMsg.contains("too many") ||
                                lowerMsg.contains("rate limit") ||
                                lowerMsg.contains("rate_limit")) {
                            errorMessage = "Too many verification requests. Please wait a few minutes and try again.";
                            Log.e(TAG, "⚠️ TOO MANY REQUESTS: Rate limit exceeded");
                            Log.e(TAG, "SOLUTION: Wait 5-10 minutes before trying again");
                        }
                        // Check for invalid phone number
                        else if (lowerMsg.contains("invalid_phone_number") ||
                                lowerMsg.contains("invalid phone") ||
                                lowerMsg.contains("invalid number")) {
                            errorMessage = "Invalid phone number format. Please check and try again.";
                            Log.e(TAG, "⚠️ INVALID PHONE NUMBER: Phone number format is incorrect");
                        }
                        // Check for session expired
                        else if (lowerMsg.contains("session_expired") ||
                                lowerMsg.contains("session expired")) {
                            errorMessage = "Verification session expired. Please try again.";
                            Log.e(TAG, "⚠️ SESSION EXPIRED: Verification session has expired");
                        }
                        // Check for app not authorized
                        else if (lowerMsg.contains("app_not_authorized") ||
                                lowerMsg.contains("app not authorized")) {
                            errorMessage = "App not authorized. Please contact support.";
                            Log.e(TAG, "⚠️ APP NOT AUTHORIZED: App needs to be authorized in Firebase Console");
                        }
                        // Check for missing phone number
                        else if (lowerMsg.contains("missing_phone_number") ||
                                lowerMsg.contains("missing phone")) {
                            errorMessage = "Phone number is required. Please enter a valid phone number.";
                            Log.e(TAG, "⚠️ MISSING PHONE NUMBER: Phone number is missing");
                        }
                        // Check for captcha errors
                        else if (lowerMsg.contains("captcha") || lowerMsg.contains("recaptcha")) {
                            errorMessage = "CAPTCHA verification failed. This usually means:\n" +
                                    "1. App SHA fingerprints not registered in Firebase Console\n" +
                                    "2. Network connectivity issues\n" +
                                    "3. Too many verification attempts\n\n" +
                                    "Please check Firebase Console configuration or try again later.";
                            Log.e(TAG, "⚠️ CAPTCHA ERROR: CAPTCHA verification failed");
                            Log.e(TAG, "SOLUTION: Add SHA-1 and SHA-256 fingerprints to Firebase Console");
                            Log.e(TAG, "Get SHA-1: gradlew signingReport (Windows) or ./gradlew signingReport (Mac/Linux)");

                            // Show a more detailed dialog for CAPTCHA errors
                            showCaptchaErrorDialog();
                            return; // Don't show toast, dialog will handle it
                        }
                        // Generic error
                        else {
                            errorMessage = "Verification failed: " + errorMsg;
                            Log.e(TAG, "⚠️ UNKNOWN ERROR: " + errorMsg);
                        }
                    } else {
                        errorMessage = "Verification failed. Please try again.";
                        Log.e(TAG, "⚠️ UNKNOWN ERROR: No error message provided");
                    }

                    Log.e(TAG, "Displaying error to user: " + errorMessage);
                    Log.e(TAG, "═══════════════════════════════════════════════════════════");

                    Toast.makeText(Register2.this, errorMessage, Toast.LENGTH_LONG).show();
                    btnRegister.setEnabled(true);
                    btnRegister.setText("Register");
                }

                @Override
                public void onCodeSent(@NonNull String verificationId, @NonNull PhoneAuthProvider.ForceResendingToken token) {
                    Log.d(TAG, "onCodeSent - Verification ID: " + verificationId);

                    // Store verification details
                    mVerificationId = verificationId;
                    mResendToken = token;

                    Toast.makeText(Register2.this, "Verification code sent to your phone!", Toast.LENGTH_SHORT).show();

                    // Create the intent to go to the Authentication screen
                    Intent intent = new Intent(Register2.this, Authentication.class);

                    // --- BUNDLE ALL DATA TO PASS TO THE NEXT SCREEN ---
                    intent.putExtra("verification_id", verificationId);
                    intent.putExtra("userData", userData);
                    intent.putExtra("idType", actvFarmersID.getText().toString().trim());
                    intent.putExtra("landSize", etLandSize.getText().toString().trim());
                    intent.putExtra("numFields", actvNumFields.getText().toString().trim());
                    intent.putExtra("mobile_number", etMobileNumber.getText().toString().trim());
                    intent.putExtra("passcode", getPasscode());
                    intent.putExtra("termsAccepted", termsTextView.isChecked());
                    intent.putExtra("is_registration_flow", true);

                    // Pass the image URI as a String (use selectedImageUri which persists)
                    if (selectedImageUri != null) {
                        intent.putExtra("imageUriString", selectedImageUri.toString());
                        Log.d(TAG, "Passing image URI: " + selectedImageUri.toString());
                    }

                    startActivity(intent);

                    // Re-enable the button in case the user navigates back
                    btnRegister.setEnabled(true);
                    btnRegister.setText("Register");
                }
            };

    protected void setupClickListeners() {
        uploadCardView.setOnClickListener(v -> startImageSelectionFlow());
        btnRegister.setOnClickListener(v -> handleRegistration()); // This is the key change
        actvNumFields.setOnClickListener(v -> actvNumFields.showDropDown());
        actvFarmersID.setOnClickListener(v -> actvFarmersID.showDropDown());
    }


    // Image validation methods
    private boolean isValidImageType(Uri uri) {
        String mimeType = getContentResolver().getType(uri);
        return mimeType != null && (
                mimeType.equals("image/jpeg") ||
                        mimeType.equals("image/jpg") ||
                        mimeType.equals("image/png")
        );
    }


    private boolean isValidImageSize(Uri uri) {
        try {
            InputStream inputStream = getContentResolver().openInputStream(uri);
            if (inputStream == null) return false;

            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(inputStream, null, options);
            inputStream.close();

            // Check if image dimensions are reasonable (not too large)
            int maxDimension = 4096; // 4K max
            return options.outWidth <= maxDimension && options.outHeight <= maxDimension;

        } catch (Exception e) {
            Log.e(TAG, "Error checking image size", e);
            return false;
        }
    }

    // Image compression method
    private Bitmap compressBitmap(Bitmap original, int maxWidth, int maxHeight) {
        if (original == null) return null;

        int width = original.getWidth();
        int height = original.getHeight();

        // If image is already smaller than max dimensions, return as is
        if (width <= maxWidth && height <= maxHeight) {
            return original;
        }

        // Calculate scale factor
        float scaleWidth = ((float) maxWidth) / width;
        float scaleHeight = ((float) maxHeight) / height;
        float scale = Math.min(scaleWidth, scaleHeight);

        // Create transformation matrix
        Matrix matrix = new Matrix();
        matrix.postScale(scale, scale);

        // Create scaled bitmap
        try {
            return Bitmap.createBitmap(original, 0, 0, width, height, matrix, false);
        } catch (OutOfMemoryError e) {
            Log.e(TAG, "Out of memory while compressing bitmap", e);
            return original; // Return original if compression fails
        }
    }

    // Migration method to update existing phone numbers in Firestore
    private void migratePhoneNumbers() {
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        db.collection("users")
                .get()
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        for (QueryDocumentSnapshot document : task.getResult()) {
                            String phoneNumber = document.getString("phoneNumber");

                            if (phoneNumber != null && phoneNumber.startsWith("+63")) {
                                // Convert +639065429497 to 09065429497
                                String newPhoneNumber = "0" + phoneNumber.substring(3);

                                // Update the document
                                db.collection("users")
                                        .document(document.getId())
                                        .update("phoneNumber", newPhoneNumber)
                                        .addOnSuccessListener(aVoid -> {
                                            Log.d(TAG, "Phone number updated for user: " + document.getId());
                                        })
                                        .addOnFailureListener(e -> {
                                            Log.w(TAG, "Error updating phone number", e);
                                        });
                            }
                        }
                    } else {
                        Log.w(TAG, "Error getting documents.", task.getException());
                    }
                });
    }


    // Updated validateInputs() method with ID type validation
    private boolean validateInputs() {
        String idType = actvFarmersID.getText().toString().trim();
        if (idType.isEmpty()) {
            Toast.makeText(this, "Please select an ID type", Toast.LENGTH_SHORT).show();
            actvFarmersID.requestFocus();
            return false;
        }

        String landSizeInput = etLandSize.getText().toString().trim();
        if (landSizeInput.isEmpty()) {
            Toast.makeText(this, "Please enter land size", Toast.LENGTH_SHORT).show();
            etLandSize.requestFocus();
            return false;
        }

        if (actvNumFields.getText().toString().trim().isEmpty()) {
            Toast.makeText(this, "Please select No. of fields", Toast.LENGTH_SHORT).show();
            actvNumFields.requestFocus();
            return false;
        }

        String mobileNumber = etMobileNumber.getText().toString().trim();
        if (mobileNumber.isEmpty()) {
            Toast.makeText(this, "Please enter mobile number", Toast.LENGTH_SHORT).show();
            etMobileNumber.requestFocus();
            return false;
        }

        // Validate mobile number format (must be exactly 11 digits and start with 09)
        if (mobileNumber.length() != 11) {
            Toast.makeText(this, "Mobile number must be exactly 11 digits", Toast.LENGTH_SHORT).show();
            etMobileNumber.requestFocus();
            return false;
        }

        if (!mobileNumber.startsWith("09")) {
            Toast.makeText(this, "Mobile number must start with 09", Toast.LENGTH_SHORT).show();
            etMobileNumber.requestFocus();
            return false;
        }

        // Check if all characters are digits
        if (!mobileNumber.matches("\\d{11}")) {
            Toast.makeText(this, "Mobile number must contain only digits", Toast.LENGTH_SHORT).show();
            etMobileNumber.requestFocus();
            return false;
        }

        String passcode = getPasscode();
        if (passcode.length() != 4) {
            Toast.makeText(this, "Please enter complete 4-digit passcode", Toast.LENGTH_SHORT).show();
            passcode1.requestFocus();
            return false;
        }

        String confirmPasscode = getConfirmPasscode();
        if (confirmPasscode.length() != 4) {
            Toast.makeText(this, "Please enter complete 4-digit confirm passcode", Toast.LENGTH_SHORT).show();
            cpasscode1.requestFocus();
            return false;
        }

        if (!passcode.equals(confirmPasscode)) {
            Toast.makeText(this, "Passcodes do not match", Toast.LENGTH_SHORT).show();
            cpasscode1.requestFocus();
            return false;
        }

        if (!termsTextView.isChecked()) {
            Toast.makeText(this, "Please accept terms and conditions", Toast.LENGTH_SHORT).show();
            return false;
        }

        return true;
    }


    private String getPasscode() {
        return passcode1.getText().toString() +
                passcode2.getText().toString() +
                passcode3.getText().toString() +
                passcode4.getText().toString();
    }

    private String getConfirmPasscode() {
        return cpasscode1.getText().toString() +
                cpasscode2.getText().toString() +
                cpasscode3.getText().toString() +
                cpasscode4.getText().toString();
    }


    private String formatMobileNumber(String mobileNumber) {
        // Convert 09xxxxxxxxx to +639xxxxxxxxx for Firebase
        if (mobileNumber.startsWith("09")) {
            return "+63" + mobileNumber.substring(1);
        }
        return "+63" + mobileNumber; // fallback
    }

    private void showCaptchaErrorDialog() {
        new AlertDialog.Builder(this)
                .setTitle("CAPTCHA Verification Failed")
                .setMessage("Phone verification requires CAPTCHA, but it failed. Common causes:\n\n" +
                        "• App SHA-1/SHA-256 fingerprints not registered in Firebase Console\n" +
                        "• Network connectivity issues\n" +
                        "• Too many verification attempts\n\n" +
                        "For developers:\n" +
                        "1. Get SHA-1: Run 'gradlew signingReport' in terminal\n" +
                        "2. Add SHA-1 and SHA-256 to Firebase Console > Project Settings > Your App\n" +
                        "3. Wait a few minutes for changes to propagate\n\n" +
                        "For users:\n" +
                        "• Check your internet connection\n" +
                        "• Wait a few minutes and try again\n" +
                        "• Contact support if the issue persists")
                .setPositiveButton("Try Again", (dialog, which) -> {
                    dialog.dismiss();
                    btnRegister.setEnabled(true);
                    btnRegister.setText("Register");
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    dialog.dismiss();
                    btnRegister.setEnabled(true);
                    btnRegister.setText("Register");
                })
                .setCancelable(true)
                .show();
    }

    private void navigateToLogin() {
        Intent intent = new Intent(Register2.this, Login.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }


    @Override
    public void onBackPressed() {
        super.onBackPressed();
    }
}