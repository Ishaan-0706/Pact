package com.socialscreentime

import com.socialscreentime.data.InMemoryUsageLedgerStore
import com.socialscreentime.data.LocalUsageLedger
import com.socialscreentime.model.UsageEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class LocalUsageLedgerTest {

    private val groupId = "11111111-1111-4111-8111-111111111111"

    @Test
    fun recordUsage_generatesUniqueUuidAndEnforcesTargetApp() {
        val store = InMemoryUsageLedgerStore(initialRemainingSeconds = 120)
        val ledger = LocalUsageLedger(store, groupId)

        val e1 = ledger.recordUsage("2026-12-04T10:00:00Z", 30)
        val e2 = ledger.recordUsage("2026-12-04T10:00:30Z", 30)

        assertNotEquals(e1.eventId, e2.eventId)
        UUID.fromString(e1.eventId) // validates UUID format
        assertEquals(UsageEvent.TARGET_APP_PACKAGE, e1.appId)
        assertEquals(groupId, e1.groupId)
        assertEquals(2, ledger.pendingEvents().size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun recordUsage_rejectsZeroDuration() {
        val ledger = LocalUsageLedger(InMemoryUsageLedgerStore(120), groupId)
        ledger.recordUsage("2026-12-04T10:00:00Z", 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun recordUsage_rejectsDurationAbove300Seconds() {
        val ledger = LocalUsageLedger(InMemoryUsageLedgerStore(120), groupId)
        ledger.recordUsage("2026-12-04T10:00:00Z", 301)
    }

    @Test
    fun optimisticRemainingSeconds_decrementsAndClampsAtZero() {
        val store = InMemoryUsageLedgerStore(initialRemainingSeconds = 50)
        val ledger = LocalUsageLedger(store, groupId)

        assertEquals(50, ledger.optimisticRemainingSeconds())
        assertFalse(ledger.isOptimisticallyExhausted())

        ledger.recordUsage("2026-12-04T10:00:00Z", 30, isOfflineReconciliation = true)
        assertEquals(20, ledger.optimisticRemainingSeconds())
        assertFalse(ledger.isOptimisticallyExhausted())

        ledger.recordUsage("2026-12-04T10:00:30Z", 30, isOfflineReconciliation = true)
        assertEquals(0, ledger.optimisticRemainingSeconds())
        assertTrue(ledger.isOptimisticallyExhausted())
    }

    @Test
    fun applyServerSyncResult_clearsAcceptedDuplicateAndRejectedEventsAndUpdatesRemaining() {
        val store = InMemoryUsageLedgerStore(initialRemainingSeconds = 120)
        val ledger = LocalUsageLedger(store, groupId)

        val e1 = ledger.recordUsage("2026-12-04T10:00:00Z", 30)
        val e2 = ledger.recordUsage("2026-12-04T10:00:30Z", 30)
        val e3 = ledger.recordUsage("2026-12-04T10:01:00Z", 15)
        val e4 = ledger.recordUsage("2026-12-04T10:01:30Z", 20)

        ledger.applyServerSyncResult(
            acceptedEventIds = listOf(e1.eventId),
            duplicateEventIds = listOf(e2.eventId),
            authoritativeRemainingSeconds = 60,
            rejectedEventIds = listOf(e4.eventId)
        )

        val remainingPending = ledger.pendingEvents()
        assertEquals(1, remainingPending.size)
        assertEquals(e3.eventId, remainingPending.first().eventId)
        assertEquals(45, ledger.optimisticRemainingSeconds())
    }
}
