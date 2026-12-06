package com.fastorderpro.core.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.fastorderpro.core.permissions.ServiceHealthRegistry
import com.fastorderpro.core.permissions.SupportedPackageRegistry
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Local Android AccessibilityService for FASTORDER PRO.
 *
 * Milestone 3 scope: service lifecycle management, permission/connection health reporting,
 * and safe package-filtered event observation only. Automatic UI interaction is not
 * performed in this milestone.
 */
class FastOrderAccessibilityService : AccessibilityService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface AccessibilityEntryPoint {
        fun serviceHealthRegistry(): ServiceHealthRegistry
        fun eventObserver(): AccessibilityEventObserver
    }

    private val entryPoint: AccessibilityEntryPoint by lazy {
        EntryPointAccessors.fromApplication(applicationContext, AccessibilityEntryPoint::class.java)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        entryPoint.serviceHealthRegistry().onAccessibilityConnected()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (!SupportedPackageRegistry.isSupportedPackage(pkg)) return
        val isPassword = event.isPassword
        val now = System.currentTimeMillis()
        val textLines = if (isPassword) {
            emptyList()
        } else {
            extractVisibleTextLines(event)
        }

        val observed = entryPoint.eventObserver().onEventObserved(
            packageName = pkg,
            eventType = event.eventType,
            isPasswordField = isPassword,
            timestampMillis = now,
            visibleTextLines = textLines
        )
        if (observed != null) {
            entryPoint.serviceHealthRegistry().onAccessibilityEventObserved(
                platform = observed.platform,
                timestampMillis = now
            )
        }
    }

    override fun onInterrupt() {
        entryPoint.serviceHealthRegistry()
            .onAccessibilityDisconnected("Accessibility service interrupted by system")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        entryPoint.serviceHealthRegistry()
            .onAccessibilityDisconnected("Accessibility service unbound or permission revoked")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        entryPoint.serviceHealthRegistry()
            .onAccessibilityDisconnected("Accessibility service destroyed")
        super.onDestroy()
    }

    private fun extractVisibleTextLines(event: AccessibilityEvent): List<String> {
        val lines = LinkedHashSet<String>()
        event.text?.forEach { charSeq ->
            val cleaned = charSeq?.toString()?.trim().orEmpty()
            if (cleaned.isNotEmpty()) lines.add(cleaned)
        }
        val root = event.source ?: rootInActiveWindow
        if (root != null && SupportedPackageRegistry.isSupportedPackage(root.packageName?.toString())) {
            collectNodeText(root, lines, depth = 0)
        }
        return lines.toList()
    }

    private fun collectNodeText(
        node: AccessibilityNodeInfo,
        out: MutableSet<String>,
        depth: Int
    ) {
        if (depth > MAX_TREE_DEPTH || out.size >= MAX_TEXT_LINES) return
        if (node.isPassword) return

        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }

        val count = node.childCount
        for (i in 0 until count) {
            if (out.size >= MAX_TEXT_LINES) break
            val child = node.getChild(i) ?: continue
            collectNodeText(child, out, depth + 1)
        }
    }

    private companion object {
        const val MAX_TREE_DEPTH = 8
        const val MAX_TEXT_LINES = 40
    }
}
