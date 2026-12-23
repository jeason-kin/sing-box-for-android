package io.nekohasekai.sfa.subscription

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class SubscriptionConfigTest {
    private val ss = "ss://${Base64.getUrlEncoder().withoutPadding().encodeToString("chacha20-ietf-poly1305:fixture-secret".toByteArray())}@ss.example:443#HK%20A"
    private val reality = "vless://00000000-0000-4000-8000-000000000001@reality.example:8443?security=reality&encryption=none&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&headerType=&fp=chrome&spx=%2F&type=tcp&flow=xtls-rprx-vision&sni=example.org&sid=01234567#SG%2002"
    private val config = """{
        "dns":{"servers":[{"type":"udp","tag":"dns","server":"192.0.2.53"}],"final":"dns"},
        "inbounds":[{"type":"tun","tag":"tun","address":["172.19.0.1/30"],"auto_route":true}],
        "endpoints":[{"type":"tailscale","tag":"home","hostname":"fixture","state_directory":"tailscale-fixture"}],
        "outbounds":[{"type":"selector","tag":"Proxy","outbounds":["manual"],"default":"manual"},
            {"type":"shadowsocks","tag":"manual","server":"manual.example","server_port":443,"method":"chacha20-ietf-poly1305","password":"fixture-manual"},
            {"type":"direct","tag":"direct"}],
        "route":{"rules":[{"ip_cidr":["192.0.2.0/24"],"outbound":"home"}],"final":"Proxy"},
        "experimental":{"cache_file":{"enabled":true}}
    }"""
    private fun obj(value: String) = Json.parseToJsonElement(value) as JsonObject
    private fun outbound(value: String, tag: String): JsonObject =
        (obj(value)["outbounds"] as JsonArray).map { it as JsonObject }.single { it["tag"] == JsonPrimitive(tag) }

    @Test fun rawAndBase64Feeds() {
        val body = "$ss\n$reality\n$ss\n" + ss.substringBefore('#') + "#剩余流量：100GB\nvmess://unsupported"
        val raw = SubscriptionConfig.parse(body)
        val encoded = SubscriptionConfig.parse(Base64.getEncoder().encodeToString(body.toByteArray()))
        assertEquals(2, raw.nodes.size)
        assertEquals(3, raw.skipped)
        assertEquals(raw, encoded)
        assertEquals("HK A", raw.nodes[0].name)
        assertEquals("fixture-secret", (raw.nodes[0].outbound["password"] as JsonPrimitive).content)
        val tls = raw.nodes[1].outbound["tls"] as JsonObject
        assertEquals(JsonPrimitive("example.org"), tls["server_name"])
        assertEquals(JsonPrimitive("01234567"), (tls["reality"] as JsonObject)["short_id"])
    }

    @Test fun mergeRetainsLocalConfiguration() {
        val first = SubscriptionConfig.merge(config, SubscriptionConfig.parse("$ss\n$reality"), "Proxy", false)
        for (key in obj(config).keys - "outbounds") assertEquals(obj(config)[key], obj(first.config)[key])
        assertEquals(outbound(config, "manual"), outbound(first.config, "manual"))
        assertEquals(JsonPrimitive("manual"), outbound(first.config, "Proxy")["default"])
        assertEquals(2, first.nodeCount)
        val second = SubscriptionConfig.merge(first.config, SubscriptionConfig.parse(reality), "Proxy", true)
        assertEquals(1, second.nodeCount)
        for (key in obj(config).keys - "outbounds") assertEquals(obj(config)[key], obj(second.config)[key])
        val tags = (obj(second.config)["outbounds"] as JsonArray).map { (it as JsonObject)["tag"] }
        assertFalse(tags.contains(JsonPrimitive("Sub · HK A")))
        assertTrue(tags.contains(JsonPrimitive("Sub · SG 02")))
        assertEquals(JsonPrimitive("Sub · SG 02"), outbound(second.config, SubscriptionConfig.GROUP)["default"])
        assertEquals(outbound(config, "manual"), outbound(second.config, "manual"))
        // A third identical refresh must not write or reload the service.
        assertEquals(second.config, SubscriptionConfig.merge(second.config, SubscriptionConfig.parse(reality), "Proxy", true).config)
    }

    @Test fun errorsFailWithoutCandidate() {
        listOf("", "<html>500</html>", "{}", "vmess://unsupported", "ss://invalid", "garbage").forEach {
            assertThrows(IllegalArgumentException::class.java) { SubscriptionConfig.parse(it) }
        }
        val first = SubscriptionConfig.merge(config, SubscriptionConfig.parse(ss), "Proxy", false)
        assertThrows(IllegalArgumentException::class.java) {
            SubscriptionConfig.merge(first.config, SubscriptionConfig.parse(ss), "Proxy", false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SubscriptionConfig.merge(config, SubscriptionConfig.parse(ss), "missing", false)
        }
    }

    @Test fun standaloneUsesSubscriptionByDefault() {
        val result = SubscriptionConfig.standalone("$ss\n$reality")
        assertEquals(JsonPrimitive(SubscriptionConfig.GROUP), outbound(result.config, "Proxy")["default"])
        assertEquals(JsonPrimitive("Proxy"), (obj(result.config)["route"] as JsonObject)["final"])
        assertTrue(SubscriptionConfig.selectors(result.config).contains("Proxy"))
    }

    @Test fun sameNameDifferentEndpoint() {
        val other = ss.replace("ss.example", "other.example")
        val feed = SubscriptionConfig.parse("$ss\n$other")
        val merged = SubscriptionConfig.merge(config, feed, "Proxy", false)
        val all = (obj(merged.config)["outbounds"] as JsonArray).map { (it as JsonObject)["tag"] }
        assertEquals(all.size, all.toSet().size)
        assertEquals(2, merged.nodeCount)
    }
}
