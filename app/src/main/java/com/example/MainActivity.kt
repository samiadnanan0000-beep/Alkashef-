package com.example

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.core.getAppCheckDebugToken
import com.example.data.DesignReviewAiRepository
import com.example.data.DesignReviewRepository
import com.example.data.ImageAnalysisEngine
import com.example.data.PreferencesRepository
import com.example.data.UserPreferences
import com.example.ui.screens.AnalyzingScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InspectorScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.SmartDetectorTheme
import com.example.ui.viewmodel.InspectionState
import com.example.ui.viewmodel.SmartDetectorViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val prefsRepo = PreferencesRepository(applicationContext)

        setContent {
            val prefs by prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
            SmartDetectorTheme(themeMode = prefs.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SmartDetectorAppRoot(prefsRepo = prefsRepo)
                }
            }
        }
    }
}

private data class NavTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val mainTabs = listOf(
    NavTab(R.string.nav_home, Icons.Rounded.DocumentScanner, Icons.Outlined.DocumentScanner, "nav_home"),
    NavTab(R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History, "nav_history"),
    NavTab(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
private fun SmartDetectorAppRoot(prefsRepo: PreferencesRepository) {
    val context = LocalContext.current
    val viewModel: SmartDetectorViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SmartDetectorViewModel(
                    reviewRepo = DesignReviewRepository(context.applicationContext),
                    aiRepo = DesignReviewAiRepository(),
                    prefsRepo = prefsRepo
                )
            }
        }
    )
    SmartDetectorAppContent(viewModel = viewModel)
}

@Composable
private fun SmartDetectorAppContent(
    viewModel: SmartDetectorViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val reviewsState by viewModel.reviewsState.collectAsStateWithLifecycle()
    val selectedPreset by viewModel.selectedPreset.collectAsStateWithLifecycle()
    val selectedStrictness by viewModel.selectedStrictness.collectAsStateWithLifecycle()
    val contextNote by viewModel.contextNote.collectAsStateWithLifecycle()
    val inspectionState by viewModel.inspectionState.collectAsStateWithLifecycle()
    val selectedIssueId by viewModel.selectedIssueId.collectAsStateWithLifecycle()
    val activeCategory by viewModel.activeCategoryFilter.collectAsStateWithLifecycle()
    val showOverlayPins by viewModel.showOverlayPins.collectAsStateWithLifecycle()
    val activeInspectorTab by viewModel.activeInspectorTab.collectAsStateWithLifecycle()
    val guidedIndex by viewModel.guidedIssueIndex.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val isChatSending by viewModel.isChatSending.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()

    var currentTabIndex by remember { mutableIntStateOf(0) }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.startDesignInspection(context, uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCaptureUri
        if (success && uri != null) {
            viewModel.startDesignInspection(context, uri)
        }
    }

    val cameraDeniedMsg = stringResource(R.string.error_camera_denied)
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val outUri = ImageAnalysisEngine.createCaptureOutputUri(context)
            pendingCaptureUri = outUri
            takePictureLauncher.launch(outUri)
        } else {
            scope.launch { snackbarHostState.showSnackbar(cameraDeniedMsg) }
        }
    }

    val launchCamera = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val outUri = ImageAnalysisEngine.createCaptureOutputUri(context)
            pendingCaptureUri = outUri
            takePictureLauncher.launch(outUri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val launchGallery = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    // Back from non-home tab returns to home
    BackHandler(enabled = inspectionState is InspectionState.Idle && currentTabIndex != 0) {
        currentTabIndex = 0
    }

    when (val state = inspectionState) {
        is InspectionState.Analyzing -> {
            BackHandler { viewModel.cancelInspection() }
            AnalyzingScreen(
                state = state,
                onCancel = { viewModel.cancelInspection() }
            )
        }

        is InspectionState.Error -> {
            BackHandler { viewModel.closeInspector() }
            InspectionErrorScreen(
                message = state.message,
                onRetry = { viewModel.retryLastInspection(context) },
                onBack = { viewModel.closeInspector() }
            )
        }

        is InspectionState.Active -> {
            InspectorScreen(
                review = state.review,
                selectedIssueId = selectedIssueId,
                activeCategory = activeCategory,
                showOverlayPins = showOverlayPins,
                activeTab = activeInspectorTab,
                guidedIndex = guidedIndex,
                messages = messages,
                streamingReply = streamingReply,
                isChatSending = isChatSending,
                actionError = actionError,
                onBack = { viewModel.closeInspector() },
                onTogglePins = { viewModel.toggleOverlayPins() },
                onSelectTab = { viewModel.setInspectorTab(it) },
                onSelectIssue = { viewModel.selectIssue(it) },
                onSelectCategory = { viewModel.setCategoryFilter(it) },
                onUpdateIssueStatus = { id, status -> viewModel.updateIssueStatus(id, status) },
                onGuidedIndexChange = { viewModel.setGuidedIssueIndex(it) },
                onSendChatMessage = { viewModel.sendChatMessage(it) },
                onDismissError = { viewModel.clearActionError() },
                onShareReport = {
                    val shareText = viewModel.buildShareReportText(state.review)
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, state.review.title)
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "مشاركة تقرير الكاشف الذكي"))
                }
            )
        }

        is InspectionState.Idle -> {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 700.dp
                if (useRail) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .safeDrawingPadding()
                    ) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(Modifier.height(12.dp))
                            mainTabs.forEachIndexed { idx, tab ->
                                val selected = currentTabIndex == idx
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTabIndex = idx },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            MainTabContent(
                                tabIndex = currentTabIndex,
                                viewModel = viewModel,
                                preferences = preferences,
                                reviewsState = reviewsState,
                                selectedPreset = selectedPreset,
                                selectedStrictness = selectedStrictness,
                                contextNote = contextNote,
                                onPickFromGallery = launchGallery,
                                onCaptureCamera = launchCamera,
                                onSwitchTab = { currentTabIndex = it }
                            )
                        }
                    }
                } else {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        contentWindowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                            ) {
                                mainTabs.forEachIndexed { idx, tab ->
                                    val selected = currentTabIndex == idx
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTabIndex = idx },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .safeDrawingPadding()
                        ) {
                            MainTabContent(
                                tabIndex = currentTabIndex,
                                viewModel = viewModel,
                                preferences = preferences,
                                reviewsState = reviewsState,
                                selectedPreset = selectedPreset,
                                selectedStrictness = selectedStrictness,
                                contextNote = contextNote,
                                onPickFromGallery = launchGallery,
                                onCaptureCamera = launchCamera,
                                onSwitchTab = { currentTabIndex = it }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainTabContent(
    tabIndex: Int,
    viewModel: SmartDetectorViewModel,
    preferences: UserPreferences,
    reviewsState: com.example.ui.viewmodel.ReviewsListState,
    selectedPreset: com.example.data.DesignPreset,
    selectedStrictness: com.example.data.AuditStrictness,
    contextNote: String,
    onPickFromGallery: () -> Unit,
    onCaptureCamera: () -> Unit,
    onSwitchTab: (Int) -> Unit
) {
    when (tabIndex) {
        0 -> HomeScreen(
            reviewsState = reviewsState,
            selectedPreset = selectedPreset,
            selectedStrictness = selectedStrictness,
            contextNote = contextNote,
            onSelectPreset = viewModel::setPreset,
            onSelectStrictness = viewModel::setStrictness,
            onContextNoteChange = viewModel::setContextNote,
            onPickFromGallery = onPickFromGallery,
            onCaptureCamera = onCaptureCamera,
            onOpenReview = viewModel::openSavedReview,
            onSeeAllHistory = { onSwitchTab(1) }
        )
        1 -> HistoryScreen(
            reviewsState = reviewsState,
            onOpenReview = viewModel::openSavedReview,
            onDeleteReview = viewModel::deleteReview
        )
        else -> SettingsScreen(
            preferences = preferences,
            onSelectTheme = viewModel::setThemeMode,
            onSelectDefaultStrictness = viewModel::setDefaultStrictness
        )
    }
}

@Composable
private fun InspectionErrorScreen(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val sem = LocalSemanticColors.current
    val isAppCheckIssue = remember(message) {
        message.contains("App Check", ignoreCase = true) ||
            message.contains("رمز التحقق") ||
            message.contains("token is invalid", ignoreCase = true)
    }
    val debugToken = remember(isAppCheckIssue) {
        if (BuildConfig.DEBUG && isAppCheckIssue) getAppCheckDebugToken(context) else null
    }
    var copiedToken by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, sem.errorAccent.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = sem.errorAccent,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "تعذر إكمال فحص التصميم",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (debugToken != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, sem.border.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "رمز التحقق (Debug Token)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = debugToken,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Firebase App Check Debug Token", debugToken))
                                    copiedToken = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("copy_debug_token_button")
                            ) {
                                Icon(
                                    imageVector = if (copiedToken) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (copiedToken) "تم نسخ الرمز" else "نسخ رمز التحقق")
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(stringResource(R.string.action_back))
                    }
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("retry_analysis_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_retry), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

