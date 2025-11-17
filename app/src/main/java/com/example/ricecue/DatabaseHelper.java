package com.example.ricecue;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "FarmersApp.db";
    private static final int DATABASE_VERSION = 1;

    // Table name
    private static final String TABLE_USERS = "users";

    // Column names
    private static final String COLUMN_ID = "id";
    private static final String COLUMN_FIRST_NAME = "first_name";
    private static final String COLUMN_MIDDLE_NAME = "middle_name";
    private static final String COLUMN_LAST_NAME = "last_name";
    private static final String COLUMN_SUFFIX = "suffix";
    private static final String COLUMN_SEX = "sex";
    private static final String COLUMN_DATE_OF_BIRTH = "date_of_birth";
    private static final String COLUMN_AGE = "age";
    private static final String COLUMN_STREET_ADDRESS = "street_address";
    private static final String COLUMN_BARANGAY = "barangay";
    private static final String COLUMN_MUNICIPALITY = "municipality";
    private static final String COLUMN_PROVINCE = "province";
    private static final String COLUMN_ZIP_CODE = "zip_code";
    private static final String COLUMN_MOBILE_NUMBER = "mobile_number";
    private static final String COLUMN_EMAIL = "email";
    private static final String COLUMN_PASSWORD = "password";
    private static final String COLUMN_ID_PHOTO_PATH = "id_photo_path";
    private static final String COLUMN_TERMS_ACCEPTED = "terms_accepted";
    private static final String COLUMN_CREATED_AT = "created_at";

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String CREATE_USERS_TABLE = "CREATE TABLE " + TABLE_USERS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_FIRST_NAME + " TEXT NOT NULL,"
                + COLUMN_MIDDLE_NAME + " TEXT,"
                + COLUMN_LAST_NAME + " TEXT NOT NULL,"
                + COLUMN_SUFFIX + " TEXT,"
                + COLUMN_SEX + " TEXT NOT NULL,"
                + COLUMN_DATE_OF_BIRTH + " TEXT NOT NULL,"
                + COLUMN_AGE + " INTEGER NOT NULL,"
                + COLUMN_STREET_ADDRESS + " TEXT NOT NULL,"
                + COLUMN_BARANGAY + " TEXT NOT NULL,"
                + COLUMN_MUNICIPALITY + " TEXT NOT NULL,"
                + COLUMN_PROVINCE + " TEXT NOT NULL,"
                + COLUMN_ZIP_CODE + " TEXT NOT NULL,"
                + COLUMN_MOBILE_NUMBER + " TEXT NOT NULL UNIQUE,"
                + COLUMN_EMAIL + " TEXT NOT NULL UNIQUE,"
                + COLUMN_PASSWORD + " TEXT NOT NULL,"
                + COLUMN_ID_PHOTO_PATH + " TEXT,"
                + COLUMN_TERMS_ACCEPTED + " INTEGER DEFAULT 0,"
                + COLUMN_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP"
                + ")";
        db.execSQL(CREATE_USERS_TABLE);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_USERS);
        onCreate(db);
    }

    // Hash password using SHA-256
    private String hashPassword(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(password.getBytes());
            StringBuilder hexString = new StringBuilder();

            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            e.printStackTrace();
            return password; // Fallback to plain text (not recommended for production)
        }
    }

    // Add user to database
    public long addUser(User user) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();

        values.put(COLUMN_FIRST_NAME, user.getFirstName());
        values.put(COLUMN_MIDDLE_NAME, user.getMiddleName());
        values.put(COLUMN_LAST_NAME, user.getLastName());
        values.put(COLUMN_SUFFIX, user.getSuffix());
        values.put(COLUMN_SEX, user.getSex());
        values.put(COLUMN_DATE_OF_BIRTH, user.getDateOfBirth());
        values.put(COLUMN_AGE, user.getAge());
        values.put(COLUMN_STREET_ADDRESS, user.getStreetAddress());
        values.put(COLUMN_BARANGAY, user.getBarangay());
        values.put(COLUMN_MUNICIPALITY, user.getMunicipality());
        values.put(COLUMN_PROVINCE, user.getProvince());
        values.put(COLUMN_ZIP_CODE, user.getZipCode());
        values.put(COLUMN_MOBILE_NUMBER, user.getMobileNumber());
        values.put(COLUMN_EMAIL, user.getEmail());
        values.put(COLUMN_PASSWORD, hashPassword(user.getPassword()));
        values.put(COLUMN_ID_PHOTO_PATH, user.getIdPhotoPath());
        values.put(COLUMN_TERMS_ACCEPTED, user.isTermsAccepted() ? 1 : 0);

        long id = db.insert(TABLE_USERS, null, values);
        db.close();
        return id;
    }

    // Check if user exists by mobile number
    public boolean checkUser(String mobileNumber) {
        SQLiteDatabase db = this.getReadableDatabase();
        String[] columns = {COLUMN_ID};
        String selection = COLUMN_MOBILE_NUMBER + " = ?";
        String[] selectionArgs = {mobileNumber};

        Cursor cursor = db.query(TABLE_USERS, columns, selection, selectionArgs, null, null, null);
        int count = cursor.getCount();
        cursor.close();
        db.close();

        return count > 0;
    }

    // Check if email exists
    public boolean checkEmail(String email) {
        SQLiteDatabase db = this.getReadableDatabase();
        String[] columns = {COLUMN_ID};
        String selection = COLUMN_EMAIL + " = ?";
        String[] selectionArgs = {email};

        Cursor cursor = db.query(TABLE_USERS, columns, selection, selectionArgs, null, null, null);
        int count = cursor.getCount();
        cursor.close();
        db.close();

        return count > 0;
    }


    // Validate login credentials
    public boolean checkUserCredentials(String mobileNumber, String password) {
        SQLiteDatabase db = this.getReadableDatabase();
        String[] columns = {COLUMN_ID};
        String selection = COLUMN_MOBILE_NUMBER + " = ? AND " + COLUMN_PASSWORD + " = ?";
        String[] selectionArgs = {mobileNumber, hashPassword(password)};

        Cursor cursor = db.query(TABLE_USERS, columns, selection, selectionArgs, null, null, null);
        int count = cursor.getCount();
        cursor.close();
        db.close();

        return count > 0;
    }

    // Get user by mobile number
    public User getUserByMobile(String mobileNumber) {
        SQLiteDatabase db = this.getReadableDatabase();
        User user = null;

        String selection = COLUMN_MOBILE_NUMBER + " = ?";
        String[] selectionArgs = {mobileNumber};

        Cursor cursor = db.query(TABLE_USERS, null, selection, selectionArgs, null, null, null);

        if (cursor.moveToFirst()) {
            user = new User();
            user.setId(cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_ID)));
            user.setFirstName(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_FIRST_NAME)));
            user.setMiddleName(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_MIDDLE_NAME)));
            user.setLastName(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_LAST_NAME)));
            user.setSuffix(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_SUFFIX)));
            user.setSex(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_SEX)));
            user.setDateOfBirth(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_DATE_OF_BIRTH)));
            user.setAge(cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_AGE)));
            user.setStreetAddress(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_STREET_ADDRESS)));
            user.setBarangay(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_BARANGAY)));
            user.setMunicipality(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_MUNICIPALITY)));
            user.setProvince(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PROVINCE)));
            user.setZipCode(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ZIP_CODE)));
            user.setMobileNumber(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_MOBILE_NUMBER)));
            user.setEmail(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_EMAIL)));
            user.setIdPhotoPath(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ID_PHOTO_PATH)));
            user.setTermsAccepted(cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_TERMS_ACCEPTED)) == 1);
        }

        cursor.close();
        db.close();
        return user;
    }
    public boolean insertUser(User user) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("farmer_id", user.getFarmerId());
        values.put("mobile", user.getMobile());
        values.put("land_size", user.getLandSize());
        values.put("num_fields", user.getNumFields());
        values.put("passcode", user.getPasscode());
        long result = db.insert("users", null, values);
        return result != -1;
    }
}