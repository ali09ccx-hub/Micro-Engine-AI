package com.example.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import com.android.apksig.ApkSigner
import com.example.model.ExportOrientation
import com.example.model.HorrorProject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ApkBuildConfig(
    val appName: String,
    val packageName: String,
    val iconBitmap: Bitmap? = null,
    val presetIconStyle: String = "CRIMSON_SKULL", // CRIMSON_SKULL | FLASHLIGHT | PHOSPHOR_EYE
    val orientation: ExportOrientation = ExportOrientation.LANDSCAPE
)

object ApkExportBuilder {

    private const val SHELL_APK_ASSET = "micro_player_shell.apk"
    private const val SIGNER_P12_ASSET = "micro_export_signer.p12"
    private const val SIGNER_PASS = "microengine"
    private const val SIGNER_ALIAS = "gamekey"

    private const val PLACEHOLDER_LABEL = "MICRO_ENGINE_APP_LABEL_PLACEHOLDER"
    private const val PLACEHOLDER_PACKAGE = "com.microengine.game.template"

    fun sanitizePackageName(rawSlug: String): String {
        val clean = rawSlug
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "")
            .take(18)
            .ifBlank { "game" }
        val safeSegment = if (clean.first().isDigit()) "g$clean" else clean
        return "com.microengine.game.$safeSegment"
    }

    fun buildSignedApkFile(
        context: Context,
        project: HorrorProject,
        config: ApkBuildConfig,
        outputFile: File
    ) {
        val cacheWorkDir = File(context.cacheDir, "apk_build_${System.currentTimeMillis()}").apply {
            mkdirs()
        }
        try {
            val unsignedFile = File(cacheWorkDir, "unsigned.apk")
            val iconPngByPath = buildIconVariants(context, config)
            val configuredProject = project.copy(
                projectName = config.appName.ifBlank { project.projectName },
                exportOrientation = config.orientation
            )

            // Full organized modular project + backward-compatible game.html
            val modularAssets = ProjectExporter.buildModularWebFiles(configuredProject, context)
            val standaloneHtmlBytes = ProjectExporter.buildStandaloneHtml(configuredProject)
                .toByteArray(Charsets.UTF_8)

            val apkAssetMap = LinkedHashMap<String, ByteArray>()
            modularAssets.forEach { (relPath, bytes) ->
                apkAssetMap["assets/$relPath"] = bytes
            }
            apkAssetMap["assets/game.html"] = standaloneHtmlBytes

            val safeLabel = config.appName.trim().take(30).ifBlank { "Micro Game" }
            val safePackage = config.packageName.ifBlank { sanitizePackageName(safeLabel) }

            context.assets.open(SHELL_APK_ASSET).use { shellIn ->
                repackShellApk(
                    shellInput = shellIn,
                    unsignedOut = unsignedFile,
                    appLabel = safeLabel,
                    packageName = safePackage,
                    apkAssets = apkAssetMap,
                    iconPngByPath = iconPngByPath
                )
            }

            val signerConfig = context.assets.open(SIGNER_P12_ASSET).use { p12Stream ->
                loadSignerConfig(p12Stream)
            }

            if (outputFile.exists()) outputFile.delete()
            ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(unsignedFile)
                .setOutputApk(outputFile)
                .setMinSdkVersion(24)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(true)
                .build()
                .sign()
        } finally {
            cacheWorkDir.deleteRecursively()
        }
    }

    private fun loadSignerConfig(p12Stream: InputStream): ApkSigner.SignerConfig {
        val ks = KeyStore.getInstance("PKCS12")
        ks.load(p12Stream, SIGNER_PASS.toCharArray())
        val privateKey = ks.getKey(SIGNER_ALIAS, SIGNER_PASS.toCharArray()) as PrivateKey
        val cert = ks.getCertificate(SIGNER_ALIAS) as X509Certificate
        return ApkSigner.SignerConfig.Builder("MICROENGINE", privateKey, listOf(cert)).build()
    }

    private fun repackShellApk(
        shellInput: InputStream,
        unsignedOut: File,
        appLabel: String,
        packageName: String,
        apkAssets: Map<String, ByteArray>,
        iconPngByPath: Map<String, ByteArray>
    ) {
        ZipInputStream(shellInput).use { zin ->
            ZipOutputStream(unsignedOut.outputStream().buffered()).use { zout ->
                val writtenEntries = mutableSetOf<String>()
                var entry = zin.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && !name.startsWith("META-INF/")) {
                        val rawBytes = zin.readBytes()
                        val finalBytes = when {
                            name == "AndroidManifest.xml" -> patchManifestStringPool(
                                axml = rawBytes,
                                replacements = mapOf(
                                    PLACEHOLDER_LABEL to appLabel,
                                    PLACEHOLDER_PACKAGE to packageName
                                )
                            )
                            apkAssets.containsKey(name) -> apkAssets.getValue(name)
                            iconPngByPath.containsKey(name) -> iconPngByPath.getValue(name)
                            else -> rawBytes
                        }
                        writtenEntries.add(name)
                        writeZipEntry(
                            zout = zout,
                            name = name,
                            bytes = finalBytes,
                            storeUncompressed = (name == "resources.arsc" || name.endsWith(".png"))
                        )
                    }
                    zin.closeEntry()
                    entry = zin.nextEntry
                }
                // Write all structured modular runtime, vendor, config, and asset files not already in shell
                apkAssets.forEach { (assetPath, bytes) ->
                    if (assetPath !in writtenEntries) {
                        writeZipEntry(zout, assetPath, bytes, storeUncompressed = false)
                    }
                }
            }
        }
    }

    private fun writeZipEntry(
        zout: ZipOutputStream,
        name: String,
        bytes: ByteArray,
        storeUncompressed: Boolean
    ) {
        val outEntry = ZipEntry(name)
        if (storeUncompressed) {
            outEntry.method = ZipEntry.STORED
            outEntry.size = bytes.size.toLong()
            outEntry.compressedSize = bytes.size.toLong()
            val crc = CRC32().apply { update(bytes) }
            outEntry.crc = crc.value
        } else {
            outEntry.method = ZipEntry.DEFLATED
        }
        zout.putNextEntry(outEntry)
        zout.write(bytes)
        zout.closeEntry()
    }

    internal fun patchManifestStringPool(
        axml: ByteArray,
        replacements: Map<String, String>
    ): ByteArray {
        val buf = ByteBuffer.wrap(axml).order(ByteOrder.LITTLE_ENDIAN)
        val rootType = buf.getShort(0).toInt() and 0xFFFF
        val rootHdrSize = buf.getShort(2).toInt() and 0xFFFF
        require(rootType == 0x0003) { "Invalid AXML header type: $rootType" }

        val spOffset = rootHdrSize
        val spType = buf.getShort(spOffset).toInt() and 0xFFFF
        val spHdrSize = buf.getShort(spOffset + 2).toInt() and 0xFFFF
        val spChunkSize = buf.getInt(spOffset + 4)
        require(spType == 0x0001) { "Expected StringPool chunk at $spOffset" }

        val stringCount = buf.getInt(spOffset + 8)
        val styleCount = buf.getInt(spOffset + 12)
        val flags = buf.getInt(spOffset + 16)
        val stringsStart = buf.getInt(spOffset + 20)
        val stylesStart = buf.getInt(spOffset + 24)
        val isUtf8 = (flags and 0x00000100) != 0

        val offsetsBase = spOffset + spHdrSize
        val stringsDataBase = spOffset + stringsStart
        val decodedStrings = ArrayList<String>(stringCount)

        for (i in 0 until stringCount) {
            val relOff = buf.getInt(offsetsBase + i * 4)
            var pos = stringsDataBase + relOff
            val str = if (isUtf8) {
                val b0 = axml[pos++].toInt() and 0xFF
                if ((b0 and 0x80) != 0) pos++
                val byteLen1 = axml[pos++].toInt() and 0xFF
                val byteLen = if ((byteLen1 and 0x80) != 0) {
                    val byteLen2 = axml[pos++].toInt() and 0xFF
                    ((byteLen1 and 0x7F) shl 8) or byteLen2
                } else byteLen1
                String(axml, pos, byteLen, Charsets.UTF_8)
            } else {
                val c0 = buf.getShort(pos).toInt() and 0xFFFF
                pos += 2
                val charLen = if ((c0 and 0x8000) != 0) {
                    val c1 = buf.getShort(pos).toInt() and 0xFFFF
                    pos += 2
                    ((c0 and 0x7FFF) shl 16) or c1
                } else c0
                String(axml, pos, charLen * 2, Charsets.UTF_16LE)
            }
            decodedStrings.add(replacements[str] ?: str)
        }

        val oldStringsSectionEnd = if (styleCount > 0 && stylesStart > 0) {
            spOffset + stylesStart
        } else {
            spOffset + spChunkSize
        }
        val oldStylesBytes = if (styleCount > 0 && stylesStart > 0) {
            axml.copyOfRange(oldStringsSectionEnd, spOffset + spChunkSize)
        } else {
            ByteArray(0)
        }

        val encodedStringsOut = ByteArrayOutputStream()
        val newOffsets = IntArray(stringCount)
        for (i in 0 until stringCount) {
            newOffsets[i] = encodedStringsOut.size()
            val s = decodedStrings[i]
            if (isUtf8) {
                val utf8 = s.toByteArray(Charsets.UTF_8)
                writeUtf8Len(encodedStringsOut, s.length)
                writeUtf8Len(encodedStringsOut, utf8.size)
                encodedStringsOut.write(utf8)
                encodedStringsOut.write(0)
            } else {
                val utf16 = s.toByteArray(Charsets.UTF_16LE)
                val charCount = s.length
                if (charCount >= 0x8000) {
                    val hi = ((charCount ushr 16) and 0x7FFF) or 0x8000
                    val lo = charCount and 0xFFFF
                    encodedStringsOut.write(hi and 0xFF)
                    encodedStringsOut.write((hi ushr 8) and 0xFF)
                    encodedStringsOut.write(lo and 0xFF)
                    encodedStringsOut.write((lo ushr 8) and 0xFF)
                } else {
                    encodedStringsOut.write(charCount and 0xFF)
                    encodedStringsOut.write((charCount ushr 8) and 0xFF)
                }
                encodedStringsOut.write(utf16)
                encodedStringsOut.write(0)
                encodedStringsOut.write(0)
            }
        }
        while (encodedStringsOut.size() % 4 != 0) {
            encodedStringsOut.write(0)
        }

        val encodedStringsBytes = encodedStringsOut.toByteArray()
        val newStringsStart = spHdrSize + (stringCount * 4) + (styleCount * 4)
        val newStylesStart = if (styleCount > 0) newStringsStart + encodedStringsBytes.size else 0
        val newSpChunkSize = newStringsStart + encodedStringsBytes.size + oldStylesBytes.size

        val restOfAxml = axml.copyOfRange(spOffset + spChunkSize, axml.size)
        val newTotalSize = spOffset + newSpChunkSize + restOfAxml.size

        val out = ByteBuffer.allocate(newTotalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.put(axml, 0, spOffset)
        out.putInt(4, newTotalSize)

        out.putShort(spType.toShort())
        out.putShort(spHdrSize.toShort())
        out.putInt(newSpChunkSize)
        out.putInt(stringCount)
        out.putInt(styleCount)
        out.putInt(flags and 0xFFFFFFEF.toInt())
        out.putInt(newStringsStart)
        out.putInt(newStylesStart)

        for (off in newOffsets) out.putInt(off)
        for (idx in 0 until styleCount) {
            out.putInt(buf.getInt(offsetsBase + stringCount * 4 + idx * 4))
        }
        out.put(encodedStringsBytes)
        out.put(oldStylesBytes)
        out.put(restOfAxml)

        return out.array()
    }

    private fun writeUtf8Len(out: ByteArrayOutputStream, len: Int) {
        if (len >= 0x80) {
            out.write(((len ushr 8) and 0x7F) or 0x80)
            out.write(len and 0xFF)
        } else {
            out.write(len)
        }
    }

    private fun buildIconVariants(context: Context, config: ApkBuildConfig): Map<String, ByteArray> {
        val baseBitmap = config.iconBitmap ?: generatePresetIconBitmap(config.appName, config.presetIconStyle, context)
        val targets = mapOf(
            "res/mipmap-mdpi-v4/ic_launcher.png" to 48,
            "res/mipmap-hdpi-v4/ic_launcher.png" to 72,
            "res/mipmap-xhdpi-v4/ic_launcher.png" to 96,
            "res/mipmap-xxhdpi-v4/ic_launcher.png" to 144,
            "res/mipmap-xxxhdpi-v4/ic_launcher.png" to 192
        )
        return targets.mapValues { (_, sizePx) ->
            renderRoundedSquareIconPng(baseBitmap, sizePx)
        }
    }

    fun renderRoundedSquareIconPng(source: Bitmap, sizePx: Int): ByteArray {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        val radius = sizePx * 0.22f
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)

        val srcSize = minOf(source.width, source.height)
        val left = (source.width - srcSize) / 2
        val top = (source.height - srcSize) / 2
        val srcRect = Rect(left, top, left + srcSize, top + srcSize)
        canvas.drawBitmap(source, srcRect, rect, paint)

        val baos = ByteArrayOutputStream()
        out.compress(Bitmap.CompressFormat.PNG, 100, baos)
        return baos.toByteArray()
    }

    fun generatePresetIconBitmap(appName: String, style: String, context: Context? = null): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        when (style) {
            "FLASHLIGHT" -> {
                bgPaint.color = android.graphics.Color.parseColor("#0A0D14")
                canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
                accentPaint.color = android.graphics.Color.parseColor("#FFB300")
                canvas.drawCircle(size * 0.5f, size * 0.45f, 64f, accentPaint)
                accentPaint.color = android.graphics.Color.parseColor("#FFF8E1")
                canvas.drawCircle(size * 0.5f, size * 0.45f, 32f, accentPaint)
            }
            "PHOSPHOR_EYE" -> {
                bgPaint.color = android.graphics.Color.parseColor("#07130D")
                canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
                accentPaint.color = android.graphics.Color.parseColor("#00E676")
                canvas.drawOval(RectF(36f, 76f, 220f, 180f), accentPaint)
                bgPaint.color = android.graphics.Color.parseColor("#07130D")
                canvas.drawCircle(128f, 128f, 28f, bgPaint)
            }
            else -> {
                val bundled = context?.let {
                    runCatching {
                        BitmapFactory.decodeResource(it.resources, com.example.R.drawable.app_icon_horror_engine_1797525075221)
                    }.getOrNull()
                }
                if (bundled != null) {
                    canvas.drawBitmap(
                        bundled,
                        Rect(0, 0, bundled.width, bundled.height),
                        RectF(0f, 0f, size.toFloat(), size.toFloat()),
                        bgPaint
                    )
                    return bmp
                }
                bgPaint.color = android.graphics.Color.parseColor("#0B0C10")
                canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
                accentPaint.color = android.graphics.Color.parseColor("#C62828")
                canvas.drawCircle(128f, 120f, 68f, accentPaint)
            }
        }

        val letter = appName.trim().firstOrNull()?.toString() ?: "M"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 48f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        canvas.drawText(letter, size * 0.5f, size * 0.86f, textPaint)
        return bmp
    }
}
