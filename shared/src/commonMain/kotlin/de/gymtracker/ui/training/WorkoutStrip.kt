package de.gymtracker.ui.training

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import de.gymtracker.shared.resources.*
import de.gymtracker.core.model.SetType
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.SessionExerciseWithSets
import de.gymtracker.data.machines.MachineCatalog
import de.gymtracker.ui.common.ExerciseDemo

/** Welche Übung des Trainingstages gerade angezeigt wird. Reine Logik, ohne Android. */
object WorkoutSelection {
    /**
     * Die gewählte Übung bleibt, solange es sie gibt. Weiter geht es erst mit ihrem letzten Satz, siehe [next].
     * Ohne Auswahl (oder nach dem Löschen) die erste noch nicht erledigte, sonst die erste.
     */
    fun resolve(order: List<Long>, doneIds: Set<Long>, selected: Long?): Long? = when {
        order.isEmpty() -> null
        selected != null && selected in order -> selected
        else -> order.firstOrNull { it !in doneIds } ?: order.first()
    }

    /** Nach der letzten Wiederholung von [finished]: die nächste offene Übung danach, sonst die erste ausgelassene, sonst keine. */
    fun next(order: List<Long>, doneIds: Set<Long>, finished: Long): Long? =
        (order.dropWhile { it != finished }.drop(1) + order).firstOrNull { it !in doneIds && it != finished }
}

/** Alle Arbeitssätze abgehakt (und mindestens einer vorhanden); Cardio, sobald eine Einheit in [cardio] steht. */
fun isExerciseDone(ex: SessionExerciseWithSets, cardio: List<CardioLogEntity>): Boolean {
    if (ex.exercise.isCardio) return cardio.of(ex).isNotEmpty()
    val working = ex.sets.filter { it.setType == SetType.WORKING }
    return working.isNotEmpty() && working.all { it.isCompleted }
}

/** 1-basierter Index des Satzes, der als Nächstes dran ist (bei allen erledigt: der letzte). */
fun currentSetNumber(ex: SessionExerciseWithSets): Pair<Int, Int> {
    val working = ex.sets.filter { it.setType == SetType.WORKING }.sortedBy { it.position }
    if (working.isEmpty()) return 0 to 0
    val next = working.indexOfFirst { !it.isCompleted }
    return (if (next < 0) working.size else next + 1) to working.size
}

/** RIR-Punktfarben wie in der Designvorlage: 0 und 1 rot, 2 und 3 gelb, 4 und 5 grün, 6+ blau. */
fun rirColor(rir: Int?): Color = when (rir) {
    null -> Color(0xFF6B6B70)
    0 -> Color(0xFFE5384F)
    1 -> Color(0xFFEF5A4A)
    2 -> Color(0xFFF59E0B)
    3 -> Color(0xFFF2C230)
    4 -> Color(0xFF3FB27F)
    5 -> Color(0xFF2FA36B)
    else -> Color(0xFF3D7BF2)
}

/**
 * Farbmarkierungen im Training: jede Supersatz-Gruppe bekommt eine eigene Farbe (A, B, C …),
 * Aufwärm- und Dropsätze haben feste Farben. Arbeitssätze bleiben neutral.
 */
object WorkoutMarks {
    val SUPERSET_PALETTE = listOf(
        Color(0xFF8B5CF6), // violett
        Color(0xFF14B8A6), // türkis
        Color(0xFF3B82F6), // blau
        Color(0xFFEC4899), // pink
        Color(0xFF84CC16), // lime
        Color(0xFFF97316), // orange
    )
    val WARMUP = Color(0xFFF59E0B)
    val DROP = Color(0xFFE5384F)

    /** Gruppen sind 1-basiert; 0 oder negativ wird wie Gruppe 1 behandelt. */
    fun supersetIndex(group: Int): Int = (group - 1).coerceAtLeast(0)
    fun supersetLetter(group: Int): Char = 'A' + supersetIndex(group) % 26
    fun supersetColor(group: Int): Color = SUPERSET_PALETTE[supersetIndex(group) % SUPERSET_PALETTE.size]
    fun setTypeColor(type: SetType): Color? = when (type) {
        SetType.WORKING -> null
        SetType.WARMUP -> WARMUP
        SetType.DROP -> DROP
    }
}

/** Liefert die 2D-Bewegungsdaten zu Geräteübungen (Hilt, damit WorkoutViewModel unverändert bleibt). */
class MotionLookupViewModel(val catalog: MachineCatalog) : ViewModel()

/** Horizontale Leiste mit allen Übungen des Tages. Nur die aktive Kachel ist animiert. */
@Composable
fun ExerciseStrip(
    exercises: List<SessionExerciseWithSets>,
    cardio: List<CardioLogEntity>,
    currentId: Long?,
    catalog: MachineCatalog,
    onSelect: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(exercises, key = { it.sessionExercise.id }) { ex ->
            val id = ex.sessionExercise.id
            val active = id == currentId
            val done = isExerciseDone(ex, cardio)
            val working = ex.sets.filter { it.setType == SetType.WORKING }
            val fraction = if (working.isEmpty()) (if (done) 1f else 0f) else working.count { it.isCompleted }.toFloat() / working.size
            val motion = remember(ex.exercise, ex.primary) { catalog.motionFor(ex.exercise, ex.primary) }
            val group = ex.sessionExercise.supersetGroup
            val groupColor = group?.let(WorkoutMarks::supersetColor)
            Column(
                Modifier
                    .width(64.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = ex.exercise.name +
                            (group?.let { tr(", Supersatz ", ", superset ") + WorkoutMarks.supersetLetter(it) } ?: "") +
                            if (done) tr(", erledigt", ", done") else ""
                        selected = active
                    }
                    .clickable(onClickLabel = tr("Übung anzeigen", "Show exercise")) { onSelect(id) },
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .then(
                            when {
                                groupColor != null -> Modifier.border(BorderStroke(if (active) 3.dp else 2.dp, groupColor), RoundedCornerShape(14.dp))
                                active -> Modifier.border(BorderStroke(2.dp, MaterialTheme.colorScheme.primary), RoundedCornerShape(14.dp))
                                else -> Modifier
                            },
                        ),
                ) {
                    ExerciseDemo(motion, Modifier.fillMaxSize(), animate = active)
                    if (group != null && groupColor != null) {
                        Box(
                            Modifier
                                .align(Alignment.TopStart)
                                .padding(3.dp)
                                .size(16.dp)
                                .background(groupColor, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                WorkoutMarks.supersetLetter(group).toString(),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    if (done) {
                        Box(
                            Modifier.align(Alignment.Center).size(26.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(groupColor ?: if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant),
                    )
                }
            }
        }
        item {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .clickable(onClickLabel = stringResource(Res.string.workout_add_exercise), onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Add, stringResource(Res.string.workout_add_exercise), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
