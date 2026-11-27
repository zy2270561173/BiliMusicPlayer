package com.bilimusic.player.model

/**
 * 一条可播放的曲目（来自 B 站的视频 / 合集分 P）。
 */
data class Track(
    val bvid: String,
    val aid: Long = 0L,
    val cid: Long = 0L,
    val title: String,
    val cover: String = "",
    val durationSec: Int = 0,
    val owner: String = "",
    val playCount: Long = 0L,
    val seasonId: Long = 0L,
    val seasonMid: Long = 0L,
    val seasonTitle: String = "",
    val seasonCover: String = "",
    val pageCount: Int = 0,
) {
    /** 多 P 视频每个分P共用 bvid，封面/歌词/AI 缓存必须带上 cid */
    val cacheKey: String get() = if (cid != 0L) "$bvid#$cid" else bvid
}

/** 首页/库中的歌单卡片。id 形如 rank:3 / season:mid:sid / fav:mid:fid / local:1 */
data class SongList(
    val id: String,
    val title: String,
    val cover: String = "",
    val count: Int = 0,
    val subtitle: String = "",
)

data class AudioStream(
    val id: String,
    val label: String,
    val url: String,
    val codecs: String = "",
)

data class VideoStream(
    val quality: Int,
    val label: String,
    val url: String,
    val width: Int = 0,
    val height: Int = 0,
)

data class PlayStreams(
    val audios: List<AudioStream> = emptyList(),
    val videos: List<VideoStream> = emptyList(),
    val mp4: String? = null,
    val durationMs: Long = 0L,
)

data class LyricWord(val timeMs: Long, val text: String)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList()
)

data class QrLogin(val url: String, val qrcodeKey: String)

data class QrStatus(val code: Int, val message: String, val cookie: String = "")

data class UserProfile(
    val mid: Long,
    val name: String,
    val face: String,
    val level: Int,
    val isVip: Boolean,
    val vipLabel: String = "",
)

data class HomeData(
    val playlists: List<SongList> = emptyList(),
    val hot: List<Track> = emptyList(),
    val recent: List<Track> = emptyList(),
)

/** 播放来源：音频 m4s / FLAC，或 MV 的 mp4 地址 */
data class PlaybackSource(
    val url: String,
    val isVideo: Boolean,
    val qualityLabel: String,
    val mime: String = "",
    val warning: String = "",
)

enum class PlayMode { AUDIO, VIDEO }

enum class DecodeMode(val label: String) {
    AUTO("自动（硬解失败转软解）"),
    HARDWARE("强制硬解"),
    SOFTWARE("强制软解")
}

enum class CoverSource(val label: String) {
    BILI("默认 B 站封面"),
    MUYUN("强制方块电台封面")
}

enum class BackgroundSource(val label: String) {
    GRADIENT("主题渐变"),
    LOCAL("本地图片"),
    BING("每日 Bing"),
    ALCY("随机二次元")
}

enum class LyricSource(val label: String) {
    AUTO("自动"),
    BILI("B站"),
    MUYUN("QQ音乐")
}

enum class AudioQuality(val label: String) {
    AUTO("自动"),
    HIRES("Hi-Res 无损"),
    DOLBY("杜比全景声"),
    Q192("192K"),
    Q132("132K"),
    Q64("64K");

    companion object {
        fun from(value: String?): AudioQuality = entries.firstOrNull { it.name == value } ?: AUTO
    }
}

/** 导入目标：合集 / 系列 / 收藏夹 / 单个视频 */
sealed class ImportTarget {
    data class Season(val mid: Long, val sid: Long) : ImportTarget()
    data class Series(val mid: Long, val sid: Long) : ImportTarget()
    data class Fav(val mid: Long, val fid: Long) : ImportTarget()
    data class Video(val bvid: String) : ImportTarget()
}

data class ImportedCollection(
    val title: String,
    val cover: String,
    val tracks: List<Track>,
    val targetKey: String,
    val kind: String,
)

data class SavedCollection(
    val id: Long,
    val title: String,
    val cover: String,
    val targetKey: String,
    val kind: String,
)

data class PlaylistRef(val id: Long, val name: String, val count: Int)
