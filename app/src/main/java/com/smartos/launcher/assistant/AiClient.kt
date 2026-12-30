package com.smartos.launcher.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Synchronous HTTP client. Call from an IO dispatcher, only after an explicit user request. */
object AiClient {
    fun validateEndpoint(endpoint: String, key: String) {
        val parsed = URL(endpoint)
        require(parsed.protocol == "https" || parsed.protocol == "http") { "URL must use HTTP or HTTPS" }
        require(parsed.host.isNotBlank()) { "Endpoint must include a host" }
        require(parsed.userInfo == null && parsed.query == null && parsed.ref == null) { "Endpoint must not contain credentials, a query, or a fragment" }
        require(parsed.protocol != "http" || key.isBlank()) { "API keys require HTTPS" }
    }
    fun chat(endpoint: String, model: String, message: String, key: String, ollama: Boolean): String {
        validateEndpoint(endpoint, key)
        val connection = URL(endpoint.trimEnd('/') + if (ollama) "/api/chat" else "/chat/completions").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 120000
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            if (key.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $key")
            val payload = JSONObject().put("model", model).put("stream", false).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", message)))
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val response = (if (status in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { reader ->
                val output = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    require(output.length + count <= 2 * 1024 * 1024) { "AI response exceeds 2 MB" }
                    output.append(buffer, 0, count)
                }
                output.toString()
            } ?: ""
            if (status !in 200..299) return "HTTP $status: ${response.take(500)}"
            val json = JSONObject(response)
            return if (ollama) json.getJSONObject("message").getString("content") else json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        } finally { connection.disconnect() }
    }
}
