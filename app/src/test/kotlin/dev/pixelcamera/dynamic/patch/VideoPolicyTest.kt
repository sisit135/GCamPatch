package dev.pixelcamera.dynamic.patch

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoPolicyTest {
    @Test fun bitrateMatchesUpstreamTiers() {
        assertEquals(35_000_000, VideoBitrate.HIGH.target(15_000_000, 1920, 1080, 30, Int.MAX_VALUE))
        assertEquals(70_000_000, VideoBitrate.HIGH.target(40_000_000, 3840, 2160, 30, Int.MAX_VALUE))
        assertEquals(150_000_000, VideoBitrate.ULTRA.target(50_000_000, 3840, 2160, 60, Int.MAX_VALUE))
        assertEquals(17_000_000, VideoBitrate.ULTRA.target(8_000_000, 1280, 720, 30, Int.MAX_VALUE))
    }

    @Test fun bitrateRespectsStockAndEncoderLimits() {
        assertEquals(40_000_000, VideoBitrate.STOCK.target(40_000_000, 3840, 2160, 60, 80_000_000))
        assertEquals(80_000_000, VideoBitrate.ULTRA.target(40_000_000, 3840, 2160, 60, 80_000_000))
        assertEquals(55_000_000, VideoBitrate.HIGH.target(55_000_000, 1920, 1080, 60, 80_000_000))
        assertEquals(0, VideoBitrate.HIGH.target(0, 1920, 1080, 30, 80_000_000))
    }
}
