package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.LucidBootReceiver
import com.example.alarm.RealityCheckReceiver
import com.example.alarm.RealityCheckScheduler
import com.example.data.local.DreamDatabase
import com.example.data.local.DreamEntity
import com.example.data.local.MeditationSessionEntity
import com.example.data.local.OniriaFullBackupManager
import com.example.data.local.toEntity
import com.example.data.preferences.LucidNightRepository
import com.example.data.preferences.RealityCheckRepository
import com.example.data.preferences.SettingsRepository
import com.example.data.remote.ConnectionTestResult
import com.example.data.repository.DreamRepository
import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.Dream
import com.example.domain.model.DreamDraft
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamSuggestions
import com.example.domain.model.DreamType
import com.example.domain.model.ImportResult
import com.example.domain.model.LucidMorningRecord
import com.example.domain.model.LucidNightConfig
import com.example.domain.model.LucidNightPlanner
import com.example.domain.model.LucidNightSession
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSessionRecord
import com.example.domain.model.RealityCheckAwareness
import com.example.domain.model.RealityCheckConfig
import com.example.domain.model.RealityCheckDefaults
import com.example.domain.model.RealityCheckLog
import com.example.domain.model.RealityCheckPlanner
import com.example.domain.model.SyncResult
import com.example.ui.editor.DreamEditorScreen
import com.example.ui.editor.DreamEditorUiState
import com.example.ui.editor.DreamEditorViewModel
import com.example.ui.lucid.RealityCheckPromptScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsUiState
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.OniriaTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Calendar
import java.util.zip.ZipInputStream
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RealityCheckAndBackupTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: DreamDatabase

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            RealityCheckRepository(app, db.realityCheckDao()).resetChallengesToDefaults()
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun calMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `daily reality schedule enforces 3 to 10 reminders within window and min 60 min spacing`() {
        val dayMillis = calMillis(2026, Calendar.DECEMBER, 17, 1, 0)
        val minStart = calMillis(2026, Calendar.DECEMBER, 17, 9, 0)
        val maxEnd = calMillis(2026, Calendar.DECEMBER, 17, 21, 0)

        listOf(3, 6, 10).forEach { count ->
            repeat(5) { seed ->
                val times = RealityCheckPlanner.generateDailySchedule(
                    dayReferenceMillis = dayMillis,
                    config = RealityCheckConfig(enabled = true, dailyCount = count),
                    random = Random(seed)
                )
                assertEquals(count, times.size)
                assertEquals(times.distinct().size, times.size)
                times.forEach { ts ->
                    assertTrue(ts in minStart..maxEnd)
                }
                for (i in 1 until times.size) {
                    val gapMinutes = (times[i] - times[i - 1]) / 60_000L
                    assertTrue("Gap was $gapMinutes min (< 60)", gapMinutes >= 60L)
                }
            }
        }
    }

    @Test
    fun `default challenge list matches 9 challenges and random picker never repeats immediately`() = runTest {
        assertEquals(9, RealityCheckDefaults.DEFAULT_CHALLENGES.size)
        val repo = RealityCheckRepository(app, db.realityCheckDao())

        val first = repo.pickAndRecordNextChallenge()
        val second = repo.pickAndRecordNextChallenge()
        assertNotEquals(first.id, second.id)

        repo.addChallenge("Cuenta las ventanas del cuarto.")
        val afterAdd = repo.getChallenges()
        assertEquals(10, afterAdd.size)
        val added = afterAdd.last()
        assertEquals("Cuenta las ventanas del cuarto.", added.text)

        repo.updateChallenge(added.id, "Cuenta las puertas dos veces.")
        assertTrue(repo.getChallenges().any { it.text == "Cuenta las puertas dos veces." })

        repo.deleteChallenge(added.id)
        assertEquals(9, repo.getChallenges().size)
    }

    @Test
    fun `receiver suppresses notifications on DND, active lucid night, or sleep mode, and posts when clear`() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(notificationManager)

        val realityRepo = RealityCheckRepository(app, db.realityCheckDao())
        val lucidRepo = LucidNightRepository(app)
        lucidRepo.clearSession()
        realityRepo.updateConfig {
            it.copy(enabled = true, dailyCount = 6, sleepModeEnabled = false)
        }

        // 1. DND active -> suppressed
        shadowNm.setNotificationPolicyAccessGranted(true)
        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        assertNull(
            RealityCheckReceiver.handleAction(
                context = app,
                action = RealityCheckScheduler.ACTION_REALITY_CHECK_TRIGGER
            )
        )
        assertEquals(0, shadowNm.allNotifications.size)

        // 2. DND off, but Noche lúcida active -> suppressed
        notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        lucidRepo.saveSession(
            LucidNightPlanner.startSession(System.currentTimeMillis(), LucidNightConfig())
        )
        assertNull(
            RealityCheckReceiver.handleAction(
                context = app,
                action = RealityCheckScheduler.ACTION_REALITY_CHECK_TRIGGER
            )
        )
        lucidRepo.clearSession()

        // 3. Sleep mode active -> suppressed
        realityRepo.updateConfig { it.copy(sleepModeEnabled = true) }
        assertNull(
            RealityCheckReceiver.handleAction(
                context = app,
                action = RealityCheckScheduler.ACTION_REALITY_CHECK_TRIGGER
            )
        )

        // 4. All clear -> posts notification
        realityRepo.updateConfig { it.copy(sleepModeEnabled = false) }
        val postedChallenge = RealityCheckReceiver.handleAction(
            context = app,
            action = RealityCheckScheduler.ACTION_REALITY_CHECK_TRIGGER
        )
        assertNotNull(postedChallenge)
        assertEquals(1, shadowNm.allNotifications.size)
        // Unanswered notification does NOT count as completed
        assertEquals(0, realityRepo.getAllCompletedLogs().size)

        realityRepo.updateConfig { it.copy(enabled = false) }
    }

    @Test
    fun `alarm scheduler registers alarms and boot receiver or midnight action reschedules`() = runTest {
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAm = shadowOf(alarmManager)
        val container = (app as OniriaApplication).container
        val repo = container.realityCheckRepository
        val scheduler = container.realityCheckScheduler

        val morningMillis = calMillis(2026, Calendar.DECEMBER, 17, 6, 0)
        repo.updateConfig {
            it.copy(
                enabled = true,
                dailyCount = 4,
                startHour = 9,
                startMinute = 0,
                endHour = 21,
                endMinute = 0
            )
        }

        val generated = scheduler.syncTodayScheduleAndAlarms(
            repository = repo,
            forceRegenerate = true,
            nowMillis = morningMillis
        )
        assertEquals(4, generated.size)
        // 4 daytime slots + 1 midnight rollover = 5 alarms
        assertTrue(shadowAm.scheduledAlarms.size >= 5)

        // Simulate reboot clearing AlarmManager queue
        shadowAm.scheduledAlarms.clear()
        val restored = LucidBootReceiver.restoreRealityChecks(app, nowMillis = morningMillis)
        assertEquals(generated, restored)
        assertTrue(shadowAm.scheduledAlarms.size >= 5)

        // Simulate midnight rollover creating new day schedule
        val nextDayMidnight = calMillis(2026, Calendar.DECEMBER, 18, 0, 0) + 5_000L
        shadowAm.scheduledAlarms.clear()
        RealityCheckReceiver.handleAction(
            context = app,
            action = RealityCheckScheduler.ACTION_REALITY_CHECK_MIDNIGHT,
            nowMillis = nextDayMidnight
        )
        assertTrue(shadowAm.scheduledAlarms.size >= 5)

        scheduler.cancelAllScheduledAlarms()
        repo.updateConfig { it.copy(enabled = false) }
    }

    @Test
    fun `reality check stats calculate daily counts, consecutive streak, and attentive percentage`() {
        val day1 = calMillis(2026, Calendar.DECEMBER, 15, 11, 0)
        val day2 = calMillis(2026, Calendar.DECEMBER, 16, 13, 0)
        val day3a = calMillis(2026, Calendar.DECEMBER, 17, 10, 0)
        val day3b = calMillis(2026, Calendar.DECEMBER, 17, 16, 0)

        val logs = listOf(
            RealityCheckLog("1", "rc1", "Manos", day1, day1, RealityCheckAwareness.ATTENTIVE, true),
            RealityCheckLog("2", "rc2", "Reloj", day2, day2, RealityCheckAwareness.AUTOPILOT, true),
            RealityCheckLog("3", "rc1", "Manos", day3a, day3a, RealityCheckAwareness.ATTENTIVE, true),
            RealityCheckLog("4", "rc3", "Salto", day3b, day3b, RealityCheckAwareness.ATTENTIVE, true),
            // Unanswered log must never count
            RealityCheckLog("5", "rc4", "Nariz", day3b, day3b, RealityCheckAwareness.ATTENTIVE, false)
        )

        val stats = RealityCheckPlanner.calculateStats(logs, nowMillis = day3b)
        assertEquals(4, stats.totalCompleted)
        assertEquals(2, stats.todayCompleted)
        assertEquals(3, stats.currentStreakDays)
        assertEquals(75, stats.attentivePercent)

        val dreamSuggestion = RealityCheckPlanner.suggestPracticedChallengeForDream(
            logs = logs,
            referenceMillis = day3b
        )
        assertNotNull(dreamSuggestion)
        assertEquals("rc1", dreamSuggestion?.challengeId)
        assertEquals(2, dreamSuggestion?.practiceCount)
    }

    @Test
    fun `reality check prompt screen saves log only after awareness choice and Lo hice`() = runBlocking {
        val repo = RealityCheckRepository(app, db.realityCheckDao())

        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    RealityCheckPromptScreen(
                        initialChallengeId = "rc_default_2",
                        initialChallengeText = "Mírate las manos. ¿Cuántos dedos ves? Cuéntalos dos veces.",
                        initialScheduledAtMillis = System.currentTimeMillis(),
                        repository = repo,
                        onDoneBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("rc_awareness_question").assertIsDisplayed()
        composeRule.onNodeWithTag("rc_done_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("rc_choice_attentive").performScrollTo().performClick()
        composeRule.onNodeWithTag("rc_done_button").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("rc_done_button").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("rc_prompt_completed_text").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("rc_prompt_completed_text").assertIsDisplayed()
        val saved = repo.getAllCompletedLogs()
        assertEquals(1, saved.size)
        assertEquals(RealityCheckAwareness.ATTENTIVE, saved.first().awareness)
        assertEquals("rc_default_2", saved.first().challengeId)
    }

    @Test
    fun `lucid dream editor suggests recently practiced reality check and adds it to notes on click`() = runBlocking {
        val now = System.currentTimeMillis()
        val rcRepo = RealityCheckRepository(app, db.realityCheckDao())
        rcRepo.recordCompletedCheck(
            challengeId = "rc_default_1",
            challengeText = "¿Estoy soñando? Tápate la nariz e intenta respirar.",
            scheduledAtMillis = now - 3_600_000L,
            awareness = RealityCheckAwareness.ATTENTIVE,
            respondedAtMillis = now - 3_500_000L
        )
        val settingsRepo = SettingsRepository(app)
        val fakeDreamRepo = object : DreamRepository {
            override fun observeDreams(includeDeleted: Boolean): Flow<List<Dream>> = flowOf(emptyList())
            override fun observeDeletedDreams(): Flow<List<Dream>> = flowOf(emptyList())
            override fun observeDreamById(id: String): Flow<Dream?> = flowOf(null)
            override suspend fun getDreamById(id: String): Dream? = null
            override fun observePendingSyncCount(): Flow<Int> = flowOf(0)
            override fun observeUsedSuggestions(): Flow<DreamSuggestions> = flowOf(DreamSuggestions())
            override suspend fun saveDream(dream: Dream) {}
            override suspend fun softDeleteDream(id: String) {}
            override suspend fun restoreDream(id: String) {}
            override suspend fun permanentlyDeleteDream(id: String) {}
            override suspend fun emptyTrash() {}
            override suspend fun getPendingSyncDreams(): List<Dream> = emptyList()
            override fun observeDraft(draftKey: String): Flow<DreamDraft?> = flowOf(null)
            override suspend fun getDraft(draftKey: String): DreamDraft? = null
            override suspend fun saveDraft(draft: DreamDraft) {}
            override suspend fun deleteDraft(draftKey: String) {}
            override suspend fun importDreams(dreams: List<Dream>): ImportResult =
                ImportResult(0, 0, 0)
            override suspend fun importFromJson(jsonString: String): Result<ImportResult> =
                Result.success(ImportResult(0, 0, 0))
            override suspend fun testConnection(primaryUrl: String, altUrl: String, token: String): ConnectionTestResult =
                ConnectionTestResult.ServerNotFound
            override suspend fun syncWithRemote(primaryUrl: String, altUrl: String, token: String): SyncResult =
                SyncResult.NotConfigured("")
            override suspend fun transcribeAudio(audioFile: File, primaryUrl: String, altUrl: String, token: String): Result<String> =
                Result.failure(IllegalStateException())
        }
        val vm = DreamEditorViewModel(
            dreamId = null,
            dreamRepository = fakeDreamRepo,
            settingsRepository = settingsRepo,
            realityCheckRepository = rcRepo
        )
        vm.onTipoChange(DreamType.LUCIDO)

        composeRule.setContent {
            val state by vm.uiState.collectAsState()
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    DreamEditorScreen(
                        uiState = state,
                        onBackClick = {},
                        onTituloChange = vm::onTituloChange,
                        onRelatoChange = vm::onRelatoChange,
                        onFechaHoraChange = vm::onFechaHoraChange,
                        onTipoChange = vm::onTipoChange,
                        onToggleEmotion = vm::toggleEmotion,
                        onIntensidadChange = vm::onIntensidadChange,
                        onClaridadChange = vm::onClaridadChange,
                        onCalidadChange = vm::onCalidadChange,
                        onAddEtiqueta = vm::addEtiqueta,
                        onRemoveEtiqueta = vm::removeEtiqueta,
                        onAddPersona = vm::addPersona,
                        onRemovePersona = vm::removePersona,
                        onAddLugar = vm::addLugar,
                        onRemoveLugar = vm::removeLugar,
                        onNotasChange = vm::onNotasChange,
                        onDiscardDraft = {},
                        onTranscribeAudio = { Result.failure(IllegalStateException()) },
                        onSaveClick = {},
                        onApplyRealitySuggestion = vm::applyPracticedRealitySuggestion
                    )
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 3_000) {
            !vm.uiState.value.isLoading && vm.uiState.value.practicedRealitySuggestion != null
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lucid_reality_suggestion_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("apply_lucid_reality_suggestion_button").performClick()
        assertTrue(vm.uiState.value.notas.contains("Tápate la nariz"))
    }

    @Test
    fun `export all zip contains required files, excludes deleted items and token, and import restores without duplicating`() = runTest {
        val dreamDao = db.dreamDao()
        val meditationDao = db.meditationSessionDao()
        val lucidRepo = LucidNightRepository(app)
        val rcRepo = RealityCheckRepository(app, db.realityCheckDao())
        val settingsRepo = SettingsRepository(app)
        settingsRepo.setApiToken("SECRET_SERVER_TOKEN_XYZ_999")

        val now = calMillis(2026, Calendar.DECEMBER, 17, 10, 30)
        val activeDream = Dream(
            id = "dream_active_1",
            titulo = "Vuelo sobre el océano",
            relato = "Descubrí que respiraba bajo las nubes.",
            fechaHora = now,
            tipo = DreamType.LUCIDO,
            emociones = listOf(DreamEmotion.ASOMBRO),
            etiquetas = listOf("volar", "océano"),
            createdAt = now,
            updatedAt = now,
            deleted = false
        )
        val deletedDream = Dream(
            id = "dream_deleted_2",
            titulo = "Sueño borrado secreto",
            relato = "No debe aparecer en el zip.",
            fechaHora = now,
            deleted = true,
            createdAt = now,
            updatedAt = now
        )
        dreamDao.upsertDreams(listOf(activeDream.toEntity(), deletedDream.toEntity()))

        val activeMed = MeditationSessionRecord(
            id = "med_active_1",
            mode = MeditationMode.BREATHING_BOX,
            soundscape = AmbientSoundscape.SOFT_RAIN,
            durationMinutes = 10,
            completedSeconds = 600,
            startedAtMillis = now - 600_000L,
            completedAtMillis = now,
            updatedAtMillis = now,
            deleted = false
        )
        val deletedMed = MeditationSessionRecord(
            id = "med_deleted_2",
            mode = MeditationMode.BODY_SCAN,
            soundscape = AmbientSoundscape.SILENCE,
            durationMinutes = 5,
            completedSeconds = 300,
            startedAtMillis = now - 300_000L,
            completedAtMillis = now,
            updatedAtMillis = now,
            deleted = true
        )
        meditationDao.insertAll(
            listOf(
                MeditationSessionEntity.fromDomain(activeMed),
                MeditationSessionEntity.fromDomain(deletedMed)
            )
        )

        lucidRepo.updateConfig { it.copy(sleepLatencyMinutes = 22, finalWakeHour = 8) }
        rcRepo.recordMorningEntry(
            LucidMorningRecord(
                id = "morning_1",
                nightStartMillis = now - 28_800_000L,
                recordedAtMillis = now,
                wakeupCount = 2,
                recallNotes = "Despertar claro",
                summary = "Noche completada"
            )
        )
        rcRepo.updateConfig { it.copy(enabled = true, dailyCount = 7) }
        rcRepo.addChallenge("Mira tus manos bajo el agua")
        rcRepo.recordCompletedCheck(
            challengeId = "rc_default_1",
            challengeText = "¿Estoy soñando? Tápate la nariz e intenta respirar.",
            scheduledAtMillis = now - 120_000L,
            awareness = RealityCheckAwareness.ATTENTIVE,
            respondedAtMillis = now - 60_000L
        )

        val audioDir = File(app.filesDir, "pending_dictation").apply { mkdirs() }
        val audioFile = File(audioDir, "pending_dream_active_1.m4a").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        }

        val backupManager = OniriaFullBackupManager(
            context = app,
            dreamDao = dreamDao,
            meditationSessionDao = meditationDao,
            lucidNightRepository = lucidRepo,
            realityCheckRepository = rcRepo
        )

        val outBytes = ByteArrayOutputStream()
        backupManager.exportAllToZip(outBytes)
        val zipBytes = outBytes.toByteArray()

        // Inspect ZIP contents
        val entries = mutableMapOf<String, String>()
        var attachmentFound = false
        ZipInputStream(ByteArrayInputStream(zipBytes), Charsets.UTF_8).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (name.startsWith("adjuntos/") && !entry.isDirectory) {
                    attachmentFound = true
                }
                if (!entry.isDirectory && !name.endsWith(".m4a")) {
                    entries[name] = zip.readBytes().toString(Charsets.UTF_8)
                } else {
                    zip.readBytes()
                }
                zip.closeEntry()
            }
        }

        assertTrue(entries.containsKey("LEEME.txt"))
        assertTrue(entries["LEEME.txt"]!!.contains("Versión del formato: 1"))
        assertTrue(entries.containsKey("sueños.json"))
        assertTrue(entries.containsKey("sueños.md"))
        assertTrue(entries.containsKey("meditaciones.json"))
        assertTrue(entries.containsKey("noche_lucida.json"))
        assertTrue(attachmentFound)

        val combinedText = entries.values.joinToString("\n")
        // Excludes deleted dreams, deleted meditations, and server token
        assertFalse(combinedText.contains("dream_deleted_2"))
        assertFalse(combinedText.contains("Sueño borrado secreto"))
        assertFalse(combinedText.contains("med_deleted_2"))
        assertFalse(combinedText.contains("SECRET_SERVER_TOKEN_XYZ_999"))

        // Markdown check
        val md = entries["sueños.md"]!!
        assertTrue(md.contains("Vuelo sobre el océano"))
        assertTrue(md.contains("Lúcido"))
        assertTrue(md.contains("#volar"))
        assertTrue(md.contains("Descubrí que respiraba bajo las nubes."))

        // Import into a clean DB and verify restoration + no duplicates on re-import
        audioFile.delete()
        val targetDb = Room.inMemoryDatabaseBuilder(app, DreamDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val targetRcRepo = RealityCheckRepository(app, targetDb.realityCheckDao())
        val targetBackup = OniriaFullBackupManager(
            context = app,
            dreamDao = targetDb.dreamDao(),
            meditationSessionDao = targetDb.meditationSessionDao(),
            lucidNightRepository = lucidRepo,
            realityCheckRepository = targetRcRepo
        )

        val firstImport = targetBackup.importAllFromZip(ByteArrayInputStream(zipBytes)).getOrThrow()
        assertEquals(1, firstImport.dreamsImported)
        assertEquals(1, firstImport.meditationsImported)
        assertEquals(1, firstImport.morningRecordsImported)
        assertEquals(1, firstImport.realityLogsImported)
        assertTrue(firstImport.attachmentsRestored >= 1)
        assertTrue(File(app.filesDir, "pending_dictation/pending_dream_active_1.m4a").exists())

        // Second import with identical IDs must NOT duplicate
        val secondImport = targetBackup.importAllFromZip(ByteArrayInputStream(zipBytes)).getOrThrow()
        assertEquals(0, secondImport.dreamsImported)
        assertEquals(0, secondImport.meditationsImported)
        assertEquals(0, secondImport.morningRecordsImported)
        assertEquals(0, secondImport.realityLogsImported)
        assertEquals(1, targetDb.dreamDao().getAllDreamsIncludingDeleted().size)
        assertEquals(1, targetDb.meditationSessionDao().getAllIncludingDeleted().size)

        targetDb.close()
        audioFile.delete()
    }

    @Test
    fun `settings screen shows Exportar todo dialog with save on phone and share options`() {
        composeRule.setContent {
            OniriaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    SettingsScreen(
                        uiState = SettingsUiState(activeDreamCount = 2),
                        onBackClick = {},
                        onDefaultTypeSelected = {},
                        onShowStatsBannerChange = {},
                        onApiBaseUrlChange = {},
                        onAltApiBaseUrlChange = {},
                        onApiTokenChange = {},
                        onAutoSyncChange = {},
                        onTestConnectionClick = {},
                        onSyncNowClick = {},
                        onAppLockToggle = {},
                        onSaveAppPin = {},
                        onClearAppPin = {},
                        onLockNowClick = {},
                        onRestoreDream = {},
                        onPermanentDeleteDream = {},
                        onEmptyTrash = {},
                        onExportJson = { "{}" },
                        onImportJson = { Result.success(ImportResult(0, 0, 0)) }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("export_all_zip_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("import_all_zip_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("export_all_zip_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("export_zip_save_phone_button").assertIsDisplayed()
        composeRule.onNodeWithTag("export_zip_share_button").assertIsDisplayed()
    }
}
