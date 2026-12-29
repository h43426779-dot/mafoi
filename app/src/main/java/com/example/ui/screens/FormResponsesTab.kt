package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.FormDocument
import com.example.data.FormResponseDocument
import com.example.data.QuestionDocument
import com.example.data.QuestionType
import com.example.ui.components.parseHexColor
import com.example.ui.theme.CoralPdf
import com.example.ui.theme.TealEmerald
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun FormResponsesTab(
    form: FormDocument,
    questions: List<QuestionDocument>,
    responses: List<FormResponseDocument>,
    onOpenExportSheet: () -> Unit,
    onDeleteResponse: (String) -> Unit,
) {
    val accent = parseHexColor(form.accentHex, MaterialTheme.colorScheme.primary)
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
    var responseToDelete by remember { mutableStateOf<FormResponseDocument?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // KPI Summary Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    label = "Responses",
                    value = responses.size.toString(),
                    accent = accent,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = "Questions",
                    value = questions.size.toString(),
                    accent = TealEmerald,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    label = "Status",
                    value = if (form.acceptingResponses) "Open" else "Closed",
                    accent = if (form.acceptingResponses) TealEmerald else CoralPdf,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Export Bar
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Export Collected Data", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenExportSheet,
                            colors = ButtonDefaults.buttonColors(containerColor = TealEmerald, contentColor = Color.White),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_excel_trigger_button")
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Excel (.xlsx)")
                        }
                        Button(
                            onClick = onOpenExportSheet,
                            colors = ButtonDefaults.buttonColors(containerColor = CoralPdf, contentColor = Color.White),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_pdf_trigger_button")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("PDF (.pdf)")
                        }
                    }
                }
            }
        }

        // Analytics Breakdown Cards
        if (questions.isNotEmpty() && responses.isNotEmpty()) {
            item {
                Text(
                    text = "Question Summary",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            itemsIndexed(questions, key = { _, q -> "stat_${q.id}" }) { idx, q ->
                QuestionAnalyticsCard(
                    index = idx,
                    question = q,
                    responses = responses,
                    accent = accent
                )
            }
        }

        // Individual Responses Section
        item {
            Text(
                text = "Individual Responses (${responses.size})",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (responses.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("No responses yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Submit the form in Fill Form to see live analytics, charts, and Excel/PDF exports.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            itemsIndexed(responses, key = { _, r -> r.id }) { idx, resp ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "#${responses.size - idx} · ${resp.respondentName.ifBlank { "Respondent" }}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                val ts = resp.submittedAt?.toDate()?.let { dateFmt.format(it) } ?: "Just now"
                                Text(
                                    text = listOf(resp.respondentEmail, ts).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { responseToDelete = resp }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Delete response",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        questions.forEach { q ->
                            val ans = resp.answers[q.id].takeUnless { it.isNullOrBlank() } ?: "—"
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = q.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = ans,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    responseToDelete?.let { resp ->
        AlertDialog(
            onDismissRequest = { responseToDelete = null },
            title = { Text("Delete response?") },
            text = { Text("Remove the response from ${resp.respondentName.ifBlank { "this respondent" }}?") },
            confirmButton = {
                Button(
                    onClick = {
                        responseToDelete = null
                        onDeleteResponse(resp.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { responseToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = accent
            )
        }
    }
}

@Composable
private fun QuestionAnalyticsCard(
    index: Int,
    question: QuestionDocument,
    responses: List<FormResponseDocument>,
    accent: Color,
) {
    val answered = responses.mapNotNull { it.answers[question.id]?.takeIf { s -> s.isNotBlank() } }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${index + 1}. ${question.title}",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${question.questionType.label} · ${answered.size} of ${responses.size} answered",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            when (question.questionType) {
                QuestionType.MULTIPLE_CHOICE, QuestionType.DROPDOWN, QuestionType.CHECKBOXES -> {
                    val counts = question.options.map { opt ->
                        opt to answered.count { ans ->
                            if (question.questionType == QuestionType.CHECKBOXES) {
                                ans.split(";").map { it.trim() }.contains(opt)
                            } else {
                                ans == opt
                            }
                        }
                    }
                    val maxCount = (counts.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
                    counts.forEach { (opt, count) ->
                        val pct = if (answered.isNotEmpty()) (count * 100) / answered.size else 0
                        DistributionBarRow(
                            label = opt,
                            countText = "$count ($pct%)",
                            fraction = count.toFloat() / maxCount.toFloat(),
                            barColor = if (question.questionType == QuestionType.CHECKBOXES) TealEmerald else accent
                        )
                    }
                }

                QuestionType.RATING -> {
                    val nums = answered.mapNotNull { it.toIntOrNull() }
                    val avg = if (nums.isNotEmpty()) String.format(Locale.US, "%.2f / 5.0", nums.average()) else "—"
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Average Rating: $avg",
                            style = MaterialTheme.typography.titleSmall,
                            color = accent
                        )
                    }
                    val maxBucket = (1..5).maxOf { star -> nums.count { it == star } }.coerceAtLeast(1)
                    for (star in 5 downTo 1) {
                        val c = nums.count { it == star }
                        DistributionBarRow(
                            label = "$star star${if (star == 1) "" else "s"}",
                            countText = "$c",
                            fraction = c.toFloat() / maxBucket.toFloat(),
                            barColor = TealEmerald
                        )
                    }
                }

                else -> {
                    answered.take(4).forEach { sample ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = sample,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    if (answered.size > 4) {
                        Text(
                            text = "+ ${answered.size - 4} more responses (see full list or export Excel/PDF)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DistributionBarRow(
    label: String,
    countText: String,
    fraction: Float,
    barColor: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = countText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0.03f, 1f))
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(barColor)
                )
            }
        }
    }
}
