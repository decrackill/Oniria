package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.editor.AudioDictationController
import com.example.ui.editor.DictationTextInserter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceDictationTest {

    @Test
    fun `insertAtCursor appends cleanly without erasing existing text`() {
        val (text, cursor) = DictationTextInserter.insertAtCursor(
            currentText = "Caminaba por la playa",
            cursorPosition = 21,
            dictatedSegment = "bajo la luna"
        )
        assertEquals("Caminaba por la playa bajo la luna", text)
        assertEquals(text.length, cursor)
    }

    @Test
    fun `insertAtCursor inserts in the middle at cursor position with proper spacing`() {
        val original = "Soñé que por un bosque"
        val cursorAfterQue = "Soñé que".length
        val (text, newCursor) = DictationTextInserter.insertAtCursor(
            currentText = original,
            cursorPosition = cursorAfterQue,
            dictatedSegment = "volaba"
        )
        assertEquals("Soñé que volaba por un bosque", text)
        assertEquals("Soñé que volaba".length, newCursor)
    }

    @Test
    fun `insertAtCursor avoids extra space before punctuation`() {
        val (text, cursor) = DictationTextInserter.insertAtCursor(
            currentText = "Todo brillaba",
            cursorPosition = 13,
            dictatedSegment = ", luego desapareció."
        )
        assertEquals("Todo brillaba, luego desapareció.", text)
        assertEquals(text.length, cursor)
    }

    @Test
    fun `formatDuration formats mm ss cleanly`() {
        assertEquals("00:00", DictationTextInserter.formatDuration(0))
        assertEquals("00:09", DictationTextInserter.formatDuration(9))
        assertEquals("02:05", DictationTextInserter.formatDuration(125))
    }

    @Test
    fun `pending m4a audio is preserved when offline and retried when back online`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dreamId = "test-retry-dream"
        val pendingDir = File(context.filesDir, "pending_dictation").apply { mkdirs() }
        val pendingFile = File(pendingDir, "pending_$dreamId.m4a")
        pendingFile.writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x04))

        var shouldFail = true
        val committed = mutableListOf<String>()

        val controller = AudioDictationController(
            context = context,
            dreamId = dreamId,
            onTranscribeAudio = { file ->
                assertTrue(file.exists())
                if (shouldFail) {
                    Result.failure(java.io.IOException("Sin red"))
                } else {
                    Result.success("Texto transcrito al recuperar conexión.")
                }
            },
            onCommitText = { committed.add(it) }
        )

        assertTrue(controller.hasPendingAudio)
        assertNotNull(controller.pendingAudioFile)

        // First attempt fails -> file must remain on disk for retry
        controller.retryPendingTranscription(this)
        testScheduler.advanceUntilIdle()

        assertTrue(controller.hasPendingAudio)
        assertTrue(pendingFile.exists())
        assertTrue(controller.errorMessage.orEmpty().contains("reintentar", ignoreCase = true))
        assertTrue(committed.isEmpty())

        // Second attempt succeeds -> text inserted and pending file cleaned up
        shouldFail = false
        controller.retryPendingTranscription(this)
        testScheduler.advanceUntilIdle()

        assertFalse(controller.hasPendingAudio)
        assertNull(controller.pendingAudioFile)
        assertFalse(pendingFile.exists())
        assertEquals(listOf("Texto transcrito al recuperar conexión."), committed)
    }
}
