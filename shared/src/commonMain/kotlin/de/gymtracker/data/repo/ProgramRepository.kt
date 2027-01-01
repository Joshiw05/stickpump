package de.gymtracker.data.repo

import de.gymtracker.core.catalog.VariantId
import de.gymtracker.core.i18n.tr
import de.gymtracker.data.db.withTransaction
import de.gymtracker.core.generator.CandidateExercise
import de.gymtracker.core.generator.GeneratedPlan
import de.gymtracker.core.generator.GeneratorInput
import de.gymtracker.core.generator.PlanGenerator
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleRole
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgramSource
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.model.SetType
import de.gymtracker.core.program.DayFile
import de.gymtracker.core.program.ExerciseRef
import de.gymtracker.core.program.PlanDefaults
import de.gymtracker.core.program.PlannedExerciseFile
import de.gymtracker.core.program.PlannedSetFile
import de.gymtracker.core.program.ProgramCursor
import de.gymtracker.core.program.ProgramFile
import de.gymtracker.core.program.ProgramFileValidator
import de.gymtracker.core.program.ProgramTemplate
import de.gymtracker.core.program.SetScheme
import de.gymtracker.core.program.WeekFile
import de.gymtracker.core.program.WeekdaySchedule
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.db.entity.PlannedExerciseEntity
import de.gymtracker.data.db.entity.PlannedSetEntity
import de.gymtracker.data.db.entity.ProgramDayEntity
import de.gymtracker.data.db.entity.ProgramEntity
import de.gymtracker.data.db.entity.ProgramFocusEntity
import de.gymtracker.data.db.entity.ProgramFull
import de.gymtracker.data.db.entity.ProgramWeekEntity
import de.gymtracker.data.db.entity.ProgramWeekWithDays
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.LocalDate

class ImportException(val errors: List<String>) : Exception(errors.joinToString("\n"))

/** Der nächste anstehende Trainingstag des aktiven Plans. */
data class NextDay(
    val program: ProgramEntity,
    val dayId: Long,
    val dayName: String,
    val weekNumber: Int,
    val totalWeeks: Int,
    val exerciseCount: Int,
    /** Alle Tage der Woche von `dayId`, für "anderen Tag wählen". */
    val weekDays: List<Pair<Long, String>>,
    /** Geplante Wochentage je Tag-ID (eigene Zuordnung oder Standard). */
    val weekdays: Map<Long, Set<DayOfWeek>> = emptyMap(),
    /** Wochentag des vorgeschlagenen Termins. */
    val scheduledOn: DayOfWeek? = null,
    /** true: der vorgeschlagene Tag ist für heute geplant; false: heute Ruhetag, Vorschlag ist der nächste geplante Tag. */
    val scheduledToday: Boolean = true,
)

class ProgramRepository(
    private val db: GymDatabase,
) {
    private val dao get() = db.programDao()
    private val exerciseDao get() = db.exerciseDao()

    fun observePrograms(archived: Boolean): Flow<List<ProgramEntity>> = dao.observePrograms(archived)
    fun observeFull(id: Long): Flow<ProgramFull?> = dao.observeFull(id)
    suspend fun getFull(id: Long): ProgramFull? = dao.getFull(id)

    // Plan-Verwaltung

    /** Legt einen neuen Plan mit Woche 1 und "Tag 1" an. */
    suspend fun createProgram(name: String, goal: ProgramGoal, now: Instant): Long = db.withTransaction {
        val id = dao.insertProgram(ProgramEntity(name = name.trim(), goal = goal, createdAt = now))
        val week = dao.insertWeek(ProgramWeekEntity(programId = id, weekIndex = 0))
        dao.insertDay(ProgramDayEntity(weekId = week, dayIndex = 0, name = tr("Tag 1", "Day 1")))
        id
    }

    suspend fun updateProgram(program: ProgramEntity) = dao.updateProgram(program)
    suspend fun setActive(id: Long) = dao.setActive(id)
    suspend fun setArchived(id: Long, archived: Boolean) = dao.setArchived(id, archived)
    /** Löschen heißt: in den Papierkorb. */
    suspend fun delete(id: Long) = db.trashProgram(id)
    suspend fun duplicate(id: Long, newName: String, now: Instant) = dao.duplicate(id, newName, now)

    suspend fun setFocus(programId: Long, focus: Set<Muscle>) = db.withTransaction {
        // Fokus ersetzen: vorhandene löschen, neue setzen.
        dao.deleteFocus(programId)
        if (focus.isNotEmpty()) dao.insertFocus(focus.map { ProgramFocusEntity(programId, it) })
    }

    // Wochen

    /** Fügt eine Woche an. Mit `copyLast` wird die letzte Woche vollständig kopiert. */
    suspend fun addWeek(programId: Long, copyLast: Boolean): Long = db.withTransaction {
        val full = dao.getFull(programId) ?: error("Program $programId not found")
        val last = full.weeks.maxByOrNull { it.week.weekIndex }
        val newWeek = dao.insertWeek(ProgramWeekEntity(programId = programId, weekIndex = dao.maxWeekIndex(programId) + 1))
        if (copyLast && last != null) {
            for (day in last.days.sortedBy { it.day.dayIndex }) {
                val d = dao.insertDay(day.day.copy(id = 0, weekId = newWeek))
                copyExercises(day.exercises, d)
            }
        } else {
            dao.insertDay(ProgramDayEntity(weekId = newWeek, dayIndex = 0, name = tr("Tag 1", "Day 1")))
        }
        newWeek
    }

    suspend fun updateWeek(week: ProgramWeekEntity) = dao.updateWeek(week)

    /** Löscht eine Woche (mindestens eine bleibt) und nummeriert die übrigen lückenlos neu. */
    suspend fun deleteWeek(programId: Long, weekId: Long): Boolean = db.withTransaction {
        val weeks = dao.weeks(programId)
        if (weeks.size <= 1) return@withTransaction false
        dao.deleteWeek(weekId)
        dao.weeks(programId).forEachIndexed { i, w -> if (w.weekIndex != i) dao.updateWeek(w.copy(weekIndex = i)) }
        true
    }

    // Tage

    suspend fun addDay(weekId: Long, name: String): Long =
        dao.insertDay(ProgramDayEntity(weekId = weekId, dayIndex = dao.maxDayIndex(weekId) + 1, name = name))

    suspend fun renameDay(day: ProgramDayEntity, name: String) = dao.updateDay(day.copy(name = name))

    /** Hängt eine Kopie des Tages mit allen Übungen und Sätzen an die Woche an. */
    suspend fun duplicateDay(weekId: Long, day: de.gymtracker.data.db.entity.ProgramDayWithExercises, name: String) = db.withTransaction {
        copyExercises(day.exercises, addDay(weekId, name))
    }

    suspend fun deleteDay(weekId: Long, dayId: Long) = db.withTransaction {
        dao.deleteDay(dayId)
        dao.days(weekId).forEachIndexed { i, d -> if (d.dayIndex != i) dao.updateDay(d.copy(dayIndex = i)) }
    }

    /** Verschiebt einen Tag innerhalb der Woche um [delta] Plätze. Der Wochentag gehört zum Platz, auch wenn er im Namen steht. */
    suspend fun moveDay(weekId: Long, dayId: Long, delta: Int) = db.withTransaction {
        val days = dao.days(weekId)
        val from = days.indexOfFirst { it.id == dayId }
        val to = from + delta
        if (from < 0 || to !in days.indices) return@withTransaction
        val names = WeekdaySchedule.reorderNames(days.map { it.name }, from, to)
        val moved = days.toMutableList().apply { add(to, removeAt(from)) }.mapIndexed { i, d -> d.copy(dayIndex = i, name = names[i]) } - days.toSet()
        // Jeder Platz ist je Woche eindeutig, deshalb erst auf freie (negative) Plätze ausweichen.
        moved.forEach { dao.updateDay(it.copy(dayIndex = -1 - it.dayIndex)) }
        moved.forEach { dao.updateDay(it) }
    }

    // Übungen und Satzschema

    /** Fügt eine Übung mit zielabhängigem Standardschema an, Cardio nur mit einer Zieldauer. */
    suspend fun addExercise(dayId: Long, exerciseId: Long, goal: ProgramGoal): Long = db.withTransaction {
        val exercise = exerciseDao.getWithMuscles(exerciseId)?.exercise ?: error("Exercise $exerciseId not found")
        if (exercise.category == ExerciseCategory.CARDIO) {
            return@withTransaction dao.insertPlannedExercise(
                PlannedExerciseEntity(
                    dayId = dayId, exerciseId = exerciseId, position = dao.maxExercisePosition(dayId) + 1,
                    progressionRule = ProgressionRule.NONE, restSeconds = 0, cardioMinutes = PlanDefaults.CARDIO_DEFAULT_MINUTES,
                ),
            )
        }
        val scheme = PlanDefaults.MANUAL
        val peId = dao.insertPlannedExercise(
            PlannedExerciseEntity(
                dayId = dayId,
                exerciseId = exerciseId,
                position = dao.maxExercisePosition(dayId) + 1,
                progressionRule = scheme.progression,
                restSeconds = scheme.restSeconds,
            ),
        )
        writeSets(peId, scheme)
        peId
    }

    /**
     * Setzt [scheme] für alle Übungen des Plans (oder nur einer Woche, [weekId]).
     * Supersatz-Gruppen und Notizen bleiben erhalten. Gibt die Anzahl geänderter Übungen zurück.
     */
    suspend fun applySchemeToAll(programId: Long, weekId: Long?, scheme: SetScheme): Int = db.withTransaction {
        val full = dao.getFull(programId) ?: return@withTransaction 0
        val targets = full.weeks.filter { weekId == null || it.week.id == weekId }
            .flatMap { w -> w.days.flatMap { d -> d.exercises.filter { it.exercise.category != ExerciseCategory.CARDIO }.map { it.plannedExercise } } }
        for (pe in targets) updateScheme(pe.id, scheme, pe.supersetGroup, pe.notes)
        targets.size
    }

    /** Zieldauer und Notiz einer geplanten Cardioübung. */
    suspend fun updateCardio(plannedExerciseId: Long, minutes: Int, notes: String) {
        require(minutes in PlanDefaults.CARDIO_MINUTES)
        dao.getPlannedExercise(plannedExerciseId)?.let { dao.updatePlannedExercise(it.copy(cardioMinutes = minutes, notes = notes)) }
    }

    /** Ersetzt die Arbeitssätze einer geplanten Übung durch ein einheitliches Schema. */
    suspend fun updateScheme(
        plannedExerciseId: Long,
        scheme: SetScheme,
        supersetGroup: Int?,
        notes: String,
    ) = db.withTransaction {
        val pe = dao.getPlannedExercise(plannedExerciseId) ?: return@withTransaction
        dao.updatePlannedExercise(
            pe.copy(
                progressionRule = scheme.progression,
                restSeconds = scheme.restSeconds,
                supersetGroup = supersetGroup,
                notes = notes,
            ),
        )
        dao.deletePlannedSets(plannedExerciseId)
        writeSets(plannedExerciseId, scheme)
    }

    suspend fun deleteExercise(dayId: Long, plannedExerciseId: Long) = db.withTransaction {
        dao.deletePlannedExercise(plannedExerciseId)
        dao.exercisesOf(dayId).forEachIndexed { i, e -> if (e.position != i) dao.updatePlannedExercise(e.copy(position = i)) }
    }

    /** Verschiebt eine Übung innerhalb des Tages um eine Position (-1 hoch, +1 runter). */
    suspend fun moveExercise(dayId: Long, plannedExerciseId: Long, delta: Int) = db.withTransaction {
        val list = dao.exercisesOf(dayId).toMutableList()
        val from = list.indexOfFirst { it.id == plannedExerciseId }
        val to = from + delta
        if (from < 0 || to !in list.indices) return@withTransaction
        list.add(to, list.removeAt(from))
        list.forEachIndexed { i, e -> if (e.position != i) dao.updatePlannedExercise(e.copy(position = i)) }
    }

    private suspend fun writeSets(plannedExerciseId: Long, scheme: SetScheme) {
        dao.insertPlannedSets(
            (0 until scheme.sets).map {
                PlannedSetEntity(
                    plannedExerciseId = plannedExerciseId,
                    position = it,
                    repsMin = scheme.repsMin,
                    repsMax = scheme.repsMax,
                    targetRir = scheme.targetRir,
                )
            },
        )
    }

    private suspend fun copyExercises(
        exercises: List<de.gymtracker.data.db.entity.PlannedExerciseWithSets>,
        newDayId: Long,
    ) {
        for (pe in exercises.sortedBy { it.plannedExercise.position }) {
            val id = dao.insertPlannedExercise(pe.plannedExercise.copy(id = 0, dayId = newDayId))
            dao.insertPlannedSets(pe.sets.map { it.copy(id = 0, plannedExerciseId = id) })
        }
    }

    // Nächster Tag

    /**
     * Nächster Trainingstag im aktiven Plan, oder null ohne aktiven Plan bzw. ohne Tage.
     * Mit [today] wird innerhalb der aktuellen Planwoche nach Wochentag gewählt ([overrides] = eigene Zuordnung je Tag-Position);
     * ohne [today] gilt die reine Reihenfolge.
     */
    suspend fun nextDay(
        today: LocalDate? = null,
        overrides: (Long) -> Map<Int, Set<DayOfWeek>> = { emptyMap() },
    ): NextDay? {
        val program = dao.getActive() ?: return null
        val full = dao.getFull(program.id) ?: return null
        val weeks = full.weeks.sortedBy { it.week.weekIndex }
        val flat = weeks.flatMap { w -> w.days.sortedBy { it.day.dayIndex }.map { w to it } }
        val last = dao.lastDone(program.id)
        val lastDone = last?.programDayId
        val nextId = ProgramCursor.next(flat.map { it.second.day.id }, lastDone) ?: return null
        var (week, day) = flat.first { it.second.day.id == nextId }
        val own = overrides(program.id)
        fun daysOf(w: ProgramWeekWithDays) = w.days.sortedBy { it.day.dayIndex }
        fun weekdaysOf(w: ProgramWeekWithDays) = WeekdaySchedule.assignNamed(daysOf(w).map { it.day.name }, own)
        // Mit mehreren Wochentagen je Tag gilt der Kalender statt der Reihenfolge; die Planwoche wechselt mit der Kalenderwoche.
        val slot = if (today == null || own.values.none { it.size > 1 }) null else {
            val lastWeek = weeks.firstOrNull { w -> w.days.any { it.day.id == lastDone } }
            val lastSlot = lastWeek?.let { w ->
                WeekdaySchedule.Slot(daysOf(w).indexOfFirst { it.day.id == lastDone }, last!!.startedAt.toLocalDateTime(TimeZone.currentSystemDefault()).date)
            }
            fun slotIn(w: ProgramWeekWithDays) = WeekdaySchedule.nextSlot(weekdaysOf(w), today, lastSlot)?.let { w to it }
            val sameWeek = slotIn(lastWeek ?: weeks.first())
            if (sameWeek != null && lastSlot != null && WeekdaySchedule.weekStart(sameWeek.second.date) > WeekdaySchedule.weekStart(lastSlot.date)) {
                slotIn(weeks[(weeks.indexOf(lastWeek) + 1) % weeks.size]) ?: sameWeek
            } else sameWeek
        }
        if (slot != null) { week = slot.first; day = daysOf(week)[slot.second.index] }
        val weekDayList = daysOf(week)
        val weekdays = weekdaysOf(week)
        var scheduledToday = slot == null || slot.second.date == today
        if (today != null && slot == null) {
            val pick = WeekdaySchedule.pick(weekdays.map { it.first() }, today.dayOfWeek)
            if (pick != null) {
                if (weekDayList[pick.index].day.id != lastDone) {
                    day = weekDayList[pick.index]
                    scheduledToday = pick.today
                } else {
                    // Der für heute (oder als Nächstes) geplante Tag ist schon erledigt: Reihenfolge entscheidet, nicht "heute".
                    scheduledToday = false
                }
            }
        }
        return NextDay(
            program = program,
            dayId = day.day.id,
            dayName = de.gymtracker.core.program.WeekdaySchedule.cleanName(day.day.name),
            weekNumber = week.week.weekIndex + 1,
            totalWeeks = weeks.size,
            exerciseCount = day.exercises.size,
            weekDays = weekDayList.map { it.day.id to de.gymtracker.core.program.WeekdaySchedule.cleanName(it.day.name) },
            weekdays = weekDayList.mapIndexed { i, d -> d.day.id to weekdays[i] }.toMap(),
            scheduledOn = slot?.second?.date?.dayOfWeek ?: weekdays[weekDayList.indexOf(day)].first(),
            scheduledToday = scheduledToday,
        )
    }

    // Generator

    /**
     * Erzeugt einen Plan mit dem Generator aus den Übungen, deren Equipment im Gym verfügbar ist,
     * und speichert ihn (Quelle GENERATED). Rückgabe: Programm-ID und der erzeugte Plan (für Hinweise).
     */
    suspend fun generate(input: GeneratorInput, gymProfileId: Long?, activate: Boolean, now: Instant): Pair<Long, GeneratedPlan> {
        val gymDao = db.gymProfileDao()
        val gym = gymProfileId?.let { gymDao.get(it)?.profile } ?: gymDao.getDefault()
        val available = gym?.equipment ?: Equipment.entries.toSet()
        val candidates = exerciseDao.activeStrength()
            .filter {
                gym?.hasMachine(it.exercise) != false && de.gymtracker.core.machines.MotionResolver.fitsGym(
                    it.exercise.nameEn.ifBlank { it.exercise.name }, it.exercise.equipment, available, it.exercise.category, it.primary,
                )
            }
            .map {
                CandidateExercise(
                    id = it.exercise.id, externalId = it.exercise.externalId, name = it.exercise.name, matchName = it.exercise.nameEn.ifBlank { it.exercise.name },
                    equipment = it.exercise.equipment, mechanic = it.exercise.mechanic, force = it.exercise.force,
                    primary = it.primary, secondary = it.secondary, isCustom = it.exercise.isCustom,
                )
            }
        val plan = PlanGenerator.generate(input, candidates)
        val id = db.withTransaction {
            val programId = dao.insertProgram(
                ProgramEntity(
                    name = plan.name,
                    goal = plan.goal,
                    source = ProgramSource.GENERATED,
                    gymProfileId = gym?.id,
                    notes = plan.notes.joinToString("\n") { "• $it" },
                    createdAt = now,
                ),
            )
            if (plan.focus.isNotEmpty()) dao.insertFocus(plan.focus.map { ProgramFocusEntity(programId, it) })
            plan.weeks.forEachIndexed { wi, w ->
                val weekId = dao.insertWeek(ProgramWeekEntity(programId = programId, weekIndex = wi, isDeload = w.isDeload))
                w.days.forEachIndexed { di, d ->
                    val dayId = dao.insertDay(ProgramDayEntity(weekId = weekId, dayIndex = di, name = d.name))
                    d.exercises.forEachIndexed { ei, e ->
                        val peId = dao.insertPlannedExercise(
                            PlannedExerciseEntity(
                                dayId = dayId, exerciseId = e.exerciseId, position = ei,
                                progressionRule = e.rule, restSeconds = e.restSeconds,
                            ),
                        )
                        dao.insertPlannedSets(
                            (0 until e.sets).map {
                                PlannedSetEntity(plannedExerciseId = peId, position = it, repsMin = e.repsMin, repsMax = e.repsMax, targetRir = e.targetRir)
                            },
                        )
                    }
                }
            }
            programId
        }
        if (activate) dao.setActive(id)
        return id to plan
    }

    // Import / Export

    suspend fun export(programId: Long): ProgramFile {
        val full = dao.getFull(programId) ?: error("Program $programId not found")
        return ProgramFile(
            name = full.program.name,
            goal = full.program.goal.name,
            notes = full.program.notes,
            focus = full.focus.map { it.muscle.name },
            weeks = full.weeks.sortedBy { it.week.weekIndex }.map { w ->
                WeekFile(
                    isDeload = w.week.isDeload,
                    notes = w.week.notes,
                    days = w.days.sortedBy { it.day.dayIndex }.map { d ->
                        DayFile(
                            name = d.day.name,
                            exercises = d.exercises.sortedBy { it.plannedExercise.position }.map { pe ->
                                val muscles = exerciseDao.getWithMuscles(pe.exercise.id)
                                PlannedExerciseFile(
                                    exercise = ExerciseRef(
                                        externalId = pe.exercise.externalId,
                                        name = pe.exercise.name,
                                        equipment = pe.exercise.equipment.name,
                                        primary = muscles?.primary.orEmpty().map { it.name },
                                        secondary = muscles?.secondary.orEmpty().map { it.name },
                                    ),
                                    supersetGroup = pe.plannedExercise.supersetGroup,
                                    progressionRule = pe.plannedExercise.progressionRule.name,
                                    restSeconds = pe.plannedExercise.restSeconds,
                                    notes = pe.plannedExercise.notes,
                                    sets = pe.sets.sortedBy { it.position }.map { s ->
                                        PlannedSetFile(s.setType.name, s.repsMin, s.repsMax, s.targetRir, s.targetWeightKg, s.percentOf1Rm)
                                    },
                                    cardioMinutes = pe.plannedExercise.cardioMinutes,
                                )
                            },
                        )
                    },
                )
            },
        )
    }

    /**
     * Importiert einen Plan als neuen, inaktiven Plan (Quelle IMPORTED). Übungen werden über
     * `externalId`, dann über den Namen (ohne Groß-/Kleinschreibung) zugeordnet. Unbekannte Übungen
     * werden als eigene Übungen angelegt.
     */
    suspend fun import(file: ProgramFile, now: Instant): Long {
        val errors = ProgramFileValidator.validate(file)
        if (errors.isNotEmpty()) throw ImportException(errors)
        return db.withTransaction { insertFile(file, ProgramSource.IMPORTED, now) { resolveExercise(it.exercise, cardio = it.cardioMinutes != null) }.first }
    }

    /**
     * Legt einen Plan aus einer Vorlage an (inaktiv, Quelle IMPORTED). Übungen werden nur über die
     * free-exercise-db-ID gesucht; fehlende werden ausgelassen und im Plan vermerkt.
     * Rückgabe: Programm-ID und die Namen der ausgelassenen Übungen.
     */
    suspend fun createFromTemplate(template: ProgramTemplate, includeDeload: Boolean, now: Instant): Pair<Long, List<String>> {
        val file = template.toProgramFile(includeDeload)
        return db.withTransaction {
            val (id, skipped) = insertFile(file, ProgramSource.IMPORTED, now) { e ->
                e.exercise.externalId?.let { exerciseDao.getByExternalId(it)?.id }
            }
            if (skipped.isNotEmpty()) {
                val program = dao.getFull(id)!!.program
                dao.updateProgram(program.copy(notes = program.notes + tr("\n• Nicht gefunden und ausgelassen: ", "\n• Not found and left out: ") + skipped.joinToString(", ")))
            }
            id to skipped
        }
    }

    /** Schreibt [file] in die Datenbank. [resolve] liefert die Übungs-ID oder null (Übung auslassen). */
    private suspend fun insertFile(
        file: ProgramFile,
        source: ProgramSource,
        now: Instant,
        resolve: suspend (PlannedExerciseFile) -> Long?,
    ): Pair<Long, List<String>> {
        val goal = ProgramGoal.entries.firstOrNull { it.name == file.goal } ?: ProgramGoal.HYPERTROPHY
        val programId = dao.insertProgram(
            ProgramEntity(name = file.name.trim(), goal = goal, source = source, notes = file.notes, createdAt = now),
        )
        val focus = file.focus.mapNotNull { n -> Muscle.entries.firstOrNull { it.name == n } }.distinct()
        if (focus.isNotEmpty()) dao.insertFocus(focus.map { ProgramFocusEntity(programId, it) })
        val cache = mutableMapOf<String, Long?>()
        val skipped = linkedSetOf<String>()
        file.weeks.forEachIndexed { wi, w ->
            val weekId = dao.insertWeek(ProgramWeekEntity(programId = programId, weekIndex = wi, isDeload = w.isDeload, notes = w.notes))
            w.days.forEachIndexed { di, d ->
                val dayId = dao.insertDay(ProgramDayEntity(weekId = weekId, dayIndex = di, name = d.name.trim()))
                var position = 0
                d.exercises.forEach { e ->
                    val key = e.exercise.externalId ?: ("name:" + e.exercise.name.lowercase())
                    val exerciseId = if (key in cache) cache[key] else resolve(e).also { cache[key] = it }
                    if (exerciseId == null) {
                        skipped += e.exercise.name
                        return@forEach
                    }
                    val peId = dao.insertPlannedExercise(
                        PlannedExerciseEntity(
                            dayId = dayId,
                            exerciseId = exerciseId,
                            position = position++,
                            supersetGroup = e.supersetGroup,
                            progressionRule = ProgressionRule.entries.firstOrNull { it.name == e.progressionRule } ?: ProgressionRule.DOUBLE_PROGRESSION,
                            restSeconds = e.restSeconds,
                            notes = e.notes,
                            cardioMinutes = e.cardioMinutes,
                        ),
                    )
                    dao.insertPlannedSets(
                        e.sets.mapIndexed { si, s ->
                            PlannedSetEntity(
                                plannedExerciseId = peId,
                                position = si,
                                setType = SetType.entries.firstOrNull { it.name == s.setType } ?: SetType.WORKING,
                                repsMin = s.repsMin,
                                repsMax = s.repsMax,
                                targetRir = s.targetRir,
                                targetWeightKg = s.targetWeightKg,
                                percentOf1Rm = s.percentOf1Rm,
                            )
                        },
                    )
                }
            }
        }
        return programId to skipped.toList()
    }

    private suspend fun resolveExercise(ref: ExerciseRef, cardio: Boolean): Long {
        ref.externalId?.let { exerciseDao.getByExternalId(it)?.let { e -> return e.id } }
        exerciseDao.findByName(ref.name.trim())?.let { return it.id }
        val equipment = Equipment.entries.firstOrNull { it.name == ref.equipment } ?: Equipment.OTHER
        val primary = ref.primary.mapNotNull { n -> Muscle.entries.firstOrNull { it.name == n } }.distinct()
        val secondary = ref.secondary.mapNotNull { n -> Muscle.entries.firstOrNull { it.name == n } }.distinct() - primary.toSet()
        return exerciseDao.insertWithMuscles(
            ExerciseEntity(
                name = ref.name.trim(), equipment = equipment, isCustom = true,
                // Griffvarianten und herstellerneutrale Maschinen finden über die Kennung ihr Gerät und ihre Animation.
                externalId = ref.externalId?.takeIf { VariantId.grip(it) != null || it.startsWith(de.gymtracker.data.machines.MachineCatalog.PATTERN_PREFIX) },
                category = if (cardio) ExerciseCategory.CARDIO else ExerciseCategory.STRENGTH,
            ),
            primary.map { ExerciseMuscleEntity(0, it, MuscleRole.PRIMARY) } + secondary.map { ExerciseMuscleEntity(0, it, MuscleRole.SECONDARY) },
        )
    }
}
