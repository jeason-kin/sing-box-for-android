package io.nekohasekai.sfa.compose.glass

import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test

class TabletLayoutTest {
    private fun window(
        w: Int,
        h: Int,
    ) = RouteLayout(w.dp, h.dp)

    @Test fun previewSizesAndSmallWindows() {
        for ((width, height) in listOf(390 to 844, 360 to 580, 540 to 800, 480 to 560, 599 to 400)) {
            val w = window(width, height)
            assertFalse(w.rail)
            assertFalse(w.inlineForm)
            assertFalse(w.tablet)
            assertEquals(98.dp, w.bottom)
        }
        val portrait = window(800, 1280)
        assertTrue(portrait.portrait && portrait.inlineForm)
        assertEquals(84.dp, portrait.navHeight)
        assertEquals(40.dp, portrait.gutter)
        assertTrue(window(740, 760).compactPortrait)
        val landscape = window(1280, 800)
        assertTrue(landscape.rail && landscape.split && landscape.inlineForm)
        assertEquals(0.dp, landscape.bottom)
        assertEquals(374.dp, landscape.navHeight)
        val small = window(915, 412)
        assertTrue(small.split && small.tiny)
        assertEquals(290.dp, small.navHeight)
    }

    @Test fun orientationAndWidthAreIndependent() {
        assertTrue(window(600, 600).portrait)
        assertTrue(window(840, 1024).portrait)
        assertTrue(window(600, 599).rail)
        assertFalse(window(739, 510).inlineForm)
        assertTrue(window(740, 510).inlineForm)
        assertFalse(window(839, 630).split)
        assertTrue(window(840, 630).split)
        assertFalse(window(800, 876).compactPortrait)
        assertTrue(window(800, 875).compactPortrait)
    }

    @Test fun slideUsesDepthBeforeTabAndMovesOnlyForAnImport() {
        val home = Destination(Page.Main, 0, 0, true)
        val settings = home.copy(tab = 3)
        val form = settings.copy(page = Page.Add, depth = 1)
        val auth = form.copy(page = Page.Auth, depth = 2)
        assertEquals(640, home.durationTo(settings))
        assertEquals(585, settings.durationTo(form))
        assertEquals(585, auth.durationTo(form))
        assertEquals(1, home.directionTo(settings))
        assertEquals(-1, settings.directionTo(home))
        assertEquals(1, form.directionTo(auth))
        assertEquals(-1, auth.directionTo(form))
        assertEquals(-1, form.directionTo(home.copy(empty = false)))
        assertEquals(1, home.directionTo(home.copy(empty = false)))
        assertEquals(0, settings.directionTo(settings.copy(empty = false)))
        assertEquals(1.75f, playbackRate(600f), 0f)
        assertEquals(1.5f, playbackRate(270f), 0f)
        assertEquals(1f, playbackRate(80f), 0f)
    }

    @Test fun inlineFormKeepsDraftWhenReturningFromAuthentication() {
        val ui = Controls()
        ui.fillExample()
        ui.auto = false
        ui.auth()
        ui.back()
        assertEquals(Page.Main, ui.page)
        assertEquals(EXAMPLE, ui.url)
        assertFalse(ui.auto)
    }

    @Test fun reducedMotionSettlesWithoutResidualVelocity() {
        val lens = Water(0)
        lens.advance(3.0, true, .016)
        lens.snap(2.0)
        assertEquals(2.0, lens.x, 0.0)
        assertFalse(lens.advance(2.0, false, .016))
        assertEquals(0.0, lens.lift, 0.0)
        assertEquals(0.0, lens.deform, 0.0)
    }

    @Test fun slidesNeverExposeAGapInEitherDirection() {
        for (d in listOf(1, -1)) {
            for (size in listOf(389, 390, 723, 1280, 2561)) {
                for (step in 0..1000) {
                    val progress = step / 1000f
                    val old = pageShift(size, d, progress, true)
                    val next = pageShift(size, d, progress, false)
                    assertEquals(size * d, next - old)
                }
                assertEquals(0, pageShift(size, d, 1f, false))
                assertEquals(0, pageShift(size, d, 0f, true))
            }
        }
    }

    @Test fun lensReversalPreservesMomentumAndSettlesAtTheLatestTab() {
        val lens = Water(0)
        repeat(5) { lens.advance(3.0, false, .016) }
        val start = lens.x
        lens.advance(0.0, false, .001)
        assertTrue(lens.x > start)
        repeat(120) { lens.advance(1.0, false, .016) }
        assertEquals(1.0, lens.x, 0.0)
        assertEquals(0.0, lens.deform, 0.0)
    }

    @Test fun segmentReachesTheDestinationBeforeItsShapeSettles() {
        val start = SegmentLens(0f)
        assertEquals(start, segmentAt(start, 2f, 0f))
        assertEquals(SegmentLens(1.24f, 1.075f, .966f), segmentAt(start, 2f, .32f))
        assertEquals(SegmentLens(2f, 1.006f, .998f), segmentAt(start, 2f, .69f))
        assertEquals(SegmentLens(2f), segmentAt(start, 2f, 1f))
        val held = SegmentLens(1.7f, 1.035f, 1.02f)
        assertEquals(held, segmentAt(held, 0f, 0f))
        assertEquals(.646f, segmentAt(held, 0f, .32f).position, .00001f)
        assertEquals(SegmentLens(0f), segmentAt(held, 0f, 1f))
    }
}
