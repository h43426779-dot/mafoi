package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class QuestionType(val label: String, val supportsOptions: Boolean) {
    SHORT_TEXT("Short answer", false),
    PARAGRAPH("Paragraph", false),
    MULTIPLE_CHOICE("Multiple choice", true),
    CHECKBOXES("Checkboxes", true),
    DROPDOWN("Dropdown", true),
    RATING("Rating (1–5)", false),
    DATE("Date", false);

    companion object {
        fun fromRaw(raw: String?): QuestionType =
            entries.firstOrNull { it.name == raw } ?: SHORT_TEXT
    }
}

enum class FormCategory(val label: String) {
    Survey("Survey"),
    Feedback("Feedback"),
    Registration("Registration"),
    Quiz("Quiz"),
    General("General");

    companion object {
        fun fromRaw(raw: String?): FormCategory =
            entries.firstOrNull { it.name == raw || it.label == raw } ?: General
    }
}

@Keep
@IgnoreExtraProperties
data class FormDocument(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = FormCategory.Survey.label,
    val published: Boolean = false,
    val acceptingResponses: Boolean = true,
    val accentHex: String = "#1E3A8A",
    val questionCount: Long = 0L,
    val responseCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class QuestionDocument(
    @DocumentId val id: String = "",
    val formId: String = "",
    val ownerId: String = "",
    val published: Boolean = false,
    val title: String = "",
    val description: String = "",
    val type: String = QuestionType.SHORT_TEXT.name,
    val required: Boolean = false,
    val options: List<String> = emptyList(),
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val questionType: QuestionType
        get() = QuestionType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class FormResponseDocument(
    @DocumentId val id: String = "",
    val formId: String = "",
    val formOwnerId: String = "",
    val respondentId: String = "",
    val respondentName: String = "",
    val respondentEmail: String = "",
    val answers: Map<String, String> = emptyMap(),
    @ServerTimestamp val submittedAt: Timestamp? = null,
)

object FormAccentPalette {
    val options = listOf(
        "#1E3A8A", // Indigo Ink
        "#0D9488", // Teal Emerald
        "#DC2626", // Coral Red
        "#7C3AED", // Royal Violet
        "#D97706", // Warm Amber
        "#0F766E", // Deep Pine
    )
}
