package com.gskumar.personalledger.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.gskumar.personalledger.data.AppLockHelper
import com.gskumar.personalledger.data.AppLockType
import com.gskumar.personalledger.ui.theme.GaveRed
import com.gskumar.personalledger.ui.theme.LedgerGold
import kotlin.math.hypot

@Composable
fun PinPad(
    pin: String,
    onPinChange: (String) -> Unit,
    onSubmit: () -> Unit,
    errorText: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 340.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val dots = maxOf(4, pin.length)
            for (i in 0 until dots) {
                val filled = i < pin.length
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            if (filled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        )
                )
            }
        }

        if (!errorText.isNullOrEmpty()) {
            Text(text = errorText, color = GaveRed, style = MaterialTheme.typography.bodySmall)
        }

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("DEL", "0", "OK")
        )
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                row.forEach { key ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (key == "OK") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .height(60.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                when (key) {
                                    "DEL" -> if (pin.isNotEmpty()) onPinChange(pin.dropLast(1))
                                    "OK" -> onSubmit()
                                    else -> if (pin.length < 6) onPinChange(pin + key)
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            when (key) {
                                "DEL" -> Icon(
                                    Icons.AutoMirrored.Filled.Backspace,
                                    contentDescription = "Delete",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                "OK" -> Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Confirm",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                                else -> Text(
                                    text = key,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PatternGrid(
    onPatternComplete: (String) -> Unit,
    errorText: String? = null,
    modifier: Modifier = Modifier
) {
    val selected = remember { mutableStateListOf<Int>() }
    var dragPos by remember { mutableStateOf<Offset?>(null) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val outlineColor = MaterialTheme.colorScheme.outline

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!errorText.isNullOrEmpty()) {
            Text(text = errorText, color = GaveRed, style = MaterialTheme.typography.bodySmall)
        } else {
            Text(
                text = "Connect at least 4 dots",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        BoxWithConstraints(
            modifier = modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val gridSize = minOf(maxWidth, 280.dp)
            Canvas(
                modifier = Modifier
                    .size(gridSize)
                    .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { start ->
                            selected.clear()
                            dragPos = start
                            val hit = hitTestNode(start, size.width.toFloat(), size.height.toFloat())
                            if (hit != null) selected.add(hit)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val pos = change.position
                            dragPos = pos
                            val hit = hitTestNode(pos, size.width.toFloat(), size.height.toFloat())
                            if (hit != null && hit !in selected) {
                                selected.add(hit)
                            }
                        },
                        onDragEnd = {
                            dragPos = null
                            if (selected.isNotEmpty()) {
                                val encoded = AppLockHelper.encodePattern(selected.toList())
                                selected.clear()
                                onPatternComplete(encoded)
                            }
                        },
                        onDragCancel = {
                            dragPos = null
                            selected.clear()
                        }
                    )
                }
        ) {
            val centers = (0..8).map { nodeCenter(it, size.width, size.height) }

            // Lines between selected nodes
            for (i in 0 until selected.size - 1) {
                drawLine(
                    color = primaryColor,
                    start = centers[selected[i]],
                    end = centers[selected[i + 1]],
                    strokeWidth = 8f,
                    cap = StrokeCap.Round
                )
            }
            val last = selected.lastOrNull()
            val curDrag = dragPos
            if (last != null && curDrag != null) {
                drawLine(
                    color = primaryColor.copy(alpha = 0.6f),
                    start = centers[last],
                    end = curDrag,
                    strokeWidth = 6f,
                    cap = StrokeCap.Round
                )
            }

            // 9 nodes
            centers.forEachIndexed { idx, center ->
                val isSelected = idx in selected
                drawCircle(
                    color = if (isSelected) primaryColor.copy(alpha = 0.25f) else outlineColor.copy(alpha = 0.2f),
                    radius = if (isSelected) 28f else 22f,
                    center = center
                )
                drawCircle(
                    color = if (isSelected) primaryColor else outlineColor,
                    radius = if (isSelected) 12f else 9f,
                    center = center
                )
            }
        }
        }
    }
}

private fun nodeCenter(index: Int, width: Float, height: Float): Offset {
    val col = index % 3
    val row = index / 3
    val stepX = width / 3f
    val stepY = height / 3f
    return Offset(stepX * col + stepX / 2f, stepY * row + stepY / 2f)
}

private fun hitTestNode(pos: Offset, width: Float, height: Float): Int? {
    val threshold = minOf(width, height) / 7.5f
    for (i in 0..8) {
        val c = nodeCenter(i, width, height)
        if (hypot((pos.x - c.x).toDouble(), (pos.y - c.y).toDouble()) <= threshold) {
            return i
        }
    }
    return null
}

@Composable
fun AppLockScreen(
    lockType: AppLockType,
    onVerify: (String) -> Boolean
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(LedgerGold),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Personal Ledger Locked",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (lockType == AppLockType.PIN) "Enter your PIN to unlock" else "Draw your pattern to unlock",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(28.dp))

            if (lockType == AppLockType.PIN) {
                PinPad(
                    pin = pin,
                    onPinChange = { pin = it; error = null },
                    onSubmit = {
                        if (!onVerify(pin)) {
                            error = "Incorrect PIN. Try again."
                            pin = ""
                        }
                    },
                    errorText = error
                )
            } else {
                PatternGrid(
                    onPatternComplete = { pattern ->
                        if (!onVerify(pattern)) {
                            error = "Incorrect pattern. Try again."
                        } else {
                            error = null
                        }
                    },
                    errorText = error
                )
            }
        }
    }
}

@Composable
fun SetupAppLockDialog(
    onDismiss: () -> Unit,
    onConfigured: (AppLockType, String) -> Unit
) {
    var lockType by remember { mutableStateOf(AppLockType.PIN) }
    var firstSecret by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = {
            Text(
                if (firstSecret == null) "Set up App Lock"
                else "Confirm ${if (lockType == AppLockType.PIN) "PIN" else "Pattern"}"
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (firstSecret == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = lockType == AppLockType.PIN,
                            onClick = { lockType = AppLockType.PIN; pin = ""; error = null },
                            label = { Text("PIN (4–6 digits)") }
                        )
                        FilterChip(
                            selected = lockType == AppLockType.PATTERN,
                            onClick = { lockType = AppLockType.PATTERN; pin = ""; error = null },
                            label = { Text("Pattern") }
                        )
                    }
                }

                if (lockType == AppLockType.PIN) {
                    PinPad(
                        pin = pin,
                        onPinChange = { pin = it; error = null },
                        onSubmit = {
                            if (!AppLockHelper.isValidPin(pin)) {
                                error = "Enter 4 to 6 digits."
                            } else if (firstSecret == null) {
                                firstSecret = pin
                                pin = ""
                                error = null
                            } else if (pin != firstSecret) {
                                error = "PINs did not match. Try again."
                                pin = ""
                            } else {
                                onConfigured(AppLockType.PIN, pin)
                                onDismiss()
                            }
                        },
                        errorText = error
                    )
                } else {
                    PatternGrid(
                        onPatternComplete = { encoded ->
                            val nodes = encoded.split("-").mapNotNull { it.toIntOrNull() }
                            if (!AppLockHelper.isValidPattern(nodes)) {
                                error = "Connect at least 4 dots."
                            } else if (firstSecret == null) {
                                firstSecret = encoded
                                error = null
                            } else if (encoded != firstSecret) {
                                error = "Patterns did not match. Draw again."
                            } else {
                                onConfigured(AppLockType.PATTERN, encoded)
                                onDismiss()
                            }
                        },
                        errorText = error
                    )
                }
            }
        },
        confirmButton = {
            if (firstSecret != null) {
                TextButton(onClick = { firstSecret = null; pin = ""; error = null }) {
                    Text("Start over")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun VerifyLockDialog(
    title: String,
    lockType: AppLockType,
    onVerify: (String) -> Boolean,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (lockType == AppLockType.PIN) "Enter PIN to confirm" else "Draw pattern to confirm",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (lockType == AppLockType.PIN) {
                    PinPad(
                        pin = pin,
                        onPinChange = { pin = it; error = null },
                        onSubmit = {
                            if (onVerify(pin)) {
                                onSuccess()
                                onDismiss()
                            } else {
                                error = "Incorrect PIN."
                                pin = ""
                            }
                        },
                        errorText = error
                    )
                } else {
                    PatternGrid(
                        onPatternComplete = { encoded ->
                            if (onVerify(encoded)) {
                                onSuccess()
                                onDismiss()
                            } else {
                                error = "Incorrect pattern."
                            }
                        },
                        errorText = error
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
