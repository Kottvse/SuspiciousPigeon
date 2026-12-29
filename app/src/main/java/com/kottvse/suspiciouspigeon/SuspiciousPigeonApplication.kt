package com.kottvse.suspiciouspigeon

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

// Загружает сохранённый режим до создания экранов, чтобы тема сразу совпадала везде.
class SuspiciousPigeonApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(Design())
        applySavedTheme(this)
        applySavedLanguage(this)
    }

    companion object {
        private const val PREFERENCES_NAME = "display_preferences"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_APP_LANGUAGE = "app_language"

        fun getLanguage(context: Context): String =
            context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .getString(KEY_APP_LANGUAGE, "ru") ?: "ru"

        fun setLanguage(context: Context, language: String) {
            val normalizedLanguage = if (language == "en") "en" else "ru"
            context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_APP_LANGUAGE, normalizedLanguage)
                .apply()
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(normalizedLanguage)
            )
        }

        private fun applySavedLanguage(context: Context) {
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(getLanguage(context))
            )
        }

        fun isDarkTheme(context: Context): Boolean =
            context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_DARK_THEME, false)

        fun setDarkTheme(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_DARK_THEME, enabled)
                .apply()
            AppCompatDelegate.setDefaultNightMode(
                if (enabled) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }

        private fun applySavedTheme(context: Context) {
            AppCompatDelegate.setDefaultNightMode(
                if (isDarkTheme(context)) AppCompatDelegate.MODE_NIGHT_YES
                else AppCompatDelegate.MODE_NIGHT_NO
            )
        }
    }
}
