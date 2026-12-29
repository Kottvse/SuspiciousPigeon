package com.kottvse.suspiciouspigeon.settings

import android.os.Bundle
import android.content.Intent
import android.media.RingtoneManager
import com.kottvse.suspiciouspigeon.chats.verifyOwner
import com.kottvse.suspiciouspigeon.chats.FavoritesWidget
import com.kottvse.suspiciouspigeon.PigeonActivity
import com.kottvse.suspiciouspigeon.design
import com.kottvse.suspiciouspigeon.modern
import android.text.format.Formatter
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.SuspiciousPigeonApplication
import com.kottvse.suspiciouspigeon.profille.profileDirectory
import com.kottvse.suspiciouspigeon.ui.showProfileContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class AppSettingsActivity : SettingsPageActivity(R.string.menu_app) {
    private val sound = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) {
            val uri = it.data?.getParcelableExtra<android.net.Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            appPrefs.edit().putString("tone22",uri?.toString().orEmpty()).apply()
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val style = body.section()
        fun refreshStyle() {
            design.edit().putInt("revision", design.getInt("revision",0) + 1).apply()
            recreate()
        }
        style.toggle(R.string.new_design, modern, R.string.new_design_hint) {
            design.edit().putBoolean("modern", it).apply()
            refreshStyle()
        }
        if (modern) {
            style.toggle(R.string.amoled, design.getBoolean("black",false)) {
                design.edit().putBoolean("black", it).apply()
                refreshStyle()
            }
            style.choice(R.string.palette21, listOf("Океан","Мята","Сирень","Абрикос"),design.getInt("palette",0)) {
                design.edit().remove("custom22").putInt("palette",it).apply()
                refreshStyle()
            }
            style.choice(R.string.bubbles21,listOf("Мягкие","Прямые","Круглые"),design.getInt("shape",0)) {
                design.edit().putInt("shape",it).apply()
            }
            style.choice(R.string.opacity21,listOf("95%","80%","60%"),design.getInt("opacity",0)) {
                design.edit().putInt("opacity",it).apply()
            }
        }
        style.row("Конструктор темы", "Цвет, текст и масштаб · предпросмотр") { studio { refreshStyle() } }
        if (modern) style.toggle(R.string.dynamic22,design.getBoolean("moving22",false)) {
            design.edit().putBoolean("moving22",it).apply()
            refreshStyle()
        }
        style.row("Иконка приложения") {
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Иконка приложения")
                .setItems(arrayOf("Классическая","Небо")) { _, choice ->
                    val names = listOf("ClassicIcon","SkyIcon").map { android.content.ComponentName(this,"$packageName.$it") }
                    val pm = packageManager
                    pm.setComponentEnabledSetting(names[choice],1,1)
                    pm.setComponentEnabledSetting(names[1-choice],2,1)
                }.show()
        }
        val safe = body.section()
        safe.toggle(R.string.lock22, design.getBoolean("lock22",false)) { value ->
            verifyOwner({ recreate() }, "Подтвердите изменение блокировки") {
                PigeonActivity.authorized()
                design.edit().putBoolean("lock22",value).apply()
                FavoritesWidget.refresh(this)
                refreshStyle()
            }
        }
        val intervals = listOf(15000L,60000L,300000L,900000L)
        safe.choice(R.string.idle22,listOf("15 секунд","1 минута","5 минут","15 минут"),
            intervals.indexOf(design.getLong("idle",60000L)).coerceAtLeast(0)) {
            design.edit().putLong("idle",intervals[it]).apply()
        }
        safe.row("Звук онлайн-комнаты") {
            sound.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,RingtoneManager.TYPE_NOTIFICATION)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,true))
        }
        val gestures = body.section()
        gestures.row("Нижняя панель", "Порядок, видимость и подписи") { navigationEditor { refreshStyle() } }
        gestures.choice(R.string.swipe23,listOf("Ответить","Поставить ❤️","Отключить"),design.getInt("swipe23",0)) {
            design.edit().putInt("swipe23",it).apply()
        }
        gestures.choice(R.string.tap23,listOf("❤️","👍","🔥","Ответить","Меню"),design.getInt("tap23",0)) {
            design.edit().putInt("tap23",it).apply()
        }
        if (android.os.Build.VERSION.SDK_INT >= 31) gestures.toggle(R.string.blur23,design.getBoolean("blur23",false)) {
            design.edit().putBoolean("blur23",it).apply()
        }
        notifications()
        animations()
        appearance()
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        body.section().row(getString(R.string.pref_info), getString(R.string.pref_version, version),
            R.drawable.ic_menu_info) {
            val info = column()
            info.setPadding(dp(16), 0, dp(16), dp(24))
            info.row(getString(R.string.app_name), getString(R.string.pref_version, version), R.drawable.ic_action_settings)
            info.note(R.string.pref_info_hint)
            BottomSheetDialog(this).showProfileContent(getString(R.string.pref_info), info)
        }
    }

    private fun notifications() {
        val delivery = body.section(R.string.settings_notifications_section)
        delivery.note(R.string.pref_channels)
        val warning = body.note(R.string.pref_notifications_hint)
        val types = body.section(R.string.pref_types)
        val switches = listOf(
            "replies" to R.string.pref_replies,
            "friends" to R.string.pref_friends,
            "security" to R.string.pref_alerts,
            "messages" to R.string.pref_messages,
            "mentions" to R.string.pref_mentions,
            "likes" to R.string.pref_likes,
            "message_preview" to R.string.settings_show_message
        ).mapIndexed { index, (key, title) ->
            if (index != 0) types.divider()
            val pref = if (key == "message_preview") key else "notify_$key"
            types.toggle(title, appPrefs.getBoolean(pref, key != "message_preview")) { enabled ->
                appPrefs.edit().putBoolean(pref, enabled).apply()
            }
        }
        fun refresh() {
            val enabled = appPrefs.getBoolean("notifications", true) || appPrefs.getBoolean("notify_mail", false)
            warning.isVisible = !enabled
            types.alpha = if (enabled) 1f else .55f
            switches.forEach { it.isEnabled = enabled }
        }
        delivery.toggle(R.string.pref_email, appPrefs.getBoolean("notify_mail", false)) {
            appPrefs.edit().putBoolean("notify_mail", it).apply()
            refresh()
        }
        delivery.divider()
        delivery.toggle(R.string.pref_push, appPrefs.getBoolean("notifications", true)) {
            appPrefs.edit().putBoolean("notifications", it).apply()
            refresh()
        }
        refresh()
    }

    private fun animations() {
        val modes = body.section(R.string.pref_animations)
        val profile = body.section(R.string.pref_profile_motion)
        val controls = listOf(
            Triple("animate_avatar", R.string.pref_motion_avatar, true),
            Triple("animate_cover", R.string.pref_motion_cover, true),
            Triple("animate_cellular", R.string.pref_motion_mobile, false)
        ).mapIndexed { index, (key, title, initial) ->
            if (index != 0) profile.divider()
            profile.toggle(title, appPrefs.getBoolean(key, initial)) {
                appPrefs.edit().putBoolean(key, it).apply()
            }
        }
        val warning = body.note(R.string.pref_motion_disabled)
        fun update() {
            val disabled = motion == Motion.SAVER
            warning.isVisible = disabled
            profile.alpha = if (disabled) .55f else 1f
            controls.forEach { it.isEnabled = !disabled }
        }
        modes.options(listOf(R.string.pref_anim_all, R.string.pref_anim_less, R.string.pref_anim_save)
            .map { getString(it) }, motion.ordinal) {
            appPrefs.edit().putInt("motion", it).apply()
            update()
        }
        update()
    }

    private fun appearance() {
        val card = body.section(R.string.pref_appearance)
        card.choice(R.string.pref_theme, listOf(getString(R.string.pref_day), getString(R.string.pref_night)),
            if (SuspiciousPigeonApplication.isDarkTheme(this)) 1 else 0) {
            SuspiciousPigeonApplication.setDarkTheme(this, it == 1)
        }
        card.divider()
        card.choice(R.string.pref_language, listOf(getString(R.string.language_russian), getString(R.string.language_english)),
            if (SuspiciousPigeonApplication.getLanguage(this) == "en") 1 else 0) {
            SuspiciousPigeonApplication.setLanguage(this, if (it == 1) "en" else "ru")
        }
        card.divider()
        card.row(getString(R.string.pref_storage)) { showStorage() }
    }

    private fun showStorage() {
        val sheet = BottomSheetDialog(this)
        val content = column()
        content.setPadding(dp(12), 0, dp(12), dp(20))
        val cache = content.row(getString(R.string.pref_cache), getString(R.string.pref_calculating))
        val photos = content.row(getString(R.string.pref_style), getString(R.string.pref_calculating))
        content.note(R.string.pref_cache_hint)
        val clear = content.action(R.string.pref_clear) {
            confirm(getString(R.string.pref_clear), R.string.pref_clear, R.string.pref_cache_hint) {
                sheet.dismiss()
                lifecycleScope.launch {
                    val success = withContext(Dispatchers.IO) {
                        cacheDir.listFiles()?.map { it.deleteRecursively() }?.all { it } == true
                    }
                    notifyUser(if (success) R.string.pref_cache_done else R.string.pref_cache_failed)
                    showStorage()
                }
            }
        }
        clear.isEnabled = false
        sheet.showProfileContent(getString(R.string.pref_storage), content)
        lifecycleScope.launch {
            val (bytes, images) = withContext(Dispatchers.IO) {
                fun size(dir: File) = dir.walkTopDown().filter(File::isFile).sumOf(File::length)
                size(cacheDir) to size(profileDirectory)
            }
            cache.text = Formatter.formatFileSize(this@AppSettingsActivity, bytes)
            photos.text = Formatter.formatFileSize(this@AppSettingsActivity, images)
            clear.isEnabled = bytes > 0
        }
    }
}
