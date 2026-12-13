package com.gskumar.personalledger.notifications

import com.gskumar.personalledger.data.Account
import com.gskumar.personalledger.data.LedgerFormat
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs

data class DigestSummary(
    val title: String,
    val summaryLine: String,
    val lines: List<String>,
    val overdueCount: Int,
    val dueSoonCount: Int,
    val singleAccount: Account?
)

object ReminderDigest {

    fun buildDigest(
        accounts: List<Account>,
        currency: String,
        reminderDays: Int,
        overdueOnly: Boolean,
        today: LocalDate = LocalDate.now()
    ): DigestSummary? {
        val matching = accounts
            .filter { acc ->
                if (acc.settled() || acc.due() == null) return@filter false
                val days = acc.daysUntil(today)
                if (overdueOnly) days < 0 else days <= reminderDays
            }
            .sortedBy { it.due() }

        if (matching.isEmpty()) return null

        val overdueCount = matching.count { it.daysUntil(today) < 0 }
        val dueSoonCount = matching.size - overdueCount

        val title = when {
            overdueCount > 0 && dueSoonCount > 0 ->
                "$overdueCount overdue, $dueSoonCount due soon"
            overdueCount > 0 ->
                "$overdueCount overdue ${if (overdueCount == 1) "account" else "accounts"}"
            else ->
                "$dueSoonCount due soon"
        }

        val lines = matching.take(5).map { acc ->
            val rem = LedgerFormat.formatMinor(acc.remainingMinor(), currency, signedPrefix = true)
            val days = acc.daysUntil(today)
            val status = when {
                days < 0 -> "${abs(days)}d overdue"
                days == 0 -> "due today"
                else -> "in ${days}d"
            }
            "${acc.name} · $rem · $status"
        }.let { top ->
            if (matching.size > 5) top + "+ ${matching.size - 5} more" else top
        }

        val summaryLine = lines.first()

        return DigestSummary(
            title = title,
            summaryLine = summaryLine,
            lines = lines,
            overdueCount = overdueCount,
            dueSoonCount = dueSoonCount,
            singleAccount = matching.singleOrNull()
        )
    }

    fun computeInitialDelayMillis(
        targetHour: Int,
        now: LocalDateTime = LocalDateTime.now()
    ): Long {
        val clampedHour = targetHour.coerceIn(0, 23)
        var nextRun = now.toLocalDate().atTime(clampedHour, 0)
        if (!nextRun.isAfter(now)) {
            nextRun = nextRun.plusDays(1)
        }
        return Duration.between(now, nextRun).toMillis().coerceAtLeast(0L)
    }
}
