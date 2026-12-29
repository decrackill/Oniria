package com.example.meditation

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

enum class SpanishVoiceAvailability {
    CHECKING,
    AVAILABLE,
    MISSING_SPANISH_VOICE
}

class MeditationVoiceGuide(
    context: Context,
    private val scope: CoroutineScope,
    private val onDuckingChanged: (Boolean) -> Unit,
    private val onAvailabilityChanged: (SpanishVoiceAvailability) -> Unit
) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var availability: SpanishVoiceAvailability = SpanishVoiceAvailability.CHECKING
    private var voiceVolume: Float = 0.80f
    private var activeUtteranceId: String? = null
    private var pendingUtterance: Pair<String, Float>? = null
    private var duckSafetyJob: Job? = null

    init {
        initEngine()
    }

    private fun initEngine() {
        val created = runCatching {
            TextToSpeech(appContext) { status ->
                scope.launch(Dispatchers.Main.immediate) {
                    handleInitResult(status)
                }
            }
        }.getOrNull()

        if (created == null) {
            availability = SpanishVoiceAvailability.MISSING_SPANISH_VOICE
            onAvailabilityChanged(availability)
        } else {
            tts = created
        }
    }

    private fun handleInitResult(status: Int) {
        val engine = tts
        if (status != TextToSpeech.SUCCESS || engine == null) {
            availability = SpanishVoiceAvailability.MISSING_SPANISH_VOICE
            onAvailabilityChanged(availability)
            return
        }

        val resolved = configureSpanishEngine(engine)
        availability = resolved
        onAvailabilityChanged(resolved)

        if (resolved == SpanishVoiceAvailability.AVAILABLE) {
            runCatching {
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            }
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    scope.launch(Dispatchers.Main.immediate) {
                        if (utteranceId == activeUtteranceId) {
                            onDuckingChanged(true)
                        }
                    }
                }

                override fun onDone(utteranceId: String?) {
                    scope.launch(Dispatchers.Main.immediate) {
                        if (utteranceId == activeUtteranceId) {
                            clearDuckingState()
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    scope.launch(Dispatchers.Main.immediate) {
                        if (utteranceId == activeUtteranceId) {
                            clearDuckingState()
                        }
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    scope.launch(Dispatchers.Main.immediate) {
                        if (utteranceId == activeUtteranceId) {
                            clearDuckingState()
                        }
                    }
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    scope.launch(Dispatchers.Main.immediate) {
                        if (utteranceId == activeUtteranceId) {
                            clearDuckingState()
                        }
                    }
                }
            })

            pendingUtterance?.let { (text, rate) ->
                pendingUtterance = null
                speakCue(text, rate)
            }
        }
    }

    fun setVolume(volume: Float) {
        voiceVolume = volume.coerceIn(0.10f, 1.0f)
    }

    fun speakCue(text: String, speechRate: Float = 0.96f) {
        val clean = text.trim()
        if (clean.isEmpty()) return

        when (availability) {
            SpanishVoiceAvailability.CHECKING -> {
                pendingUtterance = clean to speechRate
                return
            }
            SpanishVoiceAvailability.MISSING_SPANISH_VOICE -> return
            SpanishVoiceAvailability.AVAILABLE -> Unit
        }

        val engine = tts ?: return
        val utteranceId = UUID.randomUUID().toString()
        activeUtteranceId = utteranceId
        duckSafetyJob?.cancel()
        onDuckingChanged(true)
        duckSafetyJob = scope.launch(Dispatchers.Main.immediate) {
            delay(14_000L)
            if (activeUtteranceId == utteranceId) {
                clearDuckingState()
            }
        }

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, voiceVolume)
        }
        val result = runCatching {
            engine.setSpeechRate(speechRate.coerceIn(0.75f, 1.15f))
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)

        if (result == TextToSpeech.ERROR) {
            clearDuckingState()
        }
    }

    fun stopSpeaking() {
        pendingUtterance = null
        clearDuckingState()
        runCatching { tts?.stop() }
    }

    fun release() {
        stopSpeaking()
        runCatching { tts?.setOnUtteranceProgressListener(null) }
        runCatching { tts?.shutdown() }
        tts = null
    }

    private fun clearDuckingState() {
        duckSafetyJob?.cancel()
        duckSafetyJob = null
        activeUtteranceId = null
        onDuckingChanged(false)
    }

    companion object {
        private val SPANISH_LOCALES = listOf(
            Locale("es", "ES"),
            Locale("es", "MX"),
            Locale("es", "US"),
            Locale("es", "419"),
            Locale("es")
        )

        fun resolveSpanishAvailability(
            initSuccess: Boolean,
            languageResults: List<Int>,
            hasListedVoices: Boolean = false,
            hasInstalledSpanishVoiceInList: Boolean = true
        ): SpanishVoiceAvailability {
            if (!initSuccess) return SpanishVoiceAvailability.MISSING_SPANISH_VOICE
            val anyAvailable = languageResults.any { it >= TextToSpeech.LANG_AVAILABLE }
            if (!anyAvailable) return SpanishVoiceAvailability.MISSING_SPANISH_VOICE
            if (hasListedVoices && !hasInstalledSpanishVoiceInList) {
                return SpanishVoiceAvailability.MISSING_SPANISH_VOICE
            }
            return SpanishVoiceAvailability.AVAILABLE
        }

        fun configureSpanishEngine(engine: TextToSpeech): SpanishVoiceAvailability {
            val langResults = SPANISH_LOCALES.map { loc ->
                runCatching { engine.isLanguageAvailable(loc) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            }
            val listedVoices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
            val installedSpanishVoice = listedVoices.firstOrNull { voice ->
                voice.locale.language.equals("es", ignoreCase = true) &&
                    !voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }

            val resolved = resolveSpanishAvailability(
                initSuccess = true,
                languageResults = langResults,
                hasListedVoices = listedVoices.isNotEmpty(),
                hasInstalledSpanishVoiceInList = installedSpanishVoice != null
            )

            if (resolved == SpanishVoiceAvailability.AVAILABLE) {
                val chosenIndex = langResults.indexOfFirst { it >= TextToSpeech.LANG_AVAILABLE }
                val chosenLocale = if (chosenIndex >= 0) SPANISH_LOCALES[chosenIndex] else Locale("es", "ES")
                val setRes = runCatching { engine.setLanguage(chosenLocale) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                if (setRes == TextToSpeech.LANG_MISSING_DATA || setRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                    return SpanishVoiceAvailability.MISSING_SPANISH_VOICE
                }
                if (installedSpanishVoice != null) {
                    runCatching { engine.voice = installedSpanishVoice }
                }
            }
            return resolved
        }

        fun probeSpanishVoiceAvailability(
            context: Context,
            onResult: (SpanishVoiceAvailability) -> Unit
        ) {
            val appCtx = context.applicationContext
            var engineRef: TextToSpeech? = null
            var syncStatus: Int? = null
            var returned = false
            val finished = java.util.concurrent.atomic.AtomicBoolean(false)

            fun finishProbe(engine: TextToSpeech?, status: Int) {
                if (!finished.compareAndSet(false, true)) {
                    runCatching { engine?.shutdown() }
                    return
                }
                val availability = if (status == TextToSpeech.SUCCESS && engine != null) {
                    configureSpanishEngine(engine)
                } else {
                    SpanishVoiceAvailability.MISSING_SPANISH_VOICE
                }
                runCatching { engine?.shutdown() }
                onResult(availability)
            }

            val created = runCatching {
                TextToSpeech(appCtx) { status ->
                    if (!returned) {
                        syncStatus = status
                    } else {
                        val engine = engineRef
                        engineRef = null
                        finishProbe(engine, status)
                    }
                }
            }.getOrNull()

            returned = true
            if (created == null) {
                finishProbe(null, TextToSpeech.ERROR)
            } else {
                val immediateStatus = syncStatus
                if (immediateStatus != null) {
                    finishProbe(created, immediateStatus)
                } else {
                    engineRef = created
                }
            }
        }

        fun launchInstallSpanishVoice(context: Context) {
            val installIntent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launchedInstall = runCatching { context.startActivity(installIntent) }.isSuccess
            if (!launchedInstall) {
                runCatching {
                    context.startActivity(
                        Intent("com.android.settings.TTS_SETTINGS").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }
        }
    }
}
