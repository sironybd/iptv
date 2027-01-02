package com.cinemahub.tv.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import com.cinemahub.tv.BuildConfig
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.CrashReport
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaSurface
import com.cinemahub.tv.ui.theme.CinemaText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val INITIAL_GRID_COUNT = 6
private const val GRID_MORE_STEP = 10
private val SettingsPanelBg = Color(0xFF111116)
private val SettingsPanelBorder = Color.White.copy(alpha = 0.12f)

private enum class SettingsTab(val id: String, val label: String) {
    FILTERS("filters", "Filters & Sidebar"),
    DISPLAY("display", "Home & Display"),
    PLAYER("player", "Player & Remote"),
    DATA("data", "Profile & Data")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    scanMode: String,
    scanIntervalDays: Int,
    lastScanAt: Long,
    isScanning: Boolean,
    thumbnailSize: String,
    maxLatencyMs: Int,
    playerStep2Mode: String,
    playerStep3Mode: String,
    playerStep4Mode: String,
    playerControlsTimeoutSeconds: Int = 10,
    playerStripNavMode: String = "instant",
    dualViewSplitPct: Int = 70,
    showRemoteHints: Boolean = true,
    remoteHintsOpacity: Int = 45,
    playbackResolutionMode: String = "auto",
    bufferProfile: String = "balanced",
    bufferStartMs: Int = 1200,
    bufferMaxSec: Int = 18,
    autoBufferBoost: Boolean = true,
    serverTimeoutSeconds: Int = 4,
    autoAudioLeveling: Boolean = true,
    showHomeFavorites: Boolean,
    showHomeFrequent: Boolean,
    showHomeRecent: Boolean,
    showHomeCategories: Boolean,
    recentWatchLimit: Int = CatalogData.MAX_RECENT_DISPLAY,
    frequentWatchLimit: Int = CatalogData.MAX_FREQUENT_DEFAULT,
    customBrandRowsEnabled: Boolean,
    brandGroups: List<CatalogData.BrandGroup>,
    disabledBrandGroups: Set<String>,
    errorSkipSeconds: Int,
    showSkipNowButton: Boolean,
    showStayHereButton: Boolean,
    availableLanguages: List<Pair<String, Int>>,
    selectedLanguages: Set<String>,
    otherLanguageBreakdown: List<Pair<String, Int>> = emptyList(),
    availableCategories: List<Pair<String, Int>> = emptyList(),
    disabledCategories: Set<String> = emptySet(),
    sidebarPinned: List<String> = emptyList(),
    sidebarBrandGroups: List<CatalogData.BrandGroup> = brandGroups,
    sidebarCategories: List<Pair<String, Int>> = availableCategories,
    playlistsCount: Int = 0,
    channelsCount: Int = 0,
    scannedChannelsCount: Int = 0,
    workingChannelsCount: Int = 0,
    hiddenChannelsCount: Int,
    favoriteChannelsCount: Int = 0,
    backupFolderLabel: String = "Downloads (Default)",
    backupFolderPath: String = "/storage/emulated/0/Download",
    backupFolderSurvivesUninstall: Boolean = true,
    backupStatusMsg: String? = null,
    backupErrorMsg: String? = null,
    profile2Enabled: Boolean,
    profile2Name: String,
    profile2AutoDeleteDays: Int,
    profile2PlaylistsCount: Int = 0,
    profile2ChannelsCount: Int = 0,
    profile2FavoritesCount: Int = 0,
    onSelectScanMode: (String) -> Unit,
    onSetScanIntervalDays: (Int) -> Unit,
    onSelectThumbnailSize: (String) -> Unit,
    onSelectMaxLatency: (Int) -> Unit,
    onSelectPlayerStep2Mode: (String) -> Unit,
    onSelectPlayerStep3Mode: (String) -> Unit,
    onSelectPlayerStep4Mode: (String) -> Unit,
    onSelectPlayerControlsTimeoutSeconds: (Int) -> Unit = {},
    onSelectPlayerStripNavMode: (String) -> Unit = {},
    onSetDualViewSplitPct: (Int) -> Unit = {},
    onSetShowRemoteHints: (Boolean) -> Unit = {},
    onSetRemoteHintsOpacity: (Int) -> Unit = {},
    onSelectPlaybackResolutionMode: (String) -> Unit = {},
    onSelectBufferProfile: (String) -> Unit = {},
    onSetBufferStartMs: (Int) -> Unit = {},
    onSetBufferMaxSec: (Int) -> Unit = {},
    onSetAutoBufferBoost: (Boolean) -> Unit = {},
    onSelectServerTimeoutSeconds: (Int) -> Unit = {},
    onSetAutoAudioLeveling: (Boolean) -> Unit = {},
    onToggleHomeFavorites: () -> Unit,
    onToggleHomeFrequent: () -> Unit,
    onToggleHomeRecent: () -> Unit,
    onToggleHomeCategories: () -> Unit,
    onSetRecentWatchLimit: (Int) -> Unit = {},
    onSetFrequentWatchLimit: (Int) -> Unit = {},
    onToggleCustomBrandRows: () -> Unit,
    onToggleBrandGroup: (String) -> Unit,
    onEnableAllBrandGroups: () -> Unit,
    onSelectErrorSkipSeconds: (Int) -> Unit,
    onToggleShowSkipNowButton: () -> Unit,
    onToggleShowStayHereButton: () -> Unit,
    onToggleLanguage: (String) -> Unit,
    onClearLanguages: () -> Unit,
    onTurnAllLanguagesOff: () -> Unit = {},
    onToggleCategory: (String) -> Unit = {},
    onEnableAllCategories: () -> Unit = {},
    onDisableAllCategories: () -> Unit = {},
    onToggleSidebarPinned: (String) -> Unit = {},
    onClearSidebarPinned: () -> Unit = {},
    onRestoreAllHidden: () -> Unit,
    onChooseBackupFolder: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onCreateProfile2: (String) -> Unit,
    onOpenProfile2: () -> Unit,
    onSetProfile2AutoDeleteDays: (Int) -> Unit,
    onDeleteProfile2: () -> Unit,
    onRefreshEpg: () -> Unit,
    onRescanAll: () -> Unit,
    onResetDefaultPlaylists: () -> Unit,
    lastCrashReport: CrashReport? = null,
    onViewCrashReport: () -> Unit = {},
    onClearCrashReport: () -> Unit = {},
    entryFocusTick: Int = 0
) {
    var activeTab by remember { mutableStateOf(SettingsTab.FILTERS) }
    var langVisibleLimit by remember { mutableStateOf(INITIAL_GRID_COUNT) }
    var catVisibleLimit by remember { mutableStateOf(INITIAL_GRID_COUNT) }
    var sidebarBrandVisibleLimit by remember { mutableStateOf(INITIAL_GRID_COUNT) }
    var sidebarCatVisibleLimit by remember { mutableStateOf(INITIAL_GRID_COUNT) }
    var customBrandVisibleLimit by remember { mutableStateOf(INITIAL_GRID_COUNT) }

    var newProfileName by remember { mutableStateOf("") }
    var confirmDeleteProfile by remember { mutableStateOf(false) }

    val autoDeleteOptions = listOf(
        0 to "Off",
        7 to "7d",
        14 to "14d",
        30 to "30d",
        60 to "60d",
        90 to "90d"
    )
    val latencyOptions = listOf(
        0 to "Any",
        800 to "≤ 800ms",
        400 to "≤ 400ms",
        200 to "≤ 200ms"
    )
    val step2Options = listOf(
        "recent" to "Recently Watched",
        "frequent" to "Most Frequent",
        "favorite" to "Favorites"
    )
    val optionalStepOptions = listOf(
        "recent" to "Recent",
        "frequent" to "Most Frequent",
        "favorite" to "Favorites",
        "category" to "Category",
        "all" to "All Channels",
        "none" to "Off (Skip)"
    )
    fun stepLabel(value: String): String =
        (step2Options + optionalStepOptions).firstOrNull { it.first == value }?.second ?: "Off (Skip)"
    val skipDelayOptions = listOf(0, 1, 2, 3, 5, 8, 10)
    val controlsTimeoutOptions = listOf(5, 8, 10, 15, 20, 30, 45, 60)
    val firstTabFocus = remember { FocusRequester() }
    val allLangsFocus = remember { FocusRequester() }
    val brandRowsToggleFocus = remember { FocusRequester() }
    val profileActionFocus = remember { FocusRequester() }
    var pendingFocus by remember { mutableStateOf<FocusRequester?>(null) }
    var focusTick by remember { mutableStateOf(0) }

    LaunchedEffect(entryFocusTick) {
        if (entryFocusTick > 0) {
            androidx.compose.runtime.withFrameNanos { }
            runCatching { firstTabFocus.requestFocus() }
        }
    }

    LaunchedEffect(focusTick) {
        if (focusTick == 0) return@LaunchedEffect
        val target = pendingFocus
        pendingFocus = null
        kotlinx.coroutines.delay(70)
        if (target != null) runCatching { target.requestFocus() }
    }

    // No nested focusGroup() wrappers inside FlowRows so D-pad Up/Down moves naturally top-to-bottom.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 28.dp, top = 18.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Metadata + Top Category Tabs
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Settings",
                        color = CinemaText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Configure language and category filters, Home layout, player steps, and full data backup.",
                        color = CinemaMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    text = "$workingChannelsCount live channels · $playlistsCount playlists · $favoriteChannelsCount favorites",
                    color = Color(0xFF9E9EAA),
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }

        // Connected Tab Row + Open-Top Settings Options Panel
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(2f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                SettingsTab.entries.forEach { tab ->
                    SettingsCategoryTabButton(
                        label = tab.label,
                        selected = activeTab == tab,
                        modifier = if (tab == SettingsTab.FILTERS) Modifier.focusRequester(firstTabFocus) else Modifier,
                        onClick = { activeTab = tab }
                    )
                }
            }

            val panelShape = RoundedCornerShape(
                topStart = if (activeTab == SettingsTab.FILTERS) 0.dp else 12.dp,
                topEnd = 12.dp,
                bottomStart = 12.dp,
                bottomEnd = 12.dp
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(1f)
                    .background(SettingsPanelBg, panelShape)
                    .border(1.dp, SettingsPanelBorder, panelShape)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
        // TAB 1: FILTERS & SIDEBAR
        if (activeTab == SettingsTab.FILTERS) {
            // Dynamic Language Filter (Priority: Bangla, Hindi, Urdu, English, Chinese; 6 initial + More (+10) + Show less)
            SettingCard {
                val isAllLangs = selectedLanguages.contains(CatalogData.ALL_LANGUAGES_SENTINEL)
                val displaySelectedLangs = selectedLanguages.filterNot { it == CatalogData.ALL_LANGUAGES_SENTINEL }.sorted()
                val activeLangSummary = when {
                    isAllLangs -> "All Languages"
                    displaySelectedLangs.isEmpty() -> "None (All OFF)"
                    else -> displaySelectedLangs.joinToString(", ")
                }
                val languageOptions = if (availableLanguages.isEmpty()) {
                    CatalogData.PRIORITY_LANGUAGES_DISPLAY.map { it to 0 }
                } else {
                    availableLanguages
                }
                val visibleLanguages = languageOptions.take(langVisibleLimit)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Languages (${languageOptions.size})",
                            color = CinemaText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Priority order: Bangla, Hindi, Urdu, English, Chinese, then top remaining. Active: $activeLangSummary.",
                            color = CinemaMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvActionButton(
                            label = "All Languages",
                            primary = isAllLangs,
                            compact = true,
                            onClick = onClearLanguages,
                            modifier = Modifier.focusRequester(allLangsFocus)
                        )
                        TvActionButton(
                            label = "Turn All OFF",
                            compact = true,
                            translucent = selectedLanguages.isEmpty(),
                            onClick = onTurnAllLanguagesOff
                        )
                    }
                }
                if (availableLanguages.isEmpty()) {
                    Text(
                        text = "Scan playlists to detect all channel languages. Your defaults (Bangla, Hindi) are already selected below:",
                        color = Color(0xFF9E9EAA),
                        fontSize = 11.5.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                FixedSettingGrid(items = visibleLanguages) { (lang, count) ->
                    val enabled = !isAllLangs && selectedLanguages.contains(lang)
                    FixedSettingTile(
                        title = lang,
                        subtitle = if (availableLanguages.isNotEmpty()) "$count ch" else "Priority",
                        statusText = if (enabled) "ON" else "OFF",
                        active = enabled,
                        onClick = { onToggleLanguage(lang) }
                    )
                }
                GridPaginationBar(
                    shownCount = visibleLanguages.size,
                    totalCount = languageOptions.size,
                    onMore = { langVisibleLimit += GRID_MORE_STEP },
                    onLess = { langVisibleLimit = INITIAL_GRID_COUNT }
                )
                if (otherLanguageBreakdown.isNotEmpty()) {
                    SettingDivider()
                    val breakdownText = otherLanguageBreakdown.joinToString(" · ") { "${it.first} (${it.second})" }
                    Text(
                        text = "Inside Other: $breakdownText — toggle any category below.",
                        color = Color(0xFF9E9EAA),
                        fontSize = 11.5.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Categories & Areas (Highest-channel categories first; 6 initial + More (+10) + Show less)
            SettingCard {
                val visibleCategories = availableCategories.take(catVisibleLimit)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Categories & areas (${availableCategories.size})",
                            color = CinemaText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Sorted with highest-channel categories first and fixed in place when toggled. Counts update live from enabled Languages.",
                            color = CinemaMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (availableCategories.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvActionButton(
                                label = if (disabledCategories.isNotEmpty()) "Turn All ON (${disabledCategories.size} off)" else "Turn All ON",
                                compact = true,
                                translucent = disabledCategories.isEmpty(),
                                onClick = onEnableAllCategories
                            )
                            TvActionButton(
                                label = "Turn All OFF",
                                compact = true,
                                onClick = onDisableAllCategories
                            )
                        }
                    }
                }
                if (availableCategories.isEmpty()) {
                    Text(
                        text = "Scan playlists to detect all categories and regional areas.",
                        color = Color(0xFF9E9EAA),
                        fontSize = 11.5.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    FixedSettingGrid(items = visibleCategories) { (catName, count) ->
                        val key = catName.trim().lowercase().ifBlank { "other" }
                        val enabled = !disabledCategories.contains(key)
                        FixedSettingTile(
                            title = catName,
                            subtitle = "$count ch",
                            statusText = if (enabled) "ON" else "OFF",
                            active = enabled,
                            onClick = { onToggleCategory(catName) }
                        )
                    }
                    GridPaginationBar(
                        shownCount = visibleCategories.size,
                        totalCount = availableCategories.size,
                        onMore = { catVisibleLimit += GRID_MORE_STEP },
                        onLess = { catVisibleLimit = INITIAL_GRID_COUNT }
                    )
                }
            }

            // Sidebar Brand & Category Shortcuts (6 initial each + More (+10) + Show less + live filtered counts)
            SettingCard {
                val visibleSidebarBrands = sidebarBrandGroups.take(sidebarBrandVisibleLimit)
                val visibleSidebarCats = sidebarCategories.take(sidebarCatVisibleLimit)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Sidebar brand & category shortcuts (${sidebarPinned.size} pinned)",
                            color = CinemaText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Pin brands or categories to the left sidebar. Up to 5 show directly; extra items move inside \"More\". Counts reflect available filtered channels.",
                            color = CinemaMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (sidebarBrandGroups.isNotEmpty() || sidebarCategories.isNotEmpty()) {
                        TvActionButton(
                            label = "Clear all (${sidebarPinned.size})",
                            compact = true,
                            translucent = sidebarPinned.isEmpty(),
                            onClick = onClearSidebarPinned
                        )
                    }
                }
                if (sidebarBrandGroups.isEmpty() && sidebarCategories.isEmpty()) {
                    Text(
                        text = "Scan playlists first to pick brands and categories for your sidebar.",
                        color = Color(0xFF9E9EAA),
                        fontSize = 11.5.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    if (sidebarBrandGroups.isNotEmpty()) {
                        Text(
                            text = "Brands (${sidebarBrandGroups.size})",
                            color = CinemaMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        FixedSettingGrid(items = visibleSidebarBrands) { group ->
                            val token = "brand:${group.key}"
                            val pinned = sidebarPinned.contains(token)
                            FixedSettingTile(
                                title = group.name,
                                subtitle = "${group.channels.size} ch",
                                statusText = if (pinned) "PINNED" else "PIN",
                                active = pinned,
                                onClick = { onToggleSidebarPinned(token) }
                            )
                        }
                        GridPaginationBar(
                            shownCount = visibleSidebarBrands.size,
                            totalCount = sidebarBrandGroups.size,
                            onMore = { sidebarBrandVisibleLimit += GRID_MORE_STEP },
                            onLess = { sidebarBrandVisibleLimit = INITIAL_GRID_COUNT }
                        )
                    }
                    if (sidebarCategories.isNotEmpty()) {
                        if (sidebarBrandGroups.isNotEmpty()) {
                            SettingDivider()
                        }
                        Text(
                            text = "Categories (${sidebarCategories.size})",
                            color = CinemaMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        FixedSettingGrid(items = visibleSidebarCats) { (catName, count) ->
                            val key = catName.trim().lowercase().ifBlank { "other" }
                            val token = "cat:$key"
                            val pinned = sidebarPinned.contains(token)
                            FixedSettingTile(
                                title = catName,
                                subtitle = "$count ch",
                                statusText = if (pinned) "PINNED" else "PIN",
                                active = pinned,
                                onClick = { onToggleSidebarPinned(token) }
                            )
                        }
                        GridPaginationBar(
                            shownCount = visibleSidebarCats.size,
                            totalCount = sidebarCategories.size,
                            onMore = { sidebarCatVisibleLimit += GRID_MORE_STEP },
                            onLess = { sidebarCatVisibleLimit = INITIAL_GRID_COUNT }
                        )
                    }
                }
            }

            if (hiddenChannelsCount > 0) {
                SettingRowCard(
                    title = "Hidden channels",
                    subtitle = "$hiddenChannelsCount channel(s) hidden from Home, Search, Favorites, and watch lists.",
                    actionLabel = "Restore All",
                    onAction = {
                        onRestoreAllHidden()
                        pendingFocus = allLangsFocus
                        focusTick++
                    }
                )
            }
        }

        // TAB 2: HOME & DISPLAY
        if (activeTab == SettingsTab.DISPLAY) {
            // Thumbnail Size option
            SettingCard {
                Text(text = "Thumbnail size", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Choose how many channel cards appear per row across Home, Favorites, and Search.",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                val thumbItems = listOf(
                    Triple("small", "Small", "4 cards per row"),
                    Triple("medium", "Medium", "3 cards per row"),
                    Triple("large", "Large", "2 large cards per row")
                )
                FixedSettingGrid(items = thumbItems) { (id, label, sub) ->
                    val active = when (id) {
                        "small" -> thumbnailSize == "small"
                        "large" -> thumbnailSize == "large"
                        else -> thumbnailSize != "small" && thumbnailSize != "large"
                    }
                    FixedSettingTile(
                        title = label,
                        subtitle = sub,
                        statusText = if (active) "ACTIVE" else "USE",
                        active = active,
                        onClick = { onSelectThumbnailSize(id) }
                    )
                }
            }

            // Home screen rows ON/OFF
            SettingCard {
                Text(text = "Home screen rows", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Toggle horizontal shelves on Home. Rows start with 20 channels and load 10 more as you scroll right.",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                val rowToggles = listOf(
                    Triple("Favorites", "Saved channels", showHomeFavorites to onToggleHomeFavorites),
                    Triple("Frequently Watched", "Top played", showHomeFrequent to onToggleHomeFrequent),
                    Triple("Recently Watched", "Watch history", showHomeRecent to onToggleHomeRecent),
                    Triple("Category Rows", "Playlist shelves", showHomeCategories to onToggleHomeCategories)
                )
                FixedSettingGrid(items = rowToggles) { (title, sub, stateAndAction) ->
                    val (enabled, action) = stateAndAction
                    FixedSettingTile(
                        title = title,
                        subtitle = sub,
                        statusText = if (enabled) "ON" else "OFF",
                        active = enabled,
                        onClick = action
                    )
                }
            }

            // Watch list display limits (default 10; presets 10/15/20 + manual -1 / +1)
            val safeFreqLim = frequentWatchLimit.coerceIn(CatalogData.WATCH_LIMIT_MIN, CatalogData.WATCH_LIMIT_MAX)
            val safeRecentLim = recentWatchLimit.coerceIn(CatalogData.WATCH_LIMIT_MIN, CatalogData.WATCH_LIMIT_MAX)
            val limitPresets = listOf(10, 15, 20)
            SettingCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Frequently Watched limit",
                            color = CinemaText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Maximum channels shown in the Frequently Watched row on Home (default 10, range 1–100).",
                            color = CinemaMuted,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "$safeFreqLim ch",
                        color = CinemaRed,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    limitPresets.forEach { preset ->
                        TvActionButton(
                            label = "$preset",
                            primary = safeFreqLim == preset,
                            compact = true,
                            onClick = { onSetFrequentWatchLimit(preset) }
                        )
                    }
                    TvActionButton(
                        label = "−1",
                        compact = true,
                        onClick = { onSetFrequentWatchLimit((safeFreqLim - 1).coerceIn(CatalogData.WATCH_LIMIT_MIN, CatalogData.WATCH_LIMIT_MAX)) }
                    )
                    TvActionButton(
                        label = "+1",
                        compact = true,
                        onClick = { onSetFrequentWatchLimit((safeFreqLim + 1).coerceIn(CatalogData.WATCH_LIMIT_MIN, CatalogData.WATCH_LIMIT_MAX)) }
                    )
                }
                SettingDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Recently Watched limit",
                            color = CinemaText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Maximum channels shown in the Recently Watched row on Home (up to 100 stored in history).",
                            color = CinemaMuted,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "$safeRecentLim ch",
                        color = CinemaRed,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    limitPresets.forEach { preset ->
                        TvActionButton(
                            label = "$preset",
                            primary = safeRecentLim == preset,
                            compact = true,
                            onClick = { onSetRecentWatchLimit(preset) }
                        )
                    }
                    TvActionButton(
                        label = "−1",
                        compact = true,
                        onClick = { onSetRecentWatchLimit((safeRecentLim - 1).coerceIn(CatalogData.WATCH_LIMIT_MIN, CatalogData.WATCH_LIMIT_MAX)) }
                    )
                    TvActionButton(
                        label = "+1",
                        compact = true,
                        onClick = { onSetRecentWatchLimit((safeRecentLim + 1).coerceIn(CatalogData.WATCH_LIMIT_MIN, CatalogData.WATCH_LIMIT_MAX)) }
                    )
                }
            }

            // Custom brand categories (> 5 channels sharing the same leading name)
            SettingCard {
                val visibleCustomBrands = brandGroups.take(customBrandVisibleLimit)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Custom brand categories (> 5 channels)",
                            color = CinemaText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Groups channels sharing a leading brand name (e.g. Sony, Colors, Zee) into dedicated Home shelves.",
                            color = CinemaMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvActionButton(
                            label = "Brand Rows: ${if (customBrandRowsEnabled) "ON" else "OFF"}",
                            primary = customBrandRowsEnabled,
                            compact = true,
                            onClick = onToggleCustomBrandRows,
                            modifier = Modifier.focusRequester(brandRowsToggleFocus)
                        )
                        if (customBrandRowsEnabled && disabledBrandGroups.isNotEmpty()) {
                            TvActionButton(
                                label = "Turn All ON",
                                compact = true,
                                onClick = {
                                    onEnableAllBrandGroups()
                                    pendingFocus = brandRowsToggleFocus
                                    focusTick++
                                }
                            )
                        }
                    }
                }
                if (customBrandRowsEnabled) {
                    if (brandGroups.isEmpty()) {
                        Text(
                            text = "Scan playlists first to detect brand groups with more than 5 matching channels.",
                            color = Color(0xFF9E9EAA),
                            fontSize = 11.5.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        SettingDivider()
                        Text(
                            text = "Detected brands (${brandGroups.size})",
                            color = CinemaMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        FixedSettingGrid(items = visibleCustomBrands) { group ->
                            val enabled = !disabledBrandGroups.contains(group.key.lowercase())
                            FixedSettingTile(
                                title = group.name,
                                subtitle = "${group.channels.size} ch",
                                statusText = if (enabled) "ON" else "OFF",
                                active = enabled,
                                onClick = { onToggleBrandGroup(group.key) }
                            )
                        }
                        GridPaginationBar(
                            shownCount = visibleCustomBrands.size,
                            totalCount = brandGroups.size,
                            onMore = { customBrandVisibleLimit += GRID_MORE_STEP },
                            onLess = { customBrandVisibleLimit = INITIAL_GRID_COUNT }
                        )
                    }
                }
            }

            // Max Latency filter option
            SettingCard {
                Text(text = "Channel latency filter", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Working channels are sorted fastest-first. Limit latency to keep only fast-responding streams on Home.",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    latencyOptions.forEach { (value, label) ->
                        TvActionButton(
                            label = label,
                            primary = maxLatencyMs == value,
                            compact = true,
                            onClick = { onSelectMaxLatency(value) }
                        )
                    }
                }
            }
        }

        // TAB 3: PLAYER & REMOTE
        if (activeTab == SettingsTab.PLAYER) {
            SettingCard {
                val activeParts = mutableListOf("Menu", stepLabel(playerStep2Mode))
                if (playerStep3Mode != "none") activeParts.add(stepLabel(playerStep3Mode))
                if (playerStep4Mode != "none") activeParts.add(stepLabel(playerStep4Mode))
                val activeFlowText = activeParts.joinToString(" → ")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Player Down-button controls (4 steps)",
                            color = CinemaText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Step 1 is fixed to Menu. Choose Step 2, optionally enable or skip Step 3 and Step 4, and set overlay stay duration.",
                            color = CinemaMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text(
                        text = activeFlowText,
                        color = Color(0xFFFFB4B8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                SettingDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Step 1", color = CinemaText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(text = "Menu (Fixed)", color = Color(0xFF9E9EAA), fontSize = 12.sp)
                }

                SettingDivider()
                Text(text = "Step 2 · ${stepLabel(playerStep2Mode)}", color = CinemaMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    step2Options.forEach { (value, label) ->
                        TvActionButton(
                            label = label,
                            primary = playerStep2Mode == value,
                            compact = true,
                            onClick = { onSelectPlayerStep2Mode(value) }
                        )
                    }
                }

                SettingDivider()
                Text(text = "Step 3 (optional) · ${stepLabel(playerStep3Mode)}", color = CinemaMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    optionalStepOptions.forEach { (value, label) ->
                        TvActionButton(
                            label = label,
                            primary = playerStep3Mode == value,
                            compact = true,
                            onClick = { onSelectPlayerStep3Mode(value) }
                        )
                    }
                }

                SettingDivider()
                Text(text = "Step 4 (optional) · ${stepLabel(playerStep4Mode)}", color = CinemaMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    optionalStepOptions.forEach { (value, label) ->
                        TvActionButton(
                            label = label,
                            primary = playerStep4Mode == value,
                            compact = true,
                            onClick = { onSelectPlayerStep4Mode(value) }
                        )
                    }
                }

                SettingDivider()
                Text(
                    text = "Controls active duration · ${playerControlsTimeoutSeconds}s",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    controlsTimeoutOptions.forEach { sec ->
                        TvActionButton(
                            label = "${sec}s",
                            primary = playerControlsTimeoutSeconds == sec,
                            compact = true,
                            onClick = { onSelectPlayerControlsTimeoutSeconds(sec) }
                        )
                    }
                }

                SettingDivider()
                Text(
                    text = "Step 2–4 Left / Right · ${if (playerStripNavMode == "confirm") "Move highlight, OK to load" else "Auto-load on Left / Right"}",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Way 1 loads immediately on Left/Right. Way 2 moves the highlight across the strip without loading until you press OK.",
                    color = Color(0xFF9E9EAA),
                    fontSize = 11.5.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvActionButton(
                        label = "Way 1: Auto-load",
                        primary = playerStripNavMode != "confirm",
                        compact = true,
                        onClick = { onSelectPlayerStripNavMode("instant") }
                    )
                    TvActionButton(
                        label = "Way 2: Move, then OK",
                        primary = playerStripNavMode == "confirm",
                        compact = true,
                        onClick = { onSelectPlayerStripNavMode("confirm") }
                    )
                }
            }

            val safeSplitPct = dualViewSplitPct.coerceIn(50, 90)
            val passiveSplitPct = 100 - safeSplitPct
            val safeHintOpacity = remoteHintsOpacity.coerceIn(10, 100)

            SettingCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Dual-Screen split ratio",
                        color = CinemaText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$safeSplitPct / $passiveSplitPct",
                        color = CinemaRed,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Text(
                    text = "Set how wide the active screen is in 2-screen mode. Switching active sides flips this ratio in place.",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(safeSplitPct.toFloat())
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(CinemaRed)
                    )
                    Box(
                        modifier = Modifier
                            .weight(passiveSplitPct.toFloat())
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.24f))
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Active $safeSplitPct%",
                        color = CinemaText.copy(alpha = 0.9f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "Passive $passiveSplitPct%",
                        color = CinemaMuted,
                        fontSize = 11.5.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvActionButton(
                        label = "-5%",
                        compact = true,
                        onClick = { onSetDualViewSplitPct((safeSplitPct - 5).coerceIn(50, 90)) }
                    )
                    TvActionButton(
                        label = "-1%",
                        compact = true,
                        onClick = { onSetDualViewSplitPct((safeSplitPct - 1).coerceIn(50, 90)) }
                    )
                    TvActionButton(
                        label = "+1%",
                        compact = true,
                        onClick = { onSetDualViewSplitPct((safeSplitPct + 1).coerceIn(50, 90)) }
                    )
                    TvActionButton(
                        label = "+5%",
                        compact = true,
                        onClick = { onSetDualViewSplitPct((safeSplitPct + 5).coerceIn(50, 90)) }
                    )
                    TvActionButton(
                        label = "Reset 70/30",
                        primary = safeSplitPct == 70,
                        compact = true,
                        onClick = { onSetDualViewSplitPct(70) }
                    )
                }
            }

            SettingCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Remote hints",
                        color = CinemaText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (showRemoteHints) "On · $safeHintOpacity%" else "Off",
                        color = if (showRemoteHints) CinemaText.copy(alpha = 0.9f) else CinemaMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Text(
                    text = "Control button-key hints across the player, Dual-Screen bar, channel strips, and audio sync panel.",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvActionButton(
                        label = "Show",
                        primary = showRemoteHints,
                        compact = true,
                        onClick = { onSetShowRemoteHints(true) }
                    )
                    TvActionButton(
                        label = "Hide",
                        primary = !showRemoteHints,
                        compact = true,
                        onClick = { onSetShowRemoteHints(false) }
                    )
                }
                SettingDivider()
                Text(
                    text = "Hint opacity",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = if (showRemoteHints) 1f else 0.45f },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(25, 50, 75, 100).forEach { pct ->
                        TvActionButton(
                            label = "$pct%",
                            primary = showRemoteHints && safeHintOpacity == pct,
                            compact = true,
                            onClick = {
                                if (!showRemoteHints) onSetShowRemoteHints(true)
                                onSetRemoteHintsOpacity(pct)
                            }
                        )
                    }
                }
                Text(
                    text = if (showRemoteHints) {
                        "Preview: Left / Right Switch Active ($safeSplitPct/$passiveSplitPct) · OK Play / Pause · Down Menu"
                    } else {
                        "Preview: remote button hints are hidden during playback"
                    },
                    color = Color.White.copy(alpha = if (showRemoteHints) safeHintOpacity / 100f else 0.35f),
                    fontSize = 11.5.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            val safeStartMs = bufferStartMs.coerceIn(800, 4000)
            val safeMaxSec = bufferMaxSec.coerceIn(8, 40)
            val safeSrvTimeout = serverTimeoutSeconds.coerceIn(1, 10)
            val startSecLabel = String.format(Locale.US, "%.1fs", safeStartMs / 1000f)

            SettingCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Playback Buffering & Network",
                        color = CinemaText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$startSecLabel start · ${safeMaxSec}s max",
                        color = Color(0xFFFFB4B8),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Text(
                    text = "Quick presets or manual second pickers up to 40s for weak streams. Applies across all single-screen channels.",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                SettingDivider()
                Text(text = "Buffer preset", color = CinemaMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvActionButton(
                        label = "Fast (1.0s / 12s)",
                        primary = bufferProfile == "fast",
                        compact = true,
                        onClick = {
                            onSelectBufferProfile("fast")
                            onSetBufferStartMs(1000)
                            onSetBufferMaxSec(12)
                        }
                    )
                    TvActionButton(
                        label = "Balanced (1.2s / 18s)",
                        primary = bufferProfile == "balanced",
                        compact = true,
                        onClick = {
                            onSelectBufferProfile("balanced")
                            onSetBufferStartMs(1200)
                            onSetBufferMaxSec(18)
                        }
                    )
                    TvActionButton(
                        label = "Smooth (2.5s / 28s)",
                        primary = bufferProfile == "smooth",
                        compact = true,
                        onClick = {
                            onSelectBufferProfile("smooth")
                            onSetBufferStartMs(2500)
                            onSetBufferMaxSec(28)
                        }
                    )
                    TvActionButton(
                        label = "Custom",
                        primary = bufferProfile == "custom",
                        compact = true,
                        onClick = { onSelectBufferProfile("custom") }
                    )
                }

                SettingDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Start Delay (0.8s – 4.0s)", color = CinemaText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(text = "How much video preloads before playback starts.", color = CinemaMuted, fontSize = 11.sp)
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvActionButton(
                            label = "-0.2s",
                            compact = true,
                            onClick = {
                                val next = (safeStartMs - 200).coerceIn(800, 4000)
                                onSelectBufferProfile("custom")
                                onSetBufferStartMs(next)
                            }
                        )
                        Text(
                            text = startSecLabel,
                            color = CinemaText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        TvActionButton(
                            label = "+0.2s",
                            compact = true,
                            onClick = {
                                val next = (safeStartMs + 200).coerceIn(800, 4000)
                                onSelectBufferProfile("custom")
                                onSetBufferStartMs(next)
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Max Buffer (8s – 40s)", color = CinemaText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(text = "Total buffered ahead in seconds during unstable network.", color = CinemaMuted, fontSize = 11.sp)
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvActionButton(
                            label = "-2s",
                            compact = true,
                            onClick = {
                                val next = (safeMaxSec - 2).coerceIn(8, 40)
                                onSelectBufferProfile("custom")
                                onSetBufferMaxSec(next)
                            }
                        )
                        Text(
                            text = "${safeMaxSec}s",
                            color = CinemaText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        TvActionButton(
                            label = "+2s",
                            compact = true,
                            onClick = {
                                val next = (safeMaxSec + 2).coerceIn(8, 40)
                                onSelectBufferProfile("custom")
                                onSetBufferMaxSec(next)
                            }
                        )
                    }
                }

                SettingDivider()
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvActionButton(
                        label = if (autoBufferBoost) "Auto-expand on stalls: ON" else "Auto-expand on stalls: OFF",
                        primary = autoBufferBoost,
                        compact = true,
                        onClick = { onSetAutoBufferBoost(!autoBufferBoost) }
                    )
                }

                SettingDivider()
                Text(
                    text = "Server wait timeout · ${safeSrvTimeout}s before switching to backup server",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (1..10).forEach { sec ->
                        TvActionButton(
                            label = "${sec}s",
                            primary = safeSrvTimeout == sec,
                            compact = true,
                            onClick = { onSelectServerTimeoutSeconds(sec) }
                        )
                    }
                }

                SettingDivider()
                Text(
                    text = "Default Video Resolution",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "auto" to "Auto (Smart 720p→1080p)",
                        "480" to "480p",
                        "720" to "720p",
                        "1080" to "1080p"
                    ).forEach { (mode, label) ->
                        TvActionButton(
                            label = label,
                            primary = playbackResolutionMode == mode,
                            compact = true,
                            onClick = { onSelectPlaybackResolutionMode(mode) }
                        )
                    }
                }
            }

            SettingCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto Audio Leveling",
                        color = CinemaText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (autoAudioLeveling) "On (Balanced)" else "Off",
                        color = if (autoAudioLeveling) Color(0xFF4ADE80) else CinemaMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "Balances loudness differences between channels automatically so quiet dialogue stays clear without sudden volume spikes.",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvActionButton(
                        label = "On (Balanced TV Leveling)",
                        primary = autoAudioLeveling,
                        compact = true,
                        onClick = { onSetAutoAudioLeveling(true) }
                    )
                    TvActionButton(
                        label = "Off",
                        primary = !autoAudioLeveling,
                        compact = true,
                        onClick = { onSetAutoAudioLeveling(false) }
                    )
                }
            }

            SettingCard {
                Text(
                    text = "Stream error auto-skip",
                    color = CinemaText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Choose how long to wait before skipping an unavailable channel, and which buttons appear on the transparent error card.",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                SettingDivider()
                Text(text = "Skip delay", color = CinemaMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    skipDelayOptions.forEach { sec ->
                        TvActionButton(
                            label = if (sec == 0) "Off" else "${sec}s",
                            primary = errorSkipSeconds == sec,
                            compact = true,
                            onClick = { onSelectErrorSkipSeconds(sec) }
                        )
                    }
                }
                SettingDivider()
                Text(text = "Overlay buttons", color = CinemaMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvActionButton(
                        label = if (showSkipNowButton) "Skip now: ON" else "Skip now: OFF",
                        primary = showSkipNowButton,
                        compact = true,
                        onClick = onToggleShowSkipNowButton
                    )
                    TvActionButton(
                        label = if (showStayHereButton) "Stay here: ON" else "Stay here: OFF",
                        primary = showStayHereButton,
                        compact = true,
                        onClick = onToggleShowStayHereButton
                    )
                }
            }

            SettingCard {
                Text(text = "Google TV Remote & Voice Tips", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                SettingDivider()
                Text(text = "Press Left to expand the navigation rail; press Right or Back to collapse it.", color = CinemaMuted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
                SettingDivider()
                Text(text = "Search uses your TV's default on-screen keyboard and Google TV voice search.", color = CinemaMuted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
                SettingDivider()
                Text(text = "Full screen: Left / Right switches channels within your category before advancing; Down steps through Menu, Step 2, Step 3, and Step 4.", color = CinemaMuted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
            }
        }

        // TAB 4: PROFILE & DATA (Polished Scan Schedule, Separate Profile, Backup & Utilities)
        if (activeTab == SettingsTab.DATA) {
            // Channel scan schedule
            SettingCard {
                val modeText = when (scanMode) {
                    "first_time" -> "First time only"
                    "on_launch" -> "Every launch"
                    else -> "Every ${scanIntervalDays}d"
                }
                val lastScanText = if (lastScanAt > 0L) {
                    SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(lastScanAt))
                } else {
                    "Not scanned yet"
                }
                val nextScanText = when (scanMode) {
                    "on_launch" -> "Next launch"
                    "every_n_days" -> {
                        if (lastScanAt <= 0L) "Due on next launch"
                        else {
                            val leftMs = (lastScanAt + scanIntervalDays * 86_400_000L) - System.currentTimeMillis()
                            val leftDays = kotlin.math.ceil(leftMs.toDouble() / 86_400_000.0).toInt()
                            if (leftDays <= 0) "Due on next launch" else "In ${leftDays}d"
                        }
                    }
                    else -> if (lastScanAt <= 0L) "Pending first scan" else "Completed"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(text = "Channel scan schedule", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Choose when playlists verify live channels in the background.",
                            color = CinemaMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    TvActionButton(
                        label = if (isScanning) "Scanning..." else "Re-scan now",
                        primary = true,
                        compact = true,
                        onClick = onRescanAll
                    )
                }

                SettingDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SummaryMetric(label = "Active schedule", value = modeText, modifier = Modifier.weight(1f))
                    SummaryMetric(label = "Last scanned", value = lastScanText, modifier = Modifier.weight(1f))
                    SummaryMetric(label = "Next check", value = nextScanText, modifier = Modifier.weight(1f))
                }
                SettingDivider()

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvActionButton(
                        label = "First time only",
                        primary = scanMode == "first_time",
                        compact = true,
                        onClick = { onSelectScanMode("first_time") }
                    )
                    TvActionButton(
                        label = "Every launch",
                        primary = scanMode == "on_launch",
                        compact = true,
                        onClick = { onSelectScanMode("on_launch") }
                    )
                    TvActionButton(
                        label = "Every ${scanIntervalDays}d",
                        primary = scanMode == "every_n_days",
                        compact = true,
                        onClick = { onSelectScanMode("every_n_days") }
                    )
                }

                if (scanMode == "every_n_days") {
                    SettingDivider()
                    Text(text = "Repeat interval", color = CinemaMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1, 2, 3, 7, 14, 30).forEach { d ->
                            TvActionButton(
                                label = "${d}d",
                                primary = scanIntervalDays == d,
                                compact = true,
                                onClick = { onSetScanIntervalDays(d) }
                            )
                        }
                        TvActionButton(
                            label = "-1d",
                            compact = true,
                            onClick = { onSetScanIntervalDays((scanIntervalDays - 1).coerceAtLeast(1)) }
                        )
                        TvActionButton(
                            label = "+1d",
                            compact = true,
                            onClick = { onSetScanIntervalDays((scanIntervalDays + 1).coerceAtMost(365)) }
                        )
                    }
                }
            }

            // Optional Separate 2nd Profile
            SettingCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(text = "Separate profile (optional)", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Create a 2nd profile with its own playlists, favorites, and watch lists. Hidden from the sidebar until created.",
                            color = CinemaMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (profile2Enabled) "Status: $profile2Name" else "Status: Not created",
                            color = CinemaText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (profile2Enabled) {
                            Text(
                                text = "$profile2PlaylistsCount playlists · $profile2FavoritesCount fav",
                                color = Color(0xFF9E9EAA),
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }

                SettingDivider()
                if (!profile2Enabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvTextField(
                            value = newProfileName,
                            onValueChange = { newProfileName = it },
                            placeholder = "Profile name (e.g. Profile 2)",
                            modifier = Modifier.weight(1f)
                        )
                        TvActionButton(
                            label = "Create Profile",
                            primary = true,
                            compact = true,
                            accent = IncognitoAccent,
                            onClick = {
                                onCreateProfile2(newProfileName.trim().ifBlank { "Profile 2" })
                                newProfileName = ""
                                pendingFocus = profileActionFocus
                                focusTick++
                            },
                            modifier = Modifier.focusRequester(profileActionFocus)
                        )
                    }
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TvActionButton(
                            label = "Open $profile2Name",
                            primary = true,
                            compact = true,
                            accent = IncognitoAccent,
                            onClick = onOpenProfile2,
                            modifier = Modifier.focusRequester(profileActionFocus)
                        )
                        if (confirmDeleteProfile) {
                            TvActionButton(
                                label = "Confirm Delete",
                                primary = true,
                                compact = true,
                                accent = Color(0xFFDC2626),
                                onClick = {
                                    confirmDeleteProfile = false
                                    onDeleteProfile2()
                                    pendingFocus = profileActionFocus
                                    focusTick++
                                }
                            )
                            TvActionButton(
                                label = "Cancel",
                                compact = true,
                                onClick = {
                                    confirmDeleteProfile = false
                                    pendingFocus = profileActionFocus
                                    focusTick++
                                }
                            )
                        } else {
                            TvActionButton(
                                label = "Delete Profile",
                                compact = true,
                                onClick = {
                                    confirmDeleteProfile = true
                                    pendingFocus = profileActionFocus
                                    focusTick++
                                }
                            )
                        }
                    }
                    SettingDivider()
                    Text(text = "Auto-delete if unused for", color = CinemaMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        autoDeleteOptions.forEach { (days, label) ->
                            TvActionButton(
                                label = label,
                                primary = profile2AutoDeleteDays == days,
                                compact = true,
                                accent = IncognitoAccent,
                                onClick = { onSetProfile2AutoDeleteDays(days) }
                            )
                        }
                    }
                }
            }

            // Backup & Restore Full App Data (100% in-app, zero file manager required)
            SettingCard {
                Text(
                    text = "Backup & Restore Data",
                    color = CinemaText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Saves directly to your TV Downloads folder by default (survives app uninstall). Includes all main & 2nd profile playlists, full scan lists, favorites, hidden items, history, sync offsets, and settings. No external file manager app needed.",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1D1D26))
                        .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Save location: $backupFolderLabel",
                            color = CinemaText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = backupFolderPath,
                            color = CinemaMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (backupFolderSurvivesUninstall) Color(0xFF15803D) else Color(0xFFB45309))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (backupFolderSurvivesUninstall) "SAFE" else "TEMP",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                SettingDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SummaryMetric(label = "Main Playlists", value = "$playlistsCount", modifier = Modifier.weight(1f))
                    SummaryMetric(
                        label = "Scanned / Working",
                        value = "$scannedChannelsCount / $workingChannelsCount",
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetric(label = "Favorites", value = "$favoriteChannelsCount", modifier = Modifier.weight(1f))
                    SummaryMetric(label = "Hidden", value = "$hiddenChannelsCount", modifier = Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SummaryMetric(label = "Main Channels", value = "$channelsCount", modifier = Modifier.weight(1f))
                    SummaryMetric(label = "2nd Profile", value = if (profile2Enabled) profile2Name else "Off", modifier = Modifier.weight(1f))
                    SummaryMetric(label = "P2 Playlists", value = "$profile2PlaylistsCount", modifier = Modifier.weight(1f))
                    SummaryMetric(label = "P2 Channels / Fav", value = "$profile2ChannelsCount / $profile2FavoritesCount", modifier = Modifier.weight(1f))
                }
                SettingDivider()
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvActionButton(
                        label = "Export Data",
                        primary = true,
                        compact = true,
                        onClick = onExportBackup
                    )
                    TvActionButton(
                        label = "Choose Folder",
                        compact = true,
                        onClick = onChooseBackupFolder
                    )
                    TvActionButton(
                        label = "Restore Backup",
                        compact = true,
                        onClick = onImportBackup
                    )
                }
                if (!backupStatusMsg.isNullOrBlank()) {
                    Text(
                        text = backupStatusMsg,
                        color = Color(0xFF4ADE80),
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (!backupErrorMsg.isNullOrBlank()) {
                    Text(
                        text = backupErrorMsg,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            AppUpdatesCard()

            SettingRowCard(
                title = "Refresh program guide (EPG)",
                subtitle = "Updates the running show and time range displayed directly on channel thumbnails.",
                actionLabel = "Refresh EPG",
                onAction = onRefreshEpg
            )

            SettingRowCard(
                title = "Restore default 3 playlists",
                subtitle = "Resets to BDIX IPTV, Mrgify BDIX IPTV, and Rokon IPTV and rescans.",
                actionLabel = "Reset Defaults",
                onAction = onResetDefaultPlaylists
            )

            SettingCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Crash Code & Diagnostics",
                            color = CinemaText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (lastCrashReport != null) {
                                "${lastCrashReport.code}: ${lastCrashReport.summary}"
                            } else {
                                "No crashes recorded. If an unexpected exit ever happens, the crash code and reason appear here."
                            },
                            color = if (lastCrashReport != null) Color(0xFFFDE68A) else CinemaMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (lastCrashReport != null) Color(0xFFDC2626) else Color(0xFF14532D))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = lastCrashReport?.code ?: "HEALTHY",
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (lastCrashReport != null) {
                    SettingDivider()
                    if (lastCrashReport.lastAction.isNotBlank()) {
                        Text(
                            text = "Last action: ${lastCrashReport.lastAction}",
                            color = Color(0xFFBAE6FD),
                            fontSize = 11.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (lastCrashReport.exceptionLine.isNotBlank()) {
                        Text(
                            text = "Error: ${lastCrashReport.exceptionLine}",
                            color = Color(0xFFFCA5A5),
                            fontSize = 11.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TvActionButton(
                            label = "View Crash Code & Trace",
                            primary = true,
                            compact = true,
                            onClick = onViewCrashReport
                        )
                        TvActionButton(
                            label = "Clear Log",
                            compact = true,
                            onClick = onClearCrashReport
                        )
                    }
                }
            }

            SettingCard {
                Text(text = "About & Developer", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "IPTV v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) · Credit: Shahidul Islam · Contact: sirony15@gmail.com",
                    color = CinemaMuted,
                    fontSize = 12.sp
                )
            }
        }
            }
        }
    }
}

@Composable
private fun SettingsCategoryTabButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val fg by animateColorAsState(
        targetValue = when {
            focused -> Color.White
            selected -> Color.White
            else -> Color(0xFF9E9EAA)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "tab_fg"
    )
    val tabShape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    val strokeColor = if (focused) Color.White else SettingsPanelBorder
    val accentBarColor = if (focused) Color.White else CinemaRed

    Box(
        modifier = modifier
            .zIndex(if (selected) 3f else if (focused) 2f else 0f)
            .offset(y = if (selected) 1.dp else 0.dp)
            .clip(tabShape)
            .then(
                if (selected) {
                    Modifier
                        .background(SettingsPanelBg, tabShape)
                        .drawBehind {
                            val strokePx = 1.dp.toPx()
                            val accentPx = 2.5.dp.toPx()
                            // Left & right hairline borders (bottom intentionally open)
                            drawLine(
                                color = strokeColor,
                                start = Offset(strokePx / 2f, 0f),
                                end = Offset(strokePx / 2f, size.height),
                                strokeWidth = strokePx
                            )
                            drawLine(
                                color = strokeColor,
                                start = Offset(size.width - strokePx / 2f, 0f),
                                end = Offset(size.width - strokePx / 2f, size.height),
                                strokeWidth = strokePx
                            )
                            // Top accent highlight bar
                            drawRect(
                                color = accentBarColor,
                                topLeft = Offset.Zero,
                                size = Size(size.width, accentPx)
                            )
                            // Bottom seam mask matching panel surface to erase panel top border
                            drawRect(
                                color = SettingsPanelBg,
                                topLeft = Offset(strokePx, size.height - 2.dp.toPx()),
                                size = Size(size.width - strokePx * 2f, 3.dp.toPx())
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
                start = 16.dp,
                end = 16.dp,
                top = 10.dp,
                bottom = if (selected) 11.dp else 9.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun GridPaginationBar(
    shownCount: Int,
    totalCount: Int,
    onMore: () -> Unit,
    onLess: () -> Unit
) {
    if (totalCount <= INITIAL_GRID_COUNT) return
    val remaining = (totalCount - shownCount).coerceAtLeast(0)
    val nextBatch = minOf(GRID_MORE_STEP, remaining)
    val lessFocus = remember { FocusRequester() }
    val moreFocus = remember { FocusRequester() }
    var handoffTarget by remember { mutableStateOf<String?>(null) }
    var handoffTick by remember { mutableStateOf(0) }

    LaunchedEffect(handoffTick) {
        if (handoffTick == 0) return@LaunchedEffect
        val target = handoffTarget
        handoffTarget = null
        kotlinx.coroutines.delay(40)
        when (target) {
            "more" -> runCatching { moreFocus.requestFocus() }
            "less" -> runCatching { lessFocus.requestFocus() }
        }
    }

    SettingDivider()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Showing $shownCount of $totalCount",
            color = Color(0xFF9E9EAA),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (shownCount > INITIAL_GRID_COUNT) {
                TvActionButton(
                    label = "Show less",
                    compact = true,
                    onClick = {
                        onLess()
                        handoffTarget = "more"
                        handoffTick++
                    },
                    modifier = Modifier.focusRequester(lessFocus)
                )
            }
            if (remaining > 0) {
                TvActionButton(
                    label = "More (+$nextBatch)",
                    compact = true,
                    translucent = true,
                    onClick = {
                        val willExhaust = shownCount + nextBatch >= totalCount
                        onMore()
                        if (willExhaust) {
                            handoffTarget = "less"
                            handoffTick++
                        }
                    },
                    modifier = Modifier.focusRequester(moreFocus)
                )
            }
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            color = Color(0xFF9E9EAA),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Text(
            text = value,
            color = CinemaText,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.06f))
    )
}

@Composable
private fun SettingCard(
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CinemaSurface)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        content()
    }
}

@Composable
private fun SettingRowCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    primary: Boolean = false,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CinemaSurface)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 14.dp)) {
            Text(text = title, color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                color = CinemaMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
            )
        }
        TvActionButton(label = actionLabel, primary = primary, compact = true, onClick = onAction)
    }
}

@Composable
private fun <T> FixedSettingGrid(
    items: List<T>,
    content: @Composable (T) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cols = when {
            maxWidth >= 980.dp -> 4
            maxWidth >= 560.dp -> 3
            else -> 2
        }
        val rows = items.chunked(cols)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { item ->
                        Box(modifier = Modifier.weight(1f)) {
                            content(item)
                        }
                    }
                    repeat(cols - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun FixedSettingTile(
    title: String,
    subtitle: String,
    statusText: String,
    active: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.02f else 1f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "grid_tile_scale"
    )
    val bg by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFFF1F1F1)
            active -> Color(0xFF271619)
            else -> Color(0xFF1C1C23)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "grid_tile_bg"
    )
    val titleColor by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFF0F0F0F)
            active -> Color.White
            else -> Color(0xFFD6D6E2)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "grid_tile_fg"
    )
    val subColor by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFF3F3F46)
            active -> Color.White.copy(alpha = 0.80f)
            else -> Color(0xFF9E9EAA)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "grid_tile_sub"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            focused -> Color.White
            active -> CinemaRed.copy(alpha = 0.72f)
            else -> Color.White.copy(alpha = 0.10f)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "grid_tile_border"
    )
    val badgeBg = when {
        focused -> Color(0xFF111116)
        active -> CinemaRed
        else -> Color(0xFF2C2C36)
    }
    val badgeFg = when {
        focused || active -> Color.White
        else -> Color(0xFF9E9EAA)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = titleColor,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = subColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .width(64.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(badgeBg)
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = statusText,
                color = badgeFg,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}
