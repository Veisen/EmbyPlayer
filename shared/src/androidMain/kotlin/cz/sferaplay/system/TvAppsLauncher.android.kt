package cz.sferaplay.system

import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

actual object TvAppsLauncher {
    private const val HOME_LAUNCHER_ALIAS = "cz.sferaplay.HomeLauncherAlias"
    private const val PREFS_NAME = "sferaplay_tv_launcher"
    private const val KEY_BYPASS_UNTIL_MS = "bypass_until_ms"
    private const val STOCK_LAUNCHER_BYPASS_MS = 60_000L
    private const val MAX_BANNER_W = 480
    private const val MAX_BANNER_H = 270
    private const val MAX_ICON_SIZE = 192
    private const val MAX_CACHE_ENTRIES = 160

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(TvLauncherState(isSupported = false))
    actual val state: StateFlow<TvLauncherState> = _state.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var packageReceiver: BroadcastReceiver? = null

    @Volatile
    private var accessibilityEnabledProvider: ((Context) -> Boolean)? = null

    @Volatile
    private var cachedStockHomeComponents: Map<String, Set<String>> = emptyMap()

    @Volatile
    private var stockComponentsUpdatedAtMs: Long = 0L

    private val bannerCache = ConcurrentHashMap<String, ByteArray>()
    private val iconCache = ConcurrentHashMap<String, ByteArray>()
    private val missingBannerKeys = ConcurrentHashMap.newKeySet<String>()

    fun configure(
        context: Context,
        isAccessibilityEnabled: (Context) -> Boolean
    ) {
        val ctx = context.applicationContext
        val isFirst = appContext == null
        appContext = ctx
        accessibilityEnabledProvider = isAccessibilityEnabled
        _state.update { it.copy(isSupported = true) }
        if (isFirst) {
            registerPackageReceiver(ctx)
        }
        refreshStatus()
        refreshApps()
    }

    fun release() {
        val ctx = appContext ?: return
        val recv = packageReceiver ?: return
        runCatching { ctx.unregisterReceiver(recv) }
        packageReceiver = null
    }

    /**
     * Called when SferaPlay comes to the foreground so Home redirection re-arms immediately
     * after the user returns from temporarily visiting the stock launcher.
     */
    fun clearStockLauncherBypass(context: Context? = appContext) {
        val ctx = context?.applicationContext ?: return
        runCatching {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().remove(KEY_BYPASS_UNTIL_MS).apply()
        }
    }

    /**
     * Used by SferaSleepAccessibilityService to detect when a stock launcher HOME activity
     * hijacks the foreground despite SferaPlay being selected as the HOME launcher.
     * Safe to call before MainActivity starts (e.g., right after device boot).
     */
    fun shouldRedirectStockHomeEvent(
        context: Context,
        eventPackage: String,
        eventClass: String
    ): Boolean {
        val ctx = context.applicationContext
        if (eventPackage.isBlank() || eventPackage == ctx.packageName) return false

        val aliasEnabled = runCatching {
            ctx.packageManager.getComponentEnabledSetting(ComponentName(ctx, HOME_LAUNCHER_ALIAS)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }.getOrDefault(false)
        if (!aliasEnabled) return false

        val bypassUntil = runCatching {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getLong(KEY_BYPASS_UNTIL_MS, 0L)
        }.getOrDefault(0L)
        if (System.currentTimeMillis() < bypassUntil) return false

        val stockMap = getOrRefreshStockHomeComponents(ctx)
        val classes = stockMap[eventPackage] ?: return false
        if (eventClass.isBlank()) return false
        return classes.any { cls ->
            cls == eventClass ||
                cls.endsWith(".$eventClass") ||
                eventClass.endsWith(".${cls.substringAfterLast('.')}")
        }
    }

    private fun getOrRefreshStockHomeComponents(ctx: Context): Map<String, Set<String>> {
        val now = System.currentTimeMillis()
        if (cachedStockHomeComponents.isNotEmpty() && now - stockComponentsUpdatedAtMs < 30_000L) {
            return cachedStockHomeComponents
        }
        val map = LinkedHashMap<String, MutableSet<String>>()
        runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            ctx.packageManager.queryIntentActivities(homeIntent, 0).forEach { info ->
                val ai = info.activityInfo ?: return@forEach
                val pkg = ai.packageName ?: return@forEach
                val name = ai.name ?: return@forEach
                if (pkg == ctx.packageName) return@forEach
                // Never redirect FallbackHome (used during direct boot / settings transitions).
                if (name.contains("FallbackHome", ignoreCase = true)) return@forEach
                map.getOrPut(pkg) { LinkedHashSet() }.add(name)
            }
        }
        cachedStockHomeComponents = map
        stockComponentsUpdatedAtMs = now
        return map
    }

    private fun registerPackageReceiver(ctx: Context) {
        if (packageReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val pkg = intent?.data?.schemeSpecificPart
                if (!pkg.isNullOrBlank()) {
                    bannerCache.keys.removeIf { it.startsWith("$pkg/") }
                    iconCache.keys.removeIf { it.startsWith("$pkg/") }
                    missingBannerKeys.removeIf { it.startsWith("$pkg/") }
                }
                stockComponentsUpdatedAtMs = 0L
                refreshStatus()
                refreshApps()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                ctx.registerReceiver(receiver, filter)
            }
            packageReceiver = receiver
        }
    }

    actual fun refreshStatus() {
        val ctx = appContext ?: return
        val pm = ctx.packageManager
        val aliasEnabled = runCatching {
            pm.getComponentEnabledSetting(ComponentName(ctx, HOME_LAUNCHER_ALIAS)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }.getOrDefault(false)
        val isDefault = runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolved = pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            resolved?.activityInfo?.packageName == ctx.packageName
        }.getOrDefault(false)
        val hasHomeRole = runCatching {
            val roleManager = ctx.getSystemService(RoleManager::class.java)
            roleManager?.isRoleHeld(RoleManager.ROLE_HOME) == true
        }.getOrDefault(false)
        val a11yEnabled = runCatching {
            accessibilityEnabledProvider?.invoke(ctx) == true
        }.getOrDefault(false)
        val stockPkg = "com.google.android.tvlauncher"
        val (stockInstalled, stockEnabled) = runCatching {
            val ai = pm.getApplicationInfo(stockPkg, 0)
            true to ai.enabled
        }.getOrDefault(false to false)
        _state.update {
            it.copy(
                isSupported = true,
                isLauncherAliasEnabled = aliasEnabled,
                isDefaultLauncher = isDefault,
                hasHomeRole = hasHomeRole,
                isAccessibilityEnabled = a11yEnabled,
                stockLauncherPackage = stockPkg,
                stockLauncherInstalled = stockInstalled,
                stockLauncherEnabled = stockEnabled
            )
        }
    }

    actual fun refreshApps() {
        val ctx = appContext ?: return
        _state.update { it.copy(isLoading = true, isSupported = true) }
        scope.launch {
            val loaded = runCatching { queryInstalledApps(ctx) }.getOrDefault(emptyList())
            _state.update {
                it.copy(
                    isSupported = true,
                    apps = loaded,
                    isLoading = false
                )
            }
        }
    }

    private fun queryInstalledApps(ctx: Context): List<InstalledTvApp> {
        val pm = ctx.packageManager
        val ownPkg = ctx.packageName
        val byPackage = LinkedHashMap<String, InstalledTvApp>()

        fun addEntries(category: String, isTv: Boolean) {
            val queryIntent = Intent(Intent.ACTION_MAIN).addCategory(category)
            val resolvedList: List<ResolveInfo> = runCatching {
                pm.queryIntentActivities(queryIntent, 0)
            }.getOrDefault(emptyList())
            for (info in resolvedList) {
                val ai = info.activityInfo ?: continue
                val pkg = ai.packageName ?: continue
                if (pkg == ownPkg) continue
                val existing = byPackage[pkg]
                if (existing != null && (existing.isTvApp || !isTv)) continue
                val label = runCatching {
                    info.loadLabel(pm).toString().trim()
                }.getOrNull().orEmpty().ifBlank { pkg }
                val isSystem = (ai.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                byPackage[pkg] = InstalledTvApp(
                    packageName = pkg,
                    activityName = ai.name.orEmpty(),
                    label = label,
                    isTvApp = isTv,
                    isSystemApp = isSystem
                )
            }
        }

        // Prefer Leanback TV entries first so TV apps get their TV activity & banner.
        addEntries(Intent.CATEGORY_LEANBACK_LAUNCHER, isTv = true)
        addEntries(Intent.CATEGORY_LAUNCHER, isTv = false)

        val collator = Collator.getInstance(Locale.getDefault()).apply {
            strength = Collator.PRIMARY
        }
        return byPackage.values.sortedWith { a, b ->
            collator.compare(a.label, b.label)
        }
    }

    actual fun launchApp(packageName: String, activityName: String?): Boolean {
        val ctx = appContext ?: return false
        val pm = ctx.packageManager
        return runCatching {
            val explicit = if (!activityName.isNullOrBlank()) {
                Intent(Intent.ACTION_MAIN).apply {
                    component = ComponentName(packageName, activityName)
                    addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
            } else {
                null
            }
            val launchIntent = explicit?.takeIf { pm.resolveActivity(it, 0) != null }
                ?: pm.getLeanbackLaunchIntentForPackage(packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                ?: pm.getLaunchIntentForPackage(packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                ?: return false
            ctx.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    actual fun openAppDetails(packageName: String): Boolean {
        val ctx = appContext ?: return false
        return runCatching {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    actual fun uninstallApp(packageName: String): Boolean {
        val ctx = appContext ?: return false
        return runCatching {
            val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    actual fun setLauncherModeEnabled(enabled: Boolean): Boolean {
        val ctx = appContext ?: return false
        val result = runCatching {
            ctx.packageManager.setComponentEnabledSetting(
                ComponentName(ctx, HOME_LAUNCHER_ALIAS),
                if (enabled) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                },
                PackageManager.DONT_KILL_APP
            )
            true
        }.getOrDefault(false)
        if (!enabled) {
            clearStockLauncherBypass(ctx)
        }
        stockComponentsUpdatedAtMs = 0L
        refreshStatus()
        return result
    }

    actual fun openHomeSettings(): Boolean {
        val ctx = appContext ?: return false
        val candidates = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching {
                ctx.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    actual fun openAccessibilitySettings(): Boolean {
        val ctx = appContext ?: return false
        val candidates = listOf(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching {
                ctx.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    actual fun openSystemSettings(): Boolean {
        val ctx = appContext ?: return false
        return runCatching {
            val intent = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    actual fun openOtherLauncher(): Boolean {
        val ctx = appContext ?: return false
        val pm = ctx.packageManager
        return runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val others = pm.queryIntentActivities(homeIntent, 0)
                .mapNotNull { it.activityInfo }
                .filter { it.packageName != ctx.packageName && !it.name.contains("FallbackHome", ignoreCase = true) }
            val preferred = others.firstOrNull {
                it.packageName == "com.google.android.apps.tv.launcherx" ||
                    it.packageName == "com.google.android.tvlauncher"
            } ?: others.firstOrNull() ?: return false
            // Pause Home redirection temporarily so user can actually stay in stock launcher.
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putLong(KEY_BYPASS_UNTIL_MS, System.currentTimeMillis() + STOCK_LAUNCHER_BYPASS_MS).apply()
            val launch = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                component = ComponentName(preferred.packageName, preferred.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            ctx.startActivity(launch)
            true
        }.getOrDefault(false)
    }

    actual suspend fun loadBannerBytes(app: InstalledTvApp): ByteArray? = withContext(Dispatchers.IO) {
        val key = "${app.packageName}/${app.activityName}"
        bannerCache[key]?.let { return@withContext it }
        if (missingBannerKeys.contains(key)) return@withContext null
        val ctx = appContext ?: return@withContext null
        val pm = ctx.packageManager
        val bytes = runCatching {
            val cn = if (app.activityName.isNotBlank()) ComponentName(app.packageName, app.activityName) else null
            val drawable = (cn?.let { runCatching { pm.getActivityBanner(it) }.getOrNull() })
                ?: runCatching { pm.getApplicationBanner(app.packageName) }.getOrNull()
            drawable?.let { drawableToPngBytes(it, MAX_BANNER_W, MAX_BANNER_H, preferLandscape = true) }
        }.getOrNull()
        if (bytes != null) {
            if (bannerCache.size >= MAX_CACHE_ENTRIES) bannerCache.clear()
            bannerCache[key] = bytes
        } else {
            if (missingBannerKeys.size >= MAX_CACHE_ENTRIES) missingBannerKeys.clear()
            missingBannerKeys.add(key)
        }
        bytes
    }

    actual suspend fun loadIconBytes(app: InstalledTvApp): ByteArray? = withContext(Dispatchers.IO) {
        val key = "${app.packageName}/${app.activityName}"
        iconCache[key]?.let { return@withContext it }
        val ctx = appContext ?: return@withContext null
        val pm = ctx.packageManager
        val bytes = runCatching {
            val cn = if (app.activityName.isNotBlank()) ComponentName(app.packageName, app.activityName) else null
            val drawable = (cn?.let { runCatching { pm.getActivityIcon(it) }.getOrNull() })
                ?: runCatching { pm.getApplicationIcon(app.packageName) }.getOrNull()
            drawable?.let { drawableToPngBytes(it, MAX_ICON_SIZE, MAX_ICON_SIZE, preferLandscape = false) }
        }.getOrNull()
        if (bytes != null) {
            if (iconCache.size >= MAX_CACHE_ENTRIES) iconCache.clear()
            iconCache[key] = bytes
        }
        bytes
    }

    private fun drawableToPngBytes(
        drawable: Drawable,
        maxW: Int,
        maxH: Int,
        preferLandscape: Boolean
    ): ByteArray? {
        val iw = drawable.intrinsicWidth.takeIf { it > 0 } ?: if (preferLandscape) 320 else 144
        val ih = drawable.intrinsicHeight.takeIf { it > 0 } ?: if (preferLandscape) 180 else 144
        val scale = minOf(maxW.toFloat() / iw.toFloat(), maxH.toFloat() / ih.toFloat(), 1f)
        val w = (iw * scale).toInt().coerceIn(1, maxW)
        val h = (ih * scale).toInt().coerceIn(1, maxH)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, w, h)
        drawable.draw(canvas)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
        bmp.recycle()
        return out.toByteArray()
    }
}
