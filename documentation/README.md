# FASTORDER PRO

Native Kotlin Android application for Indian captains and drivers, built with Jetpack Compose, Material 3, Hilt, and local Android Accessibility & Notification Listener integration.

## Supported Driver Platforms
- Rapido Captain
- Uber Driver
- Ola Driver
- Namma Yatri
- Porter

Blinkit and Zepto are explicitly excluded.

## Current Milestone Status
- **Milestone 1 (Project Foundation):** Completed — multi-module Gradle project, Material 3 dark design system, navigation shell, and initial Captain Dashboard UI.
- **Milestone 2 (Authentication & Database):** Completed — Firebase Auth (Email/Password), Cloud Firestore captain profile repository, strict Firestore security rules & indexes, and Account Profile UI.
- **Milestone 3 (Android Services):** Completed — Real `AccessibilityService`, `NotificationListenerService`, `ForegroundService`, Permission Centre UI, package filtering, and revocation detection.
- **Milestone 4 (Detection & Extraction Engine):** Completed — Unified `IncomingOrderEvent`, local text extraction, validation, deduplication, expiry, ML Kit OCR fallback, synthetic order tests, and Detection Diagnostics screen.
- **Milestone 5 (Smart Filters):** Completed — Fare Speed, Distance Filter, Go Home, Avoid Routing, Stay in Area geofencing (5 modes, multiple areas, test-match), Extended Filters (AND/OR), DataStore persistence, and independent per-platform configs.
- **Milestone 6 (Platform Profiles & Assisted Acceptance):** Completed — 5 independent platform profiles, `AcceptanceStateMachine` (9 states), `AssistedAcceptanceCoordinator` with permission/membership/service-health guards, manual fallback, and App Connections UI.
- **Milestone 7 (Order History & Earnings):** Completed — Room local database (`order_history`, `manual_earnings`) with unique dedup indexes, offline-first Firestore sync, search/date/platform/state filters, pagination, daily/weekly/monthly verified vs manual vs estimated earnings, and real Dashboard metrics.
- **Milestone 8 (Membership & Payments):** Completed — Daily (₹19), Weekly (₹99), Monthly (₹299) plans, Razorpay Checkout SDK, trusted Node.js payment/webhook backend (`backend/`), idempotent server-side signature verification, complimentary membership support, and live membership enforcement across Dashboard & Auto Acceptor.
- **Milestone 9 (Private Owner Admin Panel):** Completed — Discreet in-APK owner authorization, single-owner provisioning (`provisionOwner.mjs`), server-side role/re-auth/device-allowlist enforcement, captain/membership/plan/payment/support/announcement management, and immutable audit logs.
- **Milestone 10 (Customer Support):** Completed — Captain Support screen (WhatsApp prefilled click-to-chat, `ACTION_DIAL` Call Support, idempotent Ticket creation with retry, Ticket conversation & close, searchable published FAQs) + Owner Support & FAQ management with private internal notes.
- **Milestone 11 (Security, Performance & Privacy Audit):** Completed — Cleartext traffic disabled, backend `RateLimiter`, security headers, Master Switch processing gate, `NetworkRetryPolicy`, OTP scrubbing, and audit docs.
- **Milestone 12 (Release Configuration):** Completed — Release versioning (`1.0.0` / `versionCode 1`), env-var/ignored-properties signing config, R8 keep rules, `BUILD_RELEASE.md`, backend `npm audit`, and `assembleRelease` / `testReleaseUnitTest` / `lintRelease` verification.

## Prerequisites
- JDK 21 (`C:\Program Files\Java\jdk-21.0.12`)
- Android SDK (`%LOCALAPPDATA%\Android\Sdk`, Platform `android-36.1`, Build-Tools `36.1.0`)

## Build & Test Commands (from `android-app/`)
```powershell
cd C:\FASTORDER-PRO\android-app
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
```
