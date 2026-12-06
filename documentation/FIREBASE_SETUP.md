# Firebase Setup & Owner Bootstrap Guide

## 1. Configured Project
- Android `applicationId`: `com.fastorderpro.app`
- `google-services.json` location: `android-app/app/google-services.json` (git-ignored)

## 2. Authentication
- Enable **Email/Password** in Firebase Console -> Authentication -> Sign-in method.
- Email/Password is used initially to avoid SMS OTP costs.

## 3. Cloud Firestore Rules & Indexes
Deploy rules and indexes from `C:\FASTORDER-PRO\firebase`:
```powershell
firebase deploy --only firestore:rules,firestore:indexes
```

## 4. Owner Bootstrap Design (Exactly One Owner Account)
- Do **not** register the owner via the public captain registration screen.
- Create the single owner account in **Firebase Console -> Authentication -> Users** (or via a secure server-side bootstrap script using Firebase Admin SDK).
- Copy the owner user's `uid` and create a document at `owner_accounts/{ownerUid}` in Firestore (via Console or Admin SDK):
  ```json
  {
    "uid": "<ownerUid>",
    "email": "<ownerEmail>",
    "active": true,
    "role": "owner",
    "createdAt": "<serverTimestamp>"
  }
  ```
- Client writes to `owner_accounts` are blocked (`allow write: if false;`) in `firestore.rules`.

## 5. Firebase Cost Considerations
- **Firebase Spark (Free) Plan** covers Email/Password Auth and development-scale Firestore reads/writes.
- **Blaze (Pay-as-you-go) Plan** is required in Milestone 8 when deploying Cloud Functions (or an external trusted Node/Cloud Run backend) for Razorpay order creation, payment signature verification, webhook verification, and privileged owner actions. Never weaken payment or owner security to stay on the free tier.
