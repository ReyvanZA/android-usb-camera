package com.greenlight.usbcam

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI

class StreamServerTest {
    private val server = StreamServer(InetAddress.getLoopbackAddress(), 0)
    private val port get() = URI(server.url).port

    @Before fun start() = server.start()
    @After fun stop() = server.stop()

    private fun open(request: String) = Socket(InetAddress.getLoopbackAddress(), port).apply {
        soTimeout = 5000
        getOutputStream().write("$request\r\nHost: x\r\n\r\n".toByteArray())
    }

    private fun answer(request: String) = open(request).use { it.getInputStream().readBytes().toString(Charsets.ISO_8859_1) }

    private fun until(what: () -> Boolean) {
        val end = System.nanoTime() + 3_000_000_000
        while (!what() && System.nanoTime() < end) Thread.sleep(10)
        assertTrue(what())
    }

    @Test fun pageNeedsTheKey() {
        val page = answer("GET /${server.key}/ HTTP/1.1")
        assertTrue(page, page.startsWith("HTTP/1.1 200 OK") && page.contains("/${server.key}/stream"))
        for (path in listOf("/", "/stream", "/photo.jpg", "/wrong/", "/${server.key.drop(1)}/", "/${server.key}/../x"))
            assertTrue(path, answer("GET $path HTTP/1.1").startsWith("HTTP/1.1 404"))
        assertTrue(answer("POST /${server.key}/ HTTP/1.1").startsWith("HTTP/1.1 404"))
        assertFalse(answer("GET / HTTP/1.1").contains(server.key))
    }

    @Test fun viewerGetsEachNewFrameAndIsCounted() {
        open("GET /${server.key}/stream HTTP/1.1").use { viewer ->
            until { server.viewers == 1 }
            assertTrue(server.wantsFrames)
            val input = viewer.getInputStream().buffered()
            fun line(): String = buildString { while (true) { val c = input.read(); if (c < 0 || c == 10) break; if (c != 13) append(c.toChar()) } }
            while (line().isNotEmpty()) Unit
            for (frame in listOf(byteArrayOf(1, 2, 3), ByteArray(70_000) { it.toByte() })) {
                server.publish(frame)
                val head = generateSequence { line() }.dropWhile { it.isEmpty() }.takeWhile { it.isNotEmpty() }.toList()
                assertEquals("--usbcamframe", head[0])
                assertEquals("Content-Length: ${frame.size}", head[2])
                assertArrayEquals(frame, input.readNBytes(frame.size))
            }
        }
        until { server.publish(ByteArray(50_000)); server.viewers == 0 }
    }

    @Test fun photoWaitsForAFreshFrame() {
        server.publish("old".toByteArray())
        open("GET /${server.key}/photo.jpg HTTP/1.1").use { viewer ->
            until { server.wantsFrames }
            Thread.sleep(100)
            server.publish("new".toByteArray())
            assertTrue(viewer.getInputStream().readBytes().toString(Charsets.ISO_8859_1).endsWith("\r\n\r\nnew"))
        }
    }

    @Test fun stoppingDisconnectsViewersAndClosesThePort() {
        val viewer = open("GET /${server.key}/stream HTTP/1.1")
        until { server.viewers == 1 }
        val used = port
        server.stop()
        viewer.use { runCatching { it.getInputStream().readBytes() } }
        until { server.viewers == 0 }
        ServerSocket(used, 1, InetAddress.getLoopbackAddress()).close()
    }

    @Test fun slowRequestsAreCutOff() {
        val request = "GET /x HTTP/1.1\r\n\r\n".byteInputStream()
        assertNull(StreamServer.requestedPath(request, giveUpAt = System.nanoTime() - 1))
    }

    @Test fun noticesWhenItsAddressIsGone() {
        assertTrue(server.addressStillOurs())
        assertFalse(StreamServer(InetAddress.getByName("192.0.2.1"), 0).addressStillOurs())
    }

    @Test fun keysAreLongAndDifferent() {
        val keys = (1..50).map { StreamServer(InetAddress.getLoopbackAddress(), 0).key }
        assertEquals(50, keys.toSet().size)
        assertTrue(keys.all { it.length == 10 })
    }

    @Test fun mobileDataAndVpnAreNeverUsed() {
        val refused = StreamServer.rank("rmnet_data0")
        for (name in listOf("tun0", "ccmni0", "dummy0")) assertEquals(refused, StreamServer.rank(name))
        for (name in listOf("wlan0", "swlan0", "ap0", "eth0", "rndis0")) assertTrue(name, StreamServer.rank(name) < refused)
    }

    @Test fun oversizedAndBrokenRequestsAreRefused() {
        assertNull(StreamServer.requestedPath("GET ${"a".repeat(20_000)} HTTP/1.1\r\n\r\n".byteInputStream()))
        assertNull(StreamServer.requestedPath("nonsense\r\n\r\n".byteInputStream()))
        assertNull(StreamServer.requestedPath("".byteInputStream()))
        assertEquals("/x", StreamServer.requestedPath("GET /x HTTP/1.1\r\n\r\n".byteInputStream()))
    }
}
