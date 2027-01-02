package de.gymtracker.ui.exercises

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.core.catalog.ExerciseTypes
import de.gymtracker.core.catalog.Grip
import de.gymtracker.core.catalog.GripHandle
import de.gymtracker.core.catalog.GripWidth
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.machines.MotionSpec
import de.gymtracker.data.machines.MachineCatalog
import de.gymtracker.ui.common.BottomSheet
import de.gymtracker.ui.common.ExerciseDemo
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.common.StickFilterChip
import de.gymtracker.ui.common.nestedShape
import de.gymtracker.ui.nav.NavMotion
import de.gymtracker.ui.theme.appColors
import de.gymtracker.ui.training.formatDate

/** Mehr Werte einer Option stehen auf einer eigenen Seite statt als Knöpfe. */
private const val MAX_CHIPS = 6

/** Eine wählbare Zeile auf einer Auswahlseite. */
private class Choice(val title: String, val on: Boolean, val detail: String? = null, val motion: (() -> MotionSpec)? = null, val onSelect: () -> Unit)

/** Zusammengehörige Zeilen einer Auswahlseite, bei Geräten mit dem Hersteller als Überschrift. */
private class ChoiceCard(val maker: String?, val choices: List<Choice>)

/** Abschnitt des Blatts: wenige Werte als Knöpfe, viele Werte und Geräte als Zeile, die eine Seite öffnet ([pageTitle]). */
private class OptionSection(val title: String, val value: String, val changed: Boolean, val cards: List<ChoiceCard>, val pageTitle: String?, val maker: String? = null)

/**
 * Auswahlblatt eines Übungstyps. Oben stehen fest die Animation und die aktuelle Auswahl, darunter zuletzt benutzte Ausführungen
 * und alle Optionen offen. Geräte und lange Listen liegen auf einer eigenen Seite im Blatt, ein Tipp wählt und führt zurück.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun TypeSheet(
    group: ExerciseGroup,
    rows: List<OptionRow>,
    recent: List<RecentPick>,
    catalog: MachineCatalog,
    accent: Color,
    onDismiss: () -> Unit,
    onPick: (ExerciseOption, Grip) -> Unit,
) {
    val initial = remember(group.key) { group.searched ?: recent.firstOrNull()?.let { it.option to it.grip } ?: group.preselected }
    var option by remember(group.key) { mutableStateOf(initial.first) }
    var grip by remember(group.key) { mutableStateOf(initial.second) }
    var page by remember(group.key) { mutableStateOf<String?>(null) }
    val row = rows.first { r -> (r.choices + r.devices).any { it.key == option.key } }
    val select = { o: ExerciseOption -> option = o; grip = ExerciseTypes.normalized(group.key, o.axes, keepGrip(o, grip)) }
    val recentTexts = recent.map { recentText(it) }
    val sections = optionSections(group, catalog, rows.size > 1, row, option, grip, { o -> recent.indexOfFirst { it.option.key == o.key }.takeIf { it >= 0 }?.let(recentTexts::get) }, select) { grip = it }
    val scroll = rememberScrollState()
    // Das Blatt wächst nur: Fällt eine Option weg, rutscht nichts unter dem Finger weg.
    var tallest by remember(group.key) { mutableStateOf(0) }
    val density = LocalDensity.current

    BottomSheet(onDismiss, BottomSheetDefaults.ContainerColor, skipPartiallyExpanded = true) { close ->
        AnimatedContent(
            page, transitionSpec = { NavMotion.step(forward = targetState != null) }, label = "type-sheet",
            modifier = Modifier.weight(1f, fill = false),
        ) { shown ->
            if (shown != null) {
                // Beim Zurückgleiten kann der Abschnitt schon fehlen.
                val section = sections.firstOrNull { it.title == shown }
                ChoicePage(section?.pageTitle.orEmpty(), section?.cards.orEmpty(), accent) { page = null }
            } else Column(
                Modifier.heightIn(min = with(density) { tallest.toDp() }).onSizeChanged { tallest = maxOf(tallest, it.height) },
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f, fill = false)) {
                    // Die Animation folgt der Auswahl, auch bevor es die Übung mit diesem Griff gibt.
                    val motion = remember(option, grip) { motionOf(catalog, option, grip) }
                    val current = summary(group.key, rows, option, grip)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(132.dp, 100.dp).clip(nestedShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            ExerciseDemo(motion = motion, modifier = Modifier.fillMaxSize(), animate = true, contentDescription = group.name + ", " + current)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(group.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                            Text(current, style = MaterialTheme.typography.bodyMedium, color = accent, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                    HorizontalDivider(Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (recent.isNotEmpty()) Section(tr("Zuletzt benutzt", "Recently used"), accent) {
                            Panel(Modifier.selectableGroup()) {
                                recent.forEachIndexed { i, r ->
                                    val on = r.option.key == option.key && option.memberFor(grip) == r.option.memberFor(r.grip)
                                    ChoiceRow(Choice(summary(group.key, rows, r.option, r.grip), on, recentTexts[i]) { option = r.option; grip = r.grip }, accent)
                                }
                            }
                        }
                        if (rows.size > 1) Section(tr("Ausführung", "Variation"), accent) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rows.forEach { r -> Chip(r.title, r == row, accent) { if (r != row) select(r.choices.firstOrNull() ?: r.devices.first()) } }
                            }
                        }
                        sections.forEach { s ->
                            Section(s.title, accent) {
                                if (s.pageTitle != null) Panel { PageRow(s, accent) { page = s.title } }
                                else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    s.cards.flatMap { it.choices }.forEach { c -> Chip(c.title, c.on, accent) { if (!c.on) c.onSelect() } }
                                }
                            }
                        }
                    }
                }
                de.gymtracker.ui.common.Button(
                    onClick = { close { onPick(option, grip) } },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(),
                ) { Text(tr("Übernehmen", "Apply")) }
            }
        }
        if (page != null) BackHandler { page = null }
    }
}

/** Die Optionen der gewählten Ausführung. Jede hat immer einen Wert, der Normalfall ist vorgewählt. */
private fun optionSections(
    group: ExerciseGroup, catalog: MachineCatalog, hasRows: Boolean, row: OptionRow, option: ExerciseOption, grip: Grip, used: (ExerciseOption) -> String?, select: (ExerciseOption) -> Unit, onGrip: (Grip) -> Unit,
): List<OptionSection> = buildList {
    val normal = tr("Normal", "Standard")
    /** [standard] ist der Wert des Normalfalls. */
    fun <T> values(title: String, values: List<T>, selected: T, standard: T, label: (T) -> String, onSelect: (T) -> Unit) {
        if (values.size < 2) return
        val choices = values.map { v -> Choice(label(v), v == selected) { onSelect(v) } }
        add(OptionSection(title, label(selected), selected != standard, listOf(ChoiceCard(null, choices)), tr("$title wählen", "Choose: $title").takeIf { values.size > MAX_CHIPS }))
    }
    // Ein Gerät gehört zur normalen Variante; die Auswahl bleibt dabei sichtbar.
    val kind = if (option.isDevice) null else row.kind(option)
    if (row.kinds.isNotEmpty()) {
        val base = normalKind(group.key, row) ?: normal
        values(
            if (hasRows) tr("Variante", "Type") else tr("Ausführung", "Variation"),
            row.choices.map(row::kind).distinct(), kind, null, { k -> k?.let { ExerciseTypes.optionTitle(it, it) } ?: base },
        ) { k -> row.withKind(k, option)?.let(select) }
    }
    if (row.devices.isNotEmpty() && kind == null) {
        val any = row.choices.firstOrNull()?.let { c -> ChoiceCard(null, listOf(Choice(noModel(), !option.isDevice, used(c), { motionOf(catalog, c, c.defaultGrip) }) { if (option.isDevice) select(c) })) }
        val makers = row.devices.groupBy { it.maker }.map { (maker, models) -> ChoiceCard(maker, models.map { m -> Choice(m.model, m.key == option.key, used(m), { motionOf(catalog, m, m.defaultGrip) }) { select(m) } }) }
        add(OptionSection(tr("Gerätemodell", "Machine model"), if (option.isDevice) option.model else noModel(), option.isDevice, listOfNotNull(any) + makers, tr("Gerätemodell wählen", "Choose a machine model"), option.maker.takeIf { option.isDevice }))
    }
    if (!option.isDevice) {
        val sameKind = row.choices.filter { row.kind(it) == kind }
        val legs = sameKind.any { it.limb == "Einbeinig" }
        // "Beidarmig" kann auch eine eigene Ausführung sein, dann heißt die ohne Angabe "Normal".
        val both = if (sameKind.any { it.limb == "Beidarmig" }) normal else if (legs) tr("Beidbeinig", "Both legs") else tr("Beidarmig", "Both arms")
        values(if (legs) tr("Beine", "Legs") else tr("Arme", "Arms"), sameKind, option, sameKind.first(), { o -> o.limb?.let { ExerciseTypes.optionTitle(it, it) } ?: if (o.key.startsWith("id:")) o.title else both }, select)
    }
    val axes = option.axes
    val medium = GripWidth.MEDIUM.takeIf { it in axes.widths }
    values(tr("Griffweite", "Grip width"), if (medium != null) axes.widths else listOf(null) + axes.widths, grip.width ?: medium, medium, { it?.title ?: normal }) { onGrip(grip.copy(width = it)) }
    val hold = ExerciseTypes.normalHold(group.key, axes, grip.handle)
    // Am Seil gibt es nur den Neutralgriff.
    val holds = if (grip.handle == GripHandle.ROPE && grip.hold == null) emptyList() else axes.holds
    values(tr("Griffhaltung", "Hand position"), holds, grip.hold ?: hold, hold, { it?.title ?: normal }) { onGrip(grip.copy(hold = it.takeIf { h -> h != hold })) }
    values(tr("Griff", "Handle"), listOf(null) + axes.handles, grip.handle, null, { it?.title ?: normal }) { onGrip(ExerciseTypes.normalized(group.key, axes, grip.copy(handle = it))) }
}

/** Name der normalen Variante, wo "Normal" nichts sagt. */
private fun normalKind(typeKey: String, row: OptionRow): String? = ExerciseTypes.normalVariant(typeKey, row.key)?.let { ExerciseTypes.optionTitle(it, it) }

/** Animation einer Ausführung, auch bevor es die Übung mit diesem Griff gibt. */
private fun motionOf(catalog: MachineCatalog, option: ExerciseOption, grip: Grip): MotionSpec {
    val member = option.memberFor(grip) ?: option.create?.let { de.gymtracker.data.machines.MachineVariants.shown(catalog, it) } ?: option.preview
    return catalog.motionFor(member.exercise, member.primary, grip)
}

private fun noModel() = tr("Ohne bestimmtes Modell", "No specific model")

/** Zeile, die eine Auswahlseite öffnet; bei einem Gerät mit dem Zeichen seines Herstellers. */
@Composable
private fun PageRow(section: OptionSection, accent: Color, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = section.pageTitle, onClick = onOpen).heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        section.maker?.let { MakerBadge(it) }
        Column(Modifier.weight(1f)) {
            Text(section.value, style = MaterialTheme.typography.bodyLarge, color = if (section.changed) accent else MaterialTheme.colorScheme.onSurface)
            section.maker?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Auswahlseite im Blatt: je Hersteller eine Karte mit eigener Farbe und eigenem Zeichen. Ein Tipp wählt und führt zurück. */
@Composable
private fun ChoicePage(title: String, cards: List<ChoiceCard>, accent: Color, onBack: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().clickable(onClick = onBack).heightIn(min = 48.dp).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück", "Back"))
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            cards.forEach { card ->
                Panel {
                    card.maker?.let { maker ->
                        Row(
                            Modifier.fillMaxWidth().background(makerColor(maker).copy(alpha = 0.3f)).padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MakerBadge(maker)
                            Text(maker, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
                            Text(if (card.choices.size == 1) tr("1 Gerät", "1 machine") else tr("${card.choices.size} Geräte", "${card.choices.size} machines"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    card.choices.forEachIndexed { i, c ->
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        ChoiceRow(Choice(c.title, c.on, c.detail, c.motion) { c.onSelect(); onBack() }, accent)
                    }
                }
            }
        }
    }
}

/** Anfangsbuchstaben auf der Farbe des Herstellers, kein Logo. */
@Composable
private fun MakerBadge(maker: String) {
    val color = makerColor(maker)
    Box(Modifier.size(32.dp).clip(nestedShape(10.dp)).background(color), contentAlignment = Alignment.Center) {
        Text(maker.split(" ").joinToString("") { it.take(1) }, style = MaterialTheme.typography.labelLarge, color = if (color.luminance() > 0.4f) Color.Black else Color.White, modifier = Modifier.clearAndSetSemantics { })
    }
}

/** Feste Farbe je Hersteller, in jeder Übung dieselbe. */
@Composable
private fun makerColor(maker: String): Color = when (maker) {
    "Gym80" -> Color(0xFF6B4843)
    "Hammer Strength" -> MaterialTheme.appColors.rirRed
    "Hoist" -> MaterialTheme.appColors.rirYellow
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** "Langhantel · Ketten · Eng": was gerade gewählt ist, ohne den mittleren Griff als Normalfall. */
private fun summary(typeKey: String, rows: List<OptionRow>, option: ExerciseOption, grip: Grip): String {
    val row = rows.firstOrNull { r -> r.choices.any { it.key == option.key } }
    val name = when {
        option.isDevice || option.label.isNotEmpty() -> option.title
        row != null && row.kinds.isNotEmpty() && normalKind(typeKey, row) != null -> normalKind(typeKey, row)!!
        row != null && row.key.isEmpty() && row.devices.isNotEmpty() -> noModel()
        else -> row?.title ?: option.title
    }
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

@Composable
private fun ChoiceRow(choice: Choice, accent: Color) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = choice.on, role = Role.RadioButton, onClick = choice.onSelect)
            .background(if (choice.on) accent.copy(alpha = 0.18f) else Color.Transparent)
            .heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        choice.motion?.let { load ->
            val motion = remember(choice.title) { load() }
            Box(Modifier.size(80.dp, 60.dp).clip(nestedShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)) { ExerciseDemo(motion, Modifier.fillMaxSize()) }
        }
        Column(Modifier.weight(1f)) {
            Text(choice.title, style = MaterialTheme.typography.bodyLarge)
            if (choice.detail != null) Text(choice.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (choice.on) Icon(Icons.Filled.Check, contentDescription = null, tint = accent)
    }
}
