package com.kottvse.suspiciouspigeon

import android.content.Context
import android.content.res.Configuration
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import com.kottvse.suspiciouspigeon.chats.verifyOwner

abstract class PigeonActivity : AppCompatActivity() {
    companion object {
        private var lastTouch = -1L
        fun authorized() { lastTouch = SystemClock.elapsedRealtime() }
    }

    override fun attachBaseContext(base: Context) {
        val scale = base.design.getInt("scale22",100)
        val text = base.design.getInt("text22",100)
        if (scale == 100 && text == 100) return super.attachBaseContext(base)
        val original = base.resources.configuration
        val override = Configuration().apply {
            densityDpi = original.densityDpi * scale / 100
            fontScale = original.fontScale * text / 100f
        }
        super.attachBaseContext(base.createConfigurationContext(override))
    }

    private var shield: android.app.Dialog? = null
    private var checking = false
    private var resumed = false
    private val timeout get() = design.getLong("idle",60000L)
    private val enabled get() = design.getBoolean("lock22",false)
    private val guard = Runnable { checkLock() }
    private fun checkLock() {
        val root = window.decorView
        root.removeCallbacks(guard)
        if (!enabled || !resumed || checking || isFinishing) return
        if (findViewById<View>(android.R.id.content)?.alpha == 0f) {
            root.postDelayed(guard,300)
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val left = timeout - (SystemClock.elapsedRealtime() - lastTouch)
        if (lastTouch >= 0 && left > 0) {
            root.alpha = 1f
            root.postDelayed(guard,left)
            return
        }
        checking = true
        root.alpha = 0f
        shield = android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen).apply {
            setCancelable(false)
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            setContentView(android.widget.TextView(this@PigeonActivity).apply {
                text = "SuspiciousPigeon · заблокировано"
                gravity = android.view.Gravity.CENTER
                setTextColor(android.graphics.Color.WHITE)
            })
            show()
        }
        verifyOwner({ finishAffinity() }, "Разблокировать SuspiciousPigeon") {
            authorized()
            checking = false
            root.alpha = 1f
            shield?.dismiss()
            shield = null
            checkLock()
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (enabled && resumed && !checking) {
            if (lastTouch >= 0 && SystemClock.elapsedRealtime() - lastTouch < timeout) authorized()
            checkLock()
        }
    }
    override fun onPostResume() {
        super.onPostResume()
        resumed = true
        checkLock()
    }
    override fun onDestroy() {
        shield?.dismiss()
        shield = null
        super.onDestroy()
    }
    override fun onPause() {
        resumed = false
        window.decorView.removeCallbacks(guard)
        if (enabled) window.decorView.alpha = 0f
        super.onPause()
    }
}
