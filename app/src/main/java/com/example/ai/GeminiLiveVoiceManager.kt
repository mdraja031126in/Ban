package com.example.ai

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.diagnostics.DiagnosticLogger
import com.example.diagnostics.LogCategory
import com.google.firebase.Firebase
import com.google.firebase.ai.LiveGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SessionResumptionConfig
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Transcription
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveAudioConversationConfig
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

private const val LIVE_VOICE_TAG = "GeminiLiveVoiceManager"

/**
 * Real-time bidirectional Gemini Live Voice session manager backed by Firebase AI Logic.
 * Uses App Check attestation (no hardcoded API key) and dispatches tool calls immediately.
 */
@OptIn(PublicPreviewAPI::class)
class GeminiLiveVoiceManager {

  companion object {
    const val PRIMARY_LIVE_MODEL = "gemini-3.1-flash-live-preview"
    const val FALLBACK_LIVE_MODEL = "gemini-2.5-flash-native-audio-preview-12-2025"
    private const val MAX_TRANSCRIPTS = 60
    private const val MAX_TOOL_LOGS = 60

    private const val LIVE_SYSTEM_INSTRUCTION = """
You are the live voice copilot for IN3D Ultimate, an Android 3D modeling, sculpting, and animation studio.
Follow these strict rules:
1. Keep every spoken reply very short (1-2 concise, natural sentences). Never ramble.
2. Execute requested actions IMMEDIATELY by calling the registered tools before or while speaking:
   - Use select_tool(toolName) for tool requests (e.g., "select pencil" -> select_tool("pencil"), "select eraser" -> select_tool("eraser"), "use move tool" -> select_tool("move"), "rotate" -> select_tool("rotate"), "scale" -> select_tool("scale"), "knife" -> select_tool("knife")).
   - Use create_shape(shapeType, color, position) to add 3D primitives (e.g., "create a cube" -> create_shape("cube"), "add a white sphere" -> create_shape("sphere", "#FFFFFF")). If white is requested, pass "#FFFFFF".
   - Use set_object_color(targetIdOrLatest, color) to recolor objects (e.g., "make its color white" -> set_object_color("latest", "#FFFFFF")).
   - Use click_ui_element(elementId) to trigger UI buttons/tabs by ID (e.g., "undo" -> click_ui_element("btn_undo"), "open properties" -> click_ui_element("btn_toggle_properties"), "duplicate" -> click_ui_element("tool_duplicate"), "open geometry browser" -> click_ui_element("btn_quick_add_geometry")).
3. Confirm actions briefly and naturally after the tool response returns.
"""
  }

  private val transcriptIdGen = AtomicLong(1L)

  private val _status = MutableStateFlow(LiveVoiceStatus.IDLE)
  val status: StateFlow<LiveVoiceStatus> = _status.asStateFlow()

  private val _errorMessage = MutableStateFlow<String?>(null)
  val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

  private val _transcripts = MutableStateFlow<List<LiveTranscriptItem>>(emptyList())
  val transcripts: StateFlow<List<LiveTranscriptItem>> = _transcripts.asStateFlow()

  private val _toolLogs = MutableStateFlow<List<LiveToolExecutionLog>>(emptyList())
  val toolLogs: StateFlow<List<LiveToolExecutionLog>> = _toolLogs.asStateFlow()

  private val _activeModelId = MutableStateFlow(PRIMARY_LIVE_MODEL)
  val activeModelId: StateFlow<String> = _activeModelId.asStateFlow()

  private val firebaseAi by lazy {
    Firebase.ai(backend = GenerativeBackend.googleAI())
  }

  private var activeSession: LiveSession? = null
  private var sessionJob: Job? = null
  private var watchdogJob: Job? = null

  private fun createLiveModel(modelName: String): LiveGenerativeModel {
    return firebaseAi.liveModel(
      modelName = modelName,
      generationConfig = liveGenerationConfig {
        responseModality = ResponseModality.AUDIO
        speechConfig = SpeechConfig(voice = Voice("Puck"))
        inputAudioTranscription = AudioTranscriptionConfig()
        outputAudioTranscription = AudioTranscriptionConfig()
      },
      tools = listOf(LiveVoiceTools.studioTool),
      systemInstruction = content { text(LIVE_SYSTEM_INSTRUCTION.trimIndent()) }
    )
  }

  fun startConversation(
    context: Context,
    scope: CoroutineScope,
    delegate: LiveVoiceStudioDelegate,
    onStatusBanner: (String) -> Unit = {}
  ) {
    if (_status.value == LiveVoiceStatus.CONNECTING ||
      _status.value == LiveVoiceStatus.LISTENING ||
      _status.value == LiveVoiceStatus.SPEAKING ||
      _status.value == LiveVoiceStatus.EXECUTING_TOOL
    ) {
      return
    }

    val appContext = context.applicationContext
    val hasMicPermission = ContextCompat.checkSelfPermission(
      appContext,
      Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    if (!hasMicPermission) {
      val msg = "Microphone permission is required for Live Voice."
      _errorMessage.value = msg
      _status.value = LiveVoiceStatus.ERROR
      DiagnosticLogger.warn(LogCategory.APP, LIVE_VOICE_TAG, msg)
      onStatusBanner(msg)
      return
    }

    _errorMessage.value = null
    _status.value = LiveVoiceStatus.CONNECTING
    DiagnosticLogger.info(LogCategory.NETWORK, LIVE_VOICE_TAG, "Starting Gemini Live Voice session...")

    sessionJob?.cancel()
    watchdogJob?.cancel()
    sessionJob = scope.launch(Dispatchers.IO) {
      try {
        val (session, modelUsed) = connectWithFallback()
        activeSession = session
        _activeModelId.value = modelUsed

        val audioConfig = liveAudioConversationConfig {
          enableInterruptions = true
          functionCallHandler = { call: FunctionCallPart ->
            val previousStatus = _status.value
            _status.value = LiveVoiceStatus.EXECUTING_TOOL
            val response = LiveVoiceToolExecutor.executeToolCall(
              call = call,
              delegate = delegate,
              dispatchToMainThread = true
            ) { logEntry ->
              appendToolLog(logEntry)
            }
            if (_status.value == LiveVoiceStatus.EXECUTING_TOOL) {
              _status.value = if (previousStatus == LiveVoiceStatus.SPEAKING) {
                LiveVoiceStatus.LISTENING
              } else {
                LiveVoiceStatus.LISTENING
              }
            }
            response
          }
          transcriptHandler = { inputTx: Transcription?, outputTx: Transcription? ->
            handleTranscriptions(inputTx, outputTx)
          }
          goAwayHandler = { goAway ->
            val left = goAway.timeLeft?.toString() ?: "soon"
            Log.i(LIVE_VOICE_TAG, "Gemini Live session GoAway notice (timeLeft=$left)")
            DiagnosticLogger.warn(
              LogCategory.NETWORK,
              LIVE_VOICE_TAG,
              "Live Voice session winding down ($left); reconnect anytime."
            )
            onStatusBanner("Live Voice session ending soon ($left)")
          }
        }

        session.startAudioConversation(audioConfig)
        _status.value = LiveVoiceStatus.LISTENING
        appendTranscript("System", "Connected ($modelUsed). Speak a command like \"create a cube\" or \"select pencil\".")
        DiagnosticLogger.info(LogCategory.NETWORK, LIVE_VOICE_TAG, "Gemini Live Voice active ($modelUsed)")
        withContext(Dispatchers.Main.immediate) {
          onStatusBanner("Live Voice connected — listening")
        }

        watchdogJob = scope.launch(Dispatchers.IO) {
          while (isActive) {
            delay(600L)
            val current = activeSession ?: break
            if (current.isClosed() || !current.isAudioConversationActive()) {
              if (_status.value != LiveVoiceStatus.IDLE && _status.value != LiveVoiceStatus.ERROR) {
                _status.value = LiveVoiceStatus.IDLE
                DiagnosticLogger.info(LogCategory.NETWORK, LIVE_VOICE_TAG, "Live Voice session ended.")
              }
              break
            }
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        Log.e(LIVE_VOICE_TAG, "Failed to start Gemini Live Voice session", t)
        val friendly = friendlyLiveError(t)
        _errorMessage.value = friendly
        _status.value = LiveVoiceStatus.ERROR
        DiagnosticLogger.error(LogCategory.NETWORK, LIVE_VOICE_TAG, friendly, throwable = t)
        cleanupSessionSync()
        withContext(Dispatchers.Main.immediate) {
          onStatusBanner(friendly)
        }
      }
    }
  }

  private suspend fun connectWithFallback(): Pair<LiveSession, String> {
    return try {
      val session = createLiveModel(PRIMARY_LIVE_MODEL).connect(SessionResumptionConfig())
      session to PRIMARY_LIVE_MODEL
    } catch (ce: CancellationException) {
      throw ce
    } catch (primaryErr: Throwable) {
      val msg = primaryErr.message.orEmpty().lowercase()
      val isModelIssue = msg.contains("not found") ||
        msg.contains("not supported") ||
        msg.contains("model") ||
        msg.contains("unknown")
      if (!isModelIssue) throw primaryErr
      Log.w(
        LIVE_VOICE_TAG,
        "Primary live model $PRIMARY_LIVE_MODEL unavailable (${primaryErr.message}); retrying $FALLBACK_LIVE_MODEL"
      )
      DiagnosticLogger.warn(
        LogCategory.NETWORK,
        LIVE_VOICE_TAG,
        "Falling back from $PRIMARY_LIVE_MODEL to $FALLBACK_LIVE_MODEL"
      )
      val fallbackSession = createLiveModel(FALLBACK_LIVE_MODEL).connect(SessionResumptionConfig())
      fallbackSession to FALLBACK_LIVE_MODEL
    }
  }

  fun sendTextCommand(scope: CoroutineScope, text: String) {
    val clean = text.trim()
    val session = activeSession ?: return
    if (clean.isEmpty() || session.isClosed()) return
    appendTranscript("You", clean)
    scope.launch(Dispatchers.IO) {
      try {
        session.send(clean)
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        Log.e(LIVE_VOICE_TAG, "Failed to send text over LiveSession", t)
        _errorMessage.value = friendlyLiveError(t)
      }
    }
  }

  fun stopConversation(scope: CoroutineScope? = null, onStopped: () -> Unit = {}) {
    watchdogJob?.cancel()
    watchdogJob = null
    sessionJob?.cancel()
    sessionJob = null
    _status.value = LiveVoiceStatus.IDLE
    _errorMessage.value = null

    val session = activeSession
    activeSession = null
    if (session != null) {
      val closer: suspend () -> Unit = {
        runCatching { session.stopAudioConversation() }
        runCatching { session.close() }
        DiagnosticLogger.info(LogCategory.NETWORK, LIVE_VOICE_TAG, "Live Voice session stopped.")
      }
      if (scope != null) {
        scope.launch(Dispatchers.IO) {
          closer()
          withContext(Dispatchers.Main.immediate) { onStopped() }
        }
      } else {
        runCatching { session.stopAudioConversation() }
        onStopped()
      }
    } else {
      onStopped()
    }
  }

  fun clearLogs() {
    _transcripts.value = emptyList()
    _toolLogs.value = emptyList()
    _errorMessage.value = null
  }

  private fun cleanupSessionSync() {
    val session = activeSession
    activeSession = null
    runCatching { session?.stopAudioConversation() }
  }

  private fun handleTranscriptions(inputTx: Transcription?, outputTx: Transcription?) {
    val inText = inputTx?.text?.trim().orEmpty()
    if (inText.isNotEmpty()) {
      if (_status.value != LiveVoiceStatus.EXECUTING_TOOL) {
        _status.value = LiveVoiceStatus.LISTENING
      }
      appendOrMergeTranscript("You", inText)
    }
    val outText = outputTx?.text?.trim().orEmpty()
    if (outText.isNotEmpty()) {
      if (_status.value != LiveVoiceStatus.EXECUTING_TOOL) {
        _status.value = LiveVoiceStatus.SPEAKING
      }
      appendOrMergeTranscript("Gemini", outText)
    }
  }

  private fun appendTranscript(speaker: String, text: String) {
    val item = LiveTranscriptItem(
      id = transcriptIdGen.getAndIncrement(),
      speaker = speaker,
      text = text
    )
    _transcripts.value = (_transcripts.value + item).takeLast(MAX_TRANSCRIPTS)
  }

  private fun appendOrMergeTranscript(speaker: String, chunk: String) {
    val current = _transcripts.value
    val last = current.lastOrNull()
    val now = System.currentTimeMillis()
    if (last != null && last.speaker == speaker && (now - last.timestampMs) < 3500L) {
      val joined = if (last.text.endsWith(" ") || chunk.startsWith(" ") ||
        chunk.firstOrNull() in listOf('.', ',', '!', '?', ':', ';')
      ) {
        last.text + chunk
      } else {
        "${last.text} $chunk"
      }
      val updated = current.dropLast(1) + last.copy(text = joined.trim(), timestampMs = now)
      _transcripts.value = updated.takeLast(MAX_TRANSCRIPTS)
    } else {
      appendTranscript(speaker, chunk)
    }
  }

  private fun appendToolLog(entry: LiveToolExecutionLog) {
    _toolLogs.value = (_toolLogs.value + entry).takeLast(MAX_TOOL_LOGS)
  }

  private fun friendlyLiveError(t: Throwable): String {
    val raw = t.message.orEmpty()
    val lower = raw.lowercase()
    return when {
      lower.contains("permission") || lower.contains("record_audio") ->
        "Microphone permission denied. Please allow microphone access to use Live Voice."
      lower.contains("app check") || lower.contains("attestation") || lower.contains("403") ->
        "Firebase App Check verification failed. Ensure Firebase AI Logic & App Check are enabled."
      lower.contains("quota") || lower.contains("429") ->
        "Live Voice quota temporarily reached. Please wait a moment and try again."
      lower.contains("network") || lower.contains("unknownhost") || lower.contains("timeout") ->
        "Network connection failed while connecting to Gemini Live."
      raw.isNotBlank() -> "Live Voice error: $raw"
      else -> "Live Voice connection closed unexpectedly."
    }
  }
}
