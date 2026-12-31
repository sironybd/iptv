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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
import com.cinemahub.tv.data.EpgProgram
import com.cinemahub.tv.data.EpgSnapshot
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaText

private val DualTileShape = RoundedCornerShape(10.dp)

@OptIn(UnstableApi::class)
@Composable
internal fun DualViewStage(
    slots: List<IptvChannel>,
    focusedSlot: Int,
    isSpotlight: Boolean,
    menuOpen: Boolean,
    epgMap: Map<String, List<EpgProgram>>,
    displayCategoryMap: Map<String, String>,
    brandByChannelId: Map<String, String>,
    accent: Color,
    onTapTile: (Int) -> Unit,
    onLongPressTile: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeSlots = remember(slots) {
        when {
            slots.size >= 2 -> slots.take(2)
            slots.size == 1 -> listOf(slots[0], slots[0])
            else -> emptyList()
        }
    }
    if (safeSlots.size < 2) return

    val httpFactory = remember {
        DefaultHttpDataSource.Factory()
            .setUserAgent("IPTV-AndroidTV/1.0")
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(10_000)
            .setAllowCrossProtocolRedirects(true)
    }

    // Single BoxWithConstraints keeps slot 0 & slot 1 mounted with stable keys so
    // switching Equal (50/50) <-> Spotlight (72/28) or flipping active left NEVER recreates players!
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF050508))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        val totalW = maxWidth
        val totalH = maxHeight
        val gap = 12.dp
        val passiveSlot = if (focusedSlot == 0) 1 else 0

        listOf(0, 1).forEach { slotIdx ->
            key(slotIdx) {
                val isActive = slotIdx == focusedSlot
                val isBigLeft = isSpotlight && slotIdx == focusedSlot
                val isSmallRight = isSpotlight && slotIdx == passiveSlot

                val colX = when {
                    !isSpotlight -> if (slotIdx == 0) 0.dp else (totalW - gap) * 0.5f + gap
                    isBigLeft -> 0.dp
                    else -> (totalW - gap) * 0.72f + gap
                }
                val colW = when {
                    !isSpotlight -> (totalW - gap) * 0.5f
                    isBigLeft -> (totalW - gap) * 0.72f
                    else -> (totalW - gap) * 0.28f
                }
                val colY = if (isSmallRight) 0.dp else 0.dp
                val colH = totalH

                val ch = safeSlots[slotIdx]
                val effectiveCat = CatalogData.effectiveCategory(ch, displayCategoryMap, brandByChannelId)
                val epg = CatalogData.findEpgSnapshot(ch, epgMap)

                DualViewColumn(
                    channel = ch,
                    effectiveCategory = effectiveCat,
                    epg = epg,
                    httpFactory = httpFactory,
                    isFocused = isActive,
                    hasAudio = isActive,
                    compactDetails = isSmallRight,
                    showDetails = !menuOpen,
                    accent = accent,
                    onTap = { onTapTile(slotIdx) },
                    onLongPress = { onLongPressTile(slotIdx) },
                    modifier = Modifier
                        .offset(x = colX, y = colY)
                        .width(colW)
                        .height(colH)
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun DualViewColumn(
    channel: IptvChannel,
    effectiveCategory: String,
    epg: EpgSnapshot?,
    httpFactory: DefaultHttpDataSource.Factory,
    isFocused: Boolean,
    hasAudio: Boolean,
    compactDetails: Boolean,
    showDetails: Boolean,
    accent: Color,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isBuffering by remember(channel.id) { mutableStateOf(true) }
    var tileError by remember(channel.id) { mutableStateOf<String?>(null) }
    var reloadNonce by remember(channel.id) { mutableIntStateOf(0) }

    // Persistent lightweight 720p ExoPlayer (6 MB buffer) per slot — survives Equal <-> Spotlight!
    val exoPlayer = remember {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                3_000,
                8_000,
                1_000,
                2_500
            )
            .setTargetBufferBytes(6 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setMaxVideoSize(1280, 720)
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

    // Audio switches instantaneously without reloading the stream
    LaunchedEffect(exoPlayer, hasAudio) {
        exoPlayer.volume = if (hasAudio) 1f else 0f
    }

    // Only loads/reloads when this slot's channel actually changes (or user clicks Retry)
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
                .size(96, 96)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
    }
    val seedColor = remember(channel.name) { Color(CatalogData.colorFor(channel.name)) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Spotless 16:9 video frame — NO 1/2 badges, NO Audio pill on video
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .aspectRatio(16f / 9f)
                .clip(DualTileShape)
                .background(Color(0xFF0A0A10))
                .border(
                    width = if (isFocused) 2.5.dp else 1.dp,
                    color = if (isFocused) Color.White else Color.White.copy(alpha = 0.14f),
                    shape = DualTileShape
                )
                .pointerInput(onTap, onLongPress) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onLongPress = { onLongPress() }
                    )
                }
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

            // Quiet corner buffering spinner only (no arrow, no text clutter)
            if (isBuffering && tileError == null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    DualViewMiniSpinner(color = accent)
                }
            }

            // Isolated single-tile error state (never disturbs the other running channel)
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

        // Per-screen details block directly beneath this matching video
        if (showDetails) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(if (compactDetails) 5.dp else 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compactDetails) 8.dp else 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (compactDetails) 30.dp else 38.dp)
                            .clip(CircleShape)
                            .background(seedColor.copy(alpha = 0.24f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (logoRequest != null) {
                            AsyncImage(
                                model = logoRequest,
                                contentDescription = channel.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(4.dp)
                            )
                        } else {
                            Text(
                                text = CatalogData.initialsFor(channel.name),
                                color = Color.White,
                                fontSize = if (compactDetails) 10.sp else 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = channel.name,
                            color = if (isFocused) Color.White else CinemaText.copy(alpha = 0.88f),
                            fontSize = if (compactDetails) 13.sp else 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metaLine = buildAnnotatedString {
                            withStyle(SpanStyle(color = CinemaMuted)) {
                                append(effectiveCategory)
                            }
                            if (hasAudio) {
                                withStyle(SpanStyle(color = CinemaMuted)) { append(" · ") }
                                withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) {
                                    append("Audio")
                                }
                            }
                        }
                        Text(
                            text = metaLine,
                            fontSize = if (compactDetails) 11.sp else 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (epg != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = epg.now.title,
                            color = CinemaText.copy(alpha = if (isFocused) 0.92f else 0.72f),
                            fontSize = if (compactDetails) 11.sp else 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        if (!compactDetails) {
                            Text(
                                text = CatalogData.formatTimeRange(epg.now.startMs, epg.now.stopMs),
                                color = CinemaMuted,
                                fontSize = 11.sp
                            )
                        }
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
                                .background(if (hasAudio) accent else Color.White.copy(alpha = 0.45f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DualViewMiniSpinner(color: Color) {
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
    Canvas(modifier = Modifier.size(13.dp)) {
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
                text = "Dual-Screen Layout",
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Left / Right switches screen & audio · OK enlarges (zero buffer) · Hold OK full screen · Down menu",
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
                label = "Close",
                compact = true,
                onClick = onClose
            )
        }
    }
}
