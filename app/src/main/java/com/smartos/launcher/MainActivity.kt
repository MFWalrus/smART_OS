package com.smartos.launcher

import android.app.ActivityManager
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.ui.platform.LocalDensity
import android.os.BatteryManager
import android.os.Bundle
import android.os.StatFs
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowLayoutInfo
import kotlinx.coroutines.flow.map
import com.smartos.launcher.assistant.AiScreen
import com.smartos.launcher.dashboard.Dashboard
import com.smartos.launcher.dashboard.WeatherScreen
import com.smartos.launcher.files.FilesScreen
import com.smartos.launcher.workspace.SpacesScreen
import com.smartos.launcher.workspace.WorkspaceStore
import com.smartos.launcher.terminal.CommandRegistry
import com.smartos.launcher.terminal.TerminalCore
import com.smartos.launcher.remote.RemoteScreen
import com.smartos.launcher.terminal.TermuxBridge
import com.smartos.launcher.terminal.TermuxResults
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.graphics.drawable.toBitmap
import androidx.datastore.preferences.core.*
import androidx.documentfile.provider.DocumentFile
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

private val Context.store by preferencesDataStore("smart_preferences")
private val Amber = Obsidian.amber
private val Cream = Obsidian.champagne
private val Orange = Obsidian.orange
private val Background = Obsidian.background
private val Panel = Obsidian.panel
private val Line = Obsidian.border
private val functionKeys = (0..3).map { stringPreferencesKey("function_$it") }
private val defaultFunctions = listOf("home", "apps", "system", "help")
private val mobileDockKeys = (0..3).map { stringPreferencesKey("dock_$it") }
private val workstationDockKeys = (0..3).map { stringPreferencesKey("dock_workstation_$it") }
private fun dockKeys(wide: Boolean) = if (wide) workstationDockKeys else mobileDockKeys
private val mobileBanner = stringPreferencesKey("mobile_banner")
private val wideBanner = stringPreferencesKey("wide_banner")
private val canvasPresetsKey = stringSetPreferencesKey("canvas_presets")
private val scanlineKey = booleanPreferencesKey("scanlines")
private val mobileAmberKey = booleanPreferencesKey("mobile_amber_images")
private val glowKey = booleanPreferencesKey("terminal_glow")
private val cursorKey = booleanPreferencesKey("cursor_animation")
private val animationIntensityKey = floatPreferencesKey("animation_intensity")
private val canvasMonoKey = booleanPreferencesKey("canvas_mono")
private val canvasOverlayKey = booleanPreferencesKey("canvas_overlay")
private val canvasBrightnessKey = floatPreferencesKey("canvas_brightness")
private val canvasPositionKey = floatPreferencesKey("canvas_position")
private fun canvasFloatKey(wide: Boolean, name: String) = floatPreferencesKey("canvas_${if (wide) "wide" else "mobile"}_$name")
private fun canvasFlagKey(wide: Boolean, name: String) = booleanPreferencesKey("canvas_${if (wide) "wide" else "mobile"}_$name")
private val favoritesKey = stringSetPreferencesKey("favorite_apps")
private val recentKey = stringPreferencesKey("recent_apps")
private val historyKey = stringPreferencesKey("history_json")
private val aliasesKey = stringPreferencesKey("aliases_json")
private val termuxEnabledKey = booleanPreferencesKey("termux_enabled")
private val termuxDirectoryKey = stringPreferencesKey("termux_workdir")
private val displayModeKey = stringPreferencesKey("display_mode")
private val accentKey = stringPreferencesKey("accent")
private val appIconSizeKey = floatPreferencesKey("icon_size")
private val fontScaleKey = floatPreferencesKey("font_scale")
private val densityScaleKey = floatPreferencesKey("density_scale")
private val terminalFontKey = booleanPreferencesKey("terminal_monospace")
private fun parseHistory(value: String?): List<String> = runCatching { val a = JSONArray(value ?: "[]"); (0 until a.length()).map { a.getString(it) } }.getOrDefault(emptyList())
private fun parseAliases(value: String?): Map<String, String> = runCatching { val obj = JSONObject(value ?: "{}"); obj.keys().asSequence().associateWith { obj.getString(it) } }.getOrDefault(emptyMap())

data class AppEntry(val label: String, val packageName: String, val className: String)

class MainActivity : ComponentActivity() {
    private var homeSignal by mutableIntStateOf(0)
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { SmartApp(homeSignal) } }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) homeSignal++ }
}

private fun installedApps(context: Context): List<AppEntry> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    @Suppress("DEPRECATION")
    return context.packageManager.queryIntentActivities(intent, 0).map {
        AppEntry(it.loadLabel(context.packageManager).toString(), it.activityInfo.packageName, it.activityInfo.name)
    }.distinctBy { it.packageName + "/" + it.className }.sortedBy { it.label.lowercase(Locale.getDefault()) }
}
private fun launch(context: Context, app: AppEntry): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(app.packageName, app.className).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
} catch (_: Exception) { false }
private fun openIntent(context: Context, intent: Intent): Boolean = try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }
private fun openOrNotify(context: Context, intent: Intent, unavailable: String) {
    if (!openIntent(context, intent)) android.widget.Toast.makeText(context, unavailable, android.widget.Toast.LENGTH_SHORT).show()
}
private fun battery(context: Context): Int = (context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 } ?: -1
private fun batteryLabel(context: Context): String = battery(context).takeIf { it >= 0 }?.let { "$it%" } ?: "Unavailable"
private fun memory(context: Context): String { val info = ActivityManager.MemoryInfo(); (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info); return "${(info.totalMem-info.availMem)/1048576} / ${info.totalMem/1048576} MB used" }
private fun storage(): String { val s = StatFs(android.os.Environment.getDataDirectory().path); return "${s.availableBytes/1073741824} GB available of ${s.totalBytes/1073741824} GB" }

@Composable fun SmartApp(homeSignal: Int) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val preferenceFlow = remember(context) { context.store.data.map<Preferences, Preferences?> { it } }
    val loadedPrefs by preferenceFlow.collectAsState(initial = null)
    val prefs = loadedPrefs ?: emptyPreferences()
    val Amber = when (val accent = prefs[accentKey]) { "orange" -> Orange; "champagne" -> Cream; else -> if (accent?.matches(Regex("#[0-9a-fA-F]{6}")) == true) Color(android.graphics.Color.parseColor(accent)) else Obsidian.amber }
    var apps by remember { mutableStateOf(emptyList<AppEntry>()) }
    var appsLoaded by remember { mutableStateOf(false) }
    var appsLoadError by remember { mutableStateOf(false) }
    suspend fun refreshApps() {
        val result = withContext(Dispatchers.IO) { runCatching { installedApps(context) } }
        result.onSuccess { apps = it; appsLoadError = false }.onFailure { appsLoadError = true }
        appsLoaded = true
    }
    LaunchedEffect(context) { refreshApps() }
    val workspaceDao = remember { WorkspaceStore.get(context).spaces() }
    val workspaces by workspaceDao.observe().collectAsState(initial = emptyList())
    var page by rememberSaveable { mutableStateOf("Home") }
    LaunchedEffect(homeSignal) { if (homeSignal > 0) page = "Home" }
    BackHandler(enabled = page != "Home") { page = "Home" }
    var input by rememberSaveable { mutableStateOf("") }
    var projectName by rememberSaveable { mutableStateOf("") }
    var projectId by rememberSaveable { mutableLongStateOf(-1) }
    var folderRequest by rememberSaveable { mutableStateOf("") }
    var filePath by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var onlyFavorites by rememberSaveable { mutableStateOf(false) }
    var gridView by rememberSaveable { mutableStateOf(false) }
    var categoryFilter by rememberSaveable { mutableStateOf("") }
    var categoryEditing by remember { mutableStateOf<AppEntry?>(null) }
    var iconEditing by remember { mutableStateOf<AppEntry?>(null) }
    var categoryName by remember { mutableStateOf("") }
    var letter by rememberSaveable { mutableStateOf("") }
    var dockEdit by remember { mutableIntStateOf(-1) }
    var dockEditWide by remember { mutableStateOf(false) }
    var workstationActive by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var editingFunction by remember { mutableIntStateOf(-1) }
    var functionText by remember { mutableStateOf("") }
    var power by remember { mutableIntStateOf(battery(context)) }
    var network by remember { mutableStateOf("OFFLINE") }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { power = battery(context) } }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onDispose { context.unregisterReceiver(receiver) }
    }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        fun update() {
            val caps = manager.getNetworkCapabilities(manager.activeNetwork)
            network = when { caps == null -> "OFFLINE"; caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WI-FI"; caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"; else -> "NETWORK" }
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: android.net.Network) { activity.runOnUiThread { update() } }
            override fun onLost(n: android.net.Network) { activity.runOnUiThread { update() } }
            override fun onCapabilitiesChanged(n: android.net.Network, c: NetworkCapabilities) { activity.runOnUiThread { update() } }
        }
        update()
        manager.registerDefaultNetworkCallback(callback)
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    var lines by rememberSaveable { mutableStateOf(listOf("smART Terminal ready.", "Type help for available commands.")) }
    LaunchedEffect(Unit) { TermuxResults.events.collect { result -> lines = (lines + result).takeLast(100) } }
    val history = remember(prefs[historyKey]) { parseHistory(prefs[historyKey]) }
    val aliases = remember(prefs[aliasesKey]) { parseAliases(prefs[aliasesKey]) }
    var historyPosition by rememberSaveable { mutableIntStateOf(-1) }
    var linuxRequest by remember { mutableStateOf<List<String>?>(null) }
    val layoutInfo by remember(activity) { WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).map<WindowLayoutInfo, WindowLayoutInfo?> { it } }.collectAsState(initial = null)
    val folding = layoutInfo?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull()
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { scope.launch { refreshApps() } } }
        val filter = IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED); addDataScheme("package") }
        context.registerReceiver(receiver, filter)
        onDispose { context.unregisterReceiver(receiver) }
    }
    fun launchTracked(app: AppEntry): Boolean {
        val ok = launch(context, app)
        if (ok) scope.launch { context.store.edit { p -> val old = parseHistory(p[recentKey]); p[recentKey] = JSONArray((listOf(app.packageName + "/" + app.className) + old).distinct().take(20)).toString() } }
        else android.widget.Toast.makeText(context, "Could not open ${app.label}.", android.widget.Toast.LENGTH_SHORT).show()
        return ok
    }
    fun fileDirectory(): DocumentFile? {
        val root = context.getSharedPreferences("files", 0).getString("tree", null) ?: return null
        var dir = DocumentFile.fromTreeUri(context, Uri.parse(root)) ?: return null
        for (part in filePath.split('/').filter { it.isNotBlank() }) dir = dir.findFile(part)?.takeIf { it.isDirectory } ?: return null
        return dir
    }
    fun run(raw: String) {
        val original = raw.trim(); if (original.isEmpty()) return
        if (loadedPrefs == null) { lines = (lines + "Preferences are loading. Please retry.").takeLast(100); return }
        val cmd = TerminalCore.expand(original, aliases)
        // Avoid persisting Linux arguments, which can contain credentials.
        if (!cmd.startsWith("linux ", ignoreCase = true)) scope.launch {
            context.store.edit { p -> val previous = parseHistory(p[historyKey]); p[historyKey] = JSONArray((previous + original).takeLast(100)).toString() }
        }
        historyPosition = -1
        val parts = cmd.split(Regex("\\s+"), limit = 2); val verb = parts[0].lowercase(Locale.ROOT); val arg = parts.getOrElse(1) { "" }
        if (verb == "clear") { lines = emptyList(); return }
        if (verb == "reset") { lines = listOf("smART Terminal reset."); filePath = ""; return }
        val registry = CommandRegistry()
            .register("help") { "Native commands: ${TerminalCore.commands.joinToString(", ")}. Linux requests are opt-in and require confirmation." }
            .register("battery") { "Battery: ${batteryLabel(context)}" }
            .register("storage") { storage() }
            .register("memory") { memory(context) }
            .register("weather") { page = "Weather"; "Weather opened." }
            .register("ai") { page = "AI Assistant"; "AI connection opened." }
            .register("remote") { page = "Remote"; "Remote connection shortcuts opened." }
            .register("dashboard") { page = "Dashboard"; "Dashboard opened." }
            .register("theme") { argument -> if (argument.equals("obsidian", true)) "OBSIDIAN is active." else "Available theme: obsidian" }
            .register("mode") { argument -> if (argument.lowercase(Locale.ROOT) in listOf("auto", "mobile", "workstation")) { scope.launch { context.store.edit { it[displayModeKey] = argument.lowercase(Locale.ROOT) } }; "Display mode set to $argument." } else "Usage: mode auto|mobile|workstation" }
            .register("files") { page = "Files"; "File browser opened." }
            .register("ls") { fileDirectory()?.let { dir -> runCatching { dir.listFiles().joinToString("\n") { (if (it.isDirectory) "[DIR] " else "") + (it.name ?: "?") }.ifEmpty { "Folder is empty." } }.getOrElse { "Cannot read folder: ${it.message}" } } ?: "Choose a folder in Files first." }
            .register("cd") { argument -> when {
                argument.isBlank() || argument == "/" -> { filePath = ""; "At selected folder." }
                argument == ".." -> { filePath = filePath.substringBeforeLast('/', ""); "Current folder: /$filePath" }
                argument.contains('/') || argument == "." -> "Use a folder name or .."
                else -> { val next = fileDirectory()?.findFile(argument); if (next?.isDirectory == true) { filePath = listOf(filePath, argument).filter { it.isNotBlank() }.joinToString("/"); "Current folder: /$filePath" } else "Folder not found." }
            } }
            .register("open") { argument -> val file = fileDirectory()?.findFile(argument); if (file == null || file.isDirectory) "File not found." else if (openIntent(context, Intent(Intent.ACTION_VIEW).setDataAndType(file.uri, file.type ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))) "Opened ${file.name}." else "No app could open this file." }
            .register("project") { argument -> if (argument.isBlank()) "Usage: project NAME" else { projectId = -1; projectName = argument; page = "Spaces"; "Opening space: $argument" } }
            .register("projects") { page = "Spaces"; "Spaces opened." }
            .register("spaces") { page = "Spaces"; "Spaces opened." }
            .register("apps") { page = "Applications"; "Application library opened." }
            .register("launch") { argument -> val match = apps.firstOrNull { it.label.equals(argument, true) } ?: apps.firstOrNull { it.label.contains(argument, true) && argument.isNotBlank() }; if (!appsLoaded) "Application library is still loading." else if (appsLoadError) "Application library could not be loaded. Open Applications to retry." else if (match == null) "Application not found: $argument" else if (launchTracked(match)) "Opened ${match.label}." else "Could not open ${match.label}." }
            .register("search") { argument -> if (argument.isBlank()) "Usage: search words" else if (openIntent(context, Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", argument))) "Search opened in your search app." else "No search app available." }
            .register("system") { "Android ${android.os.Build.VERSION.RELEASE} • ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\nBattery ${batteryLabel(context)} • ${storage()}" }
            .register("termux") { val intent = context.packageManager.getLaunchIntentForPackage("com.termux"); if (intent != null && openIntent(context, intent)) "Termux opened." else "Termux is not installed or is unavailable. Install Termux from its official distribution, then retry." }
            .register("history") { if (history.isEmpty()) "No saved command history." else history.takeLast(20).joinToString("\n") }
            .register("alias") { argument ->
                val name = argument.substringBefore('=').trim().lowercase(Locale.ROOT)
                val value = argument.substringAfter('=', "").trim()
                when {
                    argument.isBlank() -> if (aliases.isEmpty()) "No aliases. Use alias name=command" else aliases.entries.joinToString("\n") { "${it.key} = ${it.value}" }
                    !TerminalCore.validAlias(name, value) -> "Usage: alias name=command (name must not replace a built-in command)."
                    else -> { scope.launch { context.store.edit { p -> val obj = JSONObject(p[aliasesKey] ?: "{}"); obj.put(name, value); p[aliasesKey] = obj.toString() } }; "Alias saved: $name = $value" }
                }
            }
            .register("unalias") { argument -> if (!aliases.containsKey(argument)) "Alias not found." else { scope.launch { context.store.edit { p -> val obj = JSONObject(p[aliasesKey] ?: "{}"); obj.remove(argument); p[aliasesKey] = obj.toString() } }; "Alias removed: $argument" } }
            .register("linux") { argument -> when {
                prefs[termuxEnabledKey] != true -> "Enable Termux execution in settings first, or use termux to open Termux directly."
                TerminalCore.linuxArguments(argument) == null -> "Use: linux PROGRAM ARGUMENTS. Use literal arguments; shell operators are unsupported."
                else -> { linuxRequest = TerminalCore.linuxArguments(argument); "Review the Termux request before it runs." }
            } }
            .register("settings") { showSettings = true; "Settings opened." }
            .register("home") { page = "Home"; "Home opened." }
        val result = try { registry.execute(verb, arg) ?: "Unknown command: $verb. Type help." } catch (e: Exception) { "Command failed: ${e.message ?: e.javaClass.simpleName}" }
        lines = (lines + "> $cmd" + result).takeLast(100)
    }
    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val app = iconEditing
        if (uri != null && app != null) scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { CanvasRepository.importImage(context, uri).toString() } }
            result.onSuccess { saved -> context.store.edit { it[stringPreferencesKey("icon_${app.packageName}")] = saved } }
                .onFailure { error -> android.widget.Toast.makeText(context, "Icon import failed: ${error.message ?: "unknown error"}", android.widget.Toast.LENGTH_LONG).show() }
        }
        iconEditing = null
    }
    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val wideSelection = page == "__wide_pick"
        if (wideSelection) page = "Home"
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { CanvasRepository.importImage(context, uri).toString() } }
            result.onSuccess { saved -> context.store.edit { it[if (wideSelection) wideBanner else mobileBanner] = saved } }
                .onFailure { error -> android.widget.Toast.makeText(context, "Artwork import failed: ${error.message ?: "unknown error"}", android.widget.Toast.LENGTH_LONG).show() }
        }
    }
    val baseDensity = LocalDensity.current
    val scaledDensity = androidx.compose.ui.unit.Density(baseDensity.density * (prefs[densityScaleKey] ?: 1f), baseDensity.fontScale * (prefs[fontScaleKey] ?: 1f))
    CompositionLocalProvider(LocalDensity provides scaledDensity, LocalContentColor provides Cream) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Amber, background = Background, surface = Panel, onSurface = Cream, onBackground = Cream)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Background).windowInsetsPadding(WindowInsets.safeDrawing)) {
            val narrowWindow = maxWidth < 600.dp
            val separatingVertical = folding?.isSeparating == true && folding?.orientation == FoldingFeature.Orientation.VERTICAL && maxWidth >= 480.dp
            val separatingHorizontal = folding?.isSeparating == true && folding?.orientation == FoldingFeature.Orientation.HORIZONTAL
            val density = LocalDensity.current
            val keyboardVisible = WindowInsets.ime.getBottom(density) > 0
            val hingeTop = if (separatingHorizontal) with(density) { (folding!!.bounds.top - WindowInsets.safeDrawing.getTop(density)).toDp().coerceIn(0.dp, maxHeight) } else 0.dp
            val hingeBottom = if (separatingHorizontal) with(density) { (folding!!.bounds.bottom - WindowInsets.safeDrawing.getTop(density)).toDp().coerceIn(0.dp, maxHeight) } else 0.dp
            val useTopPane = separatingHorizontal && hingeTop >= maxHeight - hingeBottom
            val topPaneInset = if (separatingHorizontal && !useTopPane) hingeBottom else 0.dp
            val bottomPaneInset = if (useTopPane) maxHeight - hingeTop else 0.dp
            val hingeGap = if (separatingVertical) with(density) { (folding!!.bounds.width().toDp() + 8.dp).coerceAtLeast(8.dp) } else 0.dp
            val sidebarWidth = if (narrowWindow) 110.dp else 140.dp
            val leftPaneWidth = if (separatingVertical) with(density) { (folding!!.bounds.left.toDp() - 24.dp).coerceIn(sidebarWidth, maxWidth - 220.dp) } else sidebarWidth
            val wide = when (prefs[displayModeKey]) { "mobile" -> false; "workstation" -> true; else -> maxWidth >= 600.dp || separatingVertical }
            // Some Android configurations consume IME insets before Compose sees them.
            // A short window needs the same compact treatment to keep the terminal usable.
            val compactTerminal = keyboardVisible || (maxHeight - topPaneInset - bottomPaneInset) < 480.dp
            SideEffect { workstationActive = wide }
            Column(Modifier.fillMaxSize().padding(top = topPaneInset, bottom = bottomPaneInset).padding(if (wide) 12.dp else 10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    val branding = androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = Orange)); append("/// "); pop()
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = Cream)); append("sm"); pop()
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = Orange)); append("ART"); pop()
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = Cream)); append("_OS"); pop()
                    }
                    Text(branding, modifier = Modifier.weight(1f), fontSize = if (wide) 23.sp else 17.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("$network  ${if (power >= 0) "$power%" else "—"}", color = Amber, fontFamily = FontFamily.Monospace, fontSize = if (wide) 13.sp else 10.sp, maxLines = 1); TextButton(onClick = { showSettings = true }) { Text("⚙", color = Amber) } }
                }
                HorizontalDivider(color = Line)
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    if (wide) Row(Modifier.width(leftPaneWidth).fillMaxHeight()) {
                    Column(Modifier.width(sidebarWidth).fillMaxHeight().verticalScroll(rememberScrollState()).padding(end = 10.dp, top = 8.dp)) {
                        listOf("Home", "Dashboard", "Spaces", "Projects", "AI Assistant", "Applications", "Files", "Terminal", "Media", "Weather", "Remote", "System").forEach { item ->
                            TextButton(onClick = { when (item) { "Projects" -> page = "Spaces"; "Media" -> if (!openIntent(context, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY))) android.widget.Toast.makeText(context, "No gallery app is available.", android.widget.Toast.LENGTH_SHORT).show(); else -> page = item } }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), shape = RoundedCornerShape(4.dp), colors = ButtonDefaults.textButtonColors(containerColor = if (page == item) Orange.copy(alpha = .3f) else Color.Transparent)) {
                                val glyph = when (item) { "Home" -> "⌂"; "Dashboard" -> "▦"; "Spaces" -> "▱"; "Projects" -> "▱"; "Media" -> "▹"; "AI Assistant" -> "◇"; "Applications" -> "▤"; "Files" -> "▣"; "Terminal" -> ">_"; "Weather" -> "☼"; "Remote" -> "↗"; else -> "⚙" }
                                Text("$glyph  ${item.uppercase()}", color = if (page == item) Amber else Cream, fontFamily = FontFamily.Monospace, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                    if (separatingVertical && !compactTerminal && leftPaneWidth > sidebarWidth + 130.dp) Column(Modifier.weight(1f).padding(end = 8.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PanelBox(Modifier.fillMaxWidth()) { Clock(compact = true); Text("FOLD DETECTED", color = Cream, fontSize = 10.sp) }
                        PanelBox(Modifier.fillMaxWidth()) { Text("SYSTEM STATUS", color = Amber, fontSize = 11.sp); Text("BATTERY  ${batteryLabel(context)}", color = Cream, fontFamily = FontFamily.Monospace, fontSize = 10.sp); TextButton(onClick = { page = "System" }) { Text("DETAILS", fontSize = 10.sp) } }
                        PanelBox(Modifier.fillMaxWidth()) { Text("PROJECT SPACES", color = Amber, fontSize = 11.sp); TextButton(onClick = { page = "Spaces" }) { Text("OPEN SPACES", fontSize = 10.sp) } }
                    }
                    }
                    if (wide && separatingVertical) Spacer(Modifier.width(hingeGap))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        when (page) {
                            "Applications" -> {
                                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search applications") })
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { onlyFavorites = !onlyFavorites }) { Text(if (onlyFavorites) "★ FAVORITES" else "☆ ALL APPS") }
                                    TextButton(onClick = { query = ""; categoryFilter = ""; letter = "" }) { Text("CLEAR") }
                                    TextButton(onClick = { gridView = !gridView }) { Text(if (gridView) "LIST" else "GRID") }
                                }
                                Row(Modifier.horizontalScroll(rememberScrollState())) {
                                    TextButton(onClick = { letter = "" }, contentPadding = PaddingValues(4.dp)) { Text("ALL") }
                                    ('A'..'Z').forEach { initial -> TextButton(onClick = { letter = initial.toString() }, contentPadding = PaddingValues(4.dp)) { Text(initial.toString(), color = if (letter == initial.toString()) Amber else Cream) } }
                                }
                                val favorites = prefs[favoritesKey] ?: emptySet()
                                val recent = parseHistory(prefs[recentKey]).mapNotNull { id -> apps.firstOrNull { it.packageName + "/" + it.className == id } }
                                if (query.isBlank() && letter.isBlank() && recent.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())) { Text("RECENT", color = Amber, modifier = Modifier.padding(top = 14.dp)); recent.take(6).forEach { app -> TextButton(onClick = { launchTracked(app) }) { Text(app.label, maxLines = 1) } } }
                                OutlinedTextField(categoryFilter, { categoryFilter = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Filter category (optional)") })
                                if (!appsLoaded) Text("Loading applications…", color = Cream, modifier = Modifier.padding(8.dp))
                                if (appsLoadError) TextButton(onClick = { appsLoaded = false; scope.launch { refreshApps() } }) { Text("Could not load applications. RETRY") }
                                val filteredApps = apps.filter { app -> app.label.contains(query, true) && (letter.isBlank() || app.label.startsWith(letter, true)) && (!onlyFavorites || app.packageName + "/" + app.className in favorites) && (categoryFilter.isBlank() || (prefs[stringPreferencesKey("category_${app.packageName}")] ?: "").contains(categoryFilter, true)) }
                                if (gridView) LazyVerticalGrid(columns = GridCells.Adaptive(90.dp), modifier = Modifier.weight(1f)) { items(filteredApps, key = { it.packageName + it.className }) { app ->
                                    Column(Modifier.padding(4.dp).clickable { if (dockEdit >= 0) { val slot = dockEdit; val slotWide = dockEditWide; scope.launch { context.store.edit { it[dockKeys(slotWide)[slot]] = app.packageName + "/" + app.className } }; dockEdit = -1; page = "Home" } else launchTracked(app) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                        AppIcon(app, prefs[stringPreferencesKey("icon_${app.packageName}")], (prefs[appIconSizeKey] ?: 42f).dp, !wide && prefs[mobileAmberKey] == true)
                                        Text(app.label, maxLines = 2, fontSize = 11.sp)
                                    }
                                } } else LazyColumn(Modifier.weight(1f)) { items(filteredApps, key = { it.packageName + it.className }) { app ->
                                    Row(Modifier.fillMaxWidth().clickable { if (dockEdit >= 0) { val slot = dockEdit; val slotWide = dockEditWide; scope.launch { context.store.edit { it[dockKeys(slotWide)[slot]] = app.packageName + "/" + app.className } }; dockEdit = -1; page = "Home" } else launchTracked(app) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        AppIcon(app, prefs[stringPreferencesKey("icon_${app.packageName}")], ((prefs[appIconSizeKey] ?: 42f) * .86f).dp, !wide && prefs[mobileAmberKey] == true)
                                        Text(app.label, Modifier.weight(1f).padding(start = 12.dp), color = Cream)
                                        var menuOpen by remember(app.packageName, app.className) { mutableStateOf(false) }
                                        Box {
                                            IconButton(onClick = { menuOpen = true }) { Text("⋮") }
                                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                                DropdownMenuItem(text = { Text(if (app.packageName + "/" + app.className in favorites) "Remove favorite" else "Add favorite") }, onClick = { menuOpen = false; val id = app.packageName + "/" + app.className; scope.launch { context.store.edit { p -> val set = p[favoritesKey] ?: emptySet(); p[favoritesKey] = if (id in set) set - id else set + id } } })
                                                DropdownMenuItem(text = { Text("Change icon") }, onClick = { menuOpen = false; iconEditing = app; iconPicker.launch(arrayOf("image/*")) })
                                                DropdownMenuItem(text = { Text("Edit category / restore icon") }, onClick = { menuOpen = false; categoryEditing = app; categoryName = prefs[stringPreferencesKey("category_${app.packageName}")] ?: "" })
                                                DropdownMenuItem(text = { Text("App info") }, onClick = { menuOpen = false; openOrNotify(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}")), "App information is unavailable.") })
                                                DropdownMenuItem(text = { Text("Uninstall") }, onClick = { menuOpen = false; openOrNotify(context, Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")), "Uninstall is unavailable for this app.") })
                                            }
                                        }
                                    }
                                } }
                            }
                            "Weather" -> WeatherScreen()
                            "Remote" -> RemoteScreen()
                            "Dashboard" -> Dashboard(if (power >= 0) "$power%" else "Unavailable", memory(context), storage(), wide, apps.filter { it.packageName + "/" + it.className in (prefs[favoritesKey] ?: emptySet()) }, workspaces, { launchTracked(it) }, { id -> projectName = ""; projectId = id; page = "Spaces" }) { module -> if (module == "Calendar") openOrNotify(context, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR), "No calendar app is available.") else page = when (module) { "Projects" -> "Spaces"; "AI" -> "AI Assistant"; else -> module } }
                            "AI Assistant" -> AiScreen(apps = apps, openApp = { launchTracked(it) })
                            "Spaces" -> SpacesScreen(openCommand = { run(it) }, openFolder = { folderRequest = it; page = "Files" }, openName = projectName, onNameHandled = { projectName = "" }, openId = projectId, onIdHandled = { projectId = -1 })
                            "Files" -> FilesScreen(openFolder = folderRequest, onFolderHandled = { folderRequest = "" })
                            "System" -> PanelBox(Modifier.fillMaxWidth()) { Text("SYSTEM STATUS", color = Amber); Text("Battery  ${batteryLabel(context)}\nMemory  ${memory(context)}\nStorage  ${storage()}\nAndroid  ${android.os.Build.VERSION.RELEASE}", lineHeight = 26.sp) }
                            else -> {
                                if (page == "Home") {
                                    if (wide) OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth().padding(top = 6.dp), singleLine = true, placeholder = { Text("Enter a command…", fontFamily = FontFamily.Monospace) }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { if (loadedPrefs != null) { run(input); input = ""; keyboard?.hide() } }), trailingIcon = { TextButton(modifier = Modifier.testTag("terminal-run"), enabled = loadedPrefs != null, onClick = { run(input); input = ""; keyboard?.hide() }) { Text("RUN") } })
                                    if (!compactTerminal) Banner(prefs[if (wide) wideBanner else mobileBanner], wide, prefs[scanlineKey] ?: false, (prefs[canvasFlagKey(wide, "mono")] ?: prefs[canvasMonoKey] ?: false) || (!wide && prefs[mobileAmberKey] == true), prefs[canvasFloatKey(wide, "brightness")] ?: prefs[canvasBrightnessKey] ?: 1f, prefs[canvasFloatKey(wide, "x")] ?: prefs[canvasPositionKey] ?: 0f, prefs[canvasFloatKey(wide, "y")] ?: 0f, prefs[canvasFlagKey(wide, "overlay")] ?: prefs[canvasOverlayKey] ?: false)
                                    if (!wide && !compactTerminal && (prefs[canvasFlagKey(wide, "overlay")] ?: prefs[canvasOverlayKey]) != true) Clock()
                                    if (wide && !separatingVertical && !compactTerminal) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PanelBox(Modifier.weight(1f)) { Text("SYSTEM STATUS", color = Amber); Text("BATTERY   ${batteryLabel(context)}\nMEMORY    ${memory(context)}\nSTORAGE   ${storage()}", fontFamily = FontFamily.Monospace, color = Cream, fontSize = 11.sp, lineHeight = 22.sp) }
                                        PanelBox(Modifier.weight(1f)) { Clock(compact = true); Text(if (folding?.state == FoldingFeature.State.HALF_OPENED) "FOLD DETECTED" else "PERSONAL OPERATING ENVIRONMENT", fontSize = 9.sp, color = Cream) }
                                        if (!separatingVertical && !narrowWindow) PanelBox(Modifier.weight(1f)) {
                                            Text("PROJECT SPACES", color = Amber, fontSize = 11.sp)
                                            if (workspaces.isEmpty()) TextButton(onClick = { page = "Spaces" }) { Text("CREATE SPACE", fontSize = 10.sp) }
                                            else workspaces.take(3).forEach { space -> Text(space.name, Modifier.fillMaxWidth().clickable { projectName = ""; projectId = space.id; page = "Spaces" }.padding(vertical = 4.dp), fontSize = 11.sp, maxLines = 1) }
                                        }
                                    }
                                    if (wide && !separatingVertical && !compactTerminal) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PanelBox(Modifier.weight(1f)) {
                                            Text("APPLICATIONS", color = Amber, fontSize = 11.sp)
                                            val favoriteIds = prefs[favoritesKey] ?: emptySet()
                                            val quickApps = apps.filter { it.packageName + "/" + it.className in favoriteIds }.take(4)
                                            if (quickApps.isEmpty()) TextButton(onClick = { page = "Applications" }) { Text("OPEN LIBRARY", fontSize = 10.sp) }
                                            else Row(Modifier.horizontalScroll(rememberScrollState())) { quickApps.forEach { app -> TextButton(onClick = { launchTracked(app) }, contentPadding = PaddingValues(4.dp)) { Column(horizontalAlignment = Alignment.CenterHorizontally) { AppIcon(app, prefs[stringPreferencesKey("icon_${app.packageName}")], 26.dp, !wide && prefs[mobileAmberKey] == true); Text(app.label, fontSize = 9.sp, maxLines = 1) } } } }
                                        }
                                        PanelBox(Modifier.weight(1f)) {
                                            Text("QUICK ACCESS", color = Amber, fontSize = 11.sp)
                                            Row { TextButton(onClick = { page = "Files" }, contentPadding = PaddingValues(3.dp)) { Text("FILES", fontSize = 10.sp) }; TextButton(onClick = { page = "AI Assistant" }, contentPadding = PaddingValues(3.dp)) { Text("AI", fontSize = 10.sp) }; TextButton(onClick = { page = "Dashboard" }, contentPadding = PaddingValues(3.dp)) { Text("MODULES", fontSize = 10.sp) } }
                                        }
                                    }
                                }
                                Text("smART TERMINAL  //  NATIVE", color = Amber, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                                var cursorVisible by remember { mutableStateOf(true) }
                                val animationIntensity = (prefs[animationIntensityKey] ?: 1f).coerceIn(0f, 1f)
                                val animateCursor = (prefs[cursorKey] ?: true) && animationIntensity > 0f
                                LaunchedEffect(animateCursor, animationIntensity) { if (animateCursor) while (true) { cursorVisible = !cursorVisible; delay((1500f - 900f * animationIntensity).toLong()) } else cursorVisible = true }
                                val scroll = rememberScrollState()
                                LaunchedEffect(lines.size, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
                                Box(Modifier.weight(1f).fillMaxWidth().border(1.dp, Line, RoundedCornerShape(5.dp)).background(Panel)) {
                                    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(10.dp)) {
                                        lines.forEach { Text(it, color = Amber, fontFamily = if (prefs[terminalFontKey] != false) FontFamily.Monospace else FontFamily.Default, fontSize = 12.sp, lineHeight = 18.sp, style = androidx.compose.ui.text.TextStyle(shadow = if (prefs[glowKey] == true) androidx.compose.ui.graphics.Shadow(color = Amber, blurRadius = 5f) else null)) }
                                        if (cursorVisible) Text("▌", color = Amber, fontFamily = FontFamily.Monospace)
                                    }
                                    if (prefs[scanlineKey] == true) Canvas(Modifier.fillMaxSize()) { var y = 0f; while (y < size.height) { drawLine(Color.Black.copy(alpha = .15f), androidx.compose.ui.geometry.Offset(0f,y), androidx.compose.ui.geometry.Offset(size.width,y), 1f); y += 4.dp.toPx() } }
                                }
                                val suggestions = TerminalCore.suggestions(input, aliases, apps.map { it.label })
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { if (history.isNotEmpty()) { historyPosition = if (historyPosition < 0) history.lastIndex else (historyPosition - 1).coerceAtLeast(0); input = history[historyPosition] } }) { Text("↑ HISTORY", fontSize = 10.sp) }
                                    if (suggestions.isNotEmpty()) TextButton(onClick = { input = suggestions.first() + " " }) { Text("TAB ${suggestions.first()}", maxLines = 1, fontSize = 10.sp) }
                                }
                                if (!wide || page != "Home") OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Enter command…", fontFamily = FontFamily.Monospace) }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { if (loadedPrefs != null) { run(input); input = ""; keyboard?.hide() } }), trailingIcon = { TextButton(modifier = Modifier.testTag("terminal-run"), enabled = loadedPrefs != null, onClick = { run(input); input = ""; keyboard?.hide() }) { Text("RUN") } })
                                if (!wide && !compactTerminal) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { defaultFunctions.forEachIndexed { i, command -> val configured = prefs[functionKeys[i]] ?: command; TextButton(onClick = { run(configured) }, contentPadding = PaddingValues(2.dp)) { Text("F${i+1} ${configured.take(8).uppercase()}", fontSize = 9.sp) } } }
                            }
                        }
                    }
                }
                if (!keyboardVisible && !compactTerminal) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("PHONE", "COMMS", "APPS", "CAMERA").forEachIndexed { index, label ->
                        if (index == 2 && separatingVertical) Spacer(Modifier.width(hingeGap))
                        val value = prefs[dockKeys(wide)[index]]
                        val selectedDockApp = apps.firstOrNull { it.packageName + "/" + it.className == value }
                        OutlinedButton(onClick = {
                            if (value != null) { if (selectedDockApp != null) launchTracked(selectedDockApp) else { dockEdit = index; dockEditWide = wide; page = "Applications" } }
                            else when (index) {
                                0 -> openOrNotify(context, Intent(Intent.ACTION_DIAL), "No phone app is available.")
                                1 -> openOrNotify(context, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING), "No messaging app is available.")
                                2 -> { page = "Applications"; dockEdit = -1 }
                                3 -> openOrNotify(context, Intent("android.media.action.STILL_IMAGE_CAMERA"), "No camera app is available.")
                            }
                        }, shape = RoundedCornerShape(5.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Line), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 5.dp), modifier = Modifier.weight(1f).padding(horizontal = 2.dp)) { Column(horizontalAlignment = Alignment.CenterHorizontally) { if (selectedDockApp != null) AppIcon(selectedDockApp, prefs[stringPreferencesKey("icon_${selectedDockApp.packageName}")], 20.dp, !wide && prefs[mobileAmberKey] == true) else Icon(listOf(Icons.Default.Phone, Icons.Default.Chat, Icons.Default.Apps, Icons.Default.CameraAlt)[index], contentDescription = null, modifier = Modifier.size(20.dp)); Text(selectedDockApp?.label ?: label, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
                    }
                }
            }
        }
        categoryEditing?.let { app -> AlertDialog(onDismissRequest = { categoryEditing = null }, title = { Text("Category: ${app.label}") }, text = { Column { OutlinedTextField(categoryName, { categoryName = it }, singleLine = true, label = { Text("Category name") }); TextButton(onClick = { scope.launch { context.store.edit { it.remove(stringPreferencesKey("icon_${app.packageName}")) } }; categoryEditing = null }) { Text("RESTORE ORIGINAL ICON") } } }, confirmButton = { TextButton(onClick = { scope.launch { context.store.edit { it[stringPreferencesKey("category_${app.packageName}")] = categoryName.trim() } }; categoryEditing = null }) { Text("SAVE") } }, dismissButton = { TextButton(onClick = { categoryEditing = null }) { Text("CANCEL") } }) }
        linuxRequest?.let { words ->
            AlertDialog(onDismissRequest = { linuxRequest = null }, title = { Text("Run in Termux?") }, text = { Text("Executable: ${words.first()}\nArguments: ${words.drop(1).joinToString(" ")}\n\nThis runs with your Termux account's access. Output will be returned when the command finishes if Termux supports it.") }, confirmButton = { TextButton(onClick = { val result = TermuxBridge.run(context, words, prefs[termuxDirectoryKey] ?: "~"); lines = (lines + result).takeLast(100); linuxRequest = null }) { Text("RUN IN TERMUX") } }, dismissButton = { TextButton(onClick = { linuxRequest = null }) { Text("CANCEL") } })
        }
        if (editingFunction >= 0) AlertDialog(onDismissRequest = { editingFunction = -1 }, title = { Text("Function key F${editingFunction + 1}") }, text = { OutlinedTextField(functionText, { functionText = it }, label = { Text("Native command") }, singleLine = true) }, confirmButton = { TextButton(onClick = { val i = editingFunction; if (functionText.isNotBlank()) scope.launch { context.store.edit { it[functionKeys[i]] = functionText.trim() } }; editingFunction = -1 }) { Text("SAVE") } }, dismissButton = { TextButton(onClick = { editingFunction = -1 }) { Text("CANCEL") } })
        if (showSettings) AlertDialog(onDismissRequest = { showSettings = false }, title = { Text("smART_OS SETTINGS", color = Amber) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("OBSIDIAN ACCENT", color = Amber)
                Row { listOf("amber", "orange", "champagne").forEach { accent -> TextButton(onClick = { scope.launch { context.store.edit { it[accentKey] = accent } } }, contentPadding = PaddingValues(3.dp)) { Text(accent.uppercase(), fontSize = 10.sp) } } }
                var customAccent by remember { mutableStateOf(prefs[accentKey]?.takeIf { it.startsWith("#") } ?: "#FFB32C") }
                OutlinedTextField(customAccent, { customAccent = it }, label = { Text("Custom accent #RRGGBB") }, isError = !customAccent.matches(Regex("#[0-9a-fA-F]{6}")), singleLine = true)
                TextButton(enabled = customAccent.matches(Regex("#[0-9a-fA-F]{6}")), onClick = { val chosen = customAccent; scope.launch { context.store.edit { it[accentKey] = chosen } } }) { Text("SET CUSTOM ACCENT") }
                Text("Text scale")
                Slider(value = prefs[fontScaleKey] ?: 1f, onValueChange = { v -> scope.launch { context.store.edit { it[fontScaleKey] = v } } }, valueRange = .8f..1.4f)
                Text("Interface density")
                Slider(value = prefs[densityScaleKey] ?: 1f, onValueChange = { v -> scope.launch { context.store.edit { it[densityScaleKey] = v } } }, valueRange = .8f..1.2f)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(prefs[terminalFontKey] ?: true, onCheckedChange = { checked -> scope.launch { context.store.edit { it[terminalFontKey] = checked } } }); Text("Monospaced terminal") }
                Text("Application icon size")
                Slider(value = prefs[appIconSizeKey] ?: 42f, onValueChange = { v -> scope.launch { context.store.edit { it[appIconSizeKey] = v } } }, valueRange = 32f..64f)
                Text("Canvas", color = Amber)
                TextButton(onClick = { showSettings = false; bannerPicker.launch(arrayOf("image/*")) }) { Text("Choose mobile banner") }
                TextButton(onClick = { showSettings = false; page = "__wide_pick"; bannerPicker.launch(arrayOf("image/*")) }) { Text("Choose workstation banner") }
                var presetName by remember { mutableStateOf("") }
                val activeArtwork = prefs[if (workstationActive) wideBanner else mobileBanner]
                OutlinedTextField(presetName, { presetName = it }, label = { Text("Canvas preset name") }, singleLine = true)
                TextButton(enabled = activeArtwork != null && presetName.isNotBlank(), onClick = { val entry = JSONObject().put("name", presetName.trim()).put("uri", activeArtwork).put("brightness", prefs[canvasFloatKey(workstationActive, "brightness")] ?: prefs[canvasBrightnessKey] ?: 1f).put("x", prefs[canvasFloatKey(workstationActive, "x")] ?: prefs[canvasPositionKey] ?: 0f).put("y", prefs[canvasFloatKey(workstationActive, "y")] ?: 0f).put("mono", prefs[canvasFlagKey(workstationActive, "mono")] ?: prefs[canvasMonoKey] ?: false).put("overlay", prefs[canvasFlagKey(workstationActive, "overlay")] ?: prefs[canvasOverlayKey] ?: false).toString(); scope.launch { context.store.edit { p -> p[canvasPresetsKey] = (p[canvasPresetsKey] ?: emptySet()) + entry } }; presetName = "" }) { Text("SAVE ACTIVE BANNER AS PRESET") }
                (prefs[canvasPresetsKey] ?: emptySet()).sorted().forEach { saved ->
                    val preset = remember(saved) { runCatching { JSONObject(saved) }.getOrNull() }
                    if (preset != null) Row { TextButton(onClick = { val uri = preset.optString("uri"); val widePreset = workstationActive; val key = if (widePreset) wideBanner else mobileBanner; scope.launch { context.store.edit { p ->
                        p[key] = uri
                        if (preset.has("brightness")) p[canvasFloatKey(widePreset, "brightness")] = preset.optDouble("brightness", 1.0).toFloat().coerceIn(.2f, 1f)
                        if (preset.has("x")) p[canvasFloatKey(widePreset, "x")] = preset.optDouble("x", 0.0).toFloat().coerceIn(-1f, 1f)
                        if (preset.has("y")) p[canvasFloatKey(widePreset, "y")] = preset.optDouble("y", 0.0).toFloat().coerceIn(-1f, 1f)
                        if (preset.has("mono")) p[canvasFlagKey(widePreset, "mono")] = preset.optBoolean("mono")
                        if (preset.has("overlay")) p[canvasFlagKey(widePreset, "overlay")] = preset.optBoolean("overlay")
                    } } }, modifier = Modifier.weight(1f)) { Text("USE ${preset.optString("name")}") }; TextButton(onClick = { scope.launch { context.store.edit { p -> p[canvasPresetsKey] = (p[canvasPresetsKey] ?: emptySet()) - saved } } }) { Text("REMOVE") } }
                }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(prefs[mobileAmberKey] ?: false, onCheckedChange = { checked -> scope.launch { context.store.edit { it[mobileAmberKey] = checked } } }); Text("Amber-tint mobile artwork and app icons") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(prefs[scanlineKey] ?: false, onCheckedChange = { checked -> scope.launch { context.store.edit { it[scanlineKey] = checked } } }); Text("Scanlines") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(prefs[glowKey] ?: false, onCheckedChange = { checked -> scope.launch { context.store.edit { it[glowKey] = checked } } }); Text("Terminal phosphor glow") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(prefs[cursorKey] ?: true, onCheckedChange = { checked -> scope.launch { context.store.edit { it[cursorKey] = checked } } }); Text("Animate cursor") }
                Text("Cursor animation intensity (zero disables it)")
                Slider(value = prefs[animationIntensityKey] ?: 1f, onValueChange = { v -> scope.launch { context.store.edit { it[animationIntensityKey] = v } } }, valueRange = 0f..1f)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(prefs[canvasFlagKey(workstationActive, "overlay")] ?: prefs[canvasOverlayKey] ?: false, onCheckedChange = { checked -> val key = canvasFlagKey(workstationActive, "overlay"); scope.launch { context.store.edit { it[key] = checked } } }); Text("Clock overlay on artwork") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(prefs[canvasFlagKey(workstationActive, "mono")] ?: prefs[canvasMonoKey] ?: false, onCheckedChange = { checked -> val key = canvasFlagKey(workstationActive, "mono"); scope.launch { context.store.edit { it[key] = checked } } }); Text("Amber artwork") }
                Text("${if (workstationActive) "Workstation" else "Mobile"} artwork brightness")
                Slider(value = prefs[canvasFloatKey(workstationActive, "brightness")] ?: prefs[canvasBrightnessKey] ?: 1f, onValueChange = { v -> val key = canvasFloatKey(workstationActive, "brightness"); scope.launch { context.store.edit { it[key] = v } } }, valueRange = .2f..1f)
                Text("Artwork horizontal position")
                Slider(value = prefs[canvasFloatKey(workstationActive, "x")] ?: prefs[canvasPositionKey] ?: 0f, onValueChange = { v -> val key = canvasFloatKey(workstationActive, "x"); scope.launch { context.store.edit { it[key] = v } } }, valueRange = -1f..1f)
                Text("Artwork vertical position")
                Slider(value = prefs[canvasFloatKey(workstationActive, "y")] ?: 0f, onValueChange = { v -> val key = canvasFloatKey(workstationActive, "y"); scope.launch { context.store.edit { it[key] = v } } }, valueRange = -1f..1f)
                Text("Layout mode: ${prefs[displayModeKey] ?: "auto"}", color = Amber)
                Row { listOf("auto", "mobile", "workstation").forEach { mode -> TextButton(onClick = { scope.launch { context.store.edit { it[displayModeKey] = mode } } }, contentPadding = PaddingValues(3.dp)) { Text(mode.uppercase(), fontSize = 10.sp) } } }
                Text("Function shortcuts", color = Amber)
                defaultFunctions.forEachIndexed { i, default -> TextButton(onClick = { editingFunction = i; functionText = prefs[functionKeys[i]] ?: default; showSettings = false }) { Text("F${i + 1}: ${prefs[functionKeys[i]] ?: default}") } }
                Text("${if (workstationActive) "Workstation" else "Mobile"} dock: choose an app for each position", color = Amber)
                listOf("PHONE", "COMMS", "APPS", "CAMERA").forEachIndexed { i, label -> TextButton(onClick = { dockEdit = i; dockEditWide = workstationActive; query = ""; page = "Applications"; showSettings = false }) { Text("Set $label") } }
                TextButton(onClick = { scope.launch { context.store.edit { p -> dockKeys(workstationActive).forEach { p.remove(it) } } } }) { Text("Restore default dock") }
                TextButton(onClick = { openOrNotify(context, Intent(Settings.ACTION_HOME_SETTINGS), "Home app settings are unavailable.") }) { Text("Change default home app") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(prefs[termuxEnabledKey] ?: false, onCheckedChange = { enabled -> scope.launch { context.store.edit { it[termuxEnabledKey] = enabled } } }); Text("Enable Termux command requests") }
                var directoryText by remember { mutableStateOf(prefs[termuxDirectoryKey] ?: "~") }
                OutlinedTextField(directoryText, { directoryText = it }, label = { Text("Termux working directory (~/…)") }, isError = !TerminalCore.validWorkingDirectory(directoryText), singleLine = true)
                TextButton(enabled = TerminalCore.validWorkingDirectory(directoryText), onClick = { val saved = directoryText; scope.launch { context.store.edit { it[termuxDirectoryKey] = saved } } }) { Text("SAVE WORKING DIRECTORY") }
                Text("Termux requests require permission in Android settings and allow-external-apps in Termux. Each request asks for confirmation. Results return after the command finishes when supported.", fontSize = 12.sp)
                TextButton(onClick = { openOrNotify(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")), "App permissions are unavailable.") }) { Text("Open Android app permissions") }
                Text("Configure weather and AI connections in their panels. Internet access is optional.", fontSize = 12.sp)
            }
        }, confirmButton = { TextButton(onClick = { showSettings = false }) { Text("CLOSE") } })
    }
    }
}

@Composable private fun PanelBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) { CompositionLocalProvider(LocalContentColor provides Cream) { Column(modifier.border(1.dp, Line, RoundedCornerShape(5.dp)).background(Panel).padding(10.dp), content = content) } }
@Composable private fun Clock(compact: Boolean = false) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    Column(Modifier.fillMaxWidth().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now)), color = MaterialTheme.colorScheme.primary, fontSize = if (compact) 16.sp else 28.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Text(SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(now)).uppercase(), color = Cream, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }
}
@Composable private fun Banner(uri: String?, wide: Boolean, scanlines: Boolean, monochrome: Boolean, brightness: Float, position: Float, verticalPosition: Float, overlay: Boolean) {
    val context = LocalContext.current
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) { uri?.let { raw -> runCatching {
            val image = Uri.parse(raw)
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(image)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = generateSequence(1) { it * 2 }.first { bounds.outWidth / it <= 1800 && bounds.outHeight / it <= 1000 } }
            context.contentResolver.openInputStream(image)?.use { android.graphics.BitmapFactory.decodeStream(it, null, options)?.asImageBitmap() }
        }.getOrNull() } }
    }
    Box(Modifier.fillMaxWidth().height(if (wide) 125.dp else 112.dp).padding(top = 6.dp).border(1.dp, Line, RoundedCornerShape(5.dp)).background(Panel), contentAlignment = Alignment.Center) {
        bitmap?.let { picture -> Image(picture, contentDescription = "Your banner artwork", modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop, alignment = androidx.compose.ui.BiasAlignment(position, verticalPosition), colorFilter = if (monochrome) amberImageFilter() else null, alpha = brightness) }
        if (bitmap == null) Image(painter = androidx.compose.ui.res.painterResource(R.drawable.default_canvas), contentDescription = "Retro-futurist city at sunset", modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop, colorFilter = if (monochrome) amberImageFilter() else null, alpha = brightness)
        if (overlay) Clock()
        if (scanlines) Canvas(Modifier.fillMaxSize()) { var y = 0f; while (y < size.height) { drawLine(Color.Black.copy(alpha = .24f), androidx.compose.ui.geometry.Offset(0f,y), androidx.compose.ui.geometry.Offset(size.width,y), 1f); y += 4.dp.toPx() } }
    }
}

private fun amberImageFilter() = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
    androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(.299f,.587f,.114f,0f,0f, .209f,.411f,.080f,0f,0f, .036f,.070f,.014f,0f,0f, 0f,0f,0f,1f,0f))
)

@Composable private fun AppIcon(app: AppEntry, customUri: String?, size: Dp, monochrome: Boolean = false) {
    val context = LocalContext.current
    val icon by produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, app.packageName, app.className, customUri) {
        value = withContext(Dispatchers.IO) {
            val custom = customUri?.let { raw -> runCatching {
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(Uri.parse(raw))?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = generateSequence(1) { it * 2 }.first { bounds.outWidth / it <= 200 && bounds.outHeight / it <= 200 } }
                context.contentResolver.openInputStream(Uri.parse(raw))?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts)?.asImageBitmap() }
            }.getOrNull() }
            custom ?: runCatching { context.packageManager.getActivityIcon(ComponentName(app.packageName, app.className)).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(size), colorFilter = if (monochrome) amberImageFilter() else null) }
}
