package com.example

import android.app.Application
import com.example.alarm.LucidAlarmScheduler
import com.example.alarm.RealityCheckScheduler
import com.example.data.local.DreamDatabase
import com.example.data.local.OniriaFullBackupManager
import com.example.data.preferences.LucidNightRepository
import com.example.data.preferences.RealityCheckRepository
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.SleepSoundRepository
import com.example.data.preferences.SuggestionPreferencesRepository
import com.example.data.remote.HttpDreamRemoteDataSource
import com.example.data.repository.DreamRepository
import com.example.data.repository.MeditationRepository
import com.example.data.repository.OfflineFirstDreamRepository
import com.example.sleep.MicrophoneCoordinator
import com.example.sleep.SleepSoundCleanupScheduler
import com.example.sleep.SleepSoundMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    private val database: DreamDatabase by lazy {
        DreamDatabase.getInstance(application)
    }

    private val remoteDataSource by lazy {
        HttpDreamRemoteDataSource()
    }

    val dreamRepository: DreamRepository by lazy {
        OfflineFirstDreamRepository(
            dreamDao = database.dreamDao(),
            dreamDraftDao = database.dreamDraftDao(),
            remoteDataSource = remoteDataSource,
            customDreamTypeDao = database.customDreamTypeDao()
        )
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(application)
    }

    val suggestionPreferencesRepository: SuggestionPreferencesRepository by lazy {
        SuggestionPreferencesRepository(application)
    }

    val lucidNightRepository: LucidNightRepository by lazy {
        LucidNightRepository(application)
    }

    val lucidAlarmScheduler: LucidAlarmScheduler by lazy {
        LucidAlarmScheduler(application)
    }

    val realityCheckRepository: RealityCheckRepository by lazy {
        RealityCheckRepository(
            context = application,
            dao = database.realityCheckDao()
        )
    }

    val realityCheckScheduler: RealityCheckScheduler by lazy {
        RealityCheckScheduler(application)
    }

    val meditationRepository: MeditationRepository by lazy {
        MeditationRepository(
            context = application,
            sessionDao = database.meditationSessionDao(),
            remoteDataSource = remoteDataSource
        )
    }

    val sleepSoundRepository: SleepSoundRepository by lazy {
        SleepSoundRepository(
            context = application,
            dao = database.sleepSoundEventDao()
        )
    }

    val microphoneCoordinator: MicrophoneCoordinator by lazy {
        MicrophoneCoordinator.getInstance(application)
    }

    val fullBackupManager: OniriaFullBackupManager by lazy {
        OniriaFullBackupManager(
            context = application,
            dreamDao = database.dreamDao(),
            meditationSessionDao = database.meditationSessionDao(),
            lucidNightRepository = lucidNightRepository,
            realityCheckRepository = realityCheckRepository,
            sleepSoundRepository = sleepSoundRepository,
            customDreamTypeDao = database.customDreamTypeDao()
        )
    }
}

class OniriaApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val deferredStartupStarted = java.util.concurrent.atomic.AtomicBoolean(false)

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    /**
     * Runs non-critical initialization (WorkManager daily cleanup scheduling and
     * active-night/monitor restart recovery) strictly off the cold-start critical path
     * after the first frame is drawn.
     */
    fun scheduleDeferredStartupWork() {
        if (!deferredStartupStarted.compareAndSet(false, true)) return
        appScope.launch {
            runCatching {
                SleepSoundCleanupScheduler.scheduleDailyCleanup(this@OniriaApplication)
            }
            runCatching {
                val coordSnapshot = container.microphoneCoordinator.currentState()
                if (coordSnapshot.nightInProgress || coordSnapshot.standaloneMonitorActive) {
                    val session = container.lucidNightRepository.getSession()
                    val soundCfg = container.sleepSoundRepository.getConfig()
                    val decision = container.microphoneCoordinator.restoreAfterRestart(
                        lucidSessionActive = session.isActive,
                        monitorConfigEnabled = soundCfg.autoStartWithLucidNight,
                        finalDeadlineMillis = if (session.isActive) session.finalDeadlineMillis else 0L
                    )
                    if (decision.shouldStartMonitor && SleepSoundMonitorService.hasMicrophonePermission(this@OniriaApplication)) {
                        SleepSoundMonitorService.startMonitor(
                            context = this@OniriaApplication,
                            delayMinutes = decision.remainingDelayMinutes,
                            finalDeadlineMillis = decision.finalDeadlineMillis,
                            isStandalone = decision.isStandalone
                        )
                    }
                }
            }
        }
    }

    override fun onTerminate() {
        appScope.cancel()
        super.onTerminate()
    }
}
