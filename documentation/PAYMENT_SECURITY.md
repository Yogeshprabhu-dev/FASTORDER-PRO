# Payment Security & Backend Architecture

## Plans
| Plan | Price | Validity |
|---|---:|---|
| Daily | ₹19 | 24 hours |
| Weekly | ₹99 | 7 days |
| Monthly | ₹299 | 30 days |

Manual renewal only; no automatic recurring billing.

## Security Guarantees
- **No Razorpay secret keys in APK**: `RAZORPAY_KEY_SECRET` and `RAZORPAY_WEBHOOK_SECRET` live only in the trusted backend environment (`backend/server.mjs`).
- **Server-side order creation & validation**: `/api/payments/create-order` validates the plan ID and price server-side and creates the Razorpay order.
- **HMAC-SHA256 verification**: Both `/api/payments/verify` (`orderId|paymentId`) and `/api/webhooks/razorpay` (`x-razorpay-signature` on raw body) verify signatures using `crypto.timingSafeEqual`.
- **Idempotency & duplicate prevention**: Firestore transactions + `processed_webhooks/{eventId}` prevent double activation.
- **Trusted server time & immutable plan snapshots**: Expiry is computed on the server, and `subscriptions/{subId}` stores `planSnapshot` so future price changes do not affect existing purchases.

## Firebase Spark vs Blaze & Cost Considerations
- **Firebase Spark (Free)** cannot make outbound HTTPS calls from Cloud Functions to Razorpay's API.
- **Option A — Separate Trusted Backend (Recommended to keep Firebase on Spark)**: Deploy `backend/` to Cloud Run, Render, Railway, or Fly.io using Firebase Admin SDK service-account credentials.
- **Option B — Firebase Cloud Functions**: Requires upgrading the Firebase project to the **Blaze (pay-as-you-go)** plan.
- **Razorpay**: Test mode is free; live transactions incur standard Razorpay payment gateway fees.
