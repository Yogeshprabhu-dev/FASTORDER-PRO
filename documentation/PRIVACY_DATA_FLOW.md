# FASTORDER PRO — Privacy & Data Flow

## 1. Data Collected & Purpose
- **Account Profile (`users/{uid}`)**: Email, display name, optional phone/city — used for Firebase Authentication, captain identification, and support.
- **Order Events (Local Room `order_history` + optional captain-scoped Firestore `order_history`)**: Platform, timestamp, fare, pickup/drop text, distances, filter decision, acceptance state — used for local filtering, history, and earnings summaries. OTP/PIN codes are scrubbed (`[REDACTED]`) and password fields are never read.
- **Location Data**: Not collected continuously. Used locally in memory only when the captain explicitly enables `Go Home` or `Stay in Area` and reliable coordinates are available.
- **Membership & Payments (`payments`, `subscriptions`)**: Order/payment IDs, plan ID, amount, status, server timestamps — processed on the trusted backend for Razorpay verification.
- **Support (`support_tickets`, `support_messages`)**: Category, subject, description, optional order reference. Internal owner notes are isolated in `support_internal_notes` (server-only).

## 2. Data Minimization & Deletion
- Accessibility & Notification services filter strictly to the 5 supported driver package IDs; Blinkit, Zepto, banking, messaging, and unrelated apps are ignored.
- Raw accessibility trees and screenshots are never transmitted to the backend.
- Captains can request account deletion from **Account -> Request Account Deletion**, which sets `deletionRequested = true` and immediately disables automation.
