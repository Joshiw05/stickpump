package de.gymtracker.ui.plans

import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.program.SetScheme
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.repo.ProgramRepository
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlansViewModelTest {
    private val viewModels = de.gymtracker.ui.OpenViewModels()
    private lateinit var db: GymDatabase
    private lateinit var repo: ProgramRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<android.content.Context>(), GymDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = ProgramRepository(db)
    }

    @After
    fun tearDown() {
        viewModels.close()
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun deletingADayKeepsTheWeekdaysOfTheOthers() = runTest {
        val id = repo.createProgram("P", ProgramGoal.STRENGTH, Clock.System.now())
        val week = repo.getFull(id)!!.weeks.single().week.id
        repo.addDay(week, "B"); repo.addDay(week, "C")
        val store = de.gymtracker.data.settings.WeekdayStore(ApplicationProvider.getApplicationContext<android.content.Context>())
        val vm = ProgramBuilderViewModel(SavedStateHandle(mapOf("id" to id)), repo, store).also(viewModels::add)
        val (tue, fri, sun) = listOf(kotlinx.datetime.DayOfWeek.TUESDAY, kotlinx.datetime.DayOfWeek.FRIDAY, kotlinx.datetime.DayOfWeek.SUNDAY)
        vm.setWeekdays(0, setOf(tue, fri)); vm.setWeekdays(2, setOf(sun))
        vm.deleteDay(repo.getFull(id)!!.weeks.single().days.sortedBy { it.day.dayIndex }[1].day).join()
        assertEquals(mapOf(0 to setOf(tue, fri), 1 to setOf(sun)), store.overrides(id))
    }

    @Test
    fun builderAddsPickedExerciseToPendingDayAndManagesWeeks() = runTest {
        val id = repo.createProgram("P", ProgramGoal.STRENGTH, Clock.System.now())
        val ex = db.exerciseDao().insert(ExerciseEntity(name = "Kreuzheben", equipment = Equipment.BARBELL, mechanic = Mechanic.COMPOUND))
        val vm = ProgramBuilderViewModel(SavedStateHandle(mapOf("id" to id)), repo, de.gymtracker.data.settings.WeekdayStore(ApplicationProvider.getApplicationContext<android.content.Context>())).also(viewModels::add)
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.program.collect {} }

        val dayId = vm.program.first { it != null }!!.weeks.single().days.single().day.id
        vm.addPicked(ex) // ohne vorbereiteten Tag: ignoriert
        vm.prepareAddExercise(dayId)
        vm.addPicked(ex)
        vm.addPicked(ex) // zweiter Aufruf ohne neuen Tag: ignoriert
        val withEx = vm.program.first { p -> p?.weeks?.single()?.days?.single()?.exercises?.isNotEmpty() == true }!!
        assertEquals(1, withEx.weeks.single().days.single().exercises.size)
        assertEquals(2, withEx.weeks.single().days.single().exercises.single().sets.size)

        vm.addWeek(copyLast = true)
        val two = vm.program.first { p -> p?.weeks?.size == 2 && p.weeks.all { w -> w.days.isNotEmpty() && w.days.all { it.exercises.isNotEmpty() } } }!!
        vm.selectedWeek.first { it == 1 } // wird erst nach dem DB-Update gesetzt
        assertEquals(1, vm.selectedWeek.value)
        assertEquals(1, two.weeks.first { it.week.weekIndex == 1 }.days.single().exercises.size)

        vm.toggleDeload()
        vm.program.first { p -> p?.weeks?.firstOrNull { it.week.weekIndex == 1 }?.week?.isDeload == true }

        vm.deleteWeek()
        vm.program.first { it?.weeks?.size == 1 }
        vm.selectedWeek.first { it == 0 }
        assertEquals(0, vm.selectedWeek.value)

        val pe = vm.program.value!!.weeks.single().days.single().exercises.single().plannedExercise.id
        vm.updateScheme(pe, SetScheme(2, 10, 12, 1, 60, ProgressionRule.NONE), null, "x")
        val upd = vm.program.first { p -> p?.weeks?.single()?.days?.single()?.exercises?.single()?.plannedExercise?.restSeconds == 60 }!!
        assertEquals(60, upd.weeks.single().days.single().exercises.single().plannedExercise.restSeconds)
        collector.cancel()
    }

    @Test
    fun importShowsPreviewFirstAndSavesOnlyAfterConfirm() = runTest {
        val src = repo.createProgram("Mein Plan", ProgramGoal.STRENGTH, Clock.System.now())
        val json = de.gymtracker.data.program.ProgramJson.toJson(repo.export(src))
        val vm = PlansViewModel(repo, de.gymtracker.data.settings.WeekdayStore(ApplicationProvider.getApplicationContext<android.content.Context>())).also(viewModels::add)
        val file = object : de.gymtracker.ui.common.PickedFile {
            override suspend fun readText() = json
            override suspend fun writeText(text: String) = error("nur lesen")
        }
        vm.import(file)
        assertEquals("Mein Plan", vm.incoming.value?.name)
        assertEquals(1, repo.observePrograms(false).first().size) // noch nichts gespeichert
        vm.confirmImport()
        repo.observePrograms(false).first { it.size == 2 } // Room speichert auf eigenem Thread
        assertEquals(null, vm.incoming.value)

        vm.import(object : de.gymtracker.ui.common.PickedFile {
            override suspend fun readText() = "kein json"
            override suspend fun writeText(text: String) = error("nur lesen")
        })
        assertEquals(null, vm.incoming.value)
        assertEquals(true, vm.message.value != null)
    }

    @Test
    fun planFileNameUsesStickpumpExtension() {
        assertEquals("PushPull.stickpump", PlanFiles.fileName("Push/Pull"))
        assertEquals("Plan.stickpump", PlanFiles.fileName("???"))
    }
}
