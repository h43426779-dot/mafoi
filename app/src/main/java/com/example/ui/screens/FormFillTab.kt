package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.FormDocument
import com.example.data.QuestionDocument
import com.example.data.QuestionType
import com.example.ui.components.parseHexColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun FormFillTab(
    form: FormDocument,
    questions: List<QuestionDocument>,
    answers: Map<String, String>,
    submitted: Boolean,
    busy: Boolean,
    canManage: Boolean,
    onSetAnswer: (questionId: String, value: String) -> Unit,
    onToggleCheckbox: (questionId: String, option: String) -> Unit,
    onSubmit: () -> Unit,
    onSubmitAnother: () -> Unit,
    onGoToAdmin: () -> Unit,
) {
    val accent = parseHexColor(form.accentHex, MaterialTheme.colorScheme.primary)

    if (submitted) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(84.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Response submitted",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(46.dp)
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Response Recorded",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Thank you for completing \"${form.title}\". Your answers have been saved securely.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onSubmitAnother,
                modifier = Modifier
                    .height(50.dp)
                    .testTag("submit_another_button")
            ) {
                Text("Submit Another Response")
            }
        }
        return
    }

    val requiredCount = questions.count { it.required }
    val requiredAnswered = questions.count { it.required && !answers[it.id].isNullOrBlank() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .background(accent)
                    )
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = form.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (form.description.isNotBlank()) {
                            Text(
                                text = form.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (requiredCount > 0) {
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "* Required questions",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "$requiredAnswered / $requiredCount completed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }
                            LinearProgressIndicator(
                                progress = { requiredAnswered.toFloat() / requiredCount.toFloat() },
                                color = accent,
                                trackColor = accent.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }
                }
            }
        }

        if (!form.acceptingResponses) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "This form is currently closed and not accepting new responses.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        if (questions.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "No questions added yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (canManage) {
                                "Switch to the Questions tab to add your first question."
                            } else {
                                "The form owner hasn't added any questions yet."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (canManage) {
                            OutlinedButton(onClick = onGoToAdmin, modifier = Modifier.height(48.dp)) {
                                Text("Add Questions")
                            }
                        }
                    }
                }
            }
        } else {
            itemsIndexed(questions, key = { _, q -> q.id }) { idx, question ->
                QuestionFillCard(
                    index = idx,
                    question = question,
                    value = answers[question.id].orEmpty(),
                    accent = accent,
                    enabled = form.acceptingResponses && !busy,
                    onValueChange = { onSetAnswer(question.id, it) },
                    onToggleCheckbox = { opt -> onToggleCheckbox(question.id, opt) }
                )
            }

            item {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onSubmit,
                    enabled = form.acceptingResponses && !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("submit_form_button")
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (busy) "Submitting..." else "Submit Response",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuestionFillCard(
    index: Int,
    question: QuestionDocument,
    value: String,
    accent: Color,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    onToggleCheckbox: (String) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = "${index + 1}. ${question.title}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (question.required) {
                    Text(
                        text = " *",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (question.description.isNotBlank()) {
                Text(
                    text = question.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            when (question.questionType) {
                QuestionType.SHORT_TEXT -> {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { onValueChange(it.take(500)) },
                        enabled = enabled,
                        singleLine = true,
                        placeholder = { Text("Your answer") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("answer_input_${question.id}")
                    )
                }

                QuestionType.PARAGRAPH -> {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { onValueChange(it.take(2000)) },
                        enabled = enabled,
                        minLines = 3,
                        maxLines = 6,
                        placeholder = { Text("Write a detailed answer...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("answer_input_${question.id}")
                    )
                }

                QuestionType.MULTIPLE_CHOICE -> {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        question.options.forEach { option ->
                            val selected = value == option
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selected) accent.copy(alpha = 0.08f) else Color.Transparent
                                    )
                                    .clickable(enabled = enabled) { onValueChange(option) }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    enabled = enabled,
                                    onClick = { onValueChange(option) }
                                )
                                Text(
                                    text = option,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                        }
                    }
                }

                QuestionType.CHECKBOXES -> {
                    val selectedSet = value.split(";").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        question.options.forEach { option ->
                            val checked = selectedSet.contains(option)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (checked) accent.copy(alpha = 0.08f) else Color.Transparent
                                    )
                                    .clickable(enabled = enabled) { onToggleCheckbox(option) }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    enabled = enabled,
                                    onCheckedChange = { onToggleCheckbox(option) }
                                )
                                Text(
                                    text = option,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                        }
                    }
                }

                QuestionType.DROPDOWN -> {
                    var expanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = expanded && enabled,
                        onExpandedChange = { if (enabled) expanded = it }
                    ) {
                        OutlinedTextField(
                            value = value,
                            onValueChange = {},
                            readOnly = true,
                            enabled = enabled,
                            placeholder = { Text("Select an option") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = expanded && enabled,
                            onDismissRequest = { expanded = false }
                        ) {
                            question.options.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt) },
                                    onClick = {
                                        onValueChange(opt)
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                QuestionType.RATING -> {
                    val rating = value.toIntOrNull() ?: 0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        (1..5).forEach { star ->
                            val active = star <= rating
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) accent else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 3.dp)
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = enabled) { onValueChange(star.toString()) }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = if (active) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                        contentDescription = "Rate $star out of 5",
                                        tint = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "$star",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                QuestionType.DATE -> {
                    var showPicker by remember { mutableStateOf(false) }
                    val pickerState = rememberDatePickerState()
                    val fmt = remember {
                        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }
                    }
                    OutlinedTextField(
                        value = value,
                        onValueChange = {},
                        readOnly = true,
                        enabled = enabled,
                        placeholder = { Text("Pick a date") },
                        trailingIcon = {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = "Choose date")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = enabled) { showPicker = true }
                    )
                    if (showPicker) {
                        DatePickerDialog(
                            onDismissRequest = { showPicker = false },
                            confirmButton = {
                                TextButton(onClick = {
                                    pickerState.selectedDateMillis?.let { millis ->
                                        onValueChange(fmt.format(Date(millis)))
                                    }
                                    showPicker = false
                                }) {
                                    Text("Select")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showPicker = false }) {
                                    Text("Cancel")
                                }
                            }
                        ) {
                            DatePicker(state = pickerState)
                        }
                    }
                }
            }
        }
    }
}
