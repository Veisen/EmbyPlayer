package cz.sferaplay.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cz.sferaplay.i18n.AppLanguage
import cz.sferaplay.i18n.LocalAppLanguage
import cz.sferaplay.i18n.LocalAppStrings
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

class CustomKeyboardHostState(
    val isTv: Boolean,
    val hasHardwareKeyboard: Boolean
) {
    val autoOpenOnClick: Boolean get() = isTv && !hasHardwareKeyboard

    var activeRequest by mutableStateOf<CustomKeyboardRequest?>(null)
        private set

    private var pendingRestoreRequester: FocusRequester? = null

    val isOpen: Boolean get() = activeRequest != null

    fun open(request: CustomKeyboardRequest) {
        pendingRestoreRequester = null
        activeRequest = request
    }

    fun close(restoreFocus: Boolean = true, overrideFocusRequester: FocusRequester? = null) {
        pendingRestoreRequester = when {
            overrideFocusRequester != null -> overrideFocusRequester
            restoreFocus -> activeRequest?.originFocusRequester
            else -> null
        }
        activeRequest = null
    }

    fun consumePendingRestoreRequester(): FocusRequester? {
        val req = pendingRestoreRequester
        pendingRestoreRequester = null
        return req
    }
}

data class CustomKeyboardRequest(
    val label: String,
    val initialValue: String,
    val placeholder: String = "",
    val isPassword: Boolean = false,
    val confirmLabel: String = "Hotovo",
    val originFocusRequester: FocusRequester? = null,
    val focusAfterConfirm: FocusRequester? = null,
    val onConfirm: (String) -> Unit
)

val LocalCustomKeyboardHost = staticCompositionLocalOf<CustomKeyboardHostState?> { null }

@Composable
fun CustomKeyboardHost(
    hostState: CustomKeyboardHostState,
    content: @Composable () -> Unit
) {
    val activeRequest = hostState.activeRequest

    // Wait until OnScreenKeyboardOverlay leaves composition (and releases its focusProperties.onExit lock)
    // before restoring focus to the originating text field or moving to the next field.
    LaunchedEffect(activeRequest) {
        if (activeRequest == null) {
            val requester = hostState.consumePendingRestoreRequester()
            if (requester != null) {
                withFrameNanos { }
                runCatching { requester.requestFocus() }
            }
        }
    }

    CompositionLocalProvider(LocalCustomKeyboardHost provides hostState) {
        Box(modifier = Modifier.fillMaxSize()) {
            content()

            if (activeRequest != null) {
                Dialog(
                    onDismissRequest = { hostState.close(restoreFocus = true) },
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        dismissOnBackPress = true,
                        dismissOnClickOutside = false
                    )
                ) {
                    OnScreenKeyboardOverlay(
                        request = activeRequest,
                        onConfirm = { finalValue ->
                            activeRequest.onConfirm(finalValue)
                            hostState.close(
                                restoreFocus = true,
                                overrideFocusRequester = activeRequest.focusAfterConfirm
                            )
                        },
                        onDismiss = {
                            hostState.close(restoreFocus = true)
                        }
                    )
                }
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
    focusAfterConfirm: FocusRequester? = null,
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

    DisposableEffect(host, activeRequester) {
        onDispose {
            if (host?.activeRequest?.originFocusRequester === activeRequester) {
                host.close(restoreFocus = false)
            }
        }
    }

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
                focusAfterConfirm = focusAfterConfirm,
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
                    contentDescription = LocalAppStrings.current.keyboard.openKeyboard,
                    tint = if (hasFocus) EstuaryColors.AccentBright else EstuaryColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    } else {
        // Hardware keyboard attached OR non-TV touchscreen/desktop:
        // Never auto-open the on-screen keyboard, allow direct typing,
        // and provide an explicit on-screen keyboard toggle button for touch displays / remote use.
        @Suppress("DEPRECATION")
        val visualTx = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None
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
                                contentDescription = LocalAppStrings.current.keyboard.showTouchKeyboard,
                                tint = EstuaryColors.TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            },
            singleLine = true,
            visualTransformation = visualTx,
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
    val strings = LocalAppStrings.current
    val k = strings.keyboard
    val c = strings.common
    var text by remember(request) { mutableStateOf(request.initialValue) }
    var cursorIndex by remember(request) { mutableIntStateOf(request.initialValue.length) }
    var uppercase by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(OskLayoutMode.LETTERS) }
    var revealPassword by remember { mutableStateOf(false) }
    var previewHasFocus by remember { mutableStateOf(false) }
    var cursorPixelX by remember { mutableIntStateOf(0) }

    val clampedCursor = cursorIndex.coerceIn(0, text.length)
    val textScrollState = rememberScrollState()

    val initialKeyFocus = remember { FocusRequester() }
    val confirmKeyFocus = remember { FocusRequester() }
    val previewFocusRequester = remember { FocusRequester() }
    val closeButtonFocusRequester = remember { FocusRequester() }
    val cursorLeftFocusRequester = remember { FocusRequester() }
    val cursorRightFocusRequester = remember { FocusRequester() }
    var lastKeyFocusRequester by remember(request) { mutableStateOf(initialKeyFocus) }

    val insertAtCursor: (String) -> Unit = { chunk ->
        val pos = cursorIndex.coerceIn(0, text.length)
        text = text.substring(0, pos) + chunk + text.substring(pos)
        cursorIndex = pos + chunk.length
    }
    val deleteBeforeCursor: () -> Unit = {
        val pos = cursorIndex.coerceIn(0, text.length)
        if (pos > 0) {
            text = text.removeRange(pos - 1, pos)
            cursorIndex = pos - 1
        }
    }
    val deleteAfterCursor: () -> Unit = {
        val pos = cursorIndex.coerceIn(0, text.length)
        if (pos < text.length) {
            text = text.removeRange(pos, pos + 1)
        }
    }
    val moveCursor: (Int) -> Unit = { delta ->
        cursorIndex = (cursorIndex.coerceIn(0, text.length) + delta).coerceIn(0, text.length)
    }

    LaunchedEffect(request) {
        delay(35)
        runCatching { initialKeyFocus.requestFocus() }
    }

    LaunchedEffect(cursorPixelX, textScrollState.maxValue) {
        val maxScroll = textScrollState.maxValue
        if (maxScroll <= 0) {
            if (textScrollState.value != 0) textScrollState.scrollTo(0)
            return@LaunchedEffect
        }
        val margin = 48
        val current = textScrollState.value
        val viewportWidth = (textScrollState.viewportSize).takeIf { it > 0 } ?: 400
        when {
            cursorPixelX < current + margin -> {
                textScrollState.scrollTo((cursorPixelX - margin).coerceIn(0, maxScroll))
            }
            cursorPixelX > current + viewportWidth - margin -> {
                textScrollState.scrollTo((cursorPixelX - viewportWidth + margin).coerceIn(0, maxScroll))
            }
        }
    }

    val resolvedLanguage = LocalAppLanguage.current.resolve()
    val rows: List<List<String>> = remember(mode, uppercase, resolvedLanguage) {
        val digitRow = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        when (mode) {
            OskLayoutMode.LETTERS -> listOf(
                digitRow,
                listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                listOf("a", "s", "d", "f", "g", "h", "j", "k", "l", "-"),
                listOf("z", "x", "c", "v", "b", "n", "m", ".", "/", ":")
            ).map { row ->
                if (uppercase) row.map { it.uppercase() } else row
            }

            OskLayoutMode.CZECH -> when (resolvedLanguage) {
                AppLanguage.RU -> listOf(
                    digitRow,
                    listOf("й", "ц", "у", "к", "е", "н", "г", "ш", "щ", "з", "х"),
                    listOf("ф", "ы", "в", "а", "п", "р", "о", "л", "д", "ж", "э"),
                    listOf("я", "ч", "с", "м", "и", "т", "ь", "б", "ю", "ё", "ъ")
                )
                AppLanguage.UK -> listOf(
                    digitRow,
                    listOf("й", "ц", "у", "к", "е", "н", "г", "ш", "щ", "з", "х"),
                    listOf("ф", "і", "в", "а", "п", "р", "о", "л", "д", "ж", "є"),
                    listOf("я", "ч", "с", "м", "и", "т", "ь", "б", "ю", "ї", "ґ")
                )
                else -> listOf(
                    digitRow,
                    listOf("á", "č", "ď", "é", "ě", "í", "ň", "ó", "ř", "š"),
                    listOf("ť", "ú", "ů", "ý", "ž", "ä", "ö", "ü", "ľ", "ĺ"),
                    listOf("ł", "ń", "ś", "ź", "ż", "ñ", "ç", "ß", "à", "è")
                )
            }.map { row ->
                if (uppercase) row.map { it.uppercase() } else row
            }

            OskLayoutMode.SYMBOLS -> listOf(
                digitRow,
                listOf(":", "/", ".", "-", "_", "@", "?", "=", "&", "+"),
                listOf("#", "!", "*", "(", ")", "[", "]", "{", "}", "%"),
                listOf("$", "~", ";", ",", "'", "\"", "\\", "|", "<", ">")
            )
        }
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
                        deleteBeforeCursor()
                        true
                    }
                    Key.Delete -> {
                        deleteAfterCursor()
                        true
                    }
                    Key.MoveHome -> {
                        cursorIndex = 0
                        true
                    }
                    Key.MoveEnd -> {
                        cursorIndex = text.length
                        true
                    }
                    else -> {
                        val cp = ev.utf16CodePoint
                        if (cp >= 32 && cp != 127) {
                            insertAtCursor(cp.toChar().toString())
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
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Keyboard,
                            contentDescription = null,
                            tint = EstuaryColors.AccentBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = request.label.ifBlank { k.textInputDefaultLabel },
                            color = EstuaryColors.AccentBright,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (previewHasFocus) {
                            Text(
                                text = k.cursorHint,
                                color = EstuaryColors.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(36.dp)
                            .focusRequester(closeButtonFocusRequester)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                    runCatching { previewFocusRequester.requestFocus() }.isSuccess
                                } else {
                                    false
                                }
                            }
                            .estuaryFocusBorder(shape = CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = c.close, tint = EstuaryColors.TextSecondary)
                    }
                }

                // Editable text preview row with focusable caret navigation + explicit left/right buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val previewShape = RoundedCornerShape(8.dp)
                    val shownText = if (request.isPassword && !revealPassword) {
                        "•".repeat(text.length)
                    } else {
                        text
                    }
                    val beforeCursor = shownText.substring(0, clampedCursor.coerceAtMost(shownText.length))
                    val afterCursor = shownText.substring(clampedCursor.coerceAtMost(shownText.length))

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(previewFocusRequester)
                            .onFocusChanged { previewHasFocus = it.isFocused || it.hasFocus }
                            .onPreviewKeyEvent { ev ->
                                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (ev.key) {
                                    Key.DirectionLeft -> {
                                        moveCursor(-1)
                                        true
                                    }
                                    Key.DirectionRight -> {
                                        moveCursor(1)
                                        true
                                    }
                                    Key.DirectionDown, Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                        runCatching { lastKeyFocusRequester.requestFocus() }.isSuccess ||
                                            runCatching { initialKeyFocus.requestFocus() }.isSuccess
                                    }
                                    Key.DirectionUp -> {
                                        runCatching { closeButtonFocusRequester.requestFocus() }.isSuccess
                                    }
                                    else -> false
                                }
                            }
                            .clip(previewShape)
                            .border(
                                width = if (previewHasFocus) 2.5.dp else 1.5.dp,
                                color = if (previewHasFocus) Color.White else EstuaryColors.AccentBright,
                                shape = previewShape
                            )
                            .background(
                                if (previewHasFocus) EstuaryColors.Accent.copy(alpha = 0.2f)
                                else EstuaryColors.Background
                            )
                            .clickable {
                                runCatching { previewFocusRequester.requestFocus() }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val annotated = buildAnnotatedString {
                            if (text.isEmpty()) {
                                withStyle(SpanStyle(color = EstuaryColors.AccentBright, fontWeight = FontWeight.ExtraBold)) {
                                    append("|")
                                }
                                if (request.placeholder.isNotEmpty()) {
                                    withStyle(SpanStyle(color = EstuaryColors.TextSecondary.copy(alpha = 0.7f))) {
                                        append(request.placeholder)
                                    }
                                }
                            } else {
                                withStyle(SpanStyle(color = Color.White)) {
                                    append(beforeCursor)
                                }
                                withStyle(
                                    SpanStyle(
                                        color = if (previewHasFocus) Color.White else EstuaryColors.AccentBright,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                ) {
                                    append("|")
                                }
                                withStyle(SpanStyle(color = Color.White)) {
                                    append(afterCursor)
                                }
                            }
                        }
                        Text(
                            text = annotated,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            onTextLayout = { layout ->
                                val caretIdx = if (text.isEmpty()) 0 else beforeCursor.length
                                if (caretIdx in 0..layout.layoutInput.text.length) {
                                    cursorPixelX = layout.getHorizontalPosition(caretIdx, usePrimaryDirection = true).roundToInt()
                                }
                            },
                            modifier = Modifier.horizontalScroll(textScrollState)
                        )
                    }

                    OskCursorButton(
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Posunout kurzor vlevo",
                        enabled = clampedCursor > 0,
                        modifier = Modifier
                            .focusRequester(cursorLeftFocusRequester)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (ev.key) {
                                    Key.DirectionLeft -> runCatching { previewFocusRequester.requestFocus() }.isSuccess
                                    Key.DirectionRight -> runCatching { cursorRightFocusRequester.requestFocus() }.isSuccess
                                    Key.DirectionUp -> runCatching { closeButtonFocusRequester.requestFocus() }.isSuccess
                                    else -> false
                                }
                            },
                        onClick = { moveCursor(-1) }
                    )
                    OskCursorButton(
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Posunout kurzor vpravo",
                        enabled = clampedCursor < text.length,
                        modifier = Modifier
                            .focusRequester(cursorRightFocusRequester)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (ev.key) {
                                    Key.DirectionLeft -> runCatching { cursorLeftFocusRequester.requestFocus() }.isSuccess
                                    Key.DirectionUp -> runCatching { closeButtonFocusRequester.requestFocus() }.isSuccess
                                    else -> false
                                }
                            },
                        onClick = { moveCursor(1) }
                    )

                    if (request.isPassword) {
                        IconButton(
                            onClick = { revealPassword = !revealPassword },
                            modifier = Modifier
                                .size(44.dp)
                                .background(EstuaryColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                .estuaryFocusBorder(shape = RoundedCornerShape(8.dp))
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
                            val keyFocusRequester = if (rowIdx == 1 && colIdx == 0) {
                                initialKeyFocus
                            } else {
                                remember(rowIdx, colIdx, mode) { FocusRequester() }
                            }
                            val mod = Modifier
                                .weight(1f)
                                .focusRequester(keyFocusRequester)
                                .onPreviewKeyEvent { ev ->
                                    if (rowIdx == 0 && ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
                                        val target = when {
                                            colIdx >= rowKeys.size - 1 -> cursorRightFocusRequester
                                            colIdx == rowKeys.size - 2 -> cursorLeftFocusRequester
                                            else -> previewFocusRequester
                                        }
                                        runCatching { target.requestFocus() }.isSuccess
                                    } else {
                                        false
                                    }
                                }
                            OskKeyButton(
                                label = keyLabel,
                                modifier = mod,
                                onFocused = { lastKeyFocusRequester = keyFocusRequester },
                                onClick = { insertAtCursor(keyLabel) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val shiftReq = remember { FocusRequester() }
                    val czReq = remember { FocusRequester() }
                    val symReq = remember { FocusRequester() }
                    val spaceReq = remember { FocusRequester() }
                    val backspaceReq = remember { FocusRequester() }
                    val clearReq = remember { FocusRequester() }

                    OskKeyButton(
                        label = if (uppercase) k.upperCase else k.lowerCase,
                        highlighted = uppercase,
                        modifier = Modifier.weight(1.3f).focusRequester(shiftReq),
                        onFocused = { lastKeyFocusRequester = shiftReq },
                        onClick = { uppercase = !uppercase }
                    )
                    OskKeyButton(
                        label = if (mode == OskLayoutMode.CZECH) "ABC" else k.specialLettersLabel,
                        highlighted = mode == OskLayoutMode.CZECH,
                        modifier = Modifier.weight(1.1f).focusRequester(czReq),
                        onFocused = { lastKeyFocusRequester = czReq },
                        onClick = {
                            mode = if (mode == OskLayoutMode.CZECH) OskLayoutMode.LETTERS else OskLayoutMode.CZECH
                        }
                    )
                    OskKeyButton(
                        label = if (mode == OskLayoutMode.SYMBOLS) "ABC" else "#@/",
                        highlighted = mode == OskLayoutMode.SYMBOLS,
                        modifier = Modifier.weight(1.0f).focusRequester(symReq),
                        onFocused = { lastKeyFocusRequester = symReq },
                        onClick = {
                            mode = if (mode == OskLayoutMode.SYMBOLS) OskLayoutMode.LETTERS else OskLayoutMode.SYMBOLS
                        }
                    )
                    OskKeyButton(
                        label = k.space,
                        icon = { Icon(Icons.Default.SpaceBar, contentDescription = k.space, tint = Color.White, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(2.0f).focusRequester(spaceReq),
                        onFocused = { lastKeyFocusRequester = spaceReq },
                        onClick = { insertAtCursor(" ") }
                    )
                    OskKeyButton(
                        label = k.backspace,
                        icon = { Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = k.backspace, tint = Color.White, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1.1f).focusRequester(backspaceReq),
                        onFocused = { lastKeyFocusRequester = backspaceReq },
                        onClick = deleteBeforeCursor
                    )
                    OskKeyButton(
                        label = k.clearAll,
                        modifier = Modifier.weight(1.4f).focusRequester(clearReq),
                        onFocused = { lastKeyFocusRequester = clearReq },
                        onClick = {
                            text = ""
                            cursorIndex = 0
                        }
                    )
                    OskKeyButton(
                        label = request.confirmLabel,
                        isPrimary = true,
                        icon = { Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1.55f).focusRequester(confirmKeyFocus),
                        onFocused = { lastKeyFocusRequester = confirmKeyFocus },
                        onClick = { onConfirm(text) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OskCursorButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val bg = when {
        hasFocus -> EstuaryColors.Accent
        else -> EstuaryColors.SurfaceElevated
    }
    Box(
        modifier = modifier
            .size(44.dp)
            .onFocusChanged { hasFocus = it.isFocused || it.hasFocus }
            .clip(shape)
            .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.04f)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                hasFocus -> Color.White
                enabled -> EstuaryColors.TextPrimary
                else -> EstuaryColors.TextSecondary.copy(alpha = 0.45f)
            },
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun OskKeyButton(
    label: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    isPrimary: Boolean = false,
    onFocused: () -> Unit = {},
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
            .onFocusChanged {
                val now = it.isFocused || it.hasFocus
                hasFocus = now
                if (now) onFocused()
            }
            .clip(shape)
            .estuaryFocusBorder(shape = shape, scaleOnFocus = 1.03f)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        val k = LocalAppStrings.current.keyboard
        if (icon != null && label.isNotBlank() && (label == k.backspace || label == k.space)) {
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
                fontSize = if (label.length > 7) 12.sp else 15.sp,
                fontWeight = if (hasFocus || isPrimary) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
