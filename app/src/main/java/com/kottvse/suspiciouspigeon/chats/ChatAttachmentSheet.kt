package com.kottvse.suspiciouspigeon.chats

import android.app.Activity
import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import com.kottvse.suspiciouspigeon.R
import com.kottvse.suspiciouspigeon.ui.StyledActionSheet
import com.kottvse.suspiciouspigeon.wall.ArticleStart

internal fun Activity.showChatAttachmentSheet(
    picker: ActivityResultLauncher<Array<String>>,
    mediaSubtitle: String,
    recent: List<StyledActionSheet.Action> = emptyList(),
    openArticle: (ArticleStart) -> Unit
) {
    fun pick(types: Array<String>) {
        try {
            picker.launch(types)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "На устройстве нет приложения для выбора файла", Toast.LENGTH_SHORT).show()
        }
    }

    val files = listOf(
        StyledActionSheet.Action("Фото и видео", mediaSubtitle, R.drawable.ic_action_camera) {
            pick(arrayOf("image/*", "video/*"))
        },
        StyledActionSheet.Action("Файлы", "Документы и другие вложения · до 50 МБ на файл", R.drawable.ic_action_attach) {
            pick(arrayOf("*/*"))
        }
    )
    val writing = ArticleStart.entries.map { entry ->
        StyledActionSheet.Action(entry.label, entry.description, entry.icon) { openArticle(entry) }
    }
    StyledActionSheet.show(this, "Прикрепить", files + writing + recent)
}
