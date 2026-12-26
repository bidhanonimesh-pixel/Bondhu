package com.bondhu.agent.ui.files

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.R
import com.bondhu.agent.data.files.FileEntry
import com.bondhu.agent.data.files.FileStore
import com.bondhu.agent.ui.common.SectionTitle
import com.bondhu.agent.ui.theme.LocalBondhuGradients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SortMode { DATE, SIZE, NAME }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilesScreen() {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as BondhuApplication).container }
    val store: FileStore = container.fileStore
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    var currentRef by remember { mutableStateOf(store.appRootRef()) }
    var currentName by remember { mutableStateOf("Bondhu") }
    var entries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var gallery by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SortMode.DATE) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<FileEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<FileEntry?>(null) }
    var renameTarget by remember { mutableStateOf<FileEntry?>(null) }
    var renameText by remember { mutableStateOf("") }
    var newFolderOpen by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    val safRoots = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(Unit) {
        val stored = withContext(Dispatchers.IO) {
            container.settingsRepository.settings.first().safRoots
        }
        val persisted = context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri.toString() }
        stored.forEach { (ref, name) ->
            if (persisted.contains(ref)) {
                safRoots[ref] = name
            } else {
                message = context.getString(R.string.files_saf_lost, name)
            }
        }
    }

    val pickFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            val kept = runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }.isSuccess
            val name = store.displayName(uri) ?: "Picked folder"
            if (kept) {
                safRoots[uri.toString()] = name
                scope.launch {
                    withContext(Dispatchers.IO) {
                        container.settingsRepository.setSafRoots(safRoots.toMap())
                    }
                }
            } else {
                message = context.getString(R.string.files_saf_not_kept)
            }
            currentRef = uri.toString()
            currentName = name
            refreshKey++
        }
    }

    LaunchedEffect(currentRef, refreshKey, sort, query) {
        val result = withContext(Dispatchers.IO) {
            if (query.isNotBlank()) {
                store.search(query, currentRef)
            } else {
                store.list(currentRef)
            }
        }
        entries = when (sort) {
            SortMode.DATE -> result.entries.sortedWith(compareBy({ !it.isDirectory }, { -it.modified }))
            SortMode.SIZE -> result.entries.sortedWith(compareBy({ !it.isDirectory }, { -it.size }))
            SortMode.NAME -> result.entries.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        }
        if (!result.ok) message = result.message
        val images = withContext(Dispatchers.IO) { store.list(store.joinApp("images")) }
        gallery = images.entries.filter { it.mime.startsWith("image/") }.sortedByDescending { it.modified }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(LocalBondhuGradients.current.fresh))
                .padding(18.dp)
        ) {
            Column {
                Text(
                    text = currentName,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.files_count, entries.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = currentRef == store.appRootRef(),
                onClick = {
                    currentRef = store.appRootRef()
                    currentName = "Bondhu"
                    refreshKey++
                },
                label = { Text(stringResource(R.string.files_root_bondhu)) },
                shape = RoundedCornerShape(50)
            )
            safRoots.forEach { (ref, name) ->
                FilterChip(
                    selected = currentRef == ref,
                    onClick = {
                        currentRef = ref
                        currentName = name
                        refreshKey++
                    },
                    label = { Text(name, maxLines = 1) },
                    shape = RoundedCornerShape(50)
                )
            }
            AssistChip(
                onClick = { pickFolder.launch(null) },
                label = { Text(stringResource(R.string.files_add_folder)) }
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.files_search_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp)
            )
            IconButton(
                onClick = {
                    sort = when (sort) {
                        SortMode.DATE -> SortMode.SIZE
                        SortMode.SIZE -> SortMode.NAME
                        SortMode.NAME -> SortMode.DATE
                    }
                }
            ) {
                Icon(Icons.Rounded.Sort, contentDescription = stringResource(R.string.files_sort))
            }
        }
        Text(
            text = stringResource(
                when (sort) {
                    SortMode.DATE -> R.string.files_sort_date
                    SortMode.SIZE -> R.string.files_sort_size
                    SortMode.NAME -> R.string.files_sort_name
                }
            ),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant
        )

        message?.let { text ->
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.errorContainer),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { newFolderOpen = true }, shape = RoundedCornerShape(50)) {
                Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.files_new_folder))
            }
            OutlinedButton(
                onClick = {
                    query = ""
                    refreshKey++
                    message = null
                },
                shape = RoundedCornerShape(50)
            ) {
                Text(stringResource(R.string.files_refresh))
            }
        }

        if (gallery.isNotEmpty() && query.isBlank()) {
            SectionTitle(stringResource(R.string.files_gallery))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(gallery, key = { it.ref }) { image ->
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(scheme.surfaceVariant)
                            .clickable { preview = image }
                    ) {
                        ImageThumbnail(store = store, entry = image)
                    }
                }
            }
        }

        SectionTitle(stringResource(R.string.files_entries))
        if (entries.isEmpty()) {
            Text(
                text = stringResource(R.string.files_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant
            )
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                entries.forEachIndexed { index, entry ->
                    if (index > 0) HorizontalDivider(color = scheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (entry.isDirectory) {
                                    currentRef = entry.ref
                                    currentName = entry.name
                                    message = null
                                    query = ""
                                    refreshKey++
                                } else {
                                    preview = entry
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when {
                                entry.isDirectory -> Icons.Rounded.Folder
                                entry.mime.startsWith("image/") -> Icons.Rounded.Image
                                else -> Icons.Rounded.Description
                            },
                            contentDescription = null,
                            tint = if (entry.isDirectory) scheme.tertiary else scheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = if (entry.isDirectory) {
                                    stringResource(R.string.files_folder)
                                } else {
                                    "${formatSize(entry.size)} · ${entry.mime}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                val uri = store.shareUri(entry.ref)
                                if (uri == null) {
                                    message = "This file cannot be shared."
                                } else {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = entry.mime
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(share, entry.name))
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.files_share), modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                renameTarget = entry
                                renameText = entry.name
                            }
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.files_rename), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { deleteTarget = entry }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.files_delete),
                                tint = scheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.files_all_files_note),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
    }

    preview?.let { entry ->
        FilePreviewDialog(store = store, entry = entry, onDismiss = { preview = null })
    }

    deleteTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.files_delete_title)) },
            text = {
                Text(stringResource(R.string.files_delete_body, entry.name))
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { store.delete(entry.ref) }
                        message = if (result.ok) null else result.message
                        deleteTarget = null
                        refreshKey++
                    }
                }) { Text(stringResource(R.string.files_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.chat_dismiss))
                }
            }
        )
    }

    renameTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.files_rename)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.files_name)) }
                )
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { store.rename(entry.ref, renameText) }
                        message = if (result.ok) null else result.message
                        renameTarget = null
                        refreshKey++
                    }
                }) { Text(stringResource(R.string.personas_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.chat_dismiss))
                }
            }
        )
    }

    if (newFolderOpen) {
        AlertDialog(
            onDismissRequest = { newFolderOpen = false },
            title = { Text(stringResource(R.string.files_new_folder)) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.files_name)) }
                )
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            store.createFolder(currentRef, newFolderName)
                        }
                        message = if (result.ok) null else result.message
                        newFolderName = ""
                        newFolderOpen = false
                        refreshKey++
                    }
                }) { Text(stringResource(R.string.personas_save)) }
            },
            dismissButton = {
                TextButton(onClick = { newFolderOpen = false }) {
                    Text(stringResource(R.string.chat_dismiss))
                }
            }
        )
    }
}

@Composable
private fun ImageThumbnail(store: FileStore, entry: FileEntry) {
    val bitmap = remember(entry.ref, entry.modified) {
        store.readBytes(entry.ref)?.let { bytes ->
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }
    if (bitmap != null) {
        androidx.compose.foundation.Image(
            bitmap = bitmap,
            contentDescription = entry.name,
            modifier = Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop
        )
    } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
