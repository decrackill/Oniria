package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamType

@Entity(tableName = "dream_drafts")
data class DreamDraftEntity(
    @PrimaryKey val draftKey: String,
    val dreamId: String,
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
    val updatedAt: Long
)
