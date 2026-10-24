package de.familiennetz.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.familiennetz.core.schedule.Schedule
import java.time.DayOfWeek

@Composable
fun SchedulesScreen(
    schedules: List<Schedule>,
    state: UiState,
    deviceNames: Map<String, String>,
    onEdit: (Schedule) -> Unit,
    onCreate: () -> Unit,
    onToggleEnabled: (Schedule, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Box(modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize()) {
            if (!state.exactAlarmsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item {
                    Notice(
                        "Ohne die Berechtigung „Wecker und Erinnerungen“ können Zeitpläne " +
                            "einige Minuten zu spät greifen.",
                        action = "Erlauben",
                    ) {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                        )
                    }
                }
            }
            state.scheduleError?.let { error ->
                item { Notice("Letzter automatischer Lauf: $error") }
            }
            item {
                Text(
                    "Zeitpläne laufen auf diesem Handy. Es muss zur Start- und Endzeit im Heimnetz " +
                        "sein, sonst wird nachgeholt, sobald es wieder zu Hause ist.",
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (schedules.isEmpty()) {
                item { Text("Noch keine Zeitpläne. Tippe auf +, um einen anzulegen.", Modifier.padding(16.dp)) }
            }
            items(schedules, key = { it.id }) { schedule ->
                ListItem(
                    headlineContent = { Text(schedule.name) },
                    supportingContent = {
                        Column {
                            Text("${formatDays(schedule.days)} · ${schedule.start}–${schedule.end}")
                            Text(
                                schedule.deviceMacs.map { deviceNames[it] ?: it }.sorted().joinToString(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    trailingContent = {
                        Switch(checked = schedule.enabled, onCheckedChange = { onToggleEnabled(schedule, it) })
                    },
                    modifier = Modifier.clickable { onEdit(schedule) },
                )
                HorizontalDivider()
            }
        }
        FloatingActionButton(
            onClick = onCreate,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) { Icon(Icons.Default.Add, "Zeitplan anlegen") }
    }
}

@Composable
private fun Notice(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp, 8.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text, color = MaterialTheme.colorScheme.onErrorContainer)
            if (action != null) TextButton(onClick = onAction) { Text(action) }
        }
    }
}

val DAY_LABELS = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

fun formatDays(days: Set<DayOfWeek>): String = when (days.size) {
    7 -> "Täglich"
    0 -> "Keine Tage"
    else -> when (days) {
        DayOfWeek.values().take(5).toSet() -> "Mo–Fr"
        setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> "Sa, So"
        else -> days.sorted().joinToString(", ") { DAY_LABELS[it.ordinal] }
    }
}
