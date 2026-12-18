package com.example.ui.panels

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewInAr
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.AssetSearchItem
import com.example.model.MenuConfig
import com.example.ui.theme.AmberLock
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CyanGizmo
import com.example.ui.theme.PhosphorGreen
import com.example.viewmodel.AiTaskState
import com.example.viewmodel.MicroEngineUiState

private val MENU_ACCENT_SWATCHES = listOf("#E53935", "#FFB300", "#00E676", "#29B6F6", "#8E24AA", "#262B38", "#F3EFEA")

@Composable
fun MenuEditorPanel(
    state: MicroEngineUiState,
    onSelectMenuTab: (String) -> Unit,
    onTogglePreview: (Boolean) -> Unit,
    onUpdateMenu: ((MenuConfig) -> MenuConfig) -> Unit,
    onAddButton: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeMenu = when (state.activeMenuTab) {
        "pauseMenu" -> state.project.menus.pauseMenu
        "settingsMenu" -> state.project.menus.settingsMenu
        else -> state.project.menus.mainMenu
    }
    var newBtnLabel by remember { mutableStateOf("") }
    var newBtnAction by remember { mutableStateOf("START_GAME") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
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
                        Text("محرر القوائم المرئي (RTL)", style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Visibility, contentDescription = null, tint = PhosphorGreen, modifier = Modifier.size(18.dp))
                            Text("معاينة فوق اللعبة", style = MaterialTheme.typography.labelMedium)
                            Switch(
                                checked = state.previewMenuOnViewport,
                                onCheckedChange = onTogglePreview,
                                modifier = Modifier.testTag("menu_preview_switch")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "mainMenu" to "الرئيسية",
                            "pauseMenu" to "الإيقاف",
                            "settingsMenu" to "الإعدادات"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = state.activeMenuTab == key,
                                onClick = { onSelectMenuTab(key) },
                                label = { Text(label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = activeMenu.title,
                        onValueChange = { v -> onUpdateMenu { it.copy(title = v) } },
                        label = { Text("عنوان القائمة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = activeMenu.subtitle,
                        onValueChange = { v -> onUpdateMenu { it.copy(subtitle = v) } },
                        label = { Text("الوصف الفرعي") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("لون الإطار والتمييز", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MENU_ACCENT_SWATCHES.forEach { hex ->
                            val parsed = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(CrimsonPrimary)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .padding(6.dp)
                                    .clip(CircleShape)
                                    .background(parsed)
                                    .border(
                                        if (activeMenu.accentColor.equals(hex, true)) 2.dp else 1.dp,
                                        if (activeMenu.accentColor.equals(hex, true)) Color.White else MaterialTheme.colorScheme.outline,
                                        CircleShape
                                    )
                                    .clickable { onUpdateMenu { it.copy(accentColor = hex) } }
                            )
                        }
                    }
                }
            }
        }

        item {
            Text("أزرار القائمة (${activeMenu.buttons.size})", style = MaterialTheme.typography.titleMedium)
        }

        items(activeMenu.buttons) { btn ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = btn.label,
                            onValueChange = { newLbl ->
                                onUpdateMenu { cfg ->
                                    cfg.copy(buttons = cfg.buttons.map { if (it.id == btn.id) it.copy(label = newLbl) else it })
                                }
                            },
                            label = { Text("نص الزر") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                onUpdateMenu { cfg ->
                                    cfg.copy(buttons = cfg.buttons.filterNot { it.id == btn.id })
                                }
                            }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف الزر", tint = CrimsonBright)
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "START_GAME" to "بدء اللعب",
                            "RESUME_GAME" to "استئناف",
                            "OPEN_SETTINGS" to "الإعدادات",
                            "BACK_MAIN" to "رجوع للرئيسية",
                            "TOGGLE_PS1" to "تبديل PS1",
                            "TOGGLE_FLASHLIGHT" to "تبديل الكشاف"
                        ).forEach { (actionKey, actionAr) ->
                            FilterChip(
                                selected = btn.action == actionKey,
                                onClick = {
                                    onUpdateMenu { cfg ->
                                        cfg.copy(buttons = cfg.buttons.map { if (it.id == btn.id) it.copy(action = actionKey) else it })
                                    }
                                },
                                label = { Text(actionAr) }
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, CyanGizmo.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إضافة زر جديد للقائمة", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(
                        value = newBtnLabel,
                        onValueChange = { newBtnLabel = it },
                        label = { Text("عنوان الزر") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (newBtnLabel.isNotBlank()) {
                                onAddButton(newBtnLabel, newBtnAction)
                                newBtnLabel = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("إضافة الزر")
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AssetSearchPanel(
    state: MicroEngineUiState,
    onQueryChange: (String) -> Unit,
    onFilterChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onDownloadImport: (AssetSearchItem) -> Unit,
    onOpenInAppBrowser: (String?) -> Unit,
    onPickLocalAsset: () -> Unit,
    onDismissCorsFallback: () -> Unit,
    modifier: Modifier = Modifier
) {
    var playingAudioUrl by remember { mutableStateOf<String?>(null) }
    val mediaPlayer = remember { MediaPlayer() }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { mediaPlayer.release() }
        }
    }

    fun toggleAudioPreview(url: String) {
        if (playingAudioUrl == url) {
            runCatching { mediaPlayer.stop() }
            playingAudioUrl = null
        } else {
            runCatching {
                mediaPlayer.reset()
                mediaPlayer.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                mediaPlayer.setDataSource(url)
                mediaPlayer.setOnPreparedListener { it.start() }
                mediaPlayer.setOnCompletionListener { playingAudioUrl = null }
                mediaPlayer.prepareAsync()
                playingAudioUrl = url
            }
        }
    }

    if (state.inAppBrowserUrl != null) {
        Dialog(
            onDismissRequest = { onOpenInAppBrowser(null) },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("معاينة وتنزيل داخل المحرك", style = MaterialTheme.typography.titleMedium)
                        Row {
                            OutlinedButton(onClick = {
                                onOpenInAppBrowser(null)
                                onPickLocalAsset()
                            }) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("استيراد الملف")
                            }
                            IconButton(onClick = { onOpenInAppBrowser(null) }) {
                                Icon(Icons.Default.Close, contentDescription = "إغلاق")
                            }
                        }
                    }
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                webViewClient = WebViewClient()
                                setDownloadListener { downloadUrl, _, contentDisposition, mimeType, _ ->
                                    val fileName = android.webkit.URLUtil.guessFileName(
                                        downloadUrl,
                                        contentDisposition,
                                        mimeType
                                    )
                                    val isAudio = mimeType?.contains("audio", true) == true ||
                                        fileName.endsWith(".mp3", true) ||
                                        fileName.endsWith(".wav", true) ||
                                        fileName.endsWith(".ogg", true)
                                    onOpenInAppBrowser(null)
                                    onDownloadImport(
                                        AssetSearchItem(
                                            title = fileName,
                                            kind = if (isAudio) "AUDIO" else "GLB",
                                            description = "تنزيل تلقائي من المتصفح الداخلي",
                                            url = downloadUrl,
                                            license = "Web"
                                        )
                                    )
                                }
                                loadUrl(state.inAppBrowserUrl)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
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
                        Text("باحث الأصول الذكي (Google + استخراج الروابط)", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(
                            onClick = onPickLocalAsset,
                            modifier = Modifier.testTag("import_local_asset_btn")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("رفع GLB/صوت")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("ALL" to "الكل", "GLB" to "مجسمات GLB", "AUDIO" to "أصوات ومؤثرات").forEach { (key, label) ->
                            FilterChip(
                                selected = state.assetSearchFilter == key,
                                onClick = { onFilterChange(key) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "low poly 3d character glb poly pizza",
                            "sci fi vehicle building glb itch.io",
                            "adventure jump footsteps wav freesound",
                            "fantasy sword tree gltf opengameart",
                            "horror ambient drone ogg cc0"
                        ).forEach { suggestion ->
                            FilterChip(
                                selected = state.assetSearchQuery == suggestion,
                                onClick = {
                                    onQueryChange(suggestion)
                                    onSearch(suggestion)
                                },
                                label = { Text(suggestion, maxLines = 1) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.assetSearchQuery,
                        onValueChange = onQueryChange,
                        label = { Text("ابحث عن مجسمات GLB/glTF أو أصوات ألعاب من الويب") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("asset_search_input")
                    )

                    Button(
                        onClick = { onSearch(state.assetSearchQuery) },
                        enabled = state.assetSearchQuery.isNotBlank() && state.assetSearchState !is AiTaskState.Loading,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("asset_search_btn")
                    ) {
                        if (state.assetSearchState is AiTaskState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text(state.assetSearchState.label)
                        } else {
                            Icon(Icons.Default.Search, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("بحث Google المدمج")
                        }
                    }

                    if (state.assetSearchState is AiTaskState.Error) {
                        Text(state.assetSearchState.message, color = CrimsonBright, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // CORS Fallback Banner when direct fetch hits HTML or CORS
        val corsItem = state.corsFallbackItem
        if (corsItem != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    border = BorderStroke(1.dp, AmberLock)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "معالجة قيود CORS / صفحة تنزيل لـ «${corsItem.title}»",
                            style = MaterialTheme.typography.titleMedium,
                            color = AmberLock
                        )
                        Text(
                            "المصدر يتطلب التنزيل من صفحة الويب أو محمي بـ CORS. يمكنك فتح الصفحة داخل المحرك لتنزيل الملف ثم رفعه مباشرة للمكتبة:",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onOpenInAppBrowser(corsItem.url) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("معاينة وتنزيل")
                            }
                            OutlinedButton(
                                onClick = onPickLocalAsset,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("رفع الملف مباشرة")
                            }
                            IconButton(onClick = onDismissCorsFallback) {
                                Icon(Icons.Default.Close, contentDescription = "إغلاق")
                            }
                        }
                    }
                }
            }
        }

        val results = state.searchResults
        if (results != null) {
            if (!results.searchSuggestionsHtml.isNullOrBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                    loadDataWithBaseURL(
                                        "https://www.google.com",
                                        results.searchSuggestionsHtml,
                                        "text/html",
                                        "UTF-8",
                                        null
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                        )
                    }
                }
            }

            if (results.summaryText.isNotBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, PhosphorGreen.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("ملخص نتائج Google", style = MaterialTheme.typography.labelLarge, color = PhosphorGreen)
                            Text(results.summaryText, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            items(results.items) { item ->
                val isAudio = item.kind.equals("AUDIO", true)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isAudio) Icons.Default.AudioFile else Icons.Default.ViewInAr,
                                contentDescription = item.kind,
                                tint = if (isAudio) PhosphorGreen else CyanGizmo
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${item.kind} • ${item.license}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (item.description.isNotBlank()) {
                            Text(item.description, style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isAudio) {
                                OutlinedButton(
                                    onClick = { toggleAudioPreview(item.url) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        if (playingAudioUrl == item.url) Icons.Default.Stop else Icons.Default.PlayArrow,
                                        contentDescription = "معاينة صوت",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (playingAudioUrl == item.url) "إيقاف" else "تشغيل")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onOpenInAppBrowser(item.url) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Language, contentDescription = "معاينة", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("معاينة داخلية")
                                }
                            }
                            Button(
                                onClick = { onDownloadImport(item) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = "استيراد", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تنزيل للمكتبة")
                            }
                        }
                    }
                }
            }

            if (results.groundingSources.isNotEmpty()) {
                item {
                    Text("مصادر Google الموثقة", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        results.groundingSources.forEach { src ->
                            FilterChip(
                                selected = false,
                                onClick = { onOpenInAppBrowser(src.uri) },
                                label = { Text(src.title, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }
    }
}
