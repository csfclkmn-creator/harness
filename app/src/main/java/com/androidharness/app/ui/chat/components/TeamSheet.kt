package com.androidharness.app.ui.chat.components

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.androidharness.app.agent.TeamAgentChoice
import com.androidharness.app.agent.TeamPrompts
import com.androidharness.app.data.TeamConfig
import com.androidharness.app.data.TeamMember

private val teamDark = listOf(0xFF6FA8FF, 0xFF5CC08A, 0xFFB48CFF, 0xFFE8C15A, 0xFFF08DB5, 0xFF5FD0D0)
private val teamLight = listOf(0xFF2563C9, 0xFF1E7F4E, 0xFF7445C7, 0xFF8A6A00, 0xFFB93A76, 0xFF0F7C7C)

/** A member's colour, from buddy-android's palette. */
fun teamColor(index: Int, dark: Boolean): Color =
    Color((if (dark) teamDark else teamLight)[Math.floorMod(index, teamDark.size)])

/** A member's answer in the lead's chat, under its name and colour. [text] is a note made by TeamPrompts.note. */
@Composable
fun TeamNoteCard(text: String) {
    val end = text.indexOf(']')
    val color = text.substring(TeamPrompts.NOTE_PREFIX.length, end.coerceAtLeast(TeamPrompts.NOTE_PREFIX.length)).toIntOrNull() ?: 0
    val rest = text.substring((end + 1).coerceAtLeast(0)).trimStart()
    val name = rest.substringBefore('\n')
    val body = rest.substringAfter('\n', "")
    val accent = teamColor(color, isSystemInDarkTheme())
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(accent, RoundedCornerShape(2.dp)))
        Column(Modifier.padding(start = 10.dp)) {
            Text(name, style = MaterialTheme.typography.labelLarge, color = accent)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * The team of a chat: a switch, the shape of the team, where members work, and who the members are with the agent and
 * model each runs on. The chat's own agent leads; members are agents of their own with a chat each. Ported from
 * buddy-android's team setup (commit 54d409c28dd1e19678e9b156198f9714dfb50a3c).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TeamSheet(
    team: TeamConfig?,
    saved: TeamConfig?,
    choices: List<TeamAgentChoice>,
    leadProviderId: String?,
    onSave: (TeamConfig?) -> Unit,
    onOpenMember: (memberId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(team) }
    val current = draft
    val others = choices.filter { it.signedIn && it.providerId != leadProviderId }.map { it.providerId to it.models.firstOrNull().orEmpty() }
    val dark = isSystemInDarkTheme()
    val unsignedMember = current?.members?.firstOrNull { m -> m.providerId.isNotBlank() && choices.firstOrNull { it.providerId == m.providerId }?.signedIn != true }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Team", style = MaterialTheme.typography.titleLarge)
                    Text("This chat's agent leads a team of other agents and hands them work.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = current != null, onCheckedChange = { on ->
                    draft = if (on) (saved ?: TeamConfig.preset(TeamConfig.LEAD, others)) else null
                })
            }
            if (current != null) {
                Text("Shape", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamConfig.structures.forEach { s ->
                        FilterChip(selected = current.structure == s, onClick = {
                            val untouched = current.members == TeamConfig.preset(current.structure, others).members
                            draft = if (untouched) TeamConfig.preset(s, others).copy(workspace = current.workspace, rules = current.rules)
                                else current.copy(structure = s, handoff = TeamConfig.handoffs(s)[0])
                        }, label = { Text(TeamConfig.structureLabel(s)) })
                    }
                }
                Text("Where members work", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamConfig.workspaces.forEach { w ->
                        FilterChip(selected = current.workspace == w, onClick = { draft = current.copy(workspace = w) },
                            label = { Text(TeamConfig.workspaceLabel(w)) })
                    }
                }
                Text(when (current.workspace) {
                    TeamConfig.LOOK -> "Members only look things up and report. They cannot change anything; the lead makes every change."
                    TeamConfig.SEP -> "Each member works in a folder of its own inside this chat's folder, and cannot see the rest."
                    else -> "Members work in this chat's folder, on the same files."
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Text("Members", style = MaterialTheme.typography.titleSmall)
                current.members.forEachIndexed { index, m ->
                    fun change(next: TeamMember) { draft = current.copy(members = current.members.toMutableList().also { it[index] = next }) }
                    val agent = choices.firstOrNull { it.providerId == m.providerId.ifBlank { leadProviderId.orEmpty() } }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(6.dp).height(40.dp).background(teamColor(m.color, dark), RoundedCornerShape(3.dp)))
                            OutlinedTextField(m.name, { v -> change(m.copy(name = v.take(40))) },
                                Modifier.weight(1f).padding(start = 8.dp), label = { Text(if (m.helper) "Name (helper)" else "Name") }, singleLine = true)
                            IconButton(onClick = { draft = current.copy(members = current.members.filterIndexed { i, _ -> i != index }) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove ${m.name}")
                            }
                        }
                        OutlinedTextField(m.goal, { v -> change(m.copy(goal = v.take(600))) },
                            Modifier.fillMaxWidth(), label = { Text("What it is for") })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Picker("Agent", if (m.providerId.isBlank()) "Same as this chat" else choices.firstOrNull { it.providerId == m.providerId }?.name ?: m.providerId,
                                listOf<Triple<String, String, Boolean>>(Triple("", "Same as this chat", true)) +
                                    choices.map { Triple(it.providerId, if (it.signedIn) it.name else "${it.name} (not signed in)", it.signedIn) },
                                Modifier.weight(1f)) { id -> change(m.copy(providerId = if (id == leadProviderId) "" else id, model = "")) }
                            Picker("Model", m.model.ifBlank { "Default" },
                                listOf<Triple<String, String, Boolean>>(Triple("", "Default", true)) + agent?.models.orEmpty().map { Triple(it, it, true) },
                                Modifier.weight(1f)) { id -> change(m.copy(model = id)) }
                        }
                        if (team?.member(m.id) != null) TextButton(onClick = { onOpenMember(m.id) }) { Text("Open ${m.name}'s chat") }
                    }
                }
                OutlinedButton(onClick = {
                    val n = current.members.size + 1
                    draft = current.copy(members = current.members + TeamMember(current.nextId(), "Member $n", color = current.members.size))
                }) { Icon(Icons.Outlined.Add, contentDescription = null); Text("Add member") }

                Text("Hand-off", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamConfig.handoffs(current.structure).forEach { h ->
                        FilterChip(selected = current.handoff == h, onClick = { draft = current.copy(handoff = h) }, label = { Text(h) })
                    }
                }
                OutlinedTextField(current.handoff, { v -> draft = current.copy(handoff = v.take(400)) }, Modifier.fillMaxWidth(),
                    label = { Text("Hand-off") })
                OutlinedTextField(current.rules, { v -> draft = current.copy(rules = v.take(800)) }, Modifier.fillMaxWidth(),
                    label = { Text("Rules for the whole team (optional)") })
            }
            if (unsignedMember != null) Text("${unsignedMember.name} is set to an agent that isn't signed in. Sign in, or choose another agent.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Button(onClick = { onSave(draft); onDismiss() }, Modifier.fillMaxWidth(), enabled = unsignedMember == null) { Text("Save") }
        }
    }
}

/** A drop-down list of (value, label, enabled). */
@Composable
private fun Picker(label: String, current: String, options: List<Triple<String, String, Boolean>>, modifier: Modifier, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.Start) {
                Text(label, style = MaterialTheme.typography.labelSmall)
                Text(current, maxLines = 1)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, text, enabled) ->
                DropdownMenuItem(text = { Text(text) }, enabled = enabled, onClick = { open = false; onPick(value) })
            }
        }
    }
}
