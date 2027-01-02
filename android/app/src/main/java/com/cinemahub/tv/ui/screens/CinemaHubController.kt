package com.cinemahub.tv.ui.screens

import android.content.Context
import com.cinemahub.tv.data.BackupStorage
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.ChannelStatus
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.data.IptvPlaylist
import com.cinemahub.tv.data.MediaServerClient
import com.cinemahub.tv.data.NavSection
import com.cinemahub.tv.data.PlaylistScope
import com.cinemahub.tv.data.PreferencesRepository
import com.cinemahub.tv.data.ScanProgress
import com.cinemahub.tv.data.isSafeHttpUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val MAX_SCAN_BATCH_SIZE = 500

internal fun fetchEpgForScope(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    serverClient: MediaServerClient,
    targetScope: PlaylistScope,
    targetPlaylists: List<IptvPlaylist>
) {
    val urls = targetPlaylists
        .filter { it.enabled }
        .flatMap { listOfNotNull(it.epgUrl) + it.detectedEpgUrls }
        .filter { isSafeHttpUrl(it) }
        .distinct()
        .take(3)
    if (urls.isEmpty()) return

    val target = state.scopeState(targetScope)
    scope.launch {
        for (url in urls) {
            val parsed = serverClient.fetchEpg(url)
            if (parsed.isNotEmpty()) {
                val next = HashMap(target.epgMap)
                parsed.forEach { (k, v) -> next[k] = v }
                target.epgMap = next
            }
        }
    }
}

internal fun startChannelScan(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    targetScope: PlaylistScope,
    onlyIds: Set<String>? = null,
    maxProbeCount: Int? = MAX_SCAN_BATCH_SIZE,
    continueUntestedOnly: Boolean = false
) {
    val target = state.scopeState(targetScope)
    target.scanJob?.cancel()

    target.scanJob = scope.launch {
        val sourcePls = target.playlists
        val existingChs = target.channels
        val targets = sourcePls.filter { it.enabled && (onlyIds == null || onlyIds.contains(it.id)) }
        if (targets.isEmpty()) return@launch

        val activeFavs = target.favoriteIds
        val activeSnapshots = target.favoriteSnapshots
        val recentSet = if (targetScope == PlaylistScope.INCOGNITO) emptySet() else target.recentIds.toHashSet()
        var updatedPls = sourcePls
        val targetIds = targets.mapTo(HashSet()) { it.id }
        var merged: List<IptvChannel>
        var urlUniquePool: List<IptvChannel>
        val probePoolIds: Set<String>

        if (!continueUntestedOnly) {
            target.scanProgress = ScanProgress(active = true, label = "Loading ${targets.size} playlist(s)...", checked = 0, total = targets.size)

            val replacedIds = HashSet<String>()
            val loadedList = ArrayList<IptvChannel>()

            for ((idx, pl) in targets.withIndex()) {
                if (pl.sourceType == "file") {
                    replacedIds.add(pl.id)
                    loadedList.addAll(existingChs.filter { it.playlistId == pl.id })
                } else {
                    runCatching { serverClient.fetchAndParsePlaylist(pl) }
                        .onSuccess { res ->
                            replacedIds.add(pl.id)
                            loadedList.addAll(res.channels)
                            updatedPls = updatedPls.map { item ->
                                if (item.id == pl.id) item.copy(
                                    detectedEpgUrls = if (res.epgUrls.isNotEmpty()) res.epgUrls else item.detectedEpgUrls,
                                    lastScannedAt = System.currentTimeMillis(),
                                    lastError = null
                                ) else item
                            }
                        }
                        .onFailure { err ->
                            updatedPls = updatedPls.map { item ->
                                if (item.id == pl.id) item.copy(
                                    lastScannedAt = System.currentTimeMillis(),
                                    lastError = err.message ?: "Failed to load"
                                ) else item
                            }
                        }
                }
                target.scanProgress = ScanProgress(active = true, label = "Loading playlists...", checked = idx + 1, total = targets.size)
            }

            val baseMerged = existingChs.filterNot { replacedIds.contains(it.playlistId) } + loadedList
            val presentIds = baseMerged.mapTo(HashSet()) { it.id }
            val preservedFavs = ArrayList<IptvChannel>()
            for (favId in activeFavs) {
                if (presentIds.contains(favId)) continue
                val kept = existingChs.firstOrNull { it.id == favId } ?: activeSnapshots[favId]
                if (kept != null) {
                    preservedFavs.add(kept)
                    presentIds.add(favId)
                }
            }
            val urlSeen = HashSet<String>()
            urlUniquePool = (baseMerged + preservedFavs).filter { ch ->
                urlSeen.add(CatalogData.normalizeStreamUrl(ch.streamUrl))
            }
            merged = withContext(Dispatchers.Default) {
                CatalogData.dedupeChannels(urlUniquePool, activeFavs).first
            }
            target.channels = merged
            target.playlists = recomputePlaylistCounts(updatedPls, merged)
            prefsRepo.savePlaylists(targetScope, target.playlists)

            fetchEpgForScope(state, scope, serverClient, targetScope, updatedPls)
            probePoolIds = replacedIds
        } else {
            urlUniquePool = existingChs
            merged = existingChs
            probePoolIds = targetIds
        }

        val rawCandidates = urlUniquePool.filter { ch ->
            probePoolIds.contains(ch.playlistId) && (!continueUntestedOnly || ch.status == ChannelStatus.UNTESTED)
        }
        val prioritizedCandidates = rawCandidates.sortedByDescending { ch ->
            activeFavs.contains(ch.id) || recentSet.contains(ch.id)
        }
        val seenProbeUrls = HashSet<String>()
        val uniqueCandidates = ArrayList<IptvChannel>(prioritizedCandidates.size)
        for (ch in prioritizedCandidates) {
            if (seenProbeUrls.add(ch.streamUrl)) {
                uniqueCandidates.add(ch)
            }
        }
        val toProbe = if (maxProbeCount != null && maxProbeCount > 0) {
            uniqueCandidates.take(maxProbeCount)
        } else {
            uniqueCandidates
        }
        val totalUnique = toProbe.size
        val remainingAfterBatch = (uniqueCandidates.size - totalUnique).coerceAtLeast(0)
        if (totalUnique == 0) {
            target.scanProgress = ScanProgress()
            return@launch
        }

        var checked = 0
        var workingFound = 0
        var lastSavedWorking = 0
        var lastEmitChecked = 0
        var lastEmitAt = 0L
        var emittedFirst = false
        val results = HashMap<String, Pair<ChannelStatus, Pair<Long?, String?>>>()

        val initLabel = if (remainingAfterBatch > 0) {
            "Checking $totalUnique streams ($remainingAfterBatch more queued)..."
        } else {
            "Checking $totalUnique streams..."
        }
        target.scanProgress = ScanProgress(active = true, label = initLabel, checked = 0, total = totalUnique)

        try {
            serverClient.probeChannelsBatch(toProbe, concurrency = 16) { res ->
                results[res.url] = res.status to (res.latencyMs to res.reason)
                checked++
                if (res.status == ChannelStatus.WORKING) workingFound++

                val now = System.currentTimeMillis()
                val isWatching = state.activeWatch != null
                val shouldEmitFirst = !emittedFirst && (workingFound >= 8 || checked >= 12)
                val shouldEmitBatch = if (isWatching) {
                    (checked - lastEmitChecked >= 60) || (now - lastEmitAt >= 2_500L)
                } else {
                    (checked - lastEmitChecked >= 24) || (now - lastEmitAt >= 550L)
                }
                if (shouldEmitFirst || shouldEmitBatch || checked == totalUnique) {
                    emittedFirst = true
                    lastEmitChecked = checked
                    lastEmitAt = now
                    val resultsSnap = HashMap(results)
                    val baseList = urlUniquePool
                    val curPls = withContext(Dispatchers.Main) { target.playlists }
                    val (updatedPool, deduped, remAndPls) = withContext(Dispatchers.Default) {
                        val updated = baseList.map { ch ->
                            val r = resultsSnap[ch.streamUrl]
                            if (r != null) ch.copy(
                                status = r.first,
                                latencyMs = r.second.first,
                                statusReason = r.second.second,
                                lastCheckedAt = now
                            ) else ch
                        }
                        val (u, rem) = CatalogData.dedupeChannels(updated, activeFavs)
                        Triple(updated, u, rem to recomputePlaylistCounts(curPls, u))
                    }
                    urlUniquePool = updatedPool
                    merged = deduped
                    val (removed, updatedPlsNext) = remAndPls
                    val label = buildString {
                        append("Checking streams… $workingFound working")
                        if (remainingAfterBatch > 0) append(" · $remainingAfterBatch queued")
                        if (removed > 0) append(" · $removed duplicates removed")
                    }
                    val progNext = ScanProgress(
                        active = true,
                        label = label,
                        checked = checked,
                        total = totalUnique,
                        workingFound = workingFound
                    )
                    val shouldSave = !isWatching && workingFound > 0 && (lastSavedWorking == 0 || workingFound - lastSavedWorking >= 60)
                    if (shouldSave) lastSavedWorking = workingFound
                    withContext(Dispatchers.Main) {
                        target.channels = deduped
                        target.playlists = updatedPlsNext
                        target.scanProgress = progNext
                        if (shouldSave) {
                            val latestF = target.favoriteIds
                            val latestR = if (targetScope == PlaylistScope.INCOGNITO) emptyList() else target.recentIds
                            scope.launch {
                                prefsRepo.saveCachedChannels(targetScope, deduped, latestF, latestR)
                            }
                        }
                    }
                }
            }
        } finally {
            state.lastScanEndedAt = System.currentTimeMillis()
            if (merged.isNotEmpty()) {
                val latestF = target.favoriteIds
                val latestR = if (targetScope == PlaylistScope.INCOGNITO) emptyList() else target.recentIds
                withContext(NonCancellable) {
                    runCatching { prefsRepo.saveCachedChannels(targetScope, merged, latestF, latestR) }
                    if (targetScope == PlaylistScope.STANDARD && onlyIds == null && merged.any { it.status == ChannelStatus.WORKING }) {
                        val now = System.currentTimeMillis()
                        state.lastScanAt = now
                        runCatching { prefsRepo.saveLastScanAt(now) }
                    }
                }
            }
            target.scanProgress = ScanProgress()
        }

        val latestFavs = target.favoriteIds
        val updatedSnaps = HashMap(target.favoriteSnapshots)
        var snapsChanged = false
        for (ch in merged) {
            if (latestFavs.contains(ch.id)) {
                updatedSnaps[ch.id] = ch
                snapsChanged = true
            }
        }
        if (snapsChanged) {
            target.favoriteSnapshots = updatedSnaps
            runCatching { prefsRepo.saveFavoriteSnapshots(targetScope, updatedSnaps) }
        }
    }
}

internal fun cancelActiveChannelScan(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope
) {
    state.lastScanEndedAt = System.currentTimeMillis()
    state.sidebarFocusGuard = true
    val target = state.scopeState(targetScope)
    target.scanJob?.cancel()
    target.scanProgress = ScanProgress()
    if (target.channels.isNotEmpty()) {
        val chSnap = target.channels
        val favSnap = target.favoriteIds
        val recSnap = if (targetScope == PlaylistScope.INCOGNITO) emptyList() else target.recentIds
        scope.launch {
            prefsRepo.saveCachedChannels(targetScope, chSnap, favSnap, recSnap)
        }
    }
    scope.launch {
        delay(240)
        state.sidebarFocusGuard = false
    }
}

internal fun handleAddPlaylistUrls(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    targetScope: PlaylistScope,
    name: String,
    rawUrlsText: String,
    epgUrl: String
) {
    val extracted = CatalogData.extractPlaylistLinks(rawUrlsText, name)
    if (extracted.isEmpty()) return
    val target = state.scopeState(targetScope)
    val existingUrls = target.playlists
        .filter { it.sourceType == "url" && it.url.isNotBlank() }
        .mapTo(HashSet()) { CatalogData.normalizeStreamUrl(it.url) }
    val cleanEpg = epgUrl.trim().ifBlank { null }?.takeIf { isSafeHttpUrl(it) }
    val now = System.currentTimeMillis()
    val newPlaylists = ArrayList<IptvPlaylist>()
    for ((label, link) in extracted) {
        val norm = CatalogData.normalizeStreamUrl(link)
        if (!existingUrls.add(norm)) continue
        val idx = newPlaylists.size
        newPlaylists.add(
            IptvPlaylist(
                id = "pl-${targetScope.name.lowercase()}-$now-$idx",
                name = label.ifBlank { "Custom Playlist ${idx + 1}" },
                url = link,
                sourceType = "url",
                scope = targetScope,
                enabled = true,
                epgUrl = cleanEpg
            )
        )
    }
    if (newPlaylists.isEmpty()) return
    val addedIds = newPlaylists.mapTo(HashSet()) { it.id }
    scope.launch {
        target.playlists = newPlaylists + target.playlists
        prefsRepo.savePlaylists(targetScope, target.playlists)
        startChannelScan(state, scope, prefsRepo, serverClient, targetScope, onlyIds = addedIds)
    }
}

internal fun handleImportPlaylistFiles(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    targetScope: PlaylistScope,
    files: List<Pair<String, String>>
) {
    if (files.isEmpty()) return
    val now = System.currentTimeMillis()
    val addedPlaylists = ArrayList<IptvPlaylist>()
    val addedChannels = ArrayList<IptvChannel>()
    val addedIds = HashSet<String>()

    for ((idx, pair) in files.withIndex()) {
        val (fileName, content) = pair
        val plId = "pl-${targetScope.name.lowercase()}-file-$now-$idx"
        val basePl = IptvPlaylist(
            id = plId,
            name = fileName.replace(Regex("\\.(m3u8?|txt)$", RegexOption.IGNORE_CASE), "").ifBlank { "Imported Playlist" },
            url = "",
            sourceType = "file",
            fileName = fileName,
            scope = targetScope,
            enabled = true
        )
        val parsed = serverClient.parseM3uText(content, basePl)
        if (parsed.channels.isEmpty()) continue
        addedPlaylists.add(basePl.copy(detectedEpgUrls = parsed.epgUrls, channelCount = parsed.channels.size))
        addedChannels.addAll(parsed.channels)
        addedIds.add(plId)
    }
    if (addedPlaylists.isEmpty()) return

    val target = state.scopeState(targetScope)
    scope.launch {
        target.playlists = addedPlaylists + target.playlists
        target.channels = target.channels + addedChannels
        prefsRepo.savePlaylists(targetScope, target.playlists)
        prefsRepo.saveFileChannels(targetScope, target.channels.filter { ch ->
            target.playlists.any { it.id == ch.playlistId && it.sourceType == "file" }
        })
        startChannelScan(state, scope, prefsRepo, serverClient, targetScope, onlyIds = addedIds)
    }
}

internal fun toggleFavoriteChannel(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope,
    channelId: String
) {
    val target = state.scopeState(targetScope)
    scope.launch {
        val removing = target.favoriteIds.contains(channelId)
        target.favoriteIds = if (removing) target.favoriteIds - channelId else target.favoriteIds + channelId
        val nextSnaps = if (removing) {
            target.favoriteSnapshots - channelId
        } else {
            val ch = target.channels.firstOrNull { it.id == channelId }
            if (ch != null) target.favoriteSnapshots + (channelId to ch) else target.favoriteSnapshots
        }
        target.favoriteSnapshots = nextSnaps
        prefsRepo.saveFavorites(targetScope, target.favoriteIds)
        prefsRepo.saveFavoriteSnapshots(targetScope, nextSnaps)
    }
}

internal fun hideScopeChannel(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope,
    channelId: String
) {
    val target = state.scopeState(targetScope)
    val targetCh = target.channels.firstOrNull { it.id == channelId } ?: target.favoriteSnapshots[channelId]
    val nextHiddenIds = target.hiddenIds + channelId
    val nextHiddenOrder = listOf(channelId) + target.hiddenOrder.filterNot { it == channelId }
    val nextHiddenSnaps = if (targetCh != null) target.hiddenSnapshots + (channelId to targetCh) else target.hiddenSnapshots
    val nextFavIds = target.favoriteIds - channelId
    val nextFavSnaps = target.favoriteSnapshots - channelId
    val nextWatchCounts = target.watchCounts - channelId
    val nextRecentIds = if (targetScope == PlaylistScope.STANDARD) target.recentIds.filterNot { it == channelId } else target.recentIds

    target.hiddenIds = nextHiddenIds
    target.hiddenOrder = nextHiddenOrder
    if (targetCh != null) target.hiddenSnapshots = nextHiddenSnaps
    target.favoriteIds = nextFavIds
    target.favoriteSnapshots = nextFavSnaps
    target.watchCounts = nextWatchCounts
    if (targetScope == PlaylistScope.STANDARD) target.recentIds = nextRecentIds

    scope.launch(Dispatchers.IO) {
        if (targetCh != null) {
            runCatching { prefsRepo.saveHiddenSnapshots(targetScope, nextHiddenSnaps) }
        }
        runCatching { prefsRepo.saveHiddenIds(targetScope, nextHiddenIds) }
        runCatching { prefsRepo.saveHiddenOrder(targetScope, nextHiddenOrder) }
        runCatching { prefsRepo.saveFavorites(targetScope, nextFavIds) }
        runCatching { prefsRepo.saveFavoriteSnapshots(targetScope, nextFavSnaps) }
        if (targetScope == PlaylistScope.STANDARD) {
            runCatching { prefsRepo.saveRecent(PlaylistScope.STANDARD, nextRecentIds) }
        }
        runCatching { prefsRepo.saveWatchCounts(targetScope, nextWatchCounts) }
    }
}

internal fun unhideScopeChannel(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope,
    channelId: String
) {
    val target = state.scopeState(targetScope)
    val item = target.channels.firstOrNull { it.id == channelId } ?: target.hiddenSnapshots[channelId]
    val normUrl = item?.streamUrl?.let { CatalogData.normalizeStreamUrl(it) }.orEmpty()
    val matchIds = HashSet<String>().apply {
        add(channelId)
        if (normUrl.isNotEmpty()) {
            target.channels.forEach { if (CatalogData.normalizeStreamUrl(it.streamUrl) == normUrl) add(it.id) }
            target.hiddenSnapshots.forEach { (id, snap) -> if (CatalogData.normalizeStreamUrl(snap.streamUrl) == normUrl) add(id) }
        }
    }
    val nextIds = target.hiddenIds - matchIds
    val nextOrder = target.hiddenOrder.filterNot { matchIds.contains(it) }
    val nextSnaps = target.hiddenSnapshots.filterKeys { !matchIds.contains(it) }
    target.hiddenIds = nextIds
    target.hiddenOrder = nextOrder
    target.hiddenSnapshots = nextSnaps
    scope.launch(Dispatchers.IO) {
        runCatching { prefsRepo.saveHiddenIds(targetScope, nextIds) }
        runCatching { prefsRepo.saveHiddenOrder(targetScope, nextOrder) }
        runCatching { prefsRepo.saveHiddenSnapshots(targetScope, nextSnaps) }
    }
}

internal fun restoreAllHiddenChannels(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope
) {
    val target = state.scopeState(targetScope)
    target.hiddenIds = emptySet()
    target.hiddenOrder = emptyList()
    target.hiddenSnapshots = emptyMap()
    scope.launch(Dispatchers.IO) {
        runCatching { prefsRepo.saveHiddenIds(targetScope, emptySet()) }
        runCatching { prefsRepo.saveHiddenOrder(targetScope, emptyList()) }
        runCatching { prefsRepo.saveHiddenSnapshots(targetScope, emptyMap()) }
    }
}

internal fun recordChannelFailure(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope,
    channelId: String
) {
    if (channelId.isBlank()) return
    val target = state.scopeState(targetScope)
    val prev = target.channelFailureStats[channelId]
    val nextStat = com.cinemahub.tv.data.ChannelFailureStat(
        count = (prev?.count ?: 0) + 1,
        lastFailedAt = System.currentTimeMillis()
    )
    val nextMap = target.channelFailureStats + (channelId to nextStat)
    target.channelFailureStats = nextMap
    scope.launch(Dispatchers.IO) {
        runCatching { prefsRepo.saveChannelFailureStats(targetScope, nextMap) }
    }
}

internal fun resetChannelFailure(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope,
    channelId: String
) {
    val target = state.scopeState(targetScope)
    if (!target.channelFailureStats.containsKey(channelId)) return
    val nextMap = target.channelFailureStats - channelId
    target.channelFailureStats = nextMap
    scope.launch(Dispatchers.IO) {
        runCatching { prefsRepo.saveChannelFailureStats(targetScope, nextMap) }
    }
}

internal fun softDeletePlaylist(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope,
    playlistId: String
) {
    val target = state.scopeState(targetScope)
    val pl = target.playlists.firstOrNull { it.id == playlistId } ?: return
    val plChannels = target.channels.filter { it.playlistId == playlistId }
    val entry = com.cinemahub.tv.data.DeletedPlaylistEntry(
        playlist = pl,
        channels = plChannels,
        deletedAt = System.currentTimeMillis()
    )
    val nextPls = target.playlists.filterNot { it.id == playlistId }
    val nextChs = target.channels.filterNot { it.playlistId == playlistId }
    val nextDeleted = (listOf(entry) + target.deletedPlaylists.filterNot { it.playlist.id == playlistId })
        .sortedByDescending { it.deletedAt }
    val favSnap = target.favoriteIds
    target.playlists = nextPls
    target.channels = nextChs
    target.deletedPlaylists = nextDeleted
    scope.launch(Dispatchers.IO) {
        runCatching { prefsRepo.savePlaylists(targetScope, nextPls) }
        runCatching { prefsRepo.saveCachedChannels(targetScope, nextChs, favSnap) }
        runCatching { prefsRepo.saveDeletedPlaylists(targetScope, nextDeleted) }
    }
}

internal fun restoreDeletedPlaylist(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope,
    playlistId: String
) {
    val target = state.scopeState(targetScope)
    val entry = target.deletedPlaylists.firstOrNull { it.playlist.id == playlistId } ?: return
    val nextDeleted = target.deletedPlaylists.filterNot { it.playlist.id == playlistId }
    val existingIds = target.playlists.mapTo(HashSet()) { it.id }
    val mergedChs = (target.channels.filterNot { it.playlistId == playlistId } + entry.channels)
    val mergedPls = if (existingIds.contains(playlistId)) {
        recomputePlaylistCounts(target.playlists, mergedChs)
    } else {
        recomputePlaylistCounts(listOf(entry.playlist) + target.playlists, mergedChs)
    }
    val favSnap = target.favoriteIds
    target.deletedPlaylists = nextDeleted
    target.channels = mergedChs
    target.playlists = mergedPls
    scope.launch(Dispatchers.IO) {
        runCatching { prefsRepo.saveDeletedPlaylists(targetScope, nextDeleted) }
        runCatching { prefsRepo.savePlaylists(targetScope, mergedPls) }
        runCatching { prefsRepo.saveCachedChannels(targetScope, mergedChs, favSnap) }
    }
}

internal fun permanentlyDeletePlaylist(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope,
    playlistId: String
) {
    val target = state.scopeState(targetScope)
    val nextDeleted = target.deletedPlaylists.filterNot { it.playlist.id == playlistId }
    target.deletedPlaylists = nextDeleted
    scope.launch(Dispatchers.IO) {
        runCatching { prefsRepo.saveDeletedPlaylists(targetScope, nextDeleted) }
    }
}

internal fun deleteProfile2Data(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository
) {
    state.inc.playlists = emptyList()
    state.inc.channels = emptyList()
    state.inc.favoriteIds = emptySet()
    state.inc.favoriteSnapshots = emptyMap()
    state.inc.hiddenIds = emptySet()
    state.inc.hiddenOrder = emptyList()
    state.inc.hiddenSnapshots = emptyMap()
    state.inc.channelFailureStats = emptyMap()
    state.inc.deletedPlaylists = emptyList()
    state.inc.multiViewSlots = emptyList()
    state.inc.watchCounts = emptyMap()
    state.inc.recentIds = emptyList()
    state.inc.channelSyncOffsets = emptyMap()
    state.inc.epgMap = emptyMap()
    state.incPinHash = null
    state.incUnlocked = false
    state.profile2Enabled = false
    state.profile2Name = "Profile 2"
    state.profile2AutoDeleteDays = 0
    state.profile2LastUsedAt = 0L
    if (state.nav == NavSection.INCOGNITO) {
        state.nav = NavSection.HOME
        state.contentEntryFocusTick++
    }
    scope.launch { prefsRepo.deleteProfile2All() }
}

internal fun touchProfile2LastUsed(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository
) {
    val now = System.currentTimeMillis()
    state.profile2LastUsedAt = now
    scope.launch { prefsRepo.saveProfile2LastUsedAt(now) }
}

internal suspend fun runProgressiveAppBoot(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    context: Context
) {
    val boot = runCatching { prefsRepo.loadFastBootData() }.getOrNull()
    if (boot == null) {
        state.bootLoaded = true
        return
    }
    state.scanMode = boot.scanMode
    state.scanIntervalDays = boot.scanIntervalDays
    state.lastScanAt = boot.lastScanAt
    state.thumbnailSize = boot.thumbnailSize
    state.maxLatencyMs = boot.maxLatencyMs
    state.playerStep2Mode = boot.playerStep2Mode
    state.playerStep3Mode = boot.playerStep3Mode
    state.playerStep4Mode = boot.playerStep4Mode
    state.playerControlsTimeoutSeconds = boot.playerControlsTimeoutSeconds
    state.playerStripNavMode = boot.playerStripNavMode
    state.dualViewSplitPct = boot.dualViewSplitPct
    state.showRemoteHints = boot.showRemoteHints
    state.remoteHintsOpacity = boot.remoteHintsOpacity
    state.playbackResolutionMode = boot.playbackResolutionMode
    state.bufferProfile = boot.bufferProfile
    state.bufferStartMs = boot.bufferStartMs
    state.bufferMaxSec = boot.bufferMaxSec
    state.autoBufferBoost = boot.autoBufferBoost
    state.serverTimeoutSeconds = boot.serverTimeoutSeconds
    state.autoAudioLeveling = boot.autoAudioLeveling
    state.recentWatchLimit = boot.recentWatchLimit
    state.frequentWatchLimit = boot.frequentWatchLimit
    state.showHomeFavorites = boot.showHomeFavorites
    state.showHomeFrequent = boot.showHomeFrequent
    state.showHomeRecent = boot.showHomeRecent
    state.showHomeCategories = boot.showHomeCategories
    state.customBrandRowsEnabled = boot.customBrandRowsEnabled
    state.disabledBrandGroups = boot.disabledBrandGroups
    state.disabledCategories = boot.disabledCategories
    state.sidebarPinned = boot.sidebarPinned
    state.errorSkipSeconds = boot.errorSkipSeconds
    state.showSkipNowButton = boot.showSkipNowButton
    state.showStayHereButton = boot.showStayHereButton

    state.std.playlists = boot.playlists
    state.std.favoriteIds = boot.favoriteIds
    state.std.favoriteSnapshots = boot.favoriteSnapshots
    state.std.recentIds = boot.recentIds
    state.std.watchCounts = boot.watchCounts
    state.std.channelSyncOffsets = boot.channelSyncOffsets
    state.std.hiddenIds = boot.hiddenIds
    state.std.hiddenOrder = boot.hiddenOrder
    state.std.hiddenSnapshots = boot.hiddenSnapshots
    state.std.channelFailureStats = boot.channelFailureStats
    state.selectedLanguages = boot.selectedLanguages

    val fastPreview = if (boot.homePreviewChannels.isNotEmpty()) {
        boot.homePreviewChannels
    } else {
        boot.favoriteSnapshots.values.toList()
    }
    if (fastPreview.isNotEmpty()) {
        state.std.channels = fastPreview
        state.std.playlists = recomputePlaylistCounts(boot.playlists, fastPreview)
    }

    state.profile2Enabled = boot.profile2Enabled
    state.profile2Name = boot.profile2Name
    state.profile2AutoDeleteDays = boot.profile2AutoDeleteDays
    state.profile2LastUsedAt = boot.profile2LastUsedAt

    val expired = state.profile2Enabled &&
        state.profile2AutoDeleteDays > 0 &&
        state.profile2LastUsedAt > 0L &&
        (System.currentTimeMillis() - state.profile2LastUsedAt) >= state.profile2AutoDeleteDays * 86_400_000L

    state.backupFolder = BackupStorage.resolveFolder(
        context = context,
        savedId = boot.backupFolderId,
        savedPath = boot.backupFolderPath,
        savedLabel = boot.backupFolderLabel
    )

    if (expired) {
        deleteProfile2Data(state, scope, prefsRepo)
    } else {
        state.inc.playlists = boot.incPlaylists
        state.inc.favoriteIds = boot.incFavoriteIds
        state.inc.favoriteSnapshots = boot.incFavoriteSnapshots
        state.inc.hiddenIds = boot.incHiddenIds
        state.inc.hiddenOrder = boot.incHiddenOrder
        state.inc.hiddenSnapshots = boot.incHiddenSnapshots
        state.inc.channelFailureStats = boot.incChannelFailureStats
        state.inc.watchCounts = boot.incWatchCounts
        state.inc.recentIds = boot.incRecentIds
        state.inc.channelSyncOffsets = boot.incChannelSyncOffsets
        state.incPinHash = boot.incPinHash
    }

    state.bootLoaded = true

    val stdMultiSlots = runCatching { prefsRepo.loadMultiViewSlots(PlaylistScope.STANDARD) }.getOrDefault(emptyList())
    state.std.multiViewSlots = stdMultiSlots
    val stdDeleted = runCatching { prefsRepo.loadDeletedPlaylists(PlaylistScope.STANDARD) }.getOrDefault(emptyList())
    state.std.deletedPlaylists = stdDeleted
    scope.launch(Dispatchers.IO) { runCatching { prefsRepo.saveDeletedPlaylists(PlaylistScope.STANDARD, stdDeleted) } }
    if (!expired) {
        val incMultiSlots = runCatching { prefsRepo.loadMultiViewSlots(PlaylistScope.INCOGNITO) }.getOrDefault(emptyList())
        state.inc.multiViewSlots = incMultiSlots
        val incDeleted = runCatching { prefsRepo.loadDeletedPlaylists(PlaylistScope.INCOGNITO) }.getOrDefault(emptyList())
        state.inc.deletedPlaylists = incDeleted
        scope.launch(Dispatchers.IO) { runCatching { prefsRepo.saveDeletedPlaylists(PlaylistScope.INCOGNITO, incDeleted) } }
    }

    val fullStd = runCatching {
        val fullStdCached = prefsRepo.loadCachedChannels(PlaylistScope.STANDARD)
        fullStdCached.ifEmpty { prefsRepo.loadFileChannels(PlaylistScope.STANDARD) }
    }.getOrDefault(emptyList())
    if (fullStd.isNotEmpty() && !state.std.scanProgress.active) {
        val updatedPls = withContext(Dispatchers.Default) {
            recomputePlaylistCounts(boot.playlists, fullStd)
        }
        state.std.channels = fullStd
        state.std.playlists = updatedPls
    }

    if (state.std.channels.isNotEmpty()) {
        if (state.std.favoriteIds.isNotEmpty()) {
            val nextFavSnaps = HashMap(state.std.favoriteSnapshots)
            var favChanged = false
            for (ch in state.std.channels) {
                if (state.std.favoriteIds.contains(ch.id) && !nextFavSnaps.containsKey(ch.id)) {
                    nextFavSnaps[ch.id] = ch
                    favChanged = true
                }
            }
            if (favChanged) {
                state.std.favoriteSnapshots = nextFavSnaps
                runCatching { prefsRepo.saveFavoriteSnapshots(PlaylistScope.STANDARD, nextFavSnaps) }
            }
        }
        if (state.std.hiddenIds.isNotEmpty()) {
            val nextHidSnaps = HashMap(state.std.hiddenSnapshots)
            var hidChanged = false
            for (ch in state.std.channels) {
                if (state.std.hiddenIds.contains(ch.id) && !nextHidSnaps.containsKey(ch.id)) {
                    nextHidSnaps[ch.id] = ch
                    hidChanged = true
                }
            }
            if (hidChanged) {
                state.std.hiddenSnapshots = nextHidSnaps
                runCatching { prefsRepo.saveHiddenSnapshots(PlaylistScope.STANDARD, nextHidSnaps) }
            }
        }
    }

    val hasWorkingData = state.std.channels.any { it.status == ChannelStatus.WORKING }
    if (hasWorkingData && state.lastScanAt == 0L) {
        val now = System.currentTimeMillis()
        state.lastScanAt = now
        runCatching { prefsRepo.saveLastScanAt(now) }
    }

    val intervalMs = state.scanIntervalDays.coerceAtLeast(1) * 86_400_000L
    val shouldScan = state.std.playlists.any { it.enabled } && (
        state.scanMode == "on_launch" ||
            (state.scanMode == "first_time" && state.lastScanAt == 0L && !hasWorkingData) ||
            (state.scanMode == "every_n_days" && (state.lastScanAt == 0L || (System.currentTimeMillis() - state.lastScanAt) >= intervalMs))
        )
    if (shouldScan) {
        startChannelScan(state, scope, prefsRepo, serverClient, PlaylistScope.STANDARD)
    }

    if (!expired && (boot.profile2Enabled || boot.incPlaylists.isNotEmpty())) {
        scope.launch(Dispatchers.IO) {
            val fullInc = runCatching {
                val incCached = prefsRepo.loadCachedChannels(PlaylistScope.INCOGNITO)
                incCached.ifEmpty { prefsRepo.loadFileChannels(PlaylistScope.INCOGNITO) }
            }.getOrDefault(emptyList())
            if (fullInc.isNotEmpty()) {
                val incPlsUpdated = recomputePlaylistCounts(boot.incPlaylists, fullInc)
                withContext(Dispatchers.Main) {
                    if (!state.inc.scanProgress.active && state.inc.channels.isEmpty()) {
                        state.inc.channels = fullInc
                        state.inc.playlists = incPlsUpdated
                    }
                }
            }
        }
    }
}
