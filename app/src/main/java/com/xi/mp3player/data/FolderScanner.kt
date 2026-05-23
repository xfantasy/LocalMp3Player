package com.xi.mp3player.data

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.xi.mp3player.model.PlaylistFolder
import com.xi.mp3player.model.PlaylistState
import com.xi.mp3player.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class CachedTrackMeta(
    val uri: String,
    val fileName: String,
    val title: String? = null,
    val album: String? = null,
    val durationMs: Long? = null,
    val metadataReady: Boolean = false,
    val lastModified: Long = 0L,
    val sizeBytes: Long = 0L
)

@Serializable
private data class CachedFolderIndex(
    val folderUri: String,
    val signature: String,
    val tracks: List<Track>
)

@Serializable
private data class ScannerCache(
    val trackMeta: Map<String, CachedTrackMeta> = emptyMap(),
    val folderIndexes: Map<String, CachedFolderIndex> = emptyMap()
)

class FolderScanner(
    private val context: Context,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    private val audioExtensions = setOf("mp3", "m4a", "wav", "flac", "ogg", "aac")
    private val stateFileName = ".mp3player_state.json"
    private val cacheFileName = "scanner_cache_v1.json"

    fun scan(
        rootFolderUris: List<String>,
        batchSize: Int = 20,
        onBatch: ((List<PlaylistFolder>) -> Unit)? = null
    ): List<PlaylistFolder> {
        val resolver = context.contentResolver
        val cached = readCache()
        val trackMetaCache = cached.trackMeta.toMutableMap()
        val folderIndexCache = cached.folderIndexes.toMutableMap()
        val seenTrackUris = mutableSetOf<String>()
        val seenFolderUris = mutableSetOf<String>()

        val result = mutableListOf<PlaylistFolder>()
        val pendingBatch = mutableListOf<PlaylistFolder>()

        rootFolderUris.forEach { folderUriString ->
            val rootUri = Uri.parse(folderUriString)
            val rootDoc = DocumentFile.fromTreeUri(context, rootUri) ?: return@forEach
            rootDoc.listFiles()
                .filter { it.isDirectory && !isHiddenName(it.name) }
                .forEach { childDir ->
                    recurseDirectory(
                        directory = childDir,
                        resolver = resolver,
                        output = result,
                        pendingBatch = pendingBatch,
                        batchSize = batchSize,
                        onBatch = onBatch,
                        trackMetaCache = trackMetaCache,
                        folderIndexCache = folderIndexCache,
                        eagerMetadata = false,
                        seenTrackUris = seenTrackUris,
                        seenFolderUris = seenFolderUris
                    )
                }
        }

        if (pendingBatch.isNotEmpty()) {
            onBatch?.invoke(pendingBatch.toList())
            pendingBatch.clear()
        }

        trackMetaCache.keys.retainAll(seenTrackUris)
        folderIndexCache.keys.retainAll(seenFolderUris)
        writeCache(
            ScannerCache(
                trackMeta = trackMetaCache,
                folderIndexes = folderIndexCache
            )
        )

        return result.sortedBy { it.name.lowercase() }
    }

    private fun recurseDirectory(
        directory: DocumentFile,
        resolver: ContentResolver,
        output: MutableList<PlaylistFolder>,
        pendingBatch: MutableList<PlaylistFolder>,
        batchSize: Int,
        onBatch: ((List<PlaylistFolder>) -> Unit)?,
        trackMetaCache: MutableMap<String, CachedTrackMeta>,
        folderIndexCache: MutableMap<String, CachedFolderIndex>,
        eagerMetadata: Boolean,
        seenTrackUris: MutableSet<String>,
        seenFolderUris: MutableSet<String>
    ) {
        if (!directory.isDirectory || isHiddenName(directory.name)) return
        val files = directory.listFiles().filter { !isHiddenName(it.name) }
        val audioFiles = files.filter { it.isFile && isAudioFile(it.name) }
        val directoryUri = directory.uri.toString()

        if (audioFiles.isNotEmpty()) {
            seenFolderUris += directoryUri
            val signature = buildFolderSignature(audioFiles)
            val cachedFolder = folderIndexCache[directoryUri]
            val tracks = if (cachedFolder != null && cachedFolder.signature == signature) {
                cachedFolder.tracks.also { list ->
                    list.forEach { seenTrackUris += it.uri }
                }
            } else {
                audioFiles.mapNotNull { file ->
                    buildTrackCached(
                        file = file,
                        trackMetaCache = trackMetaCache,
                        eagerMetadata = eagerMetadata,
                        seenTrackUris = seenTrackUris
                    )
                }.also { updatedTracks ->
                    folderIndexCache[directoryUri] = CachedFolderIndex(
                        folderUri = directoryUri,
                        signature = signature,
                        tracks = updatedTracks
                    )
                }
            }

            if (tracks.isNotEmpty()) {
                val state = readState(directory, resolver)
                val folder = PlaylistFolder(
                    id = directoryUri,
                    name = directory.name ?: "Unknown Folder",
                    folderUri = directoryUri,
                    tracks = tracks,
                    state = state
                )
                output += folder
                pendingBatch += folder
                if (pendingBatch.size >= batchSize) {
                    onBatch?.invoke(pendingBatch.toList())
                    pendingBatch.clear()
                }
            }
        }

        files.filter { it.isDirectory }.forEach {
            recurseDirectory(
                directory = it,
                resolver = resolver,
                output = output,
                pendingBatch = pendingBatch,
                batchSize = batchSize,
                onBatch = onBatch,
                trackMetaCache = trackMetaCache,
                folderIndexCache = folderIndexCache,
                eagerMetadata = eagerMetadata,
                seenTrackUris = seenTrackUris,
                seenFolderUris = seenFolderUris
            )
        }
    }

    private fun buildFolderSignature(audioFiles: List<DocumentFile>): String {
        return audioFiles.asSequence()
            .map { file ->
                "${file.uri}|${file.lastModified()}|${file.length()}"
            }
            .sorted()
            .joinToString(separator = ";")
    }

    private fun isAudioFile(name: String?): Boolean {
        if (name.isNullOrBlank() || isHiddenName(name)) return false
        val extension = name.substringAfterLast('.', "").lowercase()
        return extension in audioExtensions
    }

    private fun isHiddenName(name: String?): Boolean {
        return name?.startsWith(".") == true
    }

    private fun buildTrackCached(
        file: DocumentFile,
        trackMetaCache: MutableMap<String, CachedTrackMeta>,
        eagerMetadata: Boolean,
        seenTrackUris: MutableSet<String>
    ): Track? {
        val uri = file.uri.toString()
        val fileName = file.name ?: return null
        val lastModified = file.lastModified()
        val size = file.length()
        seenTrackUris += uri

        val cached = trackMetaCache[uri]
        if (cached != null && cached.lastModified == lastModified && cached.sizeBytes == size) {
            if (!cached.metadataReady && eagerMetadata) {
                return buildTrackWithRetriever(uri, fileName)?.also { enriched ->
                    val isReady = hasAnyMetadata(enriched)
                    trackMetaCache[uri] = CachedTrackMeta(
                        uri = uri,
                        fileName = enriched.fileName,
                        title = enriched.title,
                        album = enriched.album,
                        durationMs = enriched.durationMs,
                        metadataReady = isReady,
                        lastModified = lastModified,
                        sizeBytes = size
                    )
                } ?: Track(uri = uri, fileName = fileName, title = null, album = null, durationMs = null)
            }
            return Track(
                uri = cached.uri,
                fileName = cached.fileName,
                title = cached.title,
                album = cached.album,
                durationMs = cached.durationMs
            )
        }

        val track = if (eagerMetadata) {
            buildTrackWithRetriever(uri, fileName)
                ?: Track(uri = uri, fileName = fileName, title = null, album = null, durationMs = null)
        } else {
            Track(uri = uri, fileName = fileName, title = null, album = null, durationMs = null)
        }

        trackMetaCache[uri] = CachedTrackMeta(
            uri = uri,
            fileName = track.fileName,
            title = track.title,
            album = track.album,
            durationMs = track.durationMs,
            metadataReady = hasAnyMetadata(track),
            lastModified = lastModified,
            sizeBytes = size
        )
        return track
    }

    fun enrichMetadataInBackground(
        playlists: List<PlaylistFolder>,
        onPlaylistUpdated: (PlaylistFolder) -> Unit
    ) {
        if (playlists.isEmpty()) return
        val cache = readCache()
        val trackMetaCache = cache.trackMeta.toMutableMap()
        val folderIndexCache = cache.folderIndexes.toMutableMap()

        playlists.forEach { playlist ->
            var changed = false
            val updatedTracks = playlist.tracks.map { track ->
                val file = resolveFile(track.uri) ?: return@map track
                val uri = track.uri
                val fileName = file.name ?: track.fileName
                val lastModified = file.lastModified()
                val size = file.length()
                val cached = trackMetaCache[uri]
                val cacheFresh = cached != null &&
                    cached.lastModified == lastModified &&
                    cached.sizeBytes == size &&
                    cached.metadataReady

                if (cacheFresh && cached != null) {
                    val hydrated = Track(
                        uri = cached.uri,
                        fileName = cached.fileName,
                        title = cached.title,
                        album = cached.album,
                        durationMs = cached.durationMs
                    )
                    if (hydrated != track) changed = true
                    return@map hydrated
                }

                val enriched = buildTrackWithRetriever(uri, fileName) ?: track
                trackMetaCache[uri] = CachedTrackMeta(
                    uri = uri,
                    fileName = enriched.fileName,
                    title = enriched.title,
                    album = enriched.album,
                    durationMs = enriched.durationMs,
                    metadataReady = hasAnyMetadata(enriched),
                    lastModified = lastModified,
                    sizeBytes = size
                )
                if (enriched != track) changed = true
                enriched
            }

            if (!changed) return@forEach
            folderIndexCache[playlist.folderUri]?.let { index ->
                folderIndexCache[playlist.folderUri] = index.copy(tracks = updatedTracks)
            }
            onPlaylistUpdated(playlist.copy(tracks = updatedTracks))
        }

        writeCache(
            ScannerCache(
                trackMeta = trackMetaCache,
                folderIndexes = folderIndexCache
            )
        )
    }

    private fun buildTrackWithRetriever(uri: String, fileName: String): Track? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(uri))
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            Track(
                uri = uri,
                fileName = fileName,
                title = title,
                album = album,
                durationMs = duration
            )
        } catch (_: Throwable) {
            null
        } finally {
            retriever.release()
        }
    }

    private fun resolveFile(trackUri: String): DocumentFile? {
        val uri = Uri.parse(trackUri)
        return DocumentFile.fromSingleUri(context, uri)
            ?: DocumentFile.fromTreeUri(context, uri)
    }

    private fun hasAnyMetadata(track: Track): Boolean {
        return !track.title.isNullOrBlank() || !track.album.isNullOrBlank() || (track.durationMs ?: 0L) > 0L
    }

    fun readState(directoryUri: String): PlaylistState? {
        val dir = resolveDirectory(Uri.parse(directoryUri)) ?: return null
        return readState(dir, context.contentResolver)
    }

    private fun readState(directory: DocumentFile, resolver: ContentResolver): PlaylistState? {
        val stateFile = directory.findFile(stateFileName) ?: return null
        return try {
            resolver.openInputStream(stateFile.uri)?.bufferedReader()?.use { reader ->
                json.decodeFromString<PlaylistState>(reader.readText())
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun writeState(directoryUri: String, state: PlaylistState) {
        val dir = resolveDirectory(Uri.parse(directoryUri)) ?: return
        val stateFile = dir.findFile(stateFileName)
            ?: dir.createFile("application/json", stateFileName)
            ?: return
        try {
            context.contentResolver.openOutputStream(stateFile.uri, "wt")?.bufferedWriter()?.use { writer ->
                writer.write(json.encodeToString(PlaylistState.serializer(), state))
            }
        } catch (_: Throwable) {
            // Best effort persistence into folder.
        }
    }

    private fun resolveDirectory(uri: Uri): DocumentFile? {
        return DocumentFile.fromTreeUri(context, uri)
            ?: DocumentFile.fromSingleUri(context, uri)
    }

    private fun cacheFile() = context.filesDir.resolve(cacheFileName)

    private fun readCache(): ScannerCache {
        val file = cacheFile()
        if (!file.exists()) return ScannerCache()
        return try {
            json.decodeFromString<ScannerCache>(file.readText())
        } catch (_: Throwable) {
            ScannerCache()
        }
    }

    private fun writeCache(cache: ScannerCache) {
        try {
            cacheFile().writeText(json.encodeToString(ScannerCache.serializer(), cache))
        } catch (_: Throwable) {
            // Best effort cache.
        }
    }
}
