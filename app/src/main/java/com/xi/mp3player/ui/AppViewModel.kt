package com.xi.mp3player.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xi.mp3player.data.PlaylistRepository
import com.xi.mp3player.model.PlayMode
import com.xi.mp3player.model.PlaylistFolder
import com.xi.mp3player.model.PlaylistState
import com.xi.mp3player.model.SortType
import com.xi.mp3player.model.Track
import kotlinx.coroutines.Dispatchers
import com.xi.mp3player.player.PlayerController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val rootFolders: List<String> = emptyList(),
    val areRootFoldersLoaded: Boolean = false,
    val playlists: List<PlaylistFolder> = emptyList(),
    val selectedPlaylistId: String? = null,
    val sortType: SortType = SortType.FILE_NAME,
    val isLoading: Boolean = false,
    val isMetadataIndexing: Boolean = false
)

class AppViewModel(private val appContext: Context) : ViewModel() {
    private val dailyRefreshIntervalMs = 24L * 60L * 60L * 1000L
    private val repository = PlaylistRepository(appContext)
    private val playerController = PlayerController(appContext)

    private val _uiState = MutableStateFlow(UiState(isLoading = true))
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    val currentTrackIndex = playerController.currentTrackIndex
    val isPlaying = playerController.isPlaying
    val currentPosition = playerController.currentPosition
    val duration = playerController.duration
    val playMode = playerController.playMode

    private var persistJob: Job? = null
    private var refreshJob: Job? = null
    private var metadataJob: Job? = null
    private var playbackStartJob: Job? = null

    init {
        observeRoots()
        observePlayerToPersistState()
        bootstrapPlaylists()
    }

    private fun observeRoots() {
        viewModelScope.launch {
            repository.rootFolders.collectLatest { roots ->
                _uiState.update { it.copy(rootFolders = roots, areRootFoldersLoaded = true) }
            }
        }
    }

    fun refreshPlaylists(force: Boolean = false) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            metadataJob?.cancel()
            _uiState.update { it.copy(isLoading = true, isMetadataIndexing = false) }
            val roots = repository.getRootFoldersOnce()
            if (roots.isEmpty()) {
                _uiState.update { it.copy(isLoading = false, playlists = emptyList()) }
                return@launch
            }
            if (!force && !repository.shouldRefreshNow(dailyRefreshIntervalMs)) {
                _uiState.update { it.copy(isLoading = false) }
                launchMetadataEnrichment(_uiState.value.playlists)
                return@launch
            }
            val incremental = mutableListOf<PlaylistFolder>()
            val finalFolders = repository.scanPlaylistsInBatches(batchSize = 1) { batch ->
                val withState = batch.map { folder ->
                    folder.copy(state = repository.refreshState(folder))
                }
                incremental += withState
                val sorted = incremental.sortedBy { it.name.lowercase() }
                _uiState.update { current ->
                    val selected = current.selectedPlaylistId?.takeIf { id ->
                        sorted.any { p -> p.id == id }
                    }
                    current.copy(
                        playlists = sorted,
                        selectedPlaylistId = selected,
                        isLoading = true
                    )
                }
            }.map { folder ->
                folder.copy(state = repository.refreshState(folder))
            }
            _uiState.update {
                val selected = it.selectedPlaylistId?.takeIf { id -> finalFolders.any { p -> p.id == id } }
                it.copy(
                    playlists = finalFolders,
                    selectedPlaylistId = selected,
                    isLoading = false,
                    isMetadataIndexing = finalFolders.any { folder ->
                        folder.tracks.any { track ->
                            track.title.isNullOrBlank() && track.album.isNullOrBlank() && (track.durationMs ?: 0L) <= 0L
                        }
                    }
                )
            }
            repository.cachePlaylists(finalFolders)
            repository.markRefreshed()
            launchMetadataEnrichment(finalFolders)
        }
    }

    fun manualRefresh() {
        refreshPlaylists(force = false)
    }

    fun addRootFolder(uri: Uri) {
        viewModelScope.launch {
            repository.addRootFolder(uri)
            refreshPlaylists(force = true)
        }
    }

    fun openPlaylist(playlistId: String) {
        _uiState.update { it.copy(selectedPlaylistId = playlistId) }
    }

    fun updateSort(sortType: SortType) {
        _uiState.update { it.copy(sortType = sortType) }
    }

    fun selectedPlaylist(): PlaylistFolder? {
        val state = _uiState.value
        return state.playlists.firstOrNull { it.id == state.selectedPlaylistId }
    }

    fun sortedTracks(playlist: PlaylistFolder): List<Track> {
        return repository.sortedTracks(playlist, _uiState.value.sortType)
    }

    fun startPlaylist(playlist: PlaylistFolder) {
        val sortedPlaylist = playlist.copy(tracks = sortedTracks(playlist))
        val state = repository.refreshState(playlist)
        val trackUri = state?.lastTrackUri
        val position = state?.lastPositionMs ?: 0L
        playerController.setPlayMode(state?.playMode ?: PlayMode.LOOP)
        playerController.loadPlaylist(sortedPlaylist, startTrackUri = trackUri, startPositionMs = position)
        _uiState.update { it.copy(selectedPlaylistId = sortedPlaylist.id) }
    }

    fun startPlaylistAsync(playlist: PlaylistFolder) {
        playbackStartJob?.cancel()
        _uiState.update { it.copy(selectedPlaylistId = playlist.id) }
        playbackStartJob = viewModelScope.launch {
            val currentSort = _uiState.value.sortType
            val sortedTracks = withContext(Dispatchers.Default) {
                repository.sortedTracks(playlist, currentSort)
            }
            val sortedPlaylist = playlist.copy(tracks = sortedTracks)
            val state = withContext(Dispatchers.IO) { repository.refreshState(playlist) }
            playerController.setPlayMode(state?.playMode ?: PlayMode.LOOP)
            playerController.loadPlaylist(
                sortedPlaylist,
                startTrackUri = state?.lastTrackUri,
                startPositionMs = state?.lastPositionMs ?: 0L
            )
            _uiState.update { it.copy(selectedPlaylistId = sortedPlaylist.id) }
        }
    }

    fun startPlaylistFromTrack(playlist: PlaylistFolder, track: Track) {
        val sortedPlaylist = playlist.copy(tracks = sortedTracks(playlist))
        playerController.setPlayMode(playlist.state?.playMode ?: PlayMode.LOOP)
        playerController.loadPlaylist(sortedPlaylist, startTrackUri = track.uri, startPositionMs = 0L)
        _uiState.update { it.copy(selectedPlaylistId = sortedPlaylist.id) }
    }

    fun startPlaylistFromTrackAsync(playlist: PlaylistFolder, track: Track) {
        playbackStartJob?.cancel()
        _uiState.update { it.copy(selectedPlaylistId = playlist.id) }
        playbackStartJob = viewModelScope.launch {
            val currentSort = _uiState.value.sortType
            val sortedTracks = withContext(Dispatchers.Default) {
                repository.sortedTracks(playlist, currentSort)
            }
            val sortedPlaylist = playlist.copy(tracks = sortedTracks)
            playerController.setPlayMode(playlist.state?.playMode ?: PlayMode.LOOP)
            playerController.loadPlaylist(sortedPlaylist, startTrackUri = track.uri, startPositionMs = 0L)
            _uiState.update { it.copy(selectedPlaylistId = sortedPlaylist.id) }
        }
    }

    fun togglePlayPause() = playerController.togglePlayPause()

    fun playNext() = playerController.playNext()

    fun playPrevious() = playerController.playPrevious()

    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)

    fun seekBy(offsetMs: Long) = playerController.seekBy(offsetMs)

    fun cyclePlayMode() = playerController.cyclePlayMode()

    fun setPlayMode(mode: PlayMode) {
        playerController.setPlayMode(mode)
        viewModelScope.launch {
            persistCurrentState()
        }
    }

    fun currentTrack(): Track? = playerController.currentTrack()

    fun currentPlaylist(): PlaylistFolder? = playerController.currentPlaylist()

    private fun observePlayerToPersistState() {
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            while (true) {
                persistCurrentState()
                delay(5000L)
            }
        }
    }

    private suspend fun persistCurrentState() {
        val playlist = playerController.currentPlaylist() ?: return
        val track = playerController.currentTrack()
        val now = System.currentTimeMillis()
        repository.updateState(
            playlist = playlist,
            lastTrackUri = track?.uri,
            lastPositionMs = currentPosition.value,
            playMode = playMode.value,
            lastPlayedAt = now
        )
        _uiState.update { state ->
            val updated = state.playlists.map { folder ->
                if (folder.id != playlist.id) return@map folder
                folder.copy(
                    state = folder.state?.copy(
                        lastTrackUri = track?.uri,
                        lastPositionMs = currentPosition.value,
                        playMode = playMode.value,
                        lastPlayedAt = now
                    ) ?: PlaylistState(
                        folderUri = folder.folderUri,
                        lastTrackUri = track?.uri,
                        lastPositionMs = currentPosition.value,
                        playMode = playMode.value,
                        lastPlayedAt = now
                    )
                )
            }
            state.copy(playlists = updated)
        }
        _uiState.value.playlists.firstOrNull { it.id == playlist.id }?.let { updatedFolder ->
            repository.upsertCachedPlaylist(updatedFolder)
        }
    }

    private fun launchMetadataEnrichment(playlists: List<PlaylistFolder>) {
        metadataJob?.cancel()
        if (playlists.isEmpty()) return
        metadataJob = viewModelScope.launch {
            repository.enrichMetadataInBackground(playlists) { updatedPlaylist ->
                _uiState.update { current ->
                    val updatedPlaylists = current.playlists.map { existing ->
                        if (existing.id == updatedPlaylist.id) {
                            updatedPlaylist.copy(state = existing.state)
                        } else {
                            existing
                        }
                    }
                    val indexing = updatedPlaylists.any { folder ->
                        folder.tracks.any { track ->
                            track.title.isNullOrBlank() && track.album.isNullOrBlank() && (track.durationMs ?: 0L) <= 0L
                        }
                    }
                    current.copy(
                        playlists = updatedPlaylists,
                        isMetadataIndexing = indexing
                    )
                }
                viewModelScope.launch {
                    repository.upsertCachedPlaylist(updatedPlaylist)
                }
            }
            _uiState.update { it.copy(isMetadataIndexing = false) }
        }
    }

    private fun bootstrapPlaylists() {
        viewModelScope.launch {
            val cached = repository.loadCachedPlaylists()
            if (cached.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        playlists = cached,
                        isLoading = false,
                        isMetadataIndexing = hasIncompleteMetadata(cached)
                    )
                }
                launchMetadataEnrichment(cached)
            } else {
                _uiState.update { it.copy(isLoading = true) }
            }

            val roots = repository.getRootFoldersOnce()
            if (roots.isEmpty()) {
                _uiState.update { it.copy(isLoading = false) }
                return@launch
            }

            val shouldRefresh = cached.isEmpty() || repository.shouldRefreshNow(dailyRefreshIntervalMs)
            if (shouldRefresh) {
                refreshPlaylists(force = true)
            }
        }
    }

    private fun hasIncompleteMetadata(playlists: List<PlaylistFolder>): Boolean {
        return playlists.any { folder ->
            folder.tracks.any { track ->
                track.title.isNullOrBlank() && track.album.isNullOrBlank() && (track.durationMs ?: 0L) <= 0L
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        playerController.release()
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AppViewModel(context.applicationContext) as T
                }
            }
        }
    }
}
