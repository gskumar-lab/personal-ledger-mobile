package com.gskumar.personalledger.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Smart 3-way JSON merge compatible with Linux personal-ledger's merge.h.
 */
object LedgerMerge {

    private fun <T> pickThreeWay(
        base: T,
        ours: T,
        theirs: T,
        oursTime: String,
        theirsTime: String
    ): T {
        if (ours == theirs) return ours
        if (ours == base) return theirs
        if (theirs == base) return ours
        return if (theirsTime > oursTime) theirs else ours
    }

    fun mergeEntry(
        base: Entry?,
        ours: Entry,
        theirs: Entry,
        oursAccountTime: String,
        theirsAccountTime: String
    ): Entry {
        val oursTime = ours.updatedAt.ifEmpty { oursAccountTime }
        val theirsTime = theirs.updatedAt.ifEmpty { theirsAccountTime }

        if (base == null) {
            return if (theirsTime > oursTime) theirs else ours
        }

        return Entry(
            id = ours.id,
            date = pickThreeWay(base.date, ours.date, theirs.date, oursTime, theirsTime),
            type = pickThreeWay(base.type, ours.type, theirs.type, oursTime, theirsTime),
            amountMinor = pickThreeWay(base.amountMinor, ours.amountMinor, theirs.amountMinor, oursTime, theirsTime),
            desc = pickThreeWay(base.desc, ours.desc, theirs.desc, oursTime, theirsTime),
            updatedAt = maxOf(oursTime, theirsTime)
        )
    }

    fun mergeEntries(base: Account?, ours: Account, theirs: Account): List<Entry> {
        val baseMap = base?.entries?.associateBy { it.id }.orEmpty()
        val oursMap = ours.entries.associateBy { it.id }
        val theirsMap = theirs.entries.associateBy { it.id }

        val order = LinkedHashSet<String>()
        ours.entries.forEach { order.add(it.id) }
        theirs.entries.forEach { order.add(it.id) }

        val merged = mutableListOf<Entry>()
        for (id in order) {
            val b = baseMap[id]
            val o = oursMap[id]
            val t = theirsMap[id]
            when {
                o != null && t != null -> {
                    merged.add(mergeEntry(b, o, t, ours.updatedAt, theirs.updatedAt))
                }
                o != null && t == null -> {
                    if (b == null || !o.contentEquals(b)) {
                        merged.add(o)
                    }
                }
                o == null && t != null -> {
                    if (b == null || !t.contentEquals(b)) {
                        merged.add(t)
                    }
                }
            }
        }
        return merged.sortedBy { it.date }
    }

    fun mergeAccount(base: Account?, ours: Account, theirs: Account): Account {
        val oursTime = ours.updatedAt
        val theirsTime = theirs.updatedAt

        val name: String
        val phone: String
        val dueDate: String
        val info: String
        val tags: List<String>

        if (base != null) {
            name = pickThreeWay(base.name, ours.name, theirs.name, oursTime, theirsTime)
            phone = pickThreeWay(base.phone, ours.phone, theirs.phone, oursTime, theirsTime)
            dueDate = pickThreeWay(base.dueDate, ours.dueDate, theirs.dueDate, oursTime, theirsTime)
            info = pickThreeWay(base.info, ours.info, theirs.info, oursTime, theirsTime)
            tags = pickThreeWay(base.tags, ours.tags, theirs.tags, oursTime, theirsTime)
        } else {
            val preferTheirs = theirsTime > oursTime
            name = if (preferTheirs) theirs.name else ours.name
            phone = if (preferTheirs) theirs.phone else ours.phone
            dueDate = if (preferTheirs) theirs.dueDate else ours.dueDate
            info = if (preferTheirs) theirs.info else ours.info
            tags = LedgerFormat.normaliseTags(ours.tags + theirs.tags)
        }

        val createdAt = when {
            ours.createdAt.isEmpty() -> theirs.createdAt
            theirs.createdAt.isEmpty() -> ours.createdAt
            else -> minOf(ours.createdAt, theirs.createdAt)
        }

        return Account(
            id = ours.id,
            name = name,
            phone = phone,
            dueDate = dueDate,
            info = info,
            tags = tags,
            createdAt = createdAt,
            updatedAt = maxOf(oursTime, theirsTime),
            entries = mergeEntries(base, ours, theirs)
        )
    }

    fun mergeDocuments(
        baseDoc: JsonObject,
        oursDoc: JsonObject,
        theirsDoc: JsonObject
    ): Result<List<Account>> = runCatching {
        val baseList = LedgerJson.parseDocumentObject(baseDoc).getOrThrow()
        val oursList = LedgerJson.parseDocumentObject(oursDoc).getOrThrow()
        val theirsList = LedgerJson.parseDocumentObject(theirsDoc).getOrThrow()

        val baseMap = baseList.associateBy { it.id }
        val oursMap = oursList.associateBy { it.id }
        val theirsMap = theirsList.associateBy { it.id }

        val order = LinkedHashSet<String>()
        oursList.forEach { order.add(it.id) }
        theirsList.forEach { order.add(it.id) }

        val merged = mutableListOf<Account>()
        for (id in order) {
            val b = baseMap[id]
            val o = oursMap[id]
            val t = theirsMap[id]
            when {
                o != null && t != null -> merged.add(mergeAccount(b, o, t))
                o != null && t == null -> {
                    if (b == null || !o.metadataEquals(b) || !entriesListContentEquals(o.entries, b.entries)) {
                        merged.add(o)
                    }
                }
                o == null && t != null -> {
                    if (b == null || !t.metadataEquals(b) || !entriesListContentEquals(t.entries, b.entries)) {
                        merged.add(t)
                    }
                }
            }
        }
        merged
    }

    fun mergeRawDocuments(baseRaw: String, oursRaw: String, theirsRaw: String): Result<String> = runCatching {
        val baseObj = Json.parseToJsonElement(baseRaw).jsonObject
        val oursObj = Json.parseToJsonElement(oursRaw).jsonObject
        val theirsObj = Json.parseToJsonElement(theirsRaw).jsonObject
        val merged = mergeDocuments(baseObj, oursObj, theirsObj).getOrThrow()
        LedgerJson.serializeDocument(merged)
    }

    private fun entriesListContentEquals(a: List<Entry>, b: List<Entry>): Boolean {
        if (a.size != b.size) return false
        return a.indices.all { i -> a[i].contentEquals(b[i]) }
    }
}
