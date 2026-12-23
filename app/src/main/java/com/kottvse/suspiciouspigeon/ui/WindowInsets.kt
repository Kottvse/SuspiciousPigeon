package com.kottvse.suspiciouspigeon.ui

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

// Учитывает системные панели и IME, чтобы нижние поля ввода оставались над клавиатурой.
fun View.applySystemAndImeInsets() {
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        view.setPadding(
            systemBars.left,
            systemBars.top,
            systemBars.right,
            maxOf(systemBars.bottom, ime.bottom)
        )
        insets
    }
}
