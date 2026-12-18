package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AssetCrawler
import com.example.ai.AssetSearchItem
import com.example.ai.GeminiEngineRepository
import com.example.ai.GroundedAssetSearchResult
import com.example.data.CloudGameProject
import com.example.data.FirestoreProjectsRepository
import com.example.export.ApkBuildConfig
import com.example.export.ApkExportBuilder
import com.example.export.ProjectExporter
import com.example.model.AssetKind
import com.example.model.EngineAsset
import com.example.model.EngineMode
import com.example.model.EngineTab
import com.example.model.EnvironmentSettings
import com.example.model.ExportOrientation
import com.example.model.GameMenus
import com.example.model.GameQuest
import com.example.model.GeminiModelOption
import com.example.model.GeminiWorkMode
import com.example.model.GizmoMode
import com.example.model.HorrorProject
import com.example.model.LogicRule
import com.example.model.MaterialPreset
import com.example.model.MenuButtonConfig
import com.example.model.MenuConfig
import com.example.model.ModelPart
import com.example.model.ObjectType
import com.example.model.PerfDiagnostics
import com.example.model.PerformanceSettings
import com.example.model.PlayerControlsConfig
import com.example.model.Ps1Settings
import com.example.model.SceneObject
import com.example.model.Vec3
import com.example.model.defaultOpenWorldObjects
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "MicroEngineVM"

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Loading(val label: String) : AiTaskState
    data class Success(val message: String) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

sealed interface ProjectsHubUiState {
    data object Loading : ProjectsHubUiState
    data class Success(val projects: List<CloudGameProject>) : ProjectsHubUiState
    data class Error(val message: String) : ProjectsHubUiState
}

data class ProjectTemplate(
    val id: String,
    val title: String,
    val description: String,
    val themeTag: String
)

val DEFAULT_PROJECT_TEMPLATES = listOf(
    ProjectTemplate(
        id = "blank",
        title = "عالم مفتوح فارغ",
        description = "أرضية نظيفة وإضاءة شمس طبيعية للبدء الحر بالذكاء الاصطناعي أو يدوياً",
        themeTag = "Open World"
    ),
    ProjectTemplate(
        id = "adventure",
        title = "عالم أكشن ومغامرة",
        description = "بيئة نهارية زاهية مع أهداف جمع، منصات قفز، وعدو دوري ذكي",
        themeTag = "Action Adventure"
    ),
    ProjectTemplate(
        id = "scifi",
        title = "مدينة الخيال العلمي",
        description = "أبراج نيون، إضاءات مستقبلية، ومنصات تفاعلية متوهجة",
        themeTag = "Sci-Fi Neon"
    ),
    ProjectTemplate(
        id = "forest",
        title = "غابة وفانتازيا",
        description = "أشجار، صخور، مهام استكشاف، وإضاءة غروب دافئة",
        themeTag = "Fantasy Forest"
    ),
    ProjectTemplate(
        id = "hospital",
        title = "المستشفى المهجور (PS1)",
        description = "ممر رعب كلاسيكي مع ضباب وكشاف يدوي وقواعد فزع",
        themeTag = "PS1 Horror"
    )
)

data class MicroEngineUiState(
    val selectedProjectId: String? = null,
    val activeProjectDescription: String = "",
    val activeProjectTheme: String = "Open World",
    val isCreatingProject: Boolean = false,
    val isSavingProject: Boolean = false,
    val activeTab: EngineTab = EngineTab.SCENE,
    val engineMode: EngineMode = EngineMode.EDIT,
    val isViewportFullscreen: Boolean = false,
    val gizmoMode: GizmoMode = GizmoMode.TRANSLATE,
    val project: HorrorProject = HorrorProject(),
    val selectedObjectId: String? = "ground_world",
    val undoCount: Int = 0,
    val redoCount: Int = 0,
    // Gemini AI + Model Selector + Work Modes
    val selectedGeminiModel: GeminiModelOption = GeminiModelOption.GEMINI_4_HYDROGEN,
    val geminiWorkMode: GeminiWorkMode = GeminiWorkMode.GAME_DEVELOPMENT,
    val aiTaskState: AiTaskState = AiTaskState.Idle,
    val geminiAddedItems: List<String> = emptyList(),
    val geminiLogs: List<String> = emptyList(),
    // Unified Performance Diagnostics
    val perfDiagnostics: PerfDiagnostics = PerfDiagnostics(),
    // Smart 3D Design Studio
    val factoryModelName: String = "شخصية مغامر 3D",
    val factoryParts: List<ModelPart> = defaultFactoryParts(),
    val selectedFactoryPartId: String? = "fp_torso",
    val factoryUndoCount: Int = 0,
    val factoryRedoCount: Int = 0,
    val factoryAiState: AiTaskState = AiTaskState.Idle,
    val factoryAppliedOps: List<String> = emptyList(),
    val factoryVisionState: AiTaskState = AiTaskState.Idle,
    val lastVisionReviewText: String = "",
    val pendingGlbExportBase64: String? = null,
    // Menu Editor
    val activeMenuTab: String = "mainMenu",
    val previewMenuOnViewport: Boolean = false,
    // Asset Search
    val assetSearchQuery: String = "low poly 3d character glb poly pizza",
    val assetSearchFilter: String = "ALL",
    val assetSearchState: AiTaskState = AiTaskState.Idle,
    val searchResults: GroundedAssetSearchResult? = null,
    val assetLibrary: List<EngineAsset> = emptyList(),
    val inAppBrowserUrl: String? = null,
    val corsFallbackItem: AssetSearchItem? = null,
    // Android APK Export
    val apkAppName: String = "",
    val apkPackageSuffix: String = "game",
    val apkPresetIconStyle: String = "PHOSPHOR_EYE",
    val apkCustomIconBitmap: Bitmap? = null,
    val isBuildingApk: Boolean = false,
    val lastBuiltApkFile: File? = null,
    val toastMessage: String? = null
)

fun defaultFactoryParts(): List<ModelPart> = listOf(
    ModelPart(
        id = "fp_torso",
        name = "القميص والجذع",
        primitive = ObjectType.BOX,
        position = Vec3(0.0, 1.15, 0.0),
        scale = Vec3(0.56, 0.68, 0.32),
        color = "#1E88E5",
        materialPreset = MaterialPreset.FABRIC,
        roughness = 0.90,
        rigRole = "TORSO",
        animType = "BREATHE"
    ),
    ModelPart(
        id = "fp_head",
        name = "الرأس",
        primitive = ObjectType.SPHERE,
        position = Vec3(0.0, 1.72, 0.0),
        scale = Vec3(0.38, 0.42, 0.38),
        color = "#F3C6A5",
        materialPreset = MaterialPreset.STANDARD,
        rigRole = "HEAD"
    ),
    ModelPart(
        id = "fp_leg_l",
        name = "الساق اليسرى",
        primitive = ObjectType.CYLINDER,
        position = Vec3(-0.15, 0.46, 0.0),
        scale = Vec3(0.18, 0.68, 0.18),
        color = "#2E3B4E",
        materialPreset = MaterialPreset.FABRIC,
        rigRole = "LIMB_L",
        animType = "WALK_SWING"
    ),
    ModelPart(
        id = "fp_leg_r",
        name = "الساق اليمنى",
        primitive = ObjectType.CYLINDER,
        position = Vec3(0.15, 0.46, 0.0),
        scale = Vec3(0.18, 0.68, 0.18),
        color = "#2E3B4E",
        materialPreset = MaterialPreset.FABRIC,
        rigRole = "LIMB_R",
        animType = "WALK_SWING"
    ),
    ModelPart(
        id = "fp_shoe_l",
        name = "الحذاء الأيسر",
        primitive = ObjectType.BOX,
        position = Vec3(-0.15, 0.08, 0.06),
        scale = Vec3(0.20, 0.14, 0.34),
        color = "#3E2723",
        materialPreset = MaterialPreset.LEATHER,
        roughness = 0.62
    ),
    ModelPart(
        id = "fp_shoe_r",
        name = "الحذاء الأيمن",
        primitive = ObjectType.BOX,
        position = Vec3(0.15, 0.08, 0.06),
        scale = Vec3(0.20, 0.14, 0.34),
        color = "#3E2723",
        materialPreset = MaterialPreset.LEATHER,
        roughness = 0.62
    )
)

class MicroEngineViewModel(
    private val projectsRepo: FirestoreProjectsRepository,
    private val currentUserId: String,
    private val filesDir: File
) : ViewModel() {

    private val aiRepo = GeminiEngineRepository()
    private val assetCrawler = AssetCrawler()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val undoStack = ArrayDeque<HorrorProject>()
    private val redoStack = ArrayDeque<HorrorProject>()
    private val factoryUndoStack = ArrayDeque<List<ModelPart>>()
    private val factoryRedoStack = ArrayDeque<List<ModelPart>>()
    private val localBinaryCache = mutableMapOf<String, Pair<String, String>>()
    private var cloudSaveJob: Job? = null

    private val _uiState = MutableStateFlow(MicroEngineUiState())
    val uiState: StateFlow<MicroEngineUiState> = _uiState.asStateFlow()

    val projectsHubState: StateFlow<ProjectsHubUiState> = projectsRepo.observeProjects(currentUserId)
        .map<List<CloudGameProject>, ProjectsHubUiState> { ProjectsHubUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(ProjectsHubUiState.Error(rootError.message ?: "تعذر الاتصال بقاعدة مشاريع الألعاب"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ProjectsHubUiState.Loading
        )

    init {
        observeCloudAssets()
    }

    private fun observeCloudAssets() {
        viewModelScope.launch {
            projectsRepo.observeAssets(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Cloud asset listener error: ${(firestoreError ?: error).message}")
                }
                .collect { cloudAssets ->
                    val merged = cloudAssets.map { asset ->
                        val cacheKey = "${asset.name}|${asset.sourceUrl}"
                        val cached = localBinaryCache[cacheKey]
                        if (cached != null) {
                            asset.copy(base64Data = cached.first, mimeType = cached.second)
                        } else asset
                    }
                    _uiState.update { state ->
                        val localOnly = state.assetLibrary.filter { local ->
                            merged.none { it.name == local.name && it.kind == local.kind }
                        }
                        state.copy(assetLibrary = merged + localOnly)
                    }
                }
        }
    }

    fun createNewProject(
        title: String,
        description: String,
        themeTag: String,
        templateId: String,
        initialGeminiPrompt: String = ""
    ) {
        val safeTitle = title.trim().take(80).ifBlank { "مشروع لعبة 3D" }
        val safeDesc = description.trim().take(300).ifBlank { "لعبة ثلاثية الأبعاد" }
        val safeTag = themeTag.trim().take(40).ifBlank { "Open World" }
        val templateProject = buildProjectFromTemplate(templateId, safeTitle)

        viewModelScope.launch {
            _uiState.update { it.copy(isCreatingProject = true) }
            val result = projectsRepo.createProject(
                userId = currentUserId,
                title = safeTitle,
                description = safeDesc,
                themeTag = safeTag,
                project = templateProject
            )
            result.onSuccess { newId ->
                undoStack.clear()
                redoStack.clear()
                _uiState.update {
                    it.copy(
                        selectedProjectId = newId,
                        activeProjectDescription = safeDesc,
                        activeProjectTheme = safeTag,
                        isCreatingProject = false,
                        project = templateProject,
                        selectedObjectId = templateProject.objects.firstOrNull()?.id,
                        activeTab = if (initialGeminiPrompt.isNotBlank()) EngineTab.GEMINI else EngineTab.SCENE,
                        engineMode = EngineMode.EDIT,
                        isViewportFullscreen = false,
                        undoCount = 0,
                        redoCount = 0,
                        aiTaskState = AiTaskState.Idle,
                        geminiAddedItems = emptyList(),
                        geminiLogs = emptyList(),
                        apkAppName = safeTitle,
                        toastMessage = "تم إنشاء مشروع «$safeTitle» وحفظه سحابياً"
                    )
                }
                if (initialGeminiPrompt.isNotBlank()) {
                    generateWithGemini(initialGeminiPrompt)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCreatingProject = false,
                        toastMessage = err.localizedMessage ?: "فشل إنشاء المشروع"
                    )
                }
            }
        }
    }

    fun openCloudProject(cloudProject: CloudGameProject, startInPlayMode: Boolean = false) {
        undoStack.clear()
        redoStack.clear()
        _uiState.update {
            it.copy(
                selectedProjectId = cloudProject.id,
                activeProjectDescription = cloudProject.description,
                activeProjectTheme = cloudProject.themeTag,
                project = cloudProject.project,
                selectedObjectId = cloudProject.project.objects.firstOrNull()?.id,
                activeTab = EngineTab.SCENE,
                engineMode = if (startInPlayMode) EngineMode.PLAY else EngineMode.EDIT,
                isViewportFullscreen = false,
                previewMenuOnViewport = false,
                undoCount = 0,
                redoCount = 0,
                aiTaskState = AiTaskState.Idle,
                geminiAddedItems = emptyList(),
                geminiLogs = emptyList(),
                apkAppName = cloudProject.project.projectName
            )
        }
    }

    fun closeProjectToHub() {
        val projectId = _uiState.value.selectedProjectId
        val project = _uiState.value.project
        val desc = _uiState.value.activeProjectDescription
        val theme = _uiState.value.activeProjectTheme
        cloudSaveJob?.cancel()
        if (projectId != null) {
            viewModelScope.launch {
                projectsRepo.updateProject(currentUserId, projectId, project, desc, theme)
            }
        }
        _uiState.update {
            it.copy(
                selectedProjectId = null,
                engineMode = EngineMode.EDIT,
                previewMenuOnViewport = false
            )
        }
    }

    fun deleteCloudProject(projectId: String) {
        viewModelScope.launch {
            val res = projectsRepo.deleteProject(currentUserId, projectId)
            res.onSuccess {
                _uiState.update { state ->
                    state.copy(
                        selectedProjectId = if (state.selectedProjectId == projectId) null else state.selectedProjectId,
                        toastMessage = "تم حذف المشروع"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(toastMessage = err.localizedMessage ?: "تعذر حذف المشروع")
                }
            }
        }
    }

    private fun scheduleCloudSave(project: HorrorProject) {
        val projectId = _uiState.value.selectedProjectId ?: return
        val desc = _uiState.value.activeProjectDescription
        val theme = _uiState.value.activeProjectTheme
        cloudSaveJob?.cancel()
        cloudSaveJob = viewModelScope.launch {
            delay(450)
            _uiState.update { it.copy(isSavingProject = true) }
            val result = projectsRepo.updateProject(currentUserId, projectId, project, desc, theme)
            _uiState.update { state ->
                if (result.isFailure) {
                    state.copy(
                        isSavingProject = false,
                        toastMessage = "تنبيه الحفظ السحابي: ${result.exceptionOrNull()?.localizedMessage ?: "فشل التحديث"}"
                    )
                } else {
                    state.copy(isSavingProject = false)
                }
            }
        }
    }

    private fun commitProjectChange(newProject: HorrorProject, recordUndo: Boolean = true) {
        val current = _uiState.value.project
        if (recordUndo && current != newProject) {
            if (undoStack.size >= 30) undoStack.removeFirst()
            undoStack.addLast(current)
            redoStack.clear()
        }
        _uiState.update {
            it.copy(
                project = newProject,
                undoCount = undoStack.size,
                redoCount = redoStack.size
            )
        }
        scheduleCloudSave(newProject)
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeLast()
        redoStack.addLast(_uiState.value.project)
        _uiState.update {
            it.copy(
                project = prev,
                undoCount = undoStack.size,
                redoCount = redoStack.size,
                toastMessage = "تم التراجع (Undo)"
            )
        }
        scheduleCloudSave(prev)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(_uiState.value.project)
        _uiState.update {
            it.copy(
                project = next,
                undoCount = undoStack.size,
                redoCount = redoStack.size,
                toastMessage = "تمت الإعادة (Redo)"
            )
        }
        scheduleCloudSave(next)
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun setActiveTab(tab: EngineTab) {
        _uiState.update { state ->
            val nextMode = if (tab == EngineTab.MENU_EDITOR) EngineMode.EDIT else state.engineMode
            state.copy(
                activeTab = tab,
                engineMode = nextMode,
                previewMenuOnViewport = tab == EngineTab.MENU_EDITOR
            )
        }
    }

    fun setEngineMode(mode: EngineMode) {
        _uiState.update {
            it.copy(
                engineMode = mode,
                previewMenuOnViewport = if (mode == EngineMode.PLAY) false else it.previewMenuOnViewport
            )
        }
    }

    fun toggleViewportFullscreen() {
        _uiState.update { it.copy(isViewportFullscreen = !it.isViewportFullscreen) }
    }

    fun setViewportFullscreen(fullscreen: Boolean) {
        _uiState.update { it.copy(isViewportFullscreen = fullscreen) }
    }

    fun setGizmoMode(gizmo: GizmoMode) {
        _uiState.update { it.copy(gizmoMode = gizmo) }
    }

    fun selectObject(id: String?) {
        _uiState.update { it.copy(selectedObjectId = id) }
    }

    fun updatePerfDiagnostics(stats: PerfDiagnostics) {
        _uiState.update { it.copy(perfDiagnostics = stats) }
    }

    fun onViewportTransformCommitted(id: String, posJson: String, rotJson: String, scaleJson: String) {
        runCatching {
            val pos = Vec3.fromJson(JSONObject(posJson))
            val rot = Vec3.fromJson(JSONObject(rotJson))
            val scl = Vec3.fromJson(JSONObject(scaleJson))
            val updatedObjs = _uiState.value.project.objects.map { obj ->
                if (obj.id == id) {
                    obj.copy(
                        position = pos,
                        rotation = rot,
                        scale = scl,
                        lockedByUser = true
                    )
                } else obj
            }
            commitProjectChange(_uiState.value.project.copy(objects = updatedObjs))
            _uiState.update { it.copy(toastMessage = "تم تحريك العنصر وقفله تلقائياً (lockedByUser)") }
        }
    }

    fun addSceneObject(type: ObjectType) {
        val count = _uiState.value.project.objects.size + 1
        val isLight = type == ObjectType.POINT_LIGHT || type == ObjectType.SPOT_LIGHT
        val defaultColor = when (type) {
            ObjectType.POINT_LIGHT, ObjectType.SPOT_LIGHT -> "#FFF3E0"
            ObjectType.TREE -> "#2E7D32"
            ObjectType.CAR -> "#E53935"
            ObjectType.ENEMY -> "#D32F2F"
            ObjectType.NPC -> "#1E88E5"
            ObjectType.COLLECTIBLE -> "#FFB300"
            ObjectType.DOOR, ObjectType.STAIRS -> "#8D6E63"
            else -> "#5C7699"
        }
        val behavior = when (type) {
            ObjectType.ENEMY -> "ENEMY_PATROL"
            ObjectType.COLLECTIBLE -> "COLLECTIBLE"
            ObjectType.DOOR -> "INTERACTIVE_DOOR"
            ObjectType.NPC -> "NPC_DIALOG"
            else -> "NONE"
        }
        val anim = when (type) {
            ObjectType.COLLECTIBLE -> "SPIN"
            ObjectType.ENEMY, ObjectType.NPC -> "BREATHE"
            else -> "NONE"
        }
        val newObj = SceneObject(
            id = "obj_${UUID.randomUUID().toString().take(6)}",
            name = "${type.labelAr} #$count",
            type = type,
            position = Vec3(0.0, if (isLight) 2.8 else 0.8, -3.0),
            color = defaultColor,
            emissive = if (isLight || type == ObjectType.COLLECTIBLE) defaultColor else "#000000",
            emissiveIntensity = if (isLight) 2.0 else if (type == ObjectType.COLLECTIBLE) 0.9 else 0.0,
            behaviorType = behavior,
            animType = anim
        )
        val updated = _uiState.value.project.copy(
            objects = _uiState.value.project.objects + newObj
        )
        commitProjectChange(updated)
        _uiState.update { it.copy(selectedObjectId = newObj.id) }
    }

    fun updateSelectedObject(transform: (SceneObject) -> SceneObject) {
        val selId = _uiState.value.selectedObjectId ?: return
        val updated = _uiState.value.project.objects.map {
            if (it.id == selId) transform(it) else it
        }
        commitProjectChange(_uiState.value.project.copy(objects = updated))
    }

    fun deleteSelectedObject() {
        val selId = _uiState.value.selectedObjectId ?: return
        val remaining = _uiState.value.project.objects.filterNot { it.id == selId }
        commitProjectChange(_uiState.value.project.copy(objects = remaining))
        _uiState.update { it.copy(selectedObjectId = remaining.firstOrNull()?.id) }
    }

    fun updatePs1Settings(transform: (Ps1Settings) -> Ps1Settings) {
        val proj = _uiState.value.project
        commitProjectChange(proj.copy(ps1Settings = transform(proj.ps1Settings)))
    }

    fun updateEnvironment(transform: (EnvironmentSettings) -> EnvironmentSettings) {
        val proj = _uiState.value.project
        commitProjectChange(proj.copy(environment = transform(proj.environment)))
    }

    fun applyEnvironmentPreset(presetKey: String) {
        val proj = _uiState.value.project
        val updated = when (presetKey) {
            "VIVID_DAY" -> proj.copy(
                environment = EnvironmentSettings("VIVID_DAY", "#74B9FF", "#FFF8E7", 1.5, false),
                ps1Settings = proj.ps1Settings.copy(enabled = false, fogDensity = 0.008)
            )
            "SUNSET_ADVENTURE" -> proj.copy(
                environment = EnvironmentSettings("SUNSET_ADVENTURE", "#FF8C61", "#FFD180", 1.35, true),
                ps1Settings = proj.ps1Settings.copy(enabled = false, fogDensity = 0.02, fogColor = "#FF8C61")
            )
            "NEON_SCIFI" -> proj.copy(
                environment = EnvironmentSettings("NEON_SCIFI", "#0B1026", "#7DF9FF", 1.1, true),
                ps1Settings = proj.ps1Settings.copy(enabled = false, fogDensity = 0.03, fogColor = "#0B1026")
            )
            "FANTASY_FOREST" -> proj.copy(
                environment = EnvironmentSettings("FANTASY_FOREST", "#88D498", "#FFF3B0", 1.3, true),
                ps1Settings = proj.ps1Settings.copy(enabled = false, fogDensity = 0.024, fogColor = "#88D498")
            )
            "PS1_HORROR" -> proj.copy(
                environment = EnvironmentSettings("PS1_HORROR", "#07090E", "#C8D6E5", 0.38, true),
                ps1Settings = proj.ps1Settings.copy(enabled = true, pixelScale = 0.45, fogDensity = 0.085, fogColor = "#07090E", scanlinesEnabled = true),
                playerControls = proj.playerControls.copy(enableFlashlight = true)
            )
            else -> proj.copy(
                environment = EnvironmentSettings("MINIMAL_OPEN", "#56CCF2", "#FFFFFF", 1.4, false),
                ps1Settings = proj.ps1Settings.copy(enabled = false, fogDensity = 0.005)
            )
        }
        commitProjectChange(updated)
        _uiState.update { it.copy(toastMessage = "تم تطبيق أجواء البيئة: $presetKey") }
    }

    fun updatePlayerControls(transform: (PlayerControlsConfig) -> PlayerControlsConfig) {
        val proj = _uiState.value.project
        commitProjectChange(proj.copy(playerControls = transform(proj.playerControls)))
    }

    fun updatePerformanceSettings(transform: (PerformanceSettings) -> PerformanceSettings) {
        val proj = _uiState.value.project
        commitProjectChange(proj.copy(performance = transform(proj.performance)))
    }

    fun updateExportOrientation(orientation: ExportOrientation) {
        commitProjectChange(_uiState.value.project.copy(exportOrientation = orientation))
    }

    fun addQuest(quest: GameQuest) {
        val proj = _uiState.value.project
        commitProjectChange(proj.copy(quests = proj.quests + quest))
    }

    fun toggleQuest(questId: String) {
        val proj = _uiState.value.project
        val updated = proj.quests.map { if (it.id == questId) it.copy(completed = !it.completed) else it }
        commitProjectChange(proj.copy(quests = updated))
    }

    fun updateCustomHtmlSnippet(html: String) {
        commitProjectChange(_uiState.value.project.copy(customHtmlSnippet = html))
    }

    fun toggleLogicRule(ruleId: String) {
        val rules = _uiState.value.project.logicRules.map {
            if (it.id == ruleId) it.copy(enabled = !it.enabled) else it
        }
        commitProjectChange(_uiState.value.project.copy(logicRules = rules))
    }

    fun addLogicRule(rule: LogicRule) {
        commitProjectChange(_uiState.value.project.copy(logicRules = _uiState.value.project.logicRules + rule))
    }

    // Gemini Model Selector & Work Modes
    fun setSelectedGeminiModel(option: GeminiModelOption) {
        _uiState.update { it.copy(selectedGeminiModel = option) }
    }

    fun setGeminiWorkMode(mode: GeminiWorkMode) {
        _uiState.update { it.copy(geminiWorkMode = mode) }
    }

    // Gemini Scene, Gameplay, Logic & Combined Generator
    fun generateWithGemini(prompt: String) {
        if (prompt.isBlank()) return
        val mode = _uiState.value.geminiWorkMode
        val modelOption = _uiState.value.selectedGeminiModel

        if (mode == GeminiWorkMode.MODELING_3D) {
            generateFactoryModelWithGemini(prompt)
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    aiTaskState = AiTaskState.Loading("جاري العمل عبر ${modelOption.labelAr} (${mode.labelAr})...")
                )
            }
            try {
                val res = aiRepo.generateSceneUpdate(
                    userPrompt = prompt,
                    currentProject = _uiState.value.project,
                    workMode = mode,
                    modelOption = modelOption
                )
                commitProjectChange(res.updatedProject)
                val lockNotice = if (res.skippedLockedIds.isNotEmpty()) {
                    " (تمت حماية ${res.skippedLockedIds.size} عناصر مقفلة)"
                } else ""
                val msg = res.summaryArabic + lockNotice
                _uiState.update {
                    it.copy(
                        selectedObjectId = res.updatedProject.objects.firstOrNull()?.id,
                        aiTaskState = AiTaskState.Success(msg),
                        geminiAddedItems = res.addedItems,
                        geminiLogs = listOf("✔ [${modelOption.modelId}] $msg") + it.geminiLogs.take(12)
                    )
                }
                // In COMBINED mode, auto-query web assets if Gemini requested external GLB/audio assets
                if (mode == GeminiWorkMode.COMBINED && res.suggestedAssetQueries.isNotEmpty()) {
                    searchAssetsWithGoogle(res.suggestedAssetQueries.first())
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini scene generation timed out", e)
                _uiState.update { it.copy(aiTaskState = AiTaskState.Error("انتهت مهلة الاتصال بـ Gemini. تأكد من الاتصال وحاول مجدداً.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini scene generation error", e)
                _uiState.update {
                    it.copy(aiTaskState = AiTaskState.Error(e.localizedMessage ?: "فشل توليد المشهد عبر Gemini"))
                }
            }
        }
    }

    // Smart 3D Design Studio with Direct Gemini Tooling + Undo/Redo + Vision Review
    private fun commitFactoryPartsChange(
        newParts: List<ModelPart>,
        newModelName: String = _uiState.value.factoryModelName,
        newSelectedId: String? = _uiState.value.selectedFactoryPartId,
        recordUndo: Boolean = true
    ) {
        val current = _uiState.value.factoryParts
        if (recordUndo && current != newParts) {
            if (factoryUndoStack.size >= 25) factoryUndoStack.removeFirst()
            factoryUndoStack.addLast(current)
            factoryRedoStack.clear()
        }
        _uiState.update {
            it.copy(
                factoryModelName = newModelName,
                factoryParts = newParts,
                selectedFactoryPartId = if (newSelectedId != null && newParts.any { p -> p.id == newSelectedId }) {
                    newSelectedId
                } else {
                    newParts.firstOrNull()?.id
                },
                factoryUndoCount = factoryUndoStack.size,
                factoryRedoCount = factoryRedoStack.size
            )
        }
    }

    fun undoFactory() {
        if (factoryUndoStack.isEmpty()) return
        val prev = factoryUndoStack.removeLast()
        factoryRedoStack.addLast(_uiState.value.factoryParts)
        _uiState.update {
            it.copy(
                factoryParts = prev,
                selectedFactoryPartId = prev.firstOrNull()?.id,
                factoryUndoCount = factoryUndoStack.size,
                factoryRedoCount = factoryRedoStack.size,
                toastMessage = "تم التراجع في الاستوديو 3D"
            )
        }
    }

    fun redoFactory() {
        if (factoryRedoStack.isEmpty()) return
        val next = factoryRedoStack.removeLast()
        factoryUndoStack.addLast(_uiState.value.factoryParts)
        _uiState.update {
            it.copy(
                factoryParts = next,
                selectedFactoryPartId = next.firstOrNull()?.id,
                factoryUndoCount = factoryUndoStack.size,
                factoryRedoCount = factoryRedoStack.size,
                toastMessage = "تمت الإعادة في الاستوديو 3D"
            )
        }
    }

    fun setFactoryModelName(name: String) {
        _uiState.update { it.copy(factoryModelName = name) }
    }

    fun selectFactoryPart(partId: String?) {
        _uiState.update { it.copy(selectedFactoryPartId = partId) }
    }

    fun addFactoryPrimitive(primitive: ObjectType) {
        val part = ModelPart(
            id = "fp_${UUID.randomUUID().toString().take(6)}",
            name = "${primitive.labelAr} ${_uiState.value.factoryParts.size + 1}",
            primitive = primitive,
            position = Vec3(0.0, 0.5, 0.0),
            scale = Vec3(0.6, 0.6, 0.6),
            color = "#4E8DF5"
        )
        commitFactoryPartsChange(_uiState.value.factoryParts + part, newSelectedId = part.id)
    }

    fun onFactoryPartTransformed(partId: String, posJson: String, rotJson: String, scaleJson: String) {
        runCatching {
            val pos = Vec3.fromJson(JSONObject(posJson))
            val rot = Vec3.fromJson(JSONObject(rotJson))
            val scl = Vec3.fromJson(JSONObject(scaleJson))
            val next = _uiState.value.factoryParts.map { p ->
                if (p.id == partId) p.copy(position = pos, rotation = rot, scale = scl) else p
            }
            commitFactoryPartsChange(next, newSelectedId = partId)
        }
    }

    fun updateSelectedFactoryPart(transform: (ModelPart) -> ModelPart) {
        val sel = _uiState.value.selectedFactoryPartId ?: return
        val next = _uiState.value.factoryParts.map { if (it.id == sel) transform(it) else it }
        commitFactoryPartsChange(next, newSelectedId = sel)
    }

    fun deleteSelectedFactoryPart() {
        val sel = _uiState.value.selectedFactoryPartId ?: return
        val rem = _uiState.value.factoryParts.filterNot { it.id == sel }
        commitFactoryPartsChange(rem, newSelectedId = rem.firstOrNull()?.id)
    }

    fun generateFactoryModelWithGemini(prompt: String) {
        if (prompt.isBlank()) return
        val modelOption = _uiState.value.selectedGeminiModel
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    factoryAiState = AiTaskState.Loading("يعمل Gemini (${modelOption.labelAr}) مباشرة بأدوات التصميم 3D...")
                )
            }
            try {
                val res = aiRepo.apply3dDesignTools(
                    prompt = prompt,
                    currentModelName = _uiState.value.factoryModelName,
                    currentParts = _uiState.value.factoryParts,
                    modelOption = modelOption
                )
                commitFactoryPartsChange(
                    newParts = res.parts,
                    newModelName = res.modelName
                )
                _uiState.update {
                    it.copy(
                        factoryAiState = AiTaskState.Success(res.notesArabic),
                        factoryAppliedOps = res.appliedActions,
                        geminiLogs = listOf("✔ [3D Studio] ${res.notesArabic}") + it.geminiLogs.take(12)
                    )
                }
            } catch (e: TimeoutCancellationException) {
                _uiState.update { it.copy(factoryAiState = AiTaskState.Error("انتهت مهلة أدوات التصميم 3D.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Model factory Gemini error", e)
                _uiState.update { it.copy(factoryAiState = AiTaskState.Error(e.localizedMessage ?: "فشل تنفيذ أدوات 3D")) }
            }
        }
    }

    fun onViewportSnapshotCaptured(snapshotDataUrl: String) {
        if (snapshotDataUrl.isBlank()) return
        val modelOption = _uiState.value.selectedGeminiModel
        viewModelScope.launch {
            _uiState.update {
                it.copy(factoryVisionState = AiTaskState.Loading("جاري مراجعة شكل النموذج بصرياً عبر Gemini Vision..."))
            }
            try {
                val res = aiRepo.reviewModelWithVision(
                    modelName = _uiState.value.factoryModelName,
                    currentParts = _uiState.value.factoryParts,
                    snapshotDataUrl = snapshotDataUrl,
                    modelOption = modelOption
                )
                if (res.correctedParts != null && res.correctedParts != _uiState.value.factoryParts) {
                    commitFactoryPartsChange(res.correctedParts)
                }
                _uiState.update {
                    it.copy(
                        factoryVisionState = AiTaskState.Success(res.reviewArabic),
                        lastVisionReviewText = res.reviewArabic,
                        factoryAppliedOps = res.appliedActions.ifEmpty { it.factoryAppliedOps }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vision review failed", e)
                _uiState.update {
                    it.copy(factoryVisionState = AiTaskState.Error(e.localizedMessage ?: "تعذرت المراجعة البصرية"))
                }
            }
        }
    }

    fun loadAssetIntoFactory(asset: EngineAsset) {
        if (asset.parts.isEmpty()) return
        commitFactoryPartsChange(asset.parts, newModelName = asset.name, newSelectedId = asset.parts.firstOrNull()?.id)
        _uiState.update {
            it.copy(toastMessage = "تم تحميل «${asset.name}» داخل الاستوديو 3D")
        }
    }

    fun saveFactoryModelToLibraryAndScene(addToScene: Boolean) {
        val state = _uiState.value
        if (state.factoryParts.isEmpty()) return
        val asset = EngineAsset(
            name = state.factoryModelName.ifBlank { "نموذج 3D مخصص" },
            kind = AssetKind.MODEL_FACTORY,
            parts = state.factoryParts
        )
        _uiState.update {
            it.copy(
                assetLibrary = listOf(asset) + it.assetLibrary,
                toastMessage = "تم حفظ «${asset.name}» في مكتبة المحرك السحابية"
            )
        }
        viewModelScope.launch {
            projectsRepo.saveAsset(currentUserId, asset)
        }
        if (addToScene) {
            insertAssetIntoScene(asset)
        }
    }

    fun insertAssetIntoScene(asset: EngineAsset) {
        val newObj = when (asset.kind) {
            AssetKind.MODEL_FACTORY -> SceneObject(
                id = "model_${UUID.randomUUID().toString().take(6)}",
                name = asset.name,
                type = ObjectType.CUSTOM_GROUP,
                position = Vec3(0.0, 0.0, -3.5),
                parts = asset.parts
            )
            AssetKind.GLB_MODEL -> SceneObject(
                id = "glb_${UUID.randomUUID().toString().take(6)}",
                name = asset.name,
                type = ObjectType.GLB_ASSET,
                position = Vec3(0.0, 0.0, -3.5),
                glbDataBase64 = asset.base64Data,
                glbSourceUrl = asset.sourceUrl
            )
            AssetKind.HORROR_AUDIO -> SceneObject(
                id = "sfx_${UUID.randomUUID().toString().take(6)}",
                name = "مصدر صوت: ${asset.name}",
                type = ObjectType.SPHERE,
                position = Vec3(0.0, 1.5, -5.0),
                scale = Vec3(0.35, 0.35, 0.35),
                color = "#00E676",
                emissive = "#00E676",
                emissiveIntensity = 1.5,
                audioUrl = if (asset.base64Data.isNotBlank()) "data:${asset.mimeType};base64,${asset.base64Data}" else asset.sourceUrl,
                audioSpatial = true
            )
        }
        commitProjectChange(_uiState.value.project.copy(objects = _uiState.value.project.objects + newObj))
        _uiState.update {
            it.copy(
                selectedObjectId = newObj.id,
                toastMessage = "تمت إضافة «${asset.name}» إلى المشهد"
            )
        }
    }

    fun onGlbExportedFromWebView(base64: String) {
        _uiState.update { it.copy(pendingGlbExportBase64 = base64) }
    }

    fun clearPendingGlbExport() {
        _uiState.update { it.copy(pendingGlbExportBase64 = null) }
    }

    fun writeGlbToUri(context: Context, uri: Uri, base64: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            }.onSuccess {
                _uiState.update { it.copy(toastMessage = "تم تصدير ملف GLB بنجاح", pendingGlbExportBase64 = null) }
            }.onFailure { err ->
                _uiState.update { it.copy(toastMessage = "فشل حفظ GLB: ${err.localizedMessage}", pendingGlbExportBase64 = null) }
            }
        }
    }

    // Visual RTL Menu Editor
    fun setActiveMenuTab(key: String) {
        _uiState.update { it.copy(activeMenuTab = key, previewMenuOnViewport = true) }
    }

    fun setPreviewMenuOnViewport(enabled: Boolean) {
        _uiState.update { it.copy(previewMenuOnViewport = enabled) }
    }

    fun updateActiveMenu(transform: (MenuConfig) -> MenuConfig) {
        val state = _uiState.value
        val menus = state.project.menus
        val updatedMenus = when (state.activeMenuTab) {
            "pauseMenu" -> menus.copy(pauseMenu = transform(menus.pauseMenu))
            "settingsMenu" -> menus.copy(settingsMenu = transform(menus.settingsMenu))
            else -> menus.copy(mainMenu = transform(menus.mainMenu))
        }
        commitProjectChange(state.project.copy(menus = updatedMenus))
    }

    fun addMenuButton(label: String, action: String) {
        updateActiveMenu { cfg ->
            cfg.copy(
                buttons = cfg.buttons + MenuButtonConfig(
                    id = "btn_${UUID.randomUUID().toString().take(5)}",
                    label = label,
                    action = action
                )
            )
        }
    }

    // Multi-Genre Google Search + Smart Asset Crawler
    fun updateAssetSearchQuery(q: String) {
        _uiState.update { it.copy(assetSearchQuery = q) }
    }

    fun updateAssetSearchFilter(filter: String) {
        _uiState.update { it.copy(assetSearchFilter = filter) }
    }

    fun searchAssetsWithGoogle(query: String) {
        if (query.isBlank()) return
        val modelOption = _uiState.value.selectedGeminiModel
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    assetSearchQuery = query,
                    assetSearchState = AiTaskState.Loading("جاري البحث عبر Google Search (${modelOption.labelAr})..."),
                    corsFallbackItem = null
                )
            }
            try {
                val res = aiRepo.searchGameAssets(query, _uiState.value.assetSearchFilter, modelOption)
                _uiState.update {
                    it.copy(
                        searchResults = res,
                        assetSearchState = AiTaskState.Success(
                            if (res.items.isNotEmpty()) "تم العثور على ${res.items.size} نتيجة"
                            else "تم جلب نتائج البحث من Google"
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                _uiState.update { it.copy(assetSearchState = AiTaskState.Error("انتهت مهلة البحث عبر Google.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Asset search failed", e)
                _uiState.update {
                    it.copy(assetSearchState = AiTaskState.Error(e.localizedMessage ?: "تعذر إتمام البحث في Google"))
                }
            }
        }
    }

    fun openInAppBrowser(url: String?) {
        _uiState.update { it.copy(inAppBrowserUrl = url) }
    }

    fun dismissCorsFallback() {
        _uiState.update { it.copy(corsFallbackItem = null) }
    }

    fun downloadAndImportAsset(item: AssetSearchItem) {
        viewModelScope.launch {
            _uiState.update { it.copy(toastMessage = "جاري فحص وجلب «${item.title}»...") }

            // 1. Try direct fetch first; if HTML page, crawl page to extract direct media/GLB links
            val resolvedUrl = withContext(Dispatchers.IO) {
                val normalized = AssetCrawler.normalizeDirectUrl(item.url)
                if (AssetCrawler.isDirectMediaUrl(normalized)) {
                    normalized
                } else {
                    val crawled = assetCrawler.extractAssetsFromPageUrl(normalized, item.kind)
                    crawled.extractedLinks.firstOrNull()?.url ?: normalized
                }
            }

            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder()
                        .url(resolvedUrl)
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            error("HTTP ${resp.code}")
                        }
                        val contentType = resp.header("Content-Type").orEmpty().lowercase()
                        val bytes = resp.body?.bytes() ?: error("ملف فارغ")
                        val isHtmlPage = contentType.contains("text/html")
                        val isBinaryAsset = !isHtmlPage && (
                            resolvedUrl.endsWith(".glb", true) ||
                                resolvedUrl.endsWith(".gltf", true) ||
                                resolvedUrl.endsWith(".mp3", true) ||
                                resolvedUrl.endsWith(".wav", true) ||
                                resolvedUrl.endsWith(".ogg", true) ||
                                contentType.contains("audio") ||
                                contentType.contains("model/gltf") ||
                                contentType.contains("octet-stream")
                            )
                        Triple(isBinaryAsset, contentType, bytes)
                    }
                }
            }
            outcome.onSuccess { (isBinary, mime, bytes) ->
                if (isBinary && bytes.size <= 10 * 1024 * 1024) {
                    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    val kind = if (item.kind.equals("AUDIO", true) || mime.contains("audio") ||
                        resolvedUrl.endsWith(".mp3", true) || resolvedUrl.endsWith(".wav", true) || resolvedUrl.endsWith(".ogg", true)
                    ) {
                        AssetKind.HORROR_AUDIO
                    } else {
                        AssetKind.GLB_MODEL
                    }
                    val finalMime = mime.ifBlank {
                        if (kind == AssetKind.HORROR_AUDIO) "audio/mpeg" else "model/gltf-binary"
                    }
                    val asset = EngineAsset(
                        name = item.title,
                        kind = kind,
                        base64Data = b64,
                        sourceUrl = resolvedUrl,
                        mimeType = finalMime
                    )
                    localBinaryCache["${asset.name}|${asset.sourceUrl}"] = b64 to finalMime
                    _uiState.update {
                        it.copy(
                            assetLibrary = listOf(asset) + it.assetLibrary,
                            toastMessage = "تم استيراد «${item.title}» تلقائياً إلى مكتبة المحرك!"
                        )
                    }
                    projectsRepo.saveAsset(currentUserId, asset)
                } else {
                    _uiState.update {
                        it.copy(
                            corsFallbackItem = item.copy(url = resolvedUrl),
                            toastMessage = "افتح الصفحة بالمتصفح الداخلي واضغط تحميل — سيلتقط المحرك الملف تلقائياً"
                        )
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Direct download fallback for $resolvedUrl", err)
                _uiState.update {
                    it.copy(
                        corsFallbackItem = item,
                        toastMessage = "تعذر الجلب المباشر (${err.message}) — استخدم المتصفح الداخلي أو الرفع اليدوي"
                    )
                }
            }
        }
    }

    fun importLocalAssetFromUri(context: Context, uri: Uri, displayName: String, mimeType: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("تعذر قراءة الملف")
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val isAudio = mimeType.startsWith("audio/") ||
                    displayName.endsWith(".mp3", true) ||
                    displayName.endsWith(".wav", true) ||
                    displayName.endsWith(".ogg", true)
                EngineAsset(
                    name = displayName.ifBlank { "أصل مستورد" },
                    kind = if (isAudio) AssetKind.HORROR_AUDIO else AssetKind.GLB_MODEL,
                    base64Data = b64,
                    mimeType = mimeType.ifBlank { if (isAudio) "audio/mpeg" else "model/gltf-binary" }
                )
            }.onSuccess { asset ->
                localBinaryCache["${asset.name}|${asset.sourceUrl}"] = asset.base64Data to asset.mimeType
                _uiState.update {
                    it.copy(
                        assetLibrary = listOf(asset) + it.assetLibrary,
                        corsFallbackItem = null,
                        toastMessage = "تم استيراد «${asset.name}» بنجاح"
                    )
                }
                projectsRepo.saveAsset(currentUserId, asset)
            }.onFailure { err ->
                _uiState.update { it.copy(toastMessage = "فشل استيراد الملف: ${err.localizedMessage}") }
            }
        }
    }

    // Android APK Export + Custom Name/Icon/Orientation
    fun updateApkAppName(name: String) {
        _uiState.update { it.copy(apkAppName = name.take(30)) }
    }

    fun updateApkPackageSuffix(suffix: String) {
        _uiState.update { it.copy(apkPackageSuffix = suffix.lowercase().replace(Regex("[^a-z0-9]"), "").take(18)) }
    }

    fun updateApkPresetIconStyle(style: String) {
        _uiState.update { it.copy(apkPresetIconStyle = style, apkCustomIconBitmap = null) }
    }

    fun clearApkCustomIcon() {
        _uiState.update { it.copy(apkCustomIconBitmap = null) }
    }

    fun loadApkCustomIcon(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                } ?: error("تعذر قراءة الصورة المختارة")
            }.onSuccess { bmp ->
                val scaled = Bitmap.createScaledBitmap(bmp, 256, 256, true)
                _uiState.update {
                    it.copy(
                        apkCustomIconBitmap = scaled,
                        toastMessage = "تم اختيار أيقونة التطبيق بنجاح"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(toastMessage = "تعذر تحميل الأيقونة: ${err.localizedMessage}") }
            }
        }
    }

    private fun currentApkConfig(): ApkBuildConfig {
        val state = _uiState.value
        val label = state.apkAppName.trim().ifBlank { state.project.projectName }.take(30).ifBlank { "Micro Game" }
        val pkg = ApkExportBuilder.sanitizePackageName(state.apkPackageSuffix.ifBlank { label })
        return ApkBuildConfig(
            appName = label,
            packageName = pkg,
            iconBitmap = state.apkCustomIconBitmap,
            presetIconStyle = state.apkPresetIconStyle,
            orientation = state.project.exportOrientation
        )
    }

    fun exportSignedApkToUri(context: Context, uri: Uri) {
        val proj = _uiState.value.project
        val cfg = currentApkConfig()
        viewModelScope.launch {
            _uiState.update { it.copy(isBuildingApk = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val shareDir = File(context.cacheDir, "exported_apks").apply { mkdirs() }
                    val safeFile = cfg.packageName.substringAfterLast('.').ifBlank { "game" }
                    val builtFile = File(shareDir, "$safeFile.apk")
                    ApkExportBuilder.buildSignedApkFile(context, proj, cfg, builtFile)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        builtFile.inputStream().use { it.copyTo(out) }
                    } ?: error("تعذر فتح مسار الحفظ")
                    builtFile
                }
            }
            result.onSuccess { builtFile ->
                _uiState.update {
                    it.copy(
                        isBuildingApk = false,
                        lastBuiltApkFile = builtFile,
                        toastMessage = "تم بناء APK منظم وموقّع (${cfg.orientation.labelAr}) بنجاح!"
                    )
                }
            }.onFailure { err ->
                Log.e(TAG, "APK export failed", err)
                _uiState.update {
                    it.copy(
                        isBuildingApk = false,
                        toastMessage = "تعذر بناء APK: ${err.localizedMessage}"
                    )
                }
            }
        }
    }

    fun buildApkForShare(context: Context, onReady: (File) -> Unit) {
        val proj = _uiState.value.project
        val cfg = currentApkConfig()
        viewModelScope.launch {
            _uiState.update { it.copy(isBuildingApk = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val shareDir = File(context.cacheDir, "exported_apks").apply { mkdirs() }
                    val safeFile = cfg.packageName.substringAfterLast('.').ifBlank { "game" }
                    val builtFile = File(shareDir, "$safeFile.apk")
                    ApkExportBuilder.buildSignedApkFile(context, proj, cfg, builtFile)
                    builtFile
                }
            }
            result.onSuccess { file ->
                _uiState.update {
                    it.copy(
                        isBuildingApk = false,
                        lastBuiltApkFile = file,
                        toastMessage = "تم تجهيز ملف APK موقّع وجاهز للمشاركة والتثبيت"
                    )
                }
                onReady(file)
            }.onFailure { err ->
                Log.e(TAG, "APK share build failed", err)
                _uiState.update {
                    it.copy(
                        isBuildingApk = false,
                        toastMessage = "فشل تجهيز APK: ${err.localizedMessage}"
                    )
                }
            }
        }
    }

    // Structured 5-Platform ZIP Export
    fun exportFivePlatformZipToUri(context: Context, uri: Uri) {
        val proj = _uiState.value.project
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    ProjectExporter.writeFivePlatformZip(proj, out, context)
                } ?: error("تعذر فتح ملف التصدير")
            }.onSuccess {
                _uiState.update { it.copy(toastMessage = "تم تصدير حزمة المشروع المنظمة بنجاح!") }
            }.onFailure { err ->
                _uiState.update { it.copy(toastMessage = "خطأ في التصدير: ${err.localizedMessage}") }
            }
        }
    }

    private fun buildProjectFromTemplate(templateId: String, title: String): HorrorProject {
        return when (templateId) {
            "adventure" -> HorrorProject(
                projectName = title,
                gameGenre = "أكشن ومغامرة",
                environment = EnvironmentSettings("VIVID_DAY", "#74B9FF", "#FFF8E7", 1.5, false),
                ps1Settings = Ps1Settings(enabled = false, fogDensity = 0.01),
                playerControls = PlayerControlsConfig(cameraMode = "THIRD_PERSON", enableJump = true, enableFlashlight = false),
                objects = listOf(
                    SceneObject("ground_adv", "أرضية المغامرة", ObjectType.PLANE, Vec3(0.0, 0.0, -4.0), Vec3(-1.5708, 0.0, 0.0), Vec3(36.0, 36.0, 1.0), "#3E6B48", materialPreset = MaterialPreset.STONE, castShadow = false),
                    SceneObject("arch_gate", "بوابة البداية", ObjectType.ARCH, Vec3(0.0, 1.4, -5.0), Vec3(), Vec3(2.4, 2.8, 0.8), "#B0BEC5", materialPreset = MaterialPreset.STONE),
                    SceneObject("gem_1", "جوهرة الطاقة", ObjectType.COLLECTIBLE, Vec3(2.5, 1.0, -7.0), Vec3(), Vec3(0.7, 0.7, 0.7), "#FFD54F", emissive = "#FFD54F", emissiveIntensity = 1.4, behaviorType = "COLLECTIBLE", animType = "SPIN"),
                    SceneObject("guard_bot", "حارس المنطقة", ObjectType.ENEMY, Vec3(-3.0, 0.9, -9.0), Vec3(), Vec3(0.9, 1.8, 0.9), "#E53935", materialPreset = MaterialPreset.METAL, behaviorType = "ENEMY_PATROL", animType = "WALK_SWING")
                ),
                quests = listOf(
                    GameQuest("q_gem", "اجمع جوهرة الطاقة", "اقترب من الجوهرة الذهبية لجمعها", "gem_1", false)
                ),
                menus = GameMenus(mainMenu = GameMenus().mainMenu.copy(title = title, subtitle = "انطلق في عالم المغامرات ثلاثي الأبعاد", accentColor = "#00E676"))
            )
            "scifi" -> HorrorProject(
                projectName = title,
                gameGenre = "خيال علمي نيون",
                environment = EnvironmentSettings("NEON_SCIFI", "#0B1026", "#7DF9FF", 1.1, true),
                ps1Settings = Ps1Settings(enabled = false, fogDensity = 0.025, fogColor = "#0B1026"),
                playerControls = PlayerControlsConfig(cameraMode = "FIRST_PERSON", enableJump = true, enableFlashlight = false),
                objects = listOf(
                    SceneObject("ground_scifi", "ساحة النيون", ObjectType.PLANE, Vec3(0.0, 0.0, -5.0), Vec3(-1.5708, 0.0, 0.0), Vec3(36.0, 36.0, 1.0), "#151D33", materialPreset = MaterialPreset.METAL, castShadow = false),
                    SceneObject("tower_neon", "برج البيانات", ObjectType.BOX, Vec3(0.0, 3.0, -10.0), Vec3(), Vec3(2.4, 6.0, 2.4), "#1E2A4A", materialPreset = MaterialPreset.METAL, emissive = "#00E5FF", emissiveIntensity = 0.9),
                    SceneObject("orb_core", "نواة الطاقة", ObjectType.COLLECTIBLE, Vec3(0.0, 1.2, -5.5), Vec3(), Vec3(0.8, 0.8, 0.8), "#00E5FF", emissive = "#00E5FF", emissiveIntensity = 2.0, behaviorType = "COLLECTIBLE", animType = "IDLE_BOB"),
                    SceneObject("neon_light", "إضاءة نيون", ObjectType.POINT_LIGHT, Vec3(0.0, 4.0, -6.0), Vec3(), Vec3(0.3, 0.3, 0.3), "#00E5FF", emissive = "#00E5FF", emissiveIntensity = 2.0, lightIntensity = 3.0)
                ),
                quests = listOf(
                    GameQuest("q_core", "التقط نواة الطاقة", "احصل على النواة الزرقاء المتوهجة", "orb_core", false)
                ),
                menus = GameMenus(mainMenu = GameMenus().mainMenu.copy(title = title, subtitle = "عالم المستقبل ثلاثي الأبعاد", accentColor = "#00E5FF"))
            )
            "forest" -> HorrorProject(
                projectName = title,
                gameGenre = "غابة وفانتازيا",
                environment = EnvironmentSettings("FANTASY_FOREST", "#88D498", "#FFF3B0", 1.35, true),
                ps1Settings = Ps1Settings(enabled = false, fogDensity = 0.02, fogColor = "#88D498"),
                playerControls = PlayerControlsConfig(cameraMode = "THIRD_PERSON", enableJump = true, enableFlashlight = false),
                objects = listOf(
                    SceneObject("ground_forest", "مروج الغابة", ObjectType.PLANE, Vec3(0.0, 0.0, -4.0), Vec3(-1.5708, 0.0, 0.0), Vec3(40.0, 40.0, 1.0), "#3A6B35", materialPreset = MaterialPreset.STONE, castShadow = false),
                    SceneObject("tree_1", "شجرة صنوبر 1", ObjectType.TREE, Vec3(-4.0, 1.6, -6.0), Vec3(), Vec3(1.5, 3.2, 1.5), "#2E7D32", materialPreset = MaterialPreset.WOOD),
                    SceneObject("tree_2", "شجرة صنوبر 2", ObjectType.TREE, Vec3(4.5, 1.8, -8.0), Vec3(), Vec3(1.7, 3.6, 1.7), "#256629", materialPreset = MaterialPreset.WOOD),
                    SceneObject("npc_guide", "المرشد الحكيم", ObjectType.NPC, Vec3(0.0, 0.9, -6.0), Vec3(), Vec3(0.8, 1.7, 0.8), "#FFB74D", behaviorType = "NPC_DIALOG", animType = "BREATHE")
                ),
                logicRules = listOf(
                    LogicRule("rule_guide", "ترحيب المرشد", "ON_PROXIMITY", "npc_guide", 3.5, "SHOW_MESSAGE", "مرحباً بك في الغابة السحرية! ابحث عن الكنز المخفي.")
                ),
                menus = GameMenus(mainMenu = GameMenus().mainMenu.copy(title = title, subtitle = "استكشف الغابة ثلاثية الأبعاد", accentColor = "#66BB6A"))
            )
            "hospital" -> HorrorProject(
                projectName = title,
                gameGenre = "رعب وبقاء PS1",
                environment = EnvironmentSettings("PS1_HORROR", "#07090E", "#B0BEC5", 0.38, true),
                ps1Settings = Ps1Settings(
                    enabled = true,
                    pixelScale = 0.45,
                    fogDensity = 0.085,
                    fogColor = "#07090E",
                    ambientColor = "#1D2436",
                    ambientIntensity = 0.35,
                    flashlightIntensity = 3.8,
                    flashlightColor = "#FFF2D6",
                    scanlinesEnabled = true
                ),
                playerControls = PlayerControlsConfig(cameraMode = "FIRST_PERSON", enableJump = true, enableFlashlight = true),
                objects = listOf(
                    SceneObject("floor_main", "أرضية الممر المهجور", ObjectType.PLANE, Vec3(0.0, 0.0, -6.0), Vec3(-1.5708, 0.0, 0.0), Vec3(14.0, 26.0, 1.0), "#252932", castShadow = false),
                    SceneObject("wall_left", "الجدار الأيسر", ObjectType.BOX, Vec3(-4.5, 2.1, -6.0), Vec3(), Vec3(0.5, 4.2, 24.0), "#39404A"),
                    SceneObject("wall_right", "الجدار الأيمن", ObjectType.BOX, Vec3(4.5, 2.1, -6.0), Vec3(), Vec3(0.5, 4.2, 24.0), "#39404A"),
                    SceneObject("medical_table", "طاولة فحص قديمة", ObjectType.BOX, Vec3(-1.6, 0.5, -5.0), Vec3(0.0, 0.2, 0.0), Vec3(1.6, 0.9, 1.0), "#4F5A66", materialPreset = MaterialPreset.METAL),
                    SceneObject("red_lamp", "مصباح طوارئ أحمر", ObjectType.POINT_LIGHT, Vec3(0.0, 3.6, -7.5), Vec3(), Vec3(0.3, 0.3, 0.3), "#FF2A2A", emissive = "#FF2A2A", emissiveIntensity = 2.0, lightIntensity = 2.8)
                ),
                logicRules = listOf(
                    LogicRule("rule_flicker", "وميض مصباح الطوارئ", "ON_TIMER", "red_lamp", 4.0, "FLICKER_LIGHT", "0.7")
                ),
                menus = GameMenus(mainMenu = GameMenus().mainMenu.copy(title = title, subtitle = "استخدم الكشاف واستكشف الممر", accentColor = "#E53935"))
            )
            else -> HorrorProject(
                projectName = title,
                gameGenre = "عالم مفتوح",
                environment = EnvironmentSettings("VIVID_DAY", "#74B9FF", "#FFF8E7", 1.45, false),
                ps1Settings = Ps1Settings(enabled = false, fogDensity = 0.012),
                playerControls = PlayerControlsConfig(cameraMode = "FIRST_PERSON", enableJump = true, enableFlashlight = false),
                objects = defaultOpenWorldObjects(),
                logicRules = emptyList(),
                menus = GameMenus(mainMenu = GameMenus().mainMenu.copy(title = title))
            )
        }
    }
}
