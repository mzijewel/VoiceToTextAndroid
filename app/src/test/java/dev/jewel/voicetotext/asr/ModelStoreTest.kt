package dev.jewel.voicetotext.asr

import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val content = Random(1).nextBytes(300_000)
    private val gz = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(content) } }.toByteArray()
    private val sha256 = MessageDigest.getInstance("SHA-256").digest(gz).joinToString("") { "%02x".format(it) }
    private var requests = 0
    private lateinit var server: HttpServer
    private lateinit var store: ModelStore

    @Before
    fun startServer() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/model.bin.gz") { exchange ->
            requests++
            exchange.sendResponseHeaders(200, gz.size.toLong())
            exchange.responseBody.use { it.write(gz) }
        }
        server.start()
        store = ModelStore(folder.root, "http://127.0.0.1:${server.address.port}/")
    }

    @After
    fun stopServer() = server.stop(0)

    @Test
    fun downloadsOnceAndUnpacks() = runBlocking {
        val model = ModelFile("model.bin", gz.size.toLong(), sha256)
        val progress = mutableListOf<Float>()
        store.download(listOf(model)) { progress += it }
        store.download(listOf(model)) { }
        assertArrayEquals(content, store.file(model).readBytes())
        assertEquals(progress.sorted(), progress)
        assertEquals(1f, progress.last())
        assertEquals(1, requests)
    }

    @Test
    fun rejectsDamagedFile() {
        val model = ModelFile("model.bin", gz.size.toLong(), "0".repeat(64))
        assertThrows(IOException::class.java) { runBlocking { store.download(listOf(model)) { } } }
        assertEquals(emptyList<String>(), folder.root.list()!!.toList())
    }

    @Test
    fun reportsMissingFile() {
        val model = ModelFile("other.bin", 1, sha256)
        assertThrows(IOException::class.java) { runBlocking { store.download(listOf(model)) { } } }
    }
}
