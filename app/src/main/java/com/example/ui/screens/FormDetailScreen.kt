package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.FormDocument
import com.example.data.FormResponseDocument
import com.example.data.QuestionDocument
import com.example.data.UiState
import com.example.export.ExcelExporter
import com.example.export.MIME_PDF
import com.example.export.MIME_XLSX
import com.example.export.PdfExporter
import com.example.export.shareExportFile
import com.example.export.writeExcelToUri
import com.example.export.writePdfToUri
import com.example.ui.FormDetailTab
import com.example.ui.FormDetailViewModel
import com.example.ui.components.ExportBottomSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormDetailScreen(
    viewModel: FormDetailViewModel,
    currentUserId: String,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val formState by viewModel.formState.collectAsStateWithLifecycle()
    val questionsState by viewModel.questionsState.collectAsStateWithLifecycle()
    val responsesState by viewModel.responsesState.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val answers by viewModel.answers.collectAsStateWithLifecycle()
    val submitted by viewModel.submitted.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    var showExportSheet by remember { mutableStateOf(false) }

    val form: FormDocument? = (formState as? UiState.Success)?.data
    val questions: List<QuestionDocument> = (questionsState as? UiState.Success)?.data.orEmpty()
    val responses: List<FormResponseDocument> = (responsesState as? UiState.Success)?.data.orEmpty()
    val canManage = form != null && (form.ownerId == currentUserId || isAdmin)

    // SAF Save Excel launcher
    val saveExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(MIME_XLSX)
    ) { uri ->
        if (uri != null && form != null) {
            scope.launch {
                val res = writeExcelToUri(context, uri, form, questions, responses)
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) "Excel workbook saved." else "Could not save Excel file."
                )
            }
        }
    }

    // SAF Save PDF launcher
    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(MIME_PDF)
    ) { uri ->
        if (uri != null && form != null) {
            scope.launch {
                val res = writePdfToUri(context, uri, form, questions, responses)
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) "PDF report saved." else "Could not save PDF file."
                )
            }
        }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to forms"
                        )
                    }
                },
                title = {
                    Text(
                        text = form?.title ?: "Form",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    if (canManage) {
                        IconButton(
                            onClick = { showExportSheet = true },
                            modifier = Modifier.testTag("top_export_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FileDownload,
                                contentDescription = "Export responses to Excel or PDF"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (formState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = (formState as UiState.Error).message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
                is UiState.Success -> {
                    if (form == null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Form not found or removed.", style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        val tabs = if (canManage) FormDetailTab.entries else listOf(FormDetailTab.FILL)
                        val activeTab = if (tabs.contains(selectedTab)) selectedTab else FormDetailTab.FILL

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp)
                        ) {
                            if (tabs.size > 1) {
                                TabRow(
                                    selectedTabIndex = tabs.indexOf(activeTab),
                                    containerColor = MaterialTheme.colorScheme.background,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    tabs.forEach { tab ->
                                        Tab(
                                            selected = activeTab == tab,
                                            onClick = { viewModel.selectTab(tab) },
                                            text = {
                                                val label = if (tab == FormDetailTab.RESPONSES) {
                                                    "Responses (${responses.size})"
                                                } else {
                                                    tab.label
                                                }
                                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            },
                                            modifier = Modifier.testTag("detail_tab_${tab.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            when (activeTab) {
                                FormDetailTab.FILL -> FormFillTab(
                                    form = form,
                                    questions = questions,
                                    answers = answers,
                                    submitted = submitted,
                                    busy = busy,
                                    canManage = canManage,
                                    onSetAnswer = viewModel::setAnswer,
                                    onToggleCheckbox = viewModel::toggleCheckboxOption,
                                    onSubmit = { viewModel.submitResponse(form, questions) },
                                    onSubmitAnother = viewModel::resetFillForm,
                                    onGoToAdmin = { viewModel.selectTab(FormDetailTab.ADMIN) }
                                )

                                FormDetailTab.ADMIN -> FormAdminTab(
                                    form = form,
                                    questions = questions,
                                    busy = busy,
                                    onAddQuestion = { title, desc, type, required, options ->
                                        viewModel.addQuestion(form, questions, title, desc, type, required, options)
                                    },
                                    onUpdateQuestion = { qId, title, desc, type, required, options ->
                                        viewModel.updateQuestion(form.id, qId, title, desc, type, required, options)
                                    },
                                    onDeleteQuestion = { qId ->
                                        viewModel.deleteQuestion(form, qId)
                                    },
                                    onMoveQuestion = { index, delta ->
                                        viewModel.moveQuestion(form.id, questions, index, delta)
                                    },
                                    onTogglePublished = { pub ->
                                        viewModel.togglePublished(form, questions, pub)
                                    },
                                    onSaveFormSettings = { title, desc, category, accentHex, accepting ->
                                        viewModel.updateFormSettings(form.id, title, desc, category, accentHex, accepting)
                                    },
                                    onDeleteForm = {
                                        viewModel.deleteForm(form, questions, onDeleted = onBack)
                                    }
                                )

                                FormDetailTab.RESPONSES -> FormResponsesTab(
                                    form = form,
                                    questions = questions,
                                    responses = responses,
                                    onOpenExportSheet = { showExportSheet = true },
                                    onDeleteResponse = { respId ->
                                        viewModel.deleteResponse(form, respId)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExportSheet && form != null) {
        val safeBase = ExcelExporter.sanitizeFileName(form.title)
        ExportBottomSheet(
            formTitle = form.title,
            responseCount = responses.size,
            onDismiss = { showExportSheet = false },
            onShareExcel = {
                showExportSheet = false
                scope.launch {
                    try {
                        val file = withContext(Dispatchers.IO) {
                            ExcelExporter.exportToCacheFile(context, form, questions, responses)
                        }
                        shareExportFile(context, file, MIME_XLSX, "${form.title} (Excel)")
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar("Could not create Excel file.")
                    }
                }
            },
            onSaveExcel = {
                showExportSheet = false
                saveExcelLauncher.launch("${safeBase}_responses.xlsx")
            },
            onSharePdf = {
                showExportSheet = false
                scope.launch {
                    try {
                        val file = withContext(Dispatchers.IO) {
                            PdfExporter.exportToCacheFile(context, form, questions, responses)
                        }
                        shareExportFile(context, file, MIME_PDF, "${form.title} (PDF Report)")
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar("Could not create PDF report.")
                    }
                }
            },
            onSavePdf = {
                showExportSheet = false
                savePdfLauncher.launch("${safeBase}_report.pdf")
            }
        )
    }
}
