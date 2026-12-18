package com.gskumar.personalledger.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gskumar.personalledger.data.Account
import com.gskumar.personalledger.data.AppLockType
import com.gskumar.personalledger.data.Entry
import com.gskumar.personalledger.data.EntryType
import com.gskumar.personalledger.data.FilterMode
import com.gskumar.personalledger.data.LedgerFormat
import com.gskumar.personalledger.data.NoticeKind
import com.gskumar.personalledger.data.SortMode
import com.gskumar.personalledger.ui.theme.GaveRed
import com.gskumar.personalledger.ui.theme.GotGreen
import com.gskumar.personalledger.ui.theme.LedgerGold
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

sealed class NotificationLaunchTarget {
    data object Reminders : NotificationLaunchTarget()
    data object Sync : NotificationLaunchTarget()
    data class AccountPassbook(val accountId: String) : NotificationLaunchTarget()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: LedgerViewModel,
    launchTarget: NotificationLaunchTarget? = null,
    onLaunchTargetConsumed: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showMobileDetail by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }

    var paymentTargetAccount by remember { mutableStateOf<Account?>(null) }
    var paymentEditingEntry by remember { mutableStateOf<Entry?>(null) }
    var paymentInitialType by remember { mutableStateOf(EntryType.GOT) }

    var confirmDeleteAccount by remember { mutableStateOf<Account?>(null) }
    var confirmRemoveEntry by remember { mutableStateOf<Pair<Account, Entry>?>(null) }
    var confirmUndo by remember { mutableStateOf(false) }
    var confirmRedo by remember { mutableStateOf(false) }
    var pendingLockedAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var showSetupAppLock by remember { mutableStateOf(false) }

    var showReminders by remember { mutableStateOf(false) }
    var whatsappTarget by remember { mutableStateOf<Account?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showSyncDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    LaunchedEffect(launchTarget) {
        when (launchTarget) {
            is NotificationLaunchTarget.Reminders -> {
                showReminders = true
                onLaunchTargetConsumed()
            }
            is NotificationLaunchTarget.Sync -> {
                showSyncDialog = true
                onLaunchTargetConsumed()
            }
            is NotificationLaunchTarget.AccountPassbook -> {
                viewModel.openAccountInContacts(launchTarget.accountId)
                showMobileDetail = true
                onLaunchTargetConsumed()
            }
            null -> Unit
        }
    }

    var pendingExportFormat by remember { mutableStateOf("summary") }
    var pendingExportAccountId by remember { mutableStateOf<String?>(null) }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            viewModel.writeExportToUri(uri, pendingExportFormat, pendingExportAccountId)
        }
    }

    fun triggerSave(format: String, accountId: String? = null) {
        pendingExportFormat = format
        pendingExportAccountId = accountId
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
        val filename = when (format) {
            "payments" -> "ledger_entries_$stamp.csv"
            "pdf" -> "ledger_statement_$stamp.pdf"
            "account_pdf" -> "ledger_contact_$stamp.pdf"
            else -> "ledger_summary_$stamp.csv"
        }
        saveDocumentLauncher.launch(filename)
    }

    fun triggerShare(format: String, accountId: String? = null) {
        scope.launch {
            val res = viewModel.createShareExportFile(format, accountId)
            res.onSuccess { (uri, mime) ->
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share export"))
            }
        }
    }

    fun runConfirmedAction(title: String, action: () -> Unit) {
        if (state.appLockForConfirmations && state.appLockType != AppLockType.NONE) {
            pendingLockedAction = title to action
        } else {
            action()
        }
    }

    BackHandler(enabled = showMobileDetail && state.activeTab == MainTab.CONTACTS) {
        showMobileDetail = false
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(LedgerGold)
                            )
                            Text("LEDGER", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    },
                    actions = {
                        IconButton(onClick = { confirmUndo = true }, enabled = state.canUndo, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                        }
                        IconButton(onClick = { confirmRedo = true }, enabled = state.canRedo, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                        }
                        val reminderCount = state.totals.overdueCount + state.totals.dueSoonCount
                        IconButton(onClick = { showReminders = true }, modifier = Modifier.size(40.dp)) {
                            BadgedBox(
                                badge = {
                                    if (reminderCount > 0) {
                                        Badge { Text(reminderCount.toString()) }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Notifications, contentDescription = "Reminders")
                            }
                        }
                        IconButton(onClick = { showSyncDialog = true }, modifier = Modifier.size(40.dp)) {
                            Icon(
                                Icons.Default.CloudSync,
                                contentDescription = "Git Sync",
                                tint = when {
                                    state.gitState.conflict || state.gitState.syncError -> GaveRed
                                    state.gitState.hasRemote -> GotGreen
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                        IconButton(onClick = { showExportDialog = true }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.FileDownload, contentDescription = "Export")
                        }
                        IconButton(onClick = { showSettingsDialog = true }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                        }
                    }
                )

                // Header totals strip (3 individual boxes)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeaderTotalItem(
                        label = "TO RECEIVE",
                        value = LedgerFormat.formatMinor(state.totals.toReceiveMinor, state.currency),
                        color = GotGreen,
                        modifier = Modifier.weight(1f)
                    )
                    HeaderTotalItem(
                        label = "TO GIVE",
                        value = LedgerFormat.formatMinor(state.totals.toPayMinor, state.currency),
                        color = GaveRed,
                        modifier = Modifier.weight(1f)
                    )
                    HeaderTotalItem(
                        label = "NET",
                        value = LedgerFormat.formatMinor(state.totals.netBalanceMinor, state.currency, signedPrefix = true),
                        color = if (state.totals.netBalanceMinor >= 0L) GotGreen else GaveRed,
                        modifier = Modifier.weight(1f)
                    )
                }

                TabRow(selectedTabIndex = state.activeTab.ordinal) {
                    Tab(
                        selected = state.activeTab == MainTab.CONTACTS,
                        onClick = { viewModel.setTab(MainTab.CONTACTS) },
                        text = { Text("Contacts (${state.accounts.size})") }
                    )
                    Tab(
                        selected = state.activeTab == MainTab.DAYBOOK,
                        onClick = { viewModel.setTab(MainTab.DAYBOOK) },
                        text = { Text("Daybook") }
                    )
                }
            }
        },
        floatingActionButton = {
            if (state.activeTab == MainTab.CONTACTS && !showMobileDetail) {
                FloatingActionButton(
                    onClick = {
                        editingAccount = null
                        showAccountDialog = true
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add account")
                }
            }
        },
        bottomBar = {
            val notice = state.notice
            if (notice != null) {
                Surface(
                    color = when (notice.kind) {
                        NoticeKind.ERROR -> GaveRed.copy(alpha = 0.14f)
                        NoticeKind.SUCCESS -> GotGreen.copy(alpha = 0.14f)
                        NoticeKind.INFO -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = notice.text,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        if (state.canUndo) {
                            TextButton(onClick = { confirmUndo = true }) { Text("Undo") }
                        }
                        TextButton(onClick = { viewModel.clearNotice() }) { Text("Dismiss") }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.activeTab == MainTab.DAYBOOK) {
                DaybookView(
                    daybook = state.daybook,
                    typeFilter = state.daybookType,
                    rangeFilter = state.daybookRange,
                    tagFilter = state.daybookTag,
                    searchQuery = state.daybookSearch,
                    availableTags = state.totals.availableTags,
                    currency = state.currency,
                    onFiltersChanged = { type, range, tag, search ->
                        viewModel.setDaybookFilters(type, range, tag, search)
                    },
                    onOpenAccount = { id ->
                        viewModel.openAccountInContacts(id)
                        showMobileDetail = true
                    },
                    onEditEntry = { row ->
                        val acc = viewModel.accountById(row.accountId)
                        if (acc != null) {
                            paymentTargetAccount = acc
                            paymentEditingEntry = row.entry
                            paymentInitialType = row.entry.type
                        }
                    }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWide = maxWidth >= 720.dp
                    if (isWide) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                ContactsFilterBar(
                                    state = state,
                                    showSortMenu = showSortMenu,
                                    onToggleSortMenu = { showSortMenu = it },
                                    onFilterChange = { viewModel.setFilterMode(it) },
                                    onTagChange = { viewModel.setTagFilter(it) },
                                    onSortChange = { viewModel.setSortMode(it) },
                                    onSearchChange = { viewModel.setSearchQuery(it) }
                                )
                                AccountListPane(
                                    accounts = state.accounts,
                                    selectedId = state.selectedAccount?.id.orEmpty(),
                                    currency = state.currency,
                                    reminderDays = state.reminderDays,
                                    onSelect = { viewModel.selectAccount(it.id) }
                                )
                            }
                            VerticalDivider()
                            DetailPane(
                                account = state.selectedAccount,
                                currency = state.currency,
                                reminderDays = state.reminderDays,
                                showBackButton = false,
                                onBack = {},
                                onLogEntry = { type ->
                                    state.selectedAccount?.let { acc ->
                                        paymentTargetAccount = acc
                                        paymentEditingEntry = null
                                        paymentInitialType = type
                                    }
                                },
                                onEditAccount = {
                                    editingAccount = state.selectedAccount
                                    showAccountDialog = true
                                },
                                onDeleteAccount = {
                                    confirmDeleteAccount = state.selectedAccount
                                },
                                onWhatsApp = {
                                    whatsappTarget = state.selectedAccount
                                },
                                onExportPdf = {
                                    state.selectedAccount?.let { triggerShare("account_pdf", it.id) }
                                },
                                onEditEntry = { entry ->
                                    state.selectedAccount?.let { acc ->
                                        paymentTargetAccount = acc
                                        paymentEditingEntry = entry
                                        paymentInitialType = entry.type
                                    }
                                },
                                onRemoveEntry = { entry ->
                                    state.selectedAccount?.let { acc ->
                                        confirmRemoveEntry = acc to entry
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    } else {
                        if (showMobileDetail && state.selectedAccount != null) {
                            DetailPane(
                                account = state.selectedAccount,
                                currency = state.currency,
                                reminderDays = state.reminderDays,
                                showBackButton = true,
                                onBack = { showMobileDetail = false },
                                onLogEntry = { type ->
                                    state.selectedAccount?.let { acc ->
                                        paymentTargetAccount = acc
                                        paymentEditingEntry = null
                                        paymentInitialType = type
                                    }
                                },
                                onEditAccount = {
                                    editingAccount = state.selectedAccount
                                    showAccountDialog = true
                                },
                                onDeleteAccount = {
                                    confirmDeleteAccount = state.selectedAccount
                                },
                                onWhatsApp = {
                                    whatsappTarget = state.selectedAccount
                                },
                                onExportPdf = {
                                    state.selectedAccount?.let { triggerShare("account_pdf", it.id) }
                                },
                                onEditEntry = { entry ->
                                    state.selectedAccount?.let { acc ->
                                        paymentTargetAccount = acc
                                        paymentEditingEntry = entry
                                        paymentInitialType = entry.type
                                    }
                                },
                                onRemoveEntry = { entry ->
                                    state.selectedAccount?.let { acc ->
                                        confirmRemoveEntry = acc to entry
                                    }
                                }
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                ContactsFilterBar(
                                    state = state,
                                    showSortMenu = showSortMenu,
                                    onToggleSortMenu = { showSortMenu = it },
                                    onFilterChange = { viewModel.setFilterMode(it) },
                                    onTagChange = { viewModel.setTagFilter(it) },
                                    onSortChange = { viewModel.setSortMode(it) },
                                    onSearchChange = { viewModel.setSearchQuery(it) }
                                )
                                AccountListPane(
                                    accounts = state.accounts,
                                    selectedId = state.selectedAccount?.id.orEmpty(),
                                    currency = state.currency,
                                    reminderDays = state.reminderDays,
                                    onSelect = {
                                        viewModel.selectAccount(it.id)
                                        showMobileDetail = true
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAccountDialog) {
        AccountDialog(
            editingAccount = editingAccount,
            onDismiss = { showAccountDialog = false },
            onSubmit = { name, amount, due, info, phone, tags ->
                val cur = editingAccount
                if (cur == null) {
                    viewModel.addAccount(name, amount, due, info, phone, tags)
                } else {
                    viewModel.updateAccount(cur.id, name, amount, due, info, phone, tags)
                }
            }
        )
    }

    val targetAcc = paymentTargetAccount
    if (targetAcc != null) {
        PaymentDialog(
            account = targetAcc,
            editingEntry = paymentEditingEntry,
            initialType = paymentInitialType,
            currency = state.currency,
            onDismiss = { paymentTargetAccount = null },
            onSubmit = { type, amount, date, desc ->
                val editEntry = paymentEditingEntry
                if (editEntry == null) {
                    viewModel.logEntry(targetAcc.id, type, amount, date, desc)
                } else {
                    viewModel.updateEntry(targetAcc.id, editEntry.id, type, amount, date, desc)
                }
            }
        )
    }

    val delAcc = confirmDeleteAccount
    if (delAcc != null) {
        ConfirmDialog(
            title = "Delete ${delAcc.name}?",
            message = "This removes the account and all ${delAcc.entries.size} entries. You can undo right after.",
            confirmLabel = "Delete",
            onDismiss = { confirmDeleteAccount = null },
            onConfirm = {
                runConfirmedAction("Verify to delete ${delAcc.name}") {
                    viewModel.deleteAccount(delAcc.id)
                    showMobileDetail = false
                }
            }
        )
    }

    val remPair = confirmRemoveEntry
    if (remPair != null) {
        ConfirmDialog(
            title = "Remove entry?",
            message = "Remove ${LedgerFormat.formatMinor(remPair.second.amountMinor, state.currency)} on ${remPair.second.date}?",
            confirmLabel = "Remove",
            onDismiss = { confirmRemoveEntry = null },
            onConfirm = {
                runConfirmedAction("Verify to remove entry") {
                    viewModel.removeEntry(remPair.first.id, remPair.second.id)
                }
            }
        )
    }

    if (confirmUndo) {
        val preview = viewModel.undoPreview()
        if (preview != null) {
            HistoryConfirmDialog(
                preview = preview,
                onDismiss = { confirmUndo = false },
                onConfirm = {
                    runConfirmedAction("Verify to undo") {
                        viewModel.undo()
                    }
                }
            )
        } else {
            confirmUndo = false
        }
    }

    if (confirmRedo) {
        val preview = viewModel.redoPreview()
        if (preview != null) {
            HistoryConfirmDialog(
                preview = preview,
                onDismiss = { confirmRedo = false },
                onConfirm = {
                    runConfirmedAction("Verify to redo") {
                        viewModel.redo()
                    }
                }
            )
        } else {
            confirmRedo = false
        }
    }

    val lockedAction = pendingLockedAction
    if (lockedAction != null && state.appLockType != AppLockType.NONE) {
        VerifyLockDialog(
            title = lockedAction.first,
            lockType = state.appLockType,
            onVerify = { secret -> viewModel.verifyAppLockSecret(secret) },
            onSuccess = lockedAction.second,
            onDismiss = { pendingLockedAction = null }
        )
    }

    if (showSetupAppLock) {
        SetupAppLockDialog(
            onDismiss = { showSetupAppLock = false },
            onConfigured = { type, secret ->
                viewModel.configureAppLock(type, secret)
            }
        )
    }

    if (showReminders) {
        RemindersDialog(
            reminders = state.reminders,
            currency = state.currency,
            reminderDays = state.reminderDays,
            onDismiss = { showReminders = false },
            onLog = { acc ->
                showReminders = false
                paymentTargetAccount = acc
                paymentEditingEntry = null
                paymentInitialType = if (acc.remainingMinor() > 0L) EntryType.GOT else EntryType.GAVE
            },
            onRemind = { acc ->
                showReminders = false
                whatsappTarget = acc
            },
            onOpen = { acc ->
                showReminders = false
                viewModel.openAccountInContacts(acc.id)
                showMobileDetail = true
            }
        )
    }

    val waAcc = whatsappTarget
    if (waAcc != null) {
        WhatsAppDialog(
            account = waAcc,
            defaultMessage = viewModel.whatsappDefaultMessage(waAcc.id),
            onDismiss = { whatsappTarget = null },
            onOpenWhatsApp = { phone, msg ->
                val res = viewModel.buildWhatsappIntent(waAcc.id, phone, msg)
                if (res.isSuccess) {
                    runCatching { context.startActivity(res.getOrThrow()) }
                        .exceptionOrNull()?.message
                } else {
                    res.exceptionOrNull()?.message
                }
            }
        )
    }

    if (showExportDialog) {
        ExportDialog(
            onDismiss = { showExportDialog = false },
            onSaveFormat = { fmt ->
                showExportDialog = false
                triggerSave(fmt)
            },
            onShareFormat = { fmt ->
                showExportDialog = false
                triggerShare(fmt)
            }
        )
    }

    if (showSyncDialog) {
        SyncDialog(
            gitState = state.gitState,
            autoSync = state.autoSync,
            savedUsername = state.gitUsername,
            savedToken = state.gitToken,
            savedCommitName = state.gitCommitName,
            savedCommitEmail = state.gitCommitEmail,
            onAutoSyncChange = { viewModel.setAutoSync(it) },
            onSaveCredentials = { u, t, n, e -> viewModel.saveGitCredentials(u, t, n, e) },
            onSetRemote = { viewModel.addRemote(it) },
            onRemoveRemote = { viewModel.removeRemote() },
            onSyncNow = { msg, remote -> viewModel.syncNow(msg, remote) },
            onUseRemoteData = { viewModel.useRemoteData() },
            onResolveConflict = { viewModel.resolveConflict(it) },
            onDismiss = { showSyncDialog = false }
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            currency = state.currency,
            reminderDays = state.reminderDays,
            textSizePercent = state.textSizePercent,
            notificationsEnabled = state.notificationsEnabled,
            notificationHour = state.notificationHour,
            notifyOverdueOnly = state.notifyOverdueOnly,
            notifySyncAlerts = state.notifySyncAlerts,
            checkingForUpdate = state.checkingForUpdate,
            updateStatusMessage = state.updateStatusMessage,
            appLockType = state.appLockType,
            appLockForConfirmations = state.appLockForConfirmations,
            onCurrencyChange = { viewModel.setCurrency(it) },
            onReminderDaysChange = { viewModel.setReminderDays(it) },
            onTextSizeChange = { viewModel.setTextSize(it) },
            onNotificationsEnabledChange = { viewModel.setNotificationsEnabled(it) },
            onNotificationHourChange = { viewModel.setNotificationHour(it) },
            onNotifyOverdueOnlyChange = { viewModel.setNotifyOverdueOnly(it) },
            onNotifySyncAlertsChange = { viewModel.setNotifySyncAlerts(it) },
            onSendTestNotification = { viewModel.sendTestNotification() },
            onSetupAppLock = { showSetupAppLock = true },
            onDisableAppLock = {
                runConfirmedAction("Verify to disable App Lock") {
                    viewModel.configureAppLock(AppLockType.NONE, "")
                }
            },
            onAppLockForConfirmationsChange = { viewModel.setAppLockForConfirmations(it) },
            onCheckForUpdates = { viewModel.checkForUpdates() },
            onDismiss = { showSettingsDialog = false }
        )
    }

    val availUpdate = state.availableUpdate
    if (availUpdate != null) {
        UpdateDialog(
            update = availUpdate,
            downloading = state.downloadingUpdate,
            progress = state.downloadProgress,
            onDownloadAndInstall = {
                viewModel.downloadAndInstallUpdate(availUpdate) { installIntent ->
                    context.startActivity(installIntent)
                }
            },
            onOpenBrowser = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(availUpdate.releasePageUrl)))
            },
            onDismiss = { viewModel.dismissUpdateDialog() }
        )
    }
}

@Composable
private fun HeaderTotalItem(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontSize = 21.sp,
                lineHeight = 25.sp,
                letterSpacing = (-0.4).sp,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ContactsFilterBar(
    state: LedgerUiState,
    showSortMenu: Boolean,
    onToggleSortMenu: (Boolean) -> Unit,
    onFilterChange: (FilterMode) -> Unit,
    onTagChange: (String) -> Unit,
    onSortChange: (SortMode) -> Unit,
    onSearchChange: (String) -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search name, tag, notes…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )

            Box {
                IconButton(onClick = { onToggleSortMenu(true) }) {
                    Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort order")
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { onToggleSortMenu(false) }
                ) {
                    listOf(
                        SortMode.DUE to "Due date",
                        SortMode.REMAINING to "Remaining balance",
                        SortMode.NAME to "Name",
                        SortMode.NEWEST to "Newest"
                    ).forEach { (mode, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (state.sortMode == mode) "✓ $label" else label,
                                    fontWeight = if (state.sortMode == mode) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSortChange(mode)
                                onToggleSortMenu(false)
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                FilterMode.ALL to "All",
                FilterMode.RECEIVE to "To receive (${state.totals.receiveCount})",
                FilterMode.GIVE to "To give (${state.totals.giveCount})",
                FilterMode.PAID to "Settled (${state.totals.paidCount})",
                FilterMode.OVERDUE to "Overdue (${state.totals.overdueCount})"
            ).forEach { (mode, label) ->
                FilterChip(
                    selected = state.filterMode == mode,
                    onClick = { onFilterChange(mode) },
                    label = { Text(label) }
                )
            }
        }

        if (state.totals.availableTags.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = state.tagFilter.isEmpty(),
                    onClick = { onTagChange("") },
                    label = { Text("All tags") }
                )
                state.totals.availableTags.forEach { tag ->
                    FilterChip(
                        selected = state.tagFilter.equals(tag, ignoreCase = true),
                        onClick = {
                            onTagChange(if (state.tagFilter.equals(tag, ignoreCase = true)) "" else tag)
                        },
                        label = { Text("#$tag") }
                    )
                }
            }
        }
    }
    HorizontalDivider()
}
