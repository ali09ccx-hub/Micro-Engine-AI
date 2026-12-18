package com.example

import android.content.Intent
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.FirestoreProjectsRepository
import com.example.export.ProjectExporter
import com.example.firebase.configureAppCheck
import com.example.model.EngineMode
import com.example.model.EngineTab
import com.example.ui.AuthScreen
import com.example.ui.EngineViewportWebView
import com.example.ui.ProjectsHubScreen
import com.example.ui.panels.AssetSearchPanel
import com.example.ui.panels.ExportPanel
import com.example.ui.panels.GeminiAssistantPanel
import com.example.ui.panels.MenuEditorPanel
import com.example.ui.panels.ModelFactoryPanel
import com.example.ui.panels.ScenePropertiesPanel
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.MicroEngineTheme
import com.example.ui.theme.PhosphorGreen
import com.example.viewmodel.MicroEngineUiState
import com.example.viewmodel.MicroEngineViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure Firebase App Check before Compose UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            MicroEngineTheme {
                MicroEngineRoot()
            }
        }
    }
}

@Composable
fun MicroEngineRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    if (currentUser == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = currentUser!!.uid
        val context = LocalContext.current
        key(uid) {
            val db = remember(uid) {
                FirebaseFirestore.getInstance(
                    context.applicationContext.getString(R.string.firestore_database_id)
                )
            }
            val repository = remember(uid, db) {
                FirestoreProjectsRepository(db, Firebase.auth)
            }
            val viewModel: MicroEngineViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        MicroEngineViewModel(
                            projectsRepo = repository,
                            currentUserId = uid,
                            filesDir = context.applicationContext.filesDir
                        )
                    }
                }
            )

            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val hubState by viewModel.projectsHubState.collectAsStateWithLifecycle()

            if (state.selectedProjectId == null) {
                ProjectsHubScreen(
                    hubState = hubState,
                    engineState = state,
                    onCreateProject = { title, desc, tag, tplId, aiPrompt ->
                        viewModel.createNewProject(title, desc, tag, tplId, aiPrompt)
                    },
                    onOpenProject = { cloudProj, playNow ->
                        viewModel.openCloudProject(cloudProj, playNow)
                    },
                    onDeleteProject = { projId ->
                        viewModel.deleteCloudProject(projId)
                    },
                    onClearToast = { viewModel.clearToast() },
                    onSignedOut = { currentUser = null }
                )
            } else {
                key(state.selectedProjectId) {
                    MicroEngineStudioScreen(
                        state = state,
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

@Composable
fun MicroEngineStudioScreen(
    state: MicroEngineUiState,
    viewModel: MicroEngineViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var exportGlbTrigger by remember { mutableIntStateOf(0) }
    var captureSnapshotTrigger by remember { mutableIntStateOf(0) }

    val glbSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("model/gltf-binary")
    ) { uri ->
        val b64 = state.pendingGlbExportBase64
        if (uri != null && b64 != null) {
            viewModel.writeGlbToUri(context, uri, b64)
        } else {
            viewModel.clearPendingGlbExport()
        }
    }

    val apkSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        if (uri != null) {
            viewModel.exportSignedApkToUri(context, uri)
        }
    }

    val apkIconPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.loadApkCustomIcon(context, uri)
        }
    }

    val zipSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.exportFivePlatformZipToUri(context, uri)
        }
    }

    val htmlSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val html = ProjectExporter.buildStandaloneHtml(state.project)
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(html.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    snackbarHostState.showSnackbar("تم تصدير لعبة HTML5 المستقلة بنجاح")
                }
            }
        }
    }

    val localAssetPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var fileName = "asset"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) fileName = cursor.getString(idx)
                }
            }
            val mime = context.contentResolver.getType(uri).orEmpty()
            viewModel.importLocalAssetFromUri(context, uri, fileName, mime)
        }
    }

    LaunchedEffect(state.pendingGlbExportBase64) {
        if (state.pendingGlbExportBase64 != null) {
            val safeName = state.factoryModelName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "model" }
            glbSaveLauncher.launch("$safeName.glb")
        }
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    BackHandler {
        when {
            state.isViewportFullscreen -> viewModel.setViewportFullscreen(false)
            state.engineMode == EngineMode.PLAY -> viewModel.setEngineMode(EngineMode.EDIT)
            state.activeTab != EngineTab.SCENE -> viewModel.setActiveTab(EngineTab.SCENE)
            else -> viewModel.closeProjectToHub()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudioTopBar(
                state = state,
                onBackToProjects = { viewModel.closeProjectToHub() },
                onToggleMode = { mode -> viewModel.setEngineMode(mode) },
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() }
            )
        },
        bottomBar = {
            if (state.engineMode != EngineMode.PLAY && !state.isViewportFullscreen) {
                BoxWithConstraints {
                    if (maxWidth < 600.dp) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.navigationBarsPadding()
                        ) {
                            EngineTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = state.activeTab == tab,
                                    onClick = { viewModel.setActiveTab(tab) },
                                    icon = { Icon(tabIcon(tab), contentDescription = tab.labelAr) },
                                    label = {
                                        Text(
                                            tabShortLabel(tab),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            val isWide = maxWidth >= 600.dp
            val isPlayMode = state.engineMode == EngineMode.PLAY
            val isExpandedViewport = isPlayMode || state.isViewportFullscreen

            val launchApkExport = {
                val rawName = state.apkAppName.ifBlank { state.project.projectName }
                    .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    .ifBlank { "micro_engine_game" }
                apkSaveLauncher.launch("$rawName.apk")
            }
            val launchApkShare = {
                viewModel.buildApkForShare(context) { apkFile ->
                    val shareUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        apkFile
                    )
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/vnd.android.package-archive"
                        putExtra(Intent.EXTRA_STREAM, shareUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "مشاركة / تثبيت ملف APK"))
                }
            }
            val launchPickApkIcon = {
                apkIconPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }

            if (isWide && !isExpandedViewport) {
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        EngineTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = state.activeTab == tab,
                                onClick = { viewModel.setActiveTab(tab) },
                                icon = { Icon(tabIcon(tab), contentDescription = tab.labelAr) },
                                label = { Text(tabShortLabel(tab)) }
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight()
                            .padding(8.dp)
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        EngineViewportHost(
                            state = state,
                            exportGlbTrigger = exportGlbTrigger,
                            captureSnapshotTrigger = captureSnapshotTrigger,
                            viewModel = viewModel,
                            onGlbExported = { b64 -> viewModel.onGlbExportedFromWebView(b64) },
                            onEngineError = { err ->
                                scope.launch { snackbarHostState.showSnackbar(err) }
                            }
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                    ) {
                        ActiveToolPanel(
                            state = state,
                            viewModel = viewModel,
                            onTriggerGlbExport = { exportGlbTrigger++ },
                            onTriggerVisionReview = { captureSnapshotTrigger++ },
                            onPickLocalAsset = { localAssetPicker.launch(arrayOf("*/*")) },
                            onPickApkIcon = launchPickApkIcon,
                            onExportApk = launchApkExport,
                            onShareApk = launchApkShare,
                            onExportZip = { zipSaveLauncher.launch("micro-engine-project.zip") },
                            onExportHtml = { htmlSaveLauncher.launch("micro-engine-game.html") }
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    val viewportWeight = if (isExpandedViewport) 1f else 0.42f
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(viewportWeight)
                            .padding(
                                horizontal = if (isExpandedViewport) 0.dp else 8.dp,
                                vertical = if (isExpandedViewport) 0.dp else 4.dp
                            )
                            .clip(RoundedCornerShape(if (isExpandedViewport) 0.dp else 14.dp))
                    ) {
                        EngineViewportHost(
                            state = state,
                            exportGlbTrigger = exportGlbTrigger,
                            captureSnapshotTrigger = captureSnapshotTrigger,
                            viewModel = viewModel,
                            onGlbExported = { b64 -> viewModel.onGlbExportedFromWebView(b64) },
                            onEngineError = { err ->
                                scope.launch { snackbarHostState.showSnackbar(err) }
                            }
                        )
                    }

                    if (!isExpandedViewport) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.58f)
                        ) {
                            ActiveToolPanel(
                                state = state,
                                viewModel = viewModel,
                                onTriggerGlbExport = { exportGlbTrigger++ },
                                onTriggerVisionReview = { captureSnapshotTrigger++ },
                                onPickLocalAsset = { localAssetPicker.launch(arrayOf("*/*")) },
                                onPickApkIcon = launchPickApkIcon,
                                onExportApk = launchApkExport,
                                onShareApk = launchApkShare,
                                onExportZip = { zipSaveLauncher.launch("micro-engine-project.zip") },
                                onExportHtml = { htmlSaveLauncher.launch("micro-engine-game.html") }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineViewportHost(
    state: MicroEngineUiState,
    exportGlbTrigger: Int,
    captureSnapshotTrigger: Int,
    viewModel: MicroEngineViewModel,
    onGlbExported: (String) -> Unit,
    onEngineError: (String) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        EngineViewportWebView(
            project = state.project,
            activeTab = state.activeTab,
            engineMode = state.engineMode,
            gizmoMode = state.gizmoMode,
            selectedObjectId = state.selectedObjectId,
            factoryParts = state.factoryParts,
            selectedFactoryPartId = state.selectedFactoryPartId,
            activeMenuTab = state.activeMenuTab,
            previewMenuOnViewport = state.previewMenuOnViewport,
            exportGlbTrigger = exportGlbTrigger,
            captureSnapshotTrigger = captureSnapshotTrigger,
            onObjectSelected = { id -> viewModel.selectObject(id) },
            onObjectTransformed = { id, pos, rot, scl ->
                viewModel.onViewportTransformCommitted(id, pos, rot, scl)
            },
            onFactoryPartSelected = { partId -> viewModel.selectFactoryPart(partId) },
            onFactoryPartTransformed = { partId, pos, rot, scl ->
                viewModel.onFactoryPartTransformed(partId, pos, rot, scl)
            },
            onGlbExported = onGlbExported,
            onPerfStats = viewModel::updatePerfDiagnostics,
            onSnapshotCaptured = viewModel::onViewportSnapshotCaptured,
            onModeChangedFromJs = { mode -> viewModel.setEngineMode(mode) },
            onEngineError = onEngineError,
            modifier = Modifier.fillMaxSize()
        )

        Surface(
            color = Color(0xCC0C0E14),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0x44FFFFFF)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            IconButton(
                onClick = { viewModel.toggleViewportFullscreen() },
                modifier = Modifier.testTag("viewport_fullscreen_btn")
            ) {
                Icon(
                    imageVector = if (state.isViewportFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                    contentDescription = if (state.isViewportFullscreen) "تصغير العارض" else "ملء الشاشة",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun ActiveToolPanel(
    state: MicroEngineUiState,
    viewModel: MicroEngineViewModel,
    onTriggerGlbExport: () -> Unit,
    onTriggerVisionReview: () -> Unit,
    onPickLocalAsset: () -> Unit,
    onPickApkIcon: () -> Unit,
    onExportApk: () -> Unit,
    onShareApk: () -> Unit,
    onExportZip: () -> Unit,
    onExportHtml: () -> Unit
) {
    when (state.activeTab) {
        EngineTab.SCENE -> ScenePropertiesPanel(
            state = state,
            onSetGizmoMode = viewModel::setGizmoMode,
            onAddObject = viewModel::addSceneObject,
            onInsertAsset = viewModel::insertAssetIntoScene,
            onOpenModelFactory = { viewModel.setActiveTab(EngineTab.MODEL_FACTORY) },
            onSelectObject = viewModel::selectObject,
            onUpdateSelected = viewModel::updateSelectedObject,
            onDeleteSelected = viewModel::deleteSelectedObject,
            onUpdatePs1 = viewModel::updatePs1Settings,
            onApplyEnvPreset = viewModel::applyEnvironmentPreset,
            onUpdateControls = viewModel::updatePlayerControls,
            onUpdatePerformance = viewModel::updatePerformanceSettings,
            onAddQuest = viewModel::addQuest,
            onToggleQuest = viewModel::toggleQuest,
            onToggleRule = viewModel::toggleLogicRule,
            onAddRule = viewModel::addLogicRule
        )
        EngineTab.GEMINI -> GeminiAssistantPanel(
            state = state,
            onGenerate = viewModel::generateWithGemini,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onUpdateHtmlSnippet = viewModel::updateCustomHtmlSnippet,
            onSelectModel = viewModel::setSelectedGeminiModel,
            onSelectWorkMode = viewModel::setGeminiWorkMode,
            onOpenPlayMode = { viewModel.setEngineMode(EngineMode.PLAY) },
            onSwitchToSceneTab = { viewModel.setActiveTab(EngineTab.SCENE) }
        )
        EngineTab.MODEL_FACTORY -> ModelFactoryPanel(
            state = state,
            onModelNameChange = viewModel::setFactoryModelName,
            onSelectPart = viewModel::selectFactoryPart,
            onAddPrimitive = viewModel::addFactoryPrimitive,
            onUpdatePart = viewModel::updateSelectedFactoryPart,
            onDeletePart = viewModel::deleteSelectedFactoryPart,
            onUndoFactory = viewModel::undoFactory,
            onRedoFactory = viewModel::redoFactory,
            onGenerateModelGemini = viewModel::generateFactoryModelWithGemini,
            onTriggerVisionReview = onTriggerVisionReview,
            onLoadTemplateIntoFactory = viewModel::loadAssetIntoFactory,
            onSaveToLibraryAndScene = viewModel::saveFactoryModelToLibraryAndScene,
            onTriggerGlbExport = onTriggerGlbExport,
            onInsertAssetToScene = viewModel::insertAssetIntoScene
        )
        EngineTab.MENU_EDITOR -> MenuEditorPanel(
            state = state,
            onSelectMenuTab = viewModel::setActiveMenuTab,
            onTogglePreview = viewModel::setPreviewMenuOnViewport,
            onUpdateMenu = viewModel::updateActiveMenu,
            onAddButton = viewModel::addMenuButton
        )
        EngineTab.ASSET_SEARCH -> AssetSearchPanel(
            state = state,
            onQueryChange = viewModel::updateAssetSearchQuery,
            onFilterChange = viewModel::updateAssetSearchFilter,
            onSearch = viewModel::searchAssetsWithGoogle,
            onDownloadImport = viewModel::downloadAndImportAsset,
            onOpenInAppBrowser = viewModel::openInAppBrowser,
            onPickLocalAsset = onPickLocalAsset,
            onDismissCorsFallback = viewModel::dismissCorsFallback
        )
        EngineTab.EXPORT -> ExportPanel(
            state = state,
            onApkNameChange = viewModel::updateApkAppName,
            onApkPackageSuffixChange = viewModel::updateApkPackageSuffix,
            onApkPresetIconSelected = viewModel::updateApkPresetIconStyle,
            onOrientationChange = viewModel::updateExportOrientation,
            onPickApkIconClick = onPickApkIcon,
            onExportApkDownloadClick = onExportApk,
            onShareApkClick = onShareApk,
            onExportHtmlClick = onExportHtml,
            onExportZipClick = onExportZip
        )
    }
}

@Composable
private fun StudioTopBar(
    state: MicroEngineUiState,
    onBackToProjects: () -> Unit,
    onToggleMode: (EngineMode) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackToProjects,
                    modifier = Modifier.testTag("back_to_projects_btn")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "العودة لقائمة المشاريع"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        state.project.projectName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = CrimsonPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (state.isSavingProject) "جاري الحفظ سحابياً..." else "micro engine • محفوظ سحابياً",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.isSavingProject) PhosphorGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onUndo,
                    enabled = state.undoCount > 0,
                    modifier = Modifier.testTag("topbar_undo_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "تراجع")
                }
                IconButton(
                    onClick = onRedo,
                    enabled = state.redoCount > 0,
                    modifier = Modifier.testTag("topbar_redo_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "إعادة")
                }

                val isPlay = state.engineMode == EngineMode.PLAY
                if (isPlay) {
                    OutlinedButton(
                        onClick = { onToggleMode(EngineMode.EDIT) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("mode_edit_btn")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "تحرير", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Edit")
                    }
                } else {
                    Button(
                        onClick = { onToggleMode(EngineMode.PLAY) },
                        colors = ButtonDefaults.buttonColors(containerColor = PhosphorGreen, contentColor = Color.Black),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("mode_play_btn")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "لعب", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: EngineTab) = when (tab) {
    EngineTab.SCENE -> Icons.Default.ViewInAr
    EngineTab.GEMINI -> Icons.Default.AutoAwesome
    EngineTab.MODEL_FACTORY -> Icons.Default.Widgets
    EngineTab.MENU_EDITOR -> Icons.AutoMirrored.Filled.MenuOpen
    EngineTab.ASSET_SEARCH -> Icons.Default.Search
    EngineTab.EXPORT -> Icons.Default.Archive
}

private fun tabShortLabel(tab: EngineTab) = when (tab) {
    EngineTab.SCENE -> "المشهد"
    EngineTab.GEMINI -> "Gemini"
    EngineTab.MODEL_FACTORY -> "النماذج"
    EngineTab.MENU_EDITOR -> "القوائم"
    EngineTab.ASSET_SEARCH -> "الأصول"
    EngineTab.EXPORT -> "التصدير"
}
