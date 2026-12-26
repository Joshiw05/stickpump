package de.gymtracker.data.health

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.health.BodyMetricSample
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.stats.ProfileStore
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakeGateway(
    var availability: HcAvailability = HcAvailability.AVAILABLE,
    var granted: Set<String> = setOf("W", "F"),
    var data: List<BodyMetricSample> = emptyList(),
) : HealthGateway {
    override fun isDenied(e: Exception) = e is SecurityException
    var lastRange: Pair<Instant, Instant>? = null
    override var historyPermission: String? = null
    var fail: Exception? = null
    override fun availability() = availability
    override val permissions = setOf("W", "F")
    override suspend fun grantedPermissions() = granted
    override suspend fun read(from: Instant, to: Instant): List<BodyMetricSample> {
        fail?.let { throw it }
        lastRange = from to to
        return data.filter { it.timestampMs >= from.toEpochMilliseconds() && it.timestampMs < to.toEpochMilliseconds() }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class HealthSyncRepositoryTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: GymDatabase
    private lateinit var gateway: FakeGateway
    private lateinit var settings: HealthSettings
    private lateinit var profile: ProfileStore
    private lateinit var repo: HealthSyncRepository
    private val now = Instant.parse("2026-12-19T12:00:00Z")
    private val day = 24L * 3600 * 1000

    @Before
    fun setUp() {
        ctx.getSharedPreferences("health", Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("profile", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        gateway = FakeGateway()
        settings = HealthSettings(ctx)
        profile = ProfileStore(ctx)
        repo = HealthSyncRepository(gateway, db.bodyMetricDao(), settings, profile)
    }

    @After
    fun tearDown() = db.close()

    private fun ms(daysAgo: Long) = now.toEpochMilliseconds() - daysAgo * day

    @Test
    fun importsDedupesAndAdoptsNewestWeight() = runBlocking {
        gateway.data = listOf(
            BodyMetricSample("w:1", ms(3), weightKg = 82.0),
            BodyMetricSample("w:2", ms(1), weightKg = 81.0),
            BodyMetricSample("bf:1", ms(1), bodyFatPercent = 17.5),
            BodyMetricSample("w:3", ms(2), weightKg = 900.0), // unplausibel -> verworfen
        )
        val r = assertIs<SyncResult.Success>(repo.sync(now))
        assertEquals(3, r.imported)
        assertTrue(r.adoptedWeight)
        assertEquals(81.0, profile.bodyWeightKg, 0.001)
        assertTrue(profile.weightFromHealth)
        assertEquals(now.toEpochMilliseconds(), settings.lastSyncMs.value)

        // zweiter Lauf mit überlappender Menge erzeugt keine Duplikate
        repo.sync(now.plus(3600.seconds))
        assertEquals(3, db.bodyMetricDao().count())
    }

    @Test
    fun storesBodyCompositionFieldsAndLeavesWeightAdoptionAlone() = runBlocking {
        gateway.data = listOf(
            BodyMetricSample("w:1", ms(1), weightKg = 100.0),
            BodyMetricSample("lm:1", ms(1), leanMassKg = 77.2),
            BodyMetricSample("bm:1", ms(1), boneMassKg = 3.8),
            BodyMetricSample("ww:1", ms(1), bodyWaterKg = 55.7),
            BodyMetricSample("bmr:1", ms(1), bmrKcal = 2094.0),
        )
        assertEquals(5, assertIs<SyncResult.Success>(repo.sync(now)).imported)
        val rows = db.bodyMetricDao().observeAll().first()
        assertEquals(77.2, rows.single { it.externalId == "lm:1" }.leanMassKg)
        assertEquals(3.8, rows.single { it.externalId == "bm:1" }.boneMassKg)
        assertEquals(55.7, rows.single { it.externalId == "ww:1" }.bodyWaterKg)
        assertEquals(2094.0, rows.single { it.externalId == "bmr:1" }.bmrKcal)
        assertEquals(100.0, profile.bodyWeightKg, 0.001)
    }

    @Test
    fun missingPermissionsIsEmptyOnceEverythingIsGranted() = runBlocking {
        assertTrue(repo.missingPermissions().isEmpty())
        gateway.granted = setOf("W")
        assertEquals(setOf("F"), repo.missingPermissions())
    }

    @Test
    fun missingPermissionsFallsBackToEmptyWhenTheServiceFails() = runBlocking {
        val broken = object : HealthGateway by gateway {
            override suspend fun grantedPermissions(): Set<String> = throw IllegalStateException("boom")
        }
        assertTrue(HealthSyncRepository(broken, db.bodyMetricDao(), settings, profile).missingPermissions().isEmpty())
    }

    @Test
    fun firstSyncReadsOneYearThenIncremental() = runBlocking {
        repo.sync(now)
        assertEquals(now.toEpochMilliseconds() - 365 * day, gateway.lastRange!!.first.toEpochMilliseconds())
        val later = now.plus((10 * 24 * 3600).seconds)
        repo.sync(later)
        assertEquals(now.toEpochMilliseconds() - 2 * day, gateway.lastRange!!.first.toEpochMilliseconds())
    }

    @Test
    fun newerManualWeightIsNotOverwritten() = runBlocking {
        gateway.data = listOf(BodyMetricSample("w:1", ms(5), weightKg = 90.0))
        profile.bodyWeightKg = 75.0 // manuell, Zeitpunkt = jetzt (Systemzeit), neuer als die Messung von vor 5 Tagen
        val r = assertIs<SyncResult.Success>(repo.sync(now))
        assertFalse(r.adoptedWeight)
        assertEquals(75.0, profile.bodyWeightKg, 0.001)
        assertFalse(profile.weightFromHealth)
    }

    @Test
    fun adoptionCanBeSwitchedOff() = runBlocking {
        settings.setAdoptWeight(false)
        gateway.data = listOf(BodyMetricSample("w:1", ms(1), weightKg = 90.0))
        val r = assertIs<SyncResult.Success>(repo.sync(now))
        assertFalse(r.adoptedWeight)
        assertEquals(1, db.bodyMetricDao().count()) // Werte werden trotzdem gespeichert
        assertEquals(ProfileStore.DEFAULT_WEIGHT, profile.bodyWeightKg, 0.001)
    }

    @Test
    fun unavailableAndNoPermissionAndFailureAreReported() = runBlocking {
        gateway.availability = HcAvailability.UPDATE_REQUIRED
        assertEquals(SyncResult.NotAvailable(HcAvailability.UPDATE_REQUIRED), repo.sync(now))
        gateway.availability = HcAvailability.AVAILABLE
        gateway.granted = emptySet()
        assertEquals(SyncResult.NoPermission, repo.sync(now))
        assertNull(repo.syncIfPermitted(now))
        gateway.granted = setOf("W")
        gateway.fail = IllegalStateException("kaputt")
        val f = assertIs<SyncResult.Failed>(repo.sync(now))
        assertTrue(f.message.contains("kaputt"))
        assertNull(settings.lastSyncMs.value, "Bei Fehler darf der Sync-Zeitpunkt nicht vorrücken")
        gateway.fail = SecurityException("entzogen")
        assertEquals(SyncResult.NoPermission, repo.sync(now))
        assertFalse(repo.syncing.value)
    }

    @Test
    fun clearImportedKeepsManualAndResetsSync() = runBlocking {
        gateway.data = listOf(BodyMetricSample("w:1", ms(1), weightKg = 80.0))
        repo.sync(now)
        db.bodyMetricDao().upsertAll(
            listOf(de.gymtracker.data.db.entity.BodyMetricEntity(timestampMs = 5, weightKg = 70.0, source = de.gymtracker.data.db.entity.MetricSource.MANUAL)),
        )
        repo.clearImported()
        assertEquals(1, db.bodyMetricDao().count())
        assertNull(settings.lastSyncMs.value)
    }

    @Test
    fun historyPermissionReadsFullHistoryOnceThenIncremental() = kotlinx.coroutines.test.runTest {
        gateway.historyPermission = "H"
        gateway.granted = setOf("W", "F")
        assertTrue(repo.historyMissing())
        assertEquals(setOf("W", "F", "H"), repo.requiredPermissions)
        // Erster Sync mit erteilter Verlaufs-Freigabe: weit mehr als 365 Tage zurück.
        settings.setLastSync(now.toEpochMilliseconds() - 3 * day)
        gateway.granted = setOf("W", "F", "H")
        assertFalse(repo.historyMissing())
        repo.sync(now)
        val first = gateway.lastRange!!.first
        assertTrue(now.toEpochMilliseconds() - first.toEpochMilliseconds() > 3650 * day)
        // Danach wieder inkrementell.
        repo.sync(now.plus(3600.seconds))
        assertTrue(now.toEpochMilliseconds() - gateway.lastRange!!.first.toEpochMilliseconds() < 5 * day)
    }
}
