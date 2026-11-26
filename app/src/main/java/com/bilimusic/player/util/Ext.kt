package com.bilimusic.player.util

import com.google.gson.JsonObject

/** 补全协议相对地址 */
fun fixUrl(url: String): String {
    if (url.isBlank()) return ""
    return when {
        url.startsWith("//") -> "https:$url"
        url.startsWith("http://") -> "https://" + url.removePrefix("http://")
        else -> url
    }
}

/** 去掉 B 站返回标题里的 <em> 高亮标签和 HTML 实体 */
fun stripTags(raw: String): String {
    if (raw.isBlank()) return ""
    return raw
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .trim()
}

fun fmtDuration(totalSeconds: Int): String {
    if (totalSeconds <= 0) return "--:--"
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

fun fmtCount(count: Long): String = when {
    count >= 100_000_000 -> String.format("%.1f亿", count / 100_000_000.0)
    count >= 10_000 -> String.format("%.1f万", count / 10_000.0)
    else -> count.toString()
}

fun JsonObject.strOrEmpty(key: String): String =
    get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString ?: ""

fun JsonObject.longOrZero(key: String): Long =
    get(key)?.takeIf { !it.isJsonNull }?.let { runCatching { it.asLong }.getOrDefault(0L) } ?: 0L

fun JsonObject.intOrZero(key: String): Int =
    get(key)?.takeIf { !it.isJsonNull }?.let { runCatching { it.asInt }.getOrDefault(0) } ?: 0

fun JsonObject.objOrNull(key: String): JsonObject? =
    get(key)?.takeIf { it.isJsonObject }?.asJsonObject

/** 解析 duration 字段：可能是秒数，也可能是 "04:12" 形式 */
fun durationOf(o: JsonObject): Int {
    val el = o.get("duration") ?: return 0
    if (el.isJsonNull) return 0
    return runCatching {
        if (el.isJsonPrimitive && el.asJsonPrimitive.isNumber) {
            el.asInt
        } else {
            val text = el.asString
            if (text.contains(":")) {
                var total = 0
                text.split(":").forEach { total = total * 60 + (it.toIntOrNull() ?: 0) }
                total
            } else {
                text.toIntOrNull() ?: 0
            }
        }
    }.getOrDefault(0)
}
