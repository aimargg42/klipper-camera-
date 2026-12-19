package com.example.usbcam

import android.util.Log
import java.io.BufferedOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Minimal MJPEG-over-HTTP server.
 *
 * IMPORTANT: it binds only to 127.0.0.1 (localhost of the phone itself).
 * It is NEVER reachable over WiFi/LAN. The only way to reach it from the
 * outside is to forward the TCP port over the physical USB cable with
 * `adb forward tcp:8080 tcp:8080`, which is exactly what the host-side
 * scripts in this project set up automatically.
 *
 * Endpoints:
 *   GET /video    -> multipart/x-mixed-replace MJPEG stream
 *   GET /shot.jpg -> single JPEG snapshot
 */
class MjpegServer(private val port: Int = 8080) {

    companion object {
        private const val TAG = "MjpegServer"
        private const val BOUNDARY = "usbcamframe"
    }

    private val latestFrame = AtomicReference<ByteArray?>(null)
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null

    fun updateFrame(jpeg: ByteArray) {
        latestFrame.set(jpeg)
    }

    fun start() {
        if (running.get()) return
        running.set(true)
        acceptThread = Thread {
            try {
                // Bind explicitly to loopback only.
                val loopback = InetAddress.getByName("127.0.0.1")
                serverSocket = ServerSocket(port, 10, loopback)
                Log.i(TAG, "Listening on 127.0.0.1:$port")
                while (running.get()) {
                    val client = try {
                        serverSocket?.accept()
                    } catch (e: IOException) {
                        null
                    } ?: continue
                    Thread { handleClient(client) }.start()
                }
            } catch (e: IOException) {
                Log.e(TAG, "Server error", e)
            }
        }
        acceptThread?.start()
    }

    fun stop() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: IOException) {
        }
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = 15000
            val requestLine = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1).readLine() ?: return
            val path = requestLine.split(" ").getOrNull(1) ?: "/"

            val out = BufferedOutputStream(socket.getOutputStream())

            when {
                path.startsWith("/video") -> streamVideo(socket, out)
                path.startsWith("/shot.jpg") -> sendSnapshot(out)
                else -> send404(out)
            }
        } catch (e: IOException) {
            // Client disconnected, nothing to do.
        } finally {
            try {
                socket.close()
            } catch (_: IOException) {
            }
        }
    }

    private fun streamVideo(socket: Socket, out: BufferedOutputStream) {
        val header = "HTTP/1.0 200 OK\r\n" +
            "Content-Type: multipart/x-mixed-replace; boundary=$BOUNDARY\r\n" +
            "Cache-Control: no-cache\r\n" +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.flush()

        while (running.get() && !socket.isClosed) {
            val frame = latestFrame.get()
            if (frame != null) {
                val part = "--$BOUNDARY\r\n" +
                    "Content-Type: image/jpeg\r\n" +
                    "Content-Length: ${frame.size}\r\n\r\n"
                out.write(part.toByteArray(Charsets.US_ASCII))
                out.write(frame)
                out.write("\r\n".toByteArray(Charsets.US_ASCII))
                out.flush()
            }
            // ~15 fps cap, adjust if the USB link can't keep up.
            Thread.sleep(66)
        }
    }

    private fun sendSnapshot(out: BufferedOutputStream) {
        val frame = latestFrame.get()
        if (frame == null) {
            send404(out)
            return
        }
        val header = "HTTP/1.0 200 OK\r\n" +
            "Content-Type: image/jpeg\r\n" +
            "Content-Length: ${frame.size}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(frame)
        out.flush()
    }

    private fun send404(out: BufferedOutputStream) {
        val body = "Not found"
        val header = "HTTP/1.0 404 Not Found\r\n" +
            "Content-Type: text/plain\r\n" +
            "Content-Length: ${body.length}\r\n\r\n$body"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.flush()
    }
}
