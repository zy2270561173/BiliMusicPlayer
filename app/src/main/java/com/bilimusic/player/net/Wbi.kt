package com.bilimusic.player.net

import java.security.MessageDigest

/**
 * B 站 WBI 签名。算法见 bilibili-API-collect/docs/misc/sign/wbi.md
 */
object Wbi {

    private val MIXIN_TAB = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35, 27, 43, 5, 49,
        33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13, 37, 48, 7, 16, 24, 55, 40,
        61, 26, 17, 0, 1, 60, 51, 30, 4, 22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11,
        36, 20, 34, 44, 52
    )

    private const val UNRESERVED =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.!~*'()"
    private val HEX = "0123456789ABCDEF".toCharArray()

    fun mixinKey(imgKey: String, subKey: String): String {
        val raw = imgKey + subKey
        require(raw.length >= 64) { "wbi key 长度异常: ${raw.length}" }
        val sb = StringBuilder(32)
        for (i in 0 until 32) sb.append(raw[MIXIN_TAB[i]])
        return sb.toString()
    }

    /** 返回带 w_rid / wts 的完整 query，可直接拼到 API 后面 */
    fun sign(params: Map<String, String>, imgKey: String, subKey: String): String {
        val mixin = mixinKey(imgKey, subKey)
        val wts = (System.currentTimeMillis() / 1000L).toString()
        val all = params.toMutableMap()
        all["wts"] = wts
        val query = all.toSortedMap().entries.joinToString("&") { (k, v) ->
            encode(k) + "=" + encode(filterChars(v))
        }
        return "$query&w_rid=${md5(query + mixin)}"
    }

    private fun filterChars(v: String): String =
        v.filter { it != '!' && it != '\'' && it != '(' && it != ')' && it != '*' }

    /** 等价于 JS encodeURIComponent：保留 unreserved 字符，其余按 UTF-8 大写百分号编码 */
    private fun encode(text: String): String {
        val out = StringBuilder(text.length)
        for (b in text.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xFF
            if (c < 0x80 && UNRESERVED.indexOf(c.toChar()) >= 0) {
                out.append(c.toChar())
            } else {
                out.append('%').append(HEX[c ushr 4]).append(HEX[c and 0x0F])
            }
        }
        return out.toString()
    }

    fun md5(text: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            sb.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }
        return sb.toString().lowercase()
    }
}
