package com.smartos.launcher.assistant

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.smartos.launcher.AppEntry
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** User-selected compatible endpoint. No request is sent until the user taps SEND. */
@Composable fun AiScreen(apps: List<AppEntry>, openApp: (AppEntry) -> Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storage = remember { context.getSharedPreferences("ai_settings", Context.MODE_PRIVATE) }
    val secure = remember { runCatching { EncryptedSharedPreferences.create("ai_credentials", MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC), context, EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM) }.getOrNull() }
    var url by remember { mutableStateOf(storage.getString("url", "") ?: "") }
    var model by remember { mutableStateOf(storage.getString("model", "") ?: "") }
    var token by remember { mutableStateOf(secure?.getString("token", "") ?: "") }
    var ollama by remember { mutableStateOf(storage.getBoolean("ollama", true)) }
    var prompt by rememberSaveable { mutableStateOf("") }
    var result by rememberSaveable { mutableStateOf("No request sent.") }
    var busy by remember { mutableStateOf(false) }
    var appSearch by rememberSaveable { mutableStateOf("") }
    var appMenu by remember { mutableStateOf(false) }
    var aiApp by remember { mutableStateOf(storage.getString("ai_app", "") ?: "") }
    val selectedApp = apps.firstOrNull { it.packageName + "/" + it.className == aiApp }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp)) {
        Text("smART AI // OPTIONAL CONNECTION", style = MaterialTheme.typography.titleMedium)
        Text("LOCAL AI APPLICATION")
        Row { TextButton(enabled = selectedApp != null, onClick = { selectedApp?.let { if (!openApp(it)) result = "Could not open selected AI app." } }) { Text(selectedApp?.label ?: "NO APP SELECTED") }; TextButton(onClick = { appMenu = true }) { Text("CHOOSE") } }
        Box {
            DropdownMenu(expanded = appMenu, onDismissRequest = { appMenu = false }) {
                OutlinedTextField(appSearch, { appSearch = it }, label = { Text("Find application") }, singleLine = true)
                apps.filter { it.label.contains(appSearch, true) }.take(12).forEach { app -> DropdownMenuItem(text = { Text(app.label) }, onClick = { aiApp = app.packageName + "/" + app.className; storage.edit().putString("ai_app", aiApp).apply(); appMenu = false }) }
            }
        }
        Text("REMOTE OR LOCAL ENDPOINT")
        Text("Only sends data when you press SEND. HTTP connections are unencrypted; use HTTPS for sensitive messages. API keys require HTTPS.")
        OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("Endpoint base URL") }, singleLine = true)
        OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), label = { Text("Model name") }, singleLine = true)
        OutlinedTextField(token, { token = it }, Modifier.fillMaxWidth(), label = { Text("API key (optional)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
        if (secure == null) Text("Encrypted credential storage unavailable. Keys cannot be saved.", color = MaterialTheme.colorScheme.error)
        Row { Checkbox(ollama, { ollama = it }); Text("Ollama API (off: OpenAI-compatible)") }
        TextButton(onClick = { storage.edit().putString("url", url.trim().trimEnd('/')).putString("model", model.trim()).putBoolean("ollama", ollama).apply(); secure?.edit()?.putString("token", token)?.apply(); result = if (secure == null && token.isNotEmpty()) "Settings saved; key could not be saved." else "Settings saved on device." }) { Text("SAVE SETTINGS") }
        OutlinedTextField(prompt, { prompt = it }, Modifier.fillMaxWidth().height(120.dp), label = { Text("Message") })
        Button(enabled = !busy && url.isNotBlank() && model.isNotBlank() && prompt.isNotBlank(), onClick = {
            val endpoint = url.trim().trimEnd('/')
            val requestModel = model.trim()
            val message = prompt
            val key = token
            val useOllama = ollama
            busy = true
            scope.launch {
                result = withContext(Dispatchers.IO) { runCatching {
                    val parsed = URL(endpoint)
                    require(parsed.protocol == "https" || parsed.protocol == "http") { "URL must use HTTP or HTTPS" }
                    require(parsed.userInfo == null) { "Credentials in URLs are not supported" }
                    require(parsed.protocol != "http" || key.isBlank()) { "API keys require HTTPS" }
                    val connection = URL(endpoint + if (useOllama) "/api/chat" else "/chat/completions").openConnection() as HttpURLConnection
                    try {
                        connection.connectTimeout = 15000; connection.readTimeout = 120000; connection.requestMethod = "POST"; connection.doOutput = true
                        connection.setRequestProperty("Content-Type", "application/json")
                        if (key.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $key")
                        val payload = JSONObject().put("model", requestModel).put("stream", false).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", message)))
                        connection.outputStream.use { it.write(payload.toString().toByteArray()) }
                        val status = connection.responseCode
                        val response = (if (status in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                        if (status !in 200..299) "HTTP $status: ${response.take(500)}" else {
                            val json = JSONObject(response)
                            if (useOllama) json.getJSONObject("message").getString("content") else json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                        }
                    } finally { connection.disconnect() }
                }.getOrElse { "Request failed: ${it.message}" } }
                busy = false
            }
        }) { Text(if (busy) "WAITING…" else "SEND") }
        Text(result)
    }
}
