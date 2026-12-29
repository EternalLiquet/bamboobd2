package io.github.eternalliquet.bamboobd2.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.eternalliquet.bamboobd2.app.AppViewModel
import io.github.eternalliquet.bamboobd2.app.R
import io.github.eternalliquet.bamboobd2.app.saved.filterSavedSessions
import io.github.eternalliquet.bamboobd2.core.model.Provenance
import io.github.eternalliquet.bamboobd2.core.model.SessionRecord
import io.github.eternalliquet.bamboobd2.core.storage.StoredSession
import java.text.DateFormat
import java.util.Date

@Composable
fun SavedSessionsScreen(vm: AppViewModel, onOpen: (String) -> Unit, onCompare: (String, String) -> Unit, onBack: () -> Unit) {
    LaunchedEffect(Unit) { vm.refreshSaved() }
    val saved by vm.saved.collectAsStateWithLifecycle()
    var codeQuery by rememberSaveable { mutableStateOf("") }
    var sourceName by rememberSaveable { mutableStateOf("") }
    val source = Provenance.entries.firstOrNull { it.name == sourceName }
    var sourceMenu by remember { mutableStateOf(false) }
    var comparing by remember { mutableStateOf(false) }
    var firstId by remember { mutableStateOf<String?>(null) }
    var secondId by remember { mutableStateOf<String?>(null) }
    fun resetPicker() { comparing = false; firstId = null; secondId = null }
    val filtered = filterSavedSessions(saved, codeQuery, source)
    val visibleReadable = filtered.filterIsInstance<StoredSession.Readable>()
    val allReadable = saved.filterIsInstance<StoredSession.Readable>()
    LaunchedEffect(visibleReadable.map { it.record.id }) {
        val ids = visibleReadable.map { it.record.id }
        if (firstId !in ids) { firstId = null; secondId = null }
        if (secondId !in ids) secondId = null
    }
    val first = visibleReadable.firstOrNull { it.record.id == firstId }?.record
    val second = visibleReadable.firstOrNull { it.record.id == secondId }?.record
    val sameSourceType = first != null && second != null && first.provenance == second.provenance
    val activeFilters = codeQuery.isNotBlank() || source != null
    val actionColumns = if (LocalDensity.current.fontScale > 1.25f) 1 else 2
    val actionPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    BackHandler(comparing) { resetPicker() }
    DiagnosticScaffold(
        title = stringResource(R.string.saved_sessions),
        banner = R.string.saved_banner,
        navigationIcon = { BackButton { if (comparing) resetPicker() else onBack() } },
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxWidth(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(key = "finder_controls") {
                BambooPanel {
                    OutlinedTextField(
                        value = codeQuery, onValueChange = { resetPicker(); codeQuery = it },
                        label = { Text(stringResource(R.string.finder_code_label)) },
                        placeholder = { Text(stringResource(R.string.finder_code_hint)) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        maxItemsInEachRow = actionColumns,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(modifier = Modifier.weight(1.25f)) {
                            OutlinedButton(
                                onClick = { sourceMenu = true },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                contentPadding = actionPadding,
                            ) {
                                Text(stringResource(R.string.finder_source_label, sourceLabel(source)))
                            }
                            DropdownMenu(expanded = sourceMenu, onDismissRequest = { sourceMenu = false }) {
                                val choices: List<Provenance?> = listOf(null) + Provenance.entries
                                choices.forEach { choice ->
                                    DropdownMenuItem(text = { Text(sourceLabel(choice)) }, onClick = {
                                        sourceMenu = false
                                        resetPicker()
                                        sourceName = choice?.name ?: ""
                                    })
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { resetPicker(); codeQuery = ""; sourceName = "" },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentPadding = actionPadding,
                        ) { Text(stringResource(R.string.finder_clear)) }
                    }
                    Text(
                        pluralStringResource(R.plurals.finder_match_count, visibleReadable.size, visibleReadable.size),
                        style = type.titleSmall,
                    )
                    if (codeQuery.isNotBlank()) {
                        Text(stringResource(R.string.finder_scope), style = type.bodySmall, color = colors.onSurfaceVariant)
                    }
                    if (saved.any { it is StoredSession.Unreadable }) {
                        Text(stringResource(R.string.finder_unreadable_notice), style = type.bodySmall, color = colors.tertiary)
                    }
                    if (comparing) {
                        Text(stringResource(R.string.compare_vehicle_notice), style = type.bodyMedium)
                        Text(stringResource(R.string.compare_picker_progress,
                            first?.let { "${it.provenance} · ${DateFormat.getDateTimeInstance().format(Date(it.startedAt))}" } ?: "—",
                            second?.let { "${it.provenance} · ${DateFormat.getDateTimeInstance().format(Date(it.startedAt))}" } ?: "—"),
                            style = type.labelLarge)
                        if (first != null && second != null && !sameSourceType) {
                            Text(stringResource(R.string.compare_same_provenance), style = type.bodyMedium, color = colors.tertiary)
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            maxItemsInEachRow = actionColumns,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = ::resetPicker,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                contentPadding = actionPadding,
                            ) { Text(stringResource(R.string.cancel)) }
                            Button(
                                onClick = {
                                    val a = requireNotNull(firstId)
                                    val b = requireNotNull(secondId)
                                    resetPicker()
                                    onCompare(a, b)
                                },
                                enabled = sameSourceType && firstId != secondId,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                colors = bambooButtonColors(),
                                contentPadding = actionPadding,
                            ) { Text(stringResource(R.string.compare_open)) }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { comparing = true; firstId = null; secondId = null },
                            enabled = visibleReadable.size >= 2,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            colors = bambooFlatButtonColors(),
                        ) { Text(stringResource(R.string.compare_choose)) }
                        if (visibleReadable.size < 2) Text(
                            stringResource(if (activeFilters && allReadable.size >= 2) R.string.finder_compare_clear else R.string.compare_need_two),
                            style = type.bodySmall, color = colors.onSurfaceVariant,
                        )
                    }
                    if (saved.isEmpty()) Text(stringResource(R.string.no_saved_sessions), style = type.titleMedium)
                    else if (activeFilters && visibleReadable.isEmpty()) {
                        Text(stringResource(R.string.finder_no_matches), style = type.titleMedium)
                    }
                }
            }
            items(filtered, key = { it.fileName }) { entry ->
                when (entry) {
                    is StoredSession.Readable -> {
                        val id = entry.record.id
                        val choice = if (!comparing) null else when (id) {
                            firstId -> R.string.compare_first
                            secondId -> R.string.compare_second
                            else -> R.string.compare_select
                        }
                        SavedSessionRow(entry.record, choice) {
                            if (!comparing) onOpen(id)
                            else if (firstId == null || id == firstId) {
                                firstId = if (id == firstId) null else id
                                secondId = null
                            } else secondId = id
                        }
                    }
                    is StoredSession.Unreadable -> BambooPanel {
                        Text(stringResource(R.string.unreadable_file, entry.fileName, entry.reason),
                            style = type.bodyMedium, color = colors.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedSessionRow(record: SessionRecord, choice: Int?, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val chosen = choice == R.string.compare_first || choice == R.string.compare_second
    val recording = record.recording
    val status = if (recording == null) statusText(record) else {
        val elapsed = recording.events.lastOrNull()?.elapsedMillis
            ?: recording.samples.maxOfOrNull { it.elapsedMillis } ?: 0L
        stringResource(R.string.saved_recording_row, elapsed / 1000,
            stringResource(recordingStopReasonLabel(recording.stopReason)),
            stringResource(if (record.complete) R.string.saved_recording_complete else R.string.saved_recording_partial))
    }
    val statusColor = scanStatusColor(record.scanStatus)
    val choiceLabel = choice?.let { stringResource(it) }
    BambooPanel(
        Modifier
            .then(if (chosen) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (choice != null) selected = chosen },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                DateFormat.getDateTimeInstance().format(Date(record.startedAt)),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            if (chosen || choice == null) {
                Icon(
                    if (chosen) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = colors.primary,
                )
            }
        }
        Text(
            buildAnnotatedString {
                if (choiceLabel != null) append("$choiceLabel · ")
                withStyle(SpanStyle(color = colors.primary, fontWeight = FontWeight.SemiBold)) {
                    append(record.provenance.name)
                }
                if (choiceLabel == null) append(" · ${record.sourceLabel}")
                append(" · ")
                withStyle(SpanStyle(color = statusColor, fontWeight = FontWeight.SemiBold)) { append(status) }
            },
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun sourceLabel(source: Provenance?): String = when (source) {
    null -> stringResource(R.string.finder_source_all)
    Provenance.SIMULATED -> stringResource(R.string.finder_source_simulated)
    Provenance.REPLAY -> stringResource(R.string.finder_source_replay)
    Provenance.LIVE -> stringResource(R.string.finder_source_live)
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
    }
}
