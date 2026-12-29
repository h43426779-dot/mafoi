package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FormCategory
import com.example.data.FormDocument
import com.example.data.FormRepository
import com.example.data.FormResponseDocument
import com.example.data.QuestionDocument
import com.example.data.QuestionType
import com.example.data.UiState
import com.example.data.userFriendlyMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class FormDetailTab(val label: String) {
    FILL("Fill Form"),
    ADMIN("Questions"),
    RESPONSES("Responses"),
}

@OptIn(ExperimentalCoroutinesApi::class)
class FormDetailViewModel(
    private val repository: FormRepository,
    private val formId: String,
    private val currentUserId: String,
    initialAdminFlag: Boolean,
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(initialAdminFlag)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _selectedTab = MutableStateFlow(FormDetailTab.FILL)
    val selectedTab: StateFlow<FormDetailTab> = _selectedTab.asStateFlow()

    private val _answers = MutableStateFlow<Map<String, String>>(emptyMap())
    val answers: StateFlow<Map<String, String>> = _answers.asStateFlow()

    private val _submitted = MutableStateFlow(false)
    val submitted: StateFlow<Boolean> = _submitted.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            if (!_isAdmin.value) {
                _isAdmin.value = repository.checkIsAdmin()
            }
        }
    }

    val formState: StateFlow<UiState<FormDocument?>> =
        repository.observeForm(formId, currentUserId)
            .map<FormDocument?, UiState<FormDocument?>> { UiState.Success(it) }
            .catch { error -> emit(unwrapStreamError(error, "Unable to load form.")) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val questionsState: StateFlow<UiState<List<QuestionDocument>>> =
        combine(formState, _isAdmin) { formUi, admin ->
            Pair((formUi as? UiState.Success)?.data, admin)
        }.flatMapLatest { (form, admin) ->
            if (form == null) {
                flowOf(emptyList())
            } else {
                val isOwner = form.ownerId == currentUserId
                repository.observeQuestions(
                    formId = form.id,
                    formOwnerId = form.ownerId,
                    currentUserId = currentUserId,
                    forRespondent = !isOwner && !admin,
                    isAdmin = admin,
                )
            }
        }
            .map<List<QuestionDocument>, UiState<List<QuestionDocument>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapStreamError(error, "Unable to load questions.")) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val responsesState: StateFlow<UiState<List<FormResponseDocument>>> =
        combine(formState, _isAdmin) { formUi, admin ->
            Pair((formUi as? UiState.Success)?.data, admin)
        }.flatMapLatest { (form, admin) ->
            val canManage = form != null && (form.ownerId == currentUserId || admin)
            if (!canManage || form == null) {
                flowOf(emptyList())
            } else {
                repository.observeResponses(
                    formId = form.id,
                    formOwnerId = form.ownerId,
                    currentUserId = currentUserId,
                    isAdmin = admin,
                )
            }
        }
            .map<List<FormResponseDocument>, UiState<List<FormResponseDocument>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapStreamError(error, "Unable to load responses.")) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun selectTab(tab: FormDetailTab) {
        _selectedTab.value = tab
    }

    fun setAnswer(questionId: String, value: String) {
        _answers.value = _answers.value.toMutableMap().apply {
            put(questionId, value)
        }
    }

    fun toggleCheckboxOption(questionId: String, option: String) {
        val current = _answers.value[questionId]
            .orEmpty()
            .split(";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableSet()
        if (!current.add(option)) {
            current.remove(option)
        }
        setAnswer(questionId, current.joinToString("; "))
    }

    fun resetFillForm() {
        _answers.value = emptyMap()
        _submitted.value = false
    }

    fun clearMessage() {
        _message.value = null
    }

    fun submitResponse(form: FormDocument, questions: List<QuestionDocument>) {
        if (!form.acceptingResponses) {
            _message.value = "This form is currently closed for new responses."
            return
        }
        val missing = questions.firstOrNull { q ->
            q.required && _answers.value[q.id].isNullOrBlank()
        }
        if (missing != null) {
            _message.value = "Please answer required question: \"${missing.title}\""
            return
        }
        viewModelScope.launch {
            _busy.value = true
            val result = repository.submitResponse(form, _answers.value)
            _busy.value = false
            result.onSuccess {
                _submitted.value = true
                _answers.value = emptyMap()
                _message.value = "Response submitted!"
            }.onFailure { err ->
                _message.value = err.userFriendlyMessage("Could not submit response.")
            }
        }
    }

    fun addQuestion(
        form: FormDocument,
        currentQuestions: List<QuestionDocument>,
        title: String,
        description: String,
        type: QuestionType,
        required: Boolean,
        options: List<String>,
    ) {
        val nextIndex = (currentQuestions.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
        viewModelScope.launch {
            _busy.value = true
            val result = repository.addQuestion(
                form = form,
                title = title,
                description = description,
                type = type,
                required = required,
                options = options,
                nextOrderIndex = nextIndex,
            )
            _busy.value = false
            result.onSuccess {
                _message.value = "Question added."
            }.onFailure { err ->
                _message.value = err.userFriendlyMessage("Could not add question.")
            }
        }
    }

    fun updateQuestion(
        formId: String,
        questionId: String,
        title: String,
        description: String,
        type: QuestionType,
        required: Boolean,
        options: List<String>,
    ) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.updateQuestion(
                formId = formId,
                questionId = questionId,
                title = title,
                description = description,
                type = type,
                required = required,
                options = options,
            )
            _busy.value = false
            result.onSuccess {
                _message.value = "Question updated."
            }.onFailure { err ->
                _message.value = err.userFriendlyMessage("Could not update question.")
            }
        }
    }

    fun deleteQuestion(form: FormDocument, questionId: String) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.deleteQuestion(form, questionId)
            _busy.value = false
            result.onSuccess {
                _message.value = "Question removed."
            }.onFailure { err ->
                _message.value = err.userFriendlyMessage("Could not remove question.")
            }
        }
    }

    fun moveQuestion(formId: String, questions: List<QuestionDocument>, index: Int, delta: Int) {
        val target = index + delta
        if (target !in questions.indices) return
        viewModelScope.launch {
            val result = repository.swapQuestionOrder(formId, questions[index], questions[target])
            result.onFailure { err ->
                _message.value = err.userFriendlyMessage("Could not reorder question.")
            }
        }
    }

    fun togglePublished(form: FormDocument, questions: List<QuestionDocument>, published: Boolean) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.setFormPublished(form, published, questions)
            _busy.value = false
            result.onSuccess {
                _message.value = if (published) "Form published for respondents." else "Form set to Draft."
            }.onFailure { err ->
                _message.value = err.userFriendlyMessage("Could not update publish status.")
            }
        }
    }

    fun updateFormSettings(
        formId: String,
        title: String,
        description: String,
        category: FormCategory,
        accentHex: String,
        acceptingResponses: Boolean,
    ) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.updateFormSettings(
                formId = formId,
                title = title,
                description = description,
                category = category,
                accentHex = accentHex,
                acceptingResponses = acceptingResponses,
            )
            _busy.value = false
            result.onSuccess {
                _message.value = "Form settings saved."
            }.onFailure { err ->
                _message.value = err.userFriendlyMessage("Could not save settings.")
            }
        }
    }

    fun deleteResponse(form: FormDocument, responseId: String) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.deleteResponse(form, responseId)
            _busy.value = false
            result.onSuccess {
                _message.value = "Response deleted."
            }.onFailure { err ->
                _message.value = err.userFriendlyMessage("Could not delete response.")
            }
        }
    }

    fun deleteForm(form: FormDocument, questions: List<QuestionDocument>, onDeleted: () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.deleteForm(form, questions)
            _busy.value = false
            result.onSuccess {
                onDeleted()
            }.onFailure { err ->
                _message.value = err.userFriendlyMessage("Could not delete form.")
            }
        }
    }

    private fun unwrapStreamError(error: Throwable, fallback: String): UiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Stream error", rootError)
        return UiState.Error(rootError.userFriendlyMessage(fallback))
    }

    private companion object {
        const val TAG = "FormDetailVM"
    }
}
