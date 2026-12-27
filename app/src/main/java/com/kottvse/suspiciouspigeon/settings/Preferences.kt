package com.kottvse.suspiciouspigeon.settings

import android.content.Context
import android.content.SharedPreferences
import com.kottvse.suspiciouspigeon.R

internal val Context.appPrefs: SharedPreferences get() = getSharedPreferences("app_settings", Context.MODE_PRIVATE)
internal val Context.securityPrefs: SharedPreferences get() = getSharedPreferences("security_demo", Context.MODE_PRIVATE)

internal enum class Motion { ALL, REDUCED, SAVER }

internal val Context.motion: Motion
    get() = Motion.entries.getOrElse(appPrefs.getInt("motion", 0)) { Motion.ALL }

internal fun Context.blockedUsers(): Set<String> =
    securityPrefs.getStringSet("blocked", emptySet()).orEmpty()

internal fun Context.confirmBlockChange(name: String, onChange: () -> Unit = {}) {
    val blocked = name in blockedUsers()
    val question = if (blocked) R.string.pref_unblock_ask else R.string.pref_block_ask
    confirm(getString(question, name), if (blocked) R.string.pref_unblock else R.string.pref_block) {
        val updated = if (blocked) blockedUsers() - name else blockedUsers() + name
        securityPrefs.edit().putStringSet("blocked", updated).apply()
        onChange()
    }
}
