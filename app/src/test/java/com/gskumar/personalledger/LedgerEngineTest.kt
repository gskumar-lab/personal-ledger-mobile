package com.gskumar.personalledger

import com.gskumar.personalledger.data.DaybookRange
import com.gskumar.personalledger.data.EntryType
import com.gskumar.personalledger.data.FilterMode
import com.gskumar.personalledger.data.LedgerEngine
import com.gskumar.personalledger.data.LedgerJson
import com.gskumar.personalledger.data.SortMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class LedgerEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val fixedToday = LocalDate.of(2026, 12, 11)

    private fun newEngine(): LedgerEngine =
        LedgerEngine(tempFolder.newFolder("ledger"), todayProvider = { fixedToday }).apply {
            assertTrue(load().isSuccess)
        }

    @Test
    fun addAccount_logsOpeningEntryAndPersistsSchemaV2() {
        val engine = newEngine()
        val err = engine.addAccount("Asha", "500", "2026-12-20", "Rent", "91 98765 43210", "rent, flat")
        assertNull(err)

        val accounts = engine.accountsSnapshot()
        assertEquals(1, accounts.size)
        val acc = accounts.first()
        assertEquals("Asha", acc.name)
        assertEquals("919876543210", acc.phone)
        assertEquals(listOf("rent", "flat"), acc.tags)
        assertEquals(50000L, acc.remainingMinor())
        assertEquals(1, acc.entries.size)
        assertEquals(EntryType.GAVE, acc.entries[0].type)

        val reloaded = LedgerJson.parseDocument(engine.dataFile.readText()).getOrThrow()
        assertEquals(1, reloaded.size)
        assertEquals("Asha", reloaded[0].name)
        assertEquals(50000L, reloaded[0].remainingMinor())
    }

    @Test
    fun logUpdateRemoveEntry_enforcesLastEntryProtectionAndUndoRedo() {
        val engine = newEngine()
        assertNull(engine.addAccount("Ravi", "1000", "2026-12-15", "Loan", "", "friend"))
        val accId = engine.selectedId

        // Last entry cannot be removed
        val openingId = engine.selectedAccount()!!.entries[0].id
        assertNotNull(engine.removeEntry(accId, openingId))

        // Log You Got 400 -> remaining 600
        assertNull(engine.logEntry(accId, EntryType.GOT, "400", "2026-12-11", "UPI"))
        assertEquals(60000L, engine.selectedAccount()!!.remainingMinor())

        // Update second entry to 1000 -> settled
        val secondId = engine.selectedAccount()!!.entries[1].id
        assertNull(engine.updateEntry(accId, secondId, EntryType.GOT, "1000", "2026-12-11", "Full UPI"))
        assertTrue(engine.selectedAccount()!!.settled())

        // Undo brings back 600 remaining
        assertTrue(engine.undo())
        assertEquals(60000L, engine.selectedAccount()!!.remainingMinor())

        // Redo restores settled
        assertTrue(engine.redo())
        assertTrue(engine.selectedAccount()!!.settled())

        // Now remove second entry -> back to 1000 remaining
        assertNull(engine.removeEntry(accId, secondId))
        assertEquals(100000L, engine.selectedAccount()!!.remainingMinor())
    }

    @Test
    fun filtersSortTotalsAndRemindersWorkAccurately() {
        val engine = newEngine()
        assertNull(engine.addAccount("OverduePerson", "200", "2026-12-05", "Old", "", "work"))
        assertNull(engine.addAccount("SoonPerson", "300", "2026-12-14", "Soon", "", "rent"))
        assertNull(engine.addAccount("OweThem", "-150", "2026-12-30", "Borrowed", "", "rent"))
        assertNull(engine.addAccount("SettledPerson", "100", "", "Done", "", ""))
        val settledId = engine.selectedId
        assertNull(engine.logEntry(settledId, EntryType.GOT, "100", "2026-12-11", "Cleared"))

        val totals = engine.totals()
        assertEquals(50000L, totals.toReceiveMinor)
        assertEquals(15000L, totals.toPayMinor)
        assertEquals(35000L, totals.netBalanceMinor)
        assertEquals(1, totals.overdueCount)
        assertEquals(1, totals.dueSoonCount)
        assertEquals(1, totals.paidCount)
        assertEquals(listOf("rent", "work"), totals.availableTags)

        engine.setFilterMode(FilterMode.OVERDUE)
        assertEquals(listOf("OverduePerson"), engine.filteredAccounts().map { it.name })

        engine.setFilterMode(FilterMode.GIVE)
        assertEquals(listOf("OweThem"), engine.filteredAccounts().map { it.name })

        engine.setFilterMode(FilterMode.ALL)
        engine.setTagFilter("rent")
        engine.setSortMode(SortMode.NAME)
        assertEquals(listOf("OweThem", "SoonPerson"), engine.filteredAccounts().map { it.name })

        val reminders = engine.reminders()
        assertEquals(listOf("OverduePerson", "SoonPerson"), reminders.map { it.name })
    }

    @Test
    fun daybookFiltersAndPeriodTotalsAreExact() {
        val engine = newEngine()
        assertNull(engine.addAccount("Asha", "500", "", "Opening", "", "rent"))
        val ashaId = engine.selectedId
        assertNull(engine.logEntry(ashaId, EntryType.GOT, "200", "2026-12-11", "Part"))

        assertNull(engine.addAccount("Vikram", "300", "", "Dinner", "", "food"))
        val vikramId = engine.selectedId
        assertNull(engine.logEntry(vikramId, EntryType.GAVE, "100", "2026-11-01", "Earlier"))

        val all = engine.daybook()
        assertEquals(4, all.entries.size)
        assertEquals(90000L, all.totalGaveMinor)
        assertEquals(20000L, all.totalGotMinor)
        assertEquals(70000L, all.netMinor)

        val todayGot = engine.daybook(typeFilter = "got", range = DaybookRange.TODAY)
        assertEquals(1, todayGot.entries.size)
        assertEquals("Today", todayGot.entries[0].dateLabel)
        assertEquals(20000L, todayGot.totalGotMinor)

        val rentTag = engine.daybook(tagFilter = "rent")
        assertEquals(2, rentTag.entries.size)
        assertTrue(rentTag.entries.all { it.accountName == "Asha" })
    }

    @Test
    fun csvExportsAndWhatsappUrlMatchExpectedFormat() {
        val engine = newEngine()
        assertNull(engine.addAccount("Asha", "500", "2026-12-20", "Rent", "919876543210", "rent, flat"))
        val accId = engine.selectedId

        val summaryCsv = engine.buildSummaryCsv()
        assertTrue(summaryCsv.startsWith("\"ID\",\"Name\",\"Phone\",\"You Gave\",\"You Got\",\"Remaining\""))
        assertTrue(summaryCsv.contains("\"Asha\""))
        assertTrue(summaryCsv.contains("\"rent; flat\""))

        val entriesCsv = engine.buildEntriesCsv()
        assertTrue(entriesCsv.startsWith("\"Account ID\",\"Name\",\"Entry ID\",\"Date\",\"Type\",\"Amount\",\"Running Balance\""))
        assertTrue(entriesCsv.contains("\"gave\""))

        val msg = engine.whatsappMessage(accId)
        assertTrue(msg.contains("Asha"))
        assertTrue(msg.contains("2026-12-20"))

        val waUrl = engine.buildWhatsappUrl(accId, "919876543210", msg).getOrThrow()
        assertTrue(waUrl.startsWith("https://wa.me/919876543210?text="))
        assertFalse(waUrl.contains("+"))
    }

    @Test
    fun previewUndoAndRedo_describeExactActionContactChangesAndResult() {
        val engine = newEngine()
        assertNull(engine.previewUndo())
        assertNull(engine.previewRedo())

        assertNull(engine.addAccount("Asha", "500", "2026-12-20", "Rent", "", "rent"))
        val accId = engine.selectedId
        val addUndo = engine.previewUndo()
        assertNotNull(addUndo)
        assertFalse(addUndo!!.isRedo)
        assertEquals("Remove account", addUndo.whatItDoes)
        assertEquals("Asha", addUndo.whoItAffects)
        assertTrue(addUndo.changes.any { it.contains("Removes Asha") })
        assertTrue(addUndo.resultLines.any { it.contains("Ledger Net:") })

        assertNull(engine.logEntry(accId, EntryType.GOT, "200", "2026-12-11", "UPI"))
        val entryUndo = engine.previewUndo()
        assertNotNull(entryUndo)
        assertEquals("Revert logged entry", entryUndo!!.whatItDoes)
        assertEquals("Asha", entryUndo.whoItAffects)
        assertTrue(entryUndo.changes.any { it.contains("Removes entry: You Got") && it.contains("UPI") })
        assertTrue(entryUndo.changes.any { it.contains("Contact balance:") })
        assertTrue(entryUndo.resultLines.any { it.contains("Asha owes you") })

        assertTrue(engine.undo())
        val redoPrev = engine.previewRedo()
        assertNotNull(redoPrev)
        assertTrue(redoPrev!!.isRedo)
        assertEquals("Re-apply entry", redoPrev.whatItDoes)
        assertEquals("Asha", redoPrev.whoItAffects)
        assertTrue(redoPrev.changes.any { it.contains("Restores entry: You Got") })
    }
}
