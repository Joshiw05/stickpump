package de.gymtracker.data.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.stats.VolumeLandmarks
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SettingsStoreTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun defaultsAreSensible() {
        val s = SettingsStore(ctx).current
        assertEquals(WeightUnit.KG, s.unit)
        assertEquals(120, s.restSeconds)
        assertEquals(60, s.warmupRestSeconds)
        assertEquals(0.5, s.secondaryWeight)
        assertTrue(s.landmarkOverrides.isEmpty())
        assertEquals(VolumeLandmarks.defaults(Muscle.CHEST), s.landmarks(Muscle.CHEST))
    }

    @Test
    fun valuesSurviveANewInstance() {
        SettingsStore(ctx).apply {
            setUnit(WeightUnit.LB)
            setRestSeconds(150)
            setWarmupRestSeconds(45)
            setSecondaryWeight(0.25)
            setLandmarks(Muscle.BICEPS, VolumeLandmarks(2.0, 6.0, 12.0, 20.0))
        }
        val s = SettingsStore(ctx).current
        assertEquals(WeightUnit.LB, s.unit)
        assertEquals(150, s.restSeconds)
        assertEquals(45, s.warmupRestSeconds)
        assertEquals(0.25, s.secondaryWeight)
        assertEquals(VolumeLandmarks(2.0, 6.0, 12.0, 20.0), s.landmarks(Muscle.BICEPS))
    }

    @Test
    fun valuesAreClamped() {
        val store = SettingsStore(ctx)
        store.setRestSeconds(5)
        assertEquals(15, store.current.restSeconds)
        store.setRestSeconds(100_000)
        assertEquals(900, store.current.restSeconds)
        store.setSecondaryWeight(-1.0)
        assertEquals(0.0, store.current.secondaryWeight)
        store.setSecondaryWeight(3.0)
        assertEquals(1.0, store.current.secondaryWeight)
    }

    @Test
    fun settingDefaultLandmarksRemovesTheOverride() {
        val store = SettingsStore(ctx)
        store.setLandmarks(Muscle.CHEST, VolumeLandmarks(1.0, 2.0, 3.0, 4.0))
        assertEquals(1, store.current.landmarkOverrides.size)
        store.setLandmarks(Muscle.CHEST, VolumeLandmarks.defaults(Muscle.CHEST))
        assertTrue(store.current.landmarkOverrides.isEmpty())
        assertEquals("", ctx.getSharedPreferences(SettingsStore.PREFS, Context.MODE_PRIVATE).getString("landmarks", null))
    }

    @Test
    fun brokenStoredValuesFallBack() {
        ctx.getSharedPreferences(SettingsStore.PREFS, Context.MODE_PRIVATE).edit()
            .putString("unit", "STONE").putInt("restSeconds", -5).putString("landmarks", "müll;;CHEST=a,b").commit()
        val s = SettingsStore(ctx).current
        assertEquals(WeightUnit.KG, s.unit)
        assertEquals(15, s.restSeconds)
        assertTrue(s.landmarkOverrides.isEmpty())
    }

    @Test
    fun changesAreEmittedAsFlow() {
        val store = SettingsStore(ctx)
        store.setUnit(WeightUnit.LB)
        assertEquals(WeightUnit.LB, store.settings.value.unit)
    }
}
