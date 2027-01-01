package com.example.simplecontroller.net.scx2

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.nio.ByteBuffer
import java.util.Locale

/** The ID is the Wi-Fi station address printed by the router, never a profile field. */
object PhonePico {
    private val compact = Regex("[0-9a-fA-F]{12}")
    private val groups = Regex("[0-9a-fA-F]{2}([:-])[0-9a-fA-F]{2}(?:\\1[0-9a-fA-F]{2}){4}")

    fun normalize(text: String): String? {
        val raw = text.trim()
        if (!compact.matches(raw) && !groups.matches(raw)) return null
        val id = raw.replace(":", "").replace("-", "").uppercase(Locale.ROOT)
        return id.takeIf { it != "000000000000" && (it.take(2).toInt(16) and 1) == 0 }
    }

    fun valid(id: String) = normalize(id) == id
}

/** An automatically resolved board must be a different host on this Wi-Fi subnet. */
internal data class PicoSubnet(val local: Inet4Address, val prefix: Int) {
    private val mask = -1 shl (32 - prefix)
    private fun ip(address: Inet4Address) = ByteBuffer.wrap(address.address).int

    private fun host(address: Inet4Address): Boolean {
        val value = ip(address)
        val first = value ushr 24
        val suffix = value and mask.inv()
        return prefix in 1..30 && first in 1..223 && first != 127 && !address.isLinkLocalAddress &&
            suffix != 0 && suffix != mask.inv()
    }

    fun accepts(address: Inet4Address): Boolean =
        local != address && host(local) && host(address) && ((ip(local) xor ip(address)) and mask) == 0
}

/**
 * RFC 6762 §6.7 one-shot DNS-SD lookup of one known service. The project's
 * single-interface, IPv4-only lwIP responder returns the question, one SRV
 * and one additional A record directly to the ephemeral UDP port. Avoid a
 * browse of unrelated devices and stale results from a system name cache.
 * A matching name is an addressing aid, not authentication.
 */
internal class PicoLookup(private val id: String, private val transaction: Int, private val subnet: PicoSubnet) {
    init {
        require(PhonePico.valid(id) && transaction in 1..65535)
    }

    private val service = listOf("SCX2-" + id, "_scx2", "_udp", "local")
    private val host = listOf("scx2-" + id.lowercase(Locale.ROOT), "local")
    private var candidate: Inet4Address? = null
    private var conflict = false
    val result: Inet4Address? get() = candidate.takeUnless { conflict }

    fun query(): ByteArray {
        val output = ByteArrayOutputStream()
        DataOutputStream(output).use { out ->
            for (n in listOf(transaction, 0, 1, 0, 0, 0)) out.writeShort(n)
            for (label in service) { out.writeByte(label.length); out.writeBytes(label) }
            out.writeByte(0)
            out.writeShort(SRV)
            out.writeShort(IN)
        }
        return output.toByteArray()
    }

    fun receive(bytes: ByteArray, source: Inet4Address, port: Int) {
        if (conflict || port != MDNS_PORT || bytes.size < 2) return
        val packet = ByteBuffer.wrap(bytes)
        if (packet.word() != transaction) return
        // Any inconsistent answer for this lookup invalidates the entire window.
        if (!subnet.accepts(source) || (candidate != null && candidate != source) ||
            !runCatching { validate(packet, source) }.isSuccess) {
            conflict = true
        } else candidate = source
    }

    private fun validate(packet: ByteBuffer, source: Inet4Address) {
        require(packet.word() == 0x8400) // authoritative answer, no truncation or error
        require(packet.word() == 1 && packet.word() == 1 && packet.word() == 0 && packet.word() == 1)
        packet.name(service)
        require(packet.word() == SRV && packet.word() == IN)
        packet.name(service)
        require(packet.word() == SRV && packet.word() == IN && packet.int > 0)
        val length = packet.word()
        val start = packet.position()
        packet.int // priority and weight
        require(packet.word() == Scx2Codec.PORT)
        packet.name(host)
        require(packet.position() - start == length)
        packet.name(host)
        require(packet.word() == A && packet.word() == IN && packet.int > 0 && packet.word() == 4)
        require(packet.int == ByteBuffer.wrap(source.address).int && !packet.hasRemaining())
    }

    private fun ByteBuffer.word() = short.toInt() and 0xffff

    /** Compare fixed labels in place. No unbounded recursion or packet-sized allocations. */
    private fun ByteBuffer.name(expected: List<String>) {
        var resume = -1
        var labelIndex = 0
        var hops = 0
        while (true) {
            val start = position()
            val size = get().toInt() and 255
            if (size == 0) break
            if (size >= 192) {
                val offset = ((size and 63) shl 8) or (get().toInt() and 255)
                require(++hops <= 8 && offset in 12 until start)
                if (resume < 0) resume = position()
                position(offset)
            } else {
                val label = expected[labelIndex++]
                require(size == label.length)
                for (char in label) {
                    val value = get().toInt() and 255
                    require(value < 128 && char.equals(value.toChar(), ignoreCase = true))
                }
            }
        }
        require(labelIndex == expected.size)
        if (resume >= 0) position(resume)
    }

    companion object {
        const val MDNS_PORT = 5353
        private const val SRV = 33
        private const val A = 1
        private const val IN = 1
    }
}
