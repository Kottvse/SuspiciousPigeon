package com.kottvse.suspiciouspigeon.chats

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.io.File

internal fun Context.missingNotePermissions(video: Boolean): Array<String> {
    val permissions = if (video) listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        else listOf(Manifest.permission.RECORD_AUDIO)
    return permissions.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        .toTypedArray()
}

internal data class CapturedNote(val file: File, val video: Boolean, val durationMs: Long) {
    val mime: String get() = if (video) "video/mp4" else "audio/mp4"
    val displayName: String get() = if (video) "Видеокружок.mp4" else "Голосовое.m4a"
}

/** Работает на главном потоке. Файл остаётся в кэше до предпросмотра или отправки. */
internal class ChatNoteCapture(private val activity: AppCompatActivity) {
    private val executor = ContextCompat.getMainExecutor(activity)
    private var active: Session? = null

    private class Session(
        val file: File,
        val video: Boolean,
        val onStart: () -> Unit,
        val onFinish: (CapturedNote?) -> Unit,
        var startedAt: Long? = null,
        var stopping: Boolean = false,
        var audio: MediaRecorder? = null,
        var provider: ProcessCameraProvider? = null,
        var preview: Preview? = null,
        var videoCapture: VideoCapture<Recorder>? = null,
        var recording: Recording? = null
    )

    val elapsedMs: Long get() = active?.startedAt?.let { SystemClock.elapsedRealtime() - it } ?: 0L
    val isStarted: Boolean get() = active?.startedAt != null

    fun amplitude(): Float {
        val audio = active?.takeIf { it.startedAt != null }?.audio ?: return 0f
        return runCatching { audio.maxAmplitude / 32767f }.getOrDefault(0f).coerceIn(0f, 1f)
    }

    fun start(video: Boolean, preferFront: Boolean, preview: PreviewView?,
              onStart: () -> Unit, onFinish: (CapturedNote?) -> Unit) {
        if (active != null || activity.missingNotePermissions(video).isNotEmpty()) {
            onFinish(null)
            return
        }
        val file = try {
            val folder = File(activity.cacheDir, "chat_recordings")
            folder.mkdirs()
            File.createTempFile("note_", if (video) ".mp4" else ".m4a", folder)
        } catch (error: Exception) {
            Log.w(TAG, "Cannot create recording file", error)
            onFinish(null)
            return
        }
        val session = Session(file, video, onStart, onFinish)
        active = session
        if (video && preview != null) startVideo(session, preferFront, preview)
        else if (!video) startAudio(session)
        else complete(session, null)
    }

    @Suppress("DEPRECATION")
    private fun startAudio(session: Session) {
        try {
            val audio = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(activity)
                else MediaRecorder()
            session.audio = audio
            audio.setOnErrorListener { _, _, _ -> complete(session, null) }
            audio.setAudioSource(MediaRecorder.AudioSource.MIC)
            audio.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            audio.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            audio.setAudioChannels(1)
            audio.setAudioEncodingBitRate(64_000)
            audio.setOutputFile(session.file.absolutePath)
            audio.prepare()
            audio.start()
            markStarted(session)
        } catch (error: Exception) {
            Log.w(TAG, "Cannot start microphone recording", error)
            complete(session, null)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startVideo(session: Session, preferFront: Boolean, view: PreviewView) {
        val future = ProcessCameraProvider.getInstance(activity)
        future.addListener({
            if (active !== session) return@addListener
            try {
                val provider = future.get()
                val front = CameraSelector.DEFAULT_FRONT_CAMERA
                val rear = CameraSelector.DEFAULT_BACK_CAMERA
                val preferred = if (preferFront) front else rear
                val alternate = if (preferFront) rear else front
                val selected = if (provider.hasCamera(preferred)) preferred else alternate
                val preview = Preview.Builder().build()
                val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.SD)).build()
                val capture = VideoCapture.Builder(recorder)
                    .setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY)
                    .build()
                session.provider = provider
                session.preview = preview
                session.videoCapture = capture
                preview.setSurfaceProvider(view.surfaceProvider)
                provider.bindToLifecycle(activity, selected, preview, capture)
                val options = FileOutputOptions.Builder(session.file)
                    .setFileSizeLimit(LocalChats.MAX_ATTACHMENT_SIZE)
                    .setDurationLimitMillis(60_000L)
                    .build()
                session.recording = recorder.prepareRecording(activity, options)
                    .withAudioEnabled()
                    .start(executor) { event -> handleVideoEvent(session, event) }
            } catch (error: Exception) {
                Log.w(TAG, "Cannot start camera recording", error)
                complete(session, null)
            }
        }, executor)
    }

    private fun handleVideoEvent(session: Session, event: VideoRecordEvent) {
        if (active !== session) {
            if (event is VideoRecordEvent.Finalize) session.file.delete()
            return
        }
        when (event) {
            is VideoRecordEvent.Start -> markStarted(session)
            is VideoRecordEvent.Finalize -> {
                val duration = event.recordingStats.recordedDurationNanos / 1_000_000L
                val usable = !event.hasError() ||
                    event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED ||
                    event.error == VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED
                if (!usable) Log.w(TAG, "Camera recording ended with error ${event.error}", event.cause)
                complete(session, if (usable) duration else null)
            }
        }
    }

    private fun markStarted(session: Session) {
        if (active !== session || session.stopping) return
        session.startedAt = SystemClock.elapsedRealtime()
        session.onStart()
    }

    fun finish() {
        val session = active ?: return
        if (session.stopping) return
        session.stopping = true
        val duration = elapsedMs
        val audio = session.audio
        when {
            audio != null -> {
                val stopped = runCatching { audio.stop() }.isSuccess
                complete(session, if (stopped) duration else null)
            }
            session.recording != null -> session.recording?.stop()
            else -> complete(session, null)
        }
    }

    fun cancel() {
        val session = active ?: return
        active = null
        release(session)
        session.file.delete()
    }

    private fun complete(session: Session, durationMs: Long?) {
        if (active !== session) return
        active = null
        release(session)
        val note = if (durationMs != null && durationMs >= 600 && session.file.length() > 0) {
            CapturedNote(session.file, session.video, durationMs)
        } else null
        if (note == null) session.file.delete()
        session.onFinish(note)
    }

    private fun release(session: Session) {
        session.audio?.release()
        session.recording?.close()
        val useCases = listOfNotNull(session.preview, session.videoCapture)
        if (useCases.isNotEmpty()) session.provider?.unbind(*useCases.toTypedArray())
    }

    private companion object {
        const val TAG = "ChatNoteCapture"
    }
}
