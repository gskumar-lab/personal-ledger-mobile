package com.gskumar.personalledger.ui

import android.app.Activity
import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.gskumar.personalledger.data.Account
import com.gskumar.personalledger.data.Entry
import com.gskumar.personalledger.data.EntryType
import com.gskumar.personalledger.data.HistoryPreview
import com.gskumar.personalledger.data.LedgerFormat
import com.gskumar.personalledger.ui.theme.GaveRed
import com.gskumar.personalledger.ui.theme.GotGreen
import com.gskumar.personalledger.ui.theme.OverdueAmber
import java.time.LocalDate
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountDialog(
    editingAccount: Account?,
    onDismiss: () -> Unit,
    onSubmit: (name: String, amount: String, dueDate: String, info: String, phone: String, tagsText: String) -> String?
) {
    val isEdit = editingAccount != null
    val entries = editingAccount?.entries.orEmpty()
    val canEditAmount = !isEdit || entries.size == 1

    val context = LocalContext.current
    var name by remember(editingAccount) { mutableStateOf(editingAccount?.name.orEmpty()) }
    var isReceive by remember(editingAccount) {
        mutableStateOf(entries.firstOrNull()?.type != EntryType.GOT)
    }
    var amount by remember(editingAccount) {
        mutableStateOf(
            if (isEdit && entries.size == 1) LedgerFormat.minorToPlainText(entries[0].amountMinor) else ""
        )
    }
    var dueDate by remember(editingAccount) { mutableStateOf(editingAccount?.dueDate.orEmpty()) }
    var phone by remember(editingAccount) { mutableStateOf(editingAccount?.phone.orEmpty()) }
    var tags by remember(editingAccount) { mutableStateOf(editingAccount?.tags?.joinToString(", ").orEmpty()) }
    var info by remember(editingAccount) { mutableStateOf(editingAccount?.info.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data ?: return@rememberLauncherForActivityResult
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            runCatching {
                context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val pickedName = cursor.getString(0).orEmpty().trim()
                        val pickedPhone = cursor.getString(1).orEmpty().trim()
                        if (pickedName.isNotEmpty()) name = pickedName
                        if (pickedPhone.isNotEmpty()) phone = LedgerFormat.normalisePhone(pickedPhone)
                        error = null
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(if (isEdit) "Edit account" else "New account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                        contactPickerLauncher.launch(intent)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Contacts, contentDescription = null)
                    Text("  Pick from Mobile Contacts")
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Name") },
                    placeholder = { Text("Person or account name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (canEditAmount) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = isReceive,
                            onClick = { isReceive = true },
                            label = { Text("They owe you (Gave)") }
                        )
                        FilterChip(
                            selected = !isReceive,
                            onClick = { isReceive = false },
                            label = { Text("You owe them (Got)") }
                        )
                    }
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it; error = null },
                        label = { Text("Opening amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = dueDate,
                    onValueChange = { dueDate = it; error = null },
                    label = { Text("Due date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = { dueDate = LocalDate.now().toString() }, label = { Text("Today") })
                    AssistChip(onClick = { dueDate = LocalDate.now().plusDays(7).toString() }, label = { Text("+7d") })
                    AssistChip(onClick = { dueDate = LocalDate.now().plusDays(30).toString() }, label = { Text("+30d") })
                    AssistChip(onClick = { dueDate = "" }, label = { Text("Clear") })
                }

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; error = null },
                    label = { Text("Phone (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (comma-separated)") },
                    placeholder = { Text("rent, friend") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = info,
                    onValueChange = { info = it },
                    label = { Text("Notes (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                if (error != null) {
                    Text(
                        text = error!!,
                        color = GaveRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val signedAmount = if (!canEditAmount) {
                    ""
                } else {
                    val trimmedAmt = amount.trim()
                    if (trimmedAmt.isEmpty()) ""
                    else if (!isReceive && !trimmedAmt.startsWith("-")) "-$trimmedAmt"
                    else trimmedAmt
                }
                val err = onSubmit(name, signedAmount, dueDate, info, phone, tags)
                if (err != null) error = err else onDismiss()
            }) {
                Text(if (isEdit) "Save" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentDialog(
    account: Account,
    editingEntry: Entry?,
    initialType: EntryType,
    currency: String,
    onDismiss: () -> Unit,
    onSubmit: (type: EntryType, amount: String, date: String, desc: String) -> String?
) {
    val isEdit = editingEntry != null
    var payType by remember(editingEntry, initialType) {
        mutableStateOf(editingEntry?.type ?: initialType)
    }
    var amountText by remember(editingEntry) {
        mutableStateOf(editingEntry?.let { LedgerFormat.minorToPlainText(it.amountMinor) }.orEmpty())
    }
    var dateText by remember(editingEntry) {
        mutableStateOf(editingEntry?.date ?: LocalDate.now().toString())
    }
    var descText by remember(editingEntry) { mutableStateOf(editingEntry?.desc.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    val currentBalanceMinor = account.remainingMinor()
    val previousDeltaMinor = editingEntry?.signedDeltaMinor() ?: 0L
    val baseBalanceMinor = currentBalanceMinor - previousDeltaMinor
    val typedMinor = LedgerFormat.parseAmountText(amountText)?.takeIf { it > 0L } ?: 0L
    val deltaMinor = if (payType == EntryType.GAVE) typedMinor else -typedMinor
    val projectedMinor = baseBalanceMinor + deltaMinor
    val settles = typedMinor > 0L && projectedMinor == 0L
    val flips = baseBalanceMinor != 0L && projectedMinor != 0L &&
        ((baseBalanceMinor > 0L && projectedMinor < 0L) || (baseBalanceMinor < 0L && projectedMinor > 0L))

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(if (isEdit) "Edit entry · ${account.name}" else "Log entry · ${account.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = payType == EntryType.GAVE,
                        onClick = { payType = EntryType.GAVE },
                        label = { Text("− You Gave") }
                    )
                    FilterChip(
                        selected = payType == EntryType.GOT,
                        onClick = { payType = EntryType.GOT },
                        label = { Text("+ You Got") }
                    )
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; error = null },
                    label = { Text("Amount ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (baseBalanceMinor != 0L) {
                        AssistChip(
                            onClick = {
                                payType = if (baseBalanceMinor > 0L) EntryType.GOT else EntryType.GAVE
                                amountText = LedgerFormat.minorToPlainText(abs(baseBalanceMinor))
                            },
                            label = { Text("Settle full balance") }
                        )
                    }
                    AssistChip(
                        onClick = { dateText = LocalDate.now().toString() },
                        label = { Text("Today") }
                    )
                }

                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it; error = null },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = descText,
                    onValueChange = { descText = it },
                    label = { Text("Description (optional)") },
                    placeholder = { Text("UPI, cash, dinner…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // AFTER THIS live preview
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        val badge = when {
                            settles -> " · SETTLES"
                            flips -> " · FLIPS WHO OWES"
                            else -> ""
                        }
                        Text(
                            text = "AFTER THIS$badge",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                settles -> GotGreen
                                flips -> OverdueAmber
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        val afterText = when {
                            projectedMinor == 0L -> "Settled (${currency}0)"
                            projectedMinor > 0L -> "They owe you ${LedgerFormat.formatMinor(projectedMinor, currency)}"
                            else -> "You owe them ${LedgerFormat.formatMinor(-projectedMinor, currency)}"
                        }
                        Text(
                            text = afterText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                projectedMinor > 0L -> GotGreen
                                projectedMinor < 0L -> GaveRed
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }

                if (error != null) {
                    Text(text = error!!, color = GaveRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = onSubmit(payType, amountText, dateText, descText)
                    if (err != null) error = err else onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (payType == EntryType.GAVE) GaveRed else GotGreen
                )
            ) {
                Text(if (isEdit) "Save" else "Record")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RemindersDialog(
    reminders: List<Account>,
    currency: String,
    reminderDays: Int,
    onDismiss: () -> Unit,
    onLog: (Account) -> Unit,
    onRemind: (Account) -> Unit,
    onOpen: (Account) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reminders (within ${reminderDays}d)") },
        text = {
            if (reminders.isEmpty()) {
                Text("No overdue or upcoming accounts.")
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(reminders, key = { it.id }) { acc ->
                        val rem = acc.remainingMinor()
                        val overdue = acc.isOverdue()
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(acc.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        LedgerFormat.formatMinor(rem, currency, signedPrefix = true),
                                        fontWeight = FontWeight.Bold,
                                        color = if (rem > 0L) GotGreen else GaveRed
                                    )
                                }
                                Text(
                                    text = if (overdue) "Overdue · ${acc.dueDate}" else "Due ${acc.dueDate}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (overdue) GaveRed else OverdueAmber
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = { onLog(acc) }) { Text("Log") }
                                    TextButton(onClick = { onRemind(acc) }) { Text("Remind") }
                                    TextButton(onClick = { onOpen(acc) }) { Text("Open") }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun WhatsAppDialog(
    account: Account,
    defaultMessage: String,
    onDismiss: () -> Unit,
    onOpenWhatsApp: (phone: String, message: String) -> String?
) {
    val clipboard = LocalClipboardManager.current
    var phone by remember(account) { mutableStateOf(account.effectivePhone()) }
    var message by remember(account, defaultMessage) { mutableStateOf(defaultMessage) }
    var error by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text("WhatsApp reminder · ${account.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; error = null },
                    label = { Text("Phone (with country code)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it; error = null },
                    label = { Text("Message") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(message))
                        copied = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (copied) "Copied!" else "Copy message")
                }
                if (error != null) {
                    Text(text = error!!, color = GaveRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val err = onOpenWhatsApp(phone, message)
                if (err != null) error = err else onDismiss()
            }) {
                Text("Open WhatsApp")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "Delete",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = { onConfirm(); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = GaveRed)
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun HistoryConfirmDialog(
    preview: HistoryPreview,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(if (preview.isRedo) "Confirm Redo" else "Confirm Undo") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "ACTION",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = preview.whatItDoes,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Affects: ${preview.whoItAffects}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "HOW IT AFFECTS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    preview.changes.forEach { line ->
                        Text(
                            text = "• $line",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = GotGreen.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "RESULT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = GotGreen
                        )
                        preview.resultLines.forEach { res ->
                            Text(
                                text = res,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(); onDismiss() }) {
                Text(if (preview.isRedo) "Redo" else "Undo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
