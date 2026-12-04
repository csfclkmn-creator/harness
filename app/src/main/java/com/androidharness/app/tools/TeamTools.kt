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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The team tools of one lead chat. Ported from buddy-android's team and team_change tools (commit 54d409c28dd1e19678e9b156198f9714dfb50a3c). */
fun teamTools(team: TeamCoordinator, leadId: String): List<Tool> = listOf(TeamTool(team, leadId), TeamChangeTool(team, leadId))

const val TEAM_TOOL = "team"
const val TEAM_CHANGE_TOOL = "team_change"

private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

private fun JsonElement?.names(): List<String> = when (this) {
    is JsonArray -> mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
    is JsonPrimitive -> listOfNotNull(contentOrNull?.trim()?.takeIf(String::isNotEmpty))
    else -> emptyList()
}

private val memberSchema = Schema.obj(mapOf(
    "name" to Schema.string("The member's name."),
    "goal" to Schema.string("What the member is for."),
    "model" to Schema.string("Optional model id; empty follows this chat's model."),
), required = listOf("name"))

private fun newHelper(t: TeamConfig, spec: JsonObject): TeamMember? {
    val name = spec.text("name") ?: return null
    return TeamMember(t.nextId(), name.take(40), spec.text("goal").orEmpty().take(600), model = spec.text("model").orEmpty(),
        color = t.members.size, helper = true)
}

private class TeamTool(private val team: TeamCoordinator, private val leadId: String) : Tool {
    override val name = TEAM_TOOL
    override val description = "Hand work to the members of this chat's team, or add a helper. Each member is an agent of its own that remembers " +
        "what it did before. `to` names one member or several (they work at the same time); `message` is what is new for them. " +
        "By default the call waits and returns each member's answer; with wait=false it returns at once and their answers come to you later. " +
        "With no message it waits for members that are still working. `stop` stops the named members. `add` adds helpers for a part no member suits."
    override val parametersSchema = Schema.obj(mapOf(
        "to" to Schema.string("A member's name, or an array of names."),
        "message" to Schema.string("What to tell them."),
        "wait" to Schema.boolean("Wait for the answers (default true)."),
        "stop" to Schema.boolean("Stop the named members instead of telling them something."),
        "add" to Schema.array(memberSchema, "Helpers to add to the team; they can be told something in the same call."),
    ))
    override val isReadOnly = true

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val out = StringBuilder()
        (args["add"] as? JsonArray)?.takeIf { it.isNotEmpty() }?.let { specs ->
            val added = mutableListOf<String>()
            val skipped = mutableListOf<String>()
            team.update(leadId) { current ->
                var t = current ?: TeamConfig(handoff = TeamConfig.handoffs(TeamConfig.LEAD)[0])
                specs.forEach { spec ->
                    val member = (spec as? JsonObject)?.let { newHelper(t, it) }
                    if (member == null || t.members.size >= TeamConfig.MAX_MEMBERS || t.byName(member.name) != null) {
                        skipped += ((spec as? JsonObject)?.text("name") ?: "?")
                    } else { t = t.copy(members = t.members + member); added += member.name }
                }
                t
            }
            if (added.isNotEmpty()) out.append("Added ${added.joinToString()} to the team.\n")
            if (skipped.isNotEmpty()) out.append("Not added (no name, name taken, or the team is full): ${skipped.joinToString()}.\n")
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
    override val name = TEAM_CHANGE_TOOL
    override val description = "Change this chat's team. Remove a helper you added and no longer need; rename a member or give it a new goal " +
        "when its part changed (update); add a member. Changing the team's structure, workspace, hand-off or rules, or removing a member the user " +
        "set up, only when the user asks for it."
    override val parametersSchema = Schema.obj(mapOf(
        "remove" to Schema.string("Name of a member to remove, or an array of names."),
        "update" to Schema.obj(mapOf(
            "member" to Schema.string("The member to change."),
            "name" to Schema.string("New name."),
            "goal" to Schema.string("New goal."),
        ), required = listOf("member")),
        "add" to Schema.array(memberSchema, "Members to add."),
        "structure" to Schema.string("lead, check, doers or pipe."),
        "workspace" to Schema.string("look (members only read), same (the chat's folder) or sep (a folder per member)."),
        "handoff" to Schema.string("How work passes between members."),
        "rules" to Schema.string("Rules for the whole team."),
        "user_approved" to Schema.boolean("Set true only after the user has said, in this chat, that a member they set up may be removed."),
    ))
    override val isReadOnly = true

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val current = team.team(leadId) ?: return ToolResult(false, "This chat has no team.")
        val out = mutableListOf<String>()
        for (n in args["remove"].names()) {
            val m = current.byName(n)
            if (m == null) { out += "No member named \"$n\"."; continue }
            if (!m.helper && args["user_approved"]?.jsonPrimitive?.booleanOrNull != true) {
                out += "${m.name} was set up by the user: ask the user whether to remove it, then call again with user_approved=true."
                continue
            }
            team.removeMember(leadId, m.id)
            out += "Removed ${m.name}."
        }
        (args["update"] as? JsonObject)?.let { u ->
            val target = u.text("member")?.let { current.byName(it) }
            if (target == null) out += "No member named \"${u.text("member").orEmpty()}\"."
            else {
                team.update(leadId) { t -> t?.copy(members = t.members.map { m ->
                    if (m.id != target.id) m else m.copy(name = u.text("name")?.take(40) ?: m.name, goal = u.text("goal")?.take(600) ?: m.goal)
                }) }
                out += "Updated ${target.name}."
            }
        }
        (args["add"] as? JsonArray)?.let { specs ->
            team.update(leadId) { t0 ->
                var t = t0 ?: return@update null
                specs.forEach { spec ->
                    val member = (spec as? JsonObject)?.let { newHelper(t, it) }?.copy(helper = false)
                    if (member != null && t.members.size < TeamConfig.MAX_MEMBERS && t.byName(member.name) == null) {
                        t = t.copy(members = t.members + member); out += "Added ${member.name}."
                    }
                }
                t
            }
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
