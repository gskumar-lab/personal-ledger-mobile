package com.gskumar.personalledger.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gskumar.personalledger.BuildConfig
import com.gskumar.personalledger.data.Account
import com.gskumar.personalledger.data.AppLockHelper
import com.gskumar.personalledger.data.AppLockType
import com.gskumar.personalledger.data.ConflictChoice
import com.gskumar.personalledger.data.DaybookRange
import com.gskumar.personalledger.data.DaybookResult
import com.gskumar.personalledger.data.EntryType
import com.gskumar.personalledger.data.FilterMode
import com.gskumar.personalledger.data.GitCredentials
import com.gskumar.personalledger.data.GitSyncManager
import com.gskumar.personalledger.data.GitSyncState
import com.gskumar.personalledger.data.HistoryPreview
import com.gskumar.personalledger.data.LedgerEngine
import com.gskumar.personalledger.data.LedgerNotice
import com.gskumar.personalledger.data.LedgerTotals
import com.gskumar.personalledger.data.NoticeKind
import com.gskumar.personalledger.data.PdfExporter
import com.gskumar.personalledger.data.SettingsStore
import com.gskumar.personalledger.data.SortMode
import com.gskumar.personalledger.data.UpdateCheckResult
import com.gskumar.personalledger.data.UpdateChecker
import com.gskumar.personalledger.notifications.LedgerNotifier
import com.gskumar.personalledger.notifications.ReminderDigest
import com.gskumar.personalledger.notifications.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

enum class MainTab {
    CONTACTS,
    DAYBOOK
}

data class LedgerUiState(
    val activeTab: MainTab = MainTab.CONTACTS,
    val accounts: List<Account> = emptyList(),
    val selectedAccount: Account? = null,
    val totals: LedgerTotals = LedgerTotals(),
    val reminders: List<Account> = emptyList(),
    val filterMode: FilterMode = FilterMode.ALL,
    val tagFilter: String = "",
    val sortMode: SortMode = SortMode.DUE,
    val searchQuery: String = "",
    val currency: String = "₹",
    val reminderDays: Int = 7,
    val textSizePercent: Int = 100,
    val autoSync: Boolean = true,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val notice: LedgerNotice? = null,
    val dataError: String? = null,
    val daybookType: String = "all",
    val daybookRange: DaybookRange = DaybookRange.ALL,
    val daybookTag: String = "",
    val daybookSearch: String = "",
    val daybook: DaybookResult = DaybookResult(emptyList(), 0L, 0L, 0L),
    val gitState: GitSyncState = GitSyncState(),
    val gitUsername: String = "",
    val gitToken: String = "",
    val gitCommitName: String = "Personal Ledger",
    val gitCommitEmail: String = "ledger@localhost",
    val notificationsEnabled: Boolean = false,
    val notificationHour: Int = 9,
    val notifyOverdueOnly: Boolean = false,
    val notifySyncAlerts: Boolean = true,
    val checkingForUpdate: Boolean = false,
    val updateStatusMessage: String? = null,
    val availableUpdate: UpdateCheckResult.UpdateAvailable? = null,
    val downloadingUpdate: Boolean = false,
    val downloadProgress: Int? = null,
    val appLockType: AppLockType = AppLockType.NONE,
    val appLockForConfirmations: Boolean = false,
    val isAppLocked: Boolean = false
)

class LedgerViewModel(application: Application) : AndroidViewModel(application) {
    private val settings = SettingsStore(application)
    private val dataDir = File(application.filesDir, "ledger-app")
    private val engine = LedgerEngine(dataDir).apply {
        configure(settings.currency, settings.reminderDays, settings.sortMode)
    }
    private val gitSync = GitSyncManager(dataDir)

    private val _uiState = MutableStateFlow(LedgerUiState())
    val uiState: StateFlow<LedgerUiState> = _uiState.asStateFlow()

    init {
        engine.load()
        _uiState.value = _uiState.value.copy(isAppLocked = settings.isAppLockEnabled)
        refreshUiState()
        ReminderScheduler.syncSchedule(application, settings)
        viewModelScope.launch {
            gitSync.refresh()
            gitSync.state.collect { gs ->
                _uiState.value = _uiState.value.copy(gitState = gs)
            }
        }
    }

    private fun refreshUiState() {
        val s = _uiState.value
        val daybookResult = engine.daybook(
            typeFilter = s.daybookType,
            range = s.daybookRange,
            tagFilter = s.daybookTag,
            search = s.daybookSearch
        )
        _uiState.value = s.copy(
            accounts = engine.filteredAccounts(),
            selectedAccount = engine.selectedAccount(),
            totals = engine.totals(),
            reminders = engine.reminders(),
            filterMode = engine.filterMode,
            tagFilter = engine.tagFilter,
            sortMode = engine.sortMode,
            searchQuery = engine.searchQuery,
            currency = engine.currency,
            reminderDays = engine.reminderDays,
            textSizePercent = settings.textSize,
            autoSync = settings.autoSync,
            canUndo = engine.canUndo,
            canRedo = engine.canRedo,
            notice = engine.lastNotice,
            dataError = engine.dataError,
            daybook = daybookResult,
            gitUsername = settings.gitUsername,
            gitToken = settings.gitToken,
            gitCommitName = settings.gitCommitName,
            gitCommitEmail = settings.gitCommitEmail,
            notificationsEnabled = settings.notificationsEnabled,
            notificationHour = settings.notificationHour,
            notifyOverdueOnly = settings.notifyOverdueOnly,
            notifySyncAlerts = settings.notifySyncAlerts,
            appLockType = if (settings.isAppLockEnabled) settings.appLockType else AppLockType.NONE,
            appLockForConfirmations = settings.appLockForConfirmations
        )
    }

    fun setTab(tab: MainTab) {
        _uiState.value = _uiState.value.copy(activeTab = tab)
        refreshUiState()
    }

    fun selectAccount(id: String) {
        engine.select(id)
        refreshUiState()
    }

    fun openAccountInContacts(id: String) {
        engine.select(id)
        _uiState.value = _uiState.value.copy(activeTab = MainTab.CONTACTS)
        refreshUiState()
    }

    fun setFilterMode(mode: FilterMode) {
        engine.setFilterMode(mode)
        refreshUiState()
    }

    fun setTagFilter(tag: String) {
        engine.setTagFilter(tag)
        refreshUiState()
    }

    fun setSortMode(mode: SortMode) {
        settings.sortMode = mode
        engine.setSortMode(mode)
        refreshUiState()
    }

    fun setSearchQuery(query: String) {
        engine.setSearchQuery(query)
        refreshUiState()
    }

    fun setDaybookFilters(
        type: String = _uiState.value.daybookType,
        range: DaybookRange = _uiState.value.daybookRange,
        tag: String = _uiState.value.daybookTag,
        search: String = _uiState.value.daybookSearch
    ) {
        _uiState.value = _uiState.value.copy(
            daybookType = type,
            daybookRange = range,
            daybookTag = tag,
            daybookSearch = search
        )
        refreshUiState()
    }

    fun addAccount(
        name: String,
        amount: String,
        dueDate: String,
        info: String,
        phone: String,
        tagsText: String
    ): String? {
        val err = engine.addAccount(name, amount, dueDate, info, phone, tagsText)
        if (err == null) {
            refreshUiState()
            maybeAutoSync()
        }
        return err
    }

    fun updateAccount(
        id: String,
        name: String,
        amount: String,
        dueDate: String,
        info: String,
        phone: String,
        tagsText: String
    ): String? {
        val err = engine.updateAccount(id, name, amount, dueDate, info, phone, tagsText)
        if (err == null) {
            refreshUiState()
            maybeAutoSync()
        }
        return err
    }

    fun deleteAccount(id: String): String? {
        val err = engine.deleteAccount(id)
        if (err == null) {
            refreshUiState()
            maybeAutoSync()
        }
        return err
    }

    fun logEntry(
        id: String,
        type: EntryType,
        amount: String,
        date: String,
        desc: String
    ): String? {
        val err = engine.logEntry(id, type, amount, date, desc)
        if (err == null) {
            refreshUiState()
            maybeAutoSync()
        }
        return err
    }

    fun updateEntry(
        id: String,
        entryId: String,
        type: EntryType,
        amount: String,
        date: String,
        desc: String
    ): String? {
        val err = engine.updateEntry(id, entryId, type, amount, date, desc)
        if (err == null) {
            refreshUiState()
            maybeAutoSync()
        }
        return err
    }

    fun removeEntry(id: String, entryId: String): String? {
        val err = engine.removeEntry(id, entryId)
        if (err == null) {
            refreshUiState()
            maybeAutoSync()
        }
        return err
    }

    fun undoPreview(): HistoryPreview? = engine.previewUndo()

    fun redoPreview(): HistoryPreview? = engine.previewRedo()

    fun undo() {
        if (engine.undo()) {
            refreshUiState()
            maybeAutoSync()
        }
    }

    fun redo() {
        if (engine.redo()) {
            refreshUiState()
            maybeAutoSync()
        }
    }

    fun reload() {
        engine.load()
        if (engine.dataError == null) {
            engine.setNotice("Reloaded from disk.", NoticeKind.INFO)
        }
        refreshUiState()
    }

    fun clearNotice() {
        _uiState.value = _uiState.value.copy(notice = null)
    }

    fun setCurrency(symbol: String) {
        settings.currency = symbol
        engine.setCurrency(settings.currency)
        refreshUiState()
    }

    fun setReminderDays(days: Int) {
        settings.reminderDays = days
        engine.setReminderDays(settings.reminderDays)
        refreshUiState()
    }

    fun setTextSize(percent: Int) {
        settings.textSize = percent
        refreshUiState()
    }

    fun setAutoSync(enabled: Boolean) {
        settings.autoSync = enabled
        refreshUiState()
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        settings.notificationsEnabled = enabled
        ReminderScheduler.syncSchedule(getApplication(), settings)
        refreshUiState()
    }

    fun setNotificationHour(hour: Int) {
        settings.notificationHour = hour
        ReminderScheduler.syncSchedule(getApplication(), settings)
        refreshUiState()
    }

    fun setNotifyOverdueOnly(overdueOnly: Boolean) {
        settings.notifyOverdueOnly = overdueOnly
        refreshUiState()
    }

    fun setNotifySyncAlerts(enabled: Boolean) {
        settings.notifySyncAlerts = enabled
        refreshUiState()
    }

    fun configureAppLock(type: AppLockType, secret: String) {
        settings.appLockType = type
        settings.appLockHash = if (type == AppLockType.NONE) "" else AppLockHelper.hashSecret(secret)
        if (type == AppLockType.NONE) {
            settings.appLockForConfirmations = false
        }
        _uiState.value = _uiState.value.copy(isAppLocked = false)
        refreshUiState()
    }

    fun setAppLockForConfirmations(enabled: Boolean) {
        settings.appLockForConfirmations = enabled && settings.isAppLockEnabled
        refreshUiState()
    }

    fun verifyAppLockSecret(secret: String): Boolean {
        val ok = AppLockHelper.verifySecret(secret, settings.appLockHash)
        if (ok && _uiState.value.isAppLocked) {
            _uiState.value = _uiState.value.copy(isAppLocked = false)
        }
        return ok
    }

    fun sendTestNotification() {
        val app = getApplication<Application>()
        val digest = ReminderDigest.buildDigest(
            accounts = engine.accountsSnapshot(),
            currency = engine.currency,
            reminderDays = engine.reminderDays,
            overdueOnly = settings.notifyOverdueOnly
        )
        if (digest != null) {
            LedgerNotifier.showDigest(app, digest, engine)
        } else {
            LedgerNotifier.showTestNotification(
                app,
                "Daily digest scheduled for ${formatHourLabel(settings.notificationHour)} (no accounts currently due)."
            )
        }
        engine.setNotice("Test notification sent.", NoticeKind.INFO)
        refreshUiState()
    }

    private fun formatHourLabel(hour: Int): String = when {
        hour == 0 -> "12:00 AM"
        hour < 12 -> "$hour:00 AM"
        hour == 12 -> "12:00 PM"
        else -> "${hour - 12}:00 PM"
    }

    fun checkForUpdates() {
        if (_uiState.value.checkingForUpdate) return
        _uiState.value = _uiState.value.copy(
            checkingForUpdate = true,
            updateStatusMessage = null
        )
        viewModelScope.launch {
            val res = UpdateChecker.checkForUpdate(BuildConfig.VERSION_NAME)
            res.onSuccess { result ->
                when (result) {
                    is UpdateCheckResult.UpToDate -> {
                        val msg = "You're up to date (v${result.currentVersion})."
                        engine.setNotice(msg, NoticeKind.INFO)
                        _uiState.value = _uiState.value.copy(
                            checkingForUpdate = false,
                            updateStatusMessage = msg,
                            notice = engine.lastNotice
                        )
                    }
                    is UpdateCheckResult.UpdateAvailable -> {
                        val msg = "Update available: ${result.latestVersion}"
                        engine.setNotice(msg, NoticeKind.SUCCESS)
                        _uiState.value = _uiState.value.copy(
                            checkingForUpdate = false,
                            updateStatusMessage = msg,
                            availableUpdate = result,
                            notice = engine.lastNotice
                        )
                    }
                }
            }.onFailure { err ->
                val msg = "Update check failed: ${err.message}"
                engine.setNotice(msg, NoticeKind.ERROR)
                _uiState.value = _uiState.value.copy(
                    checkingForUpdate = false,
                    updateStatusMessage = msg,
                    notice = engine.lastNotice
                )
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.value = _uiState.value.copy(
            availableUpdate = null,
            downloadingUpdate = false,
            downloadProgress = null
        )
    }

    fun downloadAndInstallUpdate(
        update: UpdateCheckResult.UpdateAvailable,
        onReadyToInstall: (Intent) -> Unit
    ) {
        val apkUrl = update.apkUrl ?: return
        if (_uiState.value.downloadingUpdate) return
        _uiState.value = _uiState.value.copy(
            downloadingUpdate = true,
            downloadProgress = 0
        )
        viewModelScope.launch {
            val app = getApplication<Application>()
            val target = File(File(app.cacheDir, "exports"), "personal-ledger-update.apk")
            val res = UpdateChecker.downloadApk(apkUrl, target) { pct ->
                _uiState.value = _uiState.value.copy(downloadProgress = pct)
            }
            res.onSuccess { file ->
                _uiState.value = _uiState.value.copy(
                    downloadingUpdate = false,
                    downloadProgress = 100
                )
                val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                onReadyToInstall(installIntent)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    downloadingUpdate = false,
                    downloadProgress = null,
                    updateStatusMessage = "Download failed: ${err.message}"
                )
            }
        }
    }

    fun whatsappDefaultMessage(accountId: String): String = engine.whatsappMessage(accountId)

    fun buildWhatsappIntent(accountId: String, phone: String, message: String): Result<Intent> =
        engine.buildWhatsappUrl(accountId, phone, message).map { url ->
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
        }

    fun accountById(id: String): Account? = engine.accountById(id)

    suspend fun createShareExportFile(format: String, accountId: String? = null): Result<Pair<Uri, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val app = getApplication<Application>()
                val exportDir = File(app.cacheDir, "exports").apply { mkdirs() }
                val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
                val (fileName, mime) = when (format) {
                    "payments" -> "ledger_entries_$stamp.csv" to "text/csv"
                    "pdf" -> "ledger_statement_$stamp.pdf" to "application/pdf"
                    "account_pdf" -> {
                        val acc = accountId?.let { engine.accountById(it) }
                        val slug = acc?.name?.lowercase()?.replace(Regex("[^a-z0-9]+"), "_")
                            ?.trim('_')?.take(32)?.ifEmpty { "contact" } ?: "contact"
                        "ledger_${slug}_$stamp.pdf" to "application/pdf"
                    }
                    else -> "ledger_summary_$stamp.csv" to "text/csv"
                }

                val target = File(exportDir, fileName)
                when (format) {
                    "payments" -> target.writeText(engine.buildEntriesCsv(), StandardCharsets.UTF_8)
                    "pdf" -> target.outputStream().use { out ->
                        PdfExporter.exportLedgerPdf(out, engine.accountsSnapshot(), engine.totals(), engine.currency)
                    }
                    "account_pdf" -> {
                        val acc = accountId?.let { engine.accountById(it) }
                            ?: error("Account no longer exists.")
                        target.outputStream().use { out ->
                            PdfExporter.exportAccountPdf(out, acc, engine.currency)
                        }
                    }
                    else -> target.writeText(engine.buildSummaryCsv(), StandardCharsets.UTF_8)
                }

                val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", target)
                uri to mime
            }
        }

    fun writeExportToUri(uri: Uri, format: String, accountId: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                val resolver = getApplication<Application>().contentResolver
                resolver.openOutputStream(uri)?.use { out ->
                    when (format) {
                        "payments" -> out.write(engine.buildEntriesCsv().toByteArray(StandardCharsets.UTF_8))
                        "pdf" -> PdfExporter.exportLedgerPdf(out, engine.accountsSnapshot(), engine.totals(), engine.currency)
                        "account_pdf" -> {
                            val acc = accountId?.let { engine.accountById(it) }
                                ?: error("Account no longer exists.")
                            PdfExporter.exportAccountPdf(out, acc, engine.currency)
                        }
                        else -> out.write(engine.buildSummaryCsv().toByteArray(StandardCharsets.UTF_8))
                    }
                } ?: error("Could not open destination file.")
            }
            withContext(Dispatchers.Main) {
                if (res.isSuccess) {
                    engine.setNotice("Export saved.", NoticeKind.SUCCESS)
                } else {
                    engine.setNotice("Export failed: ${res.exceptionOrNull()?.message}", NoticeKind.ERROR)
                }
                refreshUiState()
            }
        }
    }

    fun saveGitCredentials(username: String, token: String, commitName: String, commitEmail: String) {
        settings.gitUsername = username
        settings.gitToken = token
        settings.gitCommitName = commitName
        settings.gitCommitEmail = commitEmail
        refreshUiState()
    }

    fun addRemote(url: String) {
        settings.gitRemoteUrl = url
        viewModelScope.launch {
            gitSync.addRemote(url)
        }
    }

    fun removeRemote() {
        settings.gitRemoteUrl = ""
        viewModelScope.launch {
            gitSync.removeRemote()
        }
    }

    fun syncNow(commitMessage: String = "", remoteOverride: String = "") {
        val creds = currentGitCredentials()
        viewModelScope.launch {
            val res = gitSync.sync(
                commitMessage = commitMessage,
                remoteUrlOverride = remoteOverride,
                credentials = creds,
                onDataReloaded = {
                    engine.load()
                    refreshUiState()
                }
            )
            if (res.isSuccess) {
                engine.setNotice(res.getOrNull() ?: "Sync complete.", NoticeKind.SUCCESS)
            } else if (gitSync.state.value.conflict) {
                if (settings.notificationsEnabled && settings.notifySyncAlerts) {
                    LedgerNotifier.showSyncAlert(
                        getApplication(),
                        "Ledger sync conflict",
                        "Merge conflict in data.json. Open Sync to choose which side to keep."
                    )
                }
            } else {
                val errMsg = res.exceptionOrNull()?.message ?: "Sync failed."
                engine.setNotice(errMsg, NoticeKind.ERROR)
                if (settings.notificationsEnabled && settings.notifySyncAlerts) {
                    LedgerNotifier.showSyncAlert(
                        getApplication(),
                        "Ledger sync failed",
                        errMsg
                    )
                }
            }
            refreshUiState()
        }
    }

    fun resolveConflict(choice: ConflictChoice) {
        val creds = currentGitCredentials()
        viewModelScope.launch {
            val res = gitSync.resolveConflict(choice, creds) {
                engine.load()
                refreshUiState()
            }
            if (res.isSuccess) {
                engine.setNotice("Conflict resolved and synced.", NoticeKind.SUCCESS)
            } else {
                engine.setNotice(res.exceptionOrNull()?.message ?: "Conflict resolution failed.", NoticeKind.ERROR)
            }
            refreshUiState()
        }
    }

    fun useRemoteData() {
        val creds = currentGitCredentials()
        viewModelScope.launch {
            val res = gitSync.useRemoteData(creds) {
                engine.load()
                refreshUiState()
            }
            if (res.isSuccess) {
                engine.setNotice(res.getOrNull() ?: "Remote data adopted.", NoticeKind.SUCCESS)
            } else {
                engine.setNotice(res.exceptionOrNull()?.message ?: "Could not adopt remote data.", NoticeKind.ERROR)
            }
            refreshUiState()
        }
    }

    private fun currentGitCredentials(): GitCredentials = GitCredentials(
        username = settings.gitUsername,
        token = settings.gitToken,
        commitName = settings.gitCommitName,
        commitEmail = settings.gitCommitEmail
    )

    private fun maybeAutoSync() {
        if (!settings.autoSync || !gitSync.state.value.hasRemote) return
        syncNow()
    }
}
