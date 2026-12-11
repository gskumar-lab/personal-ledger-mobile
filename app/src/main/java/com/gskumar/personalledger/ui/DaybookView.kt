package com.gskumar.personalledger.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gskumar.personalledger.data.DaybookRange
import com.gskumar.personalledger.data.DaybookResult
import com.gskumar.personalledger.data.DaybookRow
import com.gskumar.personalledger.data.EntryType
import com.gskumar.personalledger.data.LedgerFormat
import com.gskumar.personalledger.ui.theme.GaveRed
import com.gskumar.personalledger.ui.theme.GotGreen

@Composable
fun DaybookView(
    daybook: DaybookResult,
    typeFilter: String,
    rangeFilter: DaybookRange,
    tagFilter: String,
    searchQuery: String,
    availableTags: List<String>,
    currency: String,
    onFiltersChanged: (String, DaybookRange, String, String) -> Unit,
    onOpenAccount: (String) -> Unit,
    onEditEntry: (DaybookRow) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { onFiltersChanged(typeFilter, rangeFilter, tagFilter, it) },
                placeholder = { Text("Search daybook entries…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onFiltersChanged(typeFilter, rangeFilter, tagFilter, "") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("all" to "All", "gave" to "You Gave", "got" to "You Got").forEach { (key, label) ->
                    FilterChip(
                        selected = typeFilter == key,
                        onClick = { onFiltersChanged(key, rangeFilter, tagFilter, searchQuery) },
                        label = { Text(label) }
                    )
                }
                listOf(
                    DaybookRange.ALL to "Any date",
                    DaybookRange.TODAY to "Today",
                    DaybookRange.DAYS_7 to "7d",
                    DaybookRange.DAYS_30 to "30d",
                    DaybookRange.MONTH to "This month"
                ).forEach { (range, label) ->
                    FilterChip(
                        selected = rangeFilter == range,
                        onClick = { onFiltersChanged(typeFilter, range, tagFilter, searchQuery) },
                        label = { Text(label) }
                    )
                }
            }

            if (availableTags.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = tagFilter.isEmpty(),
                        onClick = { onFiltersChanged(typeFilter, rangeFilter, "", searchQuery) },
                        label = { Text("All tags") }
                    )
                    availableTags.forEach { tag ->
                        FilterChip(
                            selected = tagFilter.equals(tag, ignoreCase = true),
                            onClick = {
                                val next = if (tagFilter.equals(tag, ignoreCase = true)) "" else tag
                                onFiltersChanged(typeFilter, rangeFilter, next, searchQuery)
                            },
                            label = { Text("#$tag") }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${daybook.entries.size} entries",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = "Gave ${LedgerFormat.formatMinor(daybook.totalGaveMinor, currency)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = GaveRed
                    )
                    Text(
                        text = "Got ${LedgerFormat.formatMinor(daybook.totalGotMinor, currency)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = GotGreen
                    )
                    Text(
                        text = "Net ${LedgerFormat.formatMinor(daybook.netMinor, currency, signedPrefix = true)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (daybook.entries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No entries match the current Daybook filters.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(daybook.entries, key = { "${it.accountId}_${it.entry.id}" }) { row ->
                    val isGave = row.entry.type == EntryType.GAVE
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
                                    Text(
                                        text = row.accountName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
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
                                            text = row.dateLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (row.entry.desc.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = row.entry.desc,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = (if (isGave) "− " else "+ ") + LedgerFormat.formatMinor(row.entry.amountMinor, currency),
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
                                TextButton(onClick = { onEditEntry(row) }) { Text("Edit") }
                                TextButton(onClick = { onOpenAccount(row.accountId) }) { Text("Open") }
                            }
                        }
                    }
                }
            }
        }
    }
}
