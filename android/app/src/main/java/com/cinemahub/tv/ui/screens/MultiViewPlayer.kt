package com.cinemahub.tv.ui.screens

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.EpgSnapshot
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaText

private val MultiTileShape = RoundedCornerShape(10.dp)
private val MultiPillShape = RoundedCornerShape(50)

@OptIn(UnstableApi::class)
@Composable
internal fun MultiViewStageRow(
    mode: Int, // 2 or 3
    slots: List<IptvChannel>,
    focusedSlot: Int,
    accent: Color,
    onActivateTile: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleSlots = remember(slots, mode) { slots.take(mode) }
    val httpFactory = remember {
        DefaultHttpDataSource.Factory()
            .setUserAgent("IPTV-AndroidTV/1.0")
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(10_000)
            .setAllowCrossProtocolRedirects(true)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF050508))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        if (visibleSlots.size >= mode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                visibleSlots.forEachIndexed { idx, ch ->
                    MultiViewTile(
                        channel = ch,
                        slotIndex = idx,
                        mode = mode,
                        httpFactory = httpFactory,
                        isFocused = focusedSlot == idx,
                        hasAudio = focusedSlot == idx,
                        accent = accent,
                        onClick = { onActivateTile(idx) },
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(16f / 9f)
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun MultiViewTile(
    channel: IptvChannel,
    slotIndex: Int,
    mode: Int,
    httpFactory: DefaultHttpDataSource.Factory,
    isFocused: Boolean,
    hasAudio: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isBuffering by remember(channel.id) { mutableStateOf(true) }
    var tileError by remember(channel.id) { mutableStateOf<String?>(null) }
    var reloadNonce by remember(channel.id) { mutableIntStateOf(0) }

    // Adaptive lightweight ExoPlayer: 2 screens -> 720p (6 MB), 3 screens -> 540p qHD (4 MB)
    val exoPlayer = remember(mode) {
        val maxW = if (mode == 2) 1280 else 960
        val maxH = if (mode == 2) 720 else 540
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                if (mode == 2) 3_000 else 2_500,
                if (mode == 2) 8_000 else 6_500,
                1_000,
                2_500
            )
            .setTargetBufferBytes(if (mode == 2) 6 * 1024 * 1024 else 4 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setMaxVideoSize(maxW, maxH)
                .setForceHighestSupportedBitrate(false)
                .setPreferredAudioLanguages("bn", "en", "hi")
                .build()
        }
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)

        ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .apply {
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                repeatMode = Player.REPEAT_MODE_OFF
                volume = if (hasAudio) 1f else 0f
                playWhenReady = true
            }
    }

    // Audio strictly follows the focused tile
    LaunchedEffect(exoPlayer, hasAudio) {
        exoPlayer.volume = if (hasAudio) 1f else 0f
    }

    // Load or reload only this slot's channel
    LaunchedEffect(exoPlayer, channel.id, channel.streamUrl, reloadNonce) {
        isBuffering = true
        tileError = null
        runCatching {
            exoPlayer.stop()
            exoPlayer.setMediaItem(MediaItem.fromUri(channel.streamUrl))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }.onFailure {
            isBuffering = false
            tileError = "Stream unavailable"
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) tileError = null
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                tileError = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED -> "Decoder limit reached"
                    else -> "Stream offline"
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.release() }
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> runCatching { exoPlayer.playWhenReady = false }
                Lifecycle.Event.ON_START -> runCatching { exoPlayer.playWhenReady = true }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = modifier
            .clip(MultiTileShape)
            .background(Color(0xFF0A0A10))
            .border(
                width = if (isFocused) 2.5.dp else 1.dp,
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.14f),
                shape = MultiTileShape
            )
            .pointerInput(onClick) { detectTapGestures { onClick() } }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    player = exoPlayer
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) view.player = exoPlayer
            },
            modifier = Modifier.fillMaxSize()
        )

        // Minimal top-left screen badge
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(if (isFocused) accent else Color.Black.copy(alpha = 0.68f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${slotIndex + 1}",
                color = Color.White,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Minimal corner buffering spinner (no arrow)
        if (isBuffering && tileError == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 36.dp, top = 8.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                MultiViewMiniSpinner(color = accent)
            }
        }

        // Minimal top-right audio indicator (only focused screen plays sound)
        if (hasAudio) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(MultiPillShape)
                    .background(accent)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "Audio",
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Single-tile error state (never disturbs other playing screens)
        if (tileError != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xE60B0B12))
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = channel.name,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tileError.orEmpty(),
                    color = CinemaMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                )
                TvActionButton(
                    label = "Retry",
                    compact = true,
                    accent = accent,
                    onClick = { reloadNonce++ }
                )
            }
        }
    }
}

@Composable
internal fun MultiViewIdleDetailsPanel(
    mode: Int,
    slots: List<IptvChannel>,
    focusedSlot: Int,
    effectiveCategory: String,
    epg: EpgSnapshot?,
    accent: Color,
    isPrivateProfile: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val visibleSlots = remember(slots, mode) { slots.take(mode) }
    val activeChannel = visibleSlots.getOrNull(focusedSlot) ?: slots.firstOrNull() ?: return
    val seedColor = remember(activeChannel.name) { Color(CatalogData.colorFor(activeChannel.name)) }
    val logoRequest = remember(activeChannel.logoUrl, context) {
        activeChannel.logoUrl?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .memoryCacheKey(url)
                .diskCacheKey(url)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(96, 96)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
    }
    val canvasColor = if (isPrivateProfile) Color(0xFF0B0B12) else Color(0xFF0E0E12)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(canvasColor)
            .padding(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Active screen hero details
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(seedColor.copy(alpha = 0.25f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (logoRequest != null) {
                        AsyncImage(
                            model = logoRequest,
                            contentDescription = activeChannel.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(6.dp)
                        )
                    } else {
                        Text(
                            text = CatalogData.initialsFor(activeChannel.name),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Screen ${focusedSlot + 1} · ${activeChannel.name}",
                        color = CinemaText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${activeChannel.playlistName} · $effectiveCategory · Audio Active",
                        color = CinemaMuted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (epg != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = epg.now.title,
                            color = CinemaText.copy(alpha = 0.92f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        )
                        Text(
                            text = CatalogData.formatTimeRange(epg.now.startMs, epg.now.stopMs),
                            color = CinemaMuted,
                            fontSize = 12.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(epg.progressFraction.coerceIn(0f, 1f))
                                .background(accent)
                        )
                    }
                }
            }
        }

        // Calm unboxed roster & remote hints anchored at bottom
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                visibleSlots.forEachIndexed { idx, ch ->
                    val active = idx == focusedSlot
                    Text(
                        text = "${idx + 1}. ${ch.name}" + if (active) " (Audio)" else "",
                        color = if (active) Color.White else CinemaMuted.copy(alpha = 0.78f),
                        fontSize = 12.5.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
            Text(
                text = "Left / Right Switch Screen  ·  Down Menu  ·  OK Full Screen  ·  Back Exit",
                color = CinemaMuted.copy(alpha = 0.72f),
                fontSize = 11.5.sp
            )
        }
    }
}

@Composable
private fun MultiViewMiniSpinner(color: Color) {
    val transition = rememberInfiniteTransition(label = "mv_spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mv_angle"
    )
    Canvas(modifier = Modifier.size(12.dp)) {
        val strokePx = 2.dp.toPx()
        drawCircle(color = Color.White.copy(alpha = 0.22f), style = Stroke(width = strokePx))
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
internal fun PlayerMultiViewPanel(
    currentMode: Int,
    accent: Color,
    firstOptionFocus: FocusRequester,
    onSelectMode: (Int) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xE80A0A12))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Multi-View Layout",
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Left / Right switches screen & audio · Down opens menu · OK zooms full screen",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 10.5.sp
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvActionButton(
                label = "1 Screen",
                primary = currentMode == 1,
                compact = true,
                accent = accent,
                onClick = { onSelectMode(1) },
                modifier = Modifier.focusRequester(firstOptionFocus)
            )
            TvActionButton(
                label = "2 Screens",
                primary = currentMode == 2,
                compact = true,
                accent = accent,
                onClick = { onSelectMode(2) }
            )
            TvActionButton(
                label = "3 Screens",
                primary = currentMode == 3,
                compact = true,
                accent = accent,
                onClick = { onSelectMode(3) }
            )
            TvActionButton(
                label = "Close",
                compact = true,
                onClick = onClose
            )
        }
    }
}
