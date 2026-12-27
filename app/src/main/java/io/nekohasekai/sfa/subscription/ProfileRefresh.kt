package io.nekohasekai.sfa.subscription

import android.util.AtomicFile
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.database.Profile
import io.nekohasekai.sfa.database.ProfileManager
import io.nekohasekai.sfa.database.TypedProfile
import io.nekohasekai.sfa.utils.HTTPClient
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.net.URI
import java.util.Date

/** All manual and scheduled profile refresh paths use this boundary. */
object ProfileRefresh {
    private val lock = Mutex()

    data class Result(val profile: Profile, val changed: Boolean, val nodes: Int? = null, val skipped: Int = 0)

    fun fetchSubscription(url: String, agent: String): String {
        val uri = runCatching { URI(url.trim()) }.getOrNull()
        require(uri?.scheme.equals("https", true) && !uri?.host.isNullOrBlank()) {
            "Enter a valid HTTPS subscription URL."
        }
        require(agent.length <= 256 && agent.none { it == '\r' || it == '\n' }) { "Invalid User-Agent." }
        return try {
            HTTPClient().use { it.getString(url.trim(), agent.ifBlank { "v2rayN" }) }
        } catch (e: Exception) {
            // libbox HTTP errors can include the entire server response,
            // and network errors may embed the secret subscription URL.
            // Display only a verified status code, never the response or URL.
            val status = Regex("^HTTP ([1-5][0-9]{2})(?:\\s|$)").find(e.message.orEmpty())?.groupValues?.get(1)
            if (status != null) error("Subscription server returned HTTP $status. Existing nodes were kept.")
            error("Subscription download failed: connection or TLS error. Existing nodes were kept.")
        }
    }

    fun initial(url: String, profile: TypedProfile, ordinary: Boolean = false, agent: String = ""): String {
        val content = if (ordinary || agent.isNotBlank()) fetchSubscription(url, agent) else HTTPClient().use { it.getString(url) }
        profile.subscriptionUserAgent = agent
        if (!ordinary) {
            val validation = runCatching { Libbox.checkConfig(content) }
            if (validation.isSuccess) return content
            if (SubscriptionConfig.isJsonProfile(content)) validation.getOrThrow()
        }
        val result = SubscriptionConfig.standalone(content)
        validateSubscription(result.config)
        profile.type = TypedProfile.Type.Local
        profile.subscriptionTarget = SubscriptionConfig.DEFAULT_TARGET
        profile.subscriptionInformation = result.information
        return result.config
    }

    suspend fun refresh(profileId: Long): Result = lock.withLock {
        val profile = ProfileManager.get(profileId) ?: error("Profile not found.")
        require(profile.typed.canRefresh) { "No subscription URL configured." }
        refreshLocked(profile)
    }

    /**
     * Save local subscription settings after validating a candidate. A blank
     * URL disables future refresh but retains the currently installed nodes.
     */
    suspend fun saveLocal(
        profileId: Long,
        name: String,
        icon: String?,
        url: String,
        target: String,
        agent: String,
        autoUpdate: Boolean,
        interval: Int,
    ): Result = lock.withLock {
        val profile = ProfileManager.get(profileId) ?: error("Profile not found.")
        val typed = profile.typed
        require(typed.type == TypedProfile.Type.Local)
        require(interval >= 15) { "Update interval must be at least 15 minutes." }
        profile.name = name
        profile.icon = icon
        val cleanUrl = url.trim()
        val wasAttached = typed.isSubscription
        require(!wasAttached || target == typed.subscriptionTarget) { "The existing subscription selector cannot be changed." }
        val refreshRequired = cleanUrl.isNotEmpty() &&
            (!wasAttached || cleanUrl != typed.remoteURL || agent != typed.subscriptionUserAgent)
        typed.remoteURL = cleanUrl
        typed.subscriptionUserAgent = agent
        typed.autoUpdate = cleanUrl.isNotEmpty() && autoUpdate
        typed.autoUpdateInterval = interval

        if (!refreshRequired) {
            ProfileManager.update(profile)
            return@withLock Result(profile, false)
        }
        require(target.isNotBlank()) { "Choose a proxy selector first." }
        val previous = File(typed.path).readText()
        val merged = SubscriptionConfig.merge(previous, SubscriptionConfig.parse(fetchSubscription(cleanUrl, agent)), target, wasAttached || SubscriptionConfig.canAdoptManagedGroup(previous, target))
        validateSubscription(merged.config)
        typed.subscriptionTarget = target
        typed.subscriptionInformation = merged.information
        commit(profile, previous, merged.config, merged.nodeCount, merged.skipped)
    }

    suspend fun saveLocalContent(profileId: Long, expected: String, content: String) = lock.withLock {
        val profile = ProfileManager.get(profileId) ?: error("Profile not found.")
        val file = File(profile.typed.path)
        require(file.readText() == expected) {
            "Configuration changed while editing. Copy your edits, reopen the profile, and retry."
        }
        // The editor validates first. Check the original under the refresh lock before replacing it.
        atomicWrite(file, content)
    }

    private suspend fun refreshLocked(profile: Profile): Result {
        val typed = profile.typed
        val file = File(typed.path)
        val previous = if (file.exists()) file.readText() else null
        if (typed.isSubscription) {
            requireNotNull(previous) { "Local base configuration is missing." }
            val feed = SubscriptionConfig.parse(fetchSubscription(typed.remoteURL, typed.subscriptionUserAgent))
            if (feed.nodes.isEmpty()) {
                // For example, an expired subscription can return only its
                // status entries. Keep every working node while exposing the
                // latest returned information.
                typed.subscriptionInformation = feed.information
                return commit(profile, previous, previous, 0, feed.skipped)
            }
            val merged = SubscriptionConfig.merge(previous, feed, typed.subscriptionTarget, true)
            validateSubscription(merged.config)
            typed.subscriptionInformation = merged.information
            return commit(profile, previous, merged.config, merged.nodeCount, merged.skipped)
        }
        val content = if (typed.subscriptionUserAgent.isNotBlank()) {
            fetchSubscription(typed.remoteURL, typed.subscriptionUserAgent)
        } else {
            HTTPClient().use { it.getString(typed.remoteURL) }
        }
        val validation = runCatching { Libbox.checkConfig(content) }
        if (validation.isSuccess) return commit(profile, previous, content)
        if (SubscriptionConfig.isJsonProfile(content)) validation.getOrThrow()
        // Legacy URL-only remote placeholder (e.g. deep link) can be a raw list.
        // Never replace an existing complete JSON profile with a generated one.
        require(previous == null || previous.trim() == "{}") { "Remote URL no longer returns a JSON profile." }
        val merged = SubscriptionConfig.standalone(content)
        validateSubscription(merged.config)
        typed.type = TypedProfile.Type.Local
        typed.subscriptionTarget = SubscriptionConfig.DEFAULT_TARGET
        typed.subscriptionInformation = merged.information
        return commit(profile, previous, merged.config, merged.nodeCount, merged.skipped)
    }

    private fun validateSubscription(config: String) {
        try {
            Libbox.checkConfig(config)
        } catch (_: Exception) {
            error("Subscription configuration is incompatible; existing configuration was kept.")
        }
    }

    private suspend fun commit(profile: Profile, previous: String?, content: String, count: Int? = null, skipped: Int = 0): Result {
        val file = File(profile.typed.path)
        val changed = previous != content
        if (changed) atomicWrite(file, content)
        try {
            profile.typed.lastUpdated = Date()
            check(ProfileManager.update(profile) == 1) { "Profile was removed during refresh." }
        } catch (e: Exception) {
            if (changed && previous != null) atomicWrite(file, previous)
            throw e
        }
        return Result(profile, changed, count, skipped)
    }

    private fun atomicWrite(file: File, content: String) {
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try {
            output.write(content.toByteArray(Charsets.UTF_8))
            atomic.finishWrite(output)
        } catch (e: Exception) {
            atomic.failWrite(output)
            throw e
        }
    }
}
