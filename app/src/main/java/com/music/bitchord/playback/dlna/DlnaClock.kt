package com.music.bitchord.playback.dlna

/** Monotonic clock between renderer samples. Never include time spent paused. */
internal class DlnaClock {
    private var anchor = 0L
    private var at = 0L
    private var running = false
    private var lastSample = -1L
    private var paused: Long? = null
    private var resumedAt: Long? = null
    private var ignoreUntil = 0L

    fun position(now: Long): Long =
        anchor + if (running) (now - at).coerceAtLeast(0L) else 0L

    fun reset(ms: Long, now: Long) {
        anchor = ms.coerceAtLeast(0L)
        at = now
        running = false
        lastSample = -1L
        paused = null
        resumedAt = null
        ignoreUntil = 0L
    }

    fun seek(ms: Long, now: Long, playing: Boolean) {
        reset(ms, now)
        running = playing
        if (!playing) paused = anchor
        ignoreUntil = now + 1500L
    }

    fun pause(now: Long) {
        if (paused == null) paused = position(now)
        anchor = paused ?: anchor
        at = now
        running = false
        resumedAt = null
    }

    fun resume(now: Long) {
        if (running) return
        if (paused != null) resumedAt = now
        at = now
        running = true
    }

    // Returns a one-shot correction only for a verified jump after a local resume.
    fun update(now: Long, playing: Boolean, sample: Long?): Long? {
        val expected = position(now)
        val resume = resumedAt
        val hold = paused
        if (hold != null && resume == null && !playing) return null
        if (resume != null && hold != null && now - resume < 6000L) {
            if (!playing || sample == null || sample <= 0L || sample == lastSample) return null
            if (kotlin.math.abs(sample - expected) > 3000L) {
                seek(expected, now, true)
                return expected
            }
        }
        paused = null
        resumedAt = null
        if (now >= ignoreUntil && sample != null && sample > 0L && sample != lastSample) {
            anchor = sample
            lastSample = sample
        } else {
            anchor = expected
        }
        at = now
        running = playing
        return null
    }

    companion object {
        fun flacDuration(header: Int, low: Int): Long {
            val hz = header ushr 12
            val samples = ((header.toLong() and 15L) shl 32) or (low.toLong() and 0xffffffffL)
            return if (hz > 0) samples * 1000L / hz else 0L
        }
    }
}
