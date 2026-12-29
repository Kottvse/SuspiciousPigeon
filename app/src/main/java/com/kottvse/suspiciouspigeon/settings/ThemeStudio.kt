package com.kottvse.suspiciouspigeon.settings

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.ColorUtils
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.design

internal fun AppSettingsActivity.studio(save: () -> Unit) {
    val panel = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20),dp(8),dp(20),dp(8))
    }
    val preview = TextView(this).apply {
        text = "Мария   ·   12:45\nКак тебе эта тема?"
        setTextColor(getColor(R.color.text_primary))
        setPadding(dp(16),dp(20),dp(16),dp(20))
    }
    panel.addView(preview)
    val color = design.getInt("custom22",intArrayOf(0xff7098ff.toInt(),0xff21b793.toInt(),
        0xffcb70bd.toInt(),0xffff9a43.toInt())[design.getInt("palette",0)])
    val values = intArrayOf(Color.red(color),Color.green(color),Color.blue(color),
        design.getInt("text22",100),design.getInt("scale22",100))
    fun rgb() = Color.rgb(values[0],values[1],values[2])
    fun update() {
        val base = getColor(R.color.background)
        preview.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(ColorUtils.blendARGB(base,rgb(),.45f),ColorUtils.blendARGB(base,rgb(),.08f)))
            .apply { cornerRadius = dp(18).toFloat() }
        preview.textSize = 16f * values[3] / design.getInt("text22",100) * values[4] / design.getInt("scale22",100)
    }
    listOf("Красный","Зелёный","Синий","Текст","Интерфейс").forEachIndexed { index, label ->
        val title = TextView(this)
        panel.addView(title)
        val bar = SeekBar(this).apply {
            max = if (index < 3) 255 else if (index == 3) 135 else 115
            min = if (index < 3) 0 else 85
            contentDescription = label
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(view: SeekBar, value: Int, user: Boolean) {
                    values[index] = value
                    title.text = "$label   $value" + if(index >= 3) "%" else ""
                    update()
                }
                override fun onStartTrackingTouch(view: SeekBar) {}
                override fun onStopTrackingTouch(view: SeekBar) {}
            })
            title.text = "$label   ${values[index]}" + if(index >= 3) "%" else ""
            progress = values[index]
        }
        panel.addView(bar)
    }
    update()
    AlertDialog.Builder(this).setTitle("Моя тема").setView(ScrollView(this).apply { addView(panel) })
        .setPositiveButton("Применить") { _,_ ->
            design.edit().putBoolean("modern",true).putInt("custom22",rgb()).putInt("text22",values[3])
                .putInt("scale22",values[4]).apply()
            save()
        }.setNegativeButton("Отмена",null).setNeutralButton("Сбросить") { _,_ ->
            design.edit().remove("custom22").remove("scale22").remove("text22").apply()
            save()
        }.show()
}
