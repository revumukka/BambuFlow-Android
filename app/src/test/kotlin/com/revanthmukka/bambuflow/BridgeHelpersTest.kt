package com.revanthmukka.bambuflow

import com.revanthmukka.bambuflow.data.BridgeDiscovery
import com.revanthmukka.bambuflow.data.PrinterStatus
import com.revanthmukka.bambuflow.ui.formatDuration
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeHelpersTest {
    @Test fun normalizesTypedAddresses() {
        assertEquals("http://10.0.0.20:8770", BridgeDiscovery.normalize("10.0.0.20"))
        assertEquals("http://100.64.1.2:9000", BridgeDiscovery.normalize("http://100.64.1.2:9000/"))
        assertEquals("http://mac.local:8770", BridgeDiscovery.normalize(" mac.local "))
    }

    @Test fun formatsDurations() {
        assertEquals("2h 5m", formatDuration(7500))
        assertEquals("45m", formatDuration(2700))
        assertEquals("–", formatDuration(0))
    }

    @Test fun decodesLiveStatusPayload() {
        val raw = """{"connected": true, "dev_id": "22E8AJ661600457", "gcode_state": "PAUSE", "mc_percent": 42, "layer_num": 10, "total_layer_num": 100, "mc_remaining_time": 30, "subtask_name": "benchy", "nozzle_temper": 220.0, "nozzle_target_temper": 220.0, "bed_temper": 60.0, "bed_target_temper": 60.0, "ams_trays": [{"slot": 1, "label": "A1", "material": "PLA", "tray_type": "PLA", "color_hex": "#F7F3F0", "remain_percent": -1}, {"slot": 2, "label": "A2", "material": "", "tray_type": "", "color_hex": "", "remain_percent": -1}], "printer_ai": {"x": 1}}"""
        val st = Json { ignoreUnknownKeys = true }.decodeFromString(PrinterStatus.serializer(), raw)
        assertTrue(st.isActive)
        assertTrue(st.isPaused)
        assertTrue(st.ams_trays[0].isLoaded)
        assertTrue(!st.ams_trays[1].isLoaded)
    }
}

class UpdaterTest {
    @Test fun comparesVersions() {
        val u = com.revanthmukka.bambuflow.data.Updater
        assertTrue(u.isNewer("1.0.1", "1.0.0"))
        assertTrue(u.isNewer("1.1", "1.0.9"))
        assertTrue(!u.isNewer("1.0.0", "1.0.0"))
        assertTrue(!u.isNewer("0.9.9", "1.0.0"))
        assertTrue(u.isNewer("2.0.0", "1.12.3"))
    }
}
