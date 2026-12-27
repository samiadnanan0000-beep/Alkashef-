package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.DesignReview
import com.example.data.ReadinessVerdict
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.ReviewsListState

@Composable
fun HistoryScreen(
    reviewsState: ReviewsListState,
    onOpenReview: (DesignReview) -> Unit,
    onDeleteReview: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    var query by remember { mutableStateOf("") }
    var selectedVerdict by remember { mutableStateOf<ReadinessVerdict?>(null) }
    var pendingDelete by remember { mutableStateOf<DesignReview?>(null) }

    val previewEmpty = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_history)
    } else null

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "سجل المراجعات",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "جميع تقارير الفحص المحفوظة محلياً على جهازك للمقارنة والرجوع إليها.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_search_input"),
                    shape = RoundedCornerShape(16.dp),
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("ابحث بالعنوان أو اللغة...") },
                    singleLine = true
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedVerdict == null,
                            onClick = { selectedVerdict = null },
                            label = { Text("الكل") }
                        )
                    }
                    items(ReadinessVerdict.entries) { verdict ->
                        FilterChip(
                            selected = selectedVerdict == verdict,
                            onClick = {
                                selectedVerdict = if (selectedVerdict == verdict) null else verdict
                            },
                            label = { Text(verdict.labelAr) }
                        )
                    }
                }
            }

            when (reviewsState) {
                is ReviewsListState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is ReviewsListState.Error -> {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = sem.errorContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, null, tint = sem.errorAccent)
                                Text(
                                    text = reviewsState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = sem.errorAccent
                                )
                            }
                        }
                    }
                }
                is ReviewsListState.Success -> {
                    val filtered = reviewsState.reviews.filter { review ->
                        val matchesQuery = query.isBlank() ||
                            review.title.contains(query, ignoreCase = true) ||
                            review.detectedLanguage.contains(query, ignoreCase = true)
                        val matchesVerdict = selectedVerdict == null || review.verdictEnum() == selectedVerdict
                        matchesQuery && matchesVerdict
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth(0.78f)
                                        .clip(RoundedCornerShape(22.dp)),
                                    shape = RoundedCornerShape(22.dp),
                                    border = BorderStroke(1.dp, sem.border.copy(alpha = 0.6f))
                                ) {
                                    AsyncImage(
                                        model = R.drawable.img_empty_history,
                                        contentDescription = stringResource(R.string.cd_empty_history),
                                        placeholder = previewEmpty,
                                        error = previewEmpty,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(4f / 3f)
                                    )
                                }
                                Text(
                                    text = if (reviewsState.reviews.isEmpty()) {
                                        "لا توجد مراجعات محفوظة بعد"
                                    } else {
                                        "لا توجد نتائج مطابقة للبحث"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "ابدأ بفحص أول تصميم من تبويب «الكاشف» ليظهر تقريره الكامل هنا.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        items(filtered, key = { it.id.ifBlank { it.title + it.overallScore } }) { review ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ReviewSummaryRowCard(
                                    review = review,
                                    onClick = { onOpenReview(review) },
                                    modifier = Modifier.weight(1f)
                                )
                                if (review.id.isNotBlank()) {
                                    IconButton(
                                        onClick = { pendingDelete = review },
                                        modifier = Modifier.testTag("delete_review_${review.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "حذف المراجعة",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (pendingDelete != null) {
        val target = pendingDelete!!
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("حذف التقرير؟") },
            text = { Text("سيتم حذف تقرير «${target.title}» وجميع رسائل المراجعة المرتبطة به نهائياً.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteReview(target.id)
                        pendingDelete = null
                    }
                ) {
                    Text("حذف", color = sem.errorAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}
