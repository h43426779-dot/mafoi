package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FormCategory
import com.example.data.FormDocument
import com.example.data.FormRepository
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class FormsHomeViewModel(
    private val repository: FormRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _adminModeEnabled = MutableStateFlow(false)
    val adminModeEnabled: StateFlow<Boolean> = _adminModeEnabled.asStateFlow()

    private val _selectedTab = MutableStateFlow(HomeTab.MY_FORMS)
    val selectedTab: StateFlow<HomeTab> = _selectedTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile()
            val admin = repository.checkIsAdmin()
            _isAdmin.value = admin
            if (admin) {
                _adminModeEnabled.value = true
            }
        }
    }

    val myFormsState: StateFlow<UiState<List<FormDocument>>> =
        repository.observeMyForms(currentUserId)
            .map<List<FormDocument>, UiState<List<FormDocument>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapStreamError(error, "Unable to load your forms.")) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val browseFormsState: StateFlow<UiState<List<FormDocument>>> =
        _adminModeEnabled
            .flatMapLatest { adminActive ->
                if (adminActive && _isAdmin.value) {
                    repository.observeAllFormsForAdmin(currentUserId)
                } else {
                    repository.observePublishedForms(currentUserId)
                }
            }
            .map<List<FormDocument>, UiState<List<FormDocument>>> { UiState.Success(it) }
            .catch { error -> emit(unwrapStreamError(error, "Unable to load published forms.")) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun selectTab(tab: HomeTab) {
        _selectedTab.value = tab
    }

    fun updateSearch(query: String) {
        _searchQuery.value = query
    }

    fun toggleAdminMode(enabled: Boolean) {
        if (_isAdmin.value) {
            _adminModeEnabled.value = enabled
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    fun createForm(
        title: String,
        description: String,
        category: FormCategory,
        accentHex: String,
        published: Boolean,
        onCreated: (String) -> Unit,
    ) {
        if (title.trim().isEmpty()) {
            _message.value = "Please enter a form title."
            return
        }
        viewModelScope.launch {
            _busy.value = true
            val result = repository.createForm(title, description, category, accentHex, published)
            _busy.value = false
            result.onSuccess { formId ->
                onCreated(formId)
            }.onFailure { err ->
                _message.value = err.userFriendlyMessage("Could not create form.")
            }
        }
    }

    fun loadSampleSurvey(onCreated: (String) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.createSampleSurvey()
            _busy.value = false
            result.onSuccess { formId ->
                _message.value = "Sample survey created with 5 questions."
                onCreated(formId)
            }.onFailure { err ->
                _message.value = err.userFriendlyMessage("Could not create sample survey.")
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
        const val TAG = "FormsHomeVM"
    }
}

enum class HomeTab(val label: String) {
    MY_FORMS("My Forms"),
    EXPLORE("Fill Forms"),
}
