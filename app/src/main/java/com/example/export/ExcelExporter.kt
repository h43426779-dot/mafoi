package com.example.export

import android.content.Context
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
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin OOXML (.xlsx) workbook generator producing a genuine two-sheet
 * Excel file ("Responses" and "Summary") compatible with Microsoft Excel,
 * Google Sheets, LibreOffice Calc, and Apple Numbers.
 */
object ExcelExporter {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    fun exportToCacheFile(
        context: Context,
        form: FormDocument,
        questions: List<QuestionDocument>,
        responses: List<FormResponseDocument>,
    ): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = sanitizeFileName(form.title)
        val file = File(exportDir, "${safeName}_responses.xlsx")
        FileOutputStream(file).use { out ->
            writeWorkbook(out, form, questions, responses)
        }
        return file
    }

    fun writeWorkbook(
        outputStream: OutputStream,
        form: FormDocument,
        questions: List<QuestionDocument>,
        responses: List<FormResponseDocument>,
    ) {
        val sortedQuestions = questions.sortedBy { it.orderIndex }
        val sortedResponses = responses.sortedByDescending { it.submittedAt?.toDate()?.time ?: 0L }

        ZipOutputStream(outputStream).use { zip ->
            zip.putXml("[Content_Types].xml", contentTypesXml())
            zip.putXml("_rels/.rels", rootRelsXml())
            zip.putXml("xl/workbook.xml", workbookXml())
            zip.putXml("xl/_rels/workbook.xml.rels", workbookRelsXml())
            zip.putXml("xl/styles.xml", stylesXml())
            zip.putXml("xl/worksheets/sheet1.xml", responsesSheetXml(sortedQuestions, sortedResponses))
            zip.putXml("xl/worksheets/sheet2.xml", summarySheetXml(form, sortedQuestions, sortedResponses))
        }
    }

    fun sanitizeFileName(raw: String): String =
        raw.trim()
            .replace(Regex("[^a-zA-Z0-9_\\-]+"), "_")
            .trim('_')
            .take(40)
            .ifEmpty { "formforge_export" }

    private fun ZipOutputStream.putXml(entryName: String, content: String) {
        putNextEntry(ZipEntry(entryName))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun escapeXml(input: String): String = buildString(input.length + 16) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n', '\r', '\t' -> append(ch)
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }

    private fun colName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun inlineStrCell(ref: String, value: String, style: Int): String =
        """<c r="$ref" t="inlineStr" s="$style"><is><t xml:space="preserve">${escapeXml(value)}</t></is></c>"""

    private fun numberCell(ref: String, value: Number, style: Int): String =
        """<c r="$ref" s="$style"><v>$value</v></c>"""

    private fun responsesSheetXml(
        questions: List<QuestionDocument>,
        responses: List<FormResponseDocument>,
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")

        // Column definitions
        val totalCols = 4 + questions.size
        append("<cols>")
        append("""<col min="1" max="1" width="8" customWidth="1"/>""")
        append("""<col min="2" max="2" width="20" customWidth="1"/>""")
        append("""<col min="3" max="3" width="22" customWidth="1"/>""")
        append("""<col min="4" max="4" width="26" customWidth="1"/>""")
        for (i in questions.indices) {
            val colIdx = 5 + i
            append("""<col min="$colIdx" max="$colIdx" width="28" customWidth="1"/>""")
        }
        append("</cols>")

        append("<sheetData>")

        // Header Row (Row 1, style = 1 indigo bold white)
        append("""<row r="1" ht="28" customHeight="1">""")
        val headers = mutableListOf("#", "Submitted At", "Respondent", "Email")
        headers.addAll(questions.map { it.title })
        headers.forEachIndexed { c, text ->
            append(inlineStrCell("${colName(c)}1", text, style = 1))
        }
        append("</row>")

        // Data Rows
        responses.forEachIndexed { idx, resp ->
            val rowNum = idx + 2
            val rowStyle = if (idx % 2 == 1) 3 else 2
            append("""<row r="$rowNum">""")
            append(numberCell("${colName(0)}$rowNum", idx + 1, rowStyle))
            val ts = resp.submittedAt?.toDate()?.let { dateFormat.format(it) } ?: "Pending"
            append(inlineStrCell("${colName(1)}$rowNum", ts, rowStyle))
            append(inlineStrCell("${colName(2)}$rowNum", resp.respondentName, rowStyle))
            append(inlineStrCell("${colName(3)}$rowNum", resp.respondentEmail, rowStyle))
            questions.forEachIndexed { qIdx, q ->
                val answer = resp.answers[q.id].orEmpty()
                append(inlineStrCell("${colName(4 + qIdx)}$rowNum", answer, rowStyle))
            }
            append("</row>")
        }

        if (responses.isEmpty()) {
            append("""<row r="2">""")
            append(inlineStrCell("A2", "No responses yet.", style = 2))
            append("</row>")
        }

        append("</sheetData>")
        if (totalCols >= 1) {
            append("""<autoFilter ref="A1:${colName(totalCols - 1)}1"/>""")
        }
        append("</worksheet>")
    }

    private fun summarySheetXml(
        form: FormDocument,
        questions: List<QuestionDocument>,
        responses: List<FormResponseDocument>,
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        append("<cols>")
        append("""<col min="1" max="1" width="38" customWidth="1"/>""")
        append("""<col min="2" max="2" width="22" customWidth="1"/>""")
        append("""<col min="3" max="3" width="16" customWidth="1"/>""")
        append("</cols>")
        append("<sheetData>")

        var row = 1
        append("""<row r="$row" ht="26" customHeight="1">""")
        append(inlineStrCell("A$row", "FormForge Summary Report", style = 1))
        append(inlineStrCell("B$row", "", style = 1))
        append(inlineStrCell("C$row", "", style = 1))
        append("</row>")
        row++

        val metaRows = listOf(
            "Form Title" to form.title,
            "Category" to form.category,
            "Status" to if (form.published) "Published" else "Draft",
            "Total Questions" to questions.size.toString(),
            "Total Responses" to responses.size.toString(),
            "Exported At" to dateFormat.format(Date()),
        )
        metaRows.forEachIndexed { i, (label, value) ->
            val st = if (i % 2 == 1) 3 else 2
            append("""<row r="$row">""")
            append(inlineStrCell("A$row", label, style = 4))
            append(inlineStrCell("B$row", value, style = st))
            append(inlineStrCell("C$row", "", style = st))
            append("</row>")
            row++
        }

        row++ // blank spacer row
        append("""<row r="$row" ht="24" customHeight="1">""")
        append(inlineStrCell("A$row", "Question / Option", style = 1))
        append(inlineStrCell("B$row", "Type / Count", style = 1))
        append(inlineStrCell("C$row", "Share", style = 1))
        append("</row>")
        row++

        questions.forEach { q ->
            val answered = responses.mapNotNull { it.answers[q.id]?.takeIf { s -> s.isNotBlank() } }
            append("""<row r="$row">""")
            append(inlineStrCell("A$row", q.title, style = 4))
            append(inlineStrCell("B$row", "${q.questionType.label} (${answered.size}/${responses.size})", style = 4))
            val pct = if (responses.isNotEmpty()) "${(answered.size * 100) / responses.size}%" else "0%"
            append(inlineStrCell("C$row", pct, style = 4))
            append("</row>")
            row++

            when (q.questionType) {
                QuestionType.MULTIPLE_CHOICE, QuestionType.DROPDOWN -> {
                    q.options.forEach { opt ->
                        val count = answered.count { it == opt }
                        val share = if (answered.isNotEmpty()) "${(count * 100) / answered.size}%" else "0%"
                        append("""<row r="$row">""")
                        append(inlineStrCell("A$row", "  • $opt", style = 2))
                        append(numberCell("B$row", count, style = 2))
                        append(inlineStrCell("C$row", share, style = 2))
                        append("</row>")
                        row++
                    }
                }
                QuestionType.CHECKBOXES -> {
                    q.options.forEach { opt ->
                        val count = answered.count { ans ->
                            ans.split(";").map { it.trim() }.contains(opt)
                        }
                        val share = if (answered.isNotEmpty()) "${(count * 100) / answered.size}%" else "0%"
                        append("""<row r="$row">""")
                        append(inlineStrCell("A$row", "  • $opt", style = 2))
                        append(numberCell("B$row", count, style = 2))
                        append(inlineStrCell("C$row", share, style = 2))
                        append("</row>")
                        row++
                    }
                }
                QuestionType.RATING -> {
                    val nums = answered.mapNotNull { it.toIntOrNull() }
                    val avg = if (nums.isNotEmpty()) String.format(Locale.US, "%.2f / 5", nums.average()) else "N/A"
                    append("""<row r="$row">""")
                    append(inlineStrCell("A$row", "  • Average Rating", style = 2))
                    append(inlineStrCell("B$row", avg, style = 2))
                    append(inlineStrCell("C$row", "${nums.size} votes", style = 2))
                    append("</row>")
                    row++
                }
                else -> Unit
            }
        }

        append("</sheetData></worksheet>")
    }

    private fun contentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Responses" sheetId="1" r:id="rId1"/>
    <sheet name="Summary" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""

    private fun workbookRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="3">
    <font><sz val="11"/><name val="Calibri"/><color rgb="FF0F172A"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/><color rgb="FFFFFFFF"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/><color rgb="FF1E3A8A"/></font>
  </fonts>
  <fills count="5">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1E3A8A"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF7F5F2"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE0E7FF"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFE2E8F0"/></left>
      <right style="thin"><color rgb="FFE2E8F0"/></right>
      <top style="thin"><color rgb="FFE2E8F0"/></top>
      <bottom style="thin"><color rgb="FFE2E8F0"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="5">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="3" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="2" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
  </cellXfs>
</styleSheet>"""
}
