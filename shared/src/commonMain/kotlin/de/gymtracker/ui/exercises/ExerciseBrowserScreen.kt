package de.gymtracker.ui.exercises

import de.gymtracker.core.i18n.exercisesText
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import de.gymtracker.ui.common.dockPadding
import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.machines.MotionResolver
import de.gymtracker.core.machines.MotionSpec
import de.gymtracker.core.model.BodyRegion
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.Muscle
import de.gymtracker.data.repo.ExerciseRepository
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.hasMachine
import de.gymtracker.ui.common.ExerciseDemo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Typische Übung je Muskel, nur für das Vorschaubild der Kachel. */
internal val MUSCLE_PREVIEW: Map<Muscle, Pair<String, Equipment>> = mapOf(
    Muscle.CHEST to ("Barbell Bench Press" to Equipment.BARBELL),
    Muscle.LATS to ("Lat Pulldown" to Equipment.CABLE),
    Muscle.UPPER_BACK to ("Seated Cable Rows" to Equipment.CABLE),
    Muscle.TRAPS to ("Barbell Shrug" to Equipment.BARBELL),
    Muscle.LOWER_BACK to ("Hyperextensions (Back Extensions)" to Equipment.OTHER),
    Muscle.FRONT_DELTS to ("Dumbbell Shoulder Press" to Equipment.DUMBBELL),
    Muscle.SIDE_DELTS to ("Side Lateral Raise" to Equipment.DUMBBELL),
    Muscle.REAR_DELTS to ("Reverse Machine Flyes" to Equipment.MACHINE),
    Muscle.NECK to ("Barbell Shrug" to Equipment.BARBELL),
    Muscle.BICEPS to ("Barbell Curl" to Equipment.BARBELL),
    Muscle.TRICEPS to ("Triceps Pushdown" to Equipment.CABLE),
    Muscle.FOREARMS to ("Hammer Curls" to Equipment.DUMBBELL),
    Muscle.ABS to ("Ab Crunch Machine" to Equipment.MACHINE),
    Muscle.QUADS to ("Barbell Squat" to Equipment.BARBELL),
    Muscle.HAMSTRINGS to ("Romanian Deadlift" to Equipment.BARBELL),
    Muscle.GLUTES to ("Barbell Hip Thrust" to Equipment.BARBELL),
    Muscle.ADDUCTORS to ("Thigh Adductor" to Equipment.MACHINE),
    Muscle.ABDUCTORS to ("Thigh Abductor" to Equipment.MACHINE),
    Muscle.CALVES to ("Standing Calf Raises" to Equipment.MACHINE),
)

class ExerciseBrowserViewModel(repo: ExerciseRepository, gyms: GymRepository, catalog: de.gymtracker.data.machines.MachineCatalog) : ViewModel() {
    /** Ohne die Geräte, die das Standard-Gym nicht hat, wie in der Liste dahinter. */
    private val available = repo.search("", emptySet(), null).combine(gyms.observeDefault()) { list, gym ->
        if (gym == null) list else list.filter { gym.profile.hasMachine(it.exercise) }
    }

    val cardioCount: StateFlow<Int> = available
        .map { list -> list.filter { it.exercise.category == ExerciseCategory.CARDIO }.distinctBy { catalog.placeOf(it).typeKey }.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Anzahl Übungstypen (inkl. eigener Kraftübungen) je primärem Muskel, wie in der Liste dahinter. */
    val counts: StateFlow<Map<Muscle, Int>> = available
        .map { list ->
            list.filter { it.exercise.category == ExerciseCategory.STRENGTH || (it.exercise.isCustom && it.exercise.category != ExerciseCategory.CARDIO) }
                .flatMap { e -> catalog.placeOf(e).typeKey.let { type -> e.primary.map { it to type } } }
                .distinct().groupingBy { it.first }.eachCount()
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}

/** Übungs-Browser: Stöbern nach Körperpartie und Muskel; Tippen öffnet die gefilterte Liste. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseBrowserScreen(
    onBack: (() -> Unit)?,
    onSearchAll: () -> Unit,
    onOpenMuscle: (Muscle) -> Unit,
    onOpenCardio: () -> Unit,
    viewModel: ExerciseBrowserViewModel = appViewModel(),
) {
    val counts by viewModel.counts.collectAsState()
    val cardioCount by viewModel.cardioCount.collectAsState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Übungen", "Exercises")) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Zurück", "Back")) }
                },
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = dockPadding(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Surface(
                    onClick = onSearchAll,
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    androidx.compose.foundation.layout.Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Search, null)
                        Text(tr("Suchen: Name, Gerät, Marke", "Search: name, machine, brand"), modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
            BodyRegion.entries.forEach { region ->
                val muscles = Muscle.entries.filter { it.region == region && (counts[it] ?: 0) > 0 }
                if (muscles.isEmpty()) return@forEach
                item(span = { GridItemSpan(maxLineSpan) }, key = "h-$region") {
                    Text(region.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                }
                items(muscles, key = { it.name }) { m -> MuscleTile(m, counts[m] ?: 0) { onOpenMuscle(m) } }
            }
            if (cardioCount > 0) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "h-cardio") {
                    Text(tr("Ausdauer", "Endurance"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                }
                item(key = "cardio") {
                    val motion = remember { MotionResolver.resolve("Running, Treadmill", Equipment.MACHINE, ExerciseCategory.CARDIO) }
                    BrowserTile(motion, tr("Cardio", "Cardio"), cardioCount, onOpenCardio)
                }
            }
        }
    }
}

@Composable
private fun MuscleTile(muscle: Muscle, count: Int, onClick: () -> Unit) {
    val motion = remember(muscle) {
        val (name, eq) = MUSCLE_PREVIEW[muscle] ?: (muscle.label to Equipment.OTHER)
        MotionResolver.resolve(name, eq, ExerciseCategory.STRENGTH, listOf(muscle)).copy(muscles = setOf(muscle))
    }
    BrowserTile(motion, muscle.label, count, onClick)
}

@Composable
private fun BrowserTile(motion: MotionSpec, label: String, count: Int, onClick: () -> Unit) {
    Column(
        Modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClickLabel = tr("Übungen für $label anzeigen", "Show exercises for $label"), onClick = onClick),
    ) {
        Box(Modifier.padding(6.dp).fillMaxWidth().aspectRatio(4f / 3f).clip(de.gymtracker.ui.common.nestedShape(de.gymtracker.ui.common.concentric(22.dp, 6.dp)))) { ExerciseDemo(motion, Modifier.fillMaxSize(), animate = false) }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            // Ein Text mit immer drei Zeilen: alle Kacheln sind gleich hoch, die Zahl steht direkt unter dem Namen.
            val small = MaterialTheme.typography.labelSmall.toSpanStyle().copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                buildAnnotatedString {
                    append(label + "\n")
                    withStyle(small) { append(exercisesText(count)) }
                },
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, minLines = 3, maxLines = 3,
            )
        }
    }
}
