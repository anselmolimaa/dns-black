package com.dnsagent.app.vpn

/**
 * Parses and constructs IPv4/UDP packets read from and written to the Android TUN interface.
 * Only handles IPv4 UDP packets (used for virtual DNS interception on 10.254.254.254:53).
 */
object TunnelPacketCodec {

    private const val PROTO_UDP = 17

    data class UdpIpv4Packet(
        val srcIp: ByteArray,
        val dstIp: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        val payload: ByteArray
    )

    fun parseIpv4UdpPacket(buffer: ByteArray, length: Int): UdpIpv4Packet? {
        if (length < 28) return null
        val version = (buffer[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null

        val ihl = (buffer[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8) return null

        val protocol = buffer[9].toInt() and 0xFF
        if (protocol != PROTO_UDP) return null

        val totalLength = u16(buffer, 2)
        if (totalLength < ihl + 8 || totalLength > length) return null

        val srcIp = buffer.copyOfRange(12, 16)
        val dstIp = buffer.copyOfRange(16, 20)
        val srcPort = u16(buffer, ihl)
        val dstPort = u16(buffer, ihl + 2)
        val udpLength = u16(buffer, ihl + 4)
        val payloadLen = udpLength - 8
        if (payloadLen <= 0 || ihl + 8 + payloadLen > length) return null

        val payload = buffer.copyOfRange(ihl + 8, ihl + 8 + payloadLen)
        return UdpIpv4Packet(
            srcIp = srcIp,
            dstIp = dstIp,
            srcPort = srcPort,
            dstPort = dstPort,
            payload = payload
        )
    }

    /**
     * Builds a valid IPv4/UDP response packet with IPv4 header checksum and UDP checksum computed.
     */
    fun buildIpv4UdpResponse(
        request: UdpIpv4Packet,
        responsePayload: ByteArray
    ): ByteArray {
        val ipHeaderLen = 20
        val udpLen = 8 + responsePayload.size
        val totalLen = ipHeaderLen + udpLen
        val out = ByteArray(totalLen)

        // IPv4 header
        out[0] = 0x45.toByte() // Version 4, IHL 5 (20 bytes)
        out[1] = 0
        writeU16(out, 2, totalLen)
        out[4] = 0; out[5] = 0 // Identification
        out[6] = 0x40.toByte(); out[7] = 0 // Don't Fragment
        out[8] = 64.toByte() // TTL
        out[9] = PROTO_UDP.toByte()
        // Checksum bytes 10..11 filled below
        // Swap src and dst IPs
        System.arraycopy(request.dstIp, 0, out, 12, 4)
        System.arraycopy(request.srcIp, 0, out, 16, 4)

        val ipChecksum = ipv4HeaderChecksum(out, ipHeaderLen)
        writeU16(out, 10, ipChecksum)

        // UDP header (swap src and dst ports)
        writeU16(out, ipHeaderLen, request.dstPort)
        writeU16(out, ipHeaderLen + 2, request.srcPort)
        writeU16(out, ipHeaderLen + 4, udpLen)
        // Checksum filled below

        System.arraycopy(responsePayload, 0, out, ipHeaderLen + 8, responsePayload.size)

        val udpChecksum = udpIpv4Checksum(out, ipHeaderLen, udpLen)
        writeU16(out, ipHeaderLen + 6, if (udpChecksum == 0) 0xFFFF else udpChecksum)
        return out
    }

    private fun ipv4HeaderChecksum(packet: ByteArray, headerLen: Int): Int {
        var sum = 0
        var i = 0
        while (i < headerLen) {
            if (i != 10) {
                sum += u16(packet, i)
            }
            i += 2
        }
        return foldChecksum(sum)
    }

    private fun udpIpv4Checksum(packet: ByteArray, ipHeaderLen: Int, udpLen: Int): Int {
        var sum = 0
        // Pseudo-header: srcIp (4), dstIp (4), zero + proto (2), udpLen (2)
        sum += u16(packet, 12) + u16(packet, 14)
        sum += u16(packet, 16) + u16(packet, 18)
        sum += PROTO_UDP
        sum += udpLen

        var i = 0
        while (i < udpLen) {
            val idx = ipHeaderLen + i
            if (i == 6) {
                // Skip UDP checksum field
                i += 2
                continue
            }
            val word = if (i + 1 < udpLen) {
                u16(packet, idx)
            } else {
                (packet[idx].toInt() and 0xFF) shl 8
            }
            sum += word
            i += 2
        }
        return foldChecksum(sum)
    }

    private fun foldChecksum(initialSum: Int): Int {
        var sum = initialSum
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return sum.inv() and 0xFFFF
    }

    private fun u16(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)

    private fun writeU16(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 1] = (value and 0xFF).toByte()
    }
}
