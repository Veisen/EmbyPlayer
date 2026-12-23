package cz.embyplayer.ui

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
import cz.embyplayer.emby.EmbyApiClient
import cz.embyplayer.model.EmbyItem
import cz.embyplayer.model.ServerSession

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
    onRegisterRecoverFocus: ((() -> Boolean)?) -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    val searchFieldFocus = remember { FocusRequester() }
    var textState by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }

    DisposableEffect(Unit) {
        onRegisterRecoverFocus { runCatching { searchFieldFocus.requestFocus() }.isSuccess }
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
                label = "Hledat filmy, seriály, epizody nebo hudbu…",
                placeholder = "Zadej název...",
                confirmLabel = "Hledat",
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
                    text = if (isVoiceListening) "Poslouchám..." else "Hlasem",
                    isPrimary = true,
                    onClick = onStartVoiceSearch,
                    leadingIcon = {
                        if (isVoiceListening) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Default.Mic, contentDescription = "Hlasové vyhledávání")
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
                    text = if (voiceSearchSupported) {
                        "Zadej alespoň 2 znaky nebo stiskni tlačítko „Hlasem“."
                    } else {
                        "Zadej alespoň 2 znaky pro vyhledávání na Emby serveru."
                    },
                    color = EstuaryColors.TextSecondary
                )
            }
        } else if (results.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Nic nenalezeno pro „$query“.", color = EstuaryColors.TextSecondary)
            }
        } else {
            val resultsGridState = rememberLazyGridState()
            LazyVerticalGrid(
                state = resultsGridState,
                columns = GridCells.Adaptive(minSize = 210.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize().mouseVerticalScroll(resultsGridState)
            ) {
                itemsIndexed(results, key = { _, it -> it.id }) { _, item ->
                    KodiHomeTile(
                        item = item,
                        imageUrl = apiClient.thumbOrPrimaryUrl(session, item, maxWidth = 520),
                        tileWidth = 220.dp,
                        onClick = { onItemClick(item) },
                        onContextMenu = { onItemContextMenu(item) },
                        onFocus = { onItemFocus(item) }
                    )
                }
            }
        }
    }
}
