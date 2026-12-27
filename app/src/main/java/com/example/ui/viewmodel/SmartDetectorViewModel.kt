package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AuditStrictness
import com.example.data.DesignIssue
import com.example.data.DesignPreset
import com.example.data.DesignReview
import com.example.data.DesignReviewAiRepository
import com.example.data.DesignReviewRepository
import com.example.data.ImageAnalysisEngine
import com.example.data.ImageSpecs
import com.example.data.IssueCategory
import com.example.data.IssueSeverity
import com.example.data.IssueStatus
import com.example.data.MessageRole
import com.example.data.PreferencesRepository
import com.example.data.ReadinessVerdict
import com.example.data.ReviewMessage
import com.example.data.UserPreferences
import com.example.ui.theme.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "SmartDetectorVM"

sealed interface ReviewsListState {
    data object Loading : ReviewsListState
    data class Success(val reviews: List<DesignReview>) : ReviewsListState
    data class Error(val message: String) : ReviewsListState
}

enum class AnalysisStage(val labelAr: String, val stepIndex: Int) {
    MEASURING("قياس الأبعاد والدقة والوضوح محلياً...", 0),
    AI_INSPECTING("فحص الإملاء والمنطق والتصميم بالذكاء الاصطناعي...", 1),
    SAVING("بناء المؤشرات وحفظ التقرير السحابي...", 2)
}

sealed interface InspectionState {
    data object Idle : InspectionState
    data class Analyzing(
        val previewUri: Uri,
        val stage: AnalysisStage,
        val streamedChars: Int = 0,
        val specs: ImageSpecs? = null
    ) : InspectionState
    data class Active(val review: DesignReview) : InspectionState
    data class Error(val message: String, val lastUri: Uri? = null) : InspectionState
}

class SmartDetectorViewModel(
    private val reviewRepo: DesignReviewRepository,
    private val aiRepo: DesignReviewAiRepository,
    private val prefsRepo: PreferencesRepository
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UserPreferences()
        )

    val reviewsState: StateFlow<ReviewsListState> = reviewRepo.observeReviews()
        .map<List<DesignReview>, ReviewsListState> { ReviewsListState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.e(TAG, "Failed observing reviews", rootError)
            emit(ReviewsListState.Error(rootError.localizedMessage ?: "تعذر تحميل سجل المراجعات."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ReviewsListState.Loading
        )

    private val _selectedPreset = MutableStateFlow(DesignPreset.AUTO)
    val selectedPreset: StateFlow<DesignPreset> = _selectedPreset.asStateFlow()

    private val _selectedStrictness = MutableStateFlow(AuditStrictness.COMPREHENSIVE)
    val selectedStrictness: StateFlow<AuditStrictness> = _selectedStrictness.asStateFlow()

    private val _contextNote = MutableStateFlow("")
    val contextNote: StateFlow<String> = _contextNote.asStateFlow()

    private val _inspectionState = MutableStateFlow<InspectionState>(InspectionState.Idle)
    val inspectionState: StateFlow<InspectionState> = _inspectionState.asStateFlow()

    private val _selectedIssueId = MutableStateFlow<String?>(null)
    val selectedIssueId: StateFlow<String?> = _selectedIssueId.asStateFlow()

    private val _activeCategoryFilter = MutableStateFlow<IssueCategory?>(null)
    val activeCategoryFilter: StateFlow<IssueCategory?> = _activeCategoryFilter.asStateFlow()

    private val _showOverlayPins = MutableStateFlow(true)
    val showOverlayPins: StateFlow<Boolean> = _showOverlayPins.asStateFlow()

    private val _activeInspectorTab = MutableStateFlow(0)
    val activeInspectorTab: StateFlow<Int> = _activeInspectorTab.asStateFlow()

    private val _messages = MutableStateFlow<List<ReviewMessage>>(emptyList())
    val messages: StateFlow<List<ReviewMessage>> = _messages.asStateFlow()

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _isChatSending = MutableStateFlow(false)
    val isChatSending: StateFlow<Boolean> = _isChatSending.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val _guidedIssueIndex = MutableStateFlow(0)
    val guidedIssueIndex: StateFlow<Int> = _guidedIssueIndex.asStateFlow()

    private var activeBitmapForChat: Bitmap? = null
    private var analysisJob: Job? = null
    private var messagesJob: Job? = null
    private var lastInspectedUri: Uri? = null

    init {
        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                if (_inspectionState.value is InspectionState.Idle) {
                    _selectedPreset.value = prefs.defaultPreset
                    _selectedStrictness.value = prefs.defaultStrictness
                }
            }
        }
    }

    fun setPreset(preset: DesignPreset) {
        _selectedPreset.value = preset
    }

    fun setStrictness(strictness: AuditStrictness) {
        _selectedStrictness.value = strictness
    }

    fun setContextNote(note: String) {
        _contextNote.value = note.take(1000)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setDefaultPreset(preset: DesignPreset) {
        viewModelScope.launch {
            prefsRepo.setDefaultPreset(preset)
            _selectedPreset.value = preset
        }
    }

    fun setDefaultStrictness(strictness: AuditStrictness) {
        viewModelScope.launch {
            prefsRepo.setDefaultStrictness(strictness)
            _selectedStrictness.value = strictness
        }
    }

    fun selectIssue(issueId: String?) {
        _selectedIssueId.value = issueId
        val active = (_inspectionState.value as? InspectionState.Active)?.review ?: return
        if (issueId != null) {
            val idx = active.issues.indexOfFirst { it.issueId == issueId }
            if (idx >= 0) _guidedIssueIndex.value = idx
        }
    }

    fun setCategoryFilter(category: IssueCategory?) {
        _activeCategoryFilter.value = category
    }

    fun toggleOverlayPins() {
        _showOverlayPins.value = !_showOverlayPins.value
    }

    fun setInspectorTab(index: Int) {
        _activeInspectorTab.value = index.coerceIn(0, 2)
    }

    fun setGuidedIssueIndex(index: Int) {
        val active = (_inspectionState.value as? InspectionState.Active)?.review ?: return
        if (active.issues.isEmpty()) return
        val bounded = index.coerceIn(0, active.issues.lastIndex)
        _guidedIssueIndex.value = bounded
        _selectedIssueId.value = active.issues[bounded].issueId
    }

    fun clearActionError() {
        _actionError.value = null
    }

    fun startDesignInspection(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        lastInspectedUri = uri
        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            _actionError.value = null
            _activeCategoryFilter.value = null
            _activeInspectorTab.value = 0
            _guidedIssueIndex.value = 0
            _showOverlayPins.value = true
            _messages.value = emptyList()
            _streamingReply.value = null

            _inspectionState.value = InspectionState.Analyzing(
                previewUri = uri,
                stage = AnalysisStage.MEASURING
            )

            val mediaResult = ImageAnalysisEngine.inspectAndPrepare(appContext, uri)
            val media = mediaResult.getOrElse { error ->
                _inspectionState.value = InspectionState.Error(
                    message = error.localizedMessage ?: "تعذر قراءة الصورة المحددة.",
                    lastUri = uri
                )
                return@launch
            }

            activeBitmapForChat?.takeIf { !it.isRecycled && it !== media.aiBitmap }?.recycle()
            activeBitmapForChat = media.aiBitmap

            _inspectionState.value = InspectionState.Analyzing(
                previewUri = uri,
                stage = AnalysisStage.AI_INSPECTING,
                streamedChars = 0,
                specs = media.specs
            )

            val aiResult = aiRepo.analyzeDesign(
                bitmap = media.aiBitmap,
                specs = media.specs,
                preset = _selectedPreset.value,
                strictness = _selectedStrictness.value,
                contextNote = _contextNote.value,
                localImageUri = media.previewUriString,
                onProgressChars = { chars ->
                    val current = _inspectionState.value
                    if (current is InspectionState.Analyzing) {
                        _inspectionState.value = current.copy(streamedChars = chars)
                    }
                }
            )

            val analyzedReview = aiResult.getOrElse { error ->
                if (error is CancellationException) throw error
                _inspectionState.value = InspectionState.Error(
                    message = error.localizedMessage ?: "فشل تحليل التصميم بالذكاء الاصطناعي.",
                    lastUri = uri
                )
                return@launch
            }

            _inspectionState.value = InspectionState.Analyzing(
                previewUri = uri,
                stage = AnalysisStage.SAVING,
                specs = media.specs
            )

            val saveResult = reviewRepo.createReview(analyzedReview)
            val savedReview = saveResult.getOrElse { error ->
                // Still show the completed analysis while surfacing the save warning
                _actionError.value = "تم التحليل بنجاح ولكن تعذر حفظ التقرير سحابياً: ${error.localizedMessage ?: ""}"
                analyzedReview
            }

            _selectedIssueId.value = savedReview.issues.firstOrNull()?.issueId
            _inspectionState.value = InspectionState.Active(savedReview)
            if (savedReview.id.isNotBlank()) {
                observeReviewMessages(savedReview.id)
            }
        }
    }

    fun retryLastInspection(context: Context) {
        val uri = lastInspectedUri ?: (_inspectionState.value as? InspectionState.Error)?.lastUri
        if (uri != null) {
            startDesignInspection(context, uri)
        }
    }

    fun cancelInspection() {
        analysisJob?.cancel()
        analysisJob = null
        _inspectionState.value = InspectionState.Idle
    }

    fun openSavedReview(review: DesignReview) {
        _activeCategoryFilter.value = null
        _activeInspectorTab.value = 0
        _guidedIssueIndex.value = 0
        _showOverlayPins.value = true
        _selectedIssueId.value = review.issues.firstOrNull()?.issueId
        _streamingReply.value = null
        activeBitmapForChat = null
        _inspectionState.value = InspectionState.Active(review)
        if (review.id.isNotBlank()) {
            observeReviewMessages(review.id)
        }
    }

    fun closeInspector() {
        messagesJob?.cancel()
        _inspectionState.value = InspectionState.Idle
        _selectedIssueId.value = null
        _streamingReply.value = null
    }

    private fun observeReviewMessages(reviewId: String) {
        messagesJob?.cancel()
        messagesJob = viewModelScope.launch {
            reviewRepo.observeMessages(reviewId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.e(TAG, "Failed observing chat messages", error)
                }
                .collect { list ->
                    _messages.value = list
                }
        }
    }

    fun updateIssueStatus(issueId: String, newStatus: IssueStatus) {
        val activeState = _inspectionState.value as? InspectionState.Active ?: return
        val review = activeState.review
        val updatedIssues = review.issues.map { item ->
            if (item.issueId == issueId) item.copy(status = newStatus.name) else item
        }
        val unresolved = updatedIssues.count { it.statusEnum() == IssueStatus.PENDING }
        val unresolvedCritical = updatedIssues.count {
            it.statusEnum() == IssueStatus.PENDING && it.severityEnum() == IssueSeverity.CRITICAL
        }
        val updatedVerdict = when {
            unresolvedCritical > 0 -> ReadinessVerdict.NOT_READY
            unresolved > 0 -> ReadinessVerdict.NEEDS_FIXES
            else -> ReadinessVerdict.READY
        }

        val updatedReview = review.copy(
            issues = updatedIssues,
            unresolvedCount = unresolved,
            readinessVerdict = updatedVerdict.name
        )
        _inspectionState.value = InspectionState.Active(updatedReview)

        if (review.id.isNotBlank()) {
            viewModelScope.launch {
                val res = reviewRepo.updateIssuesAndVerdict(review.id, updatedIssues, updatedVerdict)
                if (res.isFailure) {
                    _actionError.value = "تعذر مزامنة التعديل مع السحابة."
                }
            }
        }
    }

    fun sendChatMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _isChatSending.value) return
        val activeReview = (_inspectionState.value as? InspectionState.Active)?.review ?: return

        viewModelScope.launch {
            _isChatSending.value = true
            _actionError.value = null
            _streamingReply.value = ""

            val currentHistory = _messages.value
            val optimisticUser = ReviewMessage(
                id = "local_${System.currentTimeMillis()}",
                userId = activeReview.userId,
                role = MessageRole.USER.name,
                text = trimmed
            )
            if (activeReview.id.isBlank()) {
                _messages.value = currentHistory + optimisticUser
            } else {
                reviewRepo.addMessage(activeReview.id, MessageRole.USER, trimmed)
            }

            val result = aiRepo.sendReviewChatStream(
                review = activeReview,
                historyMessages = currentHistory,
                userMessage = trimmed,
                attachedBitmap = activeBitmapForChat?.takeIf { !it.isRecycled },
                onStreamingText = { partial ->
                    _streamingReply.value = partial
                }
            )

            _streamingReply.value = null
            _isChatSending.value = false

            result.fold(
                onSuccess = { reply ->
                    if (activeReview.id.isBlank()) {
                        _messages.value = _messages.value + ReviewMessage(
                            id = "local_m_${System.currentTimeMillis()}",
                            userId = activeReview.userId,
                            role = MessageRole.MODEL.name,
                            text = reply
                        )
                    } else {
                        reviewRepo.addMessage(activeReview.id, MessageRole.MODEL, reply)
                    }
                },
                onFailure = { err ->
                    _actionError.value = err.localizedMessage ?: "تعذر إرسال الرسالة إلى المساعد الذكي."
                }
            )
        }
    }

    fun deleteReview(reviewId: String) {
        viewModelScope.launch {
            val res = reviewRepo.deleteReview(reviewId)
            if (res.isFailure) {
                _actionError.value = "تعذر حذف التقرير من السحابة."
            }
        }
    }

    fun buildShareReportText(review: DesignReview): String = buildString {
        appendLine("تقرير الكاشف الذكي — ${review.title}")
        appendLine("════════════════════")
        appendLine("الدرجة الكلية: ${review.overallScore}/100 (${review.verdictEnum().labelAr})")
        appendLine("اللغة المكتشفة: ${review.detectedLanguage}")
        appendLine("المقاسات الفعلية: ${review.specs.widthPx} × ${review.specs.heightPx} px (${review.specs.aspectRatioLabel})")
        appendLine("الوضوح والحدة: ${review.specs.sharpnessScore}/100 — ${review.specs.clarityLabel}")
        appendLine("صالح للسوشيال ميديا: ${if (review.specs.socialReady) "نعم" else "لا"} | طباعة A4: ${if (review.specs.printA4Ready) "نعم" else "لا"}")
        appendLine()
        appendLine("الملخص:")
        appendLine(review.summary)
        if (review.issues.isNotEmpty()) {
            appendLine()
            appendLine("الأخطاء والملاحظات (${review.issues.size}):")
            review.issues.forEach { issue ->
                appendLine("${issue.pinNumber}. [${issue.severityEnum().labelAr} • ${issue.categoryEnum().labelAr}] (${issue.statusEnum().labelAr})")
                if (issue.originalText.isNotBlank()) appendLine("   الخطأ: ${issue.originalText}")
                if (issue.suggestedFix.isNotBlank()) appendLine("   التصحيح: ${issue.suggestedFix}")
                if (issue.explanation.isNotBlank()) appendLine("   السبب: ${issue.explanation}")
            }
        }
        if (review.recommendations.isNotEmpty()) {
            appendLine()
            appendLine("توصيات التحسين:")
            review.recommendations.forEachIndexed { i, rec ->
                appendLine("${i + 1}. $rec")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeBitmapForChat?.takeIf { !it.isRecycled }?.recycle()
        activeBitmapForChat = null
    }
}
