package com.xi.mp3player.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.xi.mp3player.model.PlayMode
import com.xi.mp3player.model.PlaylistFolder
import com.xi.mp3player.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object PlaybackEngine {
    private lateinit var appContext: Context
    private var isInitialized = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var positionJob: Job? = null

    private lateinit var _player: ExoPlayer
    val player: ExoPlayer
        get() = _player

    private var playlist: PlaylistFolder? = null
    private val mediaItemCache = mutableMapOf<String, MediaItemCacheEntry>()

    private val _currentTrackIndex = MutableStateFlow(-1)
    val currentTrackIndex: StateFlow<Int> = _currentTrackIndex.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPosition = MutableStateFlow(0L)
    val currentPosition: StateFlow<Long> = _currentPosition.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()

    private val _playMode = MutableStateFlow(PlayMode.LOOP)
    val playMode: StateFlow<PlayMode> = _playMode.asStateFlow()

    fun initialize(context: Context) {
        if (isInitialized) return
        appContext = context.applicationContext
        _player = ExoPlayer.Builder(appContext)
            .setHandleAudioBecomingNoisy(true)
            .build()
        _player.setWakeMode(C.WAKE_MODE_LOCAL)
        _player.setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .build(),
            true
        )
        _player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                _currentTrackIndex.value = _player.currentMediaItemIndex
                _duration.value = _player.duration.takeIf { it > 0 } ?: 0L
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _duration.value = _player.duration.takeIf { it > 0 } ?: 0L
            }
        })
        positionJob = scope.launch {
            while (true) {
                _currentPosition.value = _player.currentPosition.coerceAtLeast(0L)
                delay(500L)
            }
        }
        isInitialized = true
    }

    fun currentPlaylist(): PlaylistFolder? = playlist

    fun currentTrack(): Track? {
        val folder = playlist ?: return null
        val index = _currentTrackIndex.value
        return folder.tracks.getOrNull(index)
    }

    fun loadPlaylist(
        playlist: PlaylistFolder,
        startTrackUri: String? = null,
        startPositionMs: Long = 0L,
        autoplay: Boolean = true
    ) {
        ensureInitialized()
        ensureServiceRunning()
        this.playlist = playlist
        val cacheKey = playlist.id
        val signature = playlist.tracks.fold(playlist.tracks.size) { acc, track ->
            31 * acc + track.uri.hashCode()
        }
        val cacheEntry = mediaItemCache[cacheKey]
        val resolvedEntry = if (cacheEntry != null && cacheEntry.signature == signature) {
            cacheEntry
        } else {
            val items = playlist.tracks.mapIndexed { index, track ->
                MediaItem.Builder()
                    .setMediaId(track.uri)
                    .setUri(Uri.parse(track.uri))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.title ?: track.fileName)
                            .setAlbumTitle(track.album)
                            .build()
                    )
                    .build()
            }
            val uriIndexMap = playlist.tracks.mapIndexed { index, track -> track.uri to index }.toMap()
            MediaItemCacheEntry(
                signature = signature,
                items = items,
                uriIndexMap = uriIndexMap
            ).also { mediaItemCache[cacheKey] = it }
        }
        _player.setMediaItems(resolvedEntry.items)
        val index = startTrackUri?.let { uri -> resolvedEntry.uriIndexMap[uri] } ?: 0
        _player.prepare()
        _player.seekTo(index, startPositionMs.coerceAtLeast(0L))
        if (autoplay) {
            _player.playWhenReady = true
            _player.play()
        }
        _currentTrackIndex.value = index
        _duration.value = _player.duration.takeIf { it > 0 } ?: 0L
    }

    fun togglePlayPause() {
        ensureInitialized()
        ensureServiceRunning()
        if (_player.isPlaying) _player.pause() else _player.play()
    }

    fun playNext() = _player.seekToNextMediaItem()

    fun playPrevious() = _player.seekToPreviousMediaItem()

    fun seekTo(positionMs: Long) = _player.seekTo(positionMs.coerceAtLeast(0L))

    fun seekBy(offsetMs: Long) {
        _player.seekTo((_player.currentPosition + offsetMs).coerceAtLeast(0L))
    }

    fun cyclePlayMode() {
        val next = when (_playMode.value) {
            PlayMode.LOOP -> PlayMode.SHUFFLE
            PlayMode.SHUFFLE -> PlayMode.SINGLE
            PlayMode.SINGLE -> PlayMode.LOOP
        }
        setPlayMode(next)
    }

    fun setPlayMode(mode: PlayMode) {
        _playMode.value = mode
        when (mode) {
            PlayMode.LOOP -> {
                _player.shuffleModeEnabled = false
                _player.repeatMode = Player.REPEAT_MODE_ALL
            }

            PlayMode.SHUFFLE -> {
                _player.shuffleModeEnabled = true
                _player.repeatMode = Player.REPEAT_MODE_ALL
            }

            PlayMode.SINGLE -> {
                _player.shuffleModeEnabled = false
                _player.repeatMode = Player.REPEAT_MODE_ONE
            }
        }
    }

    fun releaseAll() {
        if (!isInitialized) return
        positionJob?.cancel()
        _player.release()
        mediaItemCache.clear()
        isInitialized = false
    }

    private data class MediaItemCacheEntry(
        val signature: Int,
        val items: List<MediaItem>,
        val uriIndexMap: Map<String, Int>
    )

    private fun ensureServiceRunning() {
        val intent = Intent(appContext, PlaybackService::class.java)
        runCatching {
            ContextCompat.startForegroundService(appContext, intent)
        }
    }

    private fun ensureInitialized() {
        if (!isInitialized) {
            check(::appContext.isInitialized) { "PlaybackEngine must be initialized with context first." }
            initialize(appContext)
        }
    }
}
