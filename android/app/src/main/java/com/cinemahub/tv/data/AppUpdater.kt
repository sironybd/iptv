package com.cinemahub.tv.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val notes: String
)

object AppUpdater {
    private const val REPO_SLUG = "sironybd/iptv"
    private const val VERSION_JSON_URL =
        "https://github.com/$REPO_SLUG/releases/download/latest/version.json"
    private const val RELEASE_API_URL =
        "https://api.github.com/repos/$REPO_SLUG/releases/tags/latest"
    private const val FALLBACK_APK_URL =
        "https://github.com/$REPO_SLUG/releases/download/latest/IPTV-AndroidTV.apk"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun updatesDir(context: Context): File {
        val dir = File(context.cacheDir, "updates")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun cleanupOldApks(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, "updates")
            if (dir.exists()) {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && (file.name.endsWith(".apk") || file.name.endsWith(".part"))) {
                        file.delete()
                    }
                }
            }
        }
    }

    suspend fun checkForUpdate(): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val primary = fetchVersionJson()
            if (primary != null) return@runCatching primary

            val fromApi = fetchFromReleaseApi()
            if (fromApi != null) return@runCatching fromApi

            throw IllegalStateException(
                "Could not read release info from GitHub. Make sure the repository is public and a release has been built."
            )
        }
    }

    private fun fetchVersionJson(): AppUpdateInfo? {
        val req = Request.Builder()
            .url(VERSION_JSON_URL)
            .header("Accept", "application/json")
            .header("User-Agent", "IPTV-AndroidTV-Updater")
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string()?.trim().orEmpty()
                if (body.isEmpty()) return@runCatching null
                val json = JSONObject(body)
                val code = json.optInt("versionCode", 0)
                if (code <= 0) return@runCatching null
                AppUpdateInfo(
                    versionCode = code,
                    versionName = json.optString("versionName", "2.0.$code").ifBlank { "2.0.$code" },
                    apkUrl = json.optString("apkUrl", FALLBACK_APK_URL).ifBlank { FALLBACK_APK_URL },
                    apkSizeBytes = json.optLong("apkSizeBytes", 0L).coerceAtLeast(0L),
                    notes = json.optString("notes", "").trim()
                )
            }
        }.getOrNull()
    }

    private fun fetchFromReleaseApi(): AppUpdateInfo? {
        val req = Request.Builder()
            .url(RELEASE_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "IPTV-AndroidTV-Updater")
            .build()
        return client.newCall(req).execute().use { resp ->
            if (resp.code == 401 || resp.code == 403 || resp.code == 404) {
                throw IllegalStateException(
                    "GitHub release is not publicly reachable (HTTP ${resp.code}). Make sure github.com/$REPO_SLUG is public."
                )
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("GitHub returned HTTP ${resp.code} while checking updates.")
            }
            val bodyText = resp.body?.string()?.trim().orEmpty()
            if (bodyText.isEmpty()) return null
            val release = JSONObject(bodyText)
            val notes = release.optString("body", "")
            val codeMatch = Regex("""(?:build|code)\s*`?(\d+)`?""", RegexOption.IGNORE_CASE).find(notes)
            val verMatch = Regex("""version[:\s]+`?([0-9]+\.[0-9]+\.[0-9]+)`?""", RegexOption.IGNORE_CASE).find(notes)
            val code = codeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
            val verName = verMatch?.groupValues?.getOrNull(1) ?: "2.0.$code"

            var apkUrl = FALLBACK_APK_URL
            var apkSize = 0L
            val assets = release.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", FALLBACK_APK_URL).ifBlank { FALLBACK_APK_URL }
                        apkSize = asset.optLong("size", 0L).coerceAtLeast(0L)
                        break
                    }
                }
            }

            AppUpdateInfo(
                versionCode = code,
                versionName = verName,
                apkUrl = apkUrl,
                apkSizeBytes = apkSize,
                notes = "Ready to download from GitHub Releases."
            )
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            cleanupOldApks(context)
            val dir = updatesDir(context)
            val partFile = File(dir, "IPTV-update.apk.part")
            val finalFile = File(dir, "IPTV-update.apk")

            val req = Request.Builder()
                .url(info.apkUrl)
                .header("User-Agent", "IPTV-AndroidTV-Updater")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Download failed (HTTP ${resp.code}).")
                }
                val body = resp.body ?: throw IllegalStateException("Empty download response.")
                val totalBytes = if (body.contentLength() > 0L) body.contentLength() else info.apkSizeBytes
                var downloaded = 0L
                var lastReportAt = 0L

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportAt >= 120L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                lastReportAt = now
                                val cur = downloaded
                                withContext(Dispatchers.Main) {
                                    onProgress(cur, totalBytes)
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (!isValidApkZip(partFile)) {
                partFile.delete()
                throw IllegalStateException("Downloaded file is not a valid APK package.")
            }
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            finalFile
        }
    }

    private fun isValidApkZip(file: File): Boolean {
        if (!file.exists() || file.length() < 64L) return false
        return runCatching {
            file.inputStream().use { stream ->
                val b0 = stream.read()
                val b1 = stream.read()
                b0 == 0x50 && b1 == 0x4B // 'PK' ZIP header
            }
        }.getOrDefault(false)
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun openUnknownAppsSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val scoped = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(scoped)
            true
        }.getOrElse {
            val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> = runCatching {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            throw IllegalStateException("Update APK file was not found.")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun formatBytesMb(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }
}
