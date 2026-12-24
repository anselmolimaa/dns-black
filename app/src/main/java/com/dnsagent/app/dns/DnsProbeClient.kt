package com.dnsagent.app.dns

import com.dnsagent.app.data.DnsProtocolMode
import com.dnsagent.app.data.DnsServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import kotlin.math.abs

/**
 * Executes real DNS queries over UDP/53 or DNS-over-HTTPS (RFC 8484) to measure true
 * resolver latency, jitter, packet loss, and response validity.
 */
object DnsProbeClient {

    data class SingleProbe(
        val success: Boolean,
        val latencyMs: Double,
        val rcode: Int = -1,
        val hasAnswer: Boolean = false,
        val answeredIp: String? = null,
        val error: String? = null
    )

    suspend fun probeOnce(
        server: DnsServer,
        domain: String,
        protocolMode: DnsProtocolMode,
        timeoutMs: Int = 1800,
        socketProtector: ((DatagramSocket) -> Unit)? = null
    ): SingleProbe = withContext(Dispatchers.IO) {
        if (protocolMode == DnsProtocolMode.DOH && !server.dohUrl.isNullOrBlank()) {
            probeDoh(server.dohUrl, domain, timeoutMs)
        } else {
            probeUdp(server.primaryIp, domain, timeoutMs, socketProtector)
        }
    }

    fun probeUdp(
        serverIp: String,
        domain: String,
        timeoutMs: Int = 1800,
        socketProtector: ((DatagramSocket) -> Unit)? = null
    ): SingleProbe {
        val query = DnsPacketCodec.buildQuery(domain)
        val expectedTxId = ((query[0].toInt() and 0xFF) shl 8) or (query[1].toInt() and 0xFF)
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            socket.soTimeout = timeoutMs
            socketProtector?.invoke(socket)
            val address = InetAddress.getByName(serverIp)
            val requestPacket = DatagramPacket(query, query.size, address, 53)
            val responseBuffer = ByteArray(1500)
            val responsePacket = DatagramPacket(responseBuffer, responseBuffer.size)

            val startNs = System.nanoTime()
            socket.send(requestPacket)
            socket.receive(responsePacket)
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0

            val parsed = DnsPacketCodec.parseResponse(responsePacket.data, responsePacket.length)
            if (parsed == null || parsed.transactionId != expectedTxId) {
                SingleProbe(false, elapsedMs, error = "Resposta DNS inválida")
            } else {
                SingleProbe(
                    success = parsed.isValidSuccess,
                    latencyMs = elapsedMs,
                    rcode = parsed.rcode,
                    hasAnswer = parsed.answerCount > 0,
                    answeredIp = parsed.ipv4Answers.firstOrNull(),
                    error = if (parsed.isValidSuccess) null else "RCODE ${parsed.rcode}"
                )
            }
        } catch (e: Throwable) {
            SingleProbe(false, timeoutMs.toDouble(), error = e.javaClass.simpleName)
        } finally {
            try {
                socket?.close()
            } catch (_: Throwable) {
            }
        }
    }

    fun probeDoh(
        dohUrl: String,
        domain: String,
        timeoutMs: Int = 2500
    ): SingleProbe {
        val query = DnsPacketCodec.buildQuery(domain)
        val expectedTxId = ((query[0].toInt() and 0xFF) shl 8) or (query[1].toInt() and 0xFF)
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(dohUrl)
            val startNs = System.nanoTime()
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                doOutput = true
                useCaches = false
                setRequestProperty("Content-Type", "application/dns-message")
                setRequestProperty("Accept", "application/dns-message")
            }
            conn.outputStream.use { it.write(query) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
                return SingleProbe(false, elapsedMs, error = "HTTP $code")
            }
            val bytes = conn.inputStream.use { input ->
                val buffer = ByteArrayOutputStream()
                val tmp = ByteArray(1024)
                while (true) {
                    val read = input.read(tmp)
                    if (read <= 0) break
                    buffer.write(tmp, 0, read)
                }
                buffer.toByteArray()
            }
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
            val parsed = DnsPacketCodec.parseResponse(bytes, bytes.size)
            if (parsed == null || parsed.transactionId != expectedTxId) {
                SingleProbe(false, elapsedMs, error = "Resposta DoH inválida")
            } else {
                SingleProbe(
                    success = parsed.isValidSuccess,
                    latencyMs = elapsedMs,
                    rcode = parsed.rcode,
                    hasAnswer = parsed.answerCount > 0,
                    answeredIp = parsed.ipv4Answers.firstOrNull(),
                    error = if (parsed.isValidSuccess) null else "RCODE ${parsed.rcode}"
                )
            }
        } catch (e: Throwable) {
            SingleProbe(false, timeoutMs.toDouble(), error = e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Forwards an arbitrary raw DNS wire-format query packet to [serverIp] via UDP/53.
     */
    fun forwardRawUdp(
        serverIp: String,
        rawQuery: ByteArray,
        queryLength: Int = rawQuery.size,
        timeoutMs: Int = 2000,
        socketProtector: ((DatagramSocket) -> Unit)? = null
    ): ByteArray? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            socket.soTimeout = timeoutMs
            socketProtector?.invoke(socket)
            val address = InetAddress.getByName(serverIp)
            val request = DatagramPacket(rawQuery, queryLength, address, 53)
            val buffer = ByteArray(1500)
            val response = DatagramPacket(buffer, buffer.size)
            socket.send(request)
            socket.receive(response)
            response.data.copyOf(response.length)
        } catch (_: Throwable) {
            null
        } finally {
            try {
                socket?.close()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Forwards an arbitrary raw DNS wire-format query packet over DoH (POST application/dns-message).
     */
    fun forwardRawDoh(
        dohUrl: String,
        rawQuery: ByteArray,
        queryLength: Int = rawQuery.size,
        timeoutMs: Int = 3000
    ): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(dohUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                doOutput = true
                useCaches = false
                setRequestProperty("Content-Type", "application/dns-message")
                setRequestProperty("Accept", "application/dns-message")
            }
            conn.outputStream.use { it.write(rawQuery, 0, queryLength) }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val tmp = ByteArray(1024)
                while (true) {
                    val read = input.read(tmp)
                    if (read <= 0) break
                    out.write(tmp, 0, read)
                }
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun median(values: List<Double>): Double {
        if (values.isEmpty()) return Double.MAX_VALUE
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) / 2.0 else sorted[mid]
    }

    fun jitter(values: List<Double>): Double {
        if (values.size < 2) return 0.0
        var sumDiff = 0.0
        for (i in 1 until values.size) {
            sumDiff += abs(values[i] - values[i - 1])
        }
        return sumDiff / (values.size - 1)
    }
}
