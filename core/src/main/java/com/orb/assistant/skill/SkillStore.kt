package com.orb.assistant.skill

/**
 * Persistent store for dynamic skills.
 * Android implementation can use encrypted storage or a local database.
 */
interface SkillStore {

    fun get(id: String): Skill?

    fun getAll(): List<Skill>

    fun getEnabled(): List<Skill>

    fun put(skill: Skill)

    fun remove(id: String)

    fun clear()
}

/**
 * In-memory implementation for development and tests.
 */
class InMemorySkillStore : SkillStore {

    private val skills = mutableMapOf<String, Skill>()

    override fun get(id: String): Skill? = skills[id]

    override fun getAll(): List<Skill> =
        skills.values.sortedBy { it.name.lowercase() }

    override fun getEnabled(): List<Skill> =
        skills.values.filter { it.enabled }.sortedBy { it.name.lowercase() }

    override fun put(skill: Skill) {
        skills[skill.id] = skill
    }

    override fun remove(id: String) {
        skills.remove(id)
    }

    override fun clear() {
        skills.clear()
    }
}
