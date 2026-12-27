package io.nekohasekai.sfa.compose.glass

import io.nekohasekai.sfa.compose.screen.dashboard.TrafficHistory
import org.junit.Assert.*
import org.junit.Test

class KinRouteTest {
    @Test fun waterMatchesPrototypeDuringSwipeAndRelease() {
        val water = Water(0)
        // Reference coordinates from docs/design/KinRoute.html, 400 × 60 viewBox.
        val positions = mapOf(1 to 61.59269624665, 20 to 345.8599193946, 60 to 350.0, 68 to 314.6811197028, 99 to 150.7639649349)
        for (frame in 1..180) {
            val i = frame - 1
            val destination =
                when {
                    i < 60 -> 3.0
                    i < 90 -> 3.0 - (i - 60) * 4.0 / 60
                    i < 120 -> 1.0
                    else -> 0.0
                }
            water.advance(destination, i in 60..89, 1.0 / 60)
            positions[frame]?.let { assertEquals(it, 50 + water.x * 100 - water.deform * 1.7, 1e-6) }
        }
        assertEquals(0.0, water.x, 0.0)
        assertEquals(0.0, water.velocity, 0.0)
        assertEquals(0.0, water.lift, 0.0)
    }

    @Test fun releaseSettlesAtDifferentRefreshRates() {
        for (hz in listOf(60, 90, 120)) {
            val water = Water(3)
            repeat(hz) { water.advance(1.5, true, 1.0 / hz) }
            assertEquals(1.0, water.lift, 0.0)
            repeat(hz) { water.advance(2.0, false, 1.0 / hz) }
            assertEquals(2.0, water.x, 0.0)
            assertEquals(0.0, water.deform, 0.0)
        }
    }

    @Test fun chartUsesRealElapsedTimeIncludingGapsAndRingWrap() {
        var t = 3580L
        val history = TrafficHistory { t }
        history.add(40f, 5f)
        t += 60
        history.add(8f, 2f)
        assertEquals(8f, history.samples(0).sumOf { it.first.toDouble() }.toFloat())
        assertEquals(40f to 5f, history.samples(1)[47])
        assertEquals(8f to 2f, history.samples(2).last())
        t += 3600
        assertTrue(history.samples(2).all { it == 0f to 0f })
        history.add(7f, 4f)
        history.clear()
        assertTrue(history.samples(0).all { it == 0f to 0f })
    }

    @Test fun authenticationReturnsToTheCallingFormAndKeepsItsDraft() {
        val ui = Controls()
        ui.navigate(3)
        ui.add()
        ui.url = "https://sub.example/list"
        ui.name = "Test"
        ui.auto = false
        ui.auth()
        ui.back()
        assertEquals(Page.Add, ui.page)
        assertEquals("https://sub.example/list", ui.url)
        assertEquals("Test", ui.name)
        assertFalse(ui.auto)
        ui.saved()
        assertEquals(Page.Main, ui.page)
        assertEquals(0, ui.tab)
        assertEquals("", ui.url)
        assertEquals("", ui.name)
        assertTrue(ui.auto)
    }

    @Test fun exampleBackClosesTheSheetThenReturnsHomeThenExits() {
        val ui = Controls()
        ui.sample = true
        ui.navigate(2, 1)
        ui.panel = Panel.Connection
        ui.back()
        assertNull(ui.panel)
        assertEquals(1, ui.section)
        ui.back()
        assertEquals(0, ui.tab)
        assertTrue(ui.sample)
        ui.back()
        assertFalse(ui.sample)
    }

    @Test fun validateInputsBeforeLaunchingBrowserOrCreatingProfile() {
        assertTrue(validLogin("https://login.tailscale.com/a/abc-123_"))
        assertFalse(validLogin("https://login.tailscale.com.evil.test/a/abc"))
        assertFalse(validLogin("https://login.tailscale.com/a/abc?next=elsewhere"))
        assertEquals("sub.example", subscriptionHost("https://sub.example/list?token=123"))
        assertNull(subscriptionHost("http://sub.example"))
        assertNull(subscriptionHost("https://user:password@sub.example"))
    }
}
