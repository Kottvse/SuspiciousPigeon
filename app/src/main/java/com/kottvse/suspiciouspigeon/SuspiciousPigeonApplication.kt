package com.kottvse.suspiciouspigeon

import android.app.Application
import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.kottvse.suspiciouspigeon.data.ChatStore

// Загружает сохранённый режим до создания экранов, чтобы тема сразу совпадала везде.
class SuspiciousPigeonApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        applySavedTheme(this)
        applySavedLanguage(this)
        ChatStore.init(this)
        // На Android 13+ системная локаль приложения применяется надёжнее,
        // когда вызов происходит перед onCreate первой Activity.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                applySavedLanguage(activity)
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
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
