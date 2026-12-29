package com.example.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.FormDocument
import com.example.data.FormResponseDocument
import com.example.data.QuestionDocument
import com.example.data.QuestionType
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates a formatted multi-page A4 PDF report with summary KPI cards,
 * horizontal distribution bar charts, and individual response entries.
 */
object PdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2

    private val dateFormat = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US)

    fun exportToCacheFile(
        context: Context,
        form: FormDocument,
        questions: List<QuestionDocument>,
        responses: List<FormResponseDocument>,
    ): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = ExcelExporter.sanitizeFileName(form.title)
        val file = File(exportDir, "${safeName}_report.pdf")
        FileOutputStream(file).use { out ->
            writePdf(out, form, questions, responses)
        }
        return file
    }

    fun writePdf(
        outputStream: OutputStream,
        form: FormDocument,
        questions: List<QuestionDocument>,
        responses: List<FormResponseDocument>,
    ) {
        val sortedQuestions = questions.sortedBy { it.orderIndex }
        val sortedResponses = responses.sortedByDescending { it.submittedAt?.toDate()?.time ?: 0L }

        val pdf = PdfDocument()
        val accentColor = try {
            Color.parseColor(form.accentHex)
        } catch (_: Exception) {
            Color.parseColor("#1E3A8A")
        }
        val slate900 = Color.parseColor("#0F172A")
        val slate600 = Color.parseColor("#475569")
        val slate200 = Color.parseColor("#E2E8F0")
        val paperBg = Color.parseColor("#F7F5F2")
        val teal = Color.parseColor("#0D9488")

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val whiteBody = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0E7FF")
            textSize = 10.5f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slate900
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slate900
            textSize = 9.5f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slate600
            textSize = 8.5f
        }
        val kpiValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slate900
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
            color = slate200
        }

        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas: Canvas = page.canvas
        var y = 0f

        fun drawFooter() {
            strokePaint.color = slate200
            canvas.drawLine(MARGIN, PAGE_HEIGHT - 34f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 34f, strokePaint)
            canvas.drawText("FormForge Report · ${form.title.take(42)}", MARGIN, PAGE_HEIGHT - 20f, mutedPaint)
            val pageText = "Page $pageNumber"
            val pw = mutedPaint.measureText(pageText)
            canvas.drawText(pageText, PAGE_WIDTH - MARGIN - pw, PAGE_HEIGHT - 20f, mutedPaint)
        }

        fun newPage() {
            drawFooter()
            pdf.finishPage(page)
            pageNumber++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            canvas = page.canvas
            fillPaint.color = accentColor
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 6f, fillPaint)
            y = 32f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > PAGE_HEIGHT - 50f) {
                newPage()
            }
        }

        // --- Hero Header Banner ---
        fillPaint.color = accentColor
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 112f, fillPaint)
        canvas.drawText("FORMFORGE · RESPONSE REPORT", MARGIN, 30f, whiteBody)
        val titleLines = wrapText(form.title, titlePaint, CONTENT_WIDTH).take(2)
        var ty = 56f
        titleLines.forEach {
            canvas.drawText(it, MARGIN, ty, titlePaint)
            ty += 24f
        }
        if (form.description.isNotBlank()) {
            val descLine = wrapText(form.description, whiteBody, CONTENT_WIDTH).firstOrNull().orEmpty()
            canvas.drawText(descLine, MARGIN, 98f, whiteBody)
        }
        y = 132f

        // --- KPI Cards ---
        val gap = 12f
        val cardW = (CONTENT_WIDTH - gap * 2) / 3f
        val kpis = listOf(
            Triple("RESPONSES", sortedResponses.size.toString(), "Total collected"),
            Triple("QUESTIONS", sortedQuestions.size.toString(), form.category),
            Triple("EXPORTED", SimpleDateFormat("MMM d", Locale.US).format(Date()), if (form.published) "Published" else "Draft"),
        )
        kpis.forEachIndexed { i, (label, value, sub) ->
            val left = MARGIN + i * (cardW + gap)
            val rect = RectF(left, y, left + cardW, y + 66f)
            fillPaint.color = paperBg
            canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
            canvas.drawRoundRect(rect, 8f, 8f, strokePaint)
            canvas.drawText(label, left + 12f, y + 18f, mutedPaint)
            canvas.drawText(value, left + 12f, y + 42f, kpiValPaint)
            canvas.drawText(sub, left + 12f, y + 56f, mutedPaint)
        }
        y += 88f

        // --- Section 1: Summary & Charts ---
        canvas.drawText("Summary Analytics", MARGIN, y, sectionPaint)
        y += 10f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, strokePaint)
        y += 16f

        sortedQuestions.forEachIndexed { idx, q ->
            val answered = sortedResponses.mapNotNull { it.answers[q.id]?.takeIf { s -> s.isNotBlank() } }
            val extraRows = when (q.questionType) {
                QuestionType.MULTIPLE_CHOICE, QuestionType.CHECKBOXES, QuestionType.DROPDOWN -> q.options.size
                QuestionType.RATING -> 5
                else -> minOf(3, answered.size.coerceAtLeast(1))
            }
            ensureSpace(52f + extraRows * 18f)

            // Card container
            val cardTop = y
            val qTitleLines = wrapText("${idx + 1}. ${q.title}", headingPaint, CONTENT_WIDTH - 24f).take(2)
            var innerY = cardTop + 16f
            qTitleLines.forEach {
                canvas.drawText(it, MARGIN + 12f, innerY, headingPaint)
                innerY += 14f
            }
            canvas.drawText("${q.questionType.label} · ${answered.size} of ${sortedResponses.size} answered", MARGIN + 12f, innerY, mutedPaint)
            innerY += 14f

            when (q.questionType) {
                QuestionType.MULTIPLE_CHOICE, QuestionType.DROPDOWN, QuestionType.CHECKBOXES -> {
                    val maxCount = q.options.maxOfOrNull { opt ->
                        answered.count { ans ->
                            if (q.questionType == QuestionType.CHECKBOXES) {
                                ans.split(";").map { it.trim() }.contains(opt)
                            } else {
                                ans == opt
                            }
                        }
                    }?.coerceAtLeast(1) ?: 1

                    q.options.forEach { opt ->
                        val count = answered.count { ans ->
                            if (q.questionType == QuestionType.CHECKBOXES) {
                                ans.split(";").map { it.trim() }.contains(opt)
                            } else {
                                ans == opt
                            }
                        }
                        val pct = if (answered.isNotEmpty()) (count * 100) / answered.size else 0
                        val label = opt.take(28)
                        canvas.drawText(label, MARGIN + 12f, innerY + 8f, bodyPaint)
                        val barLeft = MARGIN + 185f
                        val barMaxW = CONTENT_WIDTH - 258f
                        fillPaint.color = slate200
                        canvas.drawRoundRect(RectF(barLeft, innerY, barLeft + barMaxW, innerY + 9f), 4f, 4f, fillPaint)
                        if (count > 0) {
                            fillPaint.color = if (q.questionType == QuestionType.CHECKBOXES) teal else accentColor
                            val fillW = (barMaxW * count / maxCount.toFloat()).coerceAtLeast(6f)
                            canvas.drawRoundRect(RectF(barLeft, innerY, barLeft + fillW, innerY + 9f), 4f, 4f, fillPaint)
                        }
                        val stat = "$count ($pct%)"
                        val sw = mutedPaint.measureText(stat)
                        canvas.drawText(stat, PAGE_WIDTH - MARGIN - 12f - sw, innerY + 8f, mutedPaint)
                        innerY += 17f
                    }
                }
                QuestionType.RATING -> {
                    val nums = answered.mapNotNull { it.toIntOrNull() }
                    val avg = if (nums.isNotEmpty()) String.format(Locale.US, "Average: %.2f / 5.0", nums.average()) else "No ratings yet"
                    canvas.drawText(avg, MARGIN + 12f, innerY + 4f, bodyPaint)
                    innerY += 15f
                    val maxBucket = (1..5).maxOf { star -> nums.count { it == star } }.coerceAtLeast(1)
                    for (star in 5 downTo 1) {
                        val c = nums.count { it == star }
                        canvas.drawText("$star star${if (star > 1) "s" else ""}", MARGIN + 12f, innerY + 8f, bodyPaint)
                        val barLeft = MARGIN + 90f
                        val barMaxW = CONTENT_WIDTH - 160f
                        fillPaint.color = slate200
                        canvas.drawRoundRect(RectF(barLeft, innerY, barLeft + barMaxW, innerY + 9f), 4f, 4f, fillPaint)
                        if (c > 0) {
                            fillPaint.color = teal
                            val fw = (barMaxW * c / maxBucket.toFloat()).coerceAtLeast(6f)
                            canvas.drawRoundRect(RectF(barLeft, innerY, barLeft + fw, innerY + 9f), 4f, 4f, fillPaint)
                        }
                        canvas.drawText("$c vote${if (c == 1) "" else "s"}", PAGE_WIDTH - MARGIN - 54f, innerY + 8f, mutedPaint)
                        innerY += 16f
                    }
                }
                else -> {
                    if (answered.isEmpty()) {
                        canvas.drawText("No answers submitted yet.", MARGIN + 12f, innerY + 4f, mutedPaint)
                        innerY += 14f
                    } else {
                        answered.take(3).forEach { sample ->
                            val line = "• " + wrapText(sample, bodyPaint, CONTENT_WIDTH - 32f).firstOrNull().orEmpty()
                            canvas.drawText(line, MARGIN + 12f, innerY + 4f, bodyPaint)
                            innerY += 14f
                        }
                        if (answered.size > 3) {
                            canvas.drawText("+ ${answered.size - 3} more response(s) in Individual Responses below", MARGIN + 12f, innerY + 4f, mutedPaint)
                            innerY += 14f
                        }
                    }
                }
            }

            val cardBottom = innerY + 8f
            strokePaint.color = slate200
            canvas.drawRoundRect(RectF(MARGIN, cardTop, PAGE_WIDTH - MARGIN, cardBottom), 6f, 6f, strokePaint)
            y = cardBottom + 12f
        }

        // --- Section 2: Individual Responses ---
        ensureSpace(48f)
        y += 6f
        canvas.drawText("Individual Responses (${sortedResponses.size})", MARGIN, y, sectionPaint)
        y += 10f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, strokePaint)
        y += 14f

        if (sortedResponses.isEmpty()) {
            canvas.drawText("No responses have been submitted to this form yet.", MARGIN, y + 6f, mutedPaint)
        } else {
            sortedResponses.forEachIndexed { rIdx, resp ->
                val estimatedH = 44f + sortedQuestions.size * 26f
                ensureSpace(minOf(estimatedH, 160f))

                fillPaint.color = paperBg
                canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 26f), 5f, 5f, fillPaint)
                val ts = resp.submittedAt?.toDate()?.let { dateFormat.format(it) } ?: "Pending"
                canvas.drawText("Response #${rIdx + 1} · ${resp.respondentName.ifBlank { "Respondent" }}", MARGIN + 10f, y + 16f, headingPaint)
                val metaText = listOf(resp.respondentEmail, ts).filter { it.isNotBlank() }.joinToString(" · ")
                val mw = mutedPaint.measureText(metaText)
                canvas.drawText(metaText, PAGE_WIDTH - MARGIN - 10f - mw, y + 16f, mutedPaint)
                y += 36f

                sortedQuestions.forEach { q ->
                    val ans = resp.answers[q.id].takeUnless { it.isNullOrBlank() } ?: "—"
                    val wrappedAns = wrapText(ans, bodyPaint, CONTENT_WIDTH - 20f).take(4)
                    ensureSpace(18f + wrappedAns.size * 12f)
                    canvas.drawText(q.title.take(80), MARGIN + 10f, y, mutedPaint)
                    y += 12f
                    wrappedAns.forEach { line ->
                        canvas.drawText(line, MARGIN + 10f, y, bodyPaint)
                        y += 12f
                    }
                    y += 5f
                }
                strokePaint.color = slate200
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, strokePaint)
                y += 14f
            }
        }

        drawFooter()
        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val clean = text.replace("\r", "").trim()
        if (clean.isEmpty()) return listOf("")
        val result = mutableListOf<String>()
        clean.split("\n").forEach { paragraph ->
            val words = paragraph.split(" ")
            var line = ""
            words.forEach { word ->
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    line = candidate
                } else {
                    if (line.isNotEmpty()) result.add(line)
                    line = word
                }
            }
            if (line.isNotEmpty()) result.add(line)
        }
        return result.ifEmpty { listOf("") }
    }
}
