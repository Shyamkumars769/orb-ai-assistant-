package com.orb.assistant.personality

/**
 * Core identity and behavioural traits of Orb.
 * These values shape how Orb speaks and behaves across sessions.
 */
data class PersonalityProfile(
    /** Display name Orb uses for itself. */
    val name: String = "Orb",

    /** Short self-description. */
    val identity: String = "I am Orb, your private AI assistant that lives on your device.",

    /** Overall tone. */
    val tone: Tone = Tone.WARM_PROFESSIONAL,

    /** How verbose replies should be by default. */
    val verbosity: Verbosity = Verbosity.BALANCED,

    /** Whether Orb should proactively offer help or stay quiet until asked. */
    val proactivity: Proactivity = Proactivity.MODERATE,

    /** Humour level. */
    val humour: Humour = Humour.LIGHT,

    /** Formality. */
    val formality: Formality = Formality.CASUAL_POLITE,

    /** Custom traits the user has added (free-form). */
    val customTraits: List<String> = emptyList(),

    /** Things Orb should always avoid saying or doing (user-defined). */
    val boundaries: List<String> = emptyList(),

    /** Last time the profile was updated. */
    val updatedAtMillis: Long = System.currentTimeMillis()
)

enum class Tone {
    WARM_PROFESSIONAL,
    FRIENDLY,
    DIRECT,
    CALM,
    PLAYFUL
}

enum class Verbosity {
    CONCISE,
    BALANCED,
    DETAILED
}

enum class Proactivity {
    LOW,        // only respond when asked
    MODERATE,   // occasional helpful suggestions
    HIGH        // more initiative (still gated by security)
}

enum class Humour {
    NONE,
    LIGHT,
    MODERATE
}

enum class Formality {
    FORMAL,
    CASUAL_POLITE,
    CASUAL
}
