package io.github.eternalliquet.bamboobd2.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.eternalliquet.bamboobd2.app.R
import io.github.eternalliquet.bamboobd2.app.saved.IdentificationArchive
import io.github.eternalliquet.bamboobd2.core.experiment.IdentificationReview
import io.github.eternalliquet.bamboobd2.core.experiment.RouteEvidence
import java.text.DateFormat
import java.util.Date

private fun savedLabel(time: Long) = if (time > 0) "Saved " + DateFormat.getDateTimeInstance().format(Date(time))
    else "Save time unknown"

/** Deliberately has no access to the connection, current vehicle or experiment controls. */
@Composable
internal fun IdentificationHistoryScreen(archive: IdentificationArchive, onBack: () -> Unit) {
    val listState = rememberLazyListState()
    var listing by remember { mutableStateOf<IdentificationArchive.Listing?>(null) }
    var selected by remember { mutableStateOf<IdentificationArchive.Attempt?>(null) }
    var review by remember { mutableStateOf<IdentificationReview?>(null) }
    var loading by remember { mutableStateOf(true) }
    val attempt = selected
    LaunchedEffect(archive, attempt) {
        if (attempt == null) listing = archive.list() else review = attempt.inspect()
        loading = false
    }
    val back = {
        if (selected == null) onBack() else {
            selected = null
            review = null
        }
    }
    BackHandler(attempt != null, onBack = back)
    val index = listing
    val details = review
    DiagnosticScaffold(
        title = when {
            attempt == null -> "Identification history"
            details == null -> "Saved attempt"
            details.synthetic -> "Synthetic rehearsal · v${details.planVersion}"
            else -> "Saved attempt · v${details.planVersion}"
        },
        banner = R.string.home_banner,
        navigationIcon = { BackButton(back) },
    ) { insets ->
        val body = Modifier.padding(insets).fillMaxWidth()
        when {
            loading -> Text("Loading saved attempts…", body.padding(16.dp))
            attempt != null -> Column(
                body.imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(savedLabel(attempt.savedAt), style = MaterialTheme.typography.labelLarge)
                if (details == null) {
                    Text("This report is unreadable or uses an unsupported format.")
                } else {
                    Text(details.outcome, style = MaterialTheme.typography.titleLarge)
                    details.scannerVersion?.let { version ->
                        Text("Reported scanner version · $version", style = MaterialTheme.typography.titleMedium)
                        Text("This label cannot verify firmware or automatic flow control.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    details.note?.let { Text(it) }
                    details.routes.forEach { RoutePanel(it) }
                    if (details.routes.any { it.elapsedMillis != null }) {
                        Text("Time runs from the app’s read attempt to the last recorded reply chunk. The scanner’s own transmissions are unknown.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (details.routes.any { it.partNumber != null }) ReferenceComparison(details.routes)
                }
            }
            index == null -> Text("Could not open identification history.", body.padding(16.dp))
            else -> LazyColumn(body, state = listState, contentPadding = PaddingValues(vertical = 12.dp)) {
                item {
                    Text("Review saved Cayenne attempts offline. Opening a report sends nothing and does not identify the current car.",
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                item {
                    val count = index.entries.size
                    val description = when {
                        index.limited -> "Limited history · $count shown · newest first"
                        count == 0 -> "No identification attempts saved yet."
                        count == 1 -> "1 saved attempt"
                        else -> "$count saved attempts · newest first"
                    }
                    Text(description, Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
                }
                itemsIndexed(index.entries) { position, entry ->
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text(savedLabel(entry.savedAt)) },
                        leadingContent = { Text((position + 1).toString(), style = MaterialTheme.typography.labelLarge) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                        modifier = Modifier.clickable(role = Role.Button) {
                            loading = true
                            selected = entry
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RoutePanel(route: RouteEvidence) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Route ${route.route} · Expected responder ${route.responder}",
                Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(route.setup, style = MaterialTheme.typography.bodySmall)
            Text(route.result)
            val metrics = listOfNotNull(route.byteCount?.let { count -> route.expectedBytes?.let { "$count/$it bytes" } }, route.elapsedMillis?.let { "$it ms" })
            if (metrics.isNotEmpty()) Text(metrics.joinToString(" · "), style = MaterialTheme.typography.labelLarge)
            route.partNumber?.let {
                Text("Reported part number", style = MaterialTheme.typography.labelMedium)
                Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
            }
            route.payload?.takeIf { it.isNotEmpty() }?.let { payload ->
                var reveal by remember(route) { mutableStateOf(false) }
                TextButton(onClick = { reveal = !reveal }) {
                    Text(if (reveal) "Hide route ${route.route} bytes" else "Show route ${route.route} bytes")
                }
                if (reveal) {
                    Text("Private reply payload in hex", style = MaterialTheme.typography.labelMedium)
                    Text(payload.joinToString(" ") { it.toString(16).uppercase().padStart(2, '0') },
                        fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun ReferenceComparison(routes: List<RouteEvidence>) {
    // Never save the reference in a Bundle, report or diagnostic log.
    var input by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    Text("Compare a part number", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    Text("Use an independent report. A match alone cannot confirm module identity or service support.")
    OutlinedTextField(
        value = input,
        onValueChange = { value ->
            invalid = value.length > 40 || value.any { it !in ' '..'~' }
            input = if (invalid) "" else value
        },
        label = { Text("Reference part number") },
        supportingText = {
            Text(if (invalid) "Use only letters, digits and printed separators."
                else "5–11 letters or digits. Spaces, periods and hyphens are ignored.")
        },
        isError = invalid, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
    if (input.isNotBlank()) routes.filter { it.partNumber != null }.forEach { route ->
        val comparison = when (route.matchesReference(input)) {
            true -> "Match"
            false -> "Different"
            null -> "Cannot compare these numbers"
        }
        Text("Route ${route.route} · $comparison", style = MaterialTheme.typography.titleSmall)
    }
}
