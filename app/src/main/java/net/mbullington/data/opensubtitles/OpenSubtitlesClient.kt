package net.mbullington.data.opensubtitles

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.mbullington.BuildConfig
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

private const val API_BASE_URL = "https://api.opensubtitles.com/api/v1"
private const val USER_AGENT = "mplayer v1.0"

data class OpenSubtitleSearchResult(
    val id: String,
    val fileId: Int,
    val language: String,
    val releaseName: String,
    val downloads: Int,
    val hearingImpaired: Boolean
) {
    val displayName: String
        get() = releaseName.ifBlank { "English subtitle" }
}

data class DownloadedOpenSubtitle(
    val result: OpenSubtitleSearchResult,
    val uri: Uri
)

class OpenSubtitlesClient(
    private val context: Context,
    private val apiKey: String = BuildConfig.OPENSUBTITLES_API_KEY
) {
    suspend fun searchSubtitles(
        query: String,
        language: String = "en",
        limit: Int = 10
    ): Result<List<OpenSubtitleSearchResult>> = withContext(Dispatchers.IO) {
        runCatching {
            require(apiKey.isNotBlank()) {
                "Missing OpenSubtitles API key. Add opensubtitles.apiKey to local.properties."
            }

            val params = linkedMapOf(
                "query" to query,
                "languages" to language
            )
            val url = URL("$API_BASE_URL/subtitles?${params.toQueryString()}")
            val response = request(url)
            val root = JSONObject(response)
            val data = root.optJSONArray("data") ?: return@runCatching emptyList()

            buildList {
                for (index in 0 until data.length()) {
                    val item = data.optJSONObject(index) ?: continue
                    val attributes = item.optJSONObject("attributes") ?: continue
                    val files = attributes.optJSONArray("files") ?: continue
                    val file = files.optJSONObject(0) ?: continue
                    val fileId = file.optInt("file_id", 0)
                    if (fileId == 0) continue

                    add(
                        OpenSubtitleSearchResult(
                            id = item.optString("id", fileId.toString()),
                            fileId = fileId,
                            language = attributes.optString("language", language),
                            releaseName = attributes.optString("release", file.optString("file_name", "English subtitle")),
                            downloads = attributes.optInt("download_count", 0),
                            hearingImpaired = attributes.optBoolean("hearing_impaired", false)
                        )
                    )
                }
            }
                .sortedByDescending { it.downloads }
                .take(limit)
        }
    }

    suspend fun getDownloadedSubtitles(query: String): List<DownloadedOpenSubtitle> = withContext(Dispatchers.IO) {
        subtitlesDir()
            .listFiles { file -> file.extension == "json" }
            .orEmpty()
            .mapNotNull { metadataFile ->
                runCatching {
                    val metadata = JSONObject(metadataFile.readText())
                    if (metadata.optString("query") != query) return@runCatching null

                    val subtitleFile = File(subtitlesDir(), metadata.getString("file_name"))
                    if (!subtitleFile.exists()) return@runCatching null

                    DownloadedOpenSubtitle(
                        result = OpenSubtitleSearchResult(
                            id = metadata.getString("id"),
                            fileId = metadata.getInt("file_id"),
                            language = metadata.optString("language", "en"),
                            releaseName = metadata.optString("release_name", "English subtitle"),
                            downloads = metadata.optInt("downloads", 0),
                            hearingImpaired = metadata.optBoolean("hearing_impaired", false)
                        ),
                        uri = Uri.fromFile(subtitleFile)
                    )
                }.getOrNull()
            }
            .sortedByDescending { it.result.downloads }
    }

    suspend fun downloadSubtitle(
        result: OpenSubtitleSearchResult,
        query: String
    ): Result<DownloadedOpenSubtitle> = withContext(Dispatchers.IO) {
        runCatching {
            require(apiKey.isNotBlank()) {
                "Missing OpenSubtitles API key. Add opensubtitles.apiKey to local.properties."
            }

            getDownloadedSubtitles(query)
                .firstOrNull { it.result.fileId == result.fileId }
                ?.let { return@runCatching it }

            val payload = JSONObject()
                .put("file_id", result.fileId)
                .toString()
            val downloadResponse = request(
                url = URL("$API_BASE_URL/download"),
                method = "POST",
                body = payload
            )
            val downloadUrl = JSONObject(downloadResponse).getString("link")
            val bytes = requestBytes(URL(downloadUrl))
            val subtitleBytes = decodeSubtitleBytes(bytes)

            val subtitlesDir = subtitlesDir()
            val subtitleFile = File(subtitlesDir, "${result.fileId}-${result.displayName.safeFileName()}.srt")
            subtitleFile.writeBytes(subtitleBytes)

            File(subtitlesDir, "${result.fileId}.json").writeText(
                JSONObject()
                    .put("query", query)
                    .put("id", result.id)
                    .put("file_id", result.fileId)
                    .put("language", result.language)
                    .put("release_name", result.releaseName)
                    .put("downloads", result.downloads)
                    .put("hearing_impaired", result.hearingImpaired)
                    .put("file_name", subtitleFile.name)
                    .toString()
            )

            DownloadedOpenSubtitle(
                result = result,
                uri = Uri.fromFile(subtitleFile)
            )
        }
    }

    private fun subtitlesDir(): File = File(context.filesDir, "opensubtitles").apply { mkdirs() }

    private fun request(
        url: URL,
        method: String = "GET",
        body: String? = null
    ): String {
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Api-Key", apiKey)
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("X-User-Agent", USER_AGENT)

            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
        }

        return connection.useResponse { bytes ->
            bytes.toString(Charsets.UTF_8)
        }
    }

    private fun requestBytes(url: URL): ByteArray {
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Api-Key", apiKey)
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("X-User-Agent", USER_AGENT)
        }

        return connection.useResponse { it }
    }

    private fun <T> HttpURLConnection.useResponse(read: (ByteArray) -> T): T {
        return try {
            val stream = if (responseCode in 200..299) inputStream else errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            if (responseCode !in 200..299) {
                throw IllegalStateException("OpenSubtitles request failed ($responseCode): ${bytes.toString(Charsets.UTF_8)}")
            }
            read(bytes)
        } finally {
            disconnect()
        }
    }

    private fun decodeSubtitleBytes(bytes: ByteArray): ByteArray {
        if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            return GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
        }

        if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name.lowercase(Locale.US)
                    if (!entry.isDirectory && (name.endsWith(".srt") || name.endsWith(".vtt"))) {
                        return zip.readBytes()
                    }
                }
            }
        }

        return bytes
    }

    private fun Map<String, String>.toQueryString(): String {
        return entries.joinToString("&") { (key, value) ->
            "${key.urlEncode()}=${value.urlEncode()}"
        }
    }

    private fun String.urlEncode(): String = URLEncoder.encode(this, "UTF-8")

    private fun String.safeFileName(): String {
        return replace(Regex("[^A-Za-z0-9._-]+"), "-")
            .trim('-')
            .take(80)
            .ifBlank { "subtitle" }
    }
}
