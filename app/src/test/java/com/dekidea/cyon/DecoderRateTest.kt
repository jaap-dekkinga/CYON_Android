package com.dekidea.cyon

import com.dekidea.cyon.tuneurl.PcmDecoder
import org.junit.Assert.assertEquals
import org.junit.Test

class DecoderRateTest {
    @Test fun keepsReportedRate_whenTimestampsAgree() {
        // 0.5 s of 24 kHz audio, with a little jitter
        assertEquals(24_000, PcmDecoder.effectiveSampleRate(24_000, 12_100, 500_000))
    }

    @Test fun usesTimestamps_whenReportedRateIsDoubled() {
        // decoder claims 48 kHz but emits 24 kHz worth of samples per second
        assertEquals(24_000, PcmDecoder.effectiveSampleRate(48_000, 12_000, 500_000))
    }

    @Test fun usesTimestamps_whenMonoIsReportedAsStereo() {
        // mono 24 kHz split into "stereo" frames: half the frames per second
        assertEquals(12_000, PcmDecoder.effectiveSampleRate(24_000, 6_000, 500_000))
    }

    @Test fun ignoresUnusableInput() {
        assertEquals(44_100, PcmDecoder.effectiveSampleRate(44_100, 0, 500_000))
        assertEquals(44_100, PcmDecoder.effectiveSampleRate(44_100, 1_000, 0))
    }
}
