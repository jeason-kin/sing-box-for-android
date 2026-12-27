package io.nekohasekai.sfa.compose.glass

import io.nekohasekai.sfa.compose.screen.tools.*
import org.junit.Assert.*
import org.junit.Test

class TransferTest {
    private val mac =
        TailscalePeerData(
            "id",
            "stable",
            "Office",
            "office.example.org",
            "macOS",
            listOf("100.64.0.2"),
            listOf("host key"),
            true,
            false,
            true,
            false,
            false,
            true,
            0,
            0,
            0,
            0,
            true,
        )
    private val self = mac.copy(id = "self", stableID = "self")

    private fun endpoint(vararg peers: TailscalePeerData) =
        TailscaleEndpointData(
            "work",
            "Running",
            "",
            "",
            "",
            "",
            self,
            null,
            listOf(TailscaleUserGroupData(1L, "user", "", "", peers.toList())),
            false,
            true,
            0,
            0,
            0,
        )

    @Test fun receiverListKeepsIdentityAndPrioritizesOnlinePeers() {
        val offline = mac.copy(stableID = "off", online = false)
        val blocked = mac.copy(stableID = "blocked", canReceiveFiles = false)
        val ep = endpoint(self, offline, blocked, mac, mac.copy(id = "alias"), mac.copy(stableID = ""))
        assertEquals(listOf("stable", "off"), ep.receivers().map { it.stableID })
        assertSame(self, ep.findPeer("self"))
        assertNull(ep.findPeer("missing"))
    }

    @Test fun exitSearchIncludesIpAndExcludesThisDevice() {
        val ep = endpoint(self, mac.copy(stableID = "no", exitNodeOption = false), mac)
        for (term in listOf("", "  oFFice ", "EXAMPLE", "64.0.2"))assertEquals(listOf(mac), ep.exitCandidates(term))
        assertTrue(ep.exitCandidates("missing").isEmpty())
    }

    @Test fun sshRequiresLivePeerWithKeysAndAddress() {
        assertTrue(mac.sshReady)
        assertFalse(mac.copy(online = false).sshReady)
        assertFalse(mac.copy(expired = true).sshReady)
        assertFalse(mac.copy(sshHostKeys = emptyList()).sshReady)
        assertFalse(mac.copy(tailscaleIPs = emptyList()).sshReady)
    }

    @Test fun transferStatesDoNotReportReadyPrematurely() {
        assertEquals("服务未启动", transferStatus(false, true, true, true))
        assertEquals("正在连接…", transferStatus(true, true, true, true))
        assertEquals("没有可接收的设备", transferStatus(true, false, true, false))
        assertEquals("未选择文件", transferStatus(true, false, false, true))
        assertEquals("正常", transferStatus(true, false, true, true))
    }

    @Test fun textNamesAreBoundedAndCannotSelectAPath() {
        assertEquals("shared.txt", sharedTextName("../..", "body"))
        assertEquals("会议记录.txt", sharedTextName(null, "会议记录\n下一行"))
        assertFalse(sharedTextName("/foo/../bar", "body").contains('/'))
        assertEquals(52, sharedTextName("a".repeat(100), "").length)
    }
}
