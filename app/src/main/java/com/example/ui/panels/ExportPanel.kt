package com.example.ui.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Html
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.export.ApkExportBuilder
import com.example.export.ProjectExporter
import com.example.model.ExportOrientation
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CyanGizmo
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PhosphorGreen
import com.example.viewmodel.MicroEngineUiState

private enum class ExportTarget(val labelAr: String) {
    ANDROID_APK("أندرويد APK"),
    HTML5_WEB("مشروع ويب / HTML"),
    OTHER_PLATFORMS("سطح المكتب و iOS")
}

@Composable
fun ExportPanel(
    state: MicroEngineUiState,
    onApkNameChange: (String) -> Unit,
    onApkPackageSuffixChange: (String) -> Unit,
    onApkPresetIconSelected: (String) -> Unit,
    onOrientationChange: (ExportOrientation) -> Unit = {},
    onPickApkIconClick: () -> Unit,
    onExportApkDownloadClick: () -> Unit,
    onShareApkClick: () -> Unit,
    onExportHtmlClick: () -> Unit,
    onExportZipClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTarget by remember { mutableStateOf(ExportTarget.ANDROID_APK) }
    var selectedPreviewFile by remember { mutableStateOf("structure") }

    val effectiveAppName = state.apkAppName.ifBlank { state.project.projectName }.take(30)
    val effectivePackage = remember(state.apkPackageSuffix, effectiveAppName) {
        ApkExportBuilder.sanitizePackageName(state.apkPackageSuffix.ifBlank { effectiveAppName })
    }

    val iconPreviewBitmap = remember(
        state.apkCustomIconBitmap,
        state.apkPresetIconStyle,
        effectiveAppName
    ) {
        state.apkCustomIconBitmap ?: ApkExportBuilder.generatePresetIconBitmap(
            appName = effectiveAppName,
            style = state.apkPresetIconStyle,
            context = context
        )
    }

    val previewContent = remember(selectedPreviewFile, state.project, effectiveAppName, effectivePackage) {
        when (selectedPreviewFile) {
            "structure" -> """www/
├── index.html
├── runtime/
│   ├── engine-runtime.js
│   ├── performance.js
│   ├── graphics.js
│   └── audio.js
├── vendor/ (three.min.js + Orbit/Transform/GLTF)
├── config/
│   ├── game-config.json
│   └── orientation.txt (${state.project.exportOrientation.wireName})
└── assets/ (extracted .glb & media)"""
            "project.json" -> state.project.toJson().toString(2).take(1600)
            "capacitor.config.json" -> """{
  "appId": "$effectivePackage",
  "appName": "$effectiveAppName",
  "webDir": "www",
  "orientation": "${state.project.exportOrientation.wireName}"
}"""
            "tauri.conf.json" -> """{
  "productName": "$effectiveAppName",
  "version": "2.0.0",
  "build": { "frontendDist": "../www" }
}"""
            else -> ProjectExporter.buildStandaloneHtml(state.project).take(1200)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Orientation Selector (Landscape / Portrait / Both) + Platform Picker
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, CyanGizmo.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.ScreenRotation, contentDescription = null, tint = CyanGizmo, modifier = Modifier.size(18.dp))
                        Text("اتجاه شاشة اللعبة المُصدّرة", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportOrientation.entries.forEach { orient ->
                            FilterChip(
                                selected = state.project.exportOrientation == orient,
                                onClick = { onOrientationChange(orient) },
                                label = { Text(orient.labelAr) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_orient_${orient.wireName.lowercase()}")
                            )
                        }
                    }

                    Text("اختر منصة التصدير مباشرة", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportTarget.entries.forEach { target ->
                            FilterChip(
                                selected = selectedTarget == target,
                                onClick = { selectedTarget = target },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (target) {
                                            ExportTarget.ANDROID_APK -> Icons.Default.Android
                                            ExportTarget.HTML5_WEB -> Icons.Default.Html
                                            ExportTarget.OTHER_PLATFORMS -> Icons.Default.Computer
                                        },
                                        contentDescription = target.labelAr,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                label = { Text(target.labelAr) },
                                modifier = Modifier.testTag("export_tab_${target.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        when (selectedTarget) {
            ExportTarget.ANDROID_APK -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, PhosphorGreen.copy(alpha = 0.65f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Image(
                                    bitmap = iconPreviewBitmap.asImageBitmap(),
                                    contentDescription = "أيقونة اللعبة",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .border(2.dp, CrimsonPrimary, RoundedCornerShape(16.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        effectiveAppName.ifBlank { "لعبة 3D" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        effectivePackage,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = PhosphorGreen
                                    )
                                    Text(
                                        "APK منظم وموقّع (يعمل دون إنترنت • ${state.project.exportOrientation.labelAr})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = state.apkAppName,
                                onValueChange = onApkNameChange,
                                label = { Text("اسم اللعبة على شاشة الهاتف") },
                                placeholder = { Text(state.project.projectName) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apk_app_name_input")
                            )

                            OutlinedTextField(
                                value = state.apkPackageSuffix,
                                onValueChange = onApkPackageSuffixChange,
                                label = { Text("المعرّف بالإنجليزية (Package ID)") },
                                placeholder = { Text("game") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apk_package_input")
                            )

                            Text("أيقونة اللعبة (اختر صورة أو نمطاً جاهزاً):", style = MaterialTheme.typography.labelLarge)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = onPickApkIconClick,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("pick_apk_icon_btn")
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("اختيار صورة")
                                }
                                listOf(
                                    "PHOSPHOR_EYE" to "عين فوسفورية",
                                    "FLASHLIGHT" to "شعاع ذهبي",
                                    "CRIMSON_SKULL" to "أيقونة المحرك"
                                ).forEach { (styleKey, label) ->
                                    FilterChip(
                                        selected = state.apkCustomIconBitmap == null && state.apkPresetIconStyle == styleKey,
                                        onClick = { onApkPresetIconSelected(styleKey) },
                                        label = { Text(label) }
                                    )
                                }
                            }

                            Button(
                                onClick = onExportApkDownloadClick,
                                enabled = !state.isBuildingApk,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("export_real_apk_btn")
                            ) {
                                if (state.isBuildingApk) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                                    Spacer(Modifier.width(8.dp))
                                    Text("جاري بناء وتوقيع ملف APK...")
                                } else {
                                    Icon(Icons.Default.Download, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("تصدير وتحميل ملف APK الآن", fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedButton(
                                onClick = onShareApkClick,
                                enabled = !state.isBuildingApk,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("share_real_apk_btn")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("مشاركة / إرسال APK للتثبيت")
                            }

                            if (state.lastBuiltApkFile != null) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PhosphorGreen, modifier = Modifier.size(16.dp))
                                    Text(
                                        "آخر ملف مبني: ${state.lastBuiltApkFile.name} (${state.lastBuiltApkFile.length() / 1024} KB)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PhosphorGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ExportTarget.HTML5_WEB -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, CyanGizmo.copy(alpha = 0.6f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("تصدير لعبة HTML5 مستقلة", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "للتصدير كمشروع منظم كامل الملفات (HTML + Runtime + Performance + Graphics + Audio + Assets) استخدم حزمة المشروع المنظمة أو صدّر ملف HTML واحد سريع.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onExportZipClick,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("export_structured_web_zip_btn")
                            ) {
                                Icon(Icons.Default.Archive, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("تصدير مشروع اللعبة المنظم الكامل (ZIP)", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onExportHtmlClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("export_html5_btn")
                            ) {
                                Icon(Icons.Default.Html, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("تصدير ملف HTML5 سريع")
                            }
                        }
                    }
                }
            }

            ExportTarget.OTHER_PLATFORMS -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("مشروع منظم للمنصات الخمس (يعمل دون إنترنت)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "يصدر مشروعاً متكاملاً يضم ملفات Runtime و Performance و Graphics و Audio و Vendor و Config جاهزاً لـ Windows EXE و Linux AppImage و macOS DMG و Android و iOS.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onExportZipClick,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("export_five_platform_zip_btn")
                            ) {
                                Icon(Icons.Default.Archive, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("تنزيل حزمة المشروع المنظمة الكاملة", fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("structure", "capacitor.config.json", "tauri.conf.json", "project.json").forEach { f ->
                                    FilterChip(
                                        selected = selectedPreviewFile == f,
                                        onClick = { selectedPreviewFile = f },
                                        label = { Text(if (f == "structure") "هيكلة الملفات" else f) }
                                    )
                                }
                            }
                            Text(
                                previewContent,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = PhosphorGreen
                            )
                        }
                    }
                }
            }
        }
    }
}
