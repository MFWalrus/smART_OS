package com.smartos.launcher.files

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONObject
import org.json.JSONArray
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.documentfile.provider.DocumentFile

@Composable fun FilesScreen(openFolder: String = "", onFolderHandled: () -> Unit = {}) {
    val context = LocalContext.current
    val storage = remember { context.getSharedPreferences("files", 0) }
    var tree by remember { mutableStateOf(storage.getString("tree", null)) }
    var stack by rememberSaveable { mutableStateOf(listOfNotNull(tree)) }
    var favoriteDirs by remember { mutableStateOf(storage.getStringSet("favorite_dirs", emptySet())?.toSet() ?: emptySet()) }
    var showFavorites by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<DocumentFile>?>(null) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(query, stack) { searchResults = null }
    var renameUri by remember { mutableStateOf<String?>(null) }
    var deleteUri by remember { mutableStateOf<String?>(null) }
    var filename by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var clipboard by remember { mutableStateOf<String?>(null) }
    var moveSource by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                try {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    true
                } catch (_: SecurityException) {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    false
                }
            }.onSuccess { writable ->
                tree = uri.toString(); stack = listOf(uri.toString()); storage.edit().putString("tree", tree).apply()
                feedback = if (writable) "" else "Folder access is read-only."
            }.onFailure { feedback = "Could not keep access: ${it.message}" }
        }
    }
    LaunchedEffect(openFolder) { if (openFolder.isNotBlank()) { tree = openFolder; stack = listOf(openFolder); storage.edit().putString("tree", openFolder).apply(); onFolderHandled() } }
    val current = remember(stack, revision) { stack.lastOrNull()?.let { raw -> runCatching { if (stack.size == 1) DocumentFile.fromTreeUri(context, Uri.parse(raw)) else DocumentFile.fromSingleUri(context, Uri.parse(raw)) }.getOrNull() } }
    val listing by produceState<Result<List<DocumentFile>>?>(initialValue = null, tree, stack, revision) {
        value = null
        val activeTree = tree
        val activeStack = stack
        val activeCurrent = current
        value = withContext(Dispatchers.IO) { runCatching {
            if (activeTree == null) emptyList() else {
                requireNotNull(activeCurrent) { "Folder access is unavailable" }
                val root = Uri.parse(activeTree)
                val docId = if (activeStack.size == 1) DocumentsContract.getTreeDocumentId(root) else DocumentsContract.getDocumentId(Uri.parse(activeStack.last()))
                val uri = DocumentsContract.buildChildDocumentsUriUsingTree(root, docId)
                val found = mutableListOf<DocumentFile>()
                context.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { cursor ->
                    while (cursor.moveToNext()) DocumentFile.fromSingleUri(context, DocumentsContract.buildDocumentUriUsingTree(root, cursor.getString(0)))?.let(found::add)
                } ?: error("The storage provider could not list this folder")
                found.sortedWith(compareByDescending<DocumentFile> { it.isDirectory }.thenBy { it.name?.lowercase() })
            }
        } }
    }
    val children = listing?.getOrNull() ?: emptyList()
    Column(Modifier.fillMaxSize().padding(8.dp)) {
        Row {
            TextButton(onClick = { picker.launch(null) }) { Text("CHOOSE FOLDER") }
            if (stack.size > 1) TextButton(onClick = { stack = stack.dropLast(1) }) { Text("← UP") }
            if (tree != null && current != null) TextButton(onClick = { val saved = JSONObject().put("root", tree).put("folder", stack.last()).put("name", current.name ?: "Folder").toString(); favoriteDirs = favoriteDirs + saved; storage.edit().putStringSet("favorite_dirs", favoriteDirs).apply(); feedback = "Folder saved to favorites." }) { Text("☆") }
            Box { TextButton(onClick = { showFavorites = true }) { Text("FAVORITES") }; DropdownMenu(expanded = showFavorites, onDismissRequest = { showFavorites = false }) { favoriteDirs.forEach { entry -> runCatching { JSONObject(entry) }.getOrNull()?.let { item -> DropdownMenuItem(text = { Text(item.optString("name", "Folder")) }, onClick = { val root = item.optString("root"); val folder = item.optString("folder"); tree = root; stack = if (root == folder) listOf(root) else listOf(root, folder); storage.edit().putString("tree", root).apply(); showFavorites = false }) } }; if (favoriteDirs.isNotEmpty()) DropdownMenuItem(text = { Text("Clear favorites") }, onClick = { favoriteDirs = emptySet(); storage.edit().putStringSet("favorite_dirs", emptySet()).apply(); showFavorites = false }) } }
            if (clipboard != null && current != null) TextButton(onClick = {
                val sourceUri = clipboard!!
                val destUri = current.uri
                val destTree = tree!!
                val destinationIsRoot = stack.size == 1
                val shouldMove = moveSource
                scope.launch {
                    val result = withContext(Dispatchers.IO) { runCatching {
                        val root = Uri.parse(destTree)
                        val docId = if (destinationIsRoot) DocumentsContract.getTreeDocumentId(root) else DocumentsContract.getDocumentId(destUri)
                        val parent = DocumentsContract.buildDocumentUriUsingTree(root, docId)
                        SafeCopy.copy(context, Uri.parse(sourceUri), parent, shouldMove)
                    } }
                    feedback = result.getOrElse { "Copy or move failed. Check the destination for a partial item: ${it.message}" }; clipboard = null; searchResults = null; revision++
                }
            }) { Text(if (moveSource) "MOVE HERE" else "PASTE") }
        }
        if (stack.isEmpty()) Text("Choose a folder to browse")
        else Row(Modifier.horizontalScroll(rememberScrollState())) {
            stack.forEachIndexed { index, raw ->
                val label = remember(raw) { runCatching { (if (index == 0) DocumentFile.fromTreeUri(context, Uri.parse(raw)) else DocumentFile.fromSingleUri(context, Uri.parse(raw)))?.name ?: "Folder" }.getOrDefault("Folder") }
                TextButton(onClick = { stack = stack.take(index + 1); query = "" }) { Text(if (index == 0) label else "/ $label", maxLines = 1) }
            }
        }
        if (feedback.isNotBlank()) Text(feedback, color = MaterialTheme.colorScheme.error)
        if (listing == null && current != null) Text("Loading folder…")
        listing?.exceptionOrNull()?.let { error -> Row { Text("Cannot list folder: ${error.message ?: "provider error"}", Modifier.weight(1f), color = MaterialTheme.colorScheme.error); TextButton(onClick = { revision++ }) { Text("RETRY") } } }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search files") }, singleLine = true)
        TextButton(enabled = !searching && query.isNotBlank() && current != null, onClick = {
            val root = current!!.uri; val searchText = query; val startingStack = stack; searching = true
            scope.launch {
                val result = withContext(Dispatchers.IO) { runCatching { FileSearch.find(context, root, searchText) } }
                if (query == searchText && stack == startingStack) {
                    searchResults = result.getOrNull()?.files
                    feedback = result.fold({ if (it.truncated) "Search stopped after 1,000 items." else "Found ${it.files.size} items." }, { "Search failed: ${it.message}" })
                }
                searching = false
            }
        }) { Text(if (searching) "SEARCHING…" else "SEARCH SUBFOLDERS") }
        LazyColumn { items(searchResults ?: if (query.isBlank()) children else children.filter { (it.name ?: "").contains(query, true) }, key = { it.uri.toString() }) { file ->
            Row(Modifier.fillMaxWidth()) {
                if (file.type?.startsWith("image/") == true) FileThumbnail(file.uri)
                TextButton(modifier = Modifier.weight(1f), onClick = {
                    if (file.isDirectory) { stack = stack + file.uri.toString(); query = "" }
                    else runCatching { context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(file.uri, file.type ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }.onSuccess {
                        val prior = runCatching { JSONArray(storage.getString("recent_files", "[]")) }.getOrDefault(JSONArray())
                        val entries = mutableListOf(JSONObject().put("name", file.name ?: "File").put("uri", file.uri.toString()))
                        for (i in 0 until prior.length()) { val obj = prior.optJSONObject(i) ?: continue; if (obj.optString("uri") != file.uri.toString()) entries.add(obj) }
                        storage.edit().putString("recent_files", JSONArray(entries.take(10)).toString()).apply()
                    }.onFailure { feedback = "No app could open this file." }
                }) { Text((if (file.isDirectory) "▸ " else "• ") + (file.name ?: "Untitled"), maxLines = 1) }
                var menuOpen by remember(file.uri) { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menuOpen = true }) { Text("⋮") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Share") }, onClick = { menuOpen = false; runCatching { val send = Intent(Intent.ACTION_SEND).setType(file.type ?: "*/*").putExtra(Intent.EXTRA_STREAM, file.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); context.startActivity(Intent.createChooser(send, "Share")) }.onFailure { feedback = "Unable to share this item." } })
                        DropdownMenuItem(text = { Text("Copy") }, onClick = { menuOpen = false; clipboard = file.uri.toString(); moveSource = false; feedback = "Copy selected. Open a destination and tap PASTE." })
                        DropdownMenuItem(text = { Text("Move") }, onClick = { menuOpen = false; clipboard = file.uri.toString(); moveSource = true; feedback = "Move selected. Open a destination and tap MOVE HERE." })
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; renameUri = file.uri.toString(); filename = file.name ?: "" })
                        DropdownMenuItem(text = { Text("Delete") }, onClick = { menuOpen = false; deleteUri = file.uri.toString() })
                    }
                }
            }
        } }
    }
    renameUri?.let { raw -> AlertDialog(onDismissRequest = { renameUri = null }, title = { Text("Rename") }, text = { OutlinedTextField(filename, { filename = it }, singleLine = true) }, confirmButton = { TextButton(enabled = filename.isNotBlank(), onClick = {
        val desiredName = filename.trim()
        renameUri = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { DocumentsContract.renameDocument(context.contentResolver, Uri.parse(raw), desiredName) != null } }
            feedback = result.fold({ if (it) "Renamed." else "Rename failed." }, { "Rename failed: ${it.message ?: "provider error"}" })
            searchResults = null
            revision++
        }
    }) { Text("SAVE") } }, dismissButton = { TextButton(onClick = { renameUri = null }) { Text("CANCEL") } }) }
    deleteUri?.let { raw -> AlertDialog(onDismissRequest = { deleteUri = null }, title = { Text("Delete this item?") }, text = { Text("Deletion is handled by the selected storage provider and may be permanent.") }, confirmButton = { TextButton(onClick = {
        deleteUri = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(raw)) } }
            feedback = result.fold({ if (it) "Deleted." else "Delete failed." }, { "Delete failed: ${it.message ?: "provider error"}" })
            searchResults = null
            revision++
        }
    }) { Text("DELETE") } }, dismissButton = { TextButton(onClick = { deleteUri = null }) { Text("CANCEL") } }) }
}

@Composable private fun FileThumbnail(uri: Uri) {
    val context = LocalContext.current
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) { runCatching {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = generateSequence(1) { it * 2 }.first { bounds.outWidth / it <= 150 && bounds.outHeight / it <= 150 } }
            context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts)?.asImageBitmap() }
        }.getOrNull() }
    }
    image?.let { Image(it, contentDescription = null, modifier = Modifier.size(44.dp)) }
}
