package com.example.ui.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BUILTIN_UNIVERSAL_MODELS
import com.example.model.EngineAsset
import com.example.model.GameQuest
import com.example.model.GeminiModelOption
import com.example.model.GeminiWorkMode
import com.example.model.GizmoMode
import com.example.model.LogicRule
import com.example.model.MaterialPreset
import com.example.model.ObjectType
import com.example.model.PerformanceSettings
import com.example.model.PlayerControlsConfig
import com.example.model.Ps1Settings
import com.example.model.SceneObject
import com.example.ui.TexturePainterDialog
import com.example.ui.theme.AmberLock
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CyanGizmo
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PhosphorGreen
import com.example.viewmodel.AiTaskState
import com.example.viewmodel.MicroEngineUiState
import java.util.Locale
import java.util.UUID

private val UNIVERSAL_SWATCHES = listOf(
    "#4E8DF5", "#00E676", "#FFB300", "#E53935", "#8D6E63", "#5C6470", "#7E57C2", "#ECEFF1", "#1F232B"
)

@Composable
fun ScenePropertiesPanel(
    state: MicroEngineUiState,
    onSetGizmoMode: (GizmoMode) -> Unit,
    onAddObject: (ObjectType) -> Unit,
    onInsertAsset: (EngineAsset) -> Unit,
    onOpenModelFactory: () -> Unit,
    onSelectObject: (String) -> Unit,
    onUpdateSelected: ((SceneObject) -> SceneObject) -> Unit,
    onDeleteSelected: () -> Unit,
    onUpdatePs1: ((Ps1Settings) -> Ps1Settings) -> Unit,
    onApplyEnvPreset: (String) -> Unit = {},
    onUpdateControls: ((PlayerControlsConfig) -> PlayerControlsConfig) -> Unit = {},
    onUpdatePerformance: ((PerformanceSettings) -> PerformanceSettings) -> Unit = {},
    onAddQuest: (GameQuest) -> Unit = {},
    onToggleQuest: (String) -> Unit = {},
    onToggleRule: (String) -> Unit,
    onAddRule: (LogicRule) -> Unit,
    modifier: Modifier = Modifier
) {
    val selected = state.project.objects.firstOrNull { it.id == state.selectedObjectId }
    val ps1 = state.project.ps1Settings
    val env = state.project.environment
    val controls = state.project.playerControls
    val perf = state.project.performance
    val diag = state.perfDiagnostics
    var showTexturePainter by remember { mutableStateOf(false) }

    if (showTexturePainter && selected != null) {
        TexturePainterDialog(
            targetName = selected.name,
            baseColorHex = selected.color,
            initialTextureDataUrl = selected.textureDataUrl,
            onDismiss = { showTexturePainter = false },
            onSaveTexture = { dataUrl ->
                onUpdateSelected { it.copy(textureDataUrl = dataUrl, lockedByUser = true) }
                showTexturePainter = false
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Unified Performance Diagnostics & Optimizer Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, PhosphorGreen.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Speed, contentDescription = null, tint = PhosphorGreen, modifier = Modifier.size(18.dp))
                            Text("تشخيص وتحسين الأداء الموحد", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "${diag.fps} FPS",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (diag.fps >= 45) PhosphorGreen else AmberLock
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val memText = if (diag.memoryMb > 0.0) "${diag.memoryMb} MB" else "تلقائي"
                        Text("الذاكرة: $memText", style = MaterialTheme.typography.labelSmall)
                        Text("التحميل: ${diag.loadTimeMs}ms", style = MaterialTheme.typography.labelSmall)
                        Text("المجسمات: ${diag.objectCount}", style = MaterialTheme.typography.labelSmall)
                        Text("المثلثات: ${diag.triangleCount}", style = MaterialTheme.typography.labelSmall)
                    }

                    if (diag.warnings.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(AmberLock.copy(alpha = 0.14f))
                                .padding(6.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = AmberLock, modifier = Modifier.size(16.dp))
                            Text(diag.warnings.joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = AmberLock)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = perf.autoOptimize,
                            onClick = { onUpdatePerformance { it.copy(autoOptimize = !it.autoOptimize) } },
                            label = { Text("تحسين تلقائي") }
                        )
                        FilterChip(
                            selected = perf.lodEnabled,
                            onClick = { onUpdatePerformance { it.copy(lodEnabled = !it.lodEnabled) } },
                            label = { Text("مستويات LOD") }
                        )
                        FilterChip(
                            selected = perf.frustumCulling,
                            onClick = { onUpdatePerformance { it.copy(frustumCulling = !it.frustumCulling) } },
                            label = { Text("تقليل الرسم") }
                        )
                        FilterChip(
                            selected = perf.showDiagnosticsHud,
                            onClick = { onUpdatePerformance { it.copy(showDiagnosticsHud = !it.showDiagnosticsHud) } },
                            label = { Text("مراقب FPS") }
                        )
                    }
                }
            }
        }

        // 2. TransformControls & Quick Add Objects
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("أداة التحريك والتدوير (TransformControls)", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GizmoMode.entries.forEach { gizmo ->
                            FilterChip(
                                selected = state.gizmoMode == gizmo,
                                onClick = { onSetGizmoMode(gizmo) },
                                label = { Text(gizmo.labelAr) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (gizmo) {
                                            GizmoMode.TRANSLATE -> Icons.Default.OpenWith
                                            GizmoMode.ROTATE -> Icons.Default.Refresh
                                            GizmoMode.SCALE -> Icons.Default.ZoomOutMap
                                        },
                                        contentDescription = gizmo.labelAr,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("gizmo_${gizmo.jsName}")
                            )
                        }
                    }

                    Text("إضافة عناصر وكائنات للمشهد", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            ObjectType.BOX,
                            ObjectType.SPHERE,
                            ObjectType.CYLINDER,
                            ObjectType.CONE,
                            ObjectType.ARCH,
                            ObjectType.STAIRS,
                            ObjectType.DOOR,
                            ObjectType.TREE,
                            ObjectType.CAR,
                            ObjectType.ENEMY,
                            ObjectType.NPC,
                            ObjectType.COLLECTIBLE,
                            ObjectType.POINT_LIGHT,
                            ObjectType.SPOT_LIGHT
                        ).forEach { type ->
                            OutlinedButton(
                                onClick = { onAddObject(type) },
                                modifier = Modifier.testTag("add_obj_${type.wireName}")
                            ) {
                                Icon(
                                    imageVector = if (type == ObjectType.POINT_LIGHT || type == ObjectType.SPOT_LIGHT)
                                        Icons.Default.Lightbulb else Icons.Default.Add,
                                    contentDescription = type.labelAr,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(type.labelAr)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("النماذج الجاهزة والمصنوعة", style = MaterialTheme.typography.labelLarge)
                        OutlinedButton(
                            onClick = onOpenModelFactory,
                            modifier = Modifier.testTag("scene_open_factory_btn")
                        ) {
                            Icon(Icons.Default.Widgets, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("استوديو النماذج 3D")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (state.assetLibrary + BUILTIN_UNIVERSAL_MODELS).forEach { asset ->
                            OutlinedButton(
                                onClick = { onInsertAsset(asset) },
                                modifier = Modifier.testTag("insert_ready_model_${asset.id}")
                            ) {
                                Icon(Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp), tint = PhosphorGreen)
                                Spacer(Modifier.width(4.dp))
                                Text(asset.name)
                            }
                        }
                    }
                }
            }
        }

        // 3. Scene Hierarchy List
        item {
            Text("عناصر المشهد (${state.project.objects.size})", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.project.objects.forEach { obj ->
                    val isSel = obj.id == state.selectedObjectId
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSel) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isSel) CrimsonPrimary else if (obj.lockedByUser) AmberLock else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .clickable { onSelectObject(obj.id) }
                            .testTag("scene_item_${obj.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (obj.lockedByUser) {
                                Icon(Icons.Default.Lock, contentDescription = "مقفل", tint = AmberLock, modifier = Modifier.size(15.dp))
                            }
                            Text(obj.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 4. Selected Object Inspector (Position, Scale, Color, PBR Material, Behavior, Painter)
        if (selected != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, if (selected.lockedByUser) AmberLock else CyanGizmo)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(selected.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "ID: ${selected.id} • ${selected.type.labelAr} • ${selected.materialPreset.labelAr}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onUpdateSelected { it.copy(lockedByUser = !it.lockedByUser) } },
                                modifier = Modifier.testTag("toggle_lock_button")
                            ) {
                                Icon(
                                    imageVector = if (selected.lockedByUser) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = "حماية lockedByUser",
                                    tint = if (selected.lockedByUser) AmberLock else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = onDeleteSelected,
                                modifier = Modifier.testTag("delete_selected_button")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف العنصر", tint = CrimsonBright)
                            }
                        }

                        if (selected.lockedByUser) {
                            Text(
                                "🔒 محمي بواسطة lockedByUser — لن يعدّل Gemini أو يحذف هذا العنصر",
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberLock
                            )
                        }

                        AxisControlRow("الموضع X / Y / Z", selected.position.x, selected.position.y, selected.position.z, 0.5) { nx, ny, nz ->
                            onUpdateSelected { it.copy(position = it.position.copy(x = nx, y = ny, z = nz), lockedByUser = true) }
                        }

                        AxisControlRow("الحجم X / Y / Z", selected.scale.x, selected.scale.y, selected.scale.z, 0.25) { nx, ny, nz ->
                            onUpdateSelected {
                                it.copy(
                                    scale = it.scale.copy(
                                        x = nx.coerceAtLeast(0.1),
                                        y = ny.coerceAtLeast(0.1),
                                        z = nz.coerceAtLeast(0.1)
                                    ),
                                    lockedByUser = true
                                )
                            }
                        }

                        Text("نوع الخامة الفيزيائية (PBR)", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MaterialPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = selected.materialPreset == preset,
                                    onClick = {
                                        onUpdateSelected {
                                            it.copy(
                                                materialPreset = preset,
                                                roughness = preset.defaultRoughness,
                                                metalness = preset.defaultMetalness,
                                                opacity = preset.defaultOpacity,
                                                lockedByUser = true
                                            )
                                        }
                                    },
                                    label = { Text(preset.labelAr) }
                                )
                            }
                        }

                        Text("السلوك والحركة داخل اللعبة", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "NONE" to "ثابت",
                                "COLLECTIBLE" to "قابل للجمع",
                                "ENEMY_PATROL" to "عدو دوري",
                                "ENEMY_CHASE" to "عدو مطارد",
                                "INTERACTIVE_DOOR" to "باب تفاعلي",
                                "NPC_DIALOG" to "شخصية تفاعلية"
                            ).forEach { (bKey, bLabel) ->
                                FilterChip(
                                    selected = selected.behaviorType == bKey,
                                    onClick = { onUpdateSelected { it.copy(behaviorType = bKey, lockedByUser = true) } },
                                    label = { Text(bLabel) }
                                )
                            }
                        }

                        Text("تلوين المجسم والرسم فوقه", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            UNIVERSAL_SWATCHES.forEach { hex ->
                                val parsedColor = Color(android.graphics.Color.parseColor(hex))
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .padding(6.dp)
                                        .clip(CircleShape)
                                        .background(parsedColor)
                                        .border(
                                            width = if (selected.color.equals(hex, true)) 2.dp else 1.dp,
                                            color = if (selected.color.equals(hex, true)) Color.White else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            onUpdateSelected { it.copy(color = hex, lockedByUser = true) }
                                        }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showTexturePainter = true },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("paint_selected_object_btn")
                            ) {
                                Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (selected.textureDataUrl.isNotBlank()) "تعديل الرسم على المجسم" else "الرسم والتلوين على المجسم")
                            }
                            if (selected.textureDataUrl.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { onUpdateSelected { it.copy(textureDataUrl = "", lockedByUser = true) } },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("مسح الرسم")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Environment & Lighting Style Presets + Optional PS1 Retro Mode
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("البيئة والإضاءة العامة", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "VIVID_DAY" to "نهار زاهي",
                            "SUNSET_ADVENTURE" to "غروب مغامرة",
                            "NEON_SCIFI" to "نيون خيال علمي",
                            "FANTASY_FOREST" to "غابة",
                            "PS1_HORROR" to "رعب PS1",
                            "MINIMAL_OPEN" to "مفتوح بسيط"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = env.stylePreset == key,
                                onClick = { onApplyEnvPreset(key) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("طابع PS1 Low-Poly والبيكسلة")
                        Switch(
                            checked = ps1.enabled,
                            onCheckedChange = { checked -> onUpdatePs1 { it.copy(enabled = checked) } },
                            modifier = Modifier.testTag("switch_ps1")
                        )
                    }
                    Text("كثافة الضباب: ${String.format(Locale.US, "%.3f", ps1.fogDensity)}", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = ps1.fogDensity.toFloat(),
                        onValueChange = { v -> onUpdatePs1 { it.copy(fogDensity = v.toDouble()) } },
                        valueRange = 0.0f..0.22f
                    )
                }
            }
        }

        // 6. Full Player Controls & Camera Mode Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, CyanGizmo.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.SportsEsports, contentDescription = null, tint = CyanGizmo, modifier = Modifier.size(18.dp))
                        Text("إعدادات اللعب والتحكم والكاميرا", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "FIRST_PERSON" to "منظور أول",
                            "THIRD_PERSON" to "منظور ثالث",
                            "TOP_DOWN" to "منظور علوي"
                        ).forEach { (modeKey, modeAr) ->
                            FilterChip(
                                selected = controls.cameraMode == modeKey,
                                onClick = { onUpdateControls { it.copy(cameraMode = modeKey) } },
                                label = { Text(modeAr) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text("سرعة الحركة: ${String.format(Locale.US, "%.1f", controls.moveSpeed)}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = controls.moveSpeed.toFloat(),
                        onValueChange = { v -> onUpdateControls { it.copy(moveSpeed = v.toDouble()) } },
                        valueRange = 2.0f..14.0f
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("تفعيل زر القفز والجاذبية")
                        Switch(
                            checked = controls.enableJump,
                            onCheckedChange = { c -> onUpdateControls { it.copy(enableJump = c) } }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("إظهار الكشاف اليدوي باللعب")
                        Switch(
                            checked = controls.enableFlashlight,
                            onCheckedChange = { c -> onUpdateControls { it.copy(enableFlashlight = c) } }
                        )
                    }
                }
            }
        }

        // 7. Quests & Logic Rules
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("قواعد المنطق والمهام (${state.project.logicRules.size} / ${state.project.quests.size})", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val targetId = selected?.id ?: state.project.objects.firstOrNull()?.id.orEmpty()
                                    onAddQuest(
                                        GameQuest(
                                            id = "q_${UUID.randomUUID().toString().take(5)}",
                                            title = "استكشف ${selected?.name ?: "الهدف"}",
                                            description = "اقترب وتفاعل مع الهدف لإتمام المهمة",
                                            targetObjectId = targetId
                                        )
                                    )
                                }
                            ) {
                                Text("+ مهمة")
                            }
                            OutlinedButton(
                                onClick = {
                                    val targetId = selected?.id ?: state.project.objects.firstOrNull()?.id.orEmpty()
                                    onAddRule(
                                        LogicRule(
                                            id = "rule_${UUID.randomUUID().toString().take(5)}",
                                            name = "حدث تفاعل جديد",
                                            triggerType = "ON_PROXIMITY",
                                            targetObjectId = targetId,
                                            radius = 3.5,
                                            actionType = "SHOW_MESSAGE",
                                            paramText = "تم تفعيل الحدث بنجاح!"
                                        )
                                    )
                                },
                                modifier = Modifier.testTag("add_logic_rule_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("قاعدة")
                            }
                        }
                    }

                    state.project.quests.forEach { q ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("مهمة: ${q.title}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text(q.description, style = MaterialTheme.typography.labelSmall, color = CyanGizmo)
                            }
                            Switch(checked = q.completed, onCheckedChange = { onToggleQuest(q.id) })
                        }
                    }

                    state.project.logicRules.forEach { rule ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${rule.triggerType} -> ${rule.actionType} (${rule.targetObjectId})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PhosphorGreen
                                )
                            }
                            Switch(checked = rule.enabled, onCheckedChange = { onToggleRule(rule.id) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AxisControlRow(
    label: String,
    x: Double,
    y: Double,
    z: Double,
    step: Double,
    onChange: (Double, Double, Double) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AxisStepper("X", x, step, Modifier.weight(1f)) { onChange(it, y, z) }
            AxisStepper("Y", y, step, Modifier.weight(1f)) { onChange(x, it, z) }
            AxisStepper("Z", z, step, Modifier.weight(1f)) { onChange(x, y, it) }
        }
    }
}

@Composable
private fun AxisStepper(
    axis: String,
    value: Double,
    step: Double,
    modifier: Modifier = Modifier,
    onValueChange: (Double) -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = { onValueChange(value - step) }) {
            Text("-", style = MaterialTheme.typography.titleMedium, color = CrimsonBright)
        }
        Text("$axis:${String.format(Locale.US, "%.1f", value)}", style = MaterialTheme.typography.labelSmall)
        IconButton(onClick = { onValueChange(value + step) }) {
            Text("+", style = MaterialTheme.typography.titleMedium, color = PhosphorGreen)
        }
    }
}

@Composable
fun GeminiAssistantPanel(
    state: MicroEngineUiState,
    onGenerate: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onUpdateHtmlSnippet: (String) -> Unit,
    onSelectModel: (GeminiModelOption) -> Unit = {},
    onSelectWorkMode: (GeminiWorkMode) -> Unit = {},
    onOpenPlayMode: () -> Unit = {},
    onSwitchToSceneTab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var promptText by remember { mutableStateOf("") }
    var htmlEditorText by remember(state.project.customHtmlSnippet) {
        mutableStateOf(state.project.customHtmlSnippet)
    }
    var showHtmlCode by remember { mutableStateOf(false) }

    val lockedObjects = state.project.objects.filter { it.lockedByUser }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Model Selector & Work Modes Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, CyanGizmo.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("اختيار نموذج Gemini ووضع العمل", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GeminiModelOption.entries.forEach { option ->
                            FilterChip(
                                selected = state.selectedGeminiModel == option,
                                onClick = { onSelectModel(option) },
                                label = { Text(option.labelAr.substringBefore(" (")) },
                                modifier = Modifier.testTag("model_chip_${option.modelId}")
                            )
                        }
                    }
                    Text(
                        "${state.selectedGeminiModel.labelAr} — ${state.selectedGeminiModel.capabilityNoteAr}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.selectedGeminiModel.requiresBlazeNote) AmberLock else PhosphorGreen
                    )

                    Text("وضع عمل الذكاء الاصطناعي:", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GeminiWorkMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.geminiWorkMode == mode,
                                onClick = { onSelectWorkMode(mode) },
                                label = { Text(mode.labelAr) },
                                modifier = Modifier.testTag("work_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Text(state.geminiWorkMode.descAr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Main Gemini Prompt & Results
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, PhosphorGreen.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = PhosphorGreen)
                            Text("مساعد التطوير الذكي (Gemini)", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = onUndo,
                                enabled = state.undoCount > 0,
                                modifier = Modifier.testTag("gemini_undo_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "تراجع")
                            }
                            IconButton(
                                onClick = onRedo,
                                enabled = state.redoCount > 0,
                                modifier = Modifier.testTag("gemini_redo_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "إعادة")
                            }
                        }
                    }

                    Text(
                        "العناصر المحمية بـ lockedByUser: ${lockedObjects.size} (لن يعدلها أو يحذفها Gemini)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (lockedObjects.isNotEmpty()) AmberLock else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        label = {
                            Text(
                                if (state.geminiWorkMode == GeminiWorkMode.MODELING_3D)
                                    "صف النموذج أو التعديل المطلوب مباشرة داخل استوديو 3D"
                                else
                                    "صف اللعبة، البيئة، التحكم، المهام، القوائم أو HTML"
                            )
                        },
                        placeholder = { Text("مثال: حوّل اللعبة إلى مغامرة نهارية مع عدو دوري وجواهر قابلة للجمع ومنظور شخص ثالث") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_prompt_input"),
                        minLines = 2,
                        maxLines = 4
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "حوّل اللعبة لمغامرة نهارية بمنظور شخص ثالث وقفز مع عدو دوري وجوهرة جمع",
                            "ابنِ مدينة خيال علمي بأبراج نيون وسيارات وأضف مهمة جمع نواة الطاقة",
                            "أضف غابة أشجار وشخصية مرشد ومهمة استكشاف بأجواء غروب دافئة",
                            "ابنِ قبو مستشفى رعب PS1 بإضاءة حمراء وضباب كثيف وقاعدة فزع"
                        ).forEach { preset ->
                            FilterChip(
                                selected = false,
                                onClick = { promptText = preset },
                                label = { Text(preset, maxLines = 1) }
                            )
                        }
                    }

                    Button(
                        onClick = { onGenerate(promptText) },
                        enabled = promptText.isNotBlank() && state.aiTaskState !is AiTaskState.Loading,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gemini_generate_btn")
                    ) {
                        if (state.aiTaskState is AiTaskState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text(state.aiTaskState.label)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("إنشاء / تعديل عبر Gemini")
                        }
                    }

                    when (val task = state.aiTaskState) {
                        is AiTaskState.Success -> {
                            Text(task.message, color = PhosphorGreen, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            if (state.geminiAddedItems.isNotEmpty()) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, PhosphorGreen.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("gemini_added_items_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text("تفاصيل ما أضافه وعدّله Gemini:", style = MaterialTheme.typography.labelLarge, color = PhosphorGreen)
                                        state.geminiAddedItems.forEach { itemText ->
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PhosphorGreen, modifier = Modifier.size(14.dp))
                                                Text(itemText, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onOpenPlayMode,
                                    colors = ButtonDefaults.buttonColors(containerColor = PhosphorGreen, contentColor = Color.Black),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("gemini_play_now_btn")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تشغيل اللعبة الآن", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onSwitchToSceneTab,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("gemini_view_scene_btn")
                                ) {
                                    Icon(Icons.Default.ViewInAr, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("محرر المشهد")
                                }
                            }
                        }
                        is AiTaskState.Error -> Text(task.message, color = CrimsonBright, style = MaterialTheme.typography.bodyMedium)
                        else -> Unit
                    }
                }
            }
        }

        // Custom HTML HUD Snippet Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Code, contentDescription = null, tint = CyanGizmo)
                            Text("كود HTML/HUD المخصص للعبة", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(onClick = { showHtmlCode = !showHtmlCode }) {
                            Text(if (showHtmlCode) "إخفاء الكود" else "عرض / تعديل")
                        }
                    }
                    if (showHtmlCode) {
                        OutlinedTextField(
                            value = htmlEditorText,
                            onValueChange = { htmlEditorText = it },
                            textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 5,
                            maxLines = 10
                        )
                        Button(onClick = { onUpdateHtmlSnippet(htmlEditorText) }, modifier = Modifier.fillMaxWidth()) {
                            Text("تطبيق كود HTML في اللعبة")
                        }
                    }
                }
            }
        }

        if (state.geminiLogs.isNotEmpty()) {
            item { Text("سجل تعديلات Gemini", style = MaterialTheme.typography.titleMedium) }
            items(state.geminiLogs) { logItem ->
                Text(logItem, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
