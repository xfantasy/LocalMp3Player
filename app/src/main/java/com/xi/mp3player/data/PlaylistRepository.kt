package com.xi.mp3player.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import com.xi.mp3player.model.PlayMode
import com.xi.mp3player.model.PlaylistFolder
import com.xi.mp3player.model.PlaylistState
import com.xi.mp3player.model.SortType
import com.xi.mp3player.model.Track
import com.xi.mp3player.util.TrackSorter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

class PlaylistRepository(private val context: Context) {
    private val prefs = AppPreferences(context)
    private val scanner = FolderScanner(context)
    private val cacheStore = PlaylistCacheStore(context)

    val rootFolders: Flow<List<String>> = prefs.rootFoldersFlow

    suspend fun getRootFoldersOnce(): List<String> = withContext(Dispatchers.IO) {
        prefs.rootFoldersFlow.first()
    }

    fun playlistsFlow(): Flow<List<PlaylistFolder>> = flow {
        val roots = prefs.rootFoldersFlow.first()
        emit(scanner.scan(roots))
    }

    suspend fun scanPlaylists(): List<PlaylistFolder> = withContext(Dispatchers.IO) {
        val roots = prefs.rootFoldersFlow.first()
        scanner.scan(roots)
    }

    suspend fun scanPlaylistsInBatches(
        batchSize: Int = 20,
        onBatch: (List<PlaylistFolder>) -> Unit
    ): List<PlaylistFolder> = withContext(Dispatchers.IO) {
        val roots = prefs.rootFoldersFlow.first()
        scanner.scan(
            rootFolderUris = roots,
            batchSize = batchSize,
            onBatch = onBatch
        )
    }

    suspend fun enrichMetadataInBackground(
        playlists: List<PlaylistFolder>,
        onPlaylistUpdated: (PlaylistFolder) -> Unit
    ) = withContext(Dispatchers.IO) {
        scanner.enrichMetadataInBackground(
            playlists = playlists,
            onPlaylistUpdated = onPlaylistUpdated
        )
    }

    suspend fun loadCachedPlaylists(): List<PlaylistFolder> = withContext(Dispatchers.IO) {
        cacheStore.readAll()
    }

    suspend fun cachePlaylists(playlists: List<PlaylistFolder>) = withContext(Dispatchers.IO) {
        cacheStore.replaceAll(playlists)
    }

    suspend fun upsertCachedPlaylist(playlist: PlaylistFolder) = withContext(Dispatchers.IO) {
        cacheStore.upsertPlaylist(playlist)
    }

    suspend fun shouldRefreshNow(maxAgeMs: Long): Boolean = withContext(Dispatchers.IO) {
        val lastRefresh = cacheStore.getLastRefreshMs() ?: return@withContext true
        (System.currentTimeMillis() - lastRefresh) >= maxAgeMs
    }

    suspend fun markRefreshed(nowMs: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        cacheStore.setLastRefreshMs(nowMs)
    }

    suspend fun addRootFolder(uri: Uri) = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        prefs.addRootFolder(uri.toString())
    }

    fun sortedTracks(playlist: PlaylistFolder, sortType: SortType): List<Track> {
        return TrackSorter.sortTracks(playlist.tracks, sortType)
    }

    suspend fun updateState(
        playlist: PlaylistFolder,
        lastTrackUri: String?,
        lastPositionMs: Long,
        playMode: PlayMode,
        lastPlayedAt: Long
    ) = withContext(Dispatchers.IO) {
        val nextState = PlaylistState(
            folderUri = playlist.folderUri,
            lastTrackUri = lastTrackUri,
            lastPositionMs = lastPositionMs,
            playMode = playMode,
            lastPlayedAt = lastPlayedAt
        )
        scanner.writeState(playlist.folderUri, nextState)
    }

    fun refreshState(playlist: PlaylistFolder): PlaylistState? {
        return scanner.readState(playlist.folderUri)
    }

    fun resolveFolderNameFromUri(uri: String): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            runCatching {
                DocumentsContract.getTreeDocumentId(Uri.parse(uri))
                    .substringAfterLast(':')
                    .substringAfterLast('/')
            }.getOrNull().takeUnless { it.isNullOrBlank() } ?: context.getString(com.xi.mp3player.R.string.folder_fallback)
        } else {
            context.getString(com.xi.mp3player.R.string.folder_fallback)
        }
    }
}
