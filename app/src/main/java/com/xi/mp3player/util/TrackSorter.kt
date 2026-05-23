package com.xi.mp3player.util

import com.xi.mp3player.model.SortType
import com.xi.mp3player.model.Track

object TrackSorter {
    fun sortTracks(tracks: List<Track>, sortType: SortType): List<Track> {
        return when (sortType) {
            SortType.FILE_NAME -> tracks.sortedBy { it.fileName.lowercase() }
            SortType.ALBUM -> tracks.sortedBy { (it.album ?: "").lowercase() }
            SortType.TITLE -> tracks.sortedBy { (it.title ?: "").lowercase() }
        }
    }
}
