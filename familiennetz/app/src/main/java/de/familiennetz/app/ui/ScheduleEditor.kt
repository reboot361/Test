package de.familiennetz.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.familiennetz.core.fritz.Host
import de.familiennetz.core.schedule.Schedule
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleEditor(
    existing: Schedule?,
    hosts: List<Host>,
    knownNames: Map<String, String>,
    onSave: (Schedule) -> Unit,
    onDelete: (Schedule) -> Unit,
    onBack: () -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name ?: "Schlafenszeit") }
    var days by remember { mutableStateOf(existing?.days ?: DayOfWeek.values().toSet()) }
    var start by remember { mutableStateOf(existing?.start ?: LocalTime.of(21, 0)) }
    var end by remember { mutableStateOf(existing?.end ?: LocalTime.of(7, 0)) }
    var macs by remember { mutableStateOf(existing?.deviceMacs ?: emptySet()) }
    var picking by remember { mutableStateOf<String?>(null) }

    // Devices of this schedule that are not in the current host list still need to be shown.
    val devices = (hosts.map { it.mac to it.name } + (macs - hosts.map { it.mac }.toSet()).map { it to (knownNames[it] ?: it) })
        .sortedWith(compareByDescending<Pair<String, String>> { it.first in macs }.thenBy { it.second.lowercase() })

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Neuer Zeitplan" else "Zeitplan bearbeiten") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
                actions = {
                    if (existing != null) {
                        IconButton(onClick = { onDelete(existing) }) { Icon(Icons.Default.Delete, "Löschen") }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            item {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                )
            }
            item {
                FlowRow(
                    Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DayOfWeek.values().forEach { day ->
                        FilterChip(
                            selected = day in days,
                            onClick = { days = if (day in days) days - day else days + day },
                            label = { Text(DAY_LABELS[day.ordinal]) },
                        )
                    }
                }
            }
            item {
                Row(
                    Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(onClick = { picking = "start" }) { Text("Sperre ab $start") }
                    OutlinedButton(onClick = { picking = "end" }) { Text("bis $end") }
                }
                if (!end.isAfter(start)) {
                    Text(
                        if (end == start) "Sperrt den ganzen Tag." else "Endet am Folgetag um $end.",
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            item {
                Text(
                    "Geräte",
                    Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (devices.isEmpty()) {
                    Text(
                        "Keine Geräte geladen. Geh zurück und aktualisiere die Geräteliste.",
                        Modifier.padding(16.dp),
                    )
                }
            }
            items(devices, key = { it.first }) { (mac, deviceName) ->
                val toggle = { macs = if (mac in macs) macs - mac else macs + mac }
                ListItem(
                    headlineContent = { Text(deviceName) },
                    leadingContent = { Checkbox(checked = mac in macs, onCheckedChange = { toggle() }) },
                    modifier = Modifier.clickable(onClick = toggle),
                )
            }
            item {
                Button(
                    enabled = name.isNotBlank() && days.isNotEmpty() && macs.isNotEmpty(),
                    onClick = {
                        onSave(
                            Schedule(
                                id = existing?.id ?: UUID.randomUUID().toString(),
                                name = name.trim(),
                                deviceMacs = macs,
                                days = days,
                                start = start,
                                end = end,
                                enabled = existing?.enabled ?: true,
                            ),
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) { Text("Speichern") }
            }
        }
    }

    picking?.let { which ->
        TimeDialog(
            initial = if (which == "start") start else end,
            onDismiss = { picking = null },
            onConfirm = {
                if (which == "start") start = it else end = it
                picking = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onConfirm: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
        text = { TimePicker(state) },
    )
}
