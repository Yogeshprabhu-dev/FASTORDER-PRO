package com.fastorderpro.core.permissions

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fastorderpro.core.common.DriverPlatform
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidPermissionChecker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val serviceHealthRegistry: ServiceHealthRegistry
) {

    fun checkPermissions(accessibilityServiceClassName: String): PermissionSnapshot {
        val accessibility = isAccessibilityServiceEnabled(accessibilityServiceClassName)
        val notificationListener = isNotificationListenerEnabled()
        val postNotifications = isPostNotificationsGranted()
        val batteryIgnored = isBatteryOptimizationIgnored()
        val installed = checkInstalledPlatforms()

        return PermissionSnapshot(
            accessibilityEnabled = accessibility,
            notificationListenerEnabled = notificationListener,
            postNotificationsGranted = postNotifications,
            batteryOptimizationIgnored = batteryIgnored,
            foregroundServiceRunning = serviceHealthRegistry.healthState.value.foregroundServiceRunning,
            installedPlatforms = installed,
            lastCheckedAtMillis = System.currentTimeMillis()
        )
    }

    fun isAccessibilityServiceEnabled(serviceClassName: String): Boolean {
        val expectedComponent = ComponentName(context.packageName, serviceClassName)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentString = splitter.next()
            val enabledComponent = ComponentName.unflattenFromString(componentString)
            if (enabledComponent != null && enabledComponent == expectedComponent) {
                return true
            }
        }
        return false
    }

    fun isNotificationListenerEnabled(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun isPostNotificationsGranted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isBatteryOptimizationIgnored(): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return false
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun checkInstalledPlatforms(): Map<DriverPlatform, Boolean> {
        val pm = context.packageManager
        return SupportedPackageRegistry.profiles.associate { profile ->
            val installed = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        profile.primaryPackageId,
                        PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(profile.primaryPackageId, 0)
                }
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
            profile.platform to installed
        }
    }
}

object SettingsIntentFactory {
    fun accessibilitySettings(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun notificationListenerSettings(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun appNotificationSettings(packageName: String): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun batteryOptimizationSettings(packageName: String): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
