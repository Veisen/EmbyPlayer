package cz.sferaplay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import cz.sferaplay.emby.EmbyApiClient
import cz.sferaplay.i18n.LocalAppStrings
import cz.sferaplay.model.EmbyItem
import cz.sferaplay.model.ServerSession

@Composable
fun SearchScreen(
    query: String,
    results: List<EmbyItem>,
    isSearching: Boolean,
    voiceSearchSupported: Boolean,
    isVoiceListening: Boolean,
    voiceStatusMessage: String? = null,
    session: ServerSession,
    apiClient: EmbyApiClient,
    onQueryChange: (String) -> Unit,
    onStartVoiceSearch: () -> Unit,
    onItemClick: (EmbyItem) -> Unit,
    onItemContextMenu: (EmbyItem) -> Unit = {},
    onItemFocus: (EmbyItem) -> Unit,
    onExitLeftToSidebar: () -> Unit = {},
    initialSelectedItemId: String? = null,
    onSelectedItemChanged: (String) -> Unit = {},
    sessionForItem: (EmbyItem) -> ServerSession = { session },
    serverBadgeProvider: (EmbyItem) -> String? = { null },
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    val s = LocalAppStrings.current.search
    val c = LocalAppStrings.current.common
    val focusManager = LocalFocusManager.current
    val searchFieldFocus = remember { FocusRequester() }
    val resultRequesters = remember { mutableMapOf<String, FocusRequester>() }
    var lastSelectedId by remember { mutableStateOf(initialSelectedItemId) }
    var textState by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }

    DisposableEffect(Unit) {
        onRegisterRecoverFocus {
            val req = lastSelectedId?.let { resultRequesters[it] }
            (req != null && runCatching { req.requestFocus() }.isSuccess) ||
                runCatching { searchFieldFocus.requestFocus() }.isSuccess
        }
        onDispose { onRegisterRecoverFocus(null) }
    }

    LaunchedEffect(query) {
        if (textState.text != query) {
            textState = TextFieldValue(query, TextRange(query.length))
        }
    }

    LaunchedEffect(Unit) {
        if (query.isBlank()) {
            runCatching { searchFieldFocus.requestFocus() }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EstuaryTextInput(
                value = query,
                onValueChange = { newVal ->
                    if (newVal != query) {
                        onQueryChange(newVal)
                    }
                },
                label = s.inputLabel,
                placeholder = s.inputPlaceholder,
                confirmLabel = c.search,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EstuaryColors.AccentBright) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onQueryChange(query) }),
                focusRequester = searchFieldFocus,
                onSubmitFromKeyboard = { onQueryChange(it) },
                onDirectionRight = { focusManager.moveFocus(FocusDirection.Right) },
                onDirectionLeft = {
                    if (!focusManager.moveFocus(FocusDirection.Left)) {
                        onExitLeftToSidebar()
                    }
                    true
                },
                modifier = Modifier.weight(1f)
            )

            if (voiceSearchSupported) {
                EstuaryActionButton(
                    text = if (isVoiceListening) s.listening else s.voiceButton,
                    isPrimary = true,
                    onClick = onStartVoiceSearch,
                    leadingIcon = {
                        if (isVoiceListening) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Default.Mic, contentDescription = s.voiceContentDesc)
                        }
                    }
                )
            }
        }

        if (!voiceStatusMessage.isNullOrBlank()) {
            Text(
                text = voiceStatusMessage,
                color = EstuaryColors.AccentBright,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }

        if (isSearching) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = EstuaryColors.AccentBright)
            }
        } else if (query.trim().length < 2) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (voiceSearchSupported) s.hintWithVoice else s.hintWithoutVoice,
                    color = EstuaryColors.TextSecondary
                )
            }
        } else if (results.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(s.noResults(query), color = EstuaryColors.TextSecondary)
            }
        } else {
            val resultsGridState = rememberLazyGridState()
            var didRestoreSearchFocus by remember { mutableStateOf(false) }
            LaunchedEffect(results, initialSelectedItemId) {
                if (didRestoreSearchFocus || results.isEmpty()) return@LaunchedEffect
                val targetId = initialSelectedItemId ?: return@LaunchedEffect
                val idx = results.indexOfFirst { it.id == targetId }
                if (idx < 0) return@LaunchedEffect
                didRestoreSearchFocus = true
                resultsGridState.scrollToItem(idx)
                repeat(12) {
                    withFrameNanos { }
                    val req = resultRequesters[targetId]
                    if (req != null && runCatching { req.requestFocus() }.isSuccess) return@LaunchedEffect
                    delay(20.milliseconds)
                }
            }
            LazyVerticalGrid(
                state = resultsGridState,
                columns = GridCells.Adaptive(minSize = 210.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize().mouseVerticalScroll(resultsGridState)
            ) {
                itemsIndexed(results, key = { _, it -> it.id }) { _, item ->
                    val cardReq = remember(item.id) { FocusRequester() }
                    DisposableEffect(item.id, cardReq) {
                        resultRequesters[item.id] = cardReq
                        onDispose { if (resultRequesters[item.id] === cardReq) resultRequesters.remove(item.id) }
                    }
                    val itemSession = sessionForItem(item)
                    val serverBadge = serverBadgeProvider(item)
                    Box {
                        KodiHomeTile(
                            item = item,
                            imageUrl = apiClient.thumbOrPrimaryUrl(itemSession, item, maxWidth = 520),
                            tileWidth = 220.dp,
                            onClick = {
                                lastSelectedId = item.id
                                onSelectedItemChanged(item.id)
                                onItemClick(item)
                            },
                            onContextMenu = {
                                lastSelectedId = item.id
                                onSelectedItemChanged(item.id)
                                onItemContextMenu(item)
                            },
                            onFocus = { onItemFocus(item) },
                            modifier = Modifier.focusRequester(cardReq)
                        )
                        if (!serverBadge.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                            ) {
                                EstuaryBadge(
                                    text = serverBadge,
                                    containerColor = EstuaryColors.SurfaceElevated.copy(alpha = 0.88f),
                                    contentColor = EstuaryColors.AccentBright
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
