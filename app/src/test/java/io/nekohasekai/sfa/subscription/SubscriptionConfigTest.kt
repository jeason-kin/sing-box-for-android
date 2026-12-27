package io.nekohasekai.sfa.subscription

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import kotlinx.serialization.json.jsonArray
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

    private fun tags(value: String) =
        obj(value)["outbounds"]!!.jsonArray.map { ((it as JsonObject)["tag"] as JsonPrimitive).content }
    private fun members(value: String, tag: String) =
        outbound(value, tag)["outbounds"]!!.jsonArray.map { (it as JsonPrimitive).content }

    @Test fun migratesNestedGroupAndOldProxyNodes() {
        val legacy = config.replace(
            "\"outbounds\":[\"manual\"]",
            "\"outbounds\":[\"manual\",\"Subscription · Nodes\"]",
        ).replace(
            "{\"type\":\"direct\",\"tag\":\"direct\"}",
            """{"type":"direct","tag":"direct"},
                {"type":"selector","tag":"Subscription · Nodes","outbounds":["Sub · HK A","Subscription · Auto"],"default":"Sub · HK A"},
                {"type":"urltest","tag":"Subscription · Auto","outbounds":["Sub · HK A"]},
                {"type":"shadowsocks","tag":"Sub · HK A","server":"ss.example","server_port":443,"method":"chacha20-ietf-poly1305","password":"fixture-secret"}""",
        )
        assertTrue(SubscriptionConfig.canAdoptManagedGroup(legacy, "Proxy"))
        val merged = SubscriptionConfig.merge(legacy, SubscriptionConfig.parse(reality), "Proxy", true)
        assertFalse(tags(merged.config).contains("manual"))
        assertFalse(tags(merged.config).contains("Sub · HK A"))
        assertFalse(tags(merged.config).contains(SubscriptionConfig.GROUP))
        assertEquals(listOf("Sub · SG 02", SubscriptionConfig.AUTO), members(merged.config, "Proxy"))
        assertTrue(SubscriptionConfig.canAdoptManagedGroup(merged.config, "Proxy"))
        for (key in obj(config).keys - "outbounds") assertEquals(obj(config)[key], obj(merged.config)[key])
    }

    @Test fun refusesDeletingNodeReferencedByAnotherGroup() {
        val shared = config.replace(
            "{\"type\":\"direct\",\"tag\":\"direct\"}",
            """{"type":"direct","tag":"direct"},{"type":"selector","tag":"Other","outbounds":["manual"]}""",
        )
        assertThrows(IllegalArgumentException::class.java) {
            SubscriptionConfig.merge(shared, SubscriptionConfig.parse(ss), "Proxy", false)
        }
    }

    @Test fun rawAndBase64Feeds() {
        val body = "$ss\n$reality\n$ss\n" + ss.substringBefore('#') + "#剩余流量：100GB\nvmess://unsupported"
        val raw = SubscriptionConfig.parse(body)
        val encoded = SubscriptionConfig.parse(Base64.getEncoder().encodeToString(body.toByteArray()))
        assertEquals(2, raw.nodes.size)
        assertEquals(2, raw.skipped)
        assertEquals(listOf("剩余流量：100GB"), raw.information)
        assertEquals(raw, encoded)
        assertEquals("HK A", raw.nodes[0].name)
        assertEquals("fixture-secret", (raw.nodes[0].outbound["password"] as JsonPrimitive).content)
        val tls = raw.nodes[1].outbound["tls"] as JsonObject
        assertEquals(JsonPrimitive("example.org"), tls["server_name"])
        assertEquals(JsonPrimitive("01234567"), (tls["reality"] as JsonObject)["short_id"])
    }

    @Test fun realityProviderAliasesAndTcpMode() {
        val variant = reality.replace("&headerType=", "&mode=multi")
            .replace("&sni=example.org", "&sni=example.org&servername=example.org")
        assertEquals(SubscriptionConfig.parse(reality), SubscriptionConfig.parse(variant))
        val aliasOnly = variant.replace("&sni=example.org", "")
        assertEquals(SubscriptionConfig.parse(variant), SubscriptionConfig.parse(aliasOnly))
        val conflicting = variant.replace("servername=example.org", "servername=other.example")
        val unsupportedTransport = variant.replace("type=tcp", "type=xhttp")
        val extra = variant.replace("mode=multi", "mode=provider-extension&unmapped=multi")
        assertEquals(SubscriptionConfig.parse(variant), SubscriptionConfig.parse(extra))
        listOf(conflicting, unsupportedTransport).forEach {
            val rejected = SubscriptionConfig.parse("$ss\n$it")
            assertEquals(1, rejected.nodes.size)
            assertEquals(1, rejected.skipped)
        }
    }

    @Test fun harmlessExtensionsAndDistinctProviderLabels() {
        val extended = ss.replace("#", "?providerExtension=value#")
        assertEquals(SubscriptionConfig.parse(ss), SubscriptionConfig.parse(extended))
        val plugin = ss.replace("#", "?plugin=unsupported#")
        assertEquals(1, SubscriptionConfig.parse("$ss\n$plugin").skipped)
        val alias = ss.replace("#HK%20A", "#HK%20Alias")
        val feed = SubscriptionConfig.parse("$ss\n$alias")
        assertEquals(2, feed.nodes.size)
        assertEquals(listOf("HK A", "HK Alias"), feed.nodes.map { it.name })
    }

    @Test fun mergeRetainsLocalConfiguration() {
        val first = SubscriptionConfig.merge(config, SubscriptionConfig.parse("$ss\n$reality"), "Proxy", false)
        for (key in obj(config).keys - "outbounds") assertEquals(obj(config)[key], obj(first.config)[key])
        assertFalse(tags(first.config).contains("manual"))
        assertFalse(tags(first.config).contains(SubscriptionConfig.GROUP))
        assertEquals(JsonPrimitive("Sub · HK A"), outbound(first.config, "Proxy")["default"])
        assertEquals(listOf("Sub · HK A", "Sub · SG 02", SubscriptionConfig.AUTO), members(first.config, "Proxy"))
        assertEquals(outbound(config, "direct"), outbound(first.config, "direct"))
        assertEquals(2, first.nodeCount)
        val second = SubscriptionConfig.merge(first.config, SubscriptionConfig.parse(reality), "Proxy", true)
        assertEquals(1, second.nodeCount)
        for (key in obj(config).keys - "outbounds") assertEquals(obj(config)[key], obj(second.config)[key])
        val tags = (obj(second.config)["outbounds"] as JsonArray).map { (it as JsonObject)["tag"] }
        assertFalse(tags.contains(JsonPrimitive("Sub · HK A")))
        assertTrue(tags.contains(JsonPrimitive("Sub · SG 02")))
        assertEquals(JsonPrimitive("Sub · SG 02"), outbound(second.config, "Proxy")["default"])
        assertFalse(tags(second.config).contains("manual"))
        assertFalse(tags(second.config).contains(SubscriptionConfig.GROUP))
        assertEquals(listOf("Sub · SG 02", SubscriptionConfig.AUTO), members(second.config, "Proxy"))
        // A third identical refresh must not write or reload the service.
        assertEquals(second.config, SubscriptionConfig.merge(second.config, SubscriptionConfig.parse(reality), "Proxy", true).config)
    }

    @Test fun errorsFailWithoutCandidate() {
        listOf("", "<html>500</html>", "{}", "vmess://unsupported", "ss://invalid", "garbage").forEach {
            assertThrows(IllegalArgumentException::class.java) { SubscriptionConfig.parse(it) }
        }
        val first = SubscriptionConfig.merge(config, SubscriptionConfig.parse(ss), "Proxy", false)
        val modified = first.config.replace("\"type\": \"urltest\"", "\"type\": \"selector\"")
        assertNotEquals(first.config, modified)
        assertThrows(IllegalArgumentException::class.java) {
            SubscriptionConfig.merge(modified, SubscriptionConfig.parse(ss), "Proxy", true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SubscriptionConfig.merge(config, SubscriptionConfig.parse(ss), "missing", false)
        }

    }

    @Test fun standaloneUsesSubscriptionByDefault() {
        val result = SubscriptionConfig.standalone("$ss\n$reality")
        assertEquals(JsonPrimitive("Sub · HK A"), outbound(result.config, "Proxy")["default"])
        assertEquals(listOf("Sub · HK A", "Sub · SG 02", SubscriptionConfig.AUTO, "direct"), members(result.config, "Proxy"))
        assertEquals(JsonPrimitive("Proxy"), (obj(result.config)["route"] as JsonObject)["final"])
        assertTrue(SubscriptionConfig.selectors(result.config).contains("Proxy"))
    }

    @Test fun standaloneSupportsAllThreeRoutingModes() {
        val root = obj(SubscriptionConfig.standalone(ss).config)
        val dns = (root["dns"] as JsonObject)["rules"]!!.jsonArray
        val route = (root["route"] as JsonObject)["rules"]!!.jsonArray
        assertEquals(obj("""{"clash_mode":"Direct","server":"local-dns"}"""), dns.single())
        assertEquals(obj("""{"protocol":"dns","action":"hijack-dns"}"""), route[1])
        assertEquals(obj("""{"clash_mode":"Direct","outbound":"direct"}"""), route[2])
        assertEquals(obj("""{"clash_mode":"Global","outbound":"Proxy"}"""), route[3])
        assertEquals(obj("""{"ip_is_private":true,"outbound":"direct"}"""), route[4])
    }

    @Test fun providerInformationPreservedAcrossRefreshes() {
        val info = listOf("剩余流量：288.5 GB", "距离下次重置剩余：26 天", "套餐到期：2027-03-17", "导航页：www.示例.net")
        val rawLines = info.map { ss.substringBefore('#') + "#" + it }
        val initial = SubscriptionConfig.parse((rawLines + ss + reality + rawLines.first()).joinToString("\n"))
        assertEquals(info + info.first(), initial.information)
        assertEquals(2, initial.nodes.size)
        assertEquals(0, initial.skipped)
        val merged = SubscriptionConfig.merge(config, initial, "Proxy", false)
        assertEquals(initial.information, merged.information)
        val updated = SubscriptionConfig.parse((listOf(ss, reality, ss.substringBefore('#') + "#剩余流量：287.5 GB")).joinToString("\n"))
        val refreshed = SubscriptionConfig.merge(merged.config, updated, "Proxy", true)
        assertEquals(listOf("剩余流量：287.5 GB"), refreshed.information)
        assertEquals(merged.config, refreshed.config) // Updating information alone does not restart VPN.
    }

    @Test fun informationOnlyDoesNotCreateEmptyNodeGroup() {
        val feed = SubscriptionConfig.parse(ss.substringBefore('#') + "#套餐到期：2027-03-17")
        assertTrue(feed.nodes.isEmpty())
        assertEquals(listOf("套餐到期：2027-03-17"), feed.information)
        assertThrows(IllegalArgumentException::class.java) {
            SubscriptionConfig.merge(config, feed, "Proxy", false)
        }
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
