package io.github.eternalliquet.bamboobd2.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.eternalliquet.bamboobd2.app.R
import io.github.eternalliquet.bamboobd2.app.connection.ConnectionState
import io.github.eternalliquet.bamboobd2.app.connection.VehicleStatus
import io.github.eternalliquet.bamboobd2.core.manufacturer.VehicleProfile
import io.github.eternalliquet.bamboobd2.core.protocol.ReplayScript
import io.github.eternalliquet.bamboobd2.core.reader.FakeScenario

@Composable
fun HomeScreen(
    replays: List<ReplayScript>,
    liveResultPending: Boolean,
    pendingRecording: Boolean = false,
    connection: ConnectionState = ConnectionState.NotSetUp,
    profiles: List<VehicleProfile> = emptyList(),
    /** A scan or recording holds the connection. */
    connectionBusy: Boolean = false,
    vehicleActions: VehicleActions? = null,
    /** The "Export diagnostic log" action, shown with the other tools. */
    diagnosticExport: @Composable () -> Unit = {},
    onStart: (FakeScenario) -> Unit,
    onStartReplay: (String) -> Unit,
    onOpenSaved: () -> Unit,
    onOpenBench: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenExperiment: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenJournal: () -> Unit,
    onOpenPendingLive: () -> Unit,
    onDiscardPendingLive: () -> Unit,
) {
    // "fake:<scenario>" or "replay:<script id>", so the choice survives recreation.
    var selected by rememberSaveable { mutableStateOf("fake:${FakeScenario.NO_CODES.name}") }
    DiagnosticScaffold(title = stringResource(R.string.app_name), banner = R.string.home_banner) { padding ->
        Column(
            modifier = Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Preserve pending results above the vehicle controls, even after connection loss.
            if (liveResultPending) {
                BambooPanel {
                    Text(stringResource(if (pendingRecording) R.string.pending_recording else R.string.pending_live),
                        style = MaterialTheme.typography.titleMedium)
                    Button(onClick = onOpenPendingLive, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(if (pendingRecording) R.string.pending_recording_open else R.string.pending_live_open))
                    }
                    OutlinedButton(onClick = onDiscardPendingLive, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(if (pendingRecording) R.string.pending_recording_discard else R.string.pending_live_discard))
                    }
                }
            }
            if (vehicleActions != null) {
                val ready = connection as? ConnectionState.Ready
                VehicleCard(connection, profiles, connectionBusy, vehicleActions)
                BambooPanel {
                    HomeHeading(stringResource(R.string.scan_heading))
                    Text(stringResource(if (ready != null) R.string.scan_explainer else R.string.scan_connect_first),
                        style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = onOpenLive,
                        enabled = ready != null && !liveResultPending,
                        colors = bambooButtonColors(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.scan_open)) }
                }
                ((ready?.vehicle as? VehicleStatus.Known)?.context)?.let { ManufacturerCard(it, onOpenExperiment) }
            }
            BambooPanel {
                HomeHeading("On this device")
                ArchiveLink(stringResource(R.string.saved_sessions), Icons.AutoMirrored.Filled.List, onOpenSaved)
                HorizontalDivider()
                ArchiveLink("Service journal", Icons.Default.DateRange, onOpenJournal)
                HorizontalDivider()
                ArchiveLink("Identification history", Icons.Default.Search, onOpenHistory)
            }
            BambooPanel {
                HomeHeading(stringResource(R.string.practice_heading))
                Text(stringResource(R.string.home_explainer), style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.selectableGroup()) {
                    ChoiceHeading(stringResource(R.string.simulated_heading))
                    FakeScenario.entries.forEach { ChoiceRow("fake:${it.name}", it.label, selected) { key -> selected = key } }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    ChoiceHeading(stringResource(R.string.replay_heading))
                    Text(stringResource(R.string.replay_explainer), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
                    replays.forEach { ChoiceRow("replay:${it.id}", it.label, selected) { key -> selected = key } }
                }
                val (kind, name) = selected.split(":", limit = 2)
                val simulation = kind == "fake"
                val label = if (simulation) FakeScenario.valueOf(name).label else replays.find { it.id == name }?.label
                Text("${if (simulation) "Simulated" else "Replay"} · ${label ?: "Unavailable"}",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Button(
                    onClick = { if (simulation) onStart(FakeScenario.valueOf(name)) else onStartReplay(name) },
                    enabled = !liveResultPending && label != null,
                    colors = bambooButtonColors(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.start))
                }
            }
            BambooPanel {
                HomeHeading(stringResource(R.string.tools_heading))
                OutlinedButton(onClick = onOpenBench, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.bench_open))
                }
                if (vehicleActions != null) diagnosticExport()
            }
        }
    }
}

@Composable
private fun ArchiveLink(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HomeHeading(label: String) {
    Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
}

@Composable
private fun ChoiceHeading(label: String) {
    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 4.dp).semantics { heading() })
}

@Composable
private fun ChoiceRow(key: String, label: String, selected: String, onSelect: (String) -> Unit) {
    val checked = key == selected
    val palette = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(if (checked) palette.primaryContainer else Color.Transparent)
            .selectable(selected = checked, onClick = { onSelect(key) }, role = Role.RadioButton)
            .heightIn(min = 48.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        RadioButton(selected = checked, onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = palette.onPrimaryContainer))
        Text(label, modifier = Modifier.padding(start = 10.dp),
            style = if (checked) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = if (checked) palette.onPrimaryContainer else palette.onSurface)
    }
}
