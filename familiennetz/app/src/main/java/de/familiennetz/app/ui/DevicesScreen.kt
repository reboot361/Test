package de.familiennetz.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.familiennetz.core.fritz.Host

@Composable
fun DevicesScreen(state: UiState, onToggle: (Host, Boolean) -> Unit, modifier: Modifier = Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    var onlineOnly by rememberSaveable { mutableStateOf(false) }
    val hosts = state.hosts.filter {
        (!onlineOnly || it.active) && (query.isBlank() || it.name.contains(query, ignoreCase = true))
    }

    Column(modifier.fillMaxSize()) {
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Gerät suchen") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            FilterChip(selected = onlineOnly, onClick = { onlineOnly = !onlineOnly }, label = { Text("Online") })
        }
        if (hosts.isEmpty() && !state.loading) {
            Text(
                if (state.hosts.isEmpty()) "Keine Geräte geladen. Oben auf „Aktualisieren“ tippen." else "Keine Treffer.",
                Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        LazyColumn {
            items(hosts, key = { it.mac }) { host ->
                DeviceRow(host, pending = host.mac in state.pending, onToggle = { onToggle(host, it) })
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun DeviceRow(host: Host, pending: Boolean, onToggle: (Boolean) -> Unit) {
    val blocked = host.internetBlocked == true
    val details = listOfNotNull(
        when (host.connection) {
            Host.Connection.WLAN -> "WLAN"
            Host.Connection.LAN -> "LAN"
            Host.Connection.OTHER -> null
        },
        host.ip,
        if (host.active) "online" else "offline",
    ).joinToString(" · ")

    ListItem(
        headlineContent = { Text(host.name) },
        supportingContent = {
            Column {
                Text(details)
                Text(
                    when (host.internetBlocked) {
                        true -> "Internet gesperrt"
                        false -> "Internet erlaubt"
                        null -> if (host.canBeBlocked) "Status unbekannt" else "Keine IP-Adresse – nicht sperrbar"
                    },
                    color = if (blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        trailingContent = {
            if (pending) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                // On = internet allowed.
                Switch(
                    checked = !blocked,
                    onCheckedChange = { allowed -> onToggle(!allowed) },
                    enabled = host.canBeBlocked,
                )
            }
        },
    )
}
