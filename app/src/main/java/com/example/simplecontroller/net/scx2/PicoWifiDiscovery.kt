package com.example.simplecontroller.net.scx2

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.ThreadLocalRandom

internal fun interface PicoFinder {
    suspend fun find(id: String): PicoWifiDiscovery.Match?
}

/** Called off the UI thread. Route checks guard Wi-Fi changes during discovery and setup. */
internal class PicoWifiDiscovery(private val manager: ConnectivityManager) : PicoFinder {
    private data class Link(val network: Network, val subnet: PicoSubnet)

    private fun current(): Link? {
        val network = manager.activeNetwork ?: return null
        val capabilities = manager.getNetworkCapabilities(network) ?: return null
        if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return null
        val ipv4 = manager.getLinkProperties(network)?.linkAddresses
            ?.singleOrNull { it.address is Inet4Address } ?: return null
        return Link(network, PicoSubnet(ipv4.address as Inet4Address, ipv4.prefixLength))
    }

    class Match(val host: String, val bind: (DatagramSocket) -> Unit)

    override suspend fun find(id: String): Match? {
        val link = current() ?: return null
        val lookup = PicoLookup(id, ThreadLocalRandom.current().nextInt(1, 65536), link.subnet)
        val query = lookup.query()
        val multicast = InetAddress.getByAddress(byteArrayOf(224.toByte(), 0, 0, 251.toByte()))
        val request = DatagramPacket(query, query.size, multicast, PicoLookup.MDNS_PORT)
        DatagramSocket(0, link.subnet.local).use { socket ->
            link.network.bindSocket(socket)
            socket.soTimeout = 100
            val start = SystemClock.elapsedRealtime()
            var resendAt = start
            val buffer = ByteArray(1500)
            while (true) {
                currentCoroutineContext().ensureActive()
                val now = SystemClock.elapsedRealtime()
                if (now - start >= 2000) break
                if (now >= resendAt && lookup.result == null) {
                    if (current() != link) return null
                    socket.send(request)
                    resendAt = now + 950
                }
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) { continue }
                val sender = packet.address as? Inet4Address ?: continue
                lookup.receive(buffer.copyOf(packet.length), sender, packet.port)
            }
        }
        val address = lookup.result?.hostAddress ?: return null
        if (current() != link) return null
        return Match(address) { socket ->
            check(current() == link)
            link.network.bindSocket(socket)
        }
    }
}
