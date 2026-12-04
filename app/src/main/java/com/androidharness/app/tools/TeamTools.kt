package com.androidharness.app.tools

import com.androidharness.app.agent.TeamCoordinator
import com.androidharness.app.data.TeamConfig
import com.androidharness.app.data.TeamMember
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * The team tools of one lead chat. Ported from buddy-android's team, team_change and team_start tools
 * (commit 54d409c28dd1e19678e9b156198f9714dfb50a3c). `team` hands out work and is not run alongside itself; team_change
 * changes the team and asks the user first, like any tool that is not read-only.
 */
fun teamTools(team: TeamCoordinator, leadId: String): List<Tool> = listOf(TeamTool(team, leadId), TeamChangeTool(team, leadId))

/** In a chat with no team: the lead can propose one, which opens the team sheet for the user. */
fun teamStartTools(team: TeamCoordinator, leadId: String, hasLast: Boolean): List<Tool> = listOf(TeamStartTool(team, leadId, hasLast))

private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

private fun JsonElement?.names(): List<String> = when (this) {
    is JsonArray -> mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
    is JsonPrimitive -> listOfNotNull(contentOrNull?.trim()?.takeIf(String::isNotEmpty))
    else -> emptyList()
}

private val memberSchema = Schema.obj(mapOf(
    "name" to Schema.string("A few words the user sees, e.g. Research."),
    "goal" to Schema.string("What the member is for, in a line."),
    "agent" to Schema.string("Optional: a signed-in agent (provider) by its name. Default: this chat's own."),
    "model" to Schema.string("Optional: one of that agent's models. Default: its own."),
), required = listOf("name"))

/** The member a spec describes, or why it cannot be made. */
private suspend fun memberFrom(team: TeamCoordinator, id: String, color: Int, helper: Boolean, spec: JsonObject): Pair<TeamMember?, String?> {
    val name = spec.text("name") ?: return null to "a member needs a name"
    var providerId = ""
    var model = spec.text("model").orEmpty()
    spec.text("agent")?.let { wanted ->
        val choice = team.choices().firstOrNull { it.providerId.equals(wanted, true) || it.name.equals(wanted, true) }
            ?: return null to "$name: no agent called \"$wanted\""
        if (!choice.signedIn) return null to "$name: ${choice.name} isn't signed in"
        providerId = choice.providerId
        if (model.isEmpty()) model = choice.models.firstOrNull().orEmpty()
    }
    return TeamMember(id, name.take(40), spec.text("goal").orEmpty().take(600), providerId, model, color, helper) to null
}

private class TeamTool(private val team: TeamCoordinator, private val leadId: String) : Tool {
    override val name = "team"
    override val description = "Hand work to the members of this chat's team, or add a helper. Each member is an agent of its own that remembers " +
        "what it did before. `to` names one member or several (they work at the same time); `message` is what is new for them. " +
        "By default the call waits and returns each member's answer; with wait=false it returns at once and their answers come to you later. " +
        "A member still working on an earlier message is waited for (or the call is refused when wait=false). " +
        "With no message it waits for members that are still working. `stop` stops the named members. `add` adds helpers for a part no member suits. " +
        "What a member answers also shows in the chat under its name, so don't repeat it to the user."
    override val parametersSchema = Schema.obj(mapOf(
        "to" to Schema.string("A member's name, or an array of names."),
        "message" to Schema.string("What to tell them."),
        "wait" to Schema.boolean("Wait for the answers (default true)."),
        "stop" to Schema.boolean("Stop the named members instead of telling them something."),
        "add" to Schema.array(memberSchema, "Helpers to add to the team for this task; they can be told something in the same call."),
    ))
    override val isReadOnly = true

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val out = StringBuilder()
        val added = mutableListOf<TeamMember>()
        val skipped = mutableListOf<String>()
        (args["add"] as? JsonArray)?.takeIf { it.isNotEmpty() }?.let { specs ->
            val start = team.team(leadId) ?: TeamConfig(handoff = TeamConfig.handoffs(TeamConfig.LEAD)[0], workspace = TeamConfig.LOOK)
            var next = start
            for (spec in specs) {
                val (member, why) = memberFrom(team, next.nextId(), next.members.size, true, spec as? JsonObject ?: JsonObject(emptyMap()))
                if (member == null) skipped += why.orEmpty()
                else if (next.byName(member.name) != null) skipped += "${member.name}: that name is taken"
                else { next = next.copy(members = next.members + member); added += member }
            }
            if (added.isNotEmpty()) {
                // Helpers are added on the freshest saved team; a chat with no team gets one (leader + workers, members look only).
                team.update(leadId) { cur ->
                    var t = cur ?: start.copy(members = emptyList())
                    added.forEach { a -> t = t.copy(members = t.members + a.copy(id = t.nextId(), color = t.members.size)) }
                    t
                }
                out.append("Added ${added.joinToString { it.name }} to the team.\n")
            }
            if (skipped.isNotEmpty()) out.append("Not added: ${skipped.joinToString("; ")}.\n")
        }
        val to = args["to"].names()
        val message = args.text("message")
        val wait = args["wait"]?.jsonPrimitive?.booleanOrNull ?: true
        val reply = when {
            args["stop"]?.jsonPrimitive?.booleanOrNull == true ->
                if (to.isEmpty()) return ToolResult(false, "Name the members to stop in `to`.") else team.stopMember(leadId, to)
            to.isNotEmpty() && message != null -> team.send(leadId, to, message, wait)
            to.isNotEmpty() -> return ToolResult(false, "Give a `message` for ${to.joinToString()}.")
            message != null -> return ToolResult(false, "Name who the message is for in `to`.")
            args["add"] != null -> ""
            else -> team.waitFor(leadId)
        }
        return ToolResult(true, (out.toString() + reply).trim().ifEmpty { "Done." })
    }
}

private class TeamChangeTool(private val team: TeamCoordinator, private val leadId: String) : Tool {
    override val name = "team_change"
    override val description = "Change this chat's team: add or remove a member, give a member another agent or model, change the team's " +
        "shape (structure), where members work (workspace), the hand-off or the rules. The user is asked before it runs. A member's name and goal " +
        "you may update yourself when its part changes (update: member, name, goal). Anything else only when the user asks for it. " +
        "Remove the helpers you added and no longer need."
    override val parametersSchema = Schema.obj(mapOf(
        "remove" to Schema.string("Name of a member to remove, or an array of names."),
        "update" to Schema.obj(mapOf(
            "member" to Schema.string("The member to change."),
            "name" to Schema.string("New name."),
            "goal" to Schema.string("New goal."),
            "agent" to Schema.string("Another signed-in agent (provider) for it, by name."),
            "model" to Schema.string("Another model for it."),
        ), required = listOf("member")),
        "add" to Schema.array(memberSchema, "Members to add."),
        "structure" to Schema.string("lead, check, doers or pipe."),
        "workspace" to Schema.string("look (members only read), same (the chat's folder) or sep (a folder per member)."),
        "handoff" to Schema.string("How work passes between members."),
        "rules" to Schema.string("Rules for the whole team."),
    ))
    // Not read-only on purpose: changing who is on the team and how it works goes through the user's approval.
    override val isReadOnly = false

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val current = team.team(leadId) ?: return ToolResult(false, "This chat has no team.")
        val out = mutableListOf<String>()
        for (n in args["remove"].names()) {
            val m = current.byName(n)
            if (m == null) { out += "No member named \"$n\"."; continue }
            team.removeMember(leadId, m.id)
            out += "Removed ${m.name}."
        }
        (args["update"] as? JsonObject)?.let { u ->
            val target = u.text("member")?.let { current.byName(it) }
            if (target == null) out += "No member named \"${u.text("member").orEmpty()}\"."
            else {
                val (changed, why) = if (u.text("agent") != null || u.text("model") != null)
                    memberFrom(team, target.id, target.color, target.helper,
                        JsonObject(mapOf("name" to JsonPrimitive(target.name)) +
                            listOfNotNull(u["agent"]?.let { "agent" to it }, u["model"]?.let { "model" to it }).toMap()))
                    else target to null
                if (changed == null) out += "Not changed: $why."
                else {
                    team.update(leadId) { t -> t?.copy(members = t.members.map { m ->
                        if (m.id != target.id) m else m.copy(name = u.text("name")?.take(40) ?: m.name, goal = u.text("goal")?.take(600) ?: m.goal,
                            providerId = if (u.text("agent") != null || u.text("model") != null) changed.providerId else m.providerId,
                            model = if (u.text("agent") != null || u.text("model") != null) changed.model else m.model)
                    }) }
                    out += "Updated ${target.name}."
                }
            }
        }
        (args["add"] as? JsonArray)?.forEach { spec ->
            val fresh = team.team(leadId) ?: return@forEach
            val (member, why) = memberFrom(team, fresh.nextId(), fresh.members.size, false, spec as? JsonObject ?: JsonObject(emptyMap()))
            if (member == null) out += "Not added: $why."
            else if (fresh.byName(member.name) != null) out += "Not added: ${member.name} is a name already in use."
            else { team.update(leadId) { t -> t?.copy(members = t.members + member.copy(id = t.nextId())) }; out += "Added ${member.name}." }
        }
        val structure = args.text("structure")?.takeIf { it in TeamConfig.structures }
        val workspace = args.text("workspace")?.takeIf { it in TeamConfig.workspaces }
        val handoff = args.text("handoff")
        val rules = args.text("rules")
        if (structure != null || workspace != null || handoff != null || rules != null) {
            team.update(leadId) { t -> t?.copy(
                structure = structure ?: t.structure, workspace = workspace ?: t.workspace,
                handoff = handoff?.take(400) ?: if (structure != null) TeamConfig.handoffs(structure)[0] else t.handoff,
                rules = rules?.take(800) ?: t.rules) }
            out += "Team settings changed."
        }
        return ToolResult(true, out.joinToString("\n").ifEmpty { "Nothing to change." })
    }
}

private class TeamStartTool(private val team: TeamCoordinator, private val leadId: String, private val hasLast: Boolean) : Tool {
    override val name = "team_start"
    override val description = "Only when the user asks for a team in a chat that has none (\"start a team for this\", \"turn the team back on\"): " +
        "the team setup opens on their screen with what they said filled in, and the team starts when they save it. " +
        "Pass ONLY what the user said in so many words: no member, agent, model, goal or setting they didn't name. " +
        "End your turn after calling it; when the user has started the team you are told to carry on with the task."
    override val parametersSchema = Schema.obj(mapOf(
        "restore" to Schema.boolean("The team this chat had last, as it was (then leave the rest out)."),
        "structure" to Schema.string("Only if the user said it: lead (leader + workers), pipe (one after another), check (doer + checker) or doers."),
        "members" to Schema.array(memberSchema, "Only the members the user named, in order; none if they named none."),
        "workspace" to Schema.string("Only if the user said it: look (only look things up), same (the chat's folder) or sep (a folder per member)."),
        "handoff" to Schema.string("Only if the user said how work is handed on."),
        "rules" to Schema.string("Only if the user gave rules for the team."),
    ))
    override val isReadOnly = true

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        if (team.team(leadId) != null) return ToolResult(false, "This chat already has a team.")
        val last = if (args["restore"]?.jsonPrimitive?.booleanOrNull == true)
            team.lastTeam(leadId) ?: return ToolResult(false, "This chat has no earlier team to restore.") else null
        val structure = args.text("structure")?.takeIf { it in TeamConfig.structures } ?: last?.structure ?: TeamConfig.LEAD
        var proposal = last ?: team.defaultTeam(leadId, structure)
        val named = mutableListOf<TeamMember>()
        val skipped = mutableListOf<String>()
        (args["members"] as? JsonArray)?.forEachIndexed { i, spec ->
            val (member, why) = memberFrom(team, "m${i + 1}", i, false, spec as? JsonObject ?: JsonObject(emptyMap()))
            if (member == null) skipped += why.orEmpty() else named += member
        }
        if (named.isNotEmpty()) proposal = proposal.copy(members = named)
        proposal = proposal.copy(structure = structure,
            workspace = args.text("workspace")?.takeIf { it in TeamConfig.workspaces } ?: proposal.workspace,
            handoff = args.text("handoff")?.take(400) ?: if (last == null) TeamConfig.handoffs(structure)[0] else proposal.handoff,
            rules = args.text("rules")?.take(800) ?: proposal.rules)
        team.propose(leadId, proposal)
        return ToolResult(true, "The team setup is open on the user's screen" +
            (if (skipped.isNotEmpty()) " (left out: ${skipped.joinToString("; ")})" else "") +
            ". It starts when they save it; end your turn now.")
    }
}
