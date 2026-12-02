package com.example.data

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val releasePageUrl: String
)

class AppUpdateChecker {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun checkLatestRelease(
        owner: String = GITHUB_OWNER,
        repo: String = GITHUB_REPO
    ): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://api.github.com/repos/$owner/$repo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "StreamTube-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@withContext Result.success(null)
                }
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${response.code}"))
                }

                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext Result.success(null)

                val json = JSONObject(body)
                val tagName = json.optString("tag_name")
                val releaseName = json.optString("name").ifBlank { tagName }
                val releaseNotes = json.optString("body").ifBlank { "Versi terbaru StreamTube tersedia di GitHub." }
                val htmlUrl = json.optString("html_url")

                val remoteVersionCode = parseVersionCode(tagName)
                if (remoteVersionCode <= BuildConfig.VERSION_CODE) {
                    return@withContext Result.success(null)
                }

                var apkUrl = ""
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url")
                            break
                        }
                    }
                }

                Result.success(
                    AppUpdateInfo(
                        versionCode = remoteVersionCode,
                        versionName = releaseName,
                        releaseNotes = releaseNotes,
                        downloadUrl = apkUrl.ifBlank { htmlUrl },
                        releasePageUrl = htmlUrl
                    )
                )
            }
        } catch (e: Exception) {
            Log.e("AppUpdateChecker", "Update check failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun parseVersionCode(tag: String): Int {
        val cleaned = tag.trim().removePrefix("v")
        val lastSegment = cleaned.substringAfterLast('.', "")
        return lastSegment.toIntOrNull() ?: 0
    }

    companion object {
        const val GITHUB_OWNER = "achmadriandi"
        const val GITHUB_REPO = "Streamtube"
    }
}
