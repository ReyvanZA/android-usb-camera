package com.greenlight.usbcam

import android.util.Log
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

class StreamServer(private val address: InetAddress, private val port: Int = PORT) {
    private class Frame(val number: Long, val jpeg: ByteArray)

    private val lock = Object()
    private var frame: Frame? = null
    @Volatile private var closed = false
    private var socket: ServerSocket? = null
    private val clients = ConcurrentHashMap<Socket, Boolean>()

    val key = newKey()
    val url get() = "http://${address.hostAddress}:${socket?.localPort ?: port}/$key/"
    val viewers get() = clients.values.count { it }
    val wantsFrames get() = clients.isNotEmpty()

    fun start() {
        val listening = try { ServerSocket(port, BACKLOG, address) } catch (e: java.net.BindException) { ServerSocket(0, BACKLOG, address) }
        socket = listening
        Thread({
            while (!closed) {
                val client = try { listening.accept() } catch (e: java.io.IOException) {
                    if (closed || listening.isClosed) break
                    Log.w(TAG, "a stream viewer could not connect", e)
                    Thread.sleep(ACCEPT_RETRY_MS)
                    continue
                }
                if (closed || clients.size >= MAX_CLIENTS) { quietly { client.close() }; continue }
                clients[client] = false
                Thread({ serve(client) }, "stream-client").apply { isDaemon = true }.start()
            }
        }, "stream-server").apply { isDaemon = true }.start()
    }

    fun addressStillOurs() = try { NetworkInterface.getByInetAddress(address) != null } catch (e: java.net.SocketException) { false }

    fun publish(jpeg: ByteArray) = synchronized(lock) {
        frame = Frame((frame?.number ?: 0) + 1, jpeg)
        lock.notifyAll()
    }

    fun stop() {
        closed = true
        quietly { socket?.close() }
        clients.keys.forEach { quietly { it.close() } }
        synchronized(lock) { lock.notifyAll() }
    }

    private fun serve(client: Socket) {
        try {
            client.soTimeout = READ_TIMEOUT_MS
            client.tcpNoDelay = true
            val path = requestedPath(BufferedInputStream(client.getInputStream()))
            val out = client.getOutputStream()
            when (route(path)) {
                Route.PAGE -> reply(out, "200 OK", "text/html; charset=utf-8", page(key).toByteArray())
                Route.PHOTO -> next(newest())?.let { reply(out, "200 OK", "image/jpeg", it.jpeg) }
                Route.STREAM -> { clients.replace(client, true); stream(out) }
                Route.UNKNOWN -> reply(out, "404 Not Found", "text/plain", "Not found".toByteArray())
            }
        } catch (e: java.io.IOException) {
            Log.i(TAG, "stream viewer left")
        } catch (t: Throwable) {
            Log.w(TAG, "stream viewer failed", t)
        } finally {
            clients.remove(client)
            quietly { client.close() }
        }
    }

    private fun stream(out: OutputStream) {
        out.write(head("200 OK", "multipart/x-mixed-replace; boundary=$BOUNDARY"))
        var shown = 0L
        while (!closed) {
            val f = next(shown) ?: return
            shown = f.number
            out.write("--$BOUNDARY\r\nContent-Type: image/jpeg\r\nContent-Length: ${f.jpeg.size}\r\n\r\n".toByteArray())
            out.write(f.jpeg)
            out.write("\r\n".toByteArray())
            out.flush()
        }
    }

    private fun newest() = synchronized(lock) { frame?.number ?: 0 }

    private fun next(after: Long): Frame? = synchronized(lock) {
        val giveUpAt = System.nanoTime() + NO_FRAME_MS * 1_000_000
        while (!closed && (frame?.number ?: 0) <= after) {
            if (System.nanoTime() >= giveUpAt) return null
            lock.wait(1000)
        }
        frame.takeUnless { closed }
    }

    private enum class Route { PAGE, STREAM, PHOTO, UNKNOWN }

    private fun route(path: String?): Route {
        val parts = path.orEmpty().substringBefore('?').removePrefix("/").split('/')
        if (!MessageDigest.isEqual(parts[0].toByteArray(), key.toByteArray())) return Route.UNKNOWN
        return when (parts.drop(1).joinToString("/")) {
            "" -> Route.PAGE
            "stream" -> Route.STREAM
            "photo.jpg" -> Route.PHOTO
            else -> Route.UNKNOWN
        }
    }

    companion object {
        const val PORT = 8080
        private const val BACKLOG = 8
        const val MAX_CLIENTS = 8
        private const val READ_TIMEOUT_MS = 5000
        private const val ACCEPT_RETRY_MS = 200L
        private const val NO_FRAME_MS = 30_000L
        private const val MAX_REQUEST = 8192
        private const val BOUNDARY = "usbcamframe"
        private const val KEY_LETTERS = "abcdefghjkmnpqrstuvwxyz23456789"
        private fun page(key: String) = "<!doctype html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width\"><title>USB Cam</title><style>html,body{margin:0;height:100%;background:#000}" +
            "img{width:100%;height:100%;object-fit:contain}</style></head><body><img src=\"/$key/stream\" alt=\"\"></body></html>"

        private fun newKey(): String = SecureRandom().let { r -> (1..10).map { KEY_LETTERS[r.nextInt(KEY_LETTERS.length)] }.joinToString("") }

        private inline fun quietly(block: () -> Unit) { try { block() } catch (_: java.io.IOException) {} }

        private fun head(status: String, type: String) =
            ("HTTP/1.1 $status\r\nContent-Type: $type\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n" +
                "X-Content-Type-Options: nosniff\r\nConnection: close\r\n").let { if (type.startsWith("multipart")) "$it\r\n" else it }.toByteArray()

        private fun reply(out: OutputStream, status: String, type: String, body: ByteArray) {
            out.write(head(status, type))
            out.write("Content-Length: ${body.size}\r\n\r\n".toByteArray())
            out.write(body)
            out.flush()
        }

        fun requestedPath(input: InputStream, giveUpAt: Long = System.nanoTime() + READ_TIMEOUT_MS * 1_000_000L): String? {
            val text = StringBuilder()
            while (text.length < MAX_REQUEST && !text.endsWith("\r\n\r\n")) {
                val c = input.read()
                if (c < 0) break
                if (System.nanoTime() - giveUpAt > 0) return null
                text.append(c.toChar())
            }
            val words = text.lineSequence().firstOrNull().orEmpty().split(' ')
            return if (words.size == 3 && words[0] == "GET") words[1] else null
        }

        fun localAddress(): InetAddress? = try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
                .sortedBy { rank(it.name) }
                .filter { rank(it.name) < NOT_LOCAL }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        } catch (t: Throwable) {
            Log.w(TAG, "couldn't read the network addresses", t); null
        }

        private const val NOT_LOCAL = 9

        fun rank(name: String) = when {
            name.startsWith("wlan") -> 0
            name.startsWith("swlan") || name.startsWith("ap") || name.startsWith("softap") -> 1
            name.startsWith("eth") -> 2
            name.startsWith("rndis") || name.startsWith("usb") || name.startsWith("bt-pan") -> 3
            else -> NOT_LOCAL
        }
    }
}
