package dev.jewel.voicetotext.asr

/**
 * The JNI bridge in native/src/lib.rs. Handles must be freed exactly once and all calls made from one thread:
 * use [Transcriber] instead.
 */
internal object NativeAsr {
    init {
        System.loadLibrary("voicetotext")
    }

    /** Throws [java.io.IOException] if a file is missing or damaged. Also pins the calling thread to the big cores. */
    @JvmStatic external fun loadModels(asrPath: String, vadPath: String, paragraphsPath: String): Long
    @JvmStatic external fun freeModels(models: Long)

    @JvmStatic external fun startSession(models: Long, language: String): Long

    /** The first [count] samples of [pcm]: mono, 16 kHz, -1 to 1. */
    @JvmStatic external fun push(session: Long, pcm: FloatArray, count: Int)
    @JvmStatic external fun finish(session: Long)

    /** Text that no longer changes, except once when [finish] splits it into paragraphs. */
    @JvmStatic external fun finalText(session: Long): String

    /** Text that follows [finalText] and may still change. */
    @JvmStatic external fun partialText(session: Long): String
    @JvmStatic external fun freeSession(session: Long)
}
