package com.revanthmukka.bambuflow

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.PersonOutline
import com.revanthmukka.bambuflow.ui.AccountDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.Alignment
import com.revanthmukka.bambuflow.ui.ThemeMode
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.revanthmukka.bambuflow.ui.AppState
import com.revanthmukka.bambuflow.ui.AppViewModel
import com.revanthmukka.bambuflow.ui.Connection
import com.revanthmukka.bambuflow.ui.CreateScreen
import com.revanthmukka.bambuflow.ui.ModelScreen
import com.revanthmukka.bambuflow.ui.ModelsScreen
import com.revanthmukka.bambuflow.ui.PrinterScreen
import kotlinx.serialization.Serializable

@Serializable data object Home : NavKey
@Serializable data object ModelDetail : NavKey

private enum class Tab(val label: String) { Printer("Printer"), Models("Models"), Create("Create") }

@Composable
fun MainNavigation(vm: AppViewModel) {
    val backStack = rememberNavBackStack(Home)
    val state by vm.state.collectAsStateWithLifecycle()
    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<Home> { HomeScreen(state, vm, onOpenModel = { if (backStack.lastOrNull() != ModelDetail) backStack.add(ModelDetail) }) }
            entry<ModelDetail> {
                AppScaffold(state, vm, title = state.source?.title ?: "Model", onBack = { backStack.removeLastOrNull() }) { m ->
                    ModelScreen(state, vm, m)
                }
            }
        },
    )
}

@Composable
private fun HomeScreen(state: AppState, vm: AppViewModel, onOpenModel: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.Printer) }
    // Bottom bar on phones and the folded cover screen; navigation rail on tablets, unfolded foldables and landscape.
    NavigationSuiteScaffold(
        navigationSuiteItems = {
            Tab.entries.forEach { t ->
                item(
                    selected = tab == t,
                    onClick = { tab = t },
                    icon = { Icon(when (t) { Tab.Printer -> Icons.Rounded.Print; Tab.Models -> Icons.Rounded.ViewInAr; Tab.Create -> Icons.Rounded.AutoAwesome }, null) },
                    label = { Text(t.label) },
                )
            }
        },
    ) {
        AppScaffold(state, vm, title = "BambuFlow") { m ->
            BoxWithConstraints(m) {
                val wide = maxWidth >= 720.dp
                Column(Modifier.fillMaxSize()) {
                    state.update.release?.let { r -> UpdateBanner(r.version, state.update.busy, state.update.apk != null, vm::installUpdate) }
                    when (tab) {
                        Tab.Printer -> PrinterScreen(state, vm, Modifier.fillMaxSize(), twoColumns = wide)
                        Tab.Models -> if (wide) {
                            // Unfolded / tablet: list and model side by side, no screen change.
                            Row(Modifier.fillMaxSize()) {
                                ModelsScreen(state, vm, onOpenModel = {}, modifier = Modifier.weight(0.45f).fillMaxHeight())
                                VerticalDivider()
                                Box(Modifier.weight(0.55f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                    if (state.source != null) ModelScreen(state, vm, Modifier.fillMaxSize())
                                    else Text("Pick a model to see it here.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else ModelsScreen(state, vm, onOpenModel, Modifier.fillMaxSize())
                        Tab.Create -> CreateScreen(state, vm, onOpenModel = { if (wide) tab = Tab.Models else onOpenModel() }, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateBanner(version: String, busy: Boolean, ready: Boolean, onUpdate: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("BambuFlow $version is available", Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyMedium)
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else FilledTonalButton(onClick = onUpdate) { Text(if (ready) "Install" else "Update") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppScaffold(
    state: AppState,
    vm: AppViewModel,
    title: String,
    onBack: (() -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    val snack = remember { SnackbarHostState() }
    var showSettings by remember { mutableStateOf(false) }
    LaunchedEffect(state.message, state.error) {
        (state.error ?: state.message)?.let { snack.showSnackbar(it); vm.dismissMessage() }
    }
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(title, maxLines = 1) },
                    navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                    actions = {
                        Text(
                            when (state.connection) {
                                Connection.Connected -> "Mac connected"
                                Connection.Searching -> "Finding your Mac…"
                                Connection.Offline -> if (state.account != null) "Bambu Cloud" else "Mac not found"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        IconButton(onClick = { vm.showAccount(true) }) {
                            Icon(if (state.account != null) Icons.Rounded.AccountCircle else Icons.Rounded.PersonOutline, "Bambu Lab account")
                        }
                        IconButton(onClick = { showSettings = true }) { Icon(Icons.Rounded.Settings, "Settings") }
                    },
                )
                if (state.busy != null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(state.busy, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
            }
        },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) { content(Modifier.fillMaxSize()) }
    }
    if (showSettings) BridgeDialog(state, vm, onDismiss = { showSettings = false }, onSave = { url -> showSettings = false; if (url.trim() != state.bridgeUrl) vm.connect(url) })
    if (state.showAccount) AccountDialog(state, vm)
}

@Composable
private fun BridgeDialog(state: AppState, vm: AppViewModel, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var url by remember { mutableStateOf(state.bridgeUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Mac bridge", style = MaterialTheme.typography.titleSmall)
                Text("BambuFlow on the Mac opens, slices and prints models. It's found automatically on your Wi-Fi and over Tailscale once it's been seen; type its address to use another network.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(url, { url = it }, label = { Text("Address") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Bambu Lab account", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { vm.showAccount(true) }) { Text(state.account ?: "Sign in") }
                }
                Text("Theme", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { m -> FilterChip(selected = state.theme == m, onClick = { vm.setTheme(m) }, label = { Text(m.label) }) }
                }
                Text("Updates", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Version ${BuildConfig.VERSION_NAME}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { vm.checkForUpdates(manual = true) }, enabled = !state.update.busy) { Text("Check now") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(url) }) { Text(if (url.trim() == state.bridgeUrl) "Done" else "Connect") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
