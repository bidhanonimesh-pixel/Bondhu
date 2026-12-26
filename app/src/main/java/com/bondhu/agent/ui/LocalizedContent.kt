package com.bondhu.agent.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.bondhu.agent.data.AppLanguage
import java.util.Locale

/**
 * Gives the whole screen a context with the chosen language, so the language
 * switch applies at once without restarting the app.
 */
@Composable
fun LocalizedContent(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val base = LocalContext.current
    val localized = remember(base, language) {
        if (language == AppLanguage.SYSTEM) {
            base
        } else {
            val locale = Locale.forLanguageTag(language.tag)
            val config = Configuration(base.resources.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            base.createConfigurationContext(config)
        }
    }
    CompositionLocalProvider(
        LocalContext provides localized,
        LocalConfiguration provides localized.resources.configuration,
        content = content
    )
}
