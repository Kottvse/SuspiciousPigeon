package com.kottvse.suspiciouspigeon.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Небольшое локальное хранилище переписок. JSON лежит в SharedPreferences,
 * а голосовые и вложения — в filesDir/chats/<id>, поэтому история, реакции,
 * закрепления и отправленные голосовые доступны после перезапуска приложения.
 */
object ChatStore {
    private const val PREFERENCES = "pigeon_chat_store_v2"
    private const val KEY_STATE = "state_json"
    private const val SCHEMA = 2

    private val lock = Any()
    private lateinit var appContext: Context
    private var initialized = false
    private val chats = linkedMapOf<String, Chat>()
    private val messages = linkedMapOf<String, MutableList<ChatMessage>>()

    fun init(context: Context) {
        synchronized(lock) {
            if (initialized) return
            appContext = context.applicationContext
            initialized = true
            load()
        }
    }

    fun getChats(): List<Chat> = synchronized(lock) {
        chats.values.toList()
    }

    fun getChat(chatId: String): Chat? = synchronized(lock) { chats[chatId] }

    fun findPersonalChat(title: String): Chat? = synchronized(lock) {
        chats.values.firstOrNull { it.type == ChatType.PERSONAL && it.title.equals(title, ignoreCase = true) }
    }

    fun findOrCreateChat(title: String, type: String, avatar: String): Chat = synchronized(lock) {
        chats.values.firstOrNull { it.title.equals(title, ignoreCase = true) && it.type == type }
            ?: createChat(title, type, avatar)
    }

    fun createChat(title: String, type: String, avatar: String): Chat = synchronized(lock) {
        val chat = Chat(
            id = "chat_" + UUID.randomUUID().toString().take(10),
            title = title,
            type = type,
            avatar = avatar,
            lastMessage = "",
            lastMessageAt = System.currentTimeMillis()
        )
        chats[chat.id] = chat
        messages[chat.id] = mutableListOf()
        saveLocked()
        chat
    }

    /** Возвращает живой список сообщений: UI меняет те же объекты и затем вызывает persist(). */
    fun getMessages(chatId: String): MutableList<ChatMessage> = synchronized(lock) {
        messages.getOrPut(chatId) { mutableListOf() }
    }

    fun addMessage(chatId: String, message: ChatMessage) = synchronized(lock) {
        val list = messages.getOrPut(chatId) { mutableListOf() }
        list.add(message)
        val chat = chats[chatId]
        if (chat != null && chat.type != ChatType.CHANNEL) {
            chat.lastMessage = preview(chat, message)
            chat.lastMessageAt = message.timestamp
        }
        saveLocked()
    }

    fun markRead(chatId: String) = synchronized(lock) {
        val chat = chats[chatId] ?: return
        if (chat.unread != 0) {
            chat.unread = 0
            saveLocked()
        }
    }

    fun toggleMuted(chatId: String) = synchronized(lock) {
        val chat = chats[chatId] ?: return
        chat.muted = !chat.muted
        saveLocked()
    }

    fun togglePinned(chatId: String) = synchronized(lock) {
        val chat = chats[chatId] ?: return
        chat.pinned = !chat.pinned
        saveLocked()
    }

    fun toggleFavorite(chatId: String) = synchronized(lock) {
        val chat = chats[chatId] ?: return
        chat.favorite = !chat.favorite
        saveLocked()
    }

    fun toggleUnread(chatId: String) = synchronized(lock) {
        val chat = chats[chatId] ?: return
        chat.unread = if (chat.unread == 0) 1 else 0
        saveLocked()
    }

    fun deleteChat(chatId: String) = synchronized(lock) {
        chats.remove(chatId)
        messages.remove(chatId)
        deleteDir(attachmentDir(chatId))
        saveLocked()
    }

    fun clearHistory(chatId: String) = synchronized(lock) {
        messages[chatId]?.clear()
        deleteDir(attachmentDir(chatId))
        val chat = chats[chatId]
        if (chat != null) {
            chat.lastMessage = ""
            chat.lastMessageAt = 0L
        }
        saveLocked()
    }

    /** Пересчитывает строку предпросмотра после изменения или удаления сообщений. */
    fun syncChatPreview(chatId: String) = synchronized(lock) {
        val chat = chats[chatId] ?: return
        if (chat.type == ChatType.CHANNEL) return
        val last = messages[chatId]?.lastOrNull()
        if (last == null) {
            chat.lastMessage = ""
            chat.lastMessageAt = 0L
        } else {
            chat.lastMessage = preview(chat, last)
            chat.lastMessageAt = last.timestamp
        }
        saveLocked()
    }

    fun persist() = synchronized(lock) { saveLocked() }

    fun attachmentDir(chatId: String): File =
        File(appContext.filesDir, "chats/${chatId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}")

    fun newAttachmentFile(chatId: String, extension: String): File {
        val dir = attachmentDir(chatId).apply { mkdirs() }
        val safeExtension = extension.trim('.').lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,8}")) } ?: "bin"
        return File(dir, UUID.randomUUID().toString() + "." + safeExtension)
    }

    /** Копирует выбранный файл во внутреннюю папку чата, чтобы ссылка не потерялась. */
    fun importAttachment(chatId: String, uri: Uri): File? = runCatching {
        val name = displayName(uri) ?: uri.lastPathSegment ?: "file"
        val extension = name.substringAfterLast('.', "").ifBlank {
            when {
                appContext.contentResolver.getType(uri)?.startsWith("image/") == true -> "jpg"
                else -> "bin"
            }
        }
        val destination = newAttachmentFile(chatId, extension)
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            destination.outputStream().use { output -> input.copyTo(output) }
        } ?: return@runCatching null
        destination
    }.getOrNull()

    fun importAttachmentBytes(chatId: String, extension: String, bytes: ByteArray): File {
        val file = newAttachmentFile(chatId, extension)
        file.writeBytes(bytes)
        return file
    }

    fun displayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()

    fun fileSize(uri: Uri): Long = runCatching {
        appContext.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }
    }.getOrNull() ?: 0L

    fun preview(chat: Chat, message: ChatMessage): String {
        val content = when (message.mediaKind) {
            "sticker" -> "Стикер"
            "gif" -> message.fileName ?: "GIF"
            "image" -> "Фото"
            "file" -> message.fileName ?: "Файл"
            "voice" -> "Голосовое сообщение"
            "video_note" -> "Видеосообщение"
            else -> message.body
        }.replace('\n', ' ').trim()
        val prefix = when {
            message.isOutgoing -> "Вы: "
            chat.type == ChatType.GROUP -> message.sender.substringBefore(' ') + ": "
            else -> ""
        }
        return (prefix + content).take(140)
    }

    fun formatDuration(durationMs: Long?): String {
        val totalSeconds = ((durationMs ?: 0L) / 1000L).coerceAtLeast(0L)
        return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
    }

    private fun load() = synchronized(lock) {
        val raw = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getString(KEY_STATE, null)
        if (raw != null && restore(raw)) return
        val state = SeedData.build(System.currentTimeMillis())
        chats.clear()
        messages.clear()
        state.chats.forEach { chats[it.id] = it }
        state.messages.forEach { (chatId, list) -> messages[chatId] = list.toMutableList() }
        saveLocked()
    }

    private fun restore(raw: String): Boolean = runCatching {
        val root = JSONObject(raw)
        if (root.optInt("schema") != SCHEMA) return false
        val restoredChats = linkedMapOf<String, Chat>()
        val chatArray = root.getJSONArray("chats")
        for (index in 0 until chatArray.length()) {
            val chat = Chat.fromJson(chatArray.getJSONObject(index))
            restoredChats[chat.id] = chat
        }
        if (restoredChats.isEmpty()) return false
        val restoredMessages = linkedMapOf<String, MutableList<ChatMessage>>()
        val messageObject = root.optJSONObject("messages") ?: JSONObject()
        messageObject.keys().forEach { chatId ->
            val array = messageObject.optJSONArray(chatId) ?: JSONArray()
            val list = mutableListOf<ChatMessage>()
            for (index in 0 until array.length()) list.add(ChatMessage.fromJson(array.getJSONObject(index)))
            restoredMessages[chatId] = list
        }
        chats.clear()
        chats.putAll(restoredChats)
        messages.clear()
        messages.putAll(restoredMessages)
        true
    }.getOrDefault(false)

    private fun saveLocked() {
        val root = JSONObject().apply {
            put("schema", SCHEMA)
            put("chats", JSONArray().apply { chats.values.forEach { put(it.toJson()) } })
            put("messages", JSONObject().apply {
                messages.forEach { (chatId, list) ->
                    put(chatId, JSONArray().apply { list.forEach { put(it.toJson()) } })
                }
            })
        }
        appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putString(KEY_STATE, root.toString())
            .apply()
    }

    private fun deleteDir(dir: File) {
        runCatching { if (dir.exists()) dir.deleteRecursively() }
    }
}

data class SeedState(
    val chats: List<Chat>,
    val messages: Map<String, MutableList<ChatMessage>>
)
