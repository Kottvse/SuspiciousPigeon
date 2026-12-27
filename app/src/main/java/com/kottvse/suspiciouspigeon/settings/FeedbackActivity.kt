package com.kottvse.suspiciouspigeon.settings

import android.os.Bundle
import android.text.InputType
import android.text.format.DateUtils
import android.view.Gravity
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import com.kottvse.suspiciouspigeon.R
import org.json.JSONArray
import org.json.JSONObject

class FeedbackActivity : SettingsPageActivity(R.string.menu_feedback) {
    private val prefs by lazy { getSharedPreferences("support_demo", MODE_PRIVATE) }
    private val items by lazy { JSONArray(prefs.getString("feedback", "[]")) }
    private val topics by lazy {
        listOf(R.string.pref_idea, R.string.pref_issue, R.string.pref_other).map { getString(it) }
    }
    private var topic = 0
    private lateinit var history: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        topic = savedInstanceState?.getInt("topic") ?: 0
        val form = body.section()
        form.choice(R.string.pref_topic, topics, topic) { topic = it }
        val text = form.field(R.id.feedbackMessage, R.string.pref_feedback_body, type =
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            limit = 2000)
        text.minLines = 5
        text.gravity = Gravity.TOP or Gravity.START
        form.setPadding(0, dp(4), 0, dp(16))
        body.note(R.string.pref_feedback_demo)
        history = column()
        body.addView(history)
        renderHistory()
        primaryAction(R.string.pref_feedback_send) {
            val message = text.text.toString().trim()
            if (message.isBlank()) return@primaryAction text.invalid(R.string.pref_feedback_missing)
            items.put(JSONObject().put("topic", topic).put("message", message).put("date", System.currentTimeMillis()))
            save()
            text.text.clear()
            text.clearFocus()
            notifyUser(R.string.pref_feedback_saved)
        }
    }

    private fun save() {
        prefs.edit().putString("feedback", items.toString()).apply()
        renderHistory()
    }

    private fun renderHistory() {
        history.removeAllViews()
        if (items.length() == 0) return
        val card = history.section(R.string.pref_feedback_list)
        for (i in items.length() - 1 downTo 0) {
            val item = items.getJSONObject(i)
            val date = DateUtils.formatDateTime(this, item.getLong("date"), DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
            val title = topics[item.getInt("topic")] + " · " + date
            val message = item.getString("message")
            if (card.childCount > 0) card.divider()
            val preview = card.row(title, message) {
                AlertDialog.Builder(this).setTitle(title).setMessage(message)
                    .setPositiveButton(android.R.string.ok, null)
                    .setNegativeButton(R.string.pref_delete) { _, _ ->
                        confirm(getString(R.string.pref_feedback_remove), R.string.pref_delete) {
                            items.remove(i)
                            save()
                        }
                    }.show()
            }
            preview.maxLines = 2
            preview.ellipsize = android.text.TextUtils.TruncateAt.END
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("topic", topic)
    }
}
