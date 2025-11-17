package com.example.ricecue;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.NumberPicker;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.Serializable;
import java.util.Calendar;

public class Register extends AppCompatActivity {

    private EditText etFirstName, etMiddleName, etLastName, etStreet, etMunicipality, etProvince;
    private AutoCompleteTextView actvSuffix, actvSex, actvBarangay;
    private NumberPicker npMonth, npDay, npYear;
    private TextView tvAge;
    private CheckBox cbNoMiddleName;
    private Button btnContinue;
    private TextView tvBackToLogin;

    private final String[] suffixes = {"None", "Jr.", "Sr.", "II", "III", "IV", "V"};
    private final String[] sexOptions = {"Male", "Female"};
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
    private final String[] months = {
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);



        initializeViews();
        setupDropdowns();
        setupNumberPickers();
        setupListeners();
    }

    private void initializeViews() {
        etFirstName = findViewById(R.id.etFirstName);
        etMiddleName = findViewById(R.id.etMiddleName);
        etLastName = findViewById(R.id.etLastName);
        etStreet = findViewById(R.id.etStreet);
        etMunicipality = findViewById(R.id.etMunicipality);
        etProvince = findViewById(R.id.etProvince);
        actvSuffix = findViewById(R.id.actvSuffix);
        actvSex = findViewById(R.id.actvSex);
        actvBarangay = findViewById(R.id.actvBarangay);
        npMonth = findViewById(R.id.npMonth);
        npDay = findViewById(R.id.npDay);
        npYear = findViewById(R.id.npYear);
        tvAge = findViewById(R.id.Age);
        cbNoMiddleName = findViewById(R.id.cbNoMiddleName);
        btnContinue = findViewById(R.id.btnContinue);
        tvBackToLogin = findViewById(R.id.tvBackToLogin);
    }

    private void setupDropdowns() {
        actvSuffix.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, suffixes));
        actvSuffix.setOnClickListener(v -> actvSuffix.showDropDown());

        actvSex.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, sexOptions));
        actvSex.setOnClickListener(v -> actvSex.showDropDown());

        actvBarangay.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, barangays));
        actvBarangay.setOnClickListener(v -> actvBarangay.showDropDown());
    }

    private void setupNumberPickers() {
        npMonth.setMinValue(1);
        npMonth.setMaxValue(12);
        npMonth.setDisplayedValues(months);
        npMonth.setValue(1);

        npDay.setMinValue(1);
        npDay.setMaxValue(31);
        npDay.setValue(1);

        Calendar calendar = Calendar.getInstance();
        int currentYear = calendar.get(Calendar.YEAR);
        npYear.setMinValue(1900);
        npYear.setMaxValue(currentYear);
        npYear.setValue(2000);

        NumberPicker.OnValueChangeListener listener = (picker, oldVal, newVal) -> {
            updateDaysInMonth();
            updateAge();
        };
        npMonth.setOnValueChangedListener(listener);
        npYear.setOnValueChangedListener(listener);
        npDay.setOnValueChangedListener((picker, oldVal, newVal) -> updateAge());

        updateAge();
    }

    private void updateDaysInMonth() {
        int month = npMonth.getValue();
        int year = npYear.getValue();
        Calendar calendar = Calendar.getInstance();
        calendar.set(year, month - 1, 1);
        int daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH);

        int currentDay = npDay.getValue();
        if (currentDay > daysInMonth) {
            npDay.setValue(daysInMonth);
        }
        npDay.setMaxValue(daysInMonth);
    }

    private void updateAge() {
        Calendar birthDate = Calendar.getInstance();
        birthDate.set(npYear.getValue(), npMonth.getValue() - 1, npDay.getValue());
        Calendar today = Calendar.getInstance();

        int age = today.get(Calendar.YEAR) - birthDate.get(Calendar.YEAR);
        if (today.get(Calendar.DAY_OF_YEAR) < birthDate.get(Calendar.DAY_OF_YEAR)) {
            age--;
        }
        tvAge.setText(age + " years old");
    }

    private void setupListeners() {
        cbNoMiddleName.setOnCheckedChangeListener((buttonView, isChecked) -> {
            etMiddleName.setEnabled(!isChecked);
            if (isChecked) {
                etMiddleName.setText("");
                etMiddleName.setHint("N/A");
            } else {
                etMiddleName.setHint("Middle Name");
            }
        });

        btnContinue.setOnClickListener(v -> {
            if (validateForm()) {
                btnContinue.setEnabled(false);
                btnContinue.setText("Proceeding...");
                continueToNextStep();
            }
        });

        tvBackToLogin.setOnClickListener(v -> finish());
    }

    /**
     * This method no longer saves to Firestore. It validates the form,
     * creates a UserData object, and passes it to the next registration step.
     */
    private void continueToNextStep() {
        UserData userDataObj = createUserDataObject();
        Intent intent = new Intent(Register.this, Register2.class);
        intent.putExtra("userData", userDataObj);
        startActivity(intent);

        // Re-enable the button in case the user navigates back to this screen
        btnContinue.setEnabled(true);
        btnContinue.setText("Continue");
    }

    private boolean validateForm() {
        if (!isValidName(etFirstName.getText().toString().trim(), 2)) {
            etFirstName.setError("First name must be at least 2 letters");
            return false;
        }

        if (!isValidName(etLastName.getText().toString().trim(), 3)) {
            etLastName.setError("Last name must be at least 3 characters");
            return false;
        }

        if (!cbNoMiddleName.isChecked() && !etMiddleName.getText().toString().trim().isEmpty() && !isValidName(etMiddleName.getText().toString().trim(), 3)) {
            etMiddleName.setError("Middle name must be at least 3 characters");
            return false;
        }

        if (actvSex.getText().toString().trim().isEmpty()) {
            actvSex.setError("Sex is required");
            return false;
        }

        if (etStreet.getText().toString().trim().isEmpty()) {
            etStreet.setError("Street address is required");
            return false;
        }

        if (actvBarangay.getText().toString().trim().isEmpty()) {
            actvBarangay.setError("Barangay is required");
            return false;
        }

        String ageText = tvAge.getText().toString().replaceAll("[^0-9]", "");
        if (!ageText.isEmpty() && Integer.parseInt(ageText) < 10) {
            Toast.makeText(this, "You must be at least 10 years old to register", Toast.LENGTH_SHORT).show();
            return false;
        }

        return true;
    }

    private boolean isValidName(String name, int minLength) {
        // Allows letters, spaces, hyphens, apostrophes, and ñ/Ñ.
        return name.matches("^[A-Za-zñÑ\\s'\\-]{" + minLength + ",}$") && !name.trim().isEmpty();
    }

    private UserData createUserDataObject() {
        UserData userData = new UserData();
        userData.firstName = etFirstName.getText().toString().trim();
        userData.middleName = cbNoMiddleName.isChecked() ? "" : etMiddleName.getText().toString().trim();
        userData.lastName = etLastName.getText().toString().trim();
        String selectedSuffix = actvSuffix.getText().toString().trim();
        userData.suffix = selectedSuffix.equals("None") ? "" : selectedSuffix;
        userData.sex = actvSex.getText().toString().trim();
        userData.birthMonth = npMonth.getValue();
        userData.birthDay = npDay.getValue();
        userData.birthYear = npYear.getValue();
        userData.age = Integer.parseInt(tvAge.getText().toString().replaceAll("[^0-9]", ""));
        userData.street = etStreet.getText().toString().trim();
        userData.barangay = actvBarangay.getText().toString().trim();
        userData.municipality = etMunicipality.getText().toString().trim();
        userData.province = etProvince.getText().toString().trim();
        return userData;
    }

    /**
     * This is a simple data-holding class to pass information between activities.
     * It MUST implement Serializable to be passed in an Intent extra.
     */
    public static class UserData implements Serializable {
        public String firstName, middleName, lastName, suffix, sex;
        public int birthMonth, birthDay, birthYear, age;
        public String street, barangay, municipality, province;

        public String getFullName() {
            StringBuilder fullName = new StringBuilder();
            fullName.append(firstName);
            if (middleName != null && !middleName.isEmpty()) {
                fullName.append(" ").append(middleName);
            }
            fullName.append(" ").append(lastName);
            if (suffix != null && !suffix.isEmpty() && !suffix.equals("None")) {
                fullName.append(" ").append(suffix);
            }
            return fullName.toString();
        }

        public String getFullAddress() {
            return street + ", " + barangay + ", " + municipality + ", " + province;
        }
    }
}