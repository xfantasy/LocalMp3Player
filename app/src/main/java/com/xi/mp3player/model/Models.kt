package com.xi.mp3player.model

import kotlinx.serialization.Serializable

enum class SortType {
    FILE_NAME,
    ALBUM,
    TITLE
}

enum class PlayMode {
    LOOP,
    SHUFFLE,
    SINGLE
}

@Serializable
data class Track(
    val uri: String,
    val fileName: String,
    val title: String?,
    val album: String?,
    val durationMs: Long?
)

@Serializable
data class PlaylistState(
    val folderUri: String,
    val lastTrackUri: String? = null,
    val lastPositionMs: Long = 0L,
    val playMode: PlayMode = PlayMode.LOOP,
    val lastPlayedAt: Long? = null
)

data class PlaylistFolder(
    val id: String,
    val name: String,
    val folderUri: String,
    val tracks: List<Track>,
    val state: PlaylistState? = null
)
