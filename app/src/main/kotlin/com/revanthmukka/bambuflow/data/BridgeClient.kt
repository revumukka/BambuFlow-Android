package com.revanthmukka.bambuflow.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class BridgeException(message: String) : IOException(message)

/** Talks to the BambuFlow bridge on the Mac. Everything heavy (slicing, splitting, AI) runs there. */
class BridgeClient(baseUrl: String) {
    @Volatile var baseUrl: String = baseUrl.trimEnd('/')

    val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json".toMediaType()

    fun url(path: String): String = baseUrl + path

    private suspend fun call(path: String, body: JsonObject? = null, base: String = baseUrl): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(base + path)
        if (body != null) builder.post(body.toString().toRequestBody(jsonType))
        http.newCall(builder.build()).execute().use { resp ->
            val text = resp.body.string()
            if (!resp.isSuccessful) {
                val msg = runCatching { json.decodeFromString(ActionResponse.serializer(), text).error }.getOrNull()
                throw BridgeException(msg ?: "The Mac bridge answered ${resp.code}.")
            }
            text
        }
    }

    private suspend inline fun <reified T> get(path: String): T = json.decodeFromString(call(path))
    private suspend inline fun <reified T> post(path: String, body: JsonObject): T = json.decodeFromString(call(path, body))

    /** Health of a bridge at [base] without switching to it, so several addresses can be tried at once. */
    suspend fun healthAt(base: String): Health = json.decodeFromString(Health.serializer(), call("/api/health", base = base.trimEnd('/')))
    suspend fun devices(): DevicesResponse = get("/api/cloud/devices")
    suspend fun status(devId: String): PrinterStatus = get("/api/cloud/device/$devId/status")
    suspend fun library(): LibraryResponse = get("/api/cloud/library")
    suspend fun lookupDesign(query: String): DesignLookup = post("/api/cloud/design", buildJsonObject { put("query", query) })

    suspend fun control(devId: String, action: String, lightOn: Boolean? = null): ActionResponse =
        post("/api/cloud/device/$devId/control", buildJsonObject {
            put("action", action)
            if (lightOn != null) put("on", lightOn)
        })

    suspend fun fetchModel(designId: String, instanceId: String, title: String): Source =
        post("/api/cloud/fetch-3mf", buildJsonObject {
            put("design_id", designId); put("instance_id", instanceId); put("url", ""); put("title", title)
        })

    /** Uploads a .3mf/.stl the person picked in Files. Generic colored 3MFs come back split into ≤4-color plates. */
    suspend fun upload(resolver: ContentResolver, uri: Uri): Source = withContext(Dispatchers.IO) {
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "Model.3mf"
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw BridgeException("Couldn't read that file.")
        if (bytes.size > 200 * 1024 * 1024) throw BridgeException("That file is over 200 MB.")
        val body = buildJsonObject {
            put("filename", name)
            put("title", name.substringBeforeLast('.'))
            put("file_b64", Base64.encodeToString(bytes, Base64.NO_WRAP))
        }
        json.decodeFromString(Source.serializer(), call("/api/sources/upload", body))
    }

    suspend fun slice(source: Source, trays: List<AmsTray>): SliceResult = post("/api/slice", buildJsonObject {
        put("title", source.title)
        put("cloud_source_id", source.source_id)
        put("original_source_id", source.source_id)
        put("preserve_maker_intent", true)
        put("keep_maker_orientation", true)
        putJsonArray("physical_ams_trays") {
            trays.forEach { t ->
                add(buildJsonObject {
                    put("slot", t.slot)
                    put("filament", if (t.isLoaded) t.material else "Empty Tray")
                    put("material", if (t.isLoaded) t.tray_type else "Empty")
                    put("color_hex", if (t.isLoaded) t.color_hex else "")
                    put("is_loaded", t.isLoaded)
                })
            }
        }
    })

    suspend fun print(device: Device, slice: SliceResult): ActionResponse = post("/api/cloud/device/${device.dev_id}/print", buildJsonObject {
        put("job_id", slice.job_id)
        put("device_name", device.name)
        put("estimated_time_str", slice.estimated_time_str)
        put("total_weight_g", slice.total_weight_g)
        put("use_ams", true)
        putJsonArray("ams_mapping") { (slice.ams_mapping ?: listOf(0, 1, 2, 3)).forEach { add(it) } }
        put("bed_levelling", true)
        put("flow_cali", true)
        put("timelapse", false)
        put("queue_only", false)
    })

    suspend fun startImageTo3D(image: ByteArray, title: String, heightMm: Double, engine: String): Image3DStarted =
        post("/api/image3d/generate", buildJsonObject {
            put("image_b64", Base64.encodeToString(image, Base64.NO_WRAP))
            put("filename", "photo.jpg")
            put("title", title)
            put("height_mm", heightMm)
            put("quality", "standard")
            put("flat_base", true)
            put("engine", engine)
        })

    suspend fun imageTo3DJob(id: String): Image3DJob = get("/api/image3d/jobs/$id")

    fun previewGlbUrl(sourceId: String, plate: Int = 1) = url("/api/sources/$sourceId/preview.glb?plate=$plate")
    fun cameraSnapshotUrl(devId: String) = url("/api/camera/$devId/snapshot.jpg")
}
