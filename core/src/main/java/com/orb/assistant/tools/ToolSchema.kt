package com.orb.assistant.tools

/**
 * Static built-in tool schemas that are always available
 * (in addition to dynamic skills).
 */
object ToolSchema {

    data class ToolDef(
        val name: String,
        val description: String,
        val parameters: Map<String, ParamDef>
    )

    data class ParamDef(
        val type: String,
        val description: String,
        val required: Boolean = true
    )

    val BUILTIN: List<ToolDef> = listOf(
        ToolDef(
            name = "screen_read",
            description = "Read the current screen content (requires screen.read feature)",
            parameters = mapOf(
                "include_bounds" to ParamDef("boolean", "Include element bounds", required = false)
            )
        ),
        ToolDef(
            name = "tap",
            description = "Tap at coordinates or on a described element (requires tap.execute)",
            parameters = mapOf(
                "x" to ParamDef("number", "X coordinate", required = false),
                "y" to ParamDef("number", "Y coordinate", required = false),
                "element" to ParamDef("string", "Element description", required = false)
            )
        ),
        ToolDef(
            name = "type_text",
            description = "Type text into the focused field (requires text.input)",
            parameters = mapOf(
                "text" to ParamDef("string", "Text to type")
            )
        ),
        ToolDef(
            name = "launch_app",
            description = "Launch an app by package name (requires app.launch)",
            parameters = mapOf(
                "package_name" to ParamDef("string", "Android package name")
            )
        ),
        ToolDef(
            name = "web_search",
            description = "Perform a web search (requires web.search)",
            parameters = mapOf(
                "query" to ParamDef("string", "Search query")
            )
        ),
        ToolDef(
            name = "remember",
            description = "Store a durable fact in on-device memory",
            parameters = mapOf(
                "key" to ParamDef("string", "Memory key"),
                "value" to ParamDef("string", "Value to remember")
            )
        ),
        ToolDef(
            name = "recall",
            description = "Search on-device memory",
            parameters = mapOf(
                "query" to ParamDef("string", "Search query")
            )
        )
    )

    fun toOpenAiStyle(): List<Map<String, Any?>> {
        return BUILTIN.map { tool ->
            mapOf(
                "type" to "function",
                "function" to mapOf(
                    "name" to tool.name,
                    "description" to tool.description,
                    "parameters" to mapOf(
                        "type" to "object",
                        "properties" to tool.parameters.mapValues { (_, p) ->
                            mapOf(
                                "type" to p.type,
                                "description" to p.description
                            )
                        },
                        "required" to tool.parameters.filter { it.value.required }.keys.toList()
                    )
                )
            )
        }
    }
}
