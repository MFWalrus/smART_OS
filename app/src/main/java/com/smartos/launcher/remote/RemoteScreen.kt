package com.smartos.launcher.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

/** Links to separately installed remote clients; never sends a connection itself. */
@Composable fun RemoteScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("remote_connections", Context.MODE_PRIVATE) }
    var entries by remember { mutableStateOf(loadTargets(prefs.getString("targets", "[]") ?: "[]")) }
    var name by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    fun save(list: List<Pair<String, String>>) {
        entries = list
        val json = JSONArray()
        list.forEach { (label, uri) -> json.put(JSONObject().put("name", label).put("uri", uri)) }
        prefs.edit().putString("targets", json.toString()).apply()
    }
    LazyColumn(Modifier.fillMaxSize().padding(12.dp)) {
        item { Column {
        Text("REMOTE WORKSTATIONS", style = MaterialTheme.typography.titleMedium)
        Text("Opens a compatible installed SSH, RDP, or VNC client. Enter credentials in that client.")
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Connection name") }, singleLine = true)
        OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(), label = { Text("ssh://host, rdp://host, or vnc://host") }, singleLine = true)
        TextButton(onClick = {
            val label = name.trim()
            val target = runCatching { RemoteTarget.validate(address) }
            when {
                label.isBlank() -> feedback = "Enter a connection name."
                target.isFailure -> feedback = target.exceptionOrNull()?.message ?: "Invalid address."
                else -> { save(entries + (label to target.getOrThrow())); name = ""; address = ""; feedback = "Connection saved on this device." }
            }
        }) { Text("SAVE CONNECTION") }
        if (feedback.isNotBlank()) Text(feedback)
        if (entries.isEmpty()) Text("No saved connections.")
        } }
            items(entries.indices.toList(), key = { it }) { index ->
                val (label, target) = entries[index]
                Row(Modifier.fillMaxWidth()) {
                    TextButton(modifier = Modifier.weight(1f), onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
                            .onFailure { feedback = "No compatible client could open this address." }
                    }) { Text(label) }
                    TextButton(onClick = { save(entries.filterIndexed { i, _ -> i != index }); feedback = "Connection removed." }) { Text("REMOVE") }
                }
                Text(target, style = MaterialTheme.typography.bodySmall)
            }
    }
}

private fun loadTargets(raw: String): List<Pair<String, String>> = runCatching {
    val json = JSONArray(raw)
    (0 until json.length()).mapNotNull { i ->
        val item = json.optJSONObject(i) ?: return@mapNotNull null
        val name = item.optString("name")
        val target = runCatching { RemoteTarget.validate(item.optString("uri")) }.getOrNull()
        if (name.isBlank() || target == null) null else name to target
    }
}.getOrDefault(emptyList())
