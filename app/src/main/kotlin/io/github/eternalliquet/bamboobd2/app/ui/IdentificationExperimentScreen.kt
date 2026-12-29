package io.github.eternalliquet.bamboobd2.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.eternalliquet.bamboobd2.app.AppViewModel
import io.github.eternalliquet.bamboobd2.app.R
import io.github.eternalliquet.bamboobd2.core.experiment.ExperimentOutcome
import io.github.eternalliquet.bamboobd2.core.experiment.IdentificationExperiment
import io.github.eternalliquet.bamboobd2.core.experiment.IdentificationPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val IdentificationPlan.label: String
    get() = when (this) {
        IdentificationPlan.BOTH -> "A then B · up to two reads"
        IdentificationPlan.B_ONLY -> "B only · one read"
        IdentificationPlan.CLUSTER_READ -> "B service records · up to five reads"
    }

@Composable
private fun PlanPicker(plan: IdentificationPlan, select: (IdentificationPlan) -> Unit) {
    Column(Modifier.selectableGroup()) {
        for (option in IdentificationPlan.entries) {
            Row(
                Modifier.fillMaxWidth()
                    .selectable(selected = plan == option, role = Role.RadioButton, onClick = { select(option) })
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = plan == option, onClick = null)
                Text(option.label, Modifier.padding(start = 8.dp))
            }
        }
    }
}

/** Owner-triggered fixed reads only; screen exit/background closes the owned connection. */
@Composable
fun IdentificationExperimentScreen(vm: AppViewModel, onBack: () -> Unit) {
    val state by vm.experiment.collectAsStateWithLifecycle()
    val connection = vm.connection.collectAsStateWithLifecycle().value
    // Only when this connection's identity offers the experiment; recomputed as it changes.
    val adapter = remember(connection) { vm.experimentAdapter() }
    val reuseRequired by vm.experimentReuseRequired.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // A selection is local to this connection. Never restore consent from navigation or a saved report.
    var selectedPlan by remember(connection) { mutableStateOf(IdentificationPlan.BOTH) }
    val plan = selectedPlan
    var reviewedPlan by remember(connection) { mutableStateOf<IdentificationPlan?>(null) }
    val clearReview by rememberUpdatedState { reviewedPlan = null }
    var showPlan by remember(connection) { mutableStateOf(false) }
    var showTranscript by rememberSaveable { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var exportText by remember { mutableStateOf("") }
    var reviewExport by remember { mutableStateOf(false) }
    var previousReport by remember { mutableStateOf<String?>(null) }
    var previousNote by remember { mutableStateOf<String?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val reviewedReport = vm.takeExperimentExport()
        if (uri != null && reviewedReport == null) {
            exportMessage = "The reviewed report is no longer available. Reopen the private report and export again; no data was written."
        } else if (uri != null && reviewedReport != null) scope.launch {
            exportMessage = try {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(reviewedReport) }
                }
                "Report exported. Review unexpected identifiers before sharing."
            } catch (_: Exception) { "Could not export the report. Your private copy is unchanged." }
        }
    }
    LaunchedEffect(Unit) {
        val saved = vm.savedExperimentReport()
        previousNote = withContext(Dispatchers.Default) { saved?.let(IdentificationExperiment::previousReportNote) }
        previousReport = saved
    }
    val leave = { vm.stopExperiment(); onBack() }
    BackHandler(onBack = leave)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                clearReview()
                vm.stopExperiment()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { vm.stopExperiment(); lifecycle.removeObserver(observer) }
    }
    if (reviewExport) IdentificationReviewDialog(exportText, onDismiss = { reviewExport = false }) {
        if (vm.prepareExperimentExport(exportText)) {
            reviewExport = false
            export.launch("BambooBD2-identification.json")
        } else exportMessage = "No report is available to export."
    }
    DiagnosticScaffold(
        title = "Cayenne identification",
        banner = R.string.experiment_live_banner,
        navigationIcon = { BackButton(onBack = leave) },
    ) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Check module part numbers", style = MaterialTheme.typography.headlineSmall)
            if (state.busy) {
                Text(state.plan.label, style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(if (state.result == null) "Connecting to scanner…" else "Reading module replies…")
                Button(onClick = vm::stopExperiment, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError)) { Text("Stop and disconnect") }
            } else {
                if (reuseRequired) {
                    Text("Unplug and reconnect the scanner before any further scan. Closing Bluetooth does not restore adapter settings.", color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = { vm.confirmExperimentAdapterPowerCycle() }, modifier = Modifier.fillMaxWidth()) {
                        Text("I unplugged and reconnected the scanner")
                    }
                } else if (adapter == null) {
                    Text("Available only while connected to a car identified as a Porsche, with the second-generation (92A) Cayenne confirmed. Go back and connect first.")
                } else {
                    Text("Neither route has a confirmed module identity on this Cayenne.")
                    PlanPicker(plan) { choice ->
                        if (choice != selectedPlan) {
                            reviewedPlan = null
                            selectedPlan = choice
                        }
                    }
                    val both = plan == IdentificationPlan.BOTH
                    val cluster = plan == IdentificationPlan.CLUSTER_READ
                    // Always present the precise vehicle request and destinations before confirmation.
                    // The longer setup preview also lists the scanner configuration and stop rules.
                    BambooPanel {
                        Text("Part number · F187", style = MaterialTheme.typography.titleMedium)
                        Text(IdentificationExperiment.RAW_REQUEST, fontFamily = FontFamily.Monospace)
                        if (both) Text("A · 729 → 793 · once")
                        Text("B · 714 → 77E · once")
                        if (cluster) Text("Then 0351, 0352, 0353 and 0354 · once each, only if B reports a 7P5920 cluster number")
                    }
                    Text(when (plan) {
                        IdentificationPlan.BOTH -> "The app tries A first. If a multipart reply starts but does not finish, the test stops before B."
                        IdentificationPlan.B_ONLY -> "The app tries B once. It skips A entirely."
                        IdentificationPlan.CLUSTER_READ -> "The four service records are known from a Panamera, not this Cayenne. The app only reads them. It cannot reset or change anything."
                    })
                    Text(if (cluster) "The app requests the rest of a long reply itself, at most once per read. The scanner's automatic requests stay off."
                        else "The scanner can automatically request more data for every accepted first frame before the app checks it. The app cannot limit how many of those messages the scanner sends.")
                    TextButton(onClick = { showPlan = !showPlan }) {
                        Text(if (showPlan) "Hide exact requests and setup" else "Review exact requests and setup")
                    }
                    if (showPlan) SelectionContainer {
                        Text(remember(plan) { IdentificationExperiment.preview(plan) },
                            fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Scanner: ${adapter.name}. Starting closes the normal connection and opens a separate one for this experiment.", style = MaterialTheme.typography.titleMedium)
                    Text("Park securely, parking brake applied, ignition on and engine off. Use stable power and close other diagnostic apps. Stop for warnings, display disturbance or abnormal sounds.")
                    val reviewed = reviewedPlan == plan
                    Row(Modifier.fillMaxWidth().toggleable(value = reviewed, role = Role.Checkbox,
                        onValueChange = { reviewedPlan = if (it && selectedPlan == plan) plan else null }).padding(vertical = 8.dp)) {
                        Checkbox(checked = reviewed, onCheckedChange = null)
                        val reads = when (plan) {
                            IdentificationPlan.BOTH -> "up to two reads (A then B) with automatic scanner flow control"
                            IdentificationPlan.B_ONLY -> "one read on B only with automatic scanner flow control"
                            IdentificationPlan.CLUSTER_READ -> "up to five reads on B with flow control sent by the app"
                        }
                        Text("I reviewed the test and approve $reads. The car is parked and ready.",
                            Modifier.padding(start = 12.dp))
                    }
                    Button(onClick = {
                        val approved = reviewedPlan == plan && selectedPlan == plan && vm.connection.value === connection
                        reviewedPlan = null
                        if (vm.startExperiment(reviewed = approved, plan = plan)) {
                            showTranscript = false
                            exportMessage = null
                        } else exportMessage = "Check the current connection, scanner and review before starting again."
                    }, colors = bambooButtonColors(), enabled = reviewed, modifier = Modifier.fillMaxWidth()) {
                        Text(when (plan) {
                            IdentificationPlan.BOTH -> "Connect and run A then B"
                            IdentificationPlan.B_ONLY -> "Connect and run B only"
                            IdentificationPlan.CLUSTER_READ -> "Connect and read B records"
                        })
                    }
                }
                if (state.captureId != null) {
                    Text("Last attempt · ${state.plan.label}", style = MaterialTheme.typography.titleSmall)
                    Text(when (state.result?.outcome) {
                        ExperimentOutcome.OBSERVED -> "Read attempt finished"
                        ExperimentOutcome.CANCELLED -> "Read cancelled"
                        else -> "Read stopped"
                    }, style = MaterialTheme.typography.titleMedium)
                    Text(state.result?.summary?.takeIf { it.isNotBlank() }
                        ?: "The attempt stopped. Open reply details for the reason.")
                    if (state.saved) Text("Report saved privately on this phone.")
                    state.saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    OutlinedButton(onClick = { exportText = vm.experimentReport(); reviewExport = true }, modifier = Modifier.fillMaxWidth()) { Text("Export private report") }
                    // The redacted connection log, with timing, for an attempt that didn't finish.
                    if (state.result?.outcome != ExperimentOutcome.OBSERVED) DiagnosticExportButton(vm)
                } else if (previousReport != null) {
                    previousNote?.let { Text(it) }
                    OutlinedButton(onClick = { exportText = previousReport!!; reviewExport = true }, modifier = Modifier.fillMaxWidth()) { Text("Export previous private report") }
                }
            }
            if (state.captureId != null) {
                TextButton(onClick = { showTranscript = !showTranscript }) { Text(if (showTranscript) "Hide reply details" else "Show reply details") }
                if (showTranscript) SelectionContainer {
                    Text(state.result?.privateReport() ?: state.phase, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
            exportMessage?.let { Text(it) }
        }
    }
}

@Composable
internal fun IdentificationReviewDialog(exportText: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var identifiersReviewed by remember(exportText) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Review before exporting") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Raw replies can contain unexpected identifiers. Export only to a destination you trust; this report is not automatically redacted.")
                SelectionContainer {
                    Text(exportText, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()))
                }
                Row {
                    Checkbox(identifiersReviewed, onCheckedChange = { identifiersReviewed = it })
                    Text("I reviewed this report for private identifiers.")
                }
            }
        },
        confirmButton = { Button(colors = bambooButtonColors(), enabled = identifiersReviewed,
            onClick = onConfirm) { Text("Choose export destination") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
