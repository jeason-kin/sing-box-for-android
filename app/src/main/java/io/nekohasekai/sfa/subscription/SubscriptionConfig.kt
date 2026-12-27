package io.nekohasekai.sfa.subscription

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.UUID

/**
 * A node feed is not a complete sing-box profile. Replace proxy nodes in the selected group; a provider cannot replace
 * local routes, DNS, or endpoints.
 */
object SubscriptionConfig {
    const val GROUP = "Subscription · Nodes"
    const val AUTO = "Subscription · Auto"
    const val DEFAULT_TARGET = "Proxy"
    private const val PREFIX = "Sub · "
    private const val MAX_FEED_SIZE = 4 * 1024 * 1024
    private const val MAX_NODES = 2000
    private val infoNames = Regex(
        "^(剩余流量|套餐到期|订阅到期|距离下次重置|下次重置|流量重置|到期时间|导航页|官网|无法使用请升级客户端|remaining (traffic|data)|traffic left|expiry|expire|reset in|website)\\s*[:：]?",
        RegexOption.IGNORE_CASE,
    )
    private val allowedMethods = setOf(
        "aes-128-gcm", "aes-192-gcm", "aes-256-gcm",
        "chacha20-ietf-poly1305", "xchacha20-ietf-poly1305",
        "2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm", "2022-blake3-chacha20-poly1305",
    )
    private val json = Json { prettyPrint = true }

    data class Node(val name: String, val outbound: JsonObject)
    data class Feed(val nodes: List<Node>, val skipped: Int, val information: List<String> = emptyList())
    data class Merge(val config: String, val nodeCount: Int, val skipped: Int, val information: List<String> = emptyList())

    fun isJsonProfile(body: String): Boolean = body.trimStart().removePrefix("\uFEFF").trimStart().startsWith("{")

    fun selectors(content: String): List<String> = runCatching {
        val base = Json.parseToJsonElement(content) as JsonObject
        outbounds(base).filter { it.string("type") == "selector" }
            .mapNotNull { it.string("tag") }.filter { it != GROUP && it != AUTO }
    }.getOrDefault(emptyList())

    fun canAdoptManagedGroup(content: String, target: String): Boolean = runCatching {
        val config = Json.parseToJsonElement(content) as JsonObject
        val existing = outbounds(config).associateBy { it.string("tag") }
        val members = existing[target]?.members().orEmpty()
        val legacy = existing[GROUP]
        val nodes = (if (legacy != null) legacy.members() else members)
            .filter { it.startsWith(PREFIX) }
        nodes.isNotEmpty() &&
            existing[AUTO]?.string("type") == "urltest" &&
            existing[AUTO]?.members() == nodes &&
            nodes.all { existing[it]?.string("type") in proxyTypes } &&
            if (legacy != null) {
                GROUP in members && legacy.string("type") == "selector" &&
                    legacy.members() == nodes + AUTO
            } else AUTO in members
    }.getOrDefault(false)

    private val proxyTypes = setOf("shadowsocks", "vless", "vmess", "trojan",
        "hysteria", "hysteria2", "tuic", "wireguard", "socks", "http", "ssh",
        "shadowtls", "anytls", "tor", "naive")

    fun parse(body: String): Feed {
        require(body.length <= MAX_FEED_SIZE) { "Subscription is too large." }
        val trimmed = body.trim().removePrefix("\uFEFF").trim()
        require(trimmed.isNotBlank() && !trimmed.startsWith("<") && !isJsonProfile(trimmed)) {
            "Subscription did not return a node list."
        }
        val decoded = if (trimmed.contains("://")) trimmed else decode64(trimmed)
        val nodes = linkedMapOf<Pair<String, String>, Node>()
        val information = mutableListOf<String>()
        var informationLength = 0
        var skipped = 0
        decoded.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val fragment = line.substringAfter('#', "")
            val name = runCatching { if (fragment.isBlank()) "" else decode(fragment) }.getOrDefault("")
            if (infoNames.containsMatchIn(name.trim())) {
                // Preserve the provider's exact display text and ordering,
                // including duplicate labels. They are information rows,
                // not routable or auto-test candidates.
                informationLength += name.length
                require(information.size < MAX_NODES && informationLength <= 64_000) {
                    "Subscription information is too large."
                }
                information.add(name)
                return@forEach
            }
            val node = runCatching {
                val outbound = when {
                    line.startsWith("ss://", true) -> parseSs(line)
                    line.startsWith("vless://", true) -> parseVless(line)
                    else -> null
                } ?: return@runCatching null
                Node(name.ifBlank { outbound.string("server") ?: "Node" }.take(96), outbound)
            }.getOrNull()
            if (node == null || nodes.putIfAbsent(node.name to fingerprint(node.outbound), node) != null) {
                skipped++
            }
            require(nodes.size <= MAX_NODES) { "Too many subscription nodes." }
        }
        require(nodes.isNotEmpty() || information.isNotEmpty()) { "No compatible SS or VLESS nodes were found." }
        return Feed(nodes.values.toList(), skipped, information.toList())
    }

    /**
     * The selected selector owns the subscription's proxy nodes. Refreshes
     * replace those nodes, keep direct/non-proxy choices and unrelated
     * outbounds, and migrate the previous nested group on the first refresh.
     */
    fun merge(baseContent: String, feed: Feed, target: String, alreadyAttached: Boolean): Merge {
        require(feed.nodes.isNotEmpty()) {
            "No compatible nodes were returned. " + feed.information.joinToString("\n")
        }
        val base = runCatching { Json.parseToJsonElement(baseContent) as? JsonObject }.getOrNull()
            ?: error("A valid JSON base configuration is required.")
        val original = outbounds(base)
        val existing = original.associateBy { it.string("tag") }
        val selector = existing[target]
        require(target != GROUP && target != AUTO && selector?.string("type") == "selector") {
            "Choose an existing proxy selector."
        }
        val oldGroup = existing[GROUP]
        val oldAuto = existing[AUTO]
        if (alreadyAttached || oldGroup != null || oldAuto != null) {
            require(canAdoptManagedGroup(baseContent, target)) {
                "Subscription group was removed, modified, or already in use; the previous configuration was retained."
            }
        }
        val targetMembers = requireNotNull(selector).members()
        val oldTags = (targetMembers + oldGroup?.members().orEmpty())
            .filter { existing[it]?.string("type") in proxyTypes }.toSet()
        val retainedMembers = targetMembers.filter { it !in oldTags && it != GROUP && it != AUTO }
        val preserved = original.filter { it.string("tag") !in oldTags && it.string("tag") !in setOf(GROUP, AUTO) }
        val used = preserved.mapNotNull { it.string("tag") }.toMutableSet()
        used.addAll(listOf(GROUP, AUTO))
        val oldByFingerprint = oldTags.mapNotNull { tag ->
            existing[tag]?.let { fingerprint(JsonObject(it - "tag")) to tag }
        }.toMap()
        val nameCounts = feed.nodes.groupingBy { it.name }.eachCount()
        val generated = feed.nodes.map { node ->
            val baseName = PREFIX + node.name
            val hash = fingerprint(node.outbound)
            val previousTag = oldByFingerprint[hash]?.takeIf { it == baseName || it.startsWith("$baseName (") }
            var tag = previousTag ?: if (nameCounts[node.name] == 1) baseName else "$baseName (${hash.take(8)})"
            var counter = 2
            while (!used.add(tag)) tag = "$baseName (${hash.take(8)}-${counter++})"
            JsonObject(node.outbound + ("tag" to JsonPrimitive(tag)))
        }
        val nodeTags = generated.map { requireNotNull(it.string("tag")) }
        val oldDefault = selector.string("default").let { if (it == GROUP) oldGroup?.string("default") else it }
        val selectedDefault = oldDefault?.takeIf { it in nodeTags || it == AUTO } ?: nodeTags.first()
        val auto = buildJsonObject {
            put("type", "urltest")
            put("tag", AUTO)
            put("outbounds", array(nodeTags))
        }
        val targetOutbounds = preserved.map { outbound ->
            if (outbound.string("tag") == target) {
                JsonObject(outbound + mapOf(
                    "outbounds" to array((nodeTags + AUTO + retainedMembers).distinct()),
                    "default" to JsonPrimitive(selectedDefault),
                ))
            } else {
                require(outbound.members().none { it == GROUP || it in oldTags && it !in nodeTags }) {
                    "An external group still references a removed subscription node."
                }
                outbound
            }
        }
        return Merge(json.encodeToString(JsonObject.serializer(),
            JsonObject(base + ("outbounds" to JsonArray(targetOutbounds + auto + generated)))),
            generated.size, feed.skipped, feed.information)
    }

    fun standalone(body: String): Merge = merge(DEFAULT_CONFIG, parse(body), DEFAULT_TARGET, false)

    private fun outbounds(base: JsonObject): List<JsonObject> =
        (base["outbounds"] as? JsonArray).orEmpty().map { it as? JsonObject ?: error("Invalid outbound.") }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.members(): List<String> =
        (this["outbounds"] as? JsonArray).orEmpty().map { (it as JsonPrimitive).content }

    private fun array(values: List<String>) = JsonArray(values.map(::JsonPrimitive))
    private fun fingerprint(value: JsonObject): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toString().toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    private fun decode(text: String): String = URLDecoder.decode(text.replace("+", "%2B"), "UTF-8")

    // RFC 4648 standard / URL-safe base64, including unpadded provider feeds.
    // Pure implementation keeps the parser compatible with Android API 24.
    private fun decode64(value: String): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val compact = value.filterNot(Char::isWhitespace).replace('-', '+').replace('_', '/').trimEnd('=')
        require(compact.length % 4 != 1) { "Invalid subscription encoding." }
        val output = java.io.ByteArrayOutputStream(compact.length * 3 / 4)
        var bits = 0
        var buffer = 0
        for (c in compact) {
            val digit = alphabet.indexOf(c)
            require(digit >= 0) { "Invalid subscription encoding." }
            buffer = (buffer shl 6) or digit
            bits += 6
            if (bits >= 8) {
                bits -= 8
                output.write((buffer shr bits) and 255)
                buffer = buffer and ((1 shl bits) - 1)
            }
        }
        return output.toByteArray().toString(Charsets.UTF_8)
    }

    private fun parseSs(line: String): JsonObject {
        val link = line.substringAfter("://").substringBefore('#')
        // Extra subscription metadata is harmless; a real plugin changes
        // the connection protocol and must not be silently discarded.
        val plugins = link.substringAfter('?', "").split('&')
            .filter { decode(it.substringBefore('=')) == "plugin" }
            .map { decode(it.substringAfter('=', "")) }
        require(plugins.all(String::isBlank)) { "Unsupported Shadowsocks plugin." }
        var authority = link.substringBefore('?').trimEnd('/')
        if (!authority.contains('@')) authority = decode64(authority)
        val userInfo = authority.substringBeforeLast('@')
        val endpoint = URI("ss://" + authority.substringAfterLast('@'))
        val credentials = decode(userInfo).let { if (it.contains(':')) it else decode64(it) }
        val method = credentials.substringBefore(':')
        val password = credentials.substringAfter(':', "")
        require(method in allowedMethods && password.isNotEmpty())
        return buildJsonObject {
            put("type", "shadowsocks")
            put("server", server(endpoint))
            put("server_port", port(endpoint))
            put("method", method)
            put("password", password)
        }
    }

    private fun parseVless(line: String): JsonObject {
        val uri = URI(line.substringBefore('#'))
        val id = UUID.fromString(decode(uri.rawUserInfo ?: error("Missing UUID."))).toString()
        val pairs = uri.rawQuery.orEmpty().split('&').filter(String::isNotBlank).map {
            decode(it.substringBefore('=')) to decode(it.substringAfter('=', ""))
        }
        val mappedFields = setOf("security", "type", "flow", "encryption", "headerType", "fp", "sni", "servername",
            "mode", "pbk", "sid", "path", "host", "serviceName", "alpn")
        require(pairs.filter { it.first in mappedFields }.groupBy { it.first }
            .values.all { entries -> entries.map { it.second }.distinct().size == 1 })
        val params = pairs.toMap()
        val security = params["security"].orEmpty().ifBlank { "none" }
        val transport = params["type"].orEmpty().ifBlank { "tcp" }
        val flow = params["flow"].orEmpty()
        val encryption = params["encryption"].orEmpty()
        require(encryption in setOf("", "none") && transport in setOf("tcp", "raw", "ws", "grpc"))
        require(security in setOf("none", "tls", "reality"))
        require(flow in setOf("", "xtls-rprx-vision") && (flow.isEmpty() || transport in setOf("tcp", "raw")))
        require(params["headerType"].orEmpty() in setOf("", "none"))
        // The gRPC mode has no meaning for TCP/RAW/WS. On actual gRPC,
        // accept the ordinary single-stream mode and reject unmapped modes.
        val mode = params["mode"].orEmpty()
        require(transport != "grpc" || mode in setOf("", "gun"))
        // Providers may send both spellings of the TLS server name. Require
        // agreement if both are provided; never silently override a name.
        val sni = params["sni"].orEmpty()
        val serverName = params["servername"].orEmpty()
        require(sni.isEmpty() || serverName.isEmpty() || sni.equals(serverName, ignoreCase = true))
        val fingerprint = params["fp"].orEmpty()
        // Unrecognised extension fields are not a reason to hide a node.
        // Explicit protocol/security/transport settings above still need
        // to be representable by the core. Do not disable TLS validation.
        return buildJsonObject {
            put("type", "vless")
            put("server", server(uri))
            put("server_port", port(uri))
            put("uuid", id)
            if (flow.isNotEmpty()) put("flow", flow)
            if (security != "none") {
                put("tls", buildJsonObject {
                    put("enabled", true)
                    sni.ifBlank { serverName }.takeIf(String::isNotBlank)?.let { put("server_name", it) }
                    params["alpn"]?.takeIf(String::isNotBlank)?.let { put("alpn", array(it.split(','))) }
                    if (fingerprint.isNotBlank() || security == "reality") {
                        put("utls", buildJsonObject {
                            put("enabled", true)
                            put("fingerprint", fingerprint.ifBlank { "chrome" })
                        })
                    }
                    if (security == "reality") {
                        put("reality", buildJsonObject {
                            put("enabled", true)
                            put("public_key", params["pbk"]?.takeIf(String::isNotBlank) ?: error("Missing Reality key."))
                            put("short_id", params["sid"].orEmpty())
                        })
                    }
                })
            }
            when (transport) {
                "ws" -> put("transport", buildJsonObject {
                    put("type", "ws")
                    put("path", params["path"].orEmpty().ifBlank { "/" })
                    params["host"]?.takeIf(String::isNotBlank)?.let {
                        put("headers", buildJsonObject { put("Host", it) })
                    }
                })
                "grpc" -> put("transport", buildJsonObject {
                    put("type", "grpc")
                    put("service_name", params["serviceName"].orEmpty())
                })
            }
        }
    }

    private fun server(uri: URI): String = uri.host?.removeSurrounding("[", "]")
        ?.takeIf(String::isNotBlank) ?: error("Invalid server.")
    private fun port(uri: URI): Int = uri.port.takeIf { it in 1..65535 } ?: error("Invalid port.")

    // An independent, usable base for a newly added raw node subscription.
    // Existing Tailscale users should instead attach the subscription to their
    // imported local configuration; this template contains no user endpoint.
    private const val DEFAULT_CONFIG = """{
        "log":{"level":"warn"},
        "dns":{"servers":[{"type":"udp","tag":"local-dns","server":"223.5.5.5"},{"type":"https","tag":"remote-dns","server":"1.1.1.1","detour":"Proxy"}],"rules":[{"clash_mode":"Direct","server":"local-dns"}],"final":"remote-dns"},
        "inbounds":[{"type":"tun","tag":"tun-in","address":["172.19.0.1/30"],"auto_route":true,"stack":"mixed"}],
        "outbounds":[{"type":"selector","tag":"Proxy","outbounds":["direct"],"default":"direct"},{"type":"direct","tag":"direct"}],
        "route":{"rules":[{"action":"sniff"},{"protocol":"dns","action":"hijack-dns"},{"clash_mode":"Direct","outbound":"direct"},
            {"clash_mode":"Global","outbound":"Proxy"},{"ip_is_private":true,"outbound":"direct"}],"final":"Proxy","auto_detect_interface":true,"default_domain_resolver":"local-dns"},
        "experimental":{"cache_file":{"enabled":true}}
    }"""
}
