package com.example.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class EngineTab(val labelAr: String) {
    SCENE("المشهد واللعب"),
    GEMINI("مساعد Gemini"),
    MODEL_FACTORY("الاستوديو 3D"),
    MENU_EDITOR("محرر القوائم"),
    ASSET_SEARCH("باحث الأصول"),
    EXPORT("التصدير والمنصات")
}

enum class EngineMode {
    EDIT,
    PLAY
}

enum class GizmoMode(val jsName: String, val labelAr: String) {
    TRANSLATE("translate", "تحريك"),
    ROTATE("rotate", "تدوير"),
    SCALE("scale", "تكبير")
}

enum class ObjectType(val wireName: String, val labelAr: String) {
    BOX("box", "مكعب"),
    CYLINDER("cylinder", "أسطوانة"),
    SPHERE("sphere", "كرة"),
    CONE("cone", "مخروط"),
    PLANE("plane", "سطح"),
    TORUS("torus", "حلقة"),
    CAPSULE("capsule", "كبسولة"),
    ARCH("arch", "قوس معماري"),
    STAIRS("stairs", "درج"),
    DOOR("door", "باب"),
    WINDOW("window", "نافذة"),
    TREE("tree", "شجرة"),
    CAR("car", "مركبة"),
    ENEMY("enemy", "عدو ذكي"),
    NPC("npc", "شخصية"),
    COLLECTIBLE("collectible", "غرض جمع"),
    POINT_LIGHT("point_light", "إضاءة نقطية"),
    SPOT_LIGHT("spot_light", "كشاف"),
    CUSTOM_GROUP("custom_group", "نموذج مجمّع"),
    GLB_ASSET("glb_asset", "مجسم GLB");

    companion object {
        fun fromWire(value: String): ObjectType =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: BOX
    }
}

enum class MaterialPreset(
    val wireName: String,
    val labelAr: String,
    val defaultRoughness: Double,
    val defaultMetalness: Double,
    val defaultOpacity: Double
) {
    STANDARD("standard", "قياسي", 0.60, 0.12, 1.0),
    WOOD("wood", "خشب", 0.78, 0.04, 1.0),
    METAL("metal", "معدن", 0.28, 0.85, 1.0),
    STONE("stone", "حجر", 0.90, 0.05, 1.0),
    LEATHER("leather", "جلد", 0.62, 0.08, 1.0),
    FABRIC("fabric", "قماش", 0.92, 0.0, 1.0),
    GLASS("glass", "زجاج شفاف", 0.10, 0.12, 0.42),
    EMISSIVE("emissive", "نيون مضيء", 0.30, 0.20, 1.0),
    PLASTIC("plastic", "بلاستيك زاهي", 0.36, 0.06, 1.0);

    companion object {
        fun fromWire(value: String): MaterialPreset =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: STANDARD
    }
}

enum class ExportOrientation(val wireName: String, val labelAr: String) {
    LANDSCAPE("LANDSCAPE", "أفقي"),
    PORTRAIT("PORTRAIT", "عامودي"),
    BOTH("BOTH", "الاثنين معاً");

    companion object {
        fun fromWire(value: String): ExportOrientation =
            entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) } ?: LANDSCAPE
    }
}

enum class GeminiModelOption(
    val modelId: String,
    val labelAr: String,
    val capabilityNoteAr: String,
    val supports3dTools: Boolean,
    val supportsVisionReview: Boolean,
    val supportsGoogleSearch: Boolean,
    val supportsMinimalThinking: Boolean,
    val requiresBlazeNote: Boolean = false
) {
    GEMINI_4_HYDROGEN(
        modelId = "gemini-4-hydrogen",
        labelAr = "Gemini 4 Hydrogen (الافتراضي المتكامل)",
        capabilityNoteAr = "توليد 3D مباشرة + تطوير اللعب + بحث Google + مراجعة بصرية",
        supports3dTools = true,
        supportsVisionReview = true,
        supportsGoogleSearch = true,
        supportsMinimalThinking = false
    ),
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        labelAr = "Gemini 3.8 Flash (سريع ومتوازن)",
        capabilityNoteAr = "أدوات 3D + مراجعة بصرية + بحث Google باستجابة أسرع",
        supports3dTools = true,
        supportsVisionReview = true,
        supportsGoogleSearch = true,
        supportsMinimalThinking = false
    ),
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        labelAr = "Gemini 3.5 Flash-Lite (خفيف وسريع جداً)",
        capabilityNoteAr = "تعديلات سريعة وبسيطة في المشهد والنماذج",
        supports3dTools = true,
        supportsVisionReview = true,
        supportsGoogleSearch = true,
        supportsMinimalThinking = true
    ),
    GEMINI_4_ARGON(
        modelId = "gemini-4-argon",
        labelAr = "Gemini 4 Argon (تحليل وهندسة معقدة)",
        capabilityNoteAr = "تخطيط ألعاب متقدم وأنظمة متعددة (يتطلب خطة Blaze غالباً)",
        supports3dTools = true,
        supportsVisionReview = true,
        supportsGoogleSearch = true,
        supportsMinimalThinking = false,
        requiresBlazeNote = true
    )
}

enum class GeminiWorkMode(val labelAr: String, val descAr: String) {
    GAME_DEVELOPMENT("تطوير اللعبة والكود", "تعديل المشهد، التحكم، الذكاء الاصطناعي، المهام، القوائم، والمنطق"),
    MODELING_3D("التصميم والنمذجة 3D", "العمل داخل استوديو النماذج: نحت، ألوان، خامات PBR، عظام، وحركة"),
    COMBINED("الوضع المزدوج المتكامل", "تنسيق تطوير اللعبة والنماذج والبحث عن الأصول معاً")
}

data class Vec3(
    val x: Double = 0.0,
    val y: Double = 0.0,
    val z: Double = 0.0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("x", x)
        put("y", y)
        put("z", z)
    }

    companion object {
        fun fromJson(obj: JSONObject?, default: Vec3 = Vec3()): Vec3 {
            if (obj == null) return default
            return Vec3(
                x = obj.optDouble("x", default.x),
                y = obj.optDouble("y", default.y),
                z = obj.optDouble("z", default.z)
            )
        }
    }
}

data class ModelPart(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String = "قطعة",
    val primitive: ObjectType = ObjectType.BOX,
    val position: Vec3 = Vec3(0.0, 0.5, 0.0),
    val rotation: Vec3 = Vec3(0.0, 0.0, 0.0),
    val scale: Vec3 = Vec3(1.0, 1.0, 1.0),
    val color: String = "#4E8DF5",
    val emissive: String = "#000000",
    val emissiveIntensity: Double = 0.0,
    val textureDataUrl: String = "",
    val materialPreset: MaterialPreset = MaterialPreset.STANDARD,
    val roughness: Double = 0.60,
    val metalness: Double = 0.12,
    val opacity: Double = 1.0,
    val parentId: String = "",
    val rigRole: String = "NONE",
    val animType: String = "NONE"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("primitive", primitive.wireName)
        put("position", position.toJson())
        put("rotation", rotation.toJson())
        put("scale", scale.toJson())
        put("color", color)
        put("emissive", emissive)
        put("emissiveIntensity", emissiveIntensity)
        if (textureDataUrl.isNotBlank()) put("textureDataUrl", textureDataUrl)
        put("materialPreset", materialPreset.wireName)
        put("roughness", roughness)
        put("metalness", metalness)
        put("opacity", opacity)
        if (parentId.isNotBlank()) put("parentId", parentId)
        put("rigRole", rigRole)
        put("animType", animType)
    }

    companion object {
        fun fromJson(obj: JSONObject): ModelPart {
            val matPreset = MaterialPreset.fromWire(obj.optString("materialPreset", "standard"))
            return ModelPart(
                id = obj.optString("id", UUID.randomUUID().toString().take(8)),
                name = obj.optString("name", "قطعة"),
                primitive = ObjectType.fromWire(obj.optString("primitive", "box")),
                position = Vec3.fromJson(obj.optJSONObject("position"), Vec3(0.0, 0.5, 0.0)),
                rotation = Vec3.fromJson(obj.optJSONObject("rotation"), Vec3()),
                scale = Vec3.fromJson(obj.optJSONObject("scale"), Vec3(1.0, 1.0, 1.0)),
                color = obj.optString("color", "#4E8DF5"),
                emissive = obj.optString("emissive", "#000000"),
                emissiveIntensity = obj.optDouble("emissiveIntensity", 0.0),
                textureDataUrl = obj.optString("textureDataUrl", ""),
                materialPreset = matPreset,
                roughness = obj.optDouble("roughness", matPreset.defaultRoughness),
                metalness = obj.optDouble("metalness", matPreset.defaultMetalness),
                opacity = obj.optDouble("opacity", matPreset.defaultOpacity),
                parentId = obj.optString("parentId", ""),
                rigRole = obj.optString("rigRole", "NONE"),
                animType = obj.optString("animType", "NONE")
            )
        }
    }
}

data class SceneObject(
    val id: String,
    val name: String,
    val type: ObjectType,
    val position: Vec3 = Vec3(0.0, 0.5, 0.0),
    val rotation: Vec3 = Vec3(0.0, 0.0, 0.0),
    val scale: Vec3 = Vec3(1.0, 1.0, 1.0),
    val color: String = "#4E8DF5",
    val roughness: Double = 0.62,
    val metalness: Double = 0.12,
    val opacity: Double = 1.0,
    val materialPreset: MaterialPreset = MaterialPreset.STANDARD,
    val emissive: String = "#000000",
    val emissiveIntensity: Double = 0.0,
    val castShadow: Boolean = true,
    val receiveShadow: Boolean = true,
    val lightIntensity: Double = 2.0,
    val lightDistance: Double = 16.0,
    val audioUrl: String = "",
    val audioVolume: Double = 0.7,
    val audioLoop: Boolean = true,
    val audioSpatial: Boolean = true,
    val glbDataBase64: String = "",
    val glbSourceUrl: String = "",
    val parts: List<ModelPart> = emptyList(),
    val lockedByUser: Boolean = false,
    val textureDataUrl: String = "",
    val behaviorType: String = "NONE", // NONE, ENEMY_PATROL, ENEMY_CHASE, COLLECTIBLE, INTERACTIVE_DOOR, NPC_DIALOG
    val moveSpeed: Double = 2.2,
    val patrolRadius: Double = 4.0,
    val animType: String = "NONE",
    val lodEnabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("type", type.wireName)
        put("position", position.toJson())
        put("rotation", rotation.toJson())
        put("scale", scale.toJson())
        put("color", color)
        put("roughness", roughness)
        put("metalness", metalness)
        put("opacity", opacity)
        put("materialPreset", materialPreset.wireName)
        put("emissive", emissive)
        put("emissiveIntensity", emissiveIntensity)
        put("castShadow", castShadow)
        put("receiveShadow", receiveShadow)
        put("lightIntensity", lightIntensity)
        put("lightDistance", lightDistance)
        put("audioUrl", audioUrl)
        put("audioVolume", audioVolume)
        put("audioLoop", audioLoop)
        put("audioSpatial", audioSpatial)
        put("glbDataBase64", glbDataBase64)
        put("glbSourceUrl", glbSourceUrl)
        put("parts", JSONArray().apply { parts.forEach { put(it.toJson()) } })
        put("lockedByUser", lockedByUser)
        if (textureDataUrl.isNotBlank()) put("textureDataUrl", textureDataUrl)
        put("behaviorType", behaviorType)
        put("moveSpeed", moveSpeed)
        put("patrolRadius", patrolRadius)
        put("animType", animType)
        put("lodEnabled", lodEnabled)
    }

    companion object {
        fun fromJson(obj: JSONObject): SceneObject {
            val partsArr = obj.optJSONArray("parts") ?: JSONArray()
            val partsList = (0 until partsArr.length()).mapNotNull { i ->
                partsArr.optJSONObject(i)?.let { ModelPart.fromJson(it) }
            }
            val matPreset = MaterialPreset.fromWire(obj.optString("materialPreset", "standard"))
            return SceneObject(
                id = obj.optString("id", "obj_${UUID.randomUUID().toString().take(6)}"),
                name = obj.optString("name", "عنصر 3D"),
                type = ObjectType.fromWire(obj.optString("type", "box")),
                position = Vec3.fromJson(obj.optJSONObject("position"), Vec3(0.0, 0.5, 0.0)),
                rotation = Vec3.fromJson(obj.optJSONObject("rotation"), Vec3()),
                scale = Vec3.fromJson(obj.optJSONObject("scale"), Vec3(1.0, 1.0, 1.0)),
                color = obj.optString("color", "#4E8DF5"),
                roughness = obj.optDouble("roughness", matPreset.defaultRoughness),
                metalness = obj.optDouble("metalness", matPreset.defaultMetalness),
                opacity = obj.optDouble("opacity", matPreset.defaultOpacity),
                materialPreset = matPreset,
                emissive = obj.optString("emissive", "#000000"),
                emissiveIntensity = obj.optDouble("emissiveIntensity", 0.0),
                castShadow = obj.optBoolean("castShadow", true),
                receiveShadow = obj.optBoolean("receiveShadow", true),
                lightIntensity = obj.optDouble("lightIntensity", 2.0),
                lightDistance = obj.optDouble("lightDistance", 16.0),
                audioUrl = obj.optString("audioUrl", ""),
                audioVolume = obj.optDouble("audioVolume", 0.7),
                audioLoop = obj.optBoolean("audioLoop", true),
                audioSpatial = obj.optBoolean("audioSpatial", true),
                glbDataBase64 = obj.optString("glbDataBase64", ""),
                glbSourceUrl = obj.optString("glbSourceUrl", ""),
                parts = partsList,
                lockedByUser = obj.optBoolean("lockedByUser", false),
                textureDataUrl = obj.optString("textureDataUrl", ""),
                behaviorType = obj.optString("behaviorType", "NONE"),
                moveSpeed = obj.optDouble("moveSpeed", 2.2),
                patrolRadius = obj.optDouble("patrolRadius", 4.0),
                animType = obj.optString("animType", "NONE"),
                lodEnabled = obj.optBoolean("lodEnabled", true)
            )
        }
    }
}

data class LogicRule(
    val id: String,
    val name: String,
    val triggerType: String, // ON_PROXIMITY, ON_INTERACT, ON_TIMER, ON_START, ON_FLASHLIGHT_HIT
    val targetObjectId: String,
    val radius: Double = 3.5,
    val actionType: String, // PLAY_SOUND, FLICKER_LIGHT, SHOW_MESSAGE, JUMPSCARE_SHAKE, TOGGLE_DOOR, COLLECT_ITEM, COMPLETE_QUEST, END_GAME
    val paramText: String = "",
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("triggerType", triggerType)
        put("targetObjectId", targetObjectId)
        put("radius", radius)
        put("actionType", actionType)
        put("paramText", paramText)
        put("enabled", enabled)
    }

    companion object {
        fun fromJson(obj: JSONObject): LogicRule = LogicRule(
            id = obj.optString("id", "rule_${UUID.randomUUID().toString().take(6)}"),
            name = obj.optString("name", "قاعدة منطق"),
            triggerType = obj.optString("triggerType", "ON_PROXIMITY"),
            targetObjectId = obj.optString("targetObjectId", ""),
            radius = obj.optDouble("radius", 3.5),
            actionType = obj.optString("actionType", "SHOW_MESSAGE"),
            paramText = obj.optString("paramText", ""),
            enabled = obj.optBoolean("enabled", true)
        )
    }
}

data class Ps1Settings(
    val enabled: Boolean = false,
    val pixelScale: Double = 0.72,
    val fogDensity: Double = 0.015,
    val fogColor: String = "#162033",
    val ambientColor: String = "#CFE4F7",
    val ambientIntensity: Double = 0.75,
    val flashlightIntensity: Double = 2.6,
    val flashlightColor: String = "#FFF5DE",
    val flashlightShadows: Boolean = false,
    val spatialAudioEnabled: Boolean = true,
    val scanlinesEnabled: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("pixelScale", pixelScale)
        put("fogDensity", fogDensity)
        put("fogColor", fogColor)
        put("ambientColor", ambientColor)
        put("ambientIntensity", ambientIntensity)
        put("flashlightIntensity", flashlightIntensity)
        put("flashlightColor", flashlightColor)
        put("flashlightShadows", flashlightShadows)
        put("spatialAudioEnabled", spatialAudioEnabled)
        put("scanlinesEnabled", scanlinesEnabled)
    }

    companion object {
        fun fromJson(obj: JSONObject?): Ps1Settings {
            if (obj == null) return Ps1Settings()
            return Ps1Settings(
                enabled = obj.optBoolean("enabled", false),
                pixelScale = obj.optDouble("pixelScale", 0.72),
                fogDensity = obj.optDouble("fogDensity", 0.015),
                fogColor = obj.optString("fogColor", "#162033"),
                ambientColor = obj.optString("ambientColor", "#CFE4F7"),
                ambientIntensity = obj.optDouble("ambientIntensity", 0.75),
                flashlightIntensity = obj.optDouble("flashlightIntensity", 2.6),
                flashlightColor = obj.optString("flashlightColor", "#FFF5DE"),
                flashlightShadows = obj.optBoolean("flashlightShadows", false),
                spatialAudioEnabled = obj.optBoolean("spatialAudioEnabled", true),
                scanlinesEnabled = obj.optBoolean("scanlinesEnabled", false)
            )
        }
    }
}

data class EnvironmentSettings(
    val stylePreset: String = "VIVID_DAY", // VIVID_DAY, SUNSET_ADVENTURE, NEON_SCIFI, FANTASY_FOREST, PS1_HORROR, MINIMAL_OPEN
    val skyColor: String = "#74B9FF",
    val sunColor: String = "#FFF8E7",
    val sunIntensity: Double = 1.45,
    val fogEnabled: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("stylePreset", stylePreset)
        put("skyColor", skyColor)
        put("sunColor", sunColor)
        put("sunIntensity", sunIntensity)
        put("fogEnabled", fogEnabled)
    }

    companion object {
        fun fromJson(obj: JSONObject?): EnvironmentSettings {
            if (obj == null) return EnvironmentSettings()
            return EnvironmentSettings(
                stylePreset = obj.optString("stylePreset", "VIVID_DAY"),
                skyColor = obj.optString("skyColor", "#74B9FF"),
                sunColor = obj.optString("sunColor", "#FFF8E7"),
                sunIntensity = obj.optDouble("sunIntensity", 1.45),
                fogEnabled = obj.optBoolean("fogEnabled", false)
            )
        }
    }
}

data class PlayerControlsConfig(
    val cameraMode: String = "FIRST_PERSON", // FIRST_PERSON, THIRD_PERSON, TOP_DOWN
    val moveSpeed: Double = 5.2,
    val sprintMultiplier: Double = 1.65,
    val jumpForce: Double = 6.5,
    val lookSensitivity: Double = 1.0,
    val enableJump: Boolean = true,
    val enableSprint: Boolean = true,
    val enableFlashlight: Boolean = false,
    val enableActionButton: Boolean = true,
    val actionButtonLabel: String = "تفاعل"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("cameraMode", cameraMode)
        put("moveSpeed", moveSpeed)
        put("sprintMultiplier", sprintMultiplier)
        put("jumpForce", jumpForce)
        put("lookSensitivity", lookSensitivity)
        put("enableJump", enableJump)
        put("enableSprint", enableSprint)
        put("enableFlashlight", enableFlashlight)
        put("enableActionButton", enableActionButton)
        put("actionButtonLabel", actionButtonLabel)
    }

    companion object {
        fun fromJson(obj: JSONObject?): PlayerControlsConfig {
            if (obj == null) return PlayerControlsConfig()
            return PlayerControlsConfig(
                cameraMode = obj.optString("cameraMode", "FIRST_PERSON"),
                moveSpeed = obj.optDouble("moveSpeed", 5.2),
                sprintMultiplier = obj.optDouble("sprintMultiplier", 1.65),
                jumpForce = obj.optDouble("jumpForce", 6.5),
                lookSensitivity = obj.optDouble("lookSensitivity", 1.0),
                enableJump = obj.optBoolean("enableJump", true),
                enableSprint = obj.optBoolean("enableSprint", true),
                enableFlashlight = obj.optBoolean("enableFlashlight", false),
                enableActionButton = obj.optBoolean("enableActionButton", true),
                actionButtonLabel = obj.optString("actionButtonLabel", "تفاعل")
            )
        }
    }
}

data class PerformanceSettings(
    val autoOptimize: Boolean = true,
    val lodEnabled: Boolean = true,
    val frustumCulling: Boolean = true,
    val maxShadowLights: Int = 2,
    val targetFps: Int = 60,
    val showDiagnosticsHud: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("autoOptimize", autoOptimize)
        put("lodEnabled", lodEnabled)
        put("frustumCulling", frustumCulling)
        put("maxShadowLights", maxShadowLights)
        put("targetFps", targetFps)
        put("showDiagnosticsHud", showDiagnosticsHud)
    }

    companion object {
        fun fromJson(obj: JSONObject?): PerformanceSettings {
            if (obj == null) return PerformanceSettings()
            return PerformanceSettings(
                autoOptimize = obj.optBoolean("autoOptimize", true),
                lodEnabled = obj.optBoolean("lodEnabled", true),
                frustumCulling = obj.optBoolean("frustumCulling", true),
                maxShadowLights = obj.optInt("maxShadowLights", 2),
                targetFps = obj.optInt("targetFps", 60),
                showDiagnosticsHud = obj.optBoolean("showDiagnosticsHud", true)
            )
        }
    }
}

data class PerfDiagnostics(
    val fps: Int = 60,
    val memoryMb: Double = 0.0,
    val loadTimeMs: Long = 0L,
    val objectCount: Int = 0,
    val triangleCount: Int = 0,
    val drawCalls: Int = 0,
    val pixelScaleApplied: Double = 1.0,
    val warnings: List<String> = emptyList()
) {
    companion object {
        fun fromJson(obj: JSONObject): PerfDiagnostics {
            val warnArr = obj.optJSONArray("warnings") ?: JSONArray()
            val warns = (0 until warnArr.length()).mapNotNull { i ->
                warnArr.optString(i).takeIf { it.isNotBlank() }
            }
            return PerfDiagnostics(
                fps = obj.optInt("fps", 60),
                memoryMb = obj.optDouble("memoryMb", 0.0),
                loadTimeMs = obj.optLong("loadTimeMs", 0L),
                objectCount = obj.optInt("objectCount", 0),
                triangleCount = obj.optInt("triangleCount", 0),
                drawCalls = obj.optInt("drawCalls", 0),
                pixelScaleApplied = obj.optDouble("pixelScaleApplied", 1.0),
                warnings = warns
            )
        }
    }
}

data class GameQuest(
    val id: String,
    val title: String,
    val description: String,
    val targetObjectId: String = "",
    val completed: Boolean = false,
    val rewardText: String = "تم إنجاز المهمة!"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("description", description)
        put("targetObjectId", targetObjectId)
        put("completed", completed)
        put("rewardText", rewardText)
    }

    companion object {
        fun fromJson(obj: JSONObject): GameQuest = GameQuest(
            id = obj.optString("id", "quest_${UUID.randomUUID().toString().take(5)}"),
            title = obj.optString("title", "مهمة جديدة"),
            description = obj.optString("description", ""),
            targetObjectId = obj.optString("targetObjectId", ""),
            completed = obj.optBoolean("completed", false),
            rewardText = obj.optString("rewardText", "تم إنجاز المهمة!")
        )
    }
}

data class MenuButtonConfig(
    val id: String,
    val label: String,
    val action: String, // START_GAME, RESUME_GAME, OPEN_SETTINGS, BACK_MAIN, TOGGLE_PS1, TOGGLE_FLASHLIGHT, RESET_PLAYER
    val bgColor: String = "#E53935",
    val textColor: String = "#FFFFFF"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("label", label)
        put("action", action)
        put("bgColor", bgColor)
        put("textColor", textColor)
    }

    companion object {
        fun fromJson(obj: JSONObject): MenuButtonConfig = MenuButtonConfig(
            id = obj.optString("id", UUID.randomUUID().toString().take(6)),
            label = obj.optString("label", "زر"),
            action = obj.optString("action", "START_GAME"),
            bgColor = obj.optString("bgColor", "#E53935"),
            textColor = obj.optString("textColor", "#FFFFFF")
        )
    }
}

data class MenuConfig(
    val title: String,
    val subtitle: String,
    val bgColor: String,
    val accentColor: String,
    val textColor: String,
    val buttons: List<MenuButtonConfig>
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("title", title)
        put("subtitle", subtitle)
        put("bgColor", bgColor)
        put("accentColor", accentColor)
        put("textColor", textColor)
        put("buttons", JSONArray().apply { buttons.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(obj: JSONObject?, fallback: MenuConfig): MenuConfig {
            if (obj == null) return fallback
            val btnsArr = obj.optJSONArray("buttons")
            val btns = if (btnsArr != null && btnsArr.length() > 0) {
                (0 until btnsArr.length()).mapNotNull { i ->
                    btnsArr.optJSONObject(i)?.let { MenuButtonConfig.fromJson(it) }
                }
            } else fallback.buttons
            return MenuConfig(
                title = obj.optString("title", fallback.title),
                subtitle = obj.optString("subtitle", fallback.subtitle),
                bgColor = obj.optString("bgColor", fallback.bgColor),
                accentColor = obj.optString("accentColor", fallback.accentColor),
                textColor = obj.optString("textColor", fallback.textColor),
                buttons = btns
            )
        }
    }
}

data class GameMenus(
    val mainMenu: MenuConfig = MenuConfig(
        title = "عالمك ثلاثي الأبعاد",
        subtitle = "تجربة لعب متكاملة عبر micro engine",
        bgColor = "#CC0C1220",
        accentColor = "#00E676",
        textColor = "#F3EFEA",
        buttons = listOf(
            MenuButtonConfig("btn_start", "ابدأ اللعب", "START_GAME", "#00C853", "#07110A"),
            MenuButtonConfig("btn_settings", "الإعدادات", "OPEN_SETTINGS", "#263238", "#F3EFEA")
        )
    ),
    val pauseMenu: MenuConfig = MenuConfig(
        title = "توقف مؤقت",
        subtitle = "اللعبة متوقفة حالياً",
        bgColor = "#D90D1017",
        accentColor = "#FFB300",
        textColor = "#F3EFEA",
        buttons = listOf(
            MenuButtonConfig("btn_resume", "استئناف اللعب", "RESUME_GAME", "#2E7D32", "#FFFFFF"),
            MenuButtonConfig("btn_pause_settings", "الإعدادات", "OPEN_SETTINGS", "#262B38", "#F3EFEA"),
            MenuButtonConfig("btn_quit", "العودة للقائمة الرئيسية", "BACK_MAIN", "#C62828", "#FFFFFF")
        )
    ),
    val settingsMenu: MenuConfig = MenuConfig(
        title = "إعدادات اللعبة",
        subtitle = "تخصيص الرسوميات والتحكم والأداء",
        bgColor = "#E60A0B0F",
        accentColor = "#29B6F6",
        textColor = "#F3EFEA",
        buttons = listOf(
            MenuButtonConfig("btn_ps1", "تبديل النمط الكلاسيكي PS1", "TOGGLE_PS1", "#1E293B", "#00E676"),
            MenuButtonConfig("btn_light", "تبديل الكشاف اليدوي", "TOGGLE_FLASHLIGHT", "#1E293B", "#FFB300"),
            MenuButtonConfig("btn_back", "رجوع", "BACK_MAIN", "#C62828", "#FFFFFF")
        )
    )
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("mainMenu", mainMenu.toJson())
        put("pauseMenu", pauseMenu.toJson())
        put("settingsMenu", settingsMenu.toJson())
    }

    companion object {
        fun fromJson(obj: JSONObject?): GameMenus {
            val defaults = GameMenus()
            if (obj == null) return defaults
            return GameMenus(
                mainMenu = MenuConfig.fromJson(obj.optJSONObject("mainMenu"), defaults.mainMenu),
                pauseMenu = MenuConfig.fromJson(obj.optJSONObject("pauseMenu"), defaults.pauseMenu),
                settingsMenu = MenuConfig.fromJson(obj.optJSONObject("settingsMenu"), defaults.settingsMenu)
            )
        }
    }
}

enum class AssetKind(val labelAr: String) {
    MODEL_FACTORY("نموذج 3D مخصص"),
    GLB_MODEL("مجسم GLB"),
    HORROR_AUDIO("ملف صوتي")
}

data class EngineAsset(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val kind: AssetKind,
    val parts: List<ModelPart> = emptyList(),
    val base64Data: String = "",
    val sourceUrl: String = "",
    val mimeType: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("kind", kind.name)
        put("parts", JSONArray().apply { parts.forEach { put(it.toJson()) } })
        put("sourceUrl", sourceUrl)
        put("mimeType", mimeType)
    }
}

data class HorrorProject(
    val projectName: String = "مشروع لعبة 3D جديد",
    val gameGenre: String = "عام / عالم مفتوح",
    val ps1Settings: Ps1Settings = Ps1Settings(),
    val environment: EnvironmentSettings = EnvironmentSettings(),
    val playerControls: PlayerControlsConfig = PlayerControlsConfig(),
    val performance: PerformanceSettings = PerformanceSettings(),
    val objects: List<SceneObject> = defaultOpenWorldObjects(),
    val logicRules: List<LogicRule> = emptyList(),
    val quests: List<GameQuest> = emptyList(),
    val menus: GameMenus = GameMenus(),
    val customHtmlSnippet: String = defaultHtmlSnippet(),
    val exportOrientation: ExportOrientation = ExportOrientation.LANDSCAPE
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("projectName", projectName)
        put("gameGenre", gameGenre)
        put("ps1Settings", ps1Settings.toJson())
        put("environment", environment.toJson())
        put("playerControls", playerControls.toJson())
        put("performance", performance.toJson())
        put("objects", JSONArray().apply { objects.forEach { put(it.toJson()) } })
        put("logicRules", JSONArray().apply { logicRules.forEach { put(it.toJson()) } })
        put("quests", JSONArray().apply { quests.forEach { put(it.toJson()) } })
        put("menus", menus.toJson())
        put("customHtmlSnippet", customHtmlSnippet)
        put("exportOrientation", exportOrientation.wireName)
    }

    companion object {
        fun fromJson(obj: JSONObject): HorrorProject {
            val objsArr = obj.optJSONArray("objects") ?: JSONArray()
            val rulesArr = obj.optJSONArray("logicRules") ?: JSONArray()
            val questsArr = obj.optJSONArray("quests") ?: JSONArray()
            val ps1 = Ps1Settings.fromJson(obj.optJSONObject("ps1Settings"))
            val env = if (obj.has("environment") && obj.optJSONObject("environment") != null) {
                EnvironmentSettings.fromJson(obj.optJSONObject("environment"))
            } else if (ps1.enabled || ps1.fogDensity >= 0.045 || ps1.flashlightShadows) {
                EnvironmentSettings(
                    stylePreset = "PS1_HORROR",
                    skyColor = "#08090F",
                    sunColor = "#6F83A8",
                    sunIntensity = 0.25,
                    fogEnabled = true
                )
            } else {
                EnvironmentSettings()
            }
            return HorrorProject(
                projectName = obj.optString("projectName", "مشروع لعبة 3D"),
                gameGenre = obj.optString("gameGenre", "عام / عالم مفتوح"),
                ps1Settings = ps1,
                environment = env,
                playerControls = PlayerControlsConfig.fromJson(obj.optJSONObject("playerControls")),
                performance = PerformanceSettings.fromJson(obj.optJSONObject("performance")),
                objects = (0 until objsArr.length()).mapNotNull { i ->
                    objsArr.optJSONObject(i)?.let { SceneObject.fromJson(it) }
                },
                logicRules = (0 until rulesArr.length()).mapNotNull { i ->
                    rulesArr.optJSONObject(i)?.let { LogicRule.fromJson(it) }
                },
                quests = (0 until questsArr.length()).mapNotNull { i ->
                    questsArr.optJSONObject(i)?.let { GameQuest.fromJson(it) }
                },
                menus = GameMenus.fromJson(obj.optJSONObject("menus")),
                customHtmlSnippet = obj.optString("customHtmlSnippet", defaultHtmlSnippet()),
                exportOrientation = ExportOrientation.fromWire(obj.optString("exportOrientation", "LANDSCAPE"))
            )
        }
    }
}

typealias GameProject = HorrorProject

fun defaultOpenWorldObjects(): List<SceneObject> = listOf(
    SceneObject(
        id = "open_ground",
        name = "أرضية العالم الحرة",
        type = ObjectType.PLANE,
        position = Vec3(0.0, 0.0, 0.0),
        rotation = Vec3(-1.5708, 0.0, 0.0),
        scale = Vec3(40.0, 40.0, 1.0),
        color = "#4CAF50",
        roughness = 0.88,
        metalness = 0.04,
        materialPreset = MaterialPreset.STONE,
        castShadow = false,
        receiveShadow = true
    )
)

fun defaultHorrorObjects(): List<SceneObject> = listOf(
    SceneObject(
        id = "floor_main",
        name = "أرضية الممر الخرسانية",
        type = ObjectType.PLANE,
        position = Vec3(0.0, 0.0, -4.0),
        rotation = Vec3(-1.5708, 0.0, 0.0),
        scale = Vec3(14.0, 26.0, 1.0),
        color = "#2F3542",
        roughness = 0.90,
        materialPreset = MaterialPreset.STONE,
        castShadow = false,
        receiveShadow = true
    ),
    SceneObject(
        id = "wall_left",
        name = "الجدار الأيسر المتآكل",
        type = ObjectType.BOX,
        position = Vec3(-4.2, 2.2, -4.0),
        scale = Vec3(0.5, 4.4, 24.0),
        color = "#3A404D",
        materialPreset = MaterialPreset.STONE,
        roughness = 0.92
    ),
    SceneObject(
        id = "wall_right",
        name = "الجدار الأيمن المتآكل",
        type = ObjectType.BOX,
        position = Vec3(4.2, 2.2, -4.0),
        scale = Vec3(0.5, 4.4, 24.0),
        color = "#3A404D",
        materialPreset = MaterialPreset.STONE,
        roughness = 0.92
    ),
    SceneObject(
        id = "wall_back",
        name = "جدار النهاية المغلق",
        type = ObjectType.BOX,
        position = Vec3(0.0, 2.2, -15.8),
        scale = Vec3(8.8, 4.4, 0.6),
        color = "#322A2E",
        materialPreset = MaterialPreset.STONE
    ),
    SceneObject(
        id = "medical_table",
        name = "طاولة الفحص المعدنية",
        type = ObjectType.CUSTOM_GROUP,
        position = Vec3(-1.6, 0.0, -5.5),
        rotation = Vec3(0.0, 0.28, 0.0),
        parts = listOf(
            ModelPart("t_top", "سطح الطاولة", ObjectType.BOX, Vec3(0.0, 0.85, 0.0), Vec3(), Vec3(1.8, 0.1, 0.9), "#7F8FA6", materialPreset = MaterialPreset.METAL, roughness = 0.35, metalness = 0.8),
            ModelPart("t_leg1", "رجل 1", ObjectType.CYLINDER, Vec3(-0.8, 0.42, -0.35), Vec3(), Vec3(0.08, 0.84, 0.08), "#57606F", materialPreset = MaterialPreset.METAL),
            ModelPart("t_leg2", "رجل 2", ObjectType.CYLINDER, Vec3(0.8, 0.42, -0.35), Vec3(), Vec3(0.08, 0.84, 0.08), "#57606F", materialPreset = MaterialPreset.METAL),
            ModelPart("t_leg3", "رجل 3", ObjectType.CYLINDER, Vec3(-0.8, 0.42, 0.35), Vec3(), Vec3(0.08, 0.84, 0.08), "#57606F", materialPreset = MaterialPreset.METAL),
            ModelPart("t_leg4", "رجل 4", ObjectType.CYLINDER, Vec3(0.8, 0.42, 0.35), Vec3(), Vec3(0.08, 0.84, 0.08), "#57606F", materialPreset = MaterialPreset.METAL),
            ModelPart("t_lamp", "مصباح التنبيه", ObjectType.SPHERE, Vec3(0.4, 0.98, 0.1), Vec3(), Vec3(0.18, 0.18, 0.18), "#C0392B", "#E74C3C", 1.2, materialPreset = MaterialPreset.GLASS, opacity = 0.78)
        )
    ),
    SceneObject(
        id = "shadow_figure",
        name = "الكيان الغامض",
        type = ObjectType.CUSTOM_GROUP,
        position = Vec3(0.4, 0.0, -12.0),
        behaviorType = "ENEMY_PATROL",
        animType = "IDLE_BOB",
        parts = listOf(
            ModelPart("sf_body", "الجسد", ObjectType.CYLINDER, Vec3(0.0, 1.0, 0.0), Vec3(), Vec3(0.45, 1.8, 0.35), "#1B1E28", materialPreset = MaterialPreset.FABRIC),
            ModelPart("sf_head", "الرأس", ObjectType.SPHERE, Vec3(0.0, 2.1, 0.0), Vec3(), Vec3(0.32, 0.38, 0.32), "#262B36", materialPreset = MaterialPreset.LEATHER),
            ModelPart("sf_eye_l", "عين يسرى", ObjectType.SPHERE, Vec3(-0.1, 2.15, 0.25), Vec3(), Vec3(0.06, 0.06, 0.06), "#FF1744", "#FF1744", 3.0, materialPreset = MaterialPreset.EMISSIVE),
            ModelPart("sf_eye_r", "عين يمنى", ObjectType.SPHERE, Vec3(0.1, 2.15, 0.25), Vec3(), Vec3(0.06, 0.06, 0.06), "#FF1744", "#FF1744", 3.0, materialPreset = MaterialPreset.EMISSIVE)
        ),
        audioSpatial = true,
        audioVolume = 0.85
    ),
    SceneObject(
        id = "emergency_light",
        name = "ضوء الطوارئ الأحمر",
        type = ObjectType.POINT_LIGHT,
        position = Vec3(0.0, 3.6, -8.5),
        scale = Vec3(0.35, 0.35, 0.35),
        color = "#FF2A2A",
        emissive = "#FF2A2A",
        emissiveIntensity = 2.0,
        lightIntensity = 2.8,
        lightDistance = 12.0
    ),
    SceneObject(
        id = "rusty_barrel",
        name = "برميل معدني",
        type = ObjectType.CYLINDER,
        position = Vec3(2.4, 0.6, -3.2),
        scale = Vec3(0.65, 1.2, 0.65),
        color = "#B3543A",
        materialPreset = MaterialPreset.METAL,
        roughness = 0.55,
        metalness = 0.65
    )
)

fun defaultLogicRules(): List<LogicRule> = listOf(
    LogicRule(
        id = "rule_flicker_start",
        name = "وميض ضوء الطوارئ",
        triggerType = "ON_TIMER",
        targetObjectId = "emergency_light",
        radius = 6.0,
        actionType = "FLICKER_LIGHT",
        paramText = "0.65"
    ),
    LogicRule(
        id = "rule_whisper_table",
        name = "همس عند طاولة الفحص",
        triggerType = "ON_PROXIMITY",
        targetObjectId = "medical_table",
        radius = 3.2,
        actionType = "SHOW_MESSAGE",
        paramText = "اكتشفت دليلاً مهماً على الطاولة!"
    ),
    LogicRule(
        id = "rule_entity_scare",
        name = "تنبيه عند الاقتراب من الكيان",
        triggerType = "ON_PROXIMITY",
        targetObjectId = "shadow_figure",
        radius = 4.2,
        actionType = "JUMPSCARE_SHAKE",
        paramText = "انتبه! العدو قريب جداً!"
    )
)

fun defaultHtmlSnippet(): String = """<!-- طبقة HUD المخصصة داخل اللعبة -->
<div id="game-hud-badge" style="position:fixed;bottom:14px;right:14px;padding:6px 12px;background:rgba(12,16,26,0.72);border:1px solid rgba(41,182,246,0.65);color:#F3EFEA;font-family:sans-serif;font-size:12px;border-radius:8px;pointer-events:none;z-index:15;">
  micro engine • 3D Runtime
</div>"""

val BUILTIN_UNIVERSAL_MODELS: List<EngineAsset> = listOf(
    EngineAsset(
        id = "builtin_hero",
        name = "بطل مغامر (بعظام وحركة)",
        kind = AssetKind.MODEL_FACTORY,
        parts = listOf(
            ModelPart("h_torso", "القميص الرمادي", ObjectType.BOX, Vec3(0.0, 1.15, 0.0), Vec3(), Vec3(0.55, 0.72, 0.30), "#8E9AAF", materialPreset = MaterialPreset.FABRIC, roughness = 0.88, rigRole = "TORSO", animType = "BREATHE"),
            ModelPart("h_coat", "السترة البنية", ObjectType.BOX, Vec3(0.0, 1.14, -0.02), Vec3(), Vec3(0.62, 0.70, 0.34), "#795548", materialPreset = MaterialPreset.LEATHER, roughness = 0.65, rigRole = "TORSO"),
            ModelPart("h_head", "الرأس", ObjectType.SPHERE, Vec3(0.0, 1.72, 0.0), Vec3(), Vec3(0.34, 0.36, 0.34), "#F5CBA7", materialPreset = MaterialPreset.STANDARD, rigRole = "HEAD", animType = "IDLE_BOB"),
            ModelPart("h_hair", "الشعر", ObjectType.SPHERE, Vec3(0.0, 1.84, -0.04), Vec3(), Vec3(0.35, 0.22, 0.34), "#2C241E", materialPreset = MaterialPreset.FABRIC, parentId = "h_head"),
            ModelPart("h_arm_l", "ذراع أيسر", ObjectType.CAPSULE, Vec3(-0.40, 1.14, 0.0), Vec3(), Vec3(0.16, 0.58, 0.16), "#795548", materialPreset = MaterialPreset.LEATHER, rigRole = "ARM_L", animType = "WALK_SWING"),
            ModelPart("h_arm_r", "ذراع أيمن", ObjectType.CAPSULE, Vec3(0.40, 1.14, 0.0), Vec3(), Vec3(0.16, 0.58, 0.16), "#795548", materialPreset = MaterialPreset.LEATHER, rigRole = "ARM_R", animType = "WALK_SWING"),
            ModelPart("h_leg_l", "ساق يسرى", ObjectType.CAPSULE, Vec3(-0.16, 0.48, 0.0), Vec3(), Vec3(0.18, 0.62, 0.18), "#2E4053", materialPreset = MaterialPreset.FABRIC, rigRole = "LEG_L", animType = "WALK_SWING"),
            ModelPart("h_leg_r", "ساق يمنى", ObjectType.CAPSULE, Vec3(0.16, 0.48, 0.0), Vec3(), Vec3(0.18, 0.62, 0.18), "#2E4053", materialPreset = MaterialPreset.FABRIC, rigRole = "LEG_R", animType = "WALK_SWING"),
            ModelPart("h_shoe_l", "حذاء أيسر", ObjectType.BOX, Vec3(-0.16, 0.09, 0.06), Vec3(), Vec3(0.20, 0.16, 0.32), "#181A1F", materialPreset = MaterialPreset.LEATHER, parentId = "h_leg_l"),
            ModelPart("h_shoe_r", "حذاء أيمن", ObjectType.BOX, Vec3(0.16, 0.09, 0.06), Vec3(), Vec3(0.20, 0.16, 0.32), "#181A1F", materialPreset = MaterialPreset.LEATHER, parentId = "h_leg_r")
        )
    ),
    EngineAsset(
        id = "builtin_robot",
        name = "حارس آلي نيون",
        kind = AssetKind.MODEL_FACTORY,
        parts = listOf(
            ModelPart("rb_body", "الهيكل المعدني", ObjectType.BOX, Vec3(0.0, 1.1, 0.0), Vec3(), Vec3(0.65, 0.85, 0.42), "#455A64", materialPreset = MaterialPreset.METAL, roughness = 0.28, metalness = 0.85, rigRole = "TORSO"),
            ModelPart("rb_core", "نواة الطاقة", ObjectType.SPHERE, Vec3(0.0, 1.15, 0.22), Vec3(), Vec3(0.22, 0.22, 0.12), "#00E5FF", "#00E5FF", 2.2, materialPreset = MaterialPreset.EMISSIVE),
            ModelPart("rb_head", "خوذة الرأس", ObjectType.BOX, Vec3(0.0, 1.78, 0.0), Vec3(), Vec3(0.42, 0.38, 0.40), "#607D8B", materialPreset = MaterialPreset.METAL, rigRole = "HEAD", animType = "IDLE_BOB"),
            ModelPart("rb_visor", "عدسة الليزر", ObjectType.BOX, Vec3(0.0, 1.80, 0.21), Vec3(), Vec3(0.34, 0.10, 0.06), "#FF1744", "#FF1744", 2.4, materialPreset = MaterialPreset.EMISSIVE),
            ModelPart("rb_arm_l", "ذراع أيسر", ObjectType.CYLINDER, Vec3(-0.46, 1.12, 0.0), Vec3(), Vec3(0.16, 0.72, 0.16), "#37474F", materialPreset = MaterialPreset.METAL, rigRole = "ARM_L", animType = "WALK_SWING"),
            ModelPart("rb_arm_r", "ذراع أيمن", ObjectType.CYLINDER, Vec3(0.46, 1.12, 0.0), Vec3(), Vec3(0.16, 0.72, 0.16), "#37474F", materialPreset = MaterialPreset.METAL, rigRole = "ARM_R", animType = "WALK_SWING"),
            ModelPart("rb_leg_l", "ساق يسرى", ObjectType.CYLINDER, Vec3(-0.18, 0.36, 0.0), Vec3(), Vec3(0.18, 0.72, 0.18), "#263238", materialPreset = MaterialPreset.METAL, rigRole = "LEG_L", animType = "WALK_SWING"),
            ModelPart("rb_leg_r", "ساق يمنى", ObjectType.CYLINDER, Vec3(0.18, 0.36, 0.0), Vec3(), Vec3(0.18, 0.72, 0.18), "#263238", materialPreset = MaterialPreset.METAL, rigRole = "LEG_R", animType = "WALK_SWING")
        )
    ),
    EngineAsset(
        id = "builtin_car",
        name = "سيارة رياضية زاهية",
        kind = AssetKind.MODEL_FACTORY,
        parts = listOf(
            ModelPart("car_body", "هيكل السيارة", ObjectType.BOX, Vec3(0.0, 0.55, 0.0), Vec3(), Vec3(1.85, 0.55, 3.6), "#E53935", materialPreset = MaterialPreset.METAL, roughness = 0.25, metalness = 0.8),
            ModelPart("car_cabin", "المقصورة الزجاجية", ObjectType.BOX, Vec3(0.0, 1.02, -0.15), Vec3(), Vec3(1.5, 0.48, 1.85), "#81D4FA", materialPreset = MaterialPreset.GLASS, opacity = 0.48),
            ModelPart("car_w1", "عجلة أمامية يسرى", ObjectType.CYLINDER, Vec3(-0.92, 0.32, 1.05), Vec3(0.0, 0.0, 1.5708), Vec3(0.62, 0.26, 0.62), "#212121", materialPreset = MaterialPreset.LEATHER, rigRole = "WHEEL", animType = "SPIN"),
            ModelPart("car_w2", "عجلة أمامية يمنى", ObjectType.CYLINDER, Vec3(0.92, 0.32, 1.05), Vec3(0.0, 0.0, 1.5708), Vec3(0.62, 0.26, 0.62), "#212121", materialPreset = MaterialPreset.LEATHER, rigRole = "WHEEL", animType = "SPIN"),
            ModelPart("car_w3", "عجلة خلفية يسرى", ObjectType.CYLINDER, Vec3(-0.92, 0.32, -1.05), Vec3(0.0, 0.0, 1.5708), Vec3(0.62, 0.26, 0.62), "#212121", materialPreset = MaterialPreset.LEATHER, rigRole = "WHEEL", animType = "SPIN"),
            ModelPart("car_w4", "عجلة خلفية يمنى", ObjectType.CYLINDER, Vec3(0.92, 0.32, -1.05), Vec3(0.0, 0.0, 1.5708), Vec3(0.62, 0.26, 0.62), "#212121", materialPreset = MaterialPreset.LEATHER, rigRole = "WHEEL", animType = "SPIN")
        )
    ),
    EngineAsset(
        id = "builtin_tree",
        name = "شجرة غابة زاهية",
        kind = AssetKind.MODEL_FACTORY,
        parts = listOf(
            ModelPart("tr_trunk", "الجذع الخشبي", ObjectType.CYLINDER, Vec3(0.0, 1.1, 0.0), Vec3(), Vec3(0.42, 2.2, 0.42), "#6D4C41", materialPreset = MaterialPreset.WOOD),
            ModelPart("tr_crown1", "تاج الشجرة السفلي", ObjectType.SPHERE, Vec3(0.0, 2.5, 0.0), Vec3(), Vec3(1.8, 1.35, 1.8), "#2E7D32", materialPreset = MaterialPreset.FABRIC, animType = "BREATHE"),
            ModelPart("tr_crown2", "قمة الشجرة", ObjectType.SPHERE, Vec3(0.0, 3.25, 0.0), Vec3(), Vec3(1.25, 1.05, 1.25), "#43A047", materialPreset = MaterialPreset.FABRIC)
        )
    ),
    EngineAsset(
        id = "builtin_window",
        name = "نافذة بإطار خشبي وزجاج",
        kind = AssetKind.MODEL_FACTORY,
        parts = listOf(
            ModelPart("win_frame_b", "الإطار السفلي", ObjectType.BOX, Vec3(0.0, 0.08, 0.0), Vec3(), Vec3(1.5, 0.14, 0.16), "#5D4037", materialPreset = MaterialPreset.WOOD),
            ModelPart("win_frame_t", "الإطار العلوي", ObjectType.BOX, Vec3(0.0, 1.48, 0.0), Vec3(), Vec3(1.5, 0.14, 0.16), "#5D4037", materialPreset = MaterialPreset.WOOD),
            ModelPart("win_frame_l", "الإطار الأيسر", ObjectType.BOX, Vec3(-0.68, 0.78, 0.0), Vec3(), Vec3(0.14, 1.4, 0.16), "#5D4037", materialPreset = MaterialPreset.WOOD),
            ModelPart("win_frame_r", "الإطار الأيمن", ObjectType.BOX, Vec3(0.68, 0.78, 0.0), Vec3(), Vec3(0.14, 1.4, 0.16), "#5D4037", materialPreset = MaterialPreset.WOOD),
            ModelPart("win_glass", "اللوح الزجاجي", ObjectType.BOX, Vec3(0.0, 0.78, 0.0), Vec3(), Vec3(1.22, 1.26, 0.04), "#81D4FA", materialPreset = MaterialPreset.GLASS, roughness = 0.08, opacity = 0.38)
        )
    ),
    EngineAsset(
        id = "builtin_chair",
        name = "كرسي خشبي كلاسيكي",
        kind = AssetKind.MODEL_FACTORY,
        parts = listOf(
            ModelPart("bc_seat", "المقعد", ObjectType.BOX, Vec3(0.0, 0.52, 0.0), Vec3(), Vec3(0.7, 0.09, 0.7), "#8D6E63", materialPreset = MaterialPreset.WOOD),
            ModelPart("bc_back", "المسند", ObjectType.BOX, Vec3(0.0, 0.95, -0.3), Vec3(-0.08, 0.0, 0.0), Vec3(0.7, 0.82, 0.08), "#6D4C41", materialPreset = MaterialPreset.WOOD),
            ModelPart("bc_l1", "رجل 1", ObjectType.CYLINDER, Vec3(-0.28, 0.25, -0.28), Vec3(), Vec3(0.07, 0.5, 0.07), "#4E342E", materialPreset = MaterialPreset.WOOD),
            ModelPart("bc_l2", "رجل 2", ObjectType.CYLINDER, Vec3(0.28, 0.25, -0.28), Vec3(), Vec3(0.07, 0.5, 0.07), "#4E342E", materialPreset = MaterialPreset.WOOD),
            ModelPart("bc_l3", "رجل 3", ObjectType.CYLINDER, Vec3(-0.28, 0.25, 0.28), Vec3(), Vec3(0.07, 0.5, 0.07), "#4E342E", materialPreset = MaterialPreset.WOOD),
            ModelPart("bc_l4", "رجل 4", ObjectType.CYLINDER, Vec3(0.28, 0.25, 0.28), Vec3(), Vec3(0.07, 0.5, 0.07), "#4E342E", materialPreset = MaterialPreset.WOOD)
        )
    ),
    EngineAsset(
        id = "builtin_door",
        name = "باب خشبي بمقبض ذهبي",
        kind = AssetKind.MODEL_FACTORY,
        parts = listOf(
            ModelPart("bd_frame_l", "إطار أيسر", ObjectType.BOX, Vec3(-0.62, 1.15, 0.0), Vec3(), Vec3(0.14, 2.3, 0.2), "#4E342E", materialPreset = MaterialPreset.WOOD),
            ModelPart("bd_frame_r", "إطار أيمن", ObjectType.BOX, Vec3(0.62, 1.15, 0.0), Vec3(), Vec3(0.14, 2.3, 0.2), "#4E342E", materialPreset = MaterialPreset.WOOD),
            ModelPart("bd_leaf", "الباب", ObjectType.BOX, Vec3(0.0, 1.12, 0.0), Vec3(), Vec3(1.1, 2.2, 0.1), "#795548", materialPreset = MaterialPreset.WOOD, rigRole = "DOOR_LEAF"),
            ModelPart("bd_knob", "المقبض", ObjectType.SPHERE, Vec3(0.4, 1.05, 0.09), Vec3(), Vec3(0.1, 0.1, 0.1), "#FFD54F", materialPreset = MaterialPreset.METAL, roughness = 0.2, metalness = 0.9)
        )
    ),
    EngineAsset(
        id = "builtin_chest",
        name = "صندوق كنز ذهبي",
        kind = AssetKind.MODEL_FACTORY,
        parts = listOf(
            ModelPart("ch_base", "جسم الصندوق", ObjectType.BOX, Vec3(0.0, 0.35, 0.0), Vec3(), Vec3(1.1, 0.65, 0.72), "#6D4C41", materialPreset = MaterialPreset.WOOD),
            ModelPart("ch_lid", "الغطاء", ObjectType.CYLINDER, Vec3(0.0, 0.68, 0.0), Vec3(0.0, 0.0, 1.5708), Vec3(0.70, 1.1, 0.70), "#8D6E63", materialPreset = MaterialPreset.WOOD),
            ModelPart("ch_lock", "القفل الذهبي", ObjectType.BOX, Vec3(0.0, 0.56, 0.38), Vec3(), Vec3(0.18, 0.22, 0.08), "#FFC107", "#FFB300", 0.5, materialPreset = MaterialPreset.METAL, roughness = 0.2, metalness = 0.92)
        )
    ),
    EngineAsset(
        id = "builtin_lantern",
        name = "فانوس متوهج",
        kind = AssetKind.MODEL_FACTORY,
        parts = listOf(
            ModelPart("bl_base", "القاعدة", ObjectType.CYLINDER, Vec3(0.0, 0.08, 0.0), Vec3(), Vec3(0.36, 0.12, 0.36), "#3E2723", materialPreset = MaterialPreset.METAL),
            ModelPart("bl_glass", "الزجاج المتوهج", ObjectType.CYLINDER, Vec3(0.0, 0.36, 0.0), Vec3(), Vec3(0.24, 0.42, 0.24), "#FFB300", "#FF8F00", 2.2, materialPreset = MaterialPreset.GLASS, opacity = 0.75),
            ModelPart("bl_cap", "الغطاء", ObjectType.CONE, Vec3(0.0, 0.68, 0.0), Vec3(), Vec3(0.38, 0.22, 0.38), "#263238", materialPreset = MaterialPreset.METAL),
            ModelPart("bl_ring", "المقبض", ObjectType.TORUS, Vec3(0.0, 0.86, 0.0), Vec3(), Vec3(0.16, 0.16, 0.16), "#607D8B", materialPreset = MaterialPreset.METAL)
        )
    ),
    EngineAsset(
        id = "builtin_entity",
        name = "كيان الظل",
        kind = AssetKind.MODEL_FACTORY,
        parts = listOf(
            ModelPart("be_body", "الجسد", ObjectType.CYLINDER, Vec3(0.0, 1.0, 0.0), Vec3(), Vec3(0.46, 1.85, 0.36), "#181C28", materialPreset = MaterialPreset.FABRIC, rigRole = "TORSO"),
            ModelPart("be_head", "الرأس", ObjectType.SPHERE, Vec3(0.0, 2.12, 0.0), Vec3(), Vec3(0.34, 0.4, 0.34), "#222634", materialPreset = MaterialPreset.LEATHER, rigRole = "HEAD", animType = "IDLE_BOB"),
            ModelPart("be_arm_l", "ذراع أيسر", ObjectType.BOX, Vec3(-0.36, 1.15, 0.12), Vec3(0.25, 0.0, 0.12), Vec3(0.14, 1.0, 0.14), "#181C28", materialPreset = MaterialPreset.FABRIC, rigRole = "ARM_L", animType = "WALK_SWING"),
            ModelPart("be_arm_r", "ذراع أيمن", ObjectType.BOX, Vec3(0.36, 1.15, 0.12), Vec3(0.25, 0.0, -0.12), Vec3(0.14, 1.0, 0.14), "#181C28", materialPreset = MaterialPreset.FABRIC, rigRole = "ARM_R", animType = "WALK_SWING"),
            ModelPart("be_eye_l", "عين يسرى", ObjectType.SPHERE, Vec3(-0.1, 2.16, 0.26), Vec3(), Vec3(0.07, 0.07, 0.07), "#FF1744", "#FF1744", 3.0, materialPreset = MaterialPreset.EMISSIVE),
            ModelPart("be_eye_r", "عين يمنى", ObjectType.SPHERE, Vec3(0.1, 2.16, 0.26), Vec3(), Vec3(0.07, 0.07, 0.07), "#FF1744", "#FF1744", 3.0, materialPreset = MaterialPreset.EMISSIVE)
        )
    )
)

val BUILTIN_HORROR_MODELS: List<EngineAsset> = BUILTIN_UNIVERSAL_MODELS
