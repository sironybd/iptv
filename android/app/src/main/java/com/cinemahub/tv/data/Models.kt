package com.cinemahub.tv.data

import android.net.Uri

enum class PlaylistScope { STANDARD, INCOGNITO }

enum class ChannelStatus { WORKING, OFFLINE, RESTRICTED, UNTESTED }

enum class NavSection(val label: String) {
    HOME("Home"),
    FAVORITES("Favorites"),
    PLAYLISTS("Playlists"),
    SEARCH("Search"),
    INCOGNITO("Profile 2"),
    SETTINGS("Settings")
}

data class IptvPlaylist(
    val id: String,
    val name: String,
    val url: String,
    val sourceType: String = "url", // "url" or "file"
    val fileName: String? = null,
    val scope: PlaylistScope = PlaylistScope.STANDARD,
    val enabled: Boolean = true,
    val epgUrl: String? = null,
    val detectedEpgUrls: List<String> = emptyList(),
    val lastScannedAt: Long = 0L,
    val lastError: String? = null,
    val channelCount: Int = 0,
    val workingCount: Int = 0,
    val offlineCount: Int = 0,
    val restrictedCount: Int = 0,
    val isDefault: Boolean = false
)

data class ChannelServer(
    val streamUrl: String,
    val playlistId: String,
    val playlistName: String,
    val httpReferrer: String? = null,
    val userAgent: String? = null,
    val status: ChannelStatus = ChannelStatus.WORKING,
    val latencyMs: Long? = null
)

data class IptvChannel(
    val id: String,
    val playlistId: String,
    val playlistName: String,
    val scope: PlaylistScope,
    val name: String,
    val category: String,
    val logoUrl: String? = null,
    val tvgId: String? = null,
    val tvgName: String? = null,
    val language: String? = null,
    val country: String? = null,
    val streamUrl: String,
    val httpReferrer: String? = null,
    val userAgent: String? = null,
    val status: ChannelStatus = ChannelStatus.UNTESTED,
    val latencyMs: Long? = null,
    val statusReason: String? = null,
    val lastCheckedAt: Long = 0L,
    val servers: List<ChannelServer> = emptyList()
) {
    fun resolvedServers(): List<ChannelServer> {
        if (servers.isNotEmpty()) return servers
        return listOf(
            ChannelServer(
                streamUrl = streamUrl,
                playlistId = playlistId,
                playlistName = playlistName,
                httpReferrer = httpReferrer,
                userAgent = userAgent,
                status = status,
                latencyMs = latencyMs
            )
        )
    }
}

data class EpgProgram(
    val title: String,
    val desc: String? = null,
    val startMs: Long,
    val stopMs: Long
)

data class EpgSnapshot(
    val now: EpgProgram,
    val next: EpgProgram?,
    val progressFraction: Float
)

data class ScanProgress(
    val active: Boolean = false,
    val label: String = "",
    val checked: Int = 0,
    val total: Int = 0,
    val workingFound: Int = 0
)

data class ParsedM3uResult(
    val channels: List<IptvChannel>,
    val epgUrls: List<String>
)

data class DeletedPlaylistEntry(
    val playlist: IptvPlaylist,
    val channels: List<IptvChannel> = emptyList(),
    val deletedAt: Long = System.currentTimeMillis()
)

data class ChannelFailureStat(
    val count: Int = 0,
    val lastFailedAt: Long = 0L
)

fun isSafeHttpUrl(raw: String?): Boolean {
    if (raw.isNullOrBlank()) return false
    val uri = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase() ?: return false
    return (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
}
