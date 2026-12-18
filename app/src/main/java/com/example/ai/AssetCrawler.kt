package com.example.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

data class CrawledAssetLink(
    val title: String,
    val url: String,
    val kind: String, // "GLB" or "AUDIO"
    val sourcePage: String
)

data class CrawledAssetPageResult(
    val pageUrl: String,
    val extractedLinks: List<CrawledAssetLink>,
    val errorMessage: String? = null
)

class AssetCrawler {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun extractAssetsFromPageUrl(
        pageUrl: String,
        kindHint: String = "AUTO"
    ): CrawledAssetPageResult = withContext(Dispatchers.IO) {
        val normalized = normalizeDirectUrl(pageUrl.trim())
        if (isDirectMediaUrl(normalized)) {
            val kind = detectKind(normalized, kindHint)
            return@withContext CrawledAssetPageResult(
                pageUrl = normalized,
                extractedLinks = listOf(
                    CrawledAssetLink(
                        title = normalized.substringAfterLast('/').substringBefore('?').ifBlank { "ملف مباشر" },
                        url = normalized,
                        kind = kind,
                        sourcePage = pageUrl
                    )
                )
            )
        }

        try {
            val req = Request.Builder()
                .url(normalized)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build()

            client.newCall(req).execute().use { resp ->
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if ("model/gltf" in contentType ||
                    "audio/" in contentType ||
                    "application/octet-stream" in contentType
                ) {
                    val kind = if ("audio/" in contentType) "AUDIO" else detectKind(normalized, kindHint)
                    return@withContext CrawledAssetPageResult(
                        pageUrl = normalized,
                        extractedLinks = listOf(
                            CrawledAssetLink(
                                title = normalized.substringAfterLast('/').substringBefore('?').ifBlank { "أصل مباشر" },
                                url = normalized,
                                kind = kind,
                                sourcePage = pageUrl
                            )
                        )
                    )
                }

                if (!resp.isSuccessful) {
                    return@withContext CrawledAssetPageResult(
                        pageUrl = normalized,
                        extractedLinks = emptyList(),
                        errorMessage = "HTTP ${resp.code}"
                    )
                }

                val html = resp.body?.string().orEmpty()
                val links = parseHtmlForAssetLinks(html, normalized, kindHint)
                CrawledAssetPageResult(
                    pageUrl = normalized,
                    extractedLinks = links
                )
            }
        } catch (e: Exception) {
            CrawledAssetPageResult(
                pageUrl = normalized,
                extractedLinks = emptyList(),
                errorMessage = e.message ?: "تعذر قراءة الصفحة"
            )
        }
    }

    companion object {
        private val ATTR_URL_REGEX = Regex(
            """(?:href|src|data-mp3|data-ogg|data-wav|data-preview-url|data-download-url|data-file|content)\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        private val JSON_URL_REGEX = Regex(
            """https?:\\?/\\?/[^"'\s<>]+\.(?:glb|gltf|mp3|wav|ogg)(?:\?[^"'\s<>]*)?""",
            RegexOption.IGNORE_CASE
        )
        private val DIRECT_EXT_REGEX = Regex("""\.(?:glb|gltf|mp3|wav|ogg)(?:[?#].*)?$""", RegexOption.IGNORE_CASE)
        private val AUDIO_EXT_REGEX = Regex("""\.(?:mp3|wav|ogg)(?:[?#].*)?$""", RegexOption.IGNORE_CASE)

        fun normalizeDirectUrl(raw: String): String {
            val cleaned = raw.replace("\\/", "/").trim()
            if (cleaned.contains("github.com/", ignoreCase = true) && cleaned.contains("/blob/")) {
                return cleaned
                    .replace("https://github.com/", "https://raw.githubusercontent.com/", ignoreCase = true)
                    .replace("/blob/", "/")
            }
            return cleaned
        }

        fun isDirectMediaUrl(url: String): Boolean = DIRECT_EXT_REGEX.containsMatchIn(url)

        fun detectKind(url: String, kindHint: String = "AUTO"): String {
            if (AUDIO_EXT_REGEX.containsMatchIn(url) ||
                url.contains("freesound", ignoreCase = true) && url.contains("preview", ignoreCase = true)
            ) {
                return "AUDIO"
            }
            if (url.contains(".glb", ignoreCase = true) || url.contains(".gltf", ignoreCase = true)) {
                return "GLB"
            }
            return if (kindHint == "AUDIO") "AUDIO" else "GLB"
        }

        fun parseHtmlForAssetLinks(
            html: String,
            baseUrl: String,
            kindHint: String = "AUTO"
        ): List<CrawledAssetLink> {
            val baseUri = runCatching { URI(baseUrl) }.getOrNull()
            val found = linkedMapOf<String, CrawledAssetLink>()

            fun tryAdd(candidateRaw: String, labelPrefix: String) {
                val decoded = candidateRaw
                    .replace("&amp;", "&")
                    .replace("\\/", "/")
                    .trim()
                if (decoded.isBlank() || decoded.startsWith("javascript:") || decoded.startsWith("#")) return
                val resolved = try {
                    if (decoded.startsWith("http://") || decoded.startsWith("https://")) {
                        decoded
                    } else if (baseUri != null) {
                        baseUri.resolve(decoded).toString()
                    } else {
                        return
                    }
                } catch (_: Exception) {
                    return
                }

                val normalized = normalizeDirectUrl(resolved)
                val looksLikeMedia = isDirectMediaUrl(normalized) ||
                    normalized.contains("/previews/", ignoreCase = true) && normalized.contains("freesound", ignoreCase = true) ||
                    normalized.contains("poly.pizza/api/", ignoreCase = true) ||
                    normalized.contains("itch.io/upload/", ignoreCase = true)

                if (!looksLikeMedia) return

                val kind = detectKind(normalized, kindHint)
                val fileName = normalized.substringAfterLast('/').substringBefore('?').ifBlank { labelPrefix }
                if (!found.containsKey(normalized)) {
                    found[normalized] = CrawledAssetLink(
                        title = "$labelPrefix: $fileName".take(72),
                        url = normalized,
                        kind = kind,
                        sourcePage = baseUrl
                    )
                }
            }

            ATTR_URL_REGEX.findAll(html).forEach { match ->
                val rawUrl = match.groupValues[1]
                val attrName = match.value.substringBefore('=').lowercase()
                val label = when {
                    "data-mp3" in attrName || "data-ogg" in attrName || "preview" in attrName -> "معاينة صوت"
                    rawUrl.contains(".glb", true) || rawUrl.contains(".gltf", true) -> "مجسم 3D"
                    else -> "ملف أصل"
                }
                tryAdd(rawUrl, label)
            }

            JSON_URL_REGEX.findAll(html).forEach { match ->
                tryAdd(match.value, "رابط مستخرج")
            }

            return found.values.toList()
        }
    }
}
