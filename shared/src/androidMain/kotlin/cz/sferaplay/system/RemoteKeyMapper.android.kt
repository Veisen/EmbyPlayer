package cz.sferaplay.system

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.InputDevice
import android.view.KeyEvent
import cz.sferaplay.model.RemoteActionKind
import cz.sferaplay.model.RemoteKeyMapping
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json

actual object RemoteKeyMapper {
    private const val PREFS_NAME = "sferaplay_remote_keys"
    private const val KEY_MAPPINGS_JSON = "mappings_json"
    private const val KEY_ENABLED = "remapping_enabled"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _state = MutableStateFlow(RemoteKeyMapperState())
    actual val state: StateFlow<RemoteKeyMapperState> = _state.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var accessibilityEnabledProvider: ((Context) -> Boolean)? = null

    @Volatile
    private var assistantRoleRequestLauncher: ((Intent) -> Unit)? = null

    @Volatile
    private var remappingEnabledFlag: Boolean = true

    @Volatile
    private var activeMappings: List<RemoteKeyMapping> = emptyList()

    @Volatile
    private var inAppDispatcher: ((actionId: String, targetPackageName: String?) -> Boolean)? = null

    @Volatile
    private var isForegroundResumed: Boolean = false

    @Volatile
    private var loadedFromPrefs: Boolean = false

    @Volatile
    private var inputListenerRegistered: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())

    private val inputDeviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = refreshConnectedDevices()
        override fun onInputDeviceRemoved(deviceId: Int) = refreshConnectedDevices()
        override fun onInputDeviceChanged(deviceId: Int) = refreshConnectedDevices()
    }

    fun configure(
        context: Context,
        isAccessibilityEnabled: (Context) -> Boolean,
        onLaunchAssistantRoleIntent: ((Intent) -> Unit)? = null
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        accessibilityEnabledProvider = isAccessibilityEnabled
        if (onLaunchAssistantRoleIntent != null) {
            assistantRoleRequestLauncher = onLaunchAssistantRoleIntent
        }
        loadSettingsFromPrefs(ctx)
        registerInputListenerIfNeeded(ctx)
        refreshStatus()
        refreshConnectedDevices()
    }

    private fun registerInputListenerIfNeeded(ctx: Context) {
        if (inputListenerRegistered) return
        runCatching {
            val im = ctx.getSystemService(Context.INPUT_SERVICE) as? InputManager ?: return
            im.registerInputDeviceListener(inputDeviceListener, mainHandler)
            inputListenerRegistered = true
        }
    }

    fun setForegroundActive(
        resumed: Boolean,
        dispatcher: ((actionId: String, targetPackageName: String?) -> Boolean)? = null
    ) {
        isForegroundResumed = resumed
        inAppDispatcher = if (resumed) dispatcher else null
    }

    fun dispatchInForeground(actionId: String, targetPackageName: String?): Boolean {
        if (!isForegroundResumed) return false
        return inAppDispatcher?.invoke(actionId, targetPackageName) == true
    }

    fun ensureLoaded(context: Context) {
        val ctx = context.applicationContext
        if (appContext == null) {
            appContext = ctx
        }
        if (!loadedFromPrefs) {
            loadSettingsFromPrefs(ctx)
        }
        registerInputListenerIfNeeded(ctx)
    }

    private fun loadSettingsFromPrefs(ctx: Context) {
        runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val enabled = prefs.getBoolean(KEY_ENABLED, true)
            val raw = prefs.getString(KEY_MAPPINGS_JSON, null)?.takeIf { it.isNotBlank() }
            val list = if (raw != null) {
                json.decodeFromString<List<RemoteKeyMapping>>(raw)
            } else {
                emptyList()
            }
            remappingEnabledFlag = enabled
            activeMappings = list.filter { it.enabled && it.actionId != RemoteActionKind.DEFAULT.id }
            loadedFromPrefs = true
            _state.update { it.copy(remappingEnabled = enabled) }
        }
    }

    actual fun refreshStatus() {
        val ctx = appContext ?: return
        val a11yEnabled = runCatching {
            accessibilityEnabledProvider?.invoke(ctx) == true
        }.getOrDefault(false)
        val roleSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && runCatching {
            val rm = ctx.getSystemService(RoleManager::class.java)
            rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT)
        }.getOrDefault(false)
        val isAssistant = checkIsDefaultAssistant(ctx)
        val (currentPkg, currentLabel, fallbackPkg, fallbackLabel) = resolveAssistantDetails(ctx)
        _state.update {
            it.copy(
                isSupported = true,
                remappingEnabled = remappingEnabledFlag,
                isAccessibilityEnabled = a11yEnabled,
                isAssistantRoleSupported = roleSupported,
                isDefaultAssistant = isAssistant,
                currentAssistantPackage = currentPkg,
                currentAssistantLabel = currentLabel,
                fallbackAssistantPackage = fallbackPkg,
                fallbackAssistantLabel = fallbackLabel
            )
        }
    }

    actual fun refreshConnectedDevices() {
        val ctx = appContext ?: return
        val devices = runCatching {
            val im = ctx.getSystemService(Context.INPUT_SERVICE) as? InputManager
            val ids = im?.inputDeviceIds ?: InputDevice.getDeviceIds()
            ids.toList().mapNotNull { id ->
                val dev = im?.getInputDevice(id) ?: InputDevice.getDevice(id) ?: return@mapNotNull null
                if (dev.isVirtual) return@mapNotNull null
                val name = dev.name?.trim().orEmpty()
                if (name.isBlank()) return@mapNotNull null
                val sources = dev.sources
                val isGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                    (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                val hasKeyboard = (sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD
                val hasDpad = (sources and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD
                val hasMouse = (sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
                val isAlphabetic = dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
                if (!isGamepad && !hasKeyboard && !hasDpad && !hasMouse) return@mapNotNull null

                val lower = name.lowercase()
                val looksLikeRemote = lower.contains("remote") ||
                    lower.contains("g10") ||
                    lower.contains("g20") ||
                    lower.contains("cec") ||
                    lower.contains("ir_keypad") ||
                    lower.contains("keypad") ||
                    lower.contains("tv") ||
                    lower.contains("airmouse") ||
                    lower.contains("rc")

                val type = when {
                    looksLikeRemote && (hasKeyboard || hasDpad) -> InputDeviceType.REMOTE
                    isGamepad -> InputDeviceType.GAMEPAD
                    hasDpad && !isAlphabetic -> InputDeviceType.REMOTE
                    isAlphabetic -> InputDeviceType.KEYBOARD
                    hasKeyboard -> InputDeviceType.REMOTE
                    hasMouse -> InputDeviceType.MOUSE
                    else -> InputDeviceType.OTHER
                }

                val descriptor = stableDeviceDescriptor(dev)
                ConnectedInputDevice(
                    id = dev.id,
                    name = name,
                    descriptor = descriptor,
                    vendorId = dev.vendorId,
                    productId = dev.productId,
                    isExternal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) dev.isExternal else true,
                    deviceType = type
                )
            }
                .distinctBy { it.descriptor }
                .sortedWith(
                    compareBy<ConnectedInputDevice>(
                        {
                            when (it.deviceType) {
                                InputDeviceType.REMOTE -> 0
                                InputDeviceType.GAMEPAD -> 1
                                InputDeviceType.KEYBOARD -> 2
                                InputDeviceType.MOUSE -> 3
                                InputDeviceType.OTHER -> 4
                            }
                        },
                        { !it.isExternal },
                        { it.name.lowercase() }
                    )
                )
        }.getOrDefault(emptyList())

        _state.update { it.copy(connectedDevices = devices) }
    }

    fun stableDeviceDescriptor(device: InputDevice): String {
        val raw = device.descriptor?.trim().orEmpty()
        if (raw.isNotEmpty()) return raw
        return "name:${device.name.orEmpty().trim()}:${device.vendorId}:${device.productId}"
    }

    private data class AssistantDetails(
        val currentPackage: String,
        val currentLabel: String,
        val fallbackPackage: String,
        val fallbackLabel: String
    )

    private fun resolveAssistantDetails(ctx: Context): AssistantDetails {
        val pm = ctx.packageManager
        val currentRaw = runCatching {
            Settings.Secure.getString(ctx.contentResolver, "assistant")
        }.getOrNull().orEmpty().ifBlank {
            runCatching {
                Settings.Secure.getString(ctx.contentResolver, "voice_interaction_service")
            }.getOrNull().orEmpty()
        }
        val currentPkg = currentRaw.substringBefore('/').trim()
        val currentLabel = if (currentPkg.isNotBlank()) {
            runCatching {
                val ai = pm.getApplicationInfo(currentPkg, 0)
                pm.getApplicationLabel(ai).toString()
            }.getOrDefault(currentPkg)
        } else {
            ""
        }

        val otherVoiceServices = runCatching {
            val intent = Intent("android.service.voice.VoiceInteractionService")
            pm.queryIntentServices(intent, 0)
                .mapNotNull { it.serviceInfo?.packageName }
                .distinct()
                .filter { it != ctx.packageName }
        }.getOrDefault(emptyList())

        val fallbackPkg = otherVoiceServices.firstOrNull { it == "com.google.android.katniss" }
            ?: otherVoiceServices.firstOrNull()
            ?: ""
        val fallbackLabel = if (fallbackPkg.isNotBlank()) {
            runCatching {
                val ai = pm.getApplicationInfo(fallbackPkg, 0)
                pm.getApplicationLabel(ai).toString()
            }.getOrDefault(fallbackPkg)
        } else {
            ""
        }
        return AssistantDetails(currentPkg, currentLabel, fallbackPkg, fallbackLabel)
    }

    private fun checkIsDefaultAssistant(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val held = runCatching {
                ctx.getSystemService(RoleManager::class.java)
                    ?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
            }.getOrDefault(false)
            if (held) return true
        }
        val pkg = ctx.packageName
        val assistSetting = runCatching {
            Settings.Secure.getString(ctx.contentResolver, "assistant")
        }.getOrNull().orEmpty()
        val voiceService = runCatching {
            Settings.Secure.getString(ctx.contentResolver, "voice_interaction_service")
        }.getOrNull().orEmpty()
        return assistSetting.startsWith("$pkg/") || voiceService.startsWith("$pkg/")
    }

    actual fun syncSettings(enabled: Boolean, mappings: List<RemoteKeyMapping>) {
        remappingEnabledFlag = enabled
        activeMappings = mappings.filter { it.enabled && it.actionId != RemoteActionKind.DEFAULT.id }
        loadedFromPrefs = true
        _state.update { it.copy(remappingEnabled = enabled) }
        val ctx = appContext ?: return
        runCatching {
            val encoded = json.encodeToString(mappings)
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putString(KEY_MAPPINGS_JSON, encoded)
                .apply()
        }
    }

    actual fun findMapping(keyCode: Int, deviceDescriptor: String?): RemoteKeyMapping? {
        if (!remappingEnabledFlag) return null
        val list = activeMappings
        if (!deviceDescriptor.isNullOrBlank()) {
            list.firstOrNull {
                it.keyCode == keyCode && it.deviceDescriptor == deviceDescriptor
            }?.let { return it }
        }
        return list.firstOrNull {
            it.keyCode == keyCode && it.deviceDescriptor.isNullOrBlank()
        }
    }

    actual fun startKeyCapture() {
        _state.update { it.copy(isCapturingKey = true, lastCapturedKey = null) }
    }

    actual fun stopKeyCapture() {
        _state.update { it.copy(isCapturingKey = false) }
    }

    actual fun clearCapturedKey() {
        _state.update { it.copy(lastCapturedKey = null) }
    }

    fun onKeyCaptured(keyCode: Int, device: InputDevice? = null): Boolean {
        if (!_state.value.isCapturingKey) return false
        if (isReservedNavigationKey(keyCode)) return false
        val devDescriptor = device?.takeUnless { it.isVirtual }?.let { stableDeviceDescriptor(it) }
        val devName = device?.takeUnless { it.isVirtual }?.name?.trim()?.takeIf { it.isNotBlank() }
        val captured = CapturedRemoteKey(
            keyCode = keyCode,
            label = friendlyKeyLabel(keyCode),
            capturedAtMs = System.currentTimeMillis(),
            deviceDescriptor = devDescriptor,
            deviceName = devName
        )
        _state.update {
            it.copy(
                isCapturingKey = false,
                lastCapturedKey = captured
            )
        }
        if (devDescriptor != null) {
            refreshConnectedDevices()
        }
        return true
    }

    fun isReservedNavigationKey(keyCode: Int): Boolean = keyCode in setOf(
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_BACK,
        KeyEvent.KEYCODE_HOME,
        KeyEvent.KEYCODE_POWER,
        KeyEvent.KEYCODE_VOLUME_UP,
        KeyEvent.KEYCODE_VOLUME_DOWN,
        KeyEvent.KEYCODE_VOLUME_MUTE
    )

    fun friendlyKeyLabel(keyCode: Int): String = when (keyCode) {
        KeyEvent.KEYCODE_TV -> "TV (Televizka)"
        KeyEvent.KEYCODE_TV_INPUT -> "Vstup (TV Input)"
        KeyEvent.KEYCODE_GUIDE -> "Program / Guide"
        KeyEvent.KEYCODE_BOOKMARK -> "Záložka (Bookmark)"
        KeyEvent.KEYCODE_ASSIST -> "Asistent / Mikrofon"
        KeyEvent.KEYCODE_VOICE_ASSIST -> "Hlasový asistent"
        KeyEvent.KEYCODE_SEARCH -> "Hledat (Search)"
        KeyEvent.KEYCODE_INFO -> "Info"
        KeyEvent.KEYCODE_MENU -> "Menu"
        KeyEvent.KEYCODE_SETTINGS -> "Nastavení"
        KeyEvent.KEYCODE_CAPTIONS -> "Titulky (Captions)"
        KeyEvent.KEYCODE_TV_TELETEXT -> "Teletext"
        KeyEvent.KEYCODE_NOTIFICATION -> "Notifikace"
        KeyEvent.KEYCODE_PROG_RED -> "Červené tlačítko"
        KeyEvent.KEYCODE_PROG_GREEN -> "Zelené tlačítko"
        KeyEvent.KEYCODE_PROG_YELLOW -> "Žluté tlačítko"
        KeyEvent.KEYCODE_PROG_BLUE -> "Modré tlačítko"
        KeyEvent.KEYCODE_BUTTON_4 -> "YouTube / Button 4"
        KeyEvent.KEYCODE_STEM_1 -> "Netflix / Stem 1"
        KeyEvent.KEYCODE_BUTTON_8 -> "Prime / Button 8"
        KeyEvent.KEYCODE_BUTTON_12 -> "Disney+ / Button 12"
        KeyEvent.KEYCODE_BUTTON_13 -> "TV Nastavení / Button 13"
        KeyEvent.KEYCODE_BUTTON_14 -> "Button 14"
        KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK -> "Zvuková stopa"
        KeyEvent.KEYCODE_CHANNEL_UP -> "Kanál + (CH+)"
        KeyEvent.KEYCODE_CHANNEL_DOWN -> "Kanál - (CH-)"
        else -> KeyEvent.keyCodeToString(keyCode)
            .removePrefix("KEYCODE_")
            .replace('_', ' ')
    }

    private fun isTelevision(ctx: Context): Boolean {
        val pm = ctx.packageManager
        if (pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)) return true
        val uiMode = ctx.getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager
        return uiMode?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
    }

    actual fun requestAssistantRole(): Boolean {
        val ctx = appContext ?: return false
        // On Android TV, RoleManager.createRequestRoleIntent(ROLE_ASSISTANT) silently does nothing.
        // Opening ACTION_MANAGE_DEFAULT_APP with EXTRA_ROLE_NAME=ROLE_ASSISTANT opens the exact
        // Digital Assistant picker (Google / SferaPlay / None) directly on both TV and phones.
        if (isTelevision(ctx)) {
            return openAssistantSettings()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val launcher = assistantRoleRequestLauncher
            val roleIntent = runCatching {
                val rm = ctx.getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT) && !rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
                    rm.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
                } else {
                    null
                }
            }.getOrNull()
            if (roleIntent != null && launcher != null) {
                return runCatching {
                    launcher(roleIntent)
                    true
                }.getOrDefault(false)
            }
        }
        return openAssistantSettings()
    }

    actual fun openAssistantSettings(): Boolean {
        val ctx = appContext ?: return false
        val directRolePicker = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent("android.intent.action.MANAGE_DEFAULT_APP").apply {
                putExtra("android.intent.extra.ROLE_NAME", RoleManager.ROLE_ASSISTANT)
            }
        } else {
            null
        }
        val intents = buildList {
            if (directRolePicker != null) add(directRolePicker)
            if (isTelevision(ctx)) {
                add(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                add(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
            } else {
                add(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
                add(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            }
            add(Intent(Settings.ACTION_SETTINGS))
        }
        val pm = ctx.packageManager
        for (intent in intents) {
            if (intent.resolveActivity(pm) == null) continue
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { ctx.startActivity(intent); true }.getOrDefault(false)) {
                return true
            }
        }
        return false
    }

    actual fun presetButtons(): List<RemoteButtonPreset> = listOf(
        RemoteButtonPreset(KeyEvent.KEYCODE_TV, friendlyKeyLabel(KeyEvent.KEYCODE_TV)),
        RemoteButtonPreset(KeyEvent.KEYCODE_TV_INPUT, friendlyKeyLabel(KeyEvent.KEYCODE_TV_INPUT)),
        RemoteButtonPreset(KeyEvent.KEYCODE_ASSIST, friendlyKeyLabel(KeyEvent.KEYCODE_ASSIST)),
        RemoteButtonPreset(KeyEvent.KEYCODE_BUTTON_13, friendlyKeyLabel(KeyEvent.KEYCODE_BUTTON_13)),
        RemoteButtonPreset(KeyEvent.KEYCODE_BUTTON_14, friendlyKeyLabel(KeyEvent.KEYCODE_BUTTON_14)),
        RemoteButtonPreset(KeyEvent.KEYCODE_BOOKMARK, friendlyKeyLabel(KeyEvent.KEYCODE_BOOKMARK)),
        RemoteButtonPreset(KeyEvent.KEYCODE_BUTTON_4, friendlyKeyLabel(KeyEvent.KEYCODE_BUTTON_4)),
        RemoteButtonPreset(KeyEvent.KEYCODE_STEM_1, friendlyKeyLabel(KeyEvent.KEYCODE_STEM_1)),
        RemoteButtonPreset(KeyEvent.KEYCODE_BUTTON_8, friendlyKeyLabel(KeyEvent.KEYCODE_BUTTON_8)),
        RemoteButtonPreset(KeyEvent.KEYCODE_BUTTON_12, friendlyKeyLabel(KeyEvent.KEYCODE_BUTTON_12)),
        RemoteButtonPreset(KeyEvent.KEYCODE_PROG_RED, friendlyKeyLabel(KeyEvent.KEYCODE_PROG_RED)),
        RemoteButtonPreset(KeyEvent.KEYCODE_PROG_GREEN, friendlyKeyLabel(KeyEvent.KEYCODE_PROG_GREEN)),
        RemoteButtonPreset(KeyEvent.KEYCODE_PROG_YELLOW, friendlyKeyLabel(KeyEvent.KEYCODE_PROG_YELLOW)),
        RemoteButtonPreset(KeyEvent.KEYCODE_PROG_BLUE, friendlyKeyLabel(KeyEvent.KEYCODE_PROG_BLUE)),
        RemoteButtonPreset(KeyEvent.KEYCODE_GUIDE, friendlyKeyLabel(KeyEvent.KEYCODE_GUIDE)),
        RemoteButtonPreset(KeyEvent.KEYCODE_INFO, friendlyKeyLabel(KeyEvent.KEYCODE_INFO)),
        RemoteButtonPreset(KeyEvent.KEYCODE_CAPTIONS, friendlyKeyLabel(KeyEvent.KEYCODE_CAPTIONS)),
        RemoteButtonPreset(KeyEvent.KEYCODE_TV_TELETEXT, friendlyKeyLabel(KeyEvent.KEYCODE_TV_TELETEXT)),
        RemoteButtonPreset(KeyEvent.KEYCODE_NOTIFICATION, friendlyKeyLabel(KeyEvent.KEYCODE_NOTIFICATION))
    )
}
