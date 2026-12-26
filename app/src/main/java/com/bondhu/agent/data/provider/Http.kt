package com.bondhu.agent.data.provider

import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

class ProviderException(message: String) : Exception(message)

internal class StreamingResponse(
    val code: Int,
    val reader: BufferedReader?,
    val errorBody: String?
)

internal object Http {

    fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
        connectTimeoutMs: Int = 20_000,
        readTimeoutMs: Int = 180_000
    ): StreamingResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            headers.forEach { (key, value) -> setRequestProperty(key, value) }
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        return if (code in 200..299) {
            StreamingResponse(code, conn.inputStream.bufferedReader(Charsets.UTF_8), null)
        } else {
            val text = runCatching {
                (conn.errorStream ?: conn.inputStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            StreamingResponse(code, null, text ?: "HTTP $code with no body")
        }
    }

    /** One non-streaming call. Returns the whole body, or throws with the real error text. */
    fun postJson(
        url: String,
        headers: Map<String, String>,
        body: String,
        connectTimeoutMs: Int = 20_000,
        readTimeoutMs: Int = 60_000
    ): String {
        val response = post(url, headers, body, connectTimeoutMs, readTimeoutMs)
        if (response.code !in 200..299) {
            throw ProviderException("HTTP ${response.code}: ${JsonX.errorText(response.errorBody)}")
        }
        return response.reader?.use { it.readText() } ?: throw ProviderException("Empty response body")
    }
}

/** Reads Server-Sent Events and passes each data line to [onData]. */
internal inline fun readSse(reader: BufferedReader, onData: (String) -> Unit) {
    reader.use { r ->
        while (true) {
            val line = r.readLine() ?: break
            if (line.isEmpty()) continue
            if (line.startsWith("data:")) {
                val data = line.substring(5).trim()
                if (data.isNotEmpty()) onData(data)
            }
        }
    }
}

internal object JsonX {

    /** Pulls the real error text out of a provider error body. Never invents a message. */
    fun errorText(body: String?): String {
        if (body.isNullOrBlank()) return "No error body returned"
        val parsed = runCatching {
            val obj = org.json.JSONObject(body)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: obj.optString("error").takeIf { it.isNotBlank() }
                ?: obj.optString("detail").takeIf { it.isNotBlank() }
        }.getOrNull()
        return parsed ?: body.trim()
    }
}
