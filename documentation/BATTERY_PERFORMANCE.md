# FASTORDER PRO — Battery & Background Performance

## Implemented Optimizations
1. **Event-Type & Package Filtering**: `fastorder_accessibility_service.xml` restricts delivery to `typeWindowStateChanged | typeNotificationStateChanged` and the 5 supported driver package IDs only (no continuous screen polling).
2. **Master Switch Processing Gate**: `OrderDetectionPipeline.processingEnabled` defaults to `false` and drops events when the Master Switch is OFF or permissions are revoked.
3. **Bounded Traversal & Caches**: `FastOrderAccessibilityService` caps node traversal at depth `8` and `40` text lines; `OrderEventDeduplicator` caps cache size at `500` entries with an `8s` debounce window.
4. **On-Demand ML Kit OCR**: OCR runs only when explicitly permitted and primary text confidence is `< 0.45f` (no continuous screenshot polling).
5. **Lifecycle Cancellation & Timeouts**: `OrderDetectionPipeline` enforces `1,500 ms` timeouts (`withTimeoutOrNull`) and respects `CancellationException`.
6. **Foreground Service Transparency**: `FastOrderMonitorService` runs with `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`, low-importance channel, and stops immediately on permission revocation.
