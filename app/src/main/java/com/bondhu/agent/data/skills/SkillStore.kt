package com.bondhu.agent.data.skills

import com.bondhu.agent.data.files.FileStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

data class SkillManifest(
    val name: String,
    val description: String,
    val version: String,
    val tools: List<String>,
    /** Only "network" is understood today. */
    val permissions: List<String> = emptyList(),
    val entry: String = "ui.html"
) {
    fun toJson(): String = JSONObject()
        .put("name", name)
        .put("description", description)
        .put("version", version)
        .put("tools", JSONArray(tools))
        .put("permissions", JSONArray(permissions))
        .put("entry", entry)
        .toString(2)

    companion object {
        fun parse(raw: String): Result<SkillManifest> = runCatching {
            val obj = JSONObject(raw)
            val name = obj.optString("name").trim()
            require(name.isNotBlank()) { "The manifest needs a name." }
            val tools = obj.optJSONArray("tools")?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    array.optString(index).takeIf { it.isNotBlank() }
                }
            } ?: emptyList()
            val permissions = obj.optJSONArray("permissions")?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    array.optString(index).takeIf { it.isNotBlank() }
                }
            } ?: emptyList()
            val entry = obj.optString("entry", "ui.html").ifBlank { "ui.html" }
            require(!entry.contains("..") && !entry.contains('/')) { "The entry must be one file name." }
            SkillManifest(
                name = name,
                description = obj.optString("description"),
                version = obj.optString("version", "1.0"),
                tools = tools,
                permissions = permissions,
                entry = entry
            )
        }
    }
}

data class SkillInfo(
    val id: String,
    val dir: File,
    val manifest: SkillManifest,
    val html: String?
)

data class SkillCallLog(val at: Long, val skillId: String, val tool: String, val result: String)

/**
 * Skills are plain folders under the app documents folder: skills/<id>/manifest.json
 * plus one HTML file. Nothing here runs outside that folder.
 */
class SkillStore(private val files: FileStore) {

    private val root: File = File(files.appRoot, "skills").apply { mkdirs() }

    private val logs = java.util.Collections.synchronizedList(mutableListOf<SkillCallLog>())

    fun logCall(skillId: String, tool: String, result: String) {
        logs += SkillCallLog(System.currentTimeMillis(), skillId, tool, result.take(500))
        runCatching {
            val dir = File(root, skillId).apply { mkdirs() }
            File(dir, "calls.log").appendText(
                "${System.currentTimeMillis()}\t$tool\t${result.take(500)}\n"
            )
        }
    }

    fun recentLogs(): List<SkillCallLog> = synchronized(logs) { logs.toList() }.takeLast(200)

    fun list(): List<SkillInfo> {
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: emptyList()
        return dirs.mapNotNull { read(it.name) }.sortedBy { it.manifest.name.lowercase() }
    }

    fun read(id: String): SkillInfo? {
        val safe = id.trim().trimStart('/')
        if (safe.isBlank() || safe.contains("..") || safe.contains('/')) return null
        val dir = File(root, safe)
        if (!dir.isDirectory) return null
        val manifestFile = File(dir, "manifest.json")
        if (!manifestFile.isFile) return null
        val manifest = SkillManifest.parse(manifestFile.readText()).getOrNull() ?: return null
        val htmlFile = File(dir, manifest.entry)
        val html = if (htmlFile.isFile) htmlFile.readText() else null
        return SkillInfo(safe, dir, manifest, html)
    }

    fun create(name: String, description: String, html: String?, version: String): Result<SkillInfo> =
        runCatching {
            val cleanName = name.trim()
            require(cleanName.isNotBlank()) { "The skill needs a name." }
            val id = idFor(cleanName)
            val dir = File(root, id).apply { mkdirs() }
            val manifest = SkillManifest(
                name = cleanName,
                description = description.trim(),
                version = version.trim().ifBlank { "1.0" },
                tools = listOf("read_screen", "tap", "open_app"),
                permissions = emptyList()
            )
            File(dir, "manifest.json").writeText(manifest.toJson())
            val body = html?.takeIf { it.isNotBlank() } ?: templateHtml(cleanName, description)
            File(dir, manifest.entry).writeText(body)
            read(id) ?: error("The skill folder was written but could not be read back.")
        }

    fun delete(id: String): Result<String> = runCatching {
        val safe = id.trim()
        require(safe.isNotBlank() && !safe.contains("..") && !safe.contains('/')) {
            "That skill id is not valid."
        }
        val dir = File(root, safe)
        require(dir.isDirectory) { "There is no skill with that id." }
        val removed = dir.deleteRecursively()
        require(removed) { "The folder could not be deleted." }
        "Deleted the skill folder $safe."
    }

    fun updateManifest(id: String, rawJson: String): Result<SkillInfo> = runCatching {
        val safe = id.trim()
        val dir = File(root, safe)
        require(dir.isDirectory) { "There is no skill with that id." }
        val manifest = SkillManifest.parse(rawJson).getOrThrow()
        val entryFile = File(dir, manifest.entry)
        require(entryFile.isFile) { "The entry file ${manifest.entry} is missing." }
        File(dir, "manifest.json").writeText(rawJson)
        read(safe) ?: error("The manifest was written but could not be read back.")
    }

    /** Imports a zip that the user picked. Entries outside the skill folder are refused. */
    fun importZip(bytes: ByteArray): Result<SkillInfo> = runCatching {
        var entryCount = 0
        var manifestText: String? = null
        val collected = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                require(entryCount <= 200) { "The zip has too many entries." }
                val name = entry.name.replace('\\', '/')
                require(!name.startsWith("/") && !name.split('/').contains("..")) {
                    "The zip contains an unsafe path: $name"
                }
                if (entry.isDirectory) continue
                val data = zip.readBytes()
                require(data.size <= 2_000_000) { "A file in the zip is larger than 2 MB." }
                collected[name] = data
                if (name.endsWith("manifest.json") && name.count { it == '/' } <= 1) {
                    manifestText = String(data, Charsets.UTF_8)
                }
            }
        }
        val manifestRaw = manifestText ?: error("The zip has no manifest.json.")
        val manifest = SkillManifest.parse(manifestRaw).getOrThrow()
        val id = idFor(manifest.name)
        val dir = File(root, id).apply { mkdirs() }
        var rootPrefix = ""
        collected.keys.firstOrNull { it.endsWith("manifest.json") }?.let { manifestPath ->
            rootPrefix = manifestPath.substringBeforeLast('/', "")
        }
        collected.forEach { (path, data) ->
            val relative = if (rootPrefix.isNotEmpty() && path.startsWith("$rootPrefix/")) {
                path.removePrefix("$rootPrefix/")
            } else {
                path
            }
            if (relative.isBlank() || relative.contains("..")) return@forEach
            val target = File(dir, relative)
            target.parentFile?.mkdirs()
            target.writeBytes(data)
        }
        File(dir, "manifest.json").writeText(manifestRaw)
        read(id) ?: error("The zip was unpacked but the skill could not be read back.")
    }

    fun templateHtml(name: String, description: String): String = """
<!doctype html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
  body { font-family: sans-serif; margin: 0; padding: 20px; background: #fff7fb; color: #22121b; }
  h1 { font-size: 22px; margin: 0 0 8px; }
  p { color: #5c4b55; font-size: 14px; }
  button { background: #e13b78; color: #fff; border: 0; border-radius: 999px; padding: 12px 20px; font-size: 15px; }
  pre { background: #fff; border-radius: 14px; padding: 12px; font-size: 12px; white-space: pre-wrap; }
</style>
</head>
<body>
  <h1>${escape(name)}</h1>
  <p>${escape(description)}</p>
  <button onclick="look()">Read the screen</button>
  <pre id="out">No tool call yet.</pre>
<script>
  function look() {
    var out = document.getElementById('out');
    out.textContent = 'Calling read_screen...';
    try {
      var result = bondhu.call('read_screen', '{}');
      out.textContent = result;
    } catch (e) {
      out.textContent = 'Bridge error: ' + e;
    }
  }
</script>
</body>
</html>
""".trim()

    private fun escape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun idFor(name: String): String {
        val base = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val safeBase = base.ifBlank { "skill" }.take(40)
        var candidate = safeBase
        var index = 2
        while (File(root, candidate).exists()) {
            candidate = "$safeBase-$index"
            index++
        }
        return candidate
    }
}
