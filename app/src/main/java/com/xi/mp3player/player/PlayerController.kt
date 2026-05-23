package com.xi.mp3player.player

import android.content.Context
import com.xi.mp3player.model.PlayMode
import com.xi.mp3player.model.PlaylistFolder
import com.xi.mp3player.model.Track

class PlayerController(context: Context) {
    init {
        PlaybackEngine.initialize(context.applicationContext)
    }

    val currentTrackIndex = PlaybackEngine.currentTrackIndex
    val isPlaying = PlaybackEngine.isPlaying
    val currentPosition = PlaybackEngine.currentPosition
    val duration = PlaybackEngine.duration
    val playMode = PlaybackEngine.playMode

    fun currentPlaylist(): PlaylistFolder? = PlaybackEngine.currentPlaylist()

    fun currentTrack(): Track? = PlaybackEngine.currentTrack()

    fun loadPlaylist(
        playlist: PlaylistFolder,
        startTrackUri: String? = null,
        startPositionMs: Long = 0L,
        autoplay: Boolean = true
    ) {
        PlaybackEngine.loadPlaylist(
            playlist = playlist,
            startTrackUri = startTrackUri,
            startPositionMs = startPositionMs,
            autoplay = autoplay
        )
    }

    fun togglePlayPause() = PlaybackEngine.togglePlayPause()

    fun playNext() = PlaybackEngine.playNext()

    fun playPrevious() = PlaybackEngine.playPrevious()

    fun seekTo(positionMs: Long) = PlaybackEngine.seekTo(positionMs)

    fun seekBy(offsetMs: Long) = PlaybackEngine.seekBy(offsetMs)

    fun cyclePlayMode() = PlaybackEngine.cyclePlayMode()

    fun setPlayMode(mode: PlayMode) = PlaybackEngine.setPlayMode(mode)

    fun release() {
        // Keep player alive for background playback service.
    }
}
