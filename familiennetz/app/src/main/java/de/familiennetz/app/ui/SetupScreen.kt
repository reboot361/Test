package de.familiennetz.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import de.familiennetz.app.data.RouterConfig
import de.familiennetz.app.data.SettingsStore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    initial: RouterConfig?,
    onConnect: suspend (RouterConfig) -> String?,
    onBack: (() -> Unit)?,
) {
    var address by rememberSaveable { mutableStateOf(initial?.address ?: SettingsStore.DEFAULT_ADDRESS) }
    var user by rememberSaveable { mutableStateOf(initial?.user ?: "") }
    var password by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    if (onBack != null) BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("FRITZ!Box verbinden") },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card {
                Text(
                    "So richtest du die FRITZ!Box ein:\n\n" +
                        "1. Heimnetz → Netzwerk → Netzwerkeinstellungen: " +
                        "„Zugriff für Anwendungen zulassen“ einschalten.\n" +
                        "2. System → FRITZ!Box-Benutzer: Einen Benutzer mit dem Recht " +
                        "„FRITZ!Box Einstellungen“ verwenden (am besten einen eigenen für diese App).\n\n" +
                        "Die App funktioniert nur, wenn dieses Handy im Heimnetz ist.",
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Adresse der FRITZ!Box") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = user,
                onValueChange = { user = it },
                label = { Text("Benutzername") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(if (initial != null) "Kennwort (leer lassen = unverändert)" else "Kennwort") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                enabled = !busy && user.isNotBlank() && (password.isNotEmpty() || initial != null),
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        val config = RouterConfig(
                            address = address.trim().ifEmpty { SettingsStore.DEFAULT_ADDRESS },
                            user = user.trim(),
                            password = password.ifEmpty { initial?.password.orEmpty() },
                        )
                        error = onConnect(config)
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (busy) CircularProgressIndicator(Modifier.padding(end = 8.dp).size(18.dp), strokeWidth = 2.dp)
                Text("Verbinden")
            }
        }
    }
}
