package com.xi.mp3player.util

import com.xi.mp3player.model.PlaylistFolder
import com.xi.mp3player.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackTextFormatterTest {

    @Test
    fun `formatDuration formats minutes and seconds`() {
        assertEquals("00:00", TrackTextFormatter.formatDuration(0L))
        assertEquals("00:01", TrackTextFormatter.formatDuration(1_000L))
        assertEquals("03:28", TrackTextFormatter.formatDuration(208_000L))
    }

    @Test
    fun `buildTrackSummaryLine contains album duration and extension`() {
        val playlist = PlaylistFolder(
            id = "p1",
            name = "Music",
            folderUri = "content://playlist/p1",
            tracks = emptyList()
        )
        val track = Track(
            uri = "content://track/1",
            fileName = "hello.mp3",
            title = "Hello",
            album = "Adele",
            durationMs = 208_000L
        )

        val summary = TrackTextFormatter.buildTrackSummaryLine(track, playlist)

        assertEquals("Adele . 03:28 . MP3", summary)
    }

    @Test
    fun `buildTrackSummaryLine falls back when data missing`() {
        val playlist = PlaylistFolder(
            id = "p1",
            name = "AudioBook",
            folderUri = "content://playlist/p1",
            tracks = emptyList()
        )
        val track = Track(
            uri = "content://track/1",
            fileName = "chapter01",
            title = null,
            album = null,
            durationMs = null
        )

        val summary = TrackTextFormatter.buildTrackSummaryLine(track, playlist)

        assertEquals("AudioBook . - . -", summary)
    }
}
