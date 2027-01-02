package de.gymtracker.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.gymtracker.core.catalog.ExerciseTypes
import de.gymtracker.core.catalog.Grip
import de.gymtracker.core.catalog.GripWidth
import de.gymtracker.core.i18n.tr
import de.gymtracker.data.machines.MachineCatalog
import de.gymtracker.ui.common.AssistChip
import de.gymtracker.ui.common.BottomSheet
import de.gymtracker.ui.common.ExerciseDemo
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.common.Reveal
import de.gymtracker.ui.common.RevealArrow
import de.gymtracker.ui.common.StickFilterChip
import de.gymtracker.ui.common.nestedShape
import de.gymtracker.ui.training.formatDate

/** Ab mehr Geräten steht die Liste nach Herstellern gruppiert und eingeklappt. */
private const val MAX_FLAT_DEVICES = 3

/** Zeile unter "Optionen": zeigt den gewählten Wert, aufgeklappt die Auswahl. [changed]: weicht vom Normalfall ab. */
private class OptionLine(val title: String, val value: String, val changed: Boolean, val content: @Composable ColumnScope.() -> Unit)

/** Auswahlblatt eines Übungstyps: zuletzt benutzte Ausführungen, Hantel oder Station, darunter je Option eine Zeile. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TypeSheet(
    group: ExerciseGroup,
    rows: List<OptionRow>,
    recent: List<RecentPick>,
    addable: List<String>,
    catalog: MachineCatalog,
    accent: Color,
    onDismiss: () -> Unit,
    onPick: (ExerciseOption, Grip) -> Unit,
    onAdd: (String) -> Unit,
) {
    val initial = remember(group.key) { group.searched ?: recent.firstOrNull()?.let { it.option to it.grip } ?: group.preselected }
    var option by remember(group.key) { mutableStateOf(initial.first) }
    var grip by remember(group.key) { mutableStateOf(initial.second) }
    val row = rows.first { r -> (r.choices + r.devices).any { it.key == option.key } }
    val select = { o: ExerciseOption -> option = o; grip = keepGrip(o, grip) }

    BottomSheet(onDismiss, BottomSheetDefaults.ContainerColor, skipPartiallyExpanded = true) { close ->
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(group.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                if (group.first.primary.isNotEmpty()) Text(group.first.primary.joinToString(" · ") { it.label }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Die Animation folgt der Auswahl, auch bevor es die Übung mit diesem Griff gibt.
            val shown = option.memberFor(grip)
                ?: option.create?.let { de.gymtracker.data.machines.MachineVariants.shown(catalog, it) } ?: option.preview
            val motion = remember(shown.exercise, grip) { catalog.motionFor(shown.exercise, shown.primary, grip) }
            Box(Modifier.fillMaxWidth().height(150.dp).clip(nestedShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                ExerciseDemo(motion = motion, modifier = Modifier.fillMaxSize(), animate = true, contentDescription = group.name + ", " + summary(rows, option, grip))
            }
            if (recent.isNotEmpty()) Section(tr("Zuletzt benutzt", "Recently used"), accent) {
                Panel(Modifier.selectableGroup()) {
                    recent.forEach { r ->
                        ChoiceRow(summary(rows, r.option, r.grip), r.option.key == option.key && option.memberFor(grip) == r.option.memberFor(r.grip), accent, detail = recentText(r)) { option = r.option; grip = r.grip }
                    }
                }
            }
            if (rows.size > 1 || addable.isNotEmpty()) Section(tr("Ausführung", "Variation"), accent) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { r -> Chip(r.title, r == row, accent) { if (r != row) select(r.choices.firstOrNull() ?: r.devices.first()) } }
                    addable.forEach { label ->
                        AssistChip(
                            onClick = { close { onAdd(label) } },
                            label = { Text(ExerciseTypes.optionTitle(label, label)) },
                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = tr("Anlegen", "Create"), modifier = Modifier.size(16.dp)) },
                        )
                    }
                }
            }
            key(row.key, row.title) {
                // Eine einzige Option steht von selbst offen. Sonst ist höchstens eine aufgeklappt, und die Auswahl klappt sie zu.
                var touched by remember { mutableStateOf(false) }
                var opened by remember { mutableStateOf<String?>(null) }
                val lines = optionLines(group, row, option, grip, accent, select, { opened = null }) { grip = it }
                val open = if (touched) opened else lines.singleOrNull()?.title
                if (lines.isNotEmpty()) Section(tr("Optionen", "Options"), accent) {
                    Panel {
                        lines.forEachIndexed { i, line ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            val expanded = open == line.title
                            Row(
                                Modifier.fillMaxWidth().clickable(onClickLabel = if (expanded) tr("Zuklappen", "Collapse") else tr("Aufklappen", "Expand")) { touched = true; opened = if (expanded) null else line.title }
                                    .heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(line.title, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    line.value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    color = if (line.changed) accent else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                                )
                                RevealArrow(expanded, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Reveal(expanded) { line.content(this) }
                        }
                    }
                }
            }
        }
        de.gymtracker.ui.common.Button(
            onClick = { close { onPick(option, grip) } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("Übernehmen", "Apply"))
                Text(summary(rows, option, grip), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Die Optionen der gewählten Zeile. Jede hat immer einen Wert, der Normalfall ist vorgewählt. */
@Composable
private fun optionLines(
    group: ExerciseGroup, row: OptionRow, option: ExerciseOption, grip: Grip, accent: Color, select: (ExerciseOption) -> Unit, done: () -> Unit, onGrip: (Grip) -> Unit,
): List<OptionLine> = buildList {
    val normal = tr("Normal", "Standard")
    /** Zeile mit Chips; [standard] ist der Wert des Normalfalls. */
    fun <T> chips(title: String, values: List<T>, selected: T, standard: T, label: (T) -> String, onSelect: (T) -> Unit) {
        if (values.size < 2) return
        add(OptionLine(title, label(selected), selected != standard) { ChipFlow(values, selected, accent, label) { onSelect(it); done() } })
    }
    if (row.devices.isNotEmpty()) {
        val device = option.takeIf { it.isDevice }
        add(OptionLine(tr("Gerät", "Machine"), device?.title ?: tr("Egal", "Any"), device != null) {
            row.choices.firstOrNull()?.let { any -> ChoiceRow(tr("Egal", "Any"), device == null, accent) { if (device != null) select(any) } }
            if (row.devices.size > MAX_FLAT_DEVICES) MakerList(row.devices, option, accent, select)
            else row.devices.forEach { ChoiceRow(it.title, it.key == option.key, accent) { select(it) } }
        })
    }
    if (!option.isDevice) {
        if (row.kinds.isNotEmpty()) {
            val kinds = row.choices.map(row::kind).distinct()
            chips(tr("Variante", "Type"), kinds, row.kind(option), kinds.first(), { k -> k?.let { ExerciseTypes.optionTitle(it, it) } ?: normal }) { k -> row.withKind(k, option)?.let(select) }
        }
        val sameKind = row.choices.filter { row.kind(it) == row.kind(option) }
        val legs = sameKind.any { it.limb == "Einbeinig" }
        // "Beidarmig" kann auch eine eigene Ausführung sein, dann heißt die ohne Angabe "Normal".
        val both = if (sameKind.any { it.limb == "Beidarmig" }) normal else if (legs) tr("Beidbeinig", "Both legs") else tr("Beidarmig", "Both arms")
        chips(if (legs) tr("Beine", "Legs") else tr("Arme", "Arms"), sameKind, option, sameKind.first(), { o -> o.limb?.let { ExerciseTypes.optionTitle(it, it) } ?: both }, select)
    }
    val axes = option.axes
    val medium = GripWidth.MEDIUM.takeIf { it in axes.widths }
    chips(tr("Griffweite", "Grip width"), if (medium != null) axes.widths else listOf(null) + axes.widths, grip.width ?: medium, medium, { it?.title ?: normal }) { onGrip(grip.copy(width = it)) }
    val hold = ExerciseTypes.normalHold(group.key, grip)?.takeIf { h -> h in axes.holds && option.members.none { it.first.hold == h } }
    chips(tr("Griffhaltung", "Hand position"), if (hold != null) axes.holds else listOf(null) + axes.holds, grip.hold ?: hold, hold, { it?.title ?: normal }) { onGrip(grip.copy(hold = it.takeIf { h -> h != hold })) }
    chips(tr("Griff", "Handle"), listOf(null) + axes.handles, grip.handle, null, { it?.title ?: normal }) { onGrip(grip.copy(handle = it)) }
}

/** "Langhantel · Ketten · Eng": was gerade gewählt ist, ohne den mittleren Griff als Normalfall. */
private fun summary(rows: List<OptionRow>, option: ExerciseOption, grip: Grip): String {
    val name = if (option.label.isEmpty() && !option.isDevice) rows.firstOrNull { r -> r.choices.any { it.key == option.key } }?.title ?: option.title else option.title
    return listOfNotNull(name, grip.copy(width = grip.width.takeIf { it != GripWidth.MEDIUM }).text.ifEmpty { null }).joinToString(" · ")
}

@Composable
private fun recentText(r: RecentPick): String {
    val top = r.day.topSet
    val unit = LocalWeightUnit.current
    val load = when {
        top == null -> null
        top.weightKg > 0 -> unit.display(top.weightKg) + " " + unit.symbol
        else -> tr("${top.reps} Wdh.", "${top.reps} reps")
    }
    return listOfNotNull(r.day.startedAt.formatDate(), load).joinToString(" · ")
}

/** Beim Wechsel der Ausführung bleibt der gewählte Griff, soweit es ihn dort gibt. */
private fun keepGrip(option: ExerciseOption, grip: Grip): Grip = grip.within(option.axes).takeIf { !it.isEmpty } ?: option.defaultGrip

@Composable
private fun Section(title: String, accent: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = accent)
        content()
    }
}

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.clip(nestedShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).then(modifier), content = content)
}

@Composable
private fun Chip(text: String, on: Boolean, accent: Color, onClick: () -> Unit) {
    StickFilterChip(selected = on, onClick = onClick, label = { Text(text) }, colors = tintedChipColors(accent))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipFlow(values: List<T>, selected: T, accent: Color, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { v -> Chip(label(v), v == selected, accent) { if (v != selected) onSelect(v) } }
    }
}

@Composable
private fun ChoiceRow(text: String, on: Boolean, accent: Color, indent: Dp = 0.dp, detail: String? = null, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = on, role = Role.RadioButton, onClick = onSelect)
            .background(if (on) accent.copy(alpha = 0.18f) else Color.Transparent)
            .heightIn(min = 48.dp).padding(start = 14.dp + indent, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = accent)
    }
}

/** Geräte nach Hersteller: je eine Zeile zum Aufklappen, immer nur ein Hersteller offen. Offen ist zuerst der des gewählten Geräts. */
@Composable
private fun MakerList(devices: List<ExerciseOption>, selected: ExerciseOption, accent: Color, onSelect: (ExerciseOption) -> Unit) {
    var open by remember { mutableStateOf(selected.takeIf { it.isDevice }?.maker ?: devices.map { it.maker }.distinct().singleOrNull()) }
    devices.groupBy { it.maker }.forEach { (maker, models) ->
        val expanded = open == maker
        val chosen = models.firstOrNull { it.key == selected.key }
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = if (expanded) tr("Zuklappen", "Collapse") else tr("Aufklappen", "Expand")) { open = if (expanded) null else maker }
                .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(maker, style = MaterialTheme.typography.bodyLarge)
                Text(
                    chosen?.model ?: if (models.size == 1) tr("1 Gerät", "1 machine") else tr("${models.size} Geräte", "${models.size} machines"),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (chosen != null) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RevealArrow(expanded, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Reveal(expanded) { models.forEach { ChoiceRow(it.model, it.key == selected.key, accent, indent = 14.dp) { onSelect(it) } } }
    }
}
