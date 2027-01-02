package cz.sferaplay.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import sferaplay.shared.generated.resources.Res
import sferaplay.shared.generated.resources.app_icon
import org.jetbrains.compose.resources.painterResource
import coil3.compose.AsyncImage
import cz.sferaplay.emby.DiscoveredEmbyServer
import cz.sferaplay.emby.generateSecureRemoteToken
import cz.sferaplay.i18n.AppLanguage
import cz.sferaplay.i18n.LocalAppLanguage
import cz.sferaplay.i18n.LocalAppStrings
import cz.sferaplay.model.ConfigTransfer
import cz.sferaplay.model.EmbyUser
import cz.sferaplay.model.ServerSession
import cz.sferaplay.model.SharedConfigBundle

@Suppress("DEPRECATION")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(
    isLoggingIn: Boolean,
    loginError: String?,
    serverTestInfo: String?,
    discoveredServers: List<DiscoveredEmbyServer>,
    isDiscoveringServers: Boolean,
    publicUsers: List<EmbyUser>,
    isLoadingPublicUsers: Boolean,
    hasLoadedPublicUsers: Boolean,
    savedSessions: List<ServerSession>,
    userImageUrlProvider: (String, EmbyUser) -> String?,
    onDiscoverServers: () -> Unit,
    onLoadPublicUsers: (localUrl: String, remoteUrl: String, headerName: String, token: String) -> Unit,
    onSwitchSession: (ServerSession) -> Unit,
    onRemoveSavedSession: (ServerSession) -> Unit,
    onTestServer: (localUrl: String, remoteUrl: String, headerName: String, token: String) -> Unit,
    onLogin: (localUrl: String, user: String, pass: String, remoteUrl: String, headerName: String, token: String) -> Unit,
    onApplyImportedAiConfig: (SharedConfigBundle) -> Unit = {},
    isSystemControlsSupported: Boolean = false,
    systemIpAddresses: String = "",
    systemHealthLoaded: Boolean = false,
    onOpenWifiSettings: () -> Unit = {},
    onOpenSystemControls: () -> Unit = {},
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onCancel: (() -> Unit)? = null,
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val l = strings.login
    val c = strings.common
    val selectedLanguage = LocalAppLanguage.current
    val clipboard = LocalClipboardManager.current
    val initialRemoteSession = remember(savedSessions) {
        savedSessions.firstOrNull { it.hasRemoteServer() || it.hasRemoteToken() }
    }
    var serverUrl by remember {
        mutableStateOf(
            savedSessions.firstOrNull()?.effectiveLocalUrl()?.takeIf { it.isNotBlank() }
                ?: savedSessions.firstOrNull()?.serverUrl
                ?: discoveredServers.firstOrNull()?.address
                ?: "http://192.168.1.100:8096"
        )
    }
    var remoteServerUrl by remember { mutableStateOf(initialRemoteSession?.remoteServerUrl ?: "") }
    var remoteAuthHeaderName by remember {
        mutableStateOf(initialRemoteSession?.remoteAuthHeaderName?.ifBlank { ServerSession.DEFAULT_REMOTE_AUTH_HEADER } ?: ServerSession.DEFAULT_REMOTE_AUTH_HEADER)
    }
    var remoteAuthToken by remember { mutableStateOf(initialRemoteSession?.remoteAuthToken ?: "") }
    var showToken by remember { mutableStateOf(false) }
    var copiedNotice by remember { mutableStateOf<String?>(null) }
    var showRemoteFields by remember { mutableStateOf(initialRemoteSession != null) }
    var hasUserEditedUrl by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    val passwordFocusRequester = remember { FocusRequester() }
    val usernameFocusRequester = remember { FocusRequester() }
    val initialFocusRequester = remember { FocusRequester() }

    DisposableEffect(Unit) {
        onRegisterRecoverFocus {
            runCatching { initialFocusRequester.requestFocus() }.isSuccess ||
                runCatching { usernameFocusRequester.requestFocus() }.isSuccess
        }
        onDispose { onRegisterRecoverFocus(null) }
    }

    LaunchedEffect(Unit) {
        runCatching { initialFocusRequester.requestFocus() }
    }

    LaunchedEffect(discoveredServers) {
        val firstDiscovered = discoveredServers.firstOrNull()
        if (!hasUserEditedUrl && savedSessions.isEmpty() && firstDiscovered != null) {
            serverUrl = firstDiscovered.address
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF14283D), EstuaryColors.Background)
                )
            )
            .systemBarsPadding()
            .displayCutoutPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.Surface,
            shape = RoundedCornerShape(14.dp),
            tonalElevation = 8.dp,
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
        ) {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .mouseVerticalScroll(scrollState)
                    .verticalScroll(scrollState)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(Res.drawable.app_icon),
                        contentDescription = "SferaPlay",
                        modifier = Modifier.size(40.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SferaPlay",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = EstuaryColors.TextPrimary
                        )
                        Text(
                            text = l.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary
                        )
                    }
                    if (onCancel != null) {
                        EstuaryActionButton(
                            text = c.back,
                            isPrimary = false,
                            onClick = onCancel
                        )
                    }
                    var langMenuExpanded by remember { mutableStateOf(false) }
                    Box {
                        val pillShape = RoundedCornerShape(8.dp)
                        Row(
                            modifier = Modifier
                                .clip(pillShape)
                                .estuaryFocusBorder(shape = pillShape, scaleOnFocus = 1.05f)
                                .background(EstuaryColors.SurfaceElevated)
                                .clickable { langMenuExpanded = true }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = l.languageLabel,
                                tint = EstuaryColors.AccentBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = selectedLanguage.shortCode,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = EstuaryColors.TextPrimary
                            )
                            Icon(
                                imageVector = if (langMenuExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = EstuaryColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = langMenuExpanded,
                            onDismissRequest = { langMenuExpanded = false },
                            containerColor = EstuaryColors.SurfaceElevated
                        ) {
                            AppLanguage.entries.forEach { lang ->
                                val isSelected = selectedLanguage == lang
                                val itemText = if (lang == AppLanguage.SYSTEM) {
                                    "${lang.shortCode} • ${LocalAppStrings.current.settingsLang.systemDefaultLabel}"
                                } else {
                                    "${lang.shortCode} • ${lang.nativeName}"
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = itemText,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) EstuaryColors.AccentBright else EstuaryColors.TextPrimary
                                        )
                                    },
                                    onClick = {
                                        langMenuExpanded = false
                                        onSelectLanguage(lang)
                                    }
                                )
                            }
                        }
                    }
                    if (isSystemControlsSupported) {
                        val isOffline = systemHealthLoaded && systemIpAddresses.isBlank()
                        val sysShape = RoundedCornerShape(8.dp)
                        Row(
                            modifier = Modifier
                                .background(
                                    if (isOffline) EstuaryColors.Warning.copy(alpha = 0.22f)
                                    else EstuaryColors.SurfaceElevated,
                                    sysShape
                                )
                                .estuaryFocusBorder(shape = sysShape, scaleOnFocus = 1.04f)
                                .clickable { onOpenSystemControls() }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isOffline) Icons.Default.WifiOff else Icons.Default.Tune,
                                contentDescription = null,
                                tint = if (isOffline) EstuaryColors.Warning else EstuaryColors.AccentBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = l.wifiSystemButton,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EstuaryColors.TextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (isSystemControlsSupported && systemHealthLoaded && systemIpAddresses.isBlank()) {
                    val bannerShape = RoundedCornerShape(10.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(EstuaryColors.Warning.copy(alpha = 0.16f), bannerShape)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WifiOff,
                            contentDescription = null,
                            tint = EstuaryColors.Warning,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = l.offlineTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EstuaryColors.TextPrimary
                            )
                            Text(
                                text = l.offlineSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = EstuaryColors.TextSecondary
                            )
                        }
                        EstuaryActionButton(
                            text = l.setupWifiButton,
                            isPrimary = true,
                            onClick = onOpenWifiSettings,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Wifi,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }

                if (savedSessions.isNotEmpty()) {
                    Text(
                        text = l.savedProfiles,
                        style = MaterialTheme.typography.labelLarge,
                        color = EstuaryColors.AccentBright
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        savedSessions.forEachIndexed { index, saved ->
                            val shape = RoundedCornerShape(8.dp)
                            val itemMod = if (index == 0) Modifier.focusRequester(initialFocusRequester) else Modifier
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (index == 0) Modifier.revealTopOnFocus(scrollState) else Modifier),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = itemMod
                                        .weight(1f)
                                        .clip(shape)
                                        .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.01f)
                                        .background(EstuaryColors.SurfaceElevated)
                                        .clickable { onSwitchSession(saved) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${saved.username} @ ${saved.serverName}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = EstuaryColors.TextPrimary
                                        )
                                        val tags = buildList {
                                            if (saved.hasRemoteServer()) add(l.lanPlusRemote)
                                            if (saved.hasRemoteToken()) add("Token")
                                        }.joinToString(" • ")
                                        Text(
                                            text = if (tags.isNotBlank()) "${saved.serverUrl} • $tags" else saved.serverUrl,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EstuaryColors.TextSecondary
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemoveSavedSession(saved) },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .estuaryFocusBorder(shape = CircleShape, scaleOnFocus = 1.05f)
                                        .background(EstuaryColors.SurfaceElevated, CircleShape)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = c.close, tint = EstuaryColors.TextSecondary)
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (savedSessions.isEmpty()) Modifier.revealTopOnFocus(scrollState) else Modifier),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = l.localServers,
                        style = MaterialTheme.typography.labelLarge,
                        color = EstuaryColors.TextSecondary
                    )
                    IconButton(
                        onClick = onDiscoverServers,
                        enabled = !isDiscoveringServers,
                        modifier = Modifier
                            .size(38.dp)
                            .estuaryFocusBorder(shape = CircleShape, scaleOnFocus = 1.05f)
                    ) {
                        if (isDiscoveringServers) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = EstuaryColors.AccentBright)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Hledat servery", tint = EstuaryColors.AccentBright)
                        }
                    }
                }

                if (discoveredServers.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        discoveredServers.forEach { srv ->
                            val shape = RoundedCornerShape(8.dp)
                            val isSelectedServer = serverUrl.trimEnd('/') == srv.address.trimEnd('/')
                            Row(
                                modifier = Modifier
                                    .clip(shape)
                                    .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.02f)
                                    .background(
                                        if (isSelectedServer) EstuaryColors.Accent.copy(alpha = 0.32f)
                                        else EstuaryColors.Accent.copy(alpha = 0.16f)
                                    )
                                    .clickable {
                                        hasUserEditedUrl = true
                                        serverUrl = srv.address
                                        onLoadPublicUsers(srv.address, remoteServerUrl.trim(), remoteAuthHeaderName.trim(), remoteAuthToken.trim())
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Dns, contentDescription = null, tint = EstuaryColors.AccentBright, modifier = Modifier.size(18.dp))
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(srv.name, color = EstuaryColors.TextPrimary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = srv.serverKind.displayName,
                                            color = if (srv.serverKind == cz.sferaplay.model.ServerKind.JELLYFIN) Color(0xFFB39DDB) else EstuaryColors.AccentBright,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(srv.address, color = EstuaryColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EstuaryColors.AccentBright,
                    unfocusedBorderColor = EstuaryColors.BorderSubtle,
                    focusedTextColor = EstuaryColors.TextPrimary,
                    unfocusedTextColor = EstuaryColors.TextPrimary,
                    focusedLabelColor = EstuaryColors.AccentBright,
                    unfocusedLabelColor = EstuaryColors.TextSecondary
                )

                EstuaryTextInput(
                    value = serverUrl,
                    onValueChange = {
                        hasUserEditedUrl = true
                        serverUrl = it
                    },
                    label = l.localUrlLabel,
                    placeholder = "http://192.168.1.100:8096",
                    confirmLabel = c.done,
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { onLoadPublicUsers(serverUrl, remoteServerUrl.trim(), remoteAuthHeaderName.trim(), remoteAuthToken.trim()) }
                    ),
                    onSubmitFromKeyboard = { onLoadPublicUsers(it, remoteServerUrl.trim(), remoteAuthHeaderName.trim(), remoteAuthToken.trim()) },
                    modifier = Modifier.fillMaxWidth()
                )

                val remoteActive = remoteServerUrl.isNotBlank() || remoteAuthToken.isNotBlank()
                val toggleShape = RoundedCornerShape(8.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(toggleShape)
                        .background(EstuaryColors.SurfaceElevated.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(toggleShape)
                            .estuaryFocusBorder(shape = toggleShape, scaleOnFocus = 1.01f)
                            .clickable { showRemoteFields = !showRemoteFields }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = if (remoteActive) EstuaryColors.Success else EstuaryColors.AccentBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = l.remoteSectionTitle,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (remoteActive) {
                            Text(
                                text = c.active,
                                style = MaterialTheme.typography.labelSmall,
                                color = EstuaryColors.Success
                            )
                        }
                        Icon(
                            imageVector = if (showRemoteFields) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = EstuaryColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (showRemoteFields) {
                        EstuaryTextInput(
                            value = remoteServerUrl,
                            onValueChange = { remoteServerUrl = it },
                            label = l.remoteUrlLabel,
                            placeholder = "https://emby.domena.cz",
                            confirmLabel = c.done,
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            onSubmitFromKeyboard = { },
                            modifier = Modifier.fillMaxWidth()
                        )
                        EstuaryTextInput(
                            value = remoteAuthHeaderName,
                            onValueChange = { remoteAuthHeaderName = it },
                            label = l.headerNameLabel,
                            placeholder = ServerSession.DEFAULT_REMOTE_AUTH_HEADER,
                            confirmLabel = c.done,
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            onSubmitFromKeyboard = { },
                            modifier = Modifier.fillMaxWidth()
                        )
                        EstuaryTextInput(
                            value = remoteAuthToken,
                            onValueChange = { remoteAuthToken = it },
                            label = l.secretTokenLabel,
                            placeholder = l.generateToken,
                            isPassword = !showToken,
                            confirmLabel = c.done,
                            colors = fieldColors,
                            trailingIcon = {
                                IconButton(onClick = { showToken = !showToken }) {
                                    Icon(
                                        imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showToken) l.hideToken else l.showToken,
                                        tint = EstuaryColors.TextSecondary
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            onSubmitFromKeyboard = { },
                            modifier = Modifier.fillMaxWidth()
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EstuaryActionButton(
                                text = l.generateToken,
                                isPrimary = false,
                                onClick = {
                                    remoteAuthToken = generateSecureRemoteToken()
                                    showToken = true
                                    copiedNotice = l.tokenGeneratedNotice
                                },
                                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            EstuaryActionButton(
                                text = l.copyToken,
                                isPrimary = false,
                                onClick = {
                                    if (remoteAuthToken.isNotBlank()) {
                                        clipboard.setText(AnnotatedString(remoteAuthToken.trim()))
                                        copiedNotice = l.tokenCopiedNotice
                                    }
                                },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            val wafExpression = ServerSession.buildCloudflareWafExpression(remoteAuthHeaderName, remoteAuthToken)
                            EstuaryActionButton(
                                text = l.copyCfWafRule,
                                isPrimary = false,
                                onClick = {
                                    clipboard.setText(AnnotatedString(wafExpression))
                                    copiedNotice = l.cfWafCopiedNotice
                                },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        if (remoteAuthToken.isNotBlank()) {
                            Text(
                                text = ServerSession.buildCloudflareWafExpression(remoteAuthHeaderName, remoteAuthToken),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = EstuaryColors.AccentBright
                            )
                        }
                        if (!copiedNotice.isNullOrBlank()) {
                            Text(
                                text = copiedNotice!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = EstuaryColors.Success
                            )
                        }
                        var importInput by remember { mutableStateOf("") }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EstuaryTextInput(
                                value = importInput,
                                onValueChange = { importInput = it },
                                label = "Import (SFERACFG:...)",
                                placeholder = l.importConfigPlaceholder,
                                colors = fieldColors,
                                modifier = Modifier.weight(1f)
                            )
                            EstuaryActionButton(
                                text = "Import",
                                isPrimary = false,
                                onClick = {
                                    val parsed = ConfigTransfer.decode(importInput)
                                    if (parsed != null) {
                                        if (parsed.localServerUrl.isNotBlank()) {
                                            hasUserEditedUrl = true
                                            serverUrl = parsed.localServerUrl
                                        }
                                        if (parsed.remoteServerUrl.isNotBlank()) remoteServerUrl = parsed.remoteServerUrl
                                        if (parsed.remoteAuthHeaderName.isNotBlank()) remoteAuthHeaderName = parsed.remoteAuthHeaderName
                                        if (parsed.remoteAuthToken.isNotBlank()) remoteAuthToken = parsed.remoteAuthToken
                                        onApplyImportedAiConfig(parsed)
                                        importInput = ""
                                        copiedNotice = l.configImportedNotice
                                    } else {
                                        copiedNotice = l.invalidConfigNotice
                                    }
                                }
                            )
                        }
                        Text(
                            text = l.lanFailoverHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = EstuaryColors.TextSecondary
                        )
                    }
                }

                // Public users list on the server
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = l.serverUsers,
                        style = MaterialTheme.typography.labelLarge,
                        color = EstuaryColors.AccentBright
                    )
                    EstuaryActionButton(
                        text = if (isLoadingPublicUsers) l.loadingUsers else l.loadUsers,
                        isPrimary = false,
                        onClick = {
                            if (!isLoadingPublicUsers) {
                                onLoadPublicUsers(serverUrl, remoteServerUrl.trim(), remoteAuthHeaderName.trim(), remoteAuthToken.trim())
                            }
                        },
                        modifier = if (savedSessions.isEmpty()) Modifier.focusRequester(initialFocusRequester) else Modifier,
                        leadingIcon = if (isLoadingPublicUsers) {
                            { CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White) }
                        } else {
                            { Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        }
                    )
                }

                if (publicUsers.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        publicUsers.forEach { user ->
                            val shape = RoundedCornerShape(10.dp)
                            val isSelected = username.equals(user.name, ignoreCase = true)
                            val avatarUrl = userImageUrlProvider(serverUrl.ifBlank { remoteServerUrl }, user)
                            Row(
                                modifier = Modifier
                                    .widthIn(min = 150.dp)
                                    .clip(shape)
                                    .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.03f)
                                    .background(
                                        if (isSelected) EstuaryColors.Accent.copy(alpha = 0.35f)
                                        else EstuaryColors.SurfaceElevated
                                    )
                                    .clickable {
                                        username = user.name
                                        password = ""
                                        if (!user.hasPassword) {
                                            if (!isLoggingIn) {
                                                onLogin(serverUrl, user.name, "", remoteServerUrl.trim(), remoteAuthHeaderName.trim(), remoteAuthToken.trim())
                                            }
                                        } else {
                                            passwordFocusRequester.requestFocus()
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(EstuaryColors.Accent.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (avatarUrl != null) {
                                        AsyncImage(
                                            model = avatarUrl,
                                            contentDescription = user.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = EstuaryColors.AccentBright,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = user.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EstuaryColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (user.hasPassword) Icons.Default.Lock else Icons.Default.LockOpen,
                                            contentDescription = null,
                                            tint = if (user.hasPassword) EstuaryColors.TextSecondary else EstuaryColors.Success,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = if (user.hasPassword) "S heslem" else "Bez hesla",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (user.hasPassword) EstuaryColors.TextSecondary else EstuaryColors.Success
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (hasLoadedPublicUsers && !isLoadingPublicUsers) {
                    Text(
                        text = l.noPublicUsersHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                }

                EstuaryTextInput(
                    value = username,
                    onValueChange = { username = it },
                    label = l.usernameLabel,
                    confirmLabel = c.next,
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(
                        onNext = { passwordFocusRequester.requestFocus() }
                    ),
                    focusRequester = usernameFocusRequester,
                    focusAfterConfirm = passwordFocusRequester,
                    onSubmitFromKeyboard = { },
                    modifier = Modifier.fillMaxWidth()
                )

                EstuaryTextInput(
                    value = password,
                    onValueChange = { password = it },
                    label = l.passwordLabel,
                    isPassword = true,
                    confirmLabel = l.signInConfirm,
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (!isLoggingIn) {
                                onLogin(serverUrl, username.trim(), password, remoteServerUrl.trim(), remoteAuthHeaderName.trim(), remoteAuthToken.trim())
                            }
                        }
                    ),
                    focusRequester = passwordFocusRequester,
                    onSubmitFromKeyboard = { pwd ->
                        if (!isLoggingIn) {
                            onLogin(serverUrl, username.trim(), pwd, remoteServerUrl.trim(), remoteAuthHeaderName.trim(), remoteAuthToken.trim())
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (!serverTestInfo.isNullOrBlank()) {
                    Text(
                        text = serverTestInfo,
                        color = EstuaryColors.Success,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (!loginError.isNullOrBlank()) {
                    Text(
                        text = loginError,
                        color = EstuaryColors.Error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    EstuaryActionButton(
                        text = l.verifyServer,
                        isPrimary = false,
                        onClick = { onTestServer(serverUrl, remoteServerUrl.trim(), remoteAuthHeaderName.trim(), remoteAuthToken.trim()) },
                        modifier = Modifier.weight(1f)
                    )
                    EstuaryActionButton(
                        text = if (isLoggingIn) l.connecting else l.signIn,
                        isPrimary = true,
                        onClick = {
                            if (!isLoggingIn) {
                                onLogin(serverUrl, username.trim(), password, remoteServerUrl.trim(), remoteAuthHeaderName.trim(), remoteAuthToken.trim())
                            }
                        },
                        modifier = Modifier.weight(1f),
                        leadingIcon = if (isLoggingIn) {
                            { CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White) }
                        } else null
                    )
                }
            }
        }
    }
}
