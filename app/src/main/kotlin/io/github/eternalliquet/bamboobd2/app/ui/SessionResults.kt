package io.github.eternalliquet.bamboobd2.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.eternalliquet.bamboobd2.app.R
import io.github.eternalliquet.bamboobd2.core.model.DtcKind
import io.github.eternalliquet.bamboobd2.core.protocol.Mode01Catalog
import io.github.eternalliquet.bamboobd2.core.model.Provenance
import io.github.eternalliquet.bamboobd2.core.model.Reading
import io.github.eternalliquet.bamboobd2.core.model.ReadingResult
import io.github.eternalliquet.bamboobd2.core.model.ScanStatus
import io.github.eternalliquet.bamboobd2.core.model.SessionOutcome
import io.github.eternalliquet.bamboobd2.core.model.SessionRecord
import io.github.eternalliquet.bamboobd2.core.model.SupportedPids
import io.github.eternalliquet.bamboobd2.core.model.Capability
import io.github.eternalliquet.bamboobd2.core.model.capability
import io.github.eternalliquet.bamboobd2.core.reader.ElmObdReader
import io.github.eternalliquet.bamboobd2.core.session.SessionController
import java.text.DateFormat
import java.util.Date

/** The same evidence is shown during a scan, after it stops and when reopened. */
@Composable
fun SessionResults(
    record: SessionRecord,
    showStatus: Boolean,
    showReadings: Boolean = true,
    actions: @Composable () -> Unit = {},
    afterReadings: @Composable () -> Unit = {},
) {
    var details by remember(record.id) { mutableStateOf(false) }
    BambooPanel {
        if (showStatus) {
            ScanOutcome(record, details) { details = !details }
            HorizontalDivider()
        }
        ResultHeading(stringResource(R.string.codes_heading))
        record.dtcs.forEach { dtc ->
            val kind = if (dtc.kind == DtcKind.STORED) R.string.code_stored else R.string.code_pending
            ResultLine {
                Text("${dtc.code} (${stringResource(kind)})", style = MaterialTheme.typography.titleMedium)
                dtc.ecu?.let { SupportingText(stringResource(R.string.compare_responder, it)) }
            }
        }
        // "No codes" requires both lists to be complete, including while a scan is running.
        when {
            record.allCodesRead -> if (record.dtcs.isEmpty()) Text(stringResource(R.string.no_codes))
            record.dtcs.isEmpty() && record.dtcKindsRead.isEmpty() -> SupportingText(stringResource(R.string.not_read))
            else -> Text(stringResource(R.string.codes_incomplete), color = MaterialTheme.colorScheme.tertiary)
        }
        SupportingText(stringResource(R.string.codes_scope))
        actions()
    }
    if (showReadings) Snapshot(record, details)
    afterReadings()
    if (showReadings) SensorSupport(record.supportedPids)
}

@Composable
internal fun scanStatusColor(status: ScanStatus?): Color = when (status) {
    ScanStatus.COMPLETE -> MaterialTheme.colorScheme.primary
    ScanStatus.PARTIAL, ScanStatus.CANCELLED -> MaterialTheme.colorScheme.tertiary
    ScanStatus.FAILED, ScanStatus.DISCONNECTED -> MaterialTheme.colorScheme.error
    null -> MaterialTheme.colorScheme.onSurface
}

@Composable
private fun ScanOutcome(record: SessionRecord, details: Boolean, toggle: () -> Unit) {
    Text(
        statusText(record),
        style = MaterialTheme.typography.titleLarge,
        color = scanStatusColor(record.scanStatus),
        modifier = Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
    )
    val stopped = record.outcome == SessionOutcome.FAILED || record.outcome == SessionOutcome.DISCONNECTED
    if (record.provenance == Provenance.LIVE && (stopped || record.scanStatus == ScanStatus.FAILED)) {
        Text(stringResource(R.string.scan_check_connection), style = MaterialTheme.typography.bodyMedium)
    }
    // Reader reasons can contain adapter replies. Keep them opt-in on both new and saved scans.
    val protocol = record.events.lastOrNull { it.kind == ElmObdReader.PROTOCOL_NOTE }?.detail
    val reason = record.events.lastOrNull()?.detail?.takeIf { stopped && it.isNotBlank() }
    val notes = record.events.mapNotNull { event ->
        val label = when (event.kind) {
            SessionController.CODES_NOT_READ -> R.string.reason_codes_not_read
            SessionController.CODES_INCOMPLETE -> R.string.reason_codes_incomplete
            ElmObdReader.SUPPORTED_PIDS_UNKNOWN -> R.string.reason_map_not_read
            else -> return@mapNotNull null
        }
        label to event.detail
    }
    if (protocol != null || reason != null || notes.isNotEmpty() || record.readings.any { it.result is ReadingResult.Failed }) {
        TextButton(onClick = toggle) {
            Text(stringResource(if (details) R.string.vc_details_hide else R.string.vc_details_show))
        }
        if (details) {
            protocol?.let { Text(stringResource(R.string.protocol_line, it), style = MaterialTheme.typography.bodyMedium) }
            reason?.let { Text(stringResource(R.string.stop_reason, it), style = MaterialTheme.typography.bodyMedium) }
            notes.forEach { (label, note) -> Text(stringResource(label, note), style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun Snapshot(record: SessionRecord, details: Boolean) {
    BambooPanel {
        val isSnapshot = record.readings.isNotEmpty() ||
            record.events.any { it.kind == SessionController.READ_SCOPE && it.detail == "FULL" }
        ResultHeading(stringResource(if (isSnapshot) R.string.snapshot_heading else R.string.readings_heading))
        if ((record.supportedPids as? SupportedPids.Known)?.complete == false) {
            Text(stringResource(R.string.discovery_incomplete), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.tertiary)
        }
        if (record.events.any { it.kind == SessionController.READINGS_NOT_REQUESTED }) {
            Text(stringResource(R.string.readings_not_requested))
            return@BambooPanel
        }

        // Keep responder rows together. Absent catalog entries never push returned values off screen.
        val byPid = record.readings.groupBy { it.pid }
        val time = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        Mode01Catalog.readings.filter { it.pid in byPid }.forEach { pid ->
            val label = stringResource(mode01LabelId(pid.pid))
            HorizontalDivider()
            byPid.getValue(pid.pid).forEach { reading -> ReadingRow(label, reading, details, time) }
            record.missingResponders(pid.pid).forEach { ecu ->
                SupportingText(stringResource(R.string.sensor_missing_ecu, label, ecu))
            }
        }
        // A missing reading is not a claim about support. The per-responder map is separate below.
        val absent = Mode01Catalog.readings.filterNot { it.pid in byPid }
        if (absent.isNotEmpty()) {
            if (byPid.isNotEmpty()) HorizontalDivider()
            Text(stringResource(R.string.not_read), style = MaterialTheme.typography.titleSmall)
            if (byPid.isNotEmpty()) {
                SupportingText(absent.map { stringResource(mode01LabelId(it.pid)) }.joinToString(" · "))
            }
        }
    }
}

@Composable
private fun ReadingRow(label: String, reading: Reading, details: Boolean, time: DateFormat) {
    val colors = MaterialTheme.colorScheme
    val result = reading.result
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ResultLine {
            Text(label, modifier = Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
            when (result) {
                is ReadingResult.Value -> Text(
                    "${formatValue(result.value)} ${result.unit}" + (result.ecu?.let { " ($it)" } ?: ""),
                    color = colors.primary, style = MaterialTheme.typography.titleMedium,
                )
                ReadingResult.Unsupported -> SupportingText(stringResource(R.string.unsupported))
                ReadingResult.UnknownCapability -> SupportingText(stringResource(R.string.unknown_capability))
                ReadingResult.NoData -> Text(stringResource(R.string.no_data), color = colors.tertiary,
                    style = MaterialTheme.typography.bodyMedium)
                is ReadingResult.Failed -> Text(
                    if (details) stringResource(R.string.reading_failed, result.reason) else stringResource(R.string.compare_failed),
                    color = colors.error, style = MaterialTheme.typography.titleSmall,
                )
            }
        }
        if (result is ReadingResult.Failed) {
            result.ecu?.let { SupportingText(stringResource(R.string.compare_responder, it)) }
        }
        if (result !is ReadingResult.Unsupported && result !is ReadingResult.UnknownCapability) {
            SupportingText(stringResource(R.string.reading_captured_at, time.format(Date(reading.atMillis))))
        }
    }
}

/** Long labels and large text can move the value to a full-width line. */
@Composable
private fun ResultLine(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) { content() }
}

@Composable
private fun ResultHeading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
}

@Composable
private fun SupportingText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SensorSupport(map: SupportedPids) {
    BambooPanel {
        ResultHeading(stringResource(R.string.sensor_support_heading))
        SupportingText(stringResource(R.string.sensor_support_explainer))
        val known = map as? SupportedPids.Known
        val responders = known?.pages?.mapNotNull { it.ecu }?.distinct()?.sorted().orEmpty()
        val advertised = (known?.pids.orEmpty() + known?.pages.orEmpty().flatMap { it.supportedIds })
            .filter { it.matches(Regex("[0-9A-F]{2}")) && it !in Mode01Catalog.pageIds }
        val candidates = (Mode01Catalog.readings.map { it.pid } + advertised).distinct().sorted()
        candidates.forEach { pid ->
            val label = Mode01Catalog.lookup(pid)?.let { stringResource(mode01LabelId(pid)) }
                ?: stringResource(R.string.sensor_pid_label, pid)
            val support = map.capability(pid).capability
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.sensor_support_row, label, stringResource(supportLabel(support))),
                    style = MaterialTheme.typography.bodyMedium)
                responders.forEach { ecu ->
                    val state = map.capability(pid, ecu).capability
                    SupportingText(stringResource(R.string.sensor_support_ecu_row, label, ecu, stringResource(supportLabel(state, true))))
                }
            }
        }
    }
}

@Composable
fun statusText(record: SessionRecord): String = stringResource(
    when (record.scanStatus) {
        ScanStatus.COMPLETE -> R.string.status_complete
        ScanStatus.PARTIAL -> R.string.status_partial
        ScanStatus.CANCELLED -> if (record.readNothing) R.string.status_cancelled_nothing else R.string.status_cancelled
        ScanStatus.FAILED -> if (record.readNothing) R.string.status_failed_nothing else R.string.status_failed
        ScanStatus.DISCONNECTED -> if (record.readNothing) R.string.status_disconnected_nothing else R.string.status_disconnected
        null -> R.string.reading_progress
    },
)

internal fun supportLabel(value: Capability, perEcu: Boolean = false) = when (value) {
    Capability.SUPPORTED_AND_DECODABLE -> if (perEcu) R.string.sensor_support_this_ecu else R.string.sensor_support_supported
    Capability.SUPPORTED_NOT_DECODED -> R.string.sensor_support_not_decoded
    Capability.UNSUPPORTED -> R.string.sensor_support_unsupported
    Capability.UNKNOWN -> R.string.sensor_support_unknown
}

/** The catalog is the source of enabled PIDs; these are presentation resources only. */
internal fun mode01LabelId(pid: String): Int = when (pid) {
    "04" -> R.string.pid_04
    "05" -> R.string.pid_05
    "06" -> R.string.pid_06
    "07" -> R.string.pid_07
    "08" -> R.string.pid_08
    "09" -> R.string.pid_09
    "0B" -> R.string.pid_0b
    "0C" -> R.string.pid_0c
    "0D" -> R.string.pid_0d
    "0E" -> R.string.pid_0e
    "0F" -> R.string.pid_0f
    "10" -> R.string.pid_10
    "11" -> R.string.pid_11
    "1F" -> R.string.pid_1f
    "2F" -> R.string.pid_2f
    "33" -> R.string.pid_33
    "42" -> R.string.pid_42
    "45" -> R.string.pid_45
    "46" -> R.string.pid_46
    "47" -> R.string.pid_47
    "48" -> R.string.pid_48
    "49" -> R.string.pid_49
    "4A" -> R.string.pid_4a
    "4B" -> R.string.pid_4b
    "4C" -> R.string.pid_4c
    "5A" -> R.string.pid_5a
    "5C" -> R.string.pid_5c
    else -> error("No presentation label for catalog PID")
}

private fun formatValue(v: Double): String = if (v == Math.floor(v)) v.toLong().toString() else "%.1f".format(v)
