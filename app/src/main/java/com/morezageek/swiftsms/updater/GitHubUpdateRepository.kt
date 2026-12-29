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
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class GitHubUpdateRepository(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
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

            client.newCall(request).execute().use { response ->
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

        try {
            val updatesDir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "updates").apply {
                if (!exists()) mkdirs()
            }
            // Clean previous downloaded APKs to keep storage clean
            updatesDir.listFiles()?.forEach { old ->
                if (old.name.endsWith(".apk")) runCatching { old.delete() }
            }

            val safeName = (release.apkFileName ?: "SwiftSMS-${release.tagName}.apk")
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val targetFile = File(updatesDir, safeName)

            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "SwiftSMS/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Download failed: HTTP ${response.code}")
                    )
                }
                val body = response.body
                    ?: return@withContext Result.failure(IllegalStateException("Empty APK response"))
                val totalBytes = body.contentLength().takeIf { it > 0 } ?: release.apkSizeBytes

                body.byteStream().use { input ->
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
            }
            Result.success(targetFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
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
