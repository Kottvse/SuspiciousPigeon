package com.kottvse.suspiciouspigeon.chats

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView

/** Один проигрыватель на экран. Видео выводится в TextureView, чтобы работала круглая обрезка. */
internal class ChatNotePlayer(private val context: Context, private val onError: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var current: Controls? = null
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var prepared = false
    private var playRequested = false
    private val tick = object : Runnable {
        override fun run() {
            val control = current ?: return
            val media = player ?: return
            if (prepared && media.isPlaying) {
                control.draw(media.currentPosition / 1000f, true)
                handler.postDelayed(this, 70L)
            }
        }
    }

    inner class Controls(
        val uri: Uri,
        val texture: TextureView?,
        private val render: (Float, Boolean) -> Unit
    ) {
        fun draw(seconds: Float, playing: Boolean) {
            render(seconds, playing)
            if (current === this) onPlayback?.invoke(seconds, playing)
        }
        var offsetMs = 0
        var completed: (() -> Unit)? = null

        init {
            draw(0f, false)
            texture?.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                    if (current === this@Controls) attachSurface(texture)
                }

                override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
                    if (current === this@Controls) player?.let(::updateVideoCrop)
                }

                override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                    if (current === this@Controls) stop()
                    return true
                }

                override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
            }
        }

        fun toggle() {
            if (current !== this) {
                val seekTo = offsetMs
                stop()
                offsetMs = seekTo
                open(this)
                return
            }
            val media = player ?: return
            playRequested = !playRequested
            if (playRequested) {
                startIfReady()
            } else {
                if (prepared && media.isPlaying) media.pause()
                handler.removeCallbacks(tick)
                val position = if (prepared) media.currentPosition else offsetMs
                draw(position / 1000f, false)
            }
        }

        fun seek(seconds: Float) {
            offsetMs = (seconds * 1000).toInt().coerceAtLeast(0)
            if (current === this && prepared) player?.seekTo(offsetMs)
            draw(offsetMs / 1000f, current === this && playRequested)
        }
    }

    private fun open(control: Controls) {
        try {
            val media = MediaPlayer()
            player = media
            current = control
            playRequested = true
            control.draw(control.offsetMs / 1000f, true)
            media.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build())
            media.setDataSource(context, control.uri)
            control.texture?.surfaceTexture?.let(::attachSurface)
            media.setOnPreparedListener {
                if (player !== it) return@setOnPreparedListener
                prepared = true
                if (control.offsetMs > 0) it.seekTo(control.offsetMs)
                updateVideoCrop(it)
                startIfReady()
            }
            media.setOnVideoSizeChangedListener { source, _, _ ->
                if (player === source) updateVideoCrop(source)
            }
            media.setOnCompletionListener { if (player === it) { stop(); control.completed?.invoke() } }
            media.setOnErrorListener { source, _, _ ->
                if (player === source) {
                    stop()
                    onError()
                }
                true
            }
            media.prepareAsync()
        } catch (_: Exception) {
            stop()
            onError()
        }
    }

    private fun attachSurface(texture: SurfaceTexture) {
        val media = player ?: return
        val newSurface = Surface(texture)
        media.setSurface(newSurface)
        surface?.release()
        surface = newSurface
        startIfReady()
    }

    private fun startIfReady() {
        val control = current ?: return
        if (!prepared || !playRequested || (control.texture != null && surface == null)) return
        val media = player ?: return
        if (!media.isPlaying) {
            media.start()
            media.playbackParams = media.playbackParams.setSpeed(speed)
        }
        handler.removeCallbacks(tick)
        tick.run()
    }

    private fun updateVideoCrop(media: MediaPlayer) {
        val texture = current?.texture ?: return
        if (media.videoWidth == 0 || media.videoHeight == 0 || texture.width == 0 || texture.height == 0) return
        val videoRatio = media.videoWidth.toFloat() / media.videoHeight
        val viewRatio = texture.width.toFloat() / texture.height
        texture.setTransform(Matrix().apply {
            setScale((videoRatio / viewRatio).coerceAtLeast(1f), (viewRatio / videoRatio).coerceAtLeast(1f),
                texture.width / 2f, texture.height / 2f)
        })
    }

    var speed = 1f
        private set
    fun cycleSpeed() {
        speed = when (speed) { 1f -> 1.5f; 1.5f -> 2f; else -> 1f }
        player?.takeIf { prepared && it.isPlaying }?.let { it.playbackParams = it.playbackParams.setSpeed(speed) }
    }
    var onPlayback: ((Float, Boolean) -> Unit)? = null
    fun toggleActive() = current?.toggle()
    fun stop() {
        val control = current
        current = null
        handler.removeCallbacks(tick)
        player?.release()
        player = null
        surface?.release()
        surface = null
        prepared = false
        playRequested = false
        control?.offsetMs = 0
        control?.draw(0f, false)
        onPlayback?.invoke(-1f, false)
    }
}
