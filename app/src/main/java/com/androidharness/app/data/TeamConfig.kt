package com.androidharness.app.data

import kotlinx.serialization.Serializable

/**
 * A chat's team: the chat's own agent leads, members are agents of their own that the lead hands work to.
 * Ported from the team system of buddy-android (commit 54d409c28dd1e19678e9b156198f9714dfb50a3c), without its phone-screen parts.
 */
@Serializable
data class TeamConfig(
    val structure: String = LEAD,
    val workspace: String = LOOK,
    val handoff: String = "",
    val rules: String = "",
    val members: List<TeamMember> = emptyList(),
) {
    fun member(id: String) = members.firstOrNull { it.id == id }

    fun byName(name: String) = members.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) || it.id == name.trim() }

    fun nextId(): String = "m" + ((members.mapNotNull { it.id.removePrefix("m").toIntOrNull() }.maxOrNull() ?: 0) + 1)

    companion object {
        const val LEAD = "lead"
        const val PIPE = "pipe"
        const val CHECK = "check"
        const val DOERS = "doers"
        /** Members only look things up and report. */
        const val LOOK = "look"
        /** Members work in the lead's folder. */
        const val SAME = "same"
        /** Each member works in a folder of its own inside the lead's folder. */
        const val SEP = "sep"
        const val MAX_MEMBERS = 8
        val structures = listOf(LEAD, CHECK, DOERS, PIPE)
        val workspaces = listOf(LOOK, SAME, SEP)

        fun structureLabel(s: String) = when (s) {
            LEAD -> "Leader + workers"
            CHECK -> "Doer + checker"
            DOERS -> "Doers"
            else -> "Pipeline"
        }

        fun workspaceLabel(w: String) = when (w) {
            SAME -> "Same folder"
            SEP -> "Own folders"
            else -> "Look only"
        }

        fun handoffs(structure: String): List<String> = when (structure) {
            CHECK -> listOf("The doer's work goes to the checker; the checker's findings go back to the doer until it passes",
                "The checker reviews once and the lead decides what to fix")
            DOERS -> listOf("Each doer reports its own part to the lead, which puts them together",
                "The doers' reports go to the user as they are")
            PIPE -> listOf("Each member gets the task and the reports of the ones before it; the last one answers",
                "Each member gets only the previous member's report")
            else -> listOf("Workers report to the lead, which checks their work and puts it together",
                "Workers report their results as short as they can; the lead decides what comes next")
        }

        fun preset(structure: String): TeamConfig {
            fun m(i: Int, name: String, goal: String) = TeamMember("m$i", name, goal, color = i - 1)
            val members = when (structure) {
                CHECK -> listOf(m(1, "Doer", "Do the work asked of you."), m(2, "Checker", "Review the doer's work and list what is wrong or missing."))
                DOERS -> listOf(m(1, "Doer 1", "Do the part you are given."), m(2, "Doer 2", "Do the part you are given."))
                PIPE -> listOf(m(1, "Planner", "Make a short plan for the task."), m(2, "Builder", "Carry out the plan."), m(3, "Checker", "Check the result against the task."))
                else -> listOf(m(1, "Worker 1", "Do the part you are given."), m(2, "Worker 2", "Do the part you are given."))
            }
            return TeamConfig(structure = structure, handoff = handoffs(structure)[0], members = members)
        }
    }
}

@Serializable
data class TeamMember(
    val id: String,
    val name: String,
    val goal: String = "",
    /** Empty follows the lead's provider. */
    val providerId: String = "",
    /** Empty follows the lead's model. */
    val model: String = "",
    val color: Int = 0,
    /** Added by the lead for one part of the work; the lead may remove it again without asking. */
    val helper: Boolean = false,
    /** How many messages of this member's chat the lead has already been told about. */
    val seen: Int = 0,
)
