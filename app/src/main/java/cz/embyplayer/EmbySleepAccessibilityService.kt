package cz.embyplayer

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import cz.embyplayer.system.TvAppsLauncher
import java.lang.ref.WeakReference

/**
 * Minimal AccessibilityService used for:
 * 1) GLOBAL_ACTION_LOCK_SCREEN so Android TV / Android devices can sleep after idle timeout.
 * 2) Optional Home launcher redirection on Android TV devices where the stock launcher has
 *    a higher system intent priority (e.g., priority=2) than regular HOME apps.
 * It does NOT read window content or intercept key presses.
 */
class EmbySleepAccessibilityService : AccessibilityService() {

    private var lastRedirectMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        TvAppsLauncher.refreshStatus()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString().orEmpty()
        val cls = event.className?.toString().orEmpty()
        if (!TvAppsLauncher.shouldRedirectStockHomeEvent(this, pkg, cls)) return

        val now = System.currentTimeMillis()
        if (now - lastRedirectMs < REDIRECT_DEBOUNCE_MS) return
        lastRedirectMs = now

        val homeIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_HOME)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
        }
        runCatching { startActivity(homeIntent) }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instanceRef = null
        TvAppsLauncher.refreshStatus()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instanceRef = null
        TvAppsLauncher.refreshStatus()
        super.onDestroy()
    }

    companion object {
        private const val REDIRECT_DEBOUNCE_MS = 350L

        @Volatile
        private var instanceRef: WeakReference<EmbySleepAccessibilityService>? = null

        fun isEnabled(context: Context): Boolean {
            if (instanceRef?.get() != null) return true
            val enabled = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            }.getOrNull().orEmpty()
            val expected = ComponentName(context, EmbySleepAccessibilityService::class.java)
            return enabled.split(':').any { entry ->
                entry.equals(expected.flattenToString(), ignoreCase = true) ||
                    entry.equals(expected.flattenToShortString(), ignoreCase = true)
            }
        }

        fun lockScreenNow(): Boolean {
            val service = instanceRef?.get() ?: return false
            return runCatching {
                service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            }.getOrDefault(false)
        }

        fun openAccessibilitySettings(context: Context) {
            val intents = listOf(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            for (intent in intents) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent) }.isSuccess) {
                    return
                }
            }
        }
    }
}
