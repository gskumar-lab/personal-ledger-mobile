package com.gskumar.personalledger.data

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

const val LEDGER_SCHEMA_VERSION = 2

enum class EntryType(val wireValue: String) {
    GAVE("gave"),
    GOT("got");

    companion object {
        fun fromWire(value: String): EntryType? =
            entries.firstOrNull { it.wireValue == value.trim() }
    }
}

enum class FilterMode(val wireValue: String) {
    ALL("all"),
    RECEIVE("receive"),
    GIVE("give"),
    PAID("paid"),
    PENDING("pending"),
    OVERDUE("overdue"),
    DUE_SOON("due_soon");

    companion object {
        fun normalise(value: String?): FilterMode =
            entries.firstOrNull { it.wireValue == value } ?: ALL
    }
}

enum class SortMode(val wireValue: String) {
    DUE("due"),
    REMAINING("remaining"),
    NAME("name"),
    NEWEST("newest");

    companion object {
        fun normalise(value: String?): SortMode =
            entries.firstOrNull { it.wireValue == value } ?: DUE
    }
}

enum class DaybookRange(val wireValue: String) {
    ALL("all"),
    TODAY("today"),
    DAYS_7("7d"),
    DAYS_30("30d"),
    MONTH("month")
}

data class Entry(
    val id: String,
    val date: String,
    val type: EntryType,
    val amountMinor: Long,
    val desc: String = "",
    val updatedAt: String = ""
) {
    fun signedDeltaMinor(): Long =
        if (type == EntryType.GAVE) amountMinor else -amountMinor

    fun contentEquals(other: Entry): Boolean =
        id == other.id &&
            date == other.date &&
            type == other.type &&
            amountMinor == other.amountMinor &&
            desc == other.desc
}

data class EntryWithRunning(
    val entry: Entry,
    val runningBalanceMinor: Long
)

data class Account(
    val id: String,
    val name: String,
    val phone: String = "",
    val dueDate: String = "",
    val info: String = "",
    val tags: List<String> = emptyList(),
    val createdAt: String = "",
    val updatedAt: String = "",
    val entries: List<Entry> = emptyList()
) {
    fun totalGaveMinor(): Long =
        entries.sumOf { if (it.type == EntryType.GAVE) it.amountMinor else 0L }

    fun totalGotMinor(): Long =
        entries.sumOf { if (it.type == EntryType.GOT) it.amountMinor else 0L }

    fun remainingMinor(): Long = totalGaveMinor() - totalGotMinor()

    fun settled(): Boolean = remainingMinor() == 0L

    fun status(): String = if (settled()) "paid" else "pending"

    fun due(): LocalDate? = LedgerFormat.parseDate(dueDate)

    fun daysUntil(today: LocalDate = LocalDate.now()): Int {
        val d = due() ?: return Int.MAX_VALUE
        return ChronoUnit.DAYS.between(today, d).toInt()
    }

    fun isOverdue(today: LocalDate = LocalDate.now()): Boolean {
        if (settled()) return false
        val days = daysUntil(today)
        return days != Int.MAX_VALUE && days < 0
    }

    fun isDueSoon(today: LocalDate = LocalDate.now(), reminderDays: Int = 7): Boolean {
        if (settled()) return false
        val days = daysUntil(today)
        return days != Int.MAX_VALUE && days in 0..reminderDays
    }

    fun effectivePhone(): String {
        val explicit = LedgerFormat.normalisePhone(phone)
        if (explicit.isNotEmpty()) return explicit
        val match = PHONE_FALLBACK_REGEX.find(info) ?: return ""
        return match.value.replace("+", "")
    }

    fun entriesWithRunning(): List<EntryWithRunning> {
        var running = 0L
        return entries.map { entry ->
            running += entry.signedDeltaMinor()
            EntryWithRunning(entry, running)
        }
    }

    fun metadataEquals(other: Account): Boolean =
        name == other.name &&
            phone == other.phone &&
            dueDate == other.dueDate &&
            info == other.info &&
            tags == other.tags

    companion object {
        private val PHONE_FALLBACK_REGEX = Regex("\\+?[0-9]{10,12}")
    }
}

object LedgerFormat {
    private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun newUuid(): String = UUID.randomUUID().toString()

    fun nowIsoUtc(): String = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()

    fun todayString(today: LocalDate = LocalDate.now()): String = today.format(DATE_FORMATTER)

    fun parseDate(text: String): LocalDate? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return runCatching { LocalDate.parse(trimmed, DATE_FORMATTER) }.getOrNull()
    }

    fun minorToDouble(minor: Long): Double = minor.toDouble() / 100.0

    fun doubleToMinor(value: Double): Long {
        if (!value.isFinite()) return 0L
        return (value * 100.0).roundToLong()
    }

    fun minorToPlainText(minor: Long): String {
        val absMinor = abs(minor)
        val sign = if (minor < 0) "-" else ""
        return if (absMinor % 100L == 0L) {
            sign + (absMinor / 100L).toString()
        } else {
            sign + String.format(Locale.US, "%.2f", absMinor.toDouble() / 100.0)
        }
    }

    fun formatMinor(
        minor: Long,
        currency: String,
        signedPrefix: Boolean = false,
        locale: Locale = Locale.getDefault()
    ): String {
        val absMinor = abs(minor)
        val decimals = if (absMinor % 100L == 0L) 0 else 2
        val nf = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
            isGroupingUsed = true
        }
        val formatted = currency + nf.format(minorToDouble(absMinor))
        return when {
            minor < 0L -> "−$formatted"
            signedPrefix && minor > 0L -> "+$formatted"
            else -> formatted
        }
    }

    fun parseAmountText(text: String): Long? {
        val cleaned = text.trim().replace(Regex("[^0-9.\\-]"), "")
        if (cleaned.isEmpty() || cleaned == "-" || cleaned == ".") return null
        val parsed = cleaned.toDoubleOrNull() ?: return null
        if (!parsed.isFinite() || abs(parsed) > 1e12) return null
        return doubleToMinor(parsed)
    }

    fun normalisePhone(text: String): String =
        text.filter { it.isDigit() }

    fun normaliseTags(tags: List<String>): List<String> {
        val out = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (raw in tags) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val lower = trimmed.lowercase(Locale.ROOT)
            if (seen.add(lower)) {
                out.add(trimmed)
            }
        }
        return out
    }

    fun parseTagsText(text: String): List<String> =
        normaliseTags(text.split(',').filter { it.isNotBlank() })

    fun csvField(value: String): String =
        "\"" + value.replace("\"", "\"\"") + "\""

    fun csvNumber(value: Double): String {
        val bd = java.math.BigDecimal.valueOf(value).stripTrailingZeros()
        return bd.toPlainString()
    }
}
