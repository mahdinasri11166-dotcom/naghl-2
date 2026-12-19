package com.offlineshare.network

import com.offlineshare.utils.AppLog

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reliable-ish UDP file transfer for LAN (chunk + ACK + retry).
 *
 * Packet layout (little-endian):
 *  magic[4]="NAGU" | type[1] | seq[4] | total[4] | payload...
 *
 * Types: 1=META  2=CHUNK  3=ACK  4=DONE  5=HELLO  6=ERROR
 */
object UdpTransfer {
    const val PORT = 41235
    private const val MAGIC = "NAGU"
    private const val T_META: Byte = 1
    private const val T_CHUNK: Byte = 2
    private const val T_ACK: Byte = 3
    private const val T_DONE: Byte = 4
    private const val T_HELLO: Byte = 5
    private const val T_ERROR: Byte = 6
    private const val CHUNK = 32 * 1024 // 32KB payload
    private const val HEADER = 4 + 1 + 4 + 4 // 13
    private const val RETRIES = 12
    private const val ACK_TIMEOUT_MS = 400

    data class Progress(val percent: Int, val done: Long, val total: Long)

    fun sendFile(
        context: Context,
        uri: Uri,
        targetIp: String,
        port: Int = PORT,
        onProgress: (Progress) -> Unit = {},
        shouldCancel: () -> Boolean = { false }
    ) {
        val name = queryName(context, uri) ?: "file.bin"
        AppLog.transfer("UDP send $name → $targetIp")
        val size = querySize(context, uri)
        val socket = DatagramSocket()
        socket.soTimeout = ACK_TIMEOUT_MS
        val addr = InetAddress.getByName(targetIp)
        try {
            // HELLO
            sendPacket(socket, addr, port, T_HELLO, 0, 0, ByteArray(0))
            waitAck(socket, 0)

            val meta = "$name|$size".toByteArray(Charsets.UTF_8)
            sendPacket(socket, addr, port, T_META, 0, 1, meta)
            waitAck(socket, 0)

            val totalChunks = if (size <= 0) 1 else ((size + CHUNK - 1) / CHUNK).toInt()
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(CHUNK)
                var seq = 1
                var sent = 0L
                while (true) {
                    if (shouldCancel()) throw InterruptedException("cancelled")
                    val n = input.read(buf)
                    if (n <= 0) break
                    val payload = if (n == buf.size) buf else buf.copyOf(n)
                    var ok = false
                    var attempt = 0
                    while (!ok && attempt < RETRIES) {
                        attempt++
                        sendPacket(socket, addr, port, T_CHUNK, seq, totalChunks, payload)
                        ok = try {
                            waitAck(socket, seq)
                            true
                        } catch (_: Exception) {
                            false
                        }
                    }
                    if (!ok) throw IllegalStateException("UDP ACK timeout seq=$seq")
                    sent += n
                    val pct = if (size > 0) ((sent * 100) / size).toInt().coerceIn(0, 100) else 0
                    onProgress(Progress(pct, sent, size))
                    seq++
                }
            }
            sendPacket(socket, addr, port, T_DONE, totalChunks, totalChunks, ByteArray(0))
            try { waitAck(socket, totalChunks) } catch (_: Exception) {}
            onProgress(Progress(100, size.coerceAtLeast(sentBytes(size)), size))
        } finally {
            socket.close()
        }
    }

    private fun sentBytes(size: Long) = if (size > 0) size else 0L

    /**
     * Blocking receive of one file into destDir. Returns saved file.
     */
    fun receiveOne(destDir: File, port: Int = PORT, onProgress: (Progress) -> Unit = {}): File {
        destDir.mkdirs()
        val socket = DatagramSocket(null)
        socket.reuseAddress = true
        socket.bind(InetSocketAddress(port))
        socket.soTimeout = 60_000
        try {
            var fileName = "udp_file.bin"
            var totalSize = -1L
            var totalChunks = 0
            val chunks = ConcurrentHashMap<Int, ByteArray>()
            val buf = ByteArray(HEADER + CHUNK + 64)
            var peer: InetAddress? = null
            var peerPort = 0
            var done = false

            while (!done) {
                val packet = DatagramPacket(buf, buf.size)
                socket.receive(packet)
                peer = packet.address
                peerPort = packet.port
                val parsed = parse(packet.data, packet.length) ?: continue
                when (parsed.type) {
                    T_HELLO -> sendAck(socket, peer!!, peerPort, 0)
                    T_META -> {
                        val text = String(parsed.payload, Charsets.UTF_8)
                        val parts = text.split("|", limit=2)
                        fileName = parts.getOrNull(0)?.ifBlank { fileName } ?: fileName
                        totalSize = parts.getOrNull(1)?.toLongOrNull() ?: -1L
                        totalChunks = parsed.total
                        sendAck(socket, peer!!, peerPort, parsed.seq)
                    }
                    T_CHUNK -> {
                        chunks[parsed.seq] = parsed.payload
                        sendAck(socket, peer!!, peerPort, parsed.seq)
                        totalChunks = parsed.total.coerceAtLeast(totalChunks)
                        val got = chunks.size.toLong() * CHUNK
                        val tot = if (totalSize > 0) totalSize else (totalChunks.toLong() * CHUNK)
                        val pct = if (tot > 0) ((got * 100) / tot).toInt().coerceIn(0, 99) else 0
                        onProgress(Progress(pct, got.coerceAtMost(tot), tot))
                    }
                    T_DONE -> {
                        sendAck(socket, peer!!, peerPort, parsed.seq)
                        totalChunks = parsed.total.coerceAtLeast(totalChunks)
                        done = true
                    }
                    T_ERROR -> throw IllegalStateException(String(parsed.payload))
                    else -> {}
                }
            }

            val safe = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val out = File(destDir, safe)
            FileOutputStream(out).use { fos ->
                val max = if (totalChunks > 0) totalChunks else (chunks.keys.maxOrNull() ?: 0)
                for (i in 1..max) {
                    val c = chunks[i] ?: continue
                    fos.write(c)
                }
            }
            onProgress(Progress(100, out.length(), out.length()))
            return out
        } finally {
            socket.close()
        }
    }

    /** Background receiver service-like loop until stop. */
    class Receiver(
        private val destDir: File,
        private val onFile: (File) -> Unit,
        private val onProgress: (Progress) -> Unit = {},
        private val onError: (String) -> Unit = {}
    ) {
        private val running = AtomicBoolean(false)
        private val pool = Executors.newSingleThreadExecutor()

        fun start() {
            if (running.getAndSet(true)) return
            pool.execute {
                while (running.get()) {
                    try {
                        val f = receiveOne(destDir, PORT, onProgress)
                        onFile(f)
                    } catch (e: Exception) {
                        if (running.get()) onError(e.message ?: "udp error")
                        try { Thread.sleep(500) } catch (_: InterruptedException) { break }
                    }
                }
            }
        }

        fun stop() {
            running.set(false)
            pool.shutdownNow()
        }
    }

    private data class Parsed(val type: Byte, val seq: Int, val total: Int, val payload: ByteArray)

    private fun parse(data: ByteArray, length: Int): Parsed? {
        if (length < HEADER) return null
        if (String(data, 0, 4) != MAGIC) return null
        val bb = ByteBuffer.wrap(data, 0, length).order(ByteOrder.LITTLE_ENDIAN)
        bb.position(4)
        val type = bb.get()
        val seq = bb.int
        val total = bb.int
        val payload = data.copyOfRange(HEADER, length)
        return Parsed(type, seq, total, payload)
    }

    private fun sendPacket(
        socket: DatagramSocket,
        addr: InetAddress,
        port: Int,
        type: Byte,
        seq: Int,
        total: Int,
        payload: ByteArray
    ) {
        val bb = ByteBuffer.allocate(HEADER + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        bb.put(MAGIC.toByteArray(Charsets.US_ASCII))
        bb.put(type)
        bb.putInt(seq)
        bb.putInt(total)
        bb.put(payload)
        val bytes = bb.array()
        socket.send(DatagramPacket(bytes, bytes.size, addr, port))
    }

    private fun sendAck(socket: DatagramSocket, addr: InetAddress, port: Int, seq: Int) {
        sendPacket(socket, addr, port, T_ACK, seq, 0, ByteArray(0))
    }

    private fun waitAck(socket: DatagramSocket, expectedSeq: Int): Boolean {
        val buf = ByteArray(64)
        val packet = DatagramPacket(buf, buf.size)
        socket.receive(packet)
        val p = parse(packet.data, packet.length) ?: return false
        return p.type == T_ACK && p.seq == expectedSeq
    }

    private fun queryName(ctx: Context, uri: Uri): String? {
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) return c.getString(i)
        }
        return uri.lastPathSegment
    }

    private fun querySize(ctx: Context, uri: Uri): Long {
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.SIZE)
            if (i >= 0 && c.moveToFirst()) return c.getLong(i)
        }
        return -1L
    }
}
