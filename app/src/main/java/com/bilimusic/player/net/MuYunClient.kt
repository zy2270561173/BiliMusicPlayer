package com.bilimusic.player.net

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.bilimusic.player.model.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class MuYunSong(
    val mid: String,
    val name: String,
    val artists: String,
    val cover: String,
    val durationSec: Int,
)

/**
 * 方块电台（music.muysky.cn）音乐接口。
 * 只使用免鉴权的 /api 接口；所有请求串行 + 最小间隔，避免一次性打太多被封 IP。
 */
class MuYunClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val gate = Mutex()
    private var lastRequestAt: Long = 0L

    private suspend fun throttle() {
        gate.withLock {
            val wait = MIN_INTERVAL_MS - (System.currentTimeMillis() - lastRequestAt)
            if (wait > 0) delay(wait)
            lastRequestAt = System.currentTimeMillis()
        }
    }

    private suspend fun getJson(url: String): JsonObject? = withContext(Dispatchers.IO) {
        throttle()
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", BiliClient.UA)
                .header("Accept", "application/json")
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val text = response.body?.string().orEmpty()
                if (text.isBlank()) null else JsonParser.parseString(text).asJsonObject
            }
        }.getOrNull()
    }

    private suspend fun postJson(url: String, body: String): JsonObject? = withContext(Dispatchers.IO) {
        throttle()
        val contentType = "application/json; charset=utf-8".toMediaType()
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", BiliClient.UA)
                .header("Accept", "application/json")
                .post(body.toRequestBody(contentType))
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val text = response.body?.string().orEmpty()
                if (text.isBlank()) null else JsonParser.parseString(text).asJsonObject
            }
        }.getOrNull()
    }

    suspend fun search(keyword: String, num: Int = 5): List<MuYunSong> {
        if (keyword.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val json = getJson("$BASE/api/search?keyword=$encoded&num=${num.coerceIn(1, 20)}")
            ?: return emptyList()
        val data = json.get("data") ?: return emptyList()
        return parseSongs(data)
    }

    /** 批量取详情，返回 mid -> 封面 */
    suspend fun batchDetail(mids: List<String>): Map<String, String> {
        if (mids.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, String>()
        val gson = Gson()
        mids.chunked(BATCH_SIZE).forEach { chunk ->
            val body = """{"mids":${gson.toJson(chunk)}}"""
            val json = postJson("$BASE/api/songs/detail", body) ?: return@forEach
            val data = json.get("data") ?: return@forEach
            val songs = parseSongs(data)
            songs.forEach { song ->
                if (song.cover.isNotBlank()) result[song.mid] = song.cover
            }
            // data 也可能直接是 数组/对象 的 map 形式，做一次兜底
            if (result.isEmpty() && data.isJsonObject) {
                data.asJsonObject.entrySet().forEach { (key, value) ->
                    val cover = extractCover(value)
                    if (cover.isNotBlank()) result[key] = cover
                }
            }
        }
        return result
    }

    // ------------------------------------------------------------ 歌词

    suspend fun lyric(mid: String): List<LyricLine> {
        if (mid.isBlank()) return emptyList()
        val json = getJson("$BASE/api/songs/$mid/lyric?trans=false&roma=false") ?: return emptyList()
        val data = json.get("data") ?: return emptyList()
        if (!data.isJsonObject) return emptyList()
        val lines = data.asJsonObject.get("lines")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return emptyList()
        return lines.mapNotNull { element ->
            runCatching {
                val o = element.asJsonObject
                val time = o.get("time")?.asDouble ?: return@runCatching null
                val text = firstString(o, "text")
                if (text.isBlank()) null else LyricLine((time * 1000).toLong(), text)
            }.getOrNull()
        }.sortedBy { it.timeMs }
    }

    /** 按歌名 + 歌手匹配，命中后取歌词 */
    suspend fun findLyric(title: String, artist: String): List<LyricLine> {
        val candidates = titleCandidates(title)
        if (candidates.isEmpty()) return emptyList()
        val songs = search(candidates.first(), 8)
        if (songs.isEmpty()) return emptyList()
        val match = songs.firstOrNull { song ->
            candidates.any { sameTitle(song.name, it) } && artistMatch(song.artists, artist)
        } ?: songs.firstOrNull { song ->
            candidates.any { sameTitle(song.name, it) }
        } ?: return emptyList()
        return lyric(match.mid)
    }

    /** 供封面补全复用：候选歌名 / 搜索关键词 / 是否匹配 */
    fun searchKeyword(title: String): String = titleCandidates(title).firstOrNull() ?: title

    fun matchesTitle(songName: String, title: String): Boolean =
        titleCandidates(title).any { sameTitle(songName, it) }

    /**
     * B 站标题常带序号 / 歌手 / 方括号标签，拆出多个候选歌名。
     * 例：「1.自由的你 - G.E.M.邓紫棋」→ 自由的你
     *     「20世纪美国乡村经典民谣《阳光彩虹小白马》」→ 阳光彩虹小白马
     */
    private fun titleCandidates(title: String): List<String> {
        val strippedNumber = title.replace(Regex("^\\s*\\d+[.、\\s]+"), "").trim()
        val beforeTag = strippedNumber.substringBefore("【").trim()
            .replace(Regex("[“”\"'「」]"), "")
        val beforeDashRaw = beforeTag
            .split(Regex("\\s*[-–—－_|｜]\\s*"))
            .firstOrNull()
            ?.trim()
            .orEmpty()
        val hasCjk = beforeDashRaw.any { it.code in 0x4E00..0x9FFF }
        val beforeDash = if (hasCjk) beforeDashRaw.replace(Regex("\\s+"), "") else beforeDashRaw
        val bracketed = Regex("[《「【（(]([^》」】）)]{2,40})[》」】）)]")
            .findAll(title)
            .map { it.groupValues[1].trim() }
            .filter { it.length >= 2 && it.lowercase() !in BLOCKED_TAGS }
            .toList()
        return (bracketed + listOf(beforeDash, beforeDashRaw, beforeTag, strippedNumber, title))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
    }

    private val BLOCKED_TAGS = setOf("mv", "官方mv", "4k", "8k", "1080p", "720p", "无损", "hi-res", "flac")

    private fun cleanKeyword(title: String): String = title
        .replace(Regex("[【\\[（(][^】\\]）)]*[】\\]）)]"), " ")
        .replace(
            Regex("(?i)\\b(mv|4k|8k|1080p|720p|hi[- ]?res|flac|无损|完整版|合集|现场|live)\\b"),
            " "
        )
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun normalize(text: String): String = text
        .lowercase()
        .replace(Regex("[\\s\\p{Punct}，。！？、：；“”‘’（）【】《》·—…]"), "")

    private fun sameTitle(a: String, b: String): Boolean {
        val na = normalize(a)
        val nb = normalize(b)
        if (na.length < 2 || nb.length < 2) return false
        if (na == nb) return true
        val shorter = if (na.length <= nb.length) na else nb
        val longer = if (na.length <= nb.length) nb else na
        return longer.contains(shorter) && shorter.length.toDouble() / longer.length >= 0.6
    }

    private fun artistMatch(a: String, b: String): Boolean {
        val na = normalize(a)
        val nb = normalize(b)
        if (na.isBlank() || nb.isBlank()) return true
        return na.contains(nb) || nb.contains(na)
    }

    // ------------------------------------------------------------ 解析

    private fun parseSongs(element: JsonElement): List<MuYunSong> {
        val array = when {
            element.isJsonArray -> element.asJsonArray
            element.isJsonObject -> {
                val obj = element.asJsonObject
                listOf("list", "songs", "result", "items", "data")
                    .firstNotNullOfOrNull { key ->
                        obj.get(key)?.takeIf { it.isJsonArray }?.asJsonArray
                    }
            }
            else -> null
        }
        if (array != null) {
            return array.mapNotNull { parseSong(it) }
        }
        return listOfNotNull(parseSong(element))
    }

    private fun parseSong(element: JsonElement): MuYunSong? {
        if (!element.isJsonObject) return null
        val o = element.asJsonObject
        val mid = firstString(o, "mid", "id", "songId", "song_id", "songMid")
        if (mid.isBlank()) return null
        val name = firstString(o, "name", "title", "songName", "song_name")
        val cover = extractCover(o)
        val artists = when {
            o.get("singers")?.isJsonArray == true ->
                o.getAsJsonArray("singers").joinToString(" / ") { item ->
                    if (item.isJsonObject) firstString(item.asJsonObject, "name")
                    else runCatching { item.asString }.getOrDefault("")
                }.trim().trim('/').trim()

            o.get("artists")?.isJsonArray == true ->
                o.getAsJsonArray("artists").joinToString(" / ") { item ->
                    if (item.isJsonObject) firstString(item.asJsonObject, "name") else item.asString
                }

            o.get("ar")?.isJsonArray == true ->
                o.getAsJsonArray("ar").joinToString(" / ") { item ->
                    if (item.isJsonObject) firstString(item.asJsonObject, "name") else item.asString
                }

            else -> firstString(o, "singerText", "artist", "singer", "artists", "author")
        }
        val duration = when {
            o.get("interval")?.isJsonPrimitive == true ->
                runCatching { o.get("interval").asInt }.getOrDefault(0)

            o.get("duration")?.isJsonPrimitive == true ->
                runCatching { o.get("duration").asInt }.getOrDefault(0)

            else -> 0
        }
        return MuYunSong(
            mid = mid,
            name = name,
            artists = artists,
            cover = cover,
            durationSec = duration
        )
    }

    private fun extractCover(element: JsonElement): String {
        if (element.isJsonPrimitive) {
            val text = runCatching { element.asString }.getOrDefault("")
            return if (text.startsWith("http")) text else ""
        }
        if (!element.isJsonObject) return ""
        val o = element.asJsonObject
        val direct = firstString(
            o,
            "cover", "coverUrl", "cover_url", "pic", "picUrl", "albumPic", "album_pic", "img", "image"
        )
        if (direct.startsWith("http")) return direct
        val album = o.get("album")
        if (album != null && album.isJsonObject) {
            val nested = firstString(album.asJsonObject, "pic", "cover", "picUrl", "coverUrl")
            if (nested.startsWith("http")) return nested
        }
        return ""
    }

    private fun firstString(o: JsonObject, vararg keys: String): String {
        keys.forEach { key ->
            val value = o.get(key) ?: return@forEach
            if (value.isJsonNull) return@forEach
            if (value.isJsonPrimitive) {
                val text = runCatching { value.asString }.getOrDefault("")
                if (text.isNotBlank()) return text
            }
        }
        return ""
    }

    companion object {
        private const val BASE = "https://music.muysky.cn"
        private const val MIN_INTERVAL_MS = 800L
        private const val BATCH_SIZE = 20
    }
}
