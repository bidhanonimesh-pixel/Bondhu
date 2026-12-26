package com.bondhu.agent.agent.accessibility

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import com.bondhu.agent.agent.ToolDefinition
import com.bondhu.agent.agent.ToolResult
import com.bondhu.agent.agent.ToolSchemas
import com.bondhu.agent.agent.ToolTier
import com.bondhu.agent.agent.overlay.BondhuOverlay
import kotlinx.coroutines.delay
import org.json.JSONObject

/**
 * The Android tools. Each one reports what the accessibility service actually did.
 */
class AccessibilityTools(private val context: Context) {

    private fun service(): BondhuAccessibilityService? = BondhuAccessibilityService.instance

    private fun noService() = ToolResult(
        false,
        "The accessibility service is not running. Open Bondhu, go to Accessibility setup and turn it on."
    )

    private suspend fun moveCursorTo(rect: Rect) {
        val moved = BondhuOverlay.moveCursor(rect.centerX().toFloat(), rect.centerY().toFloat())
        if (moved) delay(320)
    }

    fun definitions(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "read_screen",
            modelDescription = "Read the current screen. Returns a numbered list of nodes with text, " +
                "content description, class, bounds and flags such as clickable, editable and focused. " +
                "Use the numbers in later tap, type_text and scroll calls.",
            parameters = ToolSchemas.objectSchema(
                "max_nodes" to ToolSchemas.integer("How many nodes to return. Default 80.")
            ),
            tier = ToolTier.SAFE
        ) { args ->
            val service = service() ?: return@ToolDefinition noService()
            service.readScreen(maxNodes = args.optInt("max_nodes", 80).coerceIn(10, 200))
        },

        ToolDefinition(
            name = "tap",
            modelDescription = "Tap a numbered node from read_screen, or tap a screen point with x and y.",
            parameters = ToolSchemas.objectSchema(
                "index" to ToolSchemas.integer("Node number from read_screen."),
                "x" to ToolSchemas.integer("Screen x in pixels, when you tap a point."),
                "y" to ToolSchemas.integer("Screen y in pixels, when you tap a point.")
            ),
            tier = ToolTier.SENSITIVE
        ) { args ->
            val service = service() ?: return@ToolDefinition noService()
            val index = args.optInt("index", -1)
            if (index >= 0) {
                service.boundsOf(index)?.let { moveCursorTo(it) }
                service.clickIndex(index)
            } else {
                val x = args.optInt("x", -1)
                val y = args.optInt("y", -1)
                if (x < 0 || y < 0) {
                    ToolResult(false, "Give either an index from read_screen, or x and y.")
                } else {
                    val moved = BondhuOverlay.moveCursor(x.toFloat(), y.toFloat())
                    if (moved) delay(320)
                    service.tapPoint(x, y)
                }
            }
        },

        ToolDefinition(
            name = "long_press",
            modelDescription = "Press and hold a numbered node, or a screen point with x and y.",
            parameters = ToolSchemas.objectSchema(
                "index" to ToolSchemas.integer("Node number from read_screen."),
                "x" to ToolSchemas.integer("Screen x in pixels."),
                "y" to ToolSchemas.integer("Screen y in pixels.")
            ),
            tier = ToolTier.SENSITIVE
        ) { args ->
            val service = service() ?: return@ToolDefinition noService()
            val index = args.optInt("index", -1)
            if (index >= 0) {
                service.boundsOf(index)?.let { moveCursorTo(it) }
                service.longClickIndex(index)
            } else {
                val x = args.optInt("x", -1)
                val y = args.optInt("y", -1)
                if (x < 0 || y < 0) ToolResult(false, "Give either an index, or x and y.")
                else {
                    val moved = BondhuOverlay.moveCursor(x.toFloat(), y.toFloat())
                    if (moved) delay(320)
                    service.longPressPoint(x, y)
                }
            }
        },

        ToolDefinition(
            name = "type_text",
            modelDescription = "Type text into a text field. Give the node index, or leave it out to use the " +
                "focused field. This replaces the whole text in the field.",
            parameters = ToolSchemas.objectSchema(
                "text" to ToolSchemas.string("The text to enter."),
                "index" to ToolSchemas.integer("Optional text field node number.")
            , required = listOf("text")),
            tier = ToolTier.SENSITIVE
        ) { args ->
            val service = service() ?: return@ToolDefinition noService()
            val text = args.optString("text")
            if (text.isEmpty()) return@ToolDefinition ToolResult(false, "The text is empty.")
            val index = if (args.has("index")) args.optInt("index") else null
            service.typeText(text, index)
        },

        ToolDefinition(
            name = "clear_text",
            modelDescription = "Clear the text in a field, by node index or in the focused field.",
            parameters = ToolSchemas.objectSchema(
                "index" to ToolSchemas.integer("Optional text field node number.")
            ),
            tier = ToolTier.DESTRUCTIVE
        ) { args ->
            val service = service() ?: return@ToolDefinition noService()
            val index = if (args.has("index")) args.optInt("index") else null
            service.clearText(index)
        },

        ToolDefinition(
            name = "scroll",
            modelDescription = "Scroll a list or page. Use forward for down and backward for up.",
            parameters = ToolSchemas.objectSchema(
                "direction" to ToolSchemas.string("forward or backward. Default forward."),
                "index" to ToolSchemas.integer("Optional scrollable node number.")
            ),
            tier = ToolTier.SAFE
        ) { args ->
            val service = service() ?: return@ToolDefinition noService()
            val forward = !args.optString("direction").equals("backward", ignoreCase = true)
            val index = if (args.has("index")) args.optInt("index") else null
            service.scroll(index, forward)
        },

        ToolDefinition(
            name = "swipe",
            modelDescription = "Swipe on the screen from one point to another in pixels.",
            parameters = ToolSchemas.objectSchema(
                "x1" to ToolSchemas.integer("Start x."),
                "y1" to ToolSchemas.integer("Start y."),
                "x2" to ToolSchemas.integer("End x."),
                "y2" to ToolSchemas.integer("End y."),
                "duration_ms" to ToolSchemas.integer("Swipe time in milliseconds. Default 300.")
            , required = listOf("x1", "y1", "x2", "y2")),
            tier = ToolTier.SAFE
        ) { args ->
            val service = service() ?: return@ToolDefinition noService()
            service.swipe(
                args.optInt("x1"),
                args.optInt("y1"),
                args.optInt("x2"),
                args.optInt("y2"),
                args.optInt("duration_ms", 300).toLong().coerceIn(60, 3000)
            )
        },

        ToolDefinition(
            name = "back",
            modelDescription = "Press the Android back button.",
            parameters = ToolSchemas.objectSchema(),
            tier = ToolTier.SAFE
        ) { _ ->
            val service = service() ?: return@ToolDefinition noService()
            service.globalBack()
        },

        ToolDefinition(
            name = "home",
            modelDescription = "Go to the Android home screen.",
            parameters = ToolSchemas.objectSchema(),
            tier = ToolTier.SAFE
        ) { _ ->
            val service = service() ?: return@ToolDefinition noService()
            service.globalHome()
        },

        ToolDefinition(
            name = "recents",
            modelDescription = "Open the recent apps screen.",
            parameters = ToolSchemas.objectSchema(),
            tier = ToolTier.SAFE
        ) { _ ->
            val service = service() ?: return@ToolDefinition noService()
            service.globalRecents()
        },

        ToolDefinition(
            name = "open_app",
            modelDescription = "Open an installed app by package name, or by a part of its name.",
            parameters = ToolSchemas.objectSchema(
                "package" to ToolSchemas.string("Package name, for example com.whatsapp."),
                "app_name" to ToolSchemas.string("Part of the app name, for example whatsapp.")
            ),
            tier = ToolTier.SENSITIVE
        ) { args ->
            openApp(args)
        },

        ToolDefinition(
            name = "wait",
            modelDescription = "Wait before the next step, to let a screen load.",
            parameters = ToolSchemas.objectSchema(
                "ms" to ToolSchemas.integer("Milliseconds to wait. Maximum 10000.")
            , required = listOf("ms")),
            tier = ToolTier.SAFE
        ) { args ->
            val ms = args.optInt("ms", 500).coerceIn(50, 10_000)
            delay(ms.toLong())
            ToolResult(true, "Waited $ms milliseconds.")
        }
    )

    private fun openApp(args: JSONObject): ToolResult {
        val pm = context.packageManager
        val packageArg = args.optString("package").trim()
        val nameArg = args.optString("app_name").trim()

        val targetPackage: String? = when {
            packageArg.isNotEmpty() -> packageArg
            nameArg.isNotEmpty() -> {
                val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                apps.firstOrNull {
                    val label = pm.getApplicationLabel(it).toString()
                    label.contains(nameArg, ignoreCase = true) ||
                        it.packageName.substringAfterLast('.').contains(nameArg, ignoreCase = true)
                }?.packageName
            }

            else -> null
        }

        if (targetPackage == null) {
            return ToolResult(false, "No installed app matches that name.")
        }
        val launch = pm.getLaunchIntentForPackage(targetPackage)
            ?: return ToolResult(false, "App $targetPackage is installed but has no launch screen.")
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launch)
            ToolResult(true, "Android opened $targetPackage.")
        } catch (e: Exception) {
            ToolResult(false, "Android could not open $targetPackage: ${e.message}")
        }
    }
}
