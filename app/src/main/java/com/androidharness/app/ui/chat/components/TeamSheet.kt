package com.androidharness.app.ui.chat.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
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

private class NoteParts(val color: Int, val name: String, val via: String, val quote: String, val body: String, val files: String)

private fun parseNote(text: String): NoteParts {
    val end = text.indexOf(']')
    val color = text.substring(TeamPrompts.NOTE_PREFIX.length, end.coerceAtLeast(TeamPrompts.NOTE_PREFIX.length)).toIntOrNull() ?: 0
    val rest = text.substring((end + 1).coerceAtLeast(0)).trimStart()
    val head = rest.substringBefore('\n')
    var body = rest.substringAfter('\n', "")
    var quote = ""
    if (body.startsWith(TeamPrompts.QUOTE)) {
        quote = body.substringBefore('\n').drop(1)
        body = body.substringAfter('\n', "")
    }
    var files = ""
    val at = body.lastIndexOf(TeamPrompts.FILES)
    if (at >= 0 && body.indexOf('\n', at) < 0) { files = body.substring(at + 1); body = body.substring(0, at).trimEnd() }
    return NoteParts(color, head.substringBefore(TeamPrompts.VIA), head.substringAfter(TeamPrompts.VIA, ""), quote, body, files)
}

/**
 * A member's answer in the lead's chat, under its name and colour. [text] is a note made by TeamPrompts.note; [earlier] are that
 * member's notes just before it, folded away until "Show all". Long answers fold too.
 */
@Composable
fun TeamNoteCard(text: String, earlier: List<String> = emptyList()) {
    val shown = parseNote(text)
    val accent = teamColor(shown.color, isSystemInDarkTheme())
    var open by remember(text) { mutableStateOf(false) }
    val long = shown.body.length > 600 || shown.body.count { it == '\n' } > 10
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(accent, RoundedCornerShape(2.dp)))
        Column(Modifier.padding(start = 10.dp)) {
            if (open) earlier.forEach { old ->
                val p = parseNote(old)
                NoteBody(p, accent, false, {})
                androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 6.dp))
            }
            NoteBody(shown, accent, long && !open, {})
            if (long || earlier.isNotEmpty()) TextButton(onClick = { open = !open }) {
                Text(if (open) "Show less" else if (earlier.isNotEmpty()) "Show all ${earlier.size + 1}" else "Show all", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun NoteBody(p: NoteParts, accent: Color, fold: Boolean, unused: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(p.name, style = MaterialTheme.typography.labelLarge, color = accent)
        if (p.via.isNotBlank()) Text(p.via, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
    }
    if (p.quote.isNotBlank()) Text("Re: ${p.quote}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 2.dp))
    Text(p.body, style = MaterialTheme.typography.bodyMedium, maxLines = if (fold) 10 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
    if (p.files.isNotBlank()) Text("Files: ${p.files}", fontSize = 12.sp, color = accent, modifier = Modifier.padding(top = 4.dp))
}

private val LeaderDark = Color(0xFFE89B7F)
private val LeaderLight = Color(0xFFB4502E)

/** The leader's colour in a team, from buddy-android. */
fun teamLeaderColor(dark: Boolean): Color = if (dark) LeaderDark else LeaderLight

internal fun shapeLabel(s: String) = when (s) {
    TeamConfig.LEAD -> "Leader + workers"
    TeamConfig.PIPE -> "Pipeline"
    TeamConfig.CHECK -> "Doer + checker"
    else -> "Doers with their own goals"
}

internal fun shapeInfo(s: String) = when (s) {
    TeamConfig.LEAD -> "The leader splits the task, each worker does a part, the leader checks and puts it together."
    TeamConfig.CHECK -> "One does the work, another reviews it; back and forth until it passes."
    TeamConfig.DOERS -> "Several doers at the same time, each with its own goal; the leader puts it together."
    else -> "One after another, for example plan, build, check. Each step gets the reports before it."
}

private fun workspaceName(w: String) = when (w) {
    TeamConfig.SEP -> "Each in its own folder"
    TeamConfig.SAME -> "All in the chat's folder"
    else -> "Only look things up"
}

private fun workspaceInfo(w: String) = when (w) {
    TeamConfig.SEP -> "Separate folders; the leader brings the results together."
    TeamConfig.SAME -> "Everyone works on the same files."
    else -> "Members read and report; only the leader changes things."
}

private fun nextName(t: TeamConfig): String {
    val base = when (t.structure) {
        TeamConfig.PIPE -> "Step"
        TeamConfig.DOERS -> "Doer"
        // Doer and checker alternate, as in buddy-android's Team.nextName.
        TeamConfig.CHECK -> if (t.members.size % 2 == 1) "Checker" else "Doer"
        else -> "Worker"
    }
    var n = t.members.size + 1
    while (t.members.any { it.name.equals("$base $n", ignoreCase = true) }) n++
    return "$base $n"
}

/**
 * The team of a chat, set up on one sheet: the shape, the members in it with the agent and model each runs on, where
 * they work, the hand-off and the rules. The chat's own agent leads; members are agents of their own with a chat each.
 * Layout, sizes and wording follow buddy-android's TeamUi (commit 54d409c28dd1e19678e9b156198f9714dfb50a3c), with
 * Harness's theme colours. [fromMessage]: the team was proposed from what the user said, which the sheet marks.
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
    fromMessage: Boolean = false,
    /** The chat's own model, which is the leader's, and how to change it (the chat's model picker). */
    leadModel: String? = null,
    onLeadModel: ((providerId: String, model: String?) -> Unit)? = null,
) {
    val others = choices.filter { it.signedIn && it.providerId != leadProviderId }.map { it.providerId to it.models.firstOrNull().orEmpty() }
    var draft by remember { mutableStateOf(team ?: saved ?: TeamConfig.preset(TeamConfig.LEAD, others)) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var confirmOff by remember { mutableStateOf(false) }
    val cur = draft
    val dark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val leadChoice = choices.firstOrNull { it.providerId == leadProviderId }
    val unsignedMember = cur.members.firstOrNull { m -> m.providerId.isNotBlank() && choices.firstOrNull { it.providerId == m.providerId }?.signedIn != true }
    fun pickShape(s: String) {
        if (s == cur.structure) return
        val untouched = cur.members == TeamConfig.preset(cur.structure, others).members
        draft = if (untouched) TeamConfig.preset(s, others).copy(workspace = cur.workspace, rules = cur.rules)
            else cur.copy(structure = s, handoff = TeamConfig.handoffs(s)[0])
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 16.dp),
        ) {
            Text("Set up a team", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)

            TeamSection("Shape", fromMessage)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                listOf(TeamConfig.LEAD, TeamConfig.PIPE, TeamConfig.CHECK, TeamConfig.DOERS).forEachIndexed { i, s ->
                    val on = s == cur.structure
                    val tile = RoundedCornerShape(14.dp)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().padding(start = if (i > 0) 6.dp else 0.dp)
                            .clip(tile)
                            .background(if (on) scheme.primary.copy(alpha = 0.18f).compositeOver(scheme.surfaceContainerHigh) else scheme.surfaceContainerHigh)
                            .border(2.dp, if (on) scheme.primary else scheme.surfaceContainerHigh, tile)
                            .clickable { pickShape(s) }
                            .padding(start = 4.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        ShapeGlyph(s, Modifier.size(width = 40.dp, height = 32.dp))
                        Text(shapeLabel(s), fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 3,
                            fontWeight = if (on) FontWeight.SemiBold else null,
                            color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    }
                }
            }
            Text(shapeInfo(cur.structure), fontSize = 13.sp, color = scheme.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp, top = 6.dp))

            TeamSection("Members", fromMessage)
            Text("Pick each one's agent and model. Tap a name to change it, long-press a member to remove it.",
                fontSize = 13.sp, color = scheme.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp))
            val leadName = leadChoice?.name ?: "This chat's agent"
            val cards = cur.members.mapIndexed { index, m ->
                val card: @Composable (Modifier) -> Unit = { mod ->
                    fun change(next: TeamMember) { draft = cur.copy(members = cur.members.toMutableList().also { it[index] = next }) }
                    val agent = choices.firstOrNull { it.providerId == m.providerId.ifBlank { leadProviderId.orEmpty() } }
                    NodeCard(
                        modifier = mod, name = m.name, color = teamColor(m.color, dark), sub = null, leader = false,
                        agentShown = if (m.providerId.isBlank()) leadName else agent?.name ?: m.providerId,
                        agentOptions = choices.map { Triple(it.providerId, if (it.signedIn) it.name else "${it.name} (not signed in)", it.signedIn) },
                        onAgent = { id -> change(m.copy(providerId = if (id == leadProviderId) "" else id, model = "")) },
                        modelShown = m.model.ifBlank { "Default" },
                        modelOptions = listOf(Triple("", "Default", true)) + agent?.models.orEmpty().map { Triple(it, it, true) },
                        onModel = { id -> change(m.copy(model = id)) },
                        onRename = { renaming = m.id },
                        onRemove = { draft = cur.copy(members = cur.members.filterIndexed { i, _ -> i != index }) },
                        extra = if (team?.member(m.id) != null) ({ TextButton(onClick = { onOpenMember(m.id) }) { Text("Open ${m.name}'s chat", fontSize = 12.sp) } }) else null,
                    )
                }
                card
            } + listOf<@Composable (Modifier) -> Unit>({ mod ->
                val line = scheme.onSurfaceVariant
                Column(
                    mod.heightIn(min = if (cur.structure == TeamConfig.PIPE) 56.dp else 120.dp)
                        .drawBehind {
                            drawRoundRect(line, cornerRadius = CornerRadius(16.dp.toPx()),
                                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { draft = cur.copy(members = cur.members + TeamMember(cur.nextId(), nextName(cur), "Do the part you are given.", color = cur.members.size)) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                    Text("Add a member", fontSize = 13.sp, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp, end = 8.dp))
                }
            })
            TeamPlace(
                structure = cur.structure,
                lead = {
                    NodeCard(
                        modifier = Modifier, name = "Leader", color = if (dark) LeaderDark else LeaderLight, sub = "this chat", leader = true,
                        agentShown = leadName,
                        agentOptions = choices.map { Triple(it.providerId, if (it.signedIn) it.name else "${it.name} (not signed in)", it.signedIn) },
                        onAgent = { id -> onLeadModel?.invoke(id, null) }, agentEnabled = onLeadModel != null,
                        modelShown = leadModel?.takeIf { it.isNotBlank() } ?: leadChoice?.models?.firstOrNull() ?: "Default",
                        modelOptions = leadChoice?.models.orEmpty().map { Triple(it, it, true) },
                        onModel = { id -> onLeadModel?.invoke(leadProviderId.orEmpty(), id) }, modelEnabled = onLeadModel != null,
                        onRename = null, onRemove = null, extra = null,
                    )
                },
                cards = cards, members = cur.members.size,
            )

            TeamSection("Where do the members work?", false)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(scheme.surfaceContainerHigh).padding(4.dp)) {
                TeamConfig.workspaces.reversed().forEach { w ->
                    val on = cur.workspace == w
                    Box(
                        Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (on) scheme.primary else Color.Transparent)
                            .clickable { draft = cur.copy(workspace = w) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(workspaceName(w), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 2,
                            fontWeight = if (on) FontWeight.SemiBold else null,
                            color = if (on) scheme.onPrimary else scheme.onSurfaceVariant)
                    }
                }
            }
            Text(workspaceInfo(cur.workspace), fontSize = 13.sp, color = scheme.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp, top = 6.dp))

            TeamSection("Hand-off", false)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TeamConfig.handoffs(cur.structure).forEach { h ->
                    FilterChip(selected = cur.handoff == h, onClick = { draft = cur.copy(handoff = h) }, label = { Text(h, fontSize = 12.sp) })
                }
            }
            OutlinedTextField(cur.handoff, { v -> draft = cur.copy(handoff = v.take(400)) },
                Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(10.dp), label = { Text("Hand-off") })
            TeamSection("Rules for the whole team (optional)", false)
            OutlinedTextField(cur.rules, { v -> draft = cur.copy(rules = v.take(800)) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))

            if (unsignedMember != null) Text("${unsignedMember.name} is set to an agent that isn't signed in. Sign in, or choose another agent.",
                fontSize = 13.sp, color = scheme.error, modifier = Modifier.padding(top = 12.dp))
            Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                OutlinedButton(onClick = onDismiss, Modifier.weight(1f).height(48.dp).padding(end = 0.dp)) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { onSave(draft); onDismiss() }, Modifier.weight(2f).height(48.dp),
                    enabled = unsignedMember == null && cur.members.isNotEmpty()) { Text("Save") }
            }
            if (team != null) TextButton(onClick = { confirmOff = true }, Modifier.fillMaxWidth()) { Text("Turn the team off", color = scheme.error) }
        }
    }
    if (confirmOff) {
        AlertDialog(
            onDismissRequest = { confirmOff = false },
            title = { Text("Turn the team off?") },
            text = { Text("The members stop working with this chat. Their chats and the files they made stay.") },
            confirmButton = { TextButton(onClick = { confirmOff = false; onSave(null); onDismiss() }) { Text("Turn off", color = scheme.error) } },
            dismissButton = { TextButton(onClick = { confirmOff = false }) { Text("Cancel") } },
        )
    }
    val renamingMember = cur.members.firstOrNull { it.id == renaming }
    if (renamingMember != null) {
        var name by remember(renamingMember.id) { mutableStateOf(renamingMember.name) }
        var goal by remember(renamingMember.id) { mutableStateOf(renamingMember.goal) }
        val clash = cur.members.any { it.id != renamingMember.id && it.name.equals(name.trim(), ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Name") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { v -> name = v.take(40) }, singleLine = true, isError = clash, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(goal, { v -> goal = v.take(600) }, Modifier.fillMaxWidth(), label = { Text("What it is for") })
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && !clash, onClick = {
                    draft = cur.copy(members = cur.members.map { if (it.id == renamingMember.id) it.copy(name = name.trim(), goal = goal) else it })
                    renaming = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
}

/** A section's name; [from]: the user said it in the chat already, which is marked. */
@Composable
private fun TeamSection(name: String, from: Boolean) {
    Row(Modifier.fillMaxWidth().padding(start = 2.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        if (from) Text("From your message", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
    }
}

/** A structure's shape as a small picture, drawn on 40 x 32: the leader and what links it in the accent, the members plain. */
@Composable
internal fun ShapeGlyph(structure: String, modifier: Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val plain = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val u = minOf(size.width / 40f, size.height / 32f)
        val ox = (size.width - 40 * u) / 2
        val oy = (size.height - 32 * u) / 2
        val st = Stroke(width = 2 * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun box(x: Float, y: Float, w: Float, h: Float, on: Boolean) = drawRoundRect(
            if (on) accent else plain, Offset(ox + x * u, oy + y * u), androidx.compose.ui.geometry.Size(w * u, h * u), CornerRadius(3 * u), style = st)
        fun line(vararg xy: Float) {
            var i = 0
            while (i + 3 < xy.size) {
                drawLine(accent, Offset(ox + xy[i] * u, oy + xy[i + 1] * u), Offset(ox + xy[i + 2] * u, oy + xy[i + 3] * u), strokeWidth = 2 * u, cap = StrokeCap.Round)
                i += 2
            }
        }
        when (structure) {
            TeamConfig.LEAD -> {
                box(14f, 2f, 12f, 8f, true)
                line(20f, 10f, 20f, 15f); line(7f, 15f, 33f, 15f); line(7f, 15f, 7f, 21f); line(20f, 15f, 20f, 21f); line(33f, 15f, 33f, 21f)
                box(2f, 21f, 10f, 8f, false); box(15f, 21f, 10f, 8f, false); box(28f, 21f, 10f, 8f, false)
            }
            TeamConfig.CHECK -> {
                box(2f, 11f, 12f, 10f, false); box(26f, 11f, 12f, 10f, false)
                line(16f, 14f, 24f, 14f); line(21f, 11.5f, 24f, 14f, 21f, 16.5f)
                line(24f, 18.5f, 16f, 18.5f); line(19f, 16f, 16f, 18.5f, 19f, 21f)
            }
            TeamConfig.DOERS -> {
                box(2f, 3f, 16f, 10f, false); box(22f, 3f, 16f, 10f, false)
                line(10f, 13f, 10f, 19f, 30f, 19f, 30f, 13f); line(20f, 19f, 20f, 23f)
                box(14f, 23f, 12f, 7f, true)
            }
            else -> {
                box(1f, 12f, 10f, 8f, false); box(15f, 12f, 10f, 8f, false); box(29f, 12f, 10f, 8f, false)
                line(11f, 16f, 15f, 16f); line(25f, 16f, 29f, 16f)
            }
        }
    }
}

/** From the leader down to the two columns of members. */
@Composable
private fun TeamFan() {
    val c = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(22.dp)) {
        val w = size.width; val h = size.height
        val top = h * 0.15f; val mid = h * 0.5f; val end = h * 0.85f
        val sw = 2.dp.toPx()
        drawLine(c, Offset(w / 2, top), Offset(w / 2, mid), sw, StrokeCap.Round)
        drawLine(c, Offset(w / 4, mid), Offset(w * 3 / 4, mid), sw, StrokeCap.Round)
        drawLine(c, Offset(w / 4, mid), Offset(w / 4, end), sw, StrokeCap.Round)
        drawLine(c, Offset(w * 3 / 4, mid), Offset(w * 3 / 4, end), sw, StrokeCap.Round)
    }
}

@Composable
private fun TeamArrow() {
    Text("\u2193", fontSize = 16.sp, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
}

/**
 * A team's shape: the leader on top; a pipeline's members one under the other; a doer beside its checker; workers and
 * doers side by side, two across. [members]: how many of the cards are members (the card after them adds one).
 */
@Composable
internal fun TeamPlace(structure: String, lead: @Composable () -> Unit, cards: List<@Composable (Modifier) -> Unit>, members: Int) {
    val pipe = structure == TeamConfig.PIPE
    val check = structure == TeamConfig.CHECK
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.TopCenter) { Box(Modifier.width(220.dp)) { lead() } }
        if (cards.isNotEmpty()) {
            if (pipe || check || cards.size == 1) TeamArrow() else TeamFan()
            if (pipe) {
                cards.forEachIndexed { i, c ->
                    if (i > 0) TeamArrow()
                    c(Modifier.fillMaxWidth())
                }
            } else {
                var i = 0
                while (i < cards.size) {
                    val a = cards[i]
                    val b = cards.getOrNull(i + 1)
                    Row(Modifier.fillMaxWidth().padding(top = if (i > 0) 8.dp else 0.dp).height(IntrinsicSize.Min)) {
                        a(Modifier.weight(1f).fillMaxHeight())
                        if (check && i + 1 < members) {
                            Box(Modifier.width(24.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                        } else Spacer(Modifier.width(8.dp))
                        if (b != null) b(Modifier.weight(1f).fillMaxHeight()) else Spacer(Modifier.weight(1f))
                    }
                    i += 2
                }
            }
        }
    }
}

/** A member's card: its name (a tap renames it, a long press or the x removes it), its agent and its model. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NodeCard(
    modifier: Modifier,
    name: String,
    color: Color,
    sub: String?,
    leader: Boolean,
    agentShown: String,
    agentOptions: List<Triple<String, String, Boolean>>,
    onAgent: (String) -> Unit,
    modelShown: String,
    modelOptions: List<Triple<String, String, Boolean>>,
    onModel: (String) -> Unit,
    onRename: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    extra: (@Composable () -> Unit)?,
    agentEnabled: Boolean = true,
    modelEnabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(scheme.surfaceContainerHigh)
            .border(2.dp, if (leader) color else scheme.surfaceContainerHigh, shape)
            .then(if (onRemove != null) Modifier.combinedClickable(onClick = {}, onLongClick = onRemove) else Modifier)
            .padding(start = 10.dp, top = 8.dp, end = 10.dp, bottom = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
            Text(name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).then(if (onRename != null) Modifier.clickable { onRename() } else Modifier).padding(horizontal = 6.dp))
            if (sub != null) Text(sub, fontSize = 11.sp, color = scheme.onSurfaceVariant)
            if (onRemove != null) IconButton(onClick = onRemove, Modifier.size(32.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Remove $name", tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
        Text("Agent", fontSize = 11.sp, color = scheme.onSurfaceVariant)
        TeamPicker(agentShown, agentOptions, agentEnabled, onAgent)
        Text("Model", fontSize = 11.sp, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        TeamPicker(modelShown, modelOptions, modelEnabled, onModel)
        extra?.invoke()
    }
}

/** A dropdown: what is picked, and a menu of the rest (value, label, enabled). */
@Composable
private fun TeamPicker(shown: String, options: List<Triple<String, String, Boolean>>, enabled: Boolean, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(shape).background(scheme.surface).border(1.dp, scheme.outlineVariant, shape)
                .clickable(enabled = enabled) { open = true }.padding(start = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(shown, fontSize = 13.sp, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, text, on) ->
                DropdownMenuItem(text = { Text(text) }, enabled = on, onClick = { open = false; onPick(value) })
            }
        }
    }
}
