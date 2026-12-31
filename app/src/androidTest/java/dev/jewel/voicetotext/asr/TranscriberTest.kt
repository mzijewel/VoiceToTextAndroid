package dev.jewel.voicetotext.asr

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Downloads the English model (33 MB) unless the app has it already. */
@RunWith(AndroidJUnit4::class)
class TranscriberTest {
    @Test
    fun transcribesSpeech() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val store = ModelStore(File(instrumentation.targetContext.noBackupFilesDir, "models"))
        val english = ModelCatalog.default
        store.download(english.model) { }
        assertTrue(store.isReady(english.model))

        val wav = instrumentation.context.assets.open("speech.wav").use { it.readBytes() }
        val data = String(wav, Charsets.ISO_8859_1).indexOf("data") + 8
        val pcm = ByteBuffer.wrap(wav, data, wav.size - data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val samples = FloatArray(pcm.remaining()) { pcm[it] / 32768f }
        val audio = Channel<FloatArray>(Channel.UNLIMITED)
        for (i in samples.indices step 1600) audio.send(samples.copyOfRange(i, minOf(i + 1600, samples.size)))
        audio.close()

        var text = Transcript("", "")
        val start = System.nanoTime()
        Transcriber.transcribe(store, english, audio) { text = it }
        Log.i("TranscriberTest", "${samples.size / 16} ms of audio in ${(System.nanoTime() - start) / 1_000_000} ms: $text")
        assertEquals("", text.partial)
        assertTrue(text.final, text.final.contains("voice to text", ignoreCase = true))
    }
}
