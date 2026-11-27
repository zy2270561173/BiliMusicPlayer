package com.bilimusic.player.util

import com.bilimusic.player.model.LyricLine
import com.bilimusic.player.model.LyricWord

/**
 * LRC 解析：支持一行多个时间标签、[mm:ss.xx]，以及逐字内联时间戳
 * `<mm:ss.xx>字`（KTV 歌词）。有内联标记时生成 words，否则按行线性推进。
 */
object LrcParser {

    private val timeTag = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
    private val inlineTag = Regex("<(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?>")

    fun parse(raw: String): List<LyricLine> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        val lines = mutableListOf<LyricLine>()
        for (line in text.lines()) {
            val tags = timeTag.findAll(line).toList()
            if (tags.isEmpty()) continue
            val content = line.substring(tags.last().range.last + 1).trim()
            if (content.isEmpty()) continue
            val (plain, words) = splitWords(content, timeOf(tags.last()))
            tags.forEach { match ->
                lines += LyricLine(timeOf(match), plain, words)
            }
        }
        if (lines.isEmpty()) {
            return listOf(LyricLine(0L, text))
        }
        return lines.sortedBy { it.timeMs }
    }

    private fun splitWords(content: String, lineTime: Long): Pair<String, List<LyricWord>> {
        val matches = inlineTag.findAll(content).toList()
        if (matches.size < 2) return content to emptyList()
        val words = mutableListOf<LyricWord>()
        val plain = StringBuilder()
        val leading = content.substring(0, matches.first().range.first)
        if (leading.isNotBlank()) words += LyricWord(lineTime, leading)
        plain.append(leading)
        matches.forEachIndexed { index, match ->
            val end = if (index + 1 < matches.size) matches[index + 1].range.first else content.length
            val piece = content.substring(match.range.last + 1, end)
            if (piece.isNotEmpty()) {
                words += LyricWord(timeOf(match), piece)
                plain.append(piece)
            }
        }
        return plain.toString().trim() to words
    }

    private fun timeOf(match: MatchResult): Long {
        val minute = match.groupValues[1].toLongOrNull() ?: 0L
        val second = match.groupValues[2].toLongOrNull() ?: 0L
        val fractionRaw = match.groupValues[3]
        val fraction = when (fractionRaw.length) {
            0 -> 0L
            1 -> fractionRaw.toLongOrNull()?.times(100) ?: 0L
            2 -> fractionRaw.toLongOrNull()?.times(10) ?: 0L
            else -> fractionRaw.take(3).toLongOrNull() ?: 0L
        }
        return (minute * 60 + second) * 1000 + fraction
    }
}
