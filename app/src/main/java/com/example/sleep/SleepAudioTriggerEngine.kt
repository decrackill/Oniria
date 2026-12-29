package com.example.sleep

import com.example.domain.model.SleepMonitorSensitivity
import com.example.domain.model.SleepSoundMonitorConfig
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.ArrayDeque
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class CompletedAudioClip(
    val samples: ShortArray,
    val sampleRate: Int,
    val durationSeconds: Int,
    val peakDb: Float,
    val triggeredAtMillis: Long,
    val mergedEventsCount: Int = 1
)

data class AudioFrameMetrics(
    val currentDb: Double,
    val noiseFloorDb: Double,
    val isCapturingClip: Boolean,
    val completedClip: CompletedAudioClip? = null,
    val wasDiscardedAsNoise: Boolean = false,
    val clipsInLastHour: Int = 0,
    val discardedNoiseCount: Int = 0,
    val isRateLimited: Boolean = false
)

/**
 * In-memory adaptive trigger engine with:
 * - 3-second PCM16 pre-roll ring buffer (never writes audio continuously to disk).
 * - 60-second rolling background floor (30th percentile) so constant noises (fan, street, AC)
 *   adapt cleanly instead of freezing the floor and firing continuously.
 * - Minimum event duration (default 0.5 s = 5 frames of 100 ms).
 * - Consecutive event merging inside a bounded clip window (up to [maxMergedClipSeconds]).
 * - Minimum pause between emitted clips (default 20 s) and max clips per hour cap (default 12/h).
 * - Rejection of pure silence or flat constant-envelope noise clips.
 */
class SleepAudioTriggerEngine(
    private val sampleRate: Int = SAMPLE_RATE_HZ,
    private val preRollSeconds: Int = SleepSoundMonitorConfig.PRE_ROLL_SECONDS,
    clipDurationSeconds: Int = SleepSoundMonitorConfig.DEFAULT_CLIP_DURATION_SECONDS,
    private var sensitivity: SleepMonitorSensitivity = SleepMonitorSensitivity.MEDIUM,
    private val requiredTriggerFrames: Int = DEFAULT_REQUIRED_TRIGGER_FRAMES,
    private val warmupFrames: Int = DEFAULT_WARMUP_FRAMES,
    private val cooldownFramesAfterClip: Int = DEFAULT_COOLDOWN_FRAMES,
    backgroundWindowSeconds: Int = DEFAULT_BACKGROUND_WINDOW_SECONDS,
    minPauseBetweenClipsSeconds: Int = SleepSoundMonitorConfig.DEFAULT_MIN_PAUSE_SECONDS,
    maxClipsPerHour: Int = SleepSoundMonitorConfig.DEFAULT_MAX_CLIPS_PER_HOUR,
    maxMergedClipSeconds: Int = SleepSoundMonitorConfig.DEFAULT_MAX_MERGED_CLIP_SECONDS,
    private val discardConstantNoise: Boolean = true
) {
    private var clipDurationSeconds: Int = clipDurationSeconds.coerceIn(
        SleepSoundMonitorConfig.MIN_CLIP_DURATION_SECONDS,
        SleepSoundMonitorConfig.MAX_CLIP_DURATION_SECONDS
    )
    private var minPauseBetweenClipsMs: Long = minPauseBetweenClipsSeconds.coerceIn(
        SleepSoundMonitorConfig.MIN_PAUSE_SECONDS,
        SleepSoundMonitorConfig.MAX_PAUSE_SECONDS
    ) * 1_000L
    private var maxClipsPerHour: Int = maxClipsPerHour.coerceIn(
        SleepSoundMonitorConfig.MIN_CLIPS_PER_HOUR,
        SleepSoundMonitorConfig.MAX_CLIPS_PER_HOUR
    )
    private var maxMergedClipSeconds: Int = maxMergedClipSeconds.coerceAtLeast(this.clipDurationSeconds)
        .coerceAtMost(SleepSoundMonitorConfig.MAX_MERGED_CLIP_SECONDS)

    private val preRollCapacity: Int = preRollSeconds.coerceAtLeast(1) * sampleRate
    private val preRollBuffer = ShortArray(preRollCapacity)
    private var preRollWriteIndex = 0
    private var preRollFilled = 0

    // 60-second rolling background window (100 ms per frame -> 600 frames)
    private val backgroundCapacity: Int = (backgroundWindowSeconds.coerceIn(5, 180) * FRAMES_PER_SECOND)
    private val backgroundDbWindow = DoubleArray(backgroundCapacity)
    private var backgroundWriteIndex = 0
    private var backgroundFilled = 0

    private var framesProcessed = 0
    private var consecutiveExceedFrames = 0
    private var cooldownRemainingFrames = 0
    private var lastClipCompletedAtMillis = Long.MIN_VALUE

    private val clipTimestampsLastHour = ArrayDeque<Long>()
    private var discardedNoiseCount = 0

    private var floorInitialized = false
    private var noiseFloorDb = -62.0

    private var isCapturing = false
    private var captureBuffer = ShortArray(0)
    private var captureCount = 0
    private var captureTargetSamples = 0
    private var capturePeakDb = -90.0
    private var captureTriggeredAtMillis = 0L
    private var captureTriggerFloorDb = -62.0
    private var sawQuietInsideCapture = false
    private var quietFramesInsideCapture = 0
    private var mergeExceedFrames = 0
    private var mergedEventsCount = 1

    fun updateSettings(
        sensitivity: SleepMonitorSensitivity,
        clipDurationSeconds: Int,
        minPauseBetweenClipsSeconds: Int? = null,
        maxClipsPerHour: Int? = null,
        maxMergedClipSeconds: Int? = null
    ) {
        this.sensitivity = sensitivity
        this.clipDurationSeconds = clipDurationSeconds.coerceIn(
            SleepSoundMonitorConfig.MIN_CLIP_DURATION_SECONDS,
            SleepSoundMonitorConfig.MAX_CLIP_DURATION_SECONDS
        )
        if (minPauseBetweenClipsSeconds != null) {
            this.minPauseBetweenClipsMs = minPauseBetweenClipsSeconds.coerceIn(
                SleepSoundMonitorConfig.MIN_PAUSE_SECONDS,
                SleepSoundMonitorConfig.MAX_PAUSE_SECONDS
            ) * 1_000L
        }
        if (maxClipsPerHour != null) {
            this.maxClipsPerHour = maxClipsPerHour.coerceIn(
                SleepSoundMonitorConfig.MIN_CLIPS_PER_HOUR,
                SleepSoundMonitorConfig.MAX_CLIPS_PER_HOUR
            )
        }
        if (maxMergedClipSeconds != null) {
            this.maxMergedClipSeconds = maxMergedClipSeconds
                .coerceAtLeast(this.clipDurationSeconds)
                .coerceAtMost(SleepSoundMonitorConfig.MAX_MERGED_CLIP_SECONDS)
        }
    }

    fun currentNoiseFloorDb(): Double = noiseFloorDb

    fun isCapturingClip(): Boolean = isCapturing

    @Synchronized
    fun clipsInLastHour(nowMillis: Long = System.currentTimeMillis()): Int {
        pruneOldClipTimestamps(nowMillis)
        return clipTimestampsLastHour.size
    }

    fun discardedNoiseClipsCount(): Int = discardedNoiseCount

    /**
     * Immediately discards any clip capture in progress and clears the 3-second pre-roll buffer
     * so alarm, dictation, or app playback audio is never saved as a sleep sound event.
     */
    @Synchronized
    fun discardActiveCapture() {
        isCapturing = false
        captureBuffer = ShortArray(0)
        captureCount = 0
        captureTargetSamples = 0
        capturePeakDb = -90.0
        captureTriggeredAtMillis = 0L
        consecutiveExceedFrames = 0
        sawQuietInsideCapture = false
        quietFramesInsideCapture = 0
        mergeExceedFrames = 0
        mergedEventsCount = 1
        preRollWriteIndex = 0
        preRollFilled = 0
        preRollBuffer.fill(0)
        cooldownRemainingFrames = cooldownFramesAfterClip
    }

    @Synchronized
    fun processChunk(
        samples: ShortArray,
        sampleCount: Int = samples.size,
        nowMillis: Long = System.currentTimeMillis()
    ): AudioFrameMetrics {
        if (sampleCount <= 0) {
            return AudioFrameMetrics(
                currentDb = -90.0,
                noiseFloorDb = noiseFloorDb,
                isCapturingClip = isCapturing,
                completedClip = null,
                clipsInLastHour = clipsInLastHour(nowMillis),
                discardedNoiseCount = discardedNoiseCount
            )
        }

        val frameSize = (sampleRate / FRAMES_PER_SECOND).coerceAtLeast(160) // 100 ms sub-frames
        var offset = 0
        var lastMetrics = AudioFrameMetrics(
            currentDb = -90.0,
            noiseFloorDb = noiseFloorDb,
            isCapturingClip = isCapturing,
            completedClip = null,
            clipsInLastHour = clipsInLastHour(nowMillis),
            discardedNoiseCount = discardedNoiseCount
        )

        while (offset < sampleCount) {
            val len = minOf(frameSize, sampleCount - offset)
            val subFrame = if (offset == 0 && len == samples.size) {
                samples
            } else {
                samples.copyOfRange(offset, offset + len)
            }
            val frameTimestamp = nowMillis + ((offset.toLong() * 1_000L) / sampleRate.toLong())
            val stepResult = processSubFrame(subFrame, frameTimestamp)
            lastMetrics = if (stepResult.completedClip != null || stepResult.wasDiscardedAsNoise) {
                stepResult
            } else {
                stepResult.copy(
                    completedClip = lastMetrics.completedClip,
                    wasDiscardedAsNoise = lastMetrics.wasDiscardedAsNoise
                )
            }
            offset += len
        }
        return lastMetrics
    }

    private fun processSubFrame(
        frame: ShortArray,
        nowMillis: Long
    ): AudioFrameMetrics {
        val db = calculateFrameDb(frame)
        framesProcessed++
        recordBackgroundSample(db)
        pruneOldClipTimestamps(nowMillis)

        // Update 60-second rolling percentile noise floor regularly even during loud noise
        if (!floorInitialized) {
            noiseFloorDb = db
            floorInitialized = true
        } else if (framesProcessed <= warmupFrames || framesProcessed % FLOOR_UPDATE_INTERVAL_FRAMES == 0) {
            noiseFloorDb = computeRollingBackgroundFloorDb()
        }

        if (isCapturing) {
            capturePeakDb = max(capturePeakDb, db)

            // Detect quiet gap followed by a new sound onset -> coalesce/merge into this single clip
            val quietThresholdDb = captureTriggerFloorDb + sensitivity.marginDb * 0.55
            val reTriggerThresholdDb = max(
                captureTriggerFloorDb + sensitivity.marginDb,
                sensitivity.minTriggerDb
            )
            if (db < quietThresholdDb) {
                quietFramesInsideCapture++
                if (quietFramesInsideCapture >= QUIET_GAP_FRAMES_FOR_MERGE) {
                    sawQuietInsideCapture = true
                }
                mergeExceedFrames = 0
            } else if (sawQuietInsideCapture && db >= reTriggerThresholdDb) {
                mergeExceedFrames++
                if (mergeExceedFrames >= MERGE_TRIGGER_FRAMES) {
                    extendCaptureForMergedEvent()
                    sawQuietInsideCapture = false
                    quietFramesInsideCapture = 0
                    mergeExceedFrames = 0
                    mergedEventsCount++
                }
            } else {
                quietFramesInsideCapture = 0
            }

            val remainingSpace = captureTargetSamples - captureCount
            val toCopy = minOf(frame.size, remainingSpace.coerceAtLeast(0))
            if (toCopy > 0) {
                System.arraycopy(frame, 0, captureBuffer, captureCount, toCopy)
                captureCount += toCopy
            }

            var completed: CompletedAudioClip? = null
            var discardedAsNoise = false
            if (captureCount >= captureTargetSamples) {
                val clipSamples = if (captureCount == captureBuffer.size) {
                    captureBuffer
                } else {
                    captureBuffer.copyOf(captureCount)
                }

                val isConstantOrSilence = discardConstantNoise &&
                    isLikelyConstantNoiseOrSilence(
                        samples = clipSamples,
                        sampleRate = sampleRate
                    )

                if (isConstantOrSilence) {
                    discardedNoiseCount++
                    discardedAsNoise = true
                } else {
                    val computedDurationSec = ceil(clipSamples.size.toDouble() / sampleRate.toDouble())
                        .toInt()
                        .coerceAtLeast(1)
                    completed = CompletedAudioClip(
                        samples = clipSamples,
                        sampleRate = sampleRate,
                        durationSeconds = computedDurationSec,
                        peakDb = capturePeakDb.toFloat(),
                        triggeredAtMillis = captureTriggeredAtMillis,
                        mergedEventsCount = mergedEventsCount
                    )
                    clipTimestampsLastHour.addLast(nowMillis)
                    lastClipCompletedAtMillis = nowMillis
                }
                resetCaptureState()
                cooldownRemainingFrames = cooldownFramesAfterClip
            }

            return AudioFrameMetrics(
                currentDb = db,
                noiseFloorDb = noiseFloorDb,
                isCapturingClip = isCapturing,
                completedClip = completed,
                wasDiscardedAsNoise = discardedAsNoise,
                clipsInLastHour = clipTimestampsLastHour.size,
                discardedNoiseCount = discardedNoiseCount
            )
        }

        pushToPreRoll(frame)

        if (cooldownRemainingFrames > 0) {
            cooldownRemainingFrames--
            consecutiveExceedFrames = 0
            return AudioFrameMetrics(
                currentDb = db,
                noiseFloorDb = noiseFloorDb,
                isCapturingClip = false,
                completedClip = null,
                clipsInLastHour = clipTimestampsLastHour.size,
                discardedNoiseCount = discardedNoiseCount
            )
        }

        // Enforce minimum pause between emitted clips (wall-clock)
        if (lastClipCompletedAtMillis != Long.MIN_VALUE &&
            nowMillis >= lastClipCompletedAtMillis &&
            (nowMillis - lastClipCompletedAtMillis) < minPauseBetweenClipsMs
        ) {
            consecutiveExceedFrames = 0
            return AudioFrameMetrics(
                currentDb = db,
                noiseFloorDb = noiseFloorDb,
                isCapturingClip = false,
                completedClip = null,
                clipsInLastHour = clipTimestampsLastHour.size,
                discardedNoiseCount = discardedNoiseCount
            )
        }

        // Enforce maximum clips per hour cap
        val isRateLimited = clipTimestampsLastHour.size >= maxClipsPerHour
        if (isRateLimited) {
            consecutiveExceedFrames = 0
            return AudioFrameMetrics(
                currentDb = db,
                noiseFloorDb = noiseFloorDb,
                isCapturingClip = false,
                completedClip = null,
                clipsInLastHour = clipTimestampsLastHour.size,
                discardedNoiseCount = discardedNoiseCount,
                isRateLimited = true
            )
        }

        val deltaDb = db - noiseFloorDb
        val exceedsMargin = framesProcessed > warmupFrames &&
            deltaDb >= sensitivity.marginDb &&
            db >= sensitivity.minTriggerDb

        if (exceedsMargin) {
            consecutiveExceedFrames++
            if (consecutiveExceedFrames >= requiredTriggerFrames) {
                beginCapture(nowMillis, db)
            }
        } else {
            consecutiveExceedFrames = 0
        }

        return AudioFrameMetrics(
            currentDb = db,
            noiseFloorDb = noiseFloorDb,
            isCapturingClip = isCapturing,
            completedClip = null,
            clipsInLastHour = clipTimestampsLastHour.size,
            discardedNoiseCount = discardedNoiseCount
        )
    }

    private fun recordBackgroundSample(db: Double) {
        backgroundDbWindow[backgroundWriteIndex] = db
        backgroundWriteIndex = (backgroundWriteIndex + 1) % backgroundCapacity
        if (backgroundFilled < backgroundCapacity) {
            backgroundFilled++
        }
    }

    /**
     * Returns the 30th percentile of the last 60 seconds of frame levels.
     * Robust against short loud spikes (they sit in the upper percentiles) while smoothly tracking
     * sustained constant noise (fans, AC, street hum) so it stops triggering continuously.
     */
    private fun computeRollingBackgroundFloorDb(): Double {
        if (backgroundFilled == 0) return noiseFloorDb
        val snapshot = DoubleArray(backgroundFilled)
        System.arraycopy(backgroundDbWindow, 0, snapshot, 0, backgroundFilled)
        snapshot.sort()
        val idx = ((snapshot.size - 1) * BACKGROUND_PERCENTILE).toInt()
            .coerceIn(0, snapshot.size - 1)
        return snapshot[idx]
    }

    private fun pruneOldClipTimestamps(nowMillis: Long) {
        val cutoff = nowMillis - ONE_HOUR_MS
        while (clipTimestampsLastHour.isNotEmpty() && clipTimestampsLastHour.first() < cutoff) {
            clipTimestampsLastHour.removeFirst()
        }
    }

    private fun beginCapture(nowMillis: Long, initialPeakDb: Double) {
        val baseSamples = (clipDurationSeconds * sampleRate).coerceAtLeast(preRollCapacity + sampleRate)
        val maxSamples = (maxMergedClipSeconds * sampleRate).coerceAtLeast(baseSamples)
        captureBuffer = ShortArray(baseSamples)
        captureTargetSamples = baseSamples
        val preRollSnapshot = drainPreRollSnapshot()
        val copyPreRoll = minOf(preRollSnapshot.size, baseSamples)
        System.arraycopy(preRollSnapshot, preRollSnapshot.size - copyPreRoll, captureBuffer, 0, copyPreRoll)
        captureCount = copyPreRoll
        capturePeakDb = initialPeakDb
        captureTriggeredAtMillis = nowMillis
        captureTriggerFloorDb = noiseFloorDb
        consecutiveExceedFrames = 0
        sawQuietInsideCapture = false
        quietFramesInsideCapture = 0
        mergeExceedFrames = 0
        mergedEventsCount = 1
        isCapturing = true
        // Keep maxSamples accessible during extensions
        if (captureBuffer.size > maxSamples) {
            captureTargetSamples = maxSamples
        }
    }

    private fun extendCaptureForMergedEvent() {
        val maxSamples = (maxMergedClipSeconds * sampleRate).coerceAtLeast(clipDurationSeconds * sampleRate)
        val extensionSamples = MERGE_POST_ROLL_SECONDS * sampleRate
        val desiredTarget = minOf(maxSamples, captureCount + extensionSamples)
        if (desiredTarget <= captureTargetSamples) return
        if (desiredTarget > captureBuffer.size) {
            val grown = ShortArray(desiredTarget)
            System.arraycopy(captureBuffer, 0, grown, 0, captureCount)
            captureBuffer = grown
        }
        captureTargetSamples = desiredTarget
    }

    private fun resetCaptureState() {
        isCapturing = false
        captureBuffer = ShortArray(0)
        captureCount = 0
        captureTargetSamples = 0
        sawQuietInsideCapture = false
        quietFramesInsideCapture = 0
        mergeExceedFrames = 0
        mergedEventsCount = 1
        preRollWriteIndex = 0
        preRollFilled = 0
    }

    private fun pushToPreRoll(frame: ShortArray) {
        for (sample in frame) {
            preRollBuffer[preRollWriteIndex] = sample
            preRollWriteIndex = (preRollWriteIndex + 1) % preRollCapacity
            if (preRollFilled < preRollCapacity) {
                preRollFilled++
            }
        }
    }

    private fun drainPreRollSnapshot(): ShortArray {
        val result = ShortArray(preRollFilled)
        if (preRollFilled == 0) return result
        val start = if (preRollFilled < preRollCapacity) 0 else preRollWriteIndex
        val firstPart = minOf(preRollFilled, preRollCapacity - start)
        System.arraycopy(preRollBuffer, start, result, 0, firstPart)
        val secondPart = preRollFilled - firstPart
        if (secondPart > 0) {
            System.arraycopy(preRollBuffer, 0, result, firstPart, secondPart)
        }
        return result
    }

    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val FRAMES_PER_SECOND = 10
        const val DEFAULT_BACKGROUND_WINDOW_SECONDS = 60
        const val DEFAULT_REQUIRED_TRIGGER_FRAMES = 5 // 0.5 s minimum event duration
        const val DEFAULT_WARMUP_FRAMES = 10 // 1.0 s initial stabilization
        const val DEFAULT_COOLDOWN_FRAMES = 15 // 1.5 s frame guard fallback
        const val MERGE_POST_ROLL_SECONDS = 5
        private const val FLOOR_UPDATE_INTERVAL_FRAMES = 5
        private const val BACKGROUND_PERCENTILE = 0.30
        private const val QUIET_GAP_FRAMES_FOR_MERGE = 3 // 0.3 s quiet gap marks distinct event
        private const val MERGE_TRIGGER_FRAMES = 2 // 0.2 s new burst extends current clip
        private const val ONE_HOUR_MS = 3_600_000L

        const val SILENCE_MAX_DB = -52.0
        const val CONSTANT_NOISE_MIN_RANGE_DB = 6.0
        const val CONSTANT_NOISE_MAX_STD_DB = 2.2

        fun calculateFrameDb(frame: ShortArray): Double {
            if (frame.isEmpty()) return -90.0
            var sumSq = 0.0
            for (s in frame) {
                val normalized = s / 32768.0
                sumSq += normalized * normalized
            }
            val rms = sqrt(sumSq / frame.size)
            return if (rms <= 1e-5) -90.0 else 20.0 * log10(rms)
        }

        /**
         * Returns true if the audio clip is essentially pure silence or a steady constant-level
         * background sound (e.g., fan, AC hum, steady street traffic) with minimal dynamic contrast.
         */
        fun isLikelyConstantNoiseOrSilence(
            samples: ShortArray,
            sampleRate: Int = SAMPLE_RATE_HZ,
            silenceMaxDb: Double = SILENCE_MAX_DB,
            minDynamicRangeDb: Double = CONSTANT_NOISE_MIN_RANGE_DB,
            maxStdDevDb: Double = CONSTANT_NOISE_MAX_STD_DB
        ): Boolean {
            if (samples.isEmpty()) return true
            val frameSize = (sampleRate / FRAMES_PER_SECOND).coerceAtLeast(160)
            val frameCount = (samples.size + frameSize - 1) / frameSize
            if (frameCount < 2) {
                return calculateFrameDb(samples) < silenceMaxDb
            }
            val dbValues = DoubleArray(frameCount)
            var sum = 0.0
            var maxDb = -90.0
            var idx = 0
            var offset = 0
            while (offset < samples.size && idx < frameCount) {
                val end = minOf(offset + frameSize, samples.size)
                var sumSq = 0.0
                for (i in offset until end) {
                    val norm = samples[i] / 32768.0
                    sumSq += norm * norm
                }
                val rms = sqrt(sumSq / (end - offset))
                val db = if (rms <= 1e-5) -90.0 else 20.0 * log10(rms)
                dbValues[idx] = db
                sum += db
                if (db > maxDb) maxDb = db
                idx++
                offset = end
            }

            if (maxDb < silenceMaxDb) return true

            val mean = sum / idx
            var varSum = 0.0
            for (i in 0 until idx) {
                val diff = dbValues[i] - mean
                varSum += diff * diff
            }
            val stdDev = sqrt(varSum / idx)

            val sorted = dbValues.copyOf(idx)
            sorted.sort()
            val p10 = sorted[((idx - 1) * 0.10).toInt().coerceIn(0, idx - 1)]
            val p95 = sorted[((idx - 1) * 0.95).toInt().coerceIn(0, idx - 1)]
            val dynamicRange = p95 - p10

            return dynamicRange < minDynamicRangeDb && stdDev < maxStdDevDb
        }
    }
}

object WavFileCodec {

    fun writePcm16Mono(
        file: File,
        samples: ShortArray,
        sampleRate: Int = SleepAudioTriggerEngine.SAMPLE_RATE_HZ
    ) {
        file.parentFile?.mkdirs()
        val dataSize = samples.size * 2
        val totalSize = 36 + dataSize
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM fmt chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2) // Byte rate
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) {
            pcmBytes.putShort(s)
        }

        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(pcmBytes.array())
        }
    }

    fun readPcm16Mono(file: File): ShortArray? {
        if (!file.exists() || file.length() < 44L) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        if (bytes.size < 44) return null
        val header = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        if (header != "RIFF" || wave != "WAVE") return null

        val dataOffset = 44
        val sampleCount = (bytes.size - dataOffset) / 2
        if (sampleCount <= 0) return null
        val buf = ByteBuffer.wrap(bytes, dataOffset, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        return ShortArray(sampleCount) { buf.short }
    }
}
