# Firestore Security Rules Fix

## Problem
You're getting "Permission denied" error when trying to save user data to Firestore during registration.

## Root Cause
Firestore security rules are blocking the write operation. The rules need to allow authenticated users to create their own document in the `users` collection.

## Solution
Update your Firestore security rules in Firebase Console to allow users to create/update their own document.

### Steps to Fix:

1. Go to Firebase Console: https://console.firebase.google.com
2. Select your project
3. Go to **Firestore Database** → **Rules** tab
4. Replace your rules with the following:

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    // Users collection rules
    match /users/{userId} {
      // Allow users to create their own document during registration
      allow create: if request.auth != null && request.auth.uid == userId;
      
      // Allow users to update their own document
      allow update: if request.auth != null && request.auth.uid == userId;
      
      // Allow users to read their own document
      allow read: if request.auth != null && request.auth.uid == userId;
      
      // Allow admins to read all user documents (optional)
      // allow read: if request.auth != null && 
      //   get(/databases/$(database)/documents/users/$(request.auth.uid)).data.status == 'Approved';
    }
    
    // Scans subcollection rules
    match /users/{userId}/scans/{scanId} {
      // Allow users to create scans in their own subcollection
      allow create: if request.auth != null && request.auth.uid == userId;
      
      // Allow users to read/update their own scans
      allow read, update: if request.auth != null && request.auth.uid == userId;
    }
    
    // Default deny all other access
    match /{document=**} {
      allow read, write: if false;
    }
  }
}
```

5. Click **Publish** to save the rules

## Alternative: Temporary Test Rules (NOT FOR PRODUCTION)

If you need to test quickly, you can use these rules temporarily:

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /{document=**} {
      allow read, write: if request.auth != null;
    }
  }
}
```

**WARNING:** These rules allow any authenticated user to read/write any document. Only use for testing!

## Verification
After updating the rules:
1. Wait 1-2 minutes for rules to propagate
2. Try registering a new user again
3. Check Logcat for success messages

## Additional Notes
- Rules can take up to 2 minutes to propagate after publishing
- Make sure the user is authenticated before trying to write (which is already handled in the code)
- The document ID must match the authenticated user's UID (which is already handled in the code)


