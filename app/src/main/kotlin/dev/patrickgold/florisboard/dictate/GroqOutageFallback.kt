package dev.patrickgold.florisboard.dictate

import dev.patrickgold.florisboard.dictate.data.history.HistoryEngine
import dev.patrickgold.florisboard.dictate.provider.ProviderAccount
import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import dev.patrickgold.florisboard.dictate.provider.TranscriptionRequest
import dev.patrickgold.florisboard.dictate.provider.TranscriptionRetry
import java.io.File

/** Only the built-in Groq account can receive a second upload. Never inherit Gemini's request settings. */
internal class GroqOutageFallback private constructor(val account: ProviderAccount, val language: String) {
    val engine = HistoryEngine(
        ProviderRegistry.GROQ.id, account.displayName.ifBlank { ProviderRegistry.GROQ.displayName }, MODEL,
    )

    fun request(audio: File, prompt: String?) = TranscriptionRequest(
        audioFile = audio,
        model = MODEL,
        language = language.takeUnless { it == DictateLanguages.DETECT },
        prompt = prompt,
        retry = TranscriptionRetry.SINGLE_ATTEMPT,
    )

    companion object {
        private const val MODEL = "whisper-large-v3"

        fun resolve(
            enabled: Boolean,
            bilingual: Boolean,
            regularCapture: Boolean,
            sensitive: Boolean,
            account: ProviderAccount?,
            language: String,
        ): GroqOutageFallback? {
            if (!enabled || !bilingual || !regularCapture || sensitive) return null
            if (account == null || account.providerId != ProviderRegistry.GROQ.id || !account.hasKey) return null
            return when (language) {
                "en", "yue-HK", DictateLanguages.DETECT -> GroqOutageFallback(account, language)
                else -> null
            }
        }
    }
}

/** One instance per recording, so a delayed field check cannot authorize the next one. */
internal class GroqCapture(private val target: DictateController.OutputTarget) {
    var startAllowed = false

    fun allows(current: DictateController.OutputTarget, continued: Boolean) =
        startAllowed && !continued && current == target && target != DictateController.OutputTarget.RECOGNITION_SERVICE
}
