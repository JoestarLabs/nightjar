package com.bl4ckswordsman.nightjar.util

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * Shared helpers for Android 13+ per-app locale lookup, native display names,
 * and configuration-aware resource resolution outside Activity contexts.
 */
object AppLocaleHelper {

    /**
     * Returns the comma-separated BCP-47 language tags configured for the app,
     * or an empty string when following the system default.
     */
    fun getApplicationLocaleTags(context: Context): String {
        val localeManager = ContextCompat.getSystemService(context, LocaleManager::class.java)
        return localeManager?.applicationLocales?.toLanguageTags().orEmpty()
    }

    /**
     * Formats the primary tag in [localeTags] as its title-cased native autonym
     * (e.g. `"Español"`, `"Deutsch"`, `"Русский"`), falling back to [systemDefaultLabel]
     * when blank or undetermined.
     */
    fun formatLanguageDisplayName(localeTags: String, systemDefaultLabel: String): String {
        val primaryTag = localeTags.substringBefore(',').trim()
        if (primaryTag.isEmpty()) return systemDefaultLabel

        val locale = Locale.forLanguageTag(primaryTag)
        if (locale.language.isBlank() || locale.language == "und") {
            return systemDefaultLabel
        }

        val displayName = locale.getDisplayName(locale).trim()
        if (displayName.isEmpty()) return systemDefaultLabel

        return displayName.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString()
        }
    }

    /**
     * Returns a [Context] configured with the app's full per-app [android.os.LocaleList],
     * preserving multi-locale fallback ordering. Returns [context] unchanged when no
     * per-app override is set.
     */
    fun createLocalizedContext(context: Context): Context {
        val localeManager = ContextCompat.getSystemService(context, LocaleManager::class.java)
        val localeList = localeManager?.applicationLocales
        if (localeList == null || localeList.isEmpty) return context

        val config = Configuration(context.resources.configuration)
        config.setLocales(localeList)
        return context.createConfigurationContext(config)
    }
}
