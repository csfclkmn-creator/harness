package com.androidharness.app.ui.chat.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import com.androidharness.app.agent.TeamAgentChoice
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.androidharness.app.agent.TeamPrompts
import com.androidharness.app.data.TeamConfig

/**
 * The "To" chip in a team chat's composer: who the next message goes to. [selected] holds [TeamPrompts.LEADER] and member ids;
 * empty means the leader. Tapping it opens the send-to sheet. Ported from paintTo of buddy-android's TeamUi.
 */
@Composable
fun TeamToChip(team: TeamConfig, selected: Set<String>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val ids = team.members.map { it.id }
    val chosen = selected.filter { it == TeamPrompts.LEADER || it in ids }.toSet().ifEmpty { setOf(TeamPrompts.LEADER) }
    val label = if (chosen.size == 1) "To " + (team.member(chosen.first())?.name ?: "Leader") else "To ${chosen.size}"
    val shape = RoundedCornerShape(16.dp)
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Surface(
            shape = shape, color = Color.Transparent,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.height(32.dp).clip(shape).clickable(onClick = onClick),
        ) {
            Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                chosen.take(3).forEach { id ->
                    val color = if (id == TeamPrompts.LEADER) teamLeaderColor(dark) else teamColor(team.member(id)?.color ?: 0, dark)
                    Box(Modifier.padding(end = 4.dp).size(10.dp).background(color, CircleShape))
                }
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 2.dp))
            }
        }
    }
}

/** The send-to sheet: a tickable row for the leader and every member, with its agent and what it is doing; Everyone and Done. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamSendSheet(
    team: TeamConfig,
    selected: Set<String>,
    states: Map<String, String>,
    choices: List<TeamAgentChoice>,
    leadProviderId: String?,
    onChange: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val ids = listOf(TeamPrompts.LEADER) + team.members.map { it.id }
    val current = selected.filter { it in ids }.toSet().ifEmpty { setOf(TeamPrompts.LEADER) }
    fun set(next: Set<String>) = onChange(if (next.isEmpty() || next == setOf(TeamPrompts.LEADER)) emptySet() else next)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text("Send to", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            ids.forEach { id ->
                val member = team.member(id)
                val color = if (member == null) teamLeaderColor(dark) else teamColor(member.color, dark)
                val agent = choices.firstOrNull { it.providerId == (member?.providerId?.ifBlank { null } ?: leadProviderId.orEmpty()) }
                val sub = if (member == null) "this chat" else listOfNotNull(agent?.name, member.model.takeIf { it.isNotBlank() }).joinToString(" · ")
                val on = id in current
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .clickable { set(if (on) current - id else current + id) }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp).border(2.dp, if (on) color else scheme.outlineVariant, CircleShape).padding(5.dp)
                        .background(if (on) color else Color.Transparent, CircleShape))
                    Box(Modifier.padding(start = 12.dp).size(28.dp).background(color.copy(alpha = 0.25f), CircleShape).border(2.dp, color, CircleShape))
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(member?.name ?: "Leader", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        if (sub.isNotBlank()) Text(sub, fontSize = 11.sp, color = scheme.onSurfaceVariant, maxLines = 1)
                    }
                    states[id]?.let { Text(it, fontSize = 11.sp, color = scheme.onSurfaceVariant) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { set(if (current.size == ids.size) emptySet() else ids.toSet()) }, Modifier.weight(1f).height(48.dp)) { Text("Everyone") }
                Button(onClick = onDismiss, Modifier.weight(2f).height(48.dp)) { Text("Done") }
            }
        }
    }
}

/** What the user wrote to members directly, in the lead's chat: "To Names", then the words. [text] is made by TeamPrompts.to. */
@Composable
fun TeamToCard(text: String) {
    val body = text.removePrefix(TeamPrompts.TO_PREFIX)
    val names = body.substringBefore('\n')
    val words = body.substringAfter('\n', "")
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.End) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text("To $names", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(words, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

/** "Team on: ...", "Team changed: ..." or "Team off" in the lead's chat. [text] starts with TeamPrompts.EVENT_PREFIX. */
@Composable
fun TeamEventLine(text: String) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        Text(text.removePrefix(TeamPrompts.EVENT_PREFIX), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The small line above the user's message when it also went to members. [text] starts with TeamPrompts.TAG_PREFIX. */
@Composable
fun TeamTagLine(text: String) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp), horizontalArrangement = Arrangement.End) {
        Text("To " + text.removePrefix(TeamPrompts.TAG_PREFIX), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
