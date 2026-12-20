package dev.patrickgold.florisboard.dictate.provider

import android.content.Context
import dev.patrickgold.florisboard.BuildConfig
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** No free text, even for custom accounts. A null error denotes a fallback that responded. */
@Serializable
internal data class TranscriptionEvent(
    val timeMillis: Long,
    val provider: Provider,
    val error: DictateApiException.Kind?,
    val httpStatus: Int?,
    val fallback: Boolean,
    val noSpeech: Boolean = false,
) {
    enum class Provider { GEMINI, GROQ, LOCAL, OTHER }

    init {
        require(error != null || fallback)
        require(httpStatus == null || httpStatus in 400..599)
    }

    companion object {
        fun create(
            providerId: String,
            failure: DictateApiException?,
            fallback: Boolean,
            sensitive: Boolean,
            noSpeech: Boolean = false,
        ): TranscriptionEvent? {
            if (sensitive || (failure == null && !fallback)) return null
            val provider = when (providerId) {
                ProviderRegistry.GEMINI.id -> Provider.GEMINI
                ProviderRegistry.GROQ.id -> Provider.GROQ
                ProviderRegistry.LOCAL.id -> Provider.LOCAL
                else -> Provider.OTHER
            }
            return TranscriptionEvent(
                System.currentTimeMillis(), provider, failure?.kind,
                failure?.httpStatus?.takeIf { it in 400..599 }, fallback, noSpeech,
            )
        }
    }
}

internal class DiagnosticFile(directory: File) {
    private val file = File(directory, "transcription-events.json")
    private val pending = File(directory, "transcription-events.tmp")

    fun read(): List<TranscriptionEvent> {
        if (!file.exists()) return emptyList()
        return Json.decodeFromString<List<TranscriptionEvent>>(file.readText()).take(LIMIT)
    }

    fun append(event: TranscriptionEvent): List<TranscriptionEvent> {
        val events = (listOf(event) + read()).take(LIMIT)
        pending.writeText(Json.encodeToString(events))
        Files.move(pending.toPath(), file.toPath(), ATOMIC_MOVE)
        return events
    }

    fun clear(): List<TranscriptionEvent> {
        Files.deleteIfExists(pending.toPath())
        Files.deleteIfExists(file.toPath())
        return emptyList()
    }

    companion object {
        const val LIMIT = 20
    }
}

internal object TranscriptionDiagnostics {
    // Serialize appends, reads and clears from the IME and settings. Never delay a fallback for disk I/O.
    private val worker = Executors.newSingleThreadExecutor()
    private val state = MutableStateFlow<Result<List<TranscriptionEvent>>?>(null)
    val history = state.asStateFlow()

    private fun update(context: Context, operation: DiagnosticFile.() -> List<TranscriptionEvent>) {
        val app = context.applicationContext
        worker.execute {
            state.value = runCatching { DiagnosticFile(app.noBackupFilesDir).operation() }
        }
    }

    fun load(context: Context) = update(context) { read() }

    fun clear(context: Context) = update(context) { clear() }

    fun record(
        context: Context,
        providerId: String,
        failure: DictateApiException?,
        fallback: Boolean,
        sensitive: Boolean,
        noSpeech: Boolean = false,
    ) {
        if (BuildConfig.FLAVOR != "custom") return
        val event = TranscriptionEvent.create(providerId, failure, fallback, sensitive, noSpeech) ?: return
        update(context) { append(event) }
    }
}
