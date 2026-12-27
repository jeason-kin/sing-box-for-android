package io.nekohasekai.sfa.compose.glass

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.*
import org.junit.Test

class RoutesTest {
    @Test fun nestedDetailsReturnToTheOriginalTabAndFilters() {
        val ui = Controls()
        ui.navigate(2, 1)
        ui.query = "hk"
        ui.sorted = true
        ui.show(Panel.More)
        ui.open(Page.Tools)
        ui.open(Page.Reports)
        ui.open(Page.Reports)
        assertEquals(2, ui.depth)
        assertNull(ui.panel)
        ui.back()
        assertEquals(Page.Tools, ui.page)
        ui.back()
        assertEquals(Page.Main, ui.page)
        assertEquals(2, ui.tab)
        ui.back()
        assertFalse(ui.handlesBack)
        ui.navigate(2)
        assertEquals(1, ui.section)
        assertEquals("hk", ui.query)
        assertTrue(ui.sorted)
    }

    @Test fun cancellingDeletionReturnsToTheSameProfileMenu() {
        val ui = Controls()
        ui.navigate(3)
        ui.open(Page.Profiles)
        ui.profileMenu(42)
        ui.show(Panel.DeleteProfile)
        ui.show(Panel.DeleteProfile)
        ui.back()
        assertEquals(Panel.ProfileMenu, ui.panel)
        assertEquals(42L, ui.menuProfileId)
        ui.back()
        assertNull(ui.menuProfileId)
        assertEquals(Page.Profiles, ui.page)
        ui.back()
        assertEquals(3, ui.tab)
    }

    @Test fun discardingAuthDoesNotClearTheSubscriptionDraft() {
        val ui = Controls()
        ui.open(Page.Profiles)
        ui.add()
        ui.url = "https://example.org/private"
        ui.auth()
        ui.device = "private"
        ui.back()
        assertEquals(Panel.Discard, ui.panel)
        ui.discard()
        assertEquals(Page.Add, ui.page)
        assertEquals("", ui.device)
        ui.back()
        ui.back()
        assertEquals("https://example.org/private", ui.url)
        ui.back()
        ui.discard()
        assertEquals(Page.Profiles, ui.page)
        assertFalse(ui.dirty)
    }

    @Test fun inlineFormAndWallpaperPreviewAreCancelledIndependently() {
        val ui = Controls()
        ui.name = "draft"
        ui.show(Panel.More)
        ui.show(Panel.Paper)
        ui.previewPaper = Paper(id = 3)
        ui.back()
        assertNull(ui.panel)
        assertNull(ui.previewPaper)
        assertTrue(ui.handlesBack)
        ui.back()
        assertEquals(Panel.Discard, ui.panel)
        ui.discard()
        assertFalse(ui.handlesBack)
    }

    @Test fun restorationKeepsNavigationButNeverWritesSecretsToTheBundle() {
        val state = SavedStateHandle()
        val original = Controls(state)
        original.navigate(3, 1)
        original.open(Page.Profiles)
        original.add()
        original.url = "https://example.org/private"
        original.auth()
        original.device = "secret"
        assertEquals(setOf("tab", "section", "path"), state.keys())
        val ui = Controls(state)
        assertEquals(Page.Auth, ui.page)
        assertEquals("", ui.url)
        assertEquals("", ui.device)
        ui.back()
        assertEquals(Page.Add, ui.page)
        ui.back()
        assertEquals(Page.Profiles, ui.page)
        ui.back()
        assertEquals(3, ui.tab)
        assertEquals(1, ui.section)
    }

    @Test fun transientConnectionSnapshotIsDroppedAfterProcessDeath() {
        val state = SavedStateHandle()
        val ui = Controls(state)
        ui.navigate(2, 1)
        ui.detail = listOf("server" to "private")
        ui.open(Page.Connection)
        val restored = Controls(state)
        assertEquals(Page.Main, restored.page)
        assertEquals(2, restored.tab)
        assertTrue(restored.detail.isEmpty())
    }

    @Test fun remoteSessionNeverTakesTheEmptyLocalSetupPath() {
        val local =
            Model(
                io.nekohasekai.sfa.compose.screen.dashboard
                    .DashboardUiState(),
            )
        assertTrue(local.empty)
        assertFalse(local.copy(remoteName = "test").empty)
    }

    @Test fun legacyRouteNamesResolveToTheSingleRoot() {
        val ui = Controls()
        ui.openRoot("settings")
        ui.openRoot("tools")
        assertEquals(Page.Tools, ui.page)
        ui.back()
        assertEquals(3, ui.tab)
        ui.openRoot("groups")
        assertEquals(1, ui.tab)
        ui.openRoot("connections")
        assertEquals(2, ui.tab)
        assertEquals(1, ui.section)
        ui.openRoot("log")
        assertEquals(2, ui.section)
        ui.openRoot("dashboard")
        assertFalse(ui.handlesBack)
    }

    @Test fun onlyAnExplicitActivityReselectionResetsItsSection() {
        val state = SavedStateHandle()
        val ui = Controls(state)
        ui.navigate(2, 2)
        ui.selectTab(3)
        ui.selectTab(2)
        assertEquals(2, ui.section)
        ui.selectTab(2)
        assertEquals(0, ui.section)
        assertEquals(0, Controls(state).section)
    }
}
