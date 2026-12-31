package com.kottvse.suspiciouspigeon.wall

import android.content.Context
import com.kottvse.suspiciouspigeon.chats.LocalChats
import com.kottvse.suspiciouspigeon.chats.objects
import com.kottvse.suspiciouspigeon.chats.strings
import org.json.JSONArray
import org.json.JSONObject

internal enum class ThreadStyle(val label: String) {
    TITLE("Заголовок"), TEXT("Текст"), QUOTE("Цитата"), CALLOUT("Выноска"),
    CODE("Код"), SMALL("Мелкий шрифт"), BULLETS("Маркированный список"),
    NUMBERS("Нумерованный список"), CHECKLIST("Чек-лист"),
    FOLD("Сворачиваемый блок"), INDENT("Отступ вправо")
}

internal enum class ThreadMedia(val label: String) {
    FILE("Файл"), VOICE("Голосовое"), VIDEO("Видеокружок")
}

internal sealed interface ThreadBlock {
    data class Text(val style: ThreadStyle, val text: String = "", val title: String = "",
                    val checked: Set<Int> = emptySet()) : ThreadBlock {
        fun items() = text.lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
    }
    data class Sticker(val path: String) : ThreadBlock
    data class Poll(
        val question: String = "",
        val options: List<String> = listOf("", ""),
        val description: String = "",
        val multiple: Boolean = false,
        val changeable: Boolean = true,
        val shuffle: Boolean = false,
        val correct: Int = -1,
        val closesAt: Long = 0,
        val votes: Set<Int> = emptySet()
    ) : ThreadBlock
    data class Media(val kind: ThreadMedia, val key: String, val name: String, val mime: String,
                     val durationMs: Long = 0) : ThreadBlock
}

internal data class WallThread(
    val id: String,
    val publishedAt: Long,
    val blocks: List<ThreadBlock>,
    val edited: Boolean = false
) {
    val mediaKeys get() = blocks.filterIsInstance<ThreadBlock.Media>().mapTo(mutableSetOf()) { it.key }

    fun plainText() = blocks.joinToString("\n\n") { block ->
        when (block) {
            is ThreadBlock.Text -> listOf(block.title, block.text).filter(String::isNotBlank).joinToString("\n")
            is ArticleTable -> block.rows.joinToString("\n") { row -> row.joinToString(" | ") { it.text } }
            is ThreadBlock.Sticker -> "Стикер"
            is ThreadBlock.Poll -> (listOf(block.question, block.description).filter(String::isNotBlank) + block.options).joinToString("\n")
            is ThreadBlock.Media -> block.name
        }
    }
}

internal class WallThreadStore(context: Context) {
    private val preferences = context.getSharedPreferences("wall_threads", Context.MODE_PRIVATE)
    val attachments = LocalChats(context)

    fun all(): List<WallThread> = preferences.all.mapNotNull { (id, value) ->
        runCatching {
            decode(JSONObject(value as String), id)
        }.getOrNull()
    }

    fun save(thread: WallThread): Boolean = entry(thread).commit()

    fun saveInteraction(thread: WallThread) = entry(thread).apply()

    fun remove(thread: WallThread): Boolean {
        if (!preferences.edit().remove(thread.id).commit()) return false
        deleteAttachments(thread.id, thread.mediaKeys)
        return true
    }

    fun deleteAttachments(id: String, keys: Set<String>) {
        keys.forEach { attachments.deleteAttachment(id, it) }
    }

    private fun entry(thread: WallThread) = preferences.edit().putString(thread.id, encode(thread).toString())

    fun encode(thread: WallThread): JSONObject = JSONObject()
        .put("id", thread.id)
        .put("publishedAt", thread.publishedAt)
        .put("edited", thread.edited)
        .put("blocks", JSONArray(thread.blocks.map(::writeBlock)))

    fun decode(json: JSONObject, id: String = json.getString("id")) = WallThread(
        id, json.getLong("publishedAt"), json.getJSONArray("blocks").objects().map(::readBlock),
        json.optBoolean("edited")
    )

    private fun writeBlock(block: ThreadBlock): JSONObject = JSONObject().apply {
        when (block) {
            is ThreadBlock.Text -> put("type", "text").put("style", block.style.name)
                .put("text", block.text).put("title", block.title).put("checked", JSONArray(block.checked.toList()))
            is ArticleTable -> {
                put("type", "table").put("borders", block.borders)
                    .put("striped", block.striped).put("compact", block.compact)
                put("rows", JSONArray(block.rows.map { row -> JSONArray(row.map { it.text }) }))
                put("styles", JSONArray(block.rows.map { row ->
                    JSONArray(row.map { cell ->
                        JSONObject().put("heading", cell.heading).put("alignment", cell.alignment.name)
                    })
                }))
            }
            is ThreadBlock.Sticker -> put("type", "sticker").put("path", block.path)
            is ThreadBlock.Poll -> put("type", "poll").put("question", block.question)
                .put("options", JSONArray(block.options)).put("description", block.description)
                .put("multiple", block.multiple).put("changeable", block.changeable)
                .put("shuffle", block.shuffle).put("correct", block.correct)
                .put("closesAt", block.closesAt).put("votes", JSONArray(block.votes.toList()))
            is ThreadBlock.Media -> put("type", "media").put("kind", block.kind.name)
                .put("key", block.key).put("name", block.name).put("mime", block.mime).put("duration", block.durationMs)
        }
    }

    private fun readBlock(json: JSONObject): ThreadBlock = when (json.getString("type")) {
        "text" -> {
            val checked = json.optJSONArray("checked")
            ThreadBlock.Text(ThreadStyle.valueOf(json.getString("style")), json.getString("text"),
                json.optString("title"), (0 until (checked?.length() ?: 0))
                    .mapNotNull { checked?.optInt(it, -1)?.takeIf { index -> index >= 0 } }.toSet())
        }
        "table" -> json.getJSONArray("rows").let { rows ->
            val styles = json.optJSONArray("styles")
            val cells = (0 until rows.length()).map { r ->
                rows.getJSONArray(r).strings().mapIndexed { c, text ->
                    val style = styles?.optJSONArray(r)?.optJSONObject(c)
                    val alignment = CellAlignment.entries.firstOrNull { it.name == style?.optString("alignment") }
                    ArticleCell(text, style?.optBoolean("heading", r == 0) ?: (r == 0), alignment ?: CellAlignment.START)
                }
            }
            ArticleTable(cells, json.optBoolean("borders", true), json.optBoolean("striped"), json.optBoolean("compact"))
        }
        "sticker" -> ThreadBlock.Sticker(json.getString("path"))
        "poll" -> {
            val options = json.getJSONArray("options").strings()
            val votes = json.optJSONArray("votes") ?: JSONArray().put(json.optInt("vote", -1))
            ThreadBlock.Poll(
                json.getString("question"), options, json.optString("description"),
                json.optBoolean("multiple"), json.optBoolean("changeable", true),
                json.optBoolean("shuffle"), json.optInt("correct", -1), json.optLong("closesAt"),
                (0 until votes.length()).map { votes.optInt(it, -1) }.filter { it in options.indices }.toSet()
            )
        }
        "media" -> ThreadBlock.Media(ThreadMedia.valueOf(json.getString("kind")), json.getString("key"),
            json.getString("name"), json.getString("mime"), json.optLong("duration"))
        else -> error("Unknown thread block")
    }
}
