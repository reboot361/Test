package de.familiennetz.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.os.Build
import de.familiennetz.core.schedule.Schedule

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { FamilienNetzTheme { App() } }
    }
}

@Composable
private fun FamilienNetzTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors, content = content)
}

private enum class Tab(val title: String) { DEVICES("Geräte"), SCHEDULES("Zeitpläne") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val schedules by vm.schedules.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.DEVICES) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    // null: list; NEW_SCHEDULE: creating; otherwise the id being edited.
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }

    LifecycleResumeEffect(Unit) {
        vm.onResume()
        onPauseOrDispose { }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            vm.dismissMessage()
        }
    }

    if (state.config == null || showSettings) {
        SetupScreen(
            initial = state.config,
            onConnect = { config -> vm.connect(config).also { if (it == null) showSettings = false } },
            onBack = if (state.config != null) ({ showSettings = false }) else null,
        )
        return
    }

    editingId?.let { id ->
        val existing: Schedule? = schedules.firstOrNull { it.id == id }
        ScheduleEditor(
            existing = existing,
            hosts = state.hosts,
            knownNames = vm.deviceNames(),
            onSave = { vm.saveSchedule(it); editingId = null },
            onDelete = { vm.deleteSchedule(it); editingId = null },
            onBack = { editingId = null },
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tab.title) },
                actions = {
                    IconButton(onClick = vm::refresh) { Icon(Icons.Default.Refresh, "Aktualisieren") }
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, "Einstellungen") }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == Tab.DEVICES,
                    onClick = { tab = Tab.DEVICES },
                    icon = { Icon(Icons.Default.Lock, null) },
                    label = { Text(Tab.DEVICES.title) },
                )
                NavigationBarItem(
                    selected = tab == Tab.SCHEDULES,
                    onClick = { tab = Tab.SCHEDULES },
                    icon = { Icon(Icons.Default.DateRange, null) },
                    label = { Text(Tab.SCHEDULES.title) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (tab) {
            Tab.DEVICES -> DevicesScreen(state, onToggle = vm::setBlocked, modifier = modifier)
            Tab.SCHEDULES -> SchedulesScreen(
                schedules = schedules,
                state = state,
                deviceNames = vm.deviceNames(),
                onEdit = { editingId = it.id },
                onCreate = { editingId = NEW_SCHEDULE },
                onToggleEnabled = { s, enabled -> vm.saveSchedule(s.copy(enabled = enabled)) },
                modifier = modifier,
            )
        }
    }
}

const val NEW_SCHEDULE = "new"
