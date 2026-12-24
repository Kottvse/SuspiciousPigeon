package com.kottvse.suspiciouspigeon.comments

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextWatcher
import android.text.Editable
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.ui.FullscreenTextEditor

// Создаёт компактную ветку комментариев прямо под содержимым поста.
object InlineCommentsView {
    fun create(
        activity: Activity,
        comments: MutableList<PostComment>,
        initialCount: Int,
        currentUserName: String,
        isPostOwner: Boolean,
        showAll: Boolean,
        onShowAllChanged: (Boolean) -> Unit,
        onCountChanged: (Int) -> Unit,
        onRefresh: () -> Unit
    ): LinearLayout {
        if (comments.isEmpty() && initialCount > 0) {
            val first = PostComment(author = "Мария Лебедева", body = "Спасибо за публикацию!", time = "10:34", likes = 2)
            comments.addAll(listOf(
                first,
                PostComment(author = "Илья Петров", body = "Полезно, обязательно поделюсь.", time = "10:41", replyToAuthor = first.author, replyToId = first.id),
                PostComment(author = "Анна Смирнова", body = "Согласна, хорошая новость.", time = "10:43", replyToAuthor = first.author, replyToId = first.id),
                PostComment(author = currentUserName, body = "Рад, что вам пригодилось.", time = "10:48", isMine = true),
                PostComment(author = "Дмитрий Орлов", body = "Спасибо за подробности.", time = "10:52", replyToAuthor = first.author, replyToId = first.id)
            ))
        }

        val root = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        root.addView(View(activity).apply {
            setBackgroundColor(activity.getColor(R.color.text_secondary))
            alpha = 0.25f
        }, LinearLayout.LayoutParams(-1, dp(activity, 1)).apply {
            topMargin = dp(activity, 8)
            bottomMargin = dp(activity, 6)
        })

        var replyTarget: PostComment? = null
        val composerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(activity, 5), 0, 0)
        }
        val input = EditText(activity).apply {
            tag = "commentComposer"
            hint = "Написать комментарий..."
            maxLines = 6
            textSize = 13f
            setPadding(dp(activity, 12), dp(activity, 7), dp(activity, 12), dp(activity, 7))
            background = GradientDrawable().apply {
                cornerRadius = dp(activity, 18).toFloat()
                setColor(activity.getColor(R.color.block))
            }
        }

        val expandComposer = TextView(activity).apply {
            text = "⤢"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(activity.getColor(R.color.text_primary))
            contentDescription = "Развернуть поле ввода"
            visibility = View.GONE
            setPadding(dp(activity, 8), 0, dp(activity, 8), 0)
            setOnClickListener {
                FullscreenTextEditor.show(
                    activity = activity,
                    title = "Комментарий",
                    initialText = input.text.toString(),
                    hint = input.hint.toString()
                ) { updatedText ->
                    input.setText(updatedText)
                    input.setSelection(input.text.length)
                }
            }
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                input.post { expandComposer.visibility = if (input.lineCount >= 6) View.VISIBLE else View.GONE }
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        fun action(label: String, onClick: (View) -> Unit) = TextView(activity).apply {
            text = label
            textSize = 11f
            setTextColor(activity.getColor(R.color.text_secondary))
            setPadding(0, dp(activity, 3), dp(activity, 12), dp(activity, 3))
            setOnClickListener { onClick(this) }
        }

        fun renderComment(comment: PostComment, isReply: Boolean) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
                setPadding(if (isReply) dp(activity, 22) else 0, dp(activity, 5), 0, dp(activity, 5))
            }
            val avatar = TextView(activity).apply {
                text = comment.author.split(" ").take(2).joinToString("") { it.take(1) }
                gravity = Gravity.CENTER
                textSize = 10f
                val avatarColors = intArrayOf(
                    Color.rgb(241, 229, 255), Color.rgb(255, 239, 196),
                    Color.rgb(220, 244, 230), Color.rgb(255, 225, 211),
                    Color.rgb(220, 238, 255), Color.rgb(250, 225, 237)
                )
                val foregroundColors = intArrayOf(
                    Color.rgb(112, 67, 174), Color.rgb(135, 95, 20),
                    Color.rgb(43, 119, 78), Color.rgb(159, 78, 40),
                    Color.rgb(52, 104, 151), Color.rgb(145, 62, 105)
                )
                val avatarIndex = Math.floorMod(comment.author.hashCode(), avatarColors.size)
                setTextColor(foregroundColors[avatarIndex])
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(avatarColors[avatarIndex])
                }
                contentDescription = "Профиль: ${comment.author}"
                isClickable = true
                isFocusable = true
                setOnClickListener { CommentProfileNavigation.open(activity, comment.author) }
                layoutParams = LinearLayout.LayoutParams(dp(activity, if (isReply) 25 else 30), dp(activity, if (isReply) 25 else 30))
            }
            row.addView(avatar)
            val details = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(activity, 8), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            details.addView(TextView(activity).apply {
                text = comment.author + if (comment.edited) " · ред." else ""
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(activity.getColor(R.color.text_primary))
                isClickable = true
                isFocusable = true
                setOnClickListener { CommentProfileNavigation.open(activity, comment.author) }
            })
            if (isReply && comment.replyToAuthor != null) {
                details.addView(TextView(activity).apply {
                    text = "↳ ответ пользователю " + comment.replyToAuthor
                    textSize = 11f
                    setTextColor(activity.getColor(R.color.navigation_active))
                })
            }
            details.addView(TextView(activity).apply {
                text = comment.body
                textSize = 13f
                setTextColor(activity.getColor(R.color.text_primary))
                setPadding(0, dp(activity, 2), 0, dp(activity, 2))
            })

            val actions = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            actions.addView(action(comment.time + "   Ответить") {
                replyTarget = comment
                input.hint = "Ответ для " + comment.author
                input.requestFocus()
            })
            actions.addView(action((if (comment.isLiked) "♥ " else "♡ ") + comment.likes) {
                comment.isLiked = !comment.isLiked
                comment.likes = (comment.likes + if (comment.isLiked) 1 else -1).coerceAtLeast(0)
                onRefresh()
            })
            if (comment.isMine || isPostOwner) {
                actions.addView(action("⋯") {
                    PopupMenu(activity, it).apply {
                        if (comment.isMine) menu.add("Изменить").setOnMenuItemClickListener {
                            val edit = EditText(activity).apply { setText(comment.body) }
                            AlertDialog.Builder(activity)
                                .setTitle("Изменить комментарий")
                                .setView(edit)
                                .setNegativeButton("Отмена", null)
                                .setPositiveButton("Сохранить") { _, _ ->
                                    val updated = edit.text.toString().trim()
                                    if (updated.isNotEmpty()) {
                                        comment.body = updated
                                        comment.edited = true
                                        onRefresh()
                                    }
                                }.show()
                            true
                        }
                        menu.add("Удалить").setOnMenuItemClickListener {
                            if (comments.remove(comment)) {
                                onCountChanged(-1)
                                onRefresh()
                            }
                            true
                        }
                        show()
                    }
                })
            }
            details.addView(actions)
            row.addView(details)
            root.addView(row)
        }

        val topLevel = comments.filter { it.replyToId == null }
        val visibleParents = if (showAll) topLevel else topLevel.take(3)
        visibleParents.forEach { parent ->
            renderComment(parent, false)
            val replies = comments.filter { it.replyToId == parent.id }
            val shownReplies = if (parent.repliesExpanded) replies else replies.take(2)
            shownReplies.forEach { renderComment(it, true) }
            if (replies.size > 2) {
                root.addView(action(
                    if (parent.repliesExpanded) "Скрыть ответы" else "Показать следующие ответы (" + (replies.size - 2) + ")"
                ) {
                    parent.repliesExpanded = !parent.repliesExpanded
                    onRefresh()
                }.apply {
                    setPadding(dp(activity, 55), dp(activity, 3), 0, dp(activity, 5))
                    setTextColor(activity.getColor(R.color.navigation_active))
                })
            }
        }
        if (topLevel.size > 3) {
            root.addView(action(
                if (showAll) "Скрыть остальные комментарии" else "Показать следующие комментарии (" + (topLevel.size - 3) + ")"
            ) {
                onShowAllChanged(!showAll)
                onRefresh()
            }.apply {
                setTextColor(activity.getColor(R.color.navigation_active))
            })
        }

        composerRow.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        composerRow.addView(expandComposer)
        composerRow.addView(action("➤") {
            val body = input.text.toString().trim()
            if (body.isNotEmpty()) {
                val target = replyTarget
                comments.add(
                    PostComment(
                        author = currentUserName,
                        body = body,
                        isMine = true,
                        replyToAuthor = target?.author,
                        replyToId = target?.replyToId ?: target?.id
                    )
                )
                onCountChanged(1)
                onRefresh()
            }
        })
        root.addView(composerRow)
        return root
    }

    private fun dp(activity: Activity, value: Int) = (value * activity.resources.displayMetrics.density).toInt()
}
