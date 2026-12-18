package dev.patrickgold.florisboard.dictate.overlay

import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.DictateController.UiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BubbleIdleFadeTest {
    private var state: UiState = UiState.Idle
    private var dimmed = false
    private var fades = 0

    private fun applyDim(dim: Boolean) {
        dimmed = dim
        if (dim) fades++
    }

    @Test
    fun `touch wakes and a cancelled or released gesture gets a fresh delay`() = runTest {
        val fade = BubbleIdleFade(this, { state }, ::applyDim)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(3501)
        assertTrue(dimmed)
        fade.touchStarted()
        assertFalse(dimmed)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(5000)
        assertFalse(dimmed)
        fade.touchEnded()
        advanceTimeBy(3499)
        assertFalse(dimmed)
        advanceTimeBy(1)
        runCurrent()
        assertTrue(dimmed)
    }

    @Test
    fun `successful transcription starts a full idle delay even if an earlier deadline was pending`() = runTest {
        val fade = BubbleIdleFade(this, { state }, ::applyDim)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(3000)
        state = UiState.Transcribing(startedAtMs = 3000L)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(200)
        state = UiState.Idle
        fade.update(shown = true, enabled = true)
        advanceTimeBy(3500)
        assertEquals(0, fades)
        runCurrent()
        assertTrue(dimmed)
        assertEquals(1, fades)
    }

    @Test
    fun `a parked interrupted recording gets an idle deadline`() = runTest {
        val fade = BubbleIdleFade(this, { state }, ::applyDim)
        state = UiState.Interrupted(seconds = 12L)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(3500)
        assertFalse(dimmed)
        runCurrent()
        assertTrue(dimmed)
    }

    @Test
    fun `focus churn and parked keyboard notices do not extend the deadline`() = runTest {
        val fade = BubbleIdleFade(this, { state }, ::applyDim)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(2000)
        state = UiState.Promo(DictateController.PromoKind.RATE)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(1501)
        assertTrue(dimmed)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(4000)
        assertEquals(1, fades)
    }

    @Test
    fun `work interrupts the timer and a parked retry can fade after the error flash`() = runTest {
        val fade = BubbleIdleFade(this, { state }, ::applyDim)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(3000)
        state = UiState.Recording(startedAtMs = 3000L)
        advanceTimeBy(501) // Recording began before its flow emission arrived.
        assertFalse(dimmed)
        for (busy in listOf(state, UiState.Transcribing(startedAtMs = 4000L), UiState.Rewording("Test"))) {
            state = busy
            fade.update(shown = true, enabled = true)
            advanceTimeBy(4000)
            assertFalse(dimmed)
        }
        state = UiState.Error("Offline", action = DictateController.ErrorAction.RESEND)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(2000)
        assertFalse(dimmed)
        advanceTimeBy(1501)
        assertTrue(dimmed)
    }

    @Test
    fun `disabling wakes immediately and enabling starts a fresh timer`() = runTest {
        val fade = BubbleIdleFade(this, { state }, ::applyDim)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(3501)
        fade.update(shown = true, enabled = false)
        assertFalse(dimmed)
        advanceTimeBy(4000)
        assertFalse(dimmed)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(3501)
        assertTrue(dimmed)
    }

    @Test
    fun `removing the window cancels the old timer and clears an unfinished gesture`() = runTest {
        val fade = BubbleIdleFade(this, { state }, ::applyDim)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(3000)
        fade.update(shown = false, enabled = true)
        advanceTimeBy(1000)
        assertFalse(dimmed)
        fade.update(shown = true, enabled = true)
        fade.touchStarted()
        fade.update(shown = false, enabled = true)
        fade.update(shown = true, enabled = true)
        advanceTimeBy(3501)
        assertTrue(dimmed)
    }
}
