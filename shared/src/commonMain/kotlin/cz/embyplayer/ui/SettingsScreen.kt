package cz.embyplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import cz.embyplayer.model.AiAssistantSettings
import cz.embyplayer.model.AiProviderPreset
import cz.embyplayer.model.AudioCodec
import cz.embyplayer.model.AudioPassthroughSettings
import cz.embyplayer.model.DetectedAudioCapabilities
import cz.embyplayer.model.PlatformKind
import cz.embyplayer.model.PlaybackSettings
import cz.embyplayer.model.ServerSession
import cz.embyplayer.storage.CacheStats

private data class BitrateOption(val mbps: Int, val label: String)

private val BITRATE_OPTIONS = listOf(
    BitrateOption(0, "Neomezeno (Direct Play)"),
    BitrateOption(80, "80 Mbps"),
    BitrateOption(40, "40 Mbps"),
    BitrateOption(20, "20 Mbps"),
    BitrateOption(10, "10 Mbps"),
    BitrateOption(4, "4 Mbps (Mobilní)")
)

private data class LanguageOption(val code: String, val label: String)

private val AUDIO_LANGUAGE_OPTIONS = listOf(
    LanguageOption("auto", "Ze souboru (Auto)"),
    LanguageOption("ces", "Čeština"),
    LanguageOption("slk", "Slovenština"),
    LanguageOption("eng", "Angličtina"),
    LanguageOption("deu", "Němčina"),
    LanguageOption("pol", "Polština"),
    LanguageOption("jpn", "Japonština")
)

private val SUBTITLE_LANGUAGE_OPTIONS = listOf(
    LanguageOption("off", "Vypnuto"),
    LanguageOption("ces", "Čeština"),
    LanguageOption("slk", "Slovenština"),
    LanguageOption("eng", "Angličtina"),
    LanguageOption("deu", "Němčina"),
    LanguageOption("pol", "Polština"),
    LanguageOption("auto", "Ze souboru (Auto)")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    session: ServerSession,
    platformKind: PlatformKind,
    audioSettings: AudioPassthroughSettings,
    playbackSettings: PlaybackSettings,
    aiSettings: AiAssistantSettings = AiAssistantSettings(),
    aiTestStatus: String? = null,
    isTestingAi: Boolean = false,
    detectedCapabilities: DetectedAudioCapabilities,
    cacheStats: CacheStats,
    onTogglePassthrough: (Boolean) -> Unit,
    onToggleCodec: (AudioCodec, Boolean) -> Unit,
    onTogglePcmFallback: (Boolean) -> Unit,
    onUpdatePlaybackSettings: (PlaybackSettings) -> Unit,
    onUpdateAiSettings: (AiAssistantSettings) -> Unit = {},
    onTestAiConnection: () -> Unit = {},
    onRefreshCapabilities: () -> Unit,
    onClearCache: () -> Unit,
    onLogout: () -> Unit,
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    val firstFocusRequester = remember { FocusRequester() }
    DisposableEffect(Unit) {
        onRegisterRecoverFocus { runCatching { firstFocusRequester.requestFocus() }.isSuccess }
        onDispose { onRegisterRecoverFocus(null) }
    }
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            text = "Nastavení",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = EstuaryColors.TextPrimary
        )

        // Kodi-style Audio & AVR Passthrough section
        SettingsCard(title = "Zvuk a průchod na zesilovač (Passthrough)") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .revealTopOnFocus(scrollState),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Detekovaný výstup: ${detectedCapabilities.outputDeviceName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.AccentBright
                        )
                        val hwCodecs = if (detectedCapabilities.supportedPassthroughCodecs.isEmpty()) {
                            "Pouze PCM / bez hardwarového passthrough"
                        } else {
                            detectedCapabilities.supportedPassthroughCodecs.joinToString(", ") { it.displayName }
                        }
                        Text(
                            text = "Podporováno zařízením: $hwCodecs (max ${detectedCapabilities.maxChannelCount} kanálů)",
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary
                        )
                        if (detectedCapabilities.note.isNotBlank()) {
                            Text(
                                text = detectedCapabilities.note,
                                style = MaterialTheme.typography.labelSmall,
                                color = EstuaryColors.TextSecondary
                            )
                        }
                    }
                    EstuaryActionButton(
                        text = "Obnovit",
                        isPrimary = false,
                        onClick = onRefreshCapabilities,
                        modifier = Modifier.focusRequester(firstFocusRequester)
                    )
                }

                HorizontalDivider(color = EstuaryColors.BorderSubtle)

                SettingsToggleRow(
                    title = "Povolit průchod zvuku (Audio Passthrough)",
                    subtitle = "Pošle zakódovaný bitstream přímo do AVR/soundbaru místo dekódování na PCM",
                    checked = audioSettings.passthroughEnabled,
                    onCheckedChange = onTogglePassthrough
                )

                if (audioSettings.passthroughEnabled) {
                    AudioCodec.entries.forEach { codec ->
                        val hwSupported = detectedCapabilities.supportedPassthroughCodecs.contains(codec)
                        val hwHint = if (detectedCapabilities.isExternalOrHdmi && hwSupported) {
                            " • Detekováno na HDMI"
                        } else if (detectedCapabilities.isExternalOrHdmi) {
                            " • Nedetekováno na HDMI (na vlastní riziko)"
                        } else {
                            ""
                        }
                        SettingsToggleRow(
                            title = codec.displayName,
                            subtitle = codec.description + hwHint,
                            checked = audioSettings.isCodecEnabled(codec),
                            onCheckedChange = { onToggleCodec(codec, it) }
                        )
                    }
                }

                SettingsToggleRow(
                    title = "Povolit vícekánálový PCM fallback",
                    subtitle = "Když je passthrough vypnutý, dekódovat AC-3/E-AC-3 lokálně místo transkódování na serveru",
                    checked = audioSettings.preferMultichannelPcmFallback,
                    onCheckedChange = onTogglePcmFallback
                )
        }

        // Video & Transcoding section
        SettingsCard(title = "Video a Transkódování (Emby)") {
                Text(
                    text = "Maximální datový tok (Bitrate)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextPrimary
                )
                Text(
                    text = "Při omezení datového toku Emby server automaticky spustí HLS transkódování.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EstuaryColors.TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BITRATE_OPTIONS.forEach { option ->
                        val selected = playbackSettings.maxBitrateMbps == option.mbps
                        EstuaryFilterChip(
                            selected = selected,
                            onClick = {
                                onUpdatePlaybackSettings(playbackSettings.copy(maxBitrateMbps = option.mbps))
                            },
                            label = option.label
                        )
                    }
                }

                HorizontalDivider(color = EstuaryColors.BorderSubtle)

                SettingsToggleRow(
                    title = "Vynutit transkódování na serveru",
                    subtitle = "Vždy přehrávat přes HLS transkódování (užitečné pro testování nebo slabší klienty)",
                    checked = playbackSettings.forceTranscoding,
                    onCheckedChange = {
                        onUpdatePlaybackSettings(playbackSettings.copy(forceTranscoding = it))
                    }
                )

                SettingsToggleRow(
                    title = "Preferovat HEVC při transkódování",
                    subtitle = "Nižší datový tok při stejné kvalitě, pokud server podporuje HEVC enkodér",
                    checked = playbackSettings.preferHevcInTranscode,
                    onCheckedChange = {
                        onUpdatePlaybackSettings(playbackSettings.copy(preferHevcInTranscode = it))
                    }
                )

                if (platformKind != PlatformKind.DESKTOP) {
                    SettingsToggleRow(
                        title = "Automaticky přepínat rozlišení a Hz TV",
                        subtitle = "Přepne HDMI výstup podle videa (4K / 1080p / 720p a snímkové frekvence) a po skončení vrátí výchozí režim",
                        checked = playbackSettings.autoSwitchDisplayMode,
                        onCheckedChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(autoSwitchDisplayMode = it))
                        }
                    )
                }

                SettingsToggleRow(
                    title = "Automaticky přehrát další díl seriálu",
                    subtitle = "Před koncem epizody zobrazí odpočet a spustí následující díl ze sezóny",
                    checked = playbackSettings.autoPlayNextEpisode,
                    onCheckedChange = {
                        onUpdatePlaybackSettings(playbackSettings.copy(autoPlayNextEpisode = it))
                    }
                )

                SettingsToggleRow(
                    title = "Automaticky přeskakovat znělku (Intro)",
                    subtitle = "Pokud má epizoda značku Intro/Znělka, přeskočí ji automaticky bez nutnosti kliknutí",
                    checked = playbackSettings.autoSkipIntro,
                    onCheckedChange = {
                        onUpdatePlaybackSettings(playbackSettings.copy(autoSkipIntro = it))
                    }
                )

                if (platformKind == PlatformKind.DESKTOP) {
                    Spacer(modifier = Modifier.height(4.dp))
                    EstuaryTextInput(
                        value = playbackSettings.vlcLibraryPath,
                        onValueChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(vlcLibraryPath = it))
                        },
                        label = "Složka s libVLC (volitelné, pro vestavěný přehrávač)",
                        placeholder = "např. C:\\Program Files\\VideoLAN\\VLC nebo /Applications/VLC.app/Contents/MacOS/lib",
                        modifier = Modifier.fillMaxWidth()
                    )
                    EstuaryTextInput(
                        value = playbackSettings.mpvExecutablePath,
                        onValueChange = {
                            onUpdatePlaybackSettings(playbackSettings.copy(mpvExecutablePath = it))
                        },
                        label = "Záložní cesta k mpv (pokud není dostupné libVLC)",
                        placeholder = "např. /usr/bin/mpv nebo C:\\mpv\\mpv.exe",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
        }

        // Default & Fallback Audio/Subtitle Languages
        SettingsCard(title = "Výchozí jazyk zvuku a titulků") {
                Text(
                    text = "Výchozí jazyk zvuku (pokud je dostupný)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AUDIO_LANGUAGE_OPTIONS.forEach { lang ->
                        EstuaryFilterChip(
                            selected = playbackSettings.preferredAudioLanguage.equals(lang.code, ignoreCase = true),
                            onClick = {
                                onUpdatePlaybackSettings(playbackSettings.copy(preferredAudioLanguage = lang.code))
                            },
                            label = lang.label
                        )
                    }
                }

                Text(
                    text = "Záložní jazyk zvuku (když výchozí není dostupný)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AUDIO_LANGUAGE_OPTIONS.forEach { lang ->
                        EstuaryFilterChip(
                            selected = playbackSettings.fallbackAudioLanguage.equals(lang.code, ignoreCase = true),
                            onClick = {
                                onUpdatePlaybackSettings(playbackSettings.copy(fallbackAudioLanguage = lang.code))
                            },
                            label = lang.label
                        )
                    }
                }

                HorizontalDivider(color = EstuaryColors.BorderSubtle)

                Text(
                    text = "Výchozí jazyk titulků (pokud jsou dostupné)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SUBTITLE_LANGUAGE_OPTIONS.forEach { lang ->
                        EstuaryFilterChip(
                            selected = playbackSettings.preferredSubtitleLanguage.equals(lang.code, ignoreCase = true),
                            onClick = {
                                onUpdatePlaybackSettings(playbackSettings.copy(preferredSubtitleLanguage = lang.code))
                            },
                            label = lang.label
                        )
                    }
                }

                Text(
                    text = "Záložní jazyk titulků (když výchozí nejsou dostupné)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SUBTITLE_LANGUAGE_OPTIONS.forEach { lang ->
                        EstuaryFilterChip(
                            selected = playbackSettings.fallbackSubtitleLanguage.equals(lang.code, ignoreCase = true),
                            onClick = {
                                onUpdatePlaybackSettings(playbackSettings.copy(fallbackSubtitleLanguage = lang.code))
                            },
                            label = lang.label
                        )
                    }
                }
        }

        if (platformKind != PlatformKind.DESKTOP) {
            SettingsCard(title = "Vzhled titulků") {
                Text(
                    text = "Velikost textu",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.8f to "Menší (80 %)", 1.0f to "Normální", 1.25f to "Větší (125 %)", 1.5f to "Velké (150 %)").forEach { (scale, label) ->
                        EstuaryFilterChip(
                            selected = kotlin.math.abs(playbackSettings.subtitleFontScale - scale) < 0.05f,
                            onClick = { onUpdatePlaybackSettings(playbackSettings.copy(subtitleFontScale = scale)) },
                            label = label
                        )
                    }
                }

                Text(
                    text = "Pozadí pod titulky",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.0f to "Žádné", 0.55f to "Poloprůhledné", 0.85f to "Tmavé").forEach { (opacity, label) ->
                        EstuaryFilterChip(
                            selected = kotlin.math.abs(playbackSettings.subtitleBackgroundOpacity - opacity) < 0.05f,
                            onClick = { onUpdatePlaybackSettings(playbackSettings.copy(subtitleBackgroundOpacity = opacity)) },
                            label = label
                        )
                    }
                }

                Text(
                    text = "Barva textu",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("WHITE" to "Bílá", "YELLOW" to "Žlutá", "CYAN" to "Tyrkysová").forEach { (code, label) ->
                        EstuaryFilterChip(
                            selected = playbackSettings.subtitleTextColor.equals(code, ignoreCase = true),
                            onClick = { onUpdatePlaybackSettings(playbackSettings.copy(subtitleTextColor = code)) },
                            label = label
                        )
                    }
                }
            }
        }

        // Intelligent AI Voice Assistant & Plot Recommendation Settings
        SettingsCard(title = "Chytrý AI hlasový asistent a doporučení") {
            var showApiKey by remember { mutableStateOf(false) }

            Text(
                text = "Umožňuje přirozeně komunikovat hlasem nebo textem (např. „chci film kde někdo cestuje časem“) a vybírat z filmů a seriálů na vašem Emby serveru. Bez API klíče běží vestavěný lokální vyhledávač podle děje a žánrů.",
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.TextSecondary
            )

            SettingsToggleRow(
                title = "Povolit chytrého asistenta",
                subtitle = "Přirozené věty a popisy děje automaticky předá AI asistentovi",
                checked = aiSettings.enabled,
                onCheckedChange = { onUpdateAiSettings(aiSettings.copy(enabled = it)) }
            )

            if (aiSettings.enabled) {
                SettingsToggleRow(
                    title = "Směřovat všechny hlasové dotazy přes AI",
                    subtitle = "Kromě přímých povelů (Domů, Zpět, Pauza…) bude AI vyhodnocovat úplně všechny věty",
                    checked = aiSettings.alwaysUseAiForVoice,
                    onCheckedChange = { onUpdateAiSettings(aiSettings.copy(alwaysUseAiForVoice = it)) }
                )

                Text(
                    text = "Poskytovatel AI (OpenAI-kompatibilní API)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextPrimary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AiProviderPreset.entries.forEach { preset ->
                        val selected = aiSettings.providerPreset.equals(preset.id, ignoreCase = true)
                        EstuaryFilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateAiSettings(
                                    aiSettings.copy(
                                        providerPreset = preset.id,
                                        apiBaseUrl = preset.defaultBaseUrl,
                                        modelName = preset.defaultModel
                                    )
                                )
                            },
                            label = preset.label
                        )
                    }
                }

                val textFieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EstuaryColors.AccentBright,
                    unfocusedBorderColor = EstuaryColors.BorderSubtle,
                    focusedTextColor = EstuaryColors.TextPrimary,
                    unfocusedTextColor = EstuaryColors.TextPrimary,
                    focusedLabelColor = EstuaryColors.AccentBright,
                    unfocusedLabelColor = EstuaryColors.TextSecondary
                )

                EstuaryTextInput(
                    value = aiSettings.apiBaseUrl,
                    onValueChange = { onUpdateAiSettings(aiSettings.copy(apiBaseUrl = it)) },
                    label = "API Base URL",
                    placeholder = "https://generativelanguage.googleapis.com/v1beta/openai",
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                EstuaryTextInput(
                    value = aiSettings.modelName,
                    onValueChange = { onUpdateAiSettings(aiSettings.copy(modelName = it)) },
                    label = "Model",
                    placeholder = "např. gemini-2.5-flash, llama-3.3-70b-versatile, gpt-4o-mini",
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                EstuaryTextInput(
                    value = aiSettings.apiKey,
                    onValueChange = { onUpdateAiSettings(aiSettings.copy(apiKey = it)) },
                    label = "API klíč (pro Ollama není potřeba; Gemini/Groq mají bezplatný tarif)",
                    placeholder = "Vlož API klíč...",
                    isPassword = !showApiKey,
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showApiKey) "Skrýt klíč" else "Zobrazit klíč",
                                tint = EstuaryColors.TextSecondary
                            )
                        }
                    },
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EstuaryActionButton(
                        text = if (isTestingAi) "Testuji AI..." else "Otestovat AI",
                        isPrimary = false,
                        onClick = { if (!isTestingAi) onTestAiConnection() }
                    )
                    if (!aiTestStatus.isNullOrBlank()) {
                        Text(
                            text = aiTestStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (aiTestStatus.startsWith("Chyba")) EstuaryColors.Error else EstuaryColors.Success,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Disk cache section
        SettingsCard(title = "Cache knihovny na disku") {
                val mb = (cacheStats.totalBytes / (1024.0 * 1024.0))
                val sizeLabel = if (cacheStats.totalBytes < 1024L * 1024L) {
                    "${cacheStats.totalBytes / 1024L} KB"
                } else {
                    "${((mb * 10).toInt() / 10.0)} MB"
                }
                Text(
                    text = "Uloženo ${cacheStats.fileCount} cache souborů ($sizeLabel) pro okamžité načítání tisíců filmů a seriálů.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EstuaryColors.TextSecondary
                )
                EstuaryActionButton(
                    text = "Vymazat cache knihovny",
                    isPrimary = false,
                    onClick = onClearCache
                )
        }

        // Server & Account section
        SettingsCard(title = "Připojený Emby server") {
                Text(
                    text = "${session.serverName} (${session.serverUrl})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EstuaryColors.TextPrimary
                )
                Text(
                    text = "Uživatel: ${session.username} • Platforma: ${platformKind.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = EstuaryColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                EstuaryActionButton(
                    text = "Odhlásit se ze serveru",
                    isPrimary = false,
                    onClick = onLogout
                )
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(EstuaryColors.Surface, RoundedCornerShape(12.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = EstuaryColors.TextPrimary
        )
        content()
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.01f)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = EstuaryColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = EstuaryColors.TextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = EstuaryColors.Accent
            ),
            modifier = Modifier.focusProperties { canFocus = false }
        )
    }
}
