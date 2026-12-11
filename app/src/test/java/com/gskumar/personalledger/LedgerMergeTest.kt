package com.gskumar.personalledger

import com.gskumar.personalledger.data.Account
import com.gskumar.personalledger.data.Entry
import com.gskumar.personalledger.data.EntryType
import com.gskumar.personalledger.data.LedgerJson
import com.gskumar.personalledger.data.LedgerMerge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerMergeTest {

    @Test
    fun mergeRawDocuments_combinesConcurrentEntriesAndMetadata() {
        val baseAccount = Account(
            id = "acc-1",
            name = "Asha",
            phone = "919876543210",
            dueDate = "2026-12-20",
            info = "Rent",
            tags = listOf("rent"),
            createdAt = "2026-12-01T10:00:00Z",
            updatedAt = "2026-12-01T10:00:00Z",
            entries = listOf(
                Entry("e-1", "2026-12-01", EntryType.GAVE, 50000L, "Opening", "2026-12-01T10:00:00Z")
            )
        )

        val oursAccount = baseAccount.copy(
            dueDate = "2026-12-25",
            updatedAt = "2026-12-02T10:00:00Z",
            entries = baseAccount.entries + Entry(
                "e-2", "2026-12-02", EntryType.GOT, 20000L, "Cash", "2026-12-02T10:00:00Z"
            )
        )

        val theirsAccount = baseAccount.copy(
            info = "December rent",
            updatedAt = "2026-12-03T10:00:00Z",
            entries = baseAccount.entries + Entry(
                "e-3", "2026-12-03", EntryType.GAVE, 10000L, "Electricity", "2026-12-03T10:00:00Z"
            )
        )

        val baseRaw = LedgerJson.serializeDocument(listOf(baseAccount))
        val oursRaw = LedgerJson.serializeDocument(listOf(oursAccount))
        val theirsRaw = LedgerJson.serializeDocument(listOf(theirsAccount))

        val mergedRaw = LedgerMerge.mergeRawDocuments(baseRaw, oursRaw, theirsRaw).getOrThrow()
        val merged = LedgerJson.parseDocument(mergedRaw).getOrThrow()

        assertEquals(1, merged.size)
        val acc = merged[0]
        assertEquals("2026-12-25", acc.dueDate)
        assertEquals("December rent", acc.info)
        assertEquals(3, acc.entries.size)
        assertEquals(listOf("e-1", "e-2", "e-3"), acc.entries.map { it.id })
        assertEquals(40000L, acc.remainingMinor())
    }

    @Test
    fun mergeRawDocuments_keepsNewAccountsAddedOnBothSides() {
        val baseRaw = LedgerJson.serializeDocument(emptyList())
        val oursAcc = Account(
            id = "acc-ours",
            name = "Ours",
            entries = listOf(Entry("e-1", "2026-12-01", EntryType.GAVE, 10000L, "Note"))
        )
        val theirsAcc = Account(
            id = "acc-theirs",
            name = "Theirs",
            entries = listOf(Entry("e-2", "2026-12-02", EntryType.GOT, 25000L, "Note"))
        )

        val mergedRaw = LedgerMerge.mergeRawDocuments(
            baseRaw,
            LedgerJson.serializeDocument(listOf(oursAcc)),
            LedgerJson.serializeDocument(listOf(theirsAcc))
        ).getOrThrow()
        val merged = LedgerJson.parseDocument(mergedRaw).getOrThrow()

        assertEquals(listOf("acc-ours", "acc-theirs"), merged.map { it.id })
    }

    @Test
    fun mergeRawDocuments_rejectsUnsupportedSchemaVersion() {
        val badJson = """{"version": 99, "accounts": []}"""
        val goodJson = LedgerJson.serializeDocument(emptyList())
        val res = LedgerMerge.mergeRawDocuments(badJson, goodJson, goodJson)
        assertTrue(res.isFailure)
    }
}
