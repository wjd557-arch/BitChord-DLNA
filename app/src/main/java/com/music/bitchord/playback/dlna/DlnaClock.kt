package com.music.bitchord.playback.dlna

/** Monotonic clock between renderer samples. Never include time spent paused. */
internal class DlnaClock {
    private var anchor = 0L
    private var at = 0L
    private var running = false
    private var lastSample = -1L
    private var ignoreUntil = 0L

    fun position(now: Long): Long =
        anchor + if (running) (now - at).coerceAtLeast(0L) else 0L

    fun reset(ms: Long, now: Long, playing: Boolean = false) {
        anchor = ms.coerceAtLeast(0L)
        at = now
        running = playing
        lastSample = -1L
        ignoreUntil = 0L
    }

    fun seek(ms: Long, now: Long, playing: Boolean) {
        reset(ms, now, playing)
        ignoreUntil = now + 1500L
    }

    fun update(now: Long, playing: Boolean, sample: Long?) {
        val measured = sample != null && sample > 0L && sample != lastSample && now >= ignoreUntil
        if (measured && sample != null) {
            anchor = sample
            lastSample = sample
        } else {
            anchor = position(now)
        }
        at = now
        running = playing
    }

    fun duration(renderer: Long, flac: Long, metadata: Long, hint: Long): Long =
        listOf(renderer, flac, metadata, hint).firstOrNull { it > 0L } ?: 0L

    companion object {
        fun flacDuration(header: Int, low: Int): Long {
            val hz = header ushr 12
            val samples = ((header.toLong() and 15L) shl 32) or (low.toLong() and 0xffffffffL)
            return if (hz > 0) samples * 1000L / hz else 0L
        }
    }
}
