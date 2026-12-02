package com.example.videoeditor

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.engine.Camera3D
import com.example.engine.SceneObject
import com.example.engine.VfxRenderEngine
import com.example.engine.WorldSettings
import com.example.grading.ColorGradingEngine
import com.example.io.AssetCategory
import com.example.io.ImportCenterRepository
import com.example.io.ProjectRepository
import com.example.nodes.CompositorGraph
import com.example.stickers.StickerLayer
import com.example.stickers.StickerRepository
import com.example.textstudio.TextLayer
import com.example.textstudio.TextStudioEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min

enum class VideoTrackType(val label: String) {
  VIDEO("Video / 3D Clips"),
  IMAGE("Images"),
  AUDIO("Audio"),
  VOICEOVER("Voiceover"),
  TEXT("Text Overlays"),
  STICKER("Stickers")
}

enum class VideoTransition(val label: String) {
  NONE("None"),
  CROSS_FADE("Cross Fade"),
  WIPE_LEFT("Wipe Left"),
  SLIDE_UP("Slide Up"),
  ZOOM_DISSOLVE("Zoom Dissolve")
}

enum class VideoFilter(val label: String) {
  NONE("Original"),
  CINEMATIC_WARM("Cinematic Warm"),
  COOL_CYBER("Cool Cyber"),
  NOIR_BW("Noir B&W"),
  VIVID_POP("Vivid Pop"),
  DREAM_GLOW("Soft Glow")
}

data class TextOverlayStyle(
  val text: String = "IN3D TITLE",
  val fontPath: String? = null,
  val fontName: String = "Sans Bold",
  val fontSizeSp: Float = 44f,
  val primaryColorArgb: Int = AndroidColor.WHITE,
  val secondaryColorArgb: Int = 0xFF38BDF8.toInt(),
  val useGradient: Boolean = false,
  val outlineColorArgb: Int = AndroidColor.BLACK,
  val outlineWidth: Float = 4f,
  val shadowRadius: Float = 6f,
  val glowIntensity: Float = 0.25f
)

data class TimelineClip(
  val id: String = UUID.randomUUID().toString().take(10),
  val trackType: VideoTrackType,
  val name: String,
  val sourcePath: String = "",
  val startTimeSec: Float = 0f,
  val durationSec: Float = 4.0f,
  val trimStartSec: Float = 0f,
  val speed: Float = 1.0f,
  val isReversed: Boolean = false,
  val opacity: Float = 1.0f,
  val posX: Float = 0.5f,
  val posY: Float = 0.5f,
  val scale: Float = 1.0f,
  val rotationDeg: Float = 0f,
  val volume: Float = 1.0f,
  val isMuted: Boolean = false,
  val filter: VideoFilter = VideoFilter.NONE,
  val transitionIn: VideoTransition = VideoTransition.NONE,
  val transitionDurationSec: Float = 0.6f,
  val brightness: Float = 0f,
  val contrast: Float = 1f,
  val saturation: Float = 1f,
  val exposure: Float = 0f,
  val temperature: Float = 0f,
  val tint: Float = 0f,
  val highlights: Float = 0f,
  val shadows: Float = 0f,
  val sharpness: Float = 0f,
  val blur: Float = 0f,
  val vignette: Float = 0f,
  val fadeInSec: Float = 0f,
  val fadeOutSec: Float = 0f,
  val textStyle: TextOverlayStyle? = null,
  val textLayer: TextLayer? = null,
  val stickerLayer: StickerLayer? = null
) {
  val endTimeSec: Float get() = startTimeSec + (durationSec / speed.coerceIn(0.25f, 4.0f))
}

data class VideoEditorState(
  val clips: List<TimelineClip> = emptyList(),
  val selectedClipId: String? = null,
  val playheadSec: Float = 0f,
  val totalDurationSec: Float = 10f,
  val isPlaying: Boolean = false,
  val isRecordingVoiceover: Boolean = false,
  val exportProgress: Float = 0f,
  val isExporting: Boolean = false,
  val exportWidth: Int = 1280,
  val exportHeight: Int = 720,
  val exportFps: Int = 24,
  val lastExportPath: String? = null,
  val statusMessage: String = "Video Studio Ready"
)

/**
 * Real microphone WAV recorder for timeline voiceover tracks using AudioRecord.
 */
class VoiceoverAudioRecorder {
  @Volatile
  private var recording = false
  private var worker: Thread? = null
  private var outFile: File? = null

  @SuppressLint("MissingPermission")
  fun startRecording(destFile: File): Boolean {
    if (recording) return false
    val sampleRate = 44100
    val minBuf = AudioRecord.getMinBufferSize(
      sampleRate,
      AudioFormat.CHANNEL_IN_MONO,
      AudioFormat.ENCODING_PCM_16BIT
    ).coerceAtLeast(4096)

    return try {
      val rec = AudioRecord(
        MediaRecorder.AudioSource.MIC,
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        minBuf * 2
      )
      if (rec.state != AudioRecord.STATE_INITIALIZED) {
        rec.release()
        return false
      }
      outFile = destFile
      destFile.parentFile?.mkdirs()
      recording = true
      rec.startRecording()

      worker = thread(name = "IN3D-Voiceover") {
        val pcmBuffer = ByteArray(minBuf)
        val raf = RandomAccessFile(destFile, "rw")
        raf.setLength(0L)
        raf.write(ByteArray(44)) // reserve WAV header
        var totalAudioBytes = 0L
        try {
          while (recording) {
            val read = rec.read(pcmBuffer, 0, pcmBuffer.size)
            if (read > 0) {
              raf.write(pcmBuffer, 0, read)
              totalAudioBytes += read
            }
          }
          writeWavHeader(raf, totalAudioBytes, sampleRate, 1, 16)
        } finally {
          runCatching { raf.close() }
          runCatching { rec.stop() }
          runCatching { rec.release() }
        }
      }
      true
    } catch (_: Throwable) {
      recording = false
      false
    }
  }

  fun stopRecording(): File? {
    recording = false
    runCatching { worker?.join(1500L) }
    worker = null
    return outFile?.takeIf { it.exists() && it.length() > 44L }
  }

  private fun writeWavHeader(raf: RandomAccessFile, pcmBytes: Long, sampleRate: Int, channels: Int, bitsPerSample: Int) {
    val byteRate = sampleRate * channels * bitsPerSample / 8L
    val totalDataLen = pcmBytes + 36L
    raf.seek(0L)
    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    header.put("RIFF".toByteArray())
    header.putInt(totalDataLen.toInt())
    header.put("WAVEfmt ".toByteArray())
    header.putInt(16)
    header.putShort(1.toShort())
    header.putShort(channels.toShort())
    header.putInt(sampleRate)
    header.putInt(byteRate.toInt())
    header.putShort((channels * bitsPerSample / 8).toShort())
    header.putShort(bitsPerSample.toShort())
    header.put("data".toByteArray())
    header.putInt(pcmBytes.toInt())
    raf.write(header.array())
  }
}

/**
 * Full multi-track Video Editing Engine connected directly to IN3D 3D scenes,
 * Text Studio, Sticker Studio, Color Grading Studio, SAF media imports, and live Voiceover.
 */
class VideoEditorEngine {
  private val undoStack = ArrayDeque<List<TimelineClip>>()
  private val redoStack = ArrayDeque<List<TimelineClip>>()
  private val retrieverCache = mutableMapOf<String, MediaMetadataRetriever>()
  private val imageCache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 16
  }
  private val voiceRecorder = VoiceoverAudioRecorder()
  private var voiceStartPlayheadSec = 0f
  private var voiceStartMillis = 0L
  private var activeAudioPlayer: MediaPlayer? = null

  var state by mutableStateOf(VideoEditorState())
    private set

  private fun commit(
    nextClips: List<TimelineClip>,
    nextSelected: String? = state.selectedClipId,
    status: String = state.statusMessage
  ) {
    undoStack.addLast(state.clips)
    if (undoStack.size > 50) undoStack.removeFirst()
    redoStack.clear()
    val maxEnd = nextClips.maxOfOrNull { it.endTimeSec }?.coerceAtLeast(5f) ?: 10f
    state = state.copy(
      clips = nextClips,
      selectedClipId = nextSelected,
      totalDurationSec = maxEnd,
      statusMessage = status
    )
  }

  val canUndo: Boolean get() = undoStack.isNotEmpty()
  val canRedo: Boolean get() = redoStack.isNotEmpty()

  fun undo(): Boolean {
    val prev = undoStack.removeLastOrNull() ?: return false
    redoStack.addLast(state.clips)
    state = state.copy(
      clips = prev,
      totalDurationSec = prev.maxOfOrNull { it.endTimeSec }?.coerceAtLeast(5f) ?: 10f,
      statusMessage = "Undid timeline edit"
    )
    return true
  }

  fun redo(): Boolean {
    val next = redoStack.removeLastOrNull() ?: return false
    undoStack.addLast(state.clips)
    state = state.copy(
      clips = next,
      totalDurationSec = next.maxOfOrNull { it.endTimeSec }?.coerceAtLeast(5f) ?: 10f,
      statusMessage = "Redid timeline edit"
    )
    return true
  }

  fun selectClip(id: String?) {
    state = state.copy(selectedClipId = id)
  }

  fun setPlayhead(sec: Float) {
    state = state.copy(playheadSec = sec.coerceIn(0f, state.totalDurationSec))
  }

  fun togglePlay() {
    val next = !state.isPlaying
    state = state.copy(isPlaying = next)
    if (!next) stopAudioPreview()
  }

  fun setPlaying(playing: Boolean) {
    if (state.isPlaying == playing) return
    state = state.copy(isPlaying = playing)
    if (!playing) stopAudioPreview()
  }

  fun setExportPreset(width: Int, height: Int, fps: Int) {
    state = state.copy(exportWidth = width, exportHeight = height, exportFps = fps)
  }

  fun addClip(clip: TimelineClip) {
    commit(state.clips + clip, clip.id, "Added ${clip.name}")
  }

  fun addSceneCaptureClip(name: String = "3D Scene Track", durationSec: Float = 5f) {
    val startAt = state.clips
      .filter { it.trackType == VideoTrackType.VIDEO || it.trackType == VideoTrackType.IMAGE }
      .maxOfOrNull { it.endTimeSec } ?: 0f
    addClip(
      TimelineClip(
        trackType = VideoTrackType.VIDEO,
        name = name,
        sourcePath = "in3d://live_scene",
        startTimeSec = startAt,
        durationSec = durationSec
      )
    )
  }

  fun addTextOverlay(text: String = "IN3D CINEMA", fontPath: String? = null, fontName: String = "Sans Bold") {
    val layer = TextLayer(
      name = text.take(18).ifBlank { "Title" },
      text = text,
      customFontPath = fontPath,
      startTimeSec = state.playheadSec,
      endTimeSec = state.playheadSec + 3.5f,
      posX = 0.5f,
      posY = 0.78f
    )
    addTextLayerClip(layer)
  }

  fun addTextLayerClip(layer: TextLayer) {
    val dur = (layer.endTimeSec - layer.startTimeSec).coerceAtLeast(0.5f)
    addClip(
      TimelineClip(
        trackType = VideoTrackType.TEXT,
        name = layer.name.ifBlank { layer.text.take(16) },
        startTimeSec = layer.startTimeSec,
        durationSec = dur,
        posX = layer.posX,
        posY = layer.posY,
        scale = layer.scale,
        rotationDeg = layer.rotationDeg,
        opacity = layer.opacity,
        textLayer = layer,
        textStyle = TextOverlayStyle(
          text = layer.text,
          fontPath = layer.customFontPath,
          fontSizeSp = layer.fontSizeSp,
          primaryColorArgb = layer.primaryColorArgb,
          secondaryColorArgb = layer.secondaryColorArgb,
          useGradient = layer.useGradient,
          outlineColorArgb = layer.outlineColorArgb,
          outlineWidth = layer.outlineWidth,
          shadowRadius = layer.shadowRadius,
          glowIntensity = layer.glowIntensity
        )
      )
    )
  }

  fun addStickerLayerClip(layer: StickerLayer) {
    val dur = (layer.endTimeSec - layer.startTimeSec).coerceAtLeast(0.5f)
    addClip(
      TimelineClip(
        trackType = VideoTrackType.STICKER,
        name = layer.name,
        sourcePath = layer.importedPath ?: "builtin://${layer.builtinId ?: "star_burst"}",
        startTimeSec = layer.startTimeSec,
        durationSec = dur,
        posX = layer.posX,
        posY = layer.posY,
        scale = layer.scale,
        rotationDeg = layer.rotationDeg,
        opacity = layer.opacity,
        stickerLayer = layer
      )
    )
  }

  fun importVideoUri(context: Context, uri: Uri): Result<TimelineClip> {
    val res = ImportCenterRepository.importFromUri(context, uri, AssetCategory.VIDEO)
    return res.map { asset ->
      val durSec = probeMediaDurationSec(asset.localPath).coerceIn(0.5f, 300f)
      val startAt = state.clips
        .filter { it.trackType == VideoTrackType.VIDEO || it.trackType == VideoTrackType.IMAGE }
        .maxOfOrNull { it.endTimeSec } ?: 0f
      val clip = TimelineClip(
        trackType = VideoTrackType.VIDEO,
        name = asset.displayName,
        sourcePath = asset.localPath,
        startTimeSec = startAt,
        durationSec = durSec
      )
      addClip(clip)
      clip
    }
  }

  fun importImageUri(context: Context, uri: Uri): Result<TimelineClip> {
    val res = ImportCenterRepository.importFromUri(context, uri, AssetCategory.IMAGES_TEXTURES)
    return res.map { asset ->
      val startAt = state.clips
        .filter { it.trackType == VideoTrackType.VIDEO || it.trackType == VideoTrackType.IMAGE }
        .maxOfOrNull { it.endTimeSec } ?: 0f
      val clip = TimelineClip(
        trackType = VideoTrackType.IMAGE,
        name = asset.displayName,
        sourcePath = asset.localPath,
        startTimeSec = startAt,
        durationSec = 4.0f
      )
      addClip(clip)
      clip
    }
  }

  fun importAudioUri(context: Context, uri: Uri): Result<TimelineClip> {
    val res = ImportCenterRepository.importFromUri(context, uri, AssetCategory.AUDIO)
    return res.map { asset ->
      val durSec = probeMediaDurationSec(asset.localPath).coerceIn(0.5f, 600f)
      val clip = TimelineClip(
        trackType = VideoTrackType.AUDIO,
        name = asset.displayName,
        sourcePath = asset.localPath,
        startTimeSec = state.playheadSec,
        durationSec = durSec
      )
      addClip(clip)
      clip
    }
  }

  fun startVoiceoverRecording(context: Context, projectName: String): Boolean {
    if (state.isRecordingVoiceover) return false
    val dir = ProjectRepository.getProjectRecordingsDir(context, projectName)
    val wav = File(dir, "voiceover_${System.currentTimeMillis()}.wav")
    val started = voiceRecorder.startRecording(wav)
    if (started) {
      voiceStartPlayheadSec = state.playheadSec
      voiceStartMillis = System.currentTimeMillis()
      state = state.copy(isRecordingVoiceover = true, statusMessage = "Recording microphone voiceover...")
    } else {
      state = state.copy(statusMessage = "Microphone unavailable or permission denied")
    }
    return started
  }

  fun stopVoiceoverRecording(): TimelineClip? {
    if (!state.isRecordingVoiceover) return null
    val wav = voiceRecorder.stopRecording()
    val elapsedSec = ((System.currentTimeMillis() - voiceStartMillis) / 1000f).coerceAtLeast(0.5f)
    state = state.copy(isRecordingVoiceover = false)
    if (wav == null) {
      state = state.copy(statusMessage = "Voiceover recording discarded (no audio captured)")
      return null
    }
    val realDur = probeMediaDurationSec(wav.absolutePath).takeIf { it > 0.2f } ?: elapsedSec
    val clip = TimelineClip(
      trackType = VideoTrackType.VOICEOVER,
      name = "Voiceover (${String.format(Locale.US, "%.1fs", realDur)})",
      sourcePath = wav.absolutePath,
      startTimeSec = voiceStartPlayheadSec,
      durationSec = realDur
    )
    addClip(clip)
    return clip
  }

  fun previewAudioAtPlayhead() {
    val audioClip = state.clips.firstOrNull {
      (it.trackType == VideoTrackType.AUDIO || it.trackType == VideoTrackType.VOICEOVER) &&
        !it.isMuted && it.sourcePath.isNotBlank() && File(it.sourcePath).exists() &&
        state.playheadSec >= it.startTimeSec && state.playheadSec <= it.endTimeSec
    } ?: return
    if (activeAudioPlayer != null) return
    runCatching {
      val mp = MediaPlayer().apply {
        setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        )
        setDataSource(audioClip.sourcePath)
        prepare()
        val seekMs = ((state.playheadSec - audioClip.startTimeSec + audioClip.trimStartSec) * 1000f).toInt().coerceAtLeast(0)
        if (seekMs < duration) seekTo(seekMs)
        setVolume(audioClip.volume.coerceIn(0f, 1.5f), audioClip.volume.coerceIn(0f, 1.5f))
        setOnCompletionListener { stopAudioPreview() }
        start()
      }
      activeAudioPlayer = mp
    }
  }

  fun stopAudioPreview() {
    activeAudioPlayer?.let { mp ->
      runCatching { if (mp.isPlaying) mp.stop() }
      runCatching { mp.release() }
    }
    activeAudioPlayer = null
  }

  fun releaseCaches() {
    retrieverCache.values.forEach { retriever ->
      runCatching { retriever.release() }
    }
    retrieverCache.clear()
    imageCache.clear()
  }

  fun probeMediaDurationSec(path: String): Float {
    return try {
      val r = MediaMetadataRetriever()
      r.setDataSource(path)
      val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 4000L
      r.release()
      (ms / 1000f).coerceAtLeast(0.5f)
    } catch (_: Throwable) {
      4.0f
    }
  }

  fun splitSelectedClipAtPlayhead(): Boolean {
    val sel = state.clips.firstOrNull { it.id == state.selectedClipId } ?: return false
    val splitSec = state.playheadSec
    if (splitSec <= sel.startTimeSec + 0.15f || splitSec >= sel.endTimeSec - 0.15f) return false
    val leftRealDur = (splitSec - sel.startTimeSec) * sel.speed
    val rightRealDur = (sel.durationSec - leftRealDur).coerceAtLeast(0.2f)
    val left = sel.copy(durationSec = leftRealDur)
    val right = sel.copy(
      id = UUID.randomUUID().toString().take(10),
      name = "${sel.name} (2)",
      startTimeSec = splitSec,
      trimStartSec = sel.trimStartSec + leftRealDur,
      durationSec = rightRealDur
    )
    val next = state.clips.flatMap { if (it.id == sel.id) listOf(left, right) else listOf(it) }
    commit(next, right.id, "Split ${sel.name}")
    return true
  }

  fun trimSelectedClip(deltaStartSec: Float = 0f, deltaDurationSec: Float = 0f): Boolean {
    val sel = state.clips.firstOrNull { it.id == state.selectedClipId } ?: return false
    val nextDur = (sel.durationSec + deltaDurationSec).coerceAtLeast(0.25f)
    val nextStart = (sel.startTimeSec + deltaStartSec).coerceAtLeast(0f)
    val nextTrim = (sel.trimStartSec + deltaStartSec).coerceAtLeast(0f)
    updateClip(sel.copy(startTimeSec = nextStart, trimStartSec = nextTrim, durationSec = nextDur), "Trimmed ${sel.name}")
    return true
  }

  fun duplicateSelectedClip(): Boolean {
    val sel = state.clips.firstOrNull { it.id == state.selectedClipId } ?: return false
    val dup = sel.copy(
      id = UUID.randomUUID().toString().take(10),
      name = "${sel.name} Copy",
      startTimeSec = sel.endTimeSec
    )
    commit(state.clips + dup, dup.id, "Duplicated ${sel.name}")
    return true
  }

  fun deleteSelectedClip(): Boolean {
    val id = state.selectedClipId ?: return false
    val next = state.clips.filterNot { it.id == id }
    if (next.size == state.clips.size) return false
    commit(next, next.firstOrNull()?.id, "Deleted clip")
    return true
  }

  fun moveSelectedClip(deltaTimeSec: Float) {
    val sel = state.clips.firstOrNull { it.id == state.selectedClipId } ?: return
    updateClip(sel.copy(startTimeSec = (sel.startTimeSec + deltaTimeSec).coerceAtLeast(0f)), "Moved ${sel.name}")
  }

  fun updateSelectedClip(transform: (TimelineClip) -> TimelineClip, status: String = "Updated clip") {
    val sel = state.clips.firstOrNull { it.id == state.selectedClipId } ?: return
    updateClip(transform(sel), status)
  }

  private fun updateClip(updated: TimelineClip, status: String) {
    val next = state.clips.map { if (it.id == updated.id) updated else it }
    commit(next, updated.id, status)
  }

  fun toJsonString(): String {
    val arr = JSONArray()
    for (c in state.clips) {
      arr.put(clipToJson(c))
    }
    return arr.toString()
  }

  fun loadFromJsonString(raw: String): Boolean {
    return try {
      val arr = JSONArray(raw)
      val loaded = mutableListOf<TimelineClip>()
      for (i in 0 until arr.length()) {
        loaded.add(clipFromJson(arr.getJSONObject(i)))
      }
      state = state.copy(
        clips = loaded,
        selectedClipId = loaded.firstOrNull()?.id,
        totalDurationSec = loaded.maxOfOrNull { it.endTimeSec }?.coerceAtLeast(5f) ?: 10f,
        statusMessage = "Loaded ${loaded.size} timeline clips"
      )
      true
    } catch (_: Throwable) {
      false
    }
  }

  fun saveToProjectFolder(context: Context, projectName: String): Boolean =
    ProjectRepository.saveVideoProjectJson(context, projectName, toJsonString())

  fun loadFromProjectFolder(context: Context, projectName: String): Boolean {
    val raw = ProjectRepository.loadVideoProjectJson(context, projectName) ?: return false
    return loadFromJsonString(raw)
  }

  private fun clipToJson(c: TimelineClip): JSONObject = JSONObject().apply {
    put("id", c.id)
    put("trackType", c.trackType.name)
    put("name", c.name)
    put("sourcePath", c.sourcePath)
    put("startTimeSec", c.startTimeSec.toDouble())
    put("durationSec", c.durationSec.toDouble())
    put("trimStartSec", c.trimStartSec.toDouble())
    put("speed", c.speed.toDouble())
    put("isReversed", c.isReversed)
    put("opacity", c.opacity.toDouble())
    put("posX", c.posX.toDouble())
    put("posY", c.posY.toDouble())
    put("scale", c.scale.toDouble())
    put("rotationDeg", c.rotationDeg.toDouble())
    put("volume", c.volume.toDouble())
    put("isMuted", c.isMuted)
    put("filter", c.filter.name)
    put("transitionIn", c.transitionIn.name)
    put("transitionDurationSec", c.transitionDurationSec.toDouble())
    put("brightness", c.brightness.toDouble())
    put("contrast", c.contrast.toDouble())
    put("saturation", c.saturation.toDouble())
    put("exposure", c.exposure.toDouble())
    put("temperature", c.temperature.toDouble())
    put("tint", c.tint.toDouble())
    put("highlights", c.highlights.toDouble())
    put("shadows", c.shadows.toDouble())
    put("sharpness", c.sharpness.toDouble())
    put("blur", c.blur.toDouble())
    put("vignette", c.vignette.toDouble())
    put("fadeInSec", c.fadeInSec.toDouble())
    put("fadeOutSec", c.fadeOutSec.toDouble())
    c.textStyle?.let { ts ->
      put("textStyle", JSONObject().apply {
        put("text", ts.text)
        put("fontPath", ts.fontPath ?: "")
        put("fontName", ts.fontName)
        put("fontSizeSp", ts.fontSizeSp.toDouble())
        put("primaryColorArgb", ts.primaryColorArgb)
        put("secondaryColorArgb", ts.secondaryColorArgb)
        put("useGradient", ts.useGradient)
        put("outlineColorArgb", ts.outlineColorArgb)
        put("outlineWidth", ts.outlineWidth.toDouble())
        put("shadowRadius", ts.shadowRadius.toDouble())
        put("glowIntensity", ts.glowIntensity.toDouble())
      })
    }
    c.textLayer?.let { put("textLayer", it.toJson()) }
    c.stickerLayer?.let { put("stickerLayer", it.toJson()) }
  }

  private fun clipFromJson(o: JSONObject): TimelineClip {
    val tsObj = o.optJSONObject("textStyle")
    val textStyle = tsObj?.let { ts ->
      TextOverlayStyle(
        text = ts.optString("text", "Title"),
        fontPath = ts.optString("fontPath").ifBlank { null },
        fontName = ts.optString("fontName", "Sans Bold"),
        fontSizeSp = ts.optDouble("fontSizeSp", 44.0).toFloat(),
        primaryColorArgb = ts.optInt("primaryColorArgb", AndroidColor.WHITE),
        secondaryColorArgb = ts.optInt("secondaryColorArgb", 0xFF38BDF8.toInt()),
        useGradient = ts.optBoolean("useGradient", false),
        outlineColorArgb = ts.optInt("outlineColorArgb", AndroidColor.BLACK),
        outlineWidth = ts.optDouble("outlineWidth", 4.0).toFloat(),
        shadowRadius = ts.optDouble("shadowRadius", 6.0).toFloat(),
        glowIntensity = ts.optDouble("glowIntensity", 0.25).toFloat()
      )
    }
    return TimelineClip(
      id = o.optString("id", UUID.randomUUID().toString().take(10)),
      trackType = runCatching { VideoTrackType.valueOf(o.optString("trackType", "VIDEO")) }
        .getOrDefault(VideoTrackType.VIDEO),
      name = o.optString("name", "Clip"),
      sourcePath = o.optString("sourcePath", ""),
      startTimeSec = o.optDouble("startTimeSec", 0.0).toFloat(),
      durationSec = o.optDouble("durationSec", 4.0).toFloat(),
      trimStartSec = o.optDouble("trimStartSec", 0.0).toFloat(),
      speed = o.optDouble("speed", 1.0).toFloat(),
      isReversed = o.optBoolean("isReversed", false),
      opacity = o.optDouble("opacity", 1.0).toFloat(),
      posX = o.optDouble("posX", 0.5).toFloat(),
      posY = o.optDouble("posY", 0.5).toFloat(),
      scale = o.optDouble("scale", 1.0).toFloat(),
      rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat(),
      volume = o.optDouble("volume", 1.0).toFloat(),
      isMuted = o.optBoolean("isMuted", false),
      filter = runCatching { VideoFilter.valueOf(o.optString("filter", "NONE")) }.getOrDefault(VideoFilter.NONE),
      transitionIn = runCatching { VideoTransition.valueOf(o.optString("transitionIn", "NONE")) }
        .getOrDefault(VideoTransition.NONE),
      transitionDurationSec = o.optDouble("transitionDurationSec", 0.6).toFloat(),
      brightness = o.optDouble("brightness", 0.0).toFloat(),
      contrast = o.optDouble("contrast", 1.0).toFloat(),
      saturation = o.optDouble("saturation", 1.0).toFloat(),
      exposure = o.optDouble("exposure", 0.0).toFloat(),
      temperature = o.optDouble("temperature", 0.0).toFloat(),
      tint = o.optDouble("tint", 0.0).toFloat(),
      highlights = o.optDouble("highlights", 0.0).toFloat(),
      shadows = o.optDouble("shadows", 0.0).toFloat(),
      sharpness = o.optDouble("sharpness", 0.0).toFloat(),
      blur = o.optDouble("blur", 0.0).toFloat(),
      vignette = o.optDouble("vignette", 0.0).toFloat(),
      fadeInSec = o.optDouble("fadeInSec", 0.0).toFloat(),
      fadeOutSec = o.optDouble("fadeOutSec", 0.0).toFloat(),
      textStyle = textStyle,
      textLayer = o.optJSONObject("textLayer")?.let { TextLayer.fromJson(it) },
      stickerLayer = o.optJSONObject("stickerLayer")?.let { StickerLayer.fromJson(it) }
    )
  }

  /**
   * Renders a composite frame of the timeline at [timeSec] using imported Video/Image clips OR 3D scenes,
   * transitions, per-clip effects, animated Text Studio layers, Sticker Studio layers, and Color Grading.
   */
  fun renderCompositeFrameBitmap(
    timeSec: Float,
    width: Int,
    height: Int,
    sceneObjects: List<SceneObject>,
    camera: Camera3D,
    worldSettings: WorldSettings,
    context: Context? = null,
    compositorGraph: CompositorGraph? = null
  ): Bitmap {
    val frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(frame)
    canvas.drawColor(0xFF0D0E12.toInt())

    val activeVisuals = state.clips
      .filter {
        (it.trackType == VideoTrackType.VIDEO || it.trackType == VideoTrackType.IMAGE) &&
          timeSec >= it.startTimeSec && timeSec <= it.endTimeSec
      }
      .sortedBy { it.startTimeSec }

    if (activeVisuals.isNotEmpty()) {
      for (clip in activeVisuals) {
        val localElapsed = (timeSec - clip.startTimeSec).coerceAtLeast(0f)
        val clipTimelineSpan = (clip.endTimeSec - clip.startTimeSec).coerceAtLeast(0.01f)
        val localT = (localElapsed / clipTimelineSpan).coerceIn(0f, 1f)
        val effectiveT = if (clip.isReversed) 1f - localT else localT

        val sourceBitmap: Bitmap?
        var shouldRecycle = false
        if (clip.trackType == VideoTrackType.IMAGE && clip.sourcePath.isNotBlank()) {
          sourceBitmap = loadCachedImageBitmap(clip.sourcePath, max(width, height))
        } else if (clip.sourcePath.isNotBlank() && clip.sourcePath != "in3d://live_scene" && File(clip.sourcePath).exists()) {
          val mediaTimeSec = clip.trimStartSec + effectiveT * clip.durationSec
          sourceBitmap = extractVideoFrame(clip.sourcePath, mediaTimeSec, width, height)
          shouldRecycle = true
        } else {
          val shotCamera = Camera3D().apply {
            distance = camera.distance
            azimuth = camera.azimuth + (effectiveT - 0.5f) * 0.45f
            elevation = camera.elevation
            target = camera.target
            isOrthographic = camera.isOrthographic
          }
          // Skip redundant grading here because global grading runs once on the full composite
          sourceBitmap = VfxRenderEngine.renderSceneToBitmap(
            sceneObjects,
            shotCamera,
            worldSettings.copy(colorGrading = worldSettings.colorGrading.copy(enabled = false)),
            width,
            height
          )
          shouldRecycle = true
        }

        if (sourceBitmap != null) {
          drawTransformedVisualClip(canvas, clip, sourceBitmap, timeSec, localElapsed, clipTimelineSpan, width, height)
          if (shouldRecycle && !sourceBitmap.isRecycled) sourceBitmap.recycle()
        }
      }
    } else {
      val fallbackBmp = VfxRenderEngine.renderSceneToBitmap(
        sceneObjects,
        camera,
        worldSettings.copy(colorGrading = worldSettings.colorGrading.copy(enabled = false)),
        width,
        height
      )
      if (fallbackBmp != null) {
        canvas.drawBitmap(fallbackBmp, 0f, 0f, null)
        if (!fallbackBmp.isRecycled) fallbackBmp.recycle()
      }
    }

    // Animated Stickers (sorted by layerOrder)
    val activeStickers = state.clips.filter {
      it.trackType == VideoTrackType.STICKER && timeSec >= it.startTimeSec && timeSec <= it.endTimeSec
    }.sortedBy { it.stickerLayer?.layerOrder ?: 0 }

    for (sc in activeStickers) {
      val st = sc.stickerLayer
      if (st != null) {
        val syncedLayer = st.copy(
          startTimeSec = sc.startTimeSec,
          endTimeSec = sc.endTimeSec,
          posX = sc.posX,
          posY = sc.posY,
          scale = sc.scale,
          rotationDeg = sc.rotationDeg,
          opacity = sc.opacity
        )
        StickerRepository.renderStickerLayerToCanvas(canvas, syncedLayer, timeSec, width, height)
      }
    }

    // Animated Text Overlays (Text Studio full layer OR basic TextOverlayStyle)
    val activeTexts = state.clips.filter {
      it.trackType == VideoTrackType.TEXT && timeSec >= it.startTimeSec && timeSec <= it.endTimeSec
    }
    for (tc in activeTexts) {
      val layer = tc.textLayer
      if (layer != null) {
        val synced = layer.copy(
          startTimeSec = tc.startTimeSec,
          endTimeSec = tc.endTimeSec,
          posX = tc.posX,
          posY = tc.posY,
          scale = tc.scale,
          rotationDeg = tc.rotationDeg,
          opacity = tc.opacity
        )
        TextStudioEngine.renderTextLayerToCanvas(canvas, synced, timeSec, width, height, context)
      } else {
        val ts = tc.textStyle ?: continue
        val x = width * tc.posX
        val y = height * tc.posY
        val tf = ts.fontPath?.let { ImportCenterRepository.loadTypeface(it) } ?: Typeface.DEFAULT_BOLD
        val scaledSize = ts.fontSizeSp * (height / 720f).coerceAtLeast(0.6f) * tc.scale
        canvas.save()
        canvas.rotate(tc.rotationDeg, x, y)
        if (ts.outlineWidth > 0f) {
          val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf; textSize = scaledSize; textAlign = Paint.Align.CENTER
            style = Paint.Style.STROKE; strokeWidth = ts.outlineWidth; color = ts.outlineColorArgb
            alpha = (tc.opacity * 255f).toInt().coerceIn(0, 255)
          }
          canvas.drawText(ts.text, x, y, strokePaint)
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          typeface = tf; textSize = scaledSize; textAlign = Paint.Align.CENTER
          style = Paint.Style.FILL; color = ts.primaryColorArgb
          alpha = (tc.opacity * 255f).toInt().coerceIn(0, 255)
          if (ts.useGradient) {
            shader = LinearGradient(
              x - scaledSize * 2f, y - scaledSize, x + scaledSize * 2f, y + scaledSize * 0.25f,
              ts.primaryColorArgb, ts.secondaryColorArgb, Shader.TileMode.CLAMP
            )
          }
          if (ts.shadowRadius > 0.5f || ts.glowIntensity > 0.05f) {
            setShadowLayer(ts.shadowRadius + ts.glowIntensity * 14f, 0f, 2f, ts.secondaryColorArgb)
          }
        }
        canvas.drawText(ts.text, x, y, fillPaint)
        canvas.restore()
      }
    }

    // Apply Global Color Grading Studio pass across the composite frame
    val graded = if (worldSettings.colorGrading.enabled) {
      ColorGradingEngine.applyToBitmap(frame, worldSettings.colorGrading, inPlace = true)
    } else {
      frame
    }
    return compositorGraph?.applyToBitmap(graded, inPlace = true) ?: graded
  }

  private fun drawTransformedVisualClip(
    canvas: Canvas,
    clip: TimelineClip,
    srcBmp: Bitmap,
    timeSec: Float,
    localElapsed: Float,
    clipSpan: Float,
    width: Int,
    height: Int
  ) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    var alphaMul = clip.opacity.coerceIn(0f, 1f)

    // Fade In / Fade Out
    if (clip.fadeInSec > 0.05f && localElapsed < clip.fadeInSec) {
      alphaMul *= (localElapsed / clip.fadeInSec).coerceIn(0f, 1f)
    }
    val remaining = (clipSpan - localElapsed).coerceAtLeast(0f)
    if (clip.fadeOutSec > 0.05f && remaining < clip.fadeOutSec) {
      alphaMul *= (remaining / clip.fadeOutSec).coerceIn(0f, 1f)
    }

    var transOffsetX = 0f
    var transOffsetY = 0f
    var transScale = 1f
    if (clip.transitionIn != VideoTransition.NONE) {
      val transT = ((timeSec - clip.startTimeSec) / clip.transitionDurationSec.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
      when (clip.transitionIn) {
        VideoTransition.CROSS_FADE -> alphaMul *= transT
        VideoTransition.WIPE_LEFT -> transOffsetX = (1f - transT) * width
        VideoTransition.SLIDE_UP -> transOffsetY = (1f - transT) * height
        VideoTransition.ZOOM_DISSOLVE -> {
          alphaMul *= transT
          transScale = 0.72f + 0.28f * transT
        }
        VideoTransition.NONE -> Unit
      }
    }

    p.alpha = (alphaMul * 255f).toInt().coerceIn(0, 255)
    p.colorFilter = buildClipEffectsColorFilter(clip)

    // Fit image/video proportionally into frame canvas
    val scaleX = width.toFloat() / srcBmp.width.coerceAtLeast(1)
    val scaleY = height.toFloat() / srcBmp.height.coerceAtLeast(1)
    val fitScale = min(scaleX, scaleY)
    val drawW = srcBmp.width * fitScale
    val drawH = srcBmp.height * fitScale

    canvas.save()
    canvas.translate(width * clip.posX + transOffsetX, height * clip.posY + transOffsetY)
    canvas.rotate(clip.rotationDeg)
    canvas.scale(clip.scale * transScale, clip.scale * transScale)
    canvas.drawBitmap(srcBmp, null, RectF(-drawW * 0.5f, -drawH * 0.5f, drawW * 0.5f, drawH * 0.5f), p)
    canvas.restore()

    // Optional Vignette overlay
    if (clip.vignette > 0.02f) {
      val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        val outerAlpha = (clip.vignette.coerceIn(0f, 1f) * 215f).toInt()
        shader = RadialGradient(
          width * 0.5f,
          height * 0.5f,
          max(width, height) * 0.65f,
          intArrayOf(0x00000000, AndroidColor.argb(outerAlpha, 0, 0, 0)),
          floatArrayOf(0.45f, 1f),
          Shader.TileMode.CLAMP
        )
      }
      canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vp)
    }
  }

  private fun buildClipEffectsColorFilter(clip: TimelineClip): ColorMatrixColorFilter? {
    val hasEffects = clip.filter != VideoFilter.NONE ||
      clip.brightness != 0f || clip.contrast != 1f || clip.saturation != 1f ||
      clip.exposure != 0f || clip.temperature != 0f || clip.tint != 0f
    if (!hasEffects) return null

    val cm = ColorMatrix()
    when (clip.filter) {
      VideoFilter.NONE -> Unit
      VideoFilter.NOIR_BW -> cm.setSaturation(0f)
      VideoFilter.VIVID_POP -> cm.setSaturation(1.45f)
      VideoFilter.CINEMATIC_WARM -> cm.setScale(1.12f, 1.03f, 0.88f, 1f)
      VideoFilter.COOL_CYBER -> cm.setScale(0.88f, 1.02f, 1.18f, 1f)
      VideoFilter.DREAM_GLOW -> cm.setScale(1.08f, 1.08f, 1.10f, 1f)
    }
    if (clip.saturation != 1f) {
      val satCm = ColorMatrix().apply { setSaturation(clip.saturation.coerceIn(0f, 2.5f)) }
      cm.postConcat(satCm)
    }
    val expScale = Math.pow(2.0, clip.exposure.toDouble()).toFloat()
    val rScale = expScale * (1f + clip.temperature * 0.22f)
    val gScale = expScale * (1f - clip.tint * 0.16f)
    val bScale = expScale * (1f - clip.temperature * 0.22f + clip.tint * 0.12f)
    val c = clip.contrast.coerceIn(0.2f, 2.5f)
    val b = clip.brightness.coerceIn(-1f, 1f) * 120f
    val shift = (1f - c) * 128f + b
    cm.postConcat(
      ColorMatrix(
        floatArrayOf(
          c * rScale, 0f, 0f, 0f, shift,
          0f, c * gScale, 0f, 0f, shift,
          0f, 0f, c * bScale, 0f, shift,
          0f, 0f, 0f, 1f, 0f
        )
      )
    )
    return ColorMatrixColorFilter(cm)
  }

  private fun loadCachedImageBitmap(path: String, maxDim: Int): Bitmap? {
    val key = "${path}_$maxDim"
    imageCache[key]?.let { if (!it.isRecycled) return it }
    return try {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(path, bounds)
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
      var sample = 1
      while (max(bounds.outWidth, bounds.outHeight) / sample > maxDim * 2) sample *= 2
      val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }) ?: return null
      imageCache[key] = bmp
      bmp
    } catch (_: Throwable) {
      null
    }
  }

  private fun extractVideoFrame(path: String, timeSec: Float, reqW: Int, reqH: Int): Bitmap? {
    return try {
      val retriever = retrieverCache.getOrPut(path) {
        MediaMetadataRetriever().apply { setDataSource(path) }
      }
      val us = (timeSec * 1_000_000f).toLong().coerceAtLeast(0L)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        retriever.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, reqW, reqH)
      } else {
        retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
      }
    } catch (_: Throwable) {
      null
    }
  }

  suspend fun exportEditedMp4(
    context: Context,
    projectName: String,
    sceneObjects: List<SceneObject>,
    camera: Camera3D,
    worldSettings: WorldSettings,
    width: Int = state.exportWidth,
    height: Int = state.exportHeight,
    fps: Int = state.exportFps,
    compositorGraph: CompositorGraph? = null
  ): Result<String> = withContext(Dispatchers.IO) {
    state = state.copy(isExporting = true, exportProgress = 0f, statusMessage = "Encoding edited MP4...")
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val fileName = "IN3D_Edit_$timestamp.mp4"
    val tempFile = File(context.cacheDir, fileName)
    var videoCodec: MediaCodec? = null
    var audioCodec: MediaCodec? = null
    var inputSurface: Surface? = null
    var muxer: MediaMuxer? = null
    var muxerStarted = false

    try {
      val w = (width / 16) * 16
      val h = (height / 16) * 16
      val duration = state.totalDurationSec.coerceIn(1f, 90f)
      val totalFrames = (duration * fps).toInt().coerceAtLeast(1)
      val bitrate = when {
        w >= 3840 -> 24_000_000
        w >= 1920 -> 12_000_000
        else -> 6_000_000
      }

      // Check if we have any active WAV/audio clips to mix
      val mixedPcm = mixActiveAudioClipsToPcm(duration)
      val hasAudio = mixedPcm != null && mixedPcm.isNotEmpty()

      val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
        setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
      }
      videoCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
      videoCodec.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
      inputSurface = videoCodec.createInputSurface()

      muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

      if (hasAudio) {
        val audioFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, 44100, 1).apply {
          setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
          setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
          setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        audioCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        audioCodec.configure(audioFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        audioCodec.start()
      }

      videoCodec.start()

      val vInfo = MediaCodec.BufferInfo()
      val aInfo = MediaCodec.BufferInfo()
      var videoTrackIdx = -1
      var audioTrackIdx = -1
      var vFormatReady = false
      var aFormatReady = !hasAudio
      val pendingAudioSamples = mutableListOf<Pair<ByteArray, MediaCodec.BufferInfo>>()
      val pendingVideoSamples = mutableListOf<Pair<ByteArray, MediaCodec.BufferInfo>>()

      fun maybeStartMuxer() {
        if (!muxerStarted && vFormatReady && aFormatReady) {
          muxer?.start()
          muxerStarted = true
          pendingVideoSamples.forEach { (bytes, info) ->
            muxer?.writeSampleData(videoTrackIdx, ByteBuffer.wrap(bytes), info)
          }
          pendingVideoSamples.clear()
          pendingAudioSamples.forEach { (bytes, info) ->
            muxer?.writeSampleData(audioTrackIdx, ByteBuffer.wrap(bytes), info)
          }
          pendingAudioSamples.clear()
        }
      }

      fun drainVideo(eof: Boolean) {
        val enc = videoCodec ?: return
        if (eof) enc.signalEndOfInputStream()
        var emptyLoops = 0
        while (true) {
          val outIdx = enc.dequeueOutputBuffer(vInfo, 10_000L)
          if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
            if (!eof || ++emptyLoops > 50) break
          } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            if (!vFormatReady) {
              videoTrackIdx = muxer!!.addTrack(enc.outputFormat)
              vFormatReady = true
              maybeStartMuxer()
            }
          } else if (outIdx >= 0) {
            val buf = enc.getOutputBuffer(outIdx)
            if (buf != null && vInfo.size > 0 && (vInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
              buf.position(vInfo.offset)
              buf.limit(vInfo.offset + vInfo.size)
              if (muxerStarted) {
                muxer?.writeSampleData(videoTrackIdx, buf, vInfo)
              } else {
                val copy = ByteArray(vInfo.size)
                buf.get(copy)
                val infoCopy = MediaCodec.BufferInfo().apply { set(0, vInfo.size, vInfo.presentationTimeUs, vInfo.flags) }
                pendingVideoSamples.add(copy to infoCopy)
              }
            }
            enc.releaseOutputBuffer(outIdx, false)
            if ((vInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
          }
        }
      }

      if (hasAudio && audioCodec != null && mixedPcm != null) {
        var offset = 0
        var totalSamplesFed = 0L
        var sentEof = false
        var audioEof = false
        var audioLoops = 0
        while (!audioEof && audioLoops++ < 10_000) {
          if (!sentEof) {
            val inIdx = audioCodec.dequeueInputBuffer(5_000L)
            if (inIdx >= 0) {
              val inBuf = audioCodec.getInputBuffer(inIdx)!!
              inBuf.clear()
              if (offset >= mixedPcm.size) {
                audioCodec.queueInputBuffer(inIdx, 0, 0, totalSamplesFed * 1_000_000L / 44100L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                sentEof = true
              } else {
                val chunkShorts = min(inBuf.remaining() / 2, mixedPcm.size - offset)
                for (i in 0 until chunkShorts) {
                  val s = mixedPcm[offset + i]
                  inBuf.put((s.toInt() and 0xFF).toByte())
                  inBuf.put(((s.toInt() shr 8) and 0xFF).toByte())
                }
                val pts = totalSamplesFed * 1_000_000L / 44100L
                audioCodec.queueInputBuffer(inIdx, 0, chunkShorts * 2, pts, 0)
                offset += chunkShorts
                totalSamplesFed += chunkShorts
              }
            }
          }
          val outIdx = audioCodec.dequeueOutputBuffer(aInfo, 5_000L)
          if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            if (!aFormatReady) {
              audioTrackIdx = muxer.addTrack(audioCodec.outputFormat)
              aFormatReady = true
            }
          } else if (outIdx >= 0) {
            val outBuf = audioCodec.getOutputBuffer(outIdx)
            if (outBuf != null && aInfo.size > 0 && (aInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
              outBuf.position(aInfo.offset)
              outBuf.limit(aInfo.offset + aInfo.size)
              val copy = ByteArray(aInfo.size)
              outBuf.get(copy)
              val infoCopy = MediaCodec.BufferInfo().apply { set(0, aInfo.size, aInfo.presentationTimeUs, aInfo.flags) }
              pendingAudioSamples.add(copy to infoCopy)
            }
            audioCodec.releaseOutputBuffer(outIdx, false)
            if ((aInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) audioEof = true
          }
        }
      }

      for (fi in 0 until totalFrames) {
        val tSec = fi.toFloat() / fps.toFloat()
        val bmp = renderCompositeFrameBitmap(tSec, w, h, sceneObjects, camera, worldSettings, context, compositorGraph)
        val c = inputSurface.lockCanvas(null)
        try {
          c.drawBitmap(bmp, 0f, 0f, null)
        } finally {
          inputSurface.unlockCanvasAndPost(c)
          if (!bmp.isRecycled) bmp.recycle()
        }
        drainVideo(false)
        state = state.copy(exportProgress = (fi + 1).toFloat() / totalFrames.toFloat())
      }
      drainVideo(true)

      runCatching { inputSurface.release() }
      inputSurface = null
      runCatching { videoCodec.stop() }
      runCatching { videoCodec.release() }
      videoCodec = null
      runCatching { audioCodec?.stop() }
      runCatching { audioCodec?.release() }
      audioCodec = null
      if (muxerStarted) {
        runCatching { muxer.stop() }
        muxerStarted = false
      }
      runCatching { muxer.release() }
      muxer = null

      val recFolderFile = File(ProjectRepository.getProjectRecordingsDir(context, projectName), fileName)
      tempFile.copyTo(recFolderFile, overwrite = true)

      val savedPublicPath = publishToMoviesGallery(context, tempFile, fileName)
      state = state.copy(
        isExporting = false,
        exportProgress = 1f,
        lastExportPath = savedPublicPath,
        statusMessage = "Exported $fileName to Movies/IN3D Ultimate"
      )
      Result.success(savedPublicPath)
    } catch (t: Throwable) {
      state = state.copy(isExporting = false, statusMessage = "Export failed: ${t.message}")
      Result.failure(t)
    } finally {
      runCatching { inputSurface?.release() }
      runCatching { videoCodec?.stop() }
      runCatching { videoCodec?.release() }
      runCatching { audioCodec?.stop() }
      runCatching { audioCodec?.release() }
      if (muxerStarted) runCatching { muxer?.stop() }
      runCatching { muxer?.release() }
      tempFile.delete()
    }
  }

  /**
   * Mixes unmuted AUDIO and VOICEOVER clips into a 44100Hz Mono ShortArray for AAC muxing.
   */
  private fun mixActiveAudioClipsToPcm(totalDurationSec: Float): ShortArray? {
    val audioClips = state.clips.filter {
      (it.trackType == VideoTrackType.AUDIO || it.trackType == VideoTrackType.VOICEOVER) &&
        !it.isMuted && it.sourcePath.isNotBlank() && File(it.sourcePath).exists()
    }
    if (audioClips.isEmpty()) return null
    val totalSamples = (totalDurationSec * 44100f).toInt().coerceIn(4410, 44100 * 90)
    val mixFloat = FloatArray(totalSamples)
    var mixedAny = false

    for (clip in audioClips) {
      val clipPcm = decodeAudioFileToMono44k(clip.sourcePath) ?: continue
      mixedAny = true
      val startSample = (clip.startTimeSec * 44100f).toInt().coerceAtLeast(0)
      val trimSample = (clip.trimStartSec * 44100f).toInt().coerceAtLeast(0)
      val maxLen = ((clip.endTimeSec - clip.startTimeSec) * 44100f).toInt().coerceAtLeast(0)
      for (i in 0 until maxLen) {
        val dstIdx = startSample + i
        val srcIdx = trimSample + (i * clip.speed).toInt()
        if (dstIdx >= totalSamples || srcIdx >= clipPcm.size) break
        mixFloat[dstIdx] += clipPcm[srcIdx] * clip.volume
      }
    }
    if (!mixedAny) return null
    val out = ShortArray(totalSamples)
    for (i in 0 until totalSamples) {
      out[i] = mixFloat[i].coerceIn(-32767f, 32767f).toInt().toShort()
    }
    return out
  }

  private fun decodeAudioFileToMono44k(path: String): ShortArray? {
    val f = File(path)
    if (!f.exists()) return null
    if (f.extension.equals("wav", ignoreCase = true) && f.length() > 44L) {
      return runCatching {
        val bytes = f.readBytes()
        val dataLen = bytes.size - 44
        val shorts = ShortArray(dataLen / 2)
        ByteBuffer.wrap(bytes, 44, dataLen).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        shorts
      }.getOrNull()
    }
    // Decode compressed audio via MediaExtractor + MediaCodec
    val extractor = MediaExtractor()
    var decoder: MediaCodec? = null
    return try {
      extractor.setDataSource(path)
      var trackIdx = -1
      var fmt: MediaFormat? = null
      for (i in 0 until extractor.trackCount) {
        val fTrack = extractor.getTrackFormat(i)
        if (fTrack.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
          trackIdx = i; fmt = fTrack; break
        }
      }
      if (trackIdx < 0 || fmt == null) return null
      extractor.selectTrack(trackIdx)
      val mime = fmt.getString(MediaFormat.KEY_MIME)!!
      val srcChannels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
      decoder = MediaCodec.createDecoderByType(mime)
      decoder.configure(fmt, null, null, 0)
      decoder.start()
      val outBytes = ByteArrayOutputStream()
      val info = MediaCodec.BufferInfo()
      var inputDone = false
      var outputDone = false
      var steps = 0
      while (!outputDone && steps++ < 4000) {
        if (!inputDone) {
          val inIdx = decoder.dequeueInputBuffer(5_000L)
          if (inIdx >= 0) {
            val buf = decoder.getInputBuffer(inIdx)!!
            val sz = extractor.readSampleData(buf, 0)
            if (sz < 0) {
              decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
              inputDone = true
            } else {
              decoder.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
              extractor.advance()
            }
          }
        }
        val outIdx = decoder.dequeueOutputBuffer(info, 5_000L)
        if (outIdx >= 0) {
          val outBuf = decoder.getOutputBuffer(outIdx)
          if (outBuf != null && info.size > 0) {
            val chunk = ByteArray(info.size)
            outBuf.position(info.offset)
            outBuf.get(chunk)
            outBytes.write(chunk)
          }
          decoder.releaseOutputBuffer(outIdx, false)
          if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
        }
      }
      val raw = outBytes.toByteArray()
      val count = raw.size / 2
      val allShorts = ShortArray(count)
      ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(allShorts)
      if (srcChannels <= 1) allShorts
      else ShortArray(count / srcChannels) { idx -> allShorts[idx * srcChannels] }
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { decoder?.stop(); decoder?.release() }
      runCatching { extractor.release() }
    }
  }

  private fun publishToMoviesGallery(context: Context, srcFile: File, fileName: String): String {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/IN3D Ultimate")
        put(MediaStore.Video.Media.IS_PENDING, 1)
      }
      val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
      if (uri != null) {
        try {
          context.contentResolver.openOutputStream(uri)?.use { out ->
            srcFile.inputStream().use { inp -> inp.copyTo(out) }
          } ?: throw IllegalStateException("MediaStore stream unavailable")
          values.clear()
          values.put(MediaStore.Video.Media.IS_PENDING, 0)
          context.contentResolver.update(uri, values, null, null)
          return "Movies/IN3D Ultimate/$fileName"
        } catch (_: Throwable) {
          runCatching { context.contentResolver.delete(uri, null, null) }
        }
      }
    }
    @Suppress("DEPRECATION")
    val moviesDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "IN3D Ultimate")
    moviesDir.mkdirs()
    val dst = File(moviesDir, fileName)
    srcFile.copyTo(dst, overwrite = true)
    MediaScannerConnection.scanFile(context, arrayOf(dst.absolutePath), arrayOf("video/mp4"), null)
    return dst.absolutePath
  }
}
