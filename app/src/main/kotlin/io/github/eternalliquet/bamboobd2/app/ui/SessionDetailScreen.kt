package io.github.eternalliquet.bamboobd2.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.eternalliquet.bamboobd2.app.AppViewModel
import io.github.eternalliquet.bamboobd2.app.R
import io.github.eternalliquet.bamboobd2.app.live.recordingSeries
import io.github.eternalliquet.bamboobd2.core.model.LiveEventKind
import io.github.eternalliquet.bamboobd2.core.model.LiveRecording
import io.github.eternalliquet.bamboobd2.core.model.SessionRecord
import io.github.eternalliquet.bamboobd2.core.protocol.Mode01Catalog
import java.text.DateFormat
import java.util.Date

@Composable
fun SessionDetailScreen(vm: AppViewModel, id: String, onBack: () -> Unit) {
    var loaded by remember(id) { mutableStateOf<Result<SessionRecord?>?>(null) }
    LaunchedEffect(id) { loaded = Result.success(vm.load(id)) }
    DiagnosticScaffold(
        title = stringResource(R.string.session_title),
        banner = savedBanner(loaded?.getOrNull()?.provenance),
        navigationIcon = { BackButton(onBack) },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val record = loaded?.getOrNull()
            when {
                loaded == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                record == null -> BambooPanel {
                    Text(
                        stringResource(R.string.session_missing),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                else -> {
                    Column {
                        Text("${record.provenance} · ${record.sourceLabel}", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary)
                        Text(
                            stringResource(R.string.compare_started, DateFormat.getDateTimeInstance().format(Date(record.startedAt))),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SessionResults(record, showStatus = true, showReadings = record.recording == null) {
                        record.recording?.let { SavedRecording(it, record.complete) }
                        SessionSummaryActions(record)
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedRecording(recording: LiveRecording, complete: Boolean) {
    var allHistory by remember(recording) { mutableStateOf(false) }
    val elapsed = recording.events.lastOrNull()?.elapsedMillis
        ?: recording.samples.maxOfOrNull { it.elapsedMillis } ?: 0L
    BambooPanel {
        Text(
            stringResource(
                R.string.saved_recording_details, elapsed / 1000,
                stringResource(recordingStopReasonLabel(recording.stopReason)),
                stringResource(if (complete) R.string.saved_recording_complete else R.string.saved_recording_partial),
            ),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(stringResource(R.string.saved_recording_pauses, recording.events.count { it.kind == LiveEventKind.PAUSE }))
        Text(stringResource(R.string.saved_recording_selected,
            recording.selectedPids.mapNotNull { Mode01Catalog.lookup(it)?.pid }.joinToString().ifEmpty { "—" }))
        RecordingTrends(recordingSeries(recording.samples, recording.events, elapsed,
            if (allHistory) null else 60_000), elapsed, allHistory) { allHistory = it }
    }
}
