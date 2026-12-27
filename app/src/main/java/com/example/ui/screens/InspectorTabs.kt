package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DesignIssue
import com.example.data.DesignReview
import com.example.data.ImageAnalysisEngine
import com.example.data.IssueCategory
import com.example.data.IssueStatus
import com.example.data.MessageRole
import com.example.data.ReviewMessage
import com.example.ui.components.ScoreGaugeRing
import com.example.ui.components.SeverityBadge
import com.example.ui.components.StudioMetricTile
import com.example.ui.components.SubScoreBar
import com.example.ui.components.VerdictBadge
import com.example.ui.components.severityColor
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalSemanticColors

@Composable
fun ErrorsTab(
    review: DesignReview,
    selectedIssueId: String?,
    activeCategory: IssueCategory?,
    onSelectCategory: (IssueCategory?) -> Unit,
    onSelectIssue: (String) -> Unit,
    onUpdateIssueStatus: (String, IssueStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val filtered = remember(review.issues, activeCategory) {
        if (activeCategory == null) review.issues
        else review.issues.filter { it.categoryEnum() == activeCategory }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Filter chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = activeCategory == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("الكل (${review.issues.size})") },
                        modifier = Modifier.testTag("filter_all")
                    )
                }
                items(IssueCategory.entries.filter { cat -> review.issues.any { it.categoryEnum() == cat } }) { cat ->
                    val count = review.issues.count { it.categoryEnum() == cat }
                    FilterChip(
                        selected = activeCategory == cat,
                        onClick = { onSelectCategory(if (activeCategory == cat) null else cat) },
                        label = { Text("${cat.labelAr} ($count)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = sem.successContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, sem.success.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = sem.success,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = "ممتاز! لم تُكتشف أخطاء في هذا التصنيف",
                                style = MaterialTheme.typography.titleSmall,
                                color = sem.success
                            )
                            Text(
                                text = "يمكنك الاطلاع على التحليل الشامل والمواصفات التقنية في التبويب الثالث.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.issueId }) { issue ->
                IssueCard(
                    issue = issue,
                    isSelected = issue.issueId == selectedIssueId,
                    onClick = { onSelectIssue(issue.issueId) },
                    onAccept = { onUpdateIssueStatus(issue.issueId, IssueStatus.ACCEPTED) },
                    onDismiss = { onUpdateIssueStatus(issue.issueId, IssueStatus.DISMISSED) }
                )
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun IssueCard(
    issue: DesignIssue,
    isSelected: Boolean,
    onClick: () -> Unit,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    val sem = LocalSemanticColors.current
    val sevColor = severityColor(issue.severityEnum())
    val status = issue.statusEnum()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("issue_card_${issue.issueId}"),
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) sevColor else sem.border.copy(alpha = 0.65f)
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header row: Pin #, severity, category, language
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(26.dp),
                        shape = CircleShape,
                        color = sevColor
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${issue.pinNumber}",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.background
                            )
                        }
                    }
                    SeverityBadge(severity = issue.severityEnum())
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = issue.categoryEnum().labelAr,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (issue.language.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = issue.language,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Before -> After diff block
            if (issue.originalText.isNotBlank() || issue.suggestedFix.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (issue.originalText.isNotBlank()) {
                            Text(
                                text = "الخطأ: ${issue.originalText}",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDecoration = TextDecoration.LineThrough
                                ),
                                color = sem.errorAccent
                            )
                        }
                        if (issue.suggestedFix.isNotBlank()) {
                            Text(
                                text = "التصحيح: ${issue.suggestedFix}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = sem.success
                            )
                        }
                    }
                }
            }

            Text(
                text = issue.explanation,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Decision row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (status == IssueStatus.ACCEPTED) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = sem.successContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = sem.success, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تم اعتماد التصحيح", style = MaterialTheme.typography.labelMedium, color = sem.success)
                        }
                    }
                } else {
                    Button(
                        onClick = onAccept,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = sem.successContainer,
                            contentColor = sem.success
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("accept_issue_${issue.issueId}")
                    ) {
                        Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("اعتماد", maxLines = 1)
                    }
                }

                if (status == IssueStatus.DISMISSED) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("تم التجاهل", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                            .testTag("dismiss_issue_${issue.issueId}")
                    ) {
                        Icon(Icons.Rounded.Close, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تجاهل", maxLines = 1)
                    }
                }

                if (issue.hasValidBounds()) {
                    IconButton(
                        onClick = onClick,
                        modifier = Modifier.testTag("focus_pin_${issue.issueId}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GpsFixed,
                            contentDescription = "التركيز على الموضع في التصميم",
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveReviewTab(
    review: DesignReview,
    guidedIndex: Int,
    messages: List<ReviewMessage>,
    streamingReply: String?,
    isSending: Boolean,
    onGuidedIndexChange: (Int) -> Unit,
    onUpdateIssueStatus: (String, IssueStatus) -> Unit,
    onSendMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    var inputText by remember { mutableStateOf("") }
    val issues = review.issues
    val currentIssue = issues.getOrNull(guidedIndex.coerceIn(0, (issues.size - 1).coerceAtLeast(0)))

    val quickPrompts = listOf(
        "هل الدقة مناسبة للطباعة؟",
        "أعد صياغة العنوان بشكل أقصر",
        "ما أهم خطأ يجب تعديله الآن؟"
    )

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Step-by-step guided card
            if (currentIssue != null) {
                item {
                    val sevColor = severityColor(currentIssue.severityEnum())
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, sevColor.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "مراجعة خطأ ${guidedIndex + 1} من ${issues.size}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                SeverityBadge(severity = currentIssue.severityEnum())
                            }
                            Text(
                                text = currentIssue.reviewQuestion.ifBlank {
                                    "هل ترغب في اعتماد التعديل المقترح لهذه الملاحظة؟"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (currentIssue.suggestedFix.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = sem.successContainer.copy(alpha = 0.5f)
                                ) {
                                    Text(
                                        text = "المقترح: ${currentIssue.suggestedFix}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = sem.success,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        onUpdateIssueStatus(currentIssue.issueId, IssueStatus.ACCEPTED)
                                        if (guidedIndex < issues.lastIndex) onGuidedIndexChange(guidedIndex + 1)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("نعم، اعتمد")
                                }
                                OutlinedButton(
                                    onClick = {
                                        onUpdateIssueStatus(currentIssue.issueId, IssueStatus.DISMISSED)
                                        if (guidedIndex < issues.lastIndex) onGuidedIndexChange(guidedIndex + 1)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("تجاهل")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                OutlinedButton(
                                    onClick = { onGuidedIndexChange(guidedIndex - 1) },
                                    enabled = guidedIndex > 0,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("السابق")
                                }
                                OutlinedButton(
                                    onClick = { onGuidedIndexChange(guidedIndex + 1) },
                                    enabled = guidedIndex < issues.lastIndex,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("التالي")
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Embedded AI Chat header
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "محادثة المراجعة مع الكاشف الذكي",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Quick prompts
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickPrompts) { prompt ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(enabled = !isSending) { onSendMessage(prompt) }
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            if (messages.isEmpty() && streamingReply == null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, sem.border.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "اسألني عن أي خطأ إملائي أو لغوي أو اقتراح لتحسين الألوان أو المقاسات في هذا التصميم.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            items(messages, key = { it.id.ifBlank { "${it.role}_${it.text.hashCode()}" } }) { msg ->
                ChatBubble(isUser = msg.roleEnum() == MessageRole.USER, text = msg.text)
            }

            if (streamingReply != null) {
                item {
                    ChatBubble(
                        isUser = false,
                        text = streamingReply.ifBlank { "جاري التفكير ومراجعة التصميم..." }
                    )
                }
            }
        }

        // Chat composer
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("ناقش خطأً أو اسأل عن التصميم...") },
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 3,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = inputText.isNotBlank() && !isSending) {
                            val toSend = inputText
                            inputText = ""
                            onSendMessage(toSend)
                        }
                        .testTag("chat_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "إرسال",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(isUser: Boolean, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            modifier = Modifier.fillMaxWidth(0.86f)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
fun FullAuditTab(
    review: DesignReview,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val specs = review.specs

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Overall score hero
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, sem.border.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ScoreGaugeRing(
                        score = review.overallScore,
                        label = "الدرجة الكلية",
                        size = 118.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VerdictBadge(verdict = review.verdictEnum())
                        Text(
                            text = "اللغة المكتشفة: ${review.detectedLanguage}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = review.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Sub-scores card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, sem.border.copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "تفصيل تقييم التصميم",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SubScoreBar("الإملاء واللغة", review.spellingScore, Icons.Rounded.Spellcheck)
                    SubScoreBar("المنطق والمصداقية", review.logicScore, Icons.Rounded.Psychology)
                    SubScoreBar("الدقة والوضوح", review.resolutionScore, Icons.Rounded.HighQuality)
                    SubScoreBar("المقاسات والتناسب", review.dimensionsScore, Icons.Rounded.AspectRatio)
                    SubScoreBar("جودة التصميم والتباين", review.visualDesignScore, Icons.Rounded.ColorLens)
                }
            }
        }

        // Real On-Device Technical Specs
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "المواصفات التقنية الفعلية (مقاسة من الملف)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioMetricTile(
                        label = "الأبعاد بالبكسل",
                        value = "${specs.widthPx} × ${specs.heightPx}",
                        icon = Icons.Rounded.Straighten,
                        modifier = Modifier.weight(1f)
                    )
                    StudioMetricTile(
                        label = "نسبة العرض",
                        value = specs.aspectRatioLabel,
                        icon = Icons.Rounded.AspectRatio,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioMetricTile(
                        label = "مؤشر الحدة والوضوح",
                        value = "${specs.sharpnessScore}/100",
                        icon = Icons.Rounded.BlurOn,
                        valueColor = when {
                            specs.sharpnessScore >= 65 -> sem.success
                            specs.sharpnessScore >= 40 -> sem.warning
                            else -> sem.errorAccent
                        },
                        modifier = Modifier.weight(1f)
                    )
                    StudioMetricTile(
                        label = "حجم الملف / MP",
                        value = "${ImageAnalysisEngine.formatBytes(specs.fileSizeBytes)} • ${specs.megapixels}MP",
                        icon = Icons.Rounded.Storage,
                        modifier = Modifier.weight(1f)
                    )
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, sem.border.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "تقييم الوضوح: ${specs.clarityLabel}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ReadinessPill(
                                icon = Icons.Rounded.Share,
                                label = if (specs.socialReady) "صالح للسوشيال" else "ضعيف للسوشيال",
                                ready = specs.socialReady,
                                modifier = Modifier.weight(1f)
                            )
                            ReadinessPill(
                                icon = Icons.Rounded.Print,
                                label = if (specs.printA4Ready) "صالح لطباعة A4" else "دقة أقل من A4",
                                ready = specs.printA4Ready,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Prioritized Recommendations
        if (review.recommendations.isNotEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, sem.border.copy(alpha = 0.65f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lightbulb,
                                contentDescription = null,
                                tint = sem.warning,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "توصيات التحسين حسب الأولوية",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        review.recommendations.forEachIndexed { idx, rec ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "${idx + 1}.",
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = rec,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun ReadinessPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    ready: Boolean,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val bg = if (ready) sem.successContainer else sem.warningContainer
    val fg = if (ready) sem.success else sem.warning
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
