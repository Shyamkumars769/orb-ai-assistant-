package com.orb.assistant

import com.orb.assistant.agent.AgentLoop
import com.orb.assistant.brain.ApiEndpoint
import com.orb.assistant.brain.ApiKeyPool
import com.orb.assistant.brain.BrainBackend
import com.orb.assistant.brain.BrainHost
import com.orb.assistant.brain.BrainRequest
import com.orb.assistant.brain.BrainResponse
import com.orb.assistant.brain.Provider
import com.orb.assistant.brain.ToolCallRef
import com.orb.assistant.dispatcher.CommandDispatcher
import com.orb.assistant.dispatcher.ToolCall
import com.orb.assistant.dispatcher.ToolOutcome
import com.orb.assistant.personality.PersonalityEngine
import com.orb.assistant.security.SecurityContext
import com.orb.assistant.security.app.AccessLevel
import com.orb.assistant.security.app.AppPolicy
import com.orb.assistant.skill.InMemorySkillStore
import com.orb.assistant.skill.Skill
import com.orb.assistant.skill.SkillLoader
import com.orb.assistant.skill.SkillRuntime
import com.orb.assistant.update.ReleaseInfo
import com.orb.assistant.update.ReleaseFeed
import com.orb.assistant.update.SelfUpdater
import com.orb.assistant.update.StubUpdateDownloader
import com.orb.assistant.update.UpdateChecker
import com.orb.assistant.update.UpdateConfig
import com.orb.assistant.update.UpdatePolicy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentAndUpdateTest {

    private class Scripted(private val steps: List<BrainResponse>) : BrainBackend {
        var i = 0
        override val provider = Provider.LOCAL
        override fun isAvailable() = true
        override suspend fun complete(request: BrainRequest) = steps[minOf(i++, steps.lastIndex)]
    }

    private fun resp(content: String = "", vararg calls: ToolCallRef) =
        BrainResponse(content, "m", Provider.LOCAL, toolCalls = calls.toList())

    @Test fun alertOnScreenForcesConfirmationAndDeclinedActionDoesNotRun() = runBlocking {
        val sec = SecurityContext()
        sec.featureStore.setEnabled("screen.read", true)
        sec.featureStore.setEnabled("tap.execute", true)
        sec.featureGate.onBiometricSuccess()
        sec.appPolicyStore.setPolicy(AppPolicy("com.x", accessLevel = AccessLevel.FULL))
        val disp = CommandDispatcher(sec, SkillLoader(InMemorySkillStore()))
        var taps = 0
        disp.register("screen_read") { ToolOutcome.Success("page", mapOf("alert" to true)) }
        disp.register("tap") { taps++; ToolOutcome.Success("ok") }
        val pool = ApiKeyPool().apply { add(ApiEndpoint("l", "l", Provider.LOCAL, "http://x", "", "m")) }
        val backend = Scripted(listOf(
            resp("", ToolCallRef("1", "screen_read", "{}")),
            resp("", ToolCallRef("2", "tap", "{}")),
            resp("done")
        ))
        val host = BrainHost(pool, sec.featureGate, PersonalityEngine(), mutableMapOf("l" to backend))
        var asked = 0
        val r = AgentLoop(host, disp, sec, { emptyMap() }, { emptyList() })
            .run(emptyList(), "hi", { "com.x" }) { _, _ -> asked++; false }
        assertEquals(1, asked)
        assertEquals(0, taps)
        assertEquals("done", r.reply)
        assertTrue(r.conversation.any { it.role == "tool" && it.content.startsWith("<untrusted_screen_content>") })
    }

    @Test fun cloudIsNeverUsedWhenApiCallOffOrLocalOnly() = runBlocking {
        val pool = ApiKeyPool().apply { add(ApiEndpoint("c", "c", Provider.OPENAI, "https://x", "k", "m")) }
        val backend = Scripted(listOf(resp("hi")))
        for (feature in listOf("api.call" to false, "local.only" to true)) {
            val sec = SecurityContext().also { it.featureStore.setEnabled(feature.first, feature.second) }
            val host = BrainHost(pool, sec.featureGate, PersonalityEngine(), mutableMapOf("c" to backend))
            val failed = try { host.chat("x"); false } catch (e: Exception) { true }
            assertTrue(feature.first, failed)
        }
    }

    @Test fun shellSkillIsBlockedByDefault() = runBlocking {
        val loader = SkillLoader(InMemorySkillStore())
        loader.register(Skill("skill.sh", "sh", "d", runtime = SkillRuntime.SHELL))
        val out = CommandDispatcher(SecurityContext(), loader).dispatch(ToolCall("1", "skill.sh", emptyMap()))
        assertTrue(out is ToolOutcome.Blocked)
    }

    @Test fun updateUrlPolicy() {
        val c = UpdateConfig()
        val ok = "https://github.com/${c.owner}/${c.repo}/releases/download/v1/a.apk"
        assertTrue(UpdatePolicy.isTrustedDownloadUrl(ok, c))
        assertFalse(UpdatePolicy.isTrustedDownloadUrl(ok.replace("https", "http"), c))
        assertFalse(UpdatePolicy.isTrustedDownloadUrl("https://github.com/evil/repo/releases/download/v1/a.apk", c))
        assertFalse(UpdatePolicy.isTrustedDownloadUrl("https://github.com.evil.com/${c.owner}/${c.repo}/releases/download/a.apk", c))
    }

    @Test fun updateWithoutChecksumIsRefused() = runBlocking {
        val c = UpdateConfig()
        val updater = SelfUpdater(
            UpdateChecker(object : ReleaseFeed { override suspend fun fetchLatestRelease(): ReleaseInfo? = null }, "1.0.0", 1_000_000),
            StubUpdateDownloader(), c
        )
        val r = updater.downloadUpdate(
            ReleaseInfo("v1", "1.0.1", 1_000_001, "n", "b", "h", 0, "a.apk",
                "https://github.com/${c.owner}/${c.repo}/releases/download/v1/a.apk")
        )
        assertTrue(r is SelfUpdater.Step.Failed && r.message.contains("SHA-256"))
    }
}
