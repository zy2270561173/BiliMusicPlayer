package com.bilimusic.player.util

import com.bilimusic.player.model.LyricLine

/**
 * 极简 LRC 解析：支持一行多个时间标签、[mm:ss.xx]、[mm:ss:xx]，无时间轴时退化为整段文本。
 */
object LrcParser {

    private val timeTag = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")

    fun parse(raw: String): List<LyricLine> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        val lines = mutableListOf<LyricLine>()
        for (line in text.lines()) {
            val tags = timeTag.findAll(line).toList()
            if (tags.isEmpty()) continue
            val content = line.substring(tags.last().range.last + 1).trim()
            if (content.isEmpty()) continue
            tags.forEach { match ->
                val minute = match.groupValues[1].toLongOrNull() ?: 0L
                val second = match.groupValues[2].toLongOrNull() ?: 0L
                val fractionRaw = match.groupValues[3]
                val fraction = when (fractionRaw.length) {
                    0 -> 0L
                    1 -> fractionRaw.toLongOrNull()?.times(100) ?: 0L
                    2 -> fractionRaw.toLongOrNull()?.times(10) ?: 0L
                    else -> fractionRaw.take(3).toLongOrNull() ?: 0L
                }
                lines += LyricLine((minute * 60 + second) * 1000 + fraction, content)
            }
        }
        if (lines.isEmpty()) {
            // 没有时间标签，当作静态歌词展示
            return listOf(LyricLine(0L, text))
        }
        return lines.sortedBy { it.timeMs }
    }
}
