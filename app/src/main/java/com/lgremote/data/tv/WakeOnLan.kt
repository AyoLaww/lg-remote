package com.lgremote.data.tv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.DatagramSocket

object WakeOnLan {
    suspend fun wake(mac: String) = withContext(Dispatchers.IO) {
        val parts = mac.split(Regex("[:-]"))
        if (parts.size != 6) return@withContext
        val bytes = try {
            ByteArray(6) { index -> parts[index].toInt(16).toByte() }
        } catch (_: Exception) {
            return@withContext
        }
        val packet = ByteArray(102)
        repeat(6) { packet[it] = 0xff.toByte() }
        for (i in 6 until packet.size step 6) {
            bytes.forEachIndexed { index, byte -> packet[i + index] = byte }
        }

        DatagramSocket().use { socket ->
            socket.broadcast = true
            val addresses = listOf(
                InetAddress.getByName("255.255.255.255"),
                InetAddress.getByName("255.255.255.255")
            )
            addresses.distinct().forEach { address ->
                val datagram = DatagramPacket(packet, packet.size,
                    InetSocketAddress(address, 9))
                repeat(3) { socket.send(datagram) }
            }
        }
    }
}
