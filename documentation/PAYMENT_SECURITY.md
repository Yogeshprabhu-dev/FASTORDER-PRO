# Payment Security & Backend Architecture

## Plans (Centralized in `backend/payments/plans.mjs`)
| Plan | Price | Validity |
|---|---:|---|
| Daily | ₹19 | 24 hours |
| Weekly | ₹99 | 7 days |
| Monthly | ₹299 | 30 days |

Manual renewal only; no automatic recurring billing.

## Active Payment Provider (`MANUAL_UPI`)
- Backend configuration (`backend/config/paymentConfig.mjs`):
  ```json
  {
    "activePaymentProvider": "MANUAL_UPI",
    "razorpayEnabled": false
  }
  ```
- Provider selection is controlled **strictly on the backend**. Client-supplied provider overrides are rejected (`PAYMENT_PROVIDER_MISMATCH`).
- **How to configure the UPI ID**:
  - Set `FASTORDER_UPI_ID` (e.g., `yourbusiness@icici`), `FASTORDER_UPI_PAYEE_NAME` (`FASTORDER PRO`), and optionally `FASTORDER_UPI_INSTRUCTIONS` on the Node.js backend host (Render environment variables).
- **How to replace the placeholder QR code**:
  - In `android-app/feature/membership/src/main/java/com/fastorderpro/feature/membership/MembershipScreen.kt`, replace the placeholder `ManualUpiPaymentCard` QR box and `savePlaceholderQrToGallery` bitmap with your official static/merchant UPI QR drawable or image asset (`res/drawable/ic_fastorder_upi_qr.png`).
- **How to verify a payment**:
  1. Captain creates a payment request (`POST /api/payments/requests`), pays via UPI, enters the UTR reference, optionally attaches a screenshot (`POST /api/payments/requests/:id/screenshot`), and submits (`POST /api/payments/requests/:id/submit`).
  2. Status becomes `SUBMITTED` (`PAYMENT_PENDING_VERIFICATION` in UI). Captains can also tap **Send Details via WhatsApp** to open WhatsApp with a prefilled verification message and manually attach their screenshot.
  3. Admin checks the actual bank/UPI statement for the exact amount and UTR reference.
- **How to approve or reject membership**:
  - From the in-app **Owner Admin Panel -> Payments**, inspect the request, view the authorized screenshot if attached (`GET /api/owner/payment-requests/:id/screenshot`), and tap **Approve** (`POST /api/owner/payment-requests/:id/approve`) or enter a rejection reason and tap **Reject** (`POST /api/owner/payment-requests/:id/reject`).
  - Approval runs inside a Firestore transaction: checks owner authorization, prevents self-approval, verifies plan/amount, locks `used_utrs/{utr}`, activates membership via `MembershipActivationService`, computes server-side expiry, and writes an immutable `audit_logs` entry.

## Private Screenshot Storage
- Screenshots are uploaded via authenticated `POST /api/payments/requests/:id/screenshot` (magic-byte validated for JPEG/PNG/WEBP, max 5 MB) to a private Firebase Storage bucket (`FIREBASE_STORAGE_BUCKET`) under server-generated random object names (`payment_proofs/<captainUid>/<paymentRequestId>/<uuid>.<ext>`).
- No public permanent download URLs are created. Downloads are served only through authenticated backend endpoints (`GET /api/payments/requests/:id/screenshot` and `GET /api/owner/payment-requests/:id/screenshot`).

## Future Razorpay Integration & Obsolete Files
- **Reusable / Retained**:
  - `backend/payments/membershipActivationService.mjs` (shared server-side activation)
  - `backend/payments/providers/PaymentProvider.mjs` & `RazorpayProvider.mjs`
  - `backend/payments/razorpayCrypto.mjs` & `backend/webhooks/webhookHandler.mjs`
  - `android-app/feature/membership/.../RazorpayCheckoutBus.kt` (isolated future bus, not wired into `MainActivity` or `MembershipViewModel`)
- **Removed from Active Flow**:
  - `com.razorpay:checkout` removed from `app/build.gradle.kts` and `feature/membership/build.gradle.kts`, and `Checkout.preload` / `PaymentResultWithDataListener` removed from `MainActivity.kt`.
- **Re-enabling Razorpay in a Future Release**:
  1. Set `RAZORPAY_ENABLED=true`, `ACTIVE_PAYMENT_PROVIDER=RAZORPAY`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, and `RAZORPAY_WEBHOOK_SECRET` on the backend.
  2. Re-enable `com.razorpay:checkout` in Android and wire `RazorpayCheckoutBus` in `MainActivity.kt`.
  3. Keep `RAZORPAY_KEY_SECRET` and `RAZORPAY_WEBHOOK_SECRET` strictly on the backend.
