package com.kottvse.suspiciouspigeon.data

import org.json.JSONArray
import org.json.JSONObject

object ChatType {
    const val PERSONAL = "Личные"
    const val GROUP = "Беседа"
    const val CHANNEL = "Канал"
    const val SERVICE = "Сервис"
}

/**
 * Описание диалога в списке чатов. Последняя реплика и её время обновляются
 * хранилищем при каждом добавлении, изменении или удалении сообщения.
 */
data class Chat(
    val id: String,
    var title: String,
    var type: String,
    var avatar: String,
    var lastMessage: String = "",
    var lastMessageAt: Long = 0L,
    var unread: Int = 0,
    var favorite: Boolean = false,
    var pinned: Boolean = false,
    var muted: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("type", type)
        put("avatar", avatar)
        put("lastMessage", lastMessage)
        put("lastMessageAt", lastMessageAt)
        put("unread", unread)
        put("favorite", favorite)
        put("pinned", pinned)
        put("muted", muted)
    }

    companion object {
        fun fromJson(json: JSONObject) = Chat(
            id = json.getString("id"),
            title = json.optString("title"),
            type = json.optString("type", ChatType.PERSONAL),
            avatar = json.optString("avatar"),
            lastMessage = json.optString("lastMessage"),
            lastMessageAt = json.optLong("lastMessageAt"),
            unread = json.optInt("unread"),
            favorite = json.optBoolean("favorite"),
            pinned = json.optBoolean("pinned"),
            muted = json.optBoolean("muted")
        )
    }
}

/**
 * Сообщение хранится независимо от UI. Ответ ссылается на исходное сообщение
 * по id, поэтому история корректно переживает перезапуск приложения.
 */
data class ChatMessage(
    val id: String,
    val sender: String,
    var body: String,
    val isOutgoing: Boolean,
    val timestamp: Long,
    val avatar: String = sender.take(2),
    var replyToId: String? = null,
    val reactions: MutableMap<String, Int> = linkedMapOf(),
    var myReaction: String? = null,
    val mediaKind: String? = null,
    var mediaSource: String? = null,
    val stickerEmoji: String? = null,
    var fileName: String? = null,
    var fileSizeLabel: String = "Файл",
    var fileMimeType: String? = null,
    var durationMs: Long? = null,
    val waveform: MutableList<Int> = mutableListOf(),
    var isPinned: Boolean = false,
    var editedAt: Long? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("sender", sender)
        put("body", body)
        put("isOutgoing", isOutgoing)
        put("timestamp", timestamp)
        put("avatar", avatar)
        putNullable("replyToId", replyToId)
        put("reactions", JSONObject().apply {
            reactions.forEach { (emoji, count) -> put(emoji, count) }
        })
        putNullable("myReaction", myReaction)
        putNullable("mediaKind", mediaKind)
        putNullable("mediaSource", mediaSource)
        putNullable("stickerEmoji", stickerEmoji)
        putNullable("fileName", fileName)
        put("fileSizeLabel", fileSizeLabel)
        putNullable("fileMimeType", fileMimeType)
        if (durationMs != null) put("durationMs", durationMs)
        put("waveform", JSONArray().apply { waveform.forEach { put(it) } })
        put("isPinned", isPinned)
        if (editedAt != null) put("editedAt", editedAt)
    }

    companion object {
        fun fromJson(json: JSONObject): ChatMessage {
            val reactions = linkedMapOf<String, Int>()
            json.optJSONObject("reactions")?.let { source ->
                source.keys().forEach { emoji -> reactions[emoji] = source.optInt(emoji) }
            }
            val waveform = mutableListOf<Int>()
            json.optJSONArray("waveform")?.let { array ->
                for (index in 0 until array.length()) waveform.add(array.optInt(index))
            }
            return ChatMessage(
                id = json.getString("id"),
                sender = json.optString("sender"),
                body = json.optString("body"),
                isOutgoing = json.optBoolean("isOutgoing"),
                timestamp = json.optLong("timestamp"),
                avatar = json.optString("avatar"),
                replyToId = json.nullableString("replyToId"),
                reactions = reactions,
                myReaction = json.nullableString("myReaction"),
                mediaKind = json.nullableString("mediaKind"),
                mediaSource = json.nullableString("mediaSource"),
                stickerEmoji = json.nullableString("stickerEmoji"),
                fileName = json.nullableString("fileName"),
                fileSizeLabel = json.optString("fileSizeLabel", "Файл"),
                fileMimeType = json.nullableString("fileMimeType"),
                durationMs = if (json.has("durationMs") && !json.isNull("durationMs")) json.optLong("durationMs") else null,
                waveform = waveform,
                isPinned = json.optBoolean("isPinned"),
                editedAt = if (json.has("editedAt") && !json.isNull("editedAt")) json.optLong("editedAt") else null
            )
        }
    }
}

private fun JSONObject.putNullable(key: String, value: String?) {
    if (value == null) put(key, JSONObject.NULL) else put(key, value)
}

private fun JSONObject.nullableString(key: String): String? =
    if (has(key) && !isNull(key)) getString(key) else null
