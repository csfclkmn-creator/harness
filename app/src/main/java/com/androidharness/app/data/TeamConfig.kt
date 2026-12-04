package com.androidharness.app.data

import kotlinx.serialization.Serializable

/**
 * A chat's team: the chat's own agent leads, members are agents of their own that the lead hands work to.
 * Ported from the team system of buddy-android (commit 54d409c28dd1e19678e9b156198f9714dfb50a3c), without its phone-screen parts.
 */
@Serializable
data class TeamConfig(
    val structure: String = LEAD,
    val workspace: String = SAME,
    val handoff: String = "",
    val rules: String = "",
    val members: List<TeamMember> = emptyList(),
) {
    fun member(id: String) = members.firstOrNull { it.id == id }

    fun byName(name: String): TeamMember? {
        val said = name.trim()
        members.firstOrNull { it.name.equals(said, ignoreCase = true) || it.id == said }?.let { return it }
        // A small model copies the brief's whole entry: "Doer (OpenCode · Gemma 4 E2B)".
        val par = said.indexOf(" (")
        return if (par > 0) members.firstOrNull { it.name.equals(said.substring(0, par).trim(), ignoreCase = true) } else null
    }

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

        /** The hand-offs to choose from, per shape; the first is the default. As in buddy-android. */
        fun handoffs(structure: String): List<String> = when (structure) {
            LEAD -> listOf("Send a part that isn't right back to its worker with notes, up to 3 times",
                "Fix a part that isn't right yourself", "Stop and tell the user when a part isn't right")
            CHECK -> listOf("The checker sends work back to the doer up to 3 times",
                "The checker sends work back until it passes", "The checker sends work back once, then the leader decides")
            DOERS -> listOf("Where two doers' work clashes, merge it and say what you chose",
                "Where two doers' work clashes, ask the user which to keep",
                "Where two doers' work clashes, have the doers sort it out between them")
            else -> listOf("A step that fails goes back one step, up to 3 times", "A step that fails: stop and tell the user",
                "A step that fails: go on and note it in the end report")
        }

        /**
         * A shape's members to start from. [others] are the other signed-in agents (provider id, model): the members take
         * them in turn and the chat's own agent last, so a team shows from the start what it is for. Empty: all follow the chat.
         */
        fun preset(structure: String, others: List<Pair<String, String>> = emptyList()): TeamConfig {
            val who = when (structure) {
                CHECK -> listOf("Doer" to "Do the work asked of you.", "Checker" to "Review the doer's work and list what is wrong or missing.")
                DOERS -> listOf("Doer 1" to "Do the part you are given.", "Doer 2" to "Do the part you are given.")
                PIPE -> listOf("Planner" to "Make a short plan for the task.", "Builder" to "Carry out the plan.",
                    "Checker" to "Check the result against the task.")
                else -> listOf("Worker 1" to "Do the part you are given.", "Worker 2" to "Do the part you are given.")
            }
            val members = who.mapIndexed { i, (name, goal) ->
                val pick = others.getOrNull(i % (others.size + 1))
                TeamMember("m${i + 1}", name, goal, providerId = pick?.first.orEmpty(), model = pick?.second.orEmpty(), color = i)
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
    /** The signed-in agent (provider) the member runs on. Empty follows the chat's own. */
    val providerId: String = "",
    /** One of that provider's models. Empty: its default, or the chat's model when the provider is the chat's. */
    val model: String = "",
    val color: Int = 0,
    /** Added by the lead for one part of the work; the lead may remove it again without asking. */
    val helper: Boolean = false,
    /** How many messages of this member's chat the lead has already been told about. */
    val seen: Int = 0,
)
