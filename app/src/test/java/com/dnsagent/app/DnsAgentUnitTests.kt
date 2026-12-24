package com.dnsagent.app

import com.dnsagent.app.agent.DnsAgentEngine
import com.dnsagent.app.data.AgentGoal
import com.dnsagent.app.data.DnsCatalog
import com.dnsagent.app.data.DnsCategory
import com.dnsagent.app.data.DnsProbeResult
import com.dnsagent.app.data.DnsServer
import com.dnsagent.app.dns.DnsPacketCodec
import com.dnsagent.app.vpn.TunnelPacketCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsAgentUnitTests {

    @Test
    fun dnsQueryBuildAndExtractDomain() {
        val query = DnsPacketCodec.buildQuery("uol.com.br", transactionId = 0x1234)
        assertTrue(query.size > 12)
        assertEquals(0x12, query[0].toInt() and 0xFF)
        assertEquals(0x34, query[1].toInt() and 0xFF)
        assertEquals("uol.com.br", DnsPacketCodec.extractQueryDomain(query))
    }

    @Test
    fun dnsResponseParseWithPointerCompression() {
        val query = DnsPacketCodec.buildQuery("example.com", transactionId = 0x4242)
        // Build response with 1 A answer pointing to offset 12 (0xC0 0x0C) -> 93.184.216.34
        val answer = byteArrayOf(
            0xC0.toByte(), 0x0C, // Name pointer to QNAME
            0x00, 0x01,          // TYPE A
            0x00, 0x01,          // CLASS IN
            0x00, 0x00, 0x00, 0x3C, // TTL 60
            0x00, 0x04,          // RDLENGTH 4
            93, 184.toByte(), 216.toByte(), 34
        )
        val resp = query.copyOf(query.size + answer.size)
        resp[2] = 0x81.toByte() // QR=1, RD=1
        resp[3] = 0x80.toByte() // RA=1, NOERROR
        resp[6] = 0x00; resp[7] = 0x01 // ANCOUNT=1
        System.arraycopy(answer, 0, resp, query.size, answer.size)

        val parsed = DnsPacketCodec.parseResponse(resp)
        assertNotNull(parsed)
        assertEquals(0x4242, parsed!!.transactionId)
        assertTrue(parsed.isValidSuccess)
        assertEquals("example.com", parsed.queriedDomain)
        assertEquals(listOf("93.184.216.34"), parsed.ipv4Answers)
    }

    @Test
    fun servFailPreservesTransactionId() {
        val query = DnsPacketCodec.buildQuery("google.com", transactionId = 0xABCD)
        val servFail = DnsPacketCodec.buildServFailResponse(query)
        val parsed = DnsPacketCodec.parseResponse(servFail)
        assertNotNull(parsed)
        assertEquals(0xABCD, parsed!!.transactionId)
        assertTrue(parsed.isResponse)
        assertEquals(2, parsed.rcode)
        assertFalse(parsed.isValidSuccess)
    }

    @Test
    fun tunnelPacketCodecRoundTripAndChecksum() {
        val reqPayload = DnsPacketCodec.buildQuery("cloudflare.com", transactionId = 0x5555)
        val fakeReq = TunnelPacketCodec.UdpIpv4Packet(
            srcIp = byteArrayOf(10, 254.toByte(), 254.toByte(), 1),
            dstIp = byteArrayOf(10, 254.toByte(), 254.toByte(), 254.toByte()),
            srcPort = 51234,
            dstPort = 53,
            payload = reqPayload
        )
        val responseBytes = TunnelPacketCodec.buildIpv4UdpResponse(fakeReq, reqPayload)
        val parsed = TunnelPacketCodec.parseIpv4UdpPacket(responseBytes, responseBytes.size)
        assertNotNull(parsed)
        assertArrayEquals(fakeReq.dstIp, parsed!!.srcIp)
        assertArrayEquals(fakeReq.srcIp, parsed.dstIp)
        assertEquals(53, parsed.srcPort)
        assertEquals(51234, parsed.dstPort)
        assertArrayEquals(reqPayload, parsed.payload)
    }

    @Test
    fun agentScoringRespectsGoalsAndPenalizesHijack() {
        val fastUnfiltered = DnsProbeResult(
            server = DnsServer("fast", "Fast", "1.1.1.1", category = DnsCategory.GENERAL, noLogs = true),
            minLatencyMs = 8.0, medianLatencyMs = 10.0, avgLatencyMs = 10.0,
            jitterMs = 1.0, successRate = 1.0, samplesMs = listOf(10.0),
            testedQueries = 5, failedQueries = 0, usedProtocol = "UDP/53"
        )
        val adblockServer = DnsProbeResult(
            server = DnsServer(
                "ad", "AdBlock", "94.140.14.14", category = DnsCategory.ADBLOCK,
                noLogs = true, blocksAds = true, blocksMalware = true
            ),
            minLatencyMs = 18.0, medianLatencyMs = 22.0, avgLatencyMs = 22.0,
            jitterMs = 2.0, successRate = 1.0, samplesMs = listOf(22.0),
            testedQueries = 5, failedQueries = 0, usedProtocol = "UDP/53"
        )
        val hijacked = fastUnfiltered.copy(hijackSuspected = true)

        assertTrue(
            DnsAgentEngine.calculateScore(fastUnfiltered, AgentGoal.SPEED) >
                DnsAgentEngine.calculateScore(adblockServer, AgentGoal.SPEED)
        )
        assertTrue(
            DnsAgentEngine.calculateScore(adblockServer, AgentGoal.ADBLOCK) >
                DnsAgentEngine.calculateScore(fastUnfiltered, AgentGoal.ADBLOCK)
        )
        assertTrue(
            DnsAgentEngine.calculateScore(hijacked, AgentGoal.SPEED) <
                DnsAgentEngine.calculateScore(fastUnfiltered, AgentGoal.SPEED) * 0.5
        )
    }

    @Test
    fun ipv4Validation() {
        assertTrue(DnsCatalog.isValidIpv4("1.1.1.1"))
        assertTrue(DnsCatalog.isValidIpv4("94.140.14.14"))
        assertFalse(DnsCatalog.isValidIpv4("999.1.1.1"))
        assertFalse(DnsCatalog.isValidIpv4("01.1.1.1"))
        assertFalse(DnsCatalog.isValidIpv4("not-an-ip"))
    }
}
