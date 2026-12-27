package io.github.fate_grand_automata.imaging

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FcMobileLandscapeProfileTest {
    @Test
    fun acceptsReferenceResolution() {
        assertTrue(FcMobileLandscapeProfile.isCompatibleLandscape(2048, 916))
    }

    @Test
    fun acceptsOnePlusFullResolutionWithSameAspectRatio() {
        assertTrue(FcMobileLandscapeProfile.isCompatibleLandscape(2772, 1240))
    }

    @Test
    fun rejectsPortraitFrames() {
        assertFalse(FcMobileLandscapeProfile.isCompatibleLandscape(1240, 2772))
    }

    @Test
    fun rejectsUncalibratedAspectRatio() {
        assertFalse(FcMobileLandscapeProfile.isCompatibleLandscape(1920, 1080))
    }
}
