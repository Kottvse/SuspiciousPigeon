package com.kottvse.suspiciouspigeon.chats

import android.os.Bundle
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.RingtoneManager
import com.kottvse.suspiciouspigeon.settings.appPrefs
import com.kottvse.suspiciouspigeon.design
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets
import org.json.JSONObject
import java.net.URL
import java.io.File

class RoomActivity : com.kottvse.suspiciouspigeon.PigeonActivity() {
    private val replyAction = "com.kottvse.suspiciouspigeon.REPLY." + java.util.UUID.randomUUID()
    private val replyReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
            if (!active || intent.action != replyAction || design.getBoolean("lock22",false)) return
            val body = android.app.RemoteInput.getResultsFromIntent(intent)?.getCharSequence("answer")?.toString()?.trim().orEmpty()
            if (body.length !in 1..2000) return
            getSystemService(NotificationManager::class.java).cancel(22)
            if (busy) {
                input.text.append(body)
                Toast.makeText(context,"Ответ в поле ввода. Нажмите отправить.",Toast.LENGTH_LONG).show()
            } else request("send",body)
        }
    }

    private fun inlineAction(): Notification.Action {
        val intent = android.content.Intent(replyAction).setPackage(packageName)
        val pi = android.app.PendingIntent.getBroadcast(this,23,intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or if (android.os.Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0)
        val field = android.app.RemoteInput.Builder("answer").setLabel("Ответ").build()
        return Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this,
            com.kottvse.suspiciouspigeon.R.drawable.ic_action_attach),"Ответить",pi).addRemoteInput(field).build()
    }
    private var sessions = emptyList<JSONObject>()
    private var tasks = emptyList<JSONObject>()
    private var lastPost = -1L
    private var supportsLists = false
    private val permission = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { allowed ->
        appPrefs.edit().putBoolean("alerts22",allowed).apply()
        Toast.makeText(this,if (allowed) "Оповещения включены" else "Уведомления не разрешены",Toast.LENGTH_SHORT).show()
    }

    private fun alerts() {
        if (appPrefs.getBoolean("alerts22",false)) {
            appPrefs.edit().putBoolean("alerts22",false).apply()
            getSystemService(NotificationManager::class.java).cancel(22)
            Toast.makeText(this,"Оповещения выключены",Toast.LENGTH_SHORT).show()
        } else if (android.os.Build.VERSION.SDK_INT >= 33) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        else {
            appPrefs.edit().putBoolean("alerts22",true).apply()
            Toast.makeText(this,"Оповещения включены",Toast.LENGTH_SHORT).show()
        }
    }

    private fun notifyPost(p: JSONObject) {
        if (!active || !appPrefs.getBoolean("alerts22",false) || !appPrefs.getBoolean("notifications",true)
            || !appPrefs.getBoolean("notify_messages",true)) return
        val nm = getSystemService(NotificationManager::class.java)
        val tone = appPrefs.getString("tone22",RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION).toString()).orEmpty()
        val key = "rooms_" + tone.hashCode()
        val channel = NotificationChannel(key,"Сообщения открытой комнаты",NotificationManager.IMPORTANCE_DEFAULT)
        channel.setSound(if (tone.isEmpty()) null else android.net.Uri.parse(tone),
            android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).build())
        val preview = appPrefs.getBoolean("message_preview",false) && !design.getBoolean("lock22",false)
        runCatching {
            nm.createNotificationChannel(channel)
            nm.notify(22, Notification.Builder(this,key)
                .setSmallIcon(com.kottvse.suspiciouspigeon.R.drawable.ic_action_attach)
                .setContentTitle("SuspiciousPigeon")
                .setContentText(if (preview) p.optString("name") + " · " + p.optString("body").take(100) else "Новое сообщение")
                .apply { if (!design.getBoolean("lock22",false)) addAction(inlineAction()) }
                .setVisibility(Notification.VISIBILITY_SECRET).setTimeoutAfter(20000L).build())
        }
    }

    private fun toolsMenu() {
        val alerts = if (appPrefs.getBoolean("alerts22",false)) "Выключить оповещения" else "Уведомлять, пока комната открыта"
        AlertDialog.Builder(this).setTitle("Онлайн-комната")
            .setItems(arrayOf("Общие задачи · ${tasks.size}", "Активные сеансы · ${sessions.size}", alerts)) { _,i ->
                if (i == 2) alerts()
                else if (!supportsLists) Toast.makeText(this,"Нужен сервер версии 2.2",Toast.LENGTH_SHORT).show()
                else if (i == 1) AlertDialog.Builder(this).setTitle("Активны за 30 секунд")
                    .setMessage(sessions.joinToString("\n") { it.optString("name") + if (it.optBoolean("mine")) " · это устройство" else "" })
                    .setPositiveButton("Закрыть",null).show()
                else taskList()
            }.show()
    }

    private fun taskList() {
        val items = tasks
        AlertDialog.Builder(this).setTitle("Общие задачи · ${items.count { it.optInt("done") == 1 }}/${items.size}")
            .setItems(items.map { (if (it.optInt("done")==1) "☑  " else "☐  ") + it.optString("body") }.toTypedArray()) { _, i ->
                val t = items[i]
                val done = t.optInt("done")==1
                AlertDialog.Builder(this).setTitle(t.optString("body"))
                    .setPositiveButton(if (done) "Вернуть" else "Готово") { _,_ ->
                        request(if (done) "reopen" else "done", id=t.getLong("id"))
                    }.apply {
                        if (t.optInt("mine")==1) setNeutralButton("Удалить") { _,_ -> request("drop",id=t.getLong("id")) }
                    }.setNegativeButton("Назад",null).show()
            }.setPositiveButton("Добавить") { _,_ ->
                val entry = field("Текст задачи")
                AlertDialog.Builder(this).setView(entry).setTitle("Новая задача")
                    .setPositiveButton("Добавить") { _,_ ->
                        val body = entry.text.toString().trim()
                        if (body.length in 1..200) request("task",body)
                        else Toast.makeText(this,"Введите от 1 до 200 символов",Toast.LENGTH_SHORT).show()
                    }.setNegativeButton("Отмена",null).show()
            }.setNegativeButton("Назад",null).show()
    }
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var rows: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var submit: Button
    private lateinit var join: LinearLayout
    private lateinit var chat: LinearLayout
    private var endpoint = ""
    private var code = ""
    private var nick = ""
    private var last = ""
    private var active = false
    private var busy = false
    private val tick = Runnable { request() }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun field(label: String) = EditText(this).apply { hint = label; setSingleLine() }
    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { action() }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        val root = column()
        root.applySystemAndImeInsets()
        val pane = column().apply { setPadding(32,20,32,12) }
        root.addView(pane, LinearLayout.LayoutParams(-1,-1))
        pane.addView(TextView(this).apply { text = "Онлайн-комната"; textSize = 24f })
        status = TextView(this).apply { text = "Только текст · сервер видит сообщения. Используйте доверенный адрес." }
        pane.addView(status)
        join = column()
        val address = field("https://chat.example.org")
        val key = field("Код приглашения").apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val name = field("Ваше имя")
        join.addView(address)
        join.addView(key)
        join.addView(name)
        join.addView(button("Войти") {
            if (busy) return@button
            endpoint = address.text.toString().trim().trimEnd('/')
            code = key.text.toString().trim()
            nick = name.text.toString().trim()
            if (!endpoint.matches(Regex("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?")) ||
                !code.matches(Regex("[a-f0-9]{48}")) || nick.length !in 1..32) {
                status.text = "Проверьте HTTPS-адрес, код и имя (1–32 символа)"
            } else request()
        })
        pane.addView(join)
        chat = column().apply { visibility = View.GONE }
        chat.addView(button("Задачи, сеансы и уведомления") { toolsMenu() })
        pane.addView(chat, LinearLayout.LayoutParams(-1,0,1f))
        rows = column()
        scroll = ScrollView(this).apply { addView(rows) }
        chat.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        input = field("Сообщение")
        submit = button("Отправить") {
            val text = input.text.toString().trim()
            if (text.length in 1..2000) request("send", text)
            else status.text = "Введите от 1 до 2000 символов"
        }
        chat.addView(input)
        chat.addView(submit)
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        active = true
        androidx.core.content.ContextCompat.registerReceiver(this,replyReceiver,android.content.IntentFilter(replyAction),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        if (chat.visibility == View.VISIBLE) request()
    }
    override fun onStop() {
        active = false
        unregisterReceiver(replyReceiver)
        getSystemService(NotificationManager::class.java).cancel(22)
        status.removeCallbacks(tick)
        super.onStop()
    }
    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun request(action: String = "list", body: String = "", id: Long = 0) {
        if (busy) {
            if (action != "list") Toast.makeText(this, "Идёт синхронизация, повторите действие", Toast.LENGTH_SHORT).show()
            return
        }
        busy = true
        status.removeCallbacks(tick)
        submit.isEnabled = false
        if (join.visibility == View.VISIBLE) status.text = "Подключение…"
        worker.execute {
            val result = runCatching {
                val file = File(noBackupFilesDir, "author_" + java.util.UUID.nameUUIDFromBytes(endpoint.toByteArray()))
                if (!file.exists()) file.writeText(ByteArray(24).apply { java.security.SecureRandom().nextBytes(this) }
                    .joinToString("") { "%02x".format(it) })
                val data = JSONObject().put("room", code).put("author", file.readText()).put("name", nick)
                    .put("action", action).put("body", body).put("id", id)
                val c = URL(endpoint + "/room").openConnection() as javax.net.ssl.HttpsURLConnection
                try {
                    c.instanceFollowRedirects = false
                    c.connectTimeout = 6000
                    c.readTimeout = 8000
                    c.doOutput = true
                    c.requestMethod = "POST"
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(data.toString().toByteArray()) }
                    check(c.responseCode == 200)
                    val bytes = c.inputStream.use { stream ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            check(out.size() + count <= 1500000)
                            out.write(buffer, 0, count)
                        }
                        out.toByteArray() }
                    JSONObject(String(bytes, Charsets.UTF_8)).also { it.getJSONArray("posts") }
                } finally { c.disconnect() }
            }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                busy = false
                submit.isEnabled = true
                result.onSuccess { response ->
                    val posts = response.getJSONArray("posts")
                    sessions = response.optJSONArray("sessions").objects()
                    tasks = response.optJSONArray("tasks").objects()
                    supportsLists = response.has("tasks")
                    val latest = posts.optJSONObject(posts.length()-1)
                    if (latest != null && lastPost >= 0 && latest.optLong("id") > lastPost && latest.optInt("mine") == 0) notifyPost(latest)
                    lastPost = maxOf(lastPost,latest?.optLong("id") ?: 0L)
                    if (action in listOf("task","done","reopen","drop") && active) taskList()
                    join.visibility = View.GONE
                    chat.visibility = View.VISIBLE
                    status.text = "В сети · последние 100 сообщений · $nick"
                    if (action == "send" && input.text.toString().trim() == body) input.text.clear()
                    if (last != posts.toString()) {
                        val bottom = !scroll.canScrollVertically(1) || action == "send"
                        last = posts.toString()
                        rows.removeAllViews()
                        for (i in 0 until posts.length()) {
                            val p = posts.optJSONObject(i) ?: continue
                            val mine = p.optInt("mine") == 1
                            rows.addView(TextView(this).apply {
                                text = p.optString("name") + "   " + android.text.format.DateFormat.format("HH:mm", p.optLong("sent")) +
                                    "\n" + p.optString("body")
                                textSize = 16f
                                setPadding(24,18,24,18)
                                setBackgroundColor(if (mine) 0x32479ee6 else 0x12888888)
                                if (mine) setOnLongClickListener { manage(p); true }
                            }, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = 12 })
                        }
                        if (bottom) scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                    }
                }.onFailure { status.text = "Ошибка синхронизации. Проверьте адрес, код и сеть." }
                if (active && chat.visibility == View.VISIBLE) status.postDelayed(tick, 3000)
            }
        }
    }

    private fun manage(post: JSONObject) {
        val value = field("Сообщение").apply { setText(post.optString("body")) }
        val id = post.optLong("id")
        AlertDialog.Builder(this).setTitle("Моё сообщение").setView(value)
            .setPositiveButton("Изменить") { _, _ -> request("edit", value.text.toString(), id) }
            .setNegativeButton("Отмена", null)
            .setNeutralButton("Удалить") { _, _ ->
                AlertDialog.Builder(this).setTitle("Удалить для всех?")
                    .setPositiveButton("Удалить") { _, _ -> request("delete", id = id) }
                    .setNegativeButton("Отмена", null).show()
            }.show()
    }
}
