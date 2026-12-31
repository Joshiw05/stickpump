package de.gymtracker.ui.exercises

import de.gymtracker.ui.common.nestedShape
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
                tr("${groups.size} Übungen", "${groups.size} exercises"),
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
        VariantSheet(
            group = g,
            addable = viewModel.addableVariants(g),
            catalog = viewModel.catalog,
            accent = equipmentColor,
            onDismiss = { openGroup = null },
            onPick = { id -> openGroup = null; onOpen(id) },
            onAdd = { label -> viewModel.addVariant(g, label) { id -> openGroup = null; onOpen(id) } },
            onPickNeutral = { c -> viewModel.pickNeutral(c) { id -> openGroup = null; onOpen(id) } },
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
            Text(
                text = ex.primary.joinToString(" · ") { it.label },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            val brandCount = group.machineChoices.sumOf { it.brands.size }
            if (group.choiceCount > 1 || brandCount > 0) {
                Text(
                    listOfNotNull(
                        if (group.choiceCount > 1) tr("${group.choiceCount} Ausführungen", "${group.choiceCount} variations") else null,
                        when (brandCount) { 0 -> null; 1 -> tr("1 Gerät", "1 machine"); else -> tr("$brandCount Geräte", "$brandCount machines") },
                    ).joinToString(" · ").let { if (group.machineChoices.isEmpty()) tr("${group.variants.size} Varianten", "${group.variants.size} variants") else it },
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                )
            }
        }
        if (group.variants.size > 1 || group.machineChoices.any { it.generic == null }) Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Untermenü nach der Auswahl: welche Maschine, Stange oder welches Attachment. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun VariantSheet(
    group: ExerciseGroup,
    addable: List<String>,
    catalog: MachineCatalog,
    accent: Color,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit,
    onAdd: (String) -> Unit,
    onPickNeutral: (MachineChoice) -> Unit,
) {
    BottomSheet(onDismiss, BottomSheetDefaults.ContainerColor) { close ->
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                    Text(group.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        when {
                            group.machineChoices.isNotEmpty() -> tr("Welche Ausführung? Das Herstellergerät ist optional.", "Which variation? The manufacturer machine is optional.")
                            group.key.startsWith("machine:") -> tr("Welche Maschine?", "Which machine?")
                            group.key.startsWith("cable:") -> tr("Welches Attachment?", "Which attachment?")
                            else -> tr("Welche Variante?", "Which variant?")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                    )
                }
            }
            if (group.machineChoices.isNotEmpty()) {
                items(group.machineChoices, key = { "${it.motion}:${it.generic?.item?.exercise?.id ?: it.title}" }) { c ->
                    MachineChoiceRow(c, catalog, accent, onPickNeutral = { close { onPickNeutral(c) } }, onPick = { close { onPick(it) } })
                }
            } else items(group.variants, key = { it.item.exercise.id }) { v ->
                Row(
                    Modifier.fillMaxWidth().clickable { close { onPick(v.item.exercise.id) } }.padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Thumb(v.item, catalog, 48, onClick = null)
                    Column(Modifier.weight(1f)) {
                        Text(de.gymtracker.core.catalog.ExerciseGrouping.displayLabel(v.label), style = MaterialTheme.typography.titleSmall)
                        if (v.label != v.item.exercise.name) {
                            Text(
                                v.item.exercise.name + if (v.item.exercise.isCustom) tr(" · eigene", " · custom") else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (addable.isNotEmpty()) {
                item {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(tr("Weitere Variante anlegen", "Create another variant"), style = MaterialTheme.typography.labelLarge, color = accent)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            addable.forEach { label ->
                                AssistChip(
                                    onClick = { close { onAdd(label) } },
                                    label = { Text(label) },
                                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                )
                            }
                        }
                        Text(
                            tr("Legt die Übung mit dieser Variante als eigene Übung an.", "Creates the exercise with this variant as a custom exercise."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Eine Ausführung: neutral auswählen oder optional ein bestimmtes Herstellergerät. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MachineChoiceRow(choice: MachineChoice, catalog: MachineCatalog, accent: Color, onPickNeutral: () -> Unit, onPick: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onPickNeutral).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Thumb(choice.preview, catalog, 48, onClick = null)
            Column(Modifier.weight(1f)) {
                Text(choice.title, style = MaterialTheme.typography.titleSmall)
                Text(
                    if (choice.generic?.item?.exercise?.isCustom == true) tr("Beliebige Maschine · eigene", "Any machine · custom") else tr("Beliebige Maschine", "Any machine"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (choice.brands.isNotEmpty()) {
            Column(Modifier.padding(start = 80.dp, end = 20.dp, bottom = 6.dp)) {
                Text(tr("Bestimmtes Gerät (optional)", "Specific machine (optional)"), style = MaterialTheme.typography.labelMedium, color = accent)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    choice.brands.forEach { b ->
                        AssistChip(
                            onClick = { onPick(b.item.exercise.id) },
                            label = { Text(b.label, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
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
            Text(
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
