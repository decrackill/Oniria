package com.example.meditation

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.ThirdEyeBackdropMix
import com.example.domain.model.ThirdEyeFrequency
import com.example.domain.model.ThirdEyeFrequencyCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin procedural meditation & Third Eye audio synthesizer (offline, copyright-free).
 * Generates Tibetan singing-bowl bells, seamless mono/stereo ambient loops,
 * 432/528/852/963 Hz pure tones, and 200 Hz stereo binaurals (Theta 6 / Alpha 10 / Delta 2 Hz)
 * with smooth fade-in and fade-out envelopes.
 */
class MeditationAudioEngine(
    private val scope: CoroutineScope
) {
    private var ambientTrack: AudioTrack? = null
    private var bellTrack: AudioTrack? = null
    private var bellSynthesisJob: Job? = null
    private var bellCleanupJob: Job? = null
    private var synthesisJob: Job? = null
    private var fadeJob: Job? = null
    private var duckJob: Job? = null
    private var currentVolume: Float = 0f
    private var targetVolume: Float = 0.42f
    private var duckFactor: Float = 1.0f
    private var ambientGeneration: Long = 0L
    private var isAmbientPaused: Boolean = false

    fun playBell(volume: Float = 0.65f) {
        bellSynthesisJob?.cancel()
        bellCleanupJob?.cancel()
        releaseBellTrack()

        bellSynthesisJob = scope.launch {
            val pcm = withContext(Dispatchers.Default) {
                synthesizeBellPcm16()
            }
            if (!isActive) return@launch

            val track = createStaticTrack(
                pcm = pcm,
                channels = 1,
                usage = AudioAttributes.USAGE_MEDIA,
                contentType = AudioAttributes.CONTENT_TYPE_SONIFICATION,
                loop = false
            ) ?: return@launch

            runCatching {
                track.setVolume(volume.coerceIn(0f, 1f))
                track.play()
                bellTrack = track
                bellCleanupJob = scope.launch(Dispatchers.Default) {
                    delay(BELL_DURATION_MS + 400L)
                    releaseBellTrack()
                }
            }.onFailure {
                runCatching { track.release() }
            }
        }
    }

    fun startAmbient(
        soundscape: AmbientSoundscape,
        volume: Float = 0.42f,
        fadeInMs: Long = 2_500L
    ) {
        stopAmbient()
        if (soundscape == AmbientSoundscape.SILENCE) return

        val generation = ambientGeneration
        isAmbientPaused = false
        synthesisJob = scope.launch {
            val pcm = withContext(Dispatchers.Default) {
                synthesizeSoundscapeLoopPcm16(soundscape)
            }
            if (!isActive || generation != ambientGeneration || pcm.isEmpty()) return@launch
            playLoopedPcm(
                pcm = pcm,
                channels = 1,
                desiredVolume = volume,
                fadeInMs = fadeInMs
            )
        }
    }

    fun startThirdEyeAudio(
        frequency: ThirdEyeFrequency,
        backdropMix: ThirdEyeBackdropMix,
        volume: Float,
        fadeInMs: Long = 3_500L
    ) {
        stopAmbient()
        if (frequency == ThirdEyeFrequency.SILENCE && backdropMix == ThirdEyeBackdropMix.NONE) {
            return
        }

        val generation = ambientGeneration
        isAmbientPaused = false
        synthesisJob = scope.launch {
            val stereoPcm = withContext(Dispatchers.Default) {
                synthesizeThirdEyeStereoLoopPcm16(
                    frequency = frequency,
                    backdropMix = backdropMix
                )
            }
            if (!isActive || generation != ambientGeneration || stereoPcm.isEmpty()) return@launch
            playLoopedPcm(
                pcm = stereoPcm,
                channels = 2,
                desiredVolume = volume,
                fadeInMs = fadeInMs
            )
        }
    }

    private fun playLoopedPcm(
        pcm: ShortArray,
        channels: Int,
        desiredVolume: Float,
        fadeInMs: Long
    ) {
        val track = createStaticTrack(
            pcm = pcm,
            channels = channels,
            usage = AudioAttributes.USAGE_MEDIA,
            contentType = AudioAttributes.CONTENT_TYPE_MUSIC,
            loop = true
        ) ?: return

        targetVolume = desiredVolume.coerceIn(0f, 1f)
        currentVolume = if (fadeInMs > 0L) 0.0f else targetVolume

        runCatching {
            applyEffectiveTrackVolume(track)
            ambientTrack = track
            if (!isAmbientPaused) {
                track.play()
                if (fadeInMs > 0L) {
                    rampVolume(from = 0f, to = targetVolume, durationMs = fadeInMs)
                }
            } else {
                track.play()
                track.pause()
            }
        }.onFailure {
            runCatching { track.release() }
            if (ambientTrack === track) {
                ambientTrack = null
            }
        }
    }

    fun setLiveVolume(newVolume: Float) {
        targetVolume = newVolume.coerceIn(0f, 1f)
        if (fadeJob?.isActive == true) {
            fadeJob?.cancel()
        }
        currentVolume = targetVolume
        applyEffectiveTrackVolume(ambientTrack)
    }

    fun setVoiceDucking(ducking: Boolean) {
        val targetDuck = if (ducking) DUCK_MULTIPLIER else 1.0f
        val startDuck = duckFactor
        if (kotlin.math.abs(startDuck - targetDuck) < 0.01f) {
            duckFactor = targetDuck
            applyEffectiveTrackVolume(ambientTrack)
            return
        }

        duckJob?.cancel()
        val durationMs = if (ducking) 200L else 420L
        val steps = if (ducking) 5 else 10
        val stepDelay = (durationMs / steps).coerceAtLeast(25L)
        duckJob = scope.launch {
            for (step in 1..steps) {
                if (!isActive) return@launch
                val progress = step.toFloat() / steps.toFloat()
                duckFactor = (startDuck + (targetDuck - startDuck) * progress).coerceIn(0.15f, 1.0f)
                applyEffectiveTrackVolume(ambientTrack)
                delay(stepDelay)
            }
            duckFactor = targetDuck
            applyEffectiveTrackVolume(ambientTrack)
        }
    }

    private fun applyEffectiveTrackVolume(track: AudioTrack?) {
        val effective = (currentVolume * duckFactor).coerceIn(0f, 1f)
        runCatching {
            track?.setVolume(effective)
        }
    }

    fun fadeOutAmbient(durationMs: Long = 4_500L) {
        val track = ambientTrack ?: return
        val startVol = currentVolume
        if (startVol <= 0.005f || durationMs <= 0L) {
            stopAmbient()
            return
        }
        rampVolume(from = startVol, to = 0f, durationMs = durationMs) {
            if (ambientTrack === track) {
                stopAmbient()
            }
        }
    }

    private fun rampVolume(
        from: Float,
        to: Float,
        durationMs: Long,
        onComplete: (() -> Unit)? = null
    ) {
        fadeJob?.cancel()
        val steps = (durationMs / 100L).toInt().coerceIn(8, 80)
        val stepDelay = (durationMs / steps).coerceAtLeast(30L)
        fadeJob = scope.launch {
            for (step in 1..steps) {
                if (!isActive) return@launch
                val progress = step.toFloat() / steps.toFloat()
                // Cosine ease-in-out curve for gentle audible fade
                val eased = (0.5f - 0.5f * cos(progress * PI.toFloat())).coerceIn(0f, 1f)
                currentVolume = (from + (to - from) * eased).coerceIn(0f, 1f)
                applyEffectiveTrackVolume(ambientTrack)
                delay(stepDelay)
            }
            currentVolume = to.coerceIn(0f, 1f)
            applyEffectiveTrackVolume(ambientTrack)
            onComplete?.invoke()
        }
    }

    fun pauseAmbient() {
        isAmbientPaused = true
        fadeJob?.cancel()
        duckJob?.cancel()
        duckFactor = 1.0f
        runCatching {
            ambientTrack?.let {
                if (it.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    it.pause()
                }
            }
        }
    }

    fun resumeAmbient() {
        isAmbientPaused = false
        val track = ambientTrack ?: return
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PAUSED) {
                track.setVolume(0f)
                track.play()
                rampVolume(from = 0f, to = targetVolume, durationMs = 1_500L)
            }
        }
    }

    fun stopAmbient() {
        ambientGeneration++
        isAmbientPaused = false
        synthesisJob?.cancel()
        synthesisJob = null
        fadeJob?.cancel()
        duckJob?.cancel()
        duckFactor = 1.0f
        currentVolume = 0f
        runCatching {
            ambientTrack?.let {
                if (it.playState != AudioTrack.PLAYSTATE_STOPPED) {
                    it.stop()
                }
                it.release()
            }
        }
        ambientTrack = null
    }

    fun releaseAll() {
        stopAmbient()
        bellSynthesisJob?.cancel()
        bellSynthesisJob = null
        bellCleanupJob?.cancel()
        releaseBellTrack()
    }

    private fun releaseBellTrack() {
        runCatching {
            bellTrack?.let {
                if (it.playState != AudioTrack.PLAYSTATE_STOPPED) {
                    it.stop()
                }
                it.release()
            }
        }
        bellTrack = null
    }

    private fun createStaticTrack(
        pcm: ShortArray,
        channels: Int,
        usage: Int,
        contentType: Int,
        loop: Boolean
    ): AudioTrack? {
        return runCatching {
            val byteSize = pcm.size * 2
            val frameCount = pcm.size / channels.coerceAtLeast(1)
            val channelMask = if (channels >= 2) {
                AudioFormat.CHANNEL_OUT_STEREO
            } else {
                AudioFormat.CHANNEL_OUT_MONO
            }
            val attrs = AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(contentType)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(channelMask)
                .build()
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(byteSize)
                .build().apply {
                    write(pcm, 0, pcm.size)
                    if (loop && frameCount > 0) {
                        setLoopPoints(0, frameCount, -1)
                    }
                }
        }.getOrNull()
    }

    companion object {
        const val SAMPLE_RATE = 22_050
        private const val BELL_DURATION_MS = 3_600L
        private const val DUCK_MULTIPLIER = 0.28f

        fun synthesizeBellPcm16(durationSeconds: Float = 3.6f): ShortArray {
            val totalSamples = (SAMPLE_RATE * durationSeconds).toInt().coerceAtLeast(1)
            val result = ShortArray(totalSamples)
            val twoPi = 2.0 * PI
            val attackSamples = (SAMPLE_RATE * 0.018f).toInt().coerceAtLeast(1)

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                val attack = if (i < attackSamples) {
                    sin((i.toDouble() / attackSamples.toDouble()) * (PI / 2.0))
                } else {
                    1.0
                }
                // Warm 432 Hz singing bowl harmonics with gentle slow beating
                val f1 = sin(twoPi * 432.0 * t) * exp(-t * 1.15) * 0.52
                val fBeat = sin(twoPi * 433.4 * t) * exp(-t * 1.25) * 0.14
                val f2 = sin(twoPi * 648.0 * t) * exp(-t * 1.85) * 0.16
                val f3 = sin(twoPi * 864.0 * t) * exp(-t * 2.40) * 0.12
                val f4 = sin(twoPi * 1296.0 * t) * exp(-t * 3.40) * 0.06

                val tailFade = if (i > totalSamples - 600) {
                    (totalSamples - i).toDouble() / 600.0
                } else {
                    1.0
                }
                val sample = ((f1 + fBeat + f2 + f3 + f4) * attack * tailFade).coerceIn(-0.95, 0.95)
                result[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return result
        }

        fun synthesizeSoundscapeLoopPcm16(soundscape: AmbientSoundscape): ShortArray {
            return when (soundscape) {
                AmbientSoundscape.SILENCE -> ShortArray(0)
                AmbientSoundscape.SOFT_RAIN -> synthesizeSoftRainLoop(loopSeconds = 8)
                AmbientSoundscape.NIGHT_WAVES -> synthesizeNightWavesLoop(loopSeconds = 11)
                AmbientSoundscape.LUNAR_HUM -> synthesizeLunarHumLoop(loopSeconds = 8)
            }
        }

        private fun hasFractionalTarget(frequency: ThirdEyeFrequency): Boolean {
            val baseFrac = kotlin.math.abs(frequency.baseHz - kotlin.math.round(frequency.baseHz)) > 1e-4
            val beatFrac = kotlin.math.abs(frequency.beatHz - kotlin.math.round(frequency.beatHz)) > 1e-4
            return baseFrac || beatFrac
        }

        private fun snapCyclesToLoop(targetHz: Double, loopSeconds: Int): Double {
            if (targetHz <= 0.0 || loopSeconds <= 0) return targetHz
            val cycles = kotlin.math.round(targetHz * loopSeconds.toDouble()).coerceAtLeast(1.0)
            return cycles / loopSeconds.toDouble()
        }

        /**
         * Generates interleaved stereo PCM (Left, Right) for all Meditation sound categories.
         * Phase-aligns periodic cycles to [loopSeconds] (or applies seamless crossfades on acoustic instruments)
         * so loops are click-free and optionally blended with rain or ocean waves.
         */
        fun synthesizeThirdEyeStereoLoopPcm16(
            frequency: ThirdEyeFrequency,
            backdropMix: ThirdEyeBackdropMix
        ): ShortArray {
            if (frequency == ThirdEyeFrequency.SILENCE && backdropMix == ThirdEyeBackdropMix.NONE) {
                return ShortArray(0)
            }

            val loopSeconds = when (backdropMix) {
                ThirdEyeBackdropMix.NONE -> when {
                    frequency.category == ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH -> 10
                    hasFractionalTarget(frequency) -> 10
                    else -> 2
                }
                ThirdEyeBackdropMix.SOFT_RAIN -> 8
                ThirdEyeBackdropMix.NIGHT_WAVES -> 11
            }

            val frames = SAMPLE_RATE * loopSeconds
            val backdropMono = when (backdropMix) {
                ThirdEyeBackdropMix.NONE -> null
                ThirdEyeBackdropMix.SOFT_RAIN -> synthesizeSoftRainLoop(loopSeconds)
                ThirdEyeBackdropMix.NIGHT_WAVES -> synthesizeNightWavesLoop(loopSeconds)
            }

            val twoPi = 2.0 * PI
            val backdropWeight = if (frequency == ThirdEyeFrequency.SILENCE) 0.90 else 0.54
            val out = ShortArray(frames * 2)

            if (frequency.category == ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH) {
                val (instL, instR) = synthesizeInstrumentStereoNormalized(frequency, loopSeconds)
                for (i in 0 until frames) {
                    val ambient = if (backdropMono != null) {
                        (backdropMono[i].toDouble() / Short.MAX_VALUE.toDouble()) * backdropWeight
                    } else {
                        0.0
                    }
                    val mixedL = (instL[i] + ambient).coerceIn(-0.92, 0.92)
                    val mixedR = (instR[i] + ambient).coerceIn(-0.92, 0.92)
                    out[i * 2] = (mixedL * Short.MAX_VALUE).toInt().toShort()
                    out[i * 2 + 1] = (mixedR * Short.MAX_VALUE).toInt().toShort()
                }
                return out
            }

            val leftHz: Double
            val rightHz: Double
            val toneGain: Double

            when (frequency.category) {
                ThirdEyeFrequencyCategory.SILENCE -> {
                    leftHz = 0.0
                    rightHz = 0.0
                    toneGain = 0.0
                }
                ThirdEyeFrequencyCategory.PURE_TONE -> {
                    val snapped = snapCyclesToLoop(frequency.baseHz, loopSeconds)
                    leftHz = snapped
                    rightHz = snapped
                    // Gentle perceptual loudness compensation across low (111 Hz) to high (963 Hz) tones
                    toneGain = when {
                        frequency.baseHz >= 900.0 -> 0.24
                        frequency.baseHz >= 800.0 -> 0.28
                        frequency.baseHz >= 500.0 -> 0.36
                        frequency.baseHz >= 200.0 -> 0.42
                        else -> 0.50
                    }
                }
                ThirdEyeFrequencyCategory.BINAURAL -> {
                    leftHz = snapCyclesToLoop(frequency.baseHz, loopSeconds) // 200 Hz
                    rightHz = snapCyclesToLoop(frequency.baseHz + frequency.beatHz, loopSeconds)
                    toneGain = 0.46
                }
                ThirdEyeFrequencyCategory.INSTRUMENT_SYNTH -> {
                    leftHz = 0.0
                    rightHz = 0.0
                    toneGain = 0.0
                }
            }

            for (i in 0 until frames) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                val toneL = if (leftHz > 0.0) sin(twoPi * leftHz * t) * toneGain else 0.0
                val toneR = if (rightHz > 0.0) sin(twoPi * rightHz * t) * toneGain else 0.0

                val ambient = if (backdropMono != null) {
                    (backdropMono[i].toDouble() / Short.MAX_VALUE.toDouble()) * backdropWeight
                } else {
                    0.0
                }

                val mixedL = (toneL + ambient).coerceIn(-0.92, 0.92)
                val mixedR = (toneR + ambient).coerceIn(-0.92, 0.92)

                out[i * 2] = (mixedL * Short.MAX_VALUE).toInt().toShort()
                out[i * 2 + 1] = (mixedR * Short.MAX_VALUE).toInt().toShort()
            }

            return out
        }

        private fun synthesizeInstrumentStereoNormalized(
            frequency: ThirdEyeFrequency,
            loopSeconds: Int
        ): Pair<DoubleArray, DoubleArray> {
            return when (frequency) {
                ThirdEyeFrequency.CRYSTAL_BOWL -> synthesizeCrystalBowlStereo(loopSeconds)
                ThirdEyeFrequency.TIBETAN_BOWLS -> synthesizeTibetanBowlsStereo(loopSeconds)
                ThirdEyeFrequency.SOFT_GONG -> synthesizeSoftGongStereo(loopSeconds)
                ThirdEyeFrequency.OM_DRONE -> synthesizeOmDroneStereo(loopSeconds)
                ThirdEyeFrequency.HARMONIC_BOWL -> {
                    val mono = synthesizeLunarHumLoop(loopSeconds)
                    val normalized = DoubleArray(mono.size) { idx ->
                        mono[idx].toDouble() / Short.MAX_VALUE.toDouble()
                    }
                    normalized to normalized
                }
                ThirdEyeFrequency.SHAMANIC_DRUM_4HZ -> synthesizeShamanicDrum4HzStereo(loopSeconds)
                ThirdEyeFrequency.WIND_CHIMES -> synthesizeWindChimesStereo(loopSeconds)
                ThirdEyeFrequency.ETHEREAL_ATMOSPHERE -> synthesizeEtherealAtmosphereStereo(loopSeconds)
                else -> {
                    val n = SAMPLE_RATE * loopSeconds
                    DoubleArray(n) to DoubleArray(n)
                }
            }
        }

        private fun synthesizeCrystalBowlStereo(loopSeconds: Int): Pair<DoubleArray, DoubleArray> {
            val n = SAMPLE_RATE * loopSeconds
            val crossfade = SAMPLE_RATE / 2
            val rawL = DoubleArray(n + crossfade)
            val rawR = DoubleArray(n + crossfade)
            val twoPi = 2.0 * PI

            for (i in rawL.indices) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                val swell = 0.68 + 0.32 * sin(twoPi * 0.25 * t)
                val f0 = 288.0
                val p1 = sin(twoPi * f0 * t) * 0.56
                val pBeat = sin(twoPi * (f0 + 1.1) * t) * 0.16
                val pOct = sin(twoPi * (f0 * 2.0) * t) * 0.14
                val pCrystal = sin(twoPi * (f0 * 2.756) * t) * 0.08
                val base = (p1 + pBeat + pOct + pCrystal) * swell * 0.44
                val shimmerPan = sin(twoPi * (f0 + 0.6) * t) * 0.06 * swell
                rawL[i] = (base + shimmerPan).coerceIn(-0.85, 0.85)
                rawR[i] = (base - shimmerPan).coerceIn(-0.85, 0.85)
            }
            return crossfadeToDoubleArray(rawL, n, crossfade) to
                crossfadeToDoubleArray(rawR, n, crossfade)
        }

        private fun synthesizeTibetanBowlsStereo(loopSeconds: Int): Pair<DoubleArray, DoubleArray> {
            val n = SAMPLE_RATE * loopSeconds
            val crossfade = SAMPLE_RATE / 2
            val rawL = DoubleArray(n + crossfade)
            val rawR = DoubleArray(n + crossfade)
            val twoPi = 2.0 * PI

            val strikeInterval = SAMPLE_RATE * 4
            for (i in rawL.indices) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                val strikeIdx = i / strikeInterval
                val localSample = i % strikeInterval
                val localT = localSample.toDouble() / SAMPLE_RATE.toDouble()
                val attack = (1.0 - exp(-localT * 9.0))
                val env = attack * exp(-localT * 0.42)

                // Alternate warm Himalayan bowls (144 Hz & 216 Hz)
                val fBase = if (strikeIdx % 2 == 0) 144.0 else 216.0
                val bowlSig = (
                    sin(twoPi * fBase * t) * 0.54 +
                        sin(twoPi * (fBase + 1.4) * t) * 0.16 +
                        sin(twoPi * (fBase * 2.756) * t) * 0.18 * exp(-localT * 0.65) +
                        sin(twoPi * (fBase * 5.404) * t) * 0.06 * exp(-localT * 1.2)
                    ) * env

                // Warm continuous low singing sustain beneath strikes
                val sustain = (
                    sin(twoPi * 108.0 * t) * 0.22 +
                        sin(twoPi * 162.0 * t) * 0.12
                    ) * (0.75 + 0.25 * sin(twoPi * 0.2 * t))

                val pan = if (strikeIdx % 2 == 0) -0.14 else 0.14
                val sampleL = (sustain + bowlSig * (1.0 - pan)) * 0.42
                val sampleR = (sustain + bowlSig * (1.0 + pan)) * 0.42
                rawL[i] = sampleL.coerceIn(-0.85, 0.85)
                rawR[i] = sampleR.coerceIn(-0.85, 0.85)
            }
            return crossfadeToDoubleArray(rawL, n, crossfade) to
                crossfadeToDoubleArray(rawR, n, crossfade)
        }

        private fun synthesizeSoftGongStereo(loopSeconds: Int): Pair<DoubleArray, DoubleArray> {
            val n = SAMPLE_RATE * loopSeconds
            val crossfade = SAMPLE_RATE / 2
            val rawL = DoubleArray(n + crossfade)
            val rawR = DoubleArray(n + crossfade)
            val twoPi = 2.0 * PI
            val random = Random(44108L)
            var bronzeNoise = 0.0

            val cycleSamples = SAMPLE_RATE * 5
            for (i in rawL.indices) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                val localT = (i % cycleSamples).toDouble() / SAMPLE_RATE.toDouble()
                // Very soft mallet swell: slow 0.7s rise + long velvety bronze decay
                val rise = sin((localT / 1.4).coerceIn(0.0, 1.0) * (PI / 2.0))
                val decay = exp(-localT * 0.34)
                val swell = rise * decay

                val white = random.nextDouble() * 2.0 - 1.0
                bronzeNoise = bronzeNoise * 0.88 + white * 0.12

                val body = (
                    sin(twoPi * 84.0 * t) * 0.56 +
                        sin(twoPi * 118.4 * t) * 0.24 +
                        sin(twoPi * 166.3 * t) * 0.14 +
                        sin(twoPi * 220.9 * t) * 0.08 * exp(-localT * 0.6) +
                        bronzeNoise * 0.06
                    ) * swell

                val floor = sin(twoPi * 84.0 * t) * 0.14
                val stereoDrift = sin(twoPi * 0.35 * t) * 0.05 * swell
                rawL[i] = ((body + floor) * 0.48 + stereoDrift).coerceIn(-0.85, 0.85)
                rawR[i] = ((body + floor) * 0.48 - stereoDrift).coerceIn(-0.85, 0.85)
            }
            return crossfadeToDoubleArray(rawL, n, crossfade) to
                crossfadeToDoubleArray(rawR, n, crossfade)
        }

        private fun synthesizeOmDroneStereo(loopSeconds: Int): Pair<DoubleArray, DoubleArray> {
            val n = SAMPLE_RATE * loopSeconds
            val crossfade = SAMPLE_RATE / 2
            val rawL = DoubleArray(n + crossfade)
            val rawR = DoubleArray(n + crossfade)
            val twoPi = 2.0 * PI

            for (i in rawL.indices) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                // Breath-like vocal swell ~6s cycle + subtle formant vibrato
                val breath = 0.72 + 0.28 * sin(twoPi * 0.16 * t)
                val vib = 0.25 * sin(twoPi * 4.6 * t)
                val f0 = 136.1 + vib
                val voice = (
                    sin(twoPi * f0 * t) * 0.48 +
                        sin(twoPi * (f0 * 1.5) * t) * 0.24 + // Tanpura fifth
                        sin(twoPi * (f0 * 2.0) * t) * 0.20 + // "O" lower formant
                        sin(twoPi * (f0 * 3.0) * t) * 0.12 + // Warm nasal "M" resonance
                        sin(twoPi * (f0 * 4.0) * t) * 0.05
                    ) * breath * 0.44

                val chorusL = sin(twoPi * (136.1 - 0.35) * t) * 0.06
                val chorusR = sin(twoPi * (136.1 + 0.35) * t) * 0.06
                rawL[i] = (voice + chorusL).coerceIn(-0.85, 0.85)
                rawR[i] = (voice + chorusR).coerceIn(-0.85, 0.85)
            }
            return crossfadeToDoubleArray(rawL, n, crossfade) to
                crossfadeToDoubleArray(rawR, n, crossfade)
        }

        private fun synthesizeShamanicDrum4HzStereo(loopSeconds: Int): Pair<DoubleArray, DoubleArray> {
            val n = SAMPLE_RATE * loopSeconds
            val outL = DoubleArray(n)
            val outR = DoubleArray(n)
            val twoPi = 2.0 * PI
            val beatsPerSecond = 4.0
            val samplesPerBeat = SAMPLE_RATE.toDouble() / beatsPerSecond // 250 ms exactly

            for (i in 0 until n) {
                val beatFloat = i.toDouble() / samplesPerBeat
                val beatIdx = beatFloat.toInt()
                val localT = (beatFloat - beatIdx) / beatsPerSecond

                // Subtle organic 4-beat grouping accent without breaking steady 4/sec pulse
                val accent = when (beatIdx % 4) {
                    0 -> 1.0
                    2 -> 0.88
                    else -> 0.78
                }
                // Soft mallet transient + resonant drumhead pitch drop (116 Hz -> 58 Hz)
                val attack = (1.0 - exp(-localT * 180.0))
                val decay = exp(-localT * 21.0)
                val instantHz = 58.0 + 58.0 * exp(-localT * 38.0)
                val phase = twoPi * (58.0 * localT + (58.0 / 38.0) * (1.0 - exp(-localT * 38.0)))
                val skin = sin(phase) * 0.76 + sin(twoPi * (instantHz * 1.55) * localT) * 0.16 * exp(-localT * 36.0)
                val sample = skin * attack * decay * accent * 0.56

                val subtleWidth = sin(twoPi * 68.0 * localT) * 0.03 * decay
                outL[i] = (sample + subtleWidth).coerceIn(-0.88, 0.88)
                outR[i] = (sample - subtleWidth).coerceIn(-0.88, 0.88)
            }
            return outL to outR
        }

        private fun synthesizeWindChimesStereo(loopSeconds: Int): Pair<DoubleArray, DoubleArray> {
            val n = SAMPLE_RATE * loopSeconds
            val crossfade = SAMPLE_RATE / 2
            val rawL = DoubleArray(n + crossfade)
            val rawR = DoubleArray(n + crossfade)
            val twoPi = 2.0 * PI
            val random = Random(519203L)

            val scaleHz = doubleArrayOf(587.33, 659.25, 783.99, 880.0, 987.77, 1174.66)
            data class ActiveChime(val freq: Double, val pan: Double, var ageSamples: Int, val gain: Double)
            val active = mutableListOf<ActiveChime>()
            var breeze = 0.0
            var lowBreeze = 0.0

            for (i in rawL.indices) {
                val white = random.nextDouble() * 2.0 - 1.0
                breeze = breeze * 0.91 + white * 0.09
                lowBreeze = lowBreeze * 0.75 + breeze * 0.25

                if (i % (SAMPLE_RATE / 4) == 0 && random.nextDouble() < 0.65 && active.size < 6) {
                    val f = scaleHz[random.nextInt(scaleHz.size)]
                    val pan = random.nextDouble() * 0.7 - 0.35
                    val g = 0.12 + random.nextDouble() * 0.08
                    active.add(ActiveChime(freq = f, pan = pan, ageSamples = 0, gain = g))
                }

                var chimeL = 0.0
                var chimeR = 0.0
                val iter = active.listIterator()
                while (iter.hasNext()) {
                    val c = iter.next()
                    val tC = c.ageSamples.toDouble() / SAMPLE_RATE.toDouble()
                    val env = (1.0 - exp(-tC * 90.0)) * exp(-tC * 1.45)
                    val tone = (
                        sin(twoPi * c.freq * tC) * 0.72 +
                            sin(twoPi * (c.freq * 2.0) * tC) * 0.20 * exp(-tC * 2.5)
                        ) * env * c.gain
                    chimeL += tone * (0.5 - c.pan * 0.5) * 1.4
                    chimeR += tone * (0.5 + c.pan * 0.5) * 1.4
                    c.ageSamples++
                    if (tC > 2.8) iter.remove()
                }

                val windFloor = lowBreeze * 0.16
                rawL[i] = (chimeL + windFloor).coerceIn(-0.85, 0.85)
                rawR[i] = (chimeR + windFloor).coerceIn(-0.85, 0.85)
            }
            return crossfadeToDoubleArray(rawL, n, crossfade) to
                crossfadeToDoubleArray(rawR, n, crossfade)
        }

        private fun synthesizeEtherealAtmosphereStereo(loopSeconds: Int): Pair<DoubleArray, DoubleArray> {
            val n = SAMPLE_RATE * loopSeconds
            val crossfade = SAMPLE_RATE / 2
            val rawL = DoubleArray(n + crossfade)
            val rawR = DoubleArray(n + crossfade)
            val twoPi = 2.0 * PI
            val notes = doubleArrayOf(146.83, 220.0, 293.66, 329.63, 440.0)
            val weights = doubleArrayOf(0.32, 0.24, 0.20, 0.14, 0.10)

            for (i in rawL.indices) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                val lfo = 0.68 + 0.32 * sin(twoPi * 0.14 * t)
                var sumL = 0.0
                var sumR = 0.0
                for (k in notes.indices) {
                    val f = notes[k]
                    val w = weights[k]
                    val detune = 0.45 + k * 0.12
                    sumL += sin(twoPi * (f - detune) * t) * w
                    sumR += sin(twoPi * (f + detune) * t) * w
                }
                rawL[i] = (sumL * lfo * 0.44).coerceIn(-0.85, 0.85)
                rawR[i] = (sumR * lfo * 0.44).coerceIn(-0.85, 0.85)
            }
            return crossfadeToDoubleArray(rawL, n, crossfade) to
                crossfadeToDoubleArray(rawR, n, crossfade)
        }

        private fun crossfadeToDoubleArray(
            raw: DoubleArray,
            loopLen: Int,
            crossfadeLen: Int
        ): DoubleArray {
            val out = DoubleArray(loopLen)
            for (i in 0 until loopLen) {
                out[i] = if (i < crossfadeLen) {
                    val alpha = i.toDouble() / crossfadeLen.toDouble()
                    (raw[i] * alpha + raw[loopLen + i] * (1.0 - alpha)).coerceIn(-0.92, 0.92)
                } else {
                    raw[i].coerceIn(-0.92, 0.92)
                }
            }
            return out
        }

        private fun synthesizeSoftRainLoop(loopSeconds: Int): ShortArray {
            val n = SAMPLE_RATE * loopSeconds
            val crossfade = SAMPLE_RATE / 2 // 0.5s crossfade for seamless loop
            val raw = DoubleArray(n + crossfade)
            val random = Random(202612L)

            var brown = 0.0
            var lowpass = 0.0
            var dropRemaining = 0
            var dropTotal = 1
            var dropFreq = 1100.0
            var dropAmp = 0.0

            for (i in raw.indices) {
                val white = random.nextDouble() * 2.0 - 1.0
                brown = (brown * 0.93 + white * 0.07).coerceIn(-1.0, 1.0)
                lowpass = lowpass * 0.68 + brown * 0.32

                if (dropRemaining <= 0 && random.nextInt(900) == 0) {
                    dropTotal = (SAMPLE_RATE * 0.028).toInt()
                    dropRemaining = dropTotal
                    dropFreq = 850.0 + random.nextDouble() * 750.0
                    dropAmp = 0.04 + random.nextDouble() * 0.05
                }
                val dropSignal = if (dropRemaining > 0) {
                    val age = (dropTotal - dropRemaining).toDouble()
                    val env = sin(PI * (age / dropTotal.toDouble()))
                    dropRemaining--
                    sin(2.0 * PI * dropFreq * (age / SAMPLE_RATE)) * env * dropAmp
                } else {
                    0.0
                }

                raw[i] = (lowpass * 1.15 + dropSignal).coerceIn(-0.85, 0.85)
            }

            return crossfadeToShortArray(raw, n, crossfade, gain = 0.48)
        }

        private fun synthesizeNightWavesLoop(loopSeconds: Int): ShortArray {
            val n = SAMPLE_RATE * loopSeconds
            val crossfade = SAMPLE_RATE / 2
            val raw = DoubleArray(n + crossfade)
            val random = Random(99114L)

            var brown = 0.0
            var smooth = 0.0
            for (i in raw.indices) {
                val white = random.nextDouble() * 2.0 - 1.0
                brown = (brown * 0.94 + white * 0.06).coerceIn(-1.0, 1.0)
                smooth = smooth * 0.78 + brown * 0.22
                val phase = (i % n).toDouble() / n.toDouble()
                val swell = 0.24 + 0.76 * Math.pow(0.5 - 0.5 * cos(2.0 * PI * phase), 1.35)
                raw[i] = (smooth * 1.55 * swell).coerceIn(-0.88, 0.88)
            }

            return crossfadeToShortArray(raw, n, crossfade, gain = 0.52)
        }

        private fun synthesizeLunarHumLoop(loopSeconds: Int): ShortArray {
            val n = SAMPLE_RATE * loopSeconds
            val out = ShortArray(n)
            val twoPi = 2.0 * PI
            for (i in 0 until n) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                val lfo = 0.78 + 0.22 * sin(twoPi * (t / loopSeconds.toDouble()))
                val s = (
                    sin(twoPi * 108.0 * t) * 0.45 +
                        sin(twoPi * 162.0 * t) * 0.26 +
                        sin(twoPi * 216.0 * t) * 0.18 +
                        sin(twoPi * 324.0 * t) * 0.07
                    ) * lfo * 0.36
                out[i] = (s.coerceIn(-0.9, 0.9) * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        private fun crossfadeToShortArray(
            raw: DoubleArray,
            loopLen: Int,
            crossfadeLen: Int,
            gain: Double
        ): ShortArray {
            val out = ShortArray(loopLen)
            for (i in 0 until loopLen) {
                val sample = if (i < crossfadeLen) {
                    val alpha = i.toDouble() / crossfadeLen.toDouble()
                    raw[i] * alpha + raw[loopLen + i] * (1.0 - alpha)
                } else {
                    raw[i]
                }
                val scaled = (sample * gain).coerceIn(-0.92, 0.92)
                out[i] = (scaled * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }
    }
}
