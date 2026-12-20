package dev.patrickgold.florisboard.dictate

import dev.patrickgold.florisboard.dictate.DictateController.OutputTarget
import dev.patrickgold.florisboard.dictate.provider.DictateApiException
import dev.patrickgold.florisboard.dictate.provider.ProviderAccount
import dev.patrickgold.florisboard.dictate.provider.TranscriptionFallback
import java.net.ConnectException
import java.net.SocketTimeoutException
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FallbackCaptureTest {
    private val overlay = OutputTarget.OVERLAY
    private val groq = ProviderAccount(providerId = "groq", apiKey = "test")

    @Test
    fun permissionBelongsToOneFreshRecordingAndDestination() {
        val capture = FallbackCapture(overlay, groq, "groq")
        assertFalse(capture.allows(overlay, false, groq))
        capture.startAllowed = true
        assertTrue(capture.allows(overlay, false, groq))
        assertFalse(capture.allows(overlay, true, groq))
        assertFalse(capture.allows(OutputTarget.IME, false, groq))
        assertFalse(capture.allows(overlay, false, groq.copy(apiKey = "changed")))
        assertTrue(capture.allowsOutage("groq"))
        assertFalse(capture.allowsOutage(""))
        assertFalse(FallbackCapture(overlay, groq, "").allowsOutage("groq"))
        val service = OutputTarget.RECOGNITION_SERVICE
        assertFalse(FallbackCapture(service, groq, "groq").apply { startAllowed = true }.allows(service, false, groq))
    }

    @Test
    fun selectedCloudCanHandleOutagesOnlyWithConsent() {
        val refused = DictateApiException.fromIo(ConnectException("refused"))
        val timeout = DictateApiException.fromIo(SocketTimeoutException("read timeout"))
        for (id in listOf("groq", "openai", "custom:home")) {
            assertTrue(TranscriptionFallback.takesOver(id, refused))
            assertFalse(TranscriptionFallback.takesOver(id, timeout, true))
            for (code in listOf(401, 403, 429, 500, 502, 503, 504)) {
                val failure = DictateApiException.fromHttp(code, null)
                assertFalse(TranscriptionFallback.takesOver(id, failure))
                assertTrue(TranscriptionFallback.takesOver(id, failure, true) == (code >= 500))
                assertFalse(TranscriptionFallback.takesOver("local", failure, true))
                assertFalse(TranscriptionFallback.takesOver("", failure, true))
            }
        }
    }

    @Test
    fun recheckSelectionAccountConsentAndFieldBeforeUpload() {
        val account = groq
        val check = FallbackCheck(overlay, account, verbatim = true, outage = true)
        assertTrue(check.permits(overlay, false, "groq", account, "groq", true))
        assertFalse(check.permits(overlay, false, "groq", account, "", true))
        assertFalse(check.permits(overlay, true, "groq", account, "groq", true))
        assertFalse(check.permits(overlay, false, "groq", account, "groq", false))
        assertFalse(check.permits(overlay, false, "groq", account.copy(apiKey = "changed"), "groq", true))
        assertFalse(check.permits(overlay, false, "openai", account, "openai", true))
        val unreachable = FallbackCheck(overlay, account, verbatim = true, outage = false)
        assertTrue(unreachable.permits(overlay, false, "groq", account, "", true))
        val legacy = FallbackCheck(overlay, account, verbatim = false, outage = false)
        assertFalse(legacy.permits(overlay, false, "groq", null, "", false))
        assertFalse(legacy.permits(overlay, false, "groq", account.copy(apiKey = "changed"), "", false))
        val ordinary = FallbackCheck(overlay, account, verbatim = false, outage = true)
        assertTrue(ordinary.permits(overlay, false, "groq", account, "groq", false))
    }
}
