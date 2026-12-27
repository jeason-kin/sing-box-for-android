package io.nekohasekai.sfa.compose.glass

import org.junit.Assert.*
import org.junit.Test

class OpticsTest {
    private fun map(
        left: Int,
        right: Int = left,
    ) = LightMap(
        IntArray(LightMap.SIDE * LightMap.SIDE) {
            if (it % LightMap.SIDE < LightMap.SIDE / 2) left else right
        },
    )

    @Test fun thresholdsMatchPrototypeDuringScroll() {
        fun light(
            luma: Int,
            previous: Boolean,
        ) = map(luma).contrast(0f, 0f, 1f, 1f, false, previous).light
        assertTrue(light(132, false))
        assertFalse(light(133, false))
        assertTrue(light(151, true))
        assertFalse(light(152, true))
    }

    @Test fun localContrastTracksPhotoCoordinatesAndMixedLighting() {
        val scene = map(40, 220)
        assertEquals(Contrast(true), scene.contrast(0f, 0f, .5f, 1f, false, false))
        assertEquals(Contrast(false), scene.contrast(.5f, 0f, .5f, 1f, false, false))
        assertEquals(Contrast(true, true), scene.contrast(0f, 0f, 1f, 1f, false, false))
        assertEquals(Contrast(false, true), scene.contrast(.25f, 0f, .75f, 1f, false, false))
        assertEquals(Contrast(true, true), scene.contrast(.5f, 0f, .5f, 1f, true, false))
    }

    @Test fun offScreenSurfacesClampToWallpaperEdges() {
        val image = map(15, 235)
        assertEquals(Contrast(true), image.contrast(-2f, -1f, .5f, .8f, false, false))
        assertEquals(Contrast(false), image.contrast(1.1f, 2f, 1f, .5f, false, true))
    }

    @Test fun highlightAndPhotoStayInsideTheSameDrop() {
        for (i in 0..3) assertEquals(50f + 100 * i, dropCenter(i.toFloat(), 0f, 0f), .001f)
        assertEquals(53.95f, dropCenter(0f, 1f, 1f), .001f)
        assertEquals(346.05f, dropCenter(3f, -1f, 1f), .001f)
    }
}
