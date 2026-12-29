package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.local.MeditationSessionDao
import com.example.data.local.MeditationSessionEntity
import com.example.data.remote.HttpDreamRemoteDataSource
import com.example.data.remote.MeditationRemoteDataSource
import com.example.domain.model.AmbientSoundscape
import com.example.domain.model.MeditationContent
import com.example.domain.model.MeditationMode
import com.example.domain.model.MeditationSessionRecord
import com.example.domain.model.MeditationTab
import com.example.domain.model.SyncResult
import com.example.domain.model.SyncStatus
import com.example.domain.model.ThirdEyeBackdropMix
import com.example.domain.model.ThirdEyeFrequency
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.meditationPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "oniria_meditation_prefs"
)

data class MeditationConfig(
    val selectedMode: MeditationMode = MeditationMode.BREATHING_4_6,
    val selectedDurationMinutes: Int = 10,
    val selectedSoundscape: AmbientSoundscape = AmbientSoundscape.SOFT_RAIN,
    val breathingVibrationEnabled: Boolean = false,
    val voiceGuideEnabled: Boolean = false,
    val voiceGuideVolume: Float = DEFAULT_VOICE_GUIDE_VOLUME,
    val thirdEyeFrequency: ThirdEyeFrequency = ThirdEyeFrequency.SILENCE,
    val thirdEyeBackdropMix: ThirdEyeBackdropMix = ThirdEyeBackdropMix.SOFT_RAIN,
    val thirdEyeVolume: Float = DEFAULT_THIRD_EYE_VOLUME,
    val lastSelectedTab: MeditationTab = MeditationTab.PRACTICE,
    val favoriteSoundIds: Set<String> = emptySet(),
    val binauralSafetyDismissed: Boolean = false,
    val ambientMixVolume: Float = DEFAULT_AMBIENT_MIX_VOLUME,
    val fadeInSeconds: Int = DEFAULT_FADE_IN_SECONDS,
    val fadeOutSeconds: Int = DEFAULT_FADE_OUT_SECONDS,
    val sleepTimerMinutes: Int = 0
) {
    companion object {
        const val DEFAULT_THIRD_EYE_VOLUME = 0.22f
        const val DEFAULT_VOICE_GUIDE_VOLUME = 0.80f
        const val DEFAULT_AMBIENT_MIX_VOLUME = 0.60f
        const val DEFAULT_FADE_IN_SECONDS = 3
        const val DEFAULT_FADE_OUT_SECONDS = 4
        val SLEEP_TIMER_PRESETS_MINUTES = listOf(0, 5, 10, 15, 30, 45, 60)
    }
}

class MeditationRepository(
    private val context: Context,
    private val sessionDao: MeditationSessionDao,
    private val remoteDataSource: MeditationRemoteDataSource = HttpDreamRemoteDataSource(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private object Keys {
        val MODE = stringPreferencesKey("meditation_mode")
        val DURATION_MINUTES = intPreferencesKey("meditation_duration_minutes")
        val SOUNDSCAPE = stringPreferencesKey("meditation_soundscape")
        val BREATHING_VIBRATION = booleanPreferencesKey("breathing_vibration_enabled")
        val VOICE_GUIDE_ENABLED = booleanPreferencesKey("voice_guide_enabled")
        val VOICE_GUIDE_VOLUME = floatPreferencesKey("voice_guide_volume")
        val THIRD_EYE_FREQUENCY = stringPreferencesKey("third_eye_frequency")
        val THIRD_EYE_MIX = stringPreferencesKey("third_eye_backdrop_mix")
        val THIRD_EYE_VOLUME = floatPreferencesKey("third_eye_volume")
        val LAST_SELECTED_TAB = stringPreferencesKey("meditation_last_tab")
        val FAVORITE_SOUNDS = stringSetPreferencesKey("meditation_favorite_sounds")
        val BINAURAL_SAFETY_DISMISSED = booleanPreferencesKey("binaural_safety_dismissed")
        val AMBIENT_MIX_VOLUME = floatPreferencesKey("meditation_ambient_mix_volume")
        val FADE_IN_SECONDS = intPreferencesKey("meditation_fade_in_seconds")
        val FADE_OUT_SECONDS = intPreferencesKey("meditation_fade_out_seconds")
        val SLEEP_TIMER_MINUTES = intPreferencesKey("meditation_sleep_timer_minutes")
    }

    val configFlow: Flow<MeditationConfig> = context.meditationPrefsDataStore.data.map { prefs ->
        val mode = prefs[Keys.MODE]?.let { raw ->
            runCatching { MeditationMode.valueOf(raw) }.getOrNull()
        } ?: MeditationMode.BREATHING_4_6
        val duration = prefs[Keys.DURATION_MINUTES]?.takeIf {
            it == MeditationContent.FREE_DURATION_MINUTES || it in MeditationContent.AVAILABLE_DURATIONS_MINUTES
        } ?: 10
        val soundscape = prefs[Keys.SOUNDSCAPE]?.let { raw ->
            runCatching { AmbientSoundscape.valueOf(raw) }.getOrNull()
        } ?: AmbientSoundscape.SOFT_RAIN
        val breathingVibrationEnabled = prefs[Keys.BREATHING_VIBRATION] ?: false
        val voiceGuideEnabled = prefs[Keys.VOICE_GUIDE_ENABLED] ?: false
        val voiceGuideVolume = (prefs[Keys.VOICE_GUIDE_VOLUME] ?: MeditationConfig.DEFAULT_VOICE_GUIDE_VOLUME)
            .coerceIn(0.10f, 1.0f)
        val thirdEyeFrequency = prefs[Keys.THIRD_EYE_FREQUENCY]?.let { raw ->
            runCatching { ThirdEyeFrequency.valueOf(raw) }.getOrNull()
        } ?: ThirdEyeFrequency.SILENCE
        val thirdEyeBackdropMix = prefs[Keys.THIRD_EYE_MIX]?.let { raw ->
            runCatching { ThirdEyeBackdropMix.valueOf(raw) }.getOrNull()
        } ?: ThirdEyeBackdropMix.SOFT_RAIN
        val thirdEyeVolume = (prefs[Keys.THIRD_EYE_VOLUME] ?: MeditationConfig.DEFAULT_THIRD_EYE_VOLUME)
            .coerceIn(0.05f, 0.75f)
        val lastTab = prefs[Keys.LAST_SELECTED_TAB]?.let { raw ->
            runCatching { MeditationTab.valueOf(raw) }.getOrNull()
        } ?: MeditationTab.PRACTICE
        val favorites = prefs[Keys.FAVORITE_SOUNDS] ?: emptySet()
        val binauralDismissed = prefs[Keys.BINAURAL_SAFETY_DISMISSED] ?: false
        val ambientMixVol = (prefs[Keys.AMBIENT_MIX_VOLUME] ?: MeditationConfig.DEFAULT_AMBIENT_MIX_VOLUME)
            .coerceIn(0.05f, 1.0f)
        val fadeInSec = (prefs[Keys.FADE_IN_SECONDS] ?: MeditationConfig.DEFAULT_FADE_IN_SECONDS)
            .coerceIn(1, 10)
        val fadeOutSec = (prefs[Keys.FADE_OUT_SECONDS] ?: MeditationConfig.DEFAULT_FADE_OUT_SECONDS)
            .coerceIn(1, 15)
        val sleepTimerMin = (prefs[Keys.SLEEP_TIMER_MINUTES] ?: 0)
            .coerceIn(0, 120)

        MeditationConfig(
            selectedMode = mode,
            selectedDurationMinutes = duration,
            selectedSoundscape = soundscape,
            breathingVibrationEnabled = breathingVibrationEnabled,
            voiceGuideEnabled = voiceGuideEnabled,
            voiceGuideVolume = voiceGuideVolume,
            thirdEyeFrequency = thirdEyeFrequency,
            thirdEyeBackdropMix = thirdEyeBackdropMix,
            thirdEyeVolume = thirdEyeVolume,
            lastSelectedTab = lastTab,
            favoriteSoundIds = favorites,
            binauralSafetyDismissed = binauralDismissed,
            ambientMixVolume = ambientMixVol,
            fadeInSeconds = fadeInSec,
            fadeOutSeconds = fadeOutSec,
            sleepTimerMinutes = sleepTimerMin
        )
    }

    val sessionsFlow: Flow<List<MeditationSessionRecord>> = sessionDao.observeAll()
        .map { entities -> entities.map { it.toDomain() } }
        .flowOn(computeDispatcher)

    val pendingSyncCountFlow: Flow<Int> = sessionDao.observePendingSyncCount()

    suspend fun setMode(mode: MeditationMode) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.MODE] = mode.name
        }
    }

    suspend fun setDurationMinutes(minutes: Int) {
        val valid = if (
            minutes == MeditationContent.FREE_DURATION_MINUTES ||
            minutes in MeditationContent.AVAILABLE_DURATIONS_MINUTES
        ) {
            minutes
        } else {
            10
        }
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.DURATION_MINUTES] = valid
        }
    }

    suspend fun setSoundscape(soundscape: AmbientSoundscape) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.SOUNDSCAPE] = soundscape.name
        }
    }

    suspend fun setBreathingVibrationEnabled(enabled: Boolean) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.BREATHING_VIBRATION] = enabled
        }
    }

    suspend fun setVoiceGuideEnabled(enabled: Boolean) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.VOICE_GUIDE_ENABLED] = enabled
        }
    }

    suspend fun setVoiceGuideVolume(volume: Float) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.VOICE_GUIDE_VOLUME] = volume.coerceIn(0.10f, 1.0f)
        }
    }

    suspend fun setThirdEyeFrequency(frequency: ThirdEyeFrequency) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.THIRD_EYE_FREQUENCY] = frequency.name
        }
    }

    suspend fun setThirdEyeBackdropMix(mix: ThirdEyeBackdropMix) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.THIRD_EYE_MIX] = mix.name
        }
    }

    suspend fun setThirdEyeVolume(volume: Float) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.THIRD_EYE_VOLUME] = volume.coerceIn(0.05f, 0.75f)
        }
    }

    suspend fun setLastSelectedTab(tab: MeditationTab) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.LAST_SELECTED_TAB] = tab.name
        }
    }

    suspend fun toggleFavoriteSound(soundId: String) {
        context.meditationPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_SOUNDS] ?: emptySet()
            prefs[Keys.FAVORITE_SOUNDS] = if (soundId in current) current - soundId else current + soundId
        }
    }

    suspend fun setBinauralSafetyDismissed(dismissed: Boolean) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.BINAURAL_SAFETY_DISMISSED] = dismissed
        }
    }

    suspend fun setAmbientMixVolume(volume: Float) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.AMBIENT_MIX_VOLUME] = volume.coerceIn(0.05f, 1.0f)
        }
    }

    suspend fun setFadeInSeconds(seconds: Int) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.FADE_IN_SECONDS] = seconds.coerceIn(1, 10)
        }
    }

    suspend fun setFadeOutSeconds(seconds: Int) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.FADE_OUT_SECONDS] = seconds.coerceIn(1, 15)
        }
    }

    suspend fun setSleepTimerMinutes(minutes: Int) {
        context.meditationPrefsDataStore.edit { prefs ->
            prefs[Keys.SLEEP_TIMER_MINUTES] = minutes.coerceIn(0, 120)
        }
    }

    suspend fun recordSession(record: MeditationSessionRecord) = withContext(ioDispatcher) {
        val normalized = record.copy(
            updatedAtMillis = maxOf(record.updatedAtMillis, record.completedAtMillis),
            deleted = false,
            syncStatus = SyncStatus.PENDING
        )
        sessionDao.insert(MeditationSessionEntity.fromDomain(normalized))
    }

    suspend fun deleteSession(id: String) = withContext(ioDispatcher) {
        sessionDao.softDeleteById(
            id = id,
            updatedAtMillis = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING
        )
    }

    suspend fun syncWithRemote(
        primaryUrl: String,
        altUrl: String,
        token: String
    ): SyncResult = withContext(ioDispatcher) {
        if (primaryUrl.isBlank() && altUrl.isBlank()) {
            return@withContext SyncResult.NotConfigured(
                "Configura una URL principal o alternativa en Ajustes para sincronizar."
            )
        }

        val localSnapshot = sessionDao.getAllIncludingDeleted().map { it.toDomain() }
        val snapshotUpdatedAt = localSnapshot.associate { it.id to it.updatedAtMillis }

        val syncResult = remoteDataSource.syncMeditations(
            sessions = localSnapshot,
            primaryUrl = primaryUrl,
            altUrl = altUrl,
            token = token
        )

        if (syncResult.isFailure) {
            // Keep sessions in PENDING while offline/unreachable so they sync later
            return@withContext SyncResult.Error(
                syncResult.exceptionOrNull()?.message ?: "No se encuentra el servidor"
            )
        }

        val remoteSessions = syncResult.getOrDefault(emptyList())
        val currentById = sessionDao.getAllIncludingDeleted().associateBy { it.id }
        val handledIds = HashSet<String>(remoteSessions.size)
        val toInsert = ArrayList<MeditationSessionEntity>(remoteSessions.size + snapshotUpdatedAt.size)
        var appliedRemoteCount = 0

        for (remote in remoteSessions) {
            handledIds.add(remote.id)
            val currentLocal = currentById[remote.id]
            when {
                currentLocal == null -> {
                    toInsert.add(
                        MeditationSessionEntity.fromDomain(remote.copy(syncStatus = SyncStatus.SYNCED))
                    )
                    appliedRemoteCount++
                }
                remote.updatedAtMillis > currentLocal.updatedAtMillis -> {
                    val preservedSoundscape = if (currentLocal.mode == remote.mode.name) {
                        runCatching { AmbientSoundscape.valueOf(currentLocal.soundscape) }
                            .getOrDefault(remote.soundscape)
                    } else {
                        remote.soundscape
                    }
                    val preservedDurationMinutes = if (
                        currentLocal.durationMinutes == MeditationContent.FREE_DURATION_MINUTES &&
                        remote.completedSeconds == currentLocal.completedSeconds
                    ) {
                        MeditationContent.FREE_DURATION_MINUTES
                    } else {
                        remote.durationMinutes
                    }
                    toInsert.add(
                        MeditationSessionEntity.fromDomain(
                            remote.copy(
                                soundscape = preservedSoundscape,
                                durationMinutes = preservedDurationMinutes,
                                syncStatus = SyncStatus.SYNCED
                            )
                        )
                    )
                    appliedRemoteCount++
                }
                remote.updatedAtMillis == currentLocal.updatedAtMillis -> {
                    if (currentLocal.syncStatus != SyncStatus.SYNCED) {
                        toInsert.add(currentLocal.copy(syncStatus = SyncStatus.SYNCED))
                    }
                }
                else -> {
                    if (currentLocal.syncStatus != SyncStatus.PENDING) {
                        toInsert.add(currentLocal.copy(syncStatus = SyncStatus.PENDING))
                    }
                }
            }
        }

        for ((id, pushedAt) in snapshotUpdatedAt) {
            if (id in handledIds) continue
            val currentLocal = currentById[id] ?: continue
            if (currentLocal.updatedAtMillis <= pushedAt && currentLocal.syncStatus != SyncStatus.SYNCED) {
                toInsert.add(currentLocal.copy(syncStatus = SyncStatus.SYNCED))
            }
        }

        if (toInsert.isNotEmpty()) {
            sessionDao.insertAll(toInsert)
        }

        SyncResult.Success(
            syncedCount = localSnapshot.size,
            pulledCount = appliedRemoteCount
        )
    }
}
