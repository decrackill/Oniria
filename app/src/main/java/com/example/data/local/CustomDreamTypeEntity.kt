package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.domain.model.CustomDreamType
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "custom_dream_types")
data class CustomDreamTypeEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: String,
    val createdAt: Long
) {
    fun toDomain(): CustomDreamType = CustomDreamType(
        id = id,
        name = name,
        colorHex = colorHex,
        createdAt = createdAt
    )

    companion object {
        fun fromDomain(model: CustomDreamType): CustomDreamTypeEntity = CustomDreamTypeEntity(
            id = model.id,
            name = model.name.trim(),
            colorHex = model.colorHex.trim().ifBlank { CustomDreamType.DEFAULT_COLOR_HEX },
            createdAt = model.createdAt
        )
    }
}

@Dao
interface CustomDreamTypeDao {
    @Query("SELECT * FROM custom_dream_types ORDER BY createdAt ASC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<CustomDreamTypeEntity>>

    @Query("SELECT * FROM custom_dream_types ORDER BY createdAt ASC, name COLLATE NOCASE ASC")
    suspend fun getAll(): List<CustomDreamTypeEntity>

    @Query("SELECT * FROM custom_dream_types WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CustomDreamTypeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomDreamTypeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CustomDreamTypeEntity>)

    @Query("DELETE FROM custom_dream_types WHERE id = :id")
    suspend fun deleteById(id: String)
}
