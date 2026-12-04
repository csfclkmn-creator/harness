package com.androidharness.app.ui.chat.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.androidharness.app.agent.TeamAgentChoice
import com.androidharness.app.agent.TeamPrompts
import com.androidharness.app.data.TeamConfig

/**
 * The strip over the composer in a team chat and in its members' chats: the team's shape, the leader and every member with what it
 * is doing, a tap opens that chat, the round button opens the team panel. [inMember] is the member whose chat this is (null: the lead's).
 * Ported from the team bar of buddy-android's TeamUi.
 */
@Composable
fun TeamBar(
    team: TeamConfig,
    states: Map<String, String>,
    inMember: String?,
    onOpen: (memberId: String?) -> Unit,
    onPanel: () -> Unit,
    onStop: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** The lead's chat is in Plan mode: the team does not work then, and the bar says so. */
    planMode: Boolean = false,
) {
    val dark = isSystemInDarkTheme()
    Column(modifier.fillMaxWidth()) {
    if (planMode && inMember == null) Text("The team works only in Act mode. Switch to Act and the leader can hand work to the members.",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            ShapeGlyph(team.structure, Modifier.size(width = 30.dp, height = 24.dp))
            if (inMember != null) BarChip("Back to the team's chat", teamLeaderColor(dark), null, false) { onOpen(null) }
            else BarChip("Leader", teamLeaderColor(dark), states[TeamPrompts.LEADER], true) {}
            team.members.forEach { m ->
                BarChip(m.name, teamColor(m.color, dark), states[m.id], m.id == inMember) { if (m.id != inMember) onOpen(m.id) }
            }
        }
        if (onStop != null) TextButton(onClick = onStop) { Text("Stop", fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }
        IconButton(onClick = onPanel, modifier = Modifier.size(28.dp).border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Team", modifier = Modifier.size(18.dp))
        }
    }
    }
}

@Composable
private fun BarChip(name: String, color: Color, state: String?, current: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = if (current) color.copy(alpha = 0.18f) else Color.Transparent,
        border = BorderStroke(if (current) 2.dp else 1.dp, if (current) color else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.height(32.dp).clip(shape).clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(if (state == "Working") color else color.copy(alpha = 0.5f), CircleShape))
            Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
            if (state != null) Text(state, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                modifier = Modifier.padding(start = 6.dp))
        }
    }
}

/**
 * The team in its shape: the leader and one card per member with what it is doing, its goal, its last answer and a way into its chat.
 * [onChange] is null in a member's chat, where the team is only looked at.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamPanel(
    team: TeamConfig,
    states: Map<String, String>,
    answers: Map<String, String>,
    choices: List<TeamAgentChoice>,
    leadProviderId: String?,
    onOpen: (memberId: String?) -> Unit,
    onChange: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text(shapeLabel(team.structure), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            Text(shapeInfo(team.structure), fontSize = 13.sp, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            TeamPlace(
                structure = team.structure,
                lead = { PanelCard("Leader", "this chat", teamLeaderColor(dark), states[TeamPrompts.LEADER], null, null, Modifier) { onOpen(null) } },
                cards = team.members.map { m ->
                    val card: @Composable (Modifier) -> Unit = { mod ->
                        val agent = choices.firstOrNull { it.providerId == m.providerId.ifBlank { leadProviderId.orEmpty() } }
                        val sub = listOfNotNull(agent?.name, m.model.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { null }
                        PanelCard(m.name, sub, teamColor(m.color, dark), states[m.id], m.goal.ifBlank { null }, answers[m.id], mod) { onOpen(m.id) }
                    }
                    card
                },
                members = team.members.size,
            )
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDismiss, Modifier.weight(1f).height(48.dp)) { Text("Close") }
                if (onChange != null) OutlinedButton(onClick = { onDismiss(); onChange() }, Modifier.weight(2f).height(48.dp)) { Text("Change team") }
            }
        }
    }
}

@Composable
private fun PanelCard(name: String, sub: String?, color: Color, state: String?, goal: String?, answer: String?, modifier: Modifier, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).border(2.dp, color, shape).clickable(onClick = onOpen).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
            Text(name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp).weight(1f))
            if (state != null) Text(state, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (sub != null) Text(sub, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (goal != null) Text(goal, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        if (answer != null) Text(answer, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
    }
}
