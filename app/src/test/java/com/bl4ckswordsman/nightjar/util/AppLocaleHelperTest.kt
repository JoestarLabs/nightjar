package com.bl4ckswordsman.nightjar.util

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import com.bl4ckswordsman.nightjar.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AppLocaleHelperTest {

    private val fallback = "System default"

    @Test
    fun formatLanguageDisplayName_fallsBackForEmptyOrInvalidTags() {
        assertEquals(fallback, AppLocaleHelper.formatLanguageDisplayName("", fallback))
        assertEquals(fallback, AppLocaleHelper.formatLanguageDisplayName("   ", fallback))
        assertEquals(fallback, AppLocaleHelper.formatLanguageDisplayName("und", fallback))
    }

    @Test
    fun formatLanguageDisplayName_returnsTitleCasedNativeAutonyms() {
        assertEquals("English", AppLocaleHelper.formatLanguageDisplayName("en", fallback))
        assertEquals("Svenska", AppLocaleHelper.formatLanguageDisplayName("sv", fallback))
        assertEquals("Español", AppLocaleHelper.formatLanguageDisplayName("es", fallback))
        assertEquals("Português", AppLocaleHelper.formatLanguageDisplayName("pt", fallback))
        assertEquals("Français", AppLocaleHelper.formatLanguageDisplayName("fr", fallback))
        assertEquals("Deutsch", AppLocaleHelper.formatLanguageDisplayName("de", fallback))
        assertEquals("Русский", AppLocaleHelper.formatLanguageDisplayName("ru", fallback))

        val zhHans = AppLocaleHelper.formatLanguageDisplayName("zh-Hans", fallback)
        assertTrue("Expected Simplified Chinese autonym, got: $zhHans", zhHans.contains("中文") && zhHans.contains("简体"))
    }

    @Test
    fun formatLanguageDisplayName_usesPrimaryTagAndSupportsRegionalTags() {
        assertTrue(AppLocaleHelper.formatLanguageDisplayName("es-MX,en-US", fallback).startsWith("Español"))
        assertTrue(AppLocaleHelper.formatLanguageDisplayName("pt-BR", fallback).startsWith("Português"))
        val zhCn = AppLocaleHelper.formatLanguageDisplayName("zh-Hans-CN,en", fallback)
        assertTrue("Expected Simplified Chinese autonym, got: $zhCn", zhCn.contains("中文") && zhCn.contains("简体"))
    }

    @Test
    fun createLocalizedContext_returnsSameContextWhenNoOverrideSet() {
        val context: Context = RuntimeEnvironment.getApplication()
        val localeManager = context.getSystemService(LocaleManager::class.java)
        localeManager.applicationLocales = LocaleList.getEmptyLocaleList()

        assertSame(context, AppLocaleHelper.createLocalizedContext(context))
    }

    @Test
    fun createLocalizedContext_resolvesConfiguredApplicationLocales() {
        val context: Context = RuntimeEnvironment.getApplication()
        val localeManager = context.getSystemService(LocaleManager::class.java)
        localeManager.applicationLocales = LocaleList.forLanguageTags("es,sv")

        try {
            assertEquals("es,sv", AppLocaleHelper.getApplicationLocaleTags(context))
            val localized = AppLocaleHelper.createLocalizedContext(context)
            assertEquals("Ajustes", localized.getString(R.string.settings_title))
            assertEquals(
                "15 segundos",
                localized.resources.getQuantityString(R.plurals.settings_sunset_duration_seconds, 15, 15),
            )
        } finally {
            localeManager.applicationLocales = LocaleList.getEmptyLocaleList()
        }
    }

    @Test
    fun configurationContext_resolvesRussianPluralForms() {
        val context: Context = RuntimeEnvironment.getApplication()
        val config = Configuration(context.resources.configuration).apply {
            setLocales(LocaleList.forLanguageTags("ru"))
        }
        val ruContext = context.createConfigurationContext(config)

        assertEquals("1 час", ruContext.resources.getQuantityString(R.plurals.preset_format_hours, 1, 1))
        assertEquals("2 часа", ruContext.resources.getQuantityString(R.plurals.preset_format_hours, 2, 2))
        assertEquals("5 часов", ruContext.resources.getQuantityString(R.plurals.preset_format_hours, 5, 5))
        assertEquals("1 секунда", ruContext.resources.getQuantityString(R.plurals.settings_sunset_duration_seconds, 1, 1))
        assertEquals("2 секунды", ruContext.resources.getQuantityString(R.plurals.settings_sunset_duration_seconds, 2, 2))
        assertEquals("15 секунд", ruContext.resources.getQuantityString(R.plurals.settings_sunset_duration_seconds, 15, 15))
    }
}
