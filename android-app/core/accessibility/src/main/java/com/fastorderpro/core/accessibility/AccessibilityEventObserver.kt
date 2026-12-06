package com.fastorderpro.core.accessibility

import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.permissions.SupportedPackageRegistry
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

data class ObservedAccessibilityEvent(
    val platform: DriverPlatform,
    val packageName: String,
    val eventType: Int,
    val timestampMillis: Long,
    val visibleTextLines: List<String> = emptyList()
)

/**
 * Pure filter/dispatcher for accessibility events so filtering logic can be unit-tested
 * independently of the Android framework service.
 */
@Singleton
class AccessibilityEventObserver @Inject constructor() {

    private val _events = MutableSharedFlow<ObservedAccessibilityEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<ObservedAccessibilityEvent> = _events.asSharedFlow()

    fun shouldProcessEvent(
        packageName: String?,
        isPasswordField: Boolean
    ): DriverPlatform? {
        if (isPasswordField) return null
        return SupportedPackageRegistry.resolvePlatform(packageName)
    }

    fun onEventObserved(
        packageName: String?,
        eventType: Int,
        isPasswordField: Boolean,
        timestampMillis: Long,
        visibleTextLines: List<String> = emptyList()
    ): ObservedAccessibilityEvent? {
        val platform = shouldProcessEvent(packageName, isPasswordField) ?: return null
        val observed = ObservedAccessibilityEvent(
            platform = platform,
            packageName = packageName.orEmpty(),
            eventType = eventType,
            timestampMillis = timestampMillis,
            visibleTextLines = visibleTextLines
        )
        _events.tryEmit(observed)
        return observed
    }
}
