package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FormCategory
import com.example.data.FormDocument
import com.example.data.QuestionDocument
import com.example.data.QuestionType
import com.example.ui.components.CreateOrEditFormDialog
import com.example.ui.components.QuestionEditorSheet
import com.example.ui.components.StatusBadge
import com.example.ui.components.parseHexColor

@Composable
fun FormAdminTab(
    form: FormDocument,
    questions: List<QuestionDocument>,
    busy: Boolean,
    onAddQuestion: (title: String, desc: String, type: QuestionType, required: Boolean, options: List<String>) -> Unit,
    onUpdateQuestion: (questionId: String, title: String, desc: String, type: QuestionType, required: Boolean, options: List<String>) -> Unit,
    onDeleteQuestion: (questionId: String) -> Unit,
    onMoveQuestion: (index: Int, delta: Int) -> Unit,
    onTogglePublished: (Boolean) -> Unit,
    onSaveFormSettings: (title: String, desc: String, category: FormCategory, accentHex: String, accepting: Boolean) -> Unit,
    onDeleteForm: () -> Unit,
) {
    val accent = parseHexColor(form.accentHex, MaterialTheme.colorScheme.primary)
    var showAddSheet by remember { mutableStateOf(false) }
    var editingQuestion by remember { mutableStateOf<QuestionDocument?>(null) }
    var questionToDelete by remember { mutableStateOf<QuestionDocument?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showDeleteFormDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Admin Controls Header Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Admin Question Builder", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Add, edit, reorder, or remove questions live.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier.testTag("form_settings_button")
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Form settings")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Published to respondents", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (form.published) "Visible in Fill Forms tab" else "Draft — only visible to you & admins",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = form.published,
                            enabled = !busy,
                            onCheckedChange = onTogglePublished,
                            modifier = Modifier.testTag("publish_form_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { showAddSheet = true },
                            enabled = !busy,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("add_question_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Question")
                        }
                        OutlinedButton(
                            onClick = { showDeleteFormDialog = true },
                            enabled = !busy,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("delete_form_button")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Delete")
                        }
                    }
                }
            }
        }

        if (questions.isEmpty()) {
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
                        Text("No questions yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Tap \"Add Question\" above to build your form.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            itemsIndexed(questions, key = { _, q -> q.id }) { idx, q ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_question_card_${q.id}")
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
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = accent.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = "Q${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                                StatusBadge(
                                    text = q.questionType.label,
                                    bgColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    fgColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (q.required) {
                                    StatusBadge(
                                        text = "Required",
                                        bgColor = MaterialTheme.colorScheme.errorContainer,
                                        fgColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        Text(
                            text = q.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (q.description.isNotBlank()) {
                            Text(
                                text = q.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (q.options.isNotEmpty()) {
                            Text(
                                text = "Options: ${q.options.joinToString(" · ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row {
                                IconButton(
                                    onClick = { onMoveQuestion(idx, -1) },
                                    enabled = idx > 0 && !busy
                                ) {
                                    Icon(
                                        Icons.Rounded.ArrowUpward,
                                        contentDescription = "Move question up"
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveQuestion(idx, 1) },
                                    enabled = idx < questions.lastIndex && !busy
                                ) {
                                    Icon(
                                        Icons.Rounded.ArrowDownward,
                                        contentDescription = "Move question down"
                                    )
                                }
                            }
                            Row {
                                IconButton(
                                    onClick = { editingQuestion = q },
                                    enabled = !busy,
                                    modifier = Modifier.testTag("edit_question_${q.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit question",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { questionToDelete = q },
                                    enabled = !busy,
                                    modifier = Modifier.testTag("delete_question_${q.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Remove question",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showAddSheet) {
        QuestionEditorSheet(
            existingQuestion = null,
            onDismiss = { showAddSheet = false },
            onSave = { title, desc, type, required, options ->
                showAddSheet = false
                onAddQuestion(title, desc, type, required, options)
            }
        )
    }

    editingQuestion?.let { q ->
        QuestionEditorSheet(
            existingQuestion = q,
            onDismiss = { editingQuestion = null },
            onSave = { title, desc, type, required, options ->
                editingQuestion = null
                onUpdateQuestion(q.id, title, desc, type, required, options)
            }
        )
    }

    questionToDelete?.let { q ->
        AlertDialog(
            onDismissRequest = { questionToDelete = null },
            title = { Text("Remove question?") },
            text = { Text("Remove \"${q.title}\" from this form? Existing saved responses will keep their historical data.") },
            confirmButton = {
                Button(
                    onClick = {
                        questionToDelete = null
                        onDeleteQuestion(q.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_question_button")
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { questionToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showSettingsDialog) {
        CreateOrEditFormDialog(
            initialTitle = form.title,
            initialDescription = form.description,
            initialCategory = FormCategory.fromRaw(form.category),
            initialAccentHex = form.accentHex,
            initialPublished = form.published,
            initialAcceptingResponses = form.acceptingResponses,
            isEditMode = true,
            onDismiss = { showSettingsDialog = false },
            onConfirm = { title, desc, category, accentHex, _, accepting ->
                showSettingsDialog = false
                onSaveFormSettings(title, desc, category, accentHex, accepting)
            }
        )
    }

    if (showDeleteFormDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteFormDialog = false },
            title = { Text("Delete this form?") },
            text = { Text("This removes \"${form.title}\" and all its questions permanently.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteFormDialog = false
                        onDeleteForm()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete Form")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteFormDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
