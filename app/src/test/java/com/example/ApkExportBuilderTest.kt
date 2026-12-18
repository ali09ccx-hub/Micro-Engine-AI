package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.android.apksig.ApkVerifier
import com.example.export.ApkBuildConfig
import com.example.export.ApkExportBuilder
import com.example.model.HorrorProject
import com.example.model.ObjectType
import com.example.model.SceneObject
import com.example.model.Vec3
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ApkExportBuilderTest {

    @Test
    fun buildSignedApkFile_producesValidSignedInstallableApkWithCustomNameAndIcon() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val customIcon = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(180, 20, 30))
        }
        val project = HorrorProject(
            projectName = "مستشفى الظلام",
            objects = listOf(
                SceneObject(
                    id = "painted_door",
                    name = "باب ملطخ",
                    type = ObjectType.BOX,
                    position = Vec3(0.0, 1.0, -3.0),
                    textureDataUrl = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
                )
            )
        )
        val outApk = File(context.cacheDir, "verified_horror_game.apk")
        ApkExportBuilder.buildSignedApkFile(
            context = context,
            project = project,
            config = ApkBuildConfig(
                appName = "كابوس الظلام",
                packageName = ApkExportBuilder.sanitizePackageName("nightmare"),
                iconBitmap = customIcon
            ),
            outputFile = outApk
        )

        assertTrue("Exported APK must exist", outApk.exists() && outApk.length() > 30_000L)

        // 1. Verify ZIP contents
        ZipFile(outApk).use { zip ->
            assertTrue(zip.getEntry("AndroidManifest.xml") != null)
            assertTrue(zip.getEntry("classes.dex") != null)
            assertTrue(zip.getEntry("resources.arsc") != null)
            assertTrue(zip.getEntry("res/mipmap-xxxhdpi-v4/ic_launcher.png") != null)
            val htmlEntry = zip.getEntry("assets/game.html")
            assertTrue(htmlEntry != null)
            val htmlText = zip.getInputStream(htmlEntry).bufferedReader(Charsets.UTF_8).readText()
            assertTrue(htmlText.contains("كابوس الظلام"))
            assertTrue(htmlText.contains("painted_door"))
            assertTrue(htmlText.contains("textureDataUrl") && htmlText.contains("base64"))
        }

        // 2. Cryptographically verify v1 + v2 + v3 APK signature using apksig ApkVerifier
        val verification = ApkVerifier.Builder(outApk).build().verify()
        val allErrs = (
            verification.errors.map { "top: $it" } +
                verification.v1SchemeSigners.flatMap { s -> s.errors.map { "v1(${s.name}): $it" } } +
                verification.v2SchemeSigners.flatMap { s -> s.errors.map { "v2: $it" } } +
                verification.v3SchemeSigners.flatMap { s -> s.errors.map { "v3: $it" } }
            ).joinToString("; ")
        assertTrue(
            "APK verification failed (isVerified=${verification.isVerified}, v2=${verification.isVerifiedUsingV2Scheme}, v3=${verification.isVerifiedUsingV3Scheme}): $allErrs",
            verification.isVerified
        )
        assertTrue("v2 signature must be verified", verification.isVerifiedUsingV2Scheme)
    }
}
