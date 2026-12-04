package com.androidharness.app.ui.chat.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
 * Who the next message goes to in a team chat: the leader (this chat, the default) and every member, with its name and colour.
 * [selected] holds [TeamPrompts.LEADER] and member ids; empty means the leader. Several can be picked.
 * Ported from the "To" chip and send-to sheet of buddy-android's TeamUi.
 */
@Composable
fun TeamToRow(team: TeamConfig, selected: Set<String>, onChange: (Set<String>) -> Unit, modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val ids = listOf(TeamPrompts.LEADER) + team.members.map { it.id }
    val current = selected.filter { it in ids }.toSet().ifEmpty { setOf(TeamPrompts.LEADER) }
    fun toggle(id: String) {
        val next = if (id in current) current - id else current + id
        onChange(if (next.isEmpty() || next == setOf(TeamPrompts.LEADER)) emptySet() else next)
    }
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("To", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        RecipientChip("Leader, this chat", teamLeaderColor(dark), TeamPrompts.LEADER in current) { toggle(TeamPrompts.LEADER) }
        team.members.forEach { m ->
            RecipientChip(m.name, teamColor(m.color, dark), m.id in current) { toggle(m.id) }
        }
        if (team.members.size > 1) RecipientChip("Everyone", MaterialTheme.colorScheme.primary, current.size == ids.size) {
            onChange(if (current.size == ids.size) emptySet() else ids.toSet())
        }
    }
}

@Composable
private fun RecipientChip(label: String, color: Color, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = if (on) color.copy(alpha = 0.18f) else Color.Transparent,
        border = BorderStroke(if (on) 2.dp else 1.dp, if (on) color else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.height(32.dp).clip(shape).clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
            Text(label, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.padding(start = 6.dp), maxLines = 1)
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
