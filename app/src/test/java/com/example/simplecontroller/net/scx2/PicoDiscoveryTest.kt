package com.example.simplecontroller.net.scx2

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.net.InetAddress

class PicoDiscoveryTest {
    // Locally administered example IDs and the documentation subnet only.
    private val id = "020A1B2C3D4E"
    private val transaction = 0x8d00
    private fun ip(text: String) = InetAddress.getByName(text) as Inet4Address
    private val board = ip("192.0.2.123")
    private val subnet = PicoSubnet(ip("192.0.2.5"), 24)
    private fun lookup() = PicoLookup(id, transaction, subnet)

    @Test fun acceptedFormatsAreUnambiguousAndNormalizeToTheFirmwareName() {
        for (raw in listOf(id, "  020a1b2c3d4e ", "02:0A:1B:2c:3D:4e", "02-0a-1b-2c-3d-4e"))
            assertEquals(id, PhonePico.normalize(raw))
        for (raw in listOf("", "020a1b2c3d4", "020a1b2c3d4ef", "FF:FF:FF:FF:FF:FF",
            "000000000000", "01:00:00:00:00:01", "02:0a-1b:2c:3d:4e", "02:0a:1b:2c:3d:4e:",
            "０２０A1B2C3D4E", "02 0a 1b 2c 3d 4e", "020a1b2c3d4g", "SCX2-" + id))
            assertNull(raw, PhonePico.normalize(raw))
        assertFalse(PhonePico.valid(id.lowercase()))
        assertTrue(PhonePico.valid(id))
    }

    @Test fun onlyAValidPairedIdCanConnectWithoutAHostAndOnlyOnTheStandardPort() {
        for (trigger in BridgeTriggerMode.entries) {
            val target = BridgeConnectionIntent.Endpoint("", 42736, trigger, id)
            assertTrue(target.valid)
            assertEquals(trigger, target.triggerMode)
            assertFalse(target.copy(port = 42734).valid)
            assertFalse(target.copy(picoId = "000000000000", host = "192.0.2.7").valid)
            assertFalse(target.copy(picoId = null).valid)
            assertTrue(target.copy(picoId = null, host = "custom.local", port = 9001).valid)
        }
    }

    @Test fun onlyTheCurrentForegroundAttemptCanStoreAnAddress() {
        val first = BridgeConnectionIntent.Endpoint("", 42736, BridgeTriggerMode.USB_BUTTONS, id)
        val policy = BridgeConnectionIntent()
        assertTrue(policy.connect(first, 10))
        assertFalse(policy.confirmPico(first.copy(picoId = "020A1B2C3D50"), "192.0.2.6"))
        assertEquals("", policy.snapshot()!!.endpoint.host)
        assertTrue(policy.confirmPico(first, "192.0.2.123"))
        assertFalse(policy.confirmPico(first, "192.0.2.6"))
        val second = policy.snapshot()!!.endpoint
        assertEquals("192.0.2.123", second.host)
        assertEquals(id, second.picoId)
        assertTrue(second.usbButtons)
        val restored = BridgeConnectionIntent()
        assertTrue(restored.restore(policy.snapshot(), 100))
        assertFalse(restored.confirmPico(second, "192.0.2.6"))
        assertTrue(restored.foreground(101))
        assertTrue(restored.confirmPico(second, "192.0.2.6"))
        restored.background(110)
        assertFalse(restored.confirmPico(restored.endpoint!!, "192.0.2.8"))
        assertFalse(restored.foreground(300_110))
        policy.disconnect()
        assertFalse(policy.confirmPico(second, "192.0.2.6"))
        assertNull(policy.snapshot())
    }

    @Test fun restrictToAnotherHostOnTheSameUsableWifiSubnet() {
        assertTrue(subnet.accepts(board))
        for (bad in listOf("192.0.2.0", "192.0.2.255", "192.0.2.5", "192.0.3.1",
            "127.0.0.1", "224.0.0.251", "169.254.1.2", "0.0.0.0"))
            assertFalse(bad, subnet.accepts(ip(bad)))
        assertTrue(PicoSubnet(ip("192.0.0.2"), 22).accepts(ip("192.0.3.254")))
        assertFalse(PicoSubnet(ip("192.0.0.2"), 22).accepts(ip("192.0.3.255")))
        assertFalse(PicoSubnet(ip("169.254.1.4"), 24).accepts(ip("169.254.1.8")))
        assertFalse(PicoSubnet(ip("224.1.2.3"), 24).accepts(ip("224.1.2.4")))
        for (invalidPrefix in listOf(-1, 0, 31, 32, 33))
            assertFalse(PicoSubnet(subnet.local, invalidPrefix).accepts(board))
    }

    private fun DataOutputStream.name(vararg labels: String) {
        labels.forEach { writeByte(it.length); writeBytes(it) }
        writeByte(0)
    }

    @Test fun sendsASingleDirectSrvQuestionForTheRequestedBoard() {
        val expected = ByteArrayOutputStream()
        DataOutputStream(expected).use { out ->
            out.writeShort(transaction)
            out.writeShort(0); out.writeShort(1); out.writeShort(0)
            out.writeShort(0); out.writeShort(0)
            out.name("SCX2-020A1B2C3D4E", "_scx2", "_udp", "local")
            out.writeShort(33); out.writeShort(1)
        }
        assertArrayEquals(expected.toByteArray(), lookup().query())
    }

    // lwIP mdns_add_srv_answer's one-question response with an additional A record.
    private fun reply(peer: Inet4Address = board, serviceId: String = id, hostId: String = id,
                      srvPort: Int = 42736, compressed: Boolean = true, ttl: Int = 10): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeShort(transaction); out.writeShort(0x8400)
            out.writeShort(1); out.writeShort(1); out.writeShort(0); out.writeShort(1)
            out.name("SCX2-" + serviceId, "_scx2", "_udp", "local")
            out.writeShort(33); out.writeShort(1)
            if (compressed) out.writeShort(0xc00c)
            else out.name("SCX2-" + serviceId, "_scx2", "_udp", "local")
            out.writeShort(33); out.writeShort(1); out.writeInt(ttl); out.writeShort(31)
            out.writeInt(0); out.writeShort(srvPort)
            val target = out.size()
            out.name("scx2-" + hostId.lowercase(), "local")
            if (compressed) out.writeShort(0xc000 or target)
            else out.name("scx2-" + hostId.lowercase(), "local")
            out.writeShort(1); out.writeShort(1); out.writeInt(ttl); out.writeShort(4)
            out.write(peer.address)
        }
        return bytes.toByteArray()
    }

    @Test fun decodesThePhoneFirmwareRepliesAfterFiveDhcpRenumbers() {
        // Captured in RAM from the project’s app_discovery.c and Pico SDK 2.3.1
        // using its test-only station 02:00:ab:c1:ef:01 and RFC 5737 addresses.
        val prefix = "8d008400000100010000000111534358322d303230304142433145463031055f736378" +
            "32045f756470056c6f63616c0000210001c00c002100010000000a001f00000000a6f0" +
            "11736378322d303230306162633165663031056c6f63616c00c046000100010000000a" +
            "0004c00002"
        for (last in 55..59) {
            val bytes = (prefix + last.toString(16)).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            val address = ip("192.0.2." + last)
            val probe = PicoLookup("0200ABC1EF01", transaction, subnet)
            probe.receive(bytes, address, 5353)
            assertEquals(address, probe.result)
        }
    }

    @Test fun acceptsCompressedOrPlainRepliesAndRenumberedPicoOnNextLookup() {
        val first = lookup()
        first.receive(reply(), board, 5353)
        assertEquals(board, first.result)
        first.receive(reply(compressed = false), board, 5353)
        assertEquals(board, first.result)
        val second = lookup()
        val next = ip("192.0.2.7")
        second.receive(reply(next, compressed = false), next, 5353)
        assertEquals(next, second.result)
    }

    @Test fun ignoresWrongTransactionsOrPortsAndRejectsDuplicateAddresses() {
        val first = lookup()
        first.receive(reply().apply { this[0] = 0 }, board, 5353)
        first.receive(reply(), board, 42736)
        assertNull(first.result)
        first.receive(reply(), board, 5353)
        assertEquals(board, first.result)
        val other = ip("192.0.2.7")
        first.receive(reply(other), other, 5353)
        assertNull(first.result)
        first.receive(reply(), board, 5353)
        assertNull(first.result)
    }

    @Test fun rejectsTruncationForeignHostConflictingSourceBadPortExpiredAndCompressionCycles() {
        val valid = reply()
        for (size in 0 until valid.size) {
            val partial = lookup()
            partial.receive(valid.copyOf(size), board, 5353)
            assertNull(partial.result)
        }
        for (bad in listOf(reply(serviceId = "020A1B2C3D4F"), reply(hostId = "020A1B2C3D4F"),
            reply(ip("192.0.2.51")), reply(srvPort = 42734), reply(ttl = 0), valid + 0,
            reply().apply { this[2] = 0x86.toByte() },
            reply().apply { this[12] = 0xc0.toByte(); this[13] = 12 },
            reply().apply { this[19] = 0xc0.toByte(); this[20] = 12 })) {
            val probe = lookup()
            probe.receive(bad, board, 5353)
            assertNull(probe.result)
        }
    }
}
