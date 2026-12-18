package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.model.AssetKind
import com.example.model.EngineAsset
import com.example.model.GameMenus
import com.example.model.HorrorProject
import com.example.model.LogicRule
import com.example.model.MenuButtonConfig
import com.example.model.MenuConfig
import com.example.model.ModelPart
import com.example.model.ObjectType
import com.example.model.Ps1Settings
import com.example.model.SceneObject
import com.example.model.Vec3
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

data class CloudGameProject(
    val id: String = "",
    val userId: String = "",
    val title: String = "مشروع رعب جديد",
    val description: String = "",
    val themeTag: String = "PS1 Horror",
    val objectsCount: Long = 0L,
    val project: HorrorProject = HorrorProject(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

class FirestoreProjectsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google أولاً.")

    fun observeProjects(userId: String): Flow<List<CloudGameProject>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/projects"
        emitAll(
            db.collection("users").document(userId).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc -> docToProject(doc) }
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProject(
        userId: String,
        title: String,
        description: String,
        themeTag: String,
        project: HorrorProject
    ): Result<String> {
        val safeTitle = title.trim().take(80).ifBlank { "لعبة رعب جديدة" }
        val safeDesc = description.trim().take(300)
        val safeTag = themeTag.trim().take(40).ifBlank { "PS1 Horror" }
        var docPath = "users/$userId/projects"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "تغير المستخدم المسجل" }
            val docRef = db.collection("users").document(uid).collection("projects").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "description" to safeDesc,
                "themeTag" to safeTag,
                "objectsCount" to project.objects.size.toLong().coerceIn(0L, 500L),
                "projectData" to project.copy(projectName = safeTitle).toFirestoreMap(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProject(
        userId: String,
        projectId: String,
        project: HorrorProject,
        description: String = "مشروع رعب 3D",
        themeTag: String = "PS1 Horror"
    ): Result<Unit> {
        val safeTitle = project.projectName.trim().take(80).ifBlank { "مشروع رعب" }
        val docPath = "users/$userId/projects/$projectId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "تغير المستخدم المسجل" }
            require(projectId.isNotBlank()) { "معرف المشروع فارغ" }
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docRef.update(
                mapOf(
                    "title" to safeTitle,
                    "description" to description.trim().take(300),
                    "themeTag" to themeTag.trim().take(40).ifBlank { "PS1 Horror" },
                    "objectsCount" to project.objects.size.toLong().coerceIn(0L, 500L),
                    "projectData" to project.copy(projectName = safeTitle).toFirestoreMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(userId: String, projectId: String): Result<Unit> {
        val docPath = "users/$userId/projects/$projectId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "تغير المستخدم المسجل" }
            db.collection("users").document(uid).collection("projects").document(projectId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeAssets(userId: String): Flow<List<EngineAsset>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/assets"
        emitAll(
            db.collection("users").document(userId).collection("assets")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc -> docToAsset(doc) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveAsset(userId: String, asset: EngineAsset): Result<Unit> {
        val docPath = "users/$userId/assets"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "تغير المستخدم المسجل" }
            val docRef = db.collection("users").document(uid).collection("assets").document()
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "name" to asset.name.trim().take(80).ifBlank { "أصل 3D" },
                "kind" to asset.kind.name,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (asset.sourceUrl.isNotBlank()) {
                payload["sourceUrl"] = asset.sourceUrl.take(500)
            }
            if (asset.parts.isNotEmpty()) {
                payload["parts"] = asset.parts.take(64).map { it.toFirestoreMap() }
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private fun docToProject(doc: DocumentSnapshot): CloudGameProject? {
        val data = doc.data ?: return null
        val projectMap = data["projectData"] as? Map<*, *>
        val parsedProject = if (projectMap != null) {
            projectFromFirestoreMap(projectMap, (data["title"] as? String).orEmpty())
        } else {
            HorrorProject(projectName = (data["title"] as? String).orEmpty().ifBlank { "مشروع رعب" })
        }
        return CloudGameProject(
            id = doc.id,
            userId = (data["userId"] as? String).orEmpty(),
            title = (data["title"] as? String).orEmpty().ifBlank { parsedProject.projectName },
            description = (data["description"] as? String).orEmpty(),
            themeTag = (data["themeTag"] as? String).orEmpty().ifBlank { "PS1 Horror" },
            objectsCount = (data["objectsCount"] as? Number)?.toLong() ?: parsedProject.objects.size.toLong(),
            project = parsedProject,
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun docToAsset(doc: DocumentSnapshot): EngineAsset? {
        val data = doc.data ?: return null
        val rawKind = (data["kind"] as? String).orEmpty()
        val kind = AssetKind.entries.firstOrNull { it.name == rawKind } ?: AssetKind.MODEL_FACTORY
        val partsList = (data["parts"] as? List<*>)?.mapNotNull { item ->
            (item as? Map<*, *>)?.let { partFromFirestoreMap(it) }
        }.orEmpty()
        return EngineAsset(
            id = doc.id,
            name = (data["name"] as? String).orEmpty().ifBlank { "أصل" },
            kind = kind,
            parts = partsList,
            sourceUrl = (data["sourceUrl"] as? String).orEmpty()
        )
    }
}

private fun Vec3.toFirestoreMap(): Map<String, Any> = mapOf("x" to x, "y" to y, "z" to z)

private fun vec3FromMap(map: Any?, default: Vec3 = Vec3()): Vec3 {
    val m = map as? Map<*, *> ?: return default
    return Vec3(
        x = (m["x"] as? Number)?.toDouble() ?: default.x,
        y = (m["y"] as? Number)?.toDouble() ?: default.y,
        z = (m["z"] as? Number)?.toDouble() ?: default.z
    )
}

private fun ModelPart.toFirestoreMap(): Map<String, Any> = mapOf(
    "id" to id,
    "name" to name,
    "primitive" to primitive.wireName,
    "position" to position.toFirestoreMap(),
    "rotation" to rotation.toFirestoreMap(),
    "scale" to scale.toFirestoreMap(),
    "color" to color,
    "emissive" to emissive,
    "emissiveIntensity" to emissiveIntensity,
    "textureDataUrl" to textureDataUrl.take(150_000),
    "materialPreset" to materialPreset.wireName,
    "roughness" to roughness,
    "metalness" to metalness,
    "opacity" to opacity,
    "parentId" to parentId,
    "rigRole" to rigRole,
    "animType" to animType
)

private fun partFromFirestoreMap(m: Map<*, *>): ModelPart {
    val matPreset = com.example.model.MaterialPreset.fromWire((m["materialPreset"] as? String).orEmpty())
    return ModelPart(
        id = (m["id"] as? String).orEmpty().ifBlank { "p" },
        name = (m["name"] as? String).orEmpty().ifBlank { "قطعة" },
        primitive = ObjectType.fromWire((m["primitive"] as? String).orEmpty()),
        position = vec3FromMap(m["position"], Vec3(0.0, 0.5, 0.0)),
        rotation = vec3FromMap(m["rotation"], Vec3()),
        scale = vec3FromMap(m["scale"], Vec3(1.0, 1.0, 1.0)),
        color = (m["color"] as? String).orEmpty().ifBlank { "#4E8DF5" },
        emissive = (m["emissive"] as? String).orEmpty().ifBlank { "#000000" },
        emissiveIntensity = (m["emissiveIntensity"] as? Number)?.toDouble() ?: 0.0,
        textureDataUrl = (m["textureDataUrl"] as? String).orEmpty(),
        materialPreset = matPreset,
        roughness = (m["roughness"] as? Number)?.toDouble() ?: matPreset.defaultRoughness,
        metalness = (m["metalness"] as? Number)?.toDouble() ?: matPreset.defaultMetalness,
        opacity = (m["opacity"] as? Number)?.toDouble() ?: matPreset.defaultOpacity,
        parentId = (m["parentId"] as? String).orEmpty(),
        rigRole = (m["rigRole"] as? String).orEmpty().ifBlank { "NONE" },
        animType = (m["animType"] as? String).orEmpty().ifBlank { "NONE" }
    )
}

fun HorrorProject.toFirestoreMap(): Map<String, Any> = mapOf(
    "projectName" to projectName,
    "gameGenre" to gameGenre,
    "exportOrientation" to exportOrientation.wireName,
    "ps1Settings" to mapOf(
        "enabled" to ps1Settings.enabled,
        "pixelScale" to ps1Settings.pixelScale,
        "fogDensity" to ps1Settings.fogDensity,
        "fogColor" to ps1Settings.fogColor,
        "ambientColor" to ps1Settings.ambientColor,
        "ambientIntensity" to ps1Settings.ambientIntensity,
        "flashlightIntensity" to ps1Settings.flashlightIntensity,
        "flashlightColor" to ps1Settings.flashlightColor,
        "flashlightShadows" to ps1Settings.flashlightShadows,
        "spatialAudioEnabled" to ps1Settings.spatialAudioEnabled,
        "scanlinesEnabled" to ps1Settings.scanlinesEnabled
    ),
    "environment" to mapOf(
        "stylePreset" to environment.stylePreset,
        "skyColor" to environment.skyColor,
        "sunColor" to environment.sunColor,
        "sunIntensity" to environment.sunIntensity,
        "fogEnabled" to environment.fogEnabled
    ),
    "playerControls" to mapOf(
        "cameraMode" to playerControls.cameraMode,
        "moveSpeed" to playerControls.moveSpeed,
        "sprintMultiplier" to playerControls.sprintMultiplier,
        "jumpForce" to playerControls.jumpForce,
        "lookSensitivity" to playerControls.lookSensitivity,
        "enableJump" to playerControls.enableJump,
        "enableSprint" to playerControls.enableSprint,
        "enableFlashlight" to playerControls.enableFlashlight,
        "enableActionButton" to playerControls.enableActionButton,
        "actionButtonLabel" to playerControls.actionButtonLabel
    ),
    "performance" to mapOf(
        "autoOptimize" to performance.autoOptimize,
        "lodEnabled" to performance.lodEnabled,
        "frustumCulling" to performance.frustumCulling,
        "maxShadowLights" to performance.maxShadowLights,
        "targetFps" to performance.targetFps,
        "showDiagnosticsHud" to performance.showDiagnosticsHud
    ),
    "objects" to objects.map { obj ->
        mapOf(
            "id" to obj.id,
            "name" to obj.name,
            "type" to obj.type.wireName,
            "position" to obj.position.toFirestoreMap(),
            "rotation" to obj.rotation.toFirestoreMap(),
            "scale" to obj.scale.toFirestoreMap(),
            "color" to obj.color,
            "roughness" to obj.roughness,
            "metalness" to obj.metalness,
            "opacity" to obj.opacity,
            "materialPreset" to obj.materialPreset.wireName,
            "emissive" to obj.emissive,
            "emissiveIntensity" to obj.emissiveIntensity,
            "castShadow" to obj.castShadow,
            "receiveShadow" to obj.receiveShadow,
            "lightIntensity" to obj.lightIntensity,
            "lightDistance" to obj.lightDistance,
            "audioUrl" to obj.audioUrl.take(500),
            "audioVolume" to obj.audioVolume,
            "audioLoop" to obj.audioLoop,
            "audioSpatial" to obj.audioSpatial,
            "glbSourceUrl" to obj.glbSourceUrl.take(500),
            "parts" to obj.parts.map { it.toFirestoreMap() },
            "lockedByUser" to obj.lockedByUser,
            "textureDataUrl" to obj.textureDataUrl.take(150_000),
            "behaviorType" to obj.behaviorType,
            "moveSpeed" to obj.moveSpeed,
            "patrolRadius" to obj.patrolRadius,
            "animType" to obj.animType,
            "lodEnabled" to obj.lodEnabled
        )
    },
    "logicRules" to logicRules.map { r ->
        mapOf(
            "id" to r.id,
            "name" to r.name,
            "triggerType" to r.triggerType,
            "targetObjectId" to r.targetObjectId,
            "radius" to r.radius,
            "actionType" to r.actionType,
            "paramText" to r.paramText,
            "enabled" to r.enabled
        )
    },
    "quests" to quests.map { q ->
        mapOf(
            "id" to q.id,
            "title" to q.title,
            "description" to q.description,
            "targetObjectId" to q.targetObjectId,
            "completed" to q.completed,
            "rewardText" to q.rewardText
        )
    },
    "menus" to mapOf(
        "mainMenu" to menus.mainMenu.toFirestoreMap(),
        "pauseMenu" to menus.pauseMenu.toFirestoreMap(),
        "settingsMenu" to menus.settingsMenu.toFirestoreMap()
    ),
    "customHtmlSnippet" to customHtmlSnippet.take(15000)
)

private fun MenuConfig.toFirestoreMap(): Map<String, Any> = mapOf(
    "title" to title,
    "subtitle" to subtitle,
    "bgColor" to bgColor,
    "accentColor" to accentColor,
    "textColor" to textColor,
    "buttons" to buttons.map { b ->
        mapOf(
            "id" to b.id,
            "label" to b.label,
            "action" to b.action,
            "bgColor" to b.bgColor,
            "textColor" to b.textColor
        )
    }
)

private fun menuFromMap(raw: Any?, fallback: MenuConfig): MenuConfig {
    val m = raw as? Map<*, *> ?: return fallback
    val btns = (m["buttons"] as? List<*>)?.mapNotNull { item ->
        val bm = item as? Map<*, *> ?: return@mapNotNull null
        MenuButtonConfig(
            id = (bm["id"] as? String).orEmpty().ifBlank { "btn" },
            label = (bm["label"] as? String).orEmpty().ifBlank { "زر" },
            action = (bm["action"] as? String).orEmpty().ifBlank { "START_GAME" },
            bgColor = (bm["bgColor"] as? String).orEmpty().ifBlank { "#E53935" },
            textColor = (bm["textColor"] as? String).orEmpty().ifBlank { "#FFFFFF" }
        )
    }.orEmpty()
    return MenuConfig(
        title = (m["title"] as? String).orEmpty().ifBlank { fallback.title },
        subtitle = (m["subtitle"] as? String).orEmpty(),
        bgColor = (m["bgColor"] as? String).orEmpty().ifBlank { fallback.bgColor },
        accentColor = (m["accentColor"] as? String).orEmpty().ifBlank { fallback.accentColor },
        textColor = (m["textColor"] as? String).orEmpty().ifBlank { fallback.textColor },
        buttons = if (btns.isNotEmpty()) btns else fallback.buttons
    )
}

fun projectFromFirestoreMap(m: Map<*, *>, fallbackTitle: String): HorrorProject {
    val ps1Map = m["ps1Settings"] as? Map<*, *>
    val ps1 = if (ps1Map != null) {
        Ps1Settings(
            enabled = ps1Map["enabled"] as? Boolean ?: false,
            pixelScale = (ps1Map["pixelScale"] as? Number)?.toDouble() ?: 0.72,
            fogDensity = (ps1Map["fogDensity"] as? Number)?.toDouble() ?: 0.015,
            fogColor = (ps1Map["fogColor"] as? String).orEmpty().ifBlank { "#162033" },
            ambientColor = (ps1Map["ambientColor"] as? String).orEmpty().ifBlank { "#CFE4F7" },
            ambientIntensity = (ps1Map["ambientIntensity"] as? Number)?.toDouble() ?: 0.75,
            flashlightIntensity = (ps1Map["flashlightIntensity"] as? Number)?.toDouble() ?: 2.6,
            flashlightColor = (ps1Map["flashlightColor"] as? String).orEmpty().ifBlank { "#FFF5DE" },
            flashlightShadows = ps1Map["flashlightShadows"] as? Boolean ?: false,
            spatialAudioEnabled = ps1Map["spatialAudioEnabled"] as? Boolean ?: true,
            scanlinesEnabled = ps1Map["scanlinesEnabled"] as? Boolean ?: false
        )
    } else Ps1Settings()

    val envMap = m["environment"] as? Map<*, *>
    val env = if (envMap != null) {
        com.example.model.EnvironmentSettings(
            stylePreset = (envMap["stylePreset"] as? String).orEmpty().ifBlank { "VIVID_DAY" },
            skyColor = (envMap["skyColor"] as? String).orEmpty().ifBlank { "#74B9FF" },
            sunColor = (envMap["sunColor"] as? String).orEmpty().ifBlank { "#FFF8E7" },
            sunIntensity = (envMap["sunIntensity"] as? Number)?.toDouble() ?: 1.45,
            fogEnabled = envMap["fogEnabled"] as? Boolean ?: false
        )
    } else {
        // Legacy project migration: keep fog enabled when older horror document lacked 'environment'
        val legacyFog = ps1Map != null && ((ps1Map["fogDensity"] as? Number)?.toDouble() ?: 0.0) > 0.03
        if (legacyFog) {
            com.example.model.EnvironmentSettings(
                stylePreset = "PS1_HORROR",
                skyColor = ps1.fogColor,
                sunColor = "#C9D6FF",
                sunIntensity = 0.55,
                fogEnabled = true
            )
        } else com.example.model.EnvironmentSettings()
    }

    val ctrlMap = m["playerControls"] as? Map<*, *>
    val ctrl = if (ctrlMap != null) {
        com.example.model.PlayerControlsConfig(
            cameraMode = (ctrlMap["cameraMode"] as? String).orEmpty().ifBlank { "FIRST_PERSON" },
            moveSpeed = (ctrlMap["moveSpeed"] as? Number)?.toDouble() ?: 5.2,
            sprintMultiplier = (ctrlMap["sprintMultiplier"] as? Number)?.toDouble() ?: 1.65,
            jumpForce = (ctrlMap["jumpForce"] as? Number)?.toDouble() ?: 6.5,
            lookSensitivity = (ctrlMap["lookSensitivity"] as? Number)?.toDouble() ?: 1.0,
            enableJump = ctrlMap["enableJump"] as? Boolean ?: true,
            enableSprint = ctrlMap["enableSprint"] as? Boolean ?: true,
            enableFlashlight = ctrlMap["enableFlashlight"] as? Boolean ?: (ps1Map != null && ps1.enabled),
            enableActionButton = ctrlMap["enableActionButton"] as? Boolean ?: true,
            actionButtonLabel = (ctrlMap["actionButtonLabel"] as? String).orEmpty().ifBlank { "تفاعل" }
        )
    } else com.example.model.PlayerControlsConfig(enableFlashlight = ps1.enabled)

    val perfMap = m["performance"] as? Map<*, *>
    val perf = if (perfMap != null) {
        com.example.model.PerformanceSettings(
            autoOptimize = perfMap["autoOptimize"] as? Boolean ?: true,
            lodEnabled = perfMap["lodEnabled"] as? Boolean ?: true,
            frustumCulling = perfMap["frustumCulling"] as? Boolean ?: true,
            maxShadowLights = (perfMap["maxShadowLights"] as? Number)?.toInt() ?: 2,
            targetFps = (perfMap["targetFps"] as? Number)?.toInt() ?: 60,
            showDiagnosticsHud = perfMap["showDiagnosticsHud"] as? Boolean ?: true
        )
    } else com.example.model.PerformanceSettings()

    val objs = (m["objects"] as? List<*>)?.mapNotNull { raw ->
        val om = raw as? Map<*, *> ?: return@mapNotNull null
        val parts = (om["parts"] as? List<*>)?.mapNotNull { p ->
            (p as? Map<*, *>)?.let { partFromFirestoreMap(it) }
        }.orEmpty()
        val matPreset = com.example.model.MaterialPreset.fromWire((om["materialPreset"] as? String).orEmpty())
        SceneObject(
            id = (om["id"] as? String).orEmpty().ifBlank { "obj" },
            name = (om["name"] as? String).orEmpty().ifBlank { "عنصر" },
            type = ObjectType.fromWire((om["type"] as? String).orEmpty()),
            position = vec3FromMap(om["position"], Vec3(0.0, 0.5, 0.0)),
            rotation = vec3FromMap(om["rotation"], Vec3()),
            scale = vec3FromMap(om["scale"], Vec3(1.0, 1.0, 1.0)),
            color = (om["color"] as? String).orEmpty().ifBlank { "#4E8DF5" },
            roughness = (om["roughness"] as? Number)?.toDouble() ?: matPreset.defaultRoughness,
            metalness = (om["metalness"] as? Number)?.toDouble() ?: matPreset.defaultMetalness,
            opacity = (om["opacity"] as? Number)?.toDouble() ?: matPreset.defaultOpacity,
            materialPreset = matPreset,
            emissive = (om["emissive"] as? String).orEmpty().ifBlank { "#000000" },
            emissiveIntensity = (om["emissiveIntensity"] as? Number)?.toDouble() ?: 0.0,
            castShadow = om["castShadow"] as? Boolean ?: true,
            receiveShadow = om["receiveShadow"] as? Boolean ?: true,
            lightIntensity = (om["lightIntensity"] as? Number)?.toDouble() ?: 2.0,
            lightDistance = (om["lightDistance"] as? Number)?.toDouble() ?: 16.0,
            audioUrl = (om["audioUrl"] as? String).orEmpty(),
            audioVolume = (om["audioVolume"] as? Number)?.toDouble() ?: 0.7,
            audioLoop = om["audioLoop"] as? Boolean ?: true,
            audioSpatial = om["audioSpatial"] as? Boolean ?: true,
            glbSourceUrl = (om["glbSourceUrl"] as? String).orEmpty(),
            parts = parts,
            lockedByUser = om["lockedByUser"] as? Boolean ?: false,
            textureDataUrl = (om["textureDataUrl"] as? String).orEmpty(),
            behaviorType = (om["behaviorType"] as? String).orEmpty().ifBlank { "NONE" },
            moveSpeed = (om["moveSpeed"] as? Number)?.toDouble() ?: 2.2,
            patrolRadius = (om["patrolRadius"] as? Number)?.toDouble() ?: 4.0,
            animType = (om["animType"] as? String).orEmpty().ifBlank { "NONE" },
            lodEnabled = om["lodEnabled"] as? Boolean ?: true
        )
    }.orEmpty()

    val rules = (m["logicRules"] as? List<*>)?.mapNotNull { raw ->
        val rm = raw as? Map<*, *> ?: return@mapNotNull null
        LogicRule(
            id = (rm["id"] as? String).orEmpty().ifBlank { "rule" },
            name = (rm["name"] as? String).orEmpty().ifBlank { "قاعدة" },
            triggerType = (rm["triggerType"] as? String).orEmpty().ifBlank { "ON_PROXIMITY" },
            targetObjectId = (rm["targetObjectId"] as? String).orEmpty(),
            radius = (rm["radius"] as? Number)?.toDouble() ?: 3.5,
            actionType = (rm["actionType"] as? String).orEmpty().ifBlank { "SHOW_MESSAGE" },
            paramText = (rm["paramText"] as? String).orEmpty(),
            enabled = rm["enabled"] as? Boolean ?: true
        )
    }.orEmpty()

    val quests = (m["quests"] as? List<*>)?.mapNotNull { raw ->
        val qm = raw as? Map<*, *> ?: return@mapNotNull null
        com.example.model.GameQuest(
            id = (qm["id"] as? String).orEmpty().ifBlank { "q" },
            title = (qm["title"] as? String).orEmpty().ifBlank { "مهمة" },
            description = (qm["description"] as? String).orEmpty(),
            targetObjectId = (qm["targetObjectId"] as? String).orEmpty(),
            completed = qm["completed"] as? Boolean ?: false,
            rewardText = (qm["rewardText"] as? String).orEmpty()
        )
    }.orEmpty()

    val menusMap = m["menus"] as? Map<*, *>
    val defaultMenus = GameMenus()
    val menus = if (menusMap != null) {
        GameMenus(
            mainMenu = menuFromMap(menusMap["mainMenu"], defaultMenus.mainMenu),
            pauseMenu = menuFromMap(menusMap["pauseMenu"], defaultMenus.pauseMenu),
            settingsMenu = menuFromMap(menusMap["settingsMenu"], defaultMenus.settingsMenu)
        )
    } else defaultMenus

    return HorrorProject(
        projectName = (m["projectName"] as? String).orEmpty().ifBlank { fallbackTitle.ifBlank { "مشروع لعبة 3D" } },
        gameGenre = (m["gameGenre"] as? String).orEmpty().ifBlank { "عام / عالم مفتوح" },
        ps1Settings = ps1,
        environment = env,
        playerControls = ctrl,
        performance = perf,
        objects = objs,
        logicRules = rules,
        quests = quests,
        menus = menus,
        customHtmlSnippet = (m["customHtmlSnippet"] as? String).orEmpty(),
        exportOrientation = com.example.model.ExportOrientation.fromWire((m["exportOrientation"] as? String).orEmpty())
    )
}
