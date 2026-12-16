package com.gskumar.personalledger.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.gskumar.personalledger.BuildConfig
import com.gskumar.personalledger.data.AppLockType
import com.gskumar.personalledger.data.ConflictChoice
import com.gskumar.personalledger.data.GitSyncState
import com.gskumar.personalledger.data.SettingsStore
import com.gskumar.personalledger.data.UpdateCheckResult
import com.gskumar.personalledger.notifications.LedgerNotifier
import com.gskumar.personalledger.ui.theme.GaveRed
import com.gskumar.personalledger.ui.theme.GotGreen

@Composable
fun ExportDialog(
    onDismiss: () -> Unit,
    onSaveFormat: (format: String) -> Unit,
    onShareFormat: (format: String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export ledger") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExportRow(
                    title = "Summary CSV",
                    subtitle = "One row per account with totals and tags",
                    onSave = { onSaveFormat("summary") },
                    onShare = { onShareFormat("summary") }
                )
                HorizontalDivider()
                ExportRow(
                    title = "Entries CSV",
                    subtitle = "Every passbook transaction with running balance",
                    onSave = { onSaveFormat("payments") },
                    onShare = { onShareFormat("payments") }
                )
                HorizontalDivider()
                ExportRow(
                    title = "Full PDF Statement",
                    subtitle = "Printable A4 report with accounts & history",
                    onSave = { onSaveFormat("pdf") },
                    onShare = { onShareFormat("pdf") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun ExportRow(
    title: String,
    subtitle: String,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onSave, modifier = Modifier.weight(1f)) { Text("Save") }
            Button(onClick = onShare, modifier = Modifier.weight(1f)) { Text("Share") }
        }
    }
}

@Composable
fun SyncDialog(
    gitState: GitSyncState,
    autoSync: Boolean,
    savedUsername: String,
    savedToken: String,
    savedCommitName: String,
    savedCommitEmail: String,
    onAutoSyncChange: (Boolean) -> Unit,
    onSaveCredentials: (String, String, String, String) -> Unit,
    onSetRemote: (String) -> Unit,
    onRemoveRemote: () -> Unit,
    onSyncNow: (commitMessage: String, remoteOverride: String) -> Unit,
    onUseRemoteData: () -> Unit,
    onResolveConflict: (ConflictChoice) -> Unit,
    onDismiss: () -> Unit
) {
    var remoteUrl by remember(gitState.remoteUrl) { mutableStateOf(gitState.remoteUrl) }
    var username by remember(savedUsername) { mutableStateOf(savedUsername) }
    var token by remember(savedToken) { mutableStateOf(savedToken) }
    var commitName by remember(savedCommitName) { mutableStateOf(savedCommitName) }
    var commitEmail by remember(savedCommitEmail) { mutableStateOf(savedCommitEmail) }
    var commitMsg by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Git Sync (${gitState.branch})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (gitState.syncing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (gitState.statusText.isNotEmpty()) {
                    Text(
                        text = gitState.statusText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (gitState.syncError) GaveRed else GotGreen
                    )
                }

                if (gitState.conflict) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = GaveRed.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Merge conflict in data.json",
                                fontWeight = FontWeight.Bold,
                                color = GaveRed
                            )
                            Text(
                                "Smart 3-way merge could not auto-resolve. Choose which version to keep:",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = { onResolveConflict(ConflictChoice.KEEP_LOCAL) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Keep local") }
                                Button(
                                    onClick = { onResolveConflict(ConflictChoice.KEEP_REMOTE) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Keep remote") }
                            }
                            OutlinedButton(
                                onClick = { onResolveConflict(ConflictChoice.ABORT) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Abort merge") }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-sync after changes")
                    Switch(checked = autoSync, onCheckedChange = onAutoSyncChange)
                }

                OutlinedTextField(
                    value = remoteUrl,
                    onValueChange = { remoteUrl = it },
                    label = { Text("Remote URL (HTTPS)") },
                    placeholder = { Text("https://github.com/user/ledger-data.git") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSetRemote(remoteUrl) },
                        enabled = !gitState.syncing && remoteUrl.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Save remote") }
                    if (gitState.hasRemote) {
                        OutlinedButton(
                            onClick = onRemoveRemote,
                            enabled = !gitState.syncing,
                            modifier = Modifier.weight(1f)
                        ) { Text("Remove", color = GaveRed) }
                    }
                }

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Git username (optional for PAT)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Personal Access Token (PAT)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = commitName,
                        onValueChange = { commitName = it },
                        label = { Text("Author") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = commitEmail,
                        onValueChange = { commitEmail = it },
                        label = { Text("Email") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = commitMsg,
                    onValueChange = { commitMsg = it },
                    label = { Text("Commit message (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onSaveCredentials(username, token, commitName, commitEmail)
                            onSyncNow(commitMsg, remoteUrl)
                        },
                        enabled = !gitState.syncing && !gitState.conflict,
                        modifier = Modifier.weight(1f)
                    ) { Text("Sync now") }
                    OutlinedButton(
                        onClick = {
                            onSaveCredentials(username, token, commitName, commitEmail)
                            onUseRemoteData()
                        },
                        enabled = !gitState.syncing && gitState.hasRemote && !gitState.conflict,
                        modifier = Modifier.weight(1f)
                    ) { Text("Use remote") }
                }

                if (gitState.logText.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 120.dp)
                    ) {
                        Text(
                            text = gitState.logText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(8.dp).verticalScroll(rememberScrollState())
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSaveCredentials(username, token, commitName, commitEmail)
                onDismiss()
            }) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDialog(
    currency: String,
    reminderDays: Int,
    textSizePercent: Int,
    notificationsEnabled: Boolean,
    notificationHour: Int,
    notifyOverdueOnly: Boolean,
    notifySyncAlerts: Boolean,
    checkingForUpdate: Boolean,
    updateStatusMessage: String?,
    appLockType: AppLockType,
    appLockForConfirmations: Boolean,
    onCurrencyChange: (String) -> Unit,
    onReminderDaysChange: (Int) -> Unit,
    onTextSizeChange: (Int) -> Unit,
    onNotificationsEnabledChange: (Boolean) -> Unit,
    onNotificationHourChange: (Int) -> Unit,
    onNotifyOverdueOnlyChange: (Boolean) -> Unit,
    onNotifySyncAlertsChange: (Boolean) -> Unit,
    onSendTestNotification: () -> Unit,
    onSetupAppLock: () -> Unit,
    onDisableAppLock: () -> Unit,
    onAppLockForConfirmationsChange: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var customCurrency by remember(currency) { mutableStateOf(currency) }
    var permissionDeniedNote by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedNote = false
            onNotificationsEnabledChange(true)
        } else {
            permissionDeniedNote = true
            onNotificationsEnabledChange(false)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Currency symbol", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsStore.CURRENCY_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = currency == preset,
                            onClick = {
                                customCurrency = preset
                                onCurrencyChange(preset)
                            },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customCurrency,
                    onValueChange = {
                        customCurrency = it.take(4)
                        if (customCurrency.trim().isNotEmpty()) onCurrencyChange(customCurrency)
                    },
                    label = { Text("Custom symbol") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()
                Text("Upcoming reminder window", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsStore.REMINDER_PRESETS.forEach { days ->
                        FilterChip(
                            selected = reminderDays == days,
                            onClick = { onReminderDaysChange(days) },
                            label = { Text("${days}d") }
                        )
                    }
                }

                HorizontalDivider()
                Text("Notifications", fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable notifications")
                        Text(
                            "Daily digest for due & overdue accounts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = { wantEnabled ->
                            if (!wantEnabled) {
                                permissionDeniedNote = false
                                onNotificationsEnabledChange(false)
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !LedgerNotifier.hasPermission(context)
                            ) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                permissionDeniedNote = false
                                onNotificationsEnabledChange(true)
                            }
                        }
                    )
                }

                if (permissionDeniedNote) {
                    Text(
                        text = "Notification permission was denied. Allow notifications in Android Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GaveRed
                    )
                }

                if (notificationsEnabled) {
                    Text("Daily reminder time", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingsStore.NOTIFICATION_HOUR_PRESETS.forEach { hour ->
                            val label = when {
                                hour == 0 -> "12 AM"
                                hour < 12 -> "$hour AM"
                                hour == 12 -> "12 PM"
                                else -> "${hour - 12} PM"
                            }
                            FilterChip(
                                selected = notificationHour == hour,
                                onClick = { onNotificationHourChange(hour) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text("Notify for", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !notifyOverdueOnly,
                            onClick = { onNotifyOverdueOnlyChange(false) },
                            label = { Text("Overdue & due soon") }
                        )
                        FilterChip(
                            selected = notifyOverdueOnly,
                            onClick = { onNotifyOverdueOnlyChange(true) },
                            label = { Text("Overdue only") }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sync conflict & error alerts", modifier = Modifier.weight(1f))
                        Switch(checked = notifySyncAlerts, onCheckedChange = onNotifySyncAlertsChange)
                    }

                    OutlinedButton(
                        onClick = onSendTestNotification,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Send test notification")
                    }
                }

                HorizontalDivider()
                Text("Text size", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsStore.TEXT_SIZE_STEPS.forEach { pct ->
                        FilterChip(
                            selected = textSizePercent == pct,
                            onClick = { onTextSizeChange(pct) },
                            label = { Text("${pct}%") }
                        )
                    }
                }

                HorizontalDivider()
                Text("Security / App Lock", fontWeight = FontWeight.SemiBold)
                val lockEnabled = appLockType != AppLockType.NONE
                Text(
                    text = if (lockEnabled) "Enabled (${if (appLockType == AppLockType.PIN) "PIN" else "Pattern"})" else "Disabled",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (lockEnabled) GotGreen else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onSetupAppLock,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (lockEnabled) "Change lock" else "Set PIN / Pattern")
                    }
                    if (lockEnabled) {
                        OutlinedButton(
                            onClick = onDisableAppLock,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Disable", color = GaveRed)
                        }
                    }
                }
                if (lockEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Require lock for confirmations", modifier = Modifier.weight(1f))
                        Switch(
                            checked = appLockForConfirmations,
                            onCheckedChange = onAppLockForConfirmationsChange
                        )
                    }
                }

                HorizontalDivider()
                Text("App updates", fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Installed version: v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (checkingForUpdate) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "Checking GitHub Releases…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!updateStatusMessage.isNullOrEmpty()) {
                    val isErr = updateStatusMessage.contains("failed", ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = (if (isErr) GaveRed else GotGreen).copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = updateStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isErr) GaveRed else GotGreen,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                OutlinedButton(
                    onClick = onCheckForUpdates,
                    enabled = !checkingForUpdate,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (checkingForUpdate) "Checking…" else "Check for updates")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun UpdateDialog(
    update: UpdateCheckResult.UpdateAvailable,
    downloading: Boolean,
    progress: Int?,
    onDownloadAndInstall: () -> Unit,
    onOpenBrowser: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = { Text("Update available (${update.latestVersion})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Current: v${update.currentVersion} → Latest: ${update.latestVersion}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = GotGreen
                )
                if (update.releaseNotes.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)
                    ) {
                        Text(
                            text = update.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState())
                        )
                    }
                }
                if (downloading) {
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Downloading APK… $progress%",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text("Downloading APK…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            if (update.apkUrl != null) {
                Button(onClick = onDownloadAndInstall, enabled = !downloading) {
                    Text(if (downloading) "Downloading…" else "Download & Install")
                }
            } else {
                Button(onClick = onOpenBrowser) { Text("Open Release") }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onOpenBrowser, enabled = !downloading) { Text("Release page") }
                TextButton(onClick = onDismiss, enabled = !downloading) { Text("Later") }
            }
        }
    )
}
