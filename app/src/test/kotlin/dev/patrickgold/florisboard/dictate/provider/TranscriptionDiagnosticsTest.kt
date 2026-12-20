package dev.patrickgold.florisboard.dictate.provider

import dev.patrickgold.florisboard.dictate.provider.DictateApiException.Kind
import dev.patrickgold.florisboard.dictate.provider.TranscriptionEvent.Provider
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TranscriptionDiagnosticsTest {
    private fun withDirectory(test: (File) -> Unit) {
        val directory = createTempDirectory().toFile()
        try {
            test(directory)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun keepsOnlySafeMetadata() = withDirectory { directory ->
        val error = DictateApiException(
            Kind.NETWORK, "private response", IOException("private endpoint"), 98765, "private code",
        )
        val event = checkNotNull(TranscriptionEvent.create("private account", error, false, false))
        assertEquals(Provider.OTHER, event.provider)
        assertEquals(Kind.NETWORK, event.error)
        assertNull(event.httpStatus)
        DiagnosticFile(directory).append(event)
        val text = directory.listFiles()!!.single().readText()
        assertFalse(text.contains("private"))
        assertFalse(text.contains("98765"))
        assertEquals(listOf(event), DiagnosticFile(directory).read())
    }

    @Test
    fun skipsSensitiveFailuresAndRoutineSuccess() {
        val id = ProviderRegistry.GEMINI.id
        val error = DictateApiException.fromHttp(503, null)
        assertNull(TranscriptionEvent.create(id, error, false, true))
        assertNull(TranscriptionEvent.create(id, error, true, true))
        assertNull(TranscriptionEvent.create(id, null, true, true))
        assertNull(TranscriptionEvent.create(id, null, false, false))
    }

    @Test
    fun storesQuotaOutageAndFallbackResults() = withDirectory { directory ->
        val gemini = ProviderRegistry.GEMINI.id
        val groq = ProviderRegistry.GROQ.id
        val file = DiagnosticFile(directory)
        val silent = checkNotNull(TranscriptionEvent.create(groq, null, true, false, noSpeech = true))
        file.append(silent)
        assertTrue(file.read().single().noSpeech)
        file.clear()
        file.append(checkNotNull(TranscriptionEvent.create(gemini, DictateApiException.fromHttp(503, null), false, false)))
        file.append(checkNotNull(TranscriptionEvent.create(groq, DictateApiException.fromHttp(429, null), true, false)))
        file.append(checkNotNull(TranscriptionEvent.create(groq, null, true, false)))
        val events = DiagnosticFile(directory).read()
        assertEquals(listOf(Provider.GROQ, Provider.GROQ, Provider.GEMINI), events.map { it.provider })
        assertEquals(listOf(null, 429, 503), events.map { it.httpStatus })
        assertEquals(listOf(null, Kind.QUOTA_EXCEEDED, Kind.SERVER_ERROR), events.map { it.error })
        assertEquals(listOf(true, true, false), events.map { it.fallback })
    }

    @Test
    fun boundedNewestFirstAndClearSurvivesReopen() = withDirectory { directory ->
        val file = DiagnosticFile(directory)
        assertTrue(file.read().isEmpty())
        repeat(DiagnosticFile.LIMIT + 1) {
            file.append(TranscriptionEvent(it.toLong(), Provider.GEMINI, Kind.TIMEOUT, null, false))
        }
        val history = DiagnosticFile(directory).read()
        assertEquals((DiagnosticFile.LIMIT downTo 1).map { it.toLong() }, history.map { it.timeMillis })
        file.clear()
        assertTrue(DiagnosticFile(directory).read().isEmpty())
        assertTrue(directory.listFiles()!!.isEmpty())
    }
}
