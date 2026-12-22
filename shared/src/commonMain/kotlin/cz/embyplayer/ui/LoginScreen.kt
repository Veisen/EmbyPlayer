package cz.embyplayer.ui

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
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import cz.embyplayer.emby.DiscoveredEmbyServer
import cz.embyplayer.model.EmbyUser
import cz.embyplayer.model.ServerSession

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
    onLoadPublicUsers: (String, String, String) -> Unit,
    onSwitchSession: (ServerSession) -> Unit,
    onRemoveSavedSession: (ServerSession) -> Unit,
    onTestServer: (String, String, String) -> Unit,
    onLogin: (String, String, String, String, String) -> Unit,
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    var serverUrl by remember {
        mutableStateOf(
            savedSessions.firstOrNull()?.serverUrl
                ?: discoveredServers.firstOrNull()?.address
                ?: "http://192.168.1.100:8096"
        )
    }
    val initialCfSession = remember(savedSessions) { savedSessions.firstOrNull { it.hasCloudflareAccess() } }
    var cfAccessClientId by remember { mutableStateOf(initialCfSession?.cfAccessClientId ?: "") }
    var cfAccessClientSecret by remember { mutableStateOf(initialCfSession?.cfAccessClientSecret ?: "") }
    var showCloudflareFields by remember { mutableStateOf(initialCfSession != null) }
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
                .widthIn(max = 620.dp)
                .fillMaxWidth()
        ) {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .verticalScroll(scrollState)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tv,
                        contentDescription = null,
                        tint = EstuaryColors.AccentBright,
                        modifier = Modifier.size(36.dp)
                    )
                    Column {
                        Text(
                            text = "EmbyPlayer",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = EstuaryColors.TextPrimary
                        )
                        Text(
                            text = "Připojení k Emby Serveru",
                            style = MaterialTheme.typography.bodySmall,
                            color = EstuaryColors.TextSecondary
                        )
                    }
                }

                if (savedSessions.isNotEmpty()) {
                    Text(
                        text = "Uložené profily",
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
                                        Text(
                                            text = if (saved.hasCloudflareAccess()) "${saved.serverUrl} • CF Access" else saved.serverUrl,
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
                                    Icon(Icons.Default.Close, contentDescription = "Odebrat", tint = EstuaryColors.TextSecondary)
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
                        text = "Lokální Emby servery v síti",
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
                                        onLoadPublicUsers(srv.address, cfAccessClientId.trim(), cfAccessClientSecret.trim())
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Dns, contentDescription = null, tint = EstuaryColors.AccentBright, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(srv.name, color = EstuaryColors.TextPrimary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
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
                    label = "Adresa Emby serveru (vč. portu nebo https://...)",
                    placeholder = "http://192.168.1.100:8096",
                    confirmLabel = "Hotovo",
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { onLoadPublicUsers(serverUrl, cfAccessClientId.trim(), cfAccessClientSecret.trim()) }
                    ),
                    onSubmitFromKeyboard = { onLoadPublicUsers(it, cfAccessClientId.trim(), cfAccessClientSecret.trim()) },
                    modifier = Modifier.fillMaxWidth()
                )

                val cfActive = cfAccessClientId.isNotBlank() && cfAccessClientSecret.isNotBlank()
                val cfToggleShape = RoundedCornerShape(8.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cfToggleShape)
                        .background(EstuaryColors.SurfaceElevated.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cfToggleShape)
                            .estuaryFocusBorder(shape = cfToggleShape, scaleOnFocus = 1.01f)
                            .clickable { showCloudflareFields = !showCloudflareFields }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = if (cfActive) EstuaryColors.Success else EstuaryColors.AccentBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Cloudflare Access (Service Token)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = EstuaryColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (cfActive) {
                            Text(
                                text = "Aktivní",
                                style = MaterialTheme.typography.labelSmall,
                                color = EstuaryColors.Success
                            )
                        }
                        Icon(
                            imageVector = if (showCloudflareFields) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = EstuaryColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (showCloudflareFields) {
                        EstuaryTextInput(
                            value = cfAccessClientId,
                            onValueChange = { cfAccessClientId = it },
                            label = "CF-Access-Client-Id",
                            placeholder = "xxxx.access",
                            confirmLabel = "Hotovo",
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            onSubmitFromKeyboard = { },
                            modifier = Modifier.fillMaxWidth()
                        )
                        EstuaryTextInput(
                            value = cfAccessClientSecret,
                            onValueChange = { cfAccessClientSecret = it },
                            label = "CF-Access-Client-Secret",
                            isPassword = true,
                            confirmLabel = "Hotovo",
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            onSubmitFromKeyboard = { },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Token se posílá jen na adresu tohoto Emby serveru a ukládá se v profilu. Na desktopu při přímém streamu přes CF se použije mpv.",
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
                        text = "Uživatelé na serveru",
                        style = MaterialTheme.typography.labelLarge,
                        color = EstuaryColors.AccentBright
                    )
                    EstuaryActionButton(
                        text = if (isLoadingPublicUsers) "Načítám..." else "Načíst uživatele",
                        isPrimary = false,
                        onClick = {
                            if (!isLoadingPublicUsers) {
                                onLoadPublicUsers(serverUrl, cfAccessClientId.trim(), cfAccessClientSecret.trim())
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
                            val avatarUrl = userImageUrlProvider(serverUrl, user)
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
                                                onLogin(serverUrl, user.name, "", cfAccessClientId.trim(), cfAccessClientSecret.trim())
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
                        text = "Server nevrátil žádné veřejné uživatele – zadej jméno ručně níže.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EstuaryColors.TextSecondary
                    )
                }

                EstuaryTextInput(
                    value = username,
                    onValueChange = { username = it },
                    label = "Uživatelské jméno",
                    confirmLabel = "Další",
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
                    label = "Heslo (nepovinné u účtu bez hesla)",
                    isPassword = true,
                    confirmLabel = "Přihlásit",
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (!isLoggingIn) {
                                onLogin(serverUrl, username.trim(), password, cfAccessClientId.trim(), cfAccessClientSecret.trim())
                            }
                        }
                    ),
                    focusRequester = passwordFocusRequester,
                    onSubmitFromKeyboard = { pwd ->
                        if (!isLoggingIn) {
                            onLogin(serverUrl, username.trim(), pwd, cfAccessClientId.trim(), cfAccessClientSecret.trim())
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
                        text = "Ověřit server",
                        isPrimary = false,
                        onClick = { onTestServer(serverUrl, cfAccessClientId.trim(), cfAccessClientSecret.trim()) },
                        modifier = Modifier.weight(1f)
                    )
                    EstuaryActionButton(
                        text = if (isLoggingIn) "Připojuji..." else "Přihlásit se",
                        isPrimary = true,
                        onClick = {
                            if (!isLoggingIn) {
                                onLogin(serverUrl, username.trim(), password, cfAccessClientId.trim(), cfAccessClientSecret.trim())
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
