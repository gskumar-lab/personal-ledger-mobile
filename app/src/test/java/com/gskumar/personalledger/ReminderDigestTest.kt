package com.gskumar.personalledger

import com.gskumar.personalledger.data.Account
import com.gskumar.personalledger.data.Entry
import com.gskumar.personalledger.data.EntryType
import com.gskumar.personalledger.notifications.ReminderDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ReminderDigestTest {

    private val today = LocalDate.of(2026, 12, 13)

    private fun account(id: String, name: String, due: String, amountMinor: Long = 50000L): Account =
        Account(
            id = id,
            name = name,
            dueDate = due,
            entries = listOf(Entry("e-$id", "2026-12-01", EntryType.GAVE, amountMinor))
        )

    @Test
    fun buildDigest_returnsNullWhenNothingDueOrSettled() {
        val settled = Account(
            id = "s1",
            name = "Settled",
            dueDate = "2026-12-10",
            entries = listOf(
                Entry("e1", "2026-12-01", EntryType.GAVE, 10000L),
                Entry("e2", "2026-12-02", EntryType.GOT, 10000L)
            )
        )
        val farFuture = account("f1", "Future", "2026-12-30")
        assertNull(ReminderDigest.buildDigest(listOf(settled, farFuture), "₹", 7, overdueOnly = false, today = today))
    }

    @Test
    fun buildDigest_respectsOverdueOnlyAndSingleAccount() {
        val overdue = account("1", "Priya", "2026-12-10")
        val dueSoon = account("2", "Aarav", "2026-12-15")

        val both = ReminderDigest.buildDigest(listOf(overdue, dueSoon), "₹", 7, overdueOnly = false, today = today)
        assertNotNull(both)
        assertEquals(1, both!!.overdueCount)
        assertEquals(1, both.dueSoonCount)
        assertEquals("1 overdue, 1 due soon", both.title)
        assertNull(both.singleAccount)

        val onlyOverdue = ReminderDigest.buildDigest(listOf(overdue, dueSoon), "₹", 7, overdueOnly = true, today = today)
        assertNotNull(onlyOverdue)
        assertEquals(1, onlyOverdue!!.overdueCount)
        assertEquals(0, onlyOverdue.dueSoonCount)
        assertEquals("1 overdue account", onlyOverdue.title)
        assertEquals("1", onlyOverdue.singleAccount?.id)
        assertTrue(onlyOverdue.lines.first().contains("3d overdue"))
    }

    @Test
    fun buildDigest_capsAtFiveLinesWithOverflowCount() {
        val accounts = (1..7).map { i ->
            account("$i", "Person $i", "2026-12-${10 + i}")
        }
        val digest = ReminderDigest.buildDigest(accounts, "₹", 7, overdueOnly = false, today = today)
        assertNotNull(digest)
        assertEquals(6, digest!!.lines.size)
        assertEquals("+ 2 more", digest.lines.last())
    }

    @Test
    fun computeInitialDelayMillis_schedulesTodayOrTomorrow() {
        val morning = LocalDateTime.of(2026, 12, 13, 7, 30)
        val delaySameDay = ReminderDigest.computeInitialDelayMillis(9, morning)
        assertEquals(90 * 60 * 1000L, delaySameDay)

        val afternoon = LocalDateTime.of(2026, 12, 13, 16, 0)
        val delayNextDay = ReminderDigest.computeInitialDelayMillis(9, afternoon)
        assertEquals(17 * 60 * 60 * 1000L, delayNextDay)
    }
}
