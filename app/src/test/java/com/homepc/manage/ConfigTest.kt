package com.homepc.manage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigTest {
    @Test
    fun letterAcceptsSingleCharacter() {
        assertEquals("Z:", normalizeLetter("z"))
        assertEquals("Y:", normalizeLetter("Y:"))
        assertEquals("", normalizeLetter("盘"))
    }

    @Test
    fun magicPacketIs102Bytes() {
        val packet = magicPacket("AA:BB:CC:DD:EE:FF")
        assertEquals(102, packet.size)
        repeat(6) { assertEquals(0xFF.toByte(), packet[it]) }
        assertEquals(0xAA.toByte(), packet[6])
        assertEquals(0xFF.toByte(), packet[11])
        assertEquals(0xAA.toByte(), packet[6 + 15 * 6])
    }

    @Test
    fun workstationNeedsHostPortAndUserTogether() {
        val result = parseWorkstation(
            Workstation(),
            name = "",
            pcName = "",
            host = "192.168.1.100",
            portText = "",
            user = "Administrator",
            mac = "",
            broadcast = "",
            wolPortText = "",
            lanIp = "",
        )
        assertTrue(result is WorkstationParse.Invalid)
    }

    @Test
    fun shareRejectsDuplicateLetter() {
        val existing = ShareLink(key = "z", title = "NAS共享盘", letter = "Z:", script = "mount.ps1")
        val result = parseShare(
            title = "另一块",
            letterText = "z",
            script = "other.ps1",
            remotePrefix = "",
            wanMatch = "",
            offlineText = "",
            others = listOf(existing),
        )
        assertTrue(result is ShareParse.Invalid)
    }
}
