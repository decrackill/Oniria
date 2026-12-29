package com.example.ui.editor

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.remote.RemoteApiException
import com.example.sleep.MicrophoneCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

object DictationTextInserter {
    private val leadingPunctuation = setOf('.', ',', ';', ':', '!', '?', ')', ']', '}')

    fun insertAtCursor(
        currentText: String,
        cursorPosition: Int,
        dictatedSegment: String
    ): Pair<String, Int> {
        val cleaned = dictatedSegment.trim()
        if (cleaned.isEmpty()) return currentText to cursorPosition.coerceIn(0, currentText.length)

        val safeCursor = cursorPosition.coerceIn(0, currentText.length)
        val before = currentText.substring(0, safeCursor)
        val after = currentText.substring(safeCursor)

        val needsLeadingSpace = before.isNotEmpty() &&
            !before.last().isWhitespace() &&
            cleaned.first() !in leadingPunctuation

        val needsTrailingSpace = after.isNotEmpty() &&
            !after.first().isWhitespace()

        val prefixSpace = if (needsLeadingSpace) " " else ""
        val suffixSpace = if (needsTrailingSpace) " " else ""

        val updatedText = buildString {
            append(before)
            append(prefixSpace)
            append(cleaned)
            append(suffixSpace)
            append(after)
        }
        val newCursor = before.length + prefixSpace.length + cleaned.length
        return updatedText to newCursor
    }

    fun formatDuration(seconds: Int): String {
        val safeSeconds = seconds.coerceAtLeast(0)
        val minutes = safeSeconds / 60
        val remSeconds = safeSeconds % 60
        return String.format(Locale.US, "%02d:%02d", minutes, remSeconds)
    }
}

class AudioDictationController(
    context: Context,
    private val dreamId: String,
    private val onTranscribeAudio: suspend (File) -> Result<String>,
    private val onCommitText: (String) -> Unit,
    private val microphoneCoordinator: MicrophoneCoordinator = MicrophoneCoordinator.getInstance(context)
) {
    private val appContext: Context = context.applicationContext
    private val pendingDir: File = File(appContext.filesDir, "pending_dictation").apply { mkdirs() }
    private val persistedAudioFile: File = File(pendingDir, "pending_${sanitizeId(dreamId)}.m4a")
    private val tempRecordingFile: File = File(pendingDir, "recording_${sanitizeId(dreamId)}.m4a")

    private val mainHandler = Handler(Looper.getMainLooper())
    private val alarmInterruptListener: () -> Unit = {
        mainHandler.post {
            handleAlarmInterrupt()
        }
    }

    init {
        microphoneCoordinator.addAlarmInterruptListener(alarmInterruptListener)
    }

    var isRecording by mutableStateOf(false)
        private set

    var recordingSeconds by mutableIntStateOf(0)
        private set

    var isTranscribing by mutableStateOf(false)
        private set

    var pendingAudioFile by mutableStateOf<File?>(
        persistedAudioFile.takeIf { it.exists() && it.length() > 0L }
    )
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    val hasPendingAudio: Boolean
        get() = pendingAudioFile?.let { it.exists() && it.length() > 0L } == true

    private var mediaRecorder: MediaRecorder? = null
    private var recordingStartMs: Long = 0L

    private val timerRunnable = object : Runnable {
        override fun run() {
            if (isRecording) {
                recordingSeconds = ((System.currentTimeMillis() - recordingStartMs) / 1000L)
                    .toInt()
                    .coerceAtLeast(0)
                mainHandler.postDelayed(this, 500L)
            }
        }
    }

    fun startRecording() {
        if (isRecording || isTranscribing) return
        errorMessage = null

        if (!microphoneCoordinator.onManualRecordingStarted()) {
            errorMessage = "Alarma activa: termina o pospón la alarma antes de grabar."
            return
        }

        pendingDir.mkdirs()
        if (tempRecordingFile.exists()) {
            tempRecordingFile.delete()
        }

        val recorder = createMediaRecorder()
        val started = runCatching {
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96_000)
                setAudioSamplingRate(44_100)
                setOutputFile(tempRecordingFile.absolutePath)
                prepare()
                start()
            }
        }

        if (started.isSuccess) {
            mediaRecorder = recorder
            recordingStartMs = System.currentTimeMillis()
            recordingSeconds = 0
            isRecording = true
            mainHandler.removeCallbacks(timerRunnable)
            mainHandler.postDelayed(timerRunnable, 500L)
        } else {
            microphoneCoordinator.onManualRecordingFinished()
            runCatching { recorder.release() }
            if (tempRecordingFile.exists()) tempRecordingFile.delete()
            mediaRecorder = null
            isRecording = false
            errorMessage = started.exceptionOrNull()?.message?.let {
                "No se pudo iniciar la grabación de audio: $it"
            } ?: "No se pudo iniciar el micrófono."
        }
    }

    fun stopRecordingAndTranscribe(scope: CoroutineScope) {
        if (!isRecording) return
        val recordedFile = stopRecorderInternal()
        microphoneCoordinator.onManualRecordingFinished()
        if (recordedFile == null) return

        if (persistedAudioFile.exists()) {
            persistedAudioFile.delete()
        }
        val moved = if (recordedFile.renameTo(persistedAudioFile)) {
            persistedAudioFile
        } else {
            runCatching {
                recordedFile.copyTo(persistedAudioFile, overwrite = true)
                recordedFile.delete()
                persistedAudioFile
            }.getOrElse { recordedFile }
        }

        pendingAudioFile = moved
        transcribePendingAudio(scope)
    }

    fun stopRecordingWithoutUpload() {
        if (!isRecording) return
        val recordedFile = stopRecorderInternal()
        microphoneCoordinator.onManualRecordingFinished()
        if (recordedFile == null) return
        if (persistedAudioFile.exists()) {
            persistedAudioFile.delete()
        }
        val moved = if (recordedFile.renameTo(persistedAudioFile)) {
            persistedAudioFile
        } else {
            recordedFile
        }
        pendingAudioFile = moved
        errorMessage = "Audio guardado sin transcribir. Pulsa Reintentar para enviarlo."
    }

    /**
     * Called when an alarm preempts an active manual recording: saves the recording
     * safely to pending_dictation without losing the user's audio.
     */
    fun handleAlarmInterrupt() {
        if (!isRecording) return
        val recordedFile = stopRecorderInternal()
        if (recordedFile != null && recordedFile.exists() && recordedFile.length() > 0L) {
            if (persistedAudioFile.exists()) {
                persistedAudioFile.delete()
            }
            val saved = if (recordedFile.renameTo(persistedAudioFile)) {
                persistedAudioFile
            } else {
                runCatching {
                    recordedFile.copyTo(persistedAudioFile, overwrite = true)
                    recordedFile.delete()
                    persistedAudioFile
                }.getOrElse { recordedFile }
            }
            pendingAudioFile = saved
            errorMessage = "Alarma activa: tu grabación se guardó para no perderla."
        } else {
            errorMessage = "Alarma activa: se detuvo la grabación."
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun setRecordingActiveForTest(active: Boolean) {
        isRecording = active
    }

    fun retryPendingTranscription(scope: CoroutineScope) {
        if (isRecording || isTranscribing) return
        if (!hasPendingAudio) {
            pendingAudioFile = null
            errorMessage = "No hay ningún audio pendiente para reintentar."
            return
        }
        transcribePendingAudio(scope)
    }

    fun discardPendingAudio() {
        pendingAudioFile?.let { file ->
            if (file.exists()) file.delete()
        }
        if (persistedAudioFile.exists()) persistedAudioFile.delete()
        if (tempRecordingFile.exists()) tempRecordingFile.delete()
        pendingAudioFile = null
        errorMessage = null
    }

    fun clearError() {
        errorMessage = null
    }

    fun release() {
        microphoneCoordinator.removeAlarmInterruptListener(alarmInterruptListener)
        val wasRecording = isRecording
        mainHandler.removeCallbacksAndMessages(null)
        isRecording = false
        mediaRecorder?.let { recorder ->
            runCatching { recorder.stop() }
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
        }
        mediaRecorder = null
        if (wasRecording) {
            microphoneCoordinator.onManualRecordingFinished()
        }
        if (tempRecordingFile.exists() && tempRecordingFile.length() == 0L) {
            tempRecordingFile.delete()
        } else if (wasRecording && tempRecordingFile.exists()) {
            // Preserve non-empty recording if screen is unexpectedly destroyed
            runCatching {
                if (persistedAudioFile.exists()) persistedAudioFile.delete()
                tempRecordingFile.renameTo(persistedAudioFile)
                pendingAudioFile = persistedAudioFile
            }
        }
    }

    private fun stopRecorderInternal(): File? {
        mainHandler.removeCallbacks(timerRunnable)
        isRecording = false
        val recorder = mediaRecorder
        mediaRecorder = null

        val stopResult = runCatching {
            recorder?.stop()
        }
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }

        if (stopResult.isFailure || !tempRecordingFile.exists() || tempRecordingFile.length() == 0L) {
            if (tempRecordingFile.exists()) tempRecordingFile.delete()
            errorMessage = "La grabación fue demasiado corta o no capturó audio."
            return null
        }
        return tempRecordingFile
    }

    private fun transcribePendingAudio(scope: CoroutineScope) {
        val file = pendingAudioFile ?: return
        if (!file.exists() || file.length() == 0L) {
            pendingAudioFile = null
            errorMessage = "El archivo de audio no está disponible."
            return
        }

        isTranscribing = true
        errorMessage = null

        scope.launch {
            val result = onTranscribeAudio(file)
            result.fold(
                onSuccess = { text ->
                    if (file.exists()) file.delete()
                    if (persistedAudioFile.exists()) persistedAudioFile.delete()
                    pendingAudioFile = null
                    isTranscribing = false

                    val cleaned = text.trim()
                    if (cleaned.isNotEmpty()) {
                        errorMessage = null
                        onCommitText(cleaned)
                    } else {
                        errorMessage = "No se detectó voz reconocible en la grabación."
                    }
                },
                onFailure = { error ->
                    pendingAudioFile = file
                    isTranscribing = false
                    errorMessage = when (error) {
                        is RemoteApiException.InvalidTokenException ->
                            "Token incorrecto. El audio se conservó para reintentar."
                        is IllegalStateException ->
                            "${error.message} El audio se conservó para reintentar."
                        else ->
                            "Sin conexión o servidor no disponible. El audio .m4a se conservó para reintentar."
                    }
                }
            )
        }
    }

    private fun createMediaRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    private fun sanitizeId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "draft" }
    }
}
