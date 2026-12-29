package com.morezageek.swiftsms.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.morezageek.swiftsms.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

class GitHubUpdateRepository(private val context: Context) {

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // Dedicated HTTP/1.1 client with manual redirect handling so GitHub headers are never leaked
    // onto redirected Azure Blob / CDN storage hosts (prevents HTTP 400 on mobile proxies/CDNs).
    private val downloadClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val releasesUrl: String
        get() = "https://api.github.com/repos/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases"

    suspend fun fetchAllReleases(): Result<List<GitHubReleaseInfo>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(releasesUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "SwiftSMS/${BuildConfig.VERSION_NAME}")
                .build()

            apiClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("GitHub API error: HTTP ${response.code}")
                    )
                }
                val raw = response.body?.string().orEmpty()
                val releases = parseReleasesJson(raw)
                Result.success(releases)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun checkLatestUpdate(): Result<GitHubReleaseInfo?> = withContext(Dispatchers.IO) {
        val releasesResult = fetchAllReleases()
        if (releasesResult.isFailure) {
            return@withContext Result.failure(releasesResult.exceptionOrNull()!!)
        }
        val releases = releasesResult.getOrDefault(emptyList())
        val latest = releases
            .filterNot { it.isPrerelease }
            .maxWithOrNull(compareBy { SemVerComparator.parse(it.tagName) })
            ?: releases.maxWithOrNull(compareBy { SemVerComparator.parse(it.tagName) })

        Result.success(latest)
    }

    suspend fun downloadApk(
        release: GitHubReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long, progress: Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val url = release.apkDownloadUrl
            ?: return@withContext Result.failure(IllegalStateException("No APK asset attached to ${release.tagName}"))

        val updatesDir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "updates").apply {
            if (!exists()) mkdirs()
        }
        updatesDir.listFiles()?.forEach { old ->
            if (old.name.endsWith(".apk")) runCatching { old.delete() }
        }

        val safeName = (release.apkFileName ?: "SwiftSMS-${release.tagName}.apk")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val targetFile = File(updatesDir, safeName)

        // Primary attempt: OkHttp HTTP/1.1 with clean cross-host redirect handling & no gzip
        val primaryResult = runCatching {
            downloadViaOkHttp(url, targetFile, release.apkSizeBytes, onProgress)
        }
        if (primaryResult.isSuccess && isValidApkFile(targetFile)) {
            return@withContext Result.success(targetFile)
        }

        // Fallback attempt: Android native HttpURLConnection preserving exact raw redirect URLs
        runCatching { targetFile.delete() }
        val fallbackResult = runCatching {
            downloadViaUrlConnection(url, targetFile, release.apkSizeBytes, onProgress)
        }
        if (fallbackResult.isSuccess && isValidApkFile(targetFile)) {
            return@withContext Result.success(targetFile)
        }

        runCatching { targetFile.delete() }
        val cause = fallbackResult.exceptionOrNull() ?: primaryResult.exceptionOrNull()
            ?: IllegalStateException("Unknown download error")
        Result.failure(cause)
    }

    private fun downloadViaOkHttp(
        startUrl: String,
        targetFile: File,
        expectedSize: Long,
        onProgress: (Long, Long, Float) -> Unit
    ) {
        var currentUrl = startUrl
        var redirects = 0

        while (redirects <= MAX_REDIRECTS) {
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
                .build()

            downloadClient.newCall(request).execute().use { response ->
                val code = response.code
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val location = response.header("Location")
                        ?: throw IllegalStateException("HTTP $code missing Location header")
                    currentUrl = resolveRedirectUrl(currentUrl, location)
                    redirects++
                    return@use
                }

                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP $code")
                }

                val body = response.body ?: throw IllegalStateException("Empty APK response")
                val totalBytes = body.contentLength().takeIf { it > 0 } ?: expectedSize
                streamToFile(body.byteStream(), targetFile, totalBytes, onProgress)
                return
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun downloadViaUrlConnection(
        startUrl: String,
        targetFile: File,
        expectedSize: Long,
        onProgress: (Long, Long, Float) -> Unit
    ) {
        var currentUrl = startUrl
        var redirects = 0

        while (redirects <= MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", BROWSER_USER_AGENT)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Encoding", "identity")
            }
            try {
                val code = conn.responseCode
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("HTTP $code missing Location header")
                    currentUrl = resolveRedirectUrl(currentUrl, location)
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code")
                }
                val totalBytes = conn.contentLengthLong.takeIf { it > 0 } ?: expectedSize
                conn.inputStream.use { input ->
                    streamToFile(input, targetFile, totalBytes, onProgress)
                }
                return
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun resolveRedirectUrl(baseUrl: String, location: String): String {
        return if (location.startsWith("http://", ignoreCase = true) ||
            location.startsWith("https://", ignoreCase = true)
        ) {
            location
        } else {
            URL(URL(baseUrl), location).toString()
        }
    }

    private fun streamToFile(
        input: InputStream,
        targetFile: File,
        totalBytes: Long,
        onProgress: (Long, Long, Float) -> Unit
    ) {
        FileOutputStream(targetFile).use { output ->
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            var lastEmitTime = 0L
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                output.write(buffer, 0, read)
                downloaded += read

                val now = System.currentTimeMillis()
                if (now - lastEmitTime >= 100L || downloaded == totalBytes) {
                    lastEmitTime = now
                    val progress = if (totalBytes > 0L) {
                        (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    onProgress(downloaded, totalBytes, progress)
                }
            }
            output.flush()
        }
    }

    private fun isValidApkFile(file: File): Boolean {
        if (!file.exists() || file.length() < 64 * 1024L) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                val read = fis.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() && // 'P'
                    header[1] == 0x4B.toByte() && // 'K'
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownSourcesSettingsIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createInstallApkIntent(apkFile: File): Intent {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    companion object {
        private const val MAX_REDIRECTS = 6
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        fun parseReleasesJson(rawJson: String): List<GitHubReleaseInfo> {
            val array = JSONArray(rawJson)
            val result = ArrayList<GitHubReleaseInfo>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                if (obj.optBoolean("draft", false)) continue

                val tagName = obj.optString("tag_name", "").trim()
                if (tagName.isBlank()) continue
                val title = obj.optString("name", tagName).ifBlank { tagName }
                val body = obj.optString("body", "").trim()
                val publishedAt = obj.optString("published_at", "")
                    .substringBefore("T")
                val htmlUrl = obj.optString("html_url", "")
                val isPrerelease = obj.optBoolean("prerelease", false)

                val assets = obj.optJSONArray("assets")
                var apkUrl: String? = null
                var apkName: String? = null
                var apkSize = 0L
                if (assets != null) {
                    for (j in 0 until assets.length()) {
                        val asset: JSONObject = assets.optJSONObject(j) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "").takeIf { it.isNotBlank() }
                            apkName = name
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }

                result.add(
                    GitHubReleaseInfo(
                        tagName = tagName,
                        title = title,
                        body = body,
                        publishedAt = publishedAt,
                        htmlUrl = htmlUrl,
                        apkDownloadUrl = apkUrl,
                        apkFileName = apkName,
                        apkSizeBytes = apkSize,
                        isPrerelease = isPrerelease,
                        isLocalFallback = false
                    )
                )
            }
            return result
        }
    }
}
