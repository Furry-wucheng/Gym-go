package com.gymgo.app.shortcut

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

enum class LekeTarget(
    val label: String,
    val viewId: String,
    val fallbackText: String
) {
    OPEN_DOOR(
        label = "开门",
        viewId = "com.leoao.fitness:id/tv_home_top_bar_action1_txt",
        fallbackText = "开门"
    ),
    SCAN_QR(
        label = "扫一扫",
        viewId = "com.leoao.fitness:id/tv_home_top_bar_action2_txt",
        fallbackText = "扫一扫"
    )
}

/**
 * Lightweight, strictly user-triggered AccessibilityService scoped only to `com.leoao.fitness`.
 * Dormant at all times except during the 8-second window immediately after the user taps
 * the 开门码 / 扫一扫 shortcut inside GymGo.
 */
class LekeShortcutAccessibilityService : AccessibilityService() {

    companion object {
        private const val LEKE_PKG = "com.leoao.fitness"
        private const val SKIP_AD_ID = "com.leoao.fitness:id/tv_skip_advertisement"
        private const val ARM_TIMEOUT_MS = 8_000L

        @Volatile
        private var armedTarget: LekeTarget? = null

        @Volatile
        private var armedUntilElapsed: Long = 0L

        @Volatile
        private var lastSkipClickElapsed: Long = 0L

        @Volatile
        var isConnected: Boolean = false
            private set

        fun arm(target: LekeTarget) {
            armedTarget = target
            armedUntilElapsed = SystemClock.elapsedRealtime() + ARM_TIMEOUT_MS
            lastSkipClickElapsed = 0L
        }

        fun disarm() {
            armedTarget = null
            armedUntilElapsed = 0L
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isConnected = false
        disarm()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isConnected = false
        disarm()
        super.onDestroy()
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val target = armedTarget ?: return
        val now = SystemClock.elapsedRealtime()
        if (now > armedUntilElapsed) {
            disarm()
            return
        }
        if (event?.packageName?.toString() != LEKE_PKG) return
        val root = rootInActiveWindow ?: return

        try {
            // 1. If the splash overlay skip button is visible, click it first (debounced)
            val skipNode = findVisibleNodeById(root, SKIP_AD_ID)
            if (skipNode != null) {
                if (now - lastSkipClickElapsed >= 500L) {
                    if (clickSelfOrParent(skipNode)) {
                        lastSkipClickElapsed = now
                    }
                }
                return
            }

            // 2. Otherwise locate and click the requested home button (开门 / 扫一扫)
            val targetNode = findVisibleNodeById(root, target.viewId)
                ?: findVisibleNodeByExactText(root, target.fallbackText)
            if (targetNode != null && clickSelfOrParent(targetNode)) {
                disarm()
            }
        } finally {
            @Suppress("DEPRECATION")
            runCatching { root.recycle() }
        }
    }

    private fun findVisibleNodeById(root: AccessibilityNodeInfo, id: String): AccessibilityNodeInfo? {
        val list = root.findAccessibilityNodeInfosByViewId(id) ?: return null
        return list.firstOrNull { isNodeVisibleOnScreen(it) }
    }

    private fun findVisibleNodeByExactText(root: AccessibilityNodeInfo, text: String): AccessibilityNodeInfo? {
        val list = root.findAccessibilityNodeInfosByText(text) ?: return null
        return list.firstOrNull {
            it.text?.toString()?.trim() == text && isNodeVisibleOnScreen(it)
        }
    }

    private fun isNodeVisibleOnScreen(node: AccessibilityNodeInfo): Boolean {
        if (!node.isVisibleToUser) return false
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return rect.width() > 4 && rect.height() > 4
    }

    private fun clickSelfOrParent(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur.isClickable && cur.isEnabled) {
                return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            cur = cur.parent
            depth++
        }
        return false
    }
}

enum class LekeLaunchOutcome {
    LAUNCHED_WITH_AUTO_CLICK,
    LAUNCHED_MAIN_ONLY,
    NOT_INSTALLED
}

object LekeLauncher {
    private const val LEKE_PKG = "com.leoao.fitness"
    private const val LEKE_MAIN_URI = "lekefitness://com.leoao.fitness/main"

    fun launch(context: Context, target: LekeTarget, fallbackDeepLink: String? = null): LekeLaunchOutcome {
        val hasAccessibility = LekeShortcutAccessibilityService.isConnected
        if (hasAccessibility) {
            LekeShortcutAccessibilityService.arm(target)
        }

        // Launch LeFit's publicly exported MainActivity directly to skip SplashActivity
        val started = runCatching {
            val intent = Intent("android.intent.action.oppopush", Uri.parse(LEKE_MAIN_URI)).apply {
                setClassName(LEKE_PKG, "$LEKE_PKG.main.MainActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess || (!fallbackDeepLink.isNullOrBlank() && runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackDeepLink.trim())).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess) || runCatching {
            val launch = context.packageManager.getLaunchIntentForPackage(LEKE_PKG) ?: return@runCatching false
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            true
        }.getOrDefault(false)

        if (!started) {
            LekeShortcutAccessibilityService.disarm()
            return LekeLaunchOutcome.NOT_INSTALLED
        }
        return if (hasAccessibility) {
            LekeLaunchOutcome.LAUNCHED_WITH_AUTO_CLICK
        } else {
            LekeLaunchOutcome.LAUNCHED_MAIN_ONLY
        }
    }
}
