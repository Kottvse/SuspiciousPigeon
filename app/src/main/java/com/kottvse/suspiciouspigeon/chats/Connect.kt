package com.kottvse.suspiciouspigeon.chats

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.*
import android.widget.*
import androidx.appcompat.app.AlertDialog
import com.kottvse.suspiciouspigeon.PigeonActivity
import com.kottvse.suspiciouspigeon.design
import com.kottvse.suspiciouspigeon.ui.applySystemAndImeInsets

internal fun PigeonActivity.addressDialog(online: Boolean, initial: String = "") {
    val field = EditText(this).apply {
        inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        hint = "https://chat.example.org"
        setSingleLine()
        setText(initial.ifBlank { if (online) design.getString("hub23","") else "" })
    }
    AlertDialog.Builder(this).setTitle(if (online) "Связь с ПК" else "Браузер")
        .setMessage(if (online) "Введите адрес своего сервера 2.3. Войдите в тот же аккаунт на ПК. Откроется защищённая вкладка браузера. Локальные чаты останутся на телефоне."
            else "Откроется страница HTTPS. Скрипты в режиме чтения отключены.")
        .setView(field).setPositiveButton("Открыть") { _,_ ->
            val raw = field.text.toString().trim()
            val uri = runCatching { java.net.URI(raw) }.getOrNull()
            if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null) {
                Toast.makeText(this,"Проверьте HTTPS-адрес",Toast.LENGTH_LONG).show()
            } else if (online) {
                val origin = "https://" + uri.rawAuthority
                val intent = Intent(Intent.ACTION_VIEW,Uri.parse(origin)).apply {
                    putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION",null) })
                    putExtra("android.support.customtabs.extra.TITLE_VISIBILITY",1)
                }
                runCatching { startActivity(intent); design.edit().putString("hub23",origin).apply() }
                    .onFailure { Toast.makeText(this,"Нужен браузер с HTTPS",Toast.LENGTH_LONG).show() }
            } else startActivity(Intent(this,ReaderActivity::class.java).putExtra("page",raw))
        }.setNegativeButton("Отмена",null).show()
}

class ReaderActivity : PigeonActivity() {
    private lateinit var page: WebView
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; applySystemAndImeInsets() }
        val controls = LinearLayout(this)
        val address = TextView(this).apply { maxLines = 2; textSize = 14f }
        controls.addView(Button(this).apply { text = "←"; setOnClickListener { if (page.canGoBack()) page.goBack() else finish() } })
        controls.addView(address,LinearLayout.LayoutParams(0,-2,1f))
        controls.addView(Button(this).apply { text = "↗"; setOnClickListener {
            page.url?.takeIf { it.startsWith("https://") }?.let { runCatching { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(it))) } }
        } })
        page = WebView(this).apply {
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptEnabled = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient = object: WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme != "https"
                override fun onPageStarted(view: WebView, url: String, icon: android.graphics.Bitmap?) {
                    address.text = Uri.parse(url).host
                }
            }
        }
        root.addView(controls)
        root.addView(page,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        intent.getStringExtra("page")?.takeIf { it.startsWith("https://") }?.let(page::loadUrl)
    }
    override fun onDestroy() { (page.parent as? android.view.ViewGroup)?.removeView(page);page.destroy();super.onDestroy() }
}
