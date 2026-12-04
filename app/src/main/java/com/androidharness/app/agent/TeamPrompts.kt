package com.androidharness.app.agent

import com.androidharness.app.data.TeamConfig
import com.androidharness.app.data.TeamMember

/** The words a team's lead and members are given. Ported from buddy-android's Team.brief and Team.memberPrompt. */
object TeamPrompts {
    /** Marks a message the team lead sent to a member, so the member's chat shows who wrote it. */
    const val FROM_LEAD = "[From the team lead] "

    /** A note in the lead's chat starts with this, then the member's colour index and name: "[team:2] Name", then its words. */
    const val NOTE_PREFIX = "[team:"

    /** Told to the lead after the user set up the team it proposed (or switched one on), so it goes on with the task. */
    const val KICKOFF = "The user set up the team (it is in the brief above) and started it. " +
        "Carry on now with what they asked for before the setup, with the team: they won't say it again."

    /** A message the user wrote to members directly, shown in the lead's chat (never sent to the model): "[team-to] Names", then the words. */
    const val TO_PREFIX = "[team-to] "

    /** Starts what the user said to a member directly, so the member's chat shows who wrote it. */
    const val DIRECT = "[From the user, directly]\n"

    /** Which recipient stands for the lead chat's own agent in the recipient chooser. */
    const val LEADER = "*lead"

    /** A line in the lead's chat saying the team was switched on, changed or off (never sent to the model). */
    const val EVENT_PREFIX = "[team-event] "

    /** Ends a leader message that also went to members; such a message cannot be edited. */
    const val ALSO_WENT = "[This also went to "

    /** A small line above the user's own message when it also went to members: "[team-tag] Leader, Names". */
    const val TAG_PREFIX = "[team-tag] "

    fun isShownOnly(text: String) = text.startsWith(NOTE_PREFIX) || text.startsWith(TO_PREFIX) || text.startsWith(EVENT_PREFIX) ||
        text.startsWith(TAG_PREFIX)

    fun to(names: List<String>, text: String): String = "$TO_PREFIX${names.joinToString(", ") { it.replace('\n', ' ') }}\n$text"

    /** Splits the member's name from the agent and model it ran on, in a note's first line. */
    const val VIA = '\u001F'

    /** Starts the optional second line of a note: the message the answer is for. */
    const val QUOTE = '\u001E'

    /** Starts the last line of a note: the files the member wrote for this answer. */
    const val FILES = '\u001D'

    /** Who wrote a note (colour and name), so consecutive notes of one member can be folded together. */
    fun noteWho(text: String): String {
        val end = text.indexOf(']')
        if (end < 0) return text
        return text.substring(0, end) + "|" + text.substring(end + 1).trimStart().substringBefore('\n').substringBefore(VIA)
    }

    fun note(m: TeamMember, text: String, via: String? = null, quote: String? = null, files: List<String> = emptyList()): String =
        "$NOTE_PREFIX${m.color}] ${m.name.replace('\n', ' ')}${if (via.isNullOrBlank()) "" else "$VIA${via.replace('\n', ' ')}"}\n" +
            (if (quote.isNullOrBlank()) "" else "$QUOTE${clip(quote.replace('\n', ' '), 160)}\n") + text +
            (if (files.isEmpty()) "" else "\n$FILES${files.joinToString(", ")}")

    fun clip(text: String, max: Int) = if (text.length <= max) text else text.take(max).trimEnd() + "…"

    fun brief(t: TeamConfig, small: Boolean = false, agentOf: (TeamMember) -> String = { it.model }): String {
        val b = StringBuilder("[This chat has a team that you lead. ")
        b.append(when (t.structure) {
            TeamConfig.LEAD -> "Leader + workers: split a task into parts, give each worker its part (several at once in one team call), check their work and put it together."
            TeamConfig.CHECK -> "Doer + checker: the doer does the work, the checker reviews it, and you pass the checker's findings back to the doer until it passes."
            TeamConfig.DOERS -> "Doers with their own goals: give each doer its part of a task at the same time (one team call), then put their work together."
            else -> "Pipeline: a task goes through the members in this order, one after another; give each the task with the reports of the ones before it, then answer the user from the last one."
        })
        b.append(" Members: ")
        if (t.members.isEmpty()) b.append("none yet")
        t.members.forEachIndexed { i, m ->
            b.append(if (i > 0) "; " else "").append(i + 1).append(". ").append(m.name)
            agentOf(m).takeIf { it.isNotBlank() }?.let { b.append(" (").append(it).append(")") }
            if (m.goal.isNotBlank()) b.append(": ").append(clip(m.goal, 300))
        }
        // A small model reads "ask the doer" as the question tool (a card for the user), or names nobody (buddy-android, measured there).
        b.append(if (small) ". Hand work to them with the team tool (to, message); when the user says to ask or tell a member something, " +
            "that is the team tool too, to that member only (the question tool only shows a question to the user): " +
            "each is an agent of its own that remembers what it did here before, so say only what is new. "
            else ". Hand work to them with the team tool (to, message): each is an agent of its own that remembers what it did here before, so say only what is new. ")
        b.append(when (t.workspace) {
            TeamConfig.LOOK -> "Members only look things up and report: you make every change yourself. "
            TeamConfig.SEP -> "Each member works in a folder of its own inside this chat's folder (" + t.members.joinToString("; ") { "${it.name}: team/${folderName(it)}" } + "), and cannot see the rest of it: give each what it needs and bring the results together. "
            else -> "Members work like you, in this chat's folder, on the same files: give them parts that don't clash. "
        })
        if (t.handoff.isNotBlank()) b.append("Hand-off: ").append(clip(t.handoff, 400)).append(". ")
        if (t.rules.isNotBlank()) b.append("The team's rules (pass them on where they matter): ").append(clip(t.rules, 800)).append(". ")
        // Not in buddy-android's brief: Harness's own coding prompt tells the model to do the work itself, so the team has to say it wins.
        b.append("Delegate by default: when a task has parts, give them to the members yourself, without waiting for the user to ask, " +
            "and do not do those parts yourself. Use the team tool for this (the task tool is for subagents, not your team). ")
        if (t.structure == TeamConfig.LEAD || t.structure == TeamConfig.DOERS)
            b.append("Parts that don't depend on each other go out at the same time: put all those members in ONE team call (to: their names), never one call after another. ")
        b.append("A quick question you can answer yourself needs no member. The user can also write to members directly. " +
            "For a part no member suits, add a helper with the team tool (add); remove the ones you added and no longer need with team_change (remove). " +
            "When a member's part changes (the user's plans did), rename it to fit and give it its new goal (team_change update: member, name, goal). " +
            "Other changes to the team (team_change) only when the user asks for them.]\n\n")
        return b.toString()
    }

    fun memberPrompt(t: TeamConfig, m: TeamMember): String {
        val look = t.workspace == TeamConfig.LOOK
        val others = t.members.filter { it.id != m.id }.joinToString(", ") { it.name }
        return "You are \"${m.name}\", a member of a team of agents in a chat in this app. The chat's own agent leads the team" +
            (if (others.isNotEmpty()) "; the other members: $others" else "") + ". Messages come to you from the leader or from the user, " +
            "again and again while the team lasts: you remember what you did before.\n" +
            (if (m.goal.isBlank()) "" else "What you are for: ${m.goal}\n") +
            (if (look) "- Only look things up. Never send, post, buy, pay, book, delete, install or change settings, and don't sign in anywhere. " +
                "Do not create or change files in the workspace. If your part needs one of those, say what should be done.\n"
            else "- You work like the chat's agent: you may make and change things. What you send, post, buy or delete comes to the user on a card first, in your name.\n") +
            "- You can't ask the user questions: where something is unclear, decide sensibly and say what you assumed.\n" +
            "- You have no phone screen: use the browser tools for anything visual.\n" +
            (if (look) "- Files: read what you need and change nothing.\n"
            else if (t.workspace == TeamConfig.SEP) "- Files: you work in a folder of your own (where you start); you cannot see the chat's own folder, so the leader gives you what you need. " +
                "Name in your answer every file you made or changed.\n"
            else "- Files: you work in the chat's own folder, where the others work too: change only what your part is about, and name in your answer every file you made or changed.\n") +
            (if (t.rules.isBlank()) "" else "- The team's rules: ${t.rules}\n") +
            "- Answer shortly, for the one who wrote: what you did or found, what is left, and nothing else.\n\n"
    }

    /** Stays the same when the member is renamed, so it keeps its folder. */
    fun folderName(m: TeamMember) = m.id
}
