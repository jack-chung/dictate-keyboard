package dev.patrickgold.florisboard.dictate

import dev.patrickgold.florisboard.dictate.provider.ProviderAccount
import dev.patrickgold.florisboard.dictate.provider.TranscriptionRetry
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class GroqOutageFallbackTest {
    private val groq = ProviderAccount(providerId = "groq", apiKey = "test")

    @Test
    fun requiresConfirmedFreshCaptureFromSameSurface() {
        val overlay = DictateController.OutputTarget.OVERLAY
        val input = DictateController.OutputTarget.IME
        val capture = GroqCapture(overlay)
        assertFalse(capture.allows(overlay, false))
        capture.startAllowed = true
        assertTrue(capture.allows(overlay, false))
        assertFalse(capture.allows(overlay, true))
        assertFalse(capture.allows(input, false))
        assertFalse(GroqCapture(overlay).allows(overlay, false))
        val service = DictateController.OutputTarget.RECOGNITION_SERVICE
        assertFalse(GroqCapture(service).apply { startAllowed = true }.allows(service, false))
    }

    private fun resolve(
        enabled: Boolean = true,
        bilingual: Boolean = true,
        regular: Boolean = true,
        sensitive: Boolean = false,
        account: ProviderAccount? = groq,
        language: String = "en",
    ) = GroqOutageFallback.resolve(enabled, bilingual, regular, sensitive, account, language)

    @Test
    fun onlyConsentedRegularBilingualCapturesWithGroqCredentials() {
        assertNull(resolve(enabled = false))
        assertNull(resolve(bilingual = false))
        assertNull(resolve(regular = false))
        assertNull(resolve(sensitive = true))
        assertNull(resolve(account = null))
        assertNull(resolve(account = groq.copy(providerId = "custom:groq")))
        assertNull(resolve(account = groq.copy(apiKey = "  ")))
        assertNull(resolve(language = "zh"))
    }

    @Test
    fun pinsWhisperWithoutChangingAccountOrInheritingGeminiSettings() {
        val audio = File("prepared.m4a")
        for (model in listOf("", "whisper-large-v3-turbo", "chat")) {
            val account = groq.copy(transcriptionModel = model, transcriptionViaChat = true)
            for (language in listOf("en", "yue-HK", DictateLanguages.DETECT)) {
                val route = assertNotNull(resolve(account = account, language = language))
                val request = route.request(audio, "style")
                assertEquals(model, route.account.transcriptionModel)
                assertEquals("groq", route.engine.providerId)
                assertEquals("whisper-large-v3", request.model)
                assertEquals(request.model, route.engine.model)
                assertEquals(audio, request.audioFile)
                assertEquals("style", request.prompt)
                assertEquals(language.takeUnless { it == DictateLanguages.DETECT }, request.language)
                assertEquals(TranscriptionRetry.SINGLE_ATTEMPT, request.retry)
                assertFalse(request.bilingualVerbatim)
                assertNull(request.reasoningEffort)
                assertEquals(emptyList(), request.vocabulary)
                assertEquals(emptyList(), request.expectedLanguages)
            }
        }
    }
}
