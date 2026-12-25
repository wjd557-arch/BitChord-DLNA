package com.music.bitchord.playback.dlna

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DlnaClockTest {
    @Test fun missingTimesDoNotRewind() {
        val c = DlnaClock()
        c.update(1000, true, null)
        c.update(2000, true, 0)
        c.update(6000, true, null)
        assertEquals(5500L, c.position(6500))
    }

    @Test fun repeatedSamplesAndLongPause() {
        val c = DlnaClock()
        c.update(1000, true, 20000)
        c.update(2000, true, 20000)
        c.pause(2500)
        c.update(30000, false, 48000)
        assertEquals(21500L, c.position(62500))
        c.resume(62500)
        assertEquals(22000L, c.position(63000))
        assertNull(c.update(63500, true, 22000))
    }

    @Test fun jumpIsCorrectedOnlyOnce() {
        val c = DlnaClock()
        c.update(1000, true, 10000)
        c.pause(1200)
        c.resume(31200)
        assertEquals(11000L, c.update(32000, true, 41000) ?: -1L)
        assertNull(c.update(32500, true, 41500))
        assertEquals(11500L, c.position(32500))
    }

    @Test fun pausedSeekAndNewTrack() {
        val c = DlnaClock()
        c.pause(1000)
        c.seek(35000, 2000, false)
        c.resume(9000)
        assertEquals(35500L, c.position(9500))
        c.reset(0,10000)
        assertEquals(0L,c.position(11000))
    }

    @Test fun flacSampleCount() {
        assertEquals(180000L, DlnaClock.flacDuration(44100 shl 12, 44100 * 180))
        assertEquals(0L, DlnaClock.flacDuration(0, 0))
    }
}
