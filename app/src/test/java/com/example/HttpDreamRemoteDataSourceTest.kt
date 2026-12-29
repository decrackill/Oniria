package com.example

import com.example.data.local.DreamJsonSerializer
import com.example.data.remote.ConnectionTestResult
import com.example.data.remote.HttpDreamRemoteDataSource
import com.example.domain.model.Dream
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamType
import com.example.domain.model.SyncStatus
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HttpDreamRemoteDataSourceTest {

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val dataSource = HttpDreamRemoteDataSource()

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun unusedLocalUrl(): String {
        val port = ServerSocket(0).use { it.localPort }
        return "http://127.0.0.1:$port"
    }

    @Test
    fun `syncDreams posts all fields with Bearer token and updatedAt ms over cleartext HTTP`() = runTest {
        var receivedAuth: String? = null
        var receivedBody: String? = null

        server.createContext("/sync") { exchange ->
            receivedAuth = exchange.requestHeaders.getFirst("Authorization")
            val bodyText = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
            receivedBody = bodyText
            val responseBytes = bodyText.toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(200, responseBytes.size.toLong())
            exchange.responseBody.use { it.write(responseBytes) }
        }

        val dream = Dream(
            id = "uuid-http-1",
            titulo = "Observatorio nocturno",
            relato = "Estrellas girando sobre el techo.",
            fechaHora = 1_710_000_000_000L,
            tipo = DreamType.LUCIDO,
            emociones = listOf(DreamEmotion.ASOMBRO, DreamEmotion.PAZ),
            intensidad = 4,
            claridad = 5,
            etiquetas = listOf("estrellas", "techo"),
            personas = listOf("Sofía"),
            lugares = listOf("Observatorio"),
            calidadSueno = 5,
            notas = "Nota de prueba",
            createdAt = 1_710_000_000_100L,
            updatedAt = 1_710_000_000_200L,
            deleted = true,
            syncStatus = SyncStatus.PENDING
        )

        val result = dataSource.syncDreams(
            dreams = listOf(dream),
            primaryUrl = baseUrl,
            altUrl = "",
            token = "mi-token-secreto"
        )

        assertTrue(result.isSuccess)
        assertEquals("Bearer mi-token-secreto", receivedAuth)

        val sentJson = JSONObject(receivedBody!!)
        val sentArray = sentJson.getJSONArray("dreams")
        assertEquals(1, sentArray.length())
        val item = sentArray.getJSONObject(0)
        assertEquals("uuid-http-1", item.getString("id"))
        assertEquals(1_710_000_000_200L, item.getLong("updatedAt"))
        assertTrue(item.getBoolean("deleted"))

        val parsedBack = result.getOrThrow()
        assertEquals(1, parsedBack.size)
        assertEquals("Observatorio nocturno", parsedBack.first().titulo)
        assertTrue(parsedBack.first().deleted)
    }

    @Test
    fun `falls back to alternative URL when primary URL fails`() = runTest {
        var hitFallback = false
        server.createContext("/sync") { exchange ->
            hitFallback = true
            val responseBytes = """{"dreams":[]}""".toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(200, responseBytes.size.toLong())
            exchange.responseBody.use { it.write(responseBytes) }
        }

        val testResult = dataSource.testConnection(
            primaryUrl = unusedLocalUrl(),
            altUrl = baseUrl,
            token = "abc"
        )

        assertTrue(hitFallback)
        assertEquals(ConnectionTestResult.Connected(baseUrl), testResult)
    }

    @Test
    fun `testConnection sends empty dreams array and maps 200, 401, and unreachable states`() = runTest {
        var nextStatus = 200
        var lastBody = ""
        server.createContext("/sync") { exchange ->
            lastBody = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
            val responseBytes = if (nextStatus == 200) {
                """{"dreams":[]}""".toByteArray(Charsets.UTF_8)
            } else {
                """{"error":"unauthorized"}""".toByteArray(Charsets.UTF_8)
            }
            exchange.sendResponseHeaders(nextStatus, responseBytes.size.toLong())
            exchange.responseBody.use { it.write(responseBytes) }
        }

        val ok = dataSource.testConnection(baseUrl, "", "good-token")
        assertEquals(ConnectionTestResult.Connected(baseUrl), ok)
        assertEquals("""{"dreams":[]}""", lastBody)

        nextStatus = 401
        val badToken = dataSource.testConnection(baseUrl, "", "bad-token")
        assertEquals(ConnectionTestResult.InvalidToken, badToken)

        val missing = dataSource.testConnection(unusedLocalUrl(), "", "any")
        assertEquals(ConnectionTestResult.ServerNotFound, missing)
    }

    @Test
    fun `transcribeAudio sends binary m4a octet-stream with Bearer token and parses text with fallback`() = runTest {
        var receivedAuth: String? = null
        var receivedContentType: String? = null
        var receivedBytes: ByteArray? = null
        val sampleAudio = byteArrayOf(0x00, 0x00, 0x00, 0x20, 0x66, 0x74, 0x79, 0x70)
        val tempFile = File.createTempFile("oniria_test_", ".m4a").apply {
            writeBytes(sampleAudio)
            deleteOnExit()
        }

        server.createContext("/transcribe") { exchange ->
            receivedAuth = exchange.requestHeaders.getFirst("Authorization")
            receivedContentType = exchange.requestHeaders.getFirst("Content-Type")
            receivedBytes = exchange.requestBody.readBytes()
            val responseBytes = """{"text":"Soñé con montañas luminosas."}""".toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(200, responseBytes.size.toLong())
            exchange.responseBody.use { it.write(responseBytes) }
        }

        val result = dataSource.transcribeAudio(
            audioFile = tempFile,
            primaryUrl = unusedLocalUrl(),
            altUrl = baseUrl,
            token = "tok-audio"
        )

        assertTrue(result.isSuccess)
        assertEquals("Bearer tok-audio", receivedAuth)
        assertEquals("application/octet-stream", receivedContentType)
        assertArrayEquals(sampleAudio, receivedBytes)
        assertEquals("Soñé con montañas luminosas.", result.getOrThrow())
    }

    @Test
    fun `syncMeditations posts sessions schema with Bearer token and falls back to alt URL`() = runTest {
        var receivedAuth: String? = null
        var receivedBody: String? = null

        server.createContext("/meditations") { exchange ->
            receivedAuth = exchange.requestHeaders.getFirst("Authorization")
            val bodyText = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
            receivedBody = bodyText
            val responseJson = """
                {
                  "sessions": [
                    {
                      "id": "med-local-1",
                      "type": "BREATHING_4_6",
                      "startedAt": 1710000000000,
                      "durationSeconds": 245,
                      "updatedAt": 1710000245000,
                      "deleted": false
                    },
                    {
                      "id": "med-remote-2",
                      "type": "THIRD_EYE",
                      "startedAt": 1710005000000,
                      "durationSeconds": 600,
                      "updatedAt": 1710005600000,
                      "deleted": true
                    }
                  ]
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(200, responseJson.size.toLong())
            exchange.responseBody.use { it.write(responseJson) }
        }

        val localSession = com.example.domain.model.MeditationSessionRecord(
            id = "med-local-1",
            mode = com.example.domain.model.MeditationMode.BREATHING_4_6,
            soundscape = com.example.domain.model.AmbientSoundscape.SOFT_RAIN,
            durationMinutes = 0,
            completedSeconds = 245,
            startedAtMillis = 1_710_000_000_000L,
            completedAtMillis = 1_710_000_245_000L,
            updatedAtMillis = 1_710_000_245_000L,
            deleted = false,
            syncStatus = SyncStatus.PENDING
        )

        val result = dataSource.syncMeditations(
            sessions = listOf(localSession),
            primaryUrl = unusedLocalUrl(),
            altUrl = baseUrl,
            token = "med-token"
        )

        assertTrue(result.isSuccess)
        assertEquals("Bearer med-token", receivedAuth)

        val sentJson = JSONObject(receivedBody!!)
        val sentArray = sentJson.getJSONArray("sessions")
        assertEquals(1, sentArray.length())
        val item = sentArray.getJSONObject(0)
        assertEquals("med-local-1", item.getString("id"))
        assertEquals("BREATHING_4_6", item.getString("type"))
        assertEquals(1_710_000_000_000L, item.getLong("startedAt"))
        assertEquals(245, item.getInt("durationSeconds"))
        assertEquals(1_710_000_245_000L, item.getLong("updatedAt"))
        assertEquals(false, item.getBoolean("deleted"))

        val parsed = result.getOrThrow()
        assertEquals(2, parsed.size)
        assertEquals(0, parsed[0].durationMinutes)
        assertEquals(10, parsed[1].durationMinutes)
        assertTrue(parsed[1].deleted)
    }
}
