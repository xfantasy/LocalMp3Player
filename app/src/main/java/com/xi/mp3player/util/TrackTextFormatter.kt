package com.xi.mp3player.util

import com.xi.mp3player.model.PlaylistFolder
import com.xi.mp3player.model.Track

object TrackTextFormatter {
    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSec = ms / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        return "%02d:%02d".format(min, sec)
    }

    fun buildTrackSummaryLine(track: Track?, playlist: PlaylistFolder?): String {
        val album = track?.album?.takeIf { it.isNotBlank() } ?: playlist?.name ?: "-"
        val durationPart = track?.durationMs?.takeIf { it > 0 }?.let(::formatDuration) ?: "-"
        val formatPart = track?.fileName
            ?.substringAfterLast('.', "")
            ?.uppercase()
            ?.ifBlank { "-" } ?: "-"
        return listOf(album, durationPart, formatPart).joinToString(" . ")
    }
}
