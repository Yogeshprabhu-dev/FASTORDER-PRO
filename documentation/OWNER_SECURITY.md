# Owner Security Architecture & Provisioning

## 1. Single Owner Policy
- FASTORDER PRO permits **exactly one** active owner account (`owner_accounts/{ownerUid}` with `active == true` and `role == 'owner'`).
- No staff or manager roles exist.
- There is **no** public owner registration endpoint or UI, and **no** hardcoded owner credentials in the Android APK.

## 2. Discreet In-App Entry
- Tapping **FASTORDER PRO • Build 1.0.0** 5 times on the Account screen opens the Owner Authorization screen inside the same APK.
- The discreet gesture is only navigation; security is enforced server-side via Firebase ID token + `owner_accounts/{uid}` verification + optional `allowedDeviceIds` + `auth_time` recency check (`<= 900s`) for sensitive operations.

## 3. Manual Owner Provisioning Steps
1. Create the single owner email/password user in **Firebase Console -> Authentication -> Users** and copy the UID.
2. Run the out-of-band provisioning script once from `C:\FASTORDER-PRO\backend`:
   ```powershell
   $env:GOOGLE_APPLICATION_CREDENTIALS="C:\secure\serviceAccountKey.json"
   node owner-security/provisionOwner.mjs <OWNER_UID> <OWNER_EMAIL>
   ```
3. `provisionOwner.mjs` checks `owner_accounts` and fails with `OWNER_ALREADY_EXISTS` if an active owner already exists.

## 4. Manual UPI Payment Approval & Rejection
- From **Owner Admin Panel -> Payments**, the single authorized owner can filter `payment_requests` (`SUBMITTED`, `UNDER_REVIEW`, `AWAITING_PAYMENT`, `APPROVED`, `REJECTED`, `ALL`), view authorized payment proof screenshots, and approve or reject requests.
- **Approval (`POST /api/owner/payment-requests/:id/approve`)**:
  - Requires fresh owner authentication (`auth_time <= 900s`), `requireOwner(true)`, and forbids self-approval (`captainUid === ownerUid`).
  - Verifies status, server-side plan price, and UTR uniqueness (`used_utrs/{utr}`), then atomically activates membership and writes an immutable `audit_logs` entry.
- **Rejection (`POST /api/owner/payment-requests/:id/reject`)**:
  - Requires a non-empty `reason`, records `REJECTED` + `rejectionReason`, releases any non-approved UTR lock, keeps membership inactive, and logs an `audit_logs` entry.

## 5. Audit Logging
- Every privileged owner action (block/unblock, membership grant/extend/deactivate, plan update, ticket reply, announcement, settings update) atomically appends an immutable entry to `audit_logs`.
- Firestore rules block all client writes (`allow write: if false;`) to `audit_logs` and `owner_accounts`.
