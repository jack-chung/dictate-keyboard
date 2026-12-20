package dev.patrickgold.florisboard.dictate.overlay

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Main-thread markers only. Never retain a field, its content or an accessibility node. */
internal class UndoInsertions {
    var target = 0L
        private set
    var id = 0L
        private set

    fun targetChanged() { target++ }

    fun committed(startTarget: Long) {
        if (startTarget == target) id++
    }
}

/** A single opportunity per insertion, independent of bubble fade. All calls run on the main scope. */
internal class BubbleUndoOffer(
    private val scope: CoroutineScope,
    private var lastInsertion: Long,
    private val show: () -> Unit,
    private val hide: () -> Unit,
) {
    private var expiry: Job? = null
    private var keyboardWasShown = false

    fun update(insertion: Long, eligible: Boolean, keyboardShown: Boolean) {
        val fresh = insertion != lastInsertion
        // Consume even a hidden completion. A new field cannot inherit it when the bubble returns.
        lastInsertion = insertion
        val keyboardClosed = keyboardWasShown && !keyboardShown
        keyboardWasShown = keyboardShown
        if (!eligible || keyboardClosed) {
            dismiss()
        } else if (fresh) {
            expiry?.cancel()
            expiry = scope.launch {
                delay(3500L)
                expiry = null
                hide()
            }
            show()
        }
    }

    fun targetChanged(insertions: UndoInsertions) {
        insertions.targetChanged()
        // An Idle emission from the previous field may still be queued.
        lastInsertion = insertions.id
        dismiss()
    }

    fun dismiss() {
        expiry?.cancel()
        expiry = null
        hide()
    }
}
