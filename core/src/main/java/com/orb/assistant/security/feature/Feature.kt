package com.orb.assistant.security.feature

/**
 * All controllable capabilities of Orb.
 * Each feature has a risk level that determines default state and authentication requirements.
 */
enum class RiskLevel {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}

enum class FeatureCategory {
    SCREEN,
    ACTION,
    DATA,
    NETWORK,
    FINANCIAL,
    SYSTEM
}

data class FeatureDefinition(
    val id: String,
    val category: FeatureCategory,
    val risk: RiskLevel,
    val defaultEnabled: Boolean,
    val requiresBiometric: Boolean,
    val dependsOn: List<String> = emptyList(),
    val description: String,
    /**
     * Protective features only make Orb *more* restrictive when enabled (e.g. local-only mode).
     * They never need biometric to be *used*, but turning them OFF always needs biometric.
     */
    val protective: Boolean = false
)

/**
 * Canonical list of 20 features.
 * HIGH and CRITICAL features require biometric confirmation when toggled or used.
 */
object Features {

    val ALL: List<FeatureDefinition> = listOf(
        // SCREEN
        FeatureDefinition(
            id = "screen.read",
            category = FeatureCategory.SCREEN,
            risk = RiskLevel.HIGH,
            defaultEnabled = false,
            requiresBiometric = true,
            description = "Read on-screen text and structure of other apps"
        ),

        // ACTION
        FeatureDefinition(
            id = "tap.execute",
            category = FeatureCategory.ACTION,
            risk = RiskLevel.HIGH,
            defaultEnabled = false,
            requiresBiometric = true,
            dependsOn = listOf("screen.read"),
            description = "Perform taps, long-presses and gestures"
        ),
        FeatureDefinition(
            id = "text.input",
            category = FeatureCategory.ACTION,
            risk = RiskLevel.MEDIUM,
            defaultEnabled = false,
            requiresBiometric = true,
            dependsOn = listOf("screen.read"),
            description = "Type text into focused fields"
        ),
        FeatureDefinition(
            id = "app.launch",
            category = FeatureCategory.ACTION,
            risk = RiskLevel.MEDIUM,
            defaultEnabled = true,
            requiresBiometric = false,
            description = "Launch other applications by package name"
        ),

        // DATA
        FeatureDefinition(
            id = "vault.fill",
            category = FeatureCategory.DATA,
            risk = RiskLevel.CRITICAL,
            defaultEnabled = false,
            requiresBiometric = true,
            description = "Fill credentials from the encrypted vault (never exposes secrets to the model)"
        ),
        FeatureDefinition(
            id = "notification.read",
            category = FeatureCategory.DATA,
            risk = RiskLevel.MEDIUM,
            defaultEnabled = true,
            requiresBiometric = false,
            description = "Read and triage system notifications"
        ),
        FeatureDefinition(
            id = "file.access",
            category = FeatureCategory.DATA,
            risk = RiskLevel.HIGH,
            defaultEnabled = false,
            requiresBiometric = true,
            description = "Read or write files on external storage"
        ),

        // NETWORK
        FeatureDefinition(
            id = "web.search",
            category = FeatureCategory.NETWORK,
            risk = RiskLevel.LOW,
            defaultEnabled = true,
            requiresBiometric = false,
            description = "Perform web searches"
        ),
        FeatureDefinition(
            id = "api.call",
            category = FeatureCategory.NETWORK,
            risk = RiskLevel.MEDIUM,
            defaultEnabled = true,
            requiresBiometric = false,
            description = "Call external APIs / LLM endpoints"
        ),
        FeatureDefinition(
            id = "ws.localhost_only",
            category = FeatureCategory.NETWORK,
            risk = RiskLevel.HIGH,
            defaultEnabled = true,
            requiresBiometric = true,
            description = "Restrict WebSocket server to localhost only",
            protective = true
        ),
        FeatureDefinition(
            id = "ws.tls",
            category = FeatureCategory.NETWORK,
            risk = RiskLevel.MEDIUM,
            defaultEnabled = true,
            requiresBiometric = true,
            description = "Require TLS for local WebSocket connections",
            protective = true
        ),
        FeatureDefinition(
            id = "ws.auth",
            category = FeatureCategory.NETWORK,
            risk = RiskLevel.CRITICAL,
            defaultEnabled = true,
            requiresBiometric = true,
            description = "Require bearer authentication for WebSocket clients",
            protective = true
        ),

        // FINANCIAL
        FeatureDefinition(
            id = "payment.detect",
            category = FeatureCategory.FINANCIAL,
            risk = RiskLevel.CRITICAL,
            defaultEnabled = false,
            requiresBiometric = true,
            description = "Detect payment / transfer UI and require extra confirmation",
            protective = true
        ),

        // SYSTEM
        FeatureDefinition(
            id = "shell.execute",
            category = FeatureCategory.SYSTEM,
            risk = RiskLevel.CRITICAL,
            defaultEnabled = false,
            requiresBiometric = true,
            description = "Execute shell commands (extremely dangerous)"
        ),
        FeatureDefinition(
            id = "device.admin",
            category = FeatureCategory.SYSTEM,
            risk = RiskLevel.CRITICAL,
            defaultEnabled = false,
            requiresBiometric = true,
            description = "Device administrator / high-privilege system actions"
        ),
        FeatureDefinition(
            id = "content.sanitize",
            category = FeatureCategory.SYSTEM,
            risk = RiskLevel.LOW,
            defaultEnabled = true,
            requiresBiometric = false,
            description = "Run content sanitizer before sending screen text to the model"
        ),
        FeatureDefinition(
            id = "data.egress.sanitize",
            category = FeatureCategory.SYSTEM,
            risk = RiskLevel.LOW,
            defaultEnabled = true,
            requiresBiometric = false,
            description = "Sanitize any data leaving the device"
        ),
        FeatureDefinition(
            id = "local.only",
            category = FeatureCategory.SYSTEM,
            risk = RiskLevel.CRITICAL,
            defaultEnabled = false,
            requiresBiometric = true,
            description = "Force all inference and tools to stay on-device / local endpoints only",
            protective = true
        ),
        FeatureDefinition(
            id = "injection.detect",
            category = FeatureCategory.SYSTEM,
            risk = RiskLevel.LOW,
            defaultEnabled = true,
            requiresBiometric = false,
            description = "Detect and flag prompt-injection patterns in screen content"
        ),
        FeatureDefinition(
            id = "temp.enable",
            category = FeatureCategory.SYSTEM,
            risk = RiskLevel.MEDIUM,
            defaultEnabled = true,
            requiresBiometric = false,
            description = "Allow temporary elevation of a feature for a single turn (with confirmation)"
        ),
        FeatureDefinition(
            id = "per.action.confirm",
            category = FeatureCategory.SYSTEM,
            risk = RiskLevel.MEDIUM,
            defaultEnabled = false,
            requiresBiometric = false,
            description = "Require explicit confirmation before every high-risk action"
        )
    )

    private val byId: Map<String, FeatureDefinition> = ALL.associateBy { it.id }

    fun get(id: String): FeatureDefinition? = byId[id]

    fun require(id: String): FeatureDefinition =
        byId[id] ?: throw IllegalArgumentException("Unknown feature: $id")

    fun byCategory(category: FeatureCategory): List<FeatureDefinition> =
        ALL.filter { it.category == category }
}
