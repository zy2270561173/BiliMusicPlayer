package com.bilimusic.player.net

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class GitHubRelease(
    val version: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String,
)

/** 读取 GitHub Releases 最新版本（公开仓库，无需鉴权） */
object UpdateChecker {

    private const val API_PATH =
        "https://api.github.com/repos/zy2270561173/BiliMusicPlayer/releases/latest"

    private const val PROXY_PREFIX = "https://gh-proxy.com/"

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun latest(useProxy: Boolean = false): GitHubRelease? = withContext(Dispatchers.IO) {
        runCatching {
            val url = if (useProxy) "$PROXY_PREFIX$API_PATH" else API_PATH
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "BiliMusicPlayer")
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val raw = response.body?.string() ?: return@use null
                val json = JsonParser.parseString(raw).asJsonObject
                val tag = json.get("tag_name")?.takeIf { it.isJsonPrimitive }?.asString
                    ?.removePrefix("v") ?: return@use null
                val notes = json.get("body")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                val page = json.get("html_url")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                val apk = json.getAsJsonArray("assets")
                    ?.firstOrNull {
                        it.isJsonObject && it.asJsonObject.get("name")?.asString?.endsWith(".apk") == true
                    }
                    ?.asJsonObject
                    ?.get("browser_download_url")
                    ?.takeIf { it.isJsonPrimitive }
                    ?.asString
                    .orEmpty()
                GitHubRelease(tag, notes, page, apk)
            }
        }.getOrNull()
    }
}
