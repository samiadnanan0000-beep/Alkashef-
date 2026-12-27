package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.DesignReview
import com.example.data.IssueCategory
import com.example.data.IssueStatus
import com.example.data.ReviewMessage
import com.example.ui.components.severityColor
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalSemanticColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspectorScreen(
    review: DesignReview,
    selectedIssueId: String?,
    activeCategory: IssueCategory?,
    showOverlayPins: Boolean,
    activeTab: Int,
    guidedIndex: Int,
    messages: List<ReviewMessage>,
    streamingReply: String?,
    isChatSending: Boolean,
    actionError: String?,
    onBack: () -> Unit,
    onTogglePins: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onSelectIssue: (String) -> Unit,
    onSelectCategory: (IssueCategory?) -> Unit,
    onUpdateIssueStatus: (String, IssueStatus) -> Unit,
    onGuidedIndexChange: (Int) -> Unit,
    onSendChatMessage: (String) -> Unit,
    onShareReport: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val tabs = listOf(
        "الأخطاء (${review.issues.size})",
        "المراجعة",
        "التحليل الشامل"
    )
    val sem = LocalSemanticColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("inspector_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
            },
            title = {
                Column {
                    Text(
                        text = review.title.ifBlank { "لوحة الفحص" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${review.specs.widthPx}×${review.specs.heightPx} • ${review.detectedLanguage}",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = onTogglePins,
                    modifier = Modifier.testTag("toggle_pins_button")
                ) {
                    Icon(
                        imageVector = if (showOverlayPins) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = if (showOverlayPins) "إخفاء المؤشرات" else "إظهار المؤشرات",
                        tint = if (showOverlayPins) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onShareReport,
                    modifier = Modifier.testTag("share_report_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.action_share_report)
                    )
                }
            }
        )

        if (actionError != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clickable { onDismissError() },
                shape = RoundedCornerShape(12.dp),
                color = sem.errorContainer
            ) {
                Text(
                    text = actionError,
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.errorAccent,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 720.dp
            if (isWide) {
                // Canonical List-Detail / Side-by-Side layout for tablets/foldables
                Row(modifier = Modifier.fillMaxSize()) {
                    DesignAnnotationCanvas(
                        review = review,
                        selectedIssueId = selectedIssueId,
                        showOverlayPins = showOverlayPins,
                        onPinClick = { issueId ->
                            onSelectIssue(issueId)
                            onSelectTab(0)
                        },
                        modifier = Modifier
                            .weight(1.05f)
                            .fillMaxHeight()
                            .padding(12.dp)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        SecondaryTabRow(selectedTabIndex = activeTab) {
                            tabs.forEachIndexed { idx, title ->
                                Tab(
                                    selected = activeTab == idx,
                                    onClick = { onSelectTab(idx) },
                                    text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                        TabContentHost(
                            activeTab = activeTab,
                            review = review,
                            selectedIssueId = selectedIssueId,
                            activeCategory = activeCategory,
                            guidedIndex = guidedIndex,
                            messages = messages,
                            streamingReply = streamingReply,
                            isChatSending = isChatSending,
                            onSelectCategory = onSelectCategory,
                            onSelectIssue = onSelectIssue,
                            onUpdateIssueStatus = onUpdateIssueStatus,
                            onGuidedIndexChange = onGuidedIndexChange,
                            onSendChatMessage = onSendChatMessage
                        )
                    }
                }
            } else {
                // Phone layout: stacked interactive canvas + tabs
                Column(modifier = Modifier.fillMaxSize()) {
                    DesignAnnotationCanvas(
                        review = review,
                        selectedIssueId = selectedIssueId,
                        showOverlayPins = showOverlayPins,
                        onPinClick = { issueId ->
                            onSelectIssue(issueId)
                            onSelectTab(0)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                    SecondaryTabRow(selectedTabIndex = activeTab) {
                        tabs.forEachIndexed { idx, title ->
                            Tab(
                                selected = activeTab == idx,
                                onClick = { onSelectTab(idx) },
                                text = {
                                    Text(
                                        text = title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        TabContentHost(
                            activeTab = activeTab,
                            review = review,
                            selectedIssueId = selectedIssueId,
                            activeCategory = activeCategory,
                            guidedIndex = guidedIndex,
                            messages = messages,
                            streamingReply = streamingReply,
                            isChatSending = isChatSending,
                            onSelectCategory = onSelectCategory,
                            onSelectIssue = onSelectIssue,
                            onUpdateIssueStatus = onUpdateIssueStatus,
                            onGuidedIndexChange = onGuidedIndexChange,
                            onSendChatMessage = onSendChatMessage
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabContentHost(
    activeTab: Int,
    review: DesignReview,
    selectedIssueId: String?,
    activeCategory: IssueCategory?,
    guidedIndex: Int,
    messages: List<ReviewMessage>,
    streamingReply: String?,
    isChatSending: Boolean,
    onSelectCategory: (IssueCategory?) -> Unit,
    onSelectIssue: (String) -> Unit,
    onUpdateIssueStatus: (String, IssueStatus) -> Unit,
    onGuidedIndexChange: (Int) -> Unit,
    onSendChatMessage: (String) -> Unit
) {
    when (activeTab) {
        0 -> ErrorsTab(
            review = review,
            selectedIssueId = selectedIssueId,
            activeCategory = activeCategory,
            onSelectCategory = onSelectCategory,
            onSelectIssue = onSelectIssue,
            onUpdateIssueStatus = onUpdateIssueStatus
        )
        1 -> InteractiveReviewTab(
            review = review,
            guidedIndex = guidedIndex,
            messages = messages,
            streamingReply = streamingReply,
            isSending = isChatSending,
            onGuidedIndexChange = onGuidedIndexChange,
            onUpdateIssueStatus = onUpdateIssueStatus,
            onSendMessage = onSendChatMessage
        )
        else -> FullAuditTab(review = review)
    }
}

@Composable
private fun DesignAnnotationCanvas(
    review: DesignReview,
    selectedIssueId: String?,
    showOverlayPins: Boolean,
    onPinClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current

    Surface(
        modifier = modifier.clip(RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, sem.border)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = newScale
                        offset = if (newScale > 1.01f) {
                            Offset(offset.x + pan.x, offset.y + pan.y)
                        } else {
                            Offset.Zero
                        }
                    }
                }
        ) {
            val containerW = with(density) { maxWidth.toPx() }
            val containerH = with(density) { maxHeight.toPx() }

            // Compute exact ContentScale.Fit rect inside container using real image aspect ratio
            val imgW = review.specs.widthPx.takeIf { it > 0 }?.toFloat() ?: containerW
            val imgH = review.specs.heightPx.takeIf { it > 0 }?.toFloat() ?: containerH
            val imgAspect = imgW / imgH
            val boxAspect = if (containerH > 0f) containerW / containerH else 1f
            val drawnW: Float
            val drawnH: Float
            val leftOffset: Float
            val topOffset: Float
            if (imgAspect > boxAspect) {
                drawnW = containerW
                drawnH = containerW / imgAspect
                leftOffset = 0f
                topOffset = (containerH - drawnH) / 2f
            } else {
                drawnH = containerH
                drawnW = containerH * imgAspect
                leftOffset = (containerW - drawnW) / 2f
                topOffset = 0f
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            ) {
                if (review.localImageUri.isNotBlank()) {
                    AsyncImage(
                        model = review.localImageUri,
                        contentDescription = stringResource(R.string.cd_design_canvas),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "المعاينة المحلية غير متاحة على هذا الجهاز",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Draw normalized bounding boxes + interactive numbered pins
                if (showOverlayPins && review.issues.isNotEmpty() && review.localImageUri.isNotBlank()) {
                    val pinnedIssues = review.issues.filter { it.hasValidBounds() }
                    val colors = pinnedIssues.map { issue ->
                        severityColor(issue.severityEnum())
                    }

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        pinnedIssues.forEachIndexed { idx, issue ->
                            val isSelected = issue.issueId == selectedIssueId
                            val c = colors[idx]
                            val x1 = leftOffset + (issue.boxX1 / 1000f) * drawnW
                            val y1 = topOffset + (issue.boxY1 / 1000f) * drawnH
                            val x2 = leftOffset + (issue.boxX2 / 1000f) * drawnW
                            val y2 = topOffset + (issue.boxY2 / 1000f) * drawnH
                            val w = (x2 - x1).coerceAtLeast(16f)
                            val h = (y2 - y1).coerceAtLeast(16f)

                            drawRoundRect(
                                color = c.copy(alpha = if (isSelected) 0.25f else 0.12f),
                                topLeft = Offset(x1, y1),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(8f, 8f)
                            )
                            drawRoundRect(
                                color = c,
                                topLeft = Offset(x1, y1),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(8f, 8f),
                                style = Stroke(width = if (isSelected) 5f else 3f)
                            )
                        }
                    }

                    pinnedIssues.forEach { issue ->
                        val isSelected = issue.issueId == selectedIssueId
                        val c = severityColor(issue.severityEnum())
                        val pinX = leftOffset + (issue.boxX1 / 1000f) * drawnW
                        val pinY = topOffset + (issue.boxY1 / 1000f) * drawnH
                        val pinSizePx = with(density) { 48.dp.toPx() }
                        val badgeSize = if (isSelected) 28.dp else 22.dp

                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = (pinX - pinSizePx / 2f).roundToInt(),
                                        y = (pinY - pinSizePx / 2f).roundToInt()
                                    )
                                }
                                .size(48.dp)
                                .clickable { onPinClick(issue.issueId) }
                                .testTag("pin_marker_${issue.pinNumber}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier.size(badgeSize),
                                shape = CircleShape,
                                color = c,
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = Color.White
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${issue.pinNumber}",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.background
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Reset zoom pill when zoomed in
            if (scale > 1.05f) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            scale = 1f
                            offset = Offset.Zero
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ZoomOutMap,
                            contentDescription = "إعادة ضبط التكبير",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "إعادة الضبط",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
