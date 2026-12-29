package com.example.data.repository

import com.example.data.local.CustomDreamTypeDao
import com.example.data.local.CustomDreamTypeEntity
import com.example.data.local.DreamDao
import com.example.data.local.DreamDraftDao
import com.example.data.local.DreamJsonSerializer
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.remote.ConnectionTestResult
import com.example.data.remote.DreamRemoteDataSource
import com.example.domain.model.CustomDreamType
import com.example.domain.model.Dream
import com.example.domain.model.DreamDraft
import com.example.domain.model.DreamSuggestions
import com.example.domain.model.ImportResult
import com.example.domain.model.SyncResult
import com.example.domain.model.SyncStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

interface DreamRepository {
    fun observeDreams(includeDeleted: Boolean = false): Flow<List<Dream>>
    fun observeDeletedDreams(): Flow<List<Dream>>
    fun observeDreamById(id: String): Flow<Dream?>
    fun observePendingSyncCount(): Flow<Int>
    fun observeUsedSuggestions(): Flow<DreamSuggestions>
    suspend fun getDreamById(id: String): Dream?
    suspend fun saveDream(dream: Dream)
    suspend fun softDeleteDream(id: String)
    suspend fun restoreDream(id: String)
    suspend fun permanentlyDeleteDream(id: String)
    suspend fun emptyTrash()
    suspend fun getPendingSyncDreams(): List<Dream>
    suspend fun syncWithRemote(primaryUrl: String, altUrl: String, token: String): SyncResult
    suspend fun testConnection(primaryUrl: String, altUrl: String, token: String): ConnectionTestResult
    suspend fun transcribeAudio(audioFile: File, primaryUrl: String, altUrl: String, token: String): Result<String>
    suspend fun importDreams(dreams: List<Dream>): ImportResult
    suspend fun importFromJson(jsonString: String): Result<ImportResult>

    fun observeDraft(draftKey: String): Flow<DreamDraft?>
    suspend fun getDraft(draftKey: String): DreamDraft?
    suspend fun saveDraft(draft: DreamDraft)
    suspend fun deleteDraft(draftKey: String)
    suspend fun renameCustomEmotionInDreams(oldName: String, newName: String) {}

    fun observeCustomDreamTypes(): Flow<List<CustomDreamType>> = flowOf(emptyList())
    suspend fun getCustomDreamTypes(): List<CustomDreamType> = emptyList()
    suspend fun saveCustomDreamType(customType: CustomDreamType) {}
    suspend fun updateCustomDreamType(id: String, newName: String, newColorHex: String) {}
    suspend fun deleteCustomDreamType(id: String) {}
    suspend fun importCustomDreamTypes(types: List<CustomDreamType>): Int = 0
}

class OfflineFirstDreamRepository(
    private val dreamDao: DreamDao,
    private val dreamDraftDao: DreamDraftDao,
    private val remoteDataSource: DreamRemoteDataSource,
    private val customDreamTypeDao: CustomDreamTypeDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : DreamRepository {

    override fun observeDreams(includeDeleted: Boolean): Flow<List<Dream>> {
        val source = if (includeDeleted) {
            dreamDao.observeAllDreamsIncludingDeleted()
        } else {
            dreamDao.observeActiveDreams()
        }
        return source
            .map { list -> list.map { it.toDomain() } }
            .flowOn(computeDispatcher)
    }

    override fun observeDeletedDreams(): Flow<List<Dream>> =
        dreamDao.observeDeletedDreams()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(computeDispatcher)

    override fun observeDreamById(id: String): Flow<Dream?> =
        dreamDao.observeDreamById(id)
            .map { it?.toDomain() }
            .flowOn(computeDispatcher)

    override fun observePendingSyncCount(): Flow<Int> =
        dreamDao.observePendingSyncCount()

    override fun observeUsedSuggestions(): Flow<DreamSuggestions> =
        observeDreams(includeDeleted = false)
            .map { dreams -> computeSuggestions(dreams) }
            .flowOn(computeDispatcher)

    override suspend fun getDreamById(id: String): Dream? = withContext(ioDispatcher) {
        dreamDao.getDreamById(id)?.toDomain()
    }

    override suspend fun saveDream(dream: Dream) = withContext(ioDispatcher) {
        val now = System.currentTimeMillis()
        val existing = dreamDao.getDreamById(dream.id)
        val normalized = dream.copy(
            titulo = dream.titulo.trim(),
            relato = dream.relato.trim(),
            notas = dream.notas.trim(),
            customType = dream.customType.trim(),
            intensidad = dream.intensidad.coerceIn(1, 5),
            claridad = dream.claridad.coerceIn(1, 5),
            calidadSueno = dream.calidadSueno.coerceIn(1, 5),
            customEmotions = normalizeDistinctIgnoringCase(dream.customEmotions),
            etiquetas = dream.etiquetas.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            personas = dream.personas.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            lugares = dream.lugares.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            createdAt = existing?.createdAt ?: dream.createdAt,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING
        )
        dreamDao.upsertDream(normalized.toEntity())
    }

    override suspend fun softDeleteDream(id: String) = withContext(ioDispatcher) {
        dreamDao.softDeleteDream(
            id = id,
            updatedAt = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING
        )
    }

    override suspend fun restoreDream(id: String) = withContext(ioDispatcher) {
        dreamDao.restoreDream(
            id = id,
            updatedAt = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING
        )
    }

    override suspend fun permanentlyDeleteDream(id: String) = withContext(ioDispatcher) {
        dreamDao.hardDeleteDream(id)
    }

    override suspend fun emptyTrash() = withContext(ioDispatcher) {
        dreamDao.emptyTrash()
    }

    override suspend fun getPendingSyncDreams(): List<Dream> = withContext(ioDispatcher) {
        dreamDao.getPendingSyncDreams().map { it.toDomain() }
    }

    override suspend fun syncWithRemote(
        primaryUrl: String,
        altUrl: String,
        token: String
    ): SyncResult = withContext(ioDispatcher) {
        if (primaryUrl.isBlank() && altUrl.isBlank()) {
            return@withContext SyncResult.NotConfigured(
                "Configura una URL principal o alternativa en Ajustes para sincronizar."
            )
        }

        val localSnapshot = dreamDao.getAllDreamsIncludingDeleted().map { it.toDomain() }
        val snapshotUpdatedAt = localSnapshot.associate { it.id to it.updatedAt }
        val pendingIds = localSnapshot.filter { it.syncStatus != SyncStatus.SYNCED }.map { it.id }

        val syncResult = remoteDataSource.syncDreams(
            dreams = localSnapshot,
            primaryUrl = primaryUrl,
            altUrl = altUrl,
            token = token
        )

        if (syncResult.isFailure) {
            if (pendingIds.isNotEmpty()) {
                dreamDao.updateSyncStatus(
                    ids = pendingIds,
                    syncStatus = SyncStatus.ERROR,
                    updatedAt = System.currentTimeMillis()
                )
            }
            return@withContext SyncResult.Error(
                syncResult.exceptionOrNull()?.message ?: "No se encuentra el servidor"
            )
        }

        val remoteDreams = syncResult.getOrDefault(emptyList())
        val currentById = dreamDao.getAllDreamsIncludingDeleted().associateBy { it.id }
        val handledIds = HashSet<String>(remoteDreams.size)
        val toUpsert = ArrayList<com.example.data.local.DreamEntity>(remoteDreams.size + snapshotUpdatedAt.size)
        var appliedRemoteCount = 0

        for (remote in remoteDreams) {
            handledIds.add(remote.id)
            val currentLocal = currentById[remote.id]
            when {
                currentLocal == null -> {
                    toUpsert.add(remote.copy(syncStatus = SyncStatus.SYNCED).toEntity())
                    appliedRemoteCount++
                }
                remote.updatedAt > currentLocal.updatedAt -> {
                    toUpsert.add(remote.copy(syncStatus = SyncStatus.SYNCED).toEntity())
                    appliedRemoteCount++
                }
                remote.updatedAt == currentLocal.updatedAt -> {
                    if (currentLocal.syncStatus != SyncStatus.SYNCED) {
                        toUpsert.add(currentLocal.copy(syncStatus = SyncStatus.SYNCED))
                    }
                }
                else -> {
                    if (currentLocal.syncStatus != SyncStatus.PENDING) {
                        toUpsert.add(currentLocal.copy(syncStatus = SyncStatus.PENDING))
                    }
                }
            }
        }

        for ((id, pushedAt) in snapshotUpdatedAt) {
            if (id in handledIds) continue
            val currentLocal = currentById[id] ?: continue
            if (currentLocal.updatedAt <= pushedAt && currentLocal.syncStatus != SyncStatus.SYNCED) {
                toUpsert.add(currentLocal.copy(syncStatus = SyncStatus.SYNCED))
            }
        }

        if (toUpsert.isNotEmpty()) {
            dreamDao.upsertDreams(toUpsert)
        }

        SyncResult.Success(
            syncedCount = localSnapshot.size,
            pulledCount = appliedRemoteCount
        )
    }

    override suspend fun testConnection(
        primaryUrl: String,
        altUrl: String,
        token: String
    ): ConnectionTestResult = remoteDataSource.testConnection(primaryUrl, altUrl, token)

    override suspend fun transcribeAudio(
        audioFile: File,
        primaryUrl: String,
        altUrl: String,
        token: String
    ): Result<String> = remoteDataSource.transcribeAudio(audioFile, primaryUrl, altUrl, token)

    override suspend fun importDreams(dreams: List<Dream>): ImportResult = withContext(ioDispatcher) {
        var inserted = 0
        var updated = 0
        var skipped = 0

        val deduplicatedInput = dreams.associateBy { it.id }.values
        val existingById = dreamDao.getAllDreamsIncludingDeleted().associateBy { it.id }
        val toUpsert = ArrayList<com.example.data.local.DreamEntity>(deduplicatedInput.size)

        deduplicatedInput.forEach { imported ->
            val normalized = imported.copy(
                titulo = imported.titulo.trim(),
                relato = imported.relato.trim(),
                notas = imported.notas.trim(),
                customType = imported.customType.trim(),
                intensidad = imported.intensidad.coerceIn(1, 5),
                claridad = imported.claridad.coerceIn(1, 5),
                calidadSueno = imported.calidadSueno.coerceIn(1, 5),
                customEmotions = normalizeDistinctIgnoringCase(imported.customEmotions),
                etiquetas = imported.etiquetas.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
                personas = imported.personas.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
                lugares = imported.lugares.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            )
            val existing = existingById[normalized.id]
            when {
                existing == null -> {
                    toUpsert.add(normalized.toEntity())
                    inserted++
                }
                normalized.updatedAt > existing.updatedAt -> {
                    toUpsert.add(normalized.toEntity())
                    updated++
                }
                else -> {
                    skipped++
                }
            }
        }

        if (toUpsert.isNotEmpty()) {
            dreamDao.upsertDreams(toUpsert)
        }

        ImportResult(
            insertedCount = inserted,
            updatedCount = updated,
            skippedCount = skipped
        )
    }

    override suspend fun importFromJson(jsonString: String): Result<ImportResult> {
        val parsed = withContext(computeDispatcher) {
            DreamJsonSerializer.importFromJson(jsonString) to
                DreamJsonSerializer.parseCustomDreamTypesFromJson(jsonString)
        }
        val (dreamsResult, customTypes) = parsed
        return dreamsResult.mapCatching { dreams ->
            if (customTypes.isNotEmpty()) {
                importCustomDreamTypes(customTypes)
            }
            importDreams(dreams)
        }
    }

    override fun observeDraft(draftKey: String): Flow<DreamDraft?> =
        dreamDraftDao.observeDraft(draftKey)
            .map { it?.toDomain() }
            .flowOn(computeDispatcher)

    override suspend fun getDraft(draftKey: String): DreamDraft? = withContext(ioDispatcher) {
        dreamDraftDao.getDraft(draftKey)?.toDomain()
    }

    override suspend fun saveDraft(draft: DreamDraft) = withContext(ioDispatcher) {
        dreamDraftDao.upsertDraft(draft.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    override suspend fun deleteDraft(draftKey: String) = withContext(ioDispatcher) {
        dreamDraftDao.deleteDraft(draftKey)
    }

    override suspend fun renameCustomEmotionInDreams(oldName: String, newName: String) =
        withContext(ioDispatcher) {
            val cleanOld = oldName.trim()
            val cleanNew = newName.trim()
            if (cleanOld.isEmpty() || cleanNew.isEmpty()) return@withContext
            val now = System.currentTimeMillis()
            val toUpdate = dreamDao.getAllDreamsIncludingDeleted()
                .filter { entity ->
                    entity.customEmotions.any { it.equals(cleanOld, ignoreCase = true) }
                }
                .map { entity ->
                    val updatedList = normalizeDistinctIgnoringCase(
                        entity.customEmotions.map { current ->
                            if (current.equals(cleanOld, ignoreCase = true)) cleanNew else current
                        }
                    )
                    entity.copy(
                        customEmotions = updatedList,
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING
                    )
                }
            if (toUpdate.isNotEmpty()) {
                dreamDao.upsertDreams(toUpdate)
            }
        }

    override fun observeCustomDreamTypes(): Flow<List<CustomDreamType>> =
        customDreamTypeDao?.observeAll()
            ?.map { list -> list.map { it.toDomain() } }
            ?.flowOn(computeDispatcher)
            ?: flowOf(emptyList())

    override suspend fun getCustomDreamTypes(): List<CustomDreamType> = withContext(ioDispatcher) {
        customDreamTypeDao?.getAll()?.map { it.toDomain() }.orEmpty()
    }

    override suspend fun saveCustomDreamType(customType: CustomDreamType) = withContext(ioDispatcher) {
        val dao = customDreamTypeDao ?: return@withContext
        val cleanName = customType.name.trim()
        if (cleanName.isEmpty()) return@withContext
        val existing = dao.getAll().firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
        val normalized = if (existing != null) {
            existing.copy(
                name = cleanName,
                colorHex = customType.colorHex.trim().ifBlank { CustomDreamType.DEFAULT_COLOR_HEX }
            )
        } else {
            CustomDreamTypeEntity.fromDomain(customType.copy(name = cleanName))
        }
        dao.upsert(normalized)
    }

    override suspend fun updateCustomDreamType(
        id: String,
        newName: String,
        newColorHex: String
    ) = withContext(ioDispatcher) {
        val dao = customDreamTypeDao ?: return@withContext
        val cleanNew = newName.trim()
        if (cleanNew.isEmpty()) return@withContext
        val existing = dao.getById(id) ?: return@withContext
        val oldName = existing.name
        dao.upsert(
            existing.copy(
                name = cleanNew,
                colorHex = newColorHex.trim().ifBlank { existing.colorHex }
            )
        )
        if (!oldName.equals(cleanNew, ignoreCase = true) || oldName != cleanNew) {
            val now = System.currentTimeMillis()
            val toUpdate = dreamDao.getAllDreamsIncludingDeleted()
                .filter { it.customType.equals(oldName, ignoreCase = true) }
                .map {
                    it.copy(
                        customType = cleanNew,
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING
                    )
                }
            if (toUpdate.isNotEmpty()) {
                dreamDao.upsertDreams(toUpdate)
            }
        }
    }

    override suspend fun deleteCustomDreamType(id: String) {
        withContext(ioDispatcher) {
            customDreamTypeDao?.deleteById(id)
        }
    }

    override suspend fun importCustomDreamTypes(types: List<CustomDreamType>): Int =
        withContext(ioDispatcher) {
            val dao = customDreamTypeDao ?: return@withContext 0
            val existing = dao.getAll()
            val existingByName = existing.associateBy { it.name.lowercase() }.toMutableMap()
            val toUpsert = ArrayList<CustomDreamTypeEntity>()
            types.forEach { raw ->
                val cleanName = raw.name.trim()
                if (cleanName.isNotEmpty()) {
                    val key = cleanName.lowercase()
                    if (!existingByName.containsKey(key)) {
                        val entity = CustomDreamTypeEntity.fromDomain(raw.copy(name = cleanName))
                        toUpsert.add(entity)
                        existingByName[key] = entity
                    }
                }
            }
            if (toUpsert.isNotEmpty()) {
                dao.upsertAll(toUpsert)
            }
            toUpsert.size
        }

    companion object {
        private fun normalizeDistinctIgnoringCase(values: List<String>): List<String> {
            val seen = HashSet<String>()
            val result = ArrayList<String>()
            values.forEach { raw ->
                val clean = raw.trim()
                if (clean.isNotEmpty() && seen.add(clean.lowercase())) {
                    result.add(clean)
                }
            }
            return result
        }

        fun computeSuggestions(dreams: List<Dream>): DreamSuggestions {
            if (dreams.isEmpty()) return DreamSuggestions()
            return DreamSuggestions(
                tags = rankByFrequency(dreams.flatMap { it.etiquetas }),
                people = rankByFrequency(dreams.flatMap { it.personas }),
                places = rankByFrequency(dreams.flatMap { it.lugares })
            )
        }

        private fun rankByFrequency(values: List<String>): List<String> {
            if (values.isEmpty()) return emptyList()
            val counts = linkedMapOf<String, Int>()
            val displayNames = linkedMapOf<String, String>()
            values.forEach { raw ->
                val trimmed = raw.trim()
                if (trimmed.isNotEmpty()) {
                    val key = trimmed.lowercase()
                    counts[key] = (counts[key] ?: 0) + 1
                    displayNames.putIfAbsent(key, trimmed)
                }
            }
            return counts.entries
                .sortedByDescending { it.value }
                .mapNotNull { displayNames[it.key] }
        }
    }
}
