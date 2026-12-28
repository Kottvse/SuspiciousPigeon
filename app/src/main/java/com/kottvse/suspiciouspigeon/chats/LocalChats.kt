package com.kottvse.suspiciouspigeon.chats

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** Хранит историю и черновики отдельно от списка чатов. */
internal class LocalChats(context: Context) {
    private val app = context.applicationContext
    private val preferences = app.getSharedPreferences("local_chats", Context.MODE_PRIVATE)
    private val root = File(app.filesDir, "local_chats")

    fun entries(): List<JSONObject> = preferences.all.values.mapNotNull { value ->
        (value as? String)?.let { JSONObject(it) }
    }

    fun entry(id: String): JSONObject? = preferences.getString(id, null)?.let(::JSONObject)

    fun updateEntry(id: String, edit: JSONObject.() -> Unit) {
        val record = (entry(id) ?: JSONObject().put("id", id)).apply(edit)
        preferences.edit().putString(id, record.toString()).apply()
    }

    fun load(id: String): JSONObject? = try {
        JSONObject(stateFile(id).readText(Charsets.UTF_8))
    } catch (_: FileNotFoundException) {
        null
    }

    @Throws(IOException::class)
    fun save(id: String, state: JSONObject) {
        val folder = directory(id)
        folder.mkdirs()
        val destination = stateFile(id).toPath()
        val temporary = File.createTempFile("history_", ".tmp", folder)
        try {
            temporary.outputStream().use { output ->
                output.write(state.toString().toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            try {
                Files.move(temporary.toPath(), destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), destination, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            temporary.delete()
        }
    }

    fun delete(id: String) {
        updateEntry(id) { put("removed", true) }
        directory(id).deleteRecursively()
        mediaDirectory(id).deleteRecursively()
    }

    fun copyAttachment(id: String, uri: Uri): Attachment {
        val resolver = app.contentResolver
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()?.take(240)?.takeIf(String::isNotBlank) ?: "Вложение"
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val attachmentDirectory = mediaDirectory(id)
        attachmentDirectory.mkdirs()
        val file = File.createTempFile("attachment_", ".data", attachmentDirectory)
        try {
            val input = resolver.openInputStream(uri) ?: throw IOException("File unavailable")
            val size = input.use { from ->
                file.outputStream().use { to ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var size = 0L
                    while (true) {
                        val count = from.read(buffer)
                        if (count < 0) break
                        size += count
                        if (size > MAX_ATTACHMENT_SIZE) throw AttachmentTooLarge()
                        to.write(buffer, 0, count)
                    }
                    size
                }
            }
            return Attachment(file.name, name, mime, size)
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    fun saveRecording(id: String, note: CapturedNote): Attachment {
        val size = note.file.length()
        if (size > MAX_ATTACHMENT_SIZE) throw AttachmentTooLarge()
        val folder = mediaDirectory(id)
        folder.mkdirs()
        val extension = if (note.video) ".mp4" else ".m4a"
        val file = File(folder, "attachment_${newId()}$extension")
        Files.move(note.file.toPath(), file.toPath())
        return Attachment(file.name, note.displayName, note.mime, size)
    }

    fun attachmentUri(id: String, key: String, name: String?): Uri? {
        val file = mediaFile(id, key) ?: return null
        if (!file.isFile) return null
        return FileProvider.getUriForFile(app, "${app.packageName}.chatfiles", file, name ?: "Вложение")
    }

    fun deleteAttachment(id: String, key: String) {
        mediaFile(id, key)?.delete()
    }

    fun match(id: String, query: String): Boolean {
        val state = runCatching { load(id) }.getOrNull() ?: return false
        val messages = state.optJSONArray("messages") ?: state.optJSONArray("posts")
        return messages.objects().any { row ->
            row.optString("body").contains(query, ignoreCase = true) ||
                row.optString("fileName").contains(query, ignoreCase = true)
        }
    }

    private fun mediaFile(id: String, key: String): File? =
        key.takeIf { it.startsWith("attachment_") && '/' !in it && '\\' !in it }
            ?.let { File(mediaDirectory(id), it) }

    private fun directory(id: String) = File(File(root, "history"), storageName(id))

    private fun mediaDirectory(id: String) = File(File(root, "media"), storageName(id))

    private fun storageName(id: String) = UUID.nameUUIDFromBytes(id.toByteArray(Charsets.UTF_8)).toString()

    private fun stateFile(id: String) = File(directory(id), "history.json")

    data class Attachment(val key: String, val name: String, val mime: String, val size: Long)
    class AttachmentTooLarge : IOException()

    companion object {
        const val MAX_ATTACHMENT_SIZE = 50L * 1024 * 1024
        const val SUPPORT_ID = "support"

        fun defaultId(type: String, title: String): String = "$type:${title.trim().lowercase()}"
        fun newId() = UUID.randomUUID().toString()
    }
}

class ChatFileProvider : FileProvider()

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

internal fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { optString(it) }

internal fun JSONObject.optionalString(key: String): String? =
    if (isNull(key)) null else optString(key)
