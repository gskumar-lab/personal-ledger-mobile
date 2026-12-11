package com.gskumar.personalledger.data

import android.content.Context
import android.content.SharedPreferences

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("ledger_app_prefs", Context.MODE_PRIVATE)

    var textSize: Int
        get() = nearestStep(prefs.getInt(KEY_TEXT_SIZE, DEFAULT_TEXT_SIZE))
        set(value) {
            prefs.edit().putInt(KEY_TEXT_SIZE, nearestStep(value)).apply()
        }

    var currency: String
        get() = prefs.getString(KEY_CURRENCY, DEFAULT_CURRENCY)?.trim()?.take(4)
            ?.ifEmpty { DEFAULT_CURRENCY } ?: DEFAULT_CURRENCY
        set(value) {
            val cleaned = value.trim().take(4)
            if (cleaned.isNotEmpty()) {
                prefs.edit().putString(KEY_CURRENCY, cleaned).apply()
            }
        }

    var reminderDays: Int
        get() = prefs.getInt(KEY_REMINDER_DAYS, DEFAULT_REMINDER_DAYS).coerceIn(1, 90)
        set(value) {
            prefs.edit().putInt(KEY_REMINDER_DAYS, value.coerceIn(1, 90)).apply()
        }

    var sortMode: SortMode
        get() = SortMode.normalise(prefs.getString(KEY_SORT_MODE, SortMode.DUE.wireValue))
        set(value) {
            prefs.edit().putString(KEY_SORT_MODE, value.wireValue).apply()
        }

    var autoSync: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SYNC, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_SYNC, value).apply()
        }

    var gitRemoteUrl: String
        get() = prefs.getString(KEY_GIT_REMOTE, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_GIT_REMOTE, value.trim()).apply()
        }

    var gitUsername: String
        get() = prefs.getString(KEY_GIT_USERNAME, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_GIT_USERNAME, value.trim()).apply()
        }

    var gitToken: String
        get() = prefs.getString(KEY_GIT_TOKEN, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_GIT_TOKEN, value.trim()).apply()
        }

    var gitCommitName: String
        get() = prefs.getString(KEY_GIT_COMMIT_NAME, "Personal Ledger").orEmpty().ifEmpty { "Personal Ledger" }
        set(value) {
            prefs.edit().putString(KEY_GIT_COMMIT_NAME, value.trim()).apply()
        }

    var gitCommitEmail: String
        get() = prefs.getString(KEY_GIT_COMMIT_EMAIL, "ledger@localhost").orEmpty().ifEmpty { "ledger@localhost" }
        set(value) {
            prefs.edit().putString(KEY_GIT_COMMIT_EMAIL, value.trim()).apply()
        }

    companion object {
        val TEXT_SIZE_STEPS = listOf(85, 100, 115, 130, 150)
        val CURRENCY_PRESETS = listOf("₹", "$", "€", "£", "¥")
        val REMINDER_PRESETS = listOf(3, 7, 14, 30)

        private const val DEFAULT_TEXT_SIZE = 100
        private const val DEFAULT_CURRENCY = "₹"
        private const val DEFAULT_REMINDER_DAYS = 7

        private const val KEY_TEXT_SIZE = "ui_text_size"
        private const val KEY_CURRENCY = "ledger_currency"
        private const val KEY_REMINDER_DAYS = "ledger_reminder_days"
        private const val KEY_SORT_MODE = "ui_sort_mode"
        private const val KEY_AUTO_SYNC = "sync_automatic"
        private const val KEY_GIT_REMOTE = "git_remote_url"
        private const val KEY_GIT_USERNAME = "git_username"
        private const val KEY_GIT_TOKEN = "git_token"
        private const val KEY_GIT_COMMIT_NAME = "git_commit_name"
        private const val KEY_GIT_COMMIT_EMAIL = "git_commit_email"

        fun nearestStep(percent: Int): Int =
            TEXT_SIZE_STEPS.minBy { kotlin.math.abs(it - percent) }
    }
}
