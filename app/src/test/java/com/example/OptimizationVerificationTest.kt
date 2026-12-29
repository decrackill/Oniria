package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DreamDatabase
import com.example.data.remote.HttpDreamRemoteDataSource
import com.example.data.repository.OfflineFirstDreamRepository
import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.Dream
import com.example.domain.model.DreamType
import com.example.domain.model.ThirdEyeBackdropMix
import com.example.domain.model.ThirdEyeFrequency
import com.example.meditation.MeditationAudioEngine
import com.example.ui.util.dayKeyFromMillis
import com.example.ui.util.formatDreamCardDate
import com.example.ui.util.formatShortDate
import com.example.ui.util.formatTimeOnly
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OptimizationVerificationTest {

    private lateinit var database: DreamDatabase
    private lateinit var repository: OfflineFirstDreamRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = OfflineFirstDreamRepository(
            dreamDao = database.dreamDao(),
            dreamDraftDao = database.dreamDraftDao(),
            remoteDataSource = HttpDreamRemoteDataSource()
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `computeSuggestions extracts sorted distinct metadata without extra DB query`() {
        val dreams = listOf(
            Dream(
                id = "1",
                titulo = "Sueño 1",
                relato = "Relato 1",
                etiquetas = listOf("agua", "Lucidez", "agua"),
                personas = listOf("Ana", "Luis"),
                lugares = listOf("Playa", "Bosque")
            ),
            Dream(
                id = "2",
                titulo = "Sueño 2",
                relato = "Relato 2",
                etiquetas = listOf("cielo", "Lucidez"),
                personas = listOf("ana", "Carlos"),
                lugares = listOf("Ciudad", "bosque")
            )
        )

        val suggestions = OfflineFirstDreamRepository.computeSuggestions(dreams)
        assertEquals(listOf("agua", "Lucidez", "cielo"), suggestions.tags)
        assertEquals(listOf("Ana", "Luis", "Carlos"), suggestions.people)
        assertEquals(listOf("Bosque", "Playa", "Ciudad"), suggestions.places)
    }

    @Test
    fun `batch importDreams preserves newest timestamp and deduplicates`() = runTest {
        val existing = Dream(
            id = "d-1",
            titulo = "Versión local reciente",
            relato = "Relato local",
            tipo = DreamType.LUCIDO,
            updatedAt = 2_000L
        )
        repository.saveDream(existing)
        val savedLocal = repository.getDreamById("d-1")!!

        val staleIncoming = savedLocal.copy(titulo = "Versión vieja", updatedAt = 1_000L)
        val newIncoming = Dream(
            id = "d-2",
            titulo = "Nuevo sueño importado",
            relato = "Relato importado",
            tipo = DreamType.NORMAL,
            updatedAt = savedLocal.updatedAt + 1_000L
        )

        val importResult = repository.importDreams(listOf(staleIncoming, newIncoming))
        assertEquals(1, importResult.insertedCount)
        assertEquals(0, importResult.updatedCount)
        assertEquals(1, importResult.skippedCount)

        val all = repository.observeDreams().first()
        assertEquals(2, all.size)
        assertEquals("Versión local reciente", all.first { it.id == "d-1" }.titulo)
        assertEquals("Nuevo sueño importado", all.first { it.id == "d-2" }.titulo)
    }

    @Test
    fun `thread-local DateFormatting helpers produce consistent values across parallel threads`() = runTest {
        val sampleMillis = 1_760_000_000_000L
        val expectedCard = formatDreamCardDate(sampleMillis)
        val expectedShort = formatShortDate(sampleMillis)
        val expectedTime = formatTimeOnly(sampleMillis)
        val expectedDay = dayKeyFromMillis(sampleMillis)

        val results = (1..16).map {
            async(Dispatchers.Default) {
                assertEquals(expectedCard, formatDreamCardDate(sampleMillis))
                assertEquals(expectedShort, formatShortDate(sampleMillis))
                assertEquals(expectedTime, formatTimeOnly(sampleMillis))
                assertEquals(expectedDay, dayKeyFromMillis(sampleMillis))
                true
            }
        }.awaitAll()

        assertTrue(results.all { it })
    }

    @Test
    fun `MeditationAudioEngine cancels synthesis and releases cleanly across rapid switches`() = runTest {
        val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val engine = MeditationAudioEngine(engineScope)
            engine.startAmbient(AmbientSoundscape.SOFT_RAIN)
            engine.startThirdEyeAudio(
                frequency = ThirdEyeFrequency.BINAURAL_THETA_6,
                backdropMix = ThirdEyeBackdropMix.NIGHT_WAVES,
                volume = 0.25f
            )
            engine.pauseAmbient()
            engine.resumeAmbient()
            engine.setVoiceDucking(true)
            engine.setVoiceDucking(false)
            engine.setLiveVolume(0.4f)
            engine.releaseAll()
            // Calling releaseAll again must be idempotent
            engine.releaseAll()
        } finally {
            engineScope.cancel()
        }
    }
}
