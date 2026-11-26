package com.bilimusic.player.player

import com.bilimusic.player.model.LyricLine
import kotlinx.coroutines.flow.MutableStateFlow

/** 播放页与悬浮窗共享的当前歌词 */
object LyricsStore {
    val lines = MutableStateFlow<List<LyricLine>>(emptyList())
    val translations = MutableStateFlow<List<LyricLine>>(emptyList())
    val title = MutableStateFlow("")

    fun update(newLines: List<LyricLine>, trackTitle: String) {
        lines.value = newLines
        title.value = trackTitle
    }

    fun updateTranslations(newLines: List<LyricLine>) {
        translations.value = newLines
    }

    fun clear() {
        lines.value = emptyList()
        translations.value = emptyList()
        title.value = ""
    }
}
