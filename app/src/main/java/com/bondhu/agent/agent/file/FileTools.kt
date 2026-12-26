package com.bondhu.agent.agent.file

import com.bondhu.agent.agent.ToolDefinition
import com.bondhu.agent.agent.ToolResult
import com.bondhu.agent.agent.ToolSchemas
import com.bondhu.agent.agent.ToolTier
import com.bondhu.agent.data.files.DocumentGenerator
import com.bondhu.agent.data.files.FileStore
import com.bondhu.agent.data.files.FsResult
import com.bondhu.agent.data.files.ImageGenerator
import org.json.JSONObject

/**
 * File tools. A path is relative to the Bondhu documents folder unless it starts with
 * "app:", is a content:// URI from a picked folder, or is an absolute path on shared storage.
 */
class FileTools(
    private val store: FileStore,
    private val documents: DocumentGenerator,
    private val images: ImageGenerator
) {

    private fun toResult(result: FsResult): ToolResult {
        if (!result.ok) return ToolResult(false, result.message)
        if (result.entries.isNotEmpty()) {
            val lines = result.entries.joinToString("\n") { entry ->
                val kind = if (entry.isDirectory) "dir " else "file"
                "$kind ${entry.ref}  name=\"${entry.name}\"  size=${entry.size}"
            }
            return ToolResult(true, result.message + "\n" + lines)
        }
        return ToolResult(true, result.message)
    }

    fun definitions(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "list_files",
            modelDescription = "List a folder. Leave path empty for the Bondhu documents folder. " +
                "Each result line shows the path to use in other file tools, the name and the size.",
            parameters = ToolSchemas.objectSchema(
                "path" to ToolSchemas.string("Folder path. Empty for the Bondhu documents folder.")
            ),
            tier = ToolTier.SAFE
        ) { args ->
            toResult(store.list(args.optString("path").ifBlank { store.appRootRef() }))
        },

        ToolDefinition(
            name = "read_text_file",
            modelDescription = "Read a text file: txt, md, json, csv or html. Returns the text.",
            parameters = ToolSchemas.objectSchema(
                "path" to ToolSchemas.string("File path."),
                "max_chars" to ToolSchemas.integer("Maximum characters to return. Default 20000.")
            , required = listOf("path")),
            tier = ToolTier.SAFE
        ) { args ->
            val result = store.readText(args.optString("path"), args.optInt("max_chars", 20_000).coerceIn(100, 200_000))
            if (result.ok) ToolResult(true, result.message) else ToolResult(false, result.message)
        },

        ToolDefinition(
            name = "write_text_file",
            modelDescription = "Create or replace a text file (txt, md, json, csv, html). Parent folders are made for you.",
            parameters = ToolSchemas.objectSchema(
                "path" to ToolSchemas.string("File path, for example notes/plan.md or reports/sales.csv."),
                "content" to ToolSchemas.string("The full file text.")
            , required = listOf("path", "content")),
            tier = ToolTier.SENSITIVE
        ) { args ->
            toResult(store.writeText(args.optString("path"), args.optString("content")))
        },

        ToolDefinition(
            name = "append_text_file",
            modelDescription = "Add text to the end of an existing file, or create it if it is new.",
            parameters = ToolSchemas.objectSchema(
                "path" to ToolSchemas.string("File path."),
                "content" to ToolSchemas.string("Text to add at the end.")
            , required = listOf("path", "content")),
            tier = ToolTier.SENSITIVE
        ) { args ->
            toResult(store.writeText(args.optString("path"), args.optString("content"), append = true))
        },

        ToolDefinition(
            name = "create_folder",
            modelDescription = "Create a folder inside the Bondhu documents folder or inside a picked folder.",
            parameters = ToolSchemas.objectSchema(
                "parent" to ToolSchemas.string("Parent folder path. Empty for the Bondhu documents folder."),
                "name" to ToolSchemas.string("New folder name.")
            , required = listOf("name")),
            tier = ToolTier.SENSITIVE
        ) { args ->
            toResult(store.createFolder(args.optString("parent"), args.optString("name")))
        },

        ToolDefinition(
            name = "delete_file",
            modelDescription = "Delete a file or a folder. This cannot be undone. Always explain to the user what you delete.",
            parameters = ToolSchemas.objectSchema(
                "path" to ToolSchemas.string("File or folder path.")
            , required = listOf("path")),
            tier = ToolTier.DESTRUCTIVE
        ) { args ->
            toResult(store.delete(args.optString("path")))
        },

        ToolDefinition(
            name = "move_file",
            modelDescription = "Move a file into another folder inside the Bondhu documents folder.",
            parameters = ToolSchemas.objectSchema(
                "path" to ToolSchemas.string("File path."),
                "target_folder" to ToolSchemas.string("Folder path to move the file into.")
            , required = listOf("path", "target_folder")),
            tier = ToolTier.SENSITIVE
        ) { args ->
            toResult(store.move(args.optString("path"), args.optString("target_folder")))
        },

        ToolDefinition(
            name = "search_files",
            modelDescription = "Find files by name inside the Bondhu documents folder, or inside a folder you give.",
            parameters = ToolSchemas.objectSchema(
                "query" to ToolSchemas.string("Part of the file name."),
                "folder" to ToolSchemas.string("Folder to search in. Empty for the Bondhu documents folder.")
            , required = listOf("query")),
            tier = ToolTier.SAFE
        ) { args ->
            toResult(store.search(args.optString("query"), args.optString("folder")))
        },

        ToolDefinition(
            name = "create_document",
            modelDescription = "Make a real document file from your text. type is one of: text, markdown, note, json, csv, html, pdf, docx. " +
                "Use this when the user asks for a note, document, page, report or export.",
            parameters = ToolSchemas.objectSchema(
                "type" to ToolSchemas.string("text, markdown, note, json, csv, html, pdf or docx."),
                "name" to ToolSchemas.string("File name without the extension."),
                "title" to ToolSchemas.string("Title shown in the document."),
                "content" to ToolSchemas.string("The document text.")
            , required = listOf("type", "name", "content")),
            tier = ToolTier.SENSITIVE
        ) { args ->
            toResult(
                documents.create(
                    type = args.optString("type", "text"),
                    name = args.optString("name"),
                    content = args.optString("content"),
                    title = args.optString("title")
                )
            )
        },

        ToolDefinition(
            name = "generate_image",
            modelDescription = "Create a real image file from a text prompt with the current provider. " +
                "Gemini uses an Imagen model. OpenAI-compatible endpoints use the images endpoint.",
            parameters = ToolSchemas.objectSchema(
                "prompt" to ToolSchemas.string("What the image shows."),
                "name" to ToolSchemas.string("Optional file name without the extension.")
            , required = listOf("prompt")),
            tier = ToolTier.SENSITIVE
        ) { args ->
            val result = images.generate(args.optString("prompt"), args.optString("name").ifBlank { null })
            toResult(result)
        }
    )
}
