package com.bondhu.agent.ui.files

import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.webkit.WebView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bondhu.agent.R
import com.bondhu.agent.data.files.FileEntry
import com.bondhu.agent.data.files.FileStore
import com.bondhu.agent.ui.markdown.MarkdownText
import java.io.File

@Composable
fun FilePreviewDialog(
    store: FileStore,
    entry: FileEntry,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${formatSize(entry.size)} · ${entry.pathLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                ) {
                    FilePreviewContent(store = store, entry = entry)
                }
                androidx.compose.material3.TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text(stringResource(R.string.chat_dismiss))
                }
            }
        }
    }
}

@Composable
fun FilePreviewContent(store: FileStore, entry: FileEntry) {
    val context = LocalContext.current
    val mime = entry.mime
    when {
        mime.startsWith("image/") -> {
            val bitmap = remember(entry.ref) {
                store.readBytes(entry.ref)?.let { bytes ->
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }
            }
            if (bitmap == null) {
                PreviewUnavailable(stringResource(R.string.preview_failed))
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = entry.name,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        mime == "text/html" -> {
            val html = remember(entry.ref) { store.readText(entry.ref, 500_000).message }
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.blockNetworkLoads = true
                        settings.domStorageEnabled = false
                        loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                    }
                }
            )
        }

        mime == "application/pdf" -> {
            PdfPreview(store = store, entry = entry)
        }

        mime == "text/markdown" -> {
            val text = remember(entry.ref) { store.readText(entry.ref, 300_000).message }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                Column(modifier = Modifier.padding(4.dp)) {
                    MarkdownText(text = text, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        mime.startsWith("text/") || mime == "application/json" -> {
            val text = remember(entry.ref) { store.readText(entry.ref, 300_000).message }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        else -> {
            PreviewUnavailable(
                stringResource(R.string.preview_unsupported, mime)
            )
        }
    }
}

@Composable
private fun PreviewUnavailable(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp)
            .padding(16.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PdfPreview(store: FileStore, entry: FileEntry) {
    val context = LocalContext.current
    val pages = remember(entry.ref) {
        runCatching {
            val bytes = store.readBytes(entry.ref) ?: return@runCatching emptyList()
            val temp = File(context.cacheDir, "preview_${entry.name.hashCode()}.pdf")
            temp.writeBytes(bytes)
            val descriptor = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(descriptor)
            val bitmaps = (0 until renderer.pageCount.coerceAtMost(12)).map { index ->
                val page = renderer.openPage(index)
                val bitmap = android.graphics.Bitmap.createBitmap(
                    page.width * 2,
                    page.height * 2,
                    android.graphics.Bitmap.Config.ARGB_8888
                )
                bitmap.eraseColor(android.graphics.Color.WHITE)
                page.render(
                    bitmap,
                    null,
                    null,
                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                )
                page.close()
                bitmap.asImageBitmap()
            }
            renderer.close()
            descriptor.close()
            bitmaps
        }.getOrDefault(emptyList())
    }

    if (pages.isEmpty()) {
        PreviewUnavailable(stringResource(R.string.preview_failed))
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            pages.forEach { image ->
                Image(
                    bitmap = image,
                    contentDescription = entry.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                )
            }
        }
    }
}

fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> "0 B"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format("%.1f MB", bytes / 1024.0 / 1024.0)
}
