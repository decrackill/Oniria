package com.example.data.remote

import com.example.data.local.DreamJsonSerializer
import com.example.data.local.MeditationJsonSerializer
import com.example.domain.model.Dream
import com.example.domain.model.MeditationSessionRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface ConnectionTestResult {
    data class Connected(val usedUrl: String) : ConnectionTestResult
    data object InvalidToken : ConnectionTestResult
    data object ServerNotFound : ConnectionTestResult
}

sealed class RemoteApiException(message: String) : IOException(message) {
    class InvalidTokenException(message: String = "Token incorrecto") : RemoteApiException(message)
    class ServerNotFoundException(message: String = "No se encuentra el servidor") : RemoteApiException(message)
}

interface DreamRemoteDataSource {
    suspend fun syncDreams(
        dreams: List<Dream>,
        primaryUrl: String,
        altUrl: String,
        token: String
    ): Result<List<Dream>>

    suspend fun testConnection(
        primaryUrl: String,
        altUrl: String,
        token: String
    ): ConnectionTestResult

    suspend fun transcribeAudio(
        audioFile: File,
        primaryUrl: String,
        altUrl: String,
        token: String
    ): Result<String>
}

interface MeditationRemoteDataSource {
    suspend fun syncMeditations(
        sessions: List<MeditationSessionRecord>,
        primaryUrl: String,
        altUrl: String,
        token: String
    ): Result<List<MeditationSessionRecord>>
}

class HttpDreamRemoteDataSource(
    baseClient: OkHttpClient = OkHttpClient()
) : DreamRemoteDataSource, MeditationRemoteDataSource {

    private val syncClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    private val transcribeClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .callTimeout(210, TimeUnit.SECONDS)
        .build()

    override suspend fun syncDreams(
        dreams: List<Dream>,
        primaryUrl: String,
        altUrl: String,
        token: String
    ): Result<List<Dream>> = withContext(Dispatchers.IO) {
        val payload = DreamJsonSerializer.toSyncPayloadJson(dreams)
        executeWithFallback(primaryUrl, altUrl) { baseUrl ->
            postJson(baseUrl = baseUrl, path = "/sync", jsonBody = payload, token = token)
        }.map { (_, responseBody) ->
            DreamJsonSerializer.parseSyncResponseJson(responseBody).getOrThrow()
        }
    }

    override suspend fun syncMeditations(
        sessions: List<MeditationSessionRecord>,
        primaryUrl: String,
        altUrl: String,
        token: String
    ): Result<List<MeditationSessionRecord>> = withContext(Dispatchers.IO) {
        val payload = MeditationJsonSerializer.toSyncPayloadJson(sessions)
        executeWithFallback(primaryUrl, altUrl) { baseUrl ->
            postJson(baseUrl = baseUrl, path = "/meditations", jsonBody = payload, token = token)
        }.map { (_, responseBody) ->
            MeditationJsonSerializer.parseSyncResponseJson(responseBody).getOrThrow()
        }
    }

    override suspend fun testConnection(
        primaryUrl: String,
        altUrl: String,
        token: String
    ): ConnectionTestResult = withContext(Dispatchers.IO) {
        val result = executeWithFallback(primaryUrl, altUrl) { baseUrl ->
            postJson(baseUrl = baseUrl, path = "/sync", jsonBody = """{"dreams":[]}""", token = token)
        }
        result.fold(
            onSuccess = { (usedUrl, responseBody) ->
                val parsed = DreamJsonSerializer.parseSyncResponseJson(responseBody)
                if (parsed.isSuccess) {
                    ConnectionTestResult.Connected(usedUrl)
                } else {
                    ConnectionTestResult.ServerNotFound
                }
            },
            onFailure = { error ->
                when (error) {
                    is RemoteApiException.InvalidTokenException -> ConnectionTestResult.InvalidToken
                    else -> ConnectionTestResult.ServerNotFound
                }
            }
        )
    }

    override suspend fun transcribeAudio(
        audioFile: File,
        primaryUrl: String,
        altUrl: String,
        token: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!audioFile.exists() || audioFile.length() == 0L) {
            return@withContext Result.failure(
                IllegalStateException("El archivo de audio está vacío o no existe.")
            )
        }
        executeWithFallback(primaryUrl, altUrl) { baseUrl ->
            val requestBody = audioFile.asRequestBody(OCTET_STREAM_MEDIA_TYPE)
            val request = Request.Builder()
                .url("$baseUrl/transcribe")
                .addHeader("Authorization", "Bearer ${token.trim()}")
                .post(requestBody)
                .build()

            transcribeClient.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                when (response.code) {
                    in 200..299 -> {
                        val json = JSONObject(bodyString)
                        if (!json.has("text")) {
                            throw RemoteApiException.ServerNotFoundException(
                                "Respuesta inválida de /transcribe (falta 'text')."
                            )
                        }
                        baseUrl to json.optString("text", "")
                    }
                    401, 403 -> throw RemoteApiException.InvalidTokenException()
                    else -> throw RemoteApiException.ServerNotFoundException(
                        "Error HTTP ${response.code} en /transcribe"
                    )
                }
            }
        }.map { (_, text) -> text }
    }

    private fun postJson(
        baseUrl: String,
        path: String,
        jsonBody: String,
        token: String
    ): Pair<String, String> {
        val request = Request.Builder()
            .url("$baseUrl$path")
            .addHeader("Authorization", "Bearer ${token.trim()}")
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        syncClient.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            return when (response.code) {
                in 200..299 -> baseUrl to responseBody
                401, 403 -> throw RemoteApiException.InvalidTokenException()
                else -> throw RemoteApiException.ServerNotFoundException(
                    "Error HTTP ${response.code} en $path"
                )
            }
        }
    }

    private fun <T> executeWithFallback(
        primaryUrl: String,
        altUrl: String,
        block: (String) -> T
    ): Result<T> {
        val candidates = listOf(primaryUrl, altUrl)
            .map { it.trim().trimEnd('/') }
            .filter { it.isNotEmpty() }
            .distinct()

        if (candidates.isEmpty()) {
            return Result.failure(RemoteApiException.ServerNotFoundException())
        }

        var lastError: Throwable = RemoteApiException.ServerNotFoundException()
        for (candidate in candidates) {
            try {
                return Result.success(block(candidate))
            } catch (e: RemoteApiException.InvalidTokenException) {
                return Result.failure(e)
            } catch (e: Throwable) {
                lastError = if (e is RemoteApiException) e else RemoteApiException.ServerNotFoundException(
                    e.message ?: "No se encuentra el servidor"
                )
            }
        }
        return Result.failure(lastError)
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val OCTET_STREAM_MEDIA_TYPE = "application/octet-stream".toMediaType()
    }
}
