package com.cinemahub.tv.ui.screens

import android.content.Context
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.ChannelServer
import com.cinemahub.tv.data.CrashDiagnostics
import com.cinemahub.tv.data.EpgProgram
import com.cinemahub.tv.data.EpgSnapshot
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaText
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.util.IdentityHashMap
import kotlin.math.abs

private val StripCardShape = RoundedCornerShape(9.dp)
private val StripBadgeShape = RoundedCornerShape(4.dp)

private const val MAX_AUDIO_DELAY_RING_BYTES = 1_536_000 // ~1.5 MB hard cap for low-RAM TV boxes

private fun safeProgressFraction(raw: Float): Float =
    if (raw.isFinite()) raw.coerceIn(0f, 1f) else 0f

@OptIn(UnstableApi::class)
private class ChannelAudioDelayProcessor : BaseAudioProcessor() {
    @Volatile
    private var delayMs: Int = 0
    private var sampleRate: Int = 0
    private var bytesPerFrame: Int = 0
    private var ring: ByteArray = ByteArray(0)
    private var writePos: Int = 0

    fun setDelayMs(ms: Int) {
        delayMs = ms.coerceIn(0, 2000)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        // Safely bypass non-PCM-16BIT or unusual formats instead of throwing UnhandledAudioFormatException
        if (
            inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.channelCount !in 1..8 ||
            inputAudioFormat.sampleRate !in 8000..192000
        ) {
            sampleRate = 0
            bytesPerFrame = 0
            ring = ByteArray(0)
            writePos = 0
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val frameBytes = inputAudioFormat.bytesPerFrame.takeIf { it in 1..64 } ?: (inputAudioFormat.channelCount * 2)
        if (frameBytes !in 1..64) {
            sampleRate = 0
            bytesPerFrame = 0
            ring = ByteArray(0)
            writePos = 0
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        bytesPerFrame = frameBytes
        ring = ByteArray(0)
        writePos = 0
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val activeDelayMs = delayMs
        val curSampleRate = sampleRate
        val curFrameBytes = bytesPerFrame
        if (activeDelayMs <= 0 || curSampleRate <= 0 || curFrameBytes <= 0) {
            if (ring.isNotEmpty()) {
                ring = ByteArray(0)
                writePos = 0
            }
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        try {
            val targetFrames = ((curSampleRate.toLong() * activeDelayMs.toLong()) / 1000L).coerceAtLeast(1L)
            val rawBytes = (targetFrames * curFrameBytes.toLong()).coerceIn(
                curFrameBytes.toLong(),
                MAX_AUDIO_DELAY_RING_BYTES.toLong()
            ).toInt()
            val targetBytes = (rawBytes / curFrameBytes) * curFrameBytes
            if (targetBytes < curFrameBytes) {
                val out = replaceOutputBuffer(remaining)
                out.put(inputBuffer)
                out.flip()
                return
            }

            if (ring.size != targetBytes) {
                val next = ByteArray(targetBytes)
                if (ring.isNotEmpty() && writePos in 0 until ring.size) {
                    val keep = minOf(ring.size, targetBytes)
                    val alignedKeep = (keep / curFrameBytes) * curFrameBytes
                    if (alignedKeep > 0) {
                        val skip = ring.size - alignedKeep
                        val src = (writePos + skip) % ring.size
                        val firstPart = minOf(alignedKeep, ring.size - src)
                        val dstStart = targetBytes - alignedKeep
                        System.arraycopy(ring, src, next, dstStart, firstPart)
                        if (alignedKeep > firstPart) {
                            System.arraycopy(ring, 0, next, dstStart + firstPart, alignedKeep - firstPart)
                        }
                    }
                }
                ring = next
                writePos = 0
            }

            val out = replaceOutputBuffer(remaining)
            val ringSize = ring.size
            if (ringSize <= 0) {
                out.put(inputBuffer)
                out.flip()
                return
            }
            if (writePos !in 0 until ringSize) writePos = 0

            var left = remaining
            while (left > 0) {
                val space = ringSize - writePos
                val chunk = minOf(left, space)
                out.put(ring, writePos, chunk)
                inputBuffer.get(ring, writePos, chunk)
                writePos += chunk
                if (writePos >= ringSize) writePos = 0
                left -= chunk
            }
            out.flip()
        } catch (_: Throwable) {
            // Fall back to direct passthrough on OOM or any buffer error so playback never crashes
            ring = ByteArray(0)
            writePos = 0
            if (inputBuffer.hasRemaining()) {
                val out = replaceOutputBuffer(inputBuffer.remaining())
                out.put(inputBuffer)
                out.flip()
            }
        }
    }

    override fun onFlush() {
        if (ring.isNotEmpty()) ring.fill(0)
        writePos = 0
    }

    override fun onReset() {
        ring = ByteArray(0)
        writePos = 0
        sampleRate = 0
        bytesPerFrame = 0
    }
}

@OptIn(UnstableApi::class)
private class AudioLevelerController {
    private var attachedSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var attachedEnabled: Boolean = false
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    fun update(audioSessionId: Int, enabled: Boolean) {
        if (!enabled || audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) {
            release()
            return
        }
        if (attachedSessionId == audioSessionId && attachedEnabled && (dynamicsProcessing != null || loudnessEnhancer != null)) {
            runCatching { dynamicsProcessing?.setEnabled(true) }
            runCatching { loudnessEnhancer?.setEnabled(true) }
            return
        }
        release()
        attachedSessionId = audioSessionId
        attachedEnabled = true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dpResult = runCatching {
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    false,
                    0,
                    true,
                    1,
                    false,
                    0,
                    true
                )
                    .setInputGainAllChannelsTo(1.5f)
                    .setMbcAllChannelsTo(
                        DynamicsProcessing.Mbc(true, true, 1).apply {
                            setBand(
                                0,
                                DynamicsProcessing.MbcBand(
                                    true,
                                    20_000f,
                                    8f,
                                    140f,
                                    3.2f,
                                    -22f,
                                    8f,
                                    -65f,
                                    1.0f,
                                    2.5f,
                                    2.5f
                                )
                            )
                        }
                    )
                    .setLimiterAllChannelsTo(
                        DynamicsProcessing.Limiter(true, true, 0, 2f, 80f, 10f, -1.0f, 0f)
                    )
                    .build()
                DynamicsProcessing(0, audioSessionId, cfg).apply { setEnabled(true) }
            }.getOrNull()
            if (dpResult != null) {
                dynamicsProcessing = dpResult
                return
            }
        }

        loudnessEnhancer = runCatching {
            LoudnessEnhancer(audioSessionId).apply {
                setTargetGain(450)
                setEnabled(true)
            }
        }.getOrNull()
    }

    fun release() {
        runCatching {
            dynamicsProcessing?.setEnabled(false)
            dynamicsProcessing?.release()
        }
        dynamicsProcessing = null
        runCatching {
            loudnessEnhancer?.setEnabled(false)
            loudnessEnhancer?.release()
        }
        loudnessEnhancer = null
        attachedSessionId = C.AUDIO_SESSION_ID_UNSET
        attachedEnabled = false
    }
}

private fun resolutionDimensionsFor(cap: String): Pair<Int, Int> = when (cap) {
    "480" -> 854 to 480
    "720" -> 1280 to 720
    else -> 1920 to 1080
}

private fun formatResolutionChipLabel(mode: String): String = when (mode) {
    "480" -> "480p"
    "720" -> "720p"
    "1080" -> "1080p"
    else -> "Auto"
}

@OptIn(UnstableApi::class)
private fun applyResolutionCapToPlayer(player: ExoPlayer?, cap: String) {
    if (player == null) return
    val (maxW, maxH) = resolutionDimensionsFor(cap)
    runCatching {
        val ts = player.trackSelector
        if (ts is DefaultTrackSelector) {
            ts.parameters = ts.buildUponParameters()
                .setMaxVideoSize(maxW, maxH)
                .setExceedVideoConstraintsIfNecessary(true)
                .setForceHighestSupportedBitrate(false)
                .build()
        } else {
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setMaxVideoSize(maxW, maxH)
                .setForceHighestSupportedBitrate(false)
                .build()
        }
    }
}

@OptIn(UnstableApi::class)
private class PlayerHolder {
    var active: ExoPlayer? = null
    var activeAudioDelay: ChannelAudioDelayProcessor? = null
    var activeUsesCustomAudioSink: Boolean = false
    var standby: ExoPlayer? = null
    var standbyAudioDelay: ChannelAudioDelayProcessor? = null
    var standbyUsesCustomAudioSink: Boolean = false
    var standbyListener: Player.Listener? = null
    var playerView: PlayerView? = null
    val dualSlotPlayers = arrayOfNulls<ExoPlayer?>(2)
    val dualSlotViews = arrayOfNulls<PlayerView?>(2)
    val playerAudioDelayMap = IdentityHashMap<ExoPlayer, ChannelAudioDelayProcessor?>()
}

private val VALID_REQUIRED_STEP_MODES = setOf("recent", "frequent", "favorite", "category", "all")
private val VALID_OPTIONAL_STEP_MODES = setOf("none", "recent", "frequent", "favorite", "category", "all")

private fun sanitizeRequiredStepMode(mode: String, fallback: String): String =
    if (mode in VALID_REQUIRED_STEP_MODES) mode else fallback

private fun sanitizeOptionalStepMode(mode: String, fallback: String): String =
    if (mode in VALID_OPTIONAL_STEP_MODES) mode else fallback

private fun computeEnabledStepNumbers(step3Mode: String, step4Mode: String): IntArray {
    val has3 = step3Mode != "none"
    val has4 = step4Mode != "none"
    return when {
        has3 && has4 -> intArrayOf(1, 2, 3, 4)
        has3 -> intArrayOf(1, 2, 3)
        has4 -> intArrayOf(1, 2, 4)
        else -> intArrayOf(1, 2)
    }
}

private fun modeTitle(mode: String): String = when (mode) {
    "menu" -> "Menu"
    "recent" -> "Recent"
    "frequent" -> "Frequent"
    "favorite" -> "Favorites"
    "category" -> "Category"
    "all" -> "All"
    else -> "Off"
}

/**
 * Customizable 4-step down player controller optimized for Android TV 14 (2 GB RAM devices):
 * - True seamless load-first-then-switch zapping: the active channel keeps playing uninterrupted
 *   with audio & video until the on-demand muted standby ExoPlayer reaches STATE_READY, then swaps
 *   atomically with zero black screen (identical behavior in Main Profile and Separate Profile).
 * - Stock Media3 audio sink whenever a channel's sync offset is 0ms; attaches audio delay processor
 *   only when the user enables positive audio delay for a specific channel.
 * - Automatic configurable skip countdown on broken or timed-out streams, staying in the active list.
 */
@OptIn(UnstableApi::class)
@Composable
fun IptvPlayerScreen(
    initialChannel: IptvChannel,
    queue: List<IptvChannel>,
    brandGroups: List<CatalogData.BrandGroup> = emptyList(),
    recentIds: List<String> = emptyList(),
    watchCounts: Map<String, Int> = emptyMap(),
    favoriteIds: Set<String>,
    step2Mode: String = "recent",
    step3Mode: String = "category",
    step4Mode: String = "all",
    controlsTimeoutSeconds: Int = 10,
    stripNavMode: String = "instant",
    dualViewSplitPct: Int = 70,
    showRemoteHints: Boolean = true,
    remoteHintsOpacity: Int = 45,
    playbackResolutionMode: String = "auto",
    onSelectPlaybackResolutionMode: (String) -> Unit = {},
    bufferStartMs: Int = 1200,
    bufferMaxSec: Int = 18,
    autoBufferBoost: Boolean = true,
    serverTimeoutSeconds: Int = 4,
    autoAudioLeveling: Boolean = true,
    errorSkipSeconds: Int = 3,
    showSkipNowButton: Boolean = true,
    showStayHereButton: Boolean = true,
    epgMap: Map<String, List<EpgProgram>>,
    syncOffsets: Map<String, Int> = emptyMap(),
    onSetSyncOffset: (String, Int) -> Unit = { _, _ -> },
    savedMultiViewSlots: List<String> = emptyList(),
    onSaveMultiViewSlots: (List<String>) -> Unit = {},
    incognito: Boolean,
    onToggleFavorite: (String) -> Unit,
    onHideChannel: (String) -> Unit,
    onRecordChannelFailure: (String) -> Unit = {},
    onChannelChanged: (IptvChannel) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentChannel by remember(initialChannel.id) { mutableStateOf(initialChannel) }
    var downStep by remember { mutableIntStateOf(0) } // 0=hidden, 1=menu, 2..4=configured strips
    var lastVisibleStep by remember { mutableIntStateOf(1) }
    SideEffect {
        if (downStep > 0) lastVisibleStep = downStep
    }
    var browseStripIdx by remember { mutableIntStateOf(0) }
    var syncPanelOpen by remember { mutableStateOf(false) }
    var resPanelOpen by remember { mutableStateOf(false) }
    var serverPanelOpen by remember { mutableStateOf(false) }
    var activeServerIdx by remember(initialChannel.id) { mutableIntStateOf(0) }
    var pendingServerIdx by remember { mutableIntStateOf(0) }
    var activeStreamAttemptNonce by remember { mutableIntStateOf(0) }
    var hasReachedReadyForStream by remember { mutableStateOf(false) }
    var stallTimestampsMs by remember { mutableStateOf<List<Long>>(emptyList()) }
    var boostedBufferActive by remember { mutableStateOf(false) }
    var autoPromoted1080 by remember { mutableStateOf(false) }
    var autoCooldownUntilMs by remember { mutableLongStateOf(0L) }
    var multiViewMode by remember { mutableIntStateOf(1) } // 1 or 2
    var multiViewSlots by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var focusedSlot by remember { mutableIntStateOf(0) }
    var pausedSlots by remember { mutableStateOf(listOf(false, false)) }
    var zoomReturnState by remember { mutableStateOf<Triple<Int, List<IptvChannel>, Int>?>(null) }
    var syncStatusMsg by remember { mutableStateOf<String?>(null) }
    var syncStatusTick by remember { mutableIntStateOf(0) }
    var stripCategory by remember(initialChannel.id) { mutableStateOf(initialChannel.category.trim().ifBlank { "Other" }) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var zapToastVisible by remember { mutableStateOf(false) }
    var zapToastTick by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var pendingChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var zapTargetChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var lastZapAnchorId by remember(initialChannel.id) { mutableStateOf<String?>(null) }
    var lastZapAnchorAtMs by remember(initialChannel.id) { mutableLongStateOf(0L) }
    val failedSweepIds = remember(initialChannel.id) { LinkedHashSet<String>() }
    var playerError by remember { mutableStateOf<String?>(null) }
    var errorSkipCountdown by remember { mutableStateOf<Int?>(null) }
    var autoSkipCancelled by remember { mutableStateOf(false) }
    var lastSwitchDir by remember { mutableIntStateOf(1) }

    // Tracks which list (recent/frequent/favorite/category/all) triggered the current or last switch
    var lastSourceMode by remember { mutableStateOf("all") }
    var lastSourceCategory by remember(initialChannel.id) { mutableStateOf(initialChannel.category.trim().ifBlank { "Other" }) }
    var lastSourceStep by remember { mutableIntStateOf(0) }

    val rootFocus = remember { FocusRequester() }
    val firstControlFocus = remember { FocusRequester() }
    val syncAutoFocus = remember { FocusRequester() }
    val resPanelFocus = remember { FocusRequester() }
    val serverPanelFocus = remember { FocusRequester() }
    val errorRetryFocus = remember { FocusRequester() }
    var rootLostFocusTick by remember { mutableIntStateOf(0) }
    val step2RowState = rememberLazyListState()
    val step3RowState = rememberLazyListState()
    val step4RowState = rememberLazyListState()
    val stripRowState = when (downStep) {
        2 -> step2RowState
        3 -> step3RowState
        4 -> step4RowState
        else -> step2RowState
    }
    var lastScrolledStripKey by remember { mutableStateOf("") }
    var lastScrolledStripIdx by remember { mutableIntStateOf(-1) }

    val accent = if (incognito) IncognitoAccent else CinemaRed
    val epg = CatalogData.findEpgSnapshot(currentChannel, epgMap)
    val isFav = favoriteIds.contains(currentChannel.id)
    val currentSyncMs = (syncOffsets[currentChannel.id] ?: 0).coerceIn(-2000, 2000)

    val safePlaybackResMode = if (playbackResolutionMode in setOf("auto", "480", "720", "1080")) {
        playbackResolutionMode
    } else "auto"
    val effectiveResolutionCap = when (safePlaybackResMode) {
        "480", "720", "1080" -> safePlaybackResMode
        else -> if (autoPromoted1080) "1080" else "720"
    }
    val currentAutoAudioLeveling by rememberUpdatedState(autoAudioLeveling)
    val currentServerTimeoutSec by rememberUpdatedState(serverTimeoutSeconds.coerceIn(1, 10))
    val currentBufferStartMs by rememberUpdatedState(bufferStartMs.coerceIn(800, 4000))
    val currentBufferMaxSec by rememberUpdatedState(bufferMaxSec.coerceIn(8, 40))
    val currentAutoBufferBoost by rememberUpdatedState(autoBufferBoost)
    val currentEffectiveResCap by rememberUpdatedState(effectiveResolutionCap)

    fun serversFor(channel: IptvChannel): List<ChannelServer> {
        val list = channel.resolvedServers().filter { it.streamUrl.isNotBlank() }.take(5)
        if (list.isNotEmpty()) return list
        return listOf(
            ChannelServer(
                streamUrl = channel.streamUrl,
                playlistId = channel.playlistId,
                playlistName = channel.playlistName,
                httpReferrer = channel.httpReferrer,
                userAgent = channel.userAgent,
                status = channel.status,
                latencyMs = channel.latencyMs
            )
        )
    }

    fun showSyncToast(msg: String) {
        syncStatusMsg = msg
        syncStatusTick++
    }

    fun resolveZapAnchorId(): String {
        val activePending = zapTargetChannel?.id ?: pendingChannel?.id
        if (activePending != null) return activePending
        val remembered = lastZapAnchorId
        if (remembered != null && (System.currentTimeMillis() - lastZapAnchorAtMs) <= 10_000L) {
            return remembered
        }
        return currentChannel.id
    }

    fun rememberZapAnchor(channelId: String) {
        lastZapAnchorId = channelId
        lastZapAnchorAtMs = System.currentTimeMillis()
    }

    val playerHolder = remember { PlayerHolder() }
    val audioLeveler = remember { AudioLevelerController() }

    fun createExoPlayer(
        audioDelayProcessor: ChannelAudioDelayProcessor?,
        isStandby: Boolean = false
    ): ExoPlayer? {
        val created = runCatching {
            val applyBoost = boostedBufferActive && currentAutoBufferBoost
            val effStartMs = if (applyBoost) maxOf(currentBufferStartMs, 3_000) else currentBufferStartMs
            val effMaxSec = if (applyBoost) minOf(40, maxOf(currentBufferMaxSec + 10, 28)) else currentBufferMaxSec
            val effMaxMs = effMaxSec * 1000
            val effMinMs = (effMaxMs / 3).coerceIn(3_000, 12_000).coerceAtMost(effMaxMs)
            val effRebufferMs = maxOf(effStartMs + 1_800, 3_500).coerceAtMost(effMaxMs)

            val loadControl = if (isStandby) {
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        2_000,        // fast standby ready
                        effMaxMs,     // grows cleanly after swapping to active without rebuild
                        1_000,
                        effRebufferMs
                    )
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            } else {
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        effMinMs,
                        effMaxMs,
                        effStartMs,
                        effRebufferMs
                    )
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            }

            val (capW, capH) = resolutionDimensionsFor(currentEffectiveResCap)
            val trackSelector = DefaultTrackSelector(context).apply {
                parameters = buildUponParameters()
                    .setMaxVideoSize(capW, capH)
                    .setExceedVideoConstraintsIfNecessary(true)
                    .setForceHighestSupportedBitrate(false)
                    .build()
            }

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()

            val renderersFactory = if (audioDelayProcessor != null) {
                object : DefaultRenderersFactory(context) {
                    override fun buildAudioSink(
                        context: Context,
                        enableFloatOutput: Boolean,
                        enableAudioTrackPlaybackParams: Boolean
                    ): AudioSink? {
                        return try {
                            DefaultAudioSink.Builder(context)
                                .setEnableFloatOutput(enableFloatOutput)
                                .setAudioProcessors(arrayOf<AudioProcessor>(audioDelayProcessor))
                                .build()
                        } catch (_: Throwable) {
                            super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
                        }
                    }
                }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
                    .setEnableDecoderFallback(true)
            } else {
                // 100% stock Media3 audio pipeline for normal channels (syncMs <= 0)
                DefaultRenderersFactory(context)
                    .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
                    .setEnableDecoderFallback(true)
            }

            ExoPlayer.Builder(context, renderersFactory)
                .setTrackSelector(trackSelector)
                .setLoadControl(loadControl)
                // Standby MUST NOT steal audio focus while preloading behind the active live channel
                .setAudioAttributes(audioAttributes, !isStandby)
                .setHandleAudioBecomingNoisy(!isStandby)
                .build()
        }.recoverCatching {
            ExoPlayer.Builder(context).build().also {
                applyResolutionCapToPlayer(it, currentEffectiveResCap)
            }
        }.getOrNull()
        if (created != null) {
            playerHolder.playerAudioDelayMap[created] = audioDelayProcessor
        }
        return created
    }

    fun buildMediaSource(channel: IptvChannel, server: ChannelServer? = null): MediaSource? = runCatching {
        val cleanUrl = (server?.streamUrl ?: channel.streamUrl).trim()
        if (cleanUrl.isBlank()) return null
        val headers = HashMap<String, String>()
        val cleanRef = (server?.httpReferrer ?: channel.httpReferrer)?.replace("\r", "")?.replace("\n", "")?.trim()
        if (!cleanRef.isNullOrBlank()) {
            headers["Referer"] = cleanRef
        }
        val cleanUa = (server?.userAgent ?: channel.userAgent)?.replace("\r", "")?.replace("\n", "")?.trim()
            ?.takeIf { it.isNotBlank() } ?: "IPTV/2.2 (Android TV)"
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(10_000)
            .setUserAgent(cleanUa)
        if (headers.isNotEmpty()) {
            httpFactory.setDefaultRequestProperties(headers)
        }
        DefaultMediaSourceFactory(httpFactory).createMediaSource(MediaItem.fromUri(cleanUrl))
    }.getOrNull()

    fun releasePlayerSafely(player: ExoPlayer?, listener: Player.Listener? = null) {
        if (player == null) return
        playerHolder.playerAudioDelayMap.remove(player)
        if (listener != null) runCatching { player.removeListener(listener) }
        runCatching { player.stop() }
        runCatching { player.clearVideoSurface() }
        runCatching { player.clearMediaItems() }
        runCatching { player.release() }
    }

    var activePlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var transitionJob by remember { mutableStateOf<Job?>(null) }
    var zapDebounceJob by remember { mutableStateOf<Job?>(null) }
    var standbyTimeoutJob by remember { mutableStateOf<Job?>(null) }

    fun cancelStandby(clearPendingUi: Boolean = true) {
        standbyTimeoutJob?.cancel()
        standbyTimeoutJob = null
        val sb = playerHolder.standby
        val sbListener = playerHolder.standbyListener
        playerHolder.standby = null
        playerHolder.standbyListener = null
        playerHolder.standbyAudioDelay = null
        playerHolder.standbyUsesCustomAudioSink = false
        releasePlayerSafely(sb, sbListener)
        if (clearPendingUi) {
            pendingChannel = null
            pendingServerIdx = 0
        }
    }

    fun ensurePlayerForDelay(delayMs: Int, forceRecreate: Boolean = false): ExoPlayer? {
        val clamped = delayMs.coerceIn(0, 2000)
        val needsCustomSink = clamped > 0
        val existing = playerHolder.active
        if (!forceRecreate && existing != null && playerHolder.activeUsesCustomAudioSink == needsCustomSink) {
            playerHolder.activeAudioDelay?.setDelayMs(clamped)
            return existing
        }
        // Always release the old player FIRST so Android TV 14 never holds 2 hardware decoders at once
        runCatching { playerHolder.playerView?.player = null }
        releasePlayerSafely(existing)
        playerHolder.active = null
        playerHolder.activeAudioDelay = null
        playerHolder.activeUsesCustomAudioSink = false

        val nextProcessor = if (needsCustomSink) {
            ChannelAudioDelayProcessor().apply { setDelayMs(clamped) }
        } else {
            null
        }
        val created = createExoPlayer(nextProcessor)?.apply {
            playWhenReady = true
        }
        playerHolder.active = created
        playerHolder.activeAudioDelay = if (created != null) nextProcessor else null
        playerHolder.activeUsesCustomAudioSink = created != null && nextProcessor != null
        activePlayer = created
        if (created != null) {
            runCatching { playerHolder.playerView?.player = created }
        }
        return created
    }

    val safeStep2Mode = sanitizeRequiredStepMode(step2Mode, "recent")
    val safeStep3Mode = sanitizeOptionalStepMode(step3Mode, "category")
    val safeStep4Mode = sanitizeOptionalStepMode(step4Mode, "all")
    val currentStep2Mode by rememberUpdatedState(safeStep2Mode)
    val currentStep3Mode by rememberUpdatedState(safeStep3Mode)
    val currentStep4Mode by rememberUpdatedState(safeStep4Mode)

    fun modeForStep(step: Int): String = when (step) {
        1 -> "menu"
        2 -> currentStep2Mode
        3 -> currentStep3Mode
        4 -> currentStep4Mode
        else -> "none"
    }

    val activeMode = modeForStep(downStep)

    val (orderedDisplayCats, displayCategoryMap, brandByChannelId) = remember(queue, brandGroups) {
        CatalogData.buildDisplayCategories(queue, brandGroups)
    }

    // Group queue contiguously by effective category (enabled Brand Groups + categories >10 channels, else "Other")
    val groupedByCategory = remember(queue, orderedDisplayCats, displayCategoryMap, brandByChannelId) {
        val map = LinkedHashMap<String, MutableList<IptvChannel>>()
        for (cat in orderedDisplayCats) map[cat] = mutableListOf()
        for (ch in queue) {
            val cat = CatalogData.effectiveCategory(ch, displayCategoryMap, brandByChannelId)
            map.getOrPut(cat) { mutableListOf() }.add(ch)
        }
        map.filterValues { it.isNotEmpty() }.toMap(LinkedHashMap())
    }
    val categoryNames = remember(groupedByCategory) { groupedByCategory.keys.toList() }
    val orderedByCategory = remember(groupedByCategory) { groupedByCategory.values.flatten() }
    val channelById = remember(orderedByCategory) { orderedByCategory.associateBy { it.id } }
    val currentEffectiveCategory = CatalogData.effectiveCategory(currentChannel, displayCategoryMap, brandByChannelId)
    val currentCategoryChannels = groupedByCategory[currentEffectiveCategory].orEmpty()
    val inCategoryIdx = currentCategoryChannels.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)

    // Session tape for "recent" mode: strictly capped to 10 recently watched channels (no full-catalog padding)
    var sessionTape by remember(initialChannel.id) {
        val ordered = LinkedHashSet<String>()
        ordered.add(initialChannel.id)
        for (id in recentIds) {
            if (ordered.size >= CatalogData.MAX_RECENT_DISPLAY) break
            if (channelById.containsKey(id)) ordered.add(id)
        }
        mutableStateOf(ordered.toList())
    }
    var sessionIdx by remember(initialChannel.id) { mutableIntStateOf(0) }

    val recentStripChannels = remember(sessionTape, channelById) {
        sessionTape.mapNotNull { channelById[it] }.take(CatalogData.MAX_RECENT_DISPLAY)
    }
    val activeRecentIdx = remember(recentStripChannels, currentChannel.id, sessionIdx) {
        val idx = recentStripChannels.indexOfFirst { it.id == currentChannel.id }
        if (idx >= 0) idx else sessionIdx.coerceIn(0, (recentStripChannels.size - 1).coerceAtLeast(0))
    }

    // Stable base lists (do NOT depend on currentChannel so switching never reshuffles or stalls)
    val frequentBaseChannels = remember(orderedByCategory, watchCounts, channelById) {
        watchCounts.entries
            .filter { it.value > 0 && channelById.containsKey(it.key) }
            .sortedByDescending { it.value }
            .mapNotNull { channelById[it.key] }
    }
    val frequentStripChannels = remember(frequentBaseChannels, currentChannel.id) {
        if (frequentBaseChannels.any { it.id == currentChannel.id }) frequentBaseChannels
        else listOf(currentChannel) + frequentBaseChannels
    }

    val favoriteBaseChannels = remember(orderedByCategory, favoriteIds) {
        orderedByCategory.filter { favoriteIds.contains(it.id) }
    }
    val favoriteStripChannels = remember(favoriteBaseChannels, currentChannel.id) {
        if (favoriteBaseChannels.any { it.id == currentChannel.id }) favoriteBaseChannels
        else listOf(currentChannel) + favoriteBaseChannels
    }

    val categoryChannels = remember(groupedByCategory, stripCategory) {
        groupedByCategory[stripCategory] ?: listOf(currentChannel)
    }

    val activeStripChannels = remember(
        activeMode,
        recentStripChannels,
        frequentStripChannels,
        favoriteStripChannels,
        categoryChannels,
        orderedByCategory,
        currentChannel
    ) {
        val raw = when (activeMode) {
            "recent" -> if (recentStripChannels.isNotEmpty()) recentStripChannels else listOf(currentChannel)
            "frequent" -> if (frequentStripChannels.isNotEmpty()) frequentStripChannels else listOf(currentChannel)
            "favorite" -> if (favoriteStripChannels.isNotEmpty()) favoriteStripChannels else listOf(currentChannel)
            "category" -> if (categoryChannels.isNotEmpty()) categoryChannels else listOf(currentChannel)
            "all" -> if (orderedByCategory.isNotEmpty()) orderedByCategory else listOf(currentChannel)
            else -> emptyList()
        }
        raw.distinctBy { it.id }
    }

    val activeStripIdx = remember(activeStripChannels, currentChannel.id, activeMode, activeRecentIdx) {
        if (activeMode == "recent") activeRecentIdx.coerceIn(0, (activeStripChannels.size - 1).coerceAtLeast(0))
        else activeStripChannels.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
    }

    val isConfirmStripNav = stripNavMode == "confirm"
    val cursorStripIdx = remember(isConfirmStripNav, browseStripIdx, activeStripIdx, activeStripChannels.size) {
        val raw = if (isConfirmStripNav) browseStripIdx else activeStripIdx
        raw.coerceIn(0, (activeStripChannels.size - 1).coerceAtLeast(0))
    }

    val activeAllIdx = remember(orderedByCategory, currentChannel.id) {
        orderedByCategory.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
    }

    fun listLabelFor(mode: String, catName: String): String = when (mode) {
        "recent" -> "Recent"
        "frequent" -> "Frequent"
        "favorite" -> "Favorites"
        "category" -> catName.ifBlank { "Category" }
        else -> "All"
    }

    fun resolveErrorContext(): Triple<String, String, Int> {
        return if (downStep >= 2 && activeMode != "none") {
            Triple(activeMode, stripCategory, downStep)
        } else {
            Triple(lastSourceMode, lastSourceCategory, lastSourceStep)
        }
    }

    fun getNextInMode(
        from: IptvChannel,
        dir: Int,
        mode: String,
        catName: String
    ): Triple<IptvChannel, String, Boolean>? {
        val step = if (dir < 0) -1 else 1
        return when (mode) {
            "recent" -> {
                if (recentStripChannels.size <= 1) return null
                val idx = recentStripChannels.indexOfFirst { it.id == from.id }
                val base = if (idx >= 0) idx else activeRecentIdx
                val nextIdx = (base + step + recentStripChannels.size) % recentStripChannels.size
                val target = recentStripChannels.getOrNull(nextIdx) ?: return null
                Triple(target, catName, true)
            }
            "frequent" -> {
                if (frequentStripChannels.size <= 1) return null
                val idx = frequentStripChannels.indexOfFirst { it.id == from.id }
                val base = if (idx >= 0) idx else 0
                val nextIdx = (base + step + frequentStripChannels.size) % frequentStripChannels.size
                val target = frequentStripChannels.getOrNull(nextIdx) ?: return null
                Triple(target, catName, false)
            }
            "favorite" -> {
                if (favoriteStripChannels.size <= 1) return null
                val idx = favoriteStripChannels.indexOfFirst { it.id == from.id }
                val base = if (idx >= 0) idx else 0
                val nextIdx = (base + step + favoriteStripChannels.size) % favoriteStripChannels.size
                val target = favoriteStripChannels.getOrNull(nextIdx) ?: return null
                Triple(target, catName, false)
            }
            "category" -> {
                val catList = groupedByCategory[catName].orEmpty()
                if (catList.isNotEmpty()) {
                    val idx = catList.indexOfFirst { it.id == from.id }
                    if (idx >= 0) {
                        val nextIdx = idx + step
                        if (nextIdx in catList.indices) {
                            return Triple(catList[nextIdx], catName, false)
                        }
                        if (categoryNames.size > 1) {
                            val catPos = categoryNames.indexOf(catName).coerceAtLeast(0)
                            val nextCat = categoryNames[(catPos + step + categoryNames.size) % categoryNames.size]
                            val nextCatList = groupedByCategory[nextCat].orEmpty()
                            val target = if (step > 0) nextCatList.firstOrNull() else nextCatList.lastOrNull()
                            if (target != null) return Triple(target, nextCat, false)
                        }
                        if (catList.size > 1) {
                            val wrapped = (idx + step + catList.size) % catList.size
                            return Triple(catList[wrapped], catName, false)
                        }
                        return null
                    }
                }
                if (orderedByCategory.size <= 1) return null
                val idx = orderedByCategory.indexOfFirst { it.id == from.id }
                val base = if (idx >= 0) idx else activeAllIdx
                val nextIdx = (base + step + orderedByCategory.size) % orderedByCategory.size
                val target = orderedByCategory.getOrNull(nextIdx) ?: return null
                Triple(target, CatalogData.effectiveCategory(target, displayCategoryMap, brandByChannelId), false)
            }
            else -> {
                if (orderedByCategory.size <= 1) return null
                val idx = orderedByCategory.indexOfFirst { it.id == from.id }
                val base = if (idx >= 0) idx else activeAllIdx
                val nextIdx = (base + step + orderedByCategory.size) % orderedByCategory.size
                val target = orderedByCategory.getOrNull(nextIdx) ?: return null
                Triple(target, CatalogData.effectiveCategory(target, displayCategoryMap, brandByChannelId), false)
            }
        }
    }

    val errorCtx = resolveErrorContext()
    val errorListLabel = listLabelFor(errorCtx.first, errorCtx.second)
    val errorSkipTarget = remember(
        errorCtx,
        currentChannel.id,
        lastSwitchDir,
        recentStripChannels,
        frequentStripChannels,
        favoriteStripChannels,
        groupedByCategory,
        categoryNames,
        orderedByCategory
    ) {
        getNextInMode(currentChannel, lastSwitchDir, errorCtx.first, errorCtx.second)?.first
    }

    fun applyChannelMetadata(
        channel: IptvChannel,
        keepStep: Int,
        showToastIfHidden: Boolean,
        updateTapeFromJump: Boolean,
        sourceMode: String = lastSourceMode,
        sourceCategory: String = lastSourceCategory,
        deferParentNotify: Boolean = false
    ) {
        val previousId = currentChannel.id
        currentChannel = channel
        val resolvedCat = if (sourceMode == "category" && sourceCategory.isNotBlank()) {
            sourceCategory
        } else if (modeForStep(keepStep) != "category") {
            CatalogData.effectiveCategory(channel, displayCategoryMap, brandByChannelId)
        } else {
            stripCategory
        }
        stripCategory = resolvedCat
        lastSourceMode = sourceMode
        lastSourceCategory = resolvedCat
        lastSourceStep = keepStep
        playerError = null
        errorSkipCountdown = null
        autoSkipCancelled = false
        downStep = keepStep
        if (deferParentNotify) {
            scope.launch {
                delay(250L)
                onChannelChanged(channel)
            }
        } else {
            onChannelChanged(channel)
        }

        if (!updateTapeFromJump) {
            val tapeIdx = sessionTape.indexOf(channel.id)
            if (tapeIdx >= 0) sessionIdx = tapeIdx
        } else if (previousId != channel.id) {
            val curList = sessionTape.toMutableList()
            val prevPos = curList.indexOf(previousId)
            val insertAt = if (prevPos >= 0) prevPos + 1 else 0
            val existingNew = curList.indexOf(channel.id)
            var nextIdx: Int
            if (existingNew >= 0) {
                curList.removeAt(existingNew)
                val adjustedInsert = if (existingNew < insertAt) insertAt - 1 else insertAt
                nextIdx = adjustedInsert.coerceIn(0, curList.size)
                curList.add(nextIdx, channel.id)
            } else {
                nextIdx = insertAt.coerceIn(0, curList.size)
                curList.add(nextIdx, channel.id)
            }
            // Keep Recent strictly capped to 10 channels while preserving the active channel
            while (curList.size > CatalogData.MAX_RECENT_DISPLAY) {
                val removeIdx = if (nextIdx >= curList.lastIndex) 0 else curList.lastIndex
                curList.removeAt(removeIdx)
                if (removeIdx < nextIdx) nextIdx--
            }
            sessionIdx = nextIdx.coerceIn(0, curList.lastIndex)
            sessionTape = curList
        }

        if (showToastIfHidden && keepStep == 0) {
            zapToastVisible = true
            zapToastTick++
        } else if (keepStep > 0) {
            zapToastVisible = false
            interactionTick++
        }
    }

    var activeFailHandler: ((String, Int) -> Unit)? = null

    fun playDirect(
        channel: IptvChannel,
        keepStep: Int = downStep,
        showToastIfHidden: Boolean = false,
        updateTapeFromJump: Boolean = true,
        sourceMode: String = if (keepStep >= 2 && activeMode != "none") activeMode else lastSourceMode,
        sourceCategory: String = stripCategory,
        deferParentNotify: Boolean = false,
        serverIdx: Int = 0,
        forceRecreatePlayer: Boolean = false,
        resetSweep: Boolean = true
    ) {
        zapDebounceJob?.cancel()
        zapDebounceJob = null
        zapTargetChannel = null
        cancelStandby(clearPendingUi = true)

        if (resetSweep) {
            failedSweepIds.clear()
        }
        val isSameChannel = channel.id == currentChannel.id
        if (!isSameChannel) {
            stallTimestampsMs = emptyList()
            boostedBufferActive = false
            autoPromoted1080 = false
        }
        val servers = serversFor(channel)
        val safeServerIdx = serverIdx.coerceIn(0, (servers.size - 1).coerceAtLeast(0))
        val chosenServer = servers.getOrNull(safeServerIdx)

        activeServerIdx = safeServerIdx
        hasReachedReadyForStream = false
        activeStreamAttemptNonce++
        isBuffering = true
        applyChannelMetadata(
            channel,
            keepStep,
            showToastIfHidden,
            updateTapeFromJump,
            sourceMode,
            sourceCategory,
            deferParentNotify = deferParentNotify
        )
        val targetDelayMs = (syncOffsets[channel.id] ?: 0).coerceIn(0, 2000)
        val player = ensurePlayerForDelay(targetDelayMs, forceRecreate = forceRecreatePlayer)
        if (player == null) {
            isBuffering = false
            playerError = "Could not initialize video player on this TV."
            autoSkipCancelled = true
            if (downStep == 0) downStep = 1
            return
        }
        applyResolutionCapToPlayer(player, effectiveResolutionCap)

        val source = buildMediaSource(channel, chosenServer)
        if (source == null) {
            val handler = activeFailHandler
            if (handler != null) {
                handler("Stream link could not be opened.", safeServerIdx)
            } else {
                isBuffering = false
                playerError = "Stream link could not be opened."
                autoSkipCancelled = false
            }
            return
        }

        val prepared = runCatching {
            if (player.playbackState != Player.STATE_IDLE || player.mediaItemCount > 0) {
                player.stop()
                player.clearMediaItems()
            }
            player.setMediaSource(source)
            player.prepare()
            player.volume = 1f
            player.playWhenReady = true
        }
        if (prepared.isFailure) {
            val handler = activeFailHandler
            if (handler != null) {
                handler("Stream could not be played.", safeServerIdx)
            } else {
                isBuffering = false
                playerError = "Stream could not be played."
                autoSkipCancelled = false
            }
        }
    }

    /**
     * Load-first-then-switch seamless channel transition with server cascade:
     * Keeps the active channel playing uninterrupted while preloading S1..S5 on the target channel,
     * falling through to backup servers after serverTimeoutSeconds or error, and advancing cleanly
     * to the next channel if all running servers on the target channel fail.
     */
    fun startSeamlessSwitch(
        channel: IptvChannel,
        keepStep: Int,
        showToastIfHidden: Boolean,
        updateTapeFromJump: Boolean,
        sourceMode: String,
        sourceCategory: String,
        serverIdx: Int = 0,
        channelHopsRemaining: Int = (orderedByCategory.size - 1).coerceIn(1, 12),
        visitedIds: Set<String> = emptySet()
    ) {
        val servers = serversFor(channel)
        val safeServerIdx = serverIdx.coerceIn(0, (servers.size - 1).coerceAtLeast(0))
        val chosenServer = servers.getOrNull(safeServerIdx)

        if (channel.id == currentChannel.id && safeServerIdx == activeServerIdx && playerError == null) {
            cancelStandby(clearPendingUi = true)
            zapTargetChannel = null
            return
        }
        if (playerHolder.active == null || playerError != null) {
            rememberZapAnchor(channel.id)
            playDirect(channel, keepStep, showToastIfHidden, updateTapeFromJump, sourceMode, sourceCategory, serverIdx = safeServerIdx)
            return
        }

        rememberZapAnchor(channel.id)

        fun tryNextServerOrChannel(failureVerb: String) {
            if (safeServerIdx + 1 < servers.size) {
                val nextSrv = safeServerIdx + 1
                if (channel.id == currentChannel.id) {
                    showSyncToast("Server ${nextSrv + 1}/${servers.size}…")
                }
                startSeamlessSwitch(
                    channel = channel,
                    keepStep = keepStep,
                    showToastIfHidden = showToastIfHidden,
                    updateTapeFromJump = updateTapeFromJump,
                    sourceMode = sourceMode,
                    sourceCategory = sourceCategory,
                    serverIdx = nextSrv,
                    channelHopsRemaining = channelHopsRemaining,
                    visitedIds = visitedIds
                )
                return
            }
            val nextVisited = visitedIds + channel.id
            if (channelHopsRemaining > 0 && channel.id != currentChannel.id) {
                var probeChannel = channel
                var probeCategory = sourceCategory
                var chosenInfo: Triple<IptvChannel, String, Boolean>? = null
                val maxWalk = orderedByCategory.size.coerceAtLeast(1)
                for (stepAttempt in 0 until maxWalk) {
                    val info = getNextInMode(probeChannel, lastSwitchDir, sourceMode, probeCategory) ?: break
                    val candidate = info.first
                    if (candidate.id == probeChannel.id) break
                    if (candidate.id != currentChannel.id && !nextVisited.contains(candidate.id)) {
                        chosenInfo = info
                        break
                    }
                    probeChannel = candidate
                    probeCategory = info.second
                }
                if (chosenInfo != null) {
                    val nextTarget = chosenInfo.first
                    if (chosenInfo.third) {
                        val idx = recentStripChannels.indexOfFirst { it.id == nextTarget.id }
                        if (idx >= 0) sessionIdx = idx
                    }
                    rememberZapAnchor(nextTarget.id)
                    zapTargetChannel = nextTarget
                    showSyncToast("${channel.name} $failureVerb — trying ${nextTarget.name}")
                    startSeamlessSwitch(
                        channel = nextTarget,
                        keepStep = keepStep,
                        showToastIfHidden = showToastIfHidden,
                        updateTapeFromJump = !chosenInfo.third,
                        sourceMode = sourceMode,
                        sourceCategory = chosenInfo.second,
                        serverIdx = 0,
                        channelHopsRemaining = channelHopsRemaining - 1,
                        visitedIds = nextVisited
                    )
                    return
                }
            }
            zapTargetChannel = null
            zapToastVisible = false
            rememberZapAnchor(channel.id)
            showSyncToast("${channel.name} $failureVerb — staying on ${currentChannel.name}")
        }

        val source = buildMediaSource(channel, chosenServer)
        if (source == null) {
            cancelStandby(clearPendingUi = true)
            tryNextServerOrChannel("couldn't open")
            return
        }

        cancelStandby(clearPendingUi = false)
        pendingChannel = channel
        pendingServerIdx = safeServerIdx
        if (showToastIfHidden && keepStep == 0) {
            zapToastVisible = true
            zapToastTick++
        }

        val targetDelayMs = (syncOffsets[channel.id] ?: 0).coerceIn(0, 2000)
        val needsCustomSink = targetDelayMs > 0
        val nextProcessor = if (needsCustomSink) {
            ChannelAudioDelayProcessor().apply { setDelayMs(targetDelayMs) }
        } else {
            null
        }
        val standby = createExoPlayer(nextProcessor, isStandby = true)
        if (standby == null) {
            playDirect(channel, keepStep, showToastIfHidden, updateTapeFromJump, sourceMode, sourceCategory, serverIdx = safeServerIdx)
            return
        }

        var swapped = false
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (swapped || playerHolder.standby !== standby) return
                if (playbackState == Player.STATE_READY) {
                    swapped = true
                    standbyTimeoutJob?.cancel()
                    standbyTimeoutJob = null
                    runCatching { standby.removeListener(this) }

                    val oldActive = playerHolder.active
                    runCatching {
                        oldActive?.volume = 0f
                        oldActive?.playWhenReady = false
                    }
                    runCatching {
                        standby.volume = 1f
                        standby.playWhenReady = true
                        playerHolder.playerView?.player = standby
                    }
                    playerHolder.active = standby
                    playerHolder.activeAudioDelay = nextProcessor
                    playerHolder.activeUsesCustomAudioSink = needsCustomSink
                    playerHolder.standby = null
                    playerHolder.standbyListener = null
                    playerHolder.standbyAudioDelay = null
                    playerHolder.standbyUsesCustomAudioSink = false

                    val switchedChannel = channel.id != currentChannel.id
                    if (switchedChannel) {
                        stallTimestampsMs = emptyList()
                        boostedBufferActive = false
                        autoPromoted1080 = false
                        failedSweepIds.clear()
                        lastZapAnchorId = null
                        lastZapAnchorAtMs = 0L
                    }
                    activeServerIdx = safeServerIdx
                    pendingServerIdx = 0
                    hasReachedReadyForStream = true
                    activeStreamAttemptNonce++

                    activePlayer = standby
                    isPlaying = true
                    isBuffering = false
                    pendingChannel = null
                    zapTargetChannel = null

                    applyChannelMetadata(
                        channel = channel,
                        keepStep = keepStep,
                        showToastIfHidden = showToastIfHidden,
                        updateTapeFromJump = if (switchedChannel) updateTapeFromJump else false,
                        sourceMode = sourceMode,
                        sourceCategory = sourceCategory,
                        deferParentNotify = true
                    )
                    applyResolutionCapToPlayer(standby, effectiveResolutionCap)
                    audioLeveler.update(standby.audioSessionId, currentAutoAudioLeveling)
                    releasePlayerSafely(oldActive)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (swapped || playerHolder.standby !== standby) return
                swapped = true
                standbyTimeoutJob?.cancel()
                standbyTimeoutJob = null
                cancelStandby(clearPendingUi = true)

                val code = error.errorCode
                val msg = error.message.orEmpty().lowercase()
                val isDecoderConflict =
                    code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                        code == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                        code == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                        msg.contains("decoder") ||
                        msg.contains("codec")

                if (isDecoderConflict) {
                    zapTargetChannel = null
                    playDirect(
                        channel,
                        keepStep = keepStep,
                        showToastIfHidden = showToastIfHidden,
                        updateTapeFromJump = updateTapeFromJump,
                        sourceMode = sourceMode,
                        sourceCategory = sourceCategory,
                        deferParentNotify = true,
                        serverIdx = safeServerIdx
                    )
                } else {
                    tryNextServerOrChannel("offline")
                }
            }
        }

        playerHolder.standby = standby
        playerHolder.standbyAudioDelay = nextProcessor
        playerHolder.standbyUsesCustomAudioSink = needsCustomSink
        playerHolder.standbyListener = listener

        val started = runCatching {
            standby.volume = 0f
            standby.addListener(listener)
            standby.setMediaSource(source)
            standby.prepare()
            standby.playWhenReady = true
        }
        if (started.isFailure) {
            cancelStandby(clearPendingUi = true)
            tryNextServerOrChannel("couldn't start")
            return
        }

        standbyTimeoutJob = scope.launch {
            delay(currentServerTimeoutSec * 1000L)
            if (!swapped && playerHolder.standby === standby) {
                swapped = true
                cancelStandby(clearPendingUi = true)
                tryNextServerOrChannel("timed out")
            }
        }
    }

    fun applySyncOffsetForCurrentChannel(nextOffsetMs: Int, toastMessage: String) {
        val clamped = nextOffsetMs.coerceIn(-2000, 2000)
        val prevNeedsCustom = playerHolder.activeUsesCustomAudioSink
        val nextNeedsCustom = clamped > 0
        onSetSyncOffset(currentChannel.id, clamped)
        if (prevNeedsCustom != nextNeedsCustom) {
            val chosenServer = serversFor(currentChannel).getOrNull(activeServerIdx)
            val player = ensurePlayerForDelay(clamped.coerceAtLeast(0))
            val source = buildMediaSource(currentChannel, chosenServer)
            if (player != null && source != null) {
                isBuffering = true
                hasReachedReadyForStream = false
                activeStreamAttemptNonce++
                applyResolutionCapToPlayer(player, effectiveResolutionCap)
                runCatching {
                    player.stop()
                    player.clearMediaItems()
                    player.setMediaSource(source)
                    player.prepare()
                    player.volume = 1f
                    player.playWhenReady = true
                }
            }
        } else {
            playerHolder.activeAudioDelay?.setDelayMs(clamped.coerceAtLeast(0))
        }
        showSyncToast(toastMessage)
        interactionTick++
    }

    // Move focus to sibling leaf rootFocus BEFORE unmounting Step 1 buttons and serialize rapid presses
    fun transitionStep(nextStep: Int) {
        runCatching {
            transitionJob?.cancel()
            transitionJob = null
            if (nextStep == downStep) return
            CrashDiagnostics.recordAction("Player step $downStep->$nextStep (${currentChannel.name})")
            val nextMode = modeForStep(nextStep)
            if (nextMode == "category") {
                stripCategory = CatalogData.effectiveCategory(currentChannel, displayCategoryMap, brandByChannelId)
            }
            if (nextStep >= 2) {
                val initIdx = when (nextMode) {
                    "recent" -> activeRecentIdx
                    "frequent" -> frequentStripChannels.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
                    "favorite" -> favoriteStripChannels.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
                    "category" -> {
                        val cat = CatalogData.effectiveCategory(currentChannel, displayCategoryMap, brandByChannelId)
                        (groupedByCategory[cat] ?: emptyList()).indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
                    }
                    "all" -> orderedByCategory.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
                    else -> 0
                }
                browseStripIdx = initIdx
            }
            if (downStep == 1 && nextStep != 1) {
                syncPanelOpen = false
                resPanelOpen = false
                serverPanelOpen = false
                transitionJob = scope.launch {
                    runCatching { rootFocus.requestFocus() }
                    withFrameNanos { }
                    downStep = nextStep
                }
            } else {
                downStep = nextStep
            }
        }.onFailure { err ->
            CrashDiagnostics.recordCaughtDiagnostic("transitionStep", err)
        }
    }

    fun buildAutoFilledMultiSlots(primary: IptvChannel): List<IptvChannel> {
        val result = ArrayList<IptvChannel>(2)
        val seen = HashSet<String>()
        fun tryAdd(ch: IptvChannel?) {
            if (ch == null || result.size >= 2 || !seen.add(ch.id)) return
            result.add(ch)
        }
        tryAdd(primary)
        val byId = queue.associateBy { it.id }
        savedMultiViewSlots.forEach { tryAdd(byId[it]) }
        recentIds.forEach { tryAdd(byId[it]) }
        queue.forEach { tryAdd(it) }
        while (result.size < 2) result.add(primary)
        return result
    }

    fun releaseDualSlotSafely(slotIdx: Int) {
        val existing = playerHolder.dualSlotPlayers.getOrNull(slotIdx)
        runCatching { playerHolder.dualSlotViews.getOrNull(slotIdx)?.player = null }
        if (slotIdx in playerHolder.dualSlotViews.indices) playerHolder.dualSlotViews[slotIdx] = null
        if (slotIdx in playerHolder.dualSlotPlayers.indices) playerHolder.dualSlotPlayers[slotIdx] = null
        if (existing != null && existing !== playerHolder.active) {
            releasePlayerSafely(existing)
        }
    }

    fun releaseSinglePlayersForMultiView() {
        zapDebounceJob?.cancel()
        zapDebounceJob = null
        cancelStandby(clearPendingUi = true)
        zapTargetChannel = null
        runCatching { playerHolder.playerView?.player = null }
        releasePlayerSafely(playerHolder.active)
        playerHolder.active = null
        playerHolder.activeAudioDelay = null
        playerHolder.activeUsesCustomAudioSink = false
        activePlayer = null
    }

    fun handoffActiveToDualSlot(targetIdx: Int, targetChannel: IptvChannel) {
        zapDebounceJob?.cancel()
        zapDebounceJob = null
        cancelStandby(clearPendingUi = true)
        zapTargetChannel = null

        val cleanUrl = targetChannel.streamUrl.trim()
        val active = playerHolder.active
        val canTransfer = active != null &&
            playerError == null &&
            cleanUrl.isNotBlank() &&
            active.playbackState != Player.STATE_IDLE &&
            active.playerError == null &&
            active.currentMediaItem?.localConfiguration?.uri?.toString() == cleanUrl

        for (i in 0..1) {
            releaseDualSlotSafely(i)
        }

        runCatching { playerHolder.playerView?.player = null }
        if (canTransfer && active != null && targetIdx in playerHolder.dualSlotPlayers.indices) {
            playerHolder.playerAudioDelayMap[active] = playerHolder.activeAudioDelay
            runCatching {
                active.volume = 1f
                active.playWhenReady = true
            }
            playerHolder.dualSlotPlayers[targetIdx] = active
            playerHolder.active = null
            playerHolder.activeAudioDelay = null
            playerHolder.activeUsesCustomAudioSink = false
            activePlayer = null
        } else {
            releasePlayerSafely(active)
            playerHolder.active = null
            playerHolder.activeAudioDelay = null
            playerHolder.activeUsesCustomAudioSink = false
            activePlayer = null
        }
    }

    fun reclaimDualSlotToSingle(
        slotIdx: Int,
        target: IptvChannel,
        nextZoomState: Triple<Int, List<IptvChannel>, Int>?
    ) {
        val safeIdx = slotIdx.coerceIn(0, 1)
        val passiveIdx = 1 - safeIdx
        zapDebounceJob?.cancel()
        zapDebounceJob = null
        cancelStandby(clearPendingUi = true)
        zapTargetChannel = null

        // Stop & release passive slot first so 2 GB RAM TV boxes stay within decoder budget
        releaseDualSlotSafely(passiveIdx)

        val claimed = playerHolder.dualSlotPlayers.getOrNull(safeIdx)
        val cleanUrl = target.streamUrl.trim()
        val targetDelayMs = (syncOffsets[target.id] ?: 0).coerceIn(0, 2000)
        val needsCustomSink = targetDelayMs > 0
        val claimedProcessor = if (claimed != null) playerHolder.playerAudioDelayMap[claimed] else null
        val claimedHasCustomSink = claimedProcessor != null
        val canReuse = claimed != null &&
            cleanUrl.isNotBlank() &&
            claimed.playbackState != Player.STATE_IDLE &&
            claimed.playerError == null &&
            claimed.currentMediaItem?.localConfiguration?.uri?.toString() == cleanUrl &&
            claimedHasCustomSink == needsCustomSink

        runCatching { playerHolder.dualSlotViews.getOrNull(safeIdx)?.player = null }
        playerHolder.dualSlotViews[safeIdx] = null
        playerHolder.dualSlotPlayers[safeIdx] = null

        zoomReturnState = nextZoomState
        pausedSlots = listOf(false, false)

        if (canReuse && claimed != null) {
            claimedProcessor?.setDelayMs(targetDelayMs)
            applyResolutionCapToPlayer(claimed, effectiveResolutionCap)
            runCatching {
                claimed.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    true
                )
                claimed.volume = 1f
                claimed.playWhenReady = true
            }
            playerHolder.active = claimed
            playerHolder.activeAudioDelay = claimedProcessor
            playerHolder.activeUsesCustomAudioSink = claimedHasCustomSink
            activePlayer = claimed
            hasReachedReadyForStream = claimed.playbackState == Player.STATE_READY
            isPlaying = claimed.playWhenReady
            isBuffering = claimed.playbackState == Player.STATE_BUFFERING
            multiViewMode = 1
            applyChannelMetadata(
                channel = target,
                keepStep = 0,
                showToastIfHidden = true,
                updateTapeFromJump = true,
                sourceMode = "all",
                sourceCategory = stripCategory,
                deferParentNotify = true
            )
        } else {
            if (claimed != null) {
                releasePlayerSafely(claimed)
            }
            multiViewMode = 1
            playDirect(
                target,
                keepStep = 0,
                showToastIfHidden = true,
                updateTapeFromJump = true,
                sourceMode = "all",
                sourceCategory = stripCategory,
                deferParentNotify = true
            )
        }
    }

    fun toggleActiveSlotPause() {
        val safeIdx = focusedSlot.coerceIn(0, 1)
        val next = pausedSlots.toMutableList()
        while (next.size < 2) next.add(false)
        next[safeIdx] = !next[safeIdx]
        pausedSlots = next
    }

    fun enterMultiViewMode(nextMode: Int) {
        syncPanelOpen = false
        resPanelOpen = false
        serverPanelOpen = false
        val clampedMode = if (nextMode == 2) 2 else 1
        if (clampedMode == 1) {
            val activeCh = if (multiViewMode > 1) multiViewSlots.getOrNull(focusedSlot) ?: currentChannel else currentChannel
            if (multiViewMode > 1) {
                reclaimDualSlotToSingle(focusedSlot, activeCh, nextZoomState = null)
            } else {
                multiViewMode = 1
                pausedSlots = listOf(false, false)
                zoomReturnState = null
            }
            return
        }
        val baseCh = if (multiViewMode > 1) multiViewSlots.getOrNull(focusedSlot) ?: currentChannel else currentChannel
        val filled = buildAutoFilledMultiSlots(baseCh)
        handoffActiveToDualSlot(0, baseCh)
        playerError = null
        isBuffering = false
        multiViewSlots = filled
        focusedSlot = 0
        pausedSlots = listOf(false, false)
        zoomReturnState = null
        multiViewMode = 2
        transitionStep(0)
        onSaveMultiViewSlots(filled.map { it.id })
    }

    fun zoomIntoMultiTile(slotIdx: Int) {
        syncPanelOpen = false
        resPanelOpen = false
        serverPanelOpen = false
        val safeIdx = slotIdx.coerceIn(0, 1)
        focusedSlot = safeIdx
        val target = multiViewSlots.getOrNull(safeIdx) ?: currentChannel
        reclaimDualSlotToSingle(
            slotIdx = safeIdx,
            target = target,
            nextZoomState = Triple(2, multiViewSlots.take(2), safeIdx)
        )
    }

    fun restoreMultiViewFromZoom() {
        val saved = zoomReturnState ?: return
        zoomReturnState = null
        val nextSlots = saved.second.take(2).toMutableList()
        val targetIdx = saved.third.coerceIn(0, 1)
        if (targetIdx < nextSlots.size) {
            val existingIdx = nextSlots.indices.firstOrNull { i ->
                i != targetIdx && i < 2 && nextSlots[i].id == currentChannel.id
            }
            if (existingIdx != null) {
                val displaced = nextSlots[targetIdx]
                nextSlots[targetIdx] = currentChannel
                nextSlots[existingIdx] = displaced
            } else {
                nextSlots[targetIdx] = currentChannel
            }
        }
        handoffActiveToDualSlot(targetIdx, currentChannel)
        multiViewSlots = nextSlots
        focusedSlot = targetIdx
        pausedSlots = listOf(false, false)
        multiViewMode = 2
        transitionStep(0)
        onSaveMultiViewSlots(nextSlots.map { it.id })
    }

    fun toggleDualScreenMode() {
        if (multiViewMode == 2) {
            zoomIntoMultiTile(focusedSlot)
        } else if (zoomReturnState != null) {
            restoreMultiViewFromZoom()
        } else {
            enterMultiViewMode(2)
        }
    }

    fun switchToChannel(
        channel: IptvChannel,
        keepStep: Int = downStep,
        showToastIfHidden: Boolean = false,
        updateTapeFromJump: Boolean = true,
        direction: Int = 1,
        sourceMode: String = if (keepStep >= 2 && activeMode != "none") activeMode else "all",
        sourceCategory: String = stripCategory,
        debounce: Boolean = true
    ) {
        if (multiViewMode > 1) {
            val slotIdx = focusedSlot.coerceIn(0, 1)
            val base = if (multiViewSlots.size >= 2) multiViewSlots.take(2).toMutableList() else buildAutoFilledMultiSlots(currentChannel).toMutableList()
            base[slotIdx] = channel
            multiViewSlots = base
            onSaveMultiViewSlots(base.map { it.id })
            if (sourceMode == "category") stripCategory = sourceCategory
            if (keepStep > 0) interactionTick++
            return
        }
        val dir = if (direction < 0) -1 else 1
        lastSwitchDir = dir
        errorSkipCountdown = null
        autoSkipCancelled = false

        if (playerError != null || playerHolder.active == null) {
            playDirect(channel, keepStep, showToastIfHidden, updateTapeFromJump, sourceMode, sourceCategory)
            return
        }

        if (channel.id == currentChannel.id) {
            zapDebounceJob?.cancel()
            zapDebounceJob = null
            cancelStandby(clearPendingUi = true)
            zapTargetChannel = null
            return
        }

        zapTargetChannel = channel
        rememberZapAnchor(channel.id)
        failedSweepIds.clear()
        if (showToastIfHidden && keepStep == 0) {
            zapToastVisible = true
            zapToastTick++
        }

        zapDebounceJob?.cancel()
        if (debounce) {
            zapDebounceJob = scope.launch {
                delay(220L)
                startSeamlessSwitch(
                    channel = channel,
                    keepStep = keepStep,
                    showToastIfHidden = showToastIfHidden,
                    updateTapeFromJump = updateTapeFromJump,
                    sourceMode = sourceMode,
                    sourceCategory = sourceCategory
                )
            }
        } else {
            startSeamlessSwitch(
                channel = channel,
                keepStep = keepStep,
                showToastIfHidden = showToastIfHidden,
                updateTapeFromJump = updateTapeFromJump,
                sourceMode = sourceMode,
                sourceCategory = sourceCategory
            )
        }
    }

    fun zapAll(delta: Int, keepStep: Int, showToast: Boolean = false) {
        if (orderedByCategory.isEmpty()) return
        val dir = if (delta < 0) -1 else 1
        val anchorId = resolveZapAnchorId()
        val idx = orderedByCategory.indexOfFirst { it.id == anchorId }
        val base = if (idx == -1) activeAllIdx else idx
        val nextIdx = (base + delta + orderedByCategory.size) % orderedByCategory.size
        val target = orderedByCategory.getOrNull(nextIdx) ?: return
        switchToChannel(
            target,
            keepStep = keepStep,
            showToastIfHidden = showToast,
            updateTapeFromJump = true,
            direction = dir,
            sourceMode = "all",
            sourceCategory = CatalogData.effectiveCategory(target, displayCategoryMap, brandByChannelId),
            debounce = true
        )
    }

    fun stepInActiveStrip(delta: Int) {
        val dir = if (delta < 0) -1 else 1
        if (isConfirmStripNav) {
            when (activeMode) {
                "recent" -> {
                    if (recentStripChannels.isEmpty()) return
                    val nextIdx = browseStripIdx + delta
                    if (nextIdx !in recentStripChannels.indices) return
                    browseStripIdx = nextIdx
                }
                "category" -> {
                    if (categoryChannels.isEmpty()) return
                    val baseIdx = browseStripIdx.coerceIn(0, categoryChannels.lastIndex)
                    if (delta < 0) {
                        if (baseIdx <= 0) {
                            if (categoryNames.size > 1) {
                                val catPos = categoryNames.indexOf(stripCategory).coerceAtLeast(0)
                                val prevCat = categoryNames[(catPos - 1 + categoryNames.size) % categoryNames.size]
                                val prevList = groupedByCategory[prevCat].orEmpty()
                                if (prevList.isNotEmpty()) {
                                    stripCategory = prevCat
                                    browseStripIdx = prevList.lastIndex
                                }
                            }
                            return
                        }
                        browseStripIdx = baseIdx - 1
                    } else {
                        if (baseIdx + 1 <= categoryChannels.lastIndex) {
                            browseStripIdx = baseIdx + 1
                        } else if (categoryNames.size > 1) {
                            val catPos = categoryNames.indexOf(stripCategory).coerceAtLeast(0)
                            val nextCat = categoryNames[(catPos + 1) % categoryNames.size]
                            val nextList = groupedByCategory[nextCat].orEmpty()
                            if (nextList.isNotEmpty()) {
                                stripCategory = nextCat
                                browseStripIdx = 0
                            }
                        }
                    }
                }
                "frequent", "favorite", "all" -> {
                    if (activeStripChannels.size <= 1) return
                    browseStripIdx = (browseStripIdx + delta + activeStripChannels.size) % activeStripChannels.size
                }
            }
            return
        }
        val anchorId = resolveZapAnchorId()
        val anchor = channelById[anchorId] ?: zapTargetChannel ?: pendingChannel ?: currentChannel
        when (activeMode) {
            "recent" -> {
                if (recentStripChannels.isEmpty()) return
                val baseIdx = recentStripChannels.indexOfFirst { it.id == anchor.id }.let { if (it >= 0) it else activeRecentIdx }
                val targetIdx = baseIdx + delta
                if (targetIdx !in recentStripChannels.indices) return
                sessionIdx = targetIdx
                switchToChannel(
                    recentStripChannels[targetIdx],
                    keepStep = downStep,
                    showToastIfHidden = false,
                    updateTapeFromJump = false,
                    direction = dir,
                    sourceMode = "recent",
                    sourceCategory = stripCategory
                )
            }
            "category" -> {
                if (categoryChannels.isEmpty()) return
                val baseIdx = categoryChannels.indexOfFirst { it.id == anchor.id }.let { if (it >= 0) it else activeStripIdx }
                if (delta < 0) {
                    if (baseIdx <= 0) {
                        if (categoryNames.size > 1) {
                            val catPos = categoryNames.indexOf(stripCategory).coerceAtLeast(0)
                            val prevCat = categoryNames[(catPos - 1 + categoryNames.size) % categoryNames.size]
                            val prevTarget = groupedByCategory[prevCat]?.lastOrNull() ?: return
                            stripCategory = prevCat
                            switchToChannel(
                                prevTarget,
                                keepStep = downStep,
                                showToastIfHidden = false,
                                updateTapeFromJump = true,
                                direction = -1,
                                sourceMode = "category",
                                sourceCategory = prevCat
                            )
                        }
                        return
                    }
                    switchToChannel(
                        categoryChannels[baseIdx - 1],
                        keepStep = downStep,
                        showToastIfHidden = false,
                        updateTapeFromJump = true,
                        direction = -1,
                        sourceMode = "category",
                        sourceCategory = stripCategory
                    )
                } else {
                    val targetIdx = baseIdx + 1
                    if (targetIdx <= categoryChannels.lastIndex) {
                        switchToChannel(
                            categoryChannels[targetIdx],
                            keepStep = downStep,
                            showToastIfHidden = false,
                            updateTapeFromJump = true,
                            direction = 1,
                            sourceMode = "category",
                            sourceCategory = stripCategory
                        )
                    } else if (categoryNames.size > 1) {
                        val catPos = categoryNames.indexOf(stripCategory).coerceAtLeast(0)
                        val nextCat = categoryNames[(catPos + 1) % categoryNames.size]
                        val nextTarget = groupedByCategory[nextCat]?.firstOrNull() ?: return
                        stripCategory = nextCat
                        switchToChannel(
                            nextTarget,
                            keepStep = downStep,
                            showToastIfHidden = false,
                            updateTapeFromJump = true,
                            direction = 1,
                            sourceMode = "category",
                            sourceCategory = nextCat
                        )
                    }
                }
            }
            "frequent", "favorite", "all" -> {
                if (activeStripChannels.size <= 1) return
                val baseIdx = activeStripChannels.indexOfFirst { it.id == anchor.id }.let { if (it >= 0) it else activeStripIdx }
                val nextIdx = (baseIdx + delta + activeStripChannels.size) % activeStripChannels.size
                val target = activeStripChannels.getOrNull(nextIdx) ?: return
                if (target.id != currentChannel.id) {
                    switchToChannel(
                        target,
                        keepStep = downStep,
                        showToastIfHidden = false,
                        updateTapeFromJump = true,
                        direction = dir,
                        sourceMode = activeMode,
                        sourceCategory = stripCategory
                    )
                }
            }
        }
    }

    fun hideCurrentAndGoNext() {
        val targetCh = if (multiViewMode == 2) (multiViewSlots.getOrNull(focusedSlot) ?: currentChannel) else currentChannel
        val hiddenId = targetCh.id
        val curIdx = orderedByCategory.indexOfFirst { it.id == hiddenId }
        val nextCandidate = if (curIdx >= 0 && orderedByCategory.size > 1) {
            var found: IptvChannel? = null
            for (offset in 1 until orderedByCategory.size) {
                val c = orderedByCategory[(curIdx + offset) % orderedByCategory.size]
                if (c.id != hiddenId) {
                    found = c
                    break
                }
            }
            found
        } else {
            orderedByCategory.firstOrNull { it.id != hiddenId }
        }
        // Jump to next channel immediately before persisting the hide update in the background
        if (nextCandidate != null) {
            if (multiViewMode == 2) {
                switchToChannel(nextCandidate, keepStep = downStep, showToastIfHidden = false, updateTapeFromJump = true)
            } else {
                playDirect(nextCandidate, keepStep = 0, showToastIfHidden = true, updateTapeFromJump = true)
            }
        } else {
            onClose()
        }
        onHideChannel(hiddenId)
    }

    LaunchedEffect(initialChannel.id) {
        CrashDiagnostics.recordAction("Open channel ${initialChannel.name}")
        withFrameNanos { }
        runCatching { rootFocus.requestFocus() }
        playDirect(
            initialChannel,
            keepStep = 0,
            showToastIfHidden = true,
            updateTapeFromJump = false,
            sourceMode = "all",
            sourceCategory = CatalogData.effectiveCategory(initialChannel, displayCategoryMap, brandByChannelId),
            deferParentNotify = true
        )
    }

    fun handleActiveStreamFailure(reason: String, serverIdxOverride: Int = activeServerIdx) {
        val servers = serversFor(currentChannel)
        if (serverIdxOverride + 1 < servers.size) {
            val nextSrv = serverIdxOverride + 1
            showSyncToast("${currentChannel.name}: Server ${nextSrv + 1}/${servers.size}…")
            val ctx = resolveErrorContext()
            playDirect(
                channel = currentChannel,
                keepStep = downStep,
                showToastIfHidden = downStep == 0,
                updateTapeFromJump = false,
                sourceMode = ctx.first,
                sourceCategory = ctx.second,
                deferParentNotify = true,
                serverIdx = nextSrv,
                resetSweep = false
            )
            return
        }
        failedSweepIds.add(currentChannel.id)
        onRecordChannelFailure(currentChannel.id)
        val maxSweep = (orderedByCategory.size - 1).coerceIn(0, 12)
        val ctx = resolveErrorContext()
        var chosenNext: Triple<IptvChannel, String, Boolean>? = null
        if (failedSweepIds.size <= maxSweep && maxSweep > 0) {
            var probeChannel = currentChannel
            var probeCategory = ctx.second
            val maxWalk = orderedByCategory.size.coerceAtLeast(1)
            for (walk in 0 until maxWalk) {
                val info = getNextInMode(probeChannel, lastSwitchDir, ctx.first, probeCategory) ?: break
                val cand = info.first
                if (cand.id == probeChannel.id) break
                if (!failedSweepIds.contains(cand.id)) {
                    chosenNext = info
                    break
                }
                probeChannel = cand
                probeCategory = info.second
            }
        }
        if (chosenNext != null) {
            val (nextTarget, nextCat, fromTape) = chosenNext
            rememberZapAnchor(nextTarget.id)
            if (fromTape) {
                val idx = recentStripChannels.indexOfFirst { it.id == nextTarget.id }
                if (idx >= 0) sessionIdx = idx
            }
            showSyncToast("${currentChannel.name} unavailable — trying ${nextTarget.name}")
            playDirect(
                channel = nextTarget,
                keepStep = downStep,
                showToastIfHidden = downStep == 0,
                updateTapeFromJump = !fromTape,
                sourceMode = ctx.first,
                sourceCategory = nextCat,
                deferParentNotify = true,
                serverIdx = 0,
                resetSweep = false
            )
            return
        }
        isBuffering = false
        playerError = "No working channels right now ($reason)"
        autoSkipCancelled = true
        if (downStep == 0) downStep = 1
    }
    activeFailHandler = { reason, srvIdx -> handleActiveStreamFailure(reason, srvIdx) }

    // Per-server wait timeout: cascades to S2..S5 first, then shows countdown error / auto-skip
    LaunchedEffect(
        currentChannel.id,
        activeServerIdx,
        activeStreamAttemptNonce,
        isBuffering,
        hasReachedReadyForStream,
        playerError,
        multiViewMode,
        serverTimeoutSeconds
    ) {
        if (multiViewMode != 1 || !isBuffering || hasReachedReadyForStream || playerError != null) {
            return@LaunchedEffect
        }
        delay(serverTimeoutSeconds.coerceIn(1, 10) * 1000L)
        if (multiViewMode == 1 && isBuffering && !hasReachedReadyForStream && playerError == null) {
            handleActiveStreamFailure("Timed out loading Server ${activeServerIdx + 1}.")
        }
    }

    // Configurable countdown when the active stream fails to play (stays in the same active list & keeps menu open!)
    LaunchedEffect(playerError, autoSkipCancelled, errorSkipSeconds, currentChannel.id, activeMode, stripCategory, lastSourceMode, lastSourceCategory, lastSourceStep) {
        if (playerError == null || autoSkipCancelled || errorSkipSeconds <= 0) {
            errorSkipCountdown = null
            return@LaunchedEffect
        }
        val ctx = resolveErrorContext()
        if (getNextInMode(currentChannel, lastSwitchDir, ctx.first, ctx.second) == null) {
            errorSkipCountdown = null
            return@LaunchedEffect
        }
        for (sec in errorSkipSeconds downTo 1) {
            errorSkipCountdown = sec
            delay(1_000L)
        }
        errorSkipCountdown = null
        val freshCtx = resolveErrorContext()
        val nextInfo = getNextInMode(currentChannel, lastSwitchDir, freshCtx.first, freshCtx.second)
        if (nextInfo != null) {
            val (target, nextCat, fromTape) = nextInfo
            if (fromTape) {
                val idx = recentStripChannels.indexOfFirst { it.id == target.id }
                if (idx >= 0) sessionIdx = idx
            }
            playDirect(
                target,
                keepStep = freshCtx.third,
                showToastIfHidden = freshCtx.third == 0,
                updateTapeFromJump = !fromTape,
                sourceMode = freshCtx.first,
                sourceCategory = nextCat
            )
        }
    }

    // Ensure downStep stays within currently enabled steps if Settings changed
    LaunchedEffect(safeStep3Mode, safeStep4Mode) {
        val steps = computeEnabledStepNumbers(safeStep3Mode, safeStep4Mode)
        if (downStep > 0 && !steps.contains(downStep)) {
            transitionStep(steps.lastOrNull() ?: 0)
        }
    }

    // Safe deferred focus management across steps and error cards (sibling leaf rootFocus avoids parent-child conflicts)
    LaunchedEffect(downStep, playerError, rootLostFocusTick) {
        withFrameNanos { }
        withFrameNanos { }
        when {
            playerError != null && downStep != 1 -> {
                delay(24)
                runCatching { errorRetryFocus.requestFocus() }
            }
            downStep == 1 -> {
                delay(28)
                runCatching { firstControlFocus.requestFocus() }
            }
            else -> {
                runCatching { rootFocus.requestFocus() }
            }
        }
    }

    // Guard Android system Back press inside fullscreen player even if focus is temporarily shifting
    BackHandler {
        when {
            syncPanelOpen || resPanelOpen || serverPanelOpen -> {
                syncPanelOpen = false
                resPanelOpen = false
                serverPanelOpen = false
                interactionTick++
                scope.launch {
                    withFrameNanos { }
                    runCatching { firstControlFocus.requestFocus() }
                }
            }
            downStep > 0 -> transitionStep(0)
            zoomReturnState != null -> restoreMultiViewFromZoom()
            else -> onClose()
        }
    }

    // Keep highlighted card near the left-center slot with smooth animated glide on short steps
    LaunchedEffect(downStep, activeMode, stripCategory, cursorStripIdx, activeStripChannels.size) {
        if (downStep >= 2 && activeStripChannels.isNotEmpty()) {
            val stripKey = "$downStep:$activeMode:$stripCategory"
            val safeCursor = cursorStripIdx.coerceIn(0, activeStripChannels.lastIndex)
            val scrollTarget = (safeCursor - 2).coerceIn(0, activeStripChannels.lastIndex)
            val isSameStrip = lastScrolledStripKey == stripKey
            val jumpDist = if (lastScrolledStripIdx >= 0) abs(safeCursor - lastScrolledStripIdx) else Int.MAX_VALUE
            lastScrolledStripKey = stripKey
            lastScrolledStripIdx = safeCursor
            runCatching {
                if (isSameStrip && jumpDist in 1..6) {
                    stripRowState.animateScrollToItem(scrollTarget)
                } else {
                    stripRowState.scrollToItem(scrollTarget)
                }
            }
        } else if (downStep < 2) {
            lastScrolledStripKey = ""
            lastScrolledStripIdx = -1
        }
    }

    // Auto-hide overlays smoothly while playing using user-selected duration (at least 15s while tuning Step 1 panels)
    LaunchedEffect(downStep, interactionTick, isPlaying, playerError, controlsTimeoutSeconds, syncPanelOpen, resPanelOpen, serverPanelOpen, multiViewMode) {
        if (playerError != null || (multiViewMode == 1 && !isPlaying) || downStep == 0) return@LaunchedEffect
        val baseMs = controlsTimeoutSeconds.coerceIn(5, 120) * 1000L
        val timeoutMs = if (syncPanelOpen || resPanelOpen || serverPanelOpen) maxOf(baseMs, 15_000L) else baseMs
        delay(timeoutMs)
        transitionStep(0)
    }

    // Keep active audio processor offset synchronized when switching channels
    LaunchedEffect(currentChannel.id, currentSyncMs, activePlayer) {
        playerHolder.activeAudioDelay?.setDelayMs(currentSyncMs.coerceAtLeast(0))
    }

    // Apply live TrackSelector resolution cap across single-screen players
    LaunchedEffect(activePlayer, effectiveResolutionCap, multiViewMode) {
        if (multiViewMode == 1) {
            applyResolutionCapToPlayer(activePlayer, effectiveResolutionCap)
        }
    }

    // Smart Auto 720p-first -> 1080p promotion after 7s of healthy steady playback and >= 6s buffer ahead
    LaunchedEffect(
        currentChannel.id,
        safePlaybackResMode,
        autoPromoted1080,
        isBuffering,
        isPlaying,
        playerError,
        multiViewMode,
        autoCooldownUntilMs,
        activePlayer
    ) {
        if (safePlaybackResMode != "auto") {
            autoPromoted1080 = false
            return@LaunchedEffect
        }
        if (multiViewMode != 1 || autoPromoted1080 || isBuffering || !isPlaying || playerError != null || activePlayer == null) {
            return@LaunchedEffect
        }
        val startedHealthyAt = System.currentTimeMillis()
        while (
            safePlaybackResMode == "auto" &&
            !autoPromoted1080 &&
            multiViewMode == 1 &&
            !isBuffering &&
            isPlaying &&
            playerError == null
        ) {
            delay(1_000L)
            val p = activePlayer ?: break
            val now = System.currentTimeMillis()
            val bufferedAhead = (p.bufferedPosition - p.currentPosition).coerceAtLeast(0L)
            val requiredAheadMs = minOf(4_500L, maxOf(2_500L, (currentBufferMaxSec * 1000L) / 4L))
            if (now >= autoCooldownUntilMs && now - startedHealthyAt >= 7_000L && bufferedAhead >= requiredAheadMs) {
                autoPromoted1080 = true
                applyResolutionCapToPlayer(p, "1080")
                break
            }
        }
    }

    // Synchronize Balanced TV Auto Audio Leveling onto the active audio session
    LaunchedEffect(activePlayer, multiViewMode, focusedSlot, multiViewSlots, autoAudioLeveling) {
        if (multiViewMode == 1) {
            val sid = activePlayer?.audioSessionId ?: C.AUDIO_SESSION_ID_UNSET
            audioLeveler.update(sid, autoAudioLeveling)
        } else {
            delay(160L)
            val slotPlayer = playerHolder.dualSlotPlayers.getOrNull(focusedSlot.coerceIn(0, 1))
            val sid = slotPlayer?.audioSessionId ?: C.AUDIO_SESSION_ID_UNSET
            audioLeveler.update(sid, autoAudioLeveling)
        }
    }

    // Manage focus cleanly when opening or closing Step 1 sub-panels
    LaunchedEffect(downStep, syncPanelOpen, resPanelOpen, serverPanelOpen) {
        if (downStep != 1) {
            if (syncPanelOpen) syncPanelOpen = false
            if (resPanelOpen) resPanelOpen = false
            if (serverPanelOpen) serverPanelOpen = false
        } else if (syncPanelOpen) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { syncAutoFocus.requestFocus() }
        } else if (resPanelOpen) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { resPanelFocus.requestFocus() }
        } else if (serverPanelOpen) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { serverPanelFocus.requestFocus() }
        }
    }

    // Auto-clear sync feedback toast
    LaunchedEffect(syncStatusTick) {
        if (syncStatusTick == 0) return@LaunchedEffect
        delay(2_600L)
        syncStatusMsg = null
    }

    // Brief corner toast when zapping channels in full screen
    LaunchedEffect(zapToastTick) {
        if (zapToastTick == 0) return@LaunchedEffect
        delay(2_400L)
        zapToastVisible = false
    }

    // Attach listener to whichever ExoPlayer is currently active
    DisposableEffect(activePlayer) {
        val player = activePlayer ?: return@DisposableEffect onDispose { }
        isPlaying = player.playWhenReady
        isBuffering = player.playbackState == Player.STATE_BUFFERING
        if (player.playbackState == Player.STATE_READY) {
            hasReachedReadyForStream = true
            audioLeveler.update(player.audioSessionId, currentAutoAudioLeveling)
        }
        val listener = object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (playerHolder.active !== player) return
                audioLeveler.update(audioSessionId, currentAutoAudioLeveling)
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                if (playerHolder.active !== player) return
                isPlaying = playing
                if (playing) isBuffering = false
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playerHolder.active !== player) return
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        if (playerError == null) {
                            isBuffering = true
                            if (hasReachedReadyForStream) {
                                val now = System.currentTimeMillis()
                                val recent = stallTimestampsMs.filter { now - it <= 45_000L } + now
                                stallTimestampsMs = recent
                                if (safePlaybackResMode == "auto") {
                                    autoPromoted1080 = false
                                    autoCooldownUntilMs = now + 30_000L
                                    applyResolutionCapToPlayer(player, "720")
                                }
                                if (recent.size >= 2 && currentAutoBufferBoost && !boostedBufferActive) {
                                    boostedBufferActive = true
                                    showSyncToast("Auto-expanded buffer for smoother playback.")
                                }
                                if (recent.size >= 3) {
                                    stallTimestampsMs = emptyList()
                                    val servers = serversFor(currentChannel)
                                    if (activeServerIdx + 1 < servers.size) {
                                        handleActiveStreamFailure("Unstable playback on Server ${activeServerIdx + 1}.")
                                    } else {
                                        onRecordChannelFailure(currentChannel.id)
                                        val ctx = resolveErrorContext()
                                        val nextInfo = getNextInMode(currentChannel, lastSwitchDir, ctx.first, ctx.second)
                                        if (nextInfo != null) {
                                            val (nextTarget, nextCat, fromTape) = nextInfo
                                            if (fromTape) {
                                                val idx = recentStripChannels.indexOfFirst { it.id == nextTarget.id }
                                                if (idx >= 0) sessionIdx = idx
                                            }
                                            showSyncToast("${currentChannel.name} unstable — switching to ${nextTarget.name}")
                                            startSeamlessSwitch(
                                                channel = nextTarget,
                                                keepStep = downStep,
                                                showToastIfHidden = downStep == 0,
                                                updateTapeFromJump = !fromTape,
                                                sourceMode = ctx.first,
                                                sourceCategory = nextCat
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Player.STATE_READY -> {
                        val firstReady = !hasReachedReadyForStream
                        hasReachedReadyForStream = true
                        isBuffering = false
                        failedSweepIds.clear()
                        if (firstReady) {
                            lastZapAnchorId = null
                            lastZapAnchorAtMs = 0L
                        }
                        audioLeveler.update(player.audioSessionId, currentAutoAudioLeveling)
                    }
                    Player.STATE_ENDED -> isBuffering = false
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (playerHolder.active !== player) return
                handleActiveStreamFailure("Stream could not be played (${error.errorCodeName}).")
            }
        }
        player.addListener(listener)
        onDispose {
            runCatching { player.removeListener(listener) }
        }
    }

    // Release transition/debounce/timeout jobs, standby player, PlayerView surface, dual slots, audio leveler, then active player
    DisposableEffect(Unit) {
        onDispose {
            transitionJob?.cancel()
            transitionJob = null
            zapDebounceJob?.cancel()
            zapDebounceJob = null
            cancelStandby(clearPendingUi = false)
            audioLeveler.release()
            for (i in 0..1) {
                releaseDualSlotSafely(i)
            }
            runCatching { playerHolder.playerView?.player = null }
            playerHolder.playerView = null
            releasePlayerSafely(playerHolder.active)
            playerHolder.active = null
            playerHolder.activeAudioDelay = null
            playerHolder.activeUsesCustomAudioSink = false
            playerHolder.playerAudioDelayMap.clear()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { keyEvent ->
                runCatching {
                    val native = keyEvent.nativeKeyEvent
                    val code = native.keyCode
                    val anySubPanelOpen = syncPanelOpen || resPanelOpen || serverPanelOpen

                    // Consume matching ACTION_UP events when player navigation owns the key so Android TV View fallback never fires
                    if (native.action == KeyEvent.ACTION_UP) {
                        return@onPreviewKeyEvent when (code) {
                            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP -> !anySubPanelOpen
                            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> downStep != 1
                            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> true
                            else -> false
                        }
                    }
                    if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                    CrashDiagnostics.recordAction("Player key=$code step=$downStep mv=$multiViewMode ch=${currentChannel.name}")
                    if (downStep > 0) interactionTick++

                    when (code) {
                        KeyEvent.KEYCODE_BACK -> {
                            when {
                                anySubPanelOpen -> {
                                    syncPanelOpen = false
                                    resPanelOpen = false
                                    serverPanelOpen = false
                                    interactionTick++
                                    scope.launch {
                                        withFrameNanos { }
                                        runCatching { firstControlFocus.requestFocus() }
                                    }
                                    true
                                }
                                downStep > 0 -> {
                                    transitionStep(0)
                                    true
                                }
                                zoomReturnState != null -> {
                                    restoreMultiViewFromZoom()
                                    true
                                }
                                else -> {
                                    onClose()
                                    true
                                }
                            }
                        }
                        KeyEvent.KEYCODE_CHANNEL_UP -> {
                            zapAll(-1, keepStep = downStep, showToast = downStep == 0)
                            true
                        }
                        KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                            zapAll(1, keepStep = downStep, showToast = downStep == 0)
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            if (multiViewMode == 2) {
                                toggleActiveSlotPause()
                            } else {
                                activePlayer?.let { it.playWhenReady = !it.playWhenReady }
                                if (downStep == 0) transitionStep(1)
                            }
                            interactionTick++
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            if (anySubPanelOpen) return@onPreviewKeyEvent false
                            when {
                                downStep == 0 -> true
                                downStep == 1 -> {
                                    transitionStep(0)
                                    true
                                }
                                else -> {
                                    val steps = computeEnabledStepNumbers(currentStep3Mode, currentStep4Mode)
                                    val pos = steps.indexOf(downStep)
                                    transitionStep(if (pos > 0) steps[pos - 1] else 0)
                                    true
                                }
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (anySubPanelOpen) return@onPreviewKeyEvent false
                            zapToastVisible = false
                            val steps = computeEnabledStepNumbers(currentStep3Mode, currentStep4Mode)
                            if (downStep == 0) {
                                transitionStep(1)
                            } else {
                                val pos = steps.indexOf(downStep)
                                val nextStep = if (pos >= 0 && pos < steps.lastIndex) steps[pos + 1] else downStep
                                transitionStep(nextStep)
                            }
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            when (downStep) {
                                0 -> {
                                    if (multiViewMode > 1) {
                                        if (focusedSlot > 0) focusedSlot -= 1
                                    } else {
                                        zapAll(-1, keepStep = 0, showToast = true)
                                    }
                                    true
                                }
                                1 -> false
                                else -> {
                                    stepInActiveStrip(-1)
                                    true
                                }
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            when (downStep) {
                                0 -> {
                                    if (multiViewMode > 1) {
                                        if (focusedSlot < multiViewMode - 1) focusedSlot += 1
                                    } else {
                                        zapAll(1, keepStep = 0, showToast = true)
                                    }
                                    true
                                }
                                1 -> false
                                else -> {
                                    stepInActiveStrip(1)
                                    true
                                }
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                            when (downStep) {
                                0 -> {
                                    if (multiViewMode == 2) {
                                        toggleActiveSlotPause()
                                    } else {
                                        zapToastVisible = false
                                        transitionStep(1)
                                    }
                                    true
                                }
                                1 -> false
                                else -> {
                                    if (isConfirmStripNav) {
                                        val target = activeStripChannels.getOrNull(cursorStripIdx)
                                        if (target != null && target.id != currentChannel.id) {
                                            val dir = if (cursorStripIdx < activeStripIdx) -1 else 1
                                            if (activeMode == "recent") {
                                                sessionIdx = cursorStripIdx
                                                switchToChannel(
                                                    target,
                                                    keepStep = downStep,
                                                    showToastIfHidden = false,
                                                    updateTapeFromJump = false,
                                                    direction = dir,
                                                    sourceMode = "recent",
                                                    sourceCategory = stripCategory
                                                )
                                            } else {
                                                switchToChannel(
                                                    target,
                                                    keepStep = downStep,
                                                    showToastIfHidden = false,
                                                    updateTapeFromJump = true,
                                                    direction = dir,
                                                    sourceMode = activeMode,
                                                    sourceCategory = stripCategory
                                                )
                                            }
                                        } else {
                                            transitionStep(0)
                                        }
                                    } else {
                                        transitionStep(0)
                                    }
                                    true
                                }
                            }
                        }
                        else -> false
                    }
                }.getOrElse { err ->
                    CrashDiagnostics.recordCaughtDiagnostic("PlayerKeyEvent", err)
                    true
                }
            }
    ) {
        // Dedicated 1dp sibling leaf focus anchor so rootFocus is NEVER an ancestor of Step 1 or Error buttons
        Box(
            modifier = Modifier
                .size(1.dp)
                .align(Alignment.TopStart)
                .focusRequester(rootFocus)
                .focusProperties { canFocus = (downStep != 1 && playerError == null) }
                .onFocusChanged { state ->
                    if (!state.hasFocus && downStep != 1 && playerError == null) {
                        rootLostFocusTick++
                    }
                }
                .focusable()
        )

        if (multiViewMode == 2) {
            val safeSplitPct = dualViewSplitPct.coerceIn(50, 90)
            val passiveSplitPct = 100 - safeSplitPct
            val hintAlpha = remoteHintsOpacity.coerceIn(10, 100) / 100f
            val canvasBg = if (incognito) Color(0xFF0B0B12) else Color(0xFF0E0E12)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
            ) {
                DualViewStage(
                    slots = multiViewSlots,
                    focusedSlot = focusedSlot,
                    pausedSlots = pausedSlots,
                    menuOpen = downStep > 0,
                    epgMap = epgMap,
                    displayCategoryMap = displayCategoryMap,
                    brandByChannelId = brandByChannelId,
                    accent = accent,
                    splitActivePct = safeSplitPct,
                    slotPlayers = playerHolder.dualSlotPlayers,
                    onBindSlotPlayer = { idx, player ->
                        if (idx in playerHolder.dualSlotPlayers.indices) {
                            playerHolder.dualSlotPlayers[idx] = player
                        }
                    },
                    canReleaseSlotPlayer = { idx, player ->
                        playerHolder.active !== player &&
                            playerHolder.dualSlotPlayers.getOrNull(idx) === player
                    },
                    onRegisterSlotView = { idx, view ->
                        if (idx in playerHolder.dualSlotViews.indices) {
                            playerHolder.dualSlotViews[idx] = view
                        }
                    },
                    onTapTile = { idx ->
                        if (focusedSlot == idx) toggleActiveSlotPause() else focusedSlot = idx
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = if (downStep == 0 && showRemoteHints) 28.dp else 0.dp)
                        .focusProperties { canFocus = false }
                )
                if (downStep == 0 && showRemoteHints) {
                    Text(
                        text = "Left / Right Switch Active ($safeSplitPct/$passiveSplitPct)  ·  OK Play / Pause  ·  Down Menu",
                        color = Color.White.copy(alpha = hintAlpha),
                        fontSize = 11.5.sp,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        } else {
            // Video surface binds to the single active ExoPlayer and blocks Compose/View D-pad focus stealing
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = activePlayer
                        useController = false
                        keepScreenOn = true
                        setKeepContentOnPlayerReset(true)
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        isFocusable = false
                        isFocusableInTouchMode = false
                        playerHolder.playerView = this
                    }
                },
                update = { view ->
                    playerHolder.playerView = view
                    if (view.player !== activePlayer) {
                        view.player = activePlayer
                    }
                },
                onRelease = { view ->
                    runCatching { view.player = null }
                    if (playerHolder.playerView === view) {
                        playerHolder.playerView = null
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .focusProperties { canFocus = false }
            )
        }

        // Top-left corner card: shows channel info, same-channel buffering spinner (no arrow), or next-channel preload
        val loadingTarget = pendingChannel ?: zapTargetChannel
        val isPreloadingNext = multiViewMode == 1 && loadingTarget != null && loadingTarget.id != currentChannel.id
        val isSameChannelBuffering = multiViewMode == 1 && isBuffering && !isPreloadingNext
        if (multiViewMode == 1 && (zapToastVisible || isPreloadingNext || isSameChannelBuffering) && downStep == 0 && playerError == null) {
            PlayerZapToastOverlay(
                channelName = if (isPreloadingNext) loadingTarget!!.name else currentChannel.name,
                subtitle = when {
                    isPreloadingNext -> "Loading next channel…"
                    isSameChannelBuffering -> "Buffering…"
                    else -> "$currentEffectiveCategory · ${inCategoryIdx + 1}/${currentCategoryChannels.size.coerceAtLeast(1)} · All ${activeAllIdx + 1}/${orderedByCategory.size}"
                },
                accent = accent,
                isLoading = isPreloadingNext || isSameChannelBuffering,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(24.dp)
            )
        }

        // Directional arrow overlay is shown ONLY when switching/preloading a different channel (never on same-channel buffering)
        if (isPreloadingNext && playerError == null) {
            PlayerBufferingOverlay(
                channelName = loadingTarget!!.name,
                logoUrl = loadingTarget.logoUrl,
                switchDir = lastSwitchDir,
                modifier = Modifier
                    .align(if (lastSwitchDir >= 0) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 24.dp)
            )
        }

        // Subtle inline notice (sync feedback or seamless-switch error keeping live channel playing)
        if (!syncStatusMsg.isNullOrBlank() && downStep == 0 && playerError == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xDC111118))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = syncStatusMsg ?: "",
                    color = CinemaText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Error card with configurable auto-skip countdown + overlay button visibility
        val errText = playerError
        if (errText != null) {
            PlayerErrorOverlay(
                errorText = errText,
                errorListLabel = errorListLabel,
                nextTargetName = errorSkipTarget?.name,
                countdownSec = errorSkipCountdown,
                errorSkipSeconds = errorSkipSeconds,
                autoSkipCancelled = autoSkipCancelled,
                showStayHereButton = showStayHereButton,
                showSkipNowButton = showSkipNowButton,
                accent = accent,
                retryFocusRequester = errorRetryFocus,
                onStayHere = {
                    autoSkipCancelled = true
                    errorSkipCountdown = null
                },
                onRetry = {
                    autoSkipCancelled = true
                    errorSkipCountdown = null
                    val ctx = resolveErrorContext()
                    playDirect(
                        currentChannel,
                        keepStep = ctx.third,
                        showToastIfHidden = ctx.third == 0,
                        updateTapeFromJump = false,
                        sourceMode = ctx.first,
                        sourceCategory = ctx.second
                    )
                },
                onSkipNext = {
                    autoSkipCancelled = true
                    errorSkipCountdown = null
                    val ctx = resolveErrorContext()
                    val nextInfo = getNextInMode(currentChannel, 1, ctx.first, ctx.second)
                    if (nextInfo != null) {
                        val (target, nextCat, fromTape) = nextInfo
                        if (fromTape) {
                            val idx = recentStripChannels.indexOfFirst { it.id == target.id }
                            if (idx >= 0) sessionIdx = idx
                        }
                        playDirect(
                            target,
                            keepStep = ctx.third,
                            showToastIfHidden = ctx.third == 0,
                            updateTapeFromJump = !fromTape,
                            sourceMode = ctx.first,
                            sourceCategory = nextCat
                        )
                    } else {
                        zapAll(1, keepStep = ctx.third, showToast = ctx.third == 0)
                    }
                },
                onClose = onClose,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Identical floating transparent 4-step bottom overlay across 1-Screen and 2-Screen
        val renderStep = if (downStep > 0) downStep else lastVisibleStep
        val renderMode = modeForStep(renderStep)
        val hintAlpha = remoteHintsOpacity.coerceIn(10, 100) / 100f
        val screenPrefix = if (multiViewMode > 1) "Screen ${focusedSlot + 1} · " else ""
        val menuDisplayChannel = if (multiViewMode > 1) {
            multiViewSlots.getOrNull(focusedSlot) ?: currentChannel
        } else {
            currentChannel
        }
        val menuDisplayCategory = CatalogData.effectiveCategory(menuDisplayChannel, displayCategoryMap, brandByChannelId)
        val menuDisplayEpg = CatalogData.findEpgSnapshot(menuDisplayChannel, epgMap)
        val menuDisplayFav = favoriteIds.contains(menuDisplayChannel.id)
        val menuDisplayPlaying = if (multiViewMode > 1) {
            !pausedSlots.getOrElse(focusedSlot) { false }
        } else {
            isPlaying
        }
        val menuDisplaySyncMs = (syncOffsets[menuDisplayChannel.id] ?: 0).coerceIn(-2000, 2000)
        val step1Meta = screenPrefix + "${menuDisplayChannel.playlistName} · $menuDisplayCategory" +
            if (menuDisplayEpg != null) {
                " · ${menuDisplayEpg.now.title} (${CatalogData.formatTimeRange(menuDisplayEpg.now.startMs, menuDisplayEpg.now.stopMs)})"
            } else {
                ""
            }
        val step1Hint = if (menuDisplayEpg == null && showRemoteHints) {
            " · Up: hide · Down: ${modeTitle(modeForStep(2))}"
        } else null
        val menuDisplayServers = serversFor(menuDisplayChannel)
        val displayServerIdx = if (multiViewMode == 1) {
            activeServerIdx.coerceIn(0, (menuDisplayServers.size - 1).coerceAtLeast(0))
        } else 0

        fun buildStripDataForStep(stepNum: Int): PlayerStepStripData {
            val mode = modeForStep(stepNum)
            val raw = when (mode) {
                "recent" -> if (recentStripChannels.isNotEmpty()) recentStripChannels else listOf(currentChannel)
                "frequent" -> if (frequentStripChannels.isNotEmpty()) frequentStripChannels else listOf(currentChannel)
                "favorite" -> if (favoriteStripChannels.isNotEmpty()) favoriteStripChannels else listOf(currentChannel)
                "category" -> if (categoryChannels.isNotEmpty()) categoryChannels else listOf(currentChannel)
                "all" -> if (orderedByCategory.isNotEmpty()) orderedByCategory else listOf(currentChannel)
                else -> emptyList()
            }
            val channels = raw.distinctBy { it.id }
            val activeIdx = if (mode == "recent") {
                activeRecentIdx.coerceIn(0, (channels.size - 1).coerceAtLeast(0))
            } else {
                channels.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
            }
            val cursorIdx = (if (isConfirmStripNav) browseStripIdx else activeIdx)
                .coerceIn(0, (channels.size - 1).coerceAtLeast(0))
            val title = screenPrefix + when (mode) {
                "recent" -> "Recent Channels"
                "frequent" -> "Most Frequently Watched"
                "favorite" -> "Favorite Channels"
                "category" -> "Category · $stripCategory"
                "all" -> "All Channels · $currentEffectiveCategory (${inCategoryIdx + 1}/${currentCategoryChannels.size.coerceAtLeast(1)})"
                else -> ""
            }
            val meta = if (isConfirmStripNav) {
                "${cursorIdx + 1}/${channels.size}"
            } else {
                "${activeIdx + 1}/${channels.size}"
            }
            val hint = if (showRemoteHints) {
                if (isConfirmStripNav) {
                    " · ← / → move · OK to play"
                } else {
                    when (mode) {
                        "recent" -> " · ← prev · → next"
                        "category" -> " · ${if (categoryNames.size > 1) "← prev cat · → next cat" else "← prev · → next"}"
                        else -> " · ← / → switch"
                    }
                }
            } else null
            return PlayerStepStripData(
                mode = mode,
                title = title,
                meta = meta,
                hint = hint,
                channels = channels,
                activeStripIdx = activeIdx,
                highlightedStripIdx = if (isConfirmStripNav) cursorIdx else -1,
                rowState = when (stepNum) {
                    2 -> step2RowState
                    3 -> step3RowState
                    4 -> step4RowState
                    else -> step2RowState
                }
            )
        }

        val currentRenderStrip = buildStripDataForStep(renderStep)

        AnimatedVisibility(
            visible = downStep > 0,
            modifier = Modifier.align(Alignment.BottomStart),
            enter = slideInVertically(
                animationSpec = tween(durationMillis = PLAYER_MENU_ANIM_MS, easing = PlayerMenuEasing),
                initialOffsetY = { fullHeight -> (fullHeight * 0.32f).toInt().coerceAtLeast(24) }
            ) + fadeIn(
                animationSpec = tween(durationMillis = PLAYER_MENU_ANIM_MS, easing = PlayerMenuEasing)
            ),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = PLAYER_MENU_ANIM_MS, easing = PlayerMenuEasing),
                targetOffsetY = { fullHeight -> (fullHeight * 0.32f).toInt().coerceAtLeast(24) }
            ) + fadeOut(
                animationSpec = tween(durationMillis = PLAYER_MENU_ANIM_MS, easing = PlayerMenuEasing)
            )
        ) {
            PlayerBottomOverlay(
                downStep = renderStep,
                syncPanelOpen = syncPanelOpen,
                resPanelOpen = resPanelOpen,
                serverPanelOpen = serverPanelOpen,
                multiViewMode = multiViewMode,
                currentChannel = menuDisplayChannel,
                currentServers = menuDisplayServers,
                activeServerIdx = displayServerIdx,
                playbackResolutionMode = safePlaybackResMode,
                currentSyncMs = menuDisplaySyncMs,
                syncStatusMsg = syncStatusMsg,
                syncAutoFocus = syncAutoFocus,
                resPanelFocus = resPanelFocus,
                serverPanelFocus = serverPanelFocus,
                firstControlFocus = firstControlFocus,
                isPlaying = menuDisplayPlaying,
                isFav = menuDisplayFav,
                epgProgress = menuDisplayEpg?.progressFraction,
                step1Meta = step1Meta,
                step1Hint = step1Hint,
                activeMode = renderMode,
                stripTitle = currentRenderStrip.title,
                stripMeta = currentRenderStrip.meta,
                stripHint = currentRenderStrip.hint,
                showRemoteHints = showRemoteHints,
                remoteHintsAlpha = hintAlpha,
                stripChannels = currentRenderStrip.channels,
                activeStripIdx = currentRenderStrip.activeStripIdx,
                highlightedStripIdx = currentRenderStrip.highlightedStripIdx,
                activeStripLastIndex = currentRenderStrip.channels.lastIndex,
                watchCounts = watchCounts,
                favoriteIds = favoriteIds,
                epgMap = epgMap,
                displayCategoryMap = displayCategoryMap,
                brandByChannelId = brandByChannelId,
                stripRowState = currentRenderStrip.rowState,
                resolveStepStrip = { stepNum -> buildStripDataForStep(stepNum) },
                safeStep2Mode = safeStep2Mode,
                safeStep3Mode = safeStep3Mode,
                safeStep4Mode = safeStep4Mode,
                accent = accent,
                onAutoSyncReset = {
                    if (multiViewMode == 2) {
                        onSetSyncOffset(menuDisplayChannel.id, 0)
                        showSyncToast("Auto-synced live stream. Fine-tune in 100ms steps if still off.")
                        interactionTick++
                        runCatching {
                            playerHolder.dualSlotPlayers.getOrNull(focusedSlot)?.let { p ->
                                playerHolder.playerAudioDelayMap[p]?.setDelayMs(0)
                                p.seekToDefaultPosition()
                                p.playWhenReady = true
                            }
                        }
                    } else {
                        val wasCustom = playerHolder.activeUsesCustomAudioSink
                        applySyncOffsetForCurrentChannel(0, "Auto-synced live stream. Fine-tune in 100ms steps if still off.")
                        if (!wasCustom) {
                            runCatching {
                                activePlayer?.let { p ->
                                    p.seekToDefaultPosition()
                                    p.playWhenReady = true
                                }
                            }
                        }
                    }
                },
                onAdjustSync = { delta ->
                    val next = (menuDisplaySyncMs + delta).coerceIn(-2000, 2000)
                    val msg = when {
                        next > 0 -> "Audio delayed +${next}ms for this channel."
                        next == 0 -> "Reset sync to 0ms for this channel."
                        else -> "Saved ${next}ms for this channel. On live TV, try Auto Sync or +100ms."
                    }
                    if (multiViewMode == 2) {
                        onSetSyncOffset(menuDisplayChannel.id, next)
                        val slotPlayer = playerHolder.dualSlotPlayers.getOrNull(focusedSlot)
                        val proc = slotPlayer?.let { playerHolder.playerAudioDelayMap[it] }
                        proc?.setDelayMs(next.coerceAtLeast(0))
                        val dualMsg = if (proc == null && next > 0) {
                            "Saved +${next}ms · Switch to 1 screen to apply live audio delay."
                        } else {
                            msg
                        }
                        showSyncToast(dualMsg)
                        interactionTick++
                    } else {
                        applySyncOffsetForCurrentChannel(next, msg)
                    }
                },
                onResetSync = {
                    if (multiViewMode == 2) {
                        onSetSyncOffset(menuDisplayChannel.id, 0)
                        playerHolder.dualSlotPlayers.getOrNull(focusedSlot)?.let { p ->
                            playerHolder.playerAudioDelayMap[p]?.setDelayMs(0)
                        }
                        showSyncToast("Reset sync to 0ms for this channel.")
                        interactionTick++
                    } else {
                        applySyncOffsetForCurrentChannel(0, "Reset sync to 0ms for this channel.")
                    }
                },
                onDoneSync = {
                    syncPanelOpen = false
                    interactionTick++
                    scope.launch {
                        withFrameNanos { }
                        runCatching { firstControlFocus.requestFocus() }
                    }
                },
                onSelectResolutionMode = { mode ->
                    autoPromoted1080 = false
                    autoCooldownUntilMs = 0L
                    onSelectPlaybackResolutionMode(mode)
                    val immediateCap = if (mode == "auto") "720" else mode
                    if (multiViewMode == 1) {
                        applyResolutionCapToPlayer(activePlayer, immediateCap)
                    }
                    showSyncToast("Video Resolution: ${formatResolutionChipLabel(mode)}")
                    interactionTick++
                },
                onDoneRes = {
                    resPanelOpen = false
                    interactionTick++
                    scope.launch {
                        withFrameNanos { }
                        runCatching { firstControlFocus.requestFocus() }
                    }
                },
                onSelectServer = { srvIdx ->
                    serverPanelOpen = false
                    interactionTick++
                    if (multiViewMode == 1 && srvIdx in menuDisplayServers.indices) {
                        if (srvIdx != activeServerIdx) {
                            showSyncToast("Switching to Server ${srvIdx + 1}/${menuDisplayServers.size}…")
                            val ctx = resolveErrorContext()
                            startSeamlessSwitch(
                                channel = currentChannel,
                                keepStep = downStep,
                                showToastIfHidden = false,
                                updateTapeFromJump = false,
                                sourceMode = ctx.first,
                                sourceCategory = ctx.second,
                                serverIdx = srvIdx
                            )
                        }
                    }
                    scope.launch {
                        withFrameNanos { }
                        runCatching { firstControlFocus.requestFocus() }
                    }
                },
                onDoneServer = {
                    serverPanelOpen = false
                    interactionTick++
                    scope.launch {
                        withFrameNanos { }
                        runCatching { firstControlFocus.requestFocus() }
                    }
                },
                onTogglePlay = {
                    if (multiViewMode == 2) {
                        toggleActiveSlotPause()
                    } else {
                        activePlayer?.let { it.playWhenReady = !it.playWhenReady }
                    }
                    interactionTick++
                },
                onToggleDualScreen = {
                    toggleDualScreenMode()
                },
                onToggleSyncPanel = {
                    val next = !syncPanelOpen
                    syncPanelOpen = next
                    if (next) {
                        resPanelOpen = false
                        serverPanelOpen = false
                    }
                    interactionTick++
                },
                onToggleResPanel = {
                    val next = !resPanelOpen
                    resPanelOpen = next
                    if (next) {
                        syncPanelOpen = false
                        serverPanelOpen = false
                    }
                    interactionTick++
                },
                onToggleServerPanel = {
                    val next = !serverPanelOpen
                    serverPanelOpen = next
                    if (next) {
                        syncPanelOpen = false
                        resPanelOpen = false
                    }
                    interactionTick++
                },
                onToggleFavorite = {
                    onToggleFavorite(menuDisplayChannel.id)
                    interactionTick++
                },
                onHideChannel = { hideCurrentAndGoNext() },
                onClose = onClose,
                onSelectStripChannel = { ch, globalIdx ->
                    browseStripIdx = globalIdx
                    val clickDir = if (globalIdx < activeStripIdx) -1 else 1
                    if (activeMode == "recent") {
                        sessionIdx = globalIdx
                        switchToChannel(
                            ch,
                            keepStep = downStep,
                            showToastIfHidden = false,
                            updateTapeFromJump = false,
                            direction = clickDir,
                            sourceMode = "recent",
                            sourceCategory = stripCategory
                        )
                    } else {
                        switchToChannel(
                            ch,
                            keepStep = downStep,
                            showToastIfHidden = false,
                            updateTapeFromJump = true,
                            direction = clickDir,
                            sourceMode = activeMode,
                            sourceCategory = if (activeMode == "all") {
                                CatalogData.effectiveCategory(ch, displayCategoryMap, brandByChannelId)
                            } else {
                                stripCategory
                            }
                        )
                    }
                },
                onSelectStep = { stepNum ->
                    transitionStep(stepNum)
                    interactionTick++
                }
            )
        }
    }
}

@Composable
private fun PlayerZapToastOverlay(
    channelName: String,
    subtitle: String,
    accent: Color,
    isLoading: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xDD0E0E14))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        if (isLoading) {
            LoadingCircleSpinner(
                size = 15.dp,
                color = accent,
                trackColor = Color.White.copy(alpha = 0.22f)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
        }
        Column {
            Text(
                text = channelName,
                color = CinemaText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = CinemaMuted,
                fontSize = 11.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PlayerBufferingOverlay(
    channelName: String,
    logoUrl: String?,
    switchDir: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val seedColor = remember(channelName) { Color(CatalogData.colorFor(channelName)) }
    val logoRequest = remember(logoUrl, context) {
        logoUrl?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(96, 96)
                .crossfade(false)
                .build()
        }
    }
    var logoFailed by remember(logoUrl) { mutableStateOf(false) }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .widthIn(min = 128.dp, max = 164.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0x990A0A12))
                .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                LoadingCircleSpinner(size = 56.dp, color = Color.White, trackColor = Color.White.copy(alpha = 0.24f))
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(seedColor.copy(alpha = 0.45f), Color(0xFF14141C))))
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (logoRequest != null && !logoFailed) {
                        AsyncImage(
                            model = logoRequest,
                            contentDescription = channelName,
                            contentScale = ContentScale.Fit,
                            onError = { logoFailed = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = CatalogData.initialsFor(channelName),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
            Text(
                text = channelName,
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (switchDir >= 0) "Loading next… →" else "← Loading next…",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 10.5.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PlayerErrorOverlay(
    errorText: String,
    errorListLabel: String,
    nextTargetName: String?,
    countdownSec: Int?,
    errorSkipSeconds: Int,
    autoSkipCancelled: Boolean,
    showStayHereButton: Boolean,
    showSkipNowButton: Boolean,
    accent: Color,
    retryFocusRequester: FocusRequester,
    onStayHere: () -> Unit,
    onRetry: () -> Unit,
    onSkipNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeErrorMax = errorSkipSeconds.coerceAtLeast(1).toFloat()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x99101016))
            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
            .padding(24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = errorText, color = CinemaText, fontSize = 14.sp)
            if (countdownSec != null && !autoSkipCancelled && errorSkipSeconds > 0 && nextTargetName != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.width(300.dp)
                ) {
                    Text(
                        text = "Next in $errorListLabel: $nextTargetName in ${countdownSec}s...",
                        color = Color(0xFFFFB4B8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth((countdownSec / safeErrorMax).coerceIn(0f, 1f))
                                .background(accent)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (showStayHereButton && countdownSec != null && !autoSkipCancelled && nextTargetName != null) {
                    TvActionButton(label = "Stay here (${countdownSec}s)", onClick = onStayHere)
                }
                TvActionButton(
                    label = "Retry",
                    primary = true,
                    accent = accent,
                    modifier = Modifier.focusRequester(retryFocusRequester),
                    onClick = onRetry
                )
                if (showSkipNowButton) {
                    TvActionButton(label = "Next in $errorListLabel", onClick = onSkipNext)
                }
                TvActionButton(label = "Close", onClick = onClose)
            }
        }
    }
}

private const val PLAYER_MENU_ANIM_MS = 280
private const val PLAYER_SUBPANEL_ANIM_MS = 200
private val PlayerMenuEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private data class PlayerStepStripData(
    val mode: String,
    val title: String,
    val meta: String,
    val hint: String?,
    val channels: List<IptvChannel>,
    val activeStripIdx: Int,
    val highlightedStripIdx: Int,
    val rowState: androidx.compose.foundation.lazy.LazyListState
)

@Composable
private fun PlayerBottomOverlay(
    downStep: Int,
    syncPanelOpen: Boolean,
    resPanelOpen: Boolean,
    serverPanelOpen: Boolean,
    multiViewMode: Int,
    currentChannel: IptvChannel,
    currentServers: List<ChannelServer>,
    activeServerIdx: Int,
    playbackResolutionMode: String,
    currentSyncMs: Int,
    syncStatusMsg: String?,
    syncAutoFocus: FocusRequester,
    resPanelFocus: FocusRequester,
    serverPanelFocus: FocusRequester,
    firstControlFocus: FocusRequester,
    isPlaying: Boolean,
    isFav: Boolean,
    epgProgress: Float?,
    step1Meta: String,
    step1Hint: String? = null,
    activeMode: String,
    stripTitle: String,
    stripMeta: String,
    stripHint: String? = null,
    showRemoteHints: Boolean = true,
    remoteHintsAlpha: Float = 0.45f,
    stripChannels: List<IptvChannel>,
    activeStripIdx: Int,
    highlightedStripIdx: Int = -1,
    activeStripLastIndex: Int,
    watchCounts: Map<String, Int>,
    favoriteIds: Set<String>,
    epgMap: Map<String, List<EpgProgram>>,
    displayCategoryMap: Map<String, String>,
    brandByChannelId: Map<String, String>,
    stripRowState: androidx.compose.foundation.lazy.LazyListState,
    resolveStepStrip: (Int) -> PlayerStepStripData,
    safeStep2Mode: String,
    safeStep3Mode: String,
    safeStep4Mode: String,
    accent: Color,
    onAutoSyncReset: () -> Unit,
    onAdjustSync: (Int) -> Unit,
    onResetSync: () -> Unit,
    onDoneSync: () -> Unit,
    onSelectResolutionMode: (String) -> Unit,
    onDoneRes: () -> Unit,
    onSelectServer: (Int) -> Unit,
    onDoneServer: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleDualScreen: () -> Unit,
    onToggleSyncPanel: () -> Unit,
    onToggleResPanel: () -> Unit,
    onToggleServerPanel: () -> Unit,
    onToggleFavorite: () -> Unit,
    onHideChannel: () -> Unit,
    onClose: () -> Unit,
    onSelectStripChannel: (IptvChannel, Int) -> Unit,
    onSelectStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xD207070B))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.08f))
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedContent(
                targetState = downStep,
                transitionSpec = {
                    val forward = targetState > initialState
                    val slideSpec = tween<androidx.compose.ui.unit.IntOffset>(
                        durationMillis = PLAYER_MENU_ANIM_MS,
                        easing = PlayerMenuEasing
                    )
                    val fadeSpec = tween<Float>(
                        durationMillis = PLAYER_MENU_ANIM_MS,
                        easing = PlayerMenuEasing
                    )
                    (fadeIn(animationSpec = fadeSpec) + slideInVertically(
                        animationSpec = slideSpec,
                        initialOffsetY = { h ->
                            val offset = (h * 0.18f).toInt().coerceIn(10, 32)
                            if (forward) offset else -offset
                        }
                    )) togetherWith (fadeOut(animationSpec = fadeSpec) + slideOutVertically(
                        animationSpec = slideSpec,
                        targetOffsetY = { h ->
                            val offset = (h * 0.14f).toInt().coerceIn(8, 24)
                            if (forward) -offset else offset
                        }
                    )) using SizeTransform(
                        clip = false,
                        sizeAnimationSpec = { _, _ ->
                            tween(durationMillis = PLAYER_MENU_ANIM_MS, easing = PlayerMenuEasing)
                        }
                    )
                },
                label = "player_step_content"
            ) { targetStep ->
                if (targetStep == 1) {
                    val activeSubPanel = when {
                        syncPanelOpen -> "sync"
                        resPanelOpen -> "res"
                        serverPanelOpen && currentServers.size > 1 -> "server"
                        else -> "none"
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AnimatedContent(
                            targetState = activeSubPanel,
                            transitionSpec = {
                                val fadeSpec = tween<Float>(
                                    durationMillis = PLAYER_SUBPANEL_ANIM_MS,
                                    easing = PlayerMenuEasing
                                )
                                val sizeSpec = tween<androidx.compose.ui.unit.IntSize>(
                                    durationMillis = PLAYER_SUBPANEL_ANIM_MS,
                                    easing = PlayerMenuEasing
                                )
                                (fadeIn(fadeSpec) + expandVertically(sizeSpec)) togetherWith
                                    (fadeOut(fadeSpec) + shrinkVertically(sizeSpec))
                            },
                            label = "player_step1_subpanel"
                        ) { panel ->
                            when (panel) {
                                "sync" -> PlayerSyncPanel(
                                    channelName = currentChannel.name,
                                    currentSyncMs = currentSyncMs,
                                    syncStatusMsg = syncStatusMsg,
                                    showRemoteHints = showRemoteHints,
                                    remoteHintsAlpha = remoteHintsAlpha,
                                    accent = accent,
                                    syncAutoFocus = syncAutoFocus,
                                    onAutoSyncReset = onAutoSyncReset,
                                    onAdjustSync = onAdjustSync,
                                    onResetSync = onResetSync,
                                    onDone = onDoneSync
                                )
                                "res" -> PlayerResolutionPanel(
                                    currentMode = playbackResolutionMode,
                                    accent = accent,
                                    firstFocus = resPanelFocus,
                                    onSelectMode = onSelectResolutionMode,
                                    onDone = onDoneRes
                                )
                                "server" -> PlayerServerPanel(
                                    channelName = currentChannel.name,
                                    servers = currentServers,
                                    activeServerIdx = activeServerIdx,
                                    accent = accent,
                                    firstFocus = serverPanelFocus,
                                    onSelectServer = onSelectServer,
                                    onDone = onDoneServer
                                )
                                else -> Box(modifier = Modifier.fillMaxWidth().height(0.dp))
                            }
                        }

                        PlayerStep1MenuBar(
                            channelName = currentChannel.name,
                            metaText = step1Meta,
                            hintText = step1Hint,
                            remoteHintsAlpha = remoteHintsAlpha,
                            isPlaying = isPlaying,
                            isFav = isFav,
                            multiViewMode = multiViewMode,
                            syncPanelOpen = syncPanelOpen,
                            resPanelOpen = resPanelOpen,
                            serverPanelOpen = serverPanelOpen,
                            playbackResolutionMode = playbackResolutionMode,
                            serversCount = if (multiViewMode == 1) currentServers.size else 1,
                            activeServerIdx = activeServerIdx,
                            currentSyncMs = currentSyncMs,
                            epgProgress = epgProgress,
                            accent = accent,
                            firstControlFocus = firstControlFocus,
                            onTogglePlay = onTogglePlay,
                            onToggleDualScreen = onToggleDualScreen,
                            onToggleSyncPanel = onToggleSyncPanel,
                            onToggleResPanel = onToggleResPanel,
                            onToggleServerPanel = onToggleServerPanel,
                            onToggleFavorite = onToggleFavorite,
                            onHideChannel = onHideChannel,
                            onClose = onClose
                        )
                    }
                } else if (targetStep >= 2) {
                    val stepStrip = resolveStepStrip(targetStep)
                    if (stepStrip.mode != "none") {
                        PlayerDynamicStripSection(
                            title = stepStrip.title,
                            meta = stepStrip.meta,
                            hint = stepStrip.hint,
                            remoteHintsAlpha = remoteHintsAlpha,
                            stripChannels = stepStrip.channels,
                            activeStripIdx = stepStrip.activeStripIdx,
                            highlightedStripIdx = stepStrip.highlightedStripIdx,
                            activeStripLastIndex = stepStrip.channels.lastIndex,
                            activeMode = stepStrip.mode,
                            currentChannelId = currentChannel.id,
                            watchCounts = watchCounts,
                            favoriteIds = favoriteIds,
                            epgMap = epgMap,
                            displayCategoryMap = displayCategoryMap,
                            brandByChannelId = brandByChannelId,
                            stripRowState = stepStrip.rowState,
                            accent = accent,
                            onSelectChannel = onSelectStripChannel
                        )
                    }
                }
            }

            PlayerStepIndicatorBar(
                downStep = downStep,
                step2Mode = safeStep2Mode,
                step3Mode = safeStep3Mode,
                step4Mode = safeStep4Mode,
                accent = accent,
                onSelectStep = { stepNum, _ -> onSelectStep(stepNum) }
            )
        }
    }
}

@Composable
private fun PlayerResolutionPanel(
    currentMode: String,
    accent: Color,
    firstFocus: FocusRequester,
    onSelectMode: (String) -> Unit,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xD80D0D14))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Video Resolution · Auto starts 720p then steps up to 1080p",
                color = CinemaText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatResolutionChipLabel(currentMode),
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val options = listOf("auto" to "Auto", "480" to "480p", "720" to "720p", "1080" to "1080p")
            options.forEachIndexed { idx, (key, label) ->
                TvActionButton(
                    label = label,
                    primary = currentMode == key,
                    compact = true,
                    accent = accent,
                    modifier = if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier,
                    onClick = { onSelectMode(key) }
                )
            }
            TvActionButton(label = "Done", compact = true, onClick = onDone)
        }
    }
}

@Composable
private fun PlayerServerPanel(
    channelName: String,
    servers: List<ChannelServer>,
    activeServerIdx: Int,
    accent: Color,
    firstFocus: FocusRequester,
    onSelectServer: (Int) -> Unit,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xD80D0D14))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Servers · $channelName (fastest first)",
            color = CinemaText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            servers.forEachIndexed { idx, srv ->
                val msLabel = srv.latencyMs?.let { "${it}ms" } ?: "Running"
                val sourceTag = srv.playlistName.ifBlank { "Server" }
                TvActionButton(
                    label = "S${idx + 1} · $sourceTag ($msLabel)",
                    primary = idx == activeServerIdx,
                    compact = true,
                    accent = accent,
                    modifier = if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier,
                    onClick = { onSelectServer(idx) }
                )
            }
            TvActionButton(label = "Done", compact = true, onClick = onDone)
        }
    }
}

@Composable
private fun PlayerSyncPanel(
    channelName: String,
    currentSyncMs: Int,
    syncStatusMsg: String?,
    showRemoteHints: Boolean = true,
    remoteHintsAlpha: Float = 0.45f,
    accent: Color,
    syncAutoFocus: FocusRequester,
    onAutoSyncReset: () -> Unit,
    onAdjustSync: (Int) -> Unit,
    onResetSync: () -> Unit,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xD80D0D14))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Audio / Video Sync · $channelName",
                    color = CinemaText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (syncStatusMsg != null) {
                    Text(
                        text = syncStatusMsg,
                        color = CinemaMuted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (showRemoteHints) {
                    Text(
                        text = if (currentSyncMs < 0) {
                            "Saved for this channel. On live streams without DVR, try Auto Sync or +100ms."
                        } else {
                            "This channel only · Adjust in 100ms steps · Saved per channel"
                        },
                        color = Color.White.copy(alpha = remoteHintsAlpha),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        when {
                            currentSyncMs > 0 -> Color(0x33F59E0B)
                            currentSyncMs < 0 -> Color(0x3338BDF8)
                            else -> Color.White.copy(alpha = 0.10f)
                        }
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = when {
                        currentSyncMs == 0 -> "Synced (0ms)"
                        currentSyncMs > 0 -> "+${currentSyncMs}ms"
                        else -> "${currentSyncMs}ms"
                    },
                    color = when {
                        currentSyncMs > 0 -> Color(0xFFFCD34D)
                        currentSyncMs < 0 -> Color(0xFF7DD3FC)
                        else -> Color.White
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvActionButton(
                label = "Auto Sync",
                primary = true,
                accent = accent,
                modifier = Modifier.focusRequester(syncAutoFocus),
                onClick = onAutoSyncReset
            )
            TvActionButton(label = "-100ms", onClick = { onAdjustSync(-100) })
            TvActionButton(label = "Reset 0ms", onClick = onResetSync)
            TvActionButton(label = "+100ms", onClick = { onAdjustSync(100) })
            TvActionButton(label = "Done", onClick = onDone)
        }
    }
}

@Composable
private fun PlayerStep1MenuBar(
    channelName: String,
    metaText: String,
    hintText: String? = null,
    remoteHintsAlpha: Float = 0.45f,
    isPlaying: Boolean,
    isFav: Boolean,
    multiViewMode: Int,
    syncPanelOpen: Boolean,
    resPanelOpen: Boolean,
    serverPanelOpen: Boolean,
    playbackResolutionMode: String,
    serversCount: Int,
    activeServerIdx: Int,
    currentSyncMs: Int,
    epgProgress: Float?,
    accent: Color,
    firstControlFocus: FocusRequester,
    onTogglePlay: () -> Unit,
    onToggleDualScreen: () -> Unit,
    onToggleSyncPanel: () -> Unit,
    onToggleResPanel: () -> Unit,
    onToggleServerPanel: () -> Unit,
    onToggleFavorite: () -> Unit,
    onHideChannel: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(
                text = channelName,
                color = CinemaText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = metaText,
                    color = CinemaMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!hintText.isNullOrBlank()) {
                    Text(
                        text = hintText,
                        color = Color.White.copy(alpha = remoteHintsAlpha),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvIconActionButton(
                contentDescription = if (isPlaying) "Pause" else "Play",
                primary = true,
                accent = accent,
                onClick = onTogglePlay,
                modifier = Modifier.focusRequester(firstControlFocus),
                icon = { tint ->
                    if (isPlaying) PauseVectorIcon(color = tint) else PlayVectorIcon(color = tint)
                }
            )
            TvIconActionButton(
                contentDescription = if (multiViewMode == 2) "Switch to 1 screen" else "Switch to 2 screens",
                primary = multiViewMode == 2,
                accent = accent,
                onClick = onToggleDualScreen,
                icon = { tint ->
                    if (multiViewMode == 2) SingleScreenVectorIcon(color = tint) else SplitScreenVectorIcon(color = tint)
                }
            )
            TvIconActionButton(
                contentDescription = "Audio sync",
                primary = syncPanelOpen || currentSyncMs != 0,
                accent = accent,
                onClick = onToggleSyncPanel,
                icon = { tint -> SlidersVectorIcon(color = tint) }
            )
            TvIconActionButton(
                contentDescription = "Video resolution (${formatResolutionChipLabel(playbackResolutionMode)})",
                primary = resPanelOpen || playbackResolutionMode != "auto",
                accent = accent,
                onClick = onToggleResPanel,
                icon = { tint -> ResolutionVectorIcon(color = tint) }
            )
            if (serversCount > 1) {
                TvActionButton(
                    label = "S${activeServerIdx + 1}/$serversCount",
                    compact = true,
                    primary = serverPanelOpen,
                    accent = accent,
                    onClick = onToggleServerPanel
                )
            }
            TvIconActionButton(
                contentDescription = if (isFav) "Remove from favorites" else "Add to favorites",
                primary = isFav,
                accent = Color(0xFFD97706),
                iconTint = if (isFav) Color(0xFFFDE68A) else Color.White,
                onClick = onToggleFavorite,
                icon = { tint -> StarVectorIcon(filled = isFav, color = tint, modifier = Modifier.size(16.dp)) }
            )
            TvIconActionButton(
                contentDescription = "Hide channel",
                onClick = onHideChannel,
                icon = { tint -> EyeOffVectorIcon(color = tint, modifier = Modifier.size(16.dp)) }
            )
            TvIconActionButton(
                contentDescription = "Close player",
                onClick = onClose,
                icon = { tint -> CloseVectorIcon(color = tint) }
            )
        }
    }

    if (epgProgress != null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.24f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(safeProgressFraction(epgProgress))
                    .background(accent)
            )
        }
    }
}

@Composable
private fun PlayerDynamicStripSection(
    title: String,
    meta: String,
    hint: String? = null,
    remoteHintsAlpha: Float = 0.45f,
    stripChannels: List<IptvChannel>,
    activeStripIdx: Int,
    highlightedStripIdx: Int = -1,
    activeStripLastIndex: Int,
    activeMode: String,
    currentChannelId: String,
    watchCounts: Map<String, Int>,
    favoriteIds: Set<String>,
    epgMap: Map<String, List<EpgProgram>>,
    displayCategoryMap: Map<String, String>,
    brandByChannelId: Map<String, String>,
    stripRowState: androidx.compose.foundation.lazy.LazyListState,
    accent: Color,
    onSelectChannel: (IptvChannel, Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LazyRow(
            state = stripRowState,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties { canFocus = false }
        ) {
            itemsIndexed(
                items = stripChannels,
                key = { _, ch -> ch.id },
                contentType = { _, _ -> "strip_card" }
            ) { globalIdx, ch ->
                val isRunning = ch.id == currentChannelId
                val isHighlighted = highlightedStripIdx >= 0 && globalIdx == highlightedStripIdx
                val badge = when {
                    isHighlighted && !isRunning -> "OK"
                    activeMode == "recent" -> if (isRunning) "PLAYING" else if (globalIdx < activeStripIdx) "LEFT" else "NEXT"
                    activeMode == "frequent" -> {
                        val cnt = watchCounts[ch.id] ?: 0
                        if (isRunning) "PLAYING" else if (cnt > 0) "${cnt}x" else null
                    }
                    activeMode == "favorite" -> if (isRunning) "PLAYING" else if (favoriteIds.contains(ch.id)) "★ FAV" else null
                    activeMode == "category" -> when {
                        isRunning -> "PLAYING"
                        globalIdx == 0 -> "FIRST"
                        globalIdx == activeStripLastIndex -> "LAST"
                        else -> null
                    }
                    activeMode == "all" -> if (isRunning) "PLAYING" else CatalogData.effectiveCategory(ch, displayCategoryMap, brandByChannelId)
                    else -> null
                }
                val chEpg = remember(ch.id, epgMap) { CatalogData.findEpgSnapshot(ch, epgMap) }
                StripChannelCard(
                    channel = ch,
                    isRunning = isRunning,
                    isHighlighted = if (highlightedStripIdx >= 0) isHighlighted else isRunning,
                    badge = badge,
                    epg = chEpg,
                    accent = accent,
                    onClick = { onSelectChannel(ch, globalIdx) }
                )
            }
        }

        StripHeader(
            title = title,
            meta = meta,
            hint = hint,
            remoteHintsAlpha = remoteHintsAlpha,
            accent = accent
        )
    }
}

@Composable
private fun PlayerStepIndicatorBar(
    downStep: Int,
    step2Mode: String,
    step3Mode: String,
    step4Mode: String,
    accent: Color,
    onSelectStep: (Int, String) -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xC2101016))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepIndicatorSegment(
                indexLabel = "1",
                label = "Menu",
                active = downStep == 1,
                accent = accent,
                onClick = { onSelectStep(1, "menu") }
            )
            StepIndicatorSegment(
                indexLabel = "2",
                label = modeTitle(step2Mode),
                active = downStep == 2,
                accent = accent,
                onClick = { onSelectStep(2, step2Mode) }
            )
            if (step3Mode != "none") {
                StepIndicatorSegment(
                    indexLabel = "3",
                    label = modeTitle(step3Mode),
                    active = downStep == 3,
                    accent = accent,
                    onClick = { onSelectStep(3, step3Mode) }
                )
            }
            if (step4Mode != "none") {
                StepIndicatorSegment(
                    indexLabel = "4",
                    label = modeTitle(step4Mode),
                    active = downStep == 4,
                    accent = accent,
                    onClick = { onSelectStep(4, step4Mode) }
                )
            }
        }
    }
}

@Composable
private fun StepIndicatorSegment(
    indexLabel: String,
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) accent else Color.Transparent,
        animationSpec = tween(durationMillis = 220, easing = PlayerMenuEasing),
        label = "step_seg_bg"
    )
    val labelColor by animateColorAsState(
        targetValue = if (active) Color.White else Color.White.copy(alpha = 0.62f),
        animationSpec = tween(durationMillis = 220, easing = PlayerMenuEasing),
        label = "step_seg_text"
    )
    val numColor by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.42f),
        animationSpec = tween(durationMillis = 220, easing = PlayerMenuEasing),
        label = "step_seg_num"
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .pointerInput(onClick) { detectTapGestures { onClick() } }
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = indexLabel,
            color = numColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = label,
            color = labelColor,
            fontSize = 10.5.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun LoadingCircleSpinner(
    size: Dp = 40.dp,
    strokeWidth: Dp = 3.dp,
    color: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.2f)
) {
    val transition = rememberInfiniteTransition(label = "preload_spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "preload_angle"
    )
    Canvas(modifier = Modifier.size(size)) {
        val strokePx = strokeWidth.toPx()
        drawCircle(
            color = trackColor,
            style = Stroke(width = strokePx)
        )
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 95f,
            useCenter = false,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun StripHeader(
    title: String,
    meta: String,
    hint: String? = null,
    remoteHintsAlpha: Float = 0.45f,
    accent: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = CinemaText,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = meta,
                color = CinemaMuted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!hint.isNullOrBlank()) {
                Text(
                    text = hint,
                    color = Color.White.copy(alpha = remoteHintsAlpha),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StripChannelCard(
    channel: IptvChannel,
    isRunning: Boolean,
    isHighlighted: Boolean = isRunning,
    badge: String?,
    epg: EpgSnapshot?,
    accent: Color,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val seedColor = remember(channel.name) { Color(CatalogData.colorFor(channel.name)) }
    val cardBackground = remember(seedColor) {
        Brush.radialGradient(listOf(seedColor.copy(alpha = 0.45f), Color(0xFF121218)))
    }
    val logoRequest = remember(channel.logoUrl, context) {
        channel.logoUrl?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .memoryCacheKey(url)
                .diskCacheKey(url)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(160, 90)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
    }

    Column(
        modifier = Modifier
            .width(156.dp)
            .pointerInput(onClick) { detectTapGestures { onClick() } }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(StripCardShape)
                .background(cardBackground)
                .border(
                    width = if (isHighlighted) 2.5.dp else if (isRunning) 1.5.dp else 1.dp,
                    color = when {
                        isHighlighted -> Color.White
                        isRunning -> accent
                        else -> Color.White.copy(alpha = 0.16f)
                    },
                    shape = StripCardShape
                )
        ) {
            if (logoRequest != null) {
                AsyncImage(
                    model = logoRequest,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.64f)
                        .fillMaxHeight(0.60f)
                )
            } else {
                Text(
                    text = CatalogData.initialsFor(channel.name),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            if (!badge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .clip(StripBadgeShape)
                        .background(if (isRunning) accent else Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badge,
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            if (epg != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(safeProgressFraction(epg.progressFraction))
                            .background(accent)
                    )
                }
            }
        }
        Text(
            text = channel.name,
            color = if (isHighlighted || isRunning) Color.White else CinemaText,
            fontSize = 11.sp,
            fontWeight = if (isHighlighted || isRunning) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp)
        )
    }
}
