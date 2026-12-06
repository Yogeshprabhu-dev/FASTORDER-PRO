# Platform Compatibility Report

Each supported driver platform maintains an independent compatibility profile. Blinkit and Zepto are explicitly excluded.

| Platform | Package ID | Observation (Notifications / Accessibility) | Assisted Auto-Accept | Physical Device Verified | Fallback |
|---|---|---|---|---|---|
| Rapido Captain | `com.rapido.rider` | Implemented | Pending real-device UI verification | No | Manual fallback |
| Uber Driver | `com.ubercab.driver` | Implemented | Pending real-device UI verification | No | Manual fallback |
| Ola Driver | `com.olacabs.oladriver` | Implemented | Pending real-device UI verification | No | Manual fallback |
| Namma Yatri | `in.juspay.nammayatripartner` | Implemented | Pending real-device UI verification | No | Manual fallback |
| Porter | `com.theporter.android.driverapp` | Implemented | Pending real-device UI verification | No | Manual fallback |

## Safety & Verification Rules
- Auto-accept toggles remain disabled until `deviceVerified == true` on a physical Android phone.
- `AcceptanceStateMachine` records `ACCEPTED_CONFIRMED` **only** when reliable confirmation evidence is observed; otherwise it retains `UNKNOWN`.
- Blind coordinate clicking is never used.
