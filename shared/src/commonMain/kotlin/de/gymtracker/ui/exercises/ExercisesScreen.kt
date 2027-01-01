package de.gymtracker.ui.exercises

import de.gymtracker.core.i18n.exercisesText
import de.gymtracker.ui.common.nestedShape
import androidx.compose.ui.semantics.semantics
import de.gymtracker.ui.common.RevealArrow
import de.gymtracker.ui.common.Reveal
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.Surface
import androidx.compose.material3.BottomSheetDefaults
import de.gymtracker.ui.common.BottomSheet
import de.gymtracker.ui.common.aboveDock
import de.gymtracker.ui.common.dockPadding
import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.filled.Check
import de.gymtracker.core.catalog.ExerciseTypes
import de.gymtracker.core.catalog.Grip
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import de.gymtracker.ui.common.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import de.gymtracker.ui.common.FloatingActionButton
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.shared.resources.*
import de.gymtracker.core.model.BodyRegion
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleSubgroup
import de.gymtracker.data.db.entity.ExerciseWithMuscles
import de.gymtracker.data.machines.MachineCatalog
import de.gymtracker.ui.common.ExerciseDemo
import de.gymtracker.ui.theme.appColors

/** Welche Filterauswahl gerade als Blatt offen ist. */
private enum class FilterSheet { MUSCLE, EQUIPMENT, BRAND, OPTIONS }

/**
 * Übungsauswahl: Grundübungen statt jeder Einzelvariante. Erst die Übung wählen (z. B. "Brustpresse"),
 * danach im Untermenü die Variante (Maschine, Stange, Attachment). Filter sind nach Art gegliedert und farbig.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisesScreen(
    onOpen: (Long) -> Unit,
    onCreate: () -> Unit,
    showCreate: Boolean = true,
    onBack: (() -> Unit)? = null,
    viewModel: ExercisesViewModel = appViewModel(),
) {
    val query by viewModel.query.collectAsState()
    val equipment by viewModel.equipment.collectAsState()
    val muscle by viewModel.muscle.collectAsState()
    val subgroup by viewModel.subgroup.collectAsState()
    val strengthOnly by viewModel.strengthOnly.collectAsState()
    val cardioOnly by viewModel.cardioOnly.collectAsState()
    val gymOnly by viewModel.gymOnly.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val brand by viewModel.brand.collectAsState()
    val line by viewModel.line.collectAsState()

    var sheet by remember { mutableStateOf<FilterSheet?>(null) }
    var openGroup by remember { mutableStateOf<ExerciseGroup?>(null) }
    var preview by remember { mutableStateOf<ExerciseGroup?>(null) }

    val colors = MaterialTheme.appColors
    val muscleColor = colors.coral
    val equipmentColor = colors.violet
    val brandColor = colors.green

    fun choose(g: ExerciseGroup) {
        // Nur eine Variante und nichts zum Ergänzen: direkt auswählen, sonst Untermenü.
        val direct = viewModel.directPick(g)
        if (direct != null) onOpen(direct) else openGroup = g
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = if (onBack != null) 4.dp else 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Zurück", "Back")) }
            Text(tr("Übungen", "Exercises"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        }
        TextField(
            value = query,
            onValueChange = { viewModel.query.value = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text(stringResource(Res.string.exercises_search)) },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.query.value = "" }) { Icon(Icons.Filled.Clear, tr("Suche leeren", "Clear search")) }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        // Vier gleich große Kacheln: jede zeigt, was gerade gewählt ist.
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val all = tr("Alle", "All")
            FilterTile(tr("Muskel", "Muscle"), subgroup?.label ?: muscle?.label ?: all, muscleColor, Modifier.weight(1f)) { sheet = FilterSheet.MUSCLE }
            FilterTile(
                tr("Gerät", "Machine"),
                when (equipment.size) { 0 -> all; 1 -> equipment.first().label; else -> "${equipment.size}" },
                equipmentColor, Modifier.weight(1f),
            ) { sheet = FilterSheet.EQUIPMENT }
            FilterTile(tr("Hersteller", "Brand"), listOfNotNull(brand, line).joinToString(" · ").ifEmpty { all }, brandColor, Modifier.weight(1f)) { sheet = FilterSheet.BRAND }
            val shown = listOfNotNull("Cardio".takeIf { cardioOnly }, tr("Mein Gym", "My gym").takeIf { gymOnly }, tr("Kraft", "Strength").takeIf { strengthOnly && !cardioOnly })
            FilterTile(tr("Auswahl", "Show"), shown.joinToString(" · ").ifEmpty { all }, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f)) { sheet = FilterSheet.OPTIONS }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                exercisesText(groups.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            )
            if (muscle != null || equipment.isNotEmpty() || brand != null) TextButton(onClick = viewModel::clearFilters) { Text(tr("Zurücksetzen", "Reset")) }
            if (showCreate) TextButton(onClick = onCreate) { Text("+ " + stringResource(Res.string.exercises_add)) }
        }
        if (groups.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.exercises_empty))
            }
        } else {
            LazyColumn(contentPadding = dockPadding(side = 0.dp, bottom = 16.dp)) {
                itemsIndexed(groups, key = { _, g -> g.key }, contentType = { _, _ -> "group" }) { i, g ->
                    // Alle Zeilen zusammen bilden eine Karte: nur die äußeren Ecken sind rund.
                    val top = if (i == 0) 22.dp else 0.dp
                    val bottom = if (i == groups.lastIndex) 22.dp else 0.dp
                    Box(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(top, top, bottom, bottom)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
                            GroupRow(
                                group = g,
                                catalog = viewModel.catalog,
                                accent = muscleColor,
                                onClick = { choose(g) },
                                onPreview = { preview = g },
                            )
                        }
                    }
                }
            }
        }
    }

    sheet?.let { s ->
        BottomSheet({ sheet = null }, BottomSheetDefaults.ContainerColor) { close ->
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (s) {
                    FilterSheet.MUSCLE -> MuscleSheet(muscle, subgroup, muscleColor, viewModel::selectMuscle, viewModel::selectSubgroup)
                    FilterSheet.EQUIPMENT -> EquipmentSheet(equipment, equipmentColor, viewModel::toggleEquipment)
                    FilterSheet.BRAND -> BrandSheet(viewModel, brand, line, brandColor)
                    FilterSheet.OPTIONS -> OptionsSheet(cardioOnly, strengthOnly, gymOnly, { viewModel.cardioOnly.value = it }, { viewModel.strengthOnly.value = it }, { viewModel.gymOnly.value = it })
                }
                TextButton(onClick = { close { sheet = null } }, modifier = Modifier.align(Alignment.End)) { Text(tr("Fertig", "Done")) }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    openGroup?.let { g ->
        TypeSheet(
            group = g,
            rows = remember(g) { viewModel.optionRows(g) },
            addable = viewModel.addableVariants(g),
            catalog = viewModel.catalog,
            accent = equipmentColor,
            onDismiss = { openGroup = null },
            onPick = { option, grip -> viewModel.pick(g, option, grip) { id -> openGroup = null; onOpen(id) } },
            onAdd = { label -> viewModel.addVariant(g, label) { id -> openGroup = null; onOpen(id) } },
        )
    }

    preview?.let { g ->
        PreviewDialog(
            group = g,
            catalog = viewModel.catalog,
            onDismiss = { preview = null },
            onChoose = { preview = null; choose(g) },
        )
    }
}

@Composable
private fun FilterTile(label: String, value: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
            Text(value, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(3.dp).background(color))
        }
    }
}

@Composable
internal fun CategoryChip(label: String, active: Boolean, color: Color, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        leadingIcon = { Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(color)) },
        trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
        colors = if (active) {
            AssistChipDefaults.assistChipColors(containerColor = color.copy(alpha = 0.22f), labelColor = MaterialTheme.colorScheme.onSurface)
        } else AssistChipDefaults.assistChipColors(),
        border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = color.copy(alpha = if (active) 0.9f else 0.5f)),
    )
}

@Composable
private fun SheetTitle(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(6.dp)).background(color))
        Text(text, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun tintedChipColors(color: Color) = FilterChipDefaults.filterChipColors(
    selectedContainerColor = color.copy(alpha = 0.28f),
    selectedLabelColor = MaterialTheme.colorScheme.onSurface,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleSheet(
    muscle: Muscle?,
    subgroup: MuscleSubgroup?,
    color: Color,
    onMuscle: (Muscle?) -> Unit,
    onSubgroup: (MuscleSubgroup?) -> Unit,
) {
    SheetTitle(tr("Muskel", "Muscle"), color)
    de.gymtracker.ui.common.StickFilterChip(selected = muscle == null, onClick = { onMuscle(null) }, label = { Text(tr("Alle Muskeln", "All muscles")) }, colors = tintedChipColors(color))
    // Gegliedert nach Körperregion; Unterkategorien erscheinen direkt unter dem gewählten Muskel.
    for (region in BodyRegion.entries) {
        val muscles = Muscle.entries.filter { it.region == region }
        Text(region.label, style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            muscles.forEach { m ->
                de.gymtracker.ui.common.StickFilterChip(
                    selected = muscle == m,
                    onClick = { onMuscle(if (muscle == m) null else m) },
                    label = { Text(m.label) },
                    colors = tintedChipColors(color),
                )
            }
        }
        val subs = muscle?.takeIf { it.region == region }?.let { MuscleSubgroup.of(it) }.orEmpty()
        if (subs.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().clip(nestedShape(12.dp)).background(color.copy(alpha = 0.08f)).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(tr("${muscle?.label}: Bereich", "${muscle?.label}: area"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    de.gymtracker.ui.common.StickFilterChip(selected = subgroup == null, onClick = { onSubgroup(null) }, label = { Text(tr("Alle", "All")) }, colors = tintedChipColors(color))
                    subs.forEach { sg ->
                        de.gymtracker.ui.common.StickFilterChip(
                            selected = subgroup == sg,
                            onClick = { onSubgroup(if (subgroup == sg) null else sg) },
                            label = { Text(sg.label) },
                            colors = tintedChipColors(color),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EquipmentSheet(selected: Set<Equipment>, color: Color, onToggle: (Equipment) -> Unit) {
    SheetTitle(tr("Gerät", "Machine"), color)
    val groups = listOf(
        tr("Freie Gewichte", "Free weights") to listOf(Equipment.BARBELL, Equipment.EZ_BAR, Equipment.DUMBBELL, Equipment.KETTLEBELL),
        tr("Stationen", "Stations") to listOf(Equipment.CABLE, Equipment.MACHINE, Equipment.SMITH_MACHINE),
        tr("Ohne Gewicht", "Bodyweight") to listOf(Equipment.BODYWEIGHT, Equipment.BANDS, Equipment.OTHER),
    )
    for ((title, list) in groups) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.forEach { e ->
                de.gymtracker.ui.common.StickFilterChip(selected = e in selected, onClick = { onToggle(e) }, label = { Text(e.label) }, colors = tintedChipColors(color))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrandSheet(viewModel: ExercisesViewModel, brand: String?, line: String?, color: Color) {
    SheetTitle(tr("Hersteller", "Manufacturer"), color)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        de.gymtracker.ui.common.StickFilterChip(selected = brand == null, onClick = { viewModel.selectBrand(null) }, label = { Text(tr("Alle", "All")) }, colors = tintedChipColors(color))
        viewModel.catalog.index.brands.forEach { b ->
            de.gymtracker.ui.common.StickFilterChip(
                selected = brand == b,
                onClick = { viewModel.selectBrand(if (brand == b) null else b) },
                label = { Text(b) },
                colors = tintedChipColors(color),
            )
        }
    }
    if (brand != null) {
        Text(tr("Linie", "Line"), style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            viewModel.catalog.index.lines(brand).forEach { l ->
                de.gymtracker.ui.common.StickFilterChip(selected = line == l, onClick = { viewModel.selectLine(l) }, label = { Text(l) }, colors = tintedChipColors(color))
            }
        }
    }
}

@Composable
private fun OptionsSheet(cardioOnly: Boolean, strengthOnly: Boolean, gymOnly: Boolean, onCardio: (Boolean) -> Unit, onStrength: (Boolean) -> Unit, onGym: (Boolean) -> Unit) {
    SheetTitle(tr("Auswahl", "Show"), MaterialTheme.colorScheme.onSurfaceVariant)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Cardio")
            Text(tr("Nur Ausdauerübungen", "Endurance exercises only"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        de.gymtracker.ui.common.StickSwitch(checked = cardioOnly, onCheckedChange = onCardio)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.exercises_strength_only))
            Text(tr("Dehnen, Cardio und Plyometrie ausblenden", "Hide stretching, cardio and plyometrics"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        de.gymtracker.ui.common.StickSwitch(checked = strengthOnly, onCheckedChange = onStrength)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(tr("Nur mein Gym", "Only my gym"))
            Text(tr("Nur Übungen mit Geräten aus deinem Standard-Gym", "Only exercises with equipment from your default gym"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        de.gymtracker.ui.common.StickSwitch(checked = gymOnly, onCheckedChange = onGym)
    }
}

@Composable
private fun Thumb(ex: ExerciseWithMuscles, catalog: MachineCatalog, size: Int, onClick: (() -> Unit)?) {
    val motion = remember(ex.exercise.id, ex.exercise.name) { catalog.motionFor(ex.exercise, ex.primary) }
    Box(
        Modifier.size(size.dp).clip(nestedShape(10.dp)).let { if (onClick != null) it.clickable(onClick = onClick) else it },
    ) {
        ExerciseDemo(motion = motion, modifier = Modifier.fillMaxSize(), animate = false)
        if (onClick != null) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = tr("Animation ansehen", "Watch animation"),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp).size(16.dp),
            )
        }
    }
}

@Composable
private fun GroupRow(group: ExerciseGroup, catalog: MachineCatalog, accent: Color, onClick: () -> Unit, onPreview: () -> Unit) {
    val ex = group.first
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Thumb(ex, catalog, 48, onClick = onPreview)
        Column(Modifier.weight(1f)) {
            Text(group.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (ex.primary.isNotEmpty()) Text(
                text = ex.primary.joinToString(" · ") { it.label },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            val summary = groupSummary(group)
            if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.labelMedium, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (group.options.size > 1 || !group.options.first().axes.isEmpty) Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Kurzangabe unter dem Typ: womit man ihn machen kann, sonst die Zahl der Ausführungen. */
private fun groupSummary(group: ExerciseGroup): String {
    val general = group.options.filterNot { it.isDevice }
    val variations = general.distinctBy { it.base }.size
    val parts = general.flatMap { it.label.split(" · ") }.filter(ExerciseTypes::isImplement).distinct()
    val devices = when (group.devices) { 0 -> null; 1 -> tr("1 Gerät", "1 machine"); else -> tr("${group.devices} Geräte", "${group.devices} machines") }
    // Eine einzelne Hantel sagt nichts, wenn es noch andere Ausführungen gibt (Klimmzug mit Zusatzgewicht).
    val own = if (parts.size > 1 || general.size == 1 && parts.isNotEmpty()) parts.take(3).map { ExerciseTypes.optionTitle(it, it) } else listOfNotNull(tr("$variations Ausführungen", "$variations variations").takeIf { variations > 1 })
    return (own + listOfNotNull(devices)).joinToString(" · ")
}

/** Ausführungen, die ohne "Alle anzeigen" zu sehen sind. */
private const val SHORT_LIST = 5

/** Ab mehr Geräten steht die Liste nach Herstellern gruppiert und eingeklappt. */
private const val MAX_FLAT_DEVICES = 3

/** Untermenü eines Übungstyps: Ausführung oder Gerät, danach der Griff, wo er sinnvoll ist. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TypeSheet(
    group: ExerciseGroup,
    rows: List<OptionRow>,
    addable: List<String>,
    catalog: MachineCatalog,
    accent: Color,
    onDismiss: () -> Unit,
    onPick: (ExerciseOption, Grip) -> Unit,
    onAdd: (String) -> Unit,
) {
    val initial = remember(group.key) { group.preselected }
    var option by remember(group.key) { mutableStateOf(initial.first) }
    var grip by remember(group.key) { mutableStateOf(initial.second) }
    var all by remember(group.key) { mutableStateOf(false) }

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
            val shown = option.members.firstOrNull { it.first == grip }?.second
                ?: option.create?.let { de.gymtracker.data.machines.MachineVariants.shown(catalog, it) } ?: option.preview
            val motion = remember(shown.exercise, grip) { catalog.motionFor(shown.exercise, shown.primary, grip) }
            Box(Modifier.fillMaxWidth().height(170.dp).clip(nestedShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                ExerciseDemo(motion = motion, modifier = Modifier.fillMaxSize(), animate = true, contentDescription = listOf(group.name, option.title, grip.text).filter { it.isNotEmpty() }.joinToString(", "))
            }
            val select = { o: ExerciseOption -> option = o; grip = keepGrip(o, grip) }
            val row = rows.first { r -> (r.choices + r.devices).any { it.key == option.key } }
            if (rows.size > 1) {
                val shownRows = if (all || rows.size <= SHORT_LIST + 1) rows else (rows.take(SHORT_LIST) + row).distinct()
                OptionList(tr("Ausführung", "Variation"), shownRows, row, accent, { it.title }) { select(it.choices.firstOrNull() ?: it.devices.first()) }
                if (shownRows.size < rows.size || all) {
                    TextButton(onClick = { all = !all }) {
                        Text(if (all) tr("Weniger anzeigen", "Show less") else tr("Alle ${rows.size} Ausführungen anzeigen", "Show all ${rows.size} variations"))
                    }
                }
            }
            // Geräte nur bei der Ausführung, zu der sie gehören: unter "Kabelzug" steht keine Maschine.
            if (row.devices.isNotEmpty()) {
                // Nochmal antippen wählt das Gerät wieder ab.
                val toggle = { o: ExerciseOption -> select(if (o.key == option.key) row.choices.firstOrNull() ?: o else o) }
                if (row.devices.size > MAX_FLAT_DEVICES) key(row.title) { MakerList(tr("Hersteller", "Manufacturer"), row.devices, option, accent, toggle) }
                else OptionList(tr("Hersteller", "Manufacturer"), row.devices, option, accent, { it.title }, toggle)
                Text(
                    tr("Nichts gewählt = ohne bestimmtes Gerät.", "Nothing selected = no specific machine."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!option.isDevice) GripChips(tr("Variante", "Type"), row.kinds, row.kind(option), accent, { ExerciseTypes.optionTitle(it, it) }) { k ->
                row.withKind(k, option)?.let(select)
            }
            val sameKind = row.choices.filter { row.kind(it) == row.kind(option) }
            if (!option.isDevice && sameKind.any { it.limb != null }) {
                val plain = sameKind.firstOrNull { it.limb == null }
                GripChips(
                    if (sameKind.any { it.limb == "Einbeinig" }) tr("Beine", "Legs") else tr("Arme", "Arms"),
                    sameKind.filter { it.limb != null }, option.takeIf { it.limb != null }, accent,
                    { o -> o.limb!!.let { ExerciseTypes.optionTitle(it, it) } },
                ) { o -> (o ?: plain)?.let(select) }
            }
            val axes = option.axes
            GripChips(tr("Griffweite", "Grip width"), axes.widths, grip.width, accent, { it.title }) { grip = grip.copy(width = it) }
            GripChips(tr("Griffhaltung", "Hand position"), axes.holds, grip.hold, accent, { it.title }) { grip = grip.copy(hold = it) }
            GripChips(tr("Griff", "Handle"), axes.handles, grip.handle, accent, { it.title }) { grip = grip.copy(handle = it) }
            if (!axes.isEmpty) {
                Text(
                    tr("Nichts gewählt = allgemeine Übung. Jede Kombination hat eigene Gewichte und einen eigenen Verlauf.", "Nothing selected = general exercise. Each combination has its own weights and history."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (addable.isNotEmpty()) {
                Text(tr("Weitere Ausführung anlegen", "Create another variation"), style = MaterialTheme.typography.labelLarge, color = accent)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    addable.forEach { label ->
                        AssistChip(
                            onClick = { close { onAdd(label) } },
                            label = { Text(ExerciseTypes.optionTitle(label, label)) },
                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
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

/** Beim Wechsel der Ausführung bleibt der gewählte Griff, soweit es ihn dort gibt. */
private fun keepGrip(option: ExerciseOption, grip: Grip): Grip = grip.within(option.axes).takeIf { !it.isEmpty } ?: option.defaultGrip

@Composable
private fun <T> OptionList(title: String, options: List<T>, selected: T, accent: Color, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = accent)
        Column(Modifier.clip(nestedShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).selectableGroup()) {
            options.forEach { ChoiceRow(label(it), it == selected, accent) { onSelect(it) } }
        }
    }
}

@Composable
private fun ChoiceRow(text: String, on: Boolean, accent: Color, indent: Dp = 0.dp, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = on, role = Role.RadioButton, onClick = onSelect)
            .background(if (on) accent.copy(alpha = 0.18f) else Color.Transparent)
            .heightIn(min = 48.dp).padding(start = 14.dp + indent, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = accent)
    }
}

/** Geräte nach Hersteller: je eine Zeile zum Aufklappen, immer nur ein Hersteller offen. Offen ist zuerst der des gewählten Geräts. */
@Composable
private fun MakerList(title: String, devices: List<ExerciseOption>, selected: ExerciseOption, accent: Color, onSelect: (ExerciseOption) -> Unit) {
    var open by remember { mutableStateOf(selected.takeIf { it.isDevice }?.maker ?: devices.map { it.maker }.distinct().singleOrNull()) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = accent)
        Column(Modifier.clip(nestedShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).selectableGroup()) {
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> GripChips(title: String, values: List<T>, selected: T?, accent: Color, label: (T) -> String, onSelect: (T?) -> Unit) {
    if (values.isEmpty()) return
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge, color = accent)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            values.forEach { v ->
                de.gymtracker.ui.common.StickFilterChip(selected = v == selected, onClick = { onSelect(if (v == selected) null else v) }, label = { Text(label(v)) }, colors = tintedChipColors(accent))
            }
        }
    }
}

/** Vergrößerte Vorschau mit laufender Animation (Bild in der Liste antippen). */
@Composable
private fun PreviewDialog(group: ExerciseGroup, catalog: MachineCatalog, onDismiss: () -> Unit, onChoose: () -> Unit) {
    val ex = group.first
    val motion = remember(ex.exercise.id) { catalog.motionFor(ex.exercise, ex.primary) }
    Dialog(onDismissRequest = onDismiss) {
        de.gymtracker.ui.common.DialogMotion()
        Column(
            Modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(240.dp).clip(nestedShape(16.dp))) {
                ExerciseDemo(motion = motion, modifier = Modifier.fillMaxSize(), animate = true, contentDescription = group.name)
            }
            Text(group.name, style = MaterialTheme.typography.titleLarge)
            if (ex.primary.isNotEmpty()) Text(
                (ex.primary.map { it.label } + ex.secondary.map { it.label }).distinct().joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(tr("Schließen", "Close")) }
                TextButton(onClick = onChoose) { Text(tr("Auswählen", "Choose")) }
            }
        }
    }
}
