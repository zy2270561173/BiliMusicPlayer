package com.bilimusic.player.data

import android.content.Context
import android.content.SharedPreferences
import com.bilimusic.player.model.AudioQuality
import com.bilimusic.player.model.BackgroundSource
import com.bilimusic.player.model.CoverSource
import com.bilimusic.player.model.DecodeMode
import com.bilimusic.player.model.LyricSource
import com.bilimusic.player.model.PlayMode
import com.bilimusic.player.model.UserProfile

class Settings(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences("bili_music_settings", Context.MODE_PRIVATE)

    var cookie: String
        get() = sp.getString(KEY_COOKIE, "") ?: ""
        set(value) = sp.edit().putString(KEY_COOKIE, value.trim()).apply()

    var quality: AudioQuality
        get() = AudioQuality.from(sp.getString(KEY_QUALITY, AudioQuality.AUTO.name))
        set(value) = sp.edit().putString(KEY_QUALITY, value.name).apply()

    var playMode: PlayMode
        get() = runCatching { PlayMode.valueOf(sp.getString(KEY_MODE, PlayMode.AUDIO.name)!!) }
            .getOrDefault(PlayMode.AUDIO)
        set(value) = sp.edit().putString(KEY_MODE, value.name).apply()

    var playCount: Int
        get() = sp.getInt(KEY_PLAY_COUNT, 0)
        set(value) = sp.edit().putInt(KEY_PLAY_COUNT, value).apply()

    var decodeMode: DecodeMode
        get() = runCatching { DecodeMode.valueOf(sp.getString(KEY_DECODE, DecodeMode.AUTO.name)!!) }
            .getOrDefault(DecodeMode.AUTO)
        set(value) = sp.edit().putString(KEY_DECODE, value.name).apply()

    var muYunEnrich: Boolean
        get() = sp.getBoolean(KEY_MUYUN, true)
        set(value) = sp.edit().putBoolean(KEY_MUYUN, value).apply()

    var muYunLyrics: Boolean
        get() = sp.getBoolean(KEY_MUYUN_LYRICS, true)
        set(value) = sp.edit().putBoolean(KEY_MUYUN_LYRICS, value).apply()

    var coverSource: CoverSource
        get() = runCatching { CoverSource.valueOf(sp.getString(KEY_COVER, CoverSource.BILI.name)!!) }
            .getOrDefault(CoverSource.BILI)
        set(value) = sp.edit().putString(KEY_COVER, value.name).apply()

    var coverCacheVersion: Int
        get() = sp.getInt(KEY_COVER_CACHE_VERSION, 0)
        set(value) = sp.edit().putInt(KEY_COVER_CACHE_VERSION, value).apply()

    var aiEnabled: Boolean
        get() = sp.getBoolean(KEY_AI_ENABLED, true)
        set(value) = sp.edit().putBoolean(KEY_AI_ENABLED, value).apply()

    var aiBaseUrl: String
        get() = sp.getString(KEY_AI_BASE, "https://ai.zicyun.cn/v1") ?: "https://ai.zicyun.cn/v1"
        set(value) = sp.edit().putString(KEY_AI_BASE, value.trim()).apply()

    var aiModel: String
        get() = sp.getString(KEY_AI_MODEL, "gpt-5.6-sol") ?: "gpt-5.6-sol"
        set(value) = sp.edit().putString(KEY_AI_MODEL, value.trim()).apply()

    var aiKey: String
        get() = sp.getString(KEY_AI_KEY, "") ?: ""
        set(value) = sp.edit().putString(KEY_AI_KEY, value.trim()).apply()

    var aiActor: String
        get() = sp.getString(KEY_AI_ACTOR, "local-image-extension") ?: "local-image-extension"
        set(value) = sp.edit().putString(KEY_AI_ACTOR, value.trim()).apply()

    var floatingLyrics: Boolean
        get() = sp.getBoolean(KEY_FLOATING_LYRICS, false)
        set(value) = sp.edit().putBoolean(KEY_FLOATING_LYRICS, value).apply()

    var playSpeed: Float
        get() = sp.getFloat(KEY_PLAY_SPEED, 1f)
        set(value) = sp.edit().putFloat(KEY_PLAY_SPEED, value.coerceIn(0.5f, 2f)).apply()

    var introSkipSec: Int
        get() = sp.getInt(KEY_INTRO_SKIP, 0)
        set(value) = sp.edit().putInt(KEY_INTRO_SKIP, value.coerceIn(0, 60)).apply()

    var lyricOffsetMs: Int
        get() = sp.getInt(KEY_LYRIC_OFFSET, 0)
        set(value) = sp.edit().putInt(KEY_LYRIC_OFFSET, value.coerceIn(-3000, 3000)).apply()

    var lyricTranslation: Boolean
        get() = sp.getBoolean(KEY_LYRIC_TRANSLATION, false)
        set(value) = sp.edit().putBoolean(KEY_LYRIC_TRANSLATION, value).apply()

    var btAutoPlay: Boolean
        get() = sp.getBoolean(KEY_BT_AUTOPLAY, true)
        set(value) = sp.edit().putBoolean(KEY_BT_AUTOPLAY, value).apply()

    var autoCheckUpdate: Boolean
        get() = sp.getBoolean(KEY_AUTO_UPDATE, true)
        set(value) = sp.edit().putBoolean(KEY_AUTO_UPDATE, value).apply()

    var ghProxy: Boolean
        get() = sp.getBoolean(KEY_GH_PROXY, true)
        set(value) = sp.edit().putBoolean(KEY_GH_PROXY, value).apply()

    var lyricSource: LyricSource
        get() = runCatching {
            LyricSource.valueOf(sp.getString(KEY_LYRIC_SOURCE, LyricSource.AUTO.name)!!)
        }.getOrDefault(LyricSource.AUTO)
        set(value) = sp.edit().putString(KEY_LYRIC_SOURCE, value.name).apply()

    var bassBoost: Int
        get() = sp.getInt(KEY_BASS_BOOST, 0)
        set(value) = sp.edit().putInt(KEY_BASS_BOOST, value.coerceIn(0, 1000)).apply()

    var loudnessGainMb: Int
        get() = sp.getInt(KEY_LOUDNESS_GAIN, 0)
        set(value) = sp.edit().putInt(KEY_LOUDNESS_GAIN, value.coerceIn(0, 1500)).apply()

    var eqPreset: String
        get() = sp.getString(KEY_EQ_PRESET, "flat") ?: "flat"
        set(value) = sp.edit().putString(KEY_EQ_PRESET, value).apply()

    var lastPlayListId: String
        get() = sp.getString(KEY_LAST_LIST_ID, "") ?: ""
        set(value) = sp.edit().putString(KEY_LAST_LIST_ID, value).apply()

    var lastPlayListTitle: String
        get() = sp.getString(KEY_LAST_LIST_TITLE, "") ?: ""
        set(value) = sp.edit().putString(KEY_LAST_LIST_TITLE, value).apply()

    var lastPlayIndex: Int
        get() = sp.getInt(KEY_LAST_INDEX, 0)
        set(value) = sp.edit().putInt(KEY_LAST_INDEX, value).apply()

    var lastPlayTrackTitle: String
        get() = sp.getString(KEY_LAST_TRACK, "") ?: ""
        set(value) = sp.edit().putString(KEY_LAST_TRACK, value).apply()

    var lastPlayPositionMs: Long
        get() = sp.getLong(KEY_LAST_POSITION, 0L)
        set(value) = sp.edit().putLong(KEY_LAST_POSITION, value).apply()

    var themeId: String
        get() = sp.getString(KEY_THEME, "purple") ?: "purple"
        set(value) = sp.edit().putString(KEY_THEME, value).apply()

    var backgroundSource: BackgroundSource
        get() = runCatching {
            BackgroundSource.valueOf(sp.getString(KEY_BG_SOURCE, BackgroundSource.BING.name)!!)
        }.getOrDefault(BackgroundSource.BING)
        set(value) = sp.edit().putString(KEY_BG_SOURCE, value.name).apply()

    var backgroundBlur: Int
        get() = sp.getInt(KEY_BG_BLUR, 18)
        set(value) = sp.edit().putInt(KEY_BG_BLUR, value.coerceIn(0, 60)).apply()

    var backgroundDim: Int
        get() = sp.getInt(KEY_BG_DIM, 35)
        set(value) = sp.edit().putInt(KEY_BG_DIM, value.coerceIn(0, 80)).apply()

    var localBackgroundPath: String
        get() = sp.getString(KEY_BG_LOCAL, "") ?: ""
        set(value) = sp.edit().putString(KEY_BG_LOCAL, value).apply()

    var lastQuote: String
        get() = sp.getString(KEY_QUOTE, "") ?: ""
        set(value) = sp.edit().putString(KEY_QUOTE, value).apply()

    var lastQuoteFrom: String
        get() = sp.getString(KEY_QUOTE_FROM, "") ?: ""
        set(value) = sp.edit().putString(KEY_QUOTE_FROM, value).apply()

    var muYunToken: String
        get() = sp.getString(KEY_MUYUN_TOKEN, "") ?: ""
        set(value) = sp.edit().putString(KEY_MUYUN_TOKEN, value.trim()).apply()

    fun saveProfile(profile: UserProfile) {
        sp.edit()
            .putLong(KEY_PROFILE_MID, profile.mid)
            .putString(KEY_PROFILE_NAME, profile.name)
            .putString(KEY_PROFILE_FACE, profile.face)
            .putInt(KEY_PROFILE_LEVEL, profile.level)
            .putBoolean(KEY_PROFILE_VIP, profile.isVip)
            .putString(KEY_PROFILE_VIP_LABEL, profile.vipLabel)
            .apply()
    }

    fun loadProfile(): UserProfile? {
        val name = sp.getString(KEY_PROFILE_NAME, "") ?: ""
        val mid = sp.getLong(KEY_PROFILE_MID, 0L)
        if (name.isBlank() && mid == 0L) return null
        return UserProfile(
            mid = mid,
            name = name,
            face = sp.getString(KEY_PROFILE_FACE, "") ?: "",
            level = sp.getInt(KEY_PROFILE_LEVEL, 0),
            isVip = sp.getBoolean(KEY_PROFILE_VIP, false),
            vipLabel = sp.getString(KEY_PROFILE_VIP_LABEL, "") ?: ""
        )
    }

    fun clearProfile() {
        sp.edit()
            .remove(KEY_PROFILE_MID)
            .remove(KEY_PROFILE_NAME)
            .remove(KEY_PROFILE_FACE)
            .remove(KEY_PROFILE_LEVEL)
            .remove(KEY_PROFILE_VIP)
            .remove(KEY_PROFILE_VIP_LABEL)
            .apply()
    }

    fun hasCookie(): Boolean = cookie.isNotBlank()

    companion object {
        private const val KEY_COOKIE = "cookie"
        private const val KEY_QUALITY = "quality"
        private const val KEY_MODE = "mode"
        private const val KEY_PLAY_COUNT = "play_count"
        private const val KEY_DECODE = "decode_mode"
        private const val KEY_MUYUN = "muyun_enrich"
        private const val KEY_MUYUN_LYRICS = "muyun_lyrics"
        private const val KEY_COVER = "cover_source"
        private const val KEY_COVER_CACHE_VERSION = "cover_cache_version"
        private const val KEY_AI_ENABLED = "ai_enabled"
        private const val KEY_AI_BASE = "ai_base_url"
        private const val KEY_AI_MODEL = "ai_model"
        private const val KEY_AI_KEY = "ai_key"
        private const val KEY_AI_ACTOR = "ai_actor"
        private const val KEY_FLOATING_LYRICS = "floating_lyrics"
        private const val KEY_PLAY_SPEED = "play_speed"
        private const val KEY_INTRO_SKIP = "intro_skip"
        private const val KEY_LYRIC_OFFSET = "lyric_offset"
        private const val KEY_LYRIC_TRANSLATION = "lyric_translation"
        private const val KEY_BT_AUTOPLAY = "bt_autoplay"
        private const val KEY_AUTO_UPDATE = "auto_check_update"
        private const val KEY_GH_PROXY = "gh_proxy"
        private const val KEY_LYRIC_SOURCE = "lyric_source"
        private const val KEY_BASS_BOOST = "bass_boost"
        private const val KEY_LOUDNESS_GAIN = "loudness_gain"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_LAST_LIST_ID = "last_list_id"
        private const val KEY_LAST_LIST_TITLE = "last_list_title"
        private const val KEY_LAST_INDEX = "last_index"
        private const val KEY_LAST_TRACK = "last_track"
        private const val KEY_LAST_POSITION = "last_position"
        private const val KEY_THEME = "theme_id"
        private const val KEY_BG_SOURCE = "bg_source"
        private const val KEY_BG_BLUR = "bg_blur"
        private const val KEY_BG_DIM = "bg_dim"
        private const val KEY_BG_LOCAL = "bg_local_path"
        private const val KEY_QUOTE = "quote"
        private const val KEY_QUOTE_FROM = "quote_from"
        private const val KEY_MUYUN_TOKEN = "muyun_token"
        private const val KEY_PROFILE_MID = "profile_mid"
        private const val KEY_PROFILE_NAME = "profile_name"
        private const val KEY_PROFILE_FACE = "profile_face"
        private const val KEY_PROFILE_LEVEL = "profile_level"
        private const val KEY_PROFILE_VIP = "profile_vip"
        private const val KEY_PROFILE_VIP_LABEL = "profile_vip_label"
    }
}
