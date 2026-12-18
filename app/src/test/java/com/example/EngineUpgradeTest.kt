package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.apksig.ApkVerifier
import com.example.ai.AssetCrawler
import com.example.ai.GeminiEngineRepository
import com.example.ai.ModelDesignOperation
import com.example.export.ApkBuildConfig
import com.example.export.ApkExportBuilder
import com.example.export.ProjectExporter
import com.example.model.ExportOrientation
import com.example.model.HorrorProject
import com.example.model.MaterialPreset
import com.example.model.ModelPart
import com.example.model.ObjectType
import com.example.model.SceneObject
import com.example.model.Vec3
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EngineUpgradeTest {

    @Test
    fun modularWebFiles_containOrganizedOfflineRuntimeAndConfig() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val project = HorrorProject(
            projectName = "مغامرة الجزر",
            exportOrientation = ExportOrientation.PORTRAIT
        )

        val files = ProjectExporter.buildModularWebFiles(project, context)

        assertTrue(files.containsKey("index.html"))
        assertTrue(files.containsKey("runtime/engine-runtime.js"))
        assertTrue(files.containsKey("runtime/performance.js"))
        assertTrue(files.containsKey("runtime/graphics.js"))
        assertTrue(files.containsKey("runtime/audio.js"))
        assertTrue(files.containsKey("vendor/three.min.js"))
        assertTrue(files.containsKey("config/game-config.json"))
        assertTrue(files.containsKey("config/orientation.txt"))
        assertTrue(files.containsKey("assets/README.txt"))

        val indexHtml = files.getValue("index.html").toString(Charsets.UTF_8)
        assertTrue(indexHtml.contains("./vendor/three.min.js"))
        assertTrue(indexHtml.contains("./runtime/performance.js"))
        assertTrue(indexHtml.contains("./runtime/engine-runtime.js"))
        assertFalse("Modular export must work offline without unpkg CDN", indexHtml.contains("unpkg.com"))

        val orientationTxt = files.getValue("config/orientation.txt").toString(Charsets.UTF_8).trim()
        assertEquals("PORTRAIT", orientationTxt)
    }

    @Test
    fun signedApk_packagesModularFilesAndEnforcesOrientation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val project = HorrorProject(
            projectName = "سباق النيون",
            objects = listOf(
                SceneObject(
                    id = "player_car",
                    name = "سيارة اللاعب",
                    type = ObjectType.CAR,
                    position = Vec3(0.0, 0.5, -4.0),
                    color = "#00E676"
                )
            )
        )
        val outApk = File(context.cacheDir, "modular_portrait_test.apk")

        ApkExportBuilder.buildSignedApkFile(
            context = context,
            project = project,
            config = ApkBuildConfig(
                appName = "سباق النيون",
                packageName = ApkExportBuilder.sanitizePackageName("neonrace"),
                orientation = ExportOrientation.PORTRAIT
            ),
            outputFile = outApk
        )

        assertTrue(outApk.exists() && outApk.length() > 30_000L)

        ZipFile(outApk).use { zip ->
            assertTrue(zip.getEntry("assets/index.html") != null)
            assertTrue(zip.getEntry("assets/game.html") != null)
            assertTrue(zip.getEntry("assets/runtime/performance.js") != null)
            assertTrue(zip.getEntry("assets/vendor/three.min.js") != null)
            val orientationEntry = zip.getEntry("assets/config/orientation.txt")
            assertTrue(orientationEntry != null)
            val orientationText = zip.getInputStream(orientationEntry).bufferedReader(Charsets.UTF_8).readText().trim()
            assertEquals("PORTRAIT", orientationText)
        }

        val verification = ApkVerifier.Builder(outApk).build().verify()
        assertTrue("Signed modular APK must pass verification", verification.isVerified)
        assertTrue("v2 signature must verify", verification.isVerifiedUsingV2Scheme)
    }

    @Test
    fun direct3dToolCommands_editSpecificPartsWithoutDestroyingUntouchedParts() {
        val initialParts = listOf(
            ModelPart(id = "head", name = "رأس", primitive = ObjectType.SPHERE, color = "#FFCCBC"),
            ModelPart(id = "shirt", name = "قميص", primitive = ObjectType.BOX, color = "#1E88E5"),
            ModelPart(id = "shoes", name = "حذاء", primitive = ObjectType.BOX, color = "#263238")
        )

        val operations = listOf(
            ModelDesignOperation(
                op = "SET_COLOR",
                targetName = "قميص",
                color = "#E53935",
                materialPreset = "FABRIC"
            ),
            ModelDesignOperation(
                op = "ADD_PART",
                name = "معطف",
                primitive = "cylinder",
                y = 0.85,
                sx = 0.52,
                sy = 0.8,
                sz = 0.36,
                color = "#6D4C41",
                materialPreset = "FABRIC",
                animType = "IDLE_BREATH"
            )
        )

        val (updated, actions) = GeminiEngineRepository.applyModelDesignCommands(initialParts, operations)

        assertEquals(4, updated.size)
        assertEquals(2, actions.size)
        assertEquals("#FFCCBC", updated.first { it.id == "head" }.color)
        assertEquals("#263238", updated.first { it.id == "shoes" }.color)

        val editedShirt = updated.first { it.id == "shirt" }
        assertEquals("#E53935", editedShirt.color)
        assertEquals(MaterialPreset.FABRIC, editedShirt.materialPreset)

        val addedCoat = updated.first { it.name == "معطف" }
        assertEquals("#6D4C41", addedCoat.color)
        assertEquals("IDLE_BREATH", addedCoat.animType)
    }

    @Test
    fun assetCrawler_extractsMediaLinksAndNormalizesGithubBlob() {
        val sampleHtml = """
            <html>
              <body>
                <a href="https://github.com/KhronosGroup/glTF-Sample-Assets/blob/main/Models/Duck/glTF-Binary/Duck.glb">Duck GLB</a>
                <div data-mp3="https://cdn.freesound.org/previews/123/12345_preview.mp3">Footstep</div>
                <a href="/downloads/coin_pickup.wav">Coin SFX</a>
              </body>
            </html>
        """.trimIndent()

        val links = AssetCrawler.parseHtmlForAssetLinks(
            html = sampleHtml,
            baseUrl = "https://example-assets.org/pack",
            kindHint = "AUTO"
        )

        assertTrue(links.any {
            it.url == "https://raw.githubusercontent.com/KhronosGroup/glTF-Sample-Assets/main/Models/Duck/glTF-Binary/Duck.glb" &&
                it.kind == "GLB"
        })
        assertTrue(links.any {
            it.url == "https://cdn.freesound.org/previews/123/12345_preview.mp3" &&
                it.kind == "AUDIO"
        })
        assertTrue(links.any {
            it.url == "https://example-assets.org/downloads/coin_pickup.wav" &&
                it.kind == "AUDIO"
        })
    }

    @Test
    fun projectModel_defaultsToCleanOpenWorldAndMigratesLegacyHorrorJson() {
        val freshProject = HorrorProject()
        assertEquals("VIVID_DAY", freshProject.environment.stylePreset)
        assertTrue("Initial scene should start clean with only ground object", freshProject.objects.size == 1)
        assertEquals("open_ground", freshProject.objects.first().id)

        val legacyJson = JSONObject().apply {
            put("projectName", "مشروع رعب قديم")
            put(
                "ps1Settings",
                JSONObject().apply {
                    put("enabled", true)
                    put("fogDensity", 0.08)
                    put("flashlightShadows", true)
                }
            )
        }
        val migrated = HorrorProject.fromJson(legacyJson)
        assertEquals("مشروع رعب قديم", migrated.projectName)
        assertEquals("PS1_HORROR", migrated.environment.stylePreset)
    }

    @Test
    fun googleServices_generatesDefaultWebClientIdResolvedSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clientId = com.example.ui.resolveDefaultWebClientId(context)
        assertTrue(
            "Expected Google Services to generate default_web_client_id from google-services.json",
            clientId != null && clientId.endsWith(".apps.googleusercontent.com")
        )
    }
}
