package com.revanthmukka.bambuflow

import com.revanthmukka.bambuflow.data.CloudMqtt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class CloudMqttTest {
    @Test fun encodesStringsWithLengthPrefix() {
        assertArrayEquals(byteArrayOf(0, 4) + "MQTT".toByteArray(), CloudMqtt.str("MQTT"))
    }

    @Test fun encodesRemainingLengthAtBoundaries() {
        fun header(n: Int) = CloudMqtt.packet(0x30, ByteArray(n)).let { it.copyOfRange(1, it.size - n).map { b -> b.toInt() and 0xFF } }
        assertEquals(listOf(0), header(0))
        assertEquals(listOf(127), header(127))
        assertEquals(listOf(0x80, 0x01), header(128))
        assertEquals(listOf(0xFF, 0x7F), header(16_383))
        assertEquals(listOf(0x80, 0x80, 0x01), header(16_384))
        assertEquals(0x30, CloudMqtt.packet(0x30, ByteArray(1))[0].toInt())
    }
}
