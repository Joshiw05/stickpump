package de.gymtracker.data.health

import de.gymtracker.core.health.BodyMetricSample
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.runBlocking
import kotlin.time.Instant

private class StepsGateway(
    var availability: HcAvailability = HcAvailability.AVAILABLE,
    var granted: Set<String> = setOf("W", "S"),
    override val stepsPermission: String? = "S",
    var fail: Exception? = null,
    var steps: List<Long> = listOf(1, 2, 3, 4, 5, 6, 7000),
) : HealthGateway {
    override fun availability() = availability
    override val permissions = setOf("W")
    override suspend fun grantedPermissions() = granted
    override suspend fun read(from: Instant, to: Instant): List<BodyMetricSample> = emptyList()
    override fun isDenied(e: Exception) = e is SecurityException
    override suspend fun readDailySteps(days: Int): List<Long> { fail?.let { throw it }; return steps }
}

class StepsRepositoryTest {
    private fun load(g: StepsGateway) = runBlocking { StepsRepository(g).load() }

    @Test fun granted_showsData() {
        val s = assertIs<StepsState.Data>(load(StepsGateway()))
        assertEquals(7000, s.summary.today)
    }

    @Test fun missingStepsPermission_asksOnlyIfServiceIsConnected() {
        assertEquals(StepsState.NeedsPermission, load(StepsGateway(granted = setOf("W"))))
        assertEquals(StepsState.Hidden, load(StepsGateway(granted = emptySet())))
    }

    @Test fun unavailableOrUnsupported_isHidden() {
        assertEquals(StepsState.Hidden, load(StepsGateway(availability = HcAvailability.UNAVAILABLE)))
        assertEquals(StepsState.Hidden, load(StepsGateway(stepsPermission = null)))
    }

    @Test fun revokedDuringRead_asksAgain_otherErrorsHide() {
        assertEquals(StepsState.NeedsPermission, load(StepsGateway(fail = SecurityException())))
        assertEquals(StepsState.Hidden, load(StepsGateway(fail = IllegalStateException())))
    }
}
