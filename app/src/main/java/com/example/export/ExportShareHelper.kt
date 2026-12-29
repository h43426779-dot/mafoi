package com.example.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.FormDocument
import com.example.data.FormResponseDocument
import com.example.data.QuestionDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
const val MIME_PDF = "application/pdf"

suspend fun shareExportFile(
    context: Context,
    file: File,
    mimeType: String,
    subject: String,
) {
    withContext(Dispatchers.Main) {
        val authority = "${context.packageName}.fileprovider"
        val uri: Uri = FileProvider.getUriForFile(context, authority, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share $subject").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}

suspend fun writeExcelToUri(
    context: Context,
    uri: Uri,
    form: FormDocument,
    questions: List<QuestionDocument>,
    responses: List<FormResponseDocument>,
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            ExcelExporter.writeWorkbook(out, form, questions, responses)
        } ?: error("Unable to open destination file.")
    }
}

suspend fun writePdfToUri(
    context: Context,
    uri: Uri,
    form: FormDocument,
    questions: List<QuestionDocument>,
    responses: List<FormResponseDocument>,
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            PdfExporter.writePdf(out, form, questions, responses)
        } ?: error("Unable to open destination file.")
    }
}
