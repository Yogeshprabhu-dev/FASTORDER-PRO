package com.fastorderpro.core.notifications

import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.permissions.SupportedPackageRegistry
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

data class ObservedNotificationEvent(
    val platform: DriverPlatform,
    val packageName: String,
    val postTimeMillis: Long,
    val hasText: Boolean,
    val title: String? = null,
    val body: String? = null,
    val bigText: String? = null
)

/**
 * Pure filter/dispatcher for notification events.
 * Only supported driver platform packages are accepted; Blinkit, Zepto,
 * messaging, and banking apps are ignored.
 */
@Singleton
class NotificationEventObserver @Inject constructor() {

    private val _events = MutableSharedFlow<ObservedNotificationEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<ObservedNotificationEvent> = _events.asSharedFlow()

    fun onNotificationObserved(
        packageName: String?,
        postTimeMillis: Long,
        hasText: Boolean,
        title: String? = null,
        body: String? = null,
        bigText: String? = null
    ): ObservedNotificationEvent? {
        val platform = SupportedPackageRegistry.resolvePlatform(packageName) ?: return null
        val observed = ObservedNotificationEvent(
            platform = platform,
            packageName = packageName.orEmpty(),
            postTimeMillis = postTimeMillis,
            hasText = hasText,
            title = title?.trim()?.takeIf { it.isNotEmpty() },
            body = body?.trim()?.takeIf { it.isNotEmpty() },
            bigText = bigText?.trim()?.takeIf { it.isNotEmpty() }
        )
        _events.tryEmit(observed)
        return observed
    }
}
