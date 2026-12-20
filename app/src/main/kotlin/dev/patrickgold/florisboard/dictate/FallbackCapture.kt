package dev.patrickgold.florisboard.dictate

import dev.patrickgold.florisboard.dictate.DictateController.OutputTarget
import dev.patrickgold.florisboard.dictate.provider.ProviderAccount

/** An asynchronous field check belongs to just one recording. No result means no second upload. */
internal class FallbackCapture(
    private val target: OutputTarget,
    private val selected: String,
    private val consent: String,
) {
    var startAllowed = false

    fun allows(current: OutputTarget, continued: Boolean, selectedNow: String) =
        startAllowed && !continued && current == target && target != OutputTarget.RECOGNITION_SERVICE &&
            selected.isNotEmpty() && selected == selectedNow

    fun allowsOutage(currentConsent: String) = consent == selected && consent == currentConsent && consent.isNotEmpty()
}

/** Rechecked after the original network call and again before uploading the fallback copy. */
internal class FallbackCheck(
    private val target: OutputTarget,
    private val account: ProviderAccount,
    val verbatim: Boolean,
    private val outage: Boolean,
) {
    fun permits(
        current: OutputTarget,
        sensitive: Boolean,
        selected: String,
        configured: ProviderAccount?,
        consent: String,
        bilingualEnabled: Boolean,
    ) = current == target && !sensitive && selected == account.providerId && configured == account &&
        (!outage || consent == selected) && (!verbatim || bilingualEnabled)
}
