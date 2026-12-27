package com.kottvse.suspiciouspigeon.profille

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.view.View
import android.widget.TextView
import androidx.core.view.doOnLayout
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.settings.Motion
import com.kottvse.suspiciouspigeon.settings.appPrefs
import com.kottvse.suspiciouspigeon.settings.motion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

internal val Context.profilePrefs get() = getSharedPreferences("profile", Context.MODE_PRIVATE)

internal fun initials(name: String): String = name.trim().split(Regex("\\s+")).take(2)
    .joinToString("") { it.take(1) }.uppercase()

internal fun TextView.bindAvatar(owner: LifecycleOwner, name: String,
                                 photo: String? = context.profilePrefs.getString("avatar", null)) {
    text = initials(name)
    bindProfileImage(owner, photo, avatar = true)
}

internal fun View.bindProfileImage(owner: LifecycleOwner, photo: String?, avatar: Boolean = false) {
    (getTag(R.id.profileImageTask) as? Job)?.cancel()
    (foreground as? AnimatedImageDrawable)?.stop()
    foreground = null
    clipToOutline = true
    val pending = Any()
    setTag(R.id.profileImageTask, pending)
    if (photo == null) return
    doOnLayout {
        if (getTag(R.id.profileImageTask) !== pending) return@doOnLayout
        val widthPx = width.coerceAtLeast(1)
        val heightPx = height.coerceAtLeast(1)
        val task = owner.lifecycleScope.launch {
            val drawable = withContext(Dispatchers.IO) {
                runCatching { decodeProfileImage(File(context.profileDirectory, photo), widthPx, heightPx) }.getOrNull()
            } ?: return@launch
            if (this@bindProfileImage is TextView) text = ""
            foreground = drawable
            if (drawable is AnimatedImageDrawable && context.animateProfileImage(avatar)) {
                if (context.motion == Motion.REDUCED) drawable.repeatCount = 0
                drawable.start()
            }
        }
        setTag(R.id.profileImageTask, task)
    }
}

private fun Context.animateProfileImage(avatar: Boolean): Boolean {
    if (motion == Motion.SAVER || !appPrefs.getBoolean(if (avatar) "animate_avatar" else "animate_cover", true)) return false
    if (appPrefs.getBoolean("animate_cellular", false)) return true
    val manager = getSystemService(ConnectivityManager::class.java)
    return manager?.getNetworkCapabilities(manager.activeNetwork)
        ?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) != true
}

// Только локальные копии, без постоянного доступа к галерее.
internal val Context.profileDirectory get() = File(filesDir, "profile_images")

internal fun Context.importProfileImage(uri: Uri): String? {
    val file = runCatching {
        profileDirectory.mkdirs()
        File.createTempFile("photo_", ".img", profileDirectory)
    }.getOrNull() ?: return null
    return try {
        requireNotNull(contentResolver.openInputStream(uri)).use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 16 * 1024 * 1024)
                    output.write(buffer, 0, count)
                }
            }
        }
        decodeProfileImage(file, 96, 96)
        file.name
    } catch (_: Exception) {
        file.delete()
        null
    }
}

private fun decodeProfileImage(file: File, width: Int, height: Int): Drawable =
    ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val w = info.size.width
        val h = info.size.height
        val scale = minOf(1f, 2048f / maxOf(w, h), maxOf(width.toFloat() / w, height.toFloat() / h))
        val scaledW = (w * scale).roundToInt().coerceAtLeast(1)
        val scaledH = (h * scale).roundToInt().coerceAtLeast(1)
        decoder.setTargetSize(scaledW, scaledH)
        val cropW = minOf(scaledW, (scaledH.toFloat() * width / height).roundToInt().coerceAtLeast(1))
        val cropH = minOf(scaledH, (scaledW.toFloat() * height / width).roundToInt().coerceAtLeast(1))
        val x = (scaledW - cropW) / 2
        val y = (scaledH - cropH) / 2
        decoder.crop = Rect(x, y, x + cropW, y + cropH)
    }
