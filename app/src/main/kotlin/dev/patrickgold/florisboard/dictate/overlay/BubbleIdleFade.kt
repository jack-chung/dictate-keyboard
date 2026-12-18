package dev.patrickgold.florisboard.dictate.overlay

import dev.patrickgold.florisboard.dictate.DictateController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Owns one idle deadline per visible, resting spell. All calls run on the bubble's main scope. */
internal class BubbleIdleFade(
    private val scope: CoroutineScope,
    private val currentState: () -> DictateController.UiState,
    private val applyDim: (Boolean) -> Unit,
) {
    private var enabledAndShown = false
    private var touching = false
    private var timer: Job? = null

    fun update(shown: Boolean, enabled: Boolean) {
        enabledAndShown = shown && enabled
        // Removing the touch window can end a gesture without sending a final touch event.
        if (!shown) touching = false
        reconcile()
    }

    fun touchStarted() {
        touching = true
        reconcile()
    }

    /** Both a release and a system-cancelled gesture end the interaction. */
    fun touchEnded() {
        touching = false
        reconcile()
    }

    // A parked keyboard notice can outlive a successful dictation when using a different IME.
    private fun canFade() = enabledAndShown && !touching && !BubbleVisibility.pinsBubble(currentState())

    private fun reconcile() {
        if (!canFade()) {
            timer?.cancel()
            timer = null
            applyDim(false)
        } else if (timer == null) {
            // Keep the completed job until wake-up so focus/window churn cannot restart the delay.
            timer = scope.launch {
                delay(3500L)
                // Recording can start before its combined flow emission reaches the bubble.
                if (canFade()) applyDim(true) else timer = null
            }
        }
    }
}
