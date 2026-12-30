package com.smartos.launcher.dashboard

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import com.smartos.launcher.Obsidian
import com.smartos.launcher.AppEntry
import com.smartos.launcher.workspace.Space
import org.json.JSONArray
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** A locally configurable dashboard using real, available platform data. */
@Composable fun Dashboard(battery: String, memory: String, storage: String, wide: Boolean, favorites: List<AppEntry>, spaces: List<Space>, launch: (AppEntry) -> Boolean, openProject: (Long) -> Unit, open: (String) -> Unit) {
    val context = LocalContext.current
    val notePrefs = remember { context.getSharedPreferences("dashboard", Context.MODE_PRIVATE) }
    val prefs = remember(wide) { dashboardLayoutPreferences(context, wide) }
    val all = listOf("Clock", "Calendar", "Battery", "Memory", "Storage", "Weather", "Recent files", "Applications", "Projects", "Files", "Terminal", "AI", "Notes")
    var order by remember(wide) { mutableStateOf((prefs.getString("order", null)?.split('|') ?: all).filter { it in all }.distinct() + all.filter { it !in (prefs.getString("order", null)?.split('|') ?: all) }) }
    var enabled by remember(wide) { mutableStateOf(prefs.getStringSet("enabled", all.toSet())?.toSet() ?: all.toSet()) }
    var compact by remember(wide) { mutableStateOf(prefs.getStringSet("compact", emptySet())?.toSet() ?: emptySet()) }
    var edit by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf(notePrefs.getString("note", "") ?: "") }
    Column(Modifier.fillMaxSize().padding(8.dp)) {
        Row { Text(if (wide) "WORKSTATION MODULES" else "MOBILE MODULES", modifier = Modifier.weight(1f)); TextButton(onClick = { edit = !edit }) { Text(if (edit) "DONE" else "CONFIGURE") } }
        if (feedback.isNotBlank()) Text(feedback, color = MaterialTheme.colorScheme.error)
        val visibleOrder = if (edit) order else order.filter { it in enabled }
        LazyVerticalGrid(columns = GridCells.Adaptive(if (wide) 200.dp else 160.dp), modifier = Modifier.weight(1f)) {
            items(visibleOrder, key = { it }, span = { module -> GridItemSpan(if (edit || module !in compact) maxLineSpan else 1) }) { module ->
            if (edit) Row {
                Checkbox(module in enabled, onCheckedChange = { checked -> enabled = if (checked) enabled + module else enabled - module; prefs.edit().putStringSet("enabled", enabled).apply() })
                Text(module, modifier = Modifier.weight(1f))
                TextButton(onClick = { compact = if (module in compact) compact - module else compact + module; prefs.edit().putStringSet("compact", compact).apply() }, contentPadding = PaddingValues(2.dp)) { Text(if (module in compact) "SMALL" else "LARGE") }
                TextButton(onClick = { val index = order.indexOf(module); if (index > 0) { val list = order.toMutableList(); java.util.Collections.swap(list, index, index - 1); order = list; prefs.edit().putString("order", order.joinToString("|")).apply() } }) { Text("↑") }
                TextButton(onClick = { val index = order.indexOf(module); if (index < order.lastIndex) { val list = order.toMutableList(); java.util.Collections.swap(list, index, index + 1); order = list; prefs.edit().putString("order", order.joinToString("|")).apply() } }) { Text("↓") }
            } else if (module in enabled) Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(4.dp), border = BorderStroke(1.dp, Obsidian.border), colors = CardDefaults.cardColors(containerColor = Obsidian.panel, contentColor = Obsidian.champagne)) {
                Column(Modifier.padding(if (module in compact) 6.dp else 12.dp)) {
                    Text(module.uppercase(), color = MaterialTheme.colorScheme.primary)
                    when (module) {
                        "Clock" -> DashboardClock()
                        "Calendar" -> { Text(java.text.DateFormat.getDateInstance(java.text.DateFormat.FULL).format(java.util.Date())); TextButton(onClick = { open("Calendar") }) { Text("OPEN CALENDAR") } }
                        "Battery" -> Text(battery)
                        "Memory" -> Text(memory)
                        "Storage" -> Text(storage)
                        "Applications" -> {
                            if (favorites.isEmpty()) Text("No favorite applications yet.")
                            favorites.take(6).forEach { app -> TextButton(onClick = { if (!launch(app)) feedback = "Could not open ${app.label}." }) { Text(app.label) } }
                            TextButton(onClick = { open("Applications") }) { Text("OPEN LIBRARY") }
                        }
                        "Projects" -> {
                            if (spaces.isEmpty()) Text("No project spaces yet.")
                            spaces.take(6).forEach { space -> TextButton(onClick = { openProject(space.id) }) { Text(space.name) } }
                            TextButton(onClick = { open("Projects") }) { Text("OPEN SPACES") }
                        }
                        "Weather" -> {
                            val saved = context.getSharedPreferences("weather", Context.MODE_PRIVATE)
                            val last = saved.getString("last_reading", null)
                            val time = saved.getLong("last_reading_at", 0L)
                            Text(last ?: "No weather reading saved.")
                            if (time > 0) Text("Updated ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(time))}")
                            TextButton(onClick = { open("Weather") }) { Text("OPEN WEATHER") }
                        }
                        "Files", "Terminal", "AI" -> TextButton(onClick = { open(module) }) { Text("OPEN $module") }
                        "Recent files" -> {
                            val recent = remember { runCatching { JSONArray(context.getSharedPreferences("files", Context.MODE_PRIVATE).getString("recent_files", "[]")) }.getOrDefault(JSONArray()) }
                            if (recent.length() == 0) Text("No recent files")
                            else for (i in 0 until recent.length()) { val entry = recent.optJSONObject(i) ?: continue; TextButton(onClick = { runCatching { val uri = Uri.parse(entry.optString("uri")); context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, context.contentResolver.getType(uri) ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }.onFailure { feedback = "Unable to open recent file." } }) { Text(entry.optString("name", "File")) } }
                        }
                        "Notes" -> { OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Quick note") }); TextButton(onClick = { notePrefs.edit().putString("note", note).apply() }) { Text("SAVE NOTE") } }
                    }
                }
            }
        } }
    }
}

@Composable private fun DashboardClock() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(60_000L - now % 60_000L)
        }
    }
    Text(java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(now)))
}

/** One-time migration of old shared layout settings into separate display-mode layouts. */
fun dashboardLayoutPreferences(context: Context, wide: Boolean): android.content.SharedPreferences {
    val target = context.getSharedPreferences(if (wide) "dashboard_workstation" else "dashboard_mobile", Context.MODE_PRIVATE)
    if (!target.getBoolean("initialized", false)) {
        val old = context.getSharedPreferences("dashboard", Context.MODE_PRIVATE)
        val edit = target.edit()
        old.getString("order", null)?.let { edit.putString("order", it) }
        old.getStringSet("enabled", null)?.let { edit.putStringSet("enabled", it.toSet()) }
        old.getStringSet("compact", null)?.let { edit.putStringSet("compact", it.toSet()) }
        edit.putBoolean("initialized", true).apply()
    }
    return target
}
