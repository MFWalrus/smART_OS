package com.smartos.launcher.workspace

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import androidx.compose.foundation.Image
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable fun SpacesScreen(openCommand: (String) -> Unit, openFolder: (String) -> Unit, openName: String = "", onNameHandled: () -> Unit = {}, openId: Long = -1, onIdHandled: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { WorkspaceStore.get(context).spaces() }
    val loadedSpaces by produceState<List<Space>?>(initialValue = null, dao) { dao.observe().collect { value = it } }
    val spaces = loadedSpaces ?: emptyList()
    var selectedId by rememberSaveable { mutableLongStateOf(-1) }
    var newName by rememberSaveable { mutableStateOf("") }
    var openFeedback by remember { mutableStateOf("") }
    var pickerFeedback by remember { mutableStateOf("") }
    LaunchedEffect(openName, loadedSpaces) { if (openName.isNotBlank() && loadedSpaces != null) { val match = spaces.firstOrNull { it.name.equals(openName, true) }; if (match == null) openFeedback = "Space not found: $openName" else { selectedId = match.id; openFeedback = "" }; onNameHandled() } }
    LaunchedEffect(openId, loadedSpaces) { if (openId >= 0 && loadedSpaces != null) { val match = spaces.firstOrNull { it.id == openId }; if (match == null) openFeedback = "Space is no longer available." else { selectedId = match.id; openFeedback = "" }; onIdHandled() } }
    val selected = spaces.firstOrNull { it.id == selectedId }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = selectedId
        if (uri != null && id >= 0) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.onSuccess {
                val displayName = DocumentFile.fromSingleUri(context, uri)?.name ?: "File"
                scope.launch { dao.insertLink(SpaceLink(spaceId = id, label = displayName, target = "uri:$uri")) }
                pickerFeedback = ""
            }.onFailure { pickerFeedback = "Could not retain file access: ${it.message}" }
        }
    }
    val artworkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = selectedId
        if (uri != null && id >= 0) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.onSuccess {
                scope.launch { dao.insertLink(SpaceLink(spaceId = id, label = "Artwork", target = "art:$uri")) }
                pickerFeedback = ""
            }.onFailure { pickerFeedback = "Could not retain artwork access: ${it.message}" }
        }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val id = selectedId
        if (uri != null && id >= 0) {
            runCatching {
                try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION); true }
                catch (_: SecurityException) { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); false }
            }.onSuccess { writable ->
                val displayName = DocumentFile.fromTreeUri(context, uri)?.name ?: "Folder"
                scope.launch { dao.insertLink(SpaceLink(spaceId = id, label = displayName, target = "folder:$uri")) }
                pickerFeedback = if (writable) "" else "Folder access is read-only."
            }.onFailure { pickerFeedback = "Could not retain folder access: ${it.message}" }
        }
    }
    if (selected == null) {
        Column(Modifier.fillMaxSize().padding(8.dp)) {
            Text("smART SPACES // PROJECT WORKSPACES", style = MaterialTheme.typography.titleMedium)
            if (openFeedback.isNotBlank()) Text(openFeedback, color = MaterialTheme.colorScheme.error)
            Row { OutlinedTextField(newName, { newName = it }, Modifier.weight(1f), label = { Text("New space") }, singleLine = true); TextButton(onClick = { val name = newName.trim(); if (name.isNotEmpty()) { scope.launch { selectedId = dao.insert(Space(name = name, position = (spaces.maxOfOrNull { it.position } ?: -1) + 1)) }; newName = "" } }) { Text("ADD") } }
            LazyColumn { items(spaces, key = { it.id }) { space ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { selectedId = space.id }, modifier = Modifier.weight(1f)) { Text(space.name) }
                    TextButton(onClick = { val index = spaces.indexOf(space); if (index > 0) scope.launch { val other = spaces[index - 1]; dao.update(space.copy(position = other.position)); dao.update(other.copy(position = space.position)) } }) { Text("↑") }
                    TextButton(onClick = { val index = spaces.indexOf(space); if (index < spaces.lastIndex) scope.launch { val other = spaces[index + 1]; dao.update(space.copy(position = other.position)); dao.update(other.copy(position = space.position)) } }) { Text("↓") }
                }
            } }
        }
    } else {
        val links by dao.links(selected.id).collectAsState(initial = emptyList())
        var name by rememberSaveable(selected.id) { mutableStateOf(selected.name) }
        var notes by rememberSaveable(selected.id) { mutableStateOf(selected.notes) }
        var label by rememberSaveable(selected.id) { mutableStateOf("") }
        var target by rememberSaveable(selected.id) { mutableStateOf("") }
        var confirmDelete by remember { mutableStateOf(false) }
        var feedback by remember { mutableStateOf("") }
        Column(Modifier.fillMaxSize().padding(8.dp)) {
            Row { TextButton(onClick = { selectedId = -1 }) { Text("← SPACES") }; TextButton(onClick = { if (name.isNotBlank()) scope.launch { dao.update(selected.copy(name = name.trim(), notes = notes)) } }) { Text("SAVE") }; TextButton(onClick = { confirmDelete = true }) { Text("DELETE") } }
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
            OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth().height(110.dp), label = { Text("Notes") })
            if (feedback.isNotEmpty()) Text(feedback, color = MaterialTheme.colorScheme.error)
            if (pickerFeedback.isNotEmpty()) Text(pickerFeedback, color = MaterialTheme.colorScheme.error)
            Text("LINKS // website URL, file or native command")
            Row { TextButton(onClick = { filePicker.launch(arrayOf("*/*")) }) { Text("ADD FILE") }; TextButton(onClick = { folderPicker.launch(null) }) { Text("ADD FOLDER") }; TextButton(onClick = { artworkPicker.launch(arrayOf("image/*")) }) { Text("ADD ART") } }
            links.firstOrNull { it.target.startsWith("art:") }?.let { WorkspaceArtwork(it.target.removePrefix("art:")) }
            Row { OutlinedTextField(label, { label = it }, Modifier.weight(1f), label = { Text("Label") }, singleLine = true); OutlinedTextField(target, { target = it }, Modifier.weight(2f), label = { Text("https://… or command") }, singleLine = true) }
            TextButton(onClick = { if (label.isNotBlank() && target.isNotBlank()) { scope.launch { dao.insertLink(SpaceLink(spaceId = selected.id, label = label.trim(), target = target.trim())) }; label = ""; target = "" } }) { Text("ADD LINK") }
            LazyColumn(Modifier.weight(1f)) { items(links, key = { it.id }) { link -> Row { TextButton(onClick = { if (link.target.startsWith("https://") || link.target.startsWith("http://")) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.target))) }.onFailure { feedback = "Could not open this website." } } else if (link.target.startsWith("folder:")) { openFolder(link.target.removePrefix("folder:")) } else if ((link.target.startsWith("uri:") || link.target.startsWith("art:"))) { runCatching { val uri = Uri.parse(link.target.substringAfter(':')); context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, context.contentResolver.getType(uri) ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }.onFailure { feedback = "Cannot open file; access may have been revoked." } } else openCommand(link.target) }, modifier = Modifier.weight(1f)) { Text(link.label) }; TextButton(onClick = { val i = links.indexOf(link); if (i > 0) scope.launch { dao.swapLinks(link, links[i - 1]) } }) { Text("↑") }; TextButton(onClick = { val i = links.indexOf(link); if (i < links.lastIndex) scope.launch { dao.swapLinks(link, links[i + 1]) } }) { Text("↓") }; TextButton(onClick = { scope.launch { dao.deleteLink(link) } }) { Text("REMOVE") } } } }
        }
        if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete ${selected.name}?") }, text = { Text("This removes the workspace, its notes and links.") }, confirmButton = { TextButton(onClick = { scope.launch { dao.delete(selected); selectedId = -1 }; confirmDelete = false }) { Text("DELETE") } }, dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("CANCEL") } })
    }
}

@Composable private fun WorkspaceArtwork(raw: String) {
    val context = LocalContext.current
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, raw) {
        value = withContext(Dispatchers.IO) { runCatching {
            val uri = Uri.parse(raw)
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = generateSequence(1) { it * 2 }.first { bounds.outWidth / it <= 1000 && bounds.outHeight / it <= 500 } }
            context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts)?.asImageBitmap() }
        }.getOrNull() }
    }
    image?.let { Image(it, contentDescription = "Workspace artwork", modifier = Modifier.fillMaxWidth().height(100.dp), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
}
