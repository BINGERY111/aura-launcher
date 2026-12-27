package com.auralauncher.ai.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.auralauncher.ai.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val title: String,
    val changelog: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val isNewer: Boolean
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val currentVersion: String) : UpdateUiState
    data class Available(val release: ReleaseInfo) : UpdateUiState
    data class Downloading(val release: ReleaseInfo, val progress: Float) : UpdateUiState
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

/**
 * Hardcoded official OTA updater bound to BINGERY111/aura-launcher.
 * Zero user configuration required; automatically checks on launch and pops up when a new release exists.
 */
class GitHubUpdater(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    suspend fun checkForUpdates(silent: Boolean = false): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        if (!silent) {
            _state.value = UpdateUiState.Checking
        }
        runCatching {
            val apiUrl = "https://api.github.com/repos/$OFFICIAL_REPO/releases/latest"
            val req = Request.Builder()
                .url(apiUrl)
                .addHeader("Accept", "application/vnd.github+json")
                .addHeader("User-Agent", "AuraLauncher/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(
                        when (resp.code) {
                            404 -> "暂未发现线上发布版本"
                            403 -> "更新服务繁忙，请稍后再试"
                            else -> "检查更新失败 (HTTP ${resp.code})"
                        }
                    )
                }

                val root = json.parseToJsonElement(body).jsonObject
                val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val title = root["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { tag }
                val changelog = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "包含流畅度与新功能优化" }
                val assets = root["assets"]?.jsonArray.orEmpty()

                val apkAsset = assets.map { it.jsonObject }.firstOrNull { asset ->
                    val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    name.endsWith(".apk", ignoreCase = true)
                } ?: throw IllegalStateException("版本 $tag 中未找到安装包附件")

                val rawUrl = apkAsset["browser_download_url"]?.jsonPrimitive?.contentOrNull
                    ?: throw IllegalStateException("安装包下载地址为空")
                val fileName = apkAsset["name"]?.jsonPrimitive?.contentOrNull ?: "aura-launcher-$tag.apk"
                val size = apkAsset["size"]?.jsonPrimitive?.longOrNull ?: 0L

                val currentVer = BuildConfig.VERSION_NAME.substringBefore("-")
                val newer = compareSemVer(tag, currentVer) > 0

                val info = ReleaseInfo(
                    tagName = tag,
                    title = title,
                    changelog = changelog,
                    apkDownloadUrl = rawUrl,
                    apkFileName = fileName,
                    apkSizeBytes = size,
                    isNewer = newer
                )
                _state.value = when {
                    newer -> UpdateUiState.Available(info)
                    !silent -> UpdateUiState.UpToDate(currentVer)
                    else -> _state.value
                }
                info
            }
        }.onFailure { e ->
            if (!silent) {
                _state.value = UpdateUiState.Error(e.message ?: "检查更新失败")
            }
        }
    }

    suspend fun downloadAndInstall(release: ReleaseInfo): Result<File> = withContext(Dispatchers.IO) {
        _state.value = UpdateUiState.Downloading(release, 0f)
        val candidateUrls = listOf(
            "$MIRROR_PREFIX${release.apkDownloadUrl}",
            release.apkDownloadUrl
        )
        var lastError: Throwable? = null
        for (url in candidateUrls) {
            val attempt = runCatching { downloadSingle(url, release) }
            if (attempt.isSuccess) {
                val apkFile = attempt.getOrThrow()
                _state.value = UpdateUiState.ReadyToInstall(release, apkFile)
                launchApkInstaller(apkFile)
                return@withContext Result.success(apkFile)
            } else {
                lastError = attempt.exceptionOrNull()
            }
        }
        val err = lastError ?: IllegalStateException("下载安装包失败")
        _state.value = UpdateUiState.Error("下载失败：${err.message}")
        Result.failure(err)
    }

    private fun downloadSingle(targetUrl: String, release: ReleaseInfo): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val outFile = File(dir, release.apkFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
        if (outFile.exists()) outFile.delete()

        val req = Request.Builder()
            .url(targetUrl)
            .addHeader("User-Agent", "AuraLauncher/${BuildConfig.VERSION_NAME}")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val body = resp.body ?: throw IllegalStateException("空响应体")
            val total = body.contentLength().takeIf { it > 0 } ?: release.apkSizeBytes
            var downloaded = 0L

            body.byteStream().use { input ->
                FileOutputStream(outFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            val pct = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            _state.value = UpdateUiState.Downloading(release, pct)
                        }
                    }
                }
            }
        }
        require(outFile.length() > 300_000L) { "安装包体积校验失败" }
        return outFile
    }

    fun launchApkInstaller(apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(permIntent) }
            return false
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    companion object {
        const val OFFICIAL_REPO = "BINGERY111/aura-launcher"
        const val MIRROR_PREFIX = "https://ghfast.top/"

        fun compareSemVer(remoteTag: String, localVersion: String): Int {
            val rParts = remoteTag.trim().removePrefix("v").removePrefix("V")
                .substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
            val lParts = localVersion.trim().removePrefix("v").removePrefix("V")
                .substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(rParts.size, lParts.size)
            for (i in 0 until maxLen) {
                val r = rParts.getOrElse(i) { 0 }
                val l = lParts.getOrElse(i) { 0 }
                if (r != l) return r.compareTo(l)
            }
            return 0
        }
    }
}
