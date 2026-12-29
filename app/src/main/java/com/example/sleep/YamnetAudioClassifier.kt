package com.example.sleep

import android.content.Context
import com.example.domain.model.SleepSoundCategory
import com.example.domain.model.SleepSoundMonitorConfig
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.Locale

data class YamnetClassificationResult(
    val category: SleepSoundCategory,
    val yamnetLabel: String,
    val confidence: Float
)

interface SleepSoundClassifier {
    fun classifySamples(
        samples: ShortArray,
        sampleRate: Int = SleepAudioTriggerEngine.SAMPLE_RATE_HZ,
        minConfidence: Float = SleepSoundMonitorConfig.DEFAULT_MIN_CONFIDENCE
    ): YamnetClassificationResult
}

object YamnetCategoryMapper {

    fun classifyTopClass(
        label: String,
        confidence: Float,
        minConfidence: Float = SleepSoundMonitorConfig.DEFAULT_MIN_CONFIDENCE
    ): YamnetClassificationResult {
        val cleanLabel = label.trim().ifBlank { "Desconocido" }
        val boundedConfidence = confidence.coerceIn(0f, 1f)
        if (boundedConfidence < minConfidence) {
            return YamnetClassificationResult(
                category = SleepSoundCategory.UNIDENTIFIED,
                yamnetLabel = cleanLabel,
                confidence = boundedConfidence
            )
        }
        return YamnetClassificationResult(
            category = mapLabelToCategory(cleanLabel),
            yamnetLabel = cleanLabel,
            confidence = boundedConfidence
        )
    }

    fun aggregateWindowScores(
        windowScores: List<FloatArray>,
        labels: List<String>,
        minConfidence: Float = SleepSoundMonitorConfig.DEFAULT_MIN_CONFIDENCE
    ): YamnetClassificationResult {
        if (windowScores.isEmpty() || labels.isEmpty()) {
            return YamnetClassificationResult(
                category = SleepSoundCategory.UNIDENTIFIED,
                yamnetLabel = "Sin señal",
                confidence = 0f
            )
        }

        val numClasses = minOf(labels.size, windowScores.first().size)
        if (numClasses == 0) {
            return YamnetClassificationResult(
                category = SleepSoundCategory.UNIDENTIFIED,
                yamnetLabel = "Sin clases",
                confidence = 0f
            )
        }

        // Ignore generic Silence class when checking active event sound unless everything else is near zero,
        // and summarize each class using the mean of its top-k (up to 3) active windows so a short 2-3s event
        // inside a 15s clip is not diluted by surrounding quiet pre/post-roll frames.
        val topK = minOf(3, windowScores.size)
        var bestIdx = -1
        var bestScore = 0f

        for (c in 0 until numClasses) {
            val labelLower = labels[c].lowercase(Locale.ROOT)
            if (labelLower == "silence") continue
            val classValues = FloatArray(windowScores.size) { w -> windowScores[w][c] }
            classValues.sortDescending()
            var sumTop = 0f
            for (k in 0 until topK) {
                sumTop += classValues[k]
            }
            val score = sumTop / topK.toFloat()
            if (score > bestScore) {
                bestScore = score
                bestIdx = c
            }
        }

        if (bestIdx < 0) {
            return YamnetClassificationResult(
                category = SleepSoundCategory.UNIDENTIFIED,
                yamnetLabel = "Silence",
                confidence = 0f
            )
        }

        return classifyTopClass(
            label = labels[bestIdx],
            confidence = bestScore,
            minConfidence = minConfidence
        )
    }

    fun mapLabelToCategory(yamnetLabel: String): SleepSoundCategory {
        val label = yamnetLabel.lowercase(Locale.ROOT)

        // 1. Snoring / breathing
        if (
            containsAny(
                label,
                "snor", "breath", "wheeze", "gasp", "pant", "snort",
                "cough", "sneeze", "sniff", "throat clearing"
            )
        ) {
            return SleepSoundCategory.SNORE_BREATHING
        }

        // 2. Human voice / vocalizations
        if (
            containsAny(
                label,
                "speech", "whisper", "conversation", "narration", "monologue",
                "babbling", "shout", "bellow", "whoop", "yell", "scream",
                "laughter", "giggle", "snicker", "chuckle", "crying", "sobbing",
                "whimper", "wail", "moan", "sigh", "singing", "humming", "groan",
                "grunt", "hubbub", "voice", "chatter", "crowd", "children",
                "hiccup", "burping"
            ) && !label.contains("(dog)")
        ) {
            return SleepSoundCategory.HUMAN_VOICE
        }

        // 3. Animal
        if (
            containsAny(
                label,
                "animal", "dog", "bark", "yip", "howl", "bow-wow", "growling",
                "cat", "purr", "meow", "caterwaul", "livestock", "horse", "cattle",
                "pig", "goat", "sheep", "fowl", "chicken", "rooster", "turkey",
                "duck", "goose", "bird", "chirp", "tweet", "squawk", "pigeon",
                "crow", "owl", "insect", "cricket", "mosquito", "fly", "bee", "frog",
                "wildlife", "rodent", "mouse"
            )
        ) {
            return SleepSoundCategory.ANIMAL
        }

        // 4. Bed / bedding movement (indoor friction, rustle, creak, thump, footsteps)
        if (
            containsAny(
                label,
                "rustle", "creak", "thump", "thud", "scrape", "scratch", "rub",
                "crumpling", "crinkling", "zipper", "shuffle", "footstep",
                "walk", "patter", "knock", "tap", "rattle", "crack", "creaking"
            ) && !label.contains("leaves")
        ) {
            return SleepSoundCategory.BED_MOVEMENT
        }

        // 5. Indistinguishable / ambient noise
        if (
            containsAny(
                label,
                "white noise", "pink noise", "static", "hum", "hiss", "buzz",
                "noise", "rumble", "silence", "inside, small room", "vibration",
                "mains hum", "distortion"
            )
        ) {
            return SleepSoundCategory.INDISTINGUISHABLE
        }

        // 6. External noise (traffic, sirens, doors, weather, alarms, appliances, music, etc.)
        if (
            containsAny(
                label,
                "vehicle", "car", "traffic", "siren", "ambulance", "police",
                "fire engine", "bus", "truck", "motorcycle", "train", "subway",
                "aircraft", "airplane", "helicopter", "horn", "door", "slam",
                "bell", "alarm", "clock", "tick", "telephone", "ringtone",
                "glass", "shatter", "thunder", "wind", "rain", "water",
                "faucet", "toilet", "drill", "saw", "hammer", "construction",
                "explosion", "gunshot", "fireworks", "music", "television", "radio",
                "air conditioning", "fan", "refrigerator", "vacuum", "hair dryer",
                "leaves"
            )
        ) {
            return SleepSoundCategory.EXTERNAL_NOISE
        }

        return SleepSoundCategory.EXTERNAL_NOISE
    }

    fun shouldDiscardAsBackgroundNoise(result: YamnetClassificationResult): Boolean {
        val label = result.yamnetLabel.lowercase(Locale.ROOT).trim()
        if (label == "silence" || label == "sin señal" || label == "sin clases") {
            return true
        }
        if (result.category == SleepSoundCategory.INDISTINGUISHABLE) {
            return true
        }
        return containsAny(
            label,
            "white noise", "pink noise", "static", "mains hum", "hum", "hiss", "buzz",
            "rumble", "inside, small room", "fan", "air conditioning", "refrigerator",
            "vacuum cleaner", "hair dryer"
        )
    }

    private fun containsAny(text: String, vararg needles: String): Boolean {
        return needles.any { text.contains(it) }
    }

    fun parseClassMapCsv(csvText: String): List<String> {
        val result = ArrayList<String>(521)
        csvText.lineSequence().forEachIndexed { idx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || (idx == 0 && line.startsWith("index,", ignoreCase = true))) {
                return@forEachIndexed
            }
            // Format: index,mid,display_name (display_name may be quoted if it contains a comma)
            val firstComma = line.indexOf(',')
            val secondComma = if (firstComma >= 0) line.indexOf(',', firstComma + 1) else -1
            if (secondComma >= 0 && secondComma + 1 < line.length) {
                var displayName = line.substring(secondComma + 1).trim()
                if (displayName.startsWith("\"") && displayName.endsWith("\"") && displayName.length >= 2) {
                    displayName = displayName.substring(1, displayName.length - 1)
                }
                result.add(displayName)
            }
        }
        return result
    }
}

class YamnetAudioClassifier(
    private val context: Context
) : SleepSoundClassifier {

    private var interpreter: Interpreter? = null
    private var classLabels: List<String> = emptyList()
    private var initializationFailed = false

    @Synchronized
    private fun ensureInitialized(): Boolean {
        if (interpreter != null && classLabels.isNotEmpty()) return true
        if (initializationFailed) return false

        return runCatching {
            val csvText = context.assets.open(CLASS_MAP_ASSET)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val labels = YamnetCategoryMapper.parseClassMapCsv(csvText)
            val modelBuffer = loadModelAsset(MODEL_ASSET)
            val options = Interpreter.Options().apply {
                setNumThreads(2)
            }
            val tflite = Interpreter(modelBuffer, options)
            classLabels = labels
            interpreter = tflite
            labels.isNotEmpty()
        }.getOrElse {
            initializationFailed = true
            false
        }
    }

    private fun loadModelAsset(assetName: String): MappedByteBuffer {
        context.assets.openFd(assetName).use { afd ->
            FileInputStream(afd.fileDescriptor).use { fis ->
                return fis.channel.map(
                    FileChannel.MapMode.READ_ONLY,
                    afd.startOffset,
                    afd.declaredLength
                )
            }
        }
    }

    fun classifyWavFile(
        wavFile: File,
        minConfidence: Float = SleepSoundMonitorConfig.DEFAULT_MIN_CONFIDENCE
    ): YamnetClassificationResult {
        val samples = WavFileCodec.readPcm16Mono(wavFile)
            ?: return YamnetClassificationResult(
                category = SleepSoundCategory.UNIDENTIFIED,
                yamnetLabel = "Audio ilegible",
                confidence = 0f
            )
        return classifySamples(
            samples = samples,
            sampleRate = SleepAudioTriggerEngine.SAMPLE_RATE_HZ,
            minConfidence = minConfidence
        )
    }

    override fun classifySamples(
        samples: ShortArray,
        sampleRate: Int,
        minConfidence: Float
    ): YamnetClassificationResult {
        if (samples.isEmpty()) {
            return YamnetClassificationResult(
                category = SleepSoundCategory.UNIDENTIFIED,
                yamnetLabel = "Sin señal",
                confidence = 0f
            )
        }
        if (!ensureInitialized()) {
            return YamnetClassificationResult(
                category = SleepSoundCategory.UNIDENTIFIED,
                yamnetLabel = "Clasificador local no disponible",
                confidence = 0f
            )
        }

        val tflite = interpreter ?: return YamnetClassificationResult(
            category = SleepSoundCategory.UNIDENTIFIED,
            yamnetLabel = "Sin intérprete",
            confidence = 0f
        )

        return runCatching {
            val windowSize = YAMNET_WINDOW_SAMPLES
            val hopSize = YAMNET_HOP_SAMPLES
            val inputTensor = tflite.getInputTensor(0)
            val inputShape = inputTensor.shape()
            val expectedInputLen = inputShape.lastOrNull()?.takeIf { it > 0 } ?: windowSize
            val effectiveWindow = expectedInputLen
            val is2DInput = inputShape.size >= 2

            val outputShape = tflite.getOutputTensor(0).shape()
            val numClasses = outputShape.lastOrNull()?.takeIf { it > 0 } ?: classLabels.size

            val windowScores = ArrayList<FloatArray>()
            var offset = 0
            while (offset < samples.size) {
                val windowFloats = FloatArray(effectiveWindow)
                val available = minOf(effectiveWindow, samples.size - offset)
                for (i in 0 until available) {
                    windowFloats[i] = (samples[offset + i] / 32768f).coerceIn(-1f, 1f)
                }

                val inputObj: Any = if (is2DInput) arrayOf(windowFloats) else windowFloats
                val outShape = tflite.getOutputTensor(0).shape()
                val scoresRow = if (outShape.size <= 1) {
                    val out1D = FloatArray(numClasses)
                    tflite.run(inputObj, out1D)
                    out1D
                } else {
                    val rows = outShape[0].coerceAtLeast(1)
                    val out2D = Array(rows) { FloatArray(numClasses) }
                    tflite.run(inputObj, out2D)
                    out2D[0]
                }
                windowScores.add(scoresRow)

                if (offset + effectiveWindow >= samples.size) break
                offset += hopSize
            }

            YamnetCategoryMapper.aggregateWindowScores(
                windowScores = windowScores,
                labels = classLabels,
                minConfidence = minConfidence
            )
        }.getOrElse {
            YamnetClassificationResult(
                category = SleepSoundCategory.UNIDENTIFIED,
                yamnetLabel = "Error de clasificación",
                confidence = 0f
            )
        }
    }

    @Synchronized
    fun close() {
        runCatching { interpreter?.close() }
        interpreter = null
    }

    companion object {
        const val MODEL_ASSET = "yamnet.tflite"
        const val CLASS_MAP_ASSET = "yamnet_class_map.csv"
        const val YAMNET_WINDOW_SAMPLES = 15_600 // 0.975 s at 16 kHz
        const val YAMNET_HOP_SAMPLES = 7_800
    }
}
