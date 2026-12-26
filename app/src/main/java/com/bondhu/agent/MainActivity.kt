package com.bondhu.agent

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bondhu.agent.ui.BondhuRoot
import com.bondhu.agent.ui.LocalizedContent
import com.bondhu.agent.data.theme.ThemeConfig
import com.bondhu.agent.ui.theme.BondhuTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as BondhuApplication
        val repository = app.settingsRepository
        handleIntent(intent)

        setContent {
            val settings by repository.settings.collectAsStateWithLifecycle(initialValue = null)
            val loaded = settings
            BondhuTheme(config = loaded?.themeConfig ?: ThemeConfig()) {
                if (loaded == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                } else {
                    LocalizedContent(language = loaded.language) {
                        BondhuRoot(settings = loaded, repository = repository)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val app = application as BondhuApplication
        intent.getStringExtra(EXTRA_REMINDER_TEXT)?.takeIf { it.isNotBlank() }?.let { text ->
            app.container.engine.onReminderTriggered(text)
            intent.removeExtra(EXTRA_REMINDER_TEXT)
        }
        if (intent.getBooleanExtra(EXTRA_VOICE_MODE, false)) {
            app.container.startVoiceMode.value = true
            intent.removeExtra(EXTRA_VOICE_MODE)
        }
    }

    companion object {
        const val EXTRA_REMINDER_TEXT = "bondhu_reminder_text"
        const val EXTRA_VOICE_MODE = "bondhu_voice_mode"
    }
}
