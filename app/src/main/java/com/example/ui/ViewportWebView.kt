package com.example.ui

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.EngineMode
import com.example.model.EngineTab
import com.example.model.GizmoMode
import com.example.model.HorrorProject
import com.example.model.ModelPart
import com.example.model.PerfDiagnostics
import org.json.JSONArray
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EngineViewportWebView(
    project: HorrorProject,
    activeTab: EngineTab,
    engineMode: EngineMode,
    gizmoMode: GizmoMode,
    selectedObjectId: String?,
    factoryParts: List<ModelPart>,
    selectedFactoryPartId: String?,
    activeMenuTab: String,
    previewMenuOnViewport: Boolean,
    exportGlbTrigger: Int,
    captureSnapshotTrigger: Int = 0,
    onObjectSelected: (String) -> Unit,
    onObjectTransformed: (String, String, String, String) -> Unit,
    onFactoryPartSelected: (String) -> Unit,
    onFactoryPartTransformed: (String, String, String, String) -> Unit,
    onGlbExported: (String) -> Unit,
    onPerfStats: (PerfDiagnostics) -> Unit = {},
    onSnapshotCaptured: (String) -> Unit = {},
    onModeChangedFromJs: (EngineMode) -> Unit,
    onEngineError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isEngineReady by remember { mutableStateOf(false) }

    val webView = remember {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.parseColor("#0C1220"))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            webChromeClient = WebChromeClient()
            webViewClient = WebViewClient()

            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun onEngineReady() {
                        post { isEngineReady = true }
                    }

                    @JavascriptInterface
                    fun onObjectSelected(id: String) {
                        post { onObjectSelected(id) }
                    }

                    @JavascriptInterface
                    fun onObjectTransformed(id: String, pos: String, rot: String, scale: String) {
                        post { onObjectTransformed(id, pos, rot, scale) }
                    }

                    @JavascriptInterface
                    fun onFactoryPartSelected(partId: String) {
                        post { onFactoryPartSelected(partId) }
                    }

                    @JavascriptInterface
                    fun onFactoryPartTransformed(partId: String, pos: String, rot: String, scale: String) {
                        post { onFactoryPartTransformed(partId, pos, rot, scale) }
                    }

                    @JavascriptInterface
                    fun onGlbExported(base64: String) {
                        post { onGlbExported(base64) }
                    }

                    @JavascriptInterface
                    fun onPerfStats(jsonStr: String) {
                        post {
                            try {
                                onPerfStats(PerfDiagnostics.fromJson(JSONObject(jsonStr)))
                            } catch (_: Exception) {
                            }
                        }
                    }

                    @JavascriptInterface
                    fun onViewportSnapshot(dataUrl: String) {
                        post { onSnapshotCaptured(dataUrl) }
                    }

                    @JavascriptInterface
                    fun onModeChanged(mode: String) {
                        post {
                            onModeChangedFromJs(if (mode == "play") EngineMode.PLAY else EngineMode.EDIT)
                        }
                    }

                    @JavascriptInterface
                    fun onEngineError(msg: String) {
                        post { onEngineError(msg) }
                    }
                },
                "AndroidBridge"
            )
            loadUrl("file:///android_asset/engine.html")
        }
    }

    DisposableEffect(Unit) {
        webViewRef = webView
        onDispose {
            webView.destroy()
        }
    }

    LaunchedEffect(isEngineReady, project) {
        if (isEngineReady) {
            val quoted = JSONObject.quote(project.toJson().toString())
            webViewRef?.evaluateJavascript("window.microEngine && window.microEngine.loadProject($quoted);", null)
        }
    }

    LaunchedEffect(isEngineReady, activeTab, engineMode) {
        if (isEngineReady) {
            val jsMode = when {
                activeTab == EngineTab.MODEL_FACTORY -> "factory"
                engineMode == EngineMode.PLAY -> "play"
                else -> "edit"
            }
            webViewRef?.evaluateJavascript("window.microEngine && window.microEngine.setViewportMode('$jsMode');", null)
        }
    }

    LaunchedEffect(isEngineReady, gizmoMode) {
        if (isEngineReady) {
            webViewRef?.evaluateJavascript("window.microEngine && window.microEngine.setGizmoMode('${gizmoMode.jsName}');", null)
        }
    }

    LaunchedEffect(isEngineReady, selectedObjectId) {
        if (isEngineReady) {
            val arg = if (selectedObjectId != null) JSONObject.quote(selectedObjectId) else "null"
            webViewRef?.evaluateJavascript("window.microEngine && window.microEngine.selectObject($arg);", null)
        }
    }

    LaunchedEffect(isEngineReady, factoryParts, selectedFactoryPartId) {
        if (isEngineReady) {
            val arrStr = JSONArray().apply { factoryParts.forEach { put(it.toJson()) } }.toString()
            val quotedArr = JSONObject.quote(arrStr)
            val selArg = if (selectedFactoryPartId != null) JSONObject.quote(selectedFactoryPartId) else "null"
            webViewRef?.evaluateJavascript("window.microEngine && window.microEngine.setFactoryParts($quotedArr, $selArg);", null)
        }
    }

    LaunchedEffect(isEngineReady, activeTab, previewMenuOnViewport, activeMenuTab) {
        if (isEngineReady) {
            val previewKey = if (activeTab == EngineTab.MENU_EDITOR && previewMenuOnViewport) {
                JSONObject.quote(activeMenuTab)
            } else {
                "null"
            }
            webViewRef?.evaluateJavascript("window.microEngine && window.microEngine.previewMenu($previewKey);", null)
        }
    }

    LaunchedEffect(isEngineReady, exportGlbTrigger) {
        if (isEngineReady && exportGlbTrigger > 0) {
            webViewRef?.evaluateJavascript("window.microEngine && window.microEngine.exportFactoryGlb();", null)
        }
    }

    LaunchedEffect(isEngineReady, captureSnapshotTrigger) {
        if (isEngineReady && captureSnapshotTrigger > 0) {
            webViewRef?.evaluateJavascript("window.microEngine && window.microEngine.captureViewportSnapshot();", null)
        }
    }

    AndroidView(
        factory = { webView },
        modifier = modifier
    )
}
