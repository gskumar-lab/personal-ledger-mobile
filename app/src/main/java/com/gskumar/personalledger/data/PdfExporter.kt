package com.gskumar.personalledger.data

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object PdfExporter {
    private const val PAGE_WIDTH = 595   // A4 at 72 dpi
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1F2328")
        textSize = 18f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val h2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1F2328")
        textSize = 12f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#57606A")
        textSize = 9f
    }

    private val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1F2328")
        textSize = 9f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1F2328")
        textSize = 8.5f
    }

    private val gavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CF222E")
        textSize = 8.5f
    }

    private val gotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1A7F37")
        textSize = 8.5f
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D0D7DE")
        strokeWidth = 0.8f
        style = Paint.Style.STROKE
    }

    private val headerBgPaint = Paint().apply {
        color = Color.parseColor("#F6F8FA")
        style = Paint.Style.FILL
    }

    fun exportLedgerPdf(
        outputStream: OutputStream,
        accounts: List<Account>,
        totals: LedgerTotals,
        currency: String
    ) {
        val doc = PdfDocument()
        val state = PageState(doc)
        try {
            val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
            state.canvas.drawText("Ledger Statement", MARGIN, state.y + 16f, titlePaint)
            state.y += 24f
            state.canvas.drawText("Generated $timestamp", MARGIN, state.y + 9f, metaPaint)
            state.y += 18f

            // Summary strip
            val summaryCols = listOf(
                "To receive" to LedgerFormat.formatMinor(totals.toReceiveMinor, currency),
                "To give" to LedgerFormat.formatMinor(totals.toPayMinor, currency),
                "Net balance" to LedgerFormat.formatMinor(totals.netBalanceMinor, currency, true),
                "Pending" to totals.pendingCount.toString(),
                "Settled" to totals.paidCount.toString()
            )
            val colW = CONTENT_WIDTH / summaryCols.size
            val boxH = 34f
            state.canvas.drawRect(MARGIN, state.y, MARGIN + CONTENT_WIDTH, state.y + boxH, headerBgPaint)
            state.canvas.drawRect(MARGIN, state.y, MARGIN + CONTENT_WIDTH, state.y + boxH, borderPaint)
            summaryCols.forEachIndexed { i, (label, value) ->
                val x = MARGIN + i * colW + 6f
                state.canvas.drawText(label, x, state.y + 13f, headerTextPaint)
                state.canvas.drawText(value, x, state.y + 26f, bodyPaint)
                if (i > 0) {
                    val bx = MARGIN + i * colW
                    state.canvas.drawLine(bx, state.y, bx, state.y + boxH, borderPaint)
                }
            }
            state.y += boxH + 16f

            // Accounts table
            state.ensureSpace(40f)
            state.canvas.drawText("Accounts", MARGIN, state.y + 11f, h2Paint)
            state.y += 18f

            val accWidths = floatArrayOf(115f, 68f, 68f, 72f, 62f, 50f, 88f)
            val accHeaders = listOf("Name", "You Gave", "You Got", "Remaining", "Due Date", "Status", "Tags")
            val accRightAlign = booleanArrayOf(false, true, true, true, false, false, false)

            drawTableHeader(state, accWidths, accHeaders, accRightAlign)
            if (accounts.isEmpty()) {
                drawRow(state, floatArrayOf(CONTENT_WIDTH), listOf("No accounts recorded."), booleanArrayOf(false), emptyArray())
            } else {
                for (acc in accounts) {
                    val values = listOf(
                        truncate(acc.name, 20),
                        LedgerFormat.formatMinor(acc.totalGaveMinor(), currency),
                        LedgerFormat.formatMinor(acc.totalGotMinor(), currency),
                        LedgerFormat.formatMinor(acc.remainingMinor(), currency, true),
                        acc.dueDate,
                        if (acc.settled()) "Settled" else "Pending",
                        truncate(acc.tags.joinToString(", "), 14)
                    )
                    val paints = arrayOf(bodyPaint, gavePaint, gotPaint, bodyPaint, bodyPaint, bodyPaint, bodyPaint)
                    drawRow(state, accWidths, values, accRightAlign, paints)
                }
            }

            val totalEntries = accounts.sumOf { it.entries.size }
            if (totalEntries > 0) {
                state.y += 14f
                state.ensureSpace(48f)
                state.canvas.drawText("Transaction History", MARGIN, state.y + 11f, h2Paint)
                state.y += 18f

                val txWidths = floatArrayOf(100f, 64f, 66f, 66f, 72f, 155f)
                val txHeaders = listOf("Account", "Date", "You Gave", "You Got", "Balance", "Description")
                val txRight = booleanArrayOf(false, false, true, true, true, false)

                drawTableHeader(state, txWidths, txHeaders, txRight)
                for (acc in accounts) {
                    var running = 0L
                    for (entry in acc.entries) {
                        running += entry.signedDeltaMinor()
                        val gave = entry.type == EntryType.GAVE
                        val values = listOf(
                            truncate(acc.name, 18),
                            entry.date,
                            if (gave) LedgerFormat.formatMinor(entry.amountMinor, currency) else "",
                            if (!gave) LedgerFormat.formatMinor(entry.amountMinor, currency) else "",
                            LedgerFormat.formatMinor(running, currency, true),
                            truncate(entry.desc, 28)
                        )
                        val paints = arrayOf(bodyPaint, bodyPaint, gavePaint, gotPaint, bodyPaint, bodyPaint)
                        drawRow(state, txWidths, values, txRight, paints)
                    }
                }
            }

            state.finishCurrent()
            doc.writeTo(outputStream)
        } finally {
            doc.close()
        }
    }

    fun exportAccountPdf(
        outputStream: OutputStream,
        account: Account,
        currency: String
    ) {
        val doc = PdfDocument()
        val state = PageState(doc)
        try {
            val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
            state.canvas.drawText("Account Statement — ${account.name}", MARGIN, state.y + 16f, titlePaint)
            state.y += 24f

            val metaParts = mutableListOf("Generated $timestamp")
            val effPhone = account.effectivePhone()
            if (effPhone.isNotEmpty()) metaParts.add("Phone: $effPhone")
            if (account.dueDate.isNotEmpty()) metaParts.add("Due: ${account.dueDate}")
            state.canvas.drawText(metaParts.joinToString(" · "), MARGIN, state.y + 9f, metaPaint)
            state.y += 14f

            if (account.info.isNotEmpty()) {
                state.canvas.drawText("Notes: ${truncate(account.info, 85)}", MARGIN, state.y + 9f, metaPaint)
                state.y += 14f
            }
            state.y += 6f

            val rem = account.remainingMinor()
            val standingText = when {
                rem == 0L -> "Settled"
                rem > 0L -> "They owe you ${LedgerFormat.formatMinor(rem, currency)}"
                else -> "You owe them ${LedgerFormat.formatMinor(-rem, currency)}"
            }

            val summaryCols = listOf(
                Triple("Total You Gave", LedgerFormat.formatMinor(account.totalGaveMinor(), currency), gavePaint),
                Triple("Total You Got", LedgerFormat.formatMinor(account.totalGotMinor(), currency), gotPaint),
                Triple("Net Balance", standingText, bodyPaint)
            )
            val colW = CONTENT_WIDTH / 3f
            val boxH = 36f
            state.canvas.drawRect(MARGIN, state.y, MARGIN + CONTENT_WIDTH, state.y + boxH, headerBgPaint)
            state.canvas.drawRect(MARGIN, state.y, MARGIN + CONTENT_WIDTH, state.y + boxH, borderPaint)
            summaryCols.forEachIndexed { i, (label, value, paint) ->
                val x = MARGIN + i * colW + 8f
                state.canvas.drawText(label, x, state.y + 14f, headerTextPaint)
                state.canvas.drawText(value, x, state.y + 28f, paint)
                if (i > 0) {
                    val bx = MARGIN + i * colW
                    state.canvas.drawLine(bx, state.y, bx, state.y + boxH, borderPaint)
                }
            }
            state.y += boxH + 16f

            state.canvas.drawText("Passbook Entries", MARGIN, state.y + 11f, h2Paint)
            state.y += 18f

            val widths = floatArrayOf(70f, 200f, 80f, 80f, 93f)
            val headers = listOf("Date", "Description", "You Gave", "You Got", "Balance")
            val rightAlign = booleanArrayOf(false, false, true, true, true)
            drawTableHeader(state, widths, headers, rightAlign)

            var running = 0L
            for (entry in account.entries) {
                running += entry.signedDeltaMinor()
                val gave = entry.type == EntryType.GAVE
                val values = listOf(
                    entry.date,
                    truncate(entry.desc, 36),
                    if (gave) LedgerFormat.formatMinor(entry.amountMinor, currency) else "",
                    if (!gave) LedgerFormat.formatMinor(entry.amountMinor, currency) else "",
                    LedgerFormat.formatMinor(running, currency, true)
                )
                val paints = arrayOf(bodyPaint, bodyPaint, gavePaint, gotPaint, bodyPaint)
                drawRow(state, widths, values, rightAlign, paints)
            }

            state.finishCurrent()
            doc.writeTo(outputStream)
        } finally {
            doc.close()
        }
    }

    private fun drawTableHeader(
        state: PageState,
        widths: FloatArray,
        headers: List<String>,
        rightAlign: BooleanArray
    ) {
        val rowH = 20f
        state.ensureSpace(rowH)
        state.canvas.drawRect(MARGIN, state.y, MARGIN + CONTENT_WIDTH, state.y + rowH, headerBgPaint)
        state.canvas.drawRect(MARGIN, state.y, MARGIN + CONTENT_WIDTH, state.y + rowH, borderPaint)
        var x = MARGIN
        headers.forEachIndexed { i, text ->
            val w = widths[i]
            drawCellText(state.canvas, text, x, state.y + 13f, w, rightAlign[i], headerTextPaint)
            if (i > 0) state.canvas.drawLine(x, state.y, x, state.y + rowH, borderPaint)
            x += w
        }
        state.y += rowH
    }

    private fun drawRow(
        state: PageState,
        widths: FloatArray,
        values: List<String>,
        rightAlign: BooleanArray,
        paints: Array<Paint>
    ) {
        val rowH = 18f
        state.ensureSpace(rowH)
        state.canvas.drawRect(MARGIN, state.y, MARGIN + CONTENT_WIDTH, state.y + rowH, borderPaint)
        var x = MARGIN
        values.forEachIndexed { i, text ->
            val w = widths[i]
            val p = paints.getOrElse(i) { bodyPaint }
            drawCellText(state.canvas, text, x, state.y + 12f, w, rightAlign[i], p)
            if (i > 0) state.canvas.drawLine(x, state.y, x, state.y + rowH, borderPaint)
            x += w
        }
        state.y += rowH
    }

    private fun drawCellText(
        canvas: Canvas,
        text: String,
        x: Float,
        baselineY: Float,
        colWidth: Float,
        rightAlign: Boolean,
        paint: Paint
    ) {
        if (text.isEmpty()) return
        val pad = 4f
        if (rightAlign) {
            val textW = paint.measureText(text)
            canvas.drawText(text, x + colWidth - pad - textW, baselineY, paint)
        } else {
            canvas.drawText(text, x + pad, baselineY, paint)
        }
    }

    private fun truncate(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"

    private class PageState(private val doc: PdfDocument) {
        private var pageNumber = 1
        private var page: PdfDocument.Page = startPage(pageNumber)
        var canvas: Canvas = page.canvas
        var y: Float = MARGIN

        private fun startPage(num: Int): PdfDocument.Page {
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, num).create()
            return doc.startPage(info)
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > PAGE_HEIGHT - MARGIN) {
                doc.finishPage(page)
                pageNumber++
                page = startPage(pageNumber)
                canvas = page.canvas
                y = MARGIN
            }
        }

        fun finishCurrent() {
            doc.finishPage(page)
        }
    }
}
