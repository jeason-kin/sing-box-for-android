package io.nekohasekai.sfa.compose.glass

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import io.nekohasekai.sfa.compose.model.Connection
import io.nekohasekai.sfa.compose.model.ProcessInfo
import io.nekohasekai.sfa.compose.navigation.NewProfileArgs
import io.nekohasekai.sfa.compose.screen.dashboard.CardGroup
import io.nekohasekai.sfa.compose.screen.dashboard.DashboardUiState
import io.nekohasekai.sfa.compose.screen.log.LogEntryData
import io.nekohasekai.sfa.compose.screen.log.LogLevel
import io.nekohasekai.sfa.compose.screen.log.ProcessedLogEntry
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun optionsRejectInvalidIntervalsAndHeaderInjection() {
        val defaults = SubscriptionOptions()
        assertEquals("每 24 小时", defaults.intervalLabel)
        assertEquals("每 15 分钟", defaults.copy(minutes = "15").intervalLabel)
        assertNull(defaults.copy(minutes = "15", agent = "a".repeat(256)).error)
        for (invalid in listOf("14", "-1", "1.5", "", "15a", "2147483648")) {
            assertNotNull(defaults.copy(minutes = invalid).error)
        }
        for (agent in listOf("a\nb", "a\rb", "a".repeat(257))) {
            assertNotNull(defaults.copy(agent = agent).error)
        }
    }

    @Test fun optionsHaveTheirOwnCancelAndCommitBoundaries() {
        val ui = Controls()
        ui.add()
        ui.name = "draft"
        ui.options()
        ui.optionDraft = SubscriptionOptions(minutes = "14")
        ui.acceptOptions()
        assertEquals(Page.Options, ui.page)
        assertTrue(ui.optionError.isNotEmpty())
        ui.back()
        assertEquals(Panel.Discard, ui.panel)
        ui.discard()
        assertEquals(Page.Add, ui.page)
        assertEquals("draft", ui.name)
        assertEquals(SubscriptionOptions(), ui.source)
        ui.options()
        val valid = SubscriptionOptions(false, "custom", "45")
        ui.optionDraft = valid
        ui.acceptOptions()
        assertEquals(valid, ui.source)
        assertEquals(Page.Add, ui.page)
        ui.saved()
        assertFalse(ui.dirty)
        assertEquals(SubscriptionOptions(), ui.source)
    }

    @Test fun importDoesNotReplaceDraftOrStoreSecretsInNavigation() {
        val state = SavedStateHandle()
        val ui = Controls(state)
        ui.open(Page.Imports)
        val url = "https://example.org/private"
        ui.beginImport(NewProfileArgs("test", url))
        assertEquals(url, ui.url)
        assertFalse(ui.source.ordinary)
        ui.beginImport(NewProfileArgs("other", "https://example.org/other"))
        assertEquals(Panel.Message, ui.panel)
        assertEquals(url, ui.url)
        assertEquals("test", ui.name)
        assertEquals("", Controls(state).url)
        assertFalse(state.keys().any { state.get<Any>(it).toString().contains(url) })
    }

    @Test fun localCreationPopsOnlyTheImportFlow() {
        val ui = Controls()
        ui.navigate(3)
        ui.open(Page.Profiles)
        ui.open(Page.Imports)
        ui.beginImport(NewProfileArgs("file", qrsData = byteArrayOf(2, 3)))
        assertEquals(Page.Create, ui.page)
        ui.localCreated()
        assertNull(ui.importData)
        assertEquals("", ui.localName)
        assertEquals(Page.Profiles, ui.page)
        assertEquals(3, ui.tab)
    }

    @Test fun connectionDeepLinkAndCloseConfirmationAreReversible() {
        val ui = Controls()
        ui.openRoot("connections/detail/abc")
        assertEquals("abc", ui.connectionId)
        assertEquals(Page.Connection, ui.page)
        ui.show(Panel.CloseOne)
        ui.back()
        assertEquals(Page.Connection, ui.page)
        ui.back()
        assertEquals(Page.Main, ui.page)
        assertEquals(2, ui.tab)
        assertEquals(1, ui.section)
    }

    @Test fun destinationAndTypedSearchCanBeCombined() {
        val c =
            Connection(
                "1",
                "tun-in",
                "tun",
                4,
                "tcp",
                "192.0.2.1:8080",
                "192.0.2.2:443",
                "example.org",
                "example.org:443",
                "tls",
                "",
                "",
                1L,
                null,
                0L,
                0L,
                1L,
                2L,
                "default",
                "HK",
                "selector",
                listOf("Proxy", "HK"),
                ProcessInfo(1L, 2, "user", "/app", listOf("com.example.browser")),
            )
        assertTrue(c.performSearch(":443 network:TCP package:browser"))
        assertTrue(c.performSearch("example.org:443 chain:proxy"))
        assertTrue(c.performSearch("BROWSER 443"))
        assertFalse(c.performSearch("network:udp"))
        assertFalse(c.performSearch("example.org:80"))
    }

    @Test fun logSelectionUsesIdsAndKeepsDisplayOrder() {
        val logs =
            listOf(42L, 15L, 99L).map {
                ProcessedLogEntry(it, LogEntryData(LogLevel.INFO, "raw"), AnnotatedString("line $it"))
            }
        assertEquals("line 42\nline 99", selectedText(logs, setOf(99L, 42L)))
        assertEquals("", selectedText(logs, setOf(5L)))
        assertEquals("line 42\nline 15\nline 99", selectedText(logs, emptySet()))
    }

    @Test fun dashboardDefaultsAndLandscapeNodeWidthMatchPrototype() {
        val dash = DashboardUiState()
        assertEquals(setOf(CardGroup.ClashMode, CardGroup.Chart), dash.visibleCards)
        assertEquals(CardGroup.entries.toSet(), dash.cardOrder.toSet())
        assertEquals(CardGroup.entries.size, dash.cardOrder.size)
        val layout = RouteLayout(1280.dp, 800.dp)
        assertTrue(layout.contentLimit(Destination(Page.Main, 1, 0, false)) >= layout.width - layout.railSpace)
    }
}
