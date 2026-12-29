package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamType
import com.example.domain.model.SyncStatus
import org.json.JSONArray

@Entity(
    tableName = "dreams",
    indices = [
        Index(value = ["deleted", "fechaHora", "createdAt"]),
        Index(value = ["deleted", "updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class DreamEntity(
    @PrimaryKey val id: String,
    val titulo: String,
    val relato: String,
    val fechaHora: Long,
    val tipo: DreamType,
    val customType: String = "",
    val emociones: List<DreamEmotion>,
    val customEmotions: List<String> = emptyList(),
    val intensidad: Int,
    val claridad: Int,
    val etiquetas: List<String>,
    val personas: List<String>,
    val lugares: List<String>,
    val calidadSueno: Int,
    val notas: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deleted: Boolean,
    val syncStatus: SyncStatus
)

class DreamTypeConverters {
    @TypeConverter
    fun fromStringList(value: List<String>): String {
        val array = JSONArray()
        value.forEach { array.put(it) }
        return array.toString()
    }

    @TypeConverter
    fun toStringList(value: String): List<String> {
        if (value.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(value)
            List(array.length()) { index -> array.getString(index) }
        }.getOrDefault(emptyList())
    }

    @TypeConverter
    fun fromEmotionList(value: List<DreamEmotion>): String {
        val array = JSONArray()
        value.forEach { array.put(it.name) }
        return array.toString()
    }

    @TypeConverter
    fun toEmotionList(value: String): List<DreamEmotion> {
        if (value.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(value)
            buildList {
                for (i in 0 until array.length()) {
                    val name = array.getString(i)
                    DreamEmotion.entries.firstOrNull { it.name == name }?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    @TypeConverter
    fun fromDreamType(value: DreamType): String = value.name

    @TypeConverter
    fun toDreamType(value: String): DreamType =
        DreamType.entries.firstOrNull { it.name == value } ?: DreamType.NORMAL

    @TypeConverter
    fun fromSyncStatus(value: SyncStatus): String = value.name

    @TypeConverter
    fun toSyncStatus(value: String): SyncStatus =
        SyncStatus.entries.firstOrNull { it.name == value } ?: SyncStatus.PENDING
}
