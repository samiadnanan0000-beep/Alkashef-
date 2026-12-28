package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.BuildConfig
import com.example.core.isAppCheckError
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "DesignReviewAi"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class DesignReviewAiRepository {

    private val issueItemSchema = Schema.obj(
        properties = mapOf(
            "category" to Schema.enumeration(
                values = IssueCategory.entries.map { it.name },
                description = "Issue category"
            ),
            "severity" to Schema.enumeration(
                values = IssueSeverity.entries.map { it.name },
                description = "Severity level"
            ),
            "language" to Schema.string(description = "Detected language of the text or 'عام' for visual issues"),
            "originalText" to Schema.string(description = "Exact misspelled/problematic text snippet if applicable, empty string otherwise"),
            "suggestedFix" to Schema.string(description = "Corrected text or concise actionable fix in Arabic or original text language"),
            "explanation" to Schema.string(description = "Clear Arabic explanation of why this is wrong or illogical"),
            "reviewQuestion" to Schema.string(description = "Short direct Arabic question asking the designer to confirm or fix this item"),
            "boxX1" to Schema.integer(description = "Normalized left X coordinate 0..1000 (0 if general)"),
            "boxY1" to Schema.integer(description = "Normalized top Y coordinate 0..1000 (0 if general)"),
            "boxX2" to Schema.integer(description = "Normalized right X coordinate 0..1000 (0 if general)"),
            "boxY2" to Schema.integer(description = "Normalized bottom Y coordinate 0..1000 (0 if general)")
        )
    )

    private val auditSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short descriptive Arabic title for the design, 3 to 7 words"),
            "detectedLanguage" to Schema.string(description = "Primary language(s) found inside the design, e.g. العربية / English"),
            "overallScore" to Schema.integer(description = "Overall design & accuracy score from 0 to 100"),
            "spellingScore" to Schema.integer(description = "Spelling & grammar accuracy score 0..100"),
            "logicScore" to Schema.integer(description = "Logical consistency & factual credibility score 0..100"),
            "resolutionScore" to Schema.integer(description = "Visual clarity & sharpness perceived score 0..100"),
            "dimensionsScore" to Schema.integer(description = "Dimensions & aspect ratio suitability score 0..100"),
            "visualDesignScore" to Schema.integer(description = "Visual hierarchy, contrast, alignment & aesthetics score 0..100"),
            "readinessVerdict" to Schema.enumeration(
                values = ReadinessVerdict.entries.map { it.name },
                description = "Overall publishing readiness"
            ),
            "summary" to Schema.string(description = "Comprehensive executive summary in Arabic covering spelling, logic, dimensions, clarity, and visual design"),
            "recommendations" to Schema.array(
                items = Schema.string(),
                description = "3 to 6 prioritized concise improvement tips in Arabic"
            ),
            "issues" to Schema.array(
                items = issueItemSchema,
                description = "Every detected error or warning, ordered from most critical to minor"
            )
        )
    )

    private val auditSystemInstruction: Content = content {
        text(
            """
            أنت «الكاشف الذكي»، كبير مدققي التصاميم والمدقق اللغوي متعدد اللغات ومستشار جودة الطباعة والنشر الرقمي.
            مهمتك فحص الصورة المرفقة بدقة فائقة واكتشاف:
            1. الأخطاء الإملائية والنحوية وعلامات الترقيم والهمزات والتنوين والأخطاء المطبعية في **أي لغة** (العربية، الإنجليزية، الفرنسية، الإسبانية، التركية، الألمانية، وغيرها، بما في ذلك النصوص المختلطة RTL/LTR).
            2. الأخطاء المنطقية أو المتناقضة أو غير المعقولة (مثل تواريخ وأيام أسبوع غير متطابقة، أسعار/نسب خصم حسابية خاطئة، أرقام هواتف أو روابط ناقصة، تكرار كلمات بالخطأ، معلومات متضاربة، أو عناصر بصرية غير منطقية).
            3. تقييم التصميم والمقاسات والدقة والوضوح: بالاستناد إلى القياسات التقنية الفعلية المرفقة في الرسالة (الأبعاد بالبكسل، النسبة، حجم الملف، مؤشر الحدة)، احكم هل التصميم واضح وحاد ومناسب للمنصة المستهدفة أم لا، واكشف مشاكل التباين أو ازدحام النصوص أو القطع عند الحواف أو ضعف التسلسل البصري أو المحاذاة.
            4. لكل خطأ، قدّم:
               - الموقع الدقيق على الصورة بإحداثيات معيارية من 0 إلى 1000 (boxX1, boxY1, boxX2, boxY2). إذا كان الخطأ عاماً يخص كامل التصميم (مثل الدقة)، ضع 0,0,0,0.
               - سؤال مراجعة تفاعلي قصير ومباشر باللغة العربية لمناقشة المصمم وتأكيد التصحيح.
            اكتب الشرح والملخص والتوصيات باللغة العربية الواضحة والمهنية، مع الحفاظ على لغة النص الأصلي داخل حقل originalText واقتراح التصحيح الدقيق داخل suggestedFix.
            """.trimIndent()
        )
    }

    private fun createAuditModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = auditSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = auditSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryAuditModel by lazy {
        createAuditModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackAuditModel by lazy {
        createAuditModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val chatSystemInstruction: Content = content {
        text(
            """
            أنت «الكاشف الذكي»، مساعد مراجعة تصاميم تفاعلي يتحدث باللغة العربية الواضحة والمختصرة.
            أنت تناقش المصمم حول تقرير فحص تصميم محدد (الأخطاء الإملائية والمنطقية بأي لغة، المقاسات، الدقة والوضوح، والتصميم البصري).
            أجب بأسلوب مهني ومباشر، قدّم بدائل صياغة عملية عند الطلب، ولا تختلق معلومات غير موجودة في التصميم.
            """.trimIndent()
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = chatSystemInstruction,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryChatModel by lazy {
        createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun mapAiError(e: Exception): Exception {
        if (isAppCheckError(e)) {
            val arabicMessage = if (BuildConfig.DEBUG) {
                "تعذر التحقق من صلاحية التطبيق (Firebase App Check).\n" +
                    "هذه نسخة Debug مثبتة خارج المحاكي، لذلك رمز التحقق العشوائي غير مسجل.\n" +
                    "استخدم نسخة Release النهائية (smart-detector-release-apk) أو انسخ رمز التحقق أدناه وأضفه في Firebase Console ← App Check ← Manage debug tokens."
            } else {
                "تعذر التحقق من صلاحية التطبيق (Firebase App Check / reCAPTCHA).\n" +
                    "تأكد من اتصال الإنترنت وصحة التاريخ والوقت وتحديث خدمات Google Play، ثم أعد المحاولة."
            }
            return Exception(arabicMessage, e)
        }
        return e
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeDesign(
        bitmap: Bitmap,
        specs: ImageSpecs,
        preset: DesignPreset,
        strictness: AuditStrictness,
        contextNote: String,
        localImageUri: String,
        onProgressChars: (Int) -> Unit = {}
    ): Result<DesignReview> {
        return try {
            val promptText = buildString {
                appendLine("افحص هذا التصميم بدقة وأصدر تقريراً شاملاً بصيغة JSON وفق المخطط المحدد.")
                appendLine("الاستخدام المستهدف: ${preset.labelAr} (${preset.subtitleAr})")
                appendLine("مستوى التدقيق: ${strictness.labelAr} (${strictness.descAr})")
                appendLine("القياسات التقنية الفعلية المستخرجة من الملف الأصلي:")
                appendLine("- الأبعاد: ${specs.widthPx} × ${specs.heightPx} بكسل")
                appendLine("- نسبة العرض إلى الارتفاع: ${specs.aspectRatioLabel}")
                appendLine("- الدقة التقريبية: ${specs.megapixels} ميجابكسل")
                appendLine("- حجم الملف: ${ImageAnalysisEngine.formatBytes(specs.fileSizeBytes)}")
                appendLine("- مؤشر الحدة والوضوح الرياضي: ${specs.sharpnessScore}/100 (${specs.clarityLabel})")
                appendLine("- مناسب للسوشيال ميديا: ${if (specs.socialReady) "نعم" else "لا"}")
                appendLine("- مناسب للطباعة A4 بدقة 300 DPI: ${if (specs.printA4Ready) "نعم" else "لا"}")
                if (contextNote.isNotBlank()) {
                    appendLine("ملاحظة أو سياق إضافي من المستخدم: ${contextNote.trim()}")
                }
                appendLine("تأكد من اصطياد أي خطأ إملائي بأي لغة، أو خطأ منطقي أو رقمي، وتنبيهي عن أي مشكلة وضوح أو أبعاد أو تباين أو محاذاة.")
            }

            val inputContent = content {
                image(bitmap)
                text(promptText)
            }

            val jsonString = runWithFallback(
                primary = primaryAuditModel,
                fallback = fallbackAuditModel
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(inputContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onProgressChars(buffer.length)
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("أعاد نموذج الذكاء الاصطناعي استجابة فارغة."))
            }

            val parsed = parseReviewJson(
                jsonString = jsonString,
                specs = specs,
                preset = preset,
                strictness = strictness,
                contextNote = contextNote,
                localImageUri = localImageUri
            )
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Design analysis timed out after fallback attempt", e)
            Result.failure(Exception("انتهت مهلة التحليل بالذكاء الاصطناعي. يرجى المحاولة مرة أخرى."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to analyze design", e)
            Result.failure(mapAiError(e))
        }
    }

    suspend fun sendReviewChatStream(
        review: DesignReview,
        historyMessages: List<ReviewMessage>,
        userMessage: String,
        attachedBitmap: Bitmap? = null,
        onStreamingText: (String) -> Unit
    ): Result<String> {
        return try {
            val reviewContextPrompt = buildString {
                appendLine("ملخص التقرير الحالي للتصميم:")
                appendLine("العنوان: ${review.title}")
                appendLine("الدرجة الكلية: ${review.overallScore}/100 | اللغة: ${review.detectedLanguage}")
                appendLine("الأبعاد: ${review.specs.widthPx}×${review.specs.heightPx} | الوضوح: ${review.specs.sharpnessScore}/100 (${review.specs.clarityLabel})")
                appendLine("الملخص: ${review.summary}")
                if (review.issues.isNotEmpty()) {
                    appendLine("الأخطاء المكتشفة:")
                    review.issues.forEach { issue ->
                        appendLine("#${issue.pinNumber} [${issue.categoryEnum().labelAr} - ${issue.severityEnum().labelAr} - ${issue.statusEnum().labelAr}]: \"${issue.originalText}\" -> \"${issue.suggestedFix}\" | السبب: ${issue.explanation}")
                    }
                }
            }

            val chatHistory = mutableListOf<Content>()
            chatHistory.add(
                content("user") {
                    if (attachedBitmap != null) image(attachedBitmap)
                    text(reviewContextPrompt)
                }
            )
            chatHistory.add(
                content("model") {
                    text("تم استيعاب كامل تفاصيل التصميم وتقرير الفحص. أنا جاهز لمراجعة أي خطأ أو سؤال معك.")
                }
            )

            historyMessages.takeLast(12).forEach { msg ->
                val role = if (msg.roleEnum() == MessageRole.USER) "user" else "model"
                if (msg.text.isNotBlank()) {
                    chatHistory.add(content(role) { text(msg.text) })
                }
            }

            val fullReply = runWithFallback(
                primary = primaryChatModel,
                fallback = fallbackChatModel
            ) { model ->
                val chat = model.startChat(history = chatHistory.toList())
                val buffer = StringBuilder()
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onStreamingText(buffer.toString())
                    }
                }
                buffer.toString()
            }

            if (fullReply.isBlank()) {
                return Result.failure(IllegalStateException("لم يصل رد من المساعد الذكي."))
            }
            Result.success(fullReply)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Review chat timed out", e)
            Result.failure(Exception("انتهت مهلة الرد. يرجى المحاولة مرة أخرى."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Review chat failed", e)
            Result.failure(mapAiError(e))
        }
    }

    private fun parseReviewJson(
        jsonString: String,
        specs: ImageSpecs,
        preset: DesignPreset,
        strictness: AuditStrictness,
        contextNote: String,
        localImageUri: String
    ): DesignReview {
        val json = JSONObject(jsonString)

        val recsArray: JSONArray = json.optJSONArray("recommendations") ?: JSONArray()
        val recommendations = (0 until recsArray.length())
            .mapNotNull { idx -> recsArray.optString(idx).takeIf { it.isNotBlank() } }
            .take(20)

        val issuesArray: JSONArray = json.optJSONArray("issues") ?: JSONArray()
        val parsedIssues = (0 until issuesArray.length()).mapNotNull { idx ->
            val obj = issuesArray.optJSONObject(idx) ?: return@mapNotNull null
            DesignIssue(
                issueId = "iss_${idx + 1}",
                pinNumber = idx + 1,
                category = IssueCategory.fromRaw(obj.optString("category")).name,
                severity = IssueSeverity.fromRaw(obj.optString("severity")).name,
                language = obj.optString("language", "غير محدد").ifBlank { "غير محدد" },
                originalText = obj.optString("originalText", ""),
                suggestedFix = obj.optString("suggestedFix", ""),
                explanation = obj.optString("explanation", ""),
                reviewQuestion = obj.optString("reviewQuestion", "هل ترغب في اعتماد هذا التعديل؟"),
                boxX1 = obj.optInt("boxX1", 0).coerceIn(0, 1000),
                boxY1 = obj.optInt("boxY1", 0).coerceIn(0, 1000),
                boxX2 = obj.optInt("boxX2", 0).coerceIn(0, 1000),
                boxY2 = obj.optInt("boxY2", 0).coerceIn(0, 1000),
                status = IssueStatus.PENDING.name
            )
        }.take(40)

        val sortedIssues = parsedIssues
            .sortedBy { it.severityEnum().priority }
            .mapIndexed { idx, issue -> issue.copy(pinNumber = idx + 1, issueId = "iss_${idx + 1}") }

        return DesignReview(
            title = json.optString("title", "مراجعة تصميم").ifBlank { "مراجعة تصميم" },
            preset = preset.name,
            strictness = strictness.name,
            detectedLanguage = json.optString("detectedLanguage", "العربية").ifBlank { "العربية" },
            overallScore = json.optInt("overallScore", 75).coerceIn(0, 100),
            spellingScore = json.optInt("spellingScore", 80).coerceIn(0, 100),
            logicScore = json.optInt("logicScore", 80).coerceIn(0, 100),
            resolutionScore = json.optInt("resolutionScore", specs.sharpnessScore).coerceIn(0, 100),
            dimensionsScore = json.optInt("dimensionsScore", 80).coerceIn(0, 100),
            visualDesignScore = json.optInt("visualDesignScore", 80).coerceIn(0, 100),
            summary = json.optString("summary", ""),
            readinessVerdict = ReadinessVerdict.fromRaw(json.optString("readinessVerdict")).name,
            specs = specs,
            recommendations = recommendations,
            issues = sortedIssues,
            unresolvedCount = sortedIssues.size,
            criticalCount = sortedIssues.count { it.severityEnum() == IssueSeverity.CRITICAL },
            localImageUri = localImageUri,
            contextNote = contextNote
        )
    }
}
