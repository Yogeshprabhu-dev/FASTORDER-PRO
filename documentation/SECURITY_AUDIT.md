# FASTORDER PRO — Security Audit Report (Milestone 11)

## Findings & Remediations

| ID | Severity | Affected Component | Evidence | Fix Applied / Status | Verification |
|---|---|---|---|---|---|
| SEC-01 | HIGH | `backend/server.mjs` | API endpoints (`/api/payments/*`, `/api/owner/*`, `/api/support/*`) lacked request rate limiting. | **Fixed**: Added `RateLimiter` (`backend/security/rateLimiter.mjs`) with bounded memory (`25 req/min` sensitive, `60 req/min` support). | `backend/test/securityAudit.test.mjs` |
| SEC-02 | MEDIUM | `AndroidManifest.xml` | Cleartext HTTP traffic was not explicitly blocked at the manifest/network-config level. | **Fixed**: Added `res/xml/network_security_config.xml` (`cleartextTrafficPermitted="false"`) and `android:usesCleartextTraffic="false"`. | Gradle `assembleDebug` + manifest merge |
| SEC-03 | MEDIUM | `backend/server.mjs` | Missing HTTP security headers (`nosniff`, `DENY`, `no-store`) and global Express error handler. | **Fixed**: Added security headers middleware, `64kb` JSON limit, and safe 500 error handler without stack traces. | Code inspection + backend tests |
| SEC-04 | MEDIUM | `OrderDetectionPipeline.kt` | Pipeline processed service events even when Master Switch was OFF. | **Fixed**: Added `processingEnabled` gate controlled by `PermissionGateway` / `DashboardViewModel`. | Unit tests + code inspection |
| SEC-05 | MEDIUM | `Http*BackendClient` | Single-shot HTTP requests without exponential backoff on transient failures. | **Fixed**: Added `NetworkRetryPolicy` (`:core:common`) with jittered backoff and no-retry on `4xx`. | `NetworkRetryPolicyTest` |
| SEC-06 | LOW | `OrderTextExtractor.kt` | `rawSummary` could retain an OTP/PIN string if present in a driver notification. | **Fixed**: Added `OTP_SCRUB_REGEX` redaction (`[REDACTED]`). | `OrderTextExtractorTest` |
| SEC-07 | LOW | `OrderEventDeduplicator.kt` | In-memory map relied only on time-based pruning without a hard size cap. | **Fixed**: Added `MAX_CACHE_ENTRIES = 500` cap. | Unit tests |
| SEC-08 | INFORMATIONAL | `app/build.gradle.kts` | `PAYMENT_BACKEND_URL` points to placeholder `https://api.fastorderpro.example.com` until backend deployment. | **Open (Manual Setup)**: Replace with deployed HTTPS backend URL before release. | `app/build.gradle.kts` |
