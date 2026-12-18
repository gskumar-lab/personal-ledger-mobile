package com.gskumar.personalledger.data

import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

enum class NoticeKind {
    INFO,
    SUCCESS,
    ERROR
}

data class LedgerNotice(
    val text: String,
    val kind: NoticeKind = NoticeKind.INFO
)

data class DaybookRow(
    val accountId: String,
    val accountName: String,
    val tags: List<String>,
    val accountRemainingMinor: Long,
    val accountSettled: Boolean,
    val entry: Entry,
    val runningBalanceMinor: Long,
    val dateLabel: String
)

data class DaybookResult(
    val entries: List<DaybookRow>,
    val totalGaveMinor: Long,
    val totalGotMinor: Long,
    val netMinor: Long
)

data class LedgerTotals(
    val toReceiveMinor: Long = 0L,
    val toPayMinor: Long = 0L,
    val pendingCount: Int = 0,
    val receiveCount: Int = 0,
    val giveCount: Int = 0,
    val paidCount: Int = 0,
    val overdueCount: Int = 0,
    val dueSoonCount: Int = 0,
    val availableTags: List<String> = emptyList()
) {
    val netBalanceMinor: Long get() = toReceiveMinor - toPayMinor
}

data class HistoryPreview(
    val isRedo: Boolean,
    val whatItDoes: String,
    val whoItAffects: String,
    val changes: List<String>,
    val resultLines: List<String>
)

class LedgerEngine(
    val dataDirectory: File,
    private val todayProvider: () -> LocalDate = { LocalDate.now() }
) {
    val dataFile: File = File(dataDirectory, "data.json")

    private var allAccounts: List<Account> = emptyList()
    private val undoStack = ArrayDeque<List<Account>>()
    private val redoStack = ArrayDeque<List<Account>>()

    var dataError: String? = null
        private set

    var currency: String = "₹"
        private set

    var reminderDays: Int = 7
        private set

    var filterMode: FilterMode = FilterMode.ALL
        private set

    var tagFilter: String = ""
        private set

    var sortMode: SortMode = SortMode.DUE
        private set

    var searchQuery: String = ""
        private set

    var selectedId: String = ""
        private set

    var lastNotice: LedgerNotice? = null
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun configure(currency: String, reminderDays: Int, sortMode: SortMode) {
        val cleaned = currency.trim().take(4)
        if (cleaned.isNotEmpty()) this.currency = cleaned
        this.reminderDays = reminderDays.coerceIn(1, 90)
        this.sortMode = sortMode
    }

    fun setCurrency(symbol: String) {
        val cleaned = symbol.trim().take(4)
        if (cleaned.isNotEmpty()) this.currency = cleaned
    }

    fun setReminderDays(days: Int) {
        this.reminderDays = days.coerceIn(1, 90)
    }

    fun setFilterMode(mode: FilterMode) {
        this.filterMode = mode
        ensureSelection()
    }

    fun setTagFilter(tag: String) {
        this.tagFilter = tag.trim()
        ensureSelection()
    }

    fun setSortMode(mode: SortMode) {
        this.sortMode = mode
        ensureSelection()
    }

    fun setSearchQuery(query: String) {
        this.searchQuery = query
        ensureSelection()
    }

    fun select(id: String) {
        this.selectedId = id
    }

    fun load(): Result<Unit> {
        if (!dataDirectory.exists() && !dataDirectory.mkdirs()) {
            val msg = "Could not create ${dataDirectory.absolutePath}."
            dataError = msg
            lastNotice = LedgerNotice(msg, NoticeKind.ERROR)
            return Result.failure(IllegalStateException(msg))
        }

        if (!dataFile.exists()) {
            allAccounts = emptyList()
            val writeRes = writeDocument(allAccounts)
            if (writeRes.isFailure) return writeRes
        }

        val raw = runCatching { dataFile.readText(StandardCharsets.UTF_8) }.getOrElse { err ->
            val msg = "Could not read ${dataFile.name}: ${err.message}"
            dataError = msg
            lastNotice = LedgerNotice(msg, NoticeKind.ERROR)
            return Result.failure(err)
        }

        val parsed = LedgerJson.parseDocument(raw)
        if (parsed.isFailure) {
            val msg = parsed.exceptionOrNull()?.message ?: "Data file is not valid JSON."
            dataError = msg
            lastNotice = LedgerNotice(msg, NoticeKind.ERROR)
            return Result.failure(parsed.exceptionOrNull()!!)
        }

        allAccounts = parsed.getOrThrow()
        dataError = null
        validateTagFilter()
        ensureSelection()
        return Result.success(Unit)
    }

    private fun writeDocument(accounts: List<Account>): Result<Unit> = runCatching {
        if (!dataDirectory.exists()) dataDirectory.mkdirs()
        val json = LedgerJson.serializeDocument(accounts)
        val tmp = File(dataDirectory, "data.json.tmp")
        tmp.writeText(json, StandardCharsets.UTF_8)
        if (!tmp.renameTo(dataFile)) {
            dataFile.writeText(json, StandardCharsets.UTF_8)
            tmp.delete()
        }
    }.onFailure { err ->
        val msg = "Could not save ${dataFile.name}: ${err.message}"
        lastNotice = LedgerNotice(msg, NoticeKind.ERROR)
    }

    fun accountsSnapshot(): List<Account> = allAccounts

    fun selectedAccount(): Account? = allAccounts.firstOrNull { it.id == selectedId }

    fun accountById(id: String): Account? = allAccounts.firstOrNull { it.id == id }

    fun totals(): LedgerTotals {
        val today = todayProvider()
        var toReceive = 0L
        var toPay = 0L
        var pending = 0
        var receive = 0
        var give = 0
        var paid = 0
        var overdue = 0
        var dueSoon = 0
        val tags = mutableListOf<String>()

        for (account in allAccounts) {
            tags.addAll(account.tags)
            val rem = account.remainingMinor()
            if (rem == 0L) {
                paid++
                continue
            }
            pending++
            if (rem > 0L) {
                toReceive += rem
                receive++
            } else {
                toPay += -rem
                give++
            }
            val days = account.daysUntil(today)
            if (days == Int.MAX_VALUE) continue
            if (days < 0) overdue++
            else if (days <= reminderDays) dueSoon++
        }

        val normalisedTags = LedgerFormat.normaliseTags(tags)
            .sortedWith(String.CASE_INSENSITIVE_ORDER)

        return LedgerTotals(
            toReceiveMinor = toReceive,
            toPayMinor = toPay,
            pendingCount = pending,
            receiveCount = receive,
            giveCount = give,
            paidCount = paid,
            overdueCount = overdue,
            dueSoonCount = dueSoon,
            availableTags = normalisedTags
        )
    }

    fun filteredAccounts(): List<Account> {
        val today = todayProvider()
        val search = searchQuery.trim().lowercase(Locale.ROOT)
        val tagNeedle = tagFilter.trim().lowercase(Locale.ROOT)

        val filtered = allAccounts.filter { account ->
            val rem = account.remainingMinor()
            val settled = rem == 0L
            val days = account.daysUntil(today)

            val matchesFilter = when (filterMode) {
                FilterMode.ALL -> true
                FilterMode.PENDING -> !settled
                FilterMode.RECEIVE -> !settled && rem > 0L
                FilterMode.GIVE -> !settled && rem < 0L
                FilterMode.PAID -> settled
                FilterMode.OVERDUE -> !settled && days != Int.MAX_VALUE && days < 0
                FilterMode.DUE_SOON -> !settled && days != Int.MAX_VALUE && days in 0..reminderDays
            }
            if (!matchesFilter) return@filter false

            if (tagNeedle.isNotEmpty()) {
                val hasTag = account.tags.any { it.lowercase(Locale.ROOT) == tagNeedle }
                if (!hasTag) return@filter false
            }

            if (search.isNotEmpty()) {
                val haystack = buildString {
                    append(account.name).append('\n')
                    append(account.phone).append('\n')
                    append(account.info).append('\n')
                    append(account.dueDate).append('\n')
                    append(account.tags.joinToString(" ")).append('\n')
                    append(account.id)
                    for (entry in account.entries) {
                        append('\n').append(entry.desc).append(' ').append(entry.type.wireValue)
                    }
                }.lowercase(Locale.ROOT)
                if (!haystack.contains(search)) return@filter false
            }
            true
        }

        return when (sortMode) {
            SortMode.NAME -> filtered.sortedWith { a, b ->
                a.name.compareTo(b.name, ignoreCase = true)
            }
            SortMode.REMAINING -> filtered.sortedByDescending { it.remainingMinor() }
            SortMode.NEWEST -> filtered.sortedWith { a, b ->
                val cmp = b.createdAt.compareTo(a.createdAt)
                if (cmp != 0) cmp else b.id.compareTo(a.id)
            }
            SortMode.DUE -> filtered.sortedWith { a, b ->
                val left = a.daysUntil(today)
                val right = b.daysUntil(today)
                if (left != right) left.compareTo(right)
                else a.name.compareTo(b.name, ignoreCase = true)
            }
        }
    }

    fun reminders(): List<Account> {
        val today = todayProvider()
        return allAccounts
            .filter { !it.settled() && it.due() != null && it.daysUntil(today) <= reminderDays }
            .sortedBy { it.due() }
    }

    fun daybook(
        typeFilter: String = "all",
        range: DaybookRange = DaybookRange.ALL,
        tagFilter: String = "",
        search: String = ""
    ): DaybookResult {
        val today = todayProvider()
        val typeClean = typeFilter.trim().lowercase(Locale.ROOT)
        val tagNeedle = tagFilter.trim().lowercase(Locale.ROOT)
        val searchNeedle = search.trim().lowercase(Locale.ROOT)

        data class RawRow(
            val account: Account,
            val remainingMinor: Long,
            val entry: Entry,
            val runningMinor: Long,
            val seq: Int
        )

        val rows = mutableListOf<RawRow>()
        var seqCounter = 0

        for (account in allAccounts) {
            if (tagNeedle.isNotEmpty() && account.tags.none { it.lowercase(Locale.ROOT) == tagNeedle }) {
                continue
            }
            val accRem = account.remainingMinor()
            var running = 0L

            for (entry in account.entries) {
                running += entry.signedDeltaMinor()
                val seq = seqCounter++

                if (typeClean == "gave" && entry.type != EntryType.GAVE) continue
                if (typeClean == "got" && entry.type != EntryType.GOT) continue

                val d = LedgerFormat.parseDate(entry.date)
                val inRange = when (range) {
                    DaybookRange.ALL -> true
                    DaybookRange.TODAY -> d == today
                    DaybookRange.DAYS_7 -> d != null && !d.isBefore(today.minusDays(6)) && !d.isAfter(today)
                    DaybookRange.DAYS_30 -> d != null && !d.isBefore(today.minusDays(29)) && !d.isAfter(today)
                    DaybookRange.MONTH -> d != null && d.year == today.year && d.month == today.month
                }
                if (!inRange) continue

                if (searchNeedle.isNotEmpty()) {
                    val haystack = (account.name + "\n" + entry.desc + "\n" + entry.date + "\n" +
                        account.tags.joinToString(" ") + "\n" + account.info)
                        .lowercase(Locale.ROOT)
                    if (!haystack.contains(searchNeedle)) continue
                }

                rows.add(RawRow(account, accRem, entry, running, seq))
            }
        }

        rows.sortWith { a, b ->
            val dateCmp = b.entry.date.compareTo(a.entry.date)
            if (dateCmp != 0) return@sortWith dateCmp
            val updCmp = b.entry.updatedAt.compareTo(a.entry.updatedAt)
            if (updCmp != 0) return@sortWith updCmp
            b.seq.compareTo(a.seq)
        }

        var totalGave = 0L
        var totalGot = 0L
        val out = rows.map { row ->
            if (row.entry.type == EntryType.GAVE) totalGave += row.entry.amountMinor
            else totalGot += row.entry.amountMinor

            val d = LedgerFormat.parseDate(row.entry.date)
            val dateLabel = when (d) {
                today -> "Today"
                today.minusDays(1) -> "Yesterday"
                else -> row.entry.date
            }
            DaybookRow(
                accountId = row.account.id,
                accountName = row.account.name,
                tags = row.account.tags,
                accountRemainingMinor = row.remainingMinor,
                accountSettled = row.remainingMinor == 0L,
                entry = row.entry,
                runningBalanceMinor = row.runningMinor,
                dateLabel = dateLabel
            )
        }

        return DaybookResult(
            entries = out,
            totalGaveMinor = totalGave,
            totalGotMinor = totalGot,
            netMinor = totalGave - totalGot
        )
    }

    private fun applyMutation(
        successNotice: String?,
        mutator: (MutableList<Account>) -> String?
    ): String? {
        if (dataError != null) {
            return "The data file could not be read. Fix it before making changes."
        }
        val before = allAccounts
        val prevSelected = selectedId
        val mutable = allAccounts.toMutableList()
        val validationError = mutator(mutable)
        if (validationError != null) {
            selectedId = prevSelected
            return validationError
        }

        val writeRes = writeDocument(mutable)
        if (writeRes.isFailure) {
            selectedId = prevSelected
            return writeRes.exceptionOrNull()?.message ?: "Could not save data."
        }

        undoStack.addLast(before)
        if (undoStack.size > 100) undoStack.removeFirst()
        redoStack.clear()

        allAccounts = mutable
        validateTagFilter()
        ensureSelection()
        if (!successNotice.isNullOrEmpty()) {
            lastNotice = LedgerNotice(successNotice, NoticeKind.SUCCESS)
        }
        return null
    }

    fun addAccount(
        name: String,
        amountText: String,
        dueDate: String,
        info: String,
        phone: String = "",
        tagsText: String = ""
    ): String? {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return "Enter a name."

        val minor = LedgerFormat.parseAmountText(amountText)
            ?: return "Enter a valid amount, for example 500 or -500."
        if (minor == 0L) return "Enter an amount other than zero."

        val trimmedDue = dueDate.trim()
        if (trimmedDue.isNotEmpty() && LedgerFormat.parseDate(trimmedDue) == null) {
            return "Use a due date like 2026-11-30."
        }

        val trimmedPhone = phone.trim()
        val normPhone = LedgerFormat.normalisePhone(trimmedPhone)
        if (trimmedPhone.isNotEmpty() && (normPhone.length < 7 || normPhone.length > 15)) {
            return "Enter a phone number with 7 to 15 digits, or leave it blank."
        }

        val now = LedgerFormat.nowIsoUtc()
        val id = LedgerFormat.newUuid()
        val initial = Entry(
            id = LedgerFormat.newUuid(),
            date = LedgerFormat.todayString(todayProvider()),
            type = if (minor > 0L) EntryType.GAVE else EntryType.GOT,
            amountMinor = abs(minor),
            desc = info.trim().ifEmpty { "Opening balance" },
            updatedAt = now
        )
        val account = Account(
            id = id,
            name = trimmedName,
            phone = normPhone,
            dueDate = trimmedDue,
            info = info.trim(),
            tags = LedgerFormat.parseTagsText(tagsText),
            createdAt = now,
            updatedAt = now,
            entries = listOf(initial)
        )

        return applyMutation("Added $trimmedName.") { list ->
            list.add(account)
            selectedId = id
            null
        }
    }

    fun updateAccount(
        id: String,
        name: String,
        amountText: String,
        dueDate: String,
        info: String,
        phone: String = "",
        tagsText: String = ""
    ): String? {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return "Enter a name."

        val trimmedDue = dueDate.trim()
        if (trimmedDue.isNotEmpty() && LedgerFormat.parseDate(trimmedDue) == null) {
            return "Use a due date like 2026-11-30."
        }

        val trimmedPhone = phone.trim()
        val normPhone = LedgerFormat.normalisePhone(trimmedPhone)
        if (trimmedPhone.isNotEmpty() && (normPhone.length < 7 || normPhone.length > 15)) {
            return "Enter a phone number with 7 to 15 digits, or leave it blank."
        }

        val hasAmount = amountText.trim().isNotEmpty()
        var minor = 0L
        if (hasAmount) {
            minor = LedgerFormat.parseAmountText(amountText)
                ?: return "Enter a valid amount, for example 500 or -500."
            if (minor == 0L) return "Enter an amount other than zero."
        }

        return applyMutation("Updated $trimmedName.") { list ->
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@applyMutation "That record no longer exists."

            val now = LedgerFormat.nowIsoUtc()
            val old = list[idx]
            val trimmedInfo = info.trim()
            val updatedEntries = if (hasAmount && old.entries.size == 1) {
                val first = old.entries[0]
                listOf(
                    first.copy(
                        type = if (minor > 0L) EntryType.GAVE else EntryType.GOT,
                        amountMinor = abs(minor),
                        desc = if (trimmedInfo.isNotEmpty()) trimmedInfo else first.desc,
                        updatedAt = now
                    )
                )
            } else {
                old.entries
            }

            list[idx] = old.copy(
                name = trimmedName,
                phone = normPhone,
                dueDate = trimmedDue,
                info = trimmedInfo,
                tags = LedgerFormat.parseTagsText(tagsText),
                updatedAt = now,
                entries = updatedEntries
            )
            null
        }
    }

    fun deleteAccount(id: String): String? {
        var deletedName = ""
        val err = applyMutation(null) { list ->
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@applyMutation "That record no longer exists."
            deletedName = list[idx].name
            list.removeAt(idx)
            if (selectedId == id) selectedId = ""
            null
        }
        if (err == null) {
            lastNotice = LedgerNotice("Deleted $deletedName.", NoticeKind.SUCCESS)
        }
        return err
    }

    fun logEntry(
        id: String,
        type: EntryType,
        amountText: String,
        date: String,
        desc: String
    ): String? {
        val minor = LedgerFormat.parseAmountText(amountText)
            ?: return "Enter a valid amount, for example 500."
        if (minor <= 0L) return "Enter an amount greater than zero."

        val entryDate = date.trim().ifEmpty { LedgerFormat.todayString(todayProvider()) }
        if (LedgerFormat.parseDate(entryDate) == null) {
            return "Use a date like 2026-11-30."
        }

        var resultingMinor = 0L
        val err = applyMutation(null) { list ->
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@applyMutation "That record no longer exists."

            val now = LedgerFormat.nowIsoUtc()
            val entry = Entry(
                id = LedgerFormat.newUuid(),
                date = entryDate,
                type = type,
                amountMinor = minor,
                desc = desc.trim(),
                updatedAt = now
            )
            val old = list[idx]
            val updatedEntries = (old.entries + entry).sortedBy { it.date }
            val updated = old.copy(updatedAt = now, entries = updatedEntries)
            list[idx] = updated
            resultingMinor = updated.remainingMinor()
            null
        }

        if (err == null) {
            val msg = if (resultingMinor == 0L) {
                "Entry logged. Balance settled to zero."
            } else {
                "Entry logged. Balance: ${LedgerFormat.formatMinor(resultingMinor, currency, signedPrefix = true)}."
            }
            lastNotice = LedgerNotice(msg, NoticeKind.SUCCESS)
        }
        return err
    }

    fun updateEntry(
        id: String,
        entryId: String,
        type: EntryType,
        amountText: String,
        date: String,
        desc: String
    ): String? {
        val minor = LedgerFormat.parseAmountText(amountText)
            ?: return "Enter a valid amount, for example 500."
        if (minor <= 0L) return "Enter an amount greater than zero."

        val entryDate = date.trim().ifEmpty { LedgerFormat.todayString(todayProvider()) }
        if (LedgerFormat.parseDate(entryDate) == null) {
            return "Use a date like 2026-11-30."
        }

        var resultingMinor = 0L
        val err = applyMutation(null) { list ->
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@applyMutation "That record no longer exists."
            val old = list[idx]
            val eIdx = old.entries.indexOfFirst { it.id == entryId }
            if (eIdx < 0) return@applyMutation "That entry no longer exists."

            val now = LedgerFormat.nowIsoUtc()
            val mutableEntries = old.entries.toMutableList()
            mutableEntries[eIdx] = mutableEntries[eIdx].copy(
                type = type,
                amountMinor = minor,
                date = entryDate,
                desc = desc.trim(),
                updatedAt = now
            )
            val sortedEntries = mutableEntries.sortedBy { it.date }
            val updated = old.copy(updatedAt = now, entries = sortedEntries)
            list[idx] = updated
            resultingMinor = updated.remainingMinor()
            null
        }

        if (err == null) {
            lastNotice = LedgerNotice(
                "Entry updated. Balance: ${LedgerFormat.formatMinor(resultingMinor, currency, signedPrefix = true)}.",
                NoticeKind.SUCCESS
            )
        }
        return err
    }

    fun removeEntry(id: String, entryId: String): String? {
        var resultingMinor = 0L
        val err = applyMutation(null) { list ->
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@applyMutation "That record no longer exists."
            val old = list[idx]
            val eIdx = old.entries.indexOfFirst { it.id == entryId }
            if (eIdx < 0) return@applyMutation "That entry no longer exists."
            if (old.entries.size <= 1) {
                return@applyMutation "The last remaining entry cannot be removed. Edit it or delete the account instead."
            }

            val updatedEntries = old.entries.toMutableList().apply { removeAt(eIdx) }
            val updated = old.copy(updatedAt = LedgerFormat.nowIsoUtc(), entries = updatedEntries)
            list[idx] = updated
            resultingMinor = updated.remainingMinor()
            null
        }

        if (err == null) {
            lastNotice = LedgerNotice(
                "Entry removed. New balance ${LedgerFormat.formatMinor(resultingMinor, currency, signedPrefix = true)}.",
                NoticeKind.SUCCESS
            )
        }
        return err
    }

    fun undo(): Boolean {
        if (undoStack.isEmpty()) return false
        val current = allAccounts
        val snapshot = undoStack.removeLast()
        if (writeDocument(snapshot).isFailure) {
            undoStack.addLast(snapshot)
            return false
        }
        redoStack.addLast(current)
        allAccounts = snapshot
        validateTagFilter()
        ensureSelection()
        lastNotice = LedgerNotice("Undone.", NoticeKind.INFO)
        return true
    }

    fun previewUndo(): HistoryPreview? =
        undoStack.lastOrNull()?.let { buildHistoryPreview(isRedo = false, target = it) }

    fun previewRedo(): HistoryPreview? =
        redoStack.lastOrNull()?.let { buildHistoryPreview(isRedo = true, target = it) }

    private fun buildHistoryPreview(isRedo: Boolean, target: List<Account>): HistoryPreview {
        val currentMap = allAccounts.associateBy { it.id }
        val targetMap = target.associateBy { it.id }

        val addedInTarget = target.filter { it.id !in currentMap }
        val removedFromTarget = allAccounts.filter { it.id !in targetMap }
        val commonIds = allAccounts.map { it.id }.filter { it in targetMap }

        val affectedNames = mutableListOf<String>()
        val changes = mutableListOf<String>()
        val whatParts = mutableListOf<String>()
        val resultLines = mutableListOf<String>()

        for (acc in addedInTarget) {
            affectedNames.add(acc.name)
            whatParts.add(if (isRedo) "Re-add account" else "Restore deleted account")
            val rem = LedgerFormat.formatMinor(acc.remainingMinor(), currency, signedPrefix = true)
            changes.add("Restores ${acc.name} (${acc.entries.size} ${if (acc.entries.size == 1) "entry" else "entries"}, balance $rem)")
            resultLines.add("${acc.name} balance: $rem")
        }

        for (acc in removedFromTarget) {
            affectedNames.add(acc.name)
            whatParts.add("Remove account")
            val rem = LedgerFormat.formatMinor(acc.remainingMinor(), currency, signedPrefix = true)
            changes.add("Removes ${acc.name} (was $rem, ${acc.entries.size} ${if (acc.entries.size == 1) "entry" else "entries"})")
            resultLines.add("${acc.name}: removed from ledger")
        }

        for (id in commonIds) {
            val curAcc = currentMap.getValue(id)
            val tgtAcc = targetMap.getValue(id)
            val curEntries = curAcc.entries.associateBy { it.id }
            val tgtEntries = tgtAcc.entries.associateBy { it.id }

            val restoredEntries = tgtAcc.entries.filter { it.id !in curEntries }
            val removedEntries = curAcc.entries.filter { it.id !in tgtEntries }
            val modifiedEntries = tgtAcc.entries.filter { tEntry ->
                val cEntry = curEntries[tEntry.id]
                cEntry != null && !cEntry.contentEquals(tEntry)
            }
            val metaChanged = !curAcc.metadataEquals(tgtAcc)

            if (restoredEntries.isEmpty() && removedEntries.isEmpty() && modifiedEntries.isEmpty() && !metaChanged) {
                continue
            }

            affectedNames.add(tgtAcc.name)

            for (e in restoredEntries) {
                whatParts.add(if (isRedo) "Re-apply entry" else "Restore removed entry")
                changes.add("Restores entry: ${formatEntryBrief(e)}")
            }
            for (e in removedEntries) {
                whatParts.add(if (isRedo) "Remove entry" else "Revert logged entry")
                changes.add("Removes entry: ${formatEntryBrief(e)}")
            }
            for (tgtE in modifiedEntries) {
                val curE = curEntries.getValue(tgtE.id)
                whatParts.add(if (isRedo) "Re-apply entry edit" else "Revert entry edit")
                changes.add("Entry ${curE.date}: ${formatEntryBrief(curE)} → ${formatEntryBrief(tgtE)}")
            }
            if (metaChanged) {
                whatParts.add(if (isRedo) "Re-apply account edit" else "Revert account edit")
                if (curAcc.name != tgtAcc.name) changes.add("Name: ${curAcc.name} → ${tgtAcc.name}")
                if (curAcc.dueDate != tgtAcc.dueDate) {
                    changes.add("Due date: ${curAcc.dueDate.ifEmpty { "none" }} → ${tgtAcc.dueDate.ifEmpty { "none" }}")
                }
                if (curAcc.phone != tgtAcc.phone) {
                    changes.add("Phone: ${curAcc.phone.ifEmpty { "none" }} → ${tgtAcc.phone.ifEmpty { "none" }}")
                }
                if (curAcc.tags != tgtAcc.tags) {
                    changes.add("Tags: ${curAcc.tags.joinToString(", ").ifEmpty { "none" }} → ${tgtAcc.tags.joinToString(", ").ifEmpty { "none" }}")
                }
                if (curAcc.info != tgtAcc.info) {
                    changes.add("Notes updated")
                }
            }

            val curRem = curAcc.remainingMinor()
            val tgtRem = tgtAcc.remainingMinor()
            if (curRem != tgtRem) {
                val beforeStr = LedgerFormat.formatMinor(curRem, currency, signedPrefix = true)
                val afterStr = LedgerFormat.formatMinor(tgtRem, currency, signedPrefix = true)
                changes.add("Contact balance: $beforeStr → $afterStr")
                val standing = when {
                    tgtRem == 0L -> "${tgtAcc.name}: Settled"
                    tgtRem > 0L -> "${tgtAcc.name} owes you ${LedgerFormat.formatMinor(tgtRem, currency)}"
                    else -> "You owe ${tgtAcc.name} ${LedgerFormat.formatMinor(-tgtRem, currency)}"
                }
                resultLines.add(standing)
            }
        }

        val curTotals = computeTotalsFor(allAccounts)
        val tgtTotals = computeTotalsFor(target)
        val curNet = LedgerFormat.formatMinor(curTotals.netBalanceMinor, currency, signedPrefix = true)
        val tgtNet = LedgerFormat.formatMinor(tgtTotals.netBalanceMinor, currency, signedPrefix = true)
        if (curTotals.netBalanceMinor != tgtTotals.netBalanceMinor) {
            resultLines.add("Ledger Net: $curNet → $tgtNet")
        } else {
            resultLines.add("Ledger Net remains $tgtNet")
        }

        val what = whatParts.distinct().let { parts ->
            when {
                parts.isEmpty() -> if (isRedo) "Redo last change" else "Undo last change"
                parts.size == 1 -> parts.first()
                else -> if (isRedo) "Redo multiple changes" else "Revert multiple changes"
            }
        }
        val who = affectedNames.distinct().ifEmpty { listOf("Ledger") }.joinToString(", ")

        return HistoryPreview(
            isRedo = isRedo,
            whatItDoes = what,
            whoItAffects = who,
            changes = changes.ifEmpty { listOf("Restores previous snapshot") },
            resultLines = resultLines
        )
    }

    private fun formatEntryBrief(entry: Entry): String {
        val dir = if (entry.type == EntryType.GAVE) "You Gave" else "You Got"
        val amt = LedgerFormat.formatMinor(entry.amountMinor, currency)
        val descPart = if (entry.desc.isNotEmpty()) " (${entry.desc})" else ""
        return "$dir $amt on ${entry.date}$descPart"
    }

    private fun computeTotalsFor(accounts: List<Account>): LedgerTotals {
        var toReceive = 0L
        var toPay = 0L
        for (acc in accounts) {
            val rem = acc.remainingMinor()
            if (rem > 0L) toReceive += rem
            else if (rem < 0L) toPay += -rem
        }
        return LedgerTotals(toReceiveMinor = toReceive, toPayMinor = toPay)
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        val current = allAccounts
        val snapshot = redoStack.removeLast()
        if (writeDocument(snapshot).isFailure) {
            redoStack.addLast(snapshot)
            return false
        }
        undoStack.addLast(current)
        allAccounts = snapshot
        validateTagFilter()
        ensureSelection()
        lastNotice = LedgerNotice("Redone.", NoticeKind.INFO)
        return true
    }

    fun buildSummaryCsv(): String = buildString {
        append("\"ID\",\"Name\",\"Phone\",\"You Gave\",\"You Got\",\"Remaining\",\"Due Date\",\"Status\",\"Tags\",\"Notes\"\n")
        for (account in allAccounts) {
            val fields = listOf(
                LedgerFormat.csvField(account.id),
                LedgerFormat.csvField(account.name),
                LedgerFormat.csvField(account.effectivePhone()),
                LedgerFormat.csvNumber(LedgerFormat.minorToDouble(account.totalGaveMinor())),
                LedgerFormat.csvNumber(LedgerFormat.minorToDouble(account.totalGotMinor())),
                LedgerFormat.csvNumber(LedgerFormat.minorToDouble(account.remainingMinor())),
                LedgerFormat.csvField(account.dueDate),
                LedgerFormat.csvField(account.status()),
                LedgerFormat.csvField(account.tags.joinToString("; ")),
                LedgerFormat.csvField(account.info)
            )
            append(fields.joinToString(",")).append('\n')
        }
    }

    fun buildEntriesCsv(): String = buildString {
        append("\"Account ID\",\"Name\",\"Entry ID\",\"Date\",\"Type\",\"Amount\",\"Running Balance\",\"Description\",\"Account Remaining\",\"Account Status\"\n")
        for (account in allAccounts) {
            val rem = LedgerFormat.minorToDouble(account.remainingMinor())
            val status = account.status()
            var running = 0L
            for (entry in account.entries) {
                running += entry.signedDeltaMinor()
                val fields = listOf(
                    LedgerFormat.csvField(account.id),
                    LedgerFormat.csvField(account.name),
                    LedgerFormat.csvField(entry.id),
                    LedgerFormat.csvField(entry.date),
                    LedgerFormat.csvField(entry.type.wireValue),
                    LedgerFormat.csvNumber(LedgerFormat.minorToDouble(entry.amountMinor)),
                    LedgerFormat.csvNumber(LedgerFormat.minorToDouble(running)),
                    LedgerFormat.csvField(entry.desc),
                    LedgerFormat.csvNumber(rem),
                    LedgerFormat.csvField(status)
                )
                append(fields.joinToString(",")).append('\n')
            }
        }
    }

    fun whatsappMessage(accountId: String): String {
        val account = accountById(accountId) ?: return ""
        val remaining = LedgerFormat.formatMinor(account.remainingMinor(), currency)
        return if (account.dueDate.trim().isEmpty()) {
            "Hi ${account.name}, this is a gentle reminder regarding the pending balance of $remaining. " +
                "Please let me know when you can process this. Thanks!"
        } else {
            "Hi ${account.name}, this is a gentle reminder regarding the pending balance of $remaining " +
                "(due on ${account.dueDate}). Please let me know when you can process this. Thanks!"
        }
    }

    fun buildWhatsappUrl(accountId: String, phone: String, customMessage: String): Result<String> {
        if (accountById(accountId) == null) {
            return Result.failure(IllegalArgumentException("That record no longer exists."))
        }
        val msg = customMessage.trim().ifEmpty { whatsappMessage(accountId) }
        if (msg.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a reminder message."))
        }
        val digits = LedgerFormat.normalisePhone(phone)
        if (digits.length < 7 || digits.length > 15) {
            return Result.failure(IllegalArgumentException("Enter a phone number with 7 to 15 digits."))
        }
        val encoded = URLEncoder.encode(msg, StandardCharsets.UTF_8.name()).replace("+", "%20")
        return Result.success("https://wa.me/$digits?text=$encoded")
    }

    fun setNotice(text: String, kind: NoticeKind = NoticeKind.INFO) {
        lastNotice = LedgerNotice(text, kind)
    }

    private fun validateTagFilter() {
        if (tagFilter.isEmpty()) return
        val available = totals().availableTags
        if (available.none { it.equals(tagFilter, ignoreCase = true) }) {
            tagFilter = ""
        }
    }

    private fun ensureSelection() {
        val visible = filteredAccounts()
        if (selectedId.isNotEmpty() && visible.any { it.id == selectedId }) return
        selectedId = visible.firstOrNull()?.id.orEmpty()
    }
}
