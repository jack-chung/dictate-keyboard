package dev.patrickgold.florisboard.app.settings.dictate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.dictate.provider.DiagnosticFile
import dev.patrickgold.florisboard.dictate.provider.DictateApiException.Kind
import dev.patrickgold.florisboard.dictate.provider.TranscriptionDiagnostics
import dev.patrickgold.florisboard.dictate.provider.TranscriptionEvent
import dev.patrickgold.jetpref.datastore.ui.Preference
import java.text.DateFormat
import java.util.Date

@Composable
internal fun TranscriptionDiagnosticsPreference() {
    var open by remember { mutableStateOf(false) }
    val title = stringResource(R.string.diagnostics_title)
    Preference(
        icon = Icons.Default.Error,
        title = title,
        summary = stringResource(R.string.diagnostics_summary),
        onClick = { open = true },
    )
    if (!open) return
    val context = LocalContext.current
    val history by TranscriptionDiagnostics.history.collectAsState()
    LaunchedEffect(context) { TranscriptionDiagnostics.load(context) }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.diagnostics_privacy, DiagnosticFile.LIMIT))
                val events = history?.getOrNull()
                when {
                    history == null -> Unit
                    events == null -> Text(stringResource(R.string.diagnostics_unavailable))
                    events.isEmpty() -> Text(stringResource(R.string.diagnostics_empty))
                    else -> {
                        val dateFormat = remember { DateFormat.getDateTimeInstance() }
                        for (event in events) {
                            HorizontalDivider()
                            Text(dateFormat.format(Date(event.timeMillis)), style = MaterialTheme.typography.labelMedium)
                            val provider = when (event.provider) {
                                TranscriptionEvent.Provider.GEMINI -> "Gemini"
                                TranscriptionEvent.Provider.GROQ -> "Groq"
                                TranscriptionEvent.Provider.LOCAL -> stringResource(R.string.diagnostics_local)
                                TranscriptionEvent.Provider.OTHER -> stringResource(R.string.diagnostics_other)
                            }
                            val name = if (event.fallback) stringResource(R.string.diagnostics_fallback, provider) else provider
                            Text(name + event.httpStatus?.let { " · HTTP $it" }.orEmpty(), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(event.advice()))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { open = false }) { Text(stringResource(R.string.dictate__prompt_library_close)) }
        },
        dismissButton = {
            TextButton(onClick = { TranscriptionDiagnostics.clear(context) }) {
                Text(stringResource(R.string.dictate__history_clear_confirm))
            }
        },
    )
}

private fun TranscriptionEvent.advice() = when (error) {
    null -> if (noSpeech) R.string.dictate__no_speech_detected else R.string.diagnostics_answered
    Kind.NETWORK -> R.string.diagnostics_network
    Kind.TIMEOUT -> R.string.diagnostics_timeout
    Kind.SERVER_ERROR -> R.string.diagnostics_server
    Kind.QUOTA_EXCEEDED -> R.string.diagnostics_quota
    Kind.INVALID_API_KEY -> R.string.diagnostics_key
    Kind.MODEL_UNAVAILABLE -> R.string.diagnostics_model
    Kind.CONTENT_SIZE_LIMIT, Kind.TEXT_SIZE_LIMIT -> R.string.diagnostics_size
    Kind.FORMAT_NOT_SUPPORTED -> R.string.diagnostics_format
    Kind.UNKNOWN -> R.string.diagnostics_unknown
}
