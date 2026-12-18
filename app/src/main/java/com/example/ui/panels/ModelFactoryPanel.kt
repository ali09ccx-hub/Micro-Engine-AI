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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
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
import com.example.model.MaterialPreset
import com.example.model.ModelPart
import com.example.model.ObjectType
import com.example.ui.TexturePainterDialog
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CyanGizmo
import com.example.ui.theme.PhosphorGreen
import com.example.viewmodel.AiTaskState
import com.example.viewmodel.MicroEngineUiState
import java.util.Locale

private val FACTORY_COLORS = listOf(
    "#1E88E5", "#6D4C41", "#90A4AE", "#1F232B", "#E53935", "#00E676", "#FFD54F", "#ECEFF1"
)

@Composable
fun ModelFactoryPanel(
    state: MicroEngineUiState,
    onModelNameChange: (String) -> Unit,
    onSelectPart: (String) -> Unit,
    onAddPrimitive: (ObjectType) -> Unit,
    onUpdatePart: ((ModelPart) -> ModelPart) -> Unit,
    onDeletePart: () -> Unit,
    onUndoFactory: () -> Unit = {},
    onRedoFactory: () -> Unit = {},
    onGenerateModelGemini: (String) -> Unit,
    onTriggerVisionReview: () -> Unit = {},
    onLoadTemplateIntoFactory: (EngineAsset) -> Unit,
    onSaveToLibraryAndScene: (Boolean) -> Unit,
    onTriggerGlbExport: () -> Unit,
    onInsertAssetToScene: (EngineAsset) -> Unit,
    modifier: Modifier = Modifier
) {
    var aiModelPrompt by remember { mutableStateOf("") }
    var showPartPainter by remember { mutableStateOf(false) }
    val selectedPart = state.factoryParts.firstOrNull { it.id == state.selectedFactoryPartId }

    if (showPartPainter && selectedPart != null) {
        TexturePainterDialog(
            targetName = selectedPart.name,
            baseColorHex = selectedPart.color,
            initialTextureDataUrl = selectedPart.textureDataUrl,
            onDismiss = { showPartPainter = false },
            onSaveTexture = { dataUrl ->
                onUpdatePart { it.copy(textureDataUrl = dataUrl) }
                showPartPainter = false
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Direct Gemini 3D Design Tooling Header + Vision Review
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text("استوديو التصميم 3D الذكي (GLB + PBR + Rig)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "النموذج النشط: ${state.selectedGeminiModel.labelAr.substringBefore(" (")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanGizmo
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = onUndoFactory,
                                enabled = state.factoryUndoCount > 0,
                                modifier = Modifier.testTag("factory_undo_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "تراجع في الاستوديو")
                            }
                            IconButton(
                                onClick = onRedoFactory,
                                enabled = state.factoryRedoCount > 0,
                                modifier = Modifier.testTag("factory_redo_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "إعادة في الاستوديو")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.factoryModelName,
                        onValueChange = onModelNameChange,
                        label = { Text("اسم النموذج") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = aiModelPrompt,
                        onValueChange = { aiModelPrompt = it },
                        label = { Text("أمر مباشر لأدوات Gemini داخل الاستوديو 3D") },
                        placeholder = { Text("مثال: اجعل القميص رمادياً والحذاء جلدياً أسود وأضف جاكيتاً بنياً") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("factory_gemini_input"),
                        minLines = 2,
                        maxLines = 3
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "اجعل القميص رمادياً وأضف جاكيتاً بنياً من الجلد",
                            "حوّل الخامات إلى معدن لامع مع عينين نيون متوهجتين",
                            "أنشئ سيارة رياضية حمراء بـ 4 عجلات ومصابيح أمامية",
                            "أنشئ روبوتاً مستقبلياً متحرك الذراعين والساقين"
                        ).forEach { chipPrompt ->
                            FilterChip(
                                selected = false,
                                onClick = { aiModelPrompt = chipPrompt },
                                label = { Text(chipPrompt, maxLines = 1) }
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onGenerateModelGemini(aiModelPrompt) },
                            enabled = aiModelPrompt.isNotBlank() && state.factoryAiState !is AiTaskState.Loading,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("factory_gemini_btn")
                        ) {
                            if (state.factoryAiState is AiTaskState.Loading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                                Spacer(Modifier.width(6.dp))
                                Text("ينحت Gemini...")
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تنفيذ بأدوات 3D")
                            }
                        }
                        OutlinedButton(
                            onClick = onTriggerVisionReview,
                            enabled = state.factoryParts.isNotEmpty() && state.factoryVisionState !is AiTaskState.Loading,
                            modifier = Modifier
                                .weight(0.9f)
                                .height(48.dp)
                                .testTag("factory_vision_review_btn")
                        ) {
                            if (state.factoryVisionState is AiTaskState.Loading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Visibility, contentDescription = null, tint = PhosphorGreen, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("فحص بصري")
                        }
                    }

                    when (val st = state.factoryAiState) {
                        is AiTaskState.Success -> {
                            Text(st.message, color = PhosphorGreen, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            state.factoryAppliedOps.take(5).forEach { opLog ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PhosphorGreen, modifier = Modifier.size(14.dp))
                                    Text(opLog, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        is AiTaskState.Error -> Text(st.message, color = CrimsonBright, style = MaterialTheme.typography.bodyMedium)
                        else -> Unit
                    }

                    when (val vst = state.factoryVisionState) {
                        is AiTaskState.Success -> Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, CyanGizmo.copy(alpha = 0.5f))
                        ) {
                            Text(
                                "ملاحظة المراجعة البصرية: ${vst.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = CyanGizmo,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        is AiTaskState.Error -> Text(vst.message, color = CrimsonBright, style = MaterialTheme.typography.bodySmall)
                        else -> Unit
                    }

                    Text("تحميل نموذج أساسي للتعديل عليه:", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BUILTIN_UNIVERSAL_MODELS.forEach { preset ->
                            OutlinedButton(
                                onClick = { onLoadTemplateIntoFactory(preset) },
                                modifier = Modifier.testTag("factory_load_${preset.id}")
                            ) {
                                Icon(Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp), tint = PhosphorGreen)
                                Spacer(Modifier.width(4.dp))
                                Text(preset.name)
                            }
                        }
                    }
                }
            }
        }

        // Manual Primitives, PBR Material, Rig Animation & Texture Painter
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("أجزاء النموذج (${state.factoryParts.size}) — أضف قطعاً وحرّكها", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            ObjectType.BOX,
                            ObjectType.CYLINDER,
                            ObjectType.SPHERE,
                            ObjectType.CAPSULE,
                            ObjectType.CONE,
                            ObjectType.TORUS,
                            ObjectType.ARCH
                        ).forEach { primitive ->
                            OutlinedButton(
                                onClick = { onAddPrimitive(primitive) },
                                modifier = Modifier.testTag("factory_add_${primitive.wireName}")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(primitive.labelAr)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.factoryParts.forEach { part ->
                            val isSel = part.id == state.selectedFactoryPartId
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSel) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(1.dp, if (isSel) CyanGizmo else MaterialTheme.colorScheme.outline),
                                modifier = Modifier.clickable { onSelectPart(part.id) }
                            ) {
                                Text(
                                    "${part.name} (${part.primitive.labelAr})",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }

                    if (selectedPart != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("تعديل: ${selectedPart.name}", style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = onDeletePart) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف القطعة", tint = CrimsonBright)
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FACTORY_COLORS.forEach { hex ->
                                val c = Color(android.graphics.Color.parseColor(hex))
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .padding(6.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(
                                            if (selectedPart.color.equals(hex, true)) 2.dp else 1.dp,
                                            if (selectedPart.color.equals(hex, true)) Color.White else MaterialTheme.colorScheme.outline,
                                            CircleShape
                                        )
                                        .clickable { onUpdatePart { it.copy(color = hex) } }
                                )
                            }
                        }

                        Text("خامة PBR للقطعة:", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MaterialPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = selectedPart.materialPreset == preset,
                                    onClick = {
                                        onUpdatePart {
                                            it.copy(
                                                materialPreset = preset,
                                                roughness = preset.defaultRoughness,
                                                metalness = preset.defaultMetalness,
                                                opacity = preset.defaultOpacity
                                            )
                                        }
                                    },
                                    label = { Text(preset.labelAr) }
                                )
                            }
                        }

                        Text(
                            "خشونة: ${String.format(Locale.US, "%.2f", selectedPart.roughness)} • معدنية: ${String.format(Locale.US, "%.2f", selectedPart.metalness)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Slider(
                                value = selectedPart.roughness.toFloat(),
                                onValueChange = { v -> onUpdatePart { it.copy(roughness = v.toDouble()) } },
                                valueRange = 0.05f..1.0f,
                                modifier = Modifier.weight(1f)
                            )
                            Slider(
                                value = selectedPart.metalness.toFloat(),
                                onValueChange = { v -> onUpdatePart { it.copy(metalness = v.toDouble()) } },
                                valueRange = 0.0f..1.0f,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text("حركة القطعة (Animation):", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "NONE" to "بدون",
                                "WALK_SWING" to "مشي",
                                "IDLE_BOB" to "طفو",
                                "SPIN" to "دوران",
                                "BREATHE" to "تنفس"
                            ).forEach { (aKey, aLabel) ->
                                FilterChip(
                                    selected = selectedPart.animType == aKey,
                                    onClick = { onUpdatePart { it.copy(animType = aKey) } },
                                    label = { Text(aLabel) }
                                )
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showPartPainter = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("factory_paint_part_btn")
                            ) {
                                Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(18.dp), tint = PhosphorGreen)
                                Spacer(Modifier.width(6.dp))
                                Text(if (selectedPart.textureDataUrl.isNotBlank()) "تعديل الرسم" else "الرسم على القطعة")
                            }
                            if (selectedPart.textureDataUrl.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { onUpdatePart { it.copy(textureDataUrl = "") } },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("مسح")
                                }
                            }
                        }
                    }

                    // Save & Export GLB Actions
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveToLibraryAndScene(true) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_factory_to_scene_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("حفظ وإدراج بالمشهد")
                        }
                        OutlinedButton(
                            onClick = onTriggerGlbExport,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_glb_btn")
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تصدير GLB")
                        }
                    }
                }
            }
        }

        // Engine Asset Library
        item {
            Text("مكتبة المحرك (${state.assetLibrary.size})", style = MaterialTheme.typography.titleMedium)
        }
        if (state.assetLibrary.isEmpty()) {
            item {
                Text(
                    "لا توجد أصول محفوظة بعد — احفظ نموذجاً من الاستوديو أو استورد مجسمات GLB وأصواتاً من باحث الأصول.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(state.assetLibrary) { asset ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(asset.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                            Text(asset.kind.labelAr, style = MaterialTheme.typography.labelMedium, color = PhosphorGreen)
                        }
                        Button(onClick = { onInsertAssetToScene(asset) }) {
                            Text("إدراج بالمشهد")
                        }
                    }
                }
            }
        }
    }
}
