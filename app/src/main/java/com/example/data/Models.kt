package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class DesignPreset(
    val labelAr: String,
    val subtitleAr: String,
    val targetWidthPx: Int,
    val targetHeightPx: Int,
    val targetRatioLabel: String
) {
    AUTO("فحص ذكي تلقائي", "يتعرف على نوع التصميم", 0, 0, "Auto"),
    INSTAGRAM_POST("منشور إنستغرام", "1080 × 1080 px (1:1)", 1080, 1080, "1:1"),
    INSTAGRAM_STORY("ستوري / ريلز", "1080 × 1920 px (9:16)", 1080, 1920, "9:16"),
    PRINT_A4("بوستر طباعة A4", "2480 × 3508 px (300 DPI)", 2480, 3508, "A4"),
    YOUTUBE_THUMB("صورة يوتيوب", "1280 × 720 px (16:9)", 1280, 720, "16:9"),
    UI_SCREEN("واجهة تطبيق / ويب", "مراجعة التباين والمحاذاة", 1080, 2400, "UI"),
    BANNER("بانر إعلاني", "دقة عرض عالية وتناسب", 1920, 1080, "16:9");

    companion object {
        fun fromRaw(raw: String?): DesignPreset =
            entries.firstOrNull { it.name == raw } ?: AUTO
    }
}

enum class AuditStrictness(val labelAr: String, val descAr: String) {
    QUICK("سريع", "أهم الأخطاء الواضحة فقط"),
    COMPREHENSIVE("شامل", "إملاء + منطق + دقة + تصميم"),
    STRICT("صارم", "تدقيق احترافي دقيق قبل الطباعة");

    companion object {
        fun fromRaw(raw: String?): AuditStrictness =
            entries.firstOrNull { it.name == raw } ?: COMPREHENSIVE
    }
}

enum class IssueCategory(val labelAr: String) {
    SPELLING("إملائي"),
    GRAMMAR("نحوي"),
    LOGIC("منطقي"),
    LAYOUT("تنسيق"),
    RESOLUTION("دقة ووضوح"),
    CONTRAST("تباين ألوان"),
    ALIGNMENT("محاذاة");

    companion object {
        fun fromRaw(raw: String?): IssueCategory =
            entries.firstOrNull { it.name == raw } ?: LAYOUT
    }
}

enum class IssueSeverity(val labelAr: String, val priority: Int) {
    CRITICAL("حرج", 0),
    WARNING("تحذير", 1),
    INFO("ملاحظة", 2);

    companion object {
        fun fromRaw(raw: String?): IssueSeverity =
            entries.firstOrNull { it.name == raw } ?: INFO
    }
}

enum class IssueStatus(val labelAr: String) {
    PENDING("قيد المراجعة"),
    ACCEPTED("معتمد"),
    DISMISSED("متجاهل");

    companion object {
        fun fromRaw(raw: String?): IssueStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class ReadinessVerdict(val labelAr: String) {
    READY("جاهز للنشر"),
    NEEDS_FIXES("يحتاج تعديلات"),
    NOT_READY("غير جاهز للنشر");

    companion object {
        fun fromRaw(raw: String?): ReadinessVerdict =
            entries.firstOrNull { it.name == raw } ?: NEEDS_FIXES
    }
}

enum class MessageRole {
    USER,
    MODEL;

    companion object {
        fun fromRaw(raw: String?): MessageRole =
            entries.firstOrNull { it.name == raw } ?: MODEL
    }
}

@Keep
@IgnoreExtraProperties
data class ImageSpecs(
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val fileSizeBytes: Long = 0L,
    val aspectRatioLabel: String = "—",
    val sharpnessScore: Int = 0,
    val clarityLabel: String = "غير محدد",
    val megapixels: Double = 0.0,
    val socialReady: Boolean = false,
    val printA4Ready: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class DesignIssue(
    val issueId: String = "",
    val pinNumber: Int = 1,
    val category: String = IssueCategory.SPELLING.name,
    val severity: String = IssueSeverity.WARNING.name,
    val language: String = "غير محدد",
    val originalText: String = "",
    val suggestedFix: String = "",
    val explanation: String = "",
    val reviewQuestion: String = "",
    val boxX1: Int = 0,
    val boxY1: Int = 0,
    val boxX2: Int = 0,
    val boxY2: Int = 0,
    val status: String = IssueStatus.PENDING.name
) {
    fun hasValidBounds(): Boolean =
        boxX2 > boxX1 && boxY2 > boxY1 &&
            boxX1 in 0..1000 && boxX2 in 0..1000 &&
            boxY1 in 0..1000 && boxY2 in 0..1000

    fun categoryEnum(): IssueCategory = IssueCategory.fromRaw(category)
    fun severityEnum(): IssueSeverity = IssueSeverity.fromRaw(severity)
    fun statusEnum(): IssueStatus = IssueStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class DesignReview(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val preset: String = DesignPreset.AUTO.name,
    val strictness: String = AuditStrictness.COMPREHENSIVE.name,
    val detectedLanguage: String = "العربية",
    val overallScore: Int = 0,
    val spellingScore: Int = 0,
    val logicScore: Int = 0,
    val resolutionScore: Int = 0,
    val dimensionsScore: Int = 0,
    val visualDesignScore: Int = 0,
    val summary: String = "",
    val readinessVerdict: String = ReadinessVerdict.NEEDS_FIXES.name,
    val specs: ImageSpecs = ImageSpecs(),
    val recommendations: List<String> = emptyList(),
    val issues: List<DesignIssue> = emptyList(),
    val unresolvedCount: Int = 0,
    val criticalCount: Int = 0,
    val localImageUri: String = "",
    val contextNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun presetEnum(): DesignPreset = DesignPreset.fromRaw(preset)
    fun strictnessEnum(): AuditStrictness = AuditStrictness.fromRaw(strictness)
    fun verdictEnum(): ReadinessVerdict = ReadinessVerdict.fromRaw(readinessVerdict)
}

@Keep
@IgnoreExtraProperties
data class ReviewMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = MessageRole.MODEL.name,
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun roleEnum(): MessageRole = MessageRole.fromRaw(role)
}
