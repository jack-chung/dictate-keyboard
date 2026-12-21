package dev.patrickgold.florisboard.dictate

import dev.patrickgold.florisboard.dictate.DictateController.OutputTarget
import dev.patrickgold.florisboard.dictate.provider.ProviderAccount

/** An asynchronous field check belongs to just one recording. No result means no second upload. */
internal class FallbackCapture(
    private val target: OutputTarget,
    private val destination: ProviderAccount,
    private val consent: String,
    val cleanupEnabled: Boolean = false,
) {
    var startAllowed = false

    fun allows(current: OutputTarget, continued: Boolean, selectedNow: ProviderAccount) =
        startAllowed && !continued && current == target && target != OutputTarget.RECOGNITION_SERVICE &&
            destination == selectedNow

    fun allowsOutage(currentConsent: String) = consent == destination.providerId && consent == currentConsent && consent.isNotEmpty()
}

/** Rechecked after the original network call and again before uploading the fallback copy. */
internal class FallbackCheck(
    private val target: OutputTarget,
    val account: ProviderAccount,
    val verbatim: Boolean,
    private val outage: Boolean,
) {
    val guarded = verbatim || outage

    fun permits(
        current: OutputTarget,
        sensitive: Boolean,
        selected: String,
        configured: ProviderAccount?,
        consent: String,
        bilingualEnabled: Boolean,
    ) = selected == account.providerId && configured == account &&
        (!guarded || (current == target && !sensitive)) &&
        (!outage || consent == selected) && (!verbatim || bilingualEnabled)
}
