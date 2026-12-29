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
        val edited = uri.scheme == "file" && File(requireNotNull(uri.path)).parentFile == File(app.cacheDir,"edited")
        val mime = if (edited) "image/jpeg" else resolver.getType(uri) ?: "application/octet-stream"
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
            return Attachment(file.name, if (edited) "Фото.jpg" else name, mime, size)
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

    fun exportChat(id: String, uri: Uri) {
        val state = requireNotNull(load(id))
        val data = state.toString().toByteArray()
        require(data.size <= 8 * 1024 * 1024)
        val files = state.getJSONArray("messages").objects().mapNotNull { it.optionalString("attachment") }
            .distinct().map { requireNotNull(mediaFile(id,it)) }
        require(files.sumOf { it.length() } <= 256L * 1024 * 1024 && files.size <= 2000)
        java.util.zip.ZipOutputStream(requireNotNull(app.contentResolver.openOutputStream(uri,"wt")).buffered()).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry("history.json"))
            zip.write(data)
            zip.closeEntry()
            files.forEach { file ->
                zip.putNextEntry(java.util.zip.ZipEntry(file.name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    fun importChat(uri: Uri): String {
        val id = newId()
        try {
            java.util.zip.ZipInputStream(requireNotNull(app.contentResolver.openInputStream(uri)).buffered()).use { zip ->
                require(zip.nextEntry?.name == "history.json")
                val buffer = ByteArray(16384)
                fun copy(out: java.io.OutputStream, limit: Long): Long {
                    var total = 0L
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        total += n
                        require(total <= limit)
                        out.write(buffer,0,n)
                    }
                    return total
                }
                val bytes = java.io.ByteArrayOutputStream()
                copy(bytes, 8388608)
                val state = JSONObject(bytes.toString("UTF-8"))
                val rows = state.getJSONArray("messages").objects()
                require(rows.size <= 10000 && rows.size == state.getJSONArray("messages").length())
                val ids = mutableSetOf<String>()
                rows.forEach {
                    require(ids.add(it.getString("id")))
                    require((it.optJSONArray("options")?.length() ?: 0) <= 10)
                    if (it.has("duration")) require(it.getDouble("duration") in 0.001..86400.0)
                }
                val pending = rows.mapNotNull { it.optionalString("attachment") }.toMutableSet()
                require(pending.size <= 2000)
                mediaDirectory(id).mkdirs()
                var left = 256L * 1024 * 1024
                while (true) {
                    val entry = zip.nextEntry ?: break
                    require(pending.remove(entry.name))
                    val target = requireNotNull(mediaFile(id,entry.name))
                    target.outputStream().use { left -= copy(it, minOf(MAX_ATTACHMENT_SIZE,left)) }
                }
                require(pending.isEmpty())
                save(id,state)
                updateEntry(id) {
                    put("title","Восстановлено · " + android.text.format.DateFormat.format("dd.MM HH:mm",System.currentTimeMillis()))
                    put("type","Личные")
                    put("avatar","↺")
                    put("lastActivity",System.currentTimeMillis())
                }
            }
            return id
        } catch (e: Exception) {
            directory(id).deleteRecursively()
            mediaDirectory(id).deleteRecursively()
            preferences.edit().remove(id).apply()
            throw e
        }
    }

    fun match(id: String, query: String): Boolean {
        val state = runCatching { load(id) }.getOrNull() ?: return false
        val messages = state.optJSONArray("messages") ?: state.optJSONArray("posts")
        return messages.objects().any { row ->
            row.optInt("deletedIndex",-1) < 0 && (row.optString("body").contains(query, ignoreCase = true) ||
                row.optString("fileName").contains(query, ignoreCase = true))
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
