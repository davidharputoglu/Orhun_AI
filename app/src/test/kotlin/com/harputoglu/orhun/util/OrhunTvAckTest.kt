package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

class OrhunTvAckTest {

    @Test
    fun ackOkIsVerifiedWithRequestNonce() {
        val token = SyncProtocol.generateToken()
        val request = SyncProtocol.encodeAuthenticated(token, "SHOW_ANNOUNCEMENT", "Salut")
        assertEquals(request.nonce, SyncProtocol.authNonceOf(request.raw))
        val response = SyncProtocol.encodeResponse(
            token,
            SyncProtocol.CMD_ACK,
            OrhunTvAck.STATUS_OK,
            request.nonce
        )
        val verified = SyncProtocol.verifyFrame(
            response,
            token,
            role = "response",
            expectedCommand = SyncProtocol.CMD_ACK,
            requestNonce = request.nonce
        )
        assertNotNull(verified)
        assertEquals(OrhunTvAck.STATUS_OK, verified!!.message.data)
        assertNull(
            SyncProtocol.verifyFrame(
                response,
                token,
                role = "response",
                expectedCommand = SyncProtocol.CMD_ACK,
                requestNonce = "autre-nonce"
            )
        )
    }

    @Test
    fun deniedTokenIsRecognizedEvenWhenSignedByTvToken() {
        val phoneToken = SyncProtocol.generateToken()
        val tvToken = SyncProtocol.generateToken()
        val request = SyncProtocol.encodeAuthenticated(
            phoneToken,
            SyncProtocol.CMD_TV_COMMAND,
            "OPEN_TAB|notes"
        )
        val nonce = SyncProtocol.authNonceOf(request.raw)!!
        val denial = SyncProtocol.encodeResponse(
            tvToken,
            SyncProtocol.CMD_ACK,
            OrhunTvAck.STATUS_DENIED_TOKEN,
            nonce
        )
        assertNull(
            SyncProtocol.verifyFrame(
                denial,
                phoneToken,
                role = "response",
                expectedCommand = SyncProtocol.CMD_ACK,
                requestNonce = request.nonce
            )
        )
        val peek = SyncProtocol.peekFrame(denial)
        assertNotNull(peek)
        assertEquals(SyncProtocol.CMD_ACK, peek!!.command)
        assertEquals(OrhunTvAck.STATUS_DENIED_TOKEN, peek.data)
        val result = OrhunTvAck.statusResult(peek.data)
        assertFalse(result.ok)
        assertEquals(OrhunTvAck.TOKEN_DENIED_MESSAGE, result.message)
    }

    @Test
    fun statusResultsAreClear() {
        assertTrue(OrhunTvAck.statusResult(OrhunTvAck.STATUS_OK).ok)
        val incognito = OrhunTvAck.statusResult(OrhunTvAck.STATUS_DENIED_INCOGNITO)
        assertFalse(incognito.ok)
        assertTrue(incognito.message.contains("incognito"))
        val unknown = OrhunTvAck.statusResult("DENIED|AUTRE")
        assertFalse(unknown.ok)
        assertTrue(unknown.message.contains("refusé"))
    }

    @Test
    fun loopbackTvAckConfirmsReception() {
        val token = SyncProtocol.generateToken()
        val request = SyncProtocol.encodeAuthenticated(token, "SHOW_ANNOUNCEMENT", "Bonjour TV")
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            val serverThread = thread {
                server.accept().use { client ->
                    val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
                    val line = SyncProtocol.readLine(reader)
                    val verified = SyncProtocol.verifyFrame(line ?: "", token)
                    if (verified != null && verified.message.command == "SHOW_ANNOUNCEMENT") {
                        val writer = BufferedWriter(
                            OutputStreamWriter(client.getOutputStream(), Charsets.UTF_8)
                        )
                        writer.write(
                            SyncProtocol.encodeResponse(
                                token,
                                SyncProtocol.CMD_ACK,
                                OrhunTvAck.STATUS_OK,
                                verified.nonce.orEmpty()
                            )
                        )
                        writer.newLine()
                        writer.flush()
                    }
                }
            }
            Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", server.localPort), 2_000)
                val ack = OrhunTvAck.sendAndReceive(socket, request.raw, request.nonce, token, 2_000)
                assertTrue(ack.ok)
                assertEquals("", ack.message)
            }
            serverThread.join(2_000)
        }
    }

    @Test
    fun closedTvConnectionIsReportedAsNoResponse() {
        val token = SyncProtocol.generateToken()
        val request = SyncProtocol.encodeAuthenticated(token, "TV_COMMAND", "VOLUME_UP")
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            val serverThread = thread {
                server.accept().use { client ->
                    val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
                    SyncProtocol.readLine(reader)
                }
            }
            Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", server.localPort), 2_000)
                val ack = OrhunTvAck.sendAndReceive(socket, request.raw, request.nonce, token, 2_000)
                assertFalse(ack.ok)
                assertEquals(OrhunTvAck.NO_RESPONSE_MESSAGE, ack.message)
            }
            serverThread.join(2_000)
        }
    }
}
