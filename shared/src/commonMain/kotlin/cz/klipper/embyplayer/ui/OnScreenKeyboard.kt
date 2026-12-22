package cz.klipper.embyplayer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class CustomKeyboardHostState(
    val isTv: Boolean,
    val hasHardwareKeyboard: Boolean
) {
    val autoOpenOnClick: Boolean get() = isTv && !hasHardwareKeyboard

    var activeRequest by mutableStateOf<CustomKeyboardRequest?>(null)
        private set

    val isOpen: Boolean get() = activeRequest != null

    fun open(request: CustomKeyboardRequest) {
        activeRequest = request
    }

    fun close(restoreFocus: Boolean = true) {
        val prevRequester = activeRequest?.originFocusRequester
        activeRequest = null
        if (restoreFocus) {
            prevRequester?.let { req -> runCatching { req.requestFocus() } }
        }
    }
}

data class CustomKeyboardRequest(
    val label: String,
    val initialValue: String,
    val placeholder: String = "",
    val isPassword: Boolean = false,
    val confirmLabel: String = "Hotovo",
    val originFocusRequester: FocusRequester? = null,
    val onConfirm: (String) -> Unit
)

val LocalCustomKeyboardHost = staticCompositionLocalOf<CustomKeyboardHostState?> { null }

@Composable
fun CustomKeyboardHost(
    hostState: CustomKeyboardHostState,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalCustomKeyboardHost provides hostState) {
        Box(modifier = Modifier.fillMaxSize()) {
            content()

            val req = hostState.activeRequest
            if (req != null) {
                OnScreenKeyboardOverlay(
                    request = req,
                    onConfirm = { finalValue ->
                        req.onConfirm(finalValue)
                        hostState.close(restoreFocus = true)
                    },
                    onDismiss = {
                        hostState.close(restoreFocus = true)
                    }
                )
            }
        }
    }
}

@Composable
fun EstuaryTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    isPassword: Boolean = false,
    confirmLabel: String = "Hotovo",
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = EstuaryColors.AccentBright,
        unfocusedBorderColor = EstuaryColors.BorderSubtle,
        focusedTextColor = EstuaryColors.TextPrimary,
        unfocusedTextColor = EstuaryColors.TextPrimary,
        focusedLabelColor = EstuaryColors.AccentBright,
        unfocusedLabelColor = EstuaryColors.TextSecondary
    ),
    focusRequester: FocusRequester? = null,
    onSubmitFromKeyboard: ((String) -> Unit)? = null,
    onDirectionUp: (() -> Boolean)? = null,
    onDirectionDown: (() -> Boolean)? = null,
    onDirectionLeft: (() -> Boolean)? = null,
    onDirectionRight: (() -> Boolean)? = null
) {
    val host = LocalCustomKeyboardHost.current
    val autoOpenCustomOsk = host?.autoOpenOnClick == true
    val focusManager = LocalFocusManager.current
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    val internalRequester = remember { FocusRequester() }
    val activeRequester = focusRequester ?: internalRequester

    val openCustomKeyboard: () -> Unit = {
        softwareKeyboard?.hide()
        host?.open(
            CustomKeyboardRequest(
                label = label,
                initialValue = value,
                placeholder = placeholder,
                isPassword = isPassword,
                confirmLabel = confirmLabel,
                originFocusRequester = activeRequester,
                onConfirm = { confirmed ->
                    onValueChange(confirmed)
                    onSubmitFromKeyboard?.invoke(confirmed)
                }
            )
        )
    }

    if (autoOpenCustomOsk) {
        var hasFocus by remember { mutableStateOf(false) }
        val shape = RoundedCornerShape(8.dp)

        Column(
            modifier = modifier
                .focusRequester(activeRequester)
                .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            openCustomKeyboard()
                            true
                        }
                        Key.DirectionDown -> onDirectionDown?.invoke() ?: focusManager.moveFocus(FocusDirection.Down)
                        Key.DirectionUp -> onDirectionUp?.invoke() ?: focusManager.moveFocus(FocusDirection.Up)
                        Key.DirectionLeft -> onDirectionLeft?.invoke() ?: false
                        Key.DirectionRight -> onDirectionRight?.invoke() ?: false
                        else -> false
                    }
                }
                .clip(shape)
                .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.01f)
                .background(if (hasFocus) EstuaryColors.SurfaceElevated else EstuaryColors.Surface)
                .clickable(onClick = openCustomKeyboard)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (label.isNotBlank()) {
                Text(
                    text = label,
                    color = if (hasFocus) EstuaryColors.AccentBright else EstuaryColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                }
                val displayText = when {
                    value.isEmpty() -> placeholder
                    isPassword -> "•".repeat(value.length.coerceAtMost(24))
                    else -> value
                }
                Text(
                    text = displayText,
                    color = if (value.isEmpty()) EstuaryColors.TextSecondary.copy(alpha = 0.7f) else EstuaryColors.TextPrimary,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (trailingIcon != null) {
                    trailingIcon()
                }
                Icon(
                    imageVector = Icons.Default.Keyboard,
                    contentDescription = "Otevřít klávesnici",
                    tint = if (hasFocus) EstuaryColors.AccentBright else EstuaryColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    } else {
        // Hardware keyboard attached OR non-TV touchscreen/desktop:
        // Never auto-open the on-screen keyboard, allow direct typing,
        // and provide an explicit on-screen keyboard toggle button for touch displays / remote use.
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = if (label.isNotBlank()) ({ Text(label) }) else null,
            placeholder = if (placeholder.isNotBlank()) ({ Text(placeholder) }) else null,
            leadingIcon = leadingIcon,
            trailingIcon = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (trailingIcon != null) {
                        trailingIcon()
                    }
                    if (host != null) {
                        IconButton(
                            onClick = openCustomKeyboard,
                            modifier = Modifier.estuaryFocusBorder(shape = CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Keyboard,
                                contentDescription = "Zobrazit dotykovou klávesnici",
                                tint = EstuaryColors.TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            },
            singleLine = true,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            colors = colors,
            modifier = modifier
                .focusRequester(activeRequester)
                .onFocusChanged { focusState ->
                    if ((focusState.isFocused || focusState.hasFocus) && host?.hasHardwareKeyboard == true) {
                        softwareKeyboard?.hide()
                    }
                }
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown) {
                        when (ev.key) {
                            Key.DirectionDown -> onDirectionDown?.invoke() ?: focusManager.moveFocus(FocusDirection.Down)
                            Key.DirectionUp -> onDirectionUp?.invoke() ?: focusManager.moveFocus(FocusDirection.Up)
                            else -> false
                        }
                    } else {
                        false
                    }
                }
        )
    }
}

private enum class OskLayoutMode {
    LETTERS,
    CZECH,
    SYMBOLS
}

@Composable
private fun OnScreenKeyboardOverlay(
    request: CustomKeyboardRequest,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(request) { mutableStateOf(request.initialValue) }
    var uppercase by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(OskLayoutMode.LETTERS) }
    var revealPassword by remember { mutableStateOf(false) }

    val initialKeyFocus = remember { FocusRequester() }
    val confirmKeyFocus = remember { FocusRequester() }

    LaunchedEffect(request) {
        delay(35)
        runCatching { initialKeyFocus.requestFocus() }
    }

    val digitRow = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    val rows: List<List<String>> = when (mode) {
        OskLayoutMode.LETTERS -> listOf(
            digitRow,
            listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
            listOf("a", "s", "d", "f", "g", "h", "j", "k", "l", "-"),
            listOf("z", "x", "c", "v", "b", "n", "m", ".", "/", ":")
        ).map { row ->
            if (uppercase) row.map { it.uppercase() } else row
        }

        OskLayoutMode.CZECH -> listOf(
            digitRow,
            listOf("á", "č", "ď", "é", "ě", "í", "ň", "ó", "ř", "š"),
            listOf("ť", "ú", "ů", "ý", "ž", "ä", "ö", "ü", "ľ", "ĺ"),
            listOf(".", ",", "-", ":", "/", "@", "?", "!", "'", "\"")
        ).map { row ->
            if (uppercase) row.map { it.uppercase() } else row
        }

        OskLayoutMode.SYMBOLS -> listOf(
            digitRow,
            listOf(":", "/", ".", "-", "_", "@", "?", "=", "&", "+"),
            listOf("#", "!", "*", "(", ")", "[", "]", "{", "}", "%"),
            listOf("$", "~", ";", ",", "'", "\"", "\\", "|", "<", ">")
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD6020A14))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.Back, Key.Escape -> {
                        onDismiss()
                        true
                    }
                    Key.Backspace -> {
                        if (text.isNotEmpty()) text = text.dropLast(1)
                        true
                    }
                    else -> {
                        val cp = ev.utf16CodePoint
                        if (cp >= 32 && cp != 127) {
                            text += cp.toChar()
                            true
                        } else {
                            false
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = EstuaryColors.SidebarBackground,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.5.dp, EstuaryColors.BorderSubtle),
            tonalElevation = 12.dp,
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth(0.92f)
                .focusGroup()
                .focusProperties { onExit = { cancelFocusChange() } }
                .pointerInput(Unit) { detectTapGestures { /* consume */ } }
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Keyboard,
                            contentDescription = null,
                            tint = EstuaryColors.AccentBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = request.label.ifBlank { "Zadání textu" },
                            color = EstuaryColors.AccentBright,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(36.dp)
                            .estuaryFocusBorder(shape = CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Zavřít", tint = EstuaryColors.TextSecondary)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, EstuaryColors.AccentBright, RoundedCornerShape(8.dp))
                        .background(EstuaryColors.Background, RoundedCornerShape(8.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val shown = when {
                        text.isEmpty() -> request.placeholder
                        request.isPassword && !revealPassword -> "•".repeat(text.length)
                        else -> text
                    }
                    Text(
                        text = if (text.isEmpty()) shown else "$shown|",
                        color = if (text.isEmpty()) EstuaryColors.TextSecondary.copy(alpha = 0.7f) else Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (request.isPassword) {
                        IconButton(
                            onClick = { revealPassword = !revealPassword },
                            modifier = Modifier
                                .size(34.dp)
                                .estuaryFocusBorder(shape = CircleShape)
                        ) {
                            Icon(
                                imageVector = if (revealPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Zobrazit heslo",
                                tint = EstuaryColors.TextSecondary
                            )
                        }
                    }
                }

                rows.forEachIndexed { rowIdx, rowKeys ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowKeys.forEachIndexed { colIdx, keyLabel ->
                            val mod = if (rowIdx == 1 && colIdx == 0) {
                                Modifier.weight(1f).focusRequester(initialKeyFocus)
                            } else {
                                Modifier.weight(1f)
                            }
                            OskKeyButton(
                                label = keyLabel,
                                modifier = mod,
                                onClick = { text += keyLabel }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OskKeyButton(
                        label = if (uppercase) "⇧ VELKÁ" else "⇧ malá",
                        highlighted = uppercase,
                        modifier = Modifier.weight(1.3f),
                        onClick = { uppercase = !uppercase }
                    )
                    OskKeyButton(
                        label = if (mode == OskLayoutMode.CZECH) "ABC" else "ČŠŘŽ",
                        highlighted = mode == OskLayoutMode.CZECH,
                        modifier = Modifier.weight(1.1f),
                        onClick = {
                            mode = if (mode == OskLayoutMode.CZECH) OskLayoutMode.LETTERS else OskLayoutMode.CZECH
                        }
                    )
                    OskKeyButton(
                        label = if (mode == OskLayoutMode.SYMBOLS) "ABC" else "#@/",
                        highlighted = mode == OskLayoutMode.SYMBOLS,
                        modifier = Modifier.weight(1.0f),
                        onClick = {
                            mode = if (mode == OskLayoutMode.SYMBOLS) OskLayoutMode.LETTERS else OskLayoutMode.SYMBOLS
                        }
                    )
                    OskKeyButton(
                        label = "Mezerník",
                        icon = { Icon(Icons.Default.SpaceBar, contentDescription = "Mezerník", tint = Color.White, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(2.0f),
                        onClick = { text += " " }
                    )
                    OskKeyButton(
                        label = "Smazat",
                        icon = { Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Smazat znak", tint = Color.White, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1.1f),
                        onClick = { if (text.isNotEmpty()) text = text.dropLast(1) }
                    )
                    OskKeyButton(
                        label = "Vše",
                        modifier = Modifier.weight(0.95f),
                        onClick = { text = "" }
                    )
                    OskKeyButton(
                        label = request.confirmLabel,
                        isPrimary = true,
                        icon = { Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1.55f).focusRequester(confirmKeyFocus),
                        onClick = { onConfirm(text) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OskKeyButton(
    label: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    isPrimary: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    val bg = when {
        hasFocus && isPrimary -> EstuaryColors.AccentBright
        hasFocus -> EstuaryColors.Accent
        isPrimary -> EstuaryColors.Accent.copy(alpha = 0.85f)
        highlighted -> EstuaryColors.Accent.copy(alpha = 0.35f)
        else -> EstuaryColors.SurfaceElevated
    }
    Box(
        modifier = modifier
            .height(44.dp)
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .clip(shape)
            .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.03f)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (icon != null && label.isNotBlank() && (label == "Smazat" || label == "Mezerník")) {
            icon()
        } else if (icon != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                icon()
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Text(
                text = label,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = if (hasFocus || isPrimary) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}
