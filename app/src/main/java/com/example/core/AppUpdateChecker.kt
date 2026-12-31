package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AppReleaseInfo(
    val commitSha: String,
    val title: String,
    val notes: String,
    val downloadUrl: String,
    val releasePageUrl: String,
    val hasUpdate: Boolean
)

object AppUpdateChecker {
    private const val TAG = "AppUpdateChecker"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/ngkhanh293/lingodeck/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/ngkhanh293/lingodeck/releases/latest"
    private val COMMIT_SHA_REGEX = Regex("\\b([0-9a-f]{7,40})\\b", RegexOption.IGNORE_CASE)

    fun currentBuildCommit(): String = BuildConfig.BUILD_COMMIT.ifBlank { "local" }

    suspend fun checkLatestRelease(): Result<AppReleaseInfo> = withContext(Dispatchers.IO) {
        val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 6_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "LingoDeck-Android")
        }
        try {
            val code = conn.responseCode
            if (code != 200) {
                return@withContext Result.failure(
                    IllegalStateException("Không kiểm tra được bản mới (HTTP $code).")
                )
            }
            val raw = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(raw)
            val title = json.optString("name").trim().ifBlank { "LingoDeck (latest)" }
            val body = json.optString("body").trim()
            val htmlUrl = json.optString("html_url").trim().ifBlank { RELEASES_PAGE_URL }

            var apkUrl = ""
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (url.isNotBlank() && name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = url
                        break
                    }
                }
            }

            val remoteCommit = COMMIT_SHA_REGEX.find(title)?.groupValues?.getOrNull(1)
                ?: COMMIT_SHA_REGEX.find(body)?.groupValues?.getOrNull(1)
                ?: ""

            val localCommit = currentBuildCommit()
            val hasUpdate = remoteCommit.isNotBlank() &&
                !localCommit.equals("local", ignoreCase = true) &&
                !remoteCommit.startsWith(localCommit, ignoreCase = true) &&
                !localCommit.startsWith(remoteCommit, ignoreCase = true)

            Result.success(
                AppReleaseInfo(
                    commitSha = remoteCommit.take(7),
                    title = title,
                    notes = body,
                    downloadUrl = apkUrl.ifBlank { htmlUrl },
                    releasePageUrl = htmlUrl,
                    hasUpdate = hasUpdate
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to check GitHub release", e)
            Result.failure(e)
        } finally {
            conn.disconnect()
        }
    }

    fun openDownloadUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
