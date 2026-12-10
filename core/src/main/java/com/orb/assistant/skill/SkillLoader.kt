package com.orb.assistant.skill

/**
 * Loads, enables, disables and lists skills at runtime.
 * Does not execute them — that is the job of the dispatcher / runtime.
 */
class SkillLoader(
    private val store: SkillStore
) {

    fun listAll(): List<Skill> = store.getAll()

    fun listEnabled(): List<Skill> = store.getEnabled()

    fun get(id: String): Skill? = store.get(id)

    /**
     * Register a new skill or overwrite an existing one with the same id.
     */
    fun register(skill: Skill): Skill {
        val now = System.currentTimeMillis()
        val toStore = skill.copy(updatedAtMillis = now)
        store.put(toStore)
        return toStore
    }

    fun enable(id: String): Boolean {
        val skill = store.get(id) ?: return false
        store.put(skill.copy(enabled = true, updatedAtMillis = System.currentTimeMillis()))
        return true
    }

    fun disable(id: String): Boolean {
        val skill = store.get(id) ?: return false
        store.put(skill.copy(enabled = false, updatedAtMillis = System.currentTimeMillis()))
        return true
    }

    fun unregister(id: String): Boolean {
        if (store.get(id) == null) return false
        store.remove(id)
        return true
    }

    /**
     * Convert enabled skills into a compact schema list
     * suitable for inclusion in the LLM tool catalog.
     */
    fun toToolSchemaList(): List<Map<String, Any?>> {
        return store.getEnabled().map { skill ->
            mapOf(
                "id" to skill.id,
                "name" to skill.name,
                "description" to skill.description,
                "risk" to skill.risk.name,
                "parameters" to skill.parameters.map { p ->
                    mapOf(
                        "name" to p.name,
                        "type" to p.type,
                        "description" to p.description,
                        "required" to p.required,
                        "default" to p.defaultValue
                    )
                }
            )
        }
    }
}
