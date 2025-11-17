package com.example.ricecue;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.view.MotionEvent;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.PhoneAuthCredential;
import com.google.firebase.auth.PhoneAuthOptions;
import com.google.firebase.auth.PhoneAuthProvider;
import com.google.firebase.FirebaseException;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import com.bumptech.glide.Glide;

import androidx.annotation.NonNull;

import java.util.concurrent.TimeUnit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Edit_Profile extends AppCompatActivity {

	private static final String TAG = "Edit_Profile";

	// Firebase
	private FirebaseAuth mAuth;
	private FirebaseFirestore db;
	private FirebaseStorage storage;
	private StorageReference storageRef;
	private SharedPreferences sharedPreferences;
	private String userId;

	// Image picking
	private ActivityResultLauncher<String> pickImageLauncher;

	// Top profile views
	private LinearLayout backButton;
	private ImageView profileImageView;
	private View profilePictureContainer;
	private TextView mobileNumberDisplay;
	private TextView userNameDisplay;

	// Change Name section
	private LinearLayout btnChangeName;
	private LinearLayout changeNameContent;
	private EditText etFirstName;
	private EditText etMiddleName;
	private EditText etLastName;
	private LinearLayout saveNameButton;

	// Change Address section
	private LinearLayout btnChangeAddress;
	private LinearLayout changeAddressContent;
	private EditText etStreet;
	private AutoCompleteTextView etBarangay;
	private ImageView dropdownBarangayIcon;
	private LinearLayout saveAddressButton;

	// Change Mobile section
	private LinearLayout btnChangeMobile;
	private LinearLayout changeMobileContent;
	private EditText etMobile;
	private LinearLayout saveMobileButton;

	// Edit Land Size section
	private LinearLayout btnEditLandSize;
	private LinearLayout editLandSizeContent;
	private EditText etLandSize;
	private LinearLayout saveLandSizeButton;

	// Edit Rice Fields section
	private LinearLayout btnEditRiceFields;
	private LinearLayout editRiceFieldsContent;
	private AutoCompleteTextView actvNumFields;
	private ImageView dropdownNumFieldsIcon;
	private LinearLayout saveRiceFieldsButton;

	// Barangay list
	private final String[] barangays = {
			"Alitao", "Alsam Ibaba", "Alsam Ilaya", "Alupay", "Angeles Zone I", "Angeles Zone II",
			"Angeles Zone III", "Angeles Zone IV", "Angustias Zone I", "Angustias Zone II", "Angustias Zone III",
			"Angustias Zone IV", "Anos", "Ayaas", "Baguio", "Banilad", "Bukal Ibaba", "Bukal Ilaya",
			"Calantas", "Calumpang", "Camaysa", "Dapdap", "Domoit Kanluran", "Domoit Silangan", "Gibanga",
			"Ibas", "Ilasan Ibaba", "Ilasan Ilaya", "Ipilan", "Isabang", "Katigan Kanluran", "Katigan Silangan",
			"Lakawan", "Lalo", "Lawigue", "Lita", "Malaoa", "Masin", "Mate", "Mateuna", "Mayowe",
			"Nangka Ibaba", "Nangka Ilaya", "Opias", "Ibabang Palale", "Ilayang Palale", "Kanlurang Palale",
			"Silangang Palale", "Pandakaki", "Pook", "Potol", "San Diego Zone I", "San Diego Zone II",
			"San Diego Zone III", "San Diego Zone IV", "San Isidro Zone I", "San Isidro Zone II",
			"San Isidro Zone III", "San Isidro Zone IV", "San Roque Zone I", "San Roque Zone II",
			"Talolong", "Tamlong", "Tongko", "Valencia", "Wakas"
	};

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		EdgeToEdge.enable(this);
		setContentView(R.layout.activity_edit_profile);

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
		storage = FirebaseStorage.getInstance();
		storageRef = storage.getReference();
		sharedPreferences = getSharedPreferences("RiceCuePrefs", MODE_PRIVATE);

		bindViews();
		setupImagePicker();
		setupExpandableSections();
		decorateHeaderInteractions();
		setupAdaptersAndInputs();
		setupSaveActions();
		setupBackNavigation();

		// Load user data from Firestore
		loadUserData();
	}

	private void bindViews() {
		backButton = findViewById(R.id.backButton);
		profileImageView = findViewById(R.id.profile_image);
		profilePictureContainer = findViewById(R.id.profile_picture_container);
		mobileNumberDisplay = findViewById(R.id.mobilenumber);
		userNameDisplay = findViewById(R.id.userName);

		// Name
		btnChangeName = findViewById(R.id.btnChangeName);
		changeNameContent = findViewById(R.id.change_name_content);
		etFirstName = findViewById(R.id.edit_first_name);
		etMiddleName = findViewById(R.id.edit_middle_name);
		etLastName = findViewById(R.id.edit_last_name);
		saveNameButton = findViewById(R.id.save_name_button);

		// Address
		btnChangeAddress = findViewById(R.id.btnChangeAddress);
		changeAddressContent = findViewById(R.id.change_address_content);
		etStreet = findViewById(R.id.edit_street);
		etBarangay = findViewById(R.id.edit_barangay);
		dropdownBarangayIcon = findViewById(R.id.dropdownBarangayIcon);
		saveAddressButton = findViewById(R.id.save_address_button);

		// Mobile
		btnChangeMobile = findViewById(R.id.btnChangeMobile);
		changeMobileContent = findViewById(R.id.change_mobile_content);
		etMobile = findViewById(R.id.edit_mobile);
		saveMobileButton = findViewById(R.id.save_mobile_button);

		// Land size
		btnEditLandSize = findViewById(R.id.btnEditLandSize);
		editLandSizeContent = findViewById(R.id.edit_landsize_content);
		etLandSize = findViewById(R.id.etLandSize);
		saveLandSizeButton = findViewById(R.id.save_landsize_button);

		// Rice fields
		btnEditRiceFields = findViewById(R.id.btnEditRiceFields);
		editRiceFieldsContent = findViewById(R.id.edit_ricefields_content);
		actvNumFields = findViewById(R.id.actvNumFields);
		dropdownNumFieldsIcon = findViewById(R.id.dropdownNumFieldsIcon);
		saveRiceFieldsButton = findViewById(R.id.save_ricefields_button);
	}

	private void setupImagePicker() {
		pickImageLauncher = registerForActivityResult(
				new ActivityResultContracts.GetContent(),
				new ActivityResultCallback<Uri>() {
					@Override
					public void onActivityResult(Uri uri) {
						if (uri != null && profileImageView != null) {
							// Display the image immediately for better UX
							profileImageView.setImageURI(uri);

							// Upload to Firebase Storage
							uploadProfilePicture(uri);
						}
					}
				}
		);

		View.OnClickListener pickImageClickListener = v -> {
			if (pickImageLauncher != null) {
				pickImageLauncher.launch("image/*");
			}
		};

		if (profilePictureContainer != null) profilePictureContainer.setOnClickListener(pickImageClickListener);
		if (profileImageView != null) profileImageView.setOnClickListener(pickImageClickListener);
	}

	/**
	 * ✅ UPLOAD PROFILE PICTURE TO FIREBASE STORAGE
	 * Uploads the selected image and saves the URL to Firestore
	 */
	private void uploadProfilePicture(Uri imageUri) {
		if (userId == null) {
			Toast.makeText(this, "Error: User not logged in", Toast.LENGTH_SHORT).show();
			return;
		}

		Toast.makeText(this, "Uploading profile picture...", Toast.LENGTH_SHORT).show();
		Log.d(TAG, "Starting profile picture upload for user: " + userId);

		// Create a unique filename using user ID
		String fileName = "profile_" + userId + "_" + System.currentTimeMillis() + ".jpg";
		StorageReference profileImageRef = storageRef.child("profile_pictures/" + fileName);

		// Upload the file
		profileImageRef.putFile(imageUri)
				.addOnProgressListener(taskSnapshot -> {
					// Optional: Show upload progress
					double progress = (100.0 * taskSnapshot.getBytesTransferred()) / taskSnapshot.getTotalByteCount();
					Log.d(TAG, "Upload progress: " + (int) progress + "%");
				})
				.addOnSuccessListener(taskSnapshot -> {
					Log.d(TAG, "Profile picture uploaded successfully");

					// Get the download URL
					profileImageRef.getDownloadUrl()
							.addOnSuccessListener(downloadUri -> {
								String imageUrl = downloadUri.toString();
								Log.d(TAG, "Download URL obtained: " + imageUrl);

								// Save URL to Firestore
								saveProfilePictureUrl(imageUrl);
							})
							.addOnFailureListener(e -> {
								Log.e(TAG, "Failed to get download URL", e);
								Toast.makeText(Edit_Profile.this, "Failed to get image URL", Toast.LENGTH_SHORT).show();
							});
				})
				.addOnFailureListener(e -> {
					Log.e(TAG, "Failed to upload profile picture", e);
					Toast.makeText(this, "Failed to upload image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
				});
	}

	/**
	 * ✅ SAVE PROFILE PICTURE URL TO FIRESTORE
	 * Updates the user document with the new profile picture URL
	 */
	private void saveProfilePictureUrl(String imageUrl) {
		if (userId == null) {
			return;
		}

		Map<String, Object> updates = new HashMap<>();
		updates.put("profilePictureUrl", imageUrl);

		db.collection("users").document(userId).update(updates)
				.addOnSuccessListener(aVoid -> {
					Log.d(TAG, "Profile picture URL saved to Firestore");
					Toast.makeText(this, "Profile picture updated successfully!", Toast.LENGTH_SHORT).show();
				})
				.addOnFailureListener(e -> {
					Log.e(TAG, "Failed to save profile picture URL", e);
					Toast.makeText(this, "Failed to save profile picture", Toast.LENGTH_SHORT).show();
				});
	}

	private void setupExpandableSections() {
		final AutoTransition transition = new AutoTransition();
		transition.setDuration(150);

		if (btnChangeName != null) {
			btnChangeName.setOnClickListener(v -> {
				playHeaderClickIconAnim(btnChangeName);
				toggleSection(changeNameContent, transition);
			});
		}
		if (btnChangeAddress != null) {
			btnChangeAddress.setOnClickListener(v -> {
				playHeaderClickIconAnim(btnChangeAddress);
				toggleSection(changeAddressContent, transition);
			});
		}
		if (btnChangeMobile != null) {
			btnChangeMobile.setOnClickListener(v -> {
				playHeaderClickIconAnim(btnChangeMobile);
				toggleSection(changeMobileContent, transition);
			});
		}
		if (btnEditLandSize != null) {
			btnEditLandSize.setOnClickListener(v -> {
				playHeaderClickIconAnim(btnEditLandSize);
				toggleSection(editLandSizeContent, transition);
			});
		}
		if (btnEditRiceFields != null) {
			btnEditRiceFields.setOnClickListener(v -> {
				playHeaderClickIconAnim(btnEditRiceFields);
				toggleSection(editRiceFieldsContent, transition);
			});
		}
	}

	private void decorateHeaderInteractions() {
		applyInteractiveFeedback(btnChangeName);
		applyInteractiveFeedback(btnChangeAddress);
		applyInteractiveFeedback(btnChangeMobile);
		applyInteractiveFeedback(btnEditLandSize);
		applyInteractiveFeedback(btnEditRiceFields);
	}

	@SuppressLint("ClickableViewAccessibility")
	private void applyInteractiveFeedback(LinearLayout header) {
		if (header == null) return;

		// Ripple foreground (API 23+)
		TypedValue outValue = new TypedValue();
		boolean hasAttr = getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true);
		if (hasAttr && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
			header.setForeground(ContextCompat.getDrawable(this, outValue.resourceId));
		}

		// Press feedback: slight scale and alpha
		header.setOnTouchListener((v, event) -> {
			switch (event.getActionMasked()) {
				case MotionEvent.ACTION_DOWN:
					v.animate().scaleX(0.98f).scaleY(0.98f).alpha(0.95f).setDuration(80).start();
					v.setPressed(true);
					break;
				case MotionEvent.ACTION_UP:
				case MotionEvent.ACTION_CANCEL:
					v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(120).start();
					v.setPressed(false);
					break;
			}
			return false; // allow click to propagate
		});

		// Hover feedback (mouse/stylus): gentle scale up
		header.setOnHoverListener((v, event) -> {
			switch (event.getActionMasked()) {
				case MotionEvent.ACTION_HOVER_ENTER:
					v.animate().scaleX(1.02f).scaleY(1.02f).setDuration(100).start();
					break;
				case MotionEvent.ACTION_HOVER_EXIT:
					v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
					break;
			}
			return false;
		});
	}

	private void playHeaderClickIconAnim(LinearLayout header) {
		if (header == null) return;
		// Try to animate the trailing icon if present (last child ImageView)
		ImageView iconToAnimate = null;
		for (int i = header.getChildCount() - 1; i >= 0; i--) {
			View child = header.getChildAt(i);
			if (child instanceof ImageView) { iconToAnimate = (ImageView) child; break; }
		}
		if (iconToAnimate != null) {
			ImageView finalIconToAnimate = iconToAnimate;
			iconToAnimate.animate().rotationBy(20f).setDuration(70).withEndAction(() ->
					finalIconToAnimate.animate().rotationBy(-20f).setDuration(90).start()
			).start();
		}
	}

	private void setupAdaptersAndInputs() {
		// Barangay dropdown - button style (no keyboard)
		if (etBarangay != null) {
			ArrayAdapter<String> barangayAdapter = new ArrayAdapter<>(
					this,
					android.R.layout.simple_dropdown_item_1line,
					barangays
			);
			etBarangay.setAdapter(barangayAdapter);
			etBarangay.setThreshold(Integer.MAX_VALUE); // Prevents auto-show on typing

			// Make it act like a button dropdown (not allowing manual typing)
			etBarangay.setKeyListener(null); // Disables keyboard input
			etBarangay.setOnClickListener(v -> {
				etBarangay.dismissDropDown(); // Dismiss first to ensure it shows
				etBarangay.showDropDown();
			});

			// Make entire container clickable
			etBarangay.setOnFocusChangeListener((v, hasFocus) -> {
				if (hasFocus) {
					etBarangay.showDropDown();
				}
			});

			// Dropdown icon also triggers dropdown
			if (dropdownBarangayIcon != null) {
				dropdownBarangayIcon.setOnClickListener(v -> {
					etBarangay.requestFocus();
					etBarangay.showDropDown();
				});
			}
		}

		// Number of rice fields dropdown 1..20
		if (actvNumFields != null) {
			String[] numFieldsOptions = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15", "16", "17", "18", "19", "20"};
			ArrayAdapter<String> numFieldsAdapter = new ArrayAdapter<>(
					this,
					android.R.layout.simple_dropdown_item_1line,
					numFieldsOptions
			);
			actvNumFields.setAdapter(numFieldsAdapter);
			actvNumFields.setOnClickListener(v -> actvNumFields.showDropDown());

			// Dropdown icon also triggers dropdown
			if (dropdownNumFieldsIcon != null) {
				dropdownNumFieldsIcon.setOnClickListener(v -> actvNumFields.showDropDown());
			}
		}

		// IME actions for convenience
		if (etLastName != null) {
			etLastName.setImeOptions(EditorInfo.IME_ACTION_DONE);
		}
		if (etMobile != null) {
			etMobile.setImeOptions(EditorInfo.IME_ACTION_DONE);
		}
		if (etLandSize != null) {
			etLandSize.setImeOptions(EditorInfo.IME_ACTION_DONE);
		}
	}

	private void setupSaveActions() {
		if (saveNameButton != null) {
			saveNameButton.setOnClickListener(v -> {
				String first = etFirstName != null ? etFirstName.getText().toString().trim() : "";
				String middle = etMiddleName != null ? etMiddleName.getText().toString().trim() : "";
				String last = etLastName != null ? etLastName.getText().toString().trim() : "";

				if (TextUtils.isEmpty(first) || TextUtils.isEmpty(last)) {
					Toast.makeText(this, "Please enter first and last name", Toast.LENGTH_SHORT).show();
					return;
				}

				// Save to Firestore
				if (userId != null) {
					Map<String, Object> updates = new HashMap<>();
					updates.put("firstName", first);
					updates.put("middleName", middle);
					updates.put("lastName", last);

					db.collection("users").document(userId).update(updates)
							.addOnSuccessListener(aVoid -> {
								// Update display with formatted name
								StringBuilder fullName = new StringBuilder();
								fullName.append(toTitleCase(first));
								if (!middle.isEmpty()) {
									fullName.append(" ").append(Character.toUpperCase(middle.charAt(0))).append(".");
								}
								fullName.append(" ").append(toTitleCase(last));

								if (userNameDisplay != null) {
									userNameDisplay.setText(fullName.toString());
								}

								Toast.makeText(this, "Name saved successfully", Toast.LENGTH_SHORT).show();
								toggleSection(changeNameContent, new AutoTransition());
							})
							.addOnFailureListener(e -> {
								Log.e(TAG, "Error saving name", e);
								Toast.makeText(this, "Failed to save name", Toast.LENGTH_SHORT).show();
							});
				}
			});
		}

		if (saveAddressButton != null) {
			saveAddressButton.setOnClickListener(v -> {
				String street = etStreet != null ? etStreet.getText().toString().trim() : "";
				String barangay = etBarangay != null ? etBarangay.getText().toString().trim() : "";

				if (TextUtils.isEmpty(barangay)) {
					Toast.makeText(this, "Please select barangay", Toast.LENGTH_SHORT).show();
					return;
				}

				// Save to Firestore
				if (userId != null) {
					Map<String, Object> updates = new HashMap<>();
					updates.put("street", street);
					updates.put("barangay", barangay);

					db.collection("users").document(userId).update(updates)
							.addOnSuccessListener(aVoid -> {
								Toast.makeText(this, "Address saved successfully", Toast.LENGTH_SHORT).show();
								toggleSection(changeAddressContent, new AutoTransition());
							})
							.addOnFailureListener(e -> {
								Log.e(TAG, "Error saving address", e);
								Toast.makeText(this, "Failed to save address", Toast.LENGTH_SHORT).show();
							});
				}
			});
		}

		if (saveMobileButton != null) {
			saveMobileButton.setOnClickListener(v -> {
				String mobile = etMobile != null ? etMobile.getText().toString().trim() : "";

				if (TextUtils.isEmpty(mobile)) {
					Toast.makeText(this, "Please enter mobile number", Toast.LENGTH_SHORT).show();
					return;
				}

				// Validate mobile number format
				if (mobile.length() != 11 || !mobile.startsWith("09")) {
					Toast.makeText(this, "Please enter valid mobile number (e.g., 09171234567)", Toast.LENGTH_SHORT).show();
					return;
				}

				// ✅ SEND OTP FOR VERIFICATION
				sendOTPForMobileChange(mobile);
			});
		}

		if (saveLandSizeButton != null) {
			saveLandSizeButton.setOnClickListener(v -> {
				String landSize = etLandSize != null ? etLandSize.getText().toString().trim() : "";

				if (TextUtils.isEmpty(landSize)) {
					Toast.makeText(this, "Please enter land size", Toast.LENGTH_SHORT).show();
					return;
				}

				// Save to Firestore
				if (userId != null) {
					Map<String, Object> updates = new HashMap<>();
					updates.put("landSize", landSize);

					db.collection("users").document(userId).update(updates)
							.addOnSuccessListener(aVoid -> {
								Toast.makeText(this, "Land size saved successfully", Toast.LENGTH_SHORT).show();
								toggleSection(editLandSizeContent, new AutoTransition());
							})
							.addOnFailureListener(e -> {
								Log.e(TAG, "Error saving land size", e);
								Toast.makeText(this, "Failed to save land size", Toast.LENGTH_SHORT).show();
							});
				}
			});
		}

		if (saveRiceFieldsButton != null) {
			saveRiceFieldsButton.setOnClickListener(v -> {
				String numFields = actvNumFields != null ? actvNumFields.getText().toString().trim() : "";

				if (TextUtils.isEmpty(numFields)) {
					Toast.makeText(this, "Please select number of fields", Toast.LENGTH_SHORT).show();
					return;
				}

				// Save to Firestore
				if (userId != null) {
					Map<String, Object> updates = new HashMap<>();
					updates.put("numberOfFields", numFields);

					db.collection("users").document(userId).update(updates)
							.addOnSuccessListener(aVoid -> {
								Toast.makeText(this, "Rice fields saved successfully", Toast.LENGTH_SHORT).show();
								toggleSection(editRiceFieldsContent, new AutoTransition());
							})
							.addOnFailureListener(e -> {
								Log.e(TAG, "Error saving rice fields", e);
								Toast.makeText(this, "Failed to save rice fields", Toast.LENGTH_SHORT).show();
							});
				}
			});
		}
	}

	private void setupBackNavigation() {
		if (backButton != null) {
			backButton.setOnClickListener(v -> finish());
		}
	}

	private void toggleSection(LinearLayout section, AutoTransition transition) {
		if (section == null) return;
		View parent = (View) section.getParent();
		if (parent != null) {
			TransitionManager.beginDelayedTransition((android.view.ViewGroup) parent, transition);
		}
		section.setVisibility(section.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
	}

	/**
	 * ✅ LOAD USER DATA FROM FIRESTORE
	 * Fetches and displays current user data
	 */
	private void loadUserData() {
		// Get user ID from SharedPreferences or FirebaseAuth
		userId = sharedPreferences.getString("userId", null);

		if (userId == null) {
			FirebaseUser currentUser = mAuth.getCurrentUser();
			if (currentUser != null) {
				userId = currentUser.getUid();
			}
		}

		if (userId == null) {
			Log.e(TAG, "No user ID found. Cannot load profile.");
			Toast.makeText(this, "Error: User not logged in", Toast.LENGTH_SHORT).show();
			return;
		}

		Log.d(TAG, "Loading profile data for user ID: " + userId);

		// Fetch user data from Firestore
		db.collection("users").document(userId).get()
				.addOnSuccessListener(documentSnapshot -> {
					if (documentSnapshot.exists()) {
						// Get user data
						String firstName = documentSnapshot.getString("firstName");
						String middleName = documentSnapshot.getString("middleName");
						String lastName = documentSnapshot.getString("lastName");
						String suffix = documentSnapshot.getString("suffix");
						String street = documentSnapshot.getString("street");
						String barangay = documentSnapshot.getString("barangay");
						String landSize = documentSnapshot.getString("landSize");
						String numFields = documentSnapshot.getString("numberOfFields");
						Object mobileNumberObj = documentSnapshot.get("mobileNumber");
						String profilePictureUrl = documentSnapshot.getString("profilePictureUrl");

						// Populate edit fields
						if (etFirstName != null) etFirstName.setText(firstName != null ? firstName : "");
						if (etMiddleName != null) etMiddleName.setText(middleName != null ? middleName : "");
						if (etLastName != null) etLastName.setText(lastName != null ? lastName : "");
						if (etStreet != null) etStreet.setText(street != null ? street : "");
						if (etBarangay != null) etBarangay.setText(barangay != null ? barangay : "");
						if (etLandSize != null) etLandSize.setText(landSize != null ? landSize : "");
						if (actvNumFields != null) actvNumFields.setText(numFields != null ? numFields : "");

						// Build and display formatted name
						StringBuilder fullName = new StringBuilder();
						if (firstName != null && !firstName.isEmpty()) {
							fullName.append(toTitleCase(firstName));
						}
						if (middleName != null && !middleName.isEmpty()) {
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

						// Format and display mobile number
						String mobileNumberStr = "";
						if (mobileNumberObj instanceof Long) {
							mobileNumberStr = String.valueOf((Long) mobileNumberObj);
						} else if (mobileNumberObj instanceof String) {
							mobileNumberStr = (String) mobileNumberObj;
						}

						if (!mobileNumberStr.isEmpty()) {
							mobileNumberStr = formatMobileNumber(mobileNumberStr);
							if (mobileNumberDisplay != null) {
								mobileNumberDisplay.setText(mobileNumberStr);
							}
							if (etMobile != null) {
								etMobile.setText(mobileNumberStr);
							}
						}

						// Display formatted name
						if (userNameDisplay != null && fullName.length() > 0) {
							userNameDisplay.setText(fullName.toString());
						}

						// Load profile picture using Glide
						if (profilePictureUrl != null && !profilePictureUrl.isEmpty() && profileImageView != null) {
							Log.d(TAG, "Loading profile picture from URL: " + profilePictureUrl);
							Glide.with(Edit_Profile.this)
									.load(profilePictureUrl)
									.circleCrop()
									.placeholder(R.drawable.default_profile)
									.error(R.drawable.default_profile)
									.into(profileImageView);
						} else {
							Log.d(TAG, "No profile picture URL found");
							// Set default profile image if no URL
							if (profileImageView != null) {
								profileImageView.setImageResource(R.drawable.default_profile);
							}
						}

						Log.d(TAG, "Profile data loaded successfully");
					} else {
						Log.e(TAG, "User document not found in Firestore");
						Toast.makeText(this, "User data not found", Toast.LENGTH_SHORT).show();
					}
				})
				.addOnFailureListener(e -> {
					Log.e(TAG, "Error loading user profile", e);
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
	 * Examples: "9171234567" → "09171234567"
	 */
	private String formatMobileNumber(String mobileNumber) {
		if (mobileNumber == null || mobileNumber.isEmpty()) {
			return "";
		}

		// Remove all non-digit characters
		String digitsOnly = mobileNumber.replaceAll("[^0-9]", "");

		// Handle different formats
		if (digitsOnly.startsWith("63") && digitsOnly.length() == 12) {
			return "0" + digitsOnly.substring(2);
		} else if (digitsOnly.startsWith("9") && digitsOnly.length() == 10) {
			return "0" + digitsOnly;
		} else if (digitsOnly.startsWith("09") && digitsOnly.length() == 11) {
			return digitsOnly;
		} else if (digitsOnly.length() == 11 && !digitsOnly.startsWith("0")) {
			return "0" + digitsOnly.substring(1);
		}

		return digitsOnly.isEmpty() ? mobileNumber : digitsOnly;
	}

	/**
	 * ✅ SEND OTP FOR MOBILE NUMBER CHANGE
	 * Sends verification code to new mobile number
	 */
	private void sendOTPForMobileChange(String newMobileNumber) {
		// Disable button to prevent multiple clicks
		if (saveMobileButton != null) {
			saveMobileButton.setClickable(false);
		}

		Toast.makeText(this, "Sending verification code...", Toast.LENGTH_SHORT).show();

		// Convert mobile to E.164 format (+639xxxxxxxxx)
		String e164Number = formatToE164(newMobileNumber);

		if (e164Number == null) {
			Toast.makeText(this, "Invalid phone number format", Toast.LENGTH_SHORT).show();
			if (saveMobileButton != null) {
				saveMobileButton.setClickable(true);
			}
			return;
		}

		Log.d(TAG, "Sending OTP to: " + e164Number);

		PhoneAuthOptions options = PhoneAuthOptions.newBuilder(mAuth)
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
							// Navigate to Authentication with auto-filled OTP
							navigateToAuthentication(e164Number, newMobileNumber, "auto_verification", smsCode);
						}
					}

					@Override
					public void onVerificationFailed(@NonNull FirebaseException e) {
						Log.e(TAG, "Verification failed: " + e.getMessage(), e);
						Toast.makeText(Edit_Profile.this,
								"Failed to send OTP: " + e.getMessage(),
								Toast.LENGTH_LONG).show();
						if (saveMobileButton != null) {
							saveMobileButton.setClickable(true);
						}
					}

					@Override
					public void onCodeSent(@NonNull String verificationId,
										   @NonNull PhoneAuthProvider.ForceResendingToken token) {
						super.onCodeSent(verificationId, token);
						Log.d(TAG, "Verification code sent. ID: " + verificationId);

						Toast.makeText(Edit_Profile.this, "OTP sent to " + newMobileNumber, Toast.LENGTH_SHORT).show();

						// Navigate to Authentication for OTP verification
						navigateToAuthentication(e164Number, newMobileNumber, verificationId, null);

						// Re-enable button
						if (saveMobileButton != null) {
							saveMobileButton.setClickable(true);
						}
					}
				})
				.build();

		PhoneAuthProvider.verifyPhoneNumber(options);
	}

	/**
	 * Formats phone number to E.164 format
	 * Example: "09171234567" → "+639171234567"
	 */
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

	/**
	 * Navigate to Authentication activity for OTP verification
	 */
	private void navigateToAuthentication(String e164Number, String displayNumber, String verificationId, String autoCode) {
		Intent intent = new Intent(Edit_Profile.this, Authentication.class);

		// Pass all necessary data
		intent.putExtra("verification_id", verificationId);
		intent.putExtra("mobile_number", displayNumber); // For display (09xxxxxxxxx)
		intent.putExtra("new_mobile_number", displayNumber); // The new number to save
		intent.putExtra("is_mobile_update_flow", true); // Flag to indicate this is a mobile update
		intent.putExtra("userId", userId); // User ID for updating Firestore

		if (autoCode != null) {
			intent.putExtra("auto_code", autoCode);
		}

		startActivity(intent);
	}
}