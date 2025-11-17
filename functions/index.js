const functions = require("firebase-functions");
const admin = require("firebase-admin");
admin.initializeApp();

exports.onUserStatusChange = functions.firestore
  .document("users/{userId}")
  .onWrite(async (change, context) => {
    const before = change.before.exists ? change.before.data() : null;
    const after = change.after.exists ? change.after.data() : null;
    if (!after) return;

    const prev = before?.status;
    const curr = after.status;
    if (!curr || prev === curr) return;

    const tokensMap = after.fcmTokens || {};
    const tokens = Object.keys(tokensMap).filter(Boolean);
    if (!tokens.length) return;

    let title = "Account Update";
    let body = "Your account status was updated.";
    if (curr === "pending") {
      title = "Registration Submitted";
      body = "Your account is pending review.";
    } else if (curr === "approved") {
      title = "Account Approved";
      body = "Your account is approved. You can now log in.";
    } else if (curr === "rejected") {
      title = "Account Rejected";
      const reason = after.rejectionReason || "Please contact support for details.";
      body = `Your account was rejected. ${reason}`;
    }

    const res = await admin.messaging().sendEachForMulticast({
      notification: { title, body },
      data: { status: curr },
      tokens
    });

    const invalid = [];
    res.responses.forEach((r, i) => {
      if (!r.success) {
        const code = r.error?.code;
        if (code === "messaging/invalid-registration-token" ||
            code === "messaging/registration-token-not-registered") {
          invalid.push(tokens[i]);
        }
      }
    });
    if (invalid.length) {
      const updates = {};
      invalid.forEach(t => updates[`fcmTokens.${t}`] = admin.firestore.FieldValue.delete());
      await admin.firestore().collection("users").doc(context.params.userId).update(updates);
    }
  });