package com.example.ricecue.firebase;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.Collections;

/**
 * Centralized helper for storing and syncing FCM registration tokens.
 */
public final class FcmTokenStore {
    private static final String TAG = "FcmTokenStore";
    private static final String PREFS_NAME = "RiceCuePrefs";
    private static final String KEY_USER_ID = "userId";
    private static final String KEY_PENDING_TOKEN = "pendingFcmToken";
    private static final String KEY_LAST_TOKEN = "lastKnownFcmToken";

    private FcmTokenStore() {
        // Utility class
    }

    private static SharedPreferences prefs(@NonNull Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static void rememberUserId(@NonNull Context context, @NonNull String userId) {
        prefs(context).edit().putString(KEY_USER_ID, userId).apply();
    }

    @Nullable
    public static String getRememberedUserId(@NonNull Context context) {
        return prefs(context).getString(KEY_USER_ID, null);
    }

    public static void cacheToken(@NonNull Context context, @NonNull String token) {
        prefs(context).edit().putString(KEY_LAST_TOKEN, token).apply();
    }

    public static void markPending(@NonNull Context context, @NonNull String token) {
        prefs(context).edit().putString(KEY_PENDING_TOKEN, token).apply();
        cacheToken(context, token);
    }

    public static void clearPendingIfMatches(@NonNull Context context, @NonNull String token) {
        SharedPreferences prefs = prefs(context);
        String cached = prefs.getString(KEY_PENDING_TOKEN, null);
        if (token.equals(cached)) {
            prefs.edit().remove(KEY_PENDING_TOKEN).apply();
        }
    }

    public static void flushPending(@NonNull Context context, @NonNull String userId) {
        SharedPreferences prefs = prefs(context);
        String pending = prefs.getString(KEY_PENDING_TOKEN, null);
        if (pending != null && !pending.isEmpty()) {
            persistToken(context, userId, pending);
        }
    }

    public static void persistToken(@NonNull Context context, @NonNull String userId, @NonNull String token) {
        markPending(context, token);

        FirebaseFirestore.getInstance()
                .collection("users").document(userId)
                .update("fcmTokens." + token, true)
                .addOnSuccessListener(aVoid -> clearPendingIfMatches(context, token))
                .addOnFailureListener(e -> FirebaseFirestore.getInstance()
                        .collection("users").document(userId)
                        .set(Collections.singletonMap("fcmTokens",
                                        Collections.singletonMap(token, true)),
                                SetOptions.merge())
                        .addOnSuccessListener(aVoid2 -> clearPendingIfMatches(context, token))
                        .addOnFailureListener(err -> Log.e(TAG, "Failed to persist FCM token", err)));
    }
}


