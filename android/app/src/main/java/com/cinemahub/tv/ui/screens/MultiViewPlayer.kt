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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Brush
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
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaText

private val MultiTileShape = RoundedCornerShape(10.dp)
private val MultiPillShape = RoundedCornerShape(50)

@OptIn(UnstableApi::class)
@Composable
internal fun MultiViewGrid(
    mode: Int, // 2 or 4
    slots: List<IptvChannel>,
    focusedSlot: Int,
    armedSlot: Int?,
    menuOpen: Boolean,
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

    val bottomClearance = when {
        !menuOpen -> 6.dp
        mode == 2 -> 190.dp
        else -> 178.dp
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF050508))
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = bottomClearance)
    ) {
        if (mode == 2 && visibleSlots.size >= 2) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MultiViewTile(
                    channel = visibleSlots[0],
                    slotIndex = 0,
                    mode = 2,
                    httpFactory = httpFactory,
                    isFocused = focusedSlot == 0,
                    isArmed = armedSlot == 0,
                    hasAudio = focusedSlot == 0,
                    accent = accent,
                    onClick = { onActivateTile(0) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                MultiViewTile(
                    channel = visibleSlots[1],
                    slotIndex = 1,
                    mode = 2,
                    httpFactory = httpFactory,
                    isFocused = focusedSlot == 1,
                    isArmed = armedSlot == 1,
                    hasAudio = focusedSlot == 1,
                    accent = accent,
                    onClick = { onActivateTile(1) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        } else if (mode == 4 && visibleSlots.size >= 4) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MultiViewTile(
                        channel = visibleSlots[0],
                        slotIndex = 0,
                        mode = 4,
                        httpFactory = httpFactory,
                        isFocused = focusedSlot == 0,
                        isArmed = armedSlot == 0,
                        hasAudio = focusedSlot == 0,
                        accent = accent,
                        onClick = { onActivateTile(0) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    MultiViewTile(
                        channel = visibleSlots[1],
                        slotIndex = 1,
                        mode = 4,
                        httpFactory = httpFactory,
                        isFocused = focusedSlot == 1,
                        isArmed = armedSlot == 1,
                        hasAudio = focusedSlot == 1,
                        accent = accent,
                        onClick = { onActivateTile(1) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MultiViewTile(
                        channel = visibleSlots[2],
                        slotIndex = 2,
                        mode = 4,
                        httpFactory = httpFactory,
                        isFocused = focusedSlot == 2,
                        isArmed = armedSlot == 2,
                        hasAudio = focusedSlot == 2,
                        accent = accent,
                        onClick = { onActivateTile(2) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    MultiViewTile(
                        channel = visibleSlots[3],
                        slotIndex = 3,
                        mode = 4,
                        httpFactory = httpFactory,
                        isFocused = focusedSlot == 3,
                        isArmed = armedSlot == 3,
                        hasAudio = focusedSlot == 3,
                        accent = accent,
                        onClick = { onActivateTile(3) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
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
    isArmed: Boolean,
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

    // Create a lightweight ExoPlayer tuned for 2-screen (720p, 6MB) or 4-screen (480p, 3MB) playback
    val exoPlayer = remember(mode) {
        val maxW = if (mode == 2) 1280 else 854
        val maxH = if (mode == 2) 720 else 480
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                if (mode == 2) 3_000 else 2_500,
                if (mode == 2) 8_000 else 6_000,
                1_000,
                2_500
            )
            .setTargetBufferBytes(if (mode == 2) 6 * 1024 * 1024 else 3 * 1024 * 1024)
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

    val logoRequest = remember(channel.logoUrl, context) {
        channel.logoUrl?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .memoryCacheKey(url)
                .diskCacheKey(url)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(64, 64)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
    }
    val seedColor = remember(channel.name) { Color(CatalogData.colorFor(channel.name)) }

    Box(
        modifier = modifier
            .clip(MultiTileShape)
            .background(Color(0xFF0A0A10))
            .border(
                width = if (isFocused) 2.5.dp else if (isArmed) 2.dp else 1.dp,
                color = when {
                    isFocused -> Color.White
                    isArmed -> accent
                    else -> Color.White.copy(alpha = 0.16f)
                },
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

        // Buffering corner pill (no directional arrows)
        if (isBuffering && tileError == null) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(MultiPillShape)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MultiViewMiniSpinner(color = accent)
                Text(text = "Buffering…", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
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

        // Top-right audio & OK hint badges
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isArmed) {
                Box(
                    modifier = Modifier
                        .clip(MultiPillShape)
                        .background(accent)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "OK: Full Screen",
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(MultiPillShape)
                    .background(if (hasAudio) accent else Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (hasAudio) "AUDIO" else "MUTED",
                    color = if (hasAudio) Color.White else Color.White.copy(alpha = 0.78f),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Bottom slim channel label strip
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                    )
                )
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(if (isFocused || isArmed) accent else Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${slotIndex + 1}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(seedColor.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (logoRequest != null) {
                        AsyncImage(
                            model = logoRequest,
                            contentDescription = channel.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(2.dp)
                        )
                    } else {
                        Text(
                            text = CatalogData.initialsFor(channel.name),
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = channel.name,
                    color = CinemaText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
                text = "Arrows move between screens · 1st OK selects for 1–4 step menu · 2nd OK zooms full screen",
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
                label = "4 Screens",
                primary = currentMode == 4,
                compact = true,
                accent = accent,
                onClick = { onSelectMode(4) }
            )
            TvActionButton(
                label = "Close",
                compact = true,
                onClick = onClose
            )
        }
    }
}
