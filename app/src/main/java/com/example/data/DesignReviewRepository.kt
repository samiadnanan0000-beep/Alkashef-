package com.example.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val TAG = "LocalReviewRepo"

class DesignReviewRepository(private val dao: DesignReviewDao) {

    constructor(context: Context) : this(
        SmartDetectorDatabase.getInstance(context.applicationContext).designReviewDao()
    )

    fun observeReviews(): Flow<List<DesignReview>> =
        dao.observeReviews().map { entities -> entities.map { it.toDomain() } }

    fun observeMessages(reviewId: String): Flow<List<ReviewMessage>> =
        dao.observeMessages(reviewId).map { entities -> entities.map { it.toDomain() } }

    suspend fun getReview(reviewId: String): Result<DesignReview?> = try {
        Result.success(dao.getReview(reviewId)?.toDomain())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Failed to load review $reviewId", e)
        Result.failure(e)
    }

    suspend fun createReview(review: DesignReview): Result<DesignReview> = try {
        val now = System.currentTimeMillis()
        val id = review.id.ifBlank { UUID.randomUUID().toString() }
        val normalized = review.copy(
            id = id,
            title = review.title.ifBlank { "مراجعة تصميم" }.take(200),
            detectedLanguage = review.detectedLanguage.ifBlank { "العربية" }.take(120),
            summary = review.summary.take(4000),
            recommendations = review.recommendations.take(20),
            issues = review.issues.take(40),
            unresolvedCount = review.issues.count { it.statusEnum() == IssueStatus.PENDING },
            criticalCount = review.issues.count { it.severityEnum() == IssueSeverity.CRITICAL },
            contextNote = review.contextNote.take(1000),
            createdAt = now,
            updatedAt = now
        )
        dao.insertReview(normalized.toEntity())
        Result.success(normalized)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Failed to save review locally", e)
        Result.failure(e)
    }

    suspend fun updateIssuesAndVerdict(
        reviewId: String,
        issues: List<DesignIssue>,
        verdict: ReadinessVerdict
    ): Result<Unit> = try {
        require(reviewId.isNotBlank()) { "معرف التقرير غير صالح." }
        val unresolvedCount = issues.count { it.statusEnum() == IssueStatus.PENDING }
        dao.updateIssuesAndVerdict(
            reviewId = reviewId,
            issuesJson = encodeIssues(issues),
            unresolvedCount = unresolvedCount,
            readinessVerdict = verdict.name,
            updatedAt = System.currentTimeMillis()
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Failed to update issues for review $reviewId", e)
        Result.failure(e)
    }

    suspend fun addMessage(
        reviewId: String,
        role: MessageRole,
        text: String
    ): Result<ReviewMessage> = try {
        require(reviewId.isNotBlank()) { "معرف التقرير غير صالح." }
        val trimmed = text.trim().take(6000)
        val message = ReviewMessage(
            id = UUID.randomUUID().toString(),
            role = role.name,
            text = trimmed,
            createdAt = System.currentTimeMillis()
        )
        dao.insertMessage(
            ReviewMessageEntity(
                id = message.id,
                reviewId = reviewId,
                role = message.role,
                text = message.text,
                createdAt = message.createdAt
            )
        )
        Result.success(message)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Failed to save message for review $reviewId", e)
        Result.failure(e)
    }

    suspend fun deleteReview(reviewId: String): Result<Unit> = try {
        require(reviewId.isNotBlank()) { "معرف التقرير غير صالح." }
        dao.deleteReview(reviewId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Failed to delete review $reviewId", e)
        Result.failure(e)
    }

    private fun DesignReview.toEntity(): DesignReviewEntity = DesignReviewEntity(
        id = id,
        title = title,
        preset = preset,
        strictness = strictness,
        detectedLanguage = detectedLanguage,
        overallScore = overallScore,
        spellingScore = spellingScore,
        logicScore = logicScore,
        resolutionScore = resolutionScore,
        dimensionsScore = dimensionsScore,
        visualDesignScore = visualDesignScore,
        summary = summary,
        readinessVerdict = readinessVerdict,
        specsJson = encodeSpecs(specs),
        recommendationsJson = encodeStringList(recommendations),
        issuesJson = encodeIssues(issues),
        unresolvedCount = unresolvedCount,
        criticalCount = criticalCount,
        localImageUri = localImageUri,
        contextNote = contextNote,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun DesignReviewEntity.toDomain(): DesignReview = DesignReview(
        id = id,
        title = title,
        preset = preset,
        strictness = strictness,
        detectedLanguage = detectedLanguage,
        overallScore = overallScore,
        spellingScore = spellingScore,
        logicScore = logicScore,
        resolutionScore = resolutionScore,
        dimensionsScore = dimensionsScore,
        visualDesignScore = visualDesignScore,
        summary = summary,
        readinessVerdict = readinessVerdict,
        specs = decodeSpecs(specsJson),
        recommendations = decodeStringList(recommendationsJson),
        issues = decodeIssues(issuesJson),
        unresolvedCount = unresolvedCount,
        criticalCount = criticalCount,
        localImageUri = localImageUri,
        contextNote = contextNote,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun ReviewMessageEntity.toDomain(): ReviewMessage = ReviewMessage(
        id = id,
        role = role,
        text = text,
        createdAt = createdAt
    )

    private fun encodeSpecs(specs: ImageSpecs): String = JSONObject().apply {
        put("widthPx", specs.widthPx)
        put("heightPx", specs.heightPx)
        put("fileSizeBytes", specs.fileSizeBytes)
        put("aspectRatioLabel", specs.aspectRatioLabel)
        put("sharpnessScore", specs.sharpnessScore)
        put("clarityLabel", specs.clarityLabel)
        put("megapixels", specs.megapixels)
        put("socialReady", specs.socialReady)
        put("printA4Ready", specs.printA4Ready)
    }.toString()

    private fun decodeSpecs(raw: String): ImageSpecs = runCatching {
        val obj = JSONObject(raw)
        ImageSpecs(
            widthPx = obj.optInt("widthPx", 0),
            heightPx = obj.optInt("heightPx", 0),
            fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
            aspectRatioLabel = obj.optString("aspectRatioLabel", "—"),
            sharpnessScore = obj.optInt("sharpnessScore", 0),
            clarityLabel = obj.optString("clarityLabel", "غير محدد"),
            megapixels = obj.optDouble("megapixels", 0.0),
            socialReady = obj.optBoolean("socialReady", false),
            printA4Ready = obj.optBoolean("printA4Ready", false)
        )
    }.getOrDefault(ImageSpecs())

    private fun encodeStringList(list: List<String>): String = JSONArray().apply {
        list.forEach { put(it) }
    }.toString()

    private fun decodeStringList(raw: String): List<String> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { idx -> arr.optString(idx).takeIf { it.isNotBlank() } }
    }.getOrDefault(emptyList())

    private fun encodeIssues(issues: List<DesignIssue>): String = JSONArray().apply {
        issues.forEach { issue ->
            put(
                JSONObject().apply {
                    put("issueId", issue.issueId)
                    put("pinNumber", issue.pinNumber)
                    put("category", issue.category)
                    put("severity", issue.severity)
                    put("language", issue.language)
                    put("originalText", issue.originalText)
                    put("suggestedFix", issue.suggestedFix)
                    put("explanation", issue.explanation)
                    put("reviewQuestion", issue.reviewQuestion)
                    put("boxX1", issue.boxX1)
                    put("boxY1", issue.boxY1)
                    put("boxX2", issue.boxX2)
                    put("boxY2", issue.boxY2)
                    put("status", issue.status)
                }
            )
        }
    }.toString()

    private fun decodeIssues(raw: String): List<DesignIssue> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
            DesignIssue(
                issueId = obj.optString("issueId", "iss_${idx + 1}"),
                pinNumber = obj.optInt("pinNumber", idx + 1),
                category = obj.optString("category", IssueCategory.SPELLING.name),
                severity = obj.optString("severity", IssueSeverity.WARNING.name),
                language = obj.optString("language", "غير محدد"),
                originalText = obj.optString("originalText", ""),
                suggestedFix = obj.optString("suggestedFix", ""),
                explanation = obj.optString("explanation", ""),
                reviewQuestion = obj.optString("reviewQuestion", ""),
                boxX1 = obj.optInt("boxX1", 0),
                boxY1 = obj.optInt("boxY1", 0),
                boxX2 = obj.optInt("boxX2", 0),
                boxY2 = obj.optInt("boxY2", 0),
                status = obj.optString("status", IssueStatus.PENDING.name)
            )
        }
    }.getOrDefault(emptyList())
}
