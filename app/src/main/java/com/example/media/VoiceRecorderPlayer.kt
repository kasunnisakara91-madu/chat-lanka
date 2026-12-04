package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayOutputStream
import java.io.File

class VoiceRecorderPlayer(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var recordStartMs: Long = 0L

    private var player: MediaPlayer? = null
    private val _playingUrl = MutableStateFlow<String?>(null)
    val playingUrl: StateFlow<String?> = _playingUrl

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying

    private val _progressFraction = MutableStateFlow(0f)
    val progressFraction: StateFlow<Float> = _progressFraction

    fun startRecording(): File {
        stopRecording(discard = true)
        val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        rec.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(64000)
            setAudioSamplingRate(44100)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = rec
        outputFile = file
        recordStartMs = System.currentTimeMillis()
        return file
    }

    fun stopRecording(discard: Boolean = false): Pair<File?, Long> {
        val durationMs = (System.currentTimeMillis() - recordStartMs).coerceAtLeast(0L)
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        val file = outputFile
        outputFile = null
        if (discard && file != null && file.exists()) {
            file.delete()
            return null to 0L
        }
        return file to durationMs
    }

    fun togglePlay(url: String) {
        if (_playingUrl.value == url && player != null) {
            if (_isPlaying.value) {
                player?.pause()
                _isPlaying.value = false
            } else {
                player?.start()
                _isPlaying.value = true
            }
            return
        }

        stopPlayback()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(url)
                setOnPreparedListener {
                    it.start()
                    _playingUrl.value = url
                    _isPlaying.value = true
                }
                setOnCompletionListener {
                    _isPlaying.value = false
                    _progressFraction.value = 0f
                    _playingUrl.value = null
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    true
                }
                prepareAsync()
            }
            player = mp
        } catch (_: Exception) {
            stopPlayback()
        }
    }

    fun refreshPlaybackProgress() {
        val mp = player ?: return
        if (_isPlaying.value && mp.duration > 0) {
            _progressFraction.value = (mp.currentPosition.toFloat() / mp.duration.toFloat()).coerceIn(0f, 1f)
        }
    }

    fun stopPlayback() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        _playingUrl.value = null
        _isPlaying.value = false
        _progressFraction.value = 0f
    }

    companion object {
        /**
         * Compresses selected images on-device before upload to optimize bandwidth and memory on budget devices.
         */
        fun compressImageUri(context: Context, uri: Uri, maxDim: Int = 1280, quality: Int = 82): ByteArray? {
            return try {
                val input = context.contentResolver.openInputStream(uri) ?: return null
                val original = input.use { BitmapFactory.decodeStream(it) } ?: return null
                val scale = minOf(
                    1f,
                    maxDim.toFloat() / maxOf(original.width, original.height).toFloat()
                )
                val targetW = (original.width * scale).toInt().coerceAtLeast(1)
                val targetH = (original.height * scale).toInt().coerceAtLeast(1)
                val resized = if (scale < 1f) Bitmap.createScaledBitmap(original, targetW, targetH, true) else original
                val out = ByteArrayOutputStream()
                resized.compress(Bitmap.CompressFormat.JPEG, quality, out)
                if (resized !== original) resized.recycle()
                original.recycle()
                out.toByteArray()
            } catch (_: Exception) {
                null
            }
        }
    }
}
