package com.bondhu.agent.agent.overlay

import android.animation.ValueAnimator
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.MainActivity
import com.bondhu.agent.R
import com.bondhu.agent.chat.ConversationEngine
import com.bondhu.agent.voice.SpeechController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Floating bubble, compact chat sheet and the visible agent cursor.
 * The cursor moves to the target point before Bondhu taps it.
 */
class BubbleOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var bubbleView: View? = null
    private var cursorView: View? = null
    private var panelView: View? = null
    private var messagesView: TextView? = null
    private var inputView: EditText? = null
    private var stopView: View? = null

    private var bubbleParams: WindowManager.LayoutParams? = null
    private var cursorParams: WindowManager.LayoutParams? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var speech: SpeechController? = null

    private val engine: ConversationEngine
        get() = (application as BondhuApplication).container.engine

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startAsForeground()
        addBubble()
        addCursor()
        BondhuOverlay.attach(this)
        speech = SpeechController(this)
        scope.launch {
            engine.uiState.collect { state ->
                val text = buildString {
                    val recent = state.messages.takeLast(4)
                    recent.forEach { message ->
                        append(if (message.role == "user") "You: " else "Bondhu: ")
                        append(message.text.take(220))
                        append("\n")
                    }
                    if (state.partial.isNotBlank()) {
                        append("Bondhu: ").append(state.partial.take(280))
                    }
                    state.error?.let { append("\nError: ").append(it) }
                }
                messagesView?.text = text.ifBlank { getString(R.string.bubble_empty) }
                val scroll = messagesView?.parent?.parent as? ScrollView
                scroll?.post { scroll.fullScroll(View.FOCUS_DOWN) }
            }
        }
        scope.launch {
            engine.agentRun.collect { run ->
                if (run.active) showStopButton() else hideStopButton()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        BondhuOverlay.detach(this)
        removeView(bubbleView)
        removeView(cursorView)
        removeView(panelView)
        removeView(stopView)
        speech?.release()
        speech = null
        scope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Bondhu bubble", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, BubbleOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle(getString(R.string.bubble_notification_title))
            .setContentText(getString(R.string.bubble_notification_text))
            .setContentIntent(openApp)
            .addAction(0, getString(R.string.bubble_stop), stop)
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    private fun overlayParams(width: Int, height: Int, focusable: Boolean): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            if (focusable) WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 16
            y = 320
            if (focusable) softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

    private fun gradientBackground(radiusPx: Float): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.parseColor("#FF7A59"), Color.parseColor("#FF3CAC"), Color.parseColor("#7B5BFF"))
    ).apply {
        cornerRadius = radiusPx
    }

    private fun addBubble() {
        val size = (56 * resources.displayMetrics.density).toInt()
        val bubble = FrameLayout(this).apply {
            background = gradientBackground(size / 2f)
            contentDescription = getString(R.string.bubble_content_description)
            addView(
                TextView(this@BubbleOverlayService).apply {
                    text = "B"
                    setTextColor(Color.WHITE)
                    textSize = 22f
                    gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
            )
        }
        val params = overlayParams(size, size, focusable = false)
        var startX = 0
        var startY = 0
        var downX = 0f
        var downY = 0f
        var moved = false

        bubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    downX = event.rawX
                    downY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (kotlin.math.abs(dx) > 12 || kotlin.math.abs(dy) > 12) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    windowManager.updateViewLayout(bubble, params)
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel(params)
                    true
                }

                else -> false
            }
        }
        windowManager.addView(bubble, params)
        bubbleView = bubble
        bubbleParams = params
    }

    private fun addCursor() {
        val size = (34 * resources.displayMetrics.density).toInt()
        val ring = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke((3 * resources.displayMetrics.density).toInt(), Color.parseColor("#FF3CAC"))
                setColor(Color.parseColor("#33FFFFFF"))
            }
            visibility = View.GONE
        }
        val params = overlayParams(size, size, focusable = false).apply {
            x = 200
            y = 400
        }
        windowManager.addView(ring, params)
        cursorView = ring
        cursorParams = params
    }

    fun animateCursor(x: Float, y: Float) {
        val view = cursorView ?: return
        val params = cursorParams ?: return
        view.visibility = View.VISIBLE
        val size = params.width
        val startX = params.x
        val startY = params.y
        val targetX = (x - size / 2f).toInt()
        val targetY = (y - size / 2f).toInt()
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260
            addUpdateListener { animator ->
                val fraction = animator.animatedValue as Float
                params.x = (startX + (targetX - startX) * fraction).toInt()
                params.y = (startY + (targetY - startY) * fraction).toInt()
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
    }

    fun hideCursor() {
        cursorView?.visibility = View.GONE
    }

    fun showStopButton() {
        if (stopView != null) return
        val size = (44 * resources.displayMetrics.density).toInt()
        val button = Button(this).apply {
            text = "STOP"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = size / 2f
                setColor(Color.parseColor("#D32F2F"))
            }
            setOnClickListener {
                engine.stopStreaming()
                engine.stopRun()
            }
        }
        val bubblePosition = bubbleParams
        val params = overlayParams(size, size, focusable = false).apply {
            x = (bubblePosition?.x ?: 16)
            y = ((bubblePosition?.y ?: 320) + size + 24)
        }
        runCatching { windowManager.addView(button, params) }
        stopView = button
    }

    fun hideStopButton() {
        removeView(stopView)
        stopView = null
    }

    private fun togglePanel(bubbleParams: WindowManager.LayoutParams) {
        if (panelView != null) {
            removeView(panelView)
            panelView = null
            messagesView = null
            inputView = null
            return
        }
        val density = resources.displayMetrics.density
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * density).toInt(), (14 * density).toInt(), (16 * density).toInt(), (14 * density).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 26 * density
                setColor(Color.parseColor("#F21C1421"))
            }
        }
        val title = TextView(this).apply {
            text = getString(R.string.app_name)
            setTextColor(Color.WHITE)
            textSize = 17f
        }
        val messages = TextView(this).apply {
            setTextColor(Color.parseColor("#EEDCE6"))
            textSize = 13f
            text = getString(R.string.bubble_empty)
        }
        val scroll = ScrollView(this).apply {
            addView(messages)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (140 * density).toInt()
            )
        }
        val input = EditText(this).apply {
            hint = getString(R.string.chat_input_hint)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#B9A7B4"))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
            maxLines = 3
        }
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val send = Button(this).apply {
            text = getString(R.string.chat_send)
            setOnClickListener {
                val text = input.text?.toString().orEmpty()
                if (text.isNotBlank()) {
                    engine.send(text)
                    input.setText("")
                }
            }
        }
        val mic = Button(this).apply {
            text = getString(R.string.bubble_voice)
            setOnTouchListener { view, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        view.performClick()
                        speech?.start(
                            languageTag = engine.sttLanguage(),
                            onPartial = { engine.setDraft(it) },
                            onFinal = {
                                engine.setDraft(it)
                                if (it.isNotBlank()) {
                                    engine.send(it)
                                    engine.setDraft("")
                                }
                            },
                            onError = { engine.setVoiceError(it) }
                        )
                        true
                    }

                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        speech?.stop()
                        true
                    }

                    else -> false
                }
            }
        }
        val close = Button(this).apply {
            text = getString(R.string.chat_dismiss)
            setOnClickListener { togglePanel(bubbleParams) }
        }
        val voiceMode = Button(this).apply {
            text = getString(R.string.bubble_voice_mode)
            setOnClickListener {
                val intent = Intent(this@BubbleOverlayService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra(MainActivity.EXTRA_VOICE_MODE, true)
                }
                startActivity(intent)
                togglePanel(bubbleParams)
            }
        }
        actions.addView(send, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(mic, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(voiceMode, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(close, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(title)
        panel.addView(scroll)
        panel.addView(input)
        panel.addView(actions)

        val params = overlayParams((320 * density).toInt(), WindowManager.LayoutParams.WRAP_CONTENT, focusable = true).apply {
            x = (bubbleParams.x).coerceAtLeast(0)
            y = bubbleParams.y + (56 * density).toInt() + 20
        }
        runCatching { windowManager.addView(panel, params) }.onFailure { panelView = null }
        panelView = panel
        messagesView = messages
        inputView = input
    }

    private fun removeView(view: View?) {
        if (view == null) return
        runCatching { windowManager.removeView(view) }
    }

    companion object {
        private const val CHANNEL_ID = "bondhu_bubble"
        private const val NOTIFICATION_ID = 42
        private const val ACTION_STOP = "com.bondhu.agent.action.STOP_BUBBLE"

        fun start(context: Context) {
            val intent = Intent(context, BubbleOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BubbleOverlayService::class.java))
        }
    }
}
