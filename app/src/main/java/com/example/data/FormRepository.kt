package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val BOOTSTRAPPED_ADMIN_EMAIL = "h43426779@gmail.com"

class FormRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")

    suspend fun ensureUserProfile(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/${user.uid}"
        return try {
            val docRef = db.collection("users").document(user.uid)
            val snap = docRef.get().await()
            val displayName = (user.displayName ?: user.email?.substringBefore("@") ?: "User").take(100)
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to user.uid,
                    "displayName" to displayName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                user.email?.takeIf { it.isNotBlank() }?.let { payload["email"] = it.take(200) }
                user.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.let { payload["photoUrl"] = it.take(500) }
                docRef.set(payload).await()
            } else {
                val update = mutableMapOf<String, Any>(
                    "displayName" to displayName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                user.email?.takeIf { it.isNotBlank() }?.let { update["email"] = it.take(200) }
                user.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.let { update["photoUrl"] = it.take(500) }
                docRef.update(update).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun checkIsAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        if (user.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified) {
            return true
        }
        return try {
            db.collection("admins").document(user.uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/${user.uid}")
            false
        }
    }

    fun observeMyForms(userId: String): Flow<List<FormDocument>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "forms"
        emitAll(
            db.collection(path)
                .whereEqualTo("ownerId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(FormDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observePublishedForms(currentUserId: String): Flow<List<FormDocument>> = flow {
        require(currentUserId.isNotBlank()) { "User ID must not be blank" }
        val path = "forms"
        emitAll(
            db.collection(path)
                .whereEqualTo("published", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(FormDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    fun observeAllFormsForAdmin(currentUserId: String): Flow<List<FormDocument>> = flow {
        require(currentUserId.isNotBlank()) { "User ID must not be blank" }
        val path = "forms"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(FormDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    fun observeForm(formId: String, currentUserId: String): Flow<FormDocument?> = flow {
        require(formId.isNotBlank()) { "Form ID must not be blank" }
        val path = "forms/$formId"
        emitAll(
            db.collection("forms").document(formId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(FormDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, currentUserId)
                    throw error
                }
        )
    }

    fun observeQuestions(
        formId: String,
        formOwnerId: String,
        currentUserId: String,
        forRespondent: Boolean,
        isAdmin: Boolean,
    ): Flow<List<QuestionDocument>> = flow {
        require(formId.isNotBlank()) { "Form ID must not be blank" }
        val path = "forms/$formId/questions"
        val baseRef = db.collection("forms").document(formId).collection("questions")
        val query = when {
            isAdmin -> baseRef
            forRespondent -> baseRef.whereEqualTo("published", true)
            else -> baseRef.whereEqualTo("ownerId", formOwnerId.ifBlank { currentUserId })
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(QuestionDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.orderIndex }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    fun observeResponses(
        formId: String,
        formOwnerId: String,
        currentUserId: String,
        isAdmin: Boolean,
    ): Flow<List<FormResponseDocument>> = flow {
        require(formId.isNotBlank()) { "Form ID must not be blank" }
        val path = "forms/$formId/responses"
        val baseRef = db.collection("forms").document(formId).collection("responses")
        val query = if (isAdmin) {
            baseRef
        } else {
            baseRef.whereEqualTo("formOwnerId", formOwnerId.ifBlank { currentUserId })
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(FormResponseDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.submittedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, currentUserId)
                    throw error
                }
        )
    }

    suspend fun createForm(
        title: String,
        description: String,
        category: FormCategory,
        accentHex: String,
        published: Boolean,
    ): Result<String> {
        var path = "forms"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 140) { "Title must be 1–140 characters" }
            val cleanDesc = description.trim().take(600)
            val ownerName = (auth.currentUser?.displayName ?: auth.currentUser?.email?.substringBefore("@") ?: "User").take(100)
            val validAccent = if (accentHex.matches(Regex("^#[0-9a-fA-F]{6}$"))) accentHex else "#1E3A8A"
            val docRef = db.collection("forms").document()
            path = docRef.path
            val payload = mapOf(
                "ownerId" to uid,
                "ownerName" to ownerName,
                "title" to cleanTitle,
                "description" to cleanDesc,
                "category" to category.label,
                "published" to published,
                "acceptingResponses" to true,
                "accentHex" to validAccent,
                "questionCount" to 0L,
                "responseCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createSampleSurvey(): Result<String> {
        var path = "forms"
        return try {
            val uid = requireUserId()
            val ownerName = (auth.currentUser?.displayName ?: auth.currentUser?.email?.substringBefore("@") ?: "User").take(100)
            val formRef = db.collection("forms").document()
            path = formRef.path

            val sampleQuestions = listOf(
                Triple(
                    "Full Name",
                    "Optional identifier for follow-up.",
                    Triple(QuestionType.SHORT_TEXT, false, emptyList<String>())
                ),
                Triple(
                    "How satisfied are you overall?",
                    "Select the option that best describes your experience.",
                    Triple(
                        QuestionType.MULTIPLE_CHOICE,
                        true,
                        listOf("Very satisfied", "Satisfied", "Neutral", "Needs improvement")
                    )
                ),
                Triple(
                    "Which features do you use most?",
                    "Check all that apply.",
                    Triple(
                        QuestionType.CHECKBOXES,
                        false,
                        listOf("Form Builder", "Admin Question Controls", "Excel Export", "PDF Report Export")
                    )
                ),
                Triple(
                    "How likely are you to recommend us?",
                    "1 = Not likely, 5 = Extremely likely",
                    Triple(QuestionType.RATING, true, emptyList())
                ),
                Triple(
                    "Any additional comments or ideas?",
                    "Share anything else you'd like us to know.",
                    Triple(QuestionType.PARAGRAPH, false, emptyList())
                ),
            )

            val batch = db.batch()
            batch.set(
                formRef,
                mapOf(
                    "ownerId" to uid,
                    "ownerName" to ownerName,
                    "title" to "Customer Experience Survey",
                    "description" to "Help us improve by sharing quick feedback on your experience.",
                    "category" to FormCategory.Feedback.label,
                    "published" to true,
                    "acceptingResponses" to true,
                    "accentHex" to "#1E3A8A",
                    "questionCount" to sampleQuestions.size.toLong(),
                    "responseCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            sampleQuestions.forEachIndexed { idx, (qTitle, qDesc, meta) ->
                val qRef = formRef.collection("questions").document()
                batch.set(
                    qRef,
                    mapOf(
                        "formId" to formRef.id,
                        "ownerId" to uid,
                        "published" to true,
                        "title" to qTitle,
                        "description" to qDesc,
                        "type" to meta.first.name,
                        "required" to meta.second,
                        "options" to meta.third,
                        "orderIndex" to idx.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.commit().await()
            Result.success(formRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFormSettings(
        formId: String,
        title: String,
        description: String,
        category: FormCategory,
        accentHex: String,
        acceptingResponses: Boolean,
    ): Result<Unit> {
        val path = "forms/$formId"
        return try {
            requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 140) { "Title must be 1–140 characters" }
            val validAccent = if (accentHex.matches(Regex("^#[0-9a-fA-F]{6}$"))) accentHex else "#1E3A8A"
            db.collection("forms").document(formId).update(
                mapOf(
                    "title" to cleanTitle,
                    "description" to description.trim().take(600),
                    "category" to category.label,
                    "accentHex" to validAccent,
                    "acceptingResponses" to acceptingResponses,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setFormPublished(
        form: FormDocument,
        published: Boolean,
        questions: List<QuestionDocument>,
    ): Result<Unit> {
        val path = "forms/${form.id}"
        return try {
            requireUserId()
            val batch = db.batch()
            val formRef = db.collection("forms").document(form.id)
            batch.update(
                formRef,
                mapOf(
                    "published" to published,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            questions.forEach { q ->
                if (q.id.isNotBlank()) {
                    batch.update(
                        formRef.collection("questions").document(q.id),
                        mapOf(
                            "published" to published,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteForm(form: FormDocument, questions: List<QuestionDocument>): Result<Unit> {
        val path = "forms/${form.id}"
        return try {
            requireUserId()
            val formRef = db.collection("forms").document(form.id)
            val batch = db.batch()
            questions.forEach { q ->
                if (q.id.isNotBlank()) {
                    batch.delete(formRef.collection("questions").document(q.id))
                }
            }
            batch.delete(formRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addQuestion(
        form: FormDocument,
        title: String,
        description: String,
        type: QuestionType,
        required: Boolean,
        options: List<String>,
        nextOrderIndex: Long,
    ): Result<Unit> {
        val path = "forms/${form.id}/questions"
        return try {
            requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 240) { "Question prompt is required (max 240 chars)" }
            val cleanOptions = if (type.supportsOptions) {
                options.map { it.trim() }.filter { it.isNotEmpty() }.take(30)
            } else {
                emptyList()
            }
            if (type.supportsOptions) {
                require(cleanOptions.isNotEmpty()) { "Add at least one option for ${type.label}" }
            }

            val formRef = db.collection("forms").document(form.id)
            val qRef = formRef.collection("questions").document()
            val batch = db.batch()
            batch.set(
                qRef,
                mapOf(
                    "formId" to form.id,
                    "ownerId" to form.ownerId,
                    "published" to form.published,
                    "title" to cleanTitle,
                    "description" to description.trim().take(400),
                    "type" to type.name,
                    "required" to required,
                    "options" to cleanOptions,
                    "orderIndex" to nextOrderIndex.coerceIn(0L, 1000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                formRef,
                mapOf(
                    "questionCount" to (form.questionCount + 1L).coerceAtMost(100L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateQuestion(
        formId: String,
        questionId: String,
        title: String,
        description: String,
        type: QuestionType,
        required: Boolean,
        options: List<String>,
    ): Result<Unit> {
        val path = "forms/$formId/questions/$questionId"
        return try {
            requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 240) { "Question prompt is required (max 240 chars)" }
            val cleanOptions = if (type.supportsOptions) {
                options.map { it.trim() }.filter { it.isNotEmpty() }.take(30)
            } else {
                emptyList()
            }
            if (type.supportsOptions) {
                require(cleanOptions.isNotEmpty()) { "Add at least one option for ${type.label}" }
            }
            db.collection("forms").document(formId).collection("questions").document(questionId).update(
                mapOf(
                    "title" to cleanTitle,
                    "description" to description.trim().take(400),
                    "type" to type.name,
                    "required" to required,
                    "options" to cleanOptions,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteQuestion(form: FormDocument, questionId: String): Result<Unit> {
        val path = "forms/${form.id}/questions/$questionId"
        return try {
            requireUserId()
            val formRef = db.collection("forms").document(form.id)
            val batch = db.batch()
            batch.delete(formRef.collection("questions").document(questionId))
            batch.update(
                formRef,
                mapOf(
                    "questionCount" to (form.questionCount - 1L).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun swapQuestionOrder(
        formId: String,
        first: QuestionDocument,
        second: QuestionDocument,
    ): Result<Unit> {
        val path = "forms/$formId/questions"
        return try {
            requireUserId()
            val qCol = db.collection("forms").document(formId).collection("questions")
            val batch = db.batch()
            batch.update(
                qCol.document(first.id),
                mapOf("orderIndex" to second.orderIndex, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                qCol.document(second.id),
                mapOf("orderIndex" to first.orderIndex, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitResponse(
        form: FormDocument,
        answers: Map<String, String>,
    ): Result<Unit> {
        val path = "forms/${form.id}/responses"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Please sign in with Google to submit.")
            val formRef = db.collection("forms").document(form.id)
            val respRef = formRef.collection("responses").document()
            val sanitizedAnswers = answers.entries
                .take(100)
                .associate { (k, v) -> k to v.trim().take(2000) }
            val batch = db.batch()
            batch.set(
                respRef,
                mapOf(
                    "formId" to form.id,
                    "formOwnerId" to form.ownerId,
                    "respondentId" to user.uid,
                    "respondentName" to (user.displayName ?: user.email?.substringBefore("@") ?: "Respondent").take(120),
                    "respondentEmail" to (user.email ?: "").take(200),
                    "answers" to sanitizedAnswers,
                    "submittedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                formRef,
                mapOf(
                    "responseCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteResponse(form: FormDocument, responseId: String): Result<Unit> {
        val path = "forms/${form.id}/responses/$responseId"
        return try {
            requireUserId()
            val formRef = db.collection("forms").document(form.id)
            val batch = db.batch()
            batch.delete(formRef.collection("responses").document(responseId))
            batch.update(
                formRef,
                mapOf(
                    "responseCount" to (form.responseCount - 1L).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun logStreamError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
