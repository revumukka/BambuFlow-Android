package com.revanthmukka.bambuflow.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.revanthmukka.bambuflow.data.Source
import java.io.ByteArrayOutputStream

@Composable
fun CreateScreen(state: AppState, vm: AppViewModel, onOpenModel: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var jpeg by remember { mutableStateOf<ByteArray?>(null) }
    var title by remember { mutableStateOf("") }
    var height by remember { mutableFloatStateOf(80f) }
    var engine by remember { mutableStateOf("auto") }
    val job = state.image3d
    val running = job != null && !job.isFinished

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@rememberLauncherForActivityResult
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@rememberLauncherForActivityResult
            photo = bmp
            jpeg = downscaledJpeg(bmp)
            if (title.isBlank()) title = "My Model"
            vm.resetImage3D()
        }
    }

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val done = job?.state == "done" && job.result != null
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    done -> ModelPreview(vm.bridge.previewGlbUrl(job!!.result!!.source_id), Modifier.fillMaxSize())
                    photo != null -> {
                        Image(photo!!.asImageBitmap(), contentDescription = "Chosen photo", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(16.dp))
                        if (running) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Text(job?.message ?: "Working…", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                    else -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(24.dp)) {
                        Text("Turn a photo of a toy, figure or object into a printable 3D model.", style = MaterialTheme.typography.bodyMedium)
                        FilledTonalButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Icon(Icons.Rounded.AddPhotoAlternate, null); Text("  Choose a photo")
                        }
                    }
                }
            }
        }
        job?.takeIf { it.state == "error" }?.let { Text(it.error.ifBlank { "Generation failed." }, color = MaterialTheme.colorScheme.error) }
        job?.result?.takeIf { job.state == "done" }?.let { r ->
            Text(buildString {
                r.size_mm?.takeIf { it.size == 3 }?.let { append("%.0f × %.0f × %.0f mm".format(it[0], it[1], it[2])) }
                r.grams?.let { append(" · about %.0f g".format(it)) }
                if (job.engine.isNotBlank()) append(" · ${job.engine}")
            }, style = MaterialTheme.typography.bodyMedium)
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Height: ${height.toInt()} mm", style = MaterialTheme.typography.bodyMedium)
                Slider(value = height, onValueChange = { height = it }, valueRange = 20f..240f, steps = 43)
                Text("Generator", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = engine == "auto", onClick = { engine = "auto" }, label = { Text("Apple FLiTo") })
                    FilterChip(selected = engine == "hunyuan21", onClick = { engine = "hunyuan21" }, label = { Text("Hunyuan3D 2.1") })
                }
                Text("Runs on free Hugging Face GPUs, usually in 20–60 seconds. Works best with one object on a plain background.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (job?.state == "done" && job.result != null) {
            Button(onClick = {
                vm.openSource(Source(source_id = job.result.source_id, title = job.result.title.ifBlank { title }))
                onOpenModel()
            }, modifier = Modifier.fillMaxWidth()) { Text("Open, slice and print", fontWeight = FontWeight.SemiBold) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (photo != null) FilledTonalButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !running) { Text("Another photo") }
            Button(onClick = { jpeg?.let { vm.imageTo3D(it, title.ifBlank { "My Model" }, height.toDouble(), engine) } },
                enabled = jpeg != null && !running, modifier = Modifier.weight(1f)) {
                Text(if (running) "Generating…" else if (job?.state == "done") "Generate again" else "Generate 3D model")
            }
        }
    }
}

private fun downscaledJpeg(src: Bitmap, maxSide: Int = 1024): ByteArray {
    val scale = maxSide.toFloat() / maxOf(src.width, src.height)
    val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
    return ByteArrayOutputStream().use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 92, out); out.toByteArray() }
}
