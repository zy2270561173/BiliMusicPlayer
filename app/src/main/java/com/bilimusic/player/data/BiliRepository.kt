package com.bilimusic.player.data

import com.bilimusic.player.model.AudioQuality
import com.bilimusic.player.model.AudioStream
import com.bilimusic.player.model.HomeData
import com.bilimusic.player.model.ImportTarget
import com.bilimusic.player.model.ImportedCollection
import com.bilimusic.player.model.LyricLine
import com.bilimusic.player.model.PlayMode
import com.bilimusic.player.model.PlaybackSource
import com.bilimusic.player.model.PlaylistRef
import com.bilimusic.player.model.SavedCollection
import com.bilimusic.player.model.SongList
import com.bilimusic.player.model.Track
import com.bilimusic.player.net.BiliClient
import com.bilimusic.player.net.MuYunClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.IOException

class BiliRepository(
    private val client: BiliClient,
    private val db: LocalDb,
    private val muYun: MuYunClient
) {

    private var discoverCache: List<SongList> = emptyList()
    private var discoverAt: Long = 0L

    // ------------------------------------------------------------ 首页

    suspend fun home(): HomeData {
        val ranking = runCatching { client.ranking(3) }.getOrDefault(emptyList())
        val popular = runCatching { client.popular() }.getOrDefault(emptyList())
        val discovered = runCatching { discoverCollections() }.getOrDefault(emptyList())
        val playlists = mutableListOf<SongList>()
        if (ranking.isNotEmpty()) {
            playlists += SongList(
                id = "rank:3",
                title = "B站音乐榜",
                cover = ranking.first().cover,
                count = ranking.size,
                subtitle = "音乐区排行"
            )
        }
        playlists += discovered
        val hot = (ranking + popular).distinctBy { it.bvid }
        return HomeData(playlists = playlists, hot = hot, recent = db.history())
    }

    /** 用搜索发现「音乐合集 / 分P歌单」，结果缓存 30 分钟 */
    private suspend fun discoverCollections(): List<SongList> = coroutineScope {
        val now = System.currentTimeMillis()
        if (discoverCache.isNotEmpty() && now - discoverAt < 30 * 60_000L) {
            return@coroutineScope discoverCache
        }
        val candidates = mutableListOf<Track>()
        for (keyword in listOf("音乐合集", "无损音乐")) {
            val found = runCatching { client.search(keyword) }.getOrDefault(emptyList())
            found.take(6).forEach { track ->
                if (candidates.none { it.bvid == track.bvid }) candidates += track
            }
        }
        val detailed = candidates.take(12).map { candidate ->
            async { candidate to runCatching { client.viewPages(candidate.bvid) }.getOrDefault(emptyList()) }
        }.awaitAll()

        val result = detailed.mapNotNull { (candidate, tracks) ->
            when {
                tracks.size > 1 -> SongList(
                    id = "video:${candidate.bvid}",
                    title = candidate.title,
                    cover = candidate.cover,
                    count = tracks.size,
                    subtitle = "分P歌单 · ${tracks.size} 首"
                )

                tracks.isNotEmpty() && tracks.first().seasonId != 0L -> {
                    val first = tracks.first()
                    SongList(
                        id = "season:${first.seasonMid}:${first.seasonId}",
                        title = first.seasonTitle.ifBlank { candidate.title },
                        cover = first.seasonCover.ifBlank { candidate.cover },
                        subtitle = "合集"
                    )
                }

                else -> null
            }
        }.distinctBy { it.id }.take(10)

        discoverCache = result
        discoverAt = now
        result
    }

    // ------------------------------------------------------------ 搜索

    suspend fun search(keyword: String): List<Track> = client.search(keyword)

    // ------------------------------------------------------------ 列表

    suspend fun loadList(listId: String): List<Track> = when {
        listId == "favorites" -> db.favorites().distinctBy { it.bvid }

        listId.startsWith("rank:") ->
            client.ranking(listId.removePrefix("rank:").toIntOrNull() ?: 3)

        listId.startsWith("season:") -> {
            val p = listId.split(":")
            if (p.size >= 3) client.seasonArchives(p[1].toLongOrNull() ?: 0L, p[2].toLongOrNull() ?: 0L)
            else emptyList()
        }

        listId.startsWith("series:") -> {
            val p = listId.split(":")
            if (p.size >= 3) client.seriesArchives(p[1].toLongOrNull() ?: 0L, p[2].toLongOrNull() ?: 0L)
            else emptyList()
        }

        listId.startsWith("fav:") -> {
            val p = listId.split(":")
            if (p.size >= 3) client.favList(p[1].toLongOrNull() ?: 0L, p[2].toLongOrNull() ?: 0L)
            else emptyList()
        }

        listId.startsWith("local:") ->
            db.playlistTracks(listId.removePrefix("local:").toLongOrNull() ?: -1L)

        listId.startsWith("video:") ->
            client.viewPages(listId.removePrefix("video:"))

        else -> emptyList()
    }

    // ------------------------------------------------------------ 收藏 / 歌单（本地）

    fun favorites(): List<Track> = db.favorites()
    fun isFavorite(bvid: String): Boolean = db.isFavorite(bvid)
    fun toggleFavorite(track: Track): Boolean = db.toggleFavorite(track)
    fun playlists(): List<PlaylistRef> = db.playlists()
    fun createPlaylist(name: String): Long = db.createPlaylist(name)
    fun deletePlaylist(id: Long) = db.deletePlaylist(id)
    fun playlistTracks(id: Long): List<Track> = db.playlistTracks(id)
    fun addToPlaylist(id: Long, track: Track): Boolean = db.addToPlaylist(id, track)
    fun removeFromPlaylist(id: Long, bvid: String) = db.removeFromPlaylist(id, bvid)
    fun collections(): List<SavedCollection> = db.collections()
    fun saveCollection(title: String, cover: String, targetKey: String, kind: String) =
        db.saveCollection(title, cover, targetKey, kind)
    fun removeCollection(targetKey: String) = db.removeCollection(targetKey)
    fun addHistory(track: Track) = db.addHistory(track)
    fun clearHistory() = db.clearHistory()

    // ------------------------------------------------------------ 导入合集

    suspend fun importTarget(url: String): ImportedCollection {
        val target = parseTarget(url)
            ?: throw IOException("无法识别的链接。支持：合集/系列/收藏夹/视频页 链接")
        return when (target) {
            is ImportTarget.Season -> {
                val tracks = client.seasonArchives(target.mid, target.sid)
                if (tracks.isEmpty()) throw IOException("合集为空或无法访问")
                val first = tracks.first()
                ImportedCollection(
                    title = first.seasonTitle.ifBlank { "合集 ${target.sid}" },
                    cover = first.seasonCover.ifBlank { first.cover },
                    tracks = tracks,
                    targetKey = "season:${target.mid}:${target.sid}",
                    kind = "合集"
                )
            }

            is ImportTarget.Series -> {
                val tracks = client.seriesArchives(target.mid, target.sid)
                if (tracks.isEmpty()) throw IOException("系列为空或无法访问")
                ImportedCollection(
                    title = "系列 ${target.sid}",
                    cover = tracks.first().cover,
                    tracks = tracks,
                    targetKey = "series:${target.mid}:${target.sid}",
                    kind = "系列"
                )
            }

            is ImportTarget.Fav -> {
                val tracks = client.favList(target.mid, target.fid)
                if (tracks.isEmpty()) throw IOException("收藏夹为空或无法访问（需要填写有效 Cookie）")
                ImportedCollection(
                    title = "收藏夹 ${target.fid}",
                    cover = tracks.first().cover,
                    tracks = tracks,
                    targetKey = "fav:${target.mid}:${target.fid}",
                    kind = "收藏夹"
                )
            }

            is ImportTarget.Video -> {
                val tracks = client.viewPages(target.bvid)
                if (tracks.isEmpty()) throw IOException("视频不存在")
                val first = tracks.first()
                ImportedCollection(
                    title = first.title.ifBlank { "视频 ${target.bvid}" },
                    cover = first.cover,
                    tracks = tracks,
                    targetKey = "video:${target.bvid}",
                    kind = if (tracks.size > 1) "分P视频（${tracks.size}P）" else "单曲"
                )
            }
        }
    }

    fun parseTarget(raw: String): ImportTarget? {
        val url = raw.trim()
        Regex("space\\.bilibili\\.com/(\\d+)/channel/collectiondetail\\?[^#]*?sid=(\\d+)")
            .find(url)?.let {
                return ImportTarget.Season(it.groupValues[1].toLong(), it.groupValues[2].toLong())
            }
        Regex("space\\.bilibili\\.com/(\\d+)/channel/seriesdetail\\?[^#]*?sid=(\\d+)")
            .find(url)?.let {
                return ImportTarget.Series(it.groupValues[1].toLong(), it.groupValues[2].toLong())
            }
        Regex("space\\.bilibili\\.com/(\\d+)/favlist\\?[^#]*?fid=(\\d+)")
            .find(url)?.let {
                return ImportTarget.Fav(it.groupValues[1].toLong(), it.groupValues[2].toLong())
            }
        Regex("(BV[0-9A-Za-z]{10})").find(url)?.let {
            return ImportTarget.Video(it.groupValues[1])
        }
        return null
    }

    // ------------------------------------------------------------ 播放地址

    suspend fun resolvePlayback(track: Track, mode: PlayMode, quality: AudioQuality): PlaybackSource {
        val cid = if (track.cid != 0L) track.cid else client.view(track.bvid).cid
        if (mode == PlayMode.VIDEO) {
            val mp4 = client.mp4Url(track.bvid, cid)
            if (!mp4.isNullOrBlank()) {
                return PlaybackSource(url = mp4, isVideo = true, qualityLabel = "MV 720P+")
            }
            val streams = client.playStreams(track.bvid, cid)
            val video = streams.videos.maxByOrNull { it.quality }
                ?: throw IOException("该视频没有可用的 MV 画面流")
            return PlaybackSource(
                url = video.url,
                isVideo = true,
                qualityLabel = "MV ${video.label}",
                warning = "该视频没有带音轨的 MP4，MV 画面可能无声，建议切回音频模式"
            )
        }
        val streams = client.playStreams(track.bvid, cid)
        val audio = pickAudio(streams.audios, quality)
            ?: throw IOException("没有可用的音频流。可能需要在设置中填写 Cookie 后重试")
        return PlaybackSource(url = audio.url, isVideo = false, qualityLabel = audio.label)
    }

    suspend fun videoPages(bvid: String): List<Track> = client.viewPages(bvid)

    suspend fun qrGenerate(): com.bilimusic.player.model.QrLogin = client.qrGenerate()

    suspend fun qrPoll(qrcodeKey: String): com.bilimusic.player.model.QrStatus = client.qrPoll(qrcodeKey)

    suspend fun profile(): com.bilimusic.player.model.UserProfile = client.userProfile()

    suspend fun lyrics(track: Track, source: com.bilimusic.player.model.LyricSource =
        com.bilimusic.player.model.LyricSource.AUTO): List<LyricLine> {
        com.bilimusic.player.util.Diag.log("lyrics start bvid=${track.bvid} cid=${track.cid}")
        val saved = db.lyrics(track.cacheKey) ?: db.lyrics(track.bvid)
        if (!saved.isNullOrBlank()) {
            val parsed = com.bilimusic.player.util.LrcParser.parse(saved)
            if (parsed.isNotEmpty()) {
                com.bilimusic.player.util.Diag.log("lyrics saved hit n=${parsed.size}")
                return parsed
            }
        }
        val cid = if (track.cid != 0L) track.cid else client.view(track.bvid).cid
        if (source != com.bilimusic.player.model.LyricSource.MUYUN && cid != 0L) {
            val official = runCatching { client.lyricLines(track.bvid, cid) }
                .onFailure { com.bilimusic.player.util.Diag.error("lyrics subtitle", it) }
                .getOrDefault(emptyList())
            com.bilimusic.player.util.Diag.log("lyrics subtitle n=${official.size}")
            if (official.isNotEmpty()) return official
        }
        if (source == com.bilimusic.player.model.LyricSource.BILI) {
            com.bilimusic.player.util.Diag.log("lyrics source=BILI no subtitle")
            return emptyList()
        }
        var title = track.title
        var owner = track.owner
        if (title.isBlank()) {
            val full = runCatching { client.view(track.bvid) }.getOrNull()
            if (full != null) {
                title = full.title
                owner = full.owner
            }
        }
        var fromMuYun = runCatching { muYun.findLyric(title, owner) }
            .onFailure { com.bilimusic.player.util.Diag.error("lyrics muysky", it) }
            .getOrDefault(emptyList())
        if (fromMuYun.isEmpty()) {
            val aiKeyword = runCatching { aiKeyword(track) }.getOrNull()
            if (!aiKeyword.isNullOrBlank()) {
                fromMuYun = runCatching { muYun.findLyric(aiKeyword, owner) }
                    .getOrDefault(emptyList())
                com.bilimusic.player.util.Diag.log(
                    "lyrics ai keyword=$aiKeyword lines=${fromMuYun.size}"
                )
            }
        }
        com.bilimusic.player.util.Diag.log(
            "lyrics muysky bvid=${track.bvid} title=${title.take(40)} lines=${fromMuYun.size}"
        )
        if (fromMuYun.isNotEmpty()) {
            runCatching { db.saveLyrics(track.cacheKey, toLrc(fromMuYun)) }
        }
        return fromMuYun
    }

    private fun toLrc(lines: List<LyricLine>): String = lines.joinToString("\n") { line ->
        val total = line.timeMs
        val minutes = total / 60_000
        val seconds = (total % 60_000) / 1_000
        val centis = (total % 1_000) / 10
        "[%02d:%02d.%02d]%s".format(minutes, seconds, centis, line.text)
    }

    fun saveLyrics(bvid: String, content: String) = db.saveLyrics(bvid, content)

    // ------------------------------------------------------------ 搜索历史

    fun saveSearch(query: String) = db.saveSearch(query)
    fun searches(): List<String> = db.searches()
    fun deleteSearch(query: String) = db.deleteSearch(query)
    fun clearSearches() = db.clearSearches()
    suspend fun translateLyrics(track: Track, lines: List<LyricLine>): List<LyricLine> {
        if (lines.isEmpty()) return emptyList()
        val cached = db.lyricTranslation(track.cacheKey)
        if (!cached.isNullOrBlank()) {
            val parsed = com.bilimusic.player.util.LrcParser.parse(cached)
            if (parsed.isNotEmpty()) return parsed
        }
        val settings = com.bilimusic.player.ServiceLocator.settings
        if (!settings.aiEnabled || settings.aiKey.isBlank()) return emptyList()
        val source = lines.take(120).joinToString("\n") { line ->
            val total = line.timeMs
            "[%02d:%02d.%02d]%s".format(
                total / 60_000, (total % 60_000) / 1_000, (total % 1_000) / 10, line.text
            )
        }
        val prompt = "把下面的 LRC 歌词逐行翻译成中文，保留每行开头的 [mm:ss.xx] 时间戳，" +
            "只输出翻译后的 LRC，不要解释：\n$source"
        val answer = runCatching {
            com.bilimusic.player.net.AiClient.complete(
                settings.aiBaseUrl, settings.aiKey, settings.aiModel, settings.aiActor, prompt
            )
        }.getOrNull() ?: return emptyList()
        val parsed = com.bilimusic.player.util.LrcParser.parse(answer)
        if (parsed.size >= (lines.size * 0.5).toInt()) {
            db.saveLyricTranslation(track.cacheKey, answer)
            return parsed
        }
        // 有些模型会只回纯文本，按行号对齐
        val plain = answer.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        if (plain.size >= (lines.size * 0.5).toInt()) {
            val mapped = lines.take(plain.size).mapIndexed { i, line -> line.copy(text = plain[i]) }
            db.saveLyricTranslation(
                track.cacheKey,
                mapped.joinToString("\n") { line ->
                    val total = line.timeMs
                    "[%02d:%02d.%02d]%s".format(
                        total / 60_000, (total % 60_000) / 1_000, (total % 1_000) / 10, line.text
                    )
                }
            )
            return mapped
        }
        return emptyList()
    }

    fun clearCoverCache() = db.clearMuYunCovers()

    fun progress(track: Track): Long = db.progress(track.cacheKey)
    fun saveProgress(track: Track, positionMs: Long) = db.saveProgress(track.cacheKey, positionMs)

    fun cachedCover(track: Track): String? = db.muYunCover(track.cacheKey)

    // ------------------------------------------------------------ AI 纠正

    /** 用 AI 把 B 站标题清洗成歌曲名，结果按 bvid 缓存 */
    suspend fun aiKeyword(track: Track): String? {
        val cached = db.aiTitle(track.cacheKey)
        if (!cached.isNullOrBlank()) return cached
        val settings = com.bilimusic.player.ServiceLocator.settings
        if (!settings.aiEnabled || settings.aiKey.isBlank()) return null
        val prompt = """
            你是音乐元数据助手。下面是一条 B 站视频标题，请提取它对应的歌曲名和歌手。
            只输出 JSON，不要解释：{"title":"歌曲名","artist":"歌手"}
            标题：${track.title}
            上传者：${track.owner}
        """.trimIndent()
        val answer = runCatching {
            com.bilimusic.player.net.AiClient.complete(
                settings.aiBaseUrl,
                settings.aiKey,
                settings.aiModel,
                settings.aiActor,
                prompt
            )
        }.getOrNull() ?: return null
        val keyword = parseAiTitle(answer) ?: return null
        db.saveAiTitle(track.cacheKey, keyword)
        com.bilimusic.player.util.Diag.log("ai keyword bvid=${track.bvid} cid=${track.cid} -> $keyword")
        return keyword
    }

    private fun parseAiTitle(raw: String): String? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start >= 0 && end > start) {
            val title = runCatching {
                com.google.gson.JsonParser.parseString(raw.substring(start, end + 1))
                    .asJsonObject.get("title")?.takeIf { it.isJsonPrimitive }?.asString?.trim()
            }.getOrNull()
            // AI 明确返回空标题时不要拿整段 JSON 当关键词
            return title?.takeIf { it.length in 2..40 }
        }
        val line = raw.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        if (line.startsWith("{") || line.contains("\"title\"")) return null
        return line.takeIf { it.length in 2..40 }
    }

    // ------------------------------------------------------------ 方块电台补封面（限速 + 缓存）

    /**
     * 按歌名匹配方块电台（QQ 音乐库）的歌曲封面，命中后替换原有 B 站视频封面。
     * 每轮最多 6 次搜索、详情 20 首/批、请求间隔 ≥800ms，结果长期缓存。
     */
    suspend fun enrichCovers(tracks: List<Track>): Map<String, String> {
        val candidates = tracks.distinctBy { it.cacheKey }.take(12)
        if (candidates.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, String>()
        val pending = mutableListOf<Pair<String, String>>()
        var searches = 0
        var aiCalls = 0

        for (track in candidates) {
            val key = track.cacheKey
            val cached = db.muYunCover(key)
            if (cached != null) {
                if (cached.isNotBlank()) result[key] = cached
                continue
            }
            if (searches >= 6) break
            searches++
            val keyword = muYun.searchKeyword(track.title)
            val songs = runCatching { muYun.search(keyword, 5) }.getOrDefault(emptyList())
            var match = songs.firstOrNull {
                muYun.matchesTitle(it.name, track.title) && artistMatch(it.artists, track.owner)
            } ?: songs.firstOrNull {
                muYun.matchesTitle(it.name, track.title)
            }
            if (match == null && aiCalls < 3) {
                val aiKeyword = runCatching { aiKeyword(track) }.getOrNull()
                if (!aiKeyword.isNullOrBlank()) {
                    aiCalls++
                    val aiSongs = runCatching { muYun.search(aiKeyword, 5) }
                        .getOrDefault(emptyList())
                    match = aiSongs.firstOrNull {
                        muYun.matchesTitle(it.name, aiKeyword) || muYun.matchesTitle(it.name, track.title)
                    }
                    com.bilimusic.player.util.Diag.log(
                        "cover ai bvid=${track.bvid} keyword=$aiKeyword songs=${aiSongs.size} match=${match?.name}"
                    )
                }
            }
            com.bilimusic.player.util.Diag.log(
                "cover bvid=${track.bvid} keyword=${keyword.take(24)} songs=${songs.size} match=${match?.name ?: "-"} cover=${if (match?.cover.isNullOrBlank()) "no" else "yes"}"
            )
            if (match == null) {
                db.saveMuYunCover(key, "")
                continue
            }
            if (match.cover.isNotBlank()) {
                result[key] = match.cover
                db.saveMuYunCover(key, match.cover)
            } else {
                pending += match.mid to key
            }
        }

        if (pending.isNotEmpty()) {
            val details = runCatching { muYun.batchDetail(pending.map { it.first }) }
                .getOrDefault(emptyMap())
            pending.forEach { (mid, key) ->
                val cover = details[mid]
                if (!cover.isNullOrBlank()) {
                    result[key] = cover
                    db.saveMuYunCover(key, cover)
                } else {
                    db.saveMuYunCover(key, "")
                }
            }
        }
        com.bilimusic.player.util.Diag.log(
            "enrich covers total=${candidates.size} matched=${result.size} searches=$searches"
        )
        return result
    }

    private fun artistMatch(a: String, b: String): Boolean {
        val na = normalize(a)
        val nb = normalize(b)
        if (na.isBlank() || nb.isBlank()) return true
        return na.contains(nb) || nb.contains(na)
    }

    private fun normalize(text: String): String = text
        .lowercase()
        .replace(Regex("[\\s\\p{Punct}，。！？、：；“”‘’（）【】《》·—…]"), "")
        .trim()

    private fun pickAudio(audios: List<AudioStream>, quality: AudioQuality): AudioStream? {
        val byId = audios.associateBy { it.id }
        val order = when (quality) {
            AudioQuality.HIRES -> listOf("30251", "30250", "30280", "30232", "30216")
            AudioQuality.DOLBY -> listOf("30250", "30251", "30280", "30232", "30216")
            AudioQuality.Q192 -> listOf("30280", "30251", "30250", "30232", "30216")
            AudioQuality.Q132 -> listOf("30232", "30280", "30251", "30250", "30216")
            AudioQuality.Q64 -> listOf("30216", "30232", "30280", "30251", "30250")
            AudioQuality.AUTO -> listOf("30251", "30250", "30280", "30232", "30216")
        }
        return order.firstNotNullOfOrNull { byId[it] } ?: audios.firstOrNull()
    }
}
