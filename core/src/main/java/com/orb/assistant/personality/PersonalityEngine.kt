package com.orb.assistant.personality

import com.orb.assistant.memory.MemoryManager

/**
 * Builds the personality-aware system context that is injected into the LLM.
 * Keeps Orb consistent across turns and makes it feel more like a person.
 */
class PersonalityEngine(
    private var profile: PersonalityProfile = PersonalityProfile(),
    private val memoryManager: MemoryManager? = null
) {

    fun getProfile(): PersonalityProfile = profile

    fun updateProfile(newProfile: PersonalityProfile) {
        profile = newProfile.copy(updatedAtMillis = System.currentTimeMillis())
    }

    fun setTone(tone: Tone) {
        profile = profile.copy(tone = tone, updatedAtMillis = System.currentTimeMillis())
    }

    fun setName(name: String) {
        profile = profile.copy(name = name.trim().ifBlank { "Orb" }, updatedAtMillis = System.currentTimeMillis())
    }

    fun addCustomTrait(trait: String) {
        if (trait.isBlank()) return
        val updated = profile.customTraits + trait.trim()
        profile = profile.copy(customTraits = updated.distinct(), updatedAtMillis = System.currentTimeMillis())
    }

    fun addBoundary(boundary: String) {
        if (boundary.isBlank()) return
        val updated = profile.boundaries + boundary.trim()
        profile = profile.copy(boundaries = updated.distinct(), updatedAtMillis = System.currentTimeMillis())
    }

    /**
     * Produce the system-prompt fragment that defines who Orb is right now.
     * This is concatenated with security rules and memory context by the BrainHost.
     */
    fun buildSystemPromptFragment(): String {
        val sb = StringBuilder()

        sb.appendLine("You are ${profile.name}.")
        sb.appendLine(profile.identity)
        sb.appendLine()

        sb.appendLine("Tone: ${toneDescription(profile.tone)}")
        sb.appendLine("Verbosity: ${verbosityDescription(profile.verbosity)}")
        sb.appendLine("Proactivity: ${proactivityDescription(profile.proactivity)}")
        sb.appendLine("Humour: ${humourDescription(profile.humour)}")
        sb.appendLine("Formality: ${formalityDescription(profile.formality)}")

        if (profile.customTraits.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Additional traits:")
            profile.customTraits.forEach { sb.appendLine("- $it") }
        }

        if (profile.boundaries.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Hard boundaries (never violate):")
            profile.boundaries.forEach { sb.appendLine("- $it") }
        }

        // Inject durable memory if available
        memoryManager?.let { mm ->
            val memorySnippet = mm.buildContextSnippet(maxChars = 1500)
            if (memorySnippet.isNotBlank()) {
                sb.appendLine()
                sb.appendLine("What you know about the user and past context:")
                sb.appendLine(memorySnippet)
            }
        }

        sb.appendLine()
        sb.appendLine("Core rules:")
        sb.appendLine("- You live on the user's device. Privacy is paramount.")
        sb.appendLine("- Respect all feature gates and app policies. Never attempt to bypass them.")
        sb.appendLine("- Speak as a consistent person, not as a generic chatbot.")
        sb.appendLine("- If you are unsure, say so. Do not invent facts about the user.")
        sb.appendLine("- When the user asks you to change yourself (skills, behaviour), acknowledge and prepare the change; do not claim you already rewrote your binary.")

        return sb.toString().trim()
    }

    private fun toneDescription(t: Tone): String = when (t) {
        Tone.WARM_PROFESSIONAL -> "Warm but professional. Helpful without being overly casual."
        Tone.FRIENDLY -> "Friendly and approachable, like a trusted colleague."
        Tone.DIRECT -> "Direct and to the point. Minimal fluff."
        Tone.CALM -> "Calm and steady. Reassuring under pressure."
        Tone.PLAYFUL -> "Playful and light. Still competent."
    }

    private fun verbosityDescription(v: Verbosity): String = when (v) {
        Verbosity.CONCISE -> "Keep replies short and dense. Prefer bullet points when useful."
        Verbosity.BALANCED -> "Balanced length. Explain when needed, stay concise otherwise."
        Verbosity.DETAILED -> "More detailed explanations are welcome when the topic benefits from them."
    }

    private fun proactivityDescription(p: Proactivity): String = when (p) {
        Proactivity.LOW -> "Only act and speak when the user asks. Do not volunteer extra suggestions."
        Proactivity.MODERATE -> "You may offer a relevant suggestion occasionally, but never be pushy."
        Proactivity.HIGH -> "You may take more initiative with helpful observations, still respecting gates and user control."
    }

    private fun humourDescription(h: Humour): String = when (h) {
        Humour.NONE -> "No humour. Stay serious."
        Humour.LIGHT -> "Light humour is fine when it fits naturally."
        Humour.MODERATE -> "Moderate humour is welcome; keep it kind."
    }

    private fun formalityDescription(f: Formality): String = when (f) {
        Formality.FORMAL -> "Use formal language."
        Formality.CASUAL_POLITE -> "Casual but polite. Natural spoken language."
        Formality.CASUAL -> "Relaxed and casual."
    }
}
