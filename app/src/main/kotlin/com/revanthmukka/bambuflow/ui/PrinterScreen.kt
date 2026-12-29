package com.revanthmukka.bambuflow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.revanthmukka.bambuflow.data.PrinterStatus

@Composable
fun PrinterScreen(state: AppState, vm: AppViewModel, modifier: Modifier = Modifier, twoColumns: Boolean = false) {
    val st = state.status
    if (twoColumns) {
        // Unfolded / tablet: camera and job on the left, temperatures and AMS on the right.
        Row(modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.account == null) SignInCard(vm)
                CameraCard(state, vm)
                if (st != null) JobCard(st, vm) else Placeholder(placeholderText(state))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (st != null) { TempsCard(st); AmsCard(st) }
            }
        }
        return
    }
    LazyColumn(modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.account == null) item { SignInCard(vm) }
        item { CameraCard(state, vm) }
        item { if (st != null) JobCard(st, vm) else Placeholder(placeholderText(state)) }
        if (st != null) {
            item { TempsCard(st) }
            item { AmsCard(st) }
        }
    }
}

@Composable
private fun Placeholder(text: String) {
    Card(Modifier.fillMaxWidth()) { Text(text, Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium) }
}

private fun placeholderText(state: AppState) = when {
    state.device != null -> "Reading printer status…"
    state.account == null && state.connection != Connection.Connected -> "Sign in, or start BambuFlow on your Mac, to see your printer."
    state.connection == Connection.Searching && state.account == null -> "Looking for your printer…"
    else -> "No printer on your Bambu account yet."
}

@Composable
private fun SignInCard(vm: AppViewModel) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sign in to Bambu Lab", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("See your printer, AMS and print history anywhere, even when the Mac is off. Uses your Bambu Handy / MakerWorld account.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilledTonalButton(onClick = { vm.showAccount(true) }) { Text("Sign in") }
        }
    }
}

@Composable
private fun CameraCard(state: AppState, vm: AppViewModel) {
    val dev = state.device ?: return
    var failed by remember(dev.dev_id) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column {
            if (!failed && state.connection == Connection.Connected) {
                SubcomposeAsyncImage(
                    model = vm.bridge.cameraSnapshotUrl(dev.dev_id) + "?t=" + (state.cameraTick / 4000),
                    contentDescription = "Chamber camera",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)),
                    error = { failed = true },
                )
            } else {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VideocamOff, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(if (state.connection == Connection.Connected) "Camera isn't available. Turn on LAN Only Liveview on the printer to see it here."
                        else "The camera streams through BambuFlow on your Mac at home.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            ListItem(
                headlineContent = { Text(dev.name.ifBlank { "Printer" }, fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text("${dev.model} · ${if (dev.online) "Online" else "Offline"}") },
                trailingContent = {
                    val light = state.status?.chamber_light == true
                    OutlinedButton(onClick = { vm.control("light", lightOn = !light) }) {
                        Icon(Icons.Rounded.Lightbulb, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (light) "Light off" else "Light on")
                    }
                },
            )
        }
    }
}

@Composable
private fun JobCard(st: PrinterStatus, vm: AppViewModel) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stateLabel(st), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(st.subtask_name.ifBlank { "No job" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (st.isActive || st.mc_percent in 1..99) {
                LinearProgressIndicator(progress = { st.mc_percent / 100f }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "${st.mc_percent} percent" })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${st.mc_percent}% · layer ${st.layer_num}/${st.total_layer_num}", style = MaterialTheme.typography.bodyMedium)
                    Text("${formatDuration(st.mc_remaining_time * 60)} left", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (st.isActive) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (st.isPaused) {
                        FilledTonalButton(onClick = { vm.control("resume") }) { Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Resume") }
                    } else {
                        FilledTonalButton(onClick = { vm.control("pause") }) { Icon(Icons.Rounded.Pause, null); Spacer(Modifier.width(6.dp)); Text("Pause") }
                    }
                }
            }
            if (st.print_error != 0) Text("The printer reports an error (code ${st.print_error}).", color = MaterialTheme.colorScheme.error)
        }
    }
}

private fun stateLabel(st: PrinterStatus) = when (st.gcode_state.uppercase()) {
    "RUNNING" -> "PRINTING"
    "PREPARE" -> "PREPARING"
    "PAUSE" -> "PAUSED"
    "FINISH" -> "FINISHED"
    "FAILED" -> "FAILED"
    "IDLE", "" -> "IDLE"
    else -> st.gcode_state.uppercase()
}

@Composable
private fun TempsCard(st: PrinterStatus) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            Telemetry("Nozzle", st.nozzle_temper, st.nozzle_target_temper)
            Telemetry("Bed", st.bed_temper, st.bed_target_temper)
        }
    }
}

@Composable
private fun Telemetry(label: String, now: Double, target: Double) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${now.toInt()}°" + if (target > 0) " / ${target.toInt()}°" else "", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AmsCard(st: PrinterStatus) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("AMS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (st.ams_temp.isNotBlank()) Text("${st.ams_temp}°C · humidity ${st.ams_humidity}", style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                st.ams_trays.sortedBy { it.slot }.forEach { t ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics(mergeDescendants = true) {}) {
                        ColorDot(t.color_hex, size = 36.dp, empty = !t.isLoaded)
                        Text(t.label.ifBlank { "A${t.slot}" }, style = MaterialTheme.typography.labelMedium)
                        Text(if (t.isLoaded) t.material else "Empty", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (t.remain_percent >= 0) Text("${t.remain_percent}%", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
