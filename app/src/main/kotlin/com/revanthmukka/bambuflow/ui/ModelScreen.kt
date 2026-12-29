package com.revanthmukka.bambuflow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.sceneview.AssetLoadState
import io.github.sceneview.SceneStage
import io.github.sceneview.SceneView

@Composable
fun ModelScreen(state: AppState, vm: AppViewModel, modifier: Modifier = Modifier) {
    val src = state.source ?: return
    var confirmPrint by remember { mutableStateOf(false) }
    val colors = src.normalized_colors ?: src.maker_intent?.filament_colors.orEmpty()
    val trays = state.status?.ams_trays.orEmpty()

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth().aspectRatio(1f)) {
            ModelPreview(vm.bridge.previewGlbUrl(src.source_id, state.plate))
        }
        val plates = src.plate_count ?: 1
        if (plates > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..plates).forEach { p -> FilterChip(selected = state.plate == p, onClick = { vm.setPlate(p) }, label = { Text("Plate $p") }) }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(src.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (colors.isNotEmpty()) {
                    Text("Colors in the model", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        colors.forEach { ColorDot(it, 22.dp) }
                    }
                }
                if (trays.isNotEmpty()) {
                    Text("Loaded in the AMS", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        trays.sortedBy { it.slot }.forEach { t -> ColorDot(t.color_hex, 22.dp, empty = !t.isLoaded) }
                    }
                }
            }
        }
        state.slice?.let { sl ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    Stat("Print time", sl.estimated_time_str.ifBlank { "–" })
                    Stat("Filament", "%.0f g".format(sl.total_weight_g))
                    sl.plate_count_sliced?.let { Stat("Plates", "$it") }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onClick = vm::slice, enabled = state.busy == null, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Layers, null); Spacer(Modifier.width(6.dp)); Text("Slice")
            }
            Button(onClick = { confirmPrint = true }, enabled = state.busy == null && state.slice != null && state.device != null, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Print, null); Spacer(Modifier.width(6.dp)); Text("Print")
            }
        }
    }

    if (confirmPrint) {
        AlertDialog(
            onDismissRequest = { confirmPrint = false },
            title = { Text("Start printing on ${state.device?.name ?: "the printer"}?") },
            text = { Text("Make sure the build plate is clear and the right spools are loaded.") },
            confirmButton = { TextButton(onClick = { confirmPrint = false; vm.print() }) { Text("Print") } },
            dismissButton = { TextButton(onClick = { confirmPrint = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** Orbitable 3D preview of a GLB served by the Mac bridge (drag to turn, pinch to zoom). */
@Composable
fun ModelPreview(url: String, modifier: Modifier = Modifier) {
    var loadState by remember(url) { mutableStateOf<AssetLoadState>(AssetLoadState.Loading) }
    var attempt by remember(url) { mutableStateOf(0) }
    Box(modifier, contentAlignment = Alignment.Center) {
        SceneView(stage = SceneStage.Studio) {
            key(url, attempt) {
                ModelNode(url, scaleToUnits = 1f, onState = { loadState = it })
            }
        }
        when (loadState) {
            is AssetLoadState.Loading -> CircularProgressIndicator()
            is AssetLoadState.Failed -> TextButton(onClick = { attempt++ }) { Text("Couldn't load the preview. Retry") }
            else -> {}
        }
    }
}
