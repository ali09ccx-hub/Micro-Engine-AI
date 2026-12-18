package com.example.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.PhosphorGreen
import java.io.ByteArrayOutputStream
import kotlin.random.Random

private val PAINTER_PALETTE = listOf(
    "#B71C1C", // Blood Red
    "#5D4037", // Dried Rust
    "#111318", // Void Black
    "#EFEBE9", // Bone White
    "#00E676", // Toxic Green
    "#29B6F6", // Eerie Cyan
    "#FFB300", // Amber
    "#4A5568"  // Concrete Gray
)

private data class PaintStroke(
    val points: List<Offset>,
    val colorHex: String,
    val radiusFraction: Float
)

@Composable
fun TexturePainterDialog(
    targetName: String,
    baseColorHex: String,
    initialTextureDataUrl: String,
    onDismiss: () -> Unit,
    onSaveTexture: (String) -> Unit
) {
    val parsedBase = remember(baseColorHex) {
        runCatching { android.graphics.Color.parseColor(baseColorHex) }
            .getOrDefault(android.graphics.Color.parseColor("#5C6470"))
    }

    val initialBitmap = remember(initialTextureDataUrl, parsedBase) {
        decodeDataUrlToBitmap(initialTextureDataUrl) ?: createSolidBitmap(256, 256, parsedBase)
    }

    val strokes = remember { mutableStateListOf<PaintStroke>() }
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var selectedColorHex by remember { mutableStateOf("#B71C1C") }
    var brushSizePx by remember { mutableFloatStateOf(16f) }
    var fillColorInt by remember { mutableIntStateOf(parsedBase) }
    var canvasRevision by remember { mutableIntStateOf(0) }
    var baseBitmap by remember { mutableStateOf(initialBitmap) }

    val previewBitmap = remember(baseBitmap, strokes.size, activePoints.size, canvasRevision, fillColorInt) {
        renderStrokesToBitmap(baseBitmap, strokes, activePoints, selectedColorHex, brushSizePx)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Brush, contentDescription = null, tint = PhosphorGreen)
                        Column {
                            Text("الرسم والتلوين على المجسم", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(targetName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row {
                        IconButton(
                            onClick = {
                                if (strokes.isNotEmpty()) {
                                    strokes.removeAt(strokes.lastIndex)
                                    canvasRevision++
                                }
                            },
                            enabled = strokes.isNotEmpty()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "تراجع عن الضربة")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق")
                        }
                    }
                }

                // Drawing Canvas (normalized 0..1 coordinates)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(2.dp, CrimsonPrimary, RoundedCornerShape(12.dp))
                        .background(Color(fillColorInt))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("texture_painter_canvas")
                            .pointerInput(selectedColorHex, brushSizePx) {
                                detectTapGestures { offset ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val norm = Offset(
                                        (offset.x / w).coerceIn(0f, 1f),
                                        (offset.y / h).coerceIn(0f, 1f)
                                    )
                                    strokes.add(PaintStroke(listOf(norm, norm), selectedColorHex, brushSizePx / 256f))
                                    canvasRevision++
                                }
                            }
                            .pointerInput(selectedColorHex, brushSizePx) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        activePoints = listOf(
                                            Offset((start.x / w).coerceIn(0f, 1f), (start.y / h).coerceIn(0f, 1f))
                                        )
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        val pt = Offset(
                                            (change.position.x / w).coerceIn(0f, 1f),
                                            (change.position.y / h).coerceIn(0f, 1f)
                                        )
                                        activePoints = activePoints + pt
                                    },
                                    onDragEnd = {
                                        if (activePoints.isNotEmpty()) {
                                            strokes.add(PaintStroke(activePoints, selectedColorHex, brushSizePx / 256f))
                                            activePoints = emptyList()
                                            canvasRevision++
                                        }
                                    },
                                    onDragCancel = { activePoints = emptyList() }
                                )
                            }
                    ) {
                        val img = previewBitmap.asImageBitmap()
                        drawImage(
                            image = img,
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.toInt(), size.height.toInt())
                        )
                        // Live stroke feedback
                        if (activePoints.isNotEmpty()) {
                            val liveColor = Color(android.graphics.Color.parseColor(selectedColorHex))
                            val strokeW = (brushSizePx / 256f) * size.width
                            if (activePoints.size == 1) {
                                drawCircle(
                                    color = liveColor,
                                    radius = strokeW / 2f,
                                    center = Offset(activePoints[0].x * size.width, activePoints[0].y * size.height)
                                )
                            } else {
                                val path = Path().apply {
                                    moveTo(activePoints[0].x * size.width, activePoints[0].y * size.height)
                                    for (i in 1 until activePoints.size) {
                                        lineTo(activePoints[i].x * size.width, activePoints[i].y * size.height)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = liveColor,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                    }
                }

                // Brush Palette
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PAINTER_PALETTE.forEach { hex ->
                        val c = Color(android.graphics.Color.parseColor(hex))
                        val isSel = selectedColorHex.equals(hex, true)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    if (isSel) 3.dp else 1.dp,
                                    if (isSel) Color.White else MaterialTheme.colorScheme.outline,
                                    CircleShape
                                )
                                .clickable { selectedColorHex = hex }
                        )
                    }
                }

                // Brush size slider
                Column {
                    Text("حجم الفرشاة: ${brushSizePx.toInt()}px", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = brushSizePx,
                        onValueChange = { brushSizePx = it },
                        valueRange = 4f..36f
                    )
                }

                // Quick actions: Blood splatter / Fill / Reset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val splatter = List(7) {
                                val cx = Random.nextFloat()
                                val cy = Random.nextFloat()
                                listOf(
                                    Offset(cx, cy),
                                    Offset((cx + 0.02f).coerceAtMost(1f), (cy + 0.14f).coerceAtMost(1f))
                                )
                            }
                            splatter.forEach { pts ->
                                strokes.add(PaintStroke(pts, selectedColorHex, (brushSizePx * 0.8f) / 256f))
                            }
                            canvasRevision++
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.WaterDrop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("بقع ورذاذ")
                    }

                    OutlinedButton(
                        onClick = {
                            val newFill = android.graphics.Color.parseColor(selectedColorHex)
                            fillColorInt = newFill
                            baseBitmap = createSolidBitmap(256, 256, newFill)
                            strokes.clear()
                            canvasRevision++
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.FormatColorFill, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ملء باللون")
                    }

                    OutlinedButton(
                        onClick = {
                            fillColorInt = parsedBase
                            baseBitmap = createSolidBitmap(256, 256, parsedBase)
                            strokes.clear()
                            canvasRevision++
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إعادة ضبط")
                    }
                }

                // Save / Cancel
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onSaveTexture("")
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                    ) {
                        Text("إزالة الرسم")
                    }
                    Button(
                        onClick = {
                            val finalBmp = renderStrokesToBitmap(baseBitmap, strokes, emptyList(), selectedColorHex, brushSizePx)
                            val baos = ByteArrayOutputStream()
                            finalBmp.compress(Bitmap.CompressFormat.PNG, 95, baos)
                            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                            onSaveTexture("data:image/png;base64,$b64")
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PhosphorGreen, contentColor = Color.Black),
                        modifier = Modifier
                            .weight(1.1f)
                            .height(48.dp)
                            .testTag("save_painted_texture_btn")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تطبيق على المجسم", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun createSolidBitmap(width: Int, height: Int, colorInt: Int): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    bmp.eraseColor(colorInt)
    return bmp
}

private fun decodeDataUrlToBitmap(dataUrl: String): Bitmap? {
    if (!dataUrl.startsWith("data:image/")) return null
    val b64Part = dataUrl.substringAfter("base64,", "")
    if (b64Part.isBlank()) return null
    return runCatching {
        val bytes = Base64.decode(b64Part, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.copy(Bitmap.Config.ARGB_8888, true)
    }.getOrNull()
}

private fun renderStrokesToBitmap(
    base: Bitmap,
    strokes: List<PaintStroke>,
    activePoints: List<Offset>,
    activeColorHex: String,
    activeBrushPx: Float
): Bitmap {
    val bmp = base.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = android.graphics.Canvas(bmp)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
        style = android.graphics.Paint.Style.STROKE
    }

    fun drawStroke(pts: List<Offset>, colorHex: String, widthPx: Float) {
        if (pts.isEmpty()) return
        paint.color = runCatching { android.graphics.Color.parseColor(colorHex) }.getOrDefault(android.graphics.Color.RED)
        paint.strokeWidth = widthPx
        if (pts.size == 1 || (pts.size == 2 && pts[0] == pts[1])) {
            paint.style = android.graphics.Paint.Style.FILL
            canvas.drawCircle(pts[0].x * bmp.width, pts[0].y * bmp.height, widthPx / 2f, paint)
            paint.style = android.graphics.Paint.Style.STROKE
        } else {
            val path = android.graphics.Path()
            path.moveTo(pts[0].x * bmp.width, pts[0].y * bmp.height)
            for (i in 1 until pts.size) {
                path.lineTo(pts[i].x * bmp.width, pts[i].y * bmp.height)
            }
            canvas.drawPath(path, paint)
        }
    }

    strokes.forEach { st ->
        drawStroke(st.points, st.colorHex, st.radiusFraction * bmp.width)
    }
    if (activePoints.isNotEmpty()) {
        drawStroke(activePoints, activeColorHex, activeBrushPx)
    }
    return bmp
}
