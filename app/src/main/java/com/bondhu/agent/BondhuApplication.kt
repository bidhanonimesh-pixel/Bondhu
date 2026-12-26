package com.bondhu.agent

import android.app.Application
import android.content.Context
import android.os.Build
import androidx.room.Room
import com.bondhu.agent.agent.AgentRunner
import com.bondhu.agent.agent.ToolRegistry
import com.bondhu.agent.agent.selfupdate.SelfUpdateEngine
import com.bondhu.agent.chat.ConversationEngine
import com.bondhu.agent.data.SecureKeyStore
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.data.chat.BondhuDatabase
import com.bondhu.agent.data.chat.MIGRATION_1_2
import com.bondhu.agent.data.chat.MIGRATION_2_3
import com.bondhu.agent.data.files.DocumentGenerator
import com.bondhu.agent.data.files.FileStore
import com.bondhu.agent.data.files.ImageGenerator
import com.bondhu.agent.data.skills.SkillStore
import com.bondhu.agent.reminders.ReminderScheduler
import com.bondhu.agent.voice.TtsController
import kotlinx.coroutines.flow.MutableStateFlow

class AppContainer(private val context: Context) {
    val settingsRepository = SettingsRepository(context)
    val secureKeyStore = SecureKeyStore(context)
    val database: BondhuDatabase = Room.databaseBuilder(
        context.applicationContext,
        BondhuDatabase::class.java,
        "bondhu.db"
    ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    val tts = TtsController(context)
    val fileStore = FileStore(context)
    val documents = DocumentGenerator(fileStore)
    val images = ImageGenerator(settingsRepository, secureKeyStore, fileStore)
    val reminderScheduler = ReminderScheduler(context)
    val skillStore = SkillStore(fileStore)

    /** Set when a skill tool or the Skills screen asks to open one skill UI. */
    val openSkill = MutableStateFlow<String?>(null)

    val tools = ToolRegistry(
        context = context,
        fileStore = fileStore,
        documents = documents,
        images = images,
        dao = database.chatDao(),
        scheduler = reminderScheduler,
        repository = settingsRepository,
        skills = skillStore,
        openSkill = openSkill
    )
    val engine: ConversationEngine by lazy { ConversationEngine(context, this) }

    /** Separate runner so the self-update panel shows its own confirmations. */
    val updateRunner: AgentRunner by lazy {
        AgentRunner(context, settingsRepository, tools)
    }

    val selfUpdate: SelfUpdateEngine by lazy {
        SelfUpdateEngine(this, tools, updateRunner)
    }

    /** Set when the bubble asks the app to open voice mode. */
    val startVoiceMode = MutableStateFlow(false)

    /** The real installed version, read from Android. */
    fun appVersion(): Pair<String, Int> = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= 28) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            info.versionCode
        }
        (info.versionName ?: "unknown") to code
    }.getOrDefault("unknown" to 0)

    /** Writes a real change request file with the strict template. */
    fun writeChangeRequest(request: String, spec: String): String {
        val now = java.util.Date()
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(now)
        val readable = java.text.SimpleDateFormat("d MMM yyyy, HH:mm", java.util.Locale.US).format(now)
        val (versionName, versionCode) = appVersion()
        val name = "change-request-$stamp.md"
        val cleanSpec = spec.trim().ifBlank { request.trim() }
        val title = cleanSpec.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.take(80)
            ?: "App change"
        val body = buildString {
            appendLine("# Change request: $title")
            appendLine()
            appendLine("- Written: $readable")
            appendLine("- Written by: the Bondhu app self-update panel")
            appendLine("- Version written against: $versionName ($versionCode)")
            appendLine()
            appendLine("## Screen or file involved")
            appendLine("App package com.bondhu.agent. The change is for the screen or file described below.")
            appendLine()
            appendLine("## What the user wants")
            appendLine(request.trim())
            appendLine()
            appendLine("## What to change")
            appendLine(cleanSpec)
            appendLine()
            appendLine("## Why this needs a new APK")
            appendLine(
                "Bondhu can change its theme, personas and skills while it runs. " +
                    "It cannot change its installed Kotlin code, layout, manifest or permissions. " +
                    "So this part needs a source edit and a new build."
            )
            appendLine()
            appendLine("## Acceptance checks")
            appendLine("- [ ] The change is visible: ${cleanSpec.lineSequence().first().trim().take(120)}")
            appendLine("- [ ] The debug build compiles with no errors.")
            appendLine("- [ ] The rest of that screen still works as before.")
            appendLine()
            appendLine("## Rebuild command")
            appendLine()
            appendLine("```")
            appendLine("./build.sh")
            appendLine("```")
            appendLine()
            appendLine("## Install")
            appendLine()
            appendLine("Copy dist/bondhu-debug.apk to the phone and open it, or run:")
            appendLine()
            appendLine("```")
            appendLine("adb install -r dist/bondhu-debug.apk")
            appendLine("```")
        }
        val result = fileStore.writeText(fileStore.joinApp("change-requests/$name"), body)
        return if (result.ok) fileStore.joinApp("change-requests/$name") else result.message
    }
}

class BondhuApplication : Application() {

    lateinit var container: AppContainer
        private set

    val settingsRepository: SettingsRepository
        get() = container.settingsRepository

    override fun onCreate() {
        super.onCreate()
        instance = this
        container = AppContainer(this)
        com.bondhu.agent.notifications.NotificationHelper.ensureChannels(this)
    }

    companion object {
        lateinit var instance: BondhuApplication
            private set
    }
}
