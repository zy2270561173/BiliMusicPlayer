package com.bilimusic.player.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.bilimusic.player.model.PlaylistRef
import com.bilimusic.player.model.SavedCollection
import com.bilimusic.player.model.Track

/**
 * 本地库：我喜欢、歌单、导入的合集、播放历史。直接用 SQLite，不引入 Room。
 */
class LocalDb(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE favorites (
                bvid TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                cover TEXT,
                cid INTEGER,
                aid INTEGER,
                owner TEXT,
                duration INTEGER,
                addedAt INTEGER
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                createdAt INTEGER
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE playlist_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                playlistId INTEGER NOT NULL,
                bvid TEXT NOT NULL,
                title TEXT,
                cover TEXT,
                cid INTEGER,
                aid INTEGER,
                owner TEXT,
                duration INTEGER,
                position INTEGER,
                UNIQUE(playlistId, bvid)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE collections (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                cover TEXT,
                targetKey TEXT NOT NULL UNIQUE,
                kind TEXT,
                createdAt INTEGER
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS lyrics (
                bvid TEXT PRIMARY KEY,
                content TEXT NOT NULL,
                updatedAt INTEGER
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS mu_yun_cover (
                bvid TEXT PRIMARY KEY,
                cover TEXT,
                updatedAt INTEGER
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS search_history (
                query TEXT PRIMARY KEY,
                at INTEGER
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ai_titles (
                bvid TEXT PRIMARY KEY,
                keyword TEXT,
                at INTEGER
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS lyric_translations (
                trackKey TEXT PRIMARY KEY,
                content TEXT,
                at INTEGER
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playback_progress (
                trackKey TEXT PRIMARY KEY,
                positionMs INTEGER,
                updatedAt INTEGER
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE history (
                bvid TEXT PRIMARY KEY,
                title TEXT,
                cover TEXT,
                cid INTEGER,
                aid INTEGER,
                owner TEXT,
                duration INTEGER,
                playedAt INTEGER
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS lyrics (
                    bvid TEXT PRIMARY KEY,
                    content TEXT NOT NULL,
                    updatedAt INTEGER
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 3) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS mu_yun_cover (
                    bvid TEXT PRIMARY KEY,
                    cover TEXT,
                    updatedAt INTEGER
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 4) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS lyrics (
                    bvid TEXT PRIMARY KEY,
                    content TEXT NOT NULL,
                    updatedAt INTEGER
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS mu_yun_cover (
                    bvid TEXT PRIMARY KEY,
                    cover TEXT,
                    updatedAt INTEGER
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 5) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS search_history (
                    query TEXT PRIMARY KEY,
                    at INTEGER
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 6) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS ai_titles (
                    bvid TEXT PRIMARY KEY,
                    keyword TEXT,
                    at INTEGER
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 7) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS lyric_translations (
                    trackKey TEXT PRIMARY KEY,
                    content TEXT,
                    at INTEGER
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 8) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS playback_progress (
                    trackKey TEXT PRIMARY KEY,
                    positionMs INTEGER,
                    updatedAt INTEGER
                )
                """.trimIndent()
            )
        }
    }

    // ------------------------------------------------------------ 方块电台封面缓存

    fun muYunCover(bvid: String): String? = readableDatabase
        .query("mu_yun_cover", arrayOf("cover"), "bvid=?", arrayOf(bvid), null, null, null)
        .use { c -> if (c.moveToFirst()) c.getString(0) else null }

    fun saveMuYunCover(bvid: String, cover: String) {
        writableDatabase.insertWithOnConflict(
            "mu_yun_cover", null,
            ContentValues().apply {
                put("bvid", bvid)
                put("cover", cover)
                put("updatedAt", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun clearMuYunCovers() {
        writableDatabase.delete("mu_yun_cover", null, null)
    }

    // ------------------------------------------------------------ AI 纠正缓存

    fun aiTitle(bvid: String): String? = readableDatabase
        .query("ai_titles", arrayOf("keyword"), "bvid=?", arrayOf(bvid), null, null, null)
        .use { c -> if (c.moveToFirst()) c.getString(0) else null }

    fun saveAiTitle(bvid: String, keyword: String) {
        writableDatabase.insertWithOnConflict(
            "ai_titles", null,
            ContentValues().apply {
                put("bvid", bvid)
                put("keyword", keyword)
                put("at", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun clearAiTitles() {
        writableDatabase.delete("ai_titles", null, null)
    }

    fun progress(trackKey: String): Long = readableDatabase
        .query("playback_progress", arrayOf("positionMs"), "trackKey=?", arrayOf(trackKey), null, null, null)
        .use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

    fun saveProgress(trackKey: String, positionMs: Long) {
        writableDatabase.insertWithOnConflict(
            "playback_progress", null,
            ContentValues().apply {
                put("trackKey", trackKey)
                put("positionMs", positionMs)
                put("updatedAt", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun lyricTranslation(key: String): String? = readableDatabase
        .query("lyric_translations", arrayOf("content"), "trackKey=?", arrayOf(key), null, null, null)
        .use { c -> if (c.moveToFirst()) c.getString(0) else null }

    fun saveLyricTranslation(key: String, content: String) {
        writableDatabase.insertWithOnConflict(
            "lyric_translations", null,
            ContentValues().apply {
                put("trackKey", key)
                put("content", content)
                put("at", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    // ------------------------------------------------------------ 搜索历史

    fun saveSearch(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        val db = writableDatabase
        db.insertWithOnConflict(
            "search_history", null,
            ContentValues().apply {
                put("query", clean)
                put("at", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
        db.execSQL(
            "DELETE FROM search_history WHERE query NOT IN " +
                "(SELECT query FROM search_history ORDER BY at DESC LIMIT 30)"
        )
    }

    fun searches(limit: Int = 30): List<String> {
        val list = mutableListOf<String>()
        readableDatabase.query(
            "search_history", arrayOf("query"), null, null, null, null, "at DESC", limit.toString()
        ).use { c ->
            while (c.moveToNext()) list += c.getString(0)
        }
        return list
    }

    fun deleteSearch(query: String) {
        writableDatabase.delete("search_history", "query=?", arrayOf(query))
    }

    fun clearSearches() {
        writableDatabase.delete("search_history", null, null)
    }

    // ------------------------------------------------------------ 手写歌词

    fun lyrics(bvid: String): String? = readableDatabase
        .query("lyrics", arrayOf("content"), "bvid=?", arrayOf(bvid), null, null, null)
        .use { c -> if (c.moveToFirst()) c.getString(0) else null }

    fun saveLyrics(bvid: String, content: String) {
        writableDatabase.insertWithOnConflict(
            "lyrics", null,
            ContentValues().apply {
                put("bvid", bvid)
                put("content", content)
                put("updatedAt", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    // ------------------------------------------------------------ 我喜欢

    fun favorites(): List<Track> = readableDatabase
        .query("favorites", null, null, null, null, null, "addedAt DESC")
        .use { c -> c.mapTracks() }

    fun isFavorite(bvid: String): Boolean = readableDatabase
        .query("favorites", arrayOf("bvid"), "bvid=?", arrayOf(bvid), null, null, null)
        .use { it.moveToFirst() }

    /** @return 操作后是否处于「喜欢」状态 */
    fun toggleFavorite(track: Track): Boolean {
        val db = writableDatabase
        if (isFavorite(track.bvid)) {
            db.delete("favorites", "bvid=?", arrayOf(track.bvid))
            return false
        }
        db.insertWithOnConflict("favorites", null, track.toValues("addedAt" to System.currentTimeMillis()), SQLiteDatabase.CONFLICT_REPLACE)
        return true
    }

    // ------------------------------------------------------------ 歌单

    fun playlists(): List<PlaylistRef> {
        val list = mutableListOf<PlaylistRef>()
        readableDatabase.rawQuery(
            "SELECT p.id, p.name, (SELECT COUNT(*) FROM playlist_items i WHERE i.playlistId = p.id) FROM playlists p ORDER BY p.createdAt DESC",
            null
        ).use { c ->
            while (c.moveToNext()) list += PlaylistRef(c.getLong(0), c.getString(1), c.getInt(2))
        }
        return list
    }

    fun createPlaylist(name: String): Long =
        writableDatabase.insert("playlists", null, ContentValues().apply {
            put("name", name.ifBlank { "新歌单" })
            put("createdAt", System.currentTimeMillis())
        })

    fun deletePlaylist(id: Long) {
        val db = writableDatabase
        db.delete("playlist_items", "playlistId=?", arrayOf(id.toString()))
        db.delete("playlists", "id=?", arrayOf(id.toString()))
    }

    fun playlistTracks(playlistId: Long): List<Track> = readableDatabase
        .query("playlist_items", null, "playlistId=?", arrayOf(playlistId.toString()), null, null, "position ASC")
        .use { c -> c.mapTracks() }

    fun addToPlaylist(playlistId: Long, track: Track): Boolean {
        val db = writableDatabase
        val exists = db.query(
            "playlist_items", arrayOf("id"), "playlistId=? AND bvid=?",
            arrayOf(playlistId.toString(), track.bvid), null, null, null
        ).use { it.moveToFirst() }
        if (exists) return false
        val maxPos = db.rawQuery(
            "SELECT IFNULL(MAX(position), 0) FROM playlist_items WHERE playlistId=?",
            arrayOf(playlistId.toString())
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val values = track.toValues("playlistId" to playlistId, "position" to maxPos + 1)
        db.insert("playlist_items", null, values)
        return true
    }

    fun removeFromPlaylist(playlistId: Long, bvid: String) {
        writableDatabase.delete(
            "playlist_items", "playlistId=? AND bvid=?",
            arrayOf(playlistId.toString(), bvid)
        )
    }

    // ------------------------------------------------------------ 导入的合集

    fun collections(): List<SavedCollection> {
        val list = mutableListOf<SavedCollection>()
        readableDatabase.query("collections", null, null, null, null, null, "createdAt DESC").use { c ->
            while (c.moveToNext()) {
                list += SavedCollection(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    title = c.getString(c.getColumnIndexOrThrow("title")),
                    cover = c.getString(c.getColumnIndexOrThrow("cover")) ?: "",
                    targetKey = c.getString(c.getColumnIndexOrThrow("targetKey")),
                    kind = c.getString(c.getColumnIndexOrThrow("kind")) ?: ""
                )
            }
        }
        return list
    }

    fun saveCollection(title: String, cover: String, targetKey: String, kind: String) {
        writableDatabase.insertWithOnConflict(
            "collections", null,
            ContentValues().apply {
                put("title", title)
                put("cover", cover)
                put("targetKey", targetKey)
                put("kind", kind)
                put("createdAt", System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun removeCollection(targetKey: String) {
        writableDatabase.delete("collections", "targetKey=?", arrayOf(targetKey))
    }

    // ------------------------------------------------------------ 历史

    fun history(limit: Int = 30): List<Track> = readableDatabase
        .query("history", null, null, null, null, null, "playedAt DESC", limit.toString())
        .use { c -> c.mapTracks() }

    fun addHistory(track: Track) {
        writableDatabase.insertWithOnConflict(
            "history", null,
            track.toValues("playedAt" to System.currentTimeMillis()),
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun clearHistory() {
        writableDatabase.delete("history", null, null)
    }

    // ------------------------------------------------------------ 工具

    private fun Track.toValues(vararg extra: Pair<String, Any?>): ContentValues =
        ContentValues().apply {
            put("bvid", bvid)
            put("title", title)
            put("cover", cover)
            put("cid", cid)
            put("aid", aid)
            put("owner", owner)
            put("duration", durationSec)
            extra.forEach { (k, v) ->
                when (v) {
                    null -> putNull(k)
                    is Long -> put(k, v)
                    is Int -> put(k, v)
                    is String -> put(k, v)
                }
            }
        }

    private fun Cursor.mapTracks(): List<Track> {
        val result = mutableListOf<Track>()
        while (moveToNext()) {
            result += Track(
                bvid = getString(getColumnIndexOrThrow("bvid")),
                aid = getLong(getColumnIndexOrThrow("aid")),
                cid = getLong(getColumnIndexOrThrow("cid")),
                title = getString(getColumnIndexOrThrow("title")) ?: "",
                cover = getString(getColumnIndexOrThrow("cover")) ?: "",
                durationSec = getInt(getColumnIndexOrThrow("duration")),
                owner = getString(getColumnIndexOrThrow("owner")) ?: ""
            )
        }
        return result
    }

    companion object {
        private const val DB_NAME = "bili_music.db"
        private const val DB_VERSION = 8
    }
}
