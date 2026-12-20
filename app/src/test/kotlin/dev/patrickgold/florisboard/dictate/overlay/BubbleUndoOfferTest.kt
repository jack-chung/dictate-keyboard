package dev.patrickgold.florisboard.dictate.overlay

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BubbleUndoOfferTest {
    private var shown = false
    private var offers = 0
    private fun show() {
        shown = true
        offers++
    }
    private fun hide() {
        shown = false
    }

    @Test
    fun `expiry is independent of fade and idle churn cannot extend or renew it`() = runTest {
        val undo = BubbleUndoOffer(this, 0, ::show, ::hide)
        undo.update(1, eligible = true, keyboardShown = true)
        advanceTimeBy(2500)
        undo.update(1, eligible = true, keyboardShown = true)
        advanceTimeBy(1000)
        assertTrue(shown)
        runCurrent()
        assertFalse(shown)
        undo.update(1, eligible = true, keyboardShown = true)
        assertEquals(1, offers)
    }

    @Test
    fun `closing Gboard with focus retained and reopening it cannot restore Undo`() = runTest {
        val undo = BubbleUndoOffer(this, 0, ::show, ::hide)
        undo.update(1, eligible = true, keyboardShown = true)
        assertTrue(shown)
        undo.update(1, eligible = true, keyboardShown = false)
        assertFalse(shown)
        undo.update(1, eligible = true, keyboardShown = true)
        assertFalse(shown)
        // A fresh insertion gets its own deadline, including when no soft keyboard was open.
        undo.update(1, eligible = false, keyboardShown = false)
        undo.update(2, eligible = true, keyboardShown = false)
        assertTrue(shown)
    }

    @Test
    fun `hidden completions and returns from a cancelled or empty dictation stay dismissed`() = runTest {
        val undo = BubbleUndoOffer(this, 5, ::show, ::hide)
        undo.update(5, eligible = true, keyboardShown = true)
        undo.update(6, eligible = false, keyboardShown = true)
        undo.update(6, eligible = true, keyboardShown = true)
        assertEquals(0, offers)
        undo.update(7, eligible = true, keyboardShown = true)
        undo.update(7, eligible = false, keyboardShown = true)
        assertFalse(shown)
        undo.update(7, eligible = true, keyboardShown = true)
        assertEquals(1, offers)
    }

    @Test
    fun `tap hide or dim ends the offer and its old timer cannot hide a fresh insertion`() = runTest {
        val undo = BubbleUndoOffer(this, 0, ::show, ::hide)
        undo.update(1, eligible = true, keyboardShown = true)
        advanceTimeBy(2000)
        undo.dismiss()
        undo.update(1, eligible = true, keyboardShown = true)
        assertFalse(shown)
        undo.update(2, eligible = true, keyboardShown = true)
        advanceTimeBy(1501)
        assertTrue(shown)
        advanceTimeBy(2000)
        assertFalse(shown)
        assertEquals(2, offers)
    }

    @Test
    fun `changing fields during a write or before idle delivery discards the previous offer`() = runTest {
        val writes = UndoInsertions()
        val undo = BubbleUndoOffer(this, writes.id, ::show, ::hide)
        val original = writes.target
        undo.targetChanged(writes)
        writes.committed(original)
        undo.update(writes.id, eligible = true, keyboardShown = true)
        assertFalse(shown)
        writes.committed(writes.target)
        undo.targetChanged(writes)
        undo.update(writes.id, eligible = true, keyboardShown = true)
        assertFalse(shown)
        writes.committed(writes.target)
        undo.update(writes.id, eligible = true, keyboardShown = true)
        assertTrue(shown)
        undo.targetChanged(writes)
        assertFalse(shown)
    }
}
