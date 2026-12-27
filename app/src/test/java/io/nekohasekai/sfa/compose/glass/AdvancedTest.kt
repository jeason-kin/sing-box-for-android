package io.nekohasekai.sfa.compose.glass

import io.nekohasekai.sfa.compose.screen.tools.MaxRuntimeOption
import org.junit.Assert.*
import org.junit.Test

class AdvancedTest {
    @Test fun remoteAddressPreservesTlsAndUsesStoredHttpFormat() {
        assertEquals("example.org:9090", serverAddress(" http://example.org:9090/ "))
        assertEquals("https://example.org/api", serverAddress("https://example.org/api/"))
        assertEquals("[::1]:9090", serverAddress("[::1]:9090"))
    }

    @Test fun remoteAddressRejectsAmbiguousHostsAndEmbeddedCredentials() {
        for (value in listOf("", "https://", "ftp://example.org", "a b", "a:", "host:0", "host:65536", "user:pass@host", "host#key")) {
            assertNull(value, serverAddress(value))
        }
    }

    @Test fun serverDraftDoesNotSubmitTheExampleOrForgetTypedContent() {
        val draft = ServerDraft()
        draft.load(-1)
        assertTrue(draft.ready)
        assertFalse(draft.dirty)
        draft.url = "https://server.example.invalid"
        draft.probeServer()
        assertTrue(draft.message.isNotBlank())
        assertFalse(draft.saving)
        draft.probe = "可用"
        draft.resetProbe()
        assertEquals("未检查", draft.probe)
        draft.load(-1)
        assertTrue(draft.dirty)
        assertEquals("https://server.example.invalid", draft.url)
    }

    @Test fun networkTestRequiresHttpAndValidPort() {
        assertTrue(validTestAddress("https://example.org:443/test?a=b"))
        assertTrue(validTestAddress("http://localhost/test"))
        for (invalid in listOf("", "example.org", "http://", "http://a b", "https://host:66000", "file:///test")) {
            assertFalse(invalid, validTestAddress(invalid))
        }
        assertEquals(listOf(10, 30, 60), MaxRuntimeOption.entries.map { it.seconds })
    }
}
