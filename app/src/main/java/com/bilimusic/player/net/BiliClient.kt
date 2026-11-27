package com.bilimusic.player.net

import com.bilimusic.player.data.Settings
import com.bilimusic.player.model.AudioStream
import com.bilimusic.player.model.LyricLine
import com.bilimusic.player.model.PlayStreams
import com.bilimusic.player.model.QrLogin
import com.bilimusic.player.model.QrStatus
import com.bilimusic.player.model.Track
import com.bilimusic.player.model.UserProfile
import com.bilimusic.player.model.VideoStream
import com.bilimusic.player.util.Diag
import com.bilimusic.player.util.durationOf
import com.bilimusic.player.util.fixUrl
import com.bilimusic.player.util.intOrZero
import com.bilimusic.player.util.longOrZero
import com.bilimusic.player.util.objOrNull
import com.bilimusic.player.util.strOrEmpty
import com.bilimusic.player.util.stripTags
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ApiException(val code: Int, message: String) : IOException(message)

/**
 * B 站 Web 接口客户端。所有请求都会带上 UA / Referer / 用户 Cookie。
 */
class BiliClient(private val settings: Settings) {

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val builder = chain.request().newBuilder()
                .header("User-Agent", UA)
                .header("Referer", REFERER)
                .header("Accept", "application/json, text/plain, */*")
            val cookie = buildString {
                append(settings.cookie)
                if (buvid.isNotBlank() && !contains("buvid3")) {
                    if (isNotBlank()) append("; ")
                    append(buvid)
                }
            }
            if (cookie.isNotBlank()) builder.header("Cookie", cookie)
            chain.proceed(builder.build())
        }
        .build()

    @Volatile private var imgKey: String = ""
    @Volatile private var subKey: String = ""
    @Volatile private var keyTime: Long = 0L
    @Volatile private var buvid: String = ""

    // ---------------------------------------------------------------- 基础请求

    private suspend fun rawGet(url: String): String = rawGetWithHeaders(url).first

    private suspend fun rawGetWithHeaders(url: String): Pair<String, List<String>> =
        suspendCancellableCoroutine { cont ->
            val request = Request.Builder().url(url).get().build()
            val call: Call = http.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { r ->
                        val body = r.body?.string().orEmpty()
                        val setCookies = r.headers.values("Set-Cookie")
                        if (!r.isSuccessful) {
                            if (cont.isActive) {
                                cont.resumeWithException(IOException("HTTP ${r.code}"))
                            }
                            return
                        }
                        if (cont.isActive) cont.resume(body to setCookies)
                    }
                }
            })
        }

    suspend fun getJson(url: String): JsonObject {
        val text = rawGet(url)
        return JsonParser.parseString(text).asJsonObject
    }

    private fun checkCode(json: JsonObject) {
        val code = json.intOrZero("code")
        if (code != 0) throw ApiException(code, json.strOrEmpty("message"))
    }

    private suspend fun ensureKeys() {
        if (imgKey.isNotBlank() && System.currentTimeMillis() - keyTime < 3_600_000L) return
        val nav = getJson("$API/x/web-interface/nav")
        val wbi = nav.objOrNull("data")?.objOrNull("wbi_img")
            ?: throw IOException("无法获取 WBI 密钥，请检查网络")
        imgKey = keyOf(wbi.strOrEmpty("img_url"))
        subKey = keyOf(wbi.strOrEmpty("sub_url"))
        keyTime = System.currentTimeMillis()
    }

    private fun keyOf(url: String): String =
        url.substringAfterLast('/').substringBeforeLast('.')

    private suspend fun signed(path: String, params: Map<String, String>): JsonObject {
        ensureKeys()
        val query = Wbi.sign(params, imgKey, subKey)
        val json = getJson("$API$path?$query")
        if (json.intOrZero("code") == -403) {
            // 风控会返回 -403，刷新一次密钥重试
            imgKey = ""
            ensureKeys()
            return getJson("$API$path?" + Wbi.sign(params, imgKey, subKey))
        }
        return json
    }

    private fun Map<String, String>.toQuery(): String = entries.joinToString("&") { (k, v) ->
        URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
    }

    // ---------------------------------------------------------------- 视频信息

    suspend fun view(bvid: String): Track {
        val json = getJson("$API/x/web-interface/view?bvid=$bvid")
        checkCode(json)
        val data = json.objOrNull("data") ?: throw ApiException(-404, "视频不存在")
        return parseVideo(data)
    }

    /** 多 P 视频展开为多条曲目（每 P 一条），单 P 返回一条 */
    suspend fun viewPages(bvid: String): List<Track> {
        val json = getJson("$API/x/web-interface/view?bvid=$bvid")
        checkCode(json)
        val data = json.objOrNull("data") ?: throw ApiException(-404, "视频不存在")
        val base = parseVideo(data)
        val pages = data.get("pages")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return listOf(base)
        if (pages.size() <= 1) return listOf(base.copy(pageCount = 1))
        return pages.mapNotNull { el ->
            runCatching {
                val p = el.asJsonObject
                var part = p.strOrEmpty("part").trim()
                if (part.matches(Regex("(?i)^(p|第)?\\s*\\d+\\s*(p|集)?$"))) {
                    part = base.title
                }
                base.copy(
                    cid = p.longOrZero("cid"),
                    title = part.ifBlank { base.title },
                    durationSec = p.intOrZero("duration"),
                    pageCount = pages.size()
                )
            }.getOrNull()
        }
    }

    suspend fun search(keyword: String, page: Int = 1): List<Track> {
        val params = mapOf(
            "search_type" to "video",
            "keyword" to keyword,
            "page" to page.toString(),
            "page_size" to "30"
        )
        val json = runCatching { signed("/x/web-interface/wbi/search/type", params) }
            .getOrElse { getJson("$API/x/web-interface/search/type?" + params.toQuery()) }
        checkCode(json)
        val arr = json.objOrNull("data")?.get("result")
            ?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            runCatching { parseVideo(el.asJsonObject) }.getOrNull()
        }
    }

    suspend fun ranking(rid: Int = 3): List<Track> {
        val json = getJson("$API/x/web-interface/ranking/v2?rid=$rid&type=all")
        checkCode(json)
        val arr = json.objOrNull("data")?.get("list")
            ?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { parseVideo(it.asJsonObject) }.getOrNull() }
    }

    suspend fun popular(): List<Track> {
        val json = getJson("$API/x/web-interface/popular?pn=1&ps=20")
        checkCode(json)
        val arr = json.objOrNull("data")?.get("list")
            ?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { parseVideo(it.asJsonObject) }.getOrNull() }
    }

    // ---------------------------------------------------------------- 合集 / 系列 / 收藏夹

    suspend fun seasonArchives(mid: Long, sid: Long): List<Track> {
        val params = mapOf(
            "mid" to mid.toString(),
            "season_id" to sid.toString(),
            "sort_reverse" to "false",
            "page_num" to "1",
            "page_size" to "100"
        )
        val json = runCatching { signed("/x/polymer/web-space/seasons_archives_list", params) }
            .getOrElse { getJson("$API/x/polymer/web-space/seasons_archives_list?" + params.toQuery()) }
        checkCode(json)
        val data = json.objOrNull("data") ?: return emptyList()
        val meta = data.objOrNull("meta")
        val seasonTitle = meta?.strOrEmpty("name").orEmpty()
        val seasonCover = fixUrl(meta?.strOrEmpty("cover").orEmpty())
        val arr = data.get("archives")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            runCatching {
                val track = parseVideo(el.asJsonObject)
                if (track.seasonTitle.isBlank()) {
                    track.copy(
                        seasonId = sid,
                        seasonMid = mid,
                        seasonTitle = seasonTitle,
                        seasonCover = if (seasonCover.isNotBlank()) seasonCover else track.cover
                    )
                } else track
            }.getOrNull()
        }
    }

    suspend fun seriesArchives(mid: Long, sid: Long): List<Track> {
        val url = "$API/x/series/archives?mid=$mid&series_id=$sid&only_normal=true&sort=desc&pn=1&ps=100"
        val json = getJson(url)
        checkCode(json)
        val data = json.objOrNull("data") ?: return emptyList()
        val arr = data.get("archives")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return arr.mapNotNull { runCatching { parseVideo(it.asJsonObject) }.getOrNull() }
    }

    suspend fun favList(mid: Long, fid: Long): List<Track> {
        val url = "$API/x/v3/fav/resource/list?media_id=$fid&pn=1&ps=40&platform=web&order=mtime&type=0"
        val json = getJson(url)
        checkCode(json)
        val arr = json.objOrNull("data")?.get("medias")
            ?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el.asJsonObject
            if (o.strOrEmpty("title") == "已失效视频") return@mapNotNull null
            runCatching {
                val track = parseVideo(o)
                track.copy(seasonMid = mid, seasonId = fid, seasonTitle = "收藏夹")
            }.getOrNull()
        }
    }

    // ---------------------------------------------------------------- 播放地址

    /** 取 DASH 流的音频/视频列表（fnval=4048 会带上 flac / 杜比） */
    suspend fun playStreams(bvid: String, cid: Long): PlayStreams {
        val params = mapOf(
            "bvid" to bvid,
            "cid" to cid.toString(),
            "fnval" to "4048",
            "fnver" to "0",
            "fourk" to "1",
            "qn" to "127"
        )
        val json = runCatching { signed("/x/player/wbi/playurl", params) }
            .getOrElse { getJson("$API/x/player/playurl?" + params.toQuery()) }
        checkCode(json)
        val data = json.objOrNull("data") ?: throw ApiException(-404, "无法获取播放地址，可能需要登录")
        val dash = data.objOrNull("dash")
        val audios = mutableListOf<AudioStream>()
        dash?.get("audio")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { el ->
            val o = el.asJsonObject
            audios += AudioStream(
                id = o.strOrEmpty("id"),
                label = audioLabel(o.strOrEmpty("id")),
                url = fixUrl(o.strOrEmpty("baseUrl").ifBlank { o.strOrEmpty("base_url") }),
                codecs = o.strOrEmpty("codecs")
            )
        }
        dash?.objOrNull("flac")?.objOrNull("audio")?.let { o ->
            audios += AudioStream(
                id = "30251",
                label = "Hi-Res 无损",
                url = fixUrl(o.strOrEmpty("baseUrl").ifBlank { o.strOrEmpty("base_url") }),
                codecs = o.strOrEmpty("codecs")
            )
        }
        dash?.objOrNull("dolby")?.objOrNull("audio")?.let { o ->
            audios += AudioStream(
                id = "30250",
                label = "杜比全景声",
                url = fixUrl(o.strOrEmpty("baseUrl").ifBlank { o.strOrEmpty("base_url") }),
                codecs = o.strOrEmpty("codecs")
            )
        }
        val videos = mutableListOf<VideoStream>()
        dash?.get("video")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { el ->
            val o = el.asJsonObject
            val q = o.intOrZero("id")
            videos += VideoStream(
                quality = q,
                label = videoLabel(q),
                url = fixUrl(o.strOrEmpty("baseUrl").ifBlank { o.strOrEmpty("base_url") }),
                width = o.intOrZero("width"),
                height = o.intOrZero("height")
            )
        }
        val durationMs = dash?.longOrZero("duration")?.times(1000L) ?: 0L
        return PlayStreams(
            audios = audios.filter { it.url.isNotBlank() },
            videos = videos.filter { it.url.isNotBlank() }.distinctBy { it.quality },
            mp4 = null,
            durationMs = durationMs
        )
    }

    /** MV 用 MP4（带音轨，可直接播放） */
    suspend fun mp4Url(bvid: String, cid: Long): String? {
        val url = "$API/x/player/playurl?bvid=$bvid&cid=$cid&fnval=1&qn=80&fourk=1&fnver=0"
        val json = runCatching { getJson(url) }.getOrNull() ?: return null
        if (json.intOrZero("code") != 0) return null
        val durl = json.objOrNull("data")?.get("durl")
            ?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        val first = durl.firstOrNull()?.asJsonObject ?: return null
        return fixUrl(first.strOrEmpty("url").ifBlank {
            first.get("backup_url")?.takeIf { it.isJsonArray }?.asJsonArray
                ?.firstOrNull()?.asString.orEmpty()
        })
    }

    // ---------------------------------------------------------------- 歌词（字幕）

    suspend fun lyricLines(bvid: String, cid: Long): List<LyricLine> {
        val json = runCatching {
            signed("/x/player/wbi/v2", mapOf("bvid" to bvid, "cid" to cid.toString()))
        }.getOrElse { getJson("$API/x/player/v2?bvid=$bvid&cid=$cid") }
        if (json.intOrZero("code") != 0) return emptyList()
        val subs = json.objOrNull("data")?.objOrNull("subtitle")
            ?.get("subtitles")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        val list = subs.mapNotNull { it.takeIf { e -> e.isJsonObject }?.asJsonObject }
        val chosen = list.firstOrNull { it.strOrEmpty("lan").startsWith("zh") }
            ?: list.firstOrNull() ?: return emptyList()
        val url = fixUrl(chosen.strOrEmpty("subtitle_url"))
        if (url.isBlank()) return emptyList()
        val body = runCatching { getJson(url) }.getOrNull() ?: return emptyList()
        val lines = body.get("body")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return lines.mapNotNull { el ->
            runCatching {
                val o = el.asJsonObject
                val from = o.get("from")?.asDouble ?: return@runCatching null
                val content = o.strOrEmpty("content")
                if (content.isBlank()) null else LyricLine((from * 1000).toLong(), content)
            }.getOrNull()
        }.sortedBy { it.timeMs }
    }

    suspend fun userName(): String = runCatching {
        getJson("$API/x/web-interface/nav").objOrNull("data")?.strOrEmpty("uname").orEmpty()
    }.getOrDefault("")

    suspend fun userProfile(): UserProfile {
        ensureBuvid()
        val json = getJson("$API/x/web-interface/nav")
        val data = json.objOrNull("data") ?: throw IOException("获取用户信息失败")
        val isLogin = data.get("isLogin")?.let { runCatching { it.asBoolean }.getOrDefault(false) } ?: false
        Diag.log(
            "nav code=${json.intOrZero("code")} isLogin=$isLogin cookieLen=${settings.cookie.length} buvid=${buvid.isNotBlank()}"
        )
        if (!isLogin) throw IOException("未登录（cookie 无效或已过期）")
        val vip = data.objOrNull("vip")
        return UserProfile(
            mid = data.longOrZero("mid"),
            name = data.strOrEmpty("uname"),
            face = fixUrl(data.strOrEmpty("face")),
            level = data.objOrNull("level_info")?.intOrZero("current_level") ?: 0,
            isVip = (vip?.intOrZero("status") ?: 0) == 1,
            vipLabel = vip?.strOrEmpty("label").orEmpty()
        )
    }

    /** 游客 buvid3 / buvid4，部分接口（含 nav）需要，否则会被风控 */
    private suspend fun ensureBuvid() {
        if (buvid.isNotBlank()) return
        runCatching {
            val json = getJson("$API/x/frontend/finger/spi")
            val data = json.objOrNull("data") ?: return@runCatching
            val b3 = data.strOrEmpty("b_3")
            val b4 = data.strOrEmpty("b_4")
            if (b3.isNotBlank()) {
                buvid = if (b4.isNotBlank()) "buvid3=$b3; buvid4=$b4" else "buvid3=$b3"
            }
        }
    }

    // ---------------------------------------------------------------- 扫码登录

    suspend fun qrGenerate(): QrLogin {
        val json = getJson("https://passport.bilibili.com/x/passport-login/web/qrcode/generate")
        checkCode(json)
        val data = json.objOrNull("data") ?: throw IOException("二维码生成失败")
        return QrLogin(
            url = data.strOrEmpty("url"),
            qrcodeKey = data.strOrEmpty("qrcode_key")
        )
    }

    suspend fun qrPoll(qrcodeKey: String): QrStatus {
        val encoded = URLEncoder.encode(qrcodeKey, "UTF-8")
        val (body, setCookies) = rawGetWithHeaders(
            "https://passport.bilibili.com/x/passport-login/web/qrcode/poll?qrcode_key=$encoded"
        )
        val json = JsonParser.parseString(body).asJsonObject
        val data = json.objOrNull("data")
        val code = data?.intOrZero("code") ?: -1
        val message = data?.strOrEmpty("message").orEmpty()
            .ifBlank { json.strOrEmpty("message") }
        if (code == 0) {
            val fromHeader = cookieFromSetCookie(setCookies)
            val fromUrl = parseCookieFromLoginUrl(data?.strOrEmpty("url").orEmpty())
            val cookie = fromHeader.ifBlank { fromUrl }
            Diag.log("QR poll success headerCookie=${fromHeader.length} urlCookie=${fromUrl.length}")
            return QrStatus(0, "登录成功", cookie)
        }
        return QrStatus(code, message.ifBlank { "等待扫码" })
    }

    private fun cookieFromSetCookie(headers: List<String>): String {
        val wanted = setOf("SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5", "sid")
        val values = LinkedHashMap<String, String>()
        headers.forEach { line ->
            val pair = line.substringBefore(';').trim()
            val index = pair.indexOf('=')
            if (index > 0) {
                val key = pair.substring(0, index).trim()
                val value = pair.substring(index + 1).trim()
                if (key in wanted && value.isNotEmpty()) values[key] = value
            }
        }
        return values.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun parseCookieFromLoginUrl(url: String): String {
        val query = url.substringAfter('?', "")
        if (query.isBlank()) return ""
        val map = query.split("&").mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else part.substring(0, i) to part.substring(i + 1)
        }.toMap()
        return listOf("SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5", "sid")
            .mapNotNull { key -> map[key]?.let { "$key=$it" } }
            .joinToString("; ")
    }

    // ---------------------------------------------------------------- 解析

    private fun parseVideo(o: JsonObject): Track {
        val season = o.objOrNull("ugc_season")
        var cid = o.longOrZero("cid")
        if (cid == 0L) {
            cid = o.get("pages")?.takeIf { it.isJsonArray }?.asJsonArray
                ?.firstOrNull()?.asJsonObject?.longOrZero("cid") ?: 0L
        }
        val aid = o.longOrZero("aid").let { if (it == 0L) o.longOrZero("id") else it }
        val ownerName = o.objOrNull("owner")?.strOrEmpty("name").orEmpty()
            .ifBlank { o.strOrEmpty("author") }
        return Track(
            bvid = o.strOrEmpty("bvid"),
            aid = aid,
            cid = cid,
            title = stripTags(o.strOrEmpty("title")),
            cover = fixUrl(o.strOrEmpty("pic").ifBlank { o.strOrEmpty("cover") }),
            durationSec = durationOf(o),
            owner = ownerName,
            playCount = o.objOrNull("stat")?.longOrZero("view") ?: o.longOrZero("play"),
            seasonId = season?.longOrZero("id") ?: 0L,
            seasonMid = season?.longOrZero("mid") ?: 0L,
            seasonTitle = season?.strOrEmpty("title").orEmpty(),
            seasonCover = fixUrl(season?.strOrEmpty("cover").orEmpty())
        )
    }

    private fun audioLabel(id: String): String = when (id) {
        "30216" -> "64K"
        "30232" -> "132K"
        "30280" -> "192K"
        "30250" -> "杜比全景声"
        "30251" -> "Hi-Res 无损"
        else -> "音频 $id"
    }

    private fun videoLabel(q: Int): String = when (q) {
        127 -> "8K"
        126 -> "杜比视界"
        125 -> "HDR"
        120 -> "4K"
        116 -> "1080P60"
        112 -> "1080P+"
        80 -> "1080P"
        74 -> "720P60"
        64 -> "720P"
        32 -> "480P"
        16 -> "360P"
        else -> "${q}P"
    }

    companion object {
        const val UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        const val REFERER = "https://www.bilibili.com"
        const val API = "https://api.bilibili.com"
    }
}
