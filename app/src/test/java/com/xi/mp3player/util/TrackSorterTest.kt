package com.xi.mp3player.util

import com.xi.mp3player.model.SortType
import com.xi.mp3player.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackSorterTest {

    @Test
    fun `sort by file name is case-insensitive`() {
        val tracks = listOf(
            track(fileName = "b_track.mp3"),
            track(fileName = "A_track.mp3"),
            track(fileName = "c_track.mp3")
        )

        val sorted = TrackSorter.sortTracks(tracks, SortType.FILE_NAME)

        assertEquals(listOf("A_track.mp3", "b_track.mp3", "c_track.mp3"), sorted.map { it.fileName })
    }

    @Test
    fun `sort by album handles null as empty`() {
        val tracks = listOf(
            track(fileName = "1.mp3", album = "Zoo"),
            track(fileName = "2.mp3", album = null),
            track(fileName = "3.mp3", album = "alpha")
        )

        val sorted = TrackSorter.sortTracks(tracks, SortType.ALBUM)

        assertEquals(listOf("2.mp3", "3.mp3", "1.mp3"), sorted.map { it.fileName })
    }

    @Test
    fun `sort by title handles null as empty`() {
        val tracks = listOf(
            track(fileName = "1.mp3", title = "Beta"),
            track(fileName = "2.mp3", title = null),
            track(fileName = "3.mp3", title = "alpha")
        )

        val sorted = TrackSorter.sortTracks(tracks, SortType.TITLE)

        assertEquals(listOf("2.mp3", "3.mp3", "1.mp3"), sorted.map { it.fileName })
    }

    private fun track(
        fileName: String,
        title: String? = null,
        album: String? = null
    ) = Track(
        uri = "content://test/$fileName",
        fileName = fileName,
        title = title,
        album = album,
        durationMs = null
    )
}
