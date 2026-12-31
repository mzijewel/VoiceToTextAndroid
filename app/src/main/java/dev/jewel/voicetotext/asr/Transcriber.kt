package dev.jewel.voicetotext.asr

import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.withContext

/** [final] no longer changes; [partial] follows it and may. */
data class Transcript(val final: String, val partial: String)

/**
 * Runs speech recognition on its own thread. One for the whole process: the last used model stays loaded (about
 * 120 MB), so that the next recording starts at once.
 */
object Transcriber {
    private val thread = Executors.newSingleThreadExecutor { Thread(it, "transcriber") }.asCoroutineDispatcher()

    private var models = 0L
    private var loadedModel: ModelFile? = null

    /** Transcribes [audio] until it is closed, reporting the text so far from the transcriber's thread. */
    suspend fun transcribe(
        store: ModelStore,
        language: Language,
        audio: ReceiveChannel<FloatArray>,
        onText: (Transcript) -> Unit,
    ): Unit = withContext(thread) {
        load(store, language.model)
        val session = NativeAsr.startSession(models, language.code)
        try {
            var last: Transcript? = null
            fun report() {
                val text = Transcript(NativeAsr.finalText(session), NativeAsr.partialText(session))
                if (text != last) onText(text)
                last = text
            }
            for (chunk in audio) {
                NativeAsr.push(session, chunk, chunk.size)
                report()
            }
            NativeAsr.finish(session)
            report()
        } finally {
            NativeAsr.freeSession(session)
        }
    }

    /** Frees the memory of [model] if it is the loaded one. */
    suspend fun unload(model: ModelFile) = withContext(thread) {
        if (loadedModel == model) unload()
    }

    private fun load(store: ModelStore, model: ModelFile) {
        if (loadedModel == model) return
        unload()
        models = NativeAsr.loadModels(
            store.file(model).path,
            store.file(ModelCatalog.vad).path,
            store.file(ModelCatalog.paragraphs).path,
        )
        loadedModel = model
    }

    private fun unload() {
        if (loadedModel == null) return
        NativeAsr.freeModels(models)
        loadedModel = null
    }
}
