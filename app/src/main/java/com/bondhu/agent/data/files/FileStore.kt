package com.bondhu.agent.data.files

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import java.io.File

data class FileEntry(
    val ref: String,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val modified: Long,
    val mime: String,
    val pathLabel: String
)

data class FsResult(
    val ok: Boolean,
    val message: String,
    val entry: FileEntry? = null,
    val entries: List<FileEntry> = emptyList()
)

/**
 * One file store for the app folder, SAF folders the user picked, and shared storage
 * when All-files access is granted. Every result is what the disk actually said.
 */
class FileStore(private val context: Context) {

    val appRoot: File = File(context.filesDir, "documents").apply { mkdirs() }

    private val recent = java.util.Collections.synchronizedList(mutableListOf<FileEntry>())

    fun drainCreated(): List<FileEntry> {
        val copy = synchronized(recent) { recent.toList() }
        synchronized(recent) { recent.clear() }
        return copy
    }

    fun appRootRef(): String = "app:"

    fun joinApp(relative: String): String = "app:" + relative.trimStart('/')

    fun isSaf(ref: String): Boolean = ref.startsWith("content://")

    fun mimeOf(name: String): String {
        val extension = name.substringAfterLast('.', "").lowercase()
        return when (extension) {
            "md", "markdown" -> "text/markdown"
            "html", "htm" -> "text/html"
            "json" -> "application/json"
            "csv" -> "text/csv"
            "txt" -> "text/plain"
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
        }
    }

    fun isImage(entry: FileEntry): Boolean = entry.mime.startsWith("image/")

    private fun safeAppFile(relative: String): File? {
        val cleaned = relative.trim().trimStart('/').ifBlank { return appRoot }
        val file = File(appRoot, cleaned)
        val rootPath = appRoot.canonicalPath
        val targetPath = runCatching { file.canonicalPath }.getOrNull() ?: return null
        return if (targetPath == rootPath || targetPath.startsWith("$rootPath/")) file else null
    }

    private fun absFile(ref: String): File? {
        if (!Environment.isExternalStorageManager()) return null
        return File(ref)
    }

    fun entryOf(ref: String): FileEntry? = when {
        ref.startsWith("app:") -> safeAppFile(ref.removePrefix("app:"))?.let { describeApp(it, ref) }
        isSaf(ref) -> safDocument(ref)?.let { describeSaf(it, ref) }
        ref.startsWith("/") -> absFile(ref)?.let { describeApp(it, ref) }
        else -> safeAppFile(ref)?.let { describeApp(it, joinApp(ref)) }
    }

    private fun describeApp(file: File, ref: String): FileEntry = FileEntry(
        ref = if (ref.startsWith("app:") || ref.startsWith("/")) ref else joinApp(ref),
        name = if (file == appRoot) "Bondhu" else file.name,
        isDirectory = file.isDirectory,
        size = if (file.isFile) file.length() else 0L,
        modified = file.lastModified(),
        mime = if (file.isDirectory) "inode/directory" else mimeOf(file.name),
        pathLabel = file.absolutePath
    )

    private fun describeSaf(document: DocumentFile, ref: String): FileEntry = FileEntry(
        ref = ref,
        name = document.name ?: "Untitled",
        isDirectory = document.isDirectory,
        size = document.length(),
        modified = document.lastModified(),
        mime = document.type ?: if (document.isDirectory) "inode/directory" else mimeOf(document.name.orEmpty()),
        pathLabel = ref
    )

    private fun safDocument(ref: String): DocumentFile? = runCatching {
        DocumentFile.fromSingleUri(context, Uri.parse(ref))
            ?: DocumentFile.fromTreeUri(context, Uri.parse(ref))
    }.getOrNull()?.takeIf { it.exists() }

    private fun safChildren(ref: String): List<FileEntry>? = runCatching {
        val tree = DocumentFile.fromTreeUri(context, Uri.parse(ref)) ?: return@runCatching null
        tree.listFiles().map { describeSaf(it, it.uri.toString()) }
    }.getOrNull()

    fun list(ref: String): FsResult {
        val target = ref.ifBlank { appRootRef() }
        return try {
            when {
                target.startsWith("app:") -> {
                    val dir = safeAppFile(target.removePrefix("app:"))
                        ?: return FsResult(false, "That path is outside the Bondhu folder.")
                    if (!dir.isDirectory) return FsResult(false, "${dir.name} is not a folder.")
                    val entries = dir.listFiles()?.map { describeApp(it, if (target == appRootRef()) joinApp(it.name) else "$target/${it.name}") }
                        .orEmpty()
                        .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                    FsResult(true, "${entries.size} items in ${dir.absolutePath}", entries = entries)
                }

                isSaf(target) -> {
                    val entries = safChildren(target)
                        ?: return FsResult(false, "Android did not give access to that folder. Pick it again.")
                    FsResult(true, "${entries.size} items", entries = entries.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })))
                }

                target.startsWith("/") -> {
                    val dir = absFile(target) ?: return FsResult(false, "All-files access is not granted, so Bondhu cannot read $target.")
                    if (!dir.isDirectory) return FsResult(false, "$target is not a folder.")
                    val entries = dir.listFiles()?.map { describeApp(it, it.absolutePath) }.orEmpty()
                    FsResult(true, "${entries.size} items", entries = entries)
                }

                else -> FsResult(false, "Unknown path $target")
            }
        } catch (e: SecurityException) {
            FsResult(false, "Android denied access: ${e.message}")
        } catch (e: Exception) {
            FsResult(false, "Could not list the folder: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun readText(ref: String, maxChars: Int = 200_000): FsResult {
        val bytes = readBytes(ref) ?: return FsResult(false, "Could not read $ref")
        val text = bytes.toString(Charsets.UTF_8)
        return if (text.length > maxChars) {
            FsResult(true, text.take(maxChars) + "\n\n[shortened]")
        } else {
            FsResult(true, text)
        }
    }

    fun readBytes(ref: String): ByteArray? = try {
        when {
            ref.startsWith("app:") -> safeAppFile(ref.removePrefix("app:"))?.takeIf { it.isFile }?.readBytes()
            isSaf(ref) -> context.contentResolver.openInputStream(Uri.parse(ref))?.use { it.readBytes() }
            ref.startsWith("/") -> absFile(ref)?.takeIf { it.isFile }?.readBytes()
            else -> safeAppFile(ref)?.takeIf { it.isFile }?.readBytes()
        }
    } catch (e: Exception) {
        null
    }

    fun writeText(ref: String, content: String, append: Boolean = false): FsResult {
        val targetRef = normalize(ref)
        return try {
            when {
                targetRef.startsWith("app:") || targetRef.startsWith("/") -> {
                    val file = if (targetRef.startsWith("app:")) {
                        safeAppFile(targetRef.removePrefix("app:"))
                            ?: return FsResult(false, "That path is outside the Bondhu folder.")
                    } else {
                        absFile(targetRef) ?: return FsResult(false, "All-files access is not granted.")
                    }
                    file.parentFile?.mkdirs()
                    if (append) file.appendText(content) else file.writeText(content)
                    val entry = describeApp(file, if (targetRef.startsWith("app:")) targetRef else targetRef)
                    remember(entry)
                    FsResult(true, "Saved ${file.absolutePath} (${file.length()} bytes).", entry)
                }

                isSaf(targetRef) -> {
                    val uri = Uri.parse(targetRef)
                    val mode = if (append) "wa" else "wt"
                    val stream = context.contentResolver.openOutputStream(uri, mode)
                        ?: return FsResult(false, "Android did not open the file for writing.")
                    stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                    val entry = entryOf(targetRef)
                    entry?.let { remember(it) }
                    FsResult(true, "Saved to the picked folder.", entry)
                }

                else -> FsResult(false, "Unknown path $targetRef")
            }
        } catch (e: SecurityException) {
            FsResult(false, "Android denied writing: ${e.message}")
        } catch (e: Exception) {
            FsResult(false, "Could not write the file: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun createFolder(parentRef: String, name: String): FsResult {
        val safeName = name.trim().ifBlank { return FsResult(false, "The folder needs a name.") }
        val parent = parentRef.ifBlank { appRootRef() }
        return try {
            when {
                parent.startsWith("app:") -> {
                    val dir = safeAppFile(parent.removePrefix("app:"))
                        ?: return FsResult(false, "That path is outside the Bondhu folder.")
                    val created = File(dir, safeName)
                    if (created.exists()) return FsResult(false, "${created.name} already exists.")
                    if (!created.mkdirs()) return FsResult(false, "Android did not create the folder.")
                    FsResult(true, "Folder ${created.absolutePath} created.", describeApp(created, joinApp(relativeOf(created))))
                }

                isSaf(parent) -> {
                    val tree = DocumentFile.fromTreeUri(context, Uri.parse(parent))
                        ?: return FsResult(false, "Android did not give access to that folder.")
                    val created = tree.createDirectory(safeName)
                        ?: return FsResult(false, "Android did not create the folder.")
                    FsResult(true, "Folder created.", describeSaf(created, created.uri.toString()))
                }

                else -> FsResult(false, "Unknown folder $parent")
            }
        } catch (e: Exception) {
            FsResult(false, "Could not create the folder: ${e.message}")
        }
    }

    fun delete(ref: String): FsResult {
        return try {
            when {
                ref.startsWith("app:") -> {
                    val file = safeAppFile(ref.removePrefix("app:"))
                        ?: return FsResult(false, "That path is outside the Bondhu folder.")
                    if (file == appRoot) return FsResult(false, "The Bondhu folder itself is kept.")
                    if (!file.exists()) return FsResult(false, "The file is already gone.")
                    val ok = file.deleteRecursively()
                    FsResult(ok, if (ok) "Deleted ${file.name}." else "Android did not delete ${file.name}.")
                }

                isSaf(ref) -> {
                    val doc = safDocument(ref) ?: return FsResult(false, "The file is already gone.")
                    val name = doc.name ?: "the file"
                    val ok = doc.delete()
                    FsResult(ok, if (ok) "Deleted $name." else "Android did not delete $name.")
                }

                ref.startsWith("/") -> {
                    val file = absFile(ref) ?: return FsResult(false, "All-files access is not granted.")
                    if (!file.exists()) return FsResult(false, "The file is already gone.")
                    val ok = file.deleteRecursively()
                    FsResult(ok, if (ok) "Deleted ${file.name}." else "Android did not delete ${file.name}.")
                }

                else -> FsResult(false, "Unknown path $ref")
            }
        } catch (e: SecurityException) {
            FsResult(false, "Android denied the delete: ${e.message}")
        } catch (e: Exception) {
            FsResult(false, "Could not delete: ${e.message}")
        }
    }

    fun move(ref: String, targetFolder: String): FsResult {
        return try {
            when {
                ref.startsWith("app:") && targetFolder.startsWith("app:") -> {
                    val source = safeAppFile(ref.removePrefix("app:"))
                        ?: return FsResult(false, "Bad source path.")
                    val targetDir = safeAppFile(targetFolder.removePrefix("app:"))
                        ?: return FsResult(false, "Bad target folder.")
                    if (!source.exists()) return FsResult(false, "${source.name} does not exist.")
                    if (!targetDir.isDirectory) return FsResult(false, "The target is not a folder.")
                    val moved = File(targetDir, source.name)
                    if (moved.exists()) return FsResult(false, "${moved.name} already exists in the target.")
                    val ok = source.renameTo(moved)
                    FsResult(ok, if (ok) "Moved to ${moved.absolutePath}." else "Android did not move the file.")
                }

                else -> FsResult(
                    false,
                    "Moving between document folders is not supported by Android here. Copy the file and delete the old one instead."
                )
            }
        } catch (e: Exception) {
            FsResult(false, "Could not move: ${e.message}")
        }
    }

    fun search(query: String, rootRef: String, limit: Int = 60): FsResult {
        val needle = query.trim()
        if (needle.isEmpty()) return FsResult(false, "The search text is empty.")
        val results = mutableListOf<FileEntry>()
        fun walk(ref: String, depth: Int) {
            if (results.size >= limit || depth > 6) return
            val listed = list(ref)
            if (!listed.ok) return
            listed.entries.forEach { entry ->
                if (entry.isDirectory) {
                    walk(entry.ref, depth + 1)
                } else if (entry.name.contains(needle, ignoreCase = true)) {
                    if (results.size < limit) results.add(entry)
                }
            }
        }
        walk(rootRef.ifBlank { appRootRef() }, 0)
        return if (results.isEmpty()) {
            FsResult(true, "No file name matched \"$needle\".", entries = emptyList())
        } else {
            FsResult(true, "${results.size} files matched \"$needle\".", entries = results)
        }
    }

    fun saveBytes(relativeDir: String, fileName: String, bytes: ByteArray): FsResult {
        return try {
            val dir = File(appRoot, relativeDir).apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeBytes(bytes)
            val entry = describeApp(file, joinApp("$relativeDir/$fileName"))
            remember(entry)
            FsResult(true, "Saved ${file.absolutePath} (${file.length()} bytes).", entry)
        } catch (e: Exception) {
            FsResult(false, "Could not save the file: ${e.message}")
        }
    }

    fun shareUri(ref: String): Uri? = when {
        ref.startsWith("app:") -> safeAppFile(ref.removePrefix("app:"))?.let {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.files",
                it
            )
        }

        isSaf(ref) -> Uri.parse(ref)
        else -> null
    }

    fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()

    fun rename(ref: String, newName: String): FsResult {
        val clean = newName.trim().ifBlank { return FsResult(false, "The name is empty.") }
        return try {
            when {
                ref.startsWith("app:") -> {
                    val file = safeAppFile(ref.removePrefix("app:")) ?: return FsResult(false, "Bad path.")
                    val target = File(file.parentFile, clean)
                    if (target.exists()) return FsResult(false, "$clean already exists.")
                    val ok = file.renameTo(target)
                    if (!ok) return FsResult(false, "Android did not rename the file.")
                    val entry = describeApp(target, joinApp(relativeOf(target)))
                    FsResult(true, "Renamed to $clean.", entry)
                }

                isSaf(ref) -> {
                    val doc = safDocument(ref) ?: return FsResult(false, "The file is gone.")
                    val ok = doc.renameTo(clean)
                    FsResult(ok, if (ok) "Renamed to $clean." else "Android did not rename the file.", entryOf(ref))
                }

                else -> FsResult(false, "That path cannot be renamed here.")
            }
        } catch (e: Exception) {
            FsResult(false, "Could not rename: ${e.message}")
        }
    }

    fun relativeOf(file: File): String {
        val root = appRoot.absolutePath
        return file.absolutePath.removePrefix("$root/")
    }

    private fun normalize(ref: String): String = when {
        ref.isBlank() -> appRootRef()
        ref.startsWith("app:") -> ref
        isSaf(ref) -> ref
        ref.startsWith("/") -> ref
        else -> joinApp(ref)
    }

    private fun remember(entry: FileEntry) {
        synchronized(recent) { recent.add(entry) }
    }
}
