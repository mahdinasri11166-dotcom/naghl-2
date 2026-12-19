package com.offlineshare.utils

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Advanced logging for Naghl Now:
 * - Levels: VERBOSE / DEBUG / INFO / WARN / ERROR
 * - Categories: TRANSFER, NETWORK, UI, CRYPTO, MEDIA, SYSTEM
 * - In-memory ring buffer (for in-app viewer)
 * - Optional file log under filesDir/logs/
 * - Thread-safe; never throws to callers
 */
object AppLog {

    enum class Level(val priority: Int, val label: String) {
        VERBOSE(Log.VERBOSE, "V"),
        DEBUG(Log.DEBUG, "D"),
        INFO(Log.INFO, "I"),
        WARN(Log.WARN, "W"),
        ERROR(Log.ERROR, "E")
    }

    enum class Cat(val tag: String) {
        SYSTEM("Naghl/System"),
        TRANSFER("Naghl/Transfer"),
        NETWORK("Naghl/Network"),
        UI("Naghl/UI"),
        CRYPTO("Naghl/Crypto"),
        MEDIA("Naghl/Media"),
        DISCOVERY("Naghl/Discovery")
    }

    data class Entry(
        val timeMs: Long,
        val level: Level,
        val cat: Cat,
        val message: String,
        val throwable: String?
    ) {
        fun formatLine(): String {
            val ts = TIME_FMT.format(Date(timeMs))
            val err = if (throwable.isNullOrBlank()) "" else " | $throwable"
            return "$ts ${level.label}/${cat.tag}: $message$err"
        }
    }

    private const val MAX_MEMORY = 800
    private val memory = ConcurrentLinkedDeque<Entry>()
    private val fileEnabled = AtomicBoolean(false)
    private val minLevel = AtomicInteger(Level.DEBUG.priority)
    private var appContext: Context? = null
    private val sessionId = java.util.UUID.randomUUID().toString().take(8)
    private val writeLock = Any()

    private val TIME_FMT = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val FILE_FMT = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun init(context: Context) {
        appContext = context.applicationContext
        fileEnabled.set(Prefs.isFileLogEnabled(context))
        minLevel.set(Prefs.getLogMinLevel(context))
        i(Cat.SYSTEM, "AppLog ready · session=$sessionId · file=${fileEnabled.get()} · min=${minLevel.get()}")
    }

    fun setFileEnabled(ctx: Context, enabled: Boolean) {
        Prefs.setFileLogEnabled(ctx, enabled)
        fileEnabled.set(enabled)
        i(Cat.SYSTEM, "file log ${if (enabled) "ON" else "OFF"}")
    }

    fun setMinLevel(ctx: Context, level: Level) {
        Prefs.setLogMinLevel(ctx, level.priority)
        minLevel.set(level.priority)
    }

    fun v(cat: Cat, msg: String) = log(Level.VERBOSE, cat, msg, null)
    fun d(cat: Cat, msg: String) = log(Level.DEBUG, cat, msg, null)
    fun i(cat: Cat, msg: String) = log(Level.INFO, cat, msg, null)
    fun w(cat: Cat, msg: String, t: Throwable? = null) = log(Level.WARN, cat, msg, t)
    fun e(cat: Cat, msg: String, t: Throwable? = null) = log(Level.ERROR, cat, msg, t)

    fun transfer(msg: String) = i(Cat.TRANSFER, msg)
    fun network(msg: String) = i(Cat.NETWORK, msg)
    fun discovery(msg: String) = d(Cat.DISCOVERY, msg)

    private fun log(level: Level, cat: Cat, msg: String, t: Throwable?) {
        try {
            if (level.priority < minLevel.get()) return
            when (level) {
                Level.VERBOSE -> Log.v(cat.tag, msg, t)
                Level.DEBUG -> Log.d(cat.tag, msg, t)
                Level.INFO -> Log.i(cat.tag, msg, t)
                Level.WARN -> Log.w(cat.tag, msg, t)
                Level.ERROR -> Log.e(cat.tag, msg, t)
            }
            val entry = Entry(
                timeMs = System.currentTimeMillis(),
                level = level,
                cat = cat,
                message = msg.take(2000),
                throwable = t?.stackTraceToString()?.take(3000)
            )
            memory.addLast(entry)
            while (memory.size > MAX_MEMORY) memory.pollFirst()
            if (fileEnabled.get()) appendFile(entry)
        } catch (_: Exception) {
            // never crash the app because of logging
        }
    }

    fun snapshot(): List<Entry> = memory.toList()

    fun clearMemory() {
        memory.clear()
        i(Cat.SYSTEM, "memory log cleared")
    }

    fun exportText(): String = buildString {
        snapshot().forEach { appendLine(it.formatLine()) }
    }

    fun logFile(context: Context): File? {
        return try {
            val dir = File(context.filesDir, "logs").apply { mkdirs() }
            File(dir, "naghl-${FILE_FMT.format(Date())}.log")
        } catch (_: Exception) {
            null
        }
    }

    private fun appendFile(entry: Entry) {
        val ctx = appContext ?: return
        synchronized(writeLock) {
            try {
                val f = logFile(ctx) ?: return
                FileOutputStream(f, true).bufferedWriter().use { w ->
                    w.appendLine(entry.formatLine())
                }
                // rotate if > 4 MB
                if (f.length() > 4L * 1024 * 1024) {
                    val bak = File(f.parentFile, f.nameWithoutExtension + "-old.log")
                    if (bak.exists()) bak.delete()
                    f.renameTo(bak)
                }
            } catch (_: Exception) {
            }
        }
    }
}
