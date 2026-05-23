package com.xi.mp3player.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.xi.mp3player.model.PlayMode
import com.xi.mp3player.model.PlaylistFolder
import com.xi.mp3player.model.PlaylistState
import com.xi.mp3player.model.Track

private const val DB_NAME = "playlist_cache.db"
private const val DB_VERSION = 1

class PlaylistCacheStore(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE playlist_cache (
                folder_uri TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                last_track_uri TEXT,
                last_position_ms INTEGER,
                play_mode TEXT,
                last_played_at INTEGER
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE track_cache (
                folder_uri TEXT NOT NULL,
                track_uri TEXT NOT NULL,
                file_name TEXT NOT NULL,
                title TEXT,
                album TEXT,
                duration_ms INTEGER,
                sort_index INTEGER NOT NULL,
                PRIMARY KEY(folder_uri, track_uri),
                FOREIGN KEY(folder_uri) REFERENCES playlist_cache(folder_uri) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE cache_meta (
                key TEXT PRIMARY KEY NOT NULL,
                value TEXT
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS track_cache")
        db.execSQL("DROP TABLE IF EXISTS playlist_cache")
        db.execSQL("DROP TABLE IF EXISTS cache_meta")
        onCreate(db)
    }

    fun readAll(): List<PlaylistFolder> {
        val db = readableDatabase
        val playlists = mutableListOf<PlaylistFolder>()
        db.query(
            "playlist_cache",
            arrayOf("folder_uri", "name", "last_track_uri", "last_position_ms", "play_mode", "last_played_at"),
            null,
            null,
            null,
            null,
            "name COLLATE NOCASE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val folderUri = cursor.getString(0)
                val name = cursor.getString(1)
                val lastTrackUri = cursor.getString(2)
                val lastPositionMs = cursor.getLongOrNull(3)
                val playModeRaw = cursor.getString(4)
                val lastPlayedAt = cursor.getLongOrNull(5)
                val tracks = readTracks(db, folderUri)

                val hasState = !lastTrackUri.isNullOrBlank() ||
                    (lastPositionMs ?: 0L) > 0L ||
                    lastPlayedAt != null
                val state = if (hasState) {
                    PlaylistState(
                        folderUri = folderUri,
                        lastTrackUri = lastTrackUri,
                        lastPositionMs = lastPositionMs ?: 0L,
                        playMode = playModeRaw.toPlayModeOrDefault(),
                        lastPlayedAt = lastPlayedAt
                    )
                } else {
                    null
                }

                playlists += PlaylistFolder(
                    id = folderUri,
                    name = name,
                    folderUri = folderUri,
                    tracks = tracks,
                    state = state
                )
            }
        }
        return playlists
    }

    fun replaceAll(playlists: List<PlaylistFolder>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("track_cache", null, null)
            db.delete("playlist_cache", null, null)
            playlists.forEach { playlist ->
                upsertPlaylistInternal(db, playlist)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun upsertPlaylist(playlist: PlaylistFolder) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            upsertPlaylistInternal(db, playlist)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getLastRefreshMs(): Long? {
        val db = readableDatabase
        db.query(
            "cache_meta",
            arrayOf("value"),
            "key=?",
            arrayOf("last_refresh_ms"),
            null,
            null,
            null
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return cursor.getString(0)?.toLongOrNull()
        }
    }

    fun setLastRefreshMs(value: Long) {
        val db = writableDatabase
        db.insertWithOnConflict(
            "cache_meta",
            null,
            ContentValues().apply {
                put("key", "last_refresh_ms")
                put("value", value.toString())
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    private fun upsertPlaylistInternal(db: SQLiteDatabase, playlist: PlaylistFolder) {
        db.insertWithOnConflict(
            "playlist_cache",
            null,
            ContentValues().apply {
                put("folder_uri", playlist.folderUri)
                put("name", playlist.name)
                put("last_track_uri", playlist.state?.lastTrackUri)
                put("last_position_ms", playlist.state?.lastPositionMs)
                put("play_mode", playlist.state?.playMode?.name)
                put("last_played_at", playlist.state?.lastPlayedAt)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
        db.delete("track_cache", "folder_uri=?", arrayOf(playlist.folderUri))
        playlist.tracks.forEachIndexed { index, track ->
            db.insertWithOnConflict(
                "track_cache",
                null,
                ContentValues().apply {
                    put("folder_uri", playlist.folderUri)
                    put("track_uri", track.uri)
                    put("file_name", track.fileName)
                    put("title", track.title)
                    put("album", track.album)
                    put("duration_ms", track.durationMs)
                    put("sort_index", index)
                },
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    private fun readTracks(db: SQLiteDatabase, folderUri: String): List<Track> {
        val tracks = mutableListOf<Track>()
        db.query(
            "track_cache",
            arrayOf("track_uri", "file_name", "title", "album", "duration_ms"),
            "folder_uri=?",
            arrayOf(folderUri),
            null,
            null,
            "sort_index ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                tracks += Track(
                    uri = cursor.getString(0),
                    fileName = cursor.getString(1),
                    title = cursor.getString(2),
                    album = cursor.getString(3),
                    durationMs = cursor.getLongOrNull(4)
                )
            }
        }
        return tracks
    }

    private fun String?.toPlayModeOrDefault(): PlayMode {
        return runCatching { PlayMode.valueOf(this ?: "") }.getOrDefault(PlayMode.LOOP)
    }

    private fun android.database.Cursor.getLongOrNull(index: Int): Long? {
        return if (isNull(index)) null else getLong(index)
    }
}
