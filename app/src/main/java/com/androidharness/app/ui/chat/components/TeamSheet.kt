package com.androidharness.app.ui.chat.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.androidharness.app.data.TeamConfig
import com.androidharness.app.data.TeamMember

/**
 * The team of a chat: a switch, the shape of the team, where members work, and who the members are. The chat's own agent
 * leads; members are agents of their own with a chat each. Ported from buddy-android's team setup (commit 54d409c28dd1e19678e9b156198f9714dfb50a3c).
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TeamSheet(
    team: TeamConfig?,
    onSave: (TeamConfig?) -> Unit,
    onOpenMember: (memberId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(team) }
    val current = draft
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Team", style = MaterialTheme.typography.titleLarge)
                    Text("This chat's agent leads a team of other agents and hands them work.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = current != null, onCheckedChange = { on ->
                    draft = if (on) TeamConfig.preset(TeamConfig.LEAD) else null
                })
            }
            if (current != null) {
                Text("Shape", style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamConfig.structures.forEach { s ->
                        FilterChip(selected = current.structure == s, onClick = {
                            val untouched = current.members == TeamConfig.preset(current.structure).members
                            draft = if (untouched) TeamConfig.preset(s).copy(workspace = current.workspace, rules = current.rules)
                                else current.copy(structure = s, handoff = TeamConfig.handoffs(s)[0])
                        }, label = { Text(TeamConfig.structureLabel(s)) })
                    }
                }
                Text("Where members work", style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamConfig.workspaces.forEach { w ->
                        FilterChip(selected = current.workspace == w, onClick = { draft = current.copy(workspace = w) },
                            label = { Text(TeamConfig.workspaceLabel(w)) })
                    }
                }
                Text(when (current.workspace) {
                    TeamConfig.LOOK -> "Members only look things up and report. The lead makes every change."
                    TeamConfig.SEP -> "Each member works in a folder of its own inside this chat's folder."
                    else -> "Members work in this chat's folder, on the same files."
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Text("Members", style = MaterialTheme.typography.titleSmall)
                current.members.forEachIndexed { index, m ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            OutlinedTextField(m.name, { v -> draft = current.copy(members = current.members.toMutableList().also { it[index] = m.copy(name = v.take(40)) }) },
                                Modifier.weight(1f), label = { Text(if (m.helper) "Name (helper)" else "Name") }, singleLine = true)
                            IconButton(onClick = { draft = current.copy(members = current.members.filterIndexed { i, _ -> i != index }) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove ${m.name}")
                            }
                        }
                        OutlinedTextField(m.goal, { v -> draft = current.copy(members = current.members.toMutableList().also { it[index] = m.copy(goal = v.take(600)) }) },
                            Modifier.fillMaxWidth(), label = { Text("What it is for") })
                        OutlinedTextField(m.model, { v -> draft = current.copy(members = current.members.toMutableList().also { it[index] = m.copy(model = v.trim()) }) },
                            Modifier.fillMaxWidth(), label = { Text("Model (empty: this chat's model)") }, singleLine = true)
                        if (team?.member(m.id) != null) TextButton(onClick = { onOpenMember(m.id) }) { Text("Open ${m.name}'s chat") }
                    }
                }
                if (current.members.size < TeamConfig.MAX_MEMBERS) OutlinedButton(onClick = {
                    draft = current.copy(members = current.members + TeamMember(current.nextId(), "Member ${current.members.size + 1}",
                        color = current.members.size))
                }) { Icon(Icons.Outlined.Add, contentDescription = null); Text("Add member") }

                Text("Hand-off", style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamConfig.handoffs(current.structure).forEach { h ->
                        FilterChip(selected = current.handoff == h, onClick = { draft = current.copy(handoff = h) }, label = { Text(h) })
                    }
                }
                OutlinedTextField(current.handoff, { v -> draft = current.copy(handoff = v.take(400)) }, Modifier.fillMaxWidth(),
                    label = { Text("Hand-off") })
                OutlinedTextField(current.rules, { v -> draft = current.copy(rules = v.take(800)) }, Modifier.fillMaxWidth(),
                    label = { Text("Rules for the whole team (optional)") })
            }
            Button(onClick = { onSave(draft); onDismiss() }, Modifier.fillMaxWidth()) { Text("Save") }
        }
    }
}
