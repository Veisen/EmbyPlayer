package cz.embyplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cz.embyplayer.model.EmbyActivityLogEntry
import cz.embyplayer.model.EmbyAdminUserSummary
import cz.embyplayer.model.EmbyApiKeyInfo
import cz.embyplayer.model.EmbyLogFile
import cz.embyplayer.model.EmbyPluginInfo
import cz.embyplayer.model.EmbyServerConfigBundle
import cz.embyplayer.model.EmbyVirtualFolder
import cz.embyplayer.model.boolVal
import cz.embyplayer.model.intVal
import cz.embyplayer.model.jsonStringList
import cz.embyplayer.model.longVal
import cz.embyplayer.model.stringVal
import cz.embyplayer.model.withUpdatedFields
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UsersTabContent(
    users: List<EmbyAdminUserSummary>,
    libraries: List<EmbyVirtualFolder>,
    onCreateUser: (String) -> Unit,
    onUpdatePolicy: (EmbyAdminUserSummary, JsonObject) -> Unit,
    onUpdatePassword: (EmbyAdminUserSummary, String, Boolean) -> Unit,
    onRequestDeleteUser: (EmbyAdminUserSummary) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editPolicyUser by remember { mutableStateOf<EmbyAdminUserSummary?>(null) }
    var editPasswordUser by remember { mutableStateOf<EmbyAdminUserSummary?>(null) }

    SettingsCard(title = "Správa uživatelů (${users.size})") {
        EstuaryActionButton("Nový uživatel", isPrimary = true, onClick = { showCreateDialog = true })
    }

    users.forEach { user ->
        SettingsCard(title = user.name) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (user.isAdministrator) {
                    EstuaryBadge(
                        text = "Správce",
                        containerColor = EstuaryColors.Gold.copy(alpha = 0.25f),
                        contentColor = EstuaryColors.Gold
                    )
                }
                if (user.isDisabled) {
                    EstuaryBadge(
                        text = "Zakázaný",
                        containerColor = EstuaryColors.Error.copy(alpha = 0.25f),
                        contentColor = EstuaryColors.Error
                    )
                }
                if (!user.hasPassword) {
                    EstuaryBadge(
                        text = "Bez hesla",
                        containerColor = EstuaryColors.SurfaceElevated,
                        contentColor = EstuaryColors.TextSecondary
                    )
                }
                if (!user.enableRemoteAccess) {
                    EstuaryBadge(
                        text = "Jen LAN",
                        containerColor = EstuaryColors.SurfaceElevated,
                        contentColor = EstuaryColors.TextSecondary
                    )
                }
            }
            user.lastActivityDate?.take(16)?.replace('T', ' ')?.let {
                Text("Poslední aktivita: $it", style = MaterialTheme.typography.bodySmall, color = EstuaryColors.TextSecondary)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EstuaryActionButton("Oprávnění", isPrimary = true, onClick = { editPolicyUser = user })
                EstuaryActionButton("Heslo", isPrimary = false, onClick = { editPasswordUser = user })
                EstuaryActionButton("Smazat", isPrimary = false, onClick = { onRequestDeleteUser(user) })
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = EstuaryColors.Surface,
            titleContentColor = EstuaryColors.TextPrimary,
            title = { Text("Vytvořit uživatele") },
            text = {
                EstuaryTextInput(
                    value = name,
                    onValueChange = { name = it },
                    label = "Uživatelské jméno",
                    colors = adminFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                EstuaryActionButton("Vytvořit", isPrimary = true, onClick = {
                    if (name.isNotBlank()) {
                        onCreateUser(name)
                        showCreateDialog = false
                    }
                })
            },
            dismissButton = {
                EstuaryActionButton("Zrušit", isPrimary = false, onClick = { showCreateDialog = false })
            }
        )
    }

    editPolicyUser?.let { user ->
        var isAdmin by remember(user.id) { mutableStateOf(user.isAdministrator) }
        var isDisabled by remember(user.id) { mutableStateOf(user.isDisabled) }
        var isHidden by remember(user.id) { mutableStateOf(user.isHidden) }
        var remoteAccess by remember(user.id) { mutableStateOf(user.enableRemoteAccess) }
        var mediaPlayback by remember(user.id) { mutableStateOf(user.enableMediaPlayback) }
        var videoTranscode by remember(user.id) { mutableStateOf(user.enableVideoPlaybackTranscoding) }
        var audioTranscode by remember(user.id) { mutableStateOf(user.enableAudioPlaybackTranscoding) }
        var remuxing by remember(user.id) { mutableStateOf(user.enablePlaybackRemuxing) }
        var downloading by remember(user.id) { mutableStateOf(user.enableContentDownloading) }
        var deletion by remember(user.id) { mutableStateOf(user.enableContentDeletion) }
        var allFolders by remember(user.id) { mutableStateOf(user.enableAllFolders) }
        var enabledFolders by remember(user.id) { mutableStateOf(user.enabledFolders.toSet()) }
        var bitrateMbps by remember(user.id) { mutableStateOf((user.remoteClientBitrateLimit / 1_000_000L).toString()) }
        var maxSessions by remember(user.id) { mutableStateOf(user.maxActiveSessions.toString()) }
        var maxRating by remember(user.id) { mutableStateOf(user.maxParentalRating?.toString().orEmpty()) }
        val colors = adminFieldColors()

        AlertDialog(
            onDismissRequest = { editPolicyUser = null },
            containerColor = EstuaryColors.Surface,
            titleContentColor = EstuaryColors.TextPrimary,
            title = { Text("Oprávnění: ${user.name}") },
            text = {
                val policyScrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .mouseVerticalScroll(policyScrollState)
                        .verticalScroll(policyScrollState),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SettingsToggleRow("Správce (Administrator)", "Plný přístup k nastavení serveru", isAdmin) { isAdmin = it }
                    SettingsToggleRow("Zakázat účet", "Zabrání přihlášení uživatele", isDisabled) { isDisabled = it }
                    SettingsToggleRow("Skrýt na přihlašovací obrazovce", "Nebude v seznamu veřejných profilů", isHidden) { isHidden = it }
                    SettingsToggleRow("Vzdálený přístup", "Povolí připojení mimo LAN", remoteAccess) { remoteAccess = it }
                    SettingsToggleRow("Přehrávání médií", "Základní povolení přehrávání", mediaPlayback) { mediaPlayback = it }
                    SettingsToggleRow("Transkódování videa", "Povolí přepočet videa na serveru", videoTranscode) { videoTranscode = it }
                    SettingsToggleRow("Transkódování audia", "Povolí přepočet audia na serveru", audioTranscode) { audioTranscode = it }
                    SettingsToggleRow("Remuxování", "Povolí změnu kontejneru bez překódování", remuxing) { remuxing = it }
                    SettingsToggleRow("Stahování obsahu", "Offline stahování souborů", downloading) { downloading = it }
                    SettingsToggleRow("Mazání obsahu", "Povolí mazat média z disku", deletion) { deletion = it }
                    HorizontalDivider(color = EstuaryColors.BorderSubtle)
                    SettingsToggleRow("Přístup ke všem knihovnám", "Vypni pro ruční výběr níže", allFolders) { allFolders = it }
                    if (!allFolders) {
                        libraries.forEach { lib ->
                            val libId = lib.itemId ?: return@forEach
                            val checked = libId in enabledFolders
                            SettingsToggleRow(lib.name, lib.collectionType ?: "knihovna", checked) { now ->
                                enabledFolders = if (now) enabledFolders + libId else enabledFolders - libId
                            }
                        }
                    }
                    HorizontalDivider(color = EstuaryColors.BorderSubtle)
                    EstuaryTextInput(
                        value = bitrateMbps,
                        onValueChange = { bitrateMbps = it.filter(Char::isDigit) },
                        label = "Limit vzdáleného bitrate (Mbps, 0 = bez limitu)",
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EstuaryTextInput(
                        value = maxSessions,
                        onValueChange = { maxSessions = it.filter(Char::isDigit) },
                        label = "Max aktivních relací (0 = neomezeno)",
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EstuaryTextInput(
                        value = maxRating,
                        onValueChange = { maxRating = it.filter(Char::isDigit) },
                        label = "Max rodičovské hodnocení (prázdné = bez limitu)",
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                EstuaryActionButton("Uložit", isPrimary = true, onClick = {
                    val bps = (bitrateMbps.toLongOrNull() ?: 0L) * 1_000_000L
                    val maxSess = maxSessions.toIntOrNull() ?: 0
                    val ratingEl = maxRating.toIntOrNull()?.let { JsonPrimitive(it) } ?: JsonNull
                    val updated = user.policyRaw.withUpdatedFields(
                        "IsAdministrator" to JsonPrimitive(isAdmin),
                        "IsDisabled" to JsonPrimitive(isDisabled),
                        "IsHidden" to JsonPrimitive(isHidden),
                        "EnableRemoteAccess" to JsonPrimitive(remoteAccess),
                        "EnableMediaPlayback" to JsonPrimitive(mediaPlayback),
                        "EnableVideoPlaybackTranscoding" to JsonPrimitive(videoTranscode),
                        "EnableAudioPlaybackTranscoding" to JsonPrimitive(audioTranscode),
                        "EnablePlaybackRemuxing" to JsonPrimitive(remuxing),
                        "EnableContentDownloading" to JsonPrimitive(downloading),
                        "EnableContentDeletion" to JsonPrimitive(deletion),
                        "EnableAllFolders" to JsonPrimitive(allFolders),
                        "EnabledFolders" to jsonStringList(enabledFolders.toList()),
                        "RemoteClientBitrateLimit" to JsonPrimitive(bps),
                        "MaxActiveSessions" to JsonPrimitive(maxSess),
                        "MaxParentalRating" to ratingEl
                    )
                    onUpdatePolicy(user, updated)
                    editPolicyUser = null
                })
            },
            dismissButton = {
                EstuaryActionButton("Zrušit", isPrimary = false, onClick = { editPolicyUser = null })
            }
        )
    }

    editPasswordUser?.let { user ->
        var newPw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editPasswordUser = null },
            containerColor = EstuaryColors.Surface,
            titleContentColor = EstuaryColors.TextPrimary,
            title = { Text("Heslo: ${user.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EstuaryTextInput(
                        value = newPw,
                        onValueChange = { newPw = it },
                        label = "Nové heslo",
                        isPassword = true,
                        colors = adminFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    EstuaryActionButton("Vymazat heslo (prázdné)", isPrimary = false, onClick = {
                        onUpdatePassword(user, "", true)
                        editPasswordUser = null
                    })
                }
            },
            confirmButton = {
                EstuaryActionButton("Nastavit heslo", isPrimary = true, onClick = {
                    onUpdatePassword(user, newPw, false)
                    editPasswordUser = null
                })
            },
            dismissButton = {
                EstuaryActionButton("Zrušit", isPrimary = false, onClick = { editPasswordUser = null })
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConfigTabContent(
    bundle: EmbyServerConfigBundle?,
    onSaveMain: (JsonObject) -> Unit,
    onSaveEncoding: (JsonObject) -> Unit,
    onSaveNetwork: (JsonObject) -> Unit
) {
    if (bundle == null) {
        SettingsCard(title = "Konfigurace serveru") {
            Text("Konfigurace nebyla načtena.", style = MaterialTheme.typography.bodyMedium, color = EstuaryColors.TextSecondary)
        }
        return
    }
    val colors = adminFieldColors()

    // 1) Main server configuration
    run {
        val raw = bundle.mainRaw
        var serverName by remember(raw) { mutableStateOf(raw.stringVal("ServerName")) }
        var uiCulture by remember(raw) { mutableStateOf(raw.stringVal("UICulture")) }
        var metaLang by remember(raw) { mutableStateOf(raw.stringVal("PreferredMetadataLanguage")) }
        var metaCountry by remember(raw) { mutableStateOf(raw.stringVal("MetadataCountryCode")) }
        var cachePath by remember(raw) { mutableStateOf(raw.stringVal("CachePath")) }
        var minResumePct by remember(raw) { mutableStateOf(raw.intVal("MinResumePct", 5).toString()) }
        var maxResumePct by remember(raw) { mutableStateOf(raw.intVal("MaxResumePct", 90).toString()) }
        var minResumeSec by remember(raw) { mutableStateOf(raw.intVal("MinResumeDurationSeconds", 300).toString()) }
        var enableMetrics by remember(raw) { mutableStateOf(raw.boolVal("EnableMetrics", false)) }

        SettingsCard(title = "Základní nastavení serveru") {
            EstuaryTextInput(serverName, { serverName = it }, label = "Název serveru", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryTextInput(uiCulture, { uiCulture = it }, label = "Jazyk UI (např. cs, en-US)", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryTextInput(metaLang, { metaLang = it }, label = "Jazyk metadat (např. cs, en)", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryTextInput(metaCountry, { metaCountry = it }, label = "Země metadat (např. CZ, US)", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryTextInput(cachePath, { cachePath = it }, label = "Cesta ke cache (prázdné = výchozí)", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryTextInput(minResumePct, { minResumePct = it.filter(Char::isDigit) }, label = "Min % pro rozkoukané", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryTextInput(maxResumePct, { maxResumePct = it.filter(Char::isDigit) }, label = "Max % (nad touto hranicí označeno jako zhlédnuté)", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryTextInput(minResumeSec, { minResumeSec = it.filter(Char::isDigit) }, label = "Minimální délka videa pro resume (s)", colors = colors, modifier = Modifier.fillMaxWidth())
            SettingsToggleRow("Sdílet diagnostická data (Metrics)", "Volitelná telemetrie serveru", enableMetrics) { enableMetrics = it }
            EstuaryActionButton("Uložit základní nastavení", isPrimary = true, onClick = {
                val updated = raw.withUpdatedFields(
                    "ServerName" to JsonPrimitive(serverName.trim()),
                    "UICulture" to JsonPrimitive(uiCulture.trim()),
                    "PreferredMetadataLanguage" to JsonPrimitive(metaLang.trim()),
                    "MetadataCountryCode" to JsonPrimitive(metaCountry.trim()),
                    "CachePath" to JsonPrimitive(cachePath.trim()),
                    "MinResumePct" to JsonPrimitive(minResumePct.toIntOrNull() ?: 5),
                    "MaxResumePct" to JsonPrimitive(maxResumePct.toIntOrNull() ?: 90),
                    "MinResumeDurationSeconds" to JsonPrimitive(minResumeSec.toIntOrNull() ?: 300),
                    "EnableMetrics" to JsonPrimitive(enableMetrics)
                )
                onSaveMain(updated)
            })
        }
    }

    // 2) Encoding / transcoding configuration
    bundle.encodingRaw?.let { raw ->
        var tempPath by remember(raw) { mutableStateOf(raw.stringVal("TranscodingTempPath")) }
        var hwMode by remember(raw) { mutableStateOf(raw.intVal("HardwareAccelerationMode", 0)) }
        var enableHwEnc by remember(raw) { mutableStateOf(raw.boolVal("EnableHardwareEncoding", true)) }
        var enableThrottling by remember(raw) { mutableStateOf(raw.boolVal("EnableThrottling", false)) }
        var enableSubExtract by remember(raw) { mutableStateOf(raw.boolVal("EnableSubtitleExtraction", true)) }
        var allowHevc by remember(raw) { mutableStateOf(raw.boolVal("AllowHevcEncoding", false)) }
        var crf by remember(raw) { mutableStateOf(raw.intVal("H264Crf", 23).toString()) }
        var preset by remember(raw) { mutableStateOf(raw.stringVal("H264Preset")) }

        SettingsCard(title = "Transkódování a HW akcelerace") {
            EstuaryTextInput(tempPath, { tempPath = it }, label = "Dočasná cesta transkódování", colors = colors, modifier = Modifier.fillMaxWidth())
            Text("Režim HW akcelerace", style = MaterialTheme.typography.labelLarge, color = EstuaryColors.TextSecondary)
            val hwOptions = listOf(0 to "Vypnuto", 1 to "Auto", 2 to "Pokročilé")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                hwOptions.forEach { (code, label) ->
                    EstuaryActionButton(label, isPrimary = hwMode == code, onClick = { hwMode = code })
                }
            }
            SettingsToggleRow("Povolit HW enkódování", "Použije GPU/QuickSync/NVENC při přepočtu", enableHwEnc) { enableHwEnc = it }
            SettingsToggleRow("Throttling transkódování", "Pozastaví přepočet, když je buffer dostatečný", enableThrottling) { enableThrottling = it }
            SettingsToggleRow("Extrakce titulků za běhu", "Umožní rychlejší spuštění bez burn-in", enableSubExtract) { enableSubExtract = it }
            SettingsToggleRow("Povolit HEVC enkódování", "Menší datový tok na moderních klientech", allowHevc) { allowHevc = it }
            EstuaryTextInput(crf, { crf = it.filter(Char::isDigit) }, label = "H.264 CRF (nižší = vyšší kvalita)", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryTextInput(preset, { preset = it }, label = "H.264 Preset (např. superfast, veryfast, auto)", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryActionButton("Uložit transkódování", isPrimary = true, onClick = {
                val updated = raw.withUpdatedFields(
                    "TranscodingTempPath" to JsonPrimitive(tempPath.trim()),
                    "HardwareAccelerationMode" to JsonPrimitive(hwMode),
                    "EnableHardwareEncoding" to JsonPrimitive(enableHwEnc),
                    "EnableThrottling" to JsonPrimitive(enableThrottling),
                    "EnableSubtitleExtraction" to JsonPrimitive(enableSubExtract),
                    "AllowHevcEncoding" to JsonPrimitive(allowHevc),
                    "H264Crf" to JsonPrimitive(crf.toIntOrNull() ?: 23),
                    "H264Preset" to JsonPrimitive(preset.trim())
                )
                onSaveEncoding(updated)
            })
        }
    }

    // 3) Network / Remote access configuration
    bundle.networkRaw?.let { raw ->
        var enableRemote by remember(raw) { mutableStateOf(raw.boolVal("EnableRemoteAccess", true)) }
        var httpPort by remember(raw) { mutableStateOf(raw.intVal("HttpServerPortNumber", 8096).toString()) }
        var httpsPort by remember(raw) { mutableStateOf(raw.intVal("HttpsPortNumber", 8920).toString()) }
        var publicPort by remember(raw) { mutableStateOf(raw.intVal("PublicPort", 8096).toString()) }
        var publicHttpsPort by remember(raw) { mutableStateOf(raw.intVal("PublicHttpsPort", 8920).toString()) }
        var requireHttps by remember(raw) { mutableStateOf(raw.boolVal("RequireHttps", false)) }
        var enableUpnp by remember(raw) { mutableStateOf(raw.boolVal("EnableUPnP", false)) }
        var bitrateMbps by remember(raw) { mutableStateOf((raw.longVal("RemoteClientBitrateLimit", 0L) / 1_000_000L).toString()) }

        SettingsCard(title = "Síť a vzdálený přístup") {
            SettingsToggleRow("Povolit vzdálený přístup", "Připojení k Emby z internetu", enableRemote) { enableRemote = it }
            SettingsToggleRow("Vyžadovat HTTPS", "Všechna připojení přes šifrované HTTPS", requireHttps) { requireHttps = it }
            SettingsToggleRow("Automatické mapování portů (UPnP)", "Vyžaduje podporu na routeru", enableUpnp) { enableUpnp = it }
            EstuaryTextInput(httpPort, { httpPort = it.filter(Char::isDigit) }, label = "Lokální HTTP port", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryTextInput(httpsPort, { httpsPort = it.filter(Char::isDigit) }, label = "Lokální HTTPS port", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryTextInput(publicPort, { publicPort = it.filter(Char::isDigit) }, label = "Veřejný HTTP port", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryTextInput(publicHttpsPort, { publicHttpsPort = it.filter(Char::isDigit) }, label = "Veřejný HTTPS port", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryTextInput(bitrateMbps, { bitrateMbps = it.filter(Char::isDigit) }, label = "Limit bitrate vzdálených klientů (Mbps, 0 = bez limitu)", colors = colors, modifier = Modifier.fillMaxWidth())
            EstuaryActionButton("Uložit síťové nastavení", isPrimary = true, onClick = {
                val updated = raw.withUpdatedFields(
                    "EnableRemoteAccess" to JsonPrimitive(enableRemote),
                    "RequireHttps" to JsonPrimitive(requireHttps),
                    "EnableUPnP" to JsonPrimitive(enableUpnp),
                    "HttpServerPortNumber" to JsonPrimitive(httpPort.toIntOrNull() ?: 8096),
                    "HttpsPortNumber" to JsonPrimitive(httpsPort.toIntOrNull() ?: 8920),
                    "PublicPort" to JsonPrimitive(publicPort.toIntOrNull() ?: 8096),
                    "PublicHttpsPort" to JsonPrimitive(publicHttpsPort.toIntOrNull() ?: 8920),
                    "RemoteClientBitrateLimit" to JsonPrimitive((bitrateMbps.toLongOrNull() ?: 0L) * 1_000_000L)
                )
                onSaveNetwork(updated)
            })
        }
    }
}

@Composable
internal fun LogsTabContent(
    activityLog: List<EmbyActivityLogEntry>,
    logFiles: List<EmbyLogFile>,
    selectedLogName: String?,
    selectedLogContent: String?,
    isLoadingLogContent: Boolean,
    onOpenLog: (String) -> Unit,
    onCloseLog: () -> Unit
) {
    if (selectedLogName != null) {
        SettingsCard(title = "Log: $selectedLogName") {
            EstuaryActionButton("Zavřít log", isPrimary = false, onClick = onCloseLog)
            if (isLoadingLogContent) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = EstuaryColors.AccentBright)
            } else {
                Text(
                    text = selectedLogContent.orEmpty().ifBlank { "(Prázdný soubor)" },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = EstuaryColors.TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EstuaryColors.SurfaceElevated, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                )
            }
        }
        return
    }

    SettingsCard(title = "Log soubory") {
        if (logFiles.isEmpty()) {
            Text("Žádné logy.", style = MaterialTheme.typography.bodySmall, color = EstuaryColors.TextSecondary)
        } else {
            logFiles.forEachIndexed { idx, file ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(file.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = EstuaryColors.TextPrimary)
                        val kb = (file.size / 1024L).coerceAtLeast(1L)
                        Text("${kb} KB • ${file.dateModified?.take(16)?.replace('T', ' ').orEmpty()}", style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextSecondary)
                    }
                    EstuaryActionButton("Zobrazit", isPrimary = false, onClick = { onOpenLog(file.name) })
                }
                if (idx < logFiles.lastIndex) {
                    HorizontalDivider(color = EstuaryColors.BorderSubtle)
                }
            }
        }
    }

    SettingsCard(title = "Poslední aktivita (${activityLog.size})") {
        if (activityLog.isEmpty()) {
            Text("Žádné události.", style = MaterialTheme.typography.bodySmall, color = EstuaryColors.TextSecondary)
        } else {
            activityLog.forEachIndexed { idx, entry ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val color = when {
                        entry.severity.equals("Error", true) -> EstuaryColors.Error
                        entry.severity.equals("Warn", true) -> EstuaryColors.Gold
                        else -> EstuaryColors.TextPrimary
                    }
                    Text(entry.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = color)
                    val meta = listOfNotNull(
                        entry.date.take(19).replace('T', ' ').takeIf { it.isNotBlank() },
                        entry.shortOverview ?: entry.overview
                    ).joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = EstuaryColors.TextSecondary)
                    }
                }
                if (idx < activityLog.lastIndex) {
                    HorizontalDivider(color = EstuaryColors.BorderSubtle)
                }
            }
        }
    }
}

@Composable
internal fun PluginsAndKeysTabContent(
    plugins: List<EmbyPluginInfo>,
    apiKeys: List<EmbyApiKeyInfo>,
    onCreateApiKey: (String) -> Unit,
    onRequestRevokeApiKey: (EmbyApiKeyInfo) -> Unit
) {
    var showCreateKey by remember { mutableStateOf(false) }

    SettingsCard(title = "API klíče (${apiKeys.size})") {
        EstuaryActionButton("Vytvořit API klíč", isPrimary = true, onClick = { showCreateKey = true })
        apiKeys.forEachIndexed { idx, key ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(key.appName.ifBlank { "Aplikace" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = EstuaryColors.TextPrimary)
                    Text(
                        text = key.accessToken.take(10) + "…" + key.accessToken.takeLast(4),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = EstuaryColors.TextSecondary
                    )
                }
                EstuaryActionButton("Zrušit", isPrimary = false, onClick = { onRequestRevokeApiKey(key) })
            }
            if (idx < apiKeys.lastIndex) {
                HorizontalDivider(color = EstuaryColors.BorderSubtle)
            }
        }
    }

    SettingsCard(title = "Nainstalované pluginy (${plugins.size})") {
        if (plugins.isEmpty()) {
            Text("Žádné pluginy.", style = MaterialTheme.typography.bodySmall, color = EstuaryColors.TextSecondary)
        } else {
            plugins.forEachIndexed { idx, plugin ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${plugin.name} (${plugin.version})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = EstuaryColors.TextPrimary)
                    if (plugin.description.isNotBlank()) {
                        Text(plugin.description, style = MaterialTheme.typography.bodySmall, color = EstuaryColors.TextSecondary)
                    }
                }
                if (idx < plugins.lastIndex) {
                    HorizontalDivider(color = EstuaryColors.BorderSubtle)
                }
            }
        }
    }

    if (showCreateKey) {
        var appName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateKey = false },
            containerColor = EstuaryColors.Surface,
            titleContentColor = EstuaryColors.TextPrimary,
            title = { Text("Vytvořit API klíč") },
            text = {
                EstuaryTextInput(
                    value = appName,
                    onValueChange = { appName = it },
                    label = "Název aplikace / integrace",
                    colors = adminFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                EstuaryActionButton("Vytvořit", isPrimary = true, onClick = {
                    if (appName.isNotBlank()) {
                        onCreateApiKey(appName)
                        showCreateKey = false
                    }
                })
            },
            dismissButton = {
                EstuaryActionButton("Zrušit", isPrimary = false, onClick = { showCreateKey = false })
            }
        )
    }
}
