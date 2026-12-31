package com.lgremote.data.tv

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.util.Locale

data class DiscoveredTv(val name: String, val ip: String, val uuid: String? = null)

class SsdpDiscovery(private val context: Context) {
    fun discover(durationMs: Long = 4000): Flow<DiscoveredTv> = flow {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val lock = wifi.createMulticastLock("lg_remote_ssdp")
        lock.setReferenceCounted(true)
        lock.acquire()
        val socket = MulticastSocket()
        socket.soTimeout = 800
        socket.reuseAddress = true
        socket.joinGroup(InetAddress.getByName("239.255.255.250"))

        try {
            val searchTargets = listOf(
                "urn:schemas-upnp-org:device:MediaRenderer:1",
                "ssdp:all"
            )
            val end = System.currentTimeMillis() + durationMs
            val seen = mutableSetOf<String>()
            var attempt = 0
            while (currentCoroutineContext().isActive && System.currentTimeMillis() < end) {
                val target = searchTargets[attempt % searchTargets.size]
                val request = (
                    "M-SEARCH * HTTP/1.1\r\n" +
                    "HOST: 239.255.255.250:1900\r\n" +
                    "MAN: \"ssdp:discover\"\r\n" +
                    "MX: 2\r\n" +
                    "ST: $target\r\n\r\n"
                ).toByteArray(Charsets.UTF_8)
                socket.send(DatagramPacket(request, request.size,
                    InetSocketAddress(InetAddress.getByName("239.255.255.250"), 1900)))
                attempt++

                val buffer = ByteArray(4096)
                repeat(3) {
                    try {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val headers = text.lines().associate {
                            val parts = it.split(":", limit = 2)
                            if (parts.size == 2) parts[0].trim().lowercase(Locale.US) to
                                parts[1].trim() else "" to ""
                        }
                        val server = headers["server"].orEmpty()
                        val usn = headers["usn"].orEmpty()
                        val ip = packet.address.hostAddress ?: return@repeat
                        val location = headers["location"].orEmpty()
                        if ((server + usn + location).lowercase(Locale.US).contains("lg") ||
                            (server + usn).lowercase(Locale.US).contains("webos")) {
                            val uuid = usn.substringAfter("uuid:", "")
                                .substringBefore("::")
                                .takeIf { it.isNotBlank() }
                            if (seen.add(ip)) emit(DiscoveredTv(
                                headers["friendlyname"]?.takeIf { it.isNotBlank() } ?: "LG webOS TV",
                                ip,
                                uuid
                            ))
                        }
                    } catch (_: java.net.SocketTimeoutException) {}
                }
                Thread.sleep(900)
            }
        } finally {
            socket.close()
            if (lock.isHeld) lock.release()
        }
    }.flowOn(Dispatchers.IO)
}
