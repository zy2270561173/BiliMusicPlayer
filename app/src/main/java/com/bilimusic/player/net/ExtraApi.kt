package com.bilimusic.player.net

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** Bing 每日图 / alcy 随机二次元壁纸 / 一言 */
object ExtraApi {

    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun get(url: String): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BiliClient.UA)
            .header("Referer", "https://www.bilibili.com/")
            .build()
        http.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.string() else null
        }
    }.getOrNull()

    suspend fun bingImageUrl(): String? = withContext(Dispatchers.IO) {
        val raw = get("https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=1&mkt=zh-CN")
            ?: return@withContext null
        runCatching {
            val json = JsonParser.parseString(raw).asJsonObject
            val first = json.getAsJsonArray("images")?.firstOrNull()?.asJsonObject
                ?: return@runCatching null
            val path = first.get("url")?.asString ?: return@runCatching null
            if (path.startsWith("http")) path else "https://www.bing.com$path"
        }.getOrNull()
    }

    suspend fun alcyImageUrl(count: Int = 1): String? = withContext(Dispatchers.IO) {
        val raw = get("https://t.alcy.cc/json?mp=${count.coerceIn(1, 10)}") ?: return@withContext null
        runCatching {
            val json = JsonParser.parseString(raw).asJsonObject
            val fromLinks = json.getAsJsonArray("links")?.firstOrNull()?.asString
            if (!fromLinks.isNullOrBlank()) return@runCatching fromLinks
            val data = json.get("data") ?: return@runCatching null
            when {
                data.isJsonPrimitive -> data.asString.takeIf { it.startsWith("http") }
                data.isJsonArray -> data.asJsonArray.firstOrNull()?.let { linkOf(it) }
                data.isJsonObject -> linkOf(data)
                else -> null
            }
        }.getOrNull().also {
            if (it == null) com.bilimusic.player.util.Diag.log("alcy parse failed raw=${raw.take(200)}")
        }
    }

    private fun linkOf(element: com.google.gson.JsonElement): String? {
        if (element.isJsonPrimitive) {
            val text = runCatching { element.asString }.getOrDefault("")
            return text.takeIf { it.startsWith("http") }
        }
        if (!element.isJsonObject) return null
        val obj = element.asJsonObject
        listOf("link", "url", "src").forEach { key ->
            val value = obj.get(key)?.takeIf { it.isJsonPrimitive }?.asString
            if (!value.isNullOrBlank() && value.startsWith("http")) return value
        }
        return null
    }

    suspend fun hitokoto(): Pair<String, String>? = withContext(Dispatchers.IO) {
        val urls = listOf(
            "https://international.v1.hitokoto.cn/?encode=json&charset=utf-8",
            "https://v1.hitokoto.cn/?encode=json&charset=utf-8"
        )
        for (url in urls) {
            val raw = get(url) ?: continue
            val json = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull() ?: continue
            val text = json.get("hitokoto")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
            val from = json.get("from")?.takeIf { it.isJsonPrimitive }?.asString ?: ""
            if (text.isNotBlank()) return@withContext text to from
        }
        null
    }

    suspend fun download(url: String, dest: File): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            dest.parentFile?.mkdirs()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", BiliClient.UA)
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val body = response.body ?: return@use false
                dest.outputStream().use { out -> body.byteStream().copyTo(out) }
                dest.length() > 1024
            }
        }.getOrDefault(false)
    }
}
