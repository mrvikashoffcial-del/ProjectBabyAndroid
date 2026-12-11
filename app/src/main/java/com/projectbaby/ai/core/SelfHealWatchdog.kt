package com.projectbaby.ai.core

import android.content.Context
import com.projectbaby.ai.BabyApplication
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class WatchdogSeverity { INFO, HEALED, WARNING, CRITICAL }

data class WatchdogEvent(
    val id: Long = System.currentTimeMillis(),
    val timestamp: String,
    val source: String,
    val message: String,
    val severity: WatchdogSeverity
)

/**
 * Runtime Self-Healing & Auto-Diagnostics Watchdog:
 * - Captures uncaught exceptions with Safe Mode crash-loop prevention.
 * - Provides exponential backoff retries, automatic JSON config backup/recovery,
 *   and cache trimming on memory pressure.
 * - Writes structured snapshots to filesDir/baby_data/baby_error.log.
 */
class SelfHealWatchdog(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("baby_watchdog_prefs", Context.MODE_PRIVATE)
    private val errorLogFile = File(BabyApplication.instance.babyDataDir, "baby_error.log")

    private val _events = MutableStateFlow<List<WatchdogEvent>>(emptyList())
    val events: StateFlow<List<WatchdogEvent>> = _events.asStateFlow()

    private val _safeModeActive = MutableStateFlow(false)
    val safeModeActive: StateFlow<Boolean> = _safeModeActive.asStateFlow()

    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    init {
        evaluateCrashLoopSafeMode()
        installUncaughtHandler()
        recordEvent("Watchdog", "Zero-Trust runtime health monitor initialized", WatchdogSeverity.INFO)
    }

    private fun evaluateCrashLoopSafeMode() {
        val lastCrash = prefs.getLong("last_crash_ms", 0L)
        val count = prefs.getInt("recent_crash_count", 0)
        val now = System.currentTimeMillis()
        if (now - lastCrash < 25_000L && count >= 2) {
            _safeModeActive.value = true
            recordEvent(
                "SelfHeal",
                "Crash-loop detected — entered Safe Mode (heavy animations & background bridges paused).",
                WatchdogSeverity.WARNING
            )
        } else if (now - lastCrash > 120_000L && count > 0) {
            prefs.edit().putInt("recent_crash_count", 0).apply()
        }
    }

    private fun installUncaughtHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val now = System.currentTimeMillis()
            val last = prefs.getLong("last_crash_ms", 0L)
            val newCount = if (now - last < 30_000L) prefs.getInt("recent_crash_count", 0) + 1 else 1
            prefs.edit()
                .putLong("last_crash_ms", now)
                .putInt("recent_crash_count", newCount)
                .apply()

            appendErrorLog("FATAL [${thread.name}]", throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun recordEvent(source: String, message: String, severity: WatchdogSeverity = WatchdogSeverity.INFO) {
        val entry = WatchdogEvent(
            timestamp = timeFmt.format(Date()),
            source = source,
            message = message,
            severity = severity
        )
        val updated = (listOf(entry) + _events.value).take(50)
        _events.value = updated
        if (severity == WatchdogSeverity.CRITICAL || severity == WatchdogSeverity.WARNING) {
            appendLogLine("${entry.timestamp} [${severity.name}] ($source) $message")
        }
    }

    suspend fun <T> executeWithSelfHeal(
        source: String,
        maxRetries: Int = 2,
        initialDelayMs: Long = 350L,
        fallback: (suspend () -> T)? = null,
        block: suspend () -> T
    ): T {
        var attempt = 0
        var delayMs = initialDelayMs
        var lastError: Throwable? = null

        while (attempt <= maxRetries) {
            try {
                val res = block()
                if (attempt > 0) {
                    recordEvent(source, "Recovered automatically on retry #$attempt", WatchdogSeverity.HEALED)
                }
                return res
            } catch (t: Throwable) {
                lastError = t
                attempt++
                if (attempt <= maxRetries) {
                    delay(delayMs)
                    delayMs *= 2
                }
            }
        }

        appendErrorLog("RECOVERABLE [$source]", lastError)
        if (fallback != null) {
            recordEvent(source, "Auto-switched to safe fallback after: ${lastError?.message}", WatchdogSeverity.HEALED)
            return fallback()
        }
        recordEvent(source, "Operation failed: ${lastError?.message}", WatchdogSeverity.CRITICAL)
        throw lastError ?: IllegalStateException("Unknown error in $source")
    }

    /**
     * Safely writes JSON configs with a `.bak` mirror and restores automatically if corruption occurs.
     */
    fun writeJsonWithBackup(target: File, jsonText: String) {
        target.parentFile?.mkdirs()
        val backup = File(target.parentFile, "${target.name}.bak")
        if (target.exists() && target.length() > 2) {
            runCatching { target.copyTo(backup, overwrite = true) }
        }
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(jsonText)
        if (target.exists()) target.delete()
        tmp.renameTo(target)
    }

    fun readJsonWithSelfHeal(target: File, defaultJson: String): String {
        val primary = runCatching { target.takeIf { it.exists() }?.readText() }.getOrNull()
        if (!primary.isNullOrBlank() && (primary.trimStart().startsWith("{") || primary.trimStart().startsWith("["))) {
            return primary
        }
        val backup = File(target.parentFile, "${target.name}.bak")
        val restored = runCatching { backup.takeIf { it.exists() }?.readText() }.getOrNull()
        if (!restored.isNullOrBlank()) {
            runCatching { target.writeText(restored) }
            recordEvent("SelfHeal", "Restored corrupted ${target.name} from automatic backup", WatchdogSeverity.HEALED)
            return restored
        }
        runCatching { writeJsonWithBackup(target, defaultJson) }
        return defaultJson
    }

    fun trimTemporaryCaches(): Long {
        var reclaimedBytes = 0L
        appContext.cacheDir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.endsWith(".mp3") || file.name.endsWith(".tmp") || file.name.endsWith(".jpg"))) {
                reclaimedBytes += file.length()
                file.delete()
            }
        }
        if (reclaimedBytes > 0) {
            recordEvent("SelfHeal", "Reclaimed ${reclaimedBytes / 1024} KB temporary cache", WatchdogSeverity.HEALED)
        }
        return reclaimedBytes
    }

    fun readErrorLogTail(maxLines: Int = 60): String {
        if (!errorLogFile.exists()) return "No critical errors recorded. System healthy."
        return runCatching {
            errorLogFile.readLines().takeLast(maxLines).joinToString("\n")
        }.getOrDefault("Unable to read baby_error.log")
    }

    fun exitSafeMode() {
        prefs.edit().putInt("recent_crash_count", 0).apply()
        _safeModeActive.value = false
        recordEvent("SelfHeal", "Safe Mode cleared by Sir", WatchdogSeverity.INFO)
    }

    private fun appendErrorLog(header: String, t: Throwable?) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val trace = t?.stackTraceToString()?.take(1800) ?: "No stack trace"
        appendLogLine("=== $stamp | $header ===\n${t?.message}\n$trace\n")
    }

    private fun appendLogLine(line: String) {
        runCatching {
            errorLogFile.parentFile?.mkdirs()
            if (errorLogFile.exists() && errorLogFile.length() > 512 * 1024) {
                val tail = errorLogFile.readLines().takeLast(120).joinToString("\n")
                errorLogFile.writeText(tail + "\n")
            }
            errorLogFile.appendText(line + "\n")
        }
    }
}