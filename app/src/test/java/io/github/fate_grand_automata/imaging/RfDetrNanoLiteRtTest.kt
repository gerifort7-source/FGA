package io.github.fate_grand_automata.imaging

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RfDetrNanoLiteRtTest {
    @Test
    fun fullHdLandscapeUsesTwoOverlappingTiles() {
        assertEquals(
            listOf(0, 840),
            RfDetrNanoLiteRt.tileStarts(sourceWidth = 1920, tileSize = 1080)
        )
    }

    @Test
    fun wideNordGameplayUsesThreeTilesAndCoversRightWing() {
        val starts = RfDetrNanoLiteRt.tileStarts(sourceWidth = 2048, tileSize = 916)

        assertEquals(listOf(0, 566, 1132), starts)
        assertEquals(2048, starts.last() + 916)
    }

    @Test
    fun squareInputUsesOneTile() {
        assertEquals(
            listOf(0),
            RfDetrNanoLiteRt.tileStarts(sourceWidth = 384, tileSize = 384)
        )
    }

    @Test
    fun sigmoidIsNumericallyStableForTypicalLogits() {
        assertEquals(0.5f, RfDetrNanoLiteRt.sigmoid(0f), 0.0001f)
        assertTrue(RfDetrNanoLiteRt.sigmoid(4f) > 0.98f)
        assertTrue(RfDetrNanoLiteRt.sigmoid(-4f) < 0.02f)
    }
}
