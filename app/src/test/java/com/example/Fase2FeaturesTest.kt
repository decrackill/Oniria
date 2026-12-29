package com.example

import com.example.domain.model.Dream
import com.example.domain.model.DreamEmotion
import com.example.domain.model.DreamType
import com.example.ui.list.DreamFilterState
import com.example.ui.list.DreamListViewModel
import com.example.ui.security.AppLockManager
import com.example.ui.util.DayKey
import com.example.ui.util.dayKeyFromMillis
import com.example.ui.util.millisForDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Fase2FeaturesTest {

    @Test
    fun `combinable filters match tag, emotion, person, place, and date range together`() {
        val dec10 = millisForDay(DayKey(2026, 11, 10))
        val dec12 = millisForDay(DayKey(2026, 11, 12))
        val dec15 = millisForDay(DayKey(2026, 11, 15))

        val dreamA = Dream(
            id = "a",
            titulo = "Vuelo en el mar",
            relato = "Sobre las olas",
            fechaHora = dec12,
            tipo = DreamType.LUCIDO,
            emociones = listOf(DreamEmotion.ASOMBRO, DreamEmotion.PAZ),
            etiquetas = listOf("volar", "agua"),
            personas = listOf("Laura"),
            lugares = listOf("Océano")
        )
        val dreamB = Dream(
            id = "b",
            titulo = "Vuelo antiguo",
            relato = "Otro día fuera de rango",
            fechaHora = dec10,
            tipo = DreamType.LUCIDO,
            emociones = listOf(DreamEmotion.ASOMBRO),
            etiquetas = listOf("volar"),
            personas = listOf("Laura"),
            lugares = listOf("Océano")
        )
        val dreamC = Dream(
            id = "c",
            titulo = "Casa tranquila",
            relato = "En la sala",
            fechaHora = dec15,
            tipo = DreamType.NORMAL,
            emociones = listOf(DreamEmotion.PAZ),
            etiquetas = listOf("casa"),
            personas = listOf("Carlos"),
            lugares = listOf("Hogar")
        )

        val filters = DreamFilterState(
            selectedType = DreamType.LUCIDO,
            selectedTags = setOf("volar"),
            selectedEmotions = setOf(DreamEmotion.ASOMBRO),
            selectedPeople = setOf("Laura"),
            selectedPlaces = setOf("Océano"),
            dateFromMillis = dec11OrSame(dec12),
            dateToMillis = dec15
        )

        val result = DreamListViewModel.filterDreams(listOf(dreamA, dreamB, dreamC), filters)
        assertEquals(listOf("a"), result.map { it.id })
    }

    @Test
    fun `calendar groups dreams accurately by DayKey`() {
        val d1 = millisForDay(DayKey(2026, 11, 15), hour = 7, minute = 0)
        val d2 = millisForDay(DayKey(2026, 11, 15), hour = 23, minute = 15)
        val d3 = millisForDay(DayKey(2026, 11, 16), hour = 6, minute = 30)

        val dreams = listOf(
            Dream(id = "1", titulo = "S1", relato = "R1", fechaHora = d1),
            Dream(id = "2", titulo = "S2", relato = "R2", fechaHora = d2),
            Dream(id = "3", titulo = "S3", relato = "R3", fechaHora = d3)
        )
        val grouped = dreams.groupBy { dayKeyFromMillis(it.fechaHora) }

        assertEquals(2, grouped[DayKey(2026, 11, 15)]?.size)
        assertEquals(1, grouped[DayKey(2026, 11, 16)]?.size)
    }

    @Test
    fun `app lock PIN hashing and verification works reliably`() {
        val salt = AppLockManager.generateSalt()
        val hash = AppLockManager.hashPin("2580", salt)

        assertTrue(AppLockManager.verifyPin("2580", salt, hash))
        assertFalse(AppLockManager.verifyPin("0000", salt, hash))
        assertFalse(AppLockManager.verifyPin("", salt, hash))
    }

    private fun dec11OrSame(millis: Long): Long = millis
}
