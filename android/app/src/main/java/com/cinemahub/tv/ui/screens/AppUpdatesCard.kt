package com.cinemahub.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.cinemahub.tv.BuildConfig
import com.cinemahub.tv.data.AppUpdateInfo
import com.cinemahub.tv.data.AppUpdater
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaSurface
import com.cinemahub.tv.ui.theme.CinemaText
import kotlinx.coroutines.launch
import java.io.File

private enum class UpdateUiState {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    NEEDS_PERMISSION,
    READY_TO_INSTALL,
    ERROR
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppUpdatesCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var uiState by remember { mutableStateOf(UpdateUiState.IDLE) }
    var availableInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(0L) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun triggerCheck() {
        uiState = UpdateUiState.CHECKING
        errorMessage = null
        statusMessage = "Checking GitHub Releases for a newer IPTV build…"
        scope.launch {
            val res = AppUpdater.checkForUpdate()
            res.onSuccess { info ->
                availableInfo = info
                if (info.versionCode > BuildConfig.VERSION_CODE) {
                    uiState = UpdateUiState.UPDATE_AVAILABLE
                    val sizeText = if (info.apkSizeBytes > 0L) " (${AppUpdater.formatBytesMb(info.apkSizeBytes)})" else ""
                    statusMessage = "New version v${info.versionName} (build ${info.versionCode}) is ready$sizeText."
                } else {
                    uiState = UpdateUiState.UP_TO_DATE
                    statusMessage = "You already have the latest version (v${BuildConfig.VERSION_NAME}, build ${BuildConfig.VERSION_CODE})."
                }
            }.onFailure { err ->
                uiState = UpdateUiState.ERROR
                statusMessage = null
                errorMessage = err.message ?: "Could not check for updates."
            }
        }
    }

    fun tryLaunchInstall(apkFile: File) {
        if (!AppUpdater.canInstallPackages(context)) {
            uiState = UpdateUiState.NEEDS_PERMISSION
            errorMessage = null
            statusMessage = "Please enable \"Install unknown apps\" for IPTV, then press Install Update."
            return
        }
        val res = AppUpdater.launchApkInstaller(context, apkFile)
        res.onSuccess {
            uiState = UpdateUiState.READY_TO_INSTALL
            errorMessage = null
            statusMessage = "Installer opened. Press Update on the TV prompt to finish."
        }.onFailure { err ->
            uiState = UpdateUiState.ERROR
            statusMessage = null
            errorMessage = err.message ?: "Could not open the Android TV installer."
        }
    }

    fun triggerDownloadAndInstall() {
        val info = availableInfo ?: return
        uiState = UpdateUiState.DOWNLOADING
        downloadedBytes = 0L
        totalBytes = info.apkSizeBytes
        errorMessage = null
        statusMessage = "Downloading v${info.versionName}…"
        scope.launch {
            val res = AppUpdater.downloadUpdateApk(context, info) { done, total ->
                downloadedBytes = done
                totalBytes = total
            }
            res.onSuccess { apkFile ->
                downloadedApk = apkFile
                tryLaunchInstall(apkFile)
            }.onFailure { err ->
                uiState = UpdateUiState.ERROR
                statusMessage = null
                errorMessage = err.message ?: "Download failed."
            }
        }
    }

    val badgeText = when (uiState) {
        UpdateUiState.UP_TO_DATE -> "UP TO DATE"
        UpdateUiState.UPDATE_AVAILABLE -> "UPDATE"
        UpdateUiState.DOWNLOADING -> "DOWNLOADING"
        UpdateUiState.READY_TO_INSTALL -> "READY"
        UpdateUiState.NEEDS_PERMISSION -> "PERMISSION"
        UpdateUiState.ERROR -> "ERROR"
        else -> "v${BuildConfig.VERSION_NAME}"
    }
    val badgeBg = when (uiState) {
        UpdateUiState.UP_TO_DATE, UpdateUiState.READY_TO_INSTALL -> Color(0xFF15803D)
        UpdateUiState.UPDATE_AVAILABLE, UpdateUiState.DOWNLOADING -> Color(0xFF2563EB)
        UpdateUiState.NEEDS_PERMISSION -> Color(0xFFB45309)
        UpdateUiState.ERROR -> Color(0xFFDC2626)
        else -> Color(0xFF272732)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CinemaSurface)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "App Updates",
                    color = CinemaText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Installed: IPTV v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) · Updates install right over this app without losing data.",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(badgeBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = badgeText,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        val info = availableInfo
        if (uiState == UpdateUiState.UPDATE_AVAILABLE && info != null && info.notes.isNotBlank()) {
            Text(
                text = info.notes,
                color = Color(0xFFBAE6FD),
                fontSize = 11.5.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (uiState == UpdateUiState.DOWNLOADING) {
            val fraction = if (totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0.08f
            }
            val pct = if (totalBytes > 0L) "${(fraction * 100).toInt()}%" else "…"
            val progressLabel = if (totalBytes > 0L) {
                "${AppUpdater.formatBytesMb(downloadedBytes)} / ${AppUpdater.formatBytesMb(totalBytes)} ($pct)"
            } else {
                "${AppUpdater.formatBytesMb(downloadedBytes)} downloaded"
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(CinemaRed)
                    )
                }
                Text(
                    text = progressLabel,
                    color = CinemaMuted,
                    fontSize = 11.5.sp
                )
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (uiState) {
                UpdateUiState.CHECKING -> {
                    TvActionButton(
                        label = "Checking…",
                        compact = true,
                        onClick = {}
                    )
                }
                UpdateUiState.DOWNLOADING -> {
                    TvActionButton(
                        label = "Downloading…",
                        compact = true,
                        onClick = {}
                    )
                }
                UpdateUiState.UPDATE_AVAILABLE -> {
                    TvActionButton(
                        label = "Download & Install",
                        primary = true,
                        compact = true,
                        onClick = { triggerDownloadAndInstall() }
                    )
                    TvActionButton(
                        label = "Check Again",
                        compact = true,
                        onClick = { triggerCheck() }
                    )
                }
                UpdateUiState.NEEDS_PERMISSION -> {
                    TvActionButton(
                        label = "Open Permission",
                        primary = true,
                        compact = true,
                        onClick = { AppUpdater.openUnknownAppsSettings(context) }
                    )
                    val apk = downloadedApk
                    if (apk != null) {
                        TvActionButton(
                            label = "Install Update",
                            compact = true,
                            onClick = { tryLaunchInstall(apk) }
                        )
                    }
                }
                UpdateUiState.READY_TO_INSTALL -> {
                    val apk = downloadedApk
                    if (apk != null) {
                        TvActionButton(
                            label = "Install Update",
                            primary = true,
                            compact = true,
                            onClick = { tryLaunchInstall(apk) }
                        )
                    }
                    TvActionButton(
                        label = "Check Again",
                        compact = true,
                        onClick = { triggerCheck() }
                    )
                }
                else -> {
                    TvActionButton(
                        label = if (uiState == UpdateUiState.ERROR) "Try Again" else "Check for Update",
                        primary = true,
                        compact = true,
                        onClick = { triggerCheck() }
                    )
                }
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            Text(
                text = statusMessage!!,
                color = if (uiState == UpdateUiState.NEEDS_PERMISSION) Color(0xFFFDE68A) else Color(0xFF4ADE80),
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage!!,
                color = Color(0xFFFCA5A5),
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
