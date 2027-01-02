package com.cinemahub.tv.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.ChannelFailureStat
import com.cinemahub.tv.data.ChannelStatus
import com.cinemahub.tv.data.DeletedPlaylistEntry
import com.cinemahub.tv.data.EpgProgram
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.data.IptvPlaylist
import com.cinemahub.tv.data.PlaylistScope
import com.cinemahub.tv.data.ScanProgress
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaSurface
import com.cinemahub.tv.ui.theme.CinemaText

@Composable
internal fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    singleLine: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    focusRequester: FocusRequester = remember { FocusRequester() },
    accent: Color = CinemaRed,
    requireClickToActivate: Boolean = true,
    onImeAction: (() -> Unit)? = null
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val editFocusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var isEditing by remember { mutableStateOf(!requireClickToActivate) }
    var sawEditFocus by remember { mutableStateOf(false) }
    var restoreFocusOnExit by remember { mutableStateOf(false) }

    LaunchedEffect(isEditing) {
        if (!requireClickToActivate) return@LaunchedEffect
        if (isEditing) {
            sawEditFocus = false
            kotlinx.coroutines.delay(30)
            runCatching { editFocusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
            if (restoreFocusOnExit) {
                restoreFocusOnExit = false
                kotlinx.coroutines.delay(30)
                runCatching { focusRequester.requestFocus() }
            }
        }
    }

    val activeHighlight = focused || isEditing
    val scale by animateFloatAsState(
        targetValue = if (activeHighlight) 1.015f else 1f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "field_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (isEditing) Color(0xFF282834) else if (focused) Color(0xFF22222D) else Color(0xFF101016),
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "field_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isEditing -> Color.White
            focused -> Color(0xFFF1F1F1)
            else -> Color.White.copy(alpha = 0.20f)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "field_border"
    )
    val haloColor by animateColorAsState(
        targetValue = if (isEditing) accent.copy(alpha = 0.42f) else if (focused) Color.White.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "field_halo"
    )

    if (requireClickToActivate && !isEditing) {
        // Inactive focusable display box: moving D-pad focus here highlights it without opening the keyboard
        val displayText = when {
            value.isEmpty() -> placeholder
            password -> "•".repeat(value.length)
            else -> value
        }
        Box(
            modifier = modifier
                .zIndex(if (focused) 3f else 0f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .clickable { isEditing = true }
                .clip(RoundedCornerShape(10.dp))
                .background(haloColor)
                .padding(2.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(bgColor)
                .border(
                    width = if (focused) 2.dp else 1.2.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = displayText,
                color = if (value.isEmpty()) {
                    if (focused) Color(0xFFE4E4EE) else Color(0xFF8C8C9A)
                } else {
                    if (focused) Color.White else CinemaText
                },
                fontSize = 13.5.sp,
                fontWeight = if (focused) FontWeight.Medium else FontWeight.Normal,
                maxLines = if (singleLine) 1 else 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        // Active input field: mounted only after the user explicitly clicks / presses OK
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 5,
            textStyle = TextStyle(
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            cursorBrush = SolidColor(Color.White),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(imeAction = if (singleLine) imeAction else ImeAction.Default),
            keyboardActions = KeyboardActions(
                onSearch = {
                    keyboardController?.hide()
                    if (requireClickToActivate) {
                        restoreFocusOnExit = true
                        isEditing = false
                    }
                    onImeAction?.invoke()
                },
                onDone = {
                    keyboardController?.hide()
                    if (requireClickToActivate) {
                        restoreFocusOnExit = true
                        isEditing = false
                    }
                    onImeAction?.invoke()
                }
            ),
            modifier = modifier
                .zIndex(3f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .focusRequester(if (requireClickToActivate) editFocusRequester else focusRequester)
                .onFocusChanged { state ->
                    focused = state.isFocused
                    if (requireClickToActivate) {
                        if (state.isFocused) {
                            sawEditFocus = true
                        } else if (sawEditFocus) {
                            keyboardController?.hide()
                            isEditing = false
                        }
                    }
                }
                .onPreviewKeyEvent { keyEvent ->
                    val native = keyEvent.nativeKeyEvent
                    if (requireClickToActivate && native.action == KeyEvent.ACTION_DOWN) {
                        if (native.keyCode == KeyEvent.KEYCODE_BACK) {
                            keyboardController?.hide()
                            restoreFocusOnExit = true
                            isEditing = false
                            return@onPreviewKeyEvent true
                        }
                        if (native.keyCode == KeyEvent.KEYCODE_DPAD_UP || native.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                            keyboardController?.hide()
                            restoreFocusOnExit = false
                            isEditing = false
                            return@onPreviewKeyEvent false
                        }
                        if (native.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || native.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                            return@onPreviewKeyEvent false
                        }
                    }
                    false
                },
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(haloColor)
                        .padding(2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bgColor)
                        .border(
                            width = 2.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = Color(0xFFD6D6E2),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    innerTextField()
                }
            }
        )
    }
}

@Composable
fun PlaylistsIptvScreen(
    scope: PlaylistScope,
    playlists: List<IptvPlaylist>,
    deletedPlaylists: List<DeletedPlaylistEntry> = emptyList(),
    channels: List<IptvChannel>,
    hiddenChannels: List<IptvChannel> = emptyList(),
    channelFailureStats: Map<String, ChannelFailureStat> = emptyMap(),
    favoriteIds: Set<String>,
    scanProgress: ScanProgress,
    untestedEnabledCount: Int = 0,
    enabledTotalCount: Int = 0,
    entryFocusTick: Int = 0,
    onAddUrl: (name: String, url: String, epgUrl: String) -> Unit,
    onPickFile: () -> Unit,
    onUpdatePlaylist: (id: String, name: String, url: String, epgUrl: String) -> Unit,
    onTogglePlaylistEnabled: (id: String, enabled: Boolean) -> Unit,
    onDeletePlaylist: (id: String) -> Unit,
    onRestoreDeletedPlaylist: (id: String) -> Unit = {},
    onPermanentlyDeletePlaylist: (id: String) -> Unit = {},
    onScanAll: () -> Unit,
    onContinueNext500: () -> Unit = onScanAll,
    onScanAllRemaining: () -> Unit = onScanAll,
    onScanOne: (String) -> Unit,
    onCancelScan: () -> Unit,
    onRetestChannel: (IptvChannel) -> Unit,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onHideChannel: (String) -> Unit = {},
    onUnhideChannel: (String) -> Unit = {},
    onResetFailureStat: (String) -> Unit = {},
    profileLabel: String = "Profile 2",
    embeddedInProfile: Boolean = false,
    onLockSidebarFocus: (Boolean) -> Unit = {}
) {
    val isInc = scope == PlaylistScope.INCOGNITO
    val accent = if (isInc) IncognitoAccent else CinemaRed

    var activeTopTab by remember { mutableStateOf("channels") } // "channels" (default) | "playlists"
    var showAddForm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf("") }
    var newEpg by remember { mutableStateOf("") }

    var editingId by remember { mutableStateOf<String?>(null) }
    var editName by remember { mutableStateOf("") }
    var editUrl by remember { mutableStateOf("") }
    var editEpg by remember { mutableStateOf("") }

    var statusFilter by remember { mutableStateOf("all") } // "all", "working", "offline", "hidden", "failures"
    var selectedSubCategory by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }

    val nonWorkingChannels = remember(channels) { channels.filter { it.status != ChannelStatus.WORKING } }
    val workingChannels = remember(channels) { channels.filter { it.status == ChannelStatus.WORKING } }
    val hiddenIdSet = remember(hiddenChannels) { hiddenChannels.map { it.id }.toSet() }
    val recentFailureChannels = remember(workingChannels, channelFailureStats) {
        workingChannels
            .filter { (channelFailureStats[it.id]?.count ?: 0) >= 2 }
            .sortedWith(
                compareByDescending<IptvChannel> { channelFailureStats[it.id]?.count ?: 0 }
                    .thenByDescending { channelFailureStats[it.id]?.lastFailedAt ?: 0L }
            )
    }
    val allCombinedChannels = remember(channels, hiddenChannels) {
        val seen = LinkedHashMap<String, IptvChannel>(channels.size + hiddenChannels.size)
        for (c in channels) seen[c.id] = c
        for (c in hiddenChannels) seen.putIfAbsent(c.id, c)
        seen.values.toList()
    }

    val subTabChannels = remember(statusFilter, allCombinedChannels, workingChannels, nonWorkingChannels, hiddenChannels, recentFailureChannels) {
        when (statusFilter) {
            "working" -> workingChannels
            "offline" -> nonWorkingChannels
            "hidden" -> hiddenChannels
            "failures" -> recentFailureChannels
            else -> allCombinedChannels
        }
    }

    val subTabCategories = remember(subTabChannels) {
        val counts = LinkedHashMap<String, Int>()
        for (ch in subTabChannels) {
            val cat = ch.category.trim().ifBlank { "Other" }
            counts[cat] = (counts[cat] ?: 0) + 1
        }
        counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
            .map { it.key to it.value }
    }

    val effectiveSubCategory = if (selectedSubCategory == "All" || subTabCategories.any { it.first == selectedSubCategory }) {
        selectedSubCategory
    } else {
        "All"
    }

    val trimmedQuery = searchQuery.trim().lowercase()
    val shownChannels = remember(subTabChannels, effectiveSubCategory, trimmedQuery, allCombinedChannels) {
        val base = if (trimmedQuery.isNotEmpty()) {
            allCombinedChannels.filter {
                it.name.lowercase().contains(trimmedQuery) ||
                    it.category.lowercase().contains(trimmedQuery) ||
                    it.playlistName.lowercase().contains(trimmedQuery) ||
                    (it.statusReason?.lowercase()?.contains(trimmedQuery) == true)
            }
        } else {
            subTabChannels
        }
        if (trimmedQuery.isNotEmpty() || effectiveSubCategory == "All") base
        else base.filter { it.category.trim().ifBlank { "Other" } == effectiveSubCategory }
    }

    val topChannelsTabFocus = remember { FocusRequester() }
    val addLinkFocus = remember { FocusRequester() }
    val scanPrimaryFocus = remember { FocusRequester() }
    val stopScanFocus = remember { FocusRequester() }
    val searchFieldFocus = remember { FocusRequester() }
    val hiddenTabFocus = remember { FocusRequester() }
    val nonWorkingTabFocus = remember { FocusRequester() }
    val failuresTabFocus = remember { FocusRequester() }
    val editBtnRequesters = remember { HashMap<String, FocusRequester>() }
    val restoreBtnRequesters = remember { HashMap<String, FocusRequester>() }
    val retestBtnRequesters = remember { HashMap<String, FocusRequester>() }
    var pendingFocusRequester by remember { mutableStateOf<FocusRequester?>(null) }
    var focusTick by remember { mutableStateOf(0) }
    var wasScanning by remember { mutableStateOf(scanProgress.active) }
    var scanActionInitiated by remember { mutableStateOf(false) }
    var scanStopFocused by remember { mutableStateOf(false) }

    fun requestSoon(target: FocusRequester?) {
        val chosen = target ?: topChannelsTabFocus
        runCatching { chosen.requestFocus() }
        pendingFocusRequester = chosen
        focusTick++
    }

    LaunchedEffect(entryFocusTick) {
        if (entryFocusTick > 0) {
            androidx.compose.runtime.withFrameNanos { }
            runCatching { topChannelsTabFocus.requestFocus() }
        }
    }

    LaunchedEffect(focusTick) {
        if (focusTick == 0) return@LaunchedEffect
        val target = pendingFocusRequester
        pendingFocusRequester = null
        kotlinx.coroutines.delay(32)
        if (target != null) {
            val ok = runCatching { target.requestFocus() }.isSuccess
            if (!ok) runCatching { topChannelsTabFocus.requestFocus() }
        } else {
            runCatching { topChannelsTabFocus.requestFocus() }
        }
    }

    LaunchedEffect(scanProgress.active) {
        if (!wasScanning && scanProgress.active && scanActionInitiated) {
            scanActionInitiated = false
            onLockSidebarFocus(true)
            androidx.compose.runtime.withFrameNanos { }
            kotlinx.coroutines.delay(24)
            runCatching { stopScanFocus.requestFocus() }
            kotlinx.coroutines.delay(140)
            onLockSidebarFocus(false)
        } else if (wasScanning && !scanProgress.active && (scanStopFocused || scanActionInitiated)) {
            scanStopFocused = false
            scanActionInitiated = false
            onLockSidebarFocus(true)
            androidx.compose.runtime.withFrameNanos { }
            kotlinx.coroutines.delay(24)
            val ok = runCatching { scanPrimaryFocus.requestFocus() }.isSuccess
            if (!ok) runCatching { addLinkFocus.requestFocus() }
            kotlinx.coroutines.delay(180)
            onLockSidebarFocus(false)
        }
        wasScanning = scanProgress.active
        if (!scanProgress.active) {
            scanStopFocused = false
            scanActionInitiated = false
        }
    }

    val hasEnabledPlaylists = playlists.any { it.enabled }
    val scannedEnabledCount = (enabledTotalCount - untestedEnabledCount).coerceAtLeast(0)
    val dynamicBatchCount = if (enabledTotalCount > 0) minOf(500, enabledTotalCount) else 0
    val scanBatchLabel = if (dynamicBatchCount > 0) "Scan $dynamicBatchCount" else "Scan All"
    val rescanBatchLabel = if (dynamicBatchCount > 0) "Rescan $dynamicBatchCount" else "Rescan All"
    val nowMs = System.currentTimeMillis()
    val panelBg = if (isInc) Color(0xFF101018) else Color(0xFF111116)
    val panelBorder = Color.White.copy(alpha = 0.12f)
    val subPanelBg = if (isInc) Color(0xFF090912) else Color(0xFF0B0B10)
    val subPanelBorder = Color.White.copy(alpha = 0.10f)
    val tier1Accent = if (isInc) IncognitoAccent else CinemaRed

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 24.dp,
            end = 28.dp,
            top = if (embeddedInProfile) 8.dp else 18.dp,
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        // Header + Tier 1 Connected Open-Bottom Tabs (All Channels default | Playlists)
        item(key = "header_and_top_tabs") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isInc) "$profileLabel Playlists" else "Playlists & Channels",
                        color = CinemaText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isInc) {
                            "M3U links & channels here stay isolated inside $profileLabel."
                        } else {
                            "Browse channels by status & category, review frequent failures, or manage playlists."
                        },
                        color = CinemaMuted,
                        fontSize = 12.sp
                    )
                }

                // Connected Tab Strip overlapping the panel's top hairline border
                Box(modifier = Modifier.fillMaxWidth()) {
                    Spacer(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(14.dp)
                            .drawBehind {
                                val strokePx = 1.dp.toPx()
                                drawRect(color = panelBg)
                                drawLine(
                                    color = panelBorder,
                                    start = Offset(0f, strokePx / 2f),
                                    end = Offset(size.width, strokePx / 2f),
                                    strokeWidth = strokePx
                                )
                                drawLine(
                                    color = panelBorder,
                                    start = Offset(strokePx / 2f, 0f),
                                    end = Offset(strokePx / 2f, size.height),
                                    strokeWidth = strokePx
                                )
                                drawLine(
                                    color = panelBorder,
                                    start = Offset(size.width - strokePx / 2f, 0f),
                                    end = Offset(size.width - strokePx / 2f, size.height),
                                    strokeWidth = strokePx
                                )
                            }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 13.dp)
                            .zIndex(2f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        PlaylistUnderlineTab(
                            label = "All Channels",
                            countText = "${allCombinedChannels.size}",
                            selected = activeTopTab == "channels",
                            accent = tier1Accent,
                            panelBg = panelBg,
                            borderColor = panelBorder,
                            modifier = Modifier.focusRequester(topChannelsTabFocus),
                            onClick = { activeTopTab = "channels" }
                        )
                        PlaylistUnderlineTab(
                            label = "Playlists",
                            countText = if (deletedPlaylists.isNotEmpty()) {
                                "${playlists.size} · ${deletedPlaylists.size} deleted"
                            } else {
                                "${playlists.size}"
                            },
                            selected = activeTopTab == "playlists",
                            accent = tier1Accent,
                            panelBg = panelBg,
                            borderColor = panelBorder,
                            onClick = { activeTopTab = "playlists" }
                        )
                    }
                }
            }
        }

        if (activeTopTab == "playlists") {
            // Action Toolbar right below the top tabs INSIDE the Playlists panel
            item(key = "playlists_toolbar") {
                Box(modifier = Modifier.outerPanelRow(panelBg, panelBorder, bottomPadding = 12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvActionButton(
                                label = "Add Link",
                                primary = true,
                                accent = accent,
                                onClick = { showAddForm = !showAddForm },
                                modifier = Modifier.focusRequester(addLinkFocus)
                            )
                            TvActionButton(label = "Import Files", onClick = onPickFile)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.08f))
                        )
                    }
                }
            }

            // Dynamic batch scan bar inside Playlists tab
            if (hasEnabledPlaylists || scanProgress.active) {
                item(key = "scan_bar") {
                    Box(modifier = Modifier.outerPanelRow(panelBg, panelBorder, bottomPadding = 10.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isInc) IncognitoSurface else CinemaSurface)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = when {
                                        scanProgress.active -> scanProgress.label
                                        untestedEnabledCount > 0 -> "Scanned $scannedEnabledCount of $enabledTotalCount channels · $untestedEnabledCount remaining"
                                        enabledTotalCount > 0 -> "All $enabledTotalCount enabled channels checked · ${workingChannels.size} working"
                                        else -> "Ready to scan playlists"
                                    },
                                    color = CinemaText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        scanProgress.active -> "Checked ${scanProgress.checked} / ${scanProgress.total} in current batch (${scanProgress.workingFound} live)"
                                        untestedEnabledCount > 500 -> "Continue with the next 500 unscanned channels or scan all $untestedEnabledCount remaining."
                                        untestedEnabledCount > 0 -> "Scan the remaining $untestedEnabledCount unscanned channels now."
                                        enabledTotalCount > 500 -> "Checks up to 500 channels first, or Scan All checks all $enabledTotalCount channels."
                                        enabledTotalCount > 0 -> "Reloads playlists and checks all $enabledTotalCount enabled channels."
                                        else -> "Add an M3U link or import a local file to begin scanning."
                                    },
                                    color = CinemaMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (scanProgress.active) {
                                    TvActionButton(
                                        label = "Stop Scan",
                                        primary = true,
                                        accent = accent,
                                        onClick = {
                                            scanStopFocused = true
                                            onLockSidebarFocus(true)
                                            onCancelScan()
                                        },
                                        modifier = Modifier
                                            .focusRequester(stopScanFocus)
                                            .onFocusChanged { if (it.hasFocus) scanStopFocused = true }
                                    )
                                } else if (untestedEnabledCount > 0) {
                                    val nextBatch = minOf(500, untestedEnabledCount)
                                    TvActionButton(
                                        label = "Continue Next $nextBatch",
                                        primary = true,
                                        accent = accent,
                                        onClick = {
                                            scanActionInitiated = true
                                            onContinueNext500()
                                        },
                                        modifier = Modifier.focusRequester(scanPrimaryFocus)
                                    )
                                    if (untestedEnabledCount > 500) {
                                        TvActionButton(
                                            label = "Scan All ($untestedEnabledCount)",
                                            onClick = {
                                                scanActionInitiated = true
                                                onScanAllRemaining()
                                            }
                                        )
                                    }
                                    TvActionButton(
                                        label = rescanBatchLabel,
                                        onClick = {
                                            scanActionInitiated = true
                                            onScanAll()
                                        }
                                    )
                                } else {
                                    TvActionButton(
                                        label = scanBatchLabel,
                                        primary = true,
                                        accent = accent,
                                        onClick = {
                                            scanActionInitiated = true
                                            onScanAll()
                                        },
                                        modifier = Modifier.focusRequester(scanPrimaryFocus)
                                    )
                                    if (enabledTotalCount > 500) {
                                        TvActionButton(
                                            label = "Scan All ($enabledTotalCount)",
                                            onClick = {
                                                scanActionInitiated = true
                                                onScanAllRemaining()
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (scanProgress.active) {
                            val pct = if (scanProgress.total > 0) {
                                (scanProgress.checked.toFloat() / scanProgress.total.toFloat()).coerceIn(0.03f, 1f)
                            } else {
                                0.08f
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(if (pct.isFinite()) pct.coerceIn(0f, 1f) else 0.08f)
                                        .background(accent)
                                )
                            }
                        }
                    }
                    }
                }
            }

            if (showAddForm) {
                item(key = "add_form") {
                    val detectedLinks = remember(newUrl, newName) {
                        CatalogData.extractPlaylistLinks(newUrl, newName)
                    }
                    Box(modifier = Modifier.outerPanelRow(panelBg, panelBorder, bottomPadding = 10.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isInc) IncognitoSurface else CinemaSurface)
                                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Add M3U Playlist Links",
                                color = CinemaText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (newUrl.isNotBlank()) {
                                Text(
                                    text = if (detectedLinks.isNotEmpty()) {
                                        "Detected ${detectedLinks.size} link${if (detectedLinks.size == 1) "" else "s"}"
                                    } else {
                                        "No valid http/https links detected yet"
                                    },
                                    color = if (detectedLinks.isNotEmpty()) Color(0xFF6EE7B7) else Color(0xFFFCD34D),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvTextField(value = newName, onValueChange = { newName = it }, placeholder = "Playlist name (optional)", modifier = Modifier.weight(1f))
                            TvTextField(value = newEpg, onValueChange = { newEpg = it }, placeholder = "EPG XML URL (optional)", modifier = Modifier.weight(1f))
                        }
                        TvTextField(
                            value = newUrl,
                            onValueChange = { newUrl = it },
                            placeholder = "Paste 1 or more M3U links (one per line or separated by spaces)",
                            singleLine = false
                        )
                        Text(
                            text = "Paste multiple http:// or https:// links at once — scans up to 500 channels per batch automatically.",
                            color = CinemaMuted,
                            fontSize = 11.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TvActionButton(
                                label = if (detectedLinks.size > 1) "Save & Scan (${detectedLinks.size})" else "Save & Scan",
                                primary = true,
                                accent = accent,
                                onClick = {
                                    if (detectedLinks.isNotEmpty()) {
                                        scanActionInitiated = true
                                        onAddUrl(newName.trim(), newUrl, newEpg.trim())
                                        newName = ""
                                        newUrl = ""
                                        newEpg = ""
                                        showAddForm = false
                                        requestSoon(addLinkFocus)
                                    }
                                }
                            )
                            TvActionButton(
                                label = "Cancel",
                                onClick = {
                                    showAddForm = false
                                    requestSoon(addLinkFocus)
                                }
                            )
                        }
                    }
                    }
                }
            }

            if (playlists.isEmpty()) {
                item(key = "no_playlists") {
                    Box(modifier = Modifier.outerPanelRow(panelBg, panelBorder, bottomPadding = 10.dp)) {
                        EmptyNoticeCard(
                            title = "No active playlists",
                            message = "Add an M3U link, import a local .m3u / .m3u8 file, or restore a playlist from Recently Deleted below."
                        )
                    }
                }
            } else {
                items(playlists, key = { "pl_${it.id}" }) { pl ->
                    val isEditing = editingId == pl.id
                    val plUntested = (pl.channelCount - pl.workingCount - pl.offlineCount - pl.restrictedCount).coerceAtLeast(0)
                    val plScanLabel = when {
                        pl.channelCount <= 0 -> "Scan"
                        pl.channelCount <= 500 -> "Scan ${pl.channelCount}"
                        else -> "Scan 500"
                    }
                    Box(modifier = Modifier.outerPanelRow(panelBg, panelBorder, bottomPadding = 10.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isInc) IncognitoSurface else CinemaSurface)
                                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                        if (isEditing) {
                            TvTextField(value = editName, onValueChange = { editName = it }, placeholder = "Playlist name")
                            if (pl.sourceType == "url") {
                                TvTextField(value = editUrl, onValueChange = { editUrl = it }, placeholder = "M3U URL")
                            }
                            TvTextField(value = editEpg, onValueChange = { editEpg = it }, placeholder = "EPG URL (optional)")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvActionButton(
                                    label = "Save",
                                    primary = true,
                                    accent = accent,
                                    onClick = {
                                        onUpdatePlaylist(pl.id, editName, editUrl, editEpg)
                                        editingId = null
                                        requestSoon(editBtnRequesters[pl.id] ?: addLinkFocus)
                                    }
                                )
                                TvActionButton(
                                    label = "Cancel",
                                    onClick = {
                                        editingId = null
                                        requestSoon(editBtnRequesters[pl.id] ?: addLinkFocus)
                                    }
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "${pl.name} · ${if (pl.sourceType == "file") "File" else "URL"}" +
                                            if (!pl.enabled) " · Disabled" else "",
                                        color = CinemaText,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = pl.fileName ?: pl.url,
                                        color = CinemaMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append("${pl.workingCount} working · ${pl.offlineCount} offline")
                                            if (plUntested > 0) append(" · $plUntested unscanned")
                                            append(" · ${pl.channelCount} total")
                                            if (pl.epgUrl != null || pl.detectedEpgUrls.isNotEmpty()) append(" · EPG linked")
                                        },
                                        color = Color(0xFFC8C8D2),
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                    if (pl.lastError != null) {
                                        Text(text = pl.lastError, color = Color(0xFFFCA5A5), fontSize = 11.sp)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TvActionButton(
                                        label = if (pl.enabled) "On" else "Off",
                                        onClick = { onTogglePlaylistEnabled(pl.id, !pl.enabled) }
                                    )
                                    if (pl.sourceType == "url") {
                                        TvActionButton(
                                            label = plScanLabel,
                                            onClick = {
                                                scanActionInitiated = true
                                                onScanOne(pl.id)
                                            }
                                        )
                                    }
                                    TvActionButton(
                                        label = "Edit",
                                        onClick = {
                                            editingId = pl.id
                                            editName = pl.name
                                            editUrl = pl.url
                                            editEpg = pl.epgUrl ?: ""
                                        },
                                        modifier = Modifier.focusRequester(editBtnRequesters.getOrPut(pl.id) { FocusRequester() })
                                    )
                                    TvActionButton(
                                        label = "Delete",
                                        onClick = {
                                            val idx = playlists.indexOfFirst { it.id == pl.id }
                                            val neighbor = playlists.getOrNull(idx + 1) ?: playlists.getOrNull(idx - 1)
                                            onDeletePlaylist(pl.id)
                                            requestSoon(neighbor?.let { editBtnRequesters[it.id] } ?: addLinkFocus)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }

            // 7-day Recently Deleted undo bin
            if (deletedPlaylists.isNotEmpty()) {
                item(key = "deleted_header") {
                    Box(modifier = Modifier.outerPanelRow(panelBg, panelBorder, topPadding = 8.dp, bottomPadding = 8.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Recently Deleted (${deletedPlaylists.size})",
                                color = CinemaText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Kept inactive for ${CatalogData.DELETED_PLAYLIST_RETENTION_DAYS} days before automatic removal. Restore or delete permanently.",
                                color = CinemaMuted,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
                items(deletedPlaylists, key = { "del_${it.playlist.id}" }) { entry ->
                    val pl = entry.playlist
                    val remainingMs = (entry.deletedAt + CatalogData.DELETED_PLAYLIST_RETENTION_MS - nowMs).coerceAtLeast(0L)
                    val daysLeft = kotlin.math.ceil(remainingMs.toDouble() / 86_400_000.0).toInt().coerceAtLeast(0)
                    Box(modifier = Modifier.outerPanelRow(panelBg, panelBorder, bottomPadding = 10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1A1416))
                                .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = pl.name,
                                    color = CinemaText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Text(
                                    text = if (daysLeft <= 0) "Expires today" else "$daysLeft day${if (daysLeft == 1) "" else "s"} left",
                                    color = Color(0xFFFCD34D),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "${entry.channels.size} channel${if (entry.channels.size == 1) "" else "s"} · ${pl.fileName ?: pl.url}",
                                color = CinemaMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TvActionButton(
                                label = "Restore",
                                primary = true,
                                accent = Color(0xFF10B981),
                                compact = true,
                                onClick = { onRestoreDeletedPlaylist(pl.id) }
                            )
                            TvActionButton(
                                label = "Delete Permanently",
                                compact = true,
                                onClick = { onPermanentlyDeletePlaylist(pl.id) }
                            )
                        }
                    }
                    }
                }
            }
        } else {
            // TAB 1: ALL CHANNELS (5 connected status sub-tabs opening into Category + Channel List)
            item(key = "channels_controls") {
                Box(modifier = Modifier.outerPanelRow(panelBg, panelBorder, bottomPadding = 0.dp)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = "Search all channels (working, offline, hidden, failures)...",
                                imeAction = ImeAction.Search,
                                focusRequester = searchFieldFocus,
                                modifier = Modifier.weight(1f)
                            )
                            if (searchQuery.isNotEmpty()) {
                                TvActionButton(
                                    label = "Clear",
                                    onClick = {
                                        searchQuery = ""
                                        requestSoon(searchFieldFocus)
                                    }
                                )
                            }
                        }

                        if (trimmedQuery.isNotEmpty()) {
                            Text(
                                text = "Searching all channels · ${shownChannels.size} found",
                                color = CinemaMuted,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }

                        // Tier 2: Connected Open-Border Status Sub-Tabs
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Spacer(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .drawBehind {
                                        val strokePx = 1.dp.toPx()
                                        drawRect(color = subPanelBg)
                                        drawLine(
                                            color = subPanelBorder,
                                            start = Offset(0f, strokePx / 2f),
                                            end = Offset(size.width, strokePx / 2f),
                                            strokeWidth = strokePx
                                        )
                                        drawLine(
                                            color = subPanelBorder,
                                            start = Offset(strokePx / 2f, 0f),
                                            end = Offset(strokePx / 2f, size.height),
                                            strokeWidth = strokePx
                                        )
                                        drawLine(
                                            color = subPanelBorder,
                                            start = Offset(size.width - strokePx / 2f, 0f),
                                            end = Offset(size.width - strokePx / 2f, size.height),
                                            strokeWidth = strokePx
                                        )
                                    }
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(bottom = 9.dp)
                                    .zIndex(2f),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                PlaylistStatusPillTab(
                                    label = "All",
                                    countText = "${allCombinedChannels.size}",
                                    selected = trimmedQuery.isEmpty() && statusFilter == "all",
                                    accent = tier1Accent,
                                    panelBg = subPanelBg,
                                    borderColor = subPanelBorder,
                                    onClick = {
                                        searchQuery = ""
                                        statusFilter = "all"
                                        selectedSubCategory = "All"
                                    }
                                )
                                PlaylistStatusPillTab(
                                    label = "Working",
                                    countText = "${workingChannels.size}",
                                    selected = trimmedQuery.isEmpty() && statusFilter == "working",
                                    accent = Color(0xFF10B981),
                                    panelBg = subPanelBg,
                                    borderColor = subPanelBorder,
                                    onClick = {
                                        searchQuery = ""
                                        statusFilter = "working"
                                        selectedSubCategory = "All"
                                    }
                                )
                                PlaylistStatusPillTab(
                                    label = "Not Working",
                                    countText = "${nonWorkingChannels.size}",
                                    selected = trimmedQuery.isEmpty() && statusFilter == "offline",
                                    accent = Color(0xFFF43F5E),
                                    panelBg = subPanelBg,
                                    borderColor = subPanelBorder,
                                    modifier = Modifier.focusRequester(nonWorkingTabFocus),
                                    onClick = {
                                        searchQuery = ""
                                        statusFilter = "offline"
                                        selectedSubCategory = "All"
                                    }
                                )
                                PlaylistStatusPillTab(
                                    label = "Hidden",
                                    countText = "${hiddenChannels.size}",
                                    selected = trimmedQuery.isEmpty() && statusFilter == "hidden",
                                    accent = Color(0xFF94A3B8),
                                    panelBg = subPanelBg,
                                    borderColor = subPanelBorder,
                                    modifier = Modifier.focusRequester(hiddenTabFocus),
                                    onClick = {
                                        searchQuery = ""
                                        statusFilter = "hidden"
                                        selectedSubCategory = "All"
                                    }
                                )
                                PlaylistStatusPillTab(
                                    label = "Recent Failures",
                                    countText = "${recentFailureChannels.size}",
                                    selected = trimmedQuery.isEmpty() && statusFilter == "failures",
                                    accent = Color(0xFFF59E0B),
                                    panelBg = subPanelBg,
                                    borderColor = subPanelBorder,
                                    modifier = Modifier.focusRequester(failuresTabFocus),
                                    onClick = {
                                        searchQuery = ""
                                        statusFilter = "failures"
                                        selectedSubCategory = "All"
                                    }
                                )
                            }
                        }

                        // Tier 3: Quiet labeled Category row inside connected sub-panel
                        if (trimmedQuery.isEmpty() && subTabCategories.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .subPanelRow(subPanelBg, subPanelBorder, bottomPadding = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Category",
                                        color = CinemaMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        item(key = "subcat_all") {
                                            PlaylistCategoryChip(
                                                label = "All Categories",
                                                countText = "${subTabChannels.size}",
                                                selected = effectiveSubCategory == "All",
                                                accent = if (isInc) IncognitoAccent else accent,
                                                onClick = { selectedSubCategory = "All" }
                                            )
                                        }
                                        items(subTabCategories, key = { "subcat_${statusFilter}_${it.first}" }) { (catName, count) ->
                                            PlaylistCategoryChip(
                                                label = catName,
                                                countText = "$count",
                                                selected = effectiveSubCategory == catName,
                                                accent = if (isInc) IncognitoAccent else accent,
                                                onClick = { selectedSubCategory = catName }
                                            )
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(Color.White.copy(alpha = 0.06f))
                                )
                            }
                        }
                    }
                }
            }

            if (shownChannels.isEmpty()) {
                item(key = "channels_empty") {
                    Box(modifier = Modifier.outerPanelRow(panelBg, panelBorder, bottomPadding = 0.dp)) {
                        Box(modifier = Modifier.subPanelRow(subPanelBg, subPanelBorder, bottomPadding = 12.dp)) {
                            Text(
                                text = when {
                                    trimmedQuery.isNotEmpty() -> "No channels matched \"$searchQuery\"."
                                    statusFilter == "failures" -> "No working channels have 2+ live playback failures yet."
                                    statusFilter == "hidden" -> "No hidden channels right now. Channels you hide appear here newest-first for easy undo."
                                    else -> "No channels in this list yet."
                                },
                                color = CinemaMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            } else {
                val cappedRows = shownChannels.distinctBy { it.id }.take(150)
                items(cappedRows, key = { "${if (trimmedQuery.isNotEmpty()) "q" else statusFilter}_${effectiveSubCategory}_${it.id}" }) { ch ->
                    val isFav = favoriteIds.contains(ch.id)
                    val isHidden = hiddenIdSet.contains(ch.id)
                    val failStat = channelFailureStats[ch.id]
                    val statusLabel = when {
                        isHidden -> "HIDDEN"
                        ch.status == ChannelStatus.WORKING -> "LIVE"
                        ch.status == ChannelStatus.UNTESTED -> "UNSCANNED"
                        else -> "OFFLINE"
                    }
                    val statusColor = when {
                        isHidden -> Color(0xFFF59E0B)
                        ch.status == ChannelStatus.WORKING -> Color(0xFF10B981)
                        ch.status == ChannelStatus.UNTESTED -> Color(0xFF475569)
                        else -> Color(0xFF6B7280)
                    }
                    Box(modifier = Modifier.outerPanelRow(panelBg, panelBorder, bottomPadding = 0.dp)) {
                        Box(modifier = Modifier.subPanelRow(subPanelBg, subPanelBorder, bottomPadding = 8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isInc) IncognitoSurface else CinemaSurface)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = ch.name,
                                    color = CinemaText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Text(
                                    text = statusLabel,
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(statusColor.copy(alpha = 0.85f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                                if (failStat != null && failStat.count >= 2 && !isHidden) {
                                    Text(
                                        text = "${failStat.count}× failed",
                                        color = Color(0xFFFDE68A),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xFFB45309).copy(alpha = 0.7f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${ch.playlistName} · ${ch.category}" + (if (ch.statusReason != null) " · ${ch.statusReason}" else ""),
                                color = CinemaMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isHidden) {
                                TvActionButton(
                                    label = "Restore",
                                    primary = true,
                                    accent = accent,
                                    onClick = {
                                        val idx = cappedRows.indexOfFirst { it.id == ch.id }
                                        val neighbor = cappedRows.getOrNull(idx + 1) ?: cappedRows.getOrNull(idx - 1)
                                        onUnhideChannel(ch.id)
                                        requestSoon(neighbor?.let { restoreBtnRequesters[it.id] } ?: hiddenTabFocus)
                                    },
                                    modifier = Modifier.focusRequester(restoreBtnRequesters.getOrPut(ch.id) { FocusRequester() })
                                )
                                TvActionButton(label = "Play", onClick = { onWatchChannel(ch) })
                            } else if (statusFilter == "failures") {
                                TvActionButton(
                                    label = "Play",
                                    primary = true,
                                    accent = accent,
                                    onClick = { onWatchChannel(ch) }
                                )
                                TvActionButton(
                                    label = "Retest",
                                    onClick = { onRetestChannel(ch) }
                                )
                                TvActionButton(
                                    label = "Hide",
                                    onClick = {
                                        val idx = cappedRows.indexOfFirst { it.id == ch.id }
                                        val neighbor = cappedRows.getOrNull(idx + 1) ?: cappedRows.getOrNull(idx - 1)
                                        onHideChannel(ch.id)
                                        requestSoon(neighbor?.let { retestBtnRequesters[it.id] } ?: failuresTabFocus)
                                    },
                                    modifier = Modifier.focusRequester(retestBtnRequesters.getOrPut(ch.id) { FocusRequester() })
                                )
                                TvActionButton(
                                    label = "Reset",
                                    onClick = { onResetFailureStat(ch.id) }
                                )
                            } else {
                                TvActionButton(label = if (isFav) "★" else "☆", onClick = { onToggleFavorite(ch.id) })
                                TvActionButton(
                                    label = "Retest",
                                    onClick = {
                                        val idx = cappedRows.indexOfFirst { it.id == ch.id }
                                        val neighbor = cappedRows.getOrNull(idx + 1) ?: cappedRows.getOrNull(idx - 1)
                                        onRetestChannel(ch)
                                        requestSoon(neighbor?.let { retestBtnRequesters[it.id] } ?: nonWorkingTabFocus)
                                    },
                                    modifier = Modifier.focusRequester(retestBtnRequesters.getOrPut(ch.id) { FocusRequester() })
                                )
                                TvActionButton(label = "Hide", onClick = { onHideChannel(ch.id) })
                                TvActionButton(label = "Play", primary = ch.status == ChannelStatus.WORKING, accent = accent, onClick = { onWatchChannel(ch) })
                            }
                        }
                    }
                    }
                }
            }
            }

            item(key = "subpanel_bottom_cap") {
                Box(modifier = Modifier.outerPanelRow(panelBg, panelBorder, bottomPadding = 2.dp)) {
                    PanelBottomCap(bg = subPanelBg, borderColor = subPanelBorder, height = 10.dp, cornerRadius = 10.dp)
                }
            }
        }

        item(key = "panel_bottom_cap") {
            PanelBottomCap(bg = panelBg, borderColor = panelBorder, height = 12.dp, cornerRadius = 12.dp)
        }
    }
}

@Composable
fun SearchIptvScreen(
    query: String,
    workingChannels: List<IptvChannel>,
    favoriteIds: Set<String>,
    thumbnailSize: String,
    epgMap: Map<String, List<EpgProgram>>,
    nowTick: Long,
    entryFocusTick: Int = 0,
    onQueryChange: (String) -> Unit,
    onVoiceSearch: () -> Unit,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    val isSmall = thumbnailSize == "small"
    val isLarge = thumbnailSize == "large"
    val colCount = when {
        isSmall -> 4
        isLarge -> 2
        else -> 3
    }
    val spacing = when {
        isSmall -> 12.dp
        isLarge -> 20.dp
        else -> 16.dp
    }
    val searchFieldFocus = remember { FocusRequester() }
    LaunchedEffect(entryFocusTick) {
        if (entryFocusTick > 0) {
            androidx.compose.runtime.withFrameNanos { }
            runCatching { searchFieldFocus.requestFocus() }
        }
    }

    val results = remember(query, workingChannels) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) workingChannels.take(36)
        else workingChannels.filter {
            it.name.lowercase().contains(q) ||
                it.category.lowercase().contains(q) ||
                it.playlistName.lowercase().contains(q)
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(colCount),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 28.dp, top = 18.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalArrangement = Arrangement.spacedBy(spacing)
    ) {
        item(span = { GridItemSpan(colCount) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = "Search Working Channels", color = CinemaText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = "Press OK to type with your TV keyboard...",
                        imeAction = ImeAction.Search,
                        focusRequester = searchFieldFocus,
                        modifier = Modifier.weight(1f)
                    )
                    TvActionButton(label = "Voice Search", primary = true, onClick = onVoiceSearch)
                }
                Text(
                    text = "${results.size} matching channels · Uses Google TV voice search & default keyboard",
                    color = CinemaMuted,
                    fontSize = 12.sp
                )
            }
        }

        items(results.distinctBy { it.id }.take(60), key = { it.id }) { ch ->
            val epg = remember(ch.id, epgMap, nowTick) {
                com.cinemahub.tv.data.CatalogData.findEpgSnapshot(ch, epgMap, nowTick)
            }
            YouTubeChannelCard(
                channel = ch,
                isFavorite = favoriteIds.contains(ch.id),
                epg = epg,
                small = isSmall,
                size = thumbnailSize,
                onWatch = { onWatchChannel(ch) },
                onToggleFavorite = { onToggleFavorite(ch.id) },
                onLongPress = { onToggleFavorite(ch.id) }
            )
        }
    }
}

@Composable
fun IncognitoWorkspaceScreen(
    profileName: String,
    autoDeleteDays: Int,
    lastUsedAt: Long,
    playlists: List<IptvPlaylist>,
    deletedPlaylists: List<DeletedPlaylistEntry> = emptyList(),
    channels: List<IptvChannel>,
    workingChannels: List<IptvChannel>,
    favoriteChannels: List<IptvChannel>,
    hiddenChannels: List<IptvChannel> = emptyList(),
    channelFailureStats: Map<String, ChannelFailureStat> = emptyMap(),
    favoriteIds: Set<String>,
    thumbnailSize: String,
    epgMap: Map<String, List<EpgProgram>>,
    scanProgress: ScanProgress,
    untestedEnabledCount: Int = 0,
    enabledTotalCount: Int = 0,
    nowTick: Long,
    pinSet: Boolean,
    unlocked: Boolean,
    onUnlock: (String) -> Boolean,
    onSetPin: (String?) -> Unit,
    onLock: () -> Unit,
    onExit: () -> Unit,
    onClearAll: () -> Unit,
    onRenameProfile: (String) -> Unit,
    onSetAutoDeleteDays: (Int) -> Unit,
    onDeleteProfile: () -> Unit,
    onAddUrl: (name: String, url: String, epgUrl: String) -> Unit,
    onPickFile: () -> Unit,
    onUpdatePlaylist: (id: String, name: String, url: String, epgUrl: String) -> Unit,
    onTogglePlaylistEnabled: (id: String, enabled: Boolean) -> Unit,
    onDeletePlaylist: (id: String) -> Unit,
    onRestoreDeletedPlaylist: (id: String) -> Unit = {},
    onPermanentlyDeletePlaylist: (id: String) -> Unit = {},
    onScanAll: () -> Unit,
    onContinueNext500: () -> Unit = onScanAll,
    onScanAllRemaining: () -> Unit = onScanAll,
    onScanOne: (String) -> Unit,
    onCancelScan: () -> Unit,
    onRetestChannel: (IptvChannel) -> Unit,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onHideChannel: (String) -> Unit = {},
    onUnhideChannel: (String) -> Unit = {},
    onResetFailureStat: (String) -> Unit = {},
    onLockSidebarFocus: (Boolean) -> Unit = {}
) {
    var tab by remember { mutableStateOf("home") } // "home", "favorites", "playlists", "settings"
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var renameInput by remember(profileName) { mutableStateOf(profileName) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val autoDeleteOptions = listOf(0 to "Off", 7 to "7d", 14 to "14d", 30 to "30d", 60 to "60d", 90 to "90d")
    val daysRemaining = if (autoDeleteDays > 0 && lastUsedAt > 0L) {
        val leftMs = (lastUsedAt + autoDeleteDays * 86_400_000L) - nowTick
        kotlin.math.ceil(leftMs.toDouble() / 86_400_000.0).toInt().coerceAtLeast(0)
    } else null

    if (pinSet && !unlocked) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(IncognitoCanvas)
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(IncognitoSurface)
                    .border(1.dp, IncognitoAccent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(text = "$profileName Locked", color = CinemaText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(text = "Enter your PIN to open this separate profile.", color = CinemaMuted, fontSize = 12.sp)
                TvTextField(value = pinInput, onValueChange = { pinInput = it }, placeholder = "Enter PIN", password = true)
                if (pinError.isNotEmpty()) {
                    Text(text = pinError, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvActionButton(
                        label = "Unlock",
                        primary = true,
                        accent = IncognitoAccent,
                        onClick = {
                            if (!onUnlock(pinInput)) {
                                pinError = "Incorrect PIN."
                                pinInput = ""
                            } else {
                                pinError = ""
                                pinInput = ""
                            }
                        }
                    )
                    TvActionButton(label = "Back", onClick = onExit)
                }
            }
        }
        return
    }

    val favChipFocus = remember { FocusRequester() }
    val incCardRequesters = remember { HashMap<String, FocusRequester>() }
    var incPendingRestoreId by remember { mutableStateOf<String?>(null) }
    var incRestoreTick by remember { mutableStateOf(0) }
    var incWasScanning by remember { mutableStateOf(scanProgress.active) }
    var incStopFocused by remember { mutableStateOf(false) }

    LaunchedEffect(incRestoreTick) {
        if (incRestoreTick == 0) return@LaunchedEffect
        val targetId = incPendingRestoreId
        incPendingRestoreId = null
        onLockSidebarFocus(true)
        kotlinx.coroutines.delay(32)
        val req = if (targetId != null) incCardRequesters[targetId] else null
        val ok = req != null && runCatching { req.requestFocus() }.isSuccess
        if (!ok) {
            runCatching { favChipFocus.requestFocus() }
        }
        kotlinx.coroutines.delay(120)
        onLockSidebarFocus(false)
    }

    LaunchedEffect(scanProgress.active) {
        if (incWasScanning && !scanProgress.active && incStopFocused) {
            incStopFocused = false
            onLockSidebarFocus(true)
            androidx.compose.runtime.withFrameNanos { }
            kotlinx.coroutines.delay(24)
            runCatching { favChipFocus.requestFocus() }
            kotlinx.coroutines.delay(180)
            onLockSidebarFocus(false)
        }
        incWasScanning = scanProgress.active
        if (!scanProgress.active) incStopFocused = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IncognitoCanvas)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 28.dp, top = 14.dp, bottom = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(IncognitoSurface)
                .border(1.dp, IncognitoAccent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = profileName,
                        color = CinemaText,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(IncognitoAccent.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Separate",
                            color = Color(0xFFA5B4FC),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = "Kept apart from Home & search" +
                        (if (daysRemaining != null) " · Auto-deletes in ${daysRemaining}d" else ""),
                    color = CinemaMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvFilterChip(
                    label = "Working (${workingChannels.size})",
                    selected = tab == "home",
                    onClick = { tab = "home" },
                    accent = IncognitoAccent
                )
                TvFilterChip(
                    label = "Favorites (${favoriteChannels.size})",
                    selected = tab == "favorites",
                    onClick = { tab = "favorites" },
                    accent = IncognitoAccent,
                    modifier = Modifier.focusRequester(favChipFocus)
                )
                TvFilterChip(
                    label = "Playlists (${playlists.size})",
                    selected = tab == "playlists",
                    onClick = { tab = "playlists" },
                    accent = IncognitoAccent
                )
                TvFilterChip(
                    label = "Profile Settings",
                    selected = tab == "settings",
                    onClick = { tab = "settings" },
                    accent = IncognitoAccent
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(1.dp)
                        .height(20.dp)
                        .background(Color.White.copy(alpha = 0.15f))
                )
                if (pinSet) {
                    TvActionButton(label = "Lock", compact = true, onClick = onLock)
                }
                TvActionButton(
                    label = "Switch to Main",
                    primary = true,
                    compact = true,
                    accent = IncognitoAccent,
                    onClick = onExit
                )
            }
        }

        if (scanProgress.active && tab != "playlists") {
            Box(modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
                ScanProgressBanner(
                    label = scanProgress.label,
                    checked = scanProgress.checked,
                    total = scanProgress.total,
                    accent = IncognitoAccent,
                    onCancel = {
                        incStopFocused = true
                        onLockSidebarFocus(true)
                        onCancelScan()
                    },
                    onCancelFocusChanged = { incStopFocused = it }
                )
            }
        }

        val incIsSmall = thumbnailSize == "small"
        val incIsLarge = thumbnailSize == "large"
        val incCols = when {
            incIsSmall -> 4
            incIsLarge -> 2
            else -> 3
        }
        val incGap = when {
            incIsSmall -> 12.dp
            incIsLarge -> 20.dp
            else -> 16.dp
        }

        when (tab) {
            "home" -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(incCols),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(incGap),
                    verticalArrangement = Arrangement.spacedBy(incGap)
                ) {
                    if (workingChannels.isEmpty()) {
                        item(span = { GridItemSpan(incCols) }) {
                            EmptyNoticeCard(
                                title = "No working channels in $profileName",
                                message = "Add an M3U link or import file inside $profileName Playlists.",
                                actionLabel = "Open Playlists",
                                onAction = { tab = "playlists" }
                            )
                        }
                    } else {
                        items(workingChannels.distinctBy { it.id }.take(48), key = { it.id }) { ch ->
                            val epg = remember(ch.id, epgMap, nowTick) {
                                com.cinemahub.tv.data.CatalogData.findEpgSnapshot(ch, epgMap, nowTick)
                            }
                            YouTubeChannelCard(
                                channel = ch,
                                isFavorite = favoriteIds.contains(ch.id),
                                epg = epg,
                                small = incIsSmall,
                                size = thumbnailSize,
                                incognito = true,
                                onWatch = { onWatchChannel(ch) },
                                onToggleFavorite = { onToggleFavorite(ch.id) },
                                onLongPress = { onToggleFavorite(ch.id) }
                            )
                        }
                    }
                }
            }
            "favorites" -> {
                val incFavIdsSnapshot = favoriteChannels.map { it.id }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(incCols),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(incGap),
                    verticalArrangement = Arrangement.spacedBy(incGap)
                ) {
                    if (favoriteChannels.isEmpty()) {
                        item(span = { GridItemSpan(incCols) }) {
                            EmptyNoticeCard(
                                title = "No favorites in $profileName yet",
                                message = "Hold OK on channels inside $profileName to pin them here."
                            )
                        }
                    } else {
                        items(favoriteChannels.distinctBy { it.id }, key = { it.id }) { ch ->
                            val epg = remember(ch.id, epgMap, nowTick) {
                                com.cinemahub.tv.data.CatalogData.findEpgSnapshot(ch, epgMap, nowTick)
                            }
                            val req = incCardRequesters.getOrPut(ch.id) { FocusRequester() }
                            YouTubeChannelCard(
                                channel = ch,
                                isFavorite = true,
                                epg = epg,
                                small = incIsSmall,
                                size = thumbnailSize,
                                incognito = true,
                                onWatch = { onWatchChannel(ch) },
                                onToggleFavorite = {
                                    onLockSidebarFocus(true)
                                    val idx = incFavIdsSnapshot.indexOf(ch.id)
                                    val neighbor = incFavIdsSnapshot.getOrNull(idx + 1) ?: incFavIdsSnapshot.getOrNull(idx - 1)
                                    onToggleFavorite(ch.id)
                                    incPendingRestoreId = neighbor
                                    incRestoreTick++
                                },
                                onLongPress = {
                                    onLockSidebarFocus(true)
                                    val idx = incFavIdsSnapshot.indexOf(ch.id)
                                    val neighbor = incFavIdsSnapshot.getOrNull(idx + 1) ?: incFavIdsSnapshot.getOrNull(idx - 1)
                                    onToggleFavorite(ch.id)
                                    incPendingRestoreId = neighbor
                                    incRestoreTick++
                                },
                                modifier = Modifier.focusRequester(req)
                            )
                        }
                    }
                }
            }
            "playlists" -> {
                PlaylistsIptvScreen(
                    scope = PlaylistScope.INCOGNITO,
                    profileLabel = profileName,
                    embeddedInProfile = true,
                    playlists = playlists,
                    deletedPlaylists = deletedPlaylists,
                    channels = channels,
                    hiddenChannels = hiddenChannels,
                    channelFailureStats = channelFailureStats,
                    favoriteIds = favoriteIds,
                    scanProgress = scanProgress,
                    untestedEnabledCount = untestedEnabledCount,
                    enabledTotalCount = enabledTotalCount,
                    onAddUrl = onAddUrl,
                    onPickFile = onPickFile,
                    onUpdatePlaylist = onUpdatePlaylist,
                    onTogglePlaylistEnabled = onTogglePlaylistEnabled,
                    onDeletePlaylist = onDeletePlaylist,
                    onRestoreDeletedPlaylist = onRestoreDeletedPlaylist,
                    onPermanentlyDeletePlaylist = onPermanentlyDeletePlaylist,
                    onScanAll = onScanAll,
                    onContinueNext500 = onContinueNext500,
                    onScanAllRemaining = onScanAllRemaining,
                    onScanOne = onScanOne,
                    onCancelScan = onCancelScan,
                    onRetestChannel = onRetestChannel,
                    onWatchChannel = onWatchChannel,
                    onToggleFavorite = onToggleFavorite,
                    onHideChannel = onHideChannel,
                    onUnhideChannel = onUnhideChannel,
                    onResetFailureStat = onResetFailureStat,
                    onLockSidebarFocus = onLockSidebarFocus
                )
            }
            "settings" -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(IncognitoSurface)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = "Profile Name", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                TvTextField(
                                    value = renameInput,
                                    onValueChange = { renameInput = it },
                                    placeholder = "Profile 2",
                                    modifier = Modifier.weight(1f)
                                )
                                TvActionButton(
                                    label = "Save Name",
                                    primary = true,
                                    accent = IncognitoAccent,
                                    onClick = {
                                        if (renameInput.trim().isNotEmpty()) onRenameProfile(renameInput.trim())
                                    }
                                )
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(IncognitoSurface)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = "Optional PIN Lock", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            TvTextField(value = newPin, onValueChange = { newPin = it }, placeholder = "Enter 4+ digit PIN", password = true)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvActionButton(
                                    label = if (pinSet) "Update PIN" else "Set PIN",
                                    primary = true,
                                    accent = IncognitoAccent,
                                    onClick = {
                                        if (newPin.trim().length >= 4) {
                                            onSetPin(newPin.trim())
                                            newPin = ""
                                        }
                                    }
                                )
                                if (pinSet) {
                                    TvActionButton(label = "Remove PIN", onClick = { onSetPin(null) })
                                }
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(IncognitoSurface)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = "Auto-delete if unused", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Automatically removes $profileName and all its data if not opened for the chosen number of days.",
                                color = CinemaMuted,
                                fontSize = 12.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                autoDeleteOptions.forEach { (days, label) ->
                                    TvActionButton(
                                        label = label,
                                        primary = autoDeleteDays == days,
                                        accent = IncognitoAccent,
                                        onClick = { onSetAutoDeleteDays(days) }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(IncognitoSurface)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = "Clear or Delete Profile", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Clear erases playlists and favorites; Delete removes $profileName completely from the sidebar.",
                                color = CinemaMuted,
                                fontSize = 12.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (confirmClear) {
                                    TvActionButton(
                                        label = "Confirm Clear",
                                        primary = true,
                                        accent = Color(0xFFD97706),
                                        onClick = {
                                            confirmClear = false
                                            onClearAll()
                                        }
                                    )
                                    TvActionButton(label = "Cancel", onClick = { confirmClear = false })
                                } else {
                                    TvActionButton(label = "Clear Data", onClick = { confirmClear = true })
                                }

                                if (confirmDelete) {
                                    TvActionButton(
                                        label = "Confirm Delete",
                                        primary = true,
                                        accent = Color(0xFFDC2626),
                                        onClick = {
                                            confirmDelete = false
                                            onDeleteProfile()
                                        }
                                    )
                                    TvActionButton(label = "Cancel", onClick = { confirmDelete = false })
                                } else {
                                    TvActionButton(
                                        label = "Delete $profileName",
                                        primary = true,
                                        accent = Color(0xFFDC2626),
                                        onClick = { confirmDelete = true }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.outerPanelRow(
    bg: Color,
    borderColor: Color,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 10.dp
): Modifier = this
    .fillMaxWidth()
    .drawBehind {
        val strokePx = 1.dp.toPx()
        drawRect(color = bg)
        drawLine(
            color = borderColor,
            start = Offset(strokePx / 2f, 0f),
            end = Offset(strokePx / 2f, size.height),
            strokeWidth = strokePx
        )
        drawLine(
            color = borderColor,
            start = Offset(size.width - strokePx / 2f, 0f),
            end = Offset(size.width - strokePx / 2f, size.height),
            strokeWidth = strokePx
        )
    }
    .padding(start = 14.dp, end = 14.dp, top = topPadding, bottom = bottomPadding)

private fun Modifier.subPanelRow(
    bg: Color,
    borderColor: Color,
    bottomPadding: Dp = 8.dp
): Modifier = this
    .fillMaxWidth()
    .drawBehind {
        val strokePx = 1.dp.toPx()
        drawRect(color = bg)
        drawLine(
            color = borderColor,
            start = Offset(strokePx / 2f, 0f),
            end = Offset(strokePx / 2f, size.height),
            strokeWidth = strokePx
        )
        drawLine(
            color = borderColor,
            start = Offset(size.width - strokePx / 2f, 0f),
            end = Offset(size.width - strokePx / 2f, size.height),
            strokeWidth = strokePx
        )
    }
    .padding(start = 12.dp, end = 12.dp, top = 0.dp, bottom = bottomPadding)

@Composable
private fun PanelBottomCap(
    bg: Color,
    borderColor: Color,
    height: Dp = 12.dp,
    cornerRadius: Dp = 12.dp
) {
    val shape = RoundedCornerShape(bottomStart = cornerRadius, bottomEnd = cornerRadius)
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(bg, shape)
            .drawBehind {
                val strokePx = 1.dp.toPx()
                drawLine(
                    color = borderColor,
                    start = Offset(strokePx / 2f, 0f),
                    end = Offset(strokePx / 2f, size.height),
                    strokeWidth = strokePx
                )
                drawLine(
                    color = borderColor,
                    start = Offset(size.width - strokePx / 2f, 0f),
                    end = Offset(size.width - strokePx / 2f, size.height),
                    strokeWidth = strokePx
                )
                drawLine(
                    color = borderColor,
                    start = Offset(0f, size.height - strokePx / 2f),
                    end = Offset(size.width, size.height - strokePx / 2f),
                    strokeWidth = strokePx
                )
            }
    )
}

@Composable
private fun PlaylistUnderlineTab(
    label: String,
    countText: String,
    selected: Boolean,
    accent: Color,
    panelBg: Color = Color(0xFF111116),
    borderColor: Color = Color.White.copy(alpha = 0.12f),
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val textColor by animateColorAsState(
        targetValue = when {
            focused -> Color.White
            selected -> Color.White
            else -> Color(0xFF9E9EAA)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "pl_tab_text"
    )
    val tabShape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    val sideStroke = if (focused) Color.White else borderColor
    val topBarColor = if (focused) Color.White else accent

    Row(
        modifier = modifier
            .zIndex(if (selected) 3f else if (focused) 2f else 0f)
            .offset(y = if (selected) 1.dp else 0.dp)
            .clip(tabShape)
            .then(
                if (selected) {
                    Modifier
                        .background(panelBg, tabShape)
                        .drawBehind {
                            val strokePx = 1.dp.toPx()
                            val accentPx = 2.5.dp.toPx()
                            drawLine(
                                color = sideStroke,
                                start = Offset(strokePx / 2f, 0f),
                                end = Offset(strokePx / 2f, size.height),
                                strokeWidth = strokePx
                            )
                            drawLine(
                                color = sideStroke,
                                start = Offset(size.width - strokePx / 2f, 0f),
                                end = Offset(size.width - strokePx / 2f, size.height),
                                strokeWidth = strokePx
                            )
                            drawRect(
                                color = topBarColor,
                                topLeft = Offset.Zero,
                                size = Size(size.width, accentPx)
                            )
                            drawRect(
                                color = panelBg,
                                topLeft = Offset(strokePx, size.height - 2.dp.toPx()),
                                size = Size(size.width - strokePx * 2f, 2.5.dp.toPx())
                            )
                        }
                } else {
                    Modifier
                        .padding(bottom = 4.dp)
                        .background(
                            if (focused) Color.White.copy(alpha = 0.08f) else Color.Transparent,
                            RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = if (focused) Color.White.copy(alpha = 0.7f) else Color.Transparent,
                            shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
                        )
                }
            )
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(
                start = 18.dp,
                end = 18.dp,
                top = 10.dp,
                bottom = if (selected) 11.dp else 9.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.5.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
        Text(
            text = countText,
            color = if (selected) Color.White.copy(alpha = 0.75f) else Color(0xFF7F7F8D),
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun PlaylistStatusPillTab(
    label: String,
    countText: String,
    selected: Boolean,
    accent: Color,
    panelBg: Color = Color(0xFF0B0B10),
    borderColor: Color = Color.White.copy(alpha = 0.10f),
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val tabShape = RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp)
    val sideStroke = if (focused) Color.White else borderColor
    val topBarColor = if (focused) Color.White else accent

    Row(
        modifier = modifier
            .zIndex(if (selected) 3f else if (focused) 2f else 0f)
            .offset(y = if (selected) 1.dp else 0.dp)
            .clip(tabShape)
            .then(
                if (selected) {
                    Modifier
                        .background(panelBg, tabShape)
                        .drawBehind {
                            val strokePx = 1.dp.toPx()
                            val accentPx = 2.dp.toPx()
                            drawLine(
                                color = sideStroke,
                                start = Offset(strokePx / 2f, 0f),
                                end = Offset(strokePx / 2f, size.height),
                                strokeWidth = strokePx
                            )
                            drawLine(
                                color = sideStroke,
                                start = Offset(size.width - strokePx / 2f, 0f),
                                end = Offset(size.width - strokePx / 2f, size.height),
                                strokeWidth = strokePx
                            )
                            drawRect(
                                color = topBarColor,
                                topLeft = Offset.Zero,
                                size = Size(size.width, accentPx)
                            )
                            drawRect(
                                color = panelBg,
                                topLeft = Offset(strokePx, size.height - 2.dp.toPx()),
                                size = Size(size.width - strokePx * 2f, 2.5.dp.toPx())
                            )
                        }
                } else {
                    Modifier
                        .padding(bottom = 3.dp)
                        .background(
                            if (focused) Color.White.copy(alpha = 0.08f) else Color.Transparent,
                            RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = if (focused) Color.White.copy(alpha = 0.7f) else Color.Transparent,
                            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                        )
                }
            )
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(
                start = 13.dp,
                end = 13.dp,
                top = 8.dp,
                bottom = if (selected) 9.dp else 7.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            color = if (selected || focused) Color.White else Color(0xFF9E9EAA),
            fontSize = 12.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
        Text(
            text = countText,
            color = if (selected) Color.White.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.42f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun PlaylistCategoryChip(
    label: String,
    countText: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bgColor by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFFF5F5F8)
            selected -> accent.copy(alpha = 0.16f)
            else -> Color(0xFF15151C)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "pl_cat_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            focused -> Color.White
            selected -> accent.copy(alpha = 0.72f)
            else -> Color.White.copy(alpha = 0.10f)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "pl_cat_border"
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(7.dp))
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            color = when {
                focused -> Color(0xFF0E0E12)
                selected -> Color.White
                else -> Color.White.copy(alpha = 0.78f)
            },
            fontSize = 11.sp,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = countText,
            color = if (focused) Color(0xFF0E0E12).copy(alpha = 0.65f) else CinemaMuted.copy(alpha = 0.78f),
            fontSize = 10.5.sp,
            maxLines = 1
        )
    }
}
