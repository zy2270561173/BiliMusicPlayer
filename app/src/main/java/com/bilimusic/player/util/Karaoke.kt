package com.bilimusic.player.util

import com.bilimusic.player.model.LyricWord

/** 逐字进度：有内联时间戳按词推进，否则返回 -1 让调用方用线性比例 */
object Karaoke {

    fun charCount(text: String, words: List<LyricWord>, positionMs: Long): Int {
        if (text.isEmpty() || words.isEmpty()) return -1
        var count = 0
        for (i in words.indices) {
            val word = words[i]
            val next = words.getOrNull(i + 1)?.timeMs ?: (word.timeMs + 400L)
            if (positionMs >= next) {
                count += word.text.length
                continue
            }
            if (positionMs <= word.timeMs) break
            val fraction = ((positionMs - word.timeMs).toFloat() /
                (next - word.timeMs).coerceAtLeast(1)).coerceIn(0f, 1f)
            count += (word.text.length * fraction).toInt()
            break
        }
        return count.coerceIn(0, text.length)
    }
}
