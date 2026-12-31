package dev.jewel.voicetotext.asr

import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Downloads model files into [dir]. A file that exists there is complete and verified. */
class ModelStore(private val dir: File, private val baseUrl: String = ModelCatalog.BASE_URL) {
    private val downloading = Mutex()

    fun file(model: ModelFile) = File(dir, model.name)

    fun isReady(model: ModelFile) = (ModelCatalog.shared + model).all { file(it).exists() }

    fun delete(model: ModelFile) {
        file(model).delete()
    }

    /** Downloads [model] and the shared files, those not there yet. One call runs at a time; others wait. */
    suspend fun download(model: ModelFile, onProgress: (Float) -> Unit) = download(ModelCatalog.shared + model, onProgress)

    internal suspend fun download(files: List<ModelFile>, onProgress: (Float) -> Unit) = downloading.withLock {
        val missing = files.filterNot { file(it).exists() }
        val total = missing.sumOf { it.gzBytes }
        var before = 0L
        for (f in missing) {
            fetch(f) { onProgress((before + it).toFloat() / total) }
            before += f.gzBytes
        }
    }

    private suspend fun fetch(model: ModelFile, onBytes: (Long) -> Unit) = withContext(Dispatchers.IO) {
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create $dir")
        val part = File(dir, "${model.name}.part")
        val connection = URL("$baseUrl${model.name}.gz").openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        // The files are gzip themselves: keep the connection from unpacking them behind our back.
        connection.setRequestProperty("Accept-Encoding", "identity")
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Server answered ${connection.responseCode}")
            }
            val sha256 = MessageDigest.getInstance("SHA-256")
            val counted = CountingStream(connection.inputStream) { ensureActive(); onBytes(it) }
            val download = DigestInputStream(counted, sha256)
            GZIPInputStream(download, BUFFER).use { unpacked ->
                part.outputStream().use { unpacked.copyTo(it, BUFFER) }
                // Unpacking may stop short of the last bytes, which the hash covers too.
                val rest = ByteArray(BUFFER)
                while (download.read(rest) >= 0) Unit
            }
            val hash = sha256.digest().joinToString("") { "%02x".format(it) }
            if (hash != model.gzSha256) throw IOException("The downloaded file is damaged")
            if (!part.renameTo(file(model))) throw IOException("Cannot save ${model.name}")
        } finally {
            part.delete()
            connection.disconnect()
        }
    }

    private class CountingStream(source: InputStream, private val onRead: (Long) -> Unit) : FilterInputStream(source) {
        private var count = 0L

        override fun read(): Int = super.read().also { if (it >= 0) onRead(++count) }

        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also {
            if (it > 0) {
                count += it
                onRead(count)
            }
        }
    }

    private companion object {
        const val BUFFER = 64 * 1024
    }
}
