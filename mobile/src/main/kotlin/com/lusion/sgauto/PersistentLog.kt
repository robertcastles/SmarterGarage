package com.lusion.sgauto

import android.content.Context
import android.util.Log as ALog
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Drop-in wrapper around [android.util.Log] that ALSO appends every log line to a
 * small rotating file on disk, in the app's own external-files directory
 * (`/sdcard/Android/data/com.lusion.sgauto/files/sgauto_persistent_log.txt`).
 *
 * That location is world-pullable via a plain `adb pull` — no `run-as`, root, or
 * debuggable build required — unlike `/data/data/<pkg>/...` internal storage. This
 * exists because live `adb logcat` cannot be relied on after the fact: on at least
 * one test device the main ring buffer was observed to rotate out in well under 15
 * minutes under heavy unrelated system log volume, long before anyone could pull
 * logs for an intermittent field issue (stuck/incorrect garage notification) that
 * may only be noticed hours later.
 *
 * Usage: import this in place of `android.util.Log`:
 *   import com.lusion.sgauto.PersistentLog as Log
 * Existing `Log.i(TAG, msg)` / `Log.w(...)` / `Log.e(...)` call sites then need no
 * other changes — they still also go to logcat as before.
 *
 * [init] must be called once (from [SGAutoApp.onCreate]) before file writes can
 * happen; until then, calls silently fall back to logcat-only (never crashes the
 * app over logging).
 */
object PersistentLog {
    private const val MAX_FILE_BYTES = 2L * 1024 * 1024 // 2MB per file before rotating
    private const val LOG_FILE_NAME = "sgauto_persistent_log.txt"
    private const val OLD_LOG_FILE_NAME = "sgauto_persistent_log.old.txt"
    private const val QUEUE_CAPACITY = 1024
    private const val WRITER_BUFFER_BYTES = 8 * 1024

    private data class LogEntry(
        val timestampMs: Long,
        val level: String,
        val tag: String,
        val msg: String
    )

    private val initialized = AtomicBoolean(false)
    private val queue = ArrayBlockingQueue<LogEntry>(QUEUE_CAPACITY)

    /** Call once from Application.onCreate(). Safe to call multiple times. */
    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val writerThread = Thread(
            { runWriterLoop(appContext) },
            "PersistentLogWriter"
        ).apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
        writerThread.start()
    }

    fun i(tag: String, msg: String): Int { enqueue("I", tag, msg); return ALog.i(tag, msg) }
    // Keep debug chatter in logcat only so sgauto_persistent_log.txt stays high-signal and avoids unnecessary flash writes.
    fun d(tag: String, msg: String): Int = ALog.d(tag, msg)
    fun w(tag: String, msg: String): Int { enqueue("W", tag, msg); return ALog.w(tag, msg) }
    fun e(tag: String, msg: String): Int { enqueue("E", tag, msg); return ALog.e(tag, msg) }

    fun w(tag: String, msg: String, tr: Throwable): Int {
        enqueue("W", tag, "$msg\n${ALog.getStackTraceString(tr)}")
        return ALog.w(tag, msg, tr)
    }

    fun e(tag: String, msg: String, tr: Throwable): Int {
        enqueue("E", tag, "$msg\n${ALog.getStackTraceString(tr)}")
        return ALog.e(tag, msg, tr)
    }

    private fun enqueue(level: String, tag: String, msg: String) {
        if (!initialized.get()) return
        // Non-blocking: drop on overflow rather than stalling callers or growing unbounded.
        queue.offer(LogEntry(System.currentTimeMillis(), level, tag, msg))
    }

    private fun runWriterLoop(appContext: Context) {
        val logDir = try {
            appContext.getExternalFilesDir(null) ?: appContext.filesDir
        } catch (_: Exception) {
            return
        }
        val dateFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
        val logFile = File(logDir, LOG_FILE_NAME)
        val oldLogFile = File(logDir, OLD_LOG_FILE_NAME)
        var writer: BufferedWriter? = null
        var currentFileBytes = 0L

        fun closeWriterQuietly() {
            try {
                writer?.close()
            } catch (_: Exception) {
            } finally {
                writer = null
            }
        }

        fun rotateLogFile(): Boolean {
            return try {
                if (oldLogFile.exists()) oldLogFile.delete()
                logFile.renameTo(oldLogFile)
            } catch (_: Exception) {
                false
            }
        }

        fun ensureWriter(): BufferedWriter? {
            if (writer != null && currentFileBytes <= MAX_FILE_BYTES) {
                return writer
            }
            val needsRotation = if (writer != null) {
                closeWriterQuietly()
                true
            } else {
                logFile.exists() && logFile.length() > MAX_FILE_BYTES
            }
            var append = true
            if (needsRotation) {
                if (!rotateLogFile()) {
                    // Fallback to truncating the active log so a failed rename cannot
                    // cause unbounded growth or close/reopen thrashing.
                    append = false
                }
            }
            return try {
                currentFileBytes = if (append && logFile.exists()) logFile.length() else 0L
                BufferedWriter(FileWriter(logFile, append), WRITER_BUFFER_BYTES).also { writer = it }
            } catch (_: Exception) {
                writer = null
                null
            }
        }

        fun writeEntry(entry: LogEntry) {
            try {
                val out = ensureWriter() ?: return
                val line = "${dateFormat.format(Date(entry.timestampMs))} ${entry.level}/${entry.tag}: ${entry.msg}\n"
                out.write(line)
                currentFileBytes += line.toByteArray(Charsets.UTF_8).size
            } catch (_: Exception) {
                closeWriterQuietly()
            }
        }

        val initLine = "init: logging to ${logFile.absolutePath}"
        ALog.i("PersistentLog", initLine)
        writeEntry(LogEntry(System.currentTimeMillis(), "I", "PersistentLog", initLine))
        try {
            writer?.flush()
        } catch (_: Exception) {
            closeWriterQuietly()
        }

        while (true) {
            val first = try {
                queue.take()
            } catch (_: InterruptedException) {
                closeWriterQuietly()
                return
            }
            // Recreate the file if it was deleted externally (e.g. via adb shell rm).
            if (writer != null && !logFile.exists()) {
                closeWriterQuietly()
            }
            writeEntry(first)
            // Drain any already-queued burst before flushing so rapid log bursts share one flush.
            while (true) {
                val next = queue.poll() ?: break
                writeEntry(next)
            }
            try {
                writer?.flush()
            } catch (_: Exception) {
                closeWriterQuietly()
            }
        }
    }
}

