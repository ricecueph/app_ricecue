package com.example.ricecue.firebase;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.example.ricecue.R;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

public class MyFirebaseMessagingService extends FirebaseMessagingService {
    private static final String CHANNEL_ID = "approval_updates";
    private static final String TAG = "MyFirebaseMsgService";

    @Override
    public void onNewToken(String token) {
        Log.d(TAG, "Received new FCM token");
        saveTokenToFirestore(token);
    }

    private void saveTokenToFirestore(String token) {
        FcmTokenStore.markPending(this, token);

        String firebaseUid = FirebaseAuth.getInstance().getCurrentUser() != null
                ? FirebaseAuth.getInstance().getCurrentUser().getUid() : null;

        if (firebaseUid == null) {
            String rememberedUserId = FcmTokenStore.getRememberedUserId(this);
            if (rememberedUserId != null) {
                FcmTokenStore.persistToken(this, rememberedUserId, token);
            } else {
                Log.d(TAG, "No Firebase UID or remembered user ID. Token kept pending.");
            }
            return;
        }

        FirebaseFirestore.getInstance()
                .collection("users")
                .whereEqualTo("firebaseUid", firebaseUid)
                .limit(1)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (!querySnapshot.isEmpty()) {
                        String userId = querySnapshot.getDocuments().get(0).getId();
                        FcmTokenStore.rememberUserId(this, userId);
                        FcmTokenStore.persistToken(this, userId, token);
                    } else {
                        String rememberedUserId = FcmTokenStore.getRememberedUserId(this);
                        if (rememberedUserId != null) {
                            FcmTokenStore.persistToken(this, rememberedUserId, token);
                        } else {
                            Log.d(TAG, "No matching Firestore user for Firebase UID. Token kept pending.");
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    String rememberedUserId = FcmTokenStore.getRememberedUserId(this);
                    if (rememberedUserId != null) {
                        FcmTokenStore.persistToken(this, rememberedUserId, token);
                    } else {
                        Log.w(TAG, "Failed to map token to user; token kept pending.", e);
                    }
                });
    }

    @Override
    public void onMessageReceived(RemoteMessage message) {
        createNotificationChannel();

        String title = "Account Update";
        String body = "Your account status was updated.";

        if (message.getNotification() != null) {
            if (message.getNotification().getTitle() != null) {
                title = message.getNotification().getTitle();
            }
            if (message.getNotification().getBody() != null) {
                body = message.getNotification().getBody();
            }
        } else if (message.getData() != null) {
            if (message.getData().get("title") != null) {
                title = message.getData().get("title");
            }
            if (message.getData().get("body") != null) {
                body = message.getData().get("body");
            }
        }

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH);

        NotificationManagerCompat.from(this).notify((int) System.currentTimeMillis(), builder.build());
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Approval Updates",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Notifications for account approval status");
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
    }
}
