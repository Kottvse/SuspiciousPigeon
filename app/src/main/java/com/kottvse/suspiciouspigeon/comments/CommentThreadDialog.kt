package com.kottvse.suspiciouspigeon.comments

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.card.MaterialCardView
import com.kottvse.suspiciouspigeon.R
import java.util.UUID

// Локальная модель комментария; позже её можно заменить данными backend без изменения интерфейса.
data class PostComment(
    val id: String = UUID.randomUUID().toString(),
    val author: String,
    var body: String,
    val time: String = "сейчас",
    val isMine: Boolean = false,
    var replyToAuthor: String? = null,
    var replyToId: String? = null,
    var repliesExpanded: Boolean = false,
    var likes: Int = 0,
    var isLiked: Boolean = false,
    var edited: Boolean = false
)

// Общий прототип ветки комментариев для постов Стены и публикаций канала.
object CommentThreadDialog {
    fun show(activity: Activity, postAuthor: String, postBody: String, comments: MutableList<PostComment>, currentUserName: String, isPostOwner: Boolean, onCountChanged: (Int) -> Unit) {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), dp(activity, 8))
        }
        root.addView(TextView(activity).apply {
            text = "$postAuthor · ${postBody.take(110)}"
            textSize = 13f
            setTextColor(activity.getColor(R.color.text_secondary))
            setPadding(0, 0, 0, dp(activity, 8))
        })
        val scroll = ScrollView(activity)
        val commentList = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(commentList)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val replyBanner = TextView(activity).apply {
            visibility = View.GONE
            setTextColor(activity.getColor(R.color.navigation_active))
            setPadding(dp(activity, 4), dp(activity, 6), 0, dp(activity, 4))
        }
        root.addView(replyBanner)
        val composerRow = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
        val input = EditText(activity).apply {
            hint = "Написать комментарий"
            minLines = 1
            maxLines = 4
            setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8))
            background = GradientDrawable().apply { cornerRadius = dp(activity, 22).toFloat(); setColor(activity.getColor(R.color.block)) }
        }
        composerRow.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val send = TextView(activity).apply {
            text = "➤"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(activity.getColor(R.color.navigation_active))
            contentDescription = "Отправить комментарий"
            setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 4), dp(activity, 8))
        }
        composerRow.addView(send)
        root.addView(composerRow)
        var replyingTo: PostComment? = null

        fun actionText(label: String, onClick: () -> Unit) = TextView(activity).apply {
            text = label
            textSize = 12f
            setTextColor(activity.getColor(R.color.text_secondary))
            setPadding(0, dp(activity, 4), dp(activity, 14), dp(activity, 4))
            setOnClickListener { onClick() }
        }
        fun renderComments() {
            commentList.removeAllViews()
            if (comments.isEmpty()) commentList.addView(TextView(activity).apply {
                text = "Комментариев пока нет. Будьте первым."
                gravity = Gravity.CENTER
                setTextColor(activity.getColor(R.color.text_secondary))
                setPadding(0, dp(activity, 28), 0, dp(activity, 28))
            })
            comments.forEach { comment ->
                val card = MaterialCardView(activity).apply {
                    radius = dp(activity, 12).toFloat()
                    cardElevation = 0f
                    setCardBackgroundColor(activity.getColor(R.color.block))
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(activity, 8) }
                }
                val content = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 8)) }
                val header = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
                val initials = comment.author.trim().split(" ")
                    .take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("")
                val avatar = TextView(activity).apply {
                    text = initials
                    gravity = Gravity.CENTER
                    textSize = 10f
                    val colors = intArrayOf(
                        Color.rgb(241, 229, 255), Color.rgb(255, 239, 196),
                        Color.rgb(220, 244, 230), Color.rgb(255, 225, 211),
                        Color.rgb(220, 238, 255), Color.rgb(250, 225, 237)
                    )
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(colors[Math.floorMod(comment.author.hashCode(), colors.size)])
                    }
                    contentDescription = "Профиль: ${comment.author}"
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { CommentProfileNavigation.open(activity, comment.author) }
                }
                header.addView(avatar, LinearLayout.LayoutParams(dp(activity, 30), dp(activity, 30)).apply {
                    marginEnd = dp(activity, 8)
                })
                header.addView(TextView(activity).apply {
                    text = comment.author + if (comment.edited) " · ред." else ""
                    textSize = 13f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(activity.getColor(R.color.text_primary))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { CommentProfileNavigation.open(activity, comment.author) }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                header.addView(TextView(activity).apply { text = comment.time; textSize = 11f; setTextColor(activity.getColor(R.color.text_secondary)) })
                content.addView(header)
                comment.replyToAuthor?.let { repliedTo -> content.addView(TextView(activity).apply {
                    text = "↳ Ответ пользователю $repliedTo"
                    textSize = 12f
                    setTextColor(activity.getColor(R.color.navigation_active))
                    setPadding(0, dp(activity, 4), 0, 0)
                }) }
                content.addView(TextView(activity).apply {
                    text = comment.body
                    textSize = 14f
                    setTextColor(activity.getColor(R.color.text_primary))
                    setPadding(0, dp(activity, 5), 0, dp(activity, 5))
                })
                val actions = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
                actions.addView(TextView(activity).apply {
                    text = (if (comment.isLiked) "♥ " else "♡ ") + comment.likes
                    textSize = 12f
                    setTextColor(activity.getColor(R.color.navigation_active))
                    setPadding(0, dp(activity, 4), dp(activity, 16), dp(activity, 4))
                    setOnClickListener {
                        comment.isLiked = !comment.isLiked
                        comment.likes = (comment.likes + if (comment.isLiked) 1 else -1).coerceAtLeast(0)
                        text = (if (comment.isLiked) "♥ " else "♡ ") + comment.likes
                    }
                })
                actions.addView(actionText("Ответить") {
                    replyingTo = comment
                    replyBanner.text = "Ответ пользователю ${comment.author}   ✕"
                    replyBanner.visibility = View.VISIBLE
                    input.requestFocus()
                })
                if (comment.isMine) actions.addView(actionText("Изменить") {
                    val editInput = EditText(activity).apply { setText(comment.body); minLines = 2 }
                    AlertDialog.Builder(activity).setTitle("Изменить комментарий").setView(editInput)
                        .setNegativeButton("Отмена", null)
                        .setPositiveButton("Сохранить") { _, _ ->
                            val updated = editInput.text.toString().trim()
                            if (updated.isNotEmpty()) { comment.body = updated; comment.edited = true; renderComments() }
                        }.show()
                })
                if (comment.isMine || isPostOwner) actions.addView(actionText("Удалить") {
                    AlertDialog.Builder(activity).setTitle("Удалить комментарий?").setMessage("Это действие нельзя отменить.")
                        .setNegativeButton("Отмена", null)
                        .setPositiveButton("Удалить") { _, _ -> if (comments.remove(comment)) { onCountChanged(-1); renderComments() } }.show()
                })
                content.addView(actions)
                card.addView(content)
                commentList.addView(card)
            }
        }
        replyBanner.setOnClickListener { replyingTo = null; replyBanner.visibility = View.GONE }
        send.setOnClickListener {
            val body = input.text.toString().trim()
            if (body.isNotEmpty()) {
                comments.add(PostComment(author = currentUserName, body = body, isMine = true, replyToAuthor = replyingTo?.author))
                onCountChanged(1)
                input.text.clear()
                replyingTo = null
                replyBanner.visibility = View.GONE
                renderComments()
                scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
            }
        }
        renderComments()
        val dialog = AlertDialog.Builder(activity).setTitle("Комментарии · ${comments.size}").setView(root).setNegativeButton("Закрыть", null).create()
        dialog.setOnShowListener {
            dialog.window?.setLayout(minOf(dp(activity, 560), activity.resources.displayMetrics.widthPixels - dp(activity, 32)), minOf(dp(activity, 640), activity.resources.displayMetrics.heightPixels - dp(activity, 80)))
            dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.show()
    }
    private fun dp(activity: Activity, value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()
}
