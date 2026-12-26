package com.bondhu.agent.agent.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.bondhu.agent.agent.ToolResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * The service that lets Bondhu read the screen and act on it.
 * Every action returns what Android actually reported. Nothing is assumed.
 */
class BondhuAccessibilityService : AccessibilityService() {

    private var nodes: List<AccessibilityNodeInfo> = emptyList()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        connected.value = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        connected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        connected.value = false
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    fun packageNameOfActiveWindow(): String? = rootInActiveWindow?.packageName?.toString()

    /**
     * Reads the active window into a compact text tree and keeps the node list
     * so later actions can use the same index.
     */
    fun readScreen(maxNodes: Int = 80, maxChars: Int = 5000): ToolResult {
        val root = rootInActiveWindow
            ?: return ToolResult(false, "There is no active window to read.")
        val collected = ArrayList<AccessibilityNodeInfo>()
        val lines = ArrayList<String>()
        var used = 0
        var truncated = false

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || collected.size >= maxNodes || used >= maxChars) return
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val text = node.text?.toString()?.trim().orEmpty()
            val description = node.contentDescription?.toString()?.trim().orEmpty()
            val interesting = text.isNotEmpty() || description.isNotEmpty() ||
                node.isClickable || node.isEditable || node.isScrollable || node.isCheckable
            if (interesting) {
                val index = collected.size
                collected.add(node)
                val flags = buildString {
                    if (node.isClickable) append("[clickable]")
                    if (node.isLongClickable) append("[long]")
                    if (node.isEditable) append("[editable]")
                    if (node.isFocused) append("[focused]")
                    if (node.isScrollable) append("[scroll]")
                    if (node.isCheckable) append(if (node.isChecked) "[checked]" else "[unchecked]")
                }
                val className = node.className?.toString()?.substringAfterLast('.') ?: "view"
                val line = buildString {
                    append("[").append(index).append("] ").append(className)
                    if (text.isNotEmpty()) append(" text=\"").append(text.take(90)).append("\"")
                    if (description.isNotEmpty()) append(" desc=\"").append(description.take(90)).append("\"")
                    append(" bounds=").append(rect.left).append(',').append(rect.top)
                        .append('-').append(rect.right).append(',').append(rect.bottom)
                    if (flags.isNotEmpty()) append(' ').append(flags)
                }
                used += line.length + 1
                if (used <= maxChars) lines.add(line) else truncated = true
            }
            if (depth >= 20) return
            for (index in 0 until node.childCount) {
                walk(node.getChild(index), depth + 1)
            }
        }

        walk(root, 0)
        nodes = collected
        if (collected.isEmpty()) {
            return ToolResult(true, "The screen has no readable nodes. Package: ${packageNameOfActiveWindow()}")
        }
        val header = "Package: ${packageNameOfActiveWindow()}  nodes=${collected.size}" +
            if (truncated) "  (list shortened to fit)" else ""
        lastTreeText = header + "\n" + lines.joinToString("\n")
        return ToolResult(true, lastTreeText)
    }

    var lastTreeText: String = ""
        private set

    fun nodeCount(): Int = nodes.size

    private fun nodeAt(index: Int): AccessibilityNodeInfo? = nodes.getOrNull(index)

    private fun label(node: AccessibilityNodeInfo): String {
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        return when {
            text.isNotEmpty() -> text.take(40)
            desc.isNotEmpty() -> desc.take(40)
            else -> node.className?.toString()?.substringAfterLast('.') ?: "view"
        }
    }

    fun boundsOf(index: Int): Rect? {
        val node = nodeAt(index) ?: return null
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return rect
    }

    fun clickIndex(index: Int): ToolResult {
        val node = nodeAt(index)
            ?: return ToolResult(false, "There is no node $index. Read the screen again before you tap.")
        val label = label(node)
        var target: AccessibilityNodeInfo? = node
        if (!node.isClickable) {
            var parent = node.parent
            var depth = 0
            while (parent != null && !parent.isClickable && depth < 4) {
                parent = parent.parent
                depth++
            }
            if (parent?.isClickable == true) target = parent
        }
        val clicked = target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
        return if (clicked) {
            ToolResult(true, "Android reported a successful tap on \"$label\" (node $index).")
        } else {
            ToolResult(false, "Android refused the tap on \"$label\" (node $index). The node is not clickable.")
        }
    }

    fun longClickIndex(index: Int): ToolResult {
        val node = nodeAt(index)
            ?: return ToolResult(false, "There is no node $index. Read the screen again.")
        val label = label(node)
        val pressed = node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
        return if (pressed) {
            ToolResult(true, "Android reported a long press on \"$label\" (node $index).")
        } else {
            ToolResult(false, "Android refused the long press on \"$label\" (node $index).")
        }
    }

    fun nodes(): List<AccessibilityNodeInfo> = nodes

    fun findEditable(index: Int?): AccessibilityNodeInfo? {
        if (index != null) return nodeAt(index)
        nodes.firstOrNull { it.isFocused && it.isEditable }?.let { return it }
        return nodes.firstOrNull { it.isEditable }
    }

    fun typeText(text: String, index: Int?): ToolResult {
        val node = findEditable(index)
            ?: return ToolResult(
                false,
                "No text field was found. Open the screen with the field and read the screen first."
            )
        val label = label(node)
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
        return if (ok) {
            ToolResult(true, "Android accepted the text in \"$label\".")
        } else {
            ToolResult(false, "Android refused to set text in \"$label\". The field may be read only.")
        }
    }

    fun clearText(index: Int?): ToolResult = typeText("", index)

    fun scroll(index: Int?, forward: Boolean): ToolResult {
        val node = if (index != null) nodeAt(index) else nodes.firstOrNull { it.isScrollable }
        if (node == null) {
            return ToolResult(false, "No scrollable view was found on this screen.")
        }
        val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        val ok = node.performAction(action)
        return if (ok) {
            ToolResult(true, "Android reported the scroll.")
        } else {
            ToolResult(false, "Android refused the scroll. The list may be at its end.")
        }
    }

    fun globalBack(): ToolResult = globalAction(AccessibilityService.GLOBAL_ACTION_BACK, "back")
    fun globalHome(): ToolResult = globalAction(AccessibilityService.GLOBAL_ACTION_HOME, "home")
    fun globalRecents(): ToolResult = globalAction(AccessibilityService.GLOBAL_ACTION_RECENTS, "recent apps")

    private fun globalAction(action: Int, name: String): ToolResult =
        if (performGlobalAction(action)) {
            ToolResult(true, "Android reported the $name action.")
        } else {
            ToolResult(false, "Android refused the $name action.")
        }

    suspend fun gesture(path: Path, durationMs: Long = 160): ToolResult =
        withTimeoutOrNull(durationMs + 4000) {
            suspendCancellableCoroutine { continuation ->
                val gesture = GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
                    .build()
                val dispatched = dispatchGesture(
                    gesture,
                    object : AccessibilityService.GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (continuation.isActive) {
                                continuation.resume(ToolResult(true, "Android reported the gesture as completed."))
                            }
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (continuation.isActive) {
                                continuation.resume(ToolResult(false, "Android cancelled the gesture."))
                            }
                        }
                    },
                    null
                )
                if (!dispatched && continuation.isActive) {
                    continuation.resume(ToolResult(false, "The gesture could not be dispatched."))
                }
            }
        } ?: ToolResult(false, "The gesture did not finish in time.")

    suspend fun tapPoint(x: Int, y: Int): ToolResult {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        return gesture(path, 60)
    }

    suspend fun longPressPoint(x: Int, y: Int): ToolResult {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        return gesture(path, 700)
    }

    suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long): ToolResult {
        val path = Path().apply {
            moveTo(x1.toFloat(), y1.toFloat())
            lineTo(x2.toFloat(), y2.toFloat())
        }
        return gesture(path, durationMs)
    }

    companion object {
        @Volatile
        var instance: BondhuAccessibilityService? = null
            private set

        val connected = MutableStateFlow(false)

        fun isBound(): Boolean = instance != null
    }
}
