package com.bondhu.agent.data.files

import android.util.Base64
import com.bondhu.agent.data.SecureKeyStore
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.data.provider.Http
import com.bondhu.agent.data.provider.JsonX
import com.bondhu.agent.data.provider.ProviderConfig
import com.bondhu.agent.data.provider.ProviderId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Real image files from the provider. Gemini uses an Imagen model by default and
 * OpenAI-compatible endpoints use /images/generations.
 */
class ImageGenerator(
    private val settings: SettingsRepository,
    private val secure: SecureKeyStore,
    private val store: FileStore
) {

    suspend fun generate(prompt: String, fileName: String? = null): FsResult = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return@withContext FsResult(false, "The image prompt is empty.")
        val current = settings.settings.first()
        val provider = current.provider
        val key = secure.key(provider).trim()
        if (key.isEmpty()) return@withContext FsResult(false, "No ${provider.label} API key saved.")

        val model = current.modelFor(provider)
        try {
            when (provider) {
                ProviderId.GEMINI -> {
                    val imageModel = if (model.contains("imagen", ignoreCase = true)) {
                        model
                    } else {
                        "imagen-3.0-generate-001"
                    }
                    val url =
                        "https://generativelanguage.googleapis.com/v1beta/models/$imageModel:predict?key=$key"
                    val body = JSONObject()
                        .put(
                            "instances",
                            JSONArray().put(JSONObject().put("prompt", cleanPrompt))
                        )
                        .put("parameters", JSONObject().put("sampleCount", 1))
                    val response = Http.postJson(url, emptyMap(), body.toString())
                    val obj = JSONObject(response)
                    val prediction = obj.optJSONArray("predictions")?.optJSONObject(0)
                        ?: return@withContext FsResult(false, "Gemini returned no prediction: ${response.take(300)}")
                    val base64 = prediction.optString("bytesBase64Encoded")
                    if (base64.isBlank()) {
                        return@withContext FsResult(false, "Gemini returned no image data: ${response.take(300)}")
                    }
                    val mime = prediction.optString("mimeType").ifBlank { "image/png" }
                    saveImage(cleanPrompt, fileName, Base64.decode(base64, Base64.DEFAULT), mime)
                }

                ProviderId.OPENAI_COMPATIBLE -> {
                    val base = current.baseUrlFor(provider).trimEnd('/')
                    val url = if (base.endsWith("/images/generations")) base else "$base/images/generations"
                    val body = JSONObject()
                        .put("model", model.ifBlank { "gpt-image-1" })
                        .put("prompt", cleanPrompt)
                        .put("n", 1)
                        .put("size", "1024x1024")
                        .put("response_format", "b64_json")
                    val response = Http.postJson(
                        url,
                        mapOf("Authorization" to "Bearer $key"),
                        body.toString()
                    )
                    val obj = JSONObject(response)
                    val base64 = obj.optJSONArray("data")?.optJSONObject(0)?.optString("b64_json").orEmpty()
                    if (base64.isBlank()) {
                        return@withContext FsResult(false, "The endpoint returned no image data: ${response.take(300)}")
                    }
                    saveImage(cleanPrompt, fileName, Base64.decode(base64, Base64.DEFAULT), "image/png")
                }

                else -> FsResult(
                    false,
                    "${provider.label} has no image endpoint in Bondhu. Use Google Gemini or an OpenAI-compatible endpoint for images."
                )
            }
        } catch (e: Exception) {
            FsResult(false, e.message ?: e.javaClass.simpleName)
        }
    }

    private fun saveImage(prompt: String, fileName: String?, bytes: ByteArray, mime: String): FsResult {
        val extension = when {
            mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
            mime.contains("webp") -> "webp"
            else -> "png"
        }
        val base = (fileName?.trim()?.substringBeforeLast('.')?.ifBlank { null }
            ?: prompt.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(32).ifBlank { "bondhu-image" })
        val unique = "$base-${System.currentTimeMillis() % 100000}.$extension"
        return store.saveBytes("images", unique, bytes)
    }
}
