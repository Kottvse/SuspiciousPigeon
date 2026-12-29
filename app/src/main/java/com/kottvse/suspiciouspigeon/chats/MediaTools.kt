package com.kottvse.suspiciouspigeon.chats

import android.graphics.*
import android.media.MediaPlayer
import android.net.Uri
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.nl.translate.*
import kotlinx.coroutines.*
import java.io.File

internal fun AppCompatActivity.translateMessage(text: String) {
    val codes = listOf("ru","en","uk","de","fr","es","it","tr","zh","ja","pl")
    val names = codes.map { java.util.Locale.forLanguageTag(it).getDisplayLanguage(java.util.Locale.forLanguageTag("ru")) }
    val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40,24,40,16) }
    fun language(label: String, index: Int): Spinner {
        panel.addView(TextView(this).apply { this.text = label })
        return Spinner(this).apply {
            adapter = ArrayAdapter(this@translateMessage,android.R.layout.simple_spinner_dropdown_item,names)
            setSelection(index)
            panel.addView(this)
        }
    }
    val russian = text.any { it in 'А'..'я' }
    val from = language("Исходный язык",if (russian) 0 else 1)
    val to = language("Перевести на",if (russian) 1 else 0)
    val result = TextView(this).apply { this.text = "При первом запуске потребуется загрузка модели. Результат машинного перевода может содержать ошибки."; setTextIsSelectable(true) }
    panel.addView(result)
    val dialog = AlertDialog.Builder(this).setTitle("Перевод на устройстве")
        .setView(ScrollView(this).apply { addView(panel) }).setPositiveButton("Перевести",null).setNegativeButton("Закрыть",null).show()
    val button = dialog.getButton(-1)
    var client: Translator? = null
    dialog.setOnDismissListener { client?.close() }
    button.setOnClickListener {
        val a = codes[from.selectedItemPosition]
        val b = codes[to.selectedItemPosition]
        if (a == b) { result.text = text; return@setOnClickListener }
        client?.close()
        val translator = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(a).setTargetLanguage(b).build())
        client = translator
        result.text = "Подготовка модели…"
        button.isEnabled = false
        translator.downloadModelIfNeeded().onSuccessTask { translator.translate(text) }
            .addOnCompleteListener { task ->
                if (dialog.isShowing) {
                    result.text = if (task.isSuccessful) task.result else "Ошибка перевода. Проверьте сеть и свободную память."
                    button.isEnabled = true
                }
            }
    }
}

internal fun AppCompatActivity.photoStudio(input: Uri, done: (Uri?) -> Unit) {
    lifecycleScope.launch {
        val original = withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver,input)) { decoder,info,_ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize(((maxOf(info.size.width,info.size.height)+1599)/1600).coerceAtLeast(1))
            } }.getOrNull()
        }
        if (original == null) {
            Toast.makeText(this@photoStudio,"Не удалось открыть фото",Toast.LENGTH_SHORT).show()
            done(null)
            return@launch
        }
        val panel = LinearLayout(this@photoStudio).apply { orientation = LinearLayout.VERTICAL }
        val photo = ImageView(this@photoStudio).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        panel.addView(photo, LinearLayout.LayoutParams(-1,resources.displayMetrics.heightPixels / 3))
        val bar = LinearLayout(this@photoStudio)
        panel.addView(bar)
        var angle = 0
        var square = false
        var mono = false
        var bitmap = original
        fun render() {
            val w = original.width
            val h = original.height
            val sw = if (square) minOf(w,h) else w
            val sh = if (square) minOf(w,h) else h
            bitmap = Bitmap.createBitmap(original,(w-sw)/2,(h-sh)/2,sw,sh,Matrix().apply { postRotate(angle.toFloat()) },true)
            photo.setImageBitmap(bitmap)
            photo.colorFilter = if (mono) ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) else null
        }
        listOf("↻ 90°","Квадрат","Ч/Б").forEachIndexed { index,name ->
            bar.addView(Button(this@photoStudio).apply {
                text = name
                isAllCaps = false
                setOnClickListener {
                    when(index) { 0 -> angle = (angle+90)%360; 1 -> square = !square; 2 -> mono = !mono }
                    render()
                }
            },LinearLayout.LayoutParams(0,-2,1f))
        }
        render()
        AlertDialog.Builder(this@photoStudio).setTitle("Редактор фото").setView(panel)
            .setNegativeButton("Назад") { _,_ -> done(null) }.setOnCancelListener { done(null) }
            .setPositiveButton("Применить") { _,_ ->
                lifecycleScope.launch {
                    val filter = photo.colorFilter
                    val uri = withContext(Dispatchers.IO) { runCatching {
                        val image = Bitmap.createBitmap(bitmap.width,bitmap.height,Bitmap.Config.ARGB_8888)
                        Canvas(image).drawBitmap(bitmap,0f,0f,Paint().apply { colorFilter = filter })
                        val folder = File(cacheDir,"edited").apply { mkdirs() }
                        val file = File.createTempFile("photo_",".jpg",folder)
                        file.outputStream().use { check(image.compress(Bitmap.CompressFormat.JPEG,93,it)) }
                        Uri.fromFile(file)
                    }.getOrNull() }
                    if (uri == null) Toast.makeText(this@photoStudio,"Ошибка сохранения фото",Toast.LENGTH_SHORT).show()
                    done(uri)
                }
            }.show()
    }
}

internal class MusicDialog(private val host: AppCompatActivity) {
    private var dialog: AlertDialog? = null
    fun close() { dialog?.dismiss(); dialog = null }
    fun play(tracks: List<Pair<String, Uri>>, start: Int) {
        close()
        if (tracks.isEmpty()) return
        val panel = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL; setPadding(32,24,32,12) }
        val name = TextView(host).apply { gravity = Gravity.CENTER; textSize = 17f }
        val slider = SeekBar(host).apply { contentDescription = "Позиция" }
        val clock = TextView(host).apply { gravity = Gravity.CENTER }
        val bar = LinearLayout(host)
        listOf(name,slider,clock,bar).forEach { panel.addView(it) }
        val buttons = listOf("⏮","▶","⏭").map { label -> Button(host).apply {
            text = label
            bar.addView(this,LinearLayout.LayoutParams(0,-2,1f))
        } }
        var index = start
        var media: MediaPlayer? = null
        var ready = false
        fun time(ms:Int) = "%02d:%02d".format(ms/60000,ms/1000%60)
        val tick = object: Runnable {
            override fun run() {
                if (ready) media?.let {
                    if (!slider.isPressed) slider.progress = it.currentPosition
                    clock.text = time(slider.progress) + " / " + time(slider.max)
                }
                slider.postDelayed(this,350)
            }
        }
        fun open(i:Int) {
            media?.release()
            ready = false
            slider.progress = 0
            slider.isEnabled = false
            index = Math.floorMod(i,tracks.size)
            name.text = tracks[index].first
            clock.text = "Открытие…"
            val m = MediaPlayer()
            media = m
            m.setOnPreparedListener {
                if (media === it) {
                    ready = true
                    slider.max = it.duration.coerceAtLeast(1)
                    slider.isEnabled = true
                    buttons[1].text = "Ⅱ"
                    it.start()
                }
            }
            m.setOnCompletionListener {
                if (index < tracks.lastIndex) open(index+1) else { buttons[1].text = "▶"; it.seekTo(0) }
            }
            m.setOnErrorListener { _,_,_ -> ready = false; clock.text = "Формат недоступен"; true }
            runCatching { m.setDataSource(host,tracks[index].second); m.prepareAsync() }
                .onFailure { clock.text = "Файл недоступен" }
        }
        buttons[0].setOnClickListener { open(index-1) }
        buttons[2].setOnClickListener { open(index+1) }
        buttons[1].setOnClickListener {
            if (ready) media?.let { if (it.isPlaying) { it.pause(); buttons[1].text = "▶" }
                else { it.start(); buttons[1].text = "Ⅱ" } }
        }
        slider.setOnSeekBarChangeListener(object: SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(view:SeekBar,value:Int,user:Boolean) { if(user && ready) media?.seekTo(value) }
            override fun onStartTrackingTouch(view:SeekBar) {}
            override fun onStopTrackingTouch(view:SeekBar) {}
        })
        dialog = AlertDialog.Builder(host).setTitle("Музыка").setView(panel).setNegativeButton("Закрыть",null).show()
        dialog?.setOnDismissListener {
            slider.removeCallbacks(tick)
            ready = false
            media?.release()
            media = null
        }
        slider.post(tick)
        open(start)
    }
}
