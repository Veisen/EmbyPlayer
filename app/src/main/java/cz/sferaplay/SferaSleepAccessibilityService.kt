package cz.sferaplay

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import cz.sferaplay.model.RemoteActionKind
import cz.sferaplay.system.RemoteKeyMapper
import cz.sferaplay.system.TvAppsLauncher
import java.lang.ref.WeakReference

/**
 * Minimal AccessibilityService used for:
 * 1) GLOBAL_ACTION_LOCK_SCREEN so Android TV / Android devices can sleep after idle timeout.
 * 2) Optional Home launcher redirection on Android TV devices where the stock launcher has
 *    a higher system intent priority (e.g., priority=2) than regular HOME apps.
 * 3) Global remote-control key remapping when the user configures custom button actions.
 * It does NOT read window content or log keystrokes.
 */
class SferaSleepAccessibilityService : AccessibilityService() {

    private var lastRedirectMs: Long = 0L
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        RemoteKeyMapper.ensureLoaded(this)
        TvAppsLauncher.refreshStatus()
        RemoteKeyMapper.refreshStatus()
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

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        val keyEvent = event ?: return false
        val keyCode = keyEvent.keyCode

        if (RemoteKeyMapper.isReservedNavigationKey(keyCode)) {
            return false
        }

        RemoteKeyMapper.ensureLoaded(this)

        if (RemoteKeyMapper.state.value.isCapturingKey) {
            if (keyEvent.action == KeyEvent.ACTION_DOWN && keyEvent.repeatCount == 0) {
                val dev = keyEvent.device
                mainHandler.post { RemoteKeyMapper.onKeyCaptured(keyCode, dev) }
            }
            return true
        }

        val deviceDescriptor = keyEvent.device?.takeUnless { it.isVirtual }?.let {
            RemoteKeyMapper.stableDeviceDescriptor(it)
        }
        val mapping = RemoteKeyMapper.findMapping(keyCode, deviceDescriptor) ?: return false
        val kind = RemoteActionKind.fromId(mapping.actionId)
        if (kind == RemoteActionKind.DEFAULT) return false

        if (keyEvent.action == KeyEvent.ACTION_DOWN && keyEvent.repeatCount == 0) {
            executeMappedAction(kind, mapping.targetPackageName)
        }
        return true
    }

    private fun executeMappedAction(kind: RemoteActionKind, targetPackageName: String?) {
        when (kind) {
            RemoteActionKind.DEFAULT -> Unit
            RemoteActionKind.NONE -> Unit
            RemoteActionKind.LOCK_SCREEN -> {
                runCatching { performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }
            }
            RemoteActionKind.LAUNCH_APP -> {
                val pkg = targetPackageName?.takeIf { it.isNotBlank() } ?: return
                if (pkg == packageName) {
                    launchMainWithRemoteAction(RemoteActionKind.GO_HOME.id, null)
                } else {
                    val pm = packageManager
                    val launchIntent = pm.getLeanbackLaunchIntentForPackage(pkg)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    } ?: pm.getLaunchIntentForPackage(pkg)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    }
                    if (launchIntent != null) {
                        runCatching { startActivity(launchIntent) }
                    }
                }
            }
            else -> {
                mainHandler.post {
                    val handledInForeground = RemoteKeyMapper.dispatchInForeground(
                        kind.id,
                        targetPackageName
                    )
                    if (!handledInForeground) {
                        launchMainWithRemoteAction(kind.id, targetPackageName)
                    }
                }
            }
        }
    }

    private fun launchMainWithRemoteAction(actionId: String, targetPackageName: String?) {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            putExtra(MainActivity.EXTRA_REMOTE_ACTION, actionId)
            if (!targetPackageName.isNullOrBlank()) {
                putExtra(MainActivity.EXTRA_REMOTE_TARGET_PKG, targetPackageName)
            }
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        runCatching { startActivity(intent) }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instanceRef = null
        TvAppsLauncher.refreshStatus()
        RemoteKeyMapper.refreshStatus()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instanceRef = null
        TvAppsLauncher.refreshStatus()
        RemoteKeyMapper.refreshStatus()
        super.onDestroy()
    }

    companion object {
        private const val REDIRECT_DEBOUNCE_MS = 350L

        @Volatile
        private var instanceRef: WeakReference<SferaSleepAccessibilityService>? = null

        fun isEnabled(context: Context): Boolean {
            if (instanceRef?.get() != null) return true
            val enabled = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            }.getOrNull().orEmpty()
            val expected = ComponentName(context, SferaSleepAccessibilityService::class.java)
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
                if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
                    return
                }
            }
        }
    }
}
