package io.github.eternalliquet.bamboobd2.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.eternalliquet.bamboobd2.app.R
import io.github.eternalliquet.bamboobd2.app.saved.ServiceJournalStore
import io.github.eternalliquet.bamboobd2.core.offline.DistanceUnit
import io.github.eternalliquet.bamboobd2.core.offline.DueIndicator
import io.github.eternalliquet.bamboobd2.core.offline.ReminderEntry
import io.github.eternalliquet.bamboobd2.core.offline.ReminderKind
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

private const val UNREADABLE = "The journal could not be read. Changes are disabled to protect saved entries."
private const val FULL = "Journal full. Remove an entry to make room."
private val ReminderEntry.title get() = "Slot $slot · ${kind.label}"
private val ReminderEntry.time get() = DateFormat.getDateTimeInstance().format(Date(recordedAt))

/** Manual observations only. A local slot stays independent of the scanner and any connected vehicle. */
@Composable
internal fun ServiceJournalScreen(store: ServiceJournalStore, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val history = rememberLazyListState()
    var entries by remember { mutableStateOf<List<ReminderEntry>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var writing by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var submittedAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var removing by remember { mutableStateOf<ReminderEntry?>(null) }
    var discard by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(store) {
        entries = store.list()
        // Rotation can interrupt the UI continuation after the store committed the save.
        if (submittedAt != null && entries.orEmpty().any { it.recordedAt == submittedAt }) {
            editing = false
            notice = "Entry saved."
            history.requestScrollToItem(0)
        }
        submittedAt = null
        loading = false
    }

    fun change(entry: ReminderEntry, remove: Boolean) {
        if (writing) return
        writing = true
        notice = null
        failure = null
        if (!remove && entries.orEmpty().none { it.recordedAt == entry.recordedAt }) submittedAt = entry.recordedAt
        scope.launch {
            val ok = if (remove) store.remove(entry) else store.add(entry)
            entries = store.list()
            submittedAt = null
            writing = false
            if (ok) {
                editing = false
                notice = if (remove) "Entry removed." else "Entry saved."
            } else {
                failure = if (remove) "Could not remove the entry." else "Could not save the entry."
            }
            history.requestScrollToItem(0)
        }
    }

    val back: () -> Unit = {
        if (!writing) {
            if (editing) discard = true else onBack()
        }
    }
    BackHandler(editing || writing, onBack = back)
    DiagnosticScaffold(
        title = if (editing) "Manual entry" else "Service journal",
        banner = R.string.home_banner,
        navigationIcon = { BackButton(back) },
    ) { insets ->
        val body = Modifier.padding(insets).fillMaxWidth()
        val saved = entries
        val full = saved != null && saved.size >= ServiceJournalStore.MAX_ENTRIES
        when {
            loading -> Text("Opening journal…", body.padding(16.dp))
            editing -> JournalEditor(body, !writing && saved != null && !full, when {
                saved == null -> UNREADABLE
                full -> FULL
                else -> failure
            }) { change(it, remove = false) }
            saved == null -> Text(UNREADABLE, body.padding(16.dp), color = MaterialTheme.colorScheme.error)
            else -> LazyColumn(body, state = history, contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        JournalHeading("Manual entries · Offline")
                        Text("Copy what the dashboard shows. This journal stays on your device and needs no scanner.",
                            style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { editing = true; notice = null; failure = null },
                            colors = bambooButtonColors(), enabled = !full && !writing, modifier = Modifier.fillMaxWidth()) { Text("Add entry") }
                        if (full) Text(FULL)
                        failure?.let { JournalError(it) }
                        notice?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                        val count = when (saved.size) {
                            0 -> "No entries yet."
                            1 -> "1 entry"
                            else -> "${saved.size} entries · Newest first"
                        }
                        Text(count, style = MaterialTheme.typography.labelLarge)
                    }
                }
                itemsIndexed(saved, key = { _, entry -> entry.recordedAt }) { index, entry ->
                    val previous = saved.asSequence().drop(index + 1).firstOrNull {
                        it.slot == entry.slot && it.kind == entry.kind
                    }
                    JournalCard(entry, previous, !writing) { removing = entry }
                }
            }
        }
    }
    val target = removing
    if (target != null || discard) {
        val dismiss = { removing = null; discard = false }
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(if (target != null) "Remove this entry?" else "Discard this draft?") },
            text = {
                Text(if (target != null) "${target.title}\n${target.time}\nThis cannot be undone."
                    else "Your entry has not been saved.", Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = {
                TextButton(onClick = {
                    dismiss()
                    if (target != null) change(target, remove = true) else { editing = false; failure = null }
                }) { Text(if (target != null) "Remove" else "Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
        )
    }
}

@Composable
private fun JournalCard(entry: ReminderEntry, previous: ReminderEntry?, enabled: Boolean, remove: () -> Unit) {
    JournalPanel {
        JournalHeading(entry.title)
        Text("Manual · ${entry.time}", style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        val distance = entry.distance?.let { "$it ${entry.unit?.label}" } ?: "Distance unknown"
        val days = entry.days?.let { if (it == 1 || it == -1) "$it day" else "$it days" } ?: "Days unknown"
        Text("$distance · $days", style = MaterialTheme.typography.titleMedium)
        Text("Due month · ${entry.dueMonth ?: "Unknown"}")
        Text("Display status · ${entry.indicator.label}")
        HorizontalDivider()
        if (previous == null) {
            Text("First entry for this slot and label.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Since matching entry · ${previous.time}", style = MaterialTheme.typography.titleSmall)
            entry.comparisonTo(previous).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
        TextButton(onClick = remove, colors = bambooFlatButtonColors(), enabled = enabled, modifier = Modifier.align(Alignment.End).semantics {
            contentDescription = "Remove ${entry.title} from ${entry.time}"
        }) { Text("Remove entry") }
    }
}

@Composable
private fun JournalEditor(
    modifier: Modifier,
    enabled: Boolean,
    failure: String?,
    onSave: (ReminderEntry) -> Unit,
) {
    var slot by rememberSaveable { mutableStateOf<Int?>(null) }
    var kind by rememberSaveable { mutableStateOf<ReminderKind?>(null) }
    var unit by rememberSaveable { mutableStateOf<DistanceUnit?>(null) }
    var indicator by rememberSaveable { mutableStateOf(DueIndicator.UNKNOWN) }
    var distance by rememberSaveable { mutableStateOf<String?>("") }
    var days by rememberSaveable { mutableStateOf<String?>("") }
    var month by rememberSaveable { mutableStateOf<String?>("") }
    var problem by rememberSaveable(slot, kind, unit, indicator, distance, days, month) {
        mutableStateOf<String?>(null)
    }

    fun save() {
        val number = slot
        val label = kind
        val mileage = distance?.toIntOrNull()
        val dayCount = days?.toIntOrNull()
        problem = when {
            number == null -> "Choose a vehicle slot."
            label == null -> "Choose the label on the display."
            distance == null || days == null || month == null -> "Correct or clear the highlighted field."
            (distance != "" && mileage == null) || (days != "" && dayCount == null) ->
                "Use whole numbers for distance and days."
            else -> {
                val entry = ReminderEntry(System.currentTimeMillis(), number, label, mileage, unit,
                    dayCount, month?.ifEmpty { null }, indicator)
                val issue = entry.problem()
                if (issue == null) onSave(entry)
                issue
            }
        }
    }

    Column(modifier.imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        JournalPanel {
            Text("Use the same local slot for this vehicle each time. No scanner is needed.",
                style = MaterialTheme.typography.bodyMedium)
            JournalChoices("Vehicle slot", listOf(1, 2, 3), slot, enabled, { "Slot $it" }) { slot = it }
            JournalChoices("Display label", ReminderKind.entries, kind, enabled, { it.label }) { kind = it }
        }
        JournalPanel {
            JournalHeading("Display values")
            Text("Use remaining distance and days only. Exclude the odometer and elapsed time. " +
                "Keep minus signs and zeros. Leave missing values blank. Use YYYY-MM for the due month.",
                style = MaterialTheme.typography.bodyMedium)
            JournalField("Distance", distance, enabled) {
                distance = it
                if (it.isNullOrEmpty()) unit = null
            }
            JournalChoices("Distance unit", DistanceUnit.entries, unit, enabled && !distance.isNullOrEmpty(),
                { it.label }) { unit = it }
            JournalField("Days", days, enabled) { days = it }
            JournalField("Due month", month, enabled) { month = it }
            JournalChoices("Display status", DueIndicator.entries, indicator, enabled, { it.label }) { indicator = it }
        }
        (problem ?: failure)?.let { JournalError(it) }
        Button(onClick = ::save, colors = bambooButtonColors(), enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Save entry") }
    }
}

@Composable
private fun JournalField(label: String, value: String?, enabled: Boolean, onEdit: (String?) -> Unit) {
    // Bound the saved draft as well as the stored record. A rejected paste blocks saving until corrected.
    OutlinedTextField(
        value = value.orEmpty(), onValueChange = { onEdit(it.takeIf { raw -> raw.length <= 11 }) },
        singleLine = true, label = { Text(label) }, enabled = enabled, isError = value == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
    if (value == null) {
        JournalError("Input too long. Re-enter the value or clear this field.")
        TextButton(onClick = { onEdit("") }, colors = bambooFlatButtonColors(), enabled = enabled) { Text("Clear $label") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> JournalChoices(
    title: String, items: List<T>, selected: T?, enabled: Boolean, label: (T) -> String, choose: (T) -> Unit,
) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items.forEach { item ->
            Row(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .selectable(selected = selected == item, enabled = enabled, role = Role.RadioButton,
                    onClick = { choose(item) }), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = selected == item, enabled = enabled, onClick = null)
                Text(label(item), Modifier.padding(start = 6.dp))
            }
        }
    }
}

@Composable
private fun JournalPanel(content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content)
    }
}

@Composable
private fun JournalHeading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun JournalError(text: String) {
    Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
}
