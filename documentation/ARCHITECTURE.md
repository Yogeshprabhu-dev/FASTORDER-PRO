# FASTORDER PRO Architecture

## Module Structure
- `:app` — Application entry point (`FastOrderApplication`), `MainActivity`, Compose navigation (`FastOrderNavHost`), and app resources.
- `:core:common` — Shared domain enums and models (`DriverPlatform`, `AcceptanceState`, `MembershipStatus`).
- `:core:design-system` — Dark dashboard Material 3 theme (`FastOrderTheme`, `FastOrderColors`, `FastOrderTypography`) and reusable UI components (`FastOrderCard`, `StatusBadge`, `FastOrderBrandMark`).
- `:feature:dashboard` — Captain Dashboard screen, `DashboardUiState`, `DashboardViewModel`, and unit tests.

## Integration Principles
- Local Android integration only (Accessibility Service, Notification Listener Service, Foreground Service, and optional ML Kit OCR fallback).
- No third-party driver platform APIs or reverse-engineered endpoints.
- Explicit acceptance verification states (`DETECTED` -> `VALIDATING` -> `ELIGIBLE` -> `ACTION_REQUESTED` -> `ACCEPTED_CONFIRMED` / `UNKNOWN`).
