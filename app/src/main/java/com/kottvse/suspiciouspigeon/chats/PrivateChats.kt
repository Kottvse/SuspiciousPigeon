package com.kottvse.suspiciouspigeon.chats

import android.app.Activity
import android.hardware.biometrics.BiometricPrompt
import android.hardware.biometrics.BiometricManager.Authenticators
import android.view.WindowManager
import android.widget.Toast

internal fun Activity.hiddenChats() = getSharedPreferences("private_chats", 0)

internal fun Activity.verifyOwner(cancel: () -> Unit = {}, label: String = "Скрытые чаты", success: () -> Unit) {
    if (!getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure) {
        Toast.makeText(this, "Сначала настройте блокировку экрана Android", Toast.LENGTH_LONG).show()
        cancel()
        return
    }
    BiometricPrompt.Builder(this).setTitle(label)
        .setAllowedAuthenticators(Authenticators.DEVICE_CREDENTIAL or Authenticators.BIOMETRIC_STRONG)
        .build().authenticate(android.os.CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (!isFinishing && !isDestroyed) success()
            }
            override fun onAuthenticationError(code: Int, message: CharSequence) = cancel()
        })
}

internal class ChatGate(private val host: Activity) {
    private var waiting = false
    fun check(id: String) {
        if (host.getSharedPreferences("screen_flags",0).getBoolean(id,false))
            host.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (!host.hiddenChats().contains(id) || waiting) return
        host.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val content = host.findViewById<android.view.View>(android.R.id.content)
        content.alpha = 0f
        waiting = true
        host.verifyOwner({ host.finish() }) {
            com.kottvse.suspiciouspigeon.PigeonActivity.authorized()
            waiting = false
            content.alpha = 1f
        }
    }
}
