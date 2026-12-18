package com.example.ai

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.model.EnvironmentSettings
import com.example.model.GameMenus
import com.example.model.GameQuest
import com.example.model.GeminiModelOption
import com.example.model.GeminiWorkMode
import com.example.model.HorrorProject
import com.example.model.LogicRule
import com.example.model.MaterialPreset
import com.example.model.ModelPart
import com.example.model.ObjectType
import com.example.model.SceneObject
import com.example.model.Vec3
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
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
import java.util.UUID

private const val TAG = "GeminiEngineRepo"
private const val PRIMARY_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 38_000L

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
    "deadline exceeded",
)
private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)")
private val RAW_URL_REGEX = Regex("https?://[^\\s)\\]\"'<>]+")

data class GeminiSceneResult(
    val summaryArabic: String,
    val addedItems: List<String>,
    val updatedProject: HorrorProject,
    val skippedLockedIds: List<String>,
    val suggestedAssetQueries: List<String> = emptyList(),
    val modelFactoryPartsUpdate: List<ModelPart>? = null,
    val modelFactoryNameUpdate: String? = null
)

data class ModelDesignOperation(
    val op: String, // ADD_PART, UPDATE_PART, REMOVE_PART, SET_COLOR, SET_MATERIAL, SET_ANIMATION, CLEAR_ALL
    val partId: String = "",
    val targetName: String = "",
    val name: String = "",
    val primitive: String = "",
    val x: Double? = null,
    val y: Double? = null,
    val z: Double? = null,
    val sx: Double? = null,
    val sy: Double? = null,
    val sz: Double? = null,
    val rx: Double? = null,
    val ry: Double? = null,
    val rz: Double? = null,
    val color: String = "",
    val emissive: String = "",
    val materialPreset: String = "",
    val roughness: Double? = null,
    val metalness: Double? = null,
    val opacity: Double? = null,
    val parentId: String = "",
    val rigRole: String = "",
    val animType: String = ""
)

data class GeminiModelFactoryResult(
    val modelName: String,
    val parts: List<ModelPart>,
    val notesArabic: String,
    val appliedActions: List<String> = emptyList()
)

data class GeminiVisionReviewResult(
    val reviewArabic: String,
    val suggestedFixPrompt: String,
    val correctedParts: List<ModelPart>?,
    val appliedActions: List<String>
)

data class GroundedSearchSource(
    val title: String,
    val uri: String
)

data class AssetSearchItem(
    val title: String,
    val kind: String,
    val description: String,
    val url: String,
    val license: String
)

data class GroundedAssetSearchResult(
    val summaryText: String,
    val items: List<AssetSearchItem>,
    val groundingSources: List<GroundedSearchSource>,
    val searchSuggestionsHtml: String?
)

class GeminiEngineRepository {

    private val aiBackend by lazy { Firebase.ai(backend = GenerativeBackend.googleAI()) }

    // Shallow, reliable schemas (<= 2 levels) so Gemini constrained decoding never fails with 400
    private val flatObjectSchema = Schema.obj(
        properties = mapOf(
            "id" to Schema.string(),
            "name" to Schema.string(),
            "type" to Schema.enumeration(
                listOf(
                    "box", "cylinder", "sphere", "cone", "plane", "torus",
                    "capsule", "arch", "stairs", "door", "window", "tree", "car",
                    "enemy", "npc", "collectible", "point_light", "spot_light"
                )
            ),
            "x" to Schema.double(),
            "y" to Schema.double(),
            "z" to Schema.double(),
            "sx" to Schema.double(),
            "sy" to Schema.double(),
            "sz" to Schema.double(),
            "ry" to Schema.double(),
            "color" to Schema.string(),
            "emissive" to Schema.string(),
            "materialPreset" to Schema.enumeration(
                listOf("standard", "wood", "metal", "stone", "leather", "fabric", "glass", "emissive", "plastic")
            ),
            "behaviorType" to Schema.enumeration(
                listOf("NONE", "ENEMY_PATROL", "ENEMY_CHASE", "COLLECTIBLE", "INTERACTIVE_DOOR", "NPC_DIALOG")
            ),
            "animType" to Schema.enumeration(
                listOf("NONE", "IDLE_BOB", "SPIN", "WALK_SWING", "BREATHE", "FLICKER")
            ),
            "lightIntensity" to Schema.double()
        ),
        optionalProperties = listOf("emissive", "materialPreset", "behaviorType", "animType", "lightIntensity", "ry")
    )

    private val logicRuleSchema = Schema.obj(
        properties = mapOf(
            "id" to Schema.string(),
            "name" to Schema.string(),
            "triggerType" to Schema.enumeration(
                listOf("ON_PROXIMITY", "ON_INTERACT", "ON_TIMER", "ON_START", "ON_FLASHLIGHT_HIT")
            ),
            "targetObjectId" to Schema.string(),
            "radius" to Schema.double(),
            "actionType" to Schema.enumeration(
                listOf(
                    "PLAY_SOUND", "FLICKER_LIGHT", "SHOW_MESSAGE", "JUMPSCARE_SHAKE",
                    "TOGGLE_DOOR", "COLLECT_ITEM", "COMPLETE_QUEST", "END_GAME"
                )
            ),
            "paramText" to Schema.string(),
            "enabled" to Schema.boolean()
        )
    )

    private val questSchema = Schema.obj(
        properties = mapOf(
            "id" to Schema.string(),
            "title" to Schema.string(),
            "description" to Schema.string(),
            "targetObjectId" to Schema.string(),
            "rewardText" to Schema.string()
        )
    )

    private val sceneResponseSchema = Schema.obj(
        properties = mapOf(
            "summaryArabic" to Schema.string(),
            "addedItems" to Schema.array(items = Schema.string()),
            "projectName" to Schema.string(),
            "gameGenre" to Schema.string(),
            "stylePreset" to Schema.enumeration(
                listOf("VIVID_DAY", "SUNSET_ADVENTURE", "NEON_SCIFI", "FANTASY_FOREST", "PS1_HORROR", "MINIMAL_OPEN")
            ),
            "skyColor" to Schema.string(),
            "sunColor" to Schema.string(),
            "sunIntensity" to Schema.double(),
            "fogEnabled" to Schema.boolean(),
            "ps1Enabled" to Schema.boolean(),
            "fogDensity" to Schema.double(),
            "fogColor" to Schema.string(),
            "cameraMode" to Schema.enumeration(listOf("FIRST_PERSON", "THIRD_PERSON", "TOP_DOWN")),
            "moveSpeed" to Schema.double(),
            "jumpForce" to Schema.double(),
            "enableJump" to Schema.boolean(),
            "enableFlashlight" to Schema.boolean(),
            "actionButtonLabel" to Schema.string(),
            "flashlightIntensity" to Schema.double(),
            "autoOptimize" to Schema.boolean(),
            "objectsToAddOrUpdate" to Schema.array(items = flatObjectSchema),
            "objectIdsToRemove" to Schema.array(items = Schema.string()),
            "logicRules" to Schema.array(items = logicRuleSchema),
            "quests" to Schema.array(items = questSchema),
            "mainMenuTitle" to Schema.string(),
            "mainMenuSubtitle" to Schema.string(),
            "mainMenuAccentColor" to Schema.string(),
            "customHtmlSnippet" to Schema.string(),
            "assetSearchQueries" to Schema.array(items = Schema.string())
        ),
        optionalProperties = listOf(
            "addedItems", "gameGenre", "stylePreset", "skyColor", "sunColor", "sunIntensity",
            "fogEnabled", "cameraMode", "moveSpeed", "jumpForce", "enableJump", "enableFlashlight",
            "actionButtonLabel", "autoOptimize", "objectIdsToRemove", "quests",
            "mainMenuTitle", "mainMenuSubtitle", "mainMenuAccentColor", "customHtmlSnippet",
            "assetSearchQueries"
        )
    )

    private val modelOperationSchema = Schema.obj(
        properties = mapOf(
            "op" to Schema.enumeration(
                listOf("ADD_PART", "UPDATE_PART", "REMOVE_PART", "SET_COLOR", "SET_MATERIAL", "SET_ANIMATION", "CLEAR_ALL")
            ),
            "partId" to Schema.string(),
            "targetName" to Schema.string(),
            "name" to Schema.string(),
            "primitive" to Schema.enumeration(listOf("box", "cylinder", "sphere", "cone", "torus", "capsule", "arch")),
            "x" to Schema.double(),
            "y" to Schema.double(),
            "z" to Schema.double(),
            "sx" to Schema.double(),
            "sy" to Schema.double(),
            "sz" to Schema.double(),
            "rx" to Schema.double(),
            "ry" to Schema.double(),
            "rz" to Schema.double(),
            "color" to Schema.string(),
            "emissive" to Schema.string(),
            "materialPreset" to Schema.enumeration(
                listOf("standard", "wood", "metal", "stone", "leather", "fabric", "glass", "emissive", "plastic")
            ),
            "roughness" to Schema.double(),
            "metalness" to Schema.double(),
            "opacity" to Schema.double(),
            "parentId" to Schema.string(),
            "rigRole" to Schema.enumeration(listOf("NONE", "ROOT", "HEAD", "TORSO", "LIMB_L", "LIMB_R", "WHEEL", "ACCESSORY")),
            "animType" to Schema.enumeration(listOf("NONE", "IDLE_BOB", "SPIN", "WALK_SWING", "BREATHE", "FLICKER"))
        ),
        optionalProperties = listOf(
            "partId", "targetName", "name", "primitive", "x", "y", "z", "sx", "sy", "sz",
            "rx", "ry", "rz", "color", "emissive", "materialPreset", "roughness", "metalness",
            "opacity", "parentId", "rigRole", "animType"
        )
    )

    private val modelToolingSchema = Schema.obj(
        properties = mapOf(
            "modelName" to Schema.string(),
            "notesArabic" to Schema.string(),
            "operations" to Schema.array(items = modelOperationSchema)
        )
    )

    private val visionReviewSchema = Schema.obj(
        properties = mapOf(
            "reviewArabic" to Schema.string(),
            "suggestedFixPrompt" to Schema.string(),
            "operations" to Schema.array(items = modelOperationSchema)
        ),
        optionalProperties = listOf("suggestedFixPrompt", "operations")
    )

    private fun thinkingLevelFor(option: GeminiModelOption): ThinkingLevel =
        if (option.supportsMinimalThinking) ThinkingLevel.MINIMAL else ThinkingLevel.LOW

    private fun fallbackOptionFor(option: GeminiModelOption): GeminiModelOption =
        if (option == GeminiModelOption.GEMINI_3_5_FLASH_LITE) {
            GeminiModelOption.GEMINI_3_8_FLASH
        } else {
            GeminiModelOption.GEMINI_3_5_FLASH_LITE
        }

    private fun sceneSystemPrompt(workMode: GeminiWorkMode) = content {
        text(
            """
            أنت مهندس ألعاب 3D متعدد الأنواع في محرك "micro engine" (تعمل على ألعاب المغامرات، الأكشن، الخيال العلمي، المدن، السباقات، الغابات، وألعاب الرعب PS1).
            وضع العمل الحالي: ${workMode.labelAr}.
            المبادئ المكانية والرسومية:
            - اللاعب يبدأ عند (0, 1.65, 4) وينظر نحو -Z.
            - الأرضية plane تكون عند y=0 مع دوران rx=-1.5708. الكيانات والمباني والأشجار ترتكز بدقة فوق الأرضية عند y = sy/2 دون تداخل عشوائي.
            - لا تجعل المشهد مظلماً ما لم يطلب المستخدم لعبة رعب أو ليلاً؛ استخدم ألوان سماء وإضاءة شمس واضحة (VIVID_DAY أو NEON_SCIFI أو FANTASY_FOREST أو SUNSET_ADVENTURE).
            - يمكنك ضبط نظام اللعب الكامل: cameraMode (FIRST_PERSON / THIRD_PERSON / TOP_DOWN)، سرعة الحركة، القفز، الكشاف، زر التفاعل، الأعداء (ENEMY_PATROL / ENEMY_CHASE)، أغراض الجمع (COLLECTIBLE)، المهام (quests)، قواعد المنطق (logicRules)، والقائمة الرئيسية، إضافة إلى customHtmlSnippet للـ HUD (بـ pointer-events: none).
            - إذا احتاج المشهد مجسمات GLB أو مؤثرات صوتية حقيقية من الويب، أضف استعلامات بحث دقيقة في assetSearchQueries.
            - قاعدة صارمة: أي عنصر يحمل lockedByUser=true محمي تماماً؛ ممنوع تعديله أو حذفه أبداً.
            - اكتب ملخصاً عربياً واضحاً في summaryArabic، وقائمة تفصيلية في addedItems توضح كل ما أضيف أو عُدّل.
            """.trimIndent()
        )
    }

    private fun buildSceneModel(option: GeminiModelOption, workMode: GeminiWorkMode): GenerativeModel =
        aiBackend.generativeModel(
            modelName = option.modelId,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = sceneResponseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = thinkingLevelFor(option)
                }
            },
            systemInstruction = sceneSystemPrompt(workMode)
        )

    private fun buildModelToolingModel(option: GeminiModelOption): GenerativeModel =
        aiBackend.generativeModel(
            modelName = option.modelId,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = modelToolingSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = thinkingLevelFor(option)
                }
            }
        )

    private fun buildVisionReviewModel(option: GeminiModelOption): GenerativeModel =
        aiBackend.generativeModel(
            modelName = option.modelId,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = visionReviewSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = thinkingLevelFor(option)
                }
            }
        )

    private fun buildSearchModel(option: GeminiModelOption): GenerativeModel =
        aiBackend.generativeModel(
            modelName = option.modelId,
            tools = listOf(Tool.googleSearch()),
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = thinkingLevelFor(option)
                }
            }
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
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
            Log.w(TAG, "Primary model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateSceneUpdate(
        userPrompt: String,
        currentProject: HorrorProject,
        workMode: GeminiWorkMode = GeminiWorkMode.GAME_DEVELOPMENT,
        modelOption: GeminiModelOption = GeminiModelOption.GEMINI_4_HYDROGEN
    ): GeminiSceneResult {
        val lockedIds = currentProject.objects.filter { it.lockedByUser }.map { it.id }.toSet()
        val lockedSummary = if (lockedIds.isEmpty()) {
            "لا توجد عناصر مقفلة."
        } else {
            currentProject.objects.filter { it.lockedByUser }
                .joinToString("\n") { "- ${it.id} (${it.name}) [lockedByUser=true]" }
        }

        val existingObjectsSummary = currentProject.objects.joinToString("\n") { obj ->
            "- id=${obj.id}, name=${obj.name}, type=${obj.type.wireName}, pos=(${obj.position.x},${obj.position.y},${obj.position.z}), material=${obj.materialPreset.wireName}, behavior=${obj.behaviorType}, locked=${obj.lockedByUser}"
        }

        val fullPrompt = """
            طلب المستخدم:
            $userPrompt

            العناصر المحمية بـ lockedByUser (ممنوع تعديلها أو حذفها):
            $lockedSummary

            العناصر الحالية في المشهد:
            $existingObjectsSummary

            حالة المشروع: name=${currentProject.projectName}, genre=${currentProject.gameGenre}, stylePreset=${currentProject.environment.stylePreset}, cameraMode=${currentProject.playerControls.cameraMode}, enableJump=${currentProject.playerControls.enableJump}, enableFlashlight=${currentProject.playerControls.enableFlashlight}
        """.trimIndent()

        val primary = buildSceneModel(modelOption, workMode)
        val fallback = buildSceneModel(fallbackOptionFor(modelOption), workMode)

        val jsonString = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(fullPrompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val json = JSONObject(jsonString)
        val summaryArabic = json.optString("summaryArabic", "تم تحديث المشهد واللعبة بنجاح.")
        val newProjectName = json.optString("projectName", currentProject.projectName).ifBlank { currentProject.projectName }
        val newGenre = json.optString("gameGenre", currentProject.gameGenre).ifBlank { currentProject.gameGenre }

        val newStylePreset = json.optString("stylePreset", currentProject.environment.stylePreset)
            .ifBlank { currentProject.environment.stylePreset }
        val newEnv = EnvironmentSettings(
            stylePreset = newStylePreset,
            skyColor = json.optString("skyColor", currentProject.environment.skyColor).ifBlank { currentProject.environment.skyColor },
            sunColor = json.optString("sunColor", currentProject.environment.sunColor).ifBlank { currentProject.environment.sunColor },
            sunIntensity = json.optDouble("sunIntensity", currentProject.environment.sunIntensity).coerceIn(0.1, 4.0),
            fogEnabled = json.optBoolean("fogEnabled", currentProject.environment.fogEnabled)
        )

        val newPs1 = currentProject.ps1Settings.copy(
            enabled = json.optBoolean("ps1Enabled", currentProject.ps1Settings.enabled),
            fogDensity = json.optDouble("fogDensity", currentProject.ps1Settings.fogDensity).coerceIn(0.0, 0.35),
            fogColor = json.optString("fogColor", currentProject.ps1Settings.fogColor).ifBlank { currentProject.ps1Settings.fogColor },
            flashlightIntensity = json.optDouble("flashlightIntensity", currentProject.ps1Settings.flashlightIntensity).coerceIn(0.5, 10.0)
        )

        val newControls = currentProject.playerControls.copy(
            cameraMode = json.optString("cameraMode", currentProject.playerControls.cameraMode)
                .ifBlank { currentProject.playerControls.cameraMode },
            moveSpeed = json.optDouble("moveSpeed", currentProject.playerControls.moveSpeed).coerceIn(1.5, 16.0),
            jumpForce = json.optDouble("jumpForce", currentProject.playerControls.jumpForce).coerceIn(2.0, 16.0),
            enableJump = json.optBoolean("enableJump", currentProject.playerControls.enableJump),
            enableFlashlight = json.optBoolean("enableFlashlight", currentProject.playerControls.enableFlashlight),
            actionButtonLabel = json.optString("actionButtonLabel", currentProject.playerControls.actionButtonLabel)
                .ifBlank { currentProject.playerControls.actionButtonLabel }
        )

        val newPerf = currentProject.performance.copy(
            autoOptimize = json.optBoolean("autoOptimize", currentProject.performance.autoOptimize)
        )

        val removeIdsRaw = json.optJSONArray("objectIdsToRemove") ?: JSONArray()
        val removeIds = mutableSetOf<String>()
        val skippedLocked = mutableListOf<String>()
        for (i in 0 until removeIdsRaw.length()) {
            val id = removeIdsRaw.optString(i)
            if (id in lockedIds) {
                skippedLocked.add(id)
            } else if (id.isNotBlank()) {
                removeIds.add(id)
            }
        }

        val mergedObjects = currentProject.objects
            .filterNot { it.id in removeIds && !it.lockedByUser }
            .associateBy { it.id }
            .toMutableMap()

        val previousIds = currentProject.objects.map { it.id }.toSet()
        val diffAddedObjects = mutableListOf<String>()
        val diffUpdatedObjects = mutableListOf<String>()

        val addOrUpdateArr = json.optJSONArray("objectsToAddOrUpdate") ?: JSONArray()
        for (i in 0 until addOrUpdateArr.length()) {
            val o = addOrUpdateArr.optJSONObject(i) ?: continue
            val objId = o.optString("id", "obj_${UUID.randomUUID().toString().take(6)}")
            if (objId in lockedIds) {
                skippedLocked.add(objId)
                continue
            }
            val existing = mergedObjects[objId]
            val parsedType = ObjectType.fromWire(o.optString("type", "box"))
            val parsedName = o.optString("name", "عنصر 3D")
            val matPreset = MaterialPreset.fromWire(
                o.optString("materialPreset", existing?.materialPreset?.wireName ?: "standard")
            )
            val emissiveStr = o.optString("emissive", "#000000").ifBlank { "#000000" }
            val parsed = SceneObject(
                id = objId,
                name = parsedName,
                type = parsedType,
                position = Vec3(
                    o.optDouble("x", 0.0),
                    o.optDouble("y", 0.5),
                    o.optDouble("z", -3.0)
                ),
                rotation = Vec3(
                    if (parsedType == ObjectType.PLANE) -1.5708 else 0.0,
                    o.optDouble("ry", 0.0),
                    0.0
                ),
                scale = Vec3(
                    o.optDouble("sx", 1.0).coerceAtLeast(0.1),
                    o.optDouble("sy", 1.0).coerceAtLeast(0.1),
                    o.optDouble("sz", 1.0).coerceAtLeast(0.1)
                ),
                color = o.optString("color", "#4E8DF5").ifBlank { "#4E8DF5" },
                roughness = matPreset.defaultRoughness,
                metalness = matPreset.defaultMetalness,
                opacity = matPreset.defaultOpacity,
                materialPreset = matPreset,
                emissive = emissiveStr,
                emissiveIntensity = if (emissiveStr != "#000000") 1.5 else 0.0,
                lightIntensity = o.optDouble("lightIntensity", 2.4),
                glbDataBase64 = existing?.glbDataBase64.orEmpty(),
                glbSourceUrl = existing?.glbSourceUrl.orEmpty(),
                audioUrl = existing?.audioUrl.orEmpty(),
                parts = existing?.parts.orEmpty(),
                lockedByUser = existing?.lockedByUser ?: false,
                textureDataUrl = existing?.textureDataUrl.orEmpty(),
                behaviorType = o.optString("behaviorType", existing?.behaviorType ?: "NONE").ifBlank { "NONE" },
                animType = o.optString("animType", existing?.animType ?: "NONE").ifBlank { "NONE" }
            )
            mergedObjects[objId] = parsed
            if (objId !in previousIds) {
                diffAddedObjects.add("مجسم جديد: $parsedName (${parsedType.labelAr})")
            } else {
                diffUpdatedObjects.add("تحديث: $parsedName (${parsedType.labelAr})")
            }
        }

        val newRulesArr = json.optJSONArray("logicRules")
        val newRules = if (newRulesArr != null && newRulesArr.length() > 0) {
            (0 until newRulesArr.length()).mapNotNull { i ->
                newRulesArr.optJSONObject(i)?.let { LogicRule.fromJson(it) }
            }
        } else {
            currentProject.logicRules
        }

        val questsArr = json.optJSONArray("quests")
        val newQuests = if (questsArr != null && questsArr.length() > 0) {
            (0 until questsArr.length()).mapNotNull { i ->
                questsArr.optJSONObject(i)?.let { GameQuest.fromJson(it) }
            }
        } else {
            currentProject.quests
        }

        val menuTitle = json.optString("mainMenuTitle", "")
        val menuSub = json.optString("mainMenuSubtitle", "")
        val menuAccent = json.optString("mainMenuAccentColor", "")
        val newMenus: GameMenus = if (menuTitle.isNotBlank() || menuSub.isNotBlank() || menuAccent.isNotBlank()) {
            currentProject.menus.copy(
                mainMenu = currentProject.menus.mainMenu.copy(
                    title = menuTitle.ifBlank { currentProject.menus.mainMenu.title },
                    subtitle = menuSub.ifBlank { currentProject.menus.mainMenu.subtitle },
                    accentColor = menuAccent.ifBlank { currentProject.menus.mainMenu.accentColor }
                )
            )
        } else {
            currentProject.menus
        }

        val rawHtmlSnippet = json.optString("customHtmlSnippet", "")
        val newHtml = rawHtmlSnippet.ifBlank { currentProject.customHtmlSnippet }

        val searchQueriesArr = json.optJSONArray("assetSearchQueries") ?: JSONArray()
        val searchQueries = (0 until searchQueriesArr.length()).mapNotNull { i ->
            searchQueriesArr.optString(i).trim().takeIf { it.isNotBlank() }
        }

        val updated = currentProject.copy(
            projectName = newProjectName,
            gameGenre = newGenre,
            environment = newEnv,
            ps1Settings = newPs1,
            playerControls = newControls,
            performance = newPerf,
            objects = mergedObjects.values.toList(),
            logicRules = newRules,
            quests = newQuests,
            menus = newMenus,
            customHtmlSnippet = newHtml
        )

        val aiListedItems = buildList {
            val arr = json.optJSONArray("addedItems")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optString(i).trim()
                    if (item.isNotBlank()) add(item)
                }
            }
        }

        val computedItems = buildList {
            addAll(diffAddedObjects)
            addAll(diffUpdatedObjects)
            if (removeIds.isNotEmpty()) add("حذف ${removeIds.size} عنصر غير مقفل")
            if (newEnv != currentProject.environment) {
                add("تحديث البيئة والإضاءة: ${newEnv.stylePreset}")
            }
            if (newControls != currentProject.playerControls) {
                add("تحديث نظام التحكم (${newControls.cameraMode} • قفز=${newControls.enableJump})")
            }
            if (newQuests.size > currentProject.quests.size) {
                add("إضافة ${newQuests.size - currentProject.quests.size} مهمة جديدة")
            }
        }

        return GeminiSceneResult(
            summaryArabic = summaryArabic,
            addedItems = (aiListedItems + computedItems).distinct(),
            updatedProject = updated,
            skippedLockedIds = skippedLocked.distinct(),
            suggestedAssetQueries = searchQueries
        )
    }

    /**
     * Direct Gemini 3D Modeling Tooling: operates directly inside the 3D Studio
     * via structured operations (ADD_PART, UPDATE_PART, REMOVE_PART, SET_COLOR, SET_MATERIAL, SET_ANIMATION, CLEAR_ALL)
     * so incremental modifications never wipe existing sculpted parts.
     */
    suspend fun apply3dDesignTools(
        prompt: String,
        currentModelName: String,
        currentParts: List<ModelPart>,
        modelOption: GeminiModelOption = GeminiModelOption.GEMINI_4_HYDROGEN
    ): GeminiModelFactoryResult {
        val partsSnapshotText = if (currentParts.isEmpty()) {
            "الاستوديو فارغ حالياً."
        } else {
            currentParts.joinToString("\n") { p ->
                "- id=${p.id}, name=${p.name}, primitive=${p.primitive.wireName}, pos=(${p.position.x},${p.position.y},${p.position.z}), scale=(${p.scale.x},${p.scale.y},${p.scale.z}), color=${p.color}, material=${p.materialPreset.wireName}, rig=${p.rigRole}, anim=${p.animType}"
            }
        }

        val fullPrompt = """
            أنت فنان ومهندس نماذج 3D يعمل مباشرة بأدوات التصميم داخل الاستوديو ثلاثي الأبعاد.
            اسم النموذج الحالي: $currentModelName
            الأجزاء الحالية داخل الاستوديو:
            $partsSnapshotText

            طلب المستخدم:
            $prompt

            القواعد:
            - إذا طلب المستخدم إنشاء نموذج جديد بالكامل وكان الاستوديو يحتوي على نموذج مختلف، ابدأ بعملية CLEAR_ALL ثم استخدم ADD_PART لإنشاء الأجزاء (5 إلى 14 قطعة بتناسب تشريحي وهندسي متناسق وقاعدة عند y=0).
            - أما إذا طلب المستخدم تعديلاً جزئياً على النموذج الحالي (مثل تغيير لون قطعة، إضافة جاكيت أو قميص أو حذاء أو جناح أو عجلة، تعديل خامة PBR أو حركة)، فحافظ على بقية القطع كما هي ولا تستخدم CLEAR_ALL! استعمل SET_COLOR / SET_MATERIAL / SET_ANIMATION / UPDATE_PART مع targetName أو partId الدقيق، و ADD_PART للإضافات الجديدة.
            - استخدم خامات PBR المناسبة: fabric للقماش، leather للجلد والأحذية، metal للمعدن، wood للخشب، glass للزجاج، emissive للتوهج والعيون.
            - استخدم rigRole و animType عند إضافة شخصيات أو روبوتات أو مركبات متحركة.
        """.trimIndent()

        val primary = buildModelToolingModel(modelOption)
        val fallback = buildModelToolingModel(fallbackOptionFor(modelOption))

        val jsonString = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(fullPrompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val json = JSONObject(jsonString)
        val modelName = json.optString("modelName", currentModelName).ifBlank { currentModelName }
        val notesArabic = json.optString("notesArabic", "تم تنفيذ أدوات التصميم 3D بنجاح.")
        val ops = parseOperationsArray(json.optJSONArray("operations"))
        val (nextParts, actionsLog) = applyModelDesignCommands(currentParts, ops)

        return GeminiModelFactoryResult(
            modelName = modelName,
            parts = nextParts.ifEmpty {
                listOf(ModelPart(UUID.randomUUID().toString().take(6), "قطعة أساسية", ObjectType.BOX))
            },
            notesArabic = notesArabic,
            appliedActions = actionsLog
        )
    }

    suspend fun generateModelFromPrompt(
        prompt: String,
        modelOption: GeminiModelOption = GeminiModelOption.GEMINI_4_HYDROGEN
    ): GeminiModelFactoryResult = apply3dDesignTools(
        prompt = "أنشئ نموذجاً جديداً بالكامل للوصف التالي: $prompt",
        currentModelName = "نموذج مخصص",
        currentParts = emptyList(),
        modelOption = modelOption
    )

    suspend fun reviewModelWithVision(
        modelName: String,
        currentParts: List<ModelPart>,
        snapshotDataUrl: String,
        modelOption: GeminiModelOption = GeminiModelOption.GEMINI_4_HYDROGEN
    ): GeminiVisionReviewResult {
        val base64 = snapshotDataUrl.substringAfter("base64,", snapshotDataUrl)
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalArgumentException("تعذر قراءة لقطة الشاشة")

        val partsText = currentParts.joinToString("\n") { p ->
            "- id=${p.id}, name=${p.name}, pos=(${p.position.x},${p.position.y},${p.position.z}), scale=(${p.scale.x},${p.scale.y},${p.scale.z}), color=${p.color}"
        }

        val promptContent = content {
            image(bitmap)
            text(
                """
                افحص لقطة النموذج ثلاثي الأبعاد المرفقة ($modelName) وقائمة أجزائه:
                $partsText

                قيّم التناسق البصري وترابط الأجزاء والألوان بوضوح بالعربية داخل reviewArabic.
                إذا وجدت أجزاء مفصولة أو ألواناً غير متناسقة، أضف عمليات إصلاح دقيقة داخل operations (باستخدام partId أو targetName) أو اتركها فارغة إذا كان النموذج ممتازاً.
                """.trimIndent()
            )
        }

        val primary = buildVisionReviewModel(modelOption)
        val fallback = buildVisionReviewModel(fallbackOptionFor(modelOption))
        val jsonStr = runWithFallback(primary, fallback) { model ->
            model.generateContent(promptContent).text.orEmpty()
        }

        val json = JSONObject(jsonStr)
        val ops = parseOperationsArray(json.optJSONArray("operations"))
        val (corrected, actions) = if (ops.isNotEmpty()) {
            applyModelDesignCommands(currentParts, ops)
        } else {
            currentParts to emptyList()
        }

        return GeminiVisionReviewResult(
            reviewArabic = json.optString("reviewArabic", "المظهر العام متوازن وجاهز للإدراج."),
            suggestedFixPrompt = json.optString("suggestedFixPrompt", ""),
            correctedParts = if (ops.isNotEmpty()) corrected else null,
            appliedActions = actions
        )
    }

    suspend fun searchGameAssets(
        query: String,
        assetTypeFilter: String,
        modelOption: GeminiModelOption = GeminiModelOption.GEMINI_4_HYDROGEN
    ): GroundedAssetSearchResult {
        val filterHint = when (assetTypeFilter) {
            "GLB" -> "مجسمات 3D بصيغة GLB أو glTF مجانية لجميع أنواع الألعاب (Poly Pizza, itch.io, Quaternius, Kenney, GitHub, Khronos)"
            "AUDIO" -> "مؤثرات صوتية وموسيقى مجانية WAV أو MP3 أو OGG (Freesound, OpenGameArt, Mixkit, Pixabay, itch.io)"
            else -> "أصول ألعاب مجانية (مجسمات 3D بصيغة GLB/glTF ومؤثرات صوتية) من مواقع مثل itch.io و Poly Pizza و Freesound و OpenGameArt و Kenney"
        }

        val prompt = """
            ابحث في Google عن: $query
            التركيز على: $filterHint
            اذكر النتائج الحقيقية مع الروابط المباشرة أو صفحات التحميل، ثم أضف ملخصاً عربياً واضحاً ومختصراً.
        """.trimIndent()

        val primary = buildSearchModel(modelOption)
        val fallback = buildSearchModel(fallbackOptionFor(modelOption))
        val response = runWithFallback(primary, fallback) { model ->
            model.generateContent(prompt)
        }

        val rawText = response.text.orEmpty()
        val groundingMetadata = response.candidates.firstOrNull()?.groundingMetadata
        val searchSuggestionsHtml = groundingMetadata?.searchEntryPoint?.renderedContent
        val sources = groundingMetadata?.groundingChunks?.mapNotNull { chunk ->
            val web = chunk.web ?: return@mapNotNull null
            val uri = web.uri ?: return@mapNotNull null
            GroundedSearchSource(
                title = web.title ?: uri,
                uri = uri
            )
        }.orEmpty()

        val parsedItems = mutableListOf<AssetSearchItem>()
        val seenUrls = mutableSetOf<String>()

        fun addCandidate(title: String, url: String, desc: String) {
            if (url.isBlank() || !seenUrls.add(url)) return
            val isAudio = assetTypeFilter == "AUDIO" ||
                url.contains("sound", ignoreCase = true) ||
                url.contains("audio", ignoreCase = true) ||
                url.contains("freesound", ignoreCase = true) ||
                url.endsWith(".mp3", ignoreCase = true) ||
                url.endsWith(".wav", ignoreCase = true) ||
                url.endsWith(".ogg", ignoreCase = true) ||
                title.contains("sound", ignoreCase = true) ||
                title.contains("audio", ignoreCase = true) ||
                title.contains("صوت")
            parsedItems.add(
                AssetSearchItem(
                    title = title.take(70),
                    kind = if (isAudio) "AUDIO" else "GLB",
                    description = desc,
                    url = url,
                    license = "Web / Free"
                )
            )
        }

        sources.forEach { src ->
            addCandidate(src.title, src.uri, "مصدر موثق من بحث Google")
        }
        MARKDOWN_LINK_REGEX.findAll(rawText).forEach { m ->
            addCandidate(m.groupValues[1], m.groupValues[2], "رابط مستخرج من نتائج البحث")
        }
        RAW_URL_REGEX.findAll(rawText).forEach { m ->
            val url = m.value.trimEnd('.', ',', ';')
            addCandidate(url.substringAfter("//").substringBefore("/"), url, "رابط مباشر في النتائج")
        }

        return GroundedAssetSearchResult(
            summaryText = rawText.ifBlank { "تم تنفيذ البحث عبر Google." },
            items = parsedItems,
            groundingSources = sources,
            searchSuggestionsHtml = searchSuggestionsHtml
        )
    }

    suspend fun searchHorrorAssets(query: String, assetTypeFilter: String): GroundedAssetSearchResult =
        searchGameAssets(query, assetTypeFilter, GeminiModelOption.GEMINI_4_HYDROGEN)

    companion object {
        fun parseOperationsArray(arr: JSONArray?): List<ModelDesignOperation> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val opName = o.optString("op", "").uppercase()
                if (opName.isBlank()) return@mapNotNull null
                ModelDesignOperation(
                    op = opName,
                    partId = o.optString("partId", ""),
                    targetName = o.optString("targetName", ""),
                    name = o.optString("name", ""),
                    primitive = o.optString("primitive", ""),
                    x = if (o.has("x")) o.optDouble("x") else null,
                    y = if (o.has("y")) o.optDouble("y") else null,
                    z = if (o.has("z")) o.optDouble("z") else null,
                    sx = if (o.has("sx")) o.optDouble("sx") else null,
                    sy = if (o.has("sy")) o.optDouble("sy") else null,
                    sz = if (o.has("sz")) o.optDouble("sz") else null,
                    rx = if (o.has("rx")) o.optDouble("rx") else null,
                    ry = if (o.has("ry")) o.optDouble("ry") else null,
                    rz = if (o.has("rz")) o.optDouble("rz") else null,
                    color = o.optString("color", ""),
                    emissive = o.optString("emissive", ""),
                    materialPreset = o.optString("materialPreset", ""),
                    roughness = if (o.has("roughness")) o.optDouble("roughness") else null,
                    metalness = if (o.has("metalness")) o.optDouble("metalness") else null,
                    opacity = if (o.has("opacity")) o.optDouble("opacity") else null,
                    parentId = o.optString("parentId", ""),
                    rigRole = o.optString("rigRole", ""),
                    animType = o.optString("animType", "")
                )
            }
        }

        private fun findPartIndex(parts: List<ModelPart>, partId: String, targetName: String): Int {
            if (partId.isNotBlank()) {
                val exactId = parts.indexOfFirst { it.id.equals(partId, ignoreCase = true) }
                if (exactId >= 0) return exactId
            }
            if (targetName.isNotBlank()) {
                val exactName = parts.indexOfFirst { it.name.equals(targetName, ignoreCase = true) }
                if (exactName >= 0) return exactName
                val partial = parts.indexOfFirst {
                    it.name.contains(targetName, ignoreCase = true) ||
                        targetName.contains(it.name, ignoreCase = true)
                }
                if (partial >= 0) return partial
            }
            return -1
        }

        fun applyModelDesignCommands(
            currentParts: List<ModelPart>,
            operations: List<ModelDesignOperation>
        ): Pair<List<ModelPart>, List<String>> {
            val working = currentParts.toMutableList()
            val logs = mutableListOf<String>()

            for (op in operations) {
                when (op.op) {
                    "CLEAR_ALL" -> {
                        working.clear()
                        logs.add("مسح لوحة الاستوديو للبدء بنموذج جديد")
                    }

                    "ADD_PART" -> {
                        val matPreset = MaterialPreset.fromWire(op.materialPreset.ifBlank { "standard" })
                        val emissiveHex = op.emissive.ifBlank { "#000000" }
                        val newPart = ModelPart(
                            id = op.partId.ifBlank { "fp_${UUID.randomUUID().toString().take(6)}" },
                            name = op.name.ifBlank { "قطعة جديدة" },
                            primitive = ObjectType.fromWire(op.primitive.ifBlank { "box" }),
                            position = Vec3(op.x ?: 0.0, op.y ?: 0.5, op.z ?: 0.0),
                            rotation = Vec3(op.rx ?: 0.0, op.ry ?: 0.0, op.rz ?: 0.0),
                            scale = Vec3(
                                (op.sx ?: 0.5).coerceAtLeast(0.03),
                                (op.sy ?: 0.5).coerceAtLeast(0.03),
                                (op.sz ?: 0.5).coerceAtLeast(0.03)
                            ),
                            color = op.color.ifBlank { "#4E8DF5" },
                            emissive = emissiveHex,
                            emissiveIntensity = if (emissiveHex != "#000000") 1.5 else 0.0,
                            materialPreset = matPreset,
                            roughness = (op.roughness ?: matPreset.defaultRoughness).coerceIn(0.0, 1.0),
                            metalness = (op.metalness ?: matPreset.defaultMetalness).coerceIn(0.0, 1.0),
                            opacity = (op.opacity ?: matPreset.defaultOpacity).coerceIn(0.08, 1.0),
                            parentId = op.parentId,
                            rigRole = op.rigRole.ifBlank { "NONE" },
                            animType = op.animType.ifBlank { "NONE" }
                        )
                        working.add(newPart)
                        logs.add("إضافة قطعة: ${newPart.name} (${newPart.materialPreset.labelAr})")
                    }

                    "REMOVE_PART" -> {
                        val idx = findPartIndex(working, op.partId, op.targetName.ifBlank { op.name })
                        if (idx >= 0) {
                            val removed = working.removeAt(idx)
                            logs.add("حذف قطعة: ${removed.name}")
                        }
                    }

                    "UPDATE_PART", "SET_COLOR", "SET_MATERIAL", "SET_ANIMATION" -> {
                        val idx = findPartIndex(working, op.partId, op.targetName.ifBlank { op.name })
                        if (idx >= 0) {
                            val cur = working[idx]
                            val matPreset = if (op.materialPreset.isNotBlank()) {
                                MaterialPreset.fromWire(op.materialPreset)
                            } else {
                                cur.materialPreset
                            }
                            val nextEmissive = op.emissive.ifBlank { cur.emissive }
                            val updated = cur.copy(
                                name = op.name.ifBlank { cur.name },
                                primitive = if (op.primitive.isNotBlank()) ObjectType.fromWire(op.primitive) else cur.primitive,
                                position = Vec3(
                                    op.x ?: cur.position.x,
                                    op.y ?: cur.position.y,
                                    op.z ?: cur.position.z
                                ),
                                rotation = Vec3(
                                    op.rx ?: cur.rotation.x,
                                    op.ry ?: cur.rotation.y,
                                    op.rz ?: cur.rotation.z
                                ),
                                scale = Vec3(
                                    (op.sx ?: cur.scale.x).coerceAtLeast(0.03),
                                    (op.sy ?: cur.scale.y).coerceAtLeast(0.03),
                                    (op.sz ?: cur.scale.z).coerceAtLeast(0.03)
                                ),
                                color = op.color.ifBlank { cur.color },
                                emissive = nextEmissive,
                                emissiveIntensity = if (nextEmissive != "#000000") 1.5 else cur.emissiveIntensity,
                                materialPreset = matPreset,
                                roughness = (op.roughness ?: if (op.materialPreset.isNotBlank()) matPreset.defaultRoughness else cur.roughness).coerceIn(0.0, 1.0),
                                metalness = (op.metalness ?: if (op.materialPreset.isNotBlank()) matPreset.defaultMetalness else cur.metalness).coerceIn(0.0, 1.0),
                                opacity = (op.opacity ?: if (op.materialPreset.isNotBlank()) matPreset.defaultOpacity else cur.opacity).coerceIn(0.08, 1.0),
                                parentId = op.parentId.ifBlank { cur.parentId },
                                rigRole = op.rigRole.ifBlank { cur.rigRole },
                                animType = op.animType.ifBlank { cur.animType }
                            )
                            working[idx] = updated
                            logs.add("تعديل ${updated.name} (${op.op})")
                        } else if (op.op == "UPDATE_PART" && op.name.isNotBlank()) {
                            // Graceful fallback: if Gemini meant to add a missing garment/part
                            val matPreset = MaterialPreset.fromWire(op.materialPreset.ifBlank { "standard" })
                            val newPart = ModelPart(
                                id = op.partId.ifBlank { "fp_${UUID.randomUUID().toString().take(6)}" },
                                name = op.name,
                                primitive = ObjectType.fromWire(op.primitive.ifBlank { "box" }),
                                position = Vec3(op.x ?: 0.0, op.y ?: 0.8, op.z ?: 0.0),
                                rotation = Vec3(op.rx ?: 0.0, op.ry ?: 0.0, op.rz ?: 0.0),
                                scale = Vec3(
                                    (op.sx ?: 0.5).coerceAtLeast(0.03),
                                    (op.sy ?: 0.5).coerceAtLeast(0.03),
                                    (op.sz ?: 0.5).coerceAtLeast(0.03)
                                ),
                                color = op.color.ifBlank { "#4E8DF5" },
                                materialPreset = matPreset,
                                roughness = matPreset.defaultRoughness,
                                metalness = matPreset.defaultMetalness,
                                opacity = matPreset.defaultOpacity,
                                rigRole = op.rigRole.ifBlank { "NONE" },
                                animType = op.animType.ifBlank { "NONE" }
                            )
                            working.add(newPart)
                            logs.add("إضافة قطعة: ${newPart.name}")
                        }
                    }
                }
            }
            return working to logs
        }
    }
}
