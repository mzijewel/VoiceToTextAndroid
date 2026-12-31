package dev.jewel.voicetotext.asr

import android.Manifest
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.annotation.RequiresPermission
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Records the microphone as mono 16 kHz samples from -1 to 1. */
class Recorder {
    @Volatile
    private var stopped = false

    /** Makes [record] return after the chunk it is reading. */
    fun stop() {
        stopped = true
    }

    /** Sends chunks of 0.1 s until [stop]. */
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    suspend fun record(out: SendChannel<FloatArray>) = withContext(Dispatchers.IO) {
        val minBytes = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
        if (minBytes <= 0) throw IOException("This device cannot record at 16 kHz")
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, CHANNEL, ENCODING, maxOf(minBytes, SAMPLE_RATE * 2),
        )
        try {
            if (record.state != AudioRecord.STATE_INITIALIZED) throw IOException("The microphone is not available")
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw IOException("The microphone is in use by another app")
            }
            val pcm = ShortArray(CHUNK)
            while (!stopped) {
                ensureActive()
                val n = record.read(pcm, 0, pcm.size)
                if (n < 0) throw IOException("Recording failed ($n)")
                out.send(FloatArray(n) { pcm[it] / 32768f })
            }
        } finally {
            record.release()
        }
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val CHUNK = SAMPLE_RATE / 10
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }
}
