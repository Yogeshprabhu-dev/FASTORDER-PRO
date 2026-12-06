# Accessibility & Notification Service Setup

## Architecture
FASTORDER PRO uses local Android system services only:
1. **`FastOrderAccessibilityService`** (`:core:accessibility`) — configured via `res/xml/fastorder_accessibility_service.xml` to observe `typeWindowStateChanged` and `typeNotificationStateChanged` events strictly for the 5 supported driver packages.
2. **`FastOrderNotificationListenerService`** (`:core:notifications`) — observes notifications strictly from the 5 supported driver packages.
3. **`FastOrderMonitorService`** (`:core:notifications`) — foreground service (`foregroundServiceType="specialUse"`) displaying a persistent notification while monitoring is active.

## Supported Package IDs (Pending Real-Device Verification)
| Platform | Package ID | Status |
|---|---|---|
| Rapido Captain | `com.rapido.rider` | Pending device verification |
| Uber Driver | `com.ubercab.driver` | Pending device verification |
| Ola Driver | `com.olacabs.oladriver` | Pending device verification |
| Namma Yatri | `in.juspay.nammayatripartner` | Pending device verification |
| Porter | `com.theporter.android.driverapp` | Pending device verification |

Blinkit and Zepto are explicitly excluded.

## Privacy & Safety Guarantees
- Permissions are never enabled silently; the captain must manually grant them in Android Settings via the **Permission Centre**.
- Password fields (`AccessibilityEvent.isPassword`) and unrelated applications are ignored.
- Revoking Accessibility or Notification Access automatically stops `FastOrderMonitorService` and turns OFF the Master Switch.
- Automatic order acceptance is **not** performed in Milestone 3.
