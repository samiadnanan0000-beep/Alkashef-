package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DesignReviewRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google أولاً.")

    private fun reviewsCollection(uid: String) =
        db.collection("users").document(uid).collection("reviews")

    fun observeReviews(): Flow<List<DesignReview>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/reviews"
        emitAll(
            reviewsCollection(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DesignReview::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(reviewId: String): Flow<List<ReviewMessage>> = flow {
        val uid = requireUserId()
        require(reviewId.isNotBlank()) { "معرف التقرير غير صالح." }
        val path = "users/$uid/reviews/$reviewId/messages"
        emitAll(
            reviewsCollection(uid).document(reviewId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ReviewMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getReview(reviewId: String): Result<DesignReview?> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reviews/$reviewId"
        return try {
            val uid = requireUserId()
            val docRef = reviewsCollection(uid).document(reviewId)
            path = docRef.path
            val snap = docRef.get().await()
            val review = snap.toObject(
                DesignReview::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(review)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createReview(review: DesignReview): Result<DesignReview> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reviews"
        return try {
            val uid = requireUserId()
            val docRef = reviewsCollection(uid).document()
            path = docRef.path

            val safeTitle = review.title.trim().ifEmpty { "مراجعة تصميم جديدة" }.take(160)
            val safeSummary = review.summary.trim().take(2000)
            val safeLang = review.detectedLanguage.trim().ifEmpty { "غير محدد" }.take(60)
            val safeRecs = review.recommendations.take(20).map { it.take(300) }
            val safeIssues = review.issues.take(40).mapIndexed { index, issue ->
                issue.copy(
                    issueId = issue.issueId.ifBlank { "iss_${index + 1}" },
                    pinNumber = index + 1
                )
            }
            val unresolved = safeIssues.count { it.statusEnum() == IssueStatus.PENDING }.coerceIn(0, 100)
            val critical = safeIssues.count { it.severityEnum() == IssueSeverity.CRITICAL }.coerceIn(0, 100)

            val specsMap = mapOf(
                "widthPx" to review.specs.widthPx.coerceIn(0, 50_000),
                "heightPx" to review.specs.heightPx.coerceIn(0, 50_000),
                "fileSizeBytes" to review.specs.fileSizeBytes.coerceIn(0L, 200_000_000L),
                "aspectRatioLabel" to review.specs.aspectRatioLabel.take(40),
                "sharpnessScore" to review.specs.sharpnessScore.coerceIn(0, 100),
                "clarityLabel" to review.specs.clarityLabel.take(60),
                "megapixels" to review.specs.megapixels.coerceIn(0.0, 1000.0),
                "socialReady" to review.specs.socialReady,
                "printA4Ready" to review.specs.printA4Ready
            )

            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "title" to safeTitle,
                "preset" to review.presetEnum().name,
                "strictness" to review.strictnessEnum().name,
                "detectedLanguage" to safeLang,
                "overallScore" to review.overallScore.coerceIn(0, 100),
                "spellingScore" to review.spellingScore.coerceIn(0, 100),
                "logicScore" to review.logicScore.coerceIn(0, 100),
                "resolutionScore" to review.resolutionScore.coerceIn(0, 100),
                "dimensionsScore" to review.dimensionsScore.coerceIn(0, 100),
                "visualDesignScore" to review.visualDesignScore.coerceIn(0, 100),
                "summary" to safeSummary,
                "readinessVerdict" to review.verdictEnum().name,
                "specs" to specsMap,
                "recommendations" to safeRecs,
                "issues" to safeIssues.map { issueToMap(it) },
                "unresolvedCount" to unresolved,
                "criticalCount" to critical,
                "localImageUri" to review.localImageUri.takeIf { it.isNotBlank() }?.take(500),
                "contextNote" to review.contextNote.takeIf { it.isNotBlank() }?.take(1000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(
                review.copy(
                    id = docRef.id,
                    userId = uid,
                    title = safeTitle,
                    summary = safeSummary,
                    detectedLanguage = safeLang,
                    recommendations = safeRecs,
                    issues = safeIssues,
                    unresolvedCount = unresolved,
                    criticalCount = critical
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateIssuesAndVerdict(
        reviewId: String,
        issues: List<DesignIssue>,
        verdict: ReadinessVerdict
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reviews/$reviewId"
        return try {
            val uid = requireUserId()
            require(reviewId.isNotBlank()) { "معرف التقرير غير صالح." }
            val docRef = reviewsCollection(uid).document(reviewId)
            path = docRef.path
            val boundedIssues = issues.take(40)
            val unresolved = boundedIssues.count { it.statusEnum() == IssueStatus.PENDING }.coerceIn(0, 100)
            docRef.update(
                mapOf(
                    "issues" to boundedIssues.map { issueToMap(it) },
                    "unresolvedCount" to unresolved,
                    "readinessVerdict" to verdict.name,
                    "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun deleteReview(reviewId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reviews/$reviewId"
        return try {
            val uid = requireUserId()
            require(reviewId.isNotBlank()) { "معرف التقرير غير صالح." }
            val docRef = reviewsCollection(uid).document(reviewId)
            path = docRef.path
            // Delete child messages cleanly before removing parent review doc
            val msgs = docRef.collection("messages").get().await()
            for (doc in msgs.documents) {
                doc.reference.delete().await()
            }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        reviewId: String,
        role: MessageRole,
        text: String
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reviews/$reviewId/messages"
        return try {
            val uid = requireUserId()
            require(reviewId.isNotBlank()) { "معرف التقرير غير صالح." }
            val safeText = text.trim().take(6000)
            require(safeText.isNotEmpty()) { "نص الرسالة فارغ." }
            val msgRef = reviewsCollection(uid).document(reviewId).collection("messages").document()
            path = msgRef.path
            msgRef.set(
                mapOf(
                    "userId" to uid,
                    "role" to role.name,
                    "text" to safeText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun issueToMap(issue: DesignIssue): Map<String, Any> = mapOf(
        "issueId" to issue.issueId.take(64),
        "pinNumber" to issue.pinNumber,
        "category" to issue.categoryEnum().name,
        "severity" to issue.severityEnum().name,
        "language" to issue.language.take(60),
        "originalText" to issue.originalText.take(400),
        "suggestedFix" to issue.suggestedFix.take(500),
        "explanation" to issue.explanation.take(1000),
        "reviewQuestion" to issue.reviewQuestion.take(400),
        "boxX1" to issue.boxX1.coerceIn(0, 1000),
        "boxY1" to issue.boxY1.coerceIn(0, 1000),
        "boxX2" to issue.boxX2.coerceIn(0, 1000),
        "boxY2" to issue.boxY2.coerceIn(0, 1000),
        "status" to issue.statusEnum().name
    )
}
