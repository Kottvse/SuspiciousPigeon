package com.kottvse.suspiciouspigeon.wall

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.kottvse.suspiciouspigeon.chats.CapturedNote
import com.kottvse.suspiciouspigeon.chats.LocalChats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class WallThreadDraft(application: Application) : AndroidViewModel(application) {
    val store = WallThreadStore(application)
    val changed = MutableLiveData<Unit>()
    var original: WallThread? = null
        private set
    var id: String? = null
        private set
    val blocks = mutableListOf<ThreadBlock>()
    var busy = false
        private set
    var message: String? = null
    var pollDraft: ThreadBlock.Poll? = null
    var pollIndex = -1
    var cursorIndex = 0
    var cursorOffset = 0
    var published: WallThread? = null

    private var historyId: String? = null
    val mediaOwner get() = historyId ?: requireNotNull(id)
    var initialText = ""
        private set

    fun open(thread: WallThread?, destination: String?, text: String) {
        if (id != null) return
        original = thread
        historyId = destination
        initialText = text
        id = thread?.id ?: "wall:${LocalChats.newId()}"
        blocks.addAll(thread?.blocks.orEmpty())
        if (thread == null && text.isNotBlank()) blocks.add(ThreadBlock.Text(ThreadStyle.TEXT, text))
        ensureWritingSpace()
    }

    fun ensureWritingSpace() {
        if (blocks.firstOrNull() !is ThreadBlock.Text || (blocks.first() as ThreadBlock.Text).style != ThreadStyle.TITLE) {
            blocks.add(0, ThreadBlock.Text(ThreadStyle.TITLE))
        }
        if (blocks.size == 1 || blocks.last() !is ThreadBlock.Text) blocks.add(ThreadBlock.Text(ThreadStyle.TEXT))
    }

    private fun draftMedia() = blocks.filterIsInstance<ThreadBlock.Media>().mapTo(mutableSetOf()) { it.key }

    fun discardMedia(block: ThreadBlock.Media) {
        if (id == null) return
        if (block.key !in original?.mediaKeys.orEmpty()) {
            store.deleteAttachments(mediaOwner, setOf(block.key))
        }
    }

    fun discard() {
        if (id == null) return
        store.deleteAttachments(mediaOwner, draftMedia() - original?.mediaKeys.orEmpty())
        reset()
    }

    fun importFiles(uris: List<Uri>) {
        val selected = uris.take((MAX_ATTACHMENTS - attachmentCount).coerceAtLeast(0))
        if (selected.isEmpty()) return
        runMediaOperation {
            val loaded = selected.mapNotNull { uri ->
                runCatching { store.attachments.copyAttachment(it, uri) }.getOrNull()?.let { file ->
                    ThreadBlock.Media(ThreadMedia.FILE, file.key, file.name, file.mime)
                }
            }
            loaded to when {
                loaded.size != selected.size -> "Часть файлов не удалось добавить. Лимит одного файла — 50 МБ."
                selected.size != uris.size -> "Достигнут лимит вложений"
                else -> null
            }
        }
    }

    fun attachNote(note: CapturedNote) {
        if (id == null || busy || attachmentCount >= MAX_ATTACHMENTS) {
            note.file.delete()
            return
        }
        runMediaOperation { threadId ->
            val file = try {
                runCatching { store.attachments.saveRecording(threadId, note) }.getOrNull()
            } finally {
                note.file.delete()
            }
            if (file == null) emptyList<ThreadBlock.Media>() to "Не удалось прикрепить запись"
            else listOf(ThreadBlock.Media(
                if (note.video) ThreadMedia.VIDEO else ThreadMedia.VOICE,
                file.key, file.name, file.mime, note.durationMs
            )) to null
        }
    }

    private fun runMediaOperation(
        load: (String) -> Pair<List<ThreadBlock.Media>, String?>
    ) {
        val threadId = id ?: return
        if (busy) return
        val owner = mediaOwner
        busy = true
        changed.value = Unit
        viewModelScope.launch {
            withContext(NonCancellable) {
                val (media, feedback) = withContext(Dispatchers.IO) { load(owner) }
                if (threadId == id) {
                    blocks.addAll(media)
                    ensureWritingSpace()
                    message = feedback
                    busy = false
                    changed.value = Unit
                } else {
                    withContext(Dispatchers.IO) {
                        store.deleteAttachments(owner, media.mapTo(mutableSetOf()) { it.key })
                    }
                }
            }
        }
    }

    fun publishToHistory(content: List<ThreadBlock>, save: (WallThread) -> Boolean): Boolean {
        val threadId = id ?: return false
        if (busy || historyId == null) return false
        val article = WallThread(threadId, original?.publishedAt ?: System.currentTimeMillis(),
            content, edited = original != null)
        if (!save(article)) return false
        store.deleteAttachments(mediaOwner, original?.mediaKeys.orEmpty() - article.mediaKeys)
        reset()
        return true
    }

    fun publish(content: List<ThreadBlock>) {
        val threadId = id ?: return
        if (busy) return
        val thread = WallThread(threadId, original?.publishedAt ?: System.currentTimeMillis(),
            content, edited = original != null)
        val existingKeys = original?.mediaKeys.orEmpty()
        val stagedKeys = draftMedia() - existingKeys
        val unused = (stagedKeys + existingKeys) - thread.mediaKeys
        pendingPublication = true
        busy = true
        changed.value = Unit
        viewModelScope.launch {
            withContext(NonCancellable) {
                val saved = withContext(Dispatchers.IO) {
                    runCatching { store.save(thread) }.getOrDefault(false).also { success ->
                        if (success) store.deleteAttachments(thread.id, unused)
                    }
                }
                busy = false
                pendingPublication = false
                if (saved) {
                    reset()
                    published = thread
                } else if (id == null) {
                    withContext(Dispatchers.IO) {
                        store.deleteAttachments(thread.id, stagedKeys)
                    }
                } else {
                    message = "Не удалось сохранить тред. Попробуйте ещё раз."
                }
                changed.value = Unit
            }
        }
    }

    private fun reset() {
        id = null
        blocks.clear()
        cursorIndex = 0
        cursorOffset = 0
        pollDraft = null
        pollIndex = -1
        original = null
        historyId = null
        initialText = ""
    }

    override fun onCleared() {
        if (busy) {
            // A publishing coroutine owns the staged files until the write either succeeds or fails.
            if (pendingPublication) reset() else discard()
        } else {
            discard()
        }
        super.onCleared()
    }

    private var pendingPublication = false

    val attachmentCount get() = blocks.count { it is ThreadBlock.Media || it is ThreadBlock.Sticker }

    companion object {
        const val MAX_ATTACHMENTS = 40
    }
}
