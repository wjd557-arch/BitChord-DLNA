package com.music.bitchord.playback.dlna

import org.junit.Assert.assertEquals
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
        c.update(2500, false, null)
        c.update(30000, false, null)
        assertEquals(21500L, c.position(62500))
        c.update(62500, true, null)
        assertEquals(22000L, c.position(63000))
        c.update(63500, true, 22000)
        assertEquals(22000L, c.position(63500))
    }

    @Test fun durationUsesMeasuredTimeBeforeCatalog() {
        val c = DlnaClock()
        assertEquals(201000L, c.duration(201000,200000,199000,198000))
        assertEquals(200000L, c.duration(0,200000,199000,198000))
        assertEquals(198000L, c.duration(0,0,-1,198000))
        assertEquals(0L, c.duration(0,0,0,0))
    }

    @Test fun pausedSeekAndNewTrack() {
        val c = DlnaClock()
        c.update(1000, false, null)
        c.seek(35000, 2000, false)
        c.update(9000, true, null)
        assertEquals(35500L, c.position(9500))
        c.reset(0,10000)
        assertEquals(0L,c.position(11000))
    }

    @Test fun flacSampleCount() {
        assertEquals(180000L, DlnaClock.flacDuration(44100 shl 12, 44100 * 180))
        assertEquals(0L, DlnaClock.flacDuration(0, 0))
    }
}
