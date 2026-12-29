package com.revanthmukka.bambuflow.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

@Composable
fun ModelsScreen(state: AppState, vm: AppViewModel, onOpenModel: () -> Unit, modifier: Modifier = Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFile(uri, onOpenModel)
    }
    LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Add a model", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("MakerWorld link or model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            IconButton(onClick = { vm.lookup(query) }, enabled = query.isNotBlank() && state.busy == null) {
                                Icon(Icons.Rounded.Search, contentDescription = "Look up")
                            }
                        },
                    )
                    Button(
                        onClick = { picker.launch(arrayOf("application/octet-stream", "model/3mf", "model/stl", "application/vnd.ms-pki.stl", "*/*")) },
                        enabled = state.busy == null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                        Text("  Import .3mf or .stl from Files")
                    }
                }
            }
        }
        if (state.library.isNotEmpty()) {
            item { Text("Recent prints", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
            items(state.library, key = { it.id }) { task ->
                Card(Modifier.fillMaxWidth().clickable(enabled = state.busy == null && task.design_id.isNotBlank()) { vm.openTask(task, onOpenModel) }) {
                    ListItem(
                        leadingContent = {
                            AsyncImage(model = task.cover, contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)))
                        },
                        headlineContent = { Text(task.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("${formatDuration(task.cost_time_sec)} · ${"%.0f".format(task.weight_g)} g") },
                    )
                }
            }
        }
    }

    state.lookup?.let { lk ->
        AlertDialog(
            onDismissRequest = vm::clearLookup,
            title = { Text(lk.title.ifBlank { "Choose a profile" }) },
            text = {
                Column {
                    if (lk.creator.isNotBlank()) Text("by ${lk.creator}", style = MaterialTheme.typography.bodySmall)
                    lk.instances.forEachIndexed { i, inst ->
                        if (i > 0) HorizontalDivider()
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.openInstance(lk.id, inst.id, lk.title, onOpenModel) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(inst.title, style = MaterialTheme.typography.bodyMedium)
                                Text("${inst.plates} plate${if (inst.plates == 1) "" else "s"} · ${formatDuration(inst.prediction_sec)} · ${"%.0f".format(inst.weight_g)} g",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (lk.instances.isEmpty()) Text("This model has no print profiles.")
                }
            },
            confirmButton = { TextButton(onClick = vm::clearLookup) { Text("Close") } },
        )
    }
}
