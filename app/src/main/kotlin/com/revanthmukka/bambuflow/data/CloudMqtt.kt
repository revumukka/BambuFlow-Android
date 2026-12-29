package com.revanthmukka.bambuflow.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.UUID
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Live printer status straight from Bambu Cloud MQTT (us.mqtt.bambulab.com:8883), the channel Handy uses.
 * Keeps one TLS connection open while the app is visible, merges the printer's incremental reports, and
 * publishes pause/resume/light commands. A minimal MQTT 3.1.1 client: CONNECT, SUBSCRIBE, PUBLISH QoS 0, PING.
 */
class CloudMqtt(private val cloud: BambuCloud) {
    private val _status = MutableStateFlow<PrinterStatus?>(null)
    val status: StateFlow<PrinterStatus?> = _status
    private var job: Job? = null
    @Volatile private var out: OutputStream? = null
    private val merged = JSONObject()

    fun start(scope: CoroutineScope, devId: String) {
        stop()
        synchronized(merged) { merged.keys().asSequence().toList().forEach(merged::remove) }
        job = scope.launch(Dispatchers.IO) {
            var backoff = 2_000L
            while (isActive) {
                val began = System.currentTimeMillis()
                runCatching { session(devId) { isActive } }
                out = null
                if (System.currentTimeMillis() - began > 60_000) backoff = 2_000L // was a healthy session; retry quickly
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(30_000)
            }
        }
    }

    fun stop() { job?.cancel(); job = null; runCatching { out?.close() }; out = null }

    suspend fun publish(devId: String, payload: JSONObject) = withContext(Dispatchers.IO) {
        val o = out ?: throw IllegalStateException("Not connected to the printer yet. Try again in a moment.")
        synchronized(o) { o.write(packet(0x30, str("device/$devId/request") + payload.toString().toByteArray())); o.flush() }
    }

    private fun session(devId: String, active: () -> Boolean) {
        val s = cloud.session ?: return
        val host = cloud.mqttHost(s.region)
        val sock = SSLSocketFactory.getDefault().createSocket() as SSLSocket
        sock.connect(InetSocketAddress(host, 8883), 10_000)
        sock.soTimeout = 5_000
        sock.use {
            val o = sock.getOutputStream()
            val inp = DataInputStream(sock.getInputStream())
            val user = if (s.uid.startsWith("u_")) s.uid else "u_${s.uid}"
            val vh = str("MQTT") + byteArrayOf(4, 0xC2.toByte(), 0, 60)
            o.write(packet(0x10, vh + str("BambuFlowAndroid_${UUID.randomUUID().toString().take(8)}") + str(user) + str(s.token)))
            val (h, body) = read(inp)
            if (h shr 4 != 2 || body.size < 2 || body[1].toInt() != 0) throw IllegalStateException("Bambu Cloud refused the connection")
            o.write(packet(0x82, byteArrayOf(0, 1) + str("device/$devId/report") + byteArrayOf(0)))
            o.write(packet(0x30, str("device/$devId/request") + """{"pushing":{"sequence_id":"1","command":"pushall","version":1,"push_target":1}}""".toByteArray()))
            o.flush()
            out = o
            var lastPing = System.currentTimeMillis()
            while (active()) {
                try {
                    val (hdr, b) = read(inp)
                    if (hdr shr 4 == 3 && b.size >= 2) {
                        val tlen = ((b[0].toInt() and 0xFF) shl 8) or (b[1].toInt() and 0xFF)
                        var start = 2 + tlen
                        if (hdr and 0x06 != 0) start += 2
                        runCatching { JSONObject(String(b, start, b.size - start)) }.getOrNull()?.optJSONObject("print")?.let(::absorb)
                    }
                } catch (_: SocketTimeoutException) { /* idle; fall through to keep-alive */ }
                if (System.currentTimeMillis() - lastPing > 25_000) {
                    synchronized(o) { o.write(byteArrayOf(0xC0.toByte(), 0)); o.flush() }
                    lastPing = System.currentTimeMillis()
                }
            }
        }
    }

    private fun absorb(print: JSONObject) {
        val st = synchronized(merged) {
            print.keys().forEach { k -> merged.put(k, print.get(k)) }
            toStatus(merged)
        }
        _status.value = st
    }

    private fun toStatus(m: JSONObject): PrinterStatus {
        val unit = m.optJSONObject("ams")?.optJSONArray("ams")?.optJSONObject(0)
        val trays = unit?.optJSONArray("tray").objects().mapIndexed { i, t ->
            val type = t.optString("tray_type").trim()
            val col = t.optString("tray_color")
            AmsTray(
                slot = i + 1,
                label = "A${i + 1}",
                material = t.optString("tray_sub_brands").ifBlank { type.ifBlank { "Empty" } },
                tray_type = type,
                color_hex = if (type.isNotEmpty() && col.length >= 6) "#" + col.take(6).uppercase() else "",
                remain_percent = if (type.isNotEmpty()) t.optInt("remain", -1) else -1,
            )
        }
        var light = false
        m.optJSONArray("lights_report").objects().forEach { if (it.optString("node") == "chamber_light") light = it.optString("mode") == "on" }
        return PrinterStatus(
            connected = true,
            gcode_state = m.optString("gcode_state", "IDLE"),
            mc_percent = m.optInt("mc_percent"),
            layer_num = m.optInt("layer_num"),
            total_layer_num = m.optInt("total_layer_num"),
            mc_remaining_time = m.optInt("mc_remaining_time"),
            subtask_name = m.optString("subtask_name"),
            nozzle_temper = m.optDouble("nozzle_temper", 0.0),
            nozzle_target_temper = m.optDouble("nozzle_target_temper", 0.0),
            bed_temper = m.optDouble("bed_temper", 0.0),
            bed_target_temper = m.optDouble("bed_target_temper", 0.0),
            chamber_light = light,
            ams_humidity = unit?.optString("humidity").orEmpty(),
            ams_temp = unit?.optString("temp").orEmpty(),
            ams_trays = trays,
            print_error = m.optInt("print_error"),
            message = "Live from Bambu Cloud",
        )
    }

    companion object {
        internal fun str(s: String): ByteArray { val b = s.toByteArray(); return byteArrayOf((b.size shr 8).toByte(), b.size.toByte()) + b }

        internal fun packet(type: Int, body: ByteArray): ByteArray {
            val len = ByteArrayOutputStream()
            var n = body.size
            do { var d = n % 128; n /= 128; if (n > 0) d = d or 0x80; len.write(d) } while (n > 0)
            return byteArrayOf(type.toByte()) + len.toByteArray() + body
        }

        private fun read(inp: DataInputStream): Pair<Int, ByteArray> {
            val first = inp.readUnsignedByte()
            var mult = 1; var len = 0
            while (true) { val b = inp.readUnsignedByte(); len += (b and 0x7F) * mult; if (b and 0x80 == 0) break; mult *= 128 }
            val body = ByteArray(len); inp.readFully(body)
            return first to body
        }

        fun controlPayload(action: String, lightOn: Boolean? = null): JSONObject {
            val seq = (System.currentTimeMillis() / 1000 % 100000).toString()
            return when (action) {
                "pause", "resume" -> JSONObject().put("print", JSONObject().put("sequence_id", seq).put("command", action).put("param", ""))
                "light" -> JSONObject().put("system", JSONObject().put("sequence_id", seq).put("command", "ledctrl")
                    .put("led_node", "chamber_light").put("led_mode", if (lightOn == true) "on" else "off")
                    .put("led_on_time", 500).put("led_off_time", 500).put("loop_times", 0).put("interval_time", 0))
                else -> throw IllegalArgumentException("Unsupported action $action")
            }
        }
    }
}
