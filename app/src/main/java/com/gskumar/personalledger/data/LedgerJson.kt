package com.gskumar.personalledger.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs

object LedgerJson {
    private val prettyJson = Json {
        prettyPrint = true
        prettyPrintIndent = "    "
    }

    fun parseDocument(raw: String): Result<List<Account>> = runCatching {
        val root = Json.parseToJsonElement(raw).jsonObject
        parseDocumentObject(root).getOrThrow()
    }

    fun parseDocumentObject(root: JsonObject): Result<List<Account>> = runCatching {
        val version = root["version"]?.jsonPrimitive?.intOrNull ?: 0
        require(version == LEDGER_SCHEMA_VERSION) {
            "Unsupported data schema version $version (expected $LEDGER_SCHEMA_VERSION)."
        }
        val accountsEl = root["accounts"] ?: error("Data file has no accounts list.")
        require(accountsEl is JsonArray) { "Data file has no accounts list." }

        accountsEl.map { el ->
            require(el is JsonObject) { "Data file contains an invalid account record." }
            accountFromJson(el)
        }
    }

    fun accountFromJson(obj: JsonObject): Account {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            .ifEmpty { LedgerFormat.newUuid() }
        val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val phone = obj["phone"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val dueDate = obj["due_date"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val info = obj["info"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val createdAt = obj["created_at"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val updatedAt = obj["updated_at"]?.jsonPrimitive?.contentOrNull.orEmpty()

        val tags = (obj["tags"] as? JsonArray)?.mapNotNull {
            it.jsonPrimitive.contentOrNull
        }?.let { LedgerFormat.normaliseTags(it) } ?: emptyList()

        val entriesEl = obj["entries"]
        val entries = when (entriesEl) {
            null -> emptyList()
            is JsonArray -> entriesEl.map { item ->
                require(item is JsonObject) { "Malformed entry record." }
                entryFromJson(item)
            }
            else -> error("Malformed entries list.")
        }

        return Account(
            id = id,
            name = name,
            phone = phone,
            dueDate = dueDate,
            info = info,
            tags = tags,
            createdAt = createdAt,
            updatedAt = updatedAt,
            entries = entries
        )
    }

    fun entryFromJson(obj: JsonObject): Entry {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            .ifEmpty { LedgerFormat.newUuid() }
        val date = obj["date"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val typeStr = obj["type"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val type = EntryType.fromWire(typeStr)
            ?: error("Invalid entry type '$typeStr'.")

        val amountPrim = obj["amount"]?.jsonPrimitive
            ?: error("Entry missing amount.")
        require(!amountPrim.isString) { "Entry amount must be numeric." }
        val amountDouble = amountPrim.doubleOrNull
            ?: error("Entry amount is not a valid number.")

        val desc = obj["desc"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val updatedAt = obj["updated_at"]?.jsonPrimitive?.contentOrNull.orEmpty()

        return Entry(
            id = id,
            date = date,
            type = type,
            amountMinor = abs(LedgerFormat.doubleToMinor(amountDouble)),
            desc = desc,
            updatedAt = updatedAt
        )
    }

    fun entryToJson(entry: Entry): JsonObject = buildJsonObject {
        put("id", JsonPrimitive(entry.id))
        put("date", JsonPrimitive(entry.date))
        put("type", JsonPrimitive(entry.type.wireValue))
        put("amount", JsonPrimitive(LedgerFormat.minorToDouble(entry.amountMinor)))
        if (entry.desc.isNotEmpty()) put("desc", JsonPrimitive(entry.desc))
        if (entry.updatedAt.isNotEmpty()) put("updated_at", JsonPrimitive(entry.updatedAt))
    }

    fun accountToJson(account: Account): JsonObject = buildJsonObject {
        put("id", JsonPrimitive(account.id))
        put("name", JsonPrimitive(account.name))
        if (account.phone.isNotEmpty()) put("phone", JsonPrimitive(account.phone))
        if (account.dueDate.isNotEmpty()) put("due_date", JsonPrimitive(account.dueDate))
        if (account.info.isNotEmpty()) put("info", JsonPrimitive(account.info))
        if (account.tags.isNotEmpty()) {
            put("tags", buildJsonArray {
                account.tags.forEach { add(JsonPrimitive(it)) }
            })
        }
        if (account.createdAt.isNotEmpty()) put("created_at", JsonPrimitive(account.createdAt))
        if (account.updatedAt.isNotEmpty()) put("updated_at", JsonPrimitive(account.updatedAt))
        put("entries", buildJsonArray {
            account.entries.forEach { add(entryToJson(it)) }
        })
    }

    fun documentToJsonObject(accounts: List<Account>): JsonObject = buildJsonObject {
        put("version", JsonPrimitive(LEDGER_SCHEMA_VERSION))
        put("accounts", buildJsonArray {
            accounts.forEach { add(accountToJson(it)) }
        })
    }

    fun serializeDocument(accounts: List<Account>): String {
        val text = prettyJson.encodeToString(JsonObject.serializer(), documentToJsonObject(accounts))
        return if (text.endsWith("\n")) text else "$text\n"
    }
}
