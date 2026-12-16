package com.gskumar.personalledger.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gskumar.personalledger.data.Account
import com.gskumar.personalledger.data.Entry
import com.gskumar.personalledger.data.EntryType
import com.gskumar.personalledger.data.LedgerFormat
import com.gskumar.personalledger.ui.theme.GaveRed
import com.gskumar.personalledger.ui.theme.GotGreen
import com.gskumar.personalledger.ui.theme.OverdueAmber

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailPane(
    account: Account?,
    currency: String,
    reminderDays: Int,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onLogEntry: (EntryType) -> Unit,
    onEditAccount: () -> Unit,
    onDeleteAccount: () -> Unit,
    onWhatsApp: () -> Unit,
    onExportPdf: () -> Unit,
    onEditEntry: (Entry) -> Unit,
    onRemoveEntry: (Entry) -> Unit,
    modifier: Modifier = Modifier
) {
    if (account == null) {
        Box(
            modifier = modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Select an account to view its passbook.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val rem = account.remainingMinor()
    val gave = account.totalGaveMinor()
    val got = account.totalGotMinor()
    val entriesWithRunning = account.entriesWithRunning().reversed()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showBackButton) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val isSettled = account.settled()
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = (if (isSettled) GotGreen else MaterialTheme.colorScheme.primary).copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = if (isSettled) "SETTLED" else "PENDING",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isSettled) GotGreen else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (account.isOverdue()) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = GaveRed.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "OVERDUE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = GaveRed,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        } else if (account.isDueSoon(reminderDays = reminderDays)) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = OverdueAmber.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "DUE SOON",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = OverdueAmber,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    val statusLine = when {
                        rem == 0L -> "Settled"
                        rem > 0L -> "They owe you ${LedgerFormat.formatMinor(rem, currency)}"
                        else -> "You owe them ${LedgerFormat.formatMinor(-rem, currency)}"
                    }
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = when {
                            rem > 0L -> GotGreen
                            rem < 0L -> GaveRed
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = onEditAccount) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit account")
                }
                IconButton(onClick = onDeleteAccount) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete account", tint = GaveRed)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryMiniCard(
                    label = "REMAINING",
                    value = LedgerFormat.formatMinor(rem, currency, signedPrefix = true),
                    color = when {
                        rem > 0L -> GotGreen
                        rem < 0L -> GaveRed
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.weight(1f)
                )
                SummaryMiniCard(
                    label = "YOU GAVE",
                    value = LedgerFormat.formatMinor(gave, currency),
                    color = GaveRed,
                    modifier = Modifier.weight(1f)
                )
                SummaryMiniCard(
                    label = "YOU GOT",
                    value = LedgerFormat.formatMinor(got, currency),
                    color = GotGreen,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val effPhone = account.effectivePhone()
                if (effPhone.isNotEmpty()) {
                    Text(
                        text = "Phone: $effPhone",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (account.dueDate.isNotEmpty()) {
                    val overdue = account.isOverdue()
                    val dueSoon = account.isDueSoon(reminderDays = reminderDays)
                    val dueLabel = when {
                        account.settled() -> "Due date: ${account.dueDate} (Settled)"
                        overdue -> "Overdue: ${account.dueDate}"
                        dueSoon -> "Due soon: ${account.dueDate}"
                        else -> "Due date: ${account.dueDate}"
                    }
                    Text(
                        text = dueLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            overdue -> GaveRed
                            dueSoon -> OverdueAmber
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                if (account.info.isNotEmpty()) {
                    Text(
                        text = "Notes: ${account.info}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (account.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        account.tags.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "#$tag",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onLogEntry(EntryType.GAVE) },
                    colors = ButtonDefaults.buttonColors(containerColor = GaveRed),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("− You Gave")
                }
                Button(
                    onClick = { onLogEntry(EntryType.GOT) },
                    colors = ButtonDefaults.buttonColors(containerColor = GotGreen),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("+ You Got")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onWhatsApp,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("WhatsApp")
                }
                OutlinedButton(
                    onClick = onExportPdf,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Statement PDF")
                }
            }
        }

        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = "PASSBOOK (${account.entries.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold
            )
        }

        items(entriesWithRunning, key = { it.entry.id }) { row ->
            val entry = row.entry
            val isGave = entry.type == EntryType.GAVE
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = (if (isGave) GaveRed else GotGreen).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = if (isGave) "YOU GAVE" else "YOU GOT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isGave) GaveRed else GotGreen,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = entry.date,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (entry.desc.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = entry.desc,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = (if (isGave) "− " else "+ ") + LedgerFormat.formatMinor(entry.amountMinor, currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isGave) GaveRed else GotGreen
                            )
                            Text(
                                text = "Bal: ${LedgerFormat.formatMinor(row.runningBalanceMinor, currency, signedPrefix = true)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { onEditEntry(entry) }) {
                            Text("Edit")
                        }
                        if (account.entries.size > 1) {
                            TextButton(onClick = { onRemoveEntry(entry) }) {
                                Text("Remove", color = GaveRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMiniCard(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}
