package com.dnsagent.app.dns

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlin.random.Random

/**
 * Lightweight RFC 1035 DNS wire-format encoder/decoder used by both the agent prober
 * and the local VPN DNS proxy.
 */
object DnsPacketCodec {

    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    const val CLASS_IN = 1

    const val RCODE_NOERROR = 0
    const val RCODE_NXDOMAIN = 3

    data class DnsResponseInfo(
        val transactionId: Int,
        val isResponse: Boolean,
        val rcode: Int,
        val answerCount: Int,
        val questionCount: Int,
        val queriedDomain: String?,
        val ipv4Answers: List<String>
    ) {
        val isValidSuccess: Boolean get() = isResponse && rcode == RCODE_NOERROR
    }

    /**
     * Builds a standard recursive DNS query packet for [domain] and [qtype] (defaults to A).
     */
    fun buildQuery(
        domain: String,
        qtype: Int = TYPE_A,
        transactionId: Int = Random.nextInt(1, 0xFFFF)
    ): ByteArray {
        val cleanDomain = domain.trim().trimEnd('.')
        val baos = ByteArrayOutputStream(64)
        val out = DataOutputStream(baos)

        // Header (12 bytes)
        out.writeShort(transactionId and 0xFFFF)
        out.writeShort(0x0100) // Standard query, RD (Recursion Desired) = 1
        out.writeShort(1)      // QDCOUNT = 1
        out.writeShort(0)      // ANCOUNT = 0
        out.writeShort(0)      // NSCOUNT = 0
        out.writeShort(0)      // ARCOUNT = 0

        // QNAME
        for (label in cleanDomain.split('.')) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            require(bytes.size in 1..63) { "Invalid DNS label: $label" }
            out.writeByte(bytes.size)
            out.write(bytes)
        }
        out.writeByte(0) // Root terminator

        // QTYPE & QCLASS
        out.writeShort(qtype)
        out.writeShort(CLASS_IN)
        out.flush()
        return baos.toByteArray()
    }

    /**
     * Parses basic header fields, first question domain, and any IPv4 A records in answers.
     */
    fun parseResponse(packet: ByteArray, length: Int = packet.size): DnsResponseInfo? {
        if (length < 12) return null

        fun u16(offset: Int): Int =
            ((packet[offset].toInt() and 0xFF) shl 8) or (packet[offset + 1].toInt() and 0xFF)

        val txId = u16(0)
        val flags = u16(2)
        val isResponse = (flags and 0x8000) != 0
        val rcode = flags and 0x000F
        val qdCount = u16(4)
        val anCount = u16(6)

        var offset = 12
        var firstDomain: String? = null

        for (i in 0 until qdCount) {
            val decoded = readName(packet, length, offset) ?: return null
            if (i == 0) firstDomain = decoded.first
            offset = decoded.second + 4 // Skip QTYPE & QCLASS
            if (offset > length) return null
        }

        val ipv4Answers = mutableListOf<String>()
        for (i in 0 until anCount) {
            val nameResult = readName(packet, length, offset) ?: break
            offset = nameResult.second
            if (offset + 10 > length) break
            val type = u16(offset)
            val rdLength = u16(offset + 8)
            offset += 10
            if (offset + rdLength > length) break
            if (type == TYPE_A && rdLength == 4) {
                val ip = "${packet[offset].toInt() and 0xFF}." +
                    "${packet[offset + 1].toInt() and 0xFF}." +
                    "${packet[offset + 2].toInt() and 0xFF}." +
                    "${packet[offset + 3].toInt() and 0xFF}"
                ipv4Answers.add(ip)
            }
            offset += rdLength
        }

        return DnsResponseInfo(
            transactionId = txId,
            isResponse = isResponse,
            rcode = rcode,
            answerCount = anCount,
            questionCount = qdCount,
            queriedDomain = firstDomain,
            ipv4Answers = ipv4Answers
        )
    }

    /**
     * Reads a DNS query domain from a request payload (used for stats/logging in VPN).
     */
    fun extractQueryDomain(packet: ByteArray, length: Int = packet.size): String? {
        if (length < 13) return null
        return readName(packet, length, 12)?.first
    }

    /**
     * Builds a minimal SERVFAIL response preserving the original transaction ID and question.
     */
    fun buildServFailResponse(query: ByteArray, length: Int = query.size): ByteArray {
        if (length < 12) return ByteArray(0)
        val resp = query.copyOf(length)
        resp[2] = (0x81).toByte() // QR=1, RD=1
        resp[3] = (0x82).toByte() // RA=1, RCODE=2 (SERVFAIL)
        resp[6] = 0; resp[7] = 0  // ANCOUNT = 0
        resp[8] = 0; resp[9] = 0  // NSCOUNT = 0
        resp[10] = 0; resp[11] = 0 // ARCOUNT = 0
        return resp
    }

    /**
     * Reads a DNS label sequence with RFC 1035 pointer compression support.
     * Returns (domainName, nextOffsetAfterNameInOriginalStream).
     */
    private fun readName(packet: ByteArray, length: Int, startOffset: Int): Pair<String, Int>? {
        val labels = mutableListOf<String>()
        var offset = startOffset
        var nextOffset = -1
        var jumped = false
        var guard = 0

        while (offset < length && guard++ < 64) {
            val len = packet[offset].toInt() and 0xFF
            if (len == 0) {
                if (!jumped) nextOffset = offset + 1
                break
            }
            if ((len and 0xC0) == 0xC0) {
                if (offset + 1 >= length) return null
                val pointer = ((len and 0x3F) shl 8) or (packet[offset + 1].toInt() and 0xFF)
                if (!jumped) nextOffset = offset + 2
                offset = pointer
                jumped = true
                continue
            }
            offset += 1
            if (offset + len > length) return null
            labels.add(String(packet, offset, len, Charsets.US_ASCII))
            offset += len
        }
        if (nextOffset == -1) return null
        return labels.joinToString(".") to nextOffset
    }
}
