package com.example.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class LogCategory(val label: String) {
  APP("Application"),
  AUTH("Authentication"),
  PHYSICS("Physics Engine"),
  RENDERING("3D Rendering"),
  IO("Import / Export"),
  DATABASE("Database & Storage"),
  CRASH("Crash Protection"),
  NETWORK("Network")
}

enum class LogSeverity {
  INFO,
  WARN,
  ERROR,
  DEBUG
}

data class DiagnosticLogEntry(
  val id: Long,
  val timestamp: Long,
  val category: LogCategory,
  val severity: LogSeverity,
  val module: String,
  val message: String,
  val errorCode: String? = null,
  val stackTrace: String? = null
) {
  fun formattedTime(): String {
    val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    return sdf.format(Date(timestamp))
  }
}

/**
 * Thread-safe, memory-bounded Diagnostic Logging Engine for IN3D Ultimate.
 * Never stores or exposes passwords, auth tokens, or private secrets.
 */
object DiagnosticLogger {
  private const val MAX_LOGS = 300
  private val idGen = AtomicLong(1L)
  private val logBuffer = mutableListOf<DiagnosticLogEntry>()

  private val _logs = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
  val logs: StateFlow<List<DiagnosticLogEntry>> = _logs.asStateFlow()

  private val SENSITIVE_PATTERN = Regex(
    "(password|token|secret|apiKey|authorization)=[^&,\\s]+",
    RegexOption.IGNORE_CASE
  )

  init {
    log(
      category = LogCategory.APP,
      severity = LogSeverity.INFO,
      module = "DiagnosticLogger",
      message = "Diagnostic Logging Engine initialized for IN3D Ultimate."
    )
  }

  fun log(
    category: LogCategory,
    severity: LogSeverity,
    module: String,
    message: String,
    errorCode: String? = null,
    throwable: Throwable? = null
  ) {
    val sanitizedMsg = sanitize(message)
    val stackTrace = throwable?.let { t ->
      sanitize(t.stackTraceToString().take(2000))
    }

    val entry = DiagnosticLogEntry(
      id = idGen.getAndIncrement(),
      timestamp = System.currentTimeMillis(),
      category = category,
      severity = severity,
      module = module,
      message = sanitizedMsg,
      errorCode = errorCode,
      stackTrace = stackTrace
    )

    synchronized(logBuffer) {
      if (logBuffer.size >= MAX_LOGS) {
        logBuffer.removeAt(0)
      }
      logBuffer.add(entry)
      _logs.value = logBuffer.toList()
    }
  }

  fun info(category: LogCategory, module: String, message: String) =
    log(category, LogSeverity.INFO, module, message)

  fun warn(category: LogCategory, module: String, message: String, errorCode: String? = null) =
    log(category, LogSeverity.WARN, module, message, errorCode)

  fun error(category: LogCategory, module: String, message: String, errorCode: String? = null, throwable: Throwable? = null) =
    log(category, LogSeverity.ERROR, module, message, errorCode, throwable)

  fun debug(category: LogCategory, module: String, message: String) =
    log(category, LogSeverity.DEBUG, module, message)

  fun clear() {
    synchronized(logBuffer) {
      logBuffer.clear()
      _logs.value = emptyList()
    }
    info(LogCategory.APP, "DiagnosticLogger", "Diagnostic log history cleared.")
  }

  fun copyToClipboard(context: Context, text: String, label: String = "IN3D Diagnostic Report") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    cm?.setPrimaryClip(clip)
  }

  fun generateDiagnosticReport(context: Context): String {
    val rt = Runtime.getRuntime()
    val maxMemMb = rt.maxMemory() / (1024 * 1024)
    val totalMemMb = rt.totalMemory() / (1024 * 1024)
    val freeMemMb = rt.freeMemory() / (1024 * 1024)
    val usedMemMb = totalMemMb - freeMemMb

    val entries = _logs.value
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    val sb = StringBuilder()
    sb.appendLine("# IN3D ULTIMATE — DIAGNOSTIC SYSTEM REPORT")
    sb.appendLine("Generated At: ${sdf.format(Date())}")
    sb.appendLine("Device Model: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
    sb.appendLine("JVM Memory: Used ${usedMemMb}MB / Total ${totalMemMb}MB / Max Heap ${maxMemMb}MB")
    sb.appendLine("Total Captured Logs: ${entries.size}")
    sb.appendLine()
    sb.appendLine("## RECENT LOGS")
    sb.appendLine("--------------------------------------------------------------------------------")

    for (e in entries.takeLast(100)) {
      sb.append("[${e.formattedTime()}] [${e.severity.name}] [${e.category.label}] [${e.module}]")
      if (e.errorCode != null) sb.append(" [Code: ${e.errorCode}]")
      sb.appendLine(" ${e.message}")
      if (!e.stackTrace.isNullOrBlank()) {
        sb.appendLine("  Stack Trace:")
        sb.appendLine(e.stackTrace.prependIndent("    "))
      }
    }
    sb.appendLine("--------------------------------------------------------------------------------")
    return sb.toString()
  }

  private fun sanitize(input: String): String {
    return SENSITIVE_PATTERN.replace(input) { match ->
      "${match.groupValues[1]}=[REDACTED]"
    }
  }
}
