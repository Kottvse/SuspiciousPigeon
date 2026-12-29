package com.kottvse.suspiciouspigeon.settings

import android.widget.*
import androidx.appcompat.app.AlertDialog
import com.kottvse.suspiciouspigeon.design

internal fun AppSettingsActivity.navigationEditor(save: () -> Unit) {
    val labels = listOf("Стена","Чаты","Профиль","Меню")
    val order = design.getString("nav23","0123").orEmpty().map { it.digitToInt() }.toMutableList()
    val shown = BooleanArray(4) { design.getBoolean("showNav$it",true) }
    val pane = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL;setPadding(dp(16),dp(6),dp(16),dp(6)) }
    val names = CheckBox(this).apply { text = "Показывать подписи"; isChecked = design.getBoolean("labels23",true) }
    fun draw() {
        pane.removeAllViews()
        order.forEachIndexed { pos,index ->
            val line = LinearLayout(this)
            line.addView(CheckBox(this).apply {
                text = labels[index]
                isChecked = shown[index]
                isEnabled = index == 0 || index == 2
                setOnCheckedChangeListener { _,v -> shown[index] = v }
            },LinearLayout.LayoutParams(0,-2,1f))
            listOf(-1,1).forEach { delta ->
                line.addView(Button(this).apply {
                    text = if (delta < 0) "↑" else "↓"
                    isEnabled = pos+delta in order.indices
                    setOnClickListener { java.util.Collections.swap(order,pos,pos+delta);draw() }
                },LinearLayout.LayoutParams(dp(54),-2))
            }
            pane.addView(line)
        }
        pane.addView(names)
    }
    draw()
    AlertDialog.Builder(this).setTitle("Нижняя панель").setView(pane)
        .setPositiveButton("Применить") { _,_ ->
            val edit = design.edit().putString("nav23",order.joinToString("")).putBoolean("labels23",names.isChecked)
            shown.forEachIndexed { i,b -> edit.putBoolean("showNav$i",b) }
            edit.apply();save()
        }.setNegativeButton("Отмена",null).show()
}
