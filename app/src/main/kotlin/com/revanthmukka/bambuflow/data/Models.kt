package com.revanthmukka.bambuflow.data

import kotlinx.serialization.Serializable

// Payloads of the BambuFlow Mac bridge (same API the iPhone app uses). Unknown fields are ignored.

@Serializable
data class Health(val status: String = "", val version: String? = null, val tailscale_ip: String? = null)

@Serializable
data class Device(
    val dev_id: String,
    val name: String = "",
    val model: String = "",
    val online: Boolean = false,
    val print_status: String = "",
    val nozzle_diameter: Double? = null,
)

@Serializable
data class DevicesResponse(val ok: Boolean = false, val devices: List<Device> = emptyList(), val error: String? = null)

@Serializable
data class AmsTray(
    val slot: Int,
    val label: String = "",
    val material: String = "",
    val tray_type: String = "",
    val color_hex: String = "",
    val remain_percent: Int = -1,
) {
    val isLoaded: Boolean get() = tray_type.isNotBlank()
}

@Serializable
data class PrinterStatus(
    val connected: Boolean = false,
    val dev_id: String = "",
    val gcode_state: String = "",
    val mc_percent: Int = 0,
    val layer_num: Int = 0,
    val total_layer_num: Int = 0,
    val mc_remaining_time: Int = 0,
    val subtask_name: String = "",
    val nozzle_temper: Double = 0.0,
    val nozzle_target_temper: Double = 0.0,
    val bed_temper: Double = 0.0,
    val bed_target_temper: Double = 0.0,
    val chamber_light: Boolean = false,
    val ams_humidity: String = "",
    val ams_temp: String = "",
    val ams_trays: List<AmsTray> = emptyList(),
    val print_error: Int = 0,
    val message: String = "",
) {
    val isActive: Boolean get() = gcode_state.uppercase() in setOf("RUNNING", "PREPARE", "PAUSE")
    val isPaused: Boolean get() = gcode_state.equals("PAUSE", ignoreCase = true)
}

@Serializable
data class ActionResponse(
    val ok: Boolean = false,
    val queued: Boolean? = null,
    val message: String? = null,
    val error: String? = null,
)

@Serializable
data class LibraryTask(
    val id: String,
    val title: String = "",
    val cover: String = "",
    val design_id: String = "",
    val instance_id: String = "",
    val weight_g: Double = 0.0,
    val cost_time_sec: Int = 0,
    val status: Int = 0,
)

@Serializable
data class LibraryResponse(val ok: Boolean = false, val tasks: List<LibraryTask> = emptyList())

@Serializable
data class DesignInstance(
    val id: String,
    val profile_id: String = "",
    val title: String = "",
    val cover: String = "",
    val weight_g: Double = 0.0,
    val prediction_sec: Int = 0,
    val plates: Int = 1,
)

@Serializable
data class DesignLookup(
    val ok: Boolean = false,
    val id: String = "",
    val title: String = "",
    val cover: String = "",
    val creator: String = "",
    val instances: List<DesignInstance> = emptyList(),
)

@Serializable
data class MakerIntent(val filament_colors: List<String>? = null)

@Serializable
data class Source(
    val ok: Boolean = true,
    val source_id: String,
    val title: String = "",
    val filename: String = "",
    val plate_count: Int? = null,
    val object_count: Int? = null,
    val maker_intent: MakerIntent? = null,
    val normalized_colors: List<String>? = null,
)

@Serializable
data class SliceResult(
    val ok: Boolean = false,
    val job_id: String = "",
    val estimated_time_str: String = "",
    val total_weight_g: Double = 0.0,
    val ams_mapping: List<Int>? = null,
    val plate_count_sliced: Int? = null,
    val error: String? = null,
)

@Serializable
data class Image3DStarted(val ok: Boolean = false, val job_id: String = "", val error: String? = null)

@Serializable
data class Image3DResult(
    val source_id: String = "",
    val title: String = "",
    val size_mm: List<Double>? = null,
    val faces: Int? = null,
    val grams: Double? = null,
)

@Serializable
data class Image3DJob(
    val ok: Boolean = true,
    val job_id: String = "",
    val state: String = "",
    val message: String = "",
    val engine: String = "",
    val error: String = "",
    val result: Image3DResult? = null,
) {
    val isFinished: Boolean get() = state == "done" || state == "error"
}
