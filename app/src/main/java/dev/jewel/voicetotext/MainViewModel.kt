package dev.jewel.voicetotext

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.annotation.RequiresPermission
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jewel.voicetotext.asr.Language
import dev.jewel.voicetotext.asr.ModelCatalog
import dev.jewel.voicetotext.asr.ModelFile
import dev.jewel.voicetotext.asr.ModelStore
import dev.jewel.voicetotext.asr.Recorder
import dev.jewel.voicetotext.asr.Transcriber
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Phase { Idle, Recording, Finishing }

data class UiState(
    val language: Language,
    /** Models that are ready to use. */
    val ready: Set<ModelFile>,
    /** Progress from 0 to 1 of the models being downloaded. */
    val downloads: Map<ModelFile, Float> = emptyMap(),
    val phase: Phase = Phase.Idle,
    val text: String = "",
    /** The end of the transcript that may still change; follows [text]. */
    val partial: String = "",
    val error: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE)

    // Not backed up: models are large and can be downloaded again.
    private val store = ModelStore(File(app.noBackupFilesDir, "models"))

    private val _state = MutableStateFlow(
        UiState(
            language = ModelCatalog.language(prefs.getString(LANGUAGE, null)) ?: ModelCatalog.default,
            ready = readyModels(),
            text = prefs.getString(TEXT, null).orEmpty(),
        ),
    )
    val state = _state.asStateFlow()

    private val downloadJobs = mutableMapOf<ModelFile, Job>()
    private var recorder: Recorder? = null

    fun selectLanguage(language: Language) {
        if (state.value.phase != Phase.Idle) return
        prefs.edit().putString(LANGUAGE, language.code).apply()
        _state.update { it.copy(language = language) }
    }

    fun download(model: ModelFile) {
        if (model in state.value.ready || model in downloadJobs) return
        _state.update { it.copy(downloads = it.downloads + (model to 0f)) }
        downloadJobs[model] = viewModelScope.launch {
            try {
                store.download(model) { progress ->
                    _state.update { it.copy(downloads = it.downloads + (model to progress)) }
                }
            } catch (e: IOException) {
                showError("Download failed: ${e.message ?: "check your connection"}")
            } finally {
                downloadJobs -= model
                _state.update { it.copy(downloads = it.downloads - model, ready = readyModels()) }
            }
        }
    }

    fun cancelDownload(model: ModelFile) {
        downloadJobs[model]?.cancel()
    }

    fun deleteModel(model: ModelFile) {
        if (state.value.phase != Phase.Idle) return
        store.delete(model)
        _state.update { it.copy(ready = readyModels()) }
        viewModelScope.launch { Transcriber.unload(model) }
    }

    /** Adds what is said until [stopRecording] to the end of the text. */
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun startRecording() {
        val start = state.value
        if (start.phase != Phase.Idle || start.language.model !in start.ready) return
        val lineBreak = if (start.text.isEmpty() || start.text.last().isWhitespace()) "" else "\n"
        val before = start.text + lineBreak
        val recorder = Recorder().also { recorder = it }
        _state.update { it.copy(phase = Phase.Recording) }
        viewModelScope.launch {
            try {
                coroutineScope {
                    // Unlimited: a slow device may fall behind the microphone, and the model loads while recording.
                    val audio = Channel<FloatArray>(Channel.UNLIMITED)
                    launch {
                        try {
                            recorder.record(audio)
                        } finally {
                            audio.close()
                        }
                    }
                    Transcriber.transcribe(store, start.language, audio) { (final, partial) ->
                        // The line break after the old text only appears with the first words.
                        val text = if (final.isEmpty()) start.text else before + final
                        val open = if (final.isEmpty() && partial.isNotEmpty()) lineBreak + partial else partial
                        _state.update { it.copy(text = text, partial = open) }
                        if (final.isNotEmpty()) saveText(before + final)
                    }
                }
            } catch (e: IOException) {
                showError(e.message ?: "Recording failed")
            } finally {
                // After an error, keep the words that were still open.
                _state.update { it.copy(phase = Phase.Idle, text = it.text + it.partial, partial = "") }
                saveText(state.value.text)
            }
        }
    }

    fun stopRecording() {
        if (state.value.phase != Phase.Recording) return
        recorder?.stop()
        _state.update { it.copy(phase = Phase.Finishing) }
    }

    fun editText(text: String) {
        if (state.value.phase != Phase.Idle) return
        _state.update { it.copy(text = text) }
        saveText(text)
    }

    fun errorShown() = _state.update { it.copy(error = null) }

    private fun showError(message: String) = _state.update { it.copy(error = message) }

    private fun saveText(text: String) = prefs.edit().putString(TEXT, text).apply()

    private fun readyModels() = ModelCatalog.languages.map { it.model }.distinct().filter(store::isReady).toSet()

    private companion object {
        const val LANGUAGE = "language"
        const val TEXT = "text"
    }
}
