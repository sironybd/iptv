package com.cinemahub.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.EpgProgram
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.data.ScanProgress
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaSurface
import com.cinemahub.tv.ui.theme.CinemaText

private const val HOME_ROW_INITIAL = 20
private const val HOME_ROW_STEP = 10

@Composable
fun HomeIptvScreen(
    workingChannels: List<IptvChannel>,
    favoriteChannels: List<IptvChannel>,
    recentChannels: List<IptvChannel>,
    frequentChannels: List<IptvChannel>,
    brandGroups: List<CatalogData.BrandGroup> = emptyList(),
    watchCounts: Map<String, Int>,
    favoriteIds: Set<String>,
    hiddenCount: Int,
    filteredByLatencyCount: Int,
    filteredByLanguageCount: Int,
    maxLatencyMs: Int,
    thumbnailSize: String,
    epgMap: Map<String, List<EpgProgram>>,
    selectedCategory: String,
    scanProgress: ScanProgress,
    isLoadingInitial: Boolean = false,
    nowTick: Long,
    entryFocusTick: Int = 0,
    showFavoritesRow: Boolean = true,
    showFrequentRow: Boolean = true,
    showRecentRow: Boolean = true,
    showCategoryRows: Boolean = true,
    customBrandRowsEnabled: Boolean = true,
    disabledBrandGroups: Set<String> = emptySet(),
    recentWatchLimit: Int = CatalogData.MAX_RECENT_DISPLAY,
    frequentWatchLimit: Int = CatalogData.MAX_FREQUENT_DEFAULT,
    pendingFocusChannelId: String? = null,
    onConsumePendingFocus: () -> Unit = {},
    activeFilterType: String? = null,
    activeFilterKey: String? = null,
    activeFilterLabel: String? = null,
    onClearSidebarFilter: () -> Unit = {},
    onLockSidebarFocus: (Boolean) -> Unit = {},
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    onVoiceSearch: () -> Unit = {},
    onSelectCategory: (String) -> Unit,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onHideChannel: (String) -> Unit = {},
    onRemoveRecent: (String) -> Unit,
    onRemoveFrequent: (String) -> Unit,
    onCancelScan: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenSettings: () -> Unit,
    onRescanAll: () -> Unit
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
    val cardWidth = when {
        isSmall -> 202.dp
        isLarge -> 324.dp
        else -> 248.dp
    }
    val searchPageSize = when {
        isSmall -> 24
        isLarge -> 12
        else -> 18
    }

    val searchFocusRequester = remember { FocusRequester() }
    val voiceFallbackFocus = remember { FocusRequester() }
    val homeListState = rememberLazyListState()
    val cardRequesters = remember { HashMap<String, FocusRequester>() }
    val shelfRowStates = remember { HashMap<String, LazyListState>() }
    val shelfLimits = remember { mutableStateMapOf<String, Int>() }
    fun requesterFor(key: String): FocusRequester = cardRequesters.getOrPut(key) { FocusRequester() }
    fun rowStateFor(key: String): LazyListState = shelfRowStates.getOrPut(key) { LazyListState() }

    var searchVisibleLimit by remember(selectedCategory, maxLatencyMs, thumbnailSize, searchQuery) {
        mutableIntStateOf(searchPageSize)
    }
    var menuTarget by remember { mutableStateOf<Triple<IptvChannel, String, Pair<String, List<String>>>?>(null) }
    var pendingRestoreKeys by remember { mutableStateOf<List<String>>(emptyList()) }
    var restoreTick by remember { mutableIntStateOf(0) }
    var skipNextRestore by remember { mutableStateOf(false) }
    var wasScanning by remember { mutableStateOf(scanProgress.active) }
    var scanStopFocused by remember { mutableStateOf(false) }

    fun pickNeighborId(orderedIds: List<String>, targetId: String): String? {
        val idx = orderedIds.indexOf(targetId)
        if (idx < 0) return orderedIds.firstOrNull()
        return orderedIds.getOrNull(idx + 1) ?: orderedIds.getOrNull(idx - 1)
    }

    LaunchedEffect(menuTarget) {
        onLockSidebarFocus(menuTarget != null)
    }

    LaunchedEffect(entryFocusTick, pendingFocusChannelId) {
        if (entryFocusTick > 0 && pendingFocusChannelId.isNullOrBlank()) {
            androidx.compose.runtime.withFrameNanos { }
            runCatching { voiceFallbackFocus.requestFocus() }
        }
    }

    LaunchedEffect(scanProgress.active) {
        if (wasScanning && !scanProgress.active && scanStopFocused) {
            scanStopFocused = false
            onLockSidebarFocus(true)
            androidx.compose.runtime.withFrameNanos { }
            kotlinx.coroutines.delay(24)
            runCatching { voiceFallbackFocus.requestFocus() }
            kotlinx.coroutines.delay(180)
            onLockSidebarFocus(menuTarget != null)
        }
        wasScanning = scanProgress.active
        if (!scanProgress.active) scanStopFocused = false
    }

    LaunchedEffect(restoreTick) {
        if (restoreTick == 0) return@LaunchedEffect
        val keys = pendingRestoreKeys
        pendingRestoreKeys = emptyList()
        onLockSidebarFocus(true)
        androidx.compose.runtime.withFrameNanos { }
        kotlinx.coroutines.delay(24)
        var restored = false
        for (key in keys) {
            val req = cardRequesters[key]
            if (req != null && runCatching { req.requestFocus() }.isSuccess) {
                restored = true
                break
            }
        }
        if (!restored) {
            runCatching { voiceFallbackFocus.requestFocus() }
        }
        kotlinx.coroutines.delay(140)
        onLockSidebarFocus(menuTarget != null)
    }

    val (displayCategories, categoryMap, _) = remember(workingChannels) {
        CatalogData.buildDisplayCategories(workingChannels)
    }
    val channelsByCategory = remember(workingChannels, categoryMap) {
        val grouped = LinkedHashMap<String, MutableList<IptvChannel>>()
        for (cat in displayCategories) grouped[cat] = ArrayList()
        for (ch in workingChannels) {
            val cat = CatalogData.effectiveCategory(ch, categoryMap)
            grouped.getOrPut(cat) { ArrayList() }.add(ch)
        }
        grouped
    }

    val categories = remember(displayCategories) {
        listOf("All") + displayCategories
    }
    val activeCategory = if (selectedCategory == "All" || categories.contains(selectedCategory)) {
        selectedCategory
    } else {
        "All"
    }

    val trimmedQuery = searchQuery.trim().lowercase()
    val searchFiltered = remember(workingChannels, activeCategory, categoryMap, trimmedQuery) {
        if (trimmedQuery.isEmpty()) emptyList()
        else {
            val byCat = if (activeCategory == "All") workingChannels
            else workingChannels.filter { CatalogData.effectiveCategory(it, categoryMap) == activeCategory }
            byCat.filter {
                it.name.lowercase().contains(trimmedQuery) ||
                    it.category.lowercase().contains(trimmedQuery) ||
                    it.playlistName.lowercase().contains(trimmedQuery)
            }
        }
    }

    val visibleCategoryNames = remember(displayCategories, activeCategory, channelsByCategory) {
        if (activeCategory == "All") {
            displayCategories.filter { !channelsByCategory[it].isNullOrEmpty() }
        } else {
            if (!channelsByCategory[activeCategory].isNullOrEmpty()) listOf(activeCategory) else emptyList()
        }
    }

    val safeRecentLimit = recentWatchLimit.coerceIn(CatalogData.WATCH_LIMIT_MIN, CatalogData.WATCH_LIMIT_MAX)
    val safeFrequentLimit = frequentWatchLimit.coerceIn(CatalogData.WATCH_LIMIT_MIN, CatalogData.WATCH_LIMIT_MAX)
    val cappedRecent = remember(recentChannels, safeRecentLimit) {
        recentChannels.take(safeRecentLimit)
    }
    val cappedFrequent = remember(frequentChannels, safeFrequentLimit) {
        frequentChannels.take(safeFrequentLimit)
    }

    val visibleBrandGroups = remember(brandGroups, customBrandRowsEnabled, disabledBrandGroups) {
        if (!customBrandRowsEnabled) emptyList()
        else brandGroups.filterNot { disabledBrandGroups.contains(it.key) }
    }

    val orderedShelves = remember(
        activeCategory, showFavoritesRow, favoriteChannels,
        showFrequentRow, cappedFrequent, showRecentRow, cappedRecent,
        visibleBrandGroups, showCategoryRows, visibleCategoryNames, channelsByCategory
    ) {
        val out = ArrayList<Pair<String, List<String>>>()
        if (activeCategory == "All") {
            if (showFavoritesRow && favoriteChannels.isNotEmpty()) {
                out.add("fav" to favoriteChannels.map { it.id })
            }
            if (showFrequentRow && cappedFrequent.isNotEmpty()) {
                out.add("freq" to cappedFrequent.map { it.id })
            }
            if (showRecentRow && cappedRecent.isNotEmpty()) {
                out.add("recent" to cappedRecent.map { it.id })
            }
            for (g in visibleBrandGroups) {
                if (g.channels.isNotEmpty()) {
                    out.add("brand_${g.key}" to g.channels.map { it.id })
                }
            }
        }
        if (showCategoryRows) {
            for (cat in visibleCategoryNames) {
                val ids = channelsByCategory[cat].orEmpty().map { it.id }
                if (ids.isNotEmpty()) out.add("cat_$cat" to ids)
            }
        }
        out
    }

    LaunchedEffect(pendingFocusChannelId, orderedShelves, activeFilterType, trimmedQuery) {
        val targetId = pendingFocusChannelId ?: return@LaunchedEffect
        if (targetId.isBlank()) {
            onConsumePendingFocus()
            return@LaunchedEffect
        }
        // Only perform shelf scroll/focus when in standard Home browse view
        if (trimmedQuery.isNotEmpty()) {
            val idx = searchFiltered.indexOfFirst { it.id == targetId }
            if (idx >= 0) {
                onLockSidebarFocus(true)
                if (idx >= searchVisibleLimit) searchVisibleLimit = idx + searchPageSize
                androidx.compose.runtime.withFrameNanos { }
                kotlinx.coroutines.delay(40)
                runCatching { cardRequesters["search_$targetId"]?.requestFocus() }
                onLockSidebarFocus(menuTarget != null)
            }
            onConsumePendingFocus()
            return@LaunchedEffect
        }
        if (activeFilterType != null && activeFilterKey != null) {
            val targetKey = activeFilterKey.trim().lowercase()
            val list = when (activeFilterType) {
                "brand" -> workingChannels.filter {
                    CatalogData.extractBrandKey(it.name)?.equals(targetKey, ignoreCase = true) == true
                }
                "cat" -> workingChannels.filter {
                    it.category.trim().lowercase().ifBlank { "other" } == targetKey.ifBlank { "other" }
                }
                else -> emptyList()
            }
            val idx = list.indexOfFirst { it.id == targetId }
            if (idx >= 0) {
                onLockSidebarFocus(true)
                val rowIdx = (idx / colCount) + 2 // header + pinned_filter_header
                runCatching { homeListState.scrollToItem(rowIdx) }
                androidx.compose.runtime.withFrameNanos { }
                kotlinx.coroutines.delay(50)
                runCatching { cardRequesters["pinned_$targetId"]?.requestFocus() }
                onLockSidebarFocus(menuTarget != null)
            }
            onConsumePendingFocus()
            return@LaunchedEffect
        }
        // Prefer the channel's own category shelf ("cat_<cat>"), falling back to any matching shelf
        val preferredShelfIdx = orderedShelves.indexOfFirst { (sKey, ids) ->
            sKey.startsWith("cat_") && ids.contains(targetId)
        }
        val shelfIdx = if (preferredShelfIdx >= 0) {
            preferredShelfIdx
        } else {
            orderedShelves.indexOfFirst { (_, ids) -> ids.contains(targetId) }
        }
        if (shelfIdx < 0) {
            onConsumePendingFocus()
            return@LaunchedEffect
        }
        val (shelfKey, shelfIds) = orderedShelves[shelfIdx]
        val cardIdx = shelfIds.indexOf(targetId).coerceAtLeast(0)
        onLockSidebarFocus(true)
        // Expand row batch limit so the target card is actually composed inside LazyRow
        val neededLimit = cardIdx + HOME_ROW_STEP
        val currentLimit = shelfLimits[shelfKey] ?: HOME_ROW_INITIAL
        if (neededLimit > currentLimit) {
            shelfLimits[shelfKey] = neededLimit
        }
        // Outer LazyColumn index: 0 is "header", then orderedShelves sequentially
        val outerItemIdx = shelfIdx + 1
        runCatching { homeListState.scrollToItem(outerItemIdx) }
        androidx.compose.runtime.withFrameNanos { }
        kotlinx.coroutines.delay(40)
        val rowState = rowStateFor(shelfKey)
        runCatching { rowState.scrollToItem((cardIdx - 1).coerceAtLeast(0)) }
        var focused = false
        for (attempt in 0 until 6) {
            androidx.compose.runtime.withFrameNanos { }
            if (attempt > 0) kotlinx.coroutines.delay(35)
            val req = cardRequesters["${shelfKey}_$targetId"]
            if (req != null && runCatching { req.requestFocus() }.isSuccess) {
                focused = true
                break
            }
        }
        if (!focused) {
            runCatching { rowState.scrollToItem(cardIdx) }
            androidx.compose.runtime.withFrameNanos { }
            runCatching { cardRequesters["${shelfKey}_$targetId"]?.requestFocus() }
        }
        kotlinx.coroutines.delay(120)
        onLockSidebarFocus(menuTarget != null)
        onConsumePendingFocus()
    }

    fun scheduleRestore(shelfKey: String, removedOrTargetId: String?, shelfIds: List<String>, removing: Boolean) {
        onLockSidebarFocus(true)
        val candidates = ArrayList<String>()
        if (removedOrTargetId != null) {
            if (!removing) {
                candidates.add("${shelfKey}_$removedOrTargetId")
            } else {
                val neighbor = pickNeighborId(shelfIds, removedOrTargetId)
                if (neighbor != null) {
                    candidates.add("${shelfKey}_$neighbor")
                } else {
                    val shelfIdx = orderedShelves.indexOfFirst { it.first == shelfKey }
                    if (shelfIdx >= 0) {
                        for (i in (shelfIdx + 1) until orderedShelves.size) {
                            val nextId = orderedShelves[i].second.firstOrNull { it != removedOrTargetId }
                            if (nextId != null) {
                                candidates.add("${orderedShelves[i].first}_$nextId")
                                break
                            }
                        }
                        for (i in (shelfIdx - 1) downTo 0) {
                            val prevId = orderedShelves[i].second.firstOrNull { it != removedOrTargetId }
                            if (prevId != null) {
                                candidates.add("${orderedShelves[i].first}_$prevId")
                                break
                            }
                        }
                    }
                }
            }
        }
        for (c in candidates) {
            if (cardRequesters[c]?.let { runCatching { it.requestFocus() }.isSuccess } == true) {
                break
            }
        }
        pendingRestoreKeys = candidates
        restoreTick++
    }

    val pinnedFilteredChannels = remember(activeFilterType, activeFilterKey, workingChannels) {
        when (activeFilterType) {
            "brand" -> {
                val targetKey = (activeFilterKey ?: "").trim().lowercase()
                workingChannels.filter {
                    CatalogData.extractBrandKey(it.name)?.equals(targetKey, ignoreCase = true) == true
                }
            }
            "cat" -> {
                val targetKey = (activeFilterKey ?: "").trim().lowercase().ifBlank { "other" }
                workingChannels.filter {
                    it.category.trim().lowercase().ifBlank { "other" } == targetKey
                }
            }
            else -> emptyList()
        }
    }

    val anyPersonalRowVisible = activeCategory == "All" && (
        (showFavoritesRow && favoriteChannels.isNotEmpty()) ||
            (showFrequentRow && cappedFrequent.isNotEmpty()) ||
            (showRecentRow && cappedRecent.isNotEmpty()) ||
            visibleBrandGroups.isNotEmpty()
        )
    val anyCategoryRowVisible = showCategoryRows && visibleCategoryNames.isNotEmpty()
    val allRowsDisabled = !showFavoritesRow && !showFrequentRow && !showRecentRow && !showCategoryRows && !customBrandRowsEnabled

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = homeListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "header") {
                Column(
                    modifier = Modifier.padding(start = 24.dp, end = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // YouTube-style top bar with Search + Voice directly on the Main page
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "IPTV",
                                color = CinemaText,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val subtitle = buildString {
                                append("${workingChannels.size} live")
                                if (maxLatencyMs > 0) append(" · ≤${maxLatencyMs}ms")
                            }
                            Text(
                                text = subtitle,
                                color = CinemaMuted,
                                fontSize = 11.sp
                            )
                        }

                        TvTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = "Press OK to search live channels...",
                            imeAction = ImeAction.Search,
                            focusRequester = searchFocusRequester,
                            modifier = Modifier.weight(1f)
                        )

                        if (searchQuery.isNotEmpty()) {
                            TvActionButton(
                                label = "Clear",
                                compact = true,
                                onClick = {
                                    onSearchQueryChange("")
                                    runCatching { searchFocusRequester.requestFocus() }
                                }
                            )
                        }
                        TvActionButton(
                            label = "Voice",
                            primary = true,
                            compact = true,
                            onClick = onVoiceSearch,
                            modifier = Modifier.focusRequester(voiceFallbackFocus)
                        )
                        TvActionButton(label = "Scan", compact = true, onClick = onRescanAll)
                        TvActionButton(label = "Playlists", compact = true, onClick = onOpenPlaylists)
                    }

                    if (scanProgress.active) {
                        ScanProgressBanner(
                            label = scanProgress.label,
                            checked = scanProgress.checked,
                            total = scanProgress.total,
                            onCancel = {
                                scanStopFocused = true
                                onLockSidebarFocus(true)
                                onCancelScan()
                            },
                            onCancelFocusChanged = { scanStopFocused = it }
                        )
                    }
                }
            }

            if (trimmedQuery.isNotEmpty()) {
                item(key = "search_header") {
                    Text(
                        text = "Search Results (${searchFiltered.size})",
                        color = CinemaText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 24.dp, end = 28.dp)
                    )
                }

                if (searchFiltered.isEmpty()) {
                    item(key = "search_empty") {
                        Box(modifier = Modifier.padding(start = 24.dp, end = 28.dp)) {
                            EmptyNoticeCard(
                                title = "No live channels match \"$searchQuery\"",
                                message = "Try searching inside Playlists to also find offline or hidden channels.",
                                actionLabel = "Open Playlists",
                                onAction = onOpenPlaylists
                            )
                        }
                    }
                } else {
                    val rows = searchFiltered.take(searchVisibleLimit).chunked(colCount)
                    items(rows.size, key = { idx -> "srow_$idx" }) { rowIdx ->
                        val rowItems = rows[rowIdx]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 28.dp, top = 2.dp, bottom = 4.dp)
                                .focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(spacing)
                        ) {
                            rowItems.forEach { ch ->
                                val epg = remember(ch.id, epgMap, nowTick) { CatalogData.findEpgSnapshot(ch, epgMap, nowTick) }
                                val searchIds = remember(searchFiltered, searchVisibleLimit) {
                                    searchFiltered.take(searchVisibleLimit).map { it.id }
                                }
                                YouTubeChannelCard(
                                    channel = ch,
                                    isFavorite = favoriteIds.contains(ch.id),
                                    epg = epg,
                                    small = isSmall,
                                    size = thumbnailSize,
                                    onWatch = { onWatchChannel(ch) },
                                    onToggleFavorite = { onToggleFavorite(ch.id) },
                                    onLongPress = {
                                        skipNextRestore = false
                                        menuTarget = Triple(ch, "working", "search" to searchIds)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(requesterFor("search_${ch.id}"))
                                )
                            }
                            repeat((colCount - rowItems.size).coerceAtLeast(0)) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    if (searchFiltered.size > searchVisibleLimit) {
                        item(key = "search_more") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                TvActionButton(
                                    label = "Show More (${searchFiltered.size - searchVisibleLimit} left)",
                                    onClick = { searchVisibleLimit += searchPageSize }
                                )
                            }
                        }
                    }
                }
            } else if (activeFilterType != null && activeFilterKey != null) {
                item(key = "pinned_filter_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 28.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = activeFilterLabel ?: activeFilterKey,
                                color = CinemaText,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${pinnedFilteredChannels.size} channel(s) · Selected from sidebar",
                                color = CinemaMuted,
                                fontSize = 12.sp
                            )
                        }
                        TvActionButton(
                            label = "Show All Home",
                            compact = true,
                            onClick = {
                                onClearSidebarFilter()
                                runCatching { voiceFallbackFocus.requestFocus() }
                            }
                        )
                    }
                }

                if (pinnedFilteredChannels.isEmpty()) {
                    item(key = "pinned_filter_empty") {
                        Box(modifier = Modifier.padding(start = 24.dp, end = 28.dp)) {
                            EmptyNoticeCard(
                                title = "No live channels in ${activeFilterLabel ?: activeFilterKey}",
                                message = "Check Languages or Categories in Settings, or return to all Home channels.",
                                actionLabel = "Show All Home",
                                onAction = onClearSidebarFilter
                            )
                        }
                    }
                } else {
                    val pinnedRows = pinnedFilteredChannels.chunked(colCount)
                    val pinnedIds = pinnedFilteredChannels.map { it.id }
                    items(pinnedRows.size, key = { idx -> "prow_$idx" }) { rowIdx ->
                        val rowItems = pinnedRows[rowIdx]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 28.dp, top = 2.dp, bottom = 4.dp)
                                .focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(spacing)
                        ) {
                            rowItems.forEach { ch ->
                                val epg = remember(ch.id, epgMap, nowTick) { CatalogData.findEpgSnapshot(ch, epgMap, nowTick) }
                                YouTubeChannelCard(
                                    channel = ch,
                                    isFavorite = favoriteIds.contains(ch.id),
                                    epg = epg,
                                    small = isSmall,
                                    size = thumbnailSize,
                                    onWatch = { onWatchChannel(ch) },
                                    onToggleFavorite = { onToggleFavorite(ch.id) },
                                    onLongPress = {
                                        skipNextRestore = false
                                        menuTarget = Triple(ch, "working", "pinned" to pinnedIds)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(requesterFor("pinned_${ch.id}"))
                                )
                            }
                            repeat((colCount - rowItems.size).coerceAtLeast(0)) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                // 1. Favorites horizontal shelf (ON/OFF in Settings)
                if (activeCategory == "All" && showFavoritesRow && favoriteChannels.isNotEmpty()) {
                    item(key = "shelf_favorites") {
                        HorizontalChannelShelf(
                            shelfKey = "fav",
                            title = "Favorites",
                            channels = favoriteChannels,
                            favoriteIds = favoriteIds,
                            epgMap = epgMap,
                            nowTick = nowTick,
                            small = isSmall,
                            size = thumbnailSize,
                            cardWidth = cardWidth,
                            spacing = spacing,
                            rowState = rowStateFor("fav"),
                            externalLimit = shelfLimits["fav"],
                            onLimitChange = { shelfLimits["fav"] = it },
                            actionLabel = if (favoriteChannels.size > HOME_ROW_INITIAL) "View All (${favoriteChannels.size})" else null,
                            onAction = if (favoriteChannels.size > HOME_ROW_INITIAL) onOpenFavorites else null,
                            onWatchChannel = onWatchChannel,
                            onToggleFavorite = onToggleFavorite,
                            requesterFor = ::requesterFor,
                            onLongPress = { ch ->
                                skipNextRestore = false
                                menuTarget = Triple(ch, "fav", "fav" to favoriteChannels.map { it.id })
                            }
                        )
                    }
                }

                // 2. Frequently Watched horizontal shelf (ON/OFF in Settings, configurable limit)
                if (activeCategory == "All" && showFrequentRow && cappedFrequent.isNotEmpty()) {
                    item(key = "shelf_frequent") {
                        HorizontalChannelShelf(
                            shelfKey = "freq",
                            title = "Frequently Watched",
                            subtitle = "Limit $safeFrequentLimit · Hold OK",
                            channels = cappedFrequent,
                            favoriteIds = favoriteIds,
                            epgMap = epgMap,
                            nowTick = nowTick,
                            small = isSmall,
                            size = thumbnailSize,
                            cardWidth = cardWidth,
                            spacing = spacing,
                            initialLimit = safeFrequentLimit,
                            rowState = rowStateFor("freq"),
                            externalLimit = shelfLimits["freq"],
                            onLimitChange = { shelfLimits["freq"] = it },
                            subtitleExtraFor = { ch ->
                                val count = watchCounts[ch.id] ?: 0
                                if (count > 0) "${count}× watched" else null
                            },
                            onWatchChannel = onWatchChannel,
                            onToggleFavorite = onToggleFavorite,
                            requesterFor = ::requesterFor,
                            onLongPress = { ch ->
                                skipNextRestore = false
                                menuTarget = Triple(ch, "frequent", "freq" to cappedFrequent.map { it.id })
                            }
                        )
                    }
                }

                // 3. Recently Watched horizontal shelf (ON/OFF in Settings, configurable limit)
                if (activeCategory == "All" && showRecentRow && cappedRecent.isNotEmpty()) {
                    item(key = "shelf_recent") {
                        HorizontalChannelShelf(
                            shelfKey = "recent",
                            title = "Recently Watched",
                            subtitle = "Limit $safeRecentLimit · Hold OK",
                            channels = cappedRecent,
                            favoriteIds = favoriteIds,
                            epgMap = epgMap,
                            nowTick = nowTick,
                            small = isSmall,
                            size = thumbnailSize,
                            cardWidth = cardWidth,
                            spacing = spacing,
                            initialLimit = safeRecentLimit,
                            rowState = rowStateFor("recent"),
                            externalLimit = shelfLimits["recent"],
                            onLimitChange = { shelfLimits["recent"] = it },
                            onWatchChannel = onWatchChannel,
                            onToggleFavorite = onToggleFavorite,
                            requesterFor = ::requesterFor,
                            onLongPress = { ch ->
                                skipNextRestore = false
                                menuTarget = Triple(ch, "recent", "recent" to cappedRecent.map { it.id })
                            }
                        )
                    }
                }

                // 3.5. Custom brand-name horizontal shelves (> 5 channels sharing the same leading name)
                if (activeCategory == "All" && visibleBrandGroups.isNotEmpty()) {
                    items(visibleBrandGroups, key = { bg -> "shelf_brand_${bg.key}" }) { group ->
                        val sKey = "brand_${group.key}"
                        HorizontalChannelShelf(
                            shelfKey = sKey,
                            title = group.name,
                            subtitle = "Brand group",
                            channels = group.channels,
                            favoriteIds = favoriteIds,
                            epgMap = epgMap,
                            nowTick = nowTick,
                            small = isSmall,
                            size = thumbnailSize,
                            cardWidth = cardWidth,
                            spacing = spacing,
                            rowState = rowStateFor(sKey),
                            externalLimit = shelfLimits[sKey],
                            onLimitChange = { shelfLimits[sKey] = it },
                            onWatchChannel = onWatchChannel,
                            onToggleFavorite = onToggleFavorite,
                            requesterFor = ::requesterFor,
                            onLongPress = { ch ->
                                skipNextRestore = false
                                menuTarget = Triple(ch, "working", sKey to group.channels.map { it.id })
                            }
                        )
                    }
                }

                // 4. Category horizontal shelves (one scrollable row per category; > 10 channels else "Other")
                if (showCategoryRows) {
                    if (visibleCategoryNames.isNotEmpty()) {
                        items(visibleCategoryNames, key = { cat -> "shelf_cat_$cat" }) { cat ->
                            val catChannels = channelsByCategory[cat].orEmpty()
                            val sKey = "cat_$cat"
                            HorizontalChannelShelf(
                                shelfKey = sKey,
                                title = cat,
                                channels = catChannels,
                                favoriteIds = favoriteIds,
                                epgMap = epgMap,
                                nowTick = nowTick,
                                small = isSmall,
                                size = thumbnailSize,
                                cardWidth = cardWidth,
                                spacing = spacing,
                                rowState = rowStateFor(sKey),
                                externalLimit = shelfLimits[sKey],
                                onLimitChange = { shelfLimits[sKey] = it },
                                onWatchChannel = onWatchChannel,
                                onToggleFavorite = onToggleFavorite,
                                requesterFor = ::requesterFor,
                                onLongPress = { ch ->
                                    skipNextRestore = false
                                    menuTarget = Triple(ch, "working", sKey to catChannels.map { it.id })
                                }
                            )
                        }
                    } else if (!anyPersonalRowVisible) {
                        item(key = "empty_home") {
                            Box(modifier = Modifier.padding(start = 24.dp, end = 28.dp)) {
                                EmptyNoticeCard(
                                    title = when {
                                        isLoadingInitial -> "Loading your saved channels..."
                                        scanProgress.active -> "Scanning playlists for live channels..."
                                        filteredByLanguageCount > 0 -> "No channels match your selected languages"
                                        filteredByLatencyCount > 0 -> "No channels meet your latency limit"
                                        else -> "No working channels ready yet"
                                    },
                                    message = when {
                                        isLoadingInitial -> "Restoring cached playlists and live stream statuses."
                                        scanProgress.active -> "Fastest working channels appear here first. Live show schedules appear directly on each thumbnail."
                                        filteredByLanguageCount > 0 -> "Open Settings → Languages to include more languages or show All Languages."
                                        filteredByLatencyCount > 0 -> "Adjust your channel latency limit in Settings to display more working channels."
                                        else -> "Scan your playlists or open Playlists to inspect offline streams."
                                    },
                                    actionLabel = when {
                                        isLoadingInitial || scanProgress.active -> null
                                        filteredByLanguageCount > 0 || filteredByLatencyCount > 0 -> "Open Settings"
                                        else -> "Scan playlists"
                                    },
                                    onAction = when {
                                        isLoadingInitial || scanProgress.active -> null
                                        filteredByLanguageCount > 0 || filteredByLatencyCount > 0 -> onOpenSettings
                                        else -> onRescanAll
                                    }
                                )
                            }
                        }
                    }
                } else if (allRowsDisabled || (!anyPersonalRowVisible && !anyCategoryRowVisible)) {
                    item(key = "rows_hidden") {
                        Box(modifier = Modifier.padding(start = 24.dp, end = 28.dp)) {
                            EmptyNoticeCard(
                                title = if (allRowsDisabled) "All Home rows are turned off" else "No channels to show in enabled rows",
                                message = "Turn on Favorites, Frequently Watched, Recently Watched, Brand Rows, or Category Rows in Settings.",
                                actionLabel = "Open Settings",
                                onAction = onOpenSettings
                            )
                        }
                    }
                }

                // Compact footer summary when channels are filtered/offline
                if (workingChannels.isNotEmpty() && (filteredByLanguageCount > 0 || filteredByLatencyCount > 0 || hiddenCount > 0)) {
                    item(key = "footer_meta") {
                        val meta = buildString {
                            if (filteredByLanguageCount > 0) append("$filteredByLanguageCount filtered by language")
                            if (filteredByLatencyCount > 0) {
                                if (isNotEmpty()) append(" · ")
                                append("$filteredByLatencyCount slower hidden")
                            }
                            if (hiddenCount > 0) {
                                if (isNotEmpty()) append(" · ")
                                append("$hiddenCount offline in Playlists")
                            }
                        }
                        Text(
                            text = meta,
                            color = CinemaMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 24.dp, end = 28.dp, top = 4.dp, bottom = 6.dp)
                        )
                    }
                }
            }
        }

        menuTarget?.let { (ch, source, shelfInfo) ->
            val (shelfKey, shelfIds) = shelfInfo
            val isFavNow = favoriteIds.contains(ch.id)
            var actionHandled = false
            ChannelActionDialog(
                channel = ch,
                isFavorite = isFavNow,
                onPlay = {
                    actionHandled = true
                    skipNextRestore = true
                    onWatchChannel(ch)
                },
                onToggleFavorite = {
                    actionHandled = true
                    val removingFromFav = source == "fav" && isFavNow
                    scheduleRestore(shelfKey, ch.id, shelfIds, removing = removingFromFav)
                    onToggleFavorite(ch.id)
                },
                onRemoveRecent = if (source == "recent") ({
                    actionHandled = true
                    scheduleRestore(shelfKey, ch.id, shelfIds, removing = true)
                    onRemoveRecent(ch.id)
                }) else null,
                onRemoveFrequent = if (source == "frequent") ({
                    actionHandled = true
                    scheduleRestore(shelfKey, ch.id, shelfIds, removing = true)
                    onRemoveFrequent(ch.id)
                }) else null,
                onHide = {
                    actionHandled = true
                    scheduleRestore(shelfKey, ch.id, shelfIds, removing = true)
                    onHideChannel(ch.id)
                },
                onDismiss = {
                    if (!actionHandled && !skipNextRestore) {
                        scheduleRestore(shelfKey, ch.id, shelfIds, removing = false)
                    }
                    menuTarget = null
                }
            )
        }
    }
}

@Composable
private fun HorizontalChannelShelf(
    shelfKey: String,
    title: String,
    subtitle: String? = null,
    channels: List<IptvChannel>,
    favoriteIds: Set<String>,
    epgMap: Map<String, List<EpgProgram>>,
    nowTick: Long,
    small: Boolean,
    size: String = if (small) "small" else "medium",
    cardWidth: Dp,
    spacing: Dp,
    initialLimit: Int = HOME_ROW_INITIAL,
    stepSize: Int = HOME_ROW_STEP,
    rowState: LazyListState = rememberLazyListState(),
    externalLimit: Int? = null,
    onLimitChange: ((Int) -> Unit)? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    subtitleExtraFor: ((IptvChannel) -> String?)? = null,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    requesterFor: ((String) -> FocusRequester)? = null,
    onLongPress: (IptvChannel) -> Unit
) {
    var localLimit by remember(shelfKey) { mutableIntStateOf(initialLimit) }
    var focusedIndex by remember(shelfKey) { mutableIntStateOf(-1) }
    val limit = maxOf(externalLimit ?: localLimit, initialLimit)
    fun setLimit(next: Int) {
        val clamped = next.coerceAtLeast(initialLimit).coerceAtMost(channels.size.coerceAtLeast(1))
        localLimit = clamped
        onLimitChange?.invoke(clamped)
    }

    val effectiveLimit = limit.coerceAtMost(channels.size)
    val hasMore = effectiveLimit < channels.size
    val remaining = (channels.size - effectiveLimit).coerceAtLeast(0)
    val nextBatch = stepSize.coerceAtMost(remaining)
    val visibleChannels = remember(channels, effectiveLimit) {
        channels.distinctBy { it.id }.take(effectiveLimit)
    }

    // Automatically append +10 more channels when scrolling near the right edge
    val shouldLoadMore by remember(hasMore, effectiveLimit) {
        derivedStateOf {
            if (!hasMore) return@derivedStateOf false
            val lastVisible = rowState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible >= (effectiveLimit - 3).coerceAtLeast(0)
        }
    }

    LaunchedEffect(shouldLoadMore, effectiveLimit, channels.size) {
        if (shouldLoadMore && limit < channels.size) {
            setLimit(limit + stepSize)
        }
    }

    // Keep the focused card comfortably inside the visible viewport on every category row
    LaunchedEffect(focusedIndex, visibleChannels.size) {
        if (focusedIndex < 0) return@LaunchedEffect
        if (hasMore && focusedIndex >= effectiveLimit - 3) {
            setLimit(limit + stepSize)
        }
        val layoutInfo = rowState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == focusedIndex }
        val vpStart = layoutInfo.viewportStartOffset + layoutInfo.beforeContentPadding
        val vpEnd = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
        if (itemInfo == null) {
            runCatching { rowState.animateScrollToItem((focusedIndex - 1).coerceAtLeast(0)) }
        } else {
            val itemLeft = itemInfo.offset
            val itemRight = itemInfo.offset + itemInfo.size
            val margin = 24
            if (itemLeft < vpStart + margin) {
                val delta = (itemLeft - (vpStart + margin)).toFloat()
                runCatching { rowState.animateScrollBy(delta) }
            } else if (itemRight > vpEnd - margin) {
                val delta = (itemRight - (vpEnd - margin)).toFloat()
                runCatching { rowState.animateScrollBy(delta) }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 28.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    color = CinemaText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (hasMore) "$effectiveLimit of ${channels.size}" else "${channels.size}",
                    color = CinemaMuted,
                    fontSize = 11.sp
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = "· $subtitle",
                        color = CinemaMuted,
                        fontSize = 11.sp
                    )
                }
            }
            if (actionLabel != null && onAction != null) {
                TvActionButton(label = actionLabel, compact = true, onClick = onAction)
            }
        }

        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(start = 24.dp, end = 32.dp, top = 6.dp, bottom = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(spacing)
        ) {
            itemsIndexed(visibleChannels, key = { _, ch -> "${shelfKey}_${ch.id}" }) { idx, ch ->
                val epg = remember(ch.id, epgMap, nowTick) { CatalogData.findEpgSnapshot(ch, epgMap, nowTick) }
                YouTubeChannelCard(
                    channel = ch,
                    isFavorite = favoriteIds.contains(ch.id),
                    epg = epg,
                    small = small,
                    size = size,
                    subtitleExtra = subtitleExtraFor?.invoke(ch),
                    onWatch = { onWatchChannel(ch) },
                    onToggleFavorite = { onToggleFavorite(ch.id) },
                    onLongPress = { onLongPress(ch) },
                    modifier = Modifier
                        .width(cardWidth)
                        .onFocusChanged { fs ->
                            if (fs.hasFocus) focusedIndex = idx
                        }
                        .let { mod ->
                            val fr = requesterFor?.invoke("${shelfKey}_${ch.id}")
                            if (fr != null) mod.focusRequester(fr) else mod
                        }
                )
            }

            if (hasMore) {
                item(key = "${shelfKey}_more") {
                    LoadMoreShelfCard(
                        width = cardWidth,
                        cornerRadius = if (size == "small") 10.dp else if (size == "large") 14.dp else 12.dp,
                        nextBatch = nextBatch,
                        remaining = remaining,
                        onClick = { setLimit(limit + stepSize) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadMoreShelfCard(
    width: Dp,
    cornerRadius: Dp,
    nextBatch: Int,
    remaining: Int,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .width(width)
            .aspectRatio(16f / 9f)
            .graphicsLayer {
                val s = if (focused) 1.03f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (focused) Color(0xFF232330) else CinemaSurface)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(cornerRadius)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "+$nextBatch More",
                color = if (focused) Color.White else CinemaRed,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "$remaining left in row",
                color = CinemaMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun FavoritesIptvScreen(
    favoriteChannels: List<IptvChannel>,
    thumbnailSize: String,
    epgMap: Map<String, List<EpgProgram>>,
    nowTick: Long,
    entryFocusTick: Int = 0,
    onLockSidebarFocus: (Boolean) -> Unit = {},
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onHideChannel: (String) -> Unit = {}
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
    val cardRequesters = remember { HashMap<String, FocusRequester>() }
    val emptyFallbackFocus = remember { FocusRequester() }
    fun requesterFor(id: String): FocusRequester = cardRequesters.getOrPut(id) { FocusRequester() }

    var menuTarget by remember { mutableStateOf<Pair<IptvChannel, List<String>>?>(null) }
    var pendingRestoreId by remember { mutableStateOf<String?>(null) }
    var restoreTick by remember { mutableIntStateOf(0) }
    var skipNextRestore by remember { mutableStateOf(false) }

    fun pickNeighborId(ids: List<String>, targetId: String): String? {
        val idx = ids.indexOf(targetId)
        if (idx < 0) return ids.firstOrNull()
        return ids.getOrNull(idx + 1) ?: ids.getOrNull(idx - 1)
    }

    LaunchedEffect(menuTarget) {
        onLockSidebarFocus(menuTarget != null)
    }

    fun scheduleFavRestore(targetId: String?) {
        onLockSidebarFocus(true)
        if (targetId != null) {
            cardRequesters[targetId]?.let { req -> runCatching { req.requestFocus() } }
        }
        pendingRestoreId = targetId
        restoreTick++
    }

    LaunchedEffect(restoreTick) {
        if (restoreTick == 0) return@LaunchedEffect
        val targetId = pendingRestoreId
        pendingRestoreId = null
        onLockSidebarFocus(true)
        androidx.compose.runtime.withFrameNanos { }
        kotlinx.coroutines.delay(24)
        val req = if (targetId != null) cardRequesters[targetId] else null
        val restored = req != null && runCatching { req.requestFocus() }.isSuccess
        if (!restored) {
            runCatching { emptyFallbackFocus.requestFocus() }
        }
        kotlinx.coroutines.delay(140)
        onLockSidebarFocus(menuTarget != null)
    }

    val uniqueFavorites = remember(favoriteChannels) { favoriteChannels.distinctBy { it.id } }

    LaunchedEffect(entryFocusTick) {
        if (entryFocusTick > 0) {
            androidx.compose.runtime.withFrameNanos { }
            val firstId = uniqueFavorites.firstOrNull()?.id
            val ok = firstId != null && (cardRequesters[firstId]?.let { runCatching { it.requestFocus() }.isSuccess } == true)
            if (!ok) {
                runCatching { emptyFallbackFocus.requestFocus() }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(emptyFallbackFocus)
            .focusable()
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(colCount),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 28.dp, top = 18.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalArrangement = Arrangement.spacedBy(spacing)
        ) {
            item(span = { GridItemSpan(colCount) }) {
                Column {
                    Text(
                        text = "Favorites",
                        color = CinemaText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Starred channels from any standard playlist. Hold OK on any channel to manage it.",
                        color = CinemaMuted,
                        fontSize = 12.sp
                    )
                }
            }
            if (favoriteChannels.isEmpty()) {
                item(span = { GridItemSpan(colCount) }) {
                    EmptyNoticeCard(
                        title = "No favorites yet",
                        message = "Hold OK on any channel on Home to add it to Favorites."
                    )
                }
            } else {
                val favIdsSnapshot = uniqueFavorites.map { it.id }
                items(uniqueFavorites, key = { it.id }) { ch ->
                    YouTubeChannelCard(
                        channel = ch,
                        isFavorite = true,
                        epg = CatalogData.findEpgSnapshot(ch, epgMap, nowTick),
                        small = isSmall,
                        size = thumbnailSize,
                        onWatch = { onWatchChannel(ch) },
                        onToggleFavorite = { onToggleFavorite(ch.id) },
                        onLongPress = {
                            skipNextRestore = false
                            menuTarget = ch to favIdsSnapshot
                        },
                        modifier = Modifier.focusRequester(requesterFor(ch.id))
                    )
                }
            }
        }

        menuTarget?.let { (ch, favIdsSnapshot) ->
            var actionHandled = false
            ChannelActionDialog(
                channel = ch,
                isFavorite = true,
                onPlay = {
                    actionHandled = true
                    skipNextRestore = true
                    onWatchChannel(ch)
                },
                onToggleFavorite = {
                    actionHandled = true
                    scheduleFavRestore(pickNeighborId(favIdsSnapshot, ch.id))
                    onToggleFavorite(ch.id)
                },
                onHide = {
                    actionHandled = true
                    scheduleFavRestore(pickNeighborId(favIdsSnapshot, ch.id))
                    onHideChannel(ch.id)
                },
                onDismiss = {
                    if (!actionHandled && !skipNextRestore) {
                        scheduleFavRestore(ch.id)
                    }
                    menuTarget = null
                }
            )
        }
    }
}
