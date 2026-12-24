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
    override val historyPermission: String? = null,
    var fail: Exception? = null,
    var steps: List<Long> = listOf(1, 2, 3, 4, 5, 6, 7000),
) : HealthGateway {
    override fun availability() = availability
    override val permissions = setOf("W")
    override suspend fun grantedPermissions() = granted
    override suspend fun read(from: Instant, to: Instant): List<BodyMetricSample> = emptyList()
    override fun isDenied(e: Exception) = e is SecurityException
    var requestedDays = 0
    override suspend fun readDailySteps(days: Int): List<Long> { fail?.let { throw it }; requestedDays = days; return steps }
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

    private fun history(g: StepsGateway, goal: Int = 10_000) = runBlocking { StepsRepository(g) { goal }.loadHistory() }

    @Test fun history_withoutHistoryPermission_reads30DaysAndOffersUnlock() {
        val g = StepsGateway(historyPermission = "H")
        val h = history(g, goal = 8_000)!!
        assertEquals(30, g.requestedDays)
        assertEquals("H", h.unlockPermission)
        assertEquals(8_000, h.goal)
    }

    @Test fun history_withHistoryPermission_reads90Days() {
        val g = StepsGateway(historyPermission = "H", granted = setOf("W", "S", "H"))
        assertEquals(null, history(g)!!.unlockPermission)
        assertEquals(90, g.requestedDays)
    }

    @Test fun history_withoutStepsPermissionOrOnError_isNull() {
        assertEquals(null, history(StepsGateway(granted = setOf("W"))))
        assertEquals(null, history(StepsGateway(fail = SecurityException())))
        assertEquals(null, history(StepsGateway(steps = emptyList())))
    }

    @Test fun goalIsPassedToSummary() {
        val s = assertIs<StepsState.Data>(runBlocking { StepsRepository(StepsGateway()) { 5_000 }.load() })
        assertEquals(5_000, s.summary.goal)
    }
}
