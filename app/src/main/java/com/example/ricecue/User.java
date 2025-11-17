package com.example.ricecue;

import java.io.Serializable;

public class User implements Serializable {
    private int id;
    private static String firstName;
    private String middleName;
    private static String lastName;
    private String suffix;
    private String sex;
    private String dateOfBirth;
    private int age;
    private String streetAddress;
    private String barangay;
    private String municipality;
    private String province;
    private String zipCode;
    private String farmersIdType;
    private String mobileNumber;
    private String email;
    private String password;
    private String idPhotoPath;
    private String farmerId;
    private String mobile;
    private String landSize;
    private String numFields;
    private String passcode;
    private boolean termsAccepted;


    // Constructors
    public User() {}

    public User(String firstName, String middleName, String lastName, String suffix,
                String sex, String dateOfBirth, int age, String streetAddress,
                String barangay, String municipality, String province, String zipCode,
                String farmersIdType, String mobileNumber, String email,
                String password, String idPhotoPath, boolean termsAccepted,
                String farmerId, String mobile, String landSize, String numFields, String passcode) {

        this.firstName = firstName;
        this.middleName = middleName;
        this.lastName = lastName;
        this.suffix = suffix;
        this.sex = sex;
        this.dateOfBirth = dateOfBirth;
        this.age = age;
        this.streetAddress = streetAddress;
        this.barangay = barangay;
        this.municipality = municipality;
        this.province = province;
        this.zipCode = zipCode;
        this.farmersIdType = farmersIdType;
        this.mobileNumber = mobileNumber;
        this.email = email;
        this.password = password;
        this.idPhotoPath = idPhotoPath;
        this.termsAccepted = termsAccepted;
        this.farmerId = farmerId;
        this.mobile = mobile;
        this.landSize = landSize;
        this.numFields = numFields;
        this.passcode = passcode;
    }

    // Getters and Setters
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public static String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }

    public String getMiddleName() { return middleName; }
    public void setMiddleName(String middleName) { this.middleName = middleName; }

    public static String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }

    public String getSuffix() { return suffix; }
    public void setSuffix(String suffix) { this.suffix = suffix; }

    public String getSex() { return sex; }
    public void setSex(String sex) { this.sex = sex; }

    public String getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(String dateOfBirth) { this.dateOfBirth = dateOfBirth; }

    public int getAge() { return age; }
    public void setAge(int age) { this.age = age; }

    public String getStreetAddress() { return streetAddress; }
    public void setStreetAddress(String streetAddress) { this.streetAddress = streetAddress; }

    public String getBarangay() { return barangay; }
    public void setBarangay(String barangay) { this.barangay = barangay; }

    public String getMunicipality() { return municipality; }
    public void setMunicipality(String municipality) { this.municipality = municipality; }

    public String getProvince() { return province; }
    public void setProvince(String province) { this.province = province; }

    public String getZipCode() { return zipCode; }
    public void setZipCode(String zipCode) { this.zipCode = zipCode; }

    public String getFarmersIdType() { return farmersIdType; }
    public void setFarmersIdType(String farmersIdType) { this.farmersIdType = farmersIdType; }

    public String getMobileNumber() { return mobileNumber; }
    public void setMobileNumber(String mobileNumber) { this.mobileNumber = mobileNumber; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getIdPhotoPath() { return idPhotoPath; }
    public void setIdPhotoPath(String idPhotoPath) { this.idPhotoPath = idPhotoPath; }

    public boolean isTermsAccepted() { return termsAccepted; }
    public void setTermsAccepted(boolean termsAccepted) { this.termsAccepted = termsAccepted; }

    public String getFarmerId() { return farmerId; }
    public String getMobile() { return mobile; }
    public String getLandSize() { return landSize; }
    public String getNumFields() { return numFields; }
    public String getPasscode() { return passcode; }


    // Helper methods
    public String getFullName() {
        StringBuilder fullName = new StringBuilder();
        fullName.append(firstName);
        if (middleName != null && !middleName.trim().isEmpty()) {
            fullName.append(" ").append(middleName);
        }
        fullName.append(" ").append(lastName);
        if (suffix != null && !suffix.trim().isEmpty() && !suffix.equals("None")) {
            fullName.append(" ").append(suffix);
        }
        return fullName.toString();
    }

    private String firebaseId;

    public String getFirebaseId() {
        return firebaseId;
    }

    public void setFirebaseId(String firebaseId) {
        this.firebaseId = firebaseId;
    }

    public String getFullAddress() {
        return streetAddress + ", " + barangay + ", " + municipality + ", " + province + " " + zipCode;
    }
}