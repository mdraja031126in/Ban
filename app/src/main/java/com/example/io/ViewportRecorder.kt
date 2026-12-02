package com.example.io

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import com.example.diagnostics.DiagnosticLogger
import com.example.diagnostics.LogCategory
import com.example.engine.Camera3D
import com.example.engine.SceneObject
import com.example.engine.WorldSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class VideoResolution(val label: String, val width: Int, val height: Int) {
  HD_720P("720p HD", 1280, 720),
  FHD_1080P("1080p FHD", 1920, 1080),
  QHD_1440P("1440p 2K", 2560, 1440),
  UHD_4K("4K UHD", 3840, 2160)
}

enum class VideoFormat(val label: String, val extension: String, val mime: String) {
  MP4("MP4 (H.264)", ".mp4", "video/mp4")
}

data class RecordingConfig(
  val resolution: VideoResolution = VideoResolution.FHD_1080P,
  val fps: Int = 30,
  val format: VideoFormat = VideoFormat.MP4,
  val qualityMbps: Float = 10f,
  val useActiveCamera: Boolean = true
)

data class RecordedItem(
  val id: String,
  val fileName: String,
  val filePath: String,
  val durationSec: Long,
  val fileSizeBytes: Long,
  val timestamp: Long,
  val resolution: String,
  val isVideo: Boolean = true,
  val contentUri: String? = null,
  val storageLocation: String = "Movies/IN3D Ultimate",
  val isPendingRetry: Boolean = false
) {
  val formattedSize: String
    get() {
      val kb = fileSizeBytes / 1024.0
      val mb = kb / 1024.0
      return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
      else String.format(Locale.US, "%.0f KB", kb)
    }

  val formattedDuration: String
    get() {
      val m = durationSec / 60
      val s = durationSec % 60
      return String.format(Locale.US, "%02d:%02d", m, s)
    }

  val formattedDate: String
    get() = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault()).format(Date(timestamp))
}

data class RecordingSessionState(
  val isRecording: Boolean = false,
  val isPaused: Boolean = false,
  val isFinalizing: Boolean = false,
  val elapsedSeconds: Long = 0L,
  val recordedFrames: Int = 0,
  val currentOutputFileName: String = "",
  val estimatedSizeBytes: Long = 0L,
  val lastError: String? = null,
  val lastSavedItem: RecordedItem? = null,
  val pendingRetryFilePath: String? = null
)

interface VideoFrameEncoder {
  val encodedFrameCount: Int
  fun start(outputPath: String, width: Int, height: Int, fps: Int, bitrateBps: Int)
  fun encodeFrame(bitmap: Bitmap, presentationTimeUs: Long)
  fun finish(): Long
  fun abort()
}

class MediaCodecSurfaceEncoder : VideoFrameEncoder {
  private var mediaCodec: MediaCodec? = null
  private var inputSurface: Surface? = null
  private var mediaMuxer: MediaMuxer? = null
  private var videoTrackIndex = -1
  private var muxerStarted = false
  private var targetWidth = 1280
  private var targetHeight = 720
  private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

  override var encodedFrameCount: Int = 0
    private set

  override fun start(outputPath: String, width: Int, height: Int, fps: Int, bitrateBps: Int) {
    // Hardware encoders require even dimensions
    targetWidth = (width / 2) * 2
    targetHeight = (height / 2) * 2
    encodedFrameCount = 0
    videoTrackIndex = -1
    muxerStarted = false

    val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, targetWidth, targetHeight).apply {
      setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
      setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
      setInteger(MediaFormat.KEY_FRAME_RATE, fps)
      setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }

    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    val surface = codec.createInputSurface()
    codec.start()

    mediaCodec = codec
    inputSurface = surface
    mediaMuxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
  }

  override fun encodeFrame(bitmap: Bitmap, presentationTimeUs: Long) {
    val surface = inputSurface ?: return
    val codec = mediaCodec ?: return
    val canvas = surface.lockCanvas(null)
    try {
      canvas.drawBitmap(
        bitmap,
        Rect(0, 0, bitmap.width, bitmap.height),
        Rect(0, 0, targetWidth, targetHeight),
        paint
      )
    } finally {
      surface.unlockCanvasAndPost(canvas)
    }
    encodedFrameCount++
    drainEncoder(codec, endOfStream = false)
  }

  override fun finish(): Long {
    val codec = mediaCodec
    if (codec != null) {
      runCatching { codec.signalEndOfInputStream() }
      runCatching { drainEncoder(codec, endOfStream = true) }
    }
    releaseResources()
    return encodedFrameCount.toLong()
  }

  override fun abort() {
    releaseResources()
  }

  private fun releaseResources() {
    runCatching {
      if (muxerStarted) mediaMuxer?.stop()
    }
    runCatching { mediaMuxer?.release() }
    mediaMuxer = null
    muxerStarted = false
    runCatching { mediaCodec?.stop() }
    runCatching { mediaCodec?.release() }
    mediaCodec = null
    runCatching { inputSurface?.release() }
    inputSurface = null
  }

  private fun drainEncoder(codec: MediaCodec, endOfStream: Boolean) {
    val muxer = mediaMuxer ?: return
    val bufferInfo = MediaCodec.BufferInfo()
    val timeoutUs = if (endOfStream) 10_000L else 0L
    var emptyLoops = 0
    while (true) {
      val status = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
      when {
        status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
          if (!endOfStream || ++emptyLoops > 25) break
        }
        status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
          if (!muxerStarted) {
            videoTrackIndex = muxer.addTrack(codec.outputFormat)
            muxer.start()
            muxerStarted = true
          }
        }
        status >= 0 -> {
          val encodedData = codec.getOutputBuffer(status)
          if (encodedData != null) {
            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
              bufferInfo.size = 0
            }
            if (bufferInfo.size > 0 && muxerStarted && videoTrackIndex >= 0) {
              encodedData.position(bufferInfo.offset)
              encodedData.limit(bufferInfo.offset + bufferInfo.size)
              muxer.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
            }
          }
          codec.releaseOutputBuffer(status, false)
          if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
        }
      }
    }
  }
}

class ViewportRecorder(
  private val encoderFactory: () -> VideoFrameEncoder = { MediaCodecSurfaceEncoder() }
) {
  companion object {
    const val ALBUM_NAME = "IN3D Ultimate"
    const val RELATIVE_MOVIES_PATH = "Movies/IN3D Ultimate"

    fun generateUniqueRecordingName(
      existingNames: Set<String>,
      date: Date = Date()
    ): String {
      val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
      var index = 1
      while (true) {
        val candidate = String.format(Locale.US, "IN3D_Recording_%s_%03d.mp4", day, index)
        if (candidate !in existingNames) return candidate
        index++
      }
    }
  }

  private val recorderScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var captureJob: Job? = null
  private var encoder: VideoFrameEncoder? = null
  private val encoderLock = Any()

  private var currentConfig: RecordingConfig = RecordingConfig()
  @Volatile private var activeSessionState: RecordingSessionState = RecordingSessionState()
  private var stagingOutputFile: File? = null
  private var sessionStartTimeMs: Long = 0L
  private var pauseStartTimeMs: Long = 0L
  private var totalPausedDurationMs: Long = 0L
  private var lastPtsUs: Long = -1L

  fun getSessionState(): RecordingSessionState = activeSessionState

  fun getRecordingsDir(context: Context): File {
    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "IN3D_Captures")
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  private fun getPendingStagingDir(context: Context): File {
    val dir = File(context.filesDir, "pending_recordings")
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  fun startRecording(
    context: Context,
    config: RecordingConfig = RecordingConfig(),
    baseName: String = "IN3D_Scene",
    frameProvider: (() -> Bitmap?)? = null
  ): Boolean {
    if (activeSessionState.isRecording || activeSessionState.isFinalizing) return false
    return try {
      currentConfig = config
      val existingNames = getSavedRecordings(context).map { it.fileName }.toSet()
      val fileName = generateUniqueRecordingName(existingNames)
      val stagingDir = getPendingStagingDir(context)
      val targetFile = File(stagingDir, fileName)
      if (targetFile.exists()) targetFile.delete()

      val safeW = config.resolution.width.coerceAtMost(1920)
      val safeH = config.resolution.height.coerceAtMost(1080)
      val bitrateBps = (config.qualityMbps.coerceIn(2f, 24f) * 1_000_000f).toInt()
      val fps = config.fps.coerceIn(15, 60)

      val enc = encoderFactory()
      enc.start(targetFile.absolutePath, safeW, safeH, fps, bitrateBps)
      encoder = enc
      stagingOutputFile = targetFile
      sessionStartTimeMs = System.currentTimeMillis()
      pauseStartTimeMs = 0L
      totalPausedDurationMs = 0L
      lastPtsUs = -1L

      activeSessionState = RecordingSessionState(
        isRecording = true,
        isPaused = false,
        isFinalizing = false,
        elapsedSeconds = 0L,
        recordedFrames = 0,
        currentOutputFileName = fileName,
        estimatedSizeBytes = 0L,
        lastError = null
      )

      if (frameProvider != null) {
        captureJob?.cancel()
        val intervalMs = (1000L / fps).coerceAtLeast(16L)
        captureJob = recorderScope.launch {
          while (isActive && activeSessionState.isRecording) {
            val state = activeSessionState
            if (!state.isPaused) {
              val bmp = runCatching { frameProvider() }.getOrNull()
              if (bmp != null) {
                try {
                  submitFrameInternal(bmp)
                } finally {
                  if (!bmp.isRecycled) bmp.recycle()
                }
              }
            }
            updateTick()
            delay(intervalMs)
          }
        }
      }

      DiagnosticLogger.info(
        LogCategory.IO,
        "ViewportRecorder",
        "Started H.264 recording: $fileName (${safeW}x${safeH} @ ${fps}fps)"
      )
      true
    } catch (e: Throwable) {
      DiagnosticLogger.error(LogCategory.IO, "ViewportRecorder", "Failed to start recording: ${e.message}", throwable = e)
      encoder?.abort()
      encoder = null
      stagingOutputFile?.delete()
      stagingOutputFile = null
      activeSessionState = RecordingSessionState(
        isRecording = false,
        lastError = "Video encoder unavailable: ${e.message ?: "codec error"}"
      )
      false
    }
  }

  /**
   * Manually push a rendered frame (used in unit tests or custom offscreen capture).
   */
  fun submitFrame(bitmap: Bitmap) {
    if (!activeSessionState.isRecording || activeSessionState.isPaused) return
    submitFrameInternal(bitmap)
    updateTick()
  }

  private fun submitFrameInternal(bitmap: Bitmap) {
    synchronized(encoderLock) {
      val enc = encoder ?: return
      val nowMs = System.currentTimeMillis()
      val activeElapsedMs = (nowMs - sessionStartTimeMs - totalPausedDurationMs).coerceAtLeast(0L)
      var ptsUs = activeElapsedMs * 1000L
      val minStepUs = (1_000_000L / currentConfig.fps.coerceIn(15, 60))
      if (ptsUs <= lastPtsUs) {
        ptsUs = lastPtsUs + minStepUs
      }
      lastPtsUs = ptsUs
      runCatching {
        enc.encodeFrame(bitmap, ptsUs)
      }.onFailure { err ->
        DiagnosticLogger.warn(LogCategory.IO, "ViewportRecorder", "Frame encode error: ${err.message}")
      }
    }
  }

  fun pauseRecording() {
    if (!activeSessionState.isRecording || activeSessionState.isPaused) return
    pauseStartTimeMs = System.currentTimeMillis()
    activeSessionState = activeSessionState.copy(isPaused = true)
  }

  fun resumeRecording() {
    if (!activeSessionState.isRecording || !activeSessionState.isPaused) return
    if (pauseStartTimeMs > 0L) {
      totalPausedDurationMs += (System.currentTimeMillis() - pauseStartTimeMs).coerceAtLeast(0L)
      pauseStartTimeMs = 0L
    }
    activeSessionState = activeSessionState.copy(isPaused = false)
  }

  fun updateTick() {
    val cur = activeSessionState
    if (!cur.isRecording || cur.isPaused) return
    val now = System.currentTimeMillis()
    val elapsed = (now - sessionStartTimeMs - totalPausedDurationMs).coerceAtLeast(0L) / 1000L
    val frames = encoder?.encodedFrameCount ?: cur.recordedFrames
    val estBytes = stagingOutputFile?.takeIf { it.exists() }?.length()?.takeIf { it > 0L }
      ?: (elapsed * (currentConfig.qualityMbps * 1024f * 1024f / 8f)).toLong()
    activeSessionState = cur.copy(
      elapsedSeconds = elapsed,
      recordedFrames = frames,
      estimatedSizeBytes = estBytes
    )
  }

  suspend fun cancelRecording() = withContext(Dispatchers.IO) {
    captureJob?.cancel()
    captureJob = null
    synchronized(encoderLock) {
      encoder?.abort()
      encoder = null
    }
    stagingOutputFile?.delete()
    stagingOutputFile = null
    activeSessionState = RecordingSessionState()
    DiagnosticLogger.info(LogCategory.IO, "ViewportRecorder", "Recording cancelled and discarded")
  }

  suspend fun stopRecording(context: Context): RecordedItem? = withContext(Dispatchers.IO) {
    if (!activeSessionState.isRecording) return@withContext null
    val durationSec = activeSessionState.elapsedSeconds.coerceAtLeast(1L)
    activeSessionState = activeSessionState.copy(isRecording = false, isPaused = false, isFinalizing = true)

    captureJob?.cancel()
    captureJob = null

    var encodedFrames = 0L
    synchronized(encoderLock) {
      val enc = encoder
      encoder = null
      if (enc != null) {
        encodedFrames = runCatching { enc.finish() }.getOrDefault(0L)
      }
    }

    val file = stagingOutputFile
    stagingOutputFile = null
    if (file == null || !file.exists() || file.length() == 0L || encodedFrames <= 0L) {
      file?.delete()
      activeSessionState = RecordingSessionState(
        isRecording = false,
        isFinalizing = false,
        lastError = "No video frames were captured. Check scene camera & try recording again."
      )
      return@withContext null
    }

    val saved = persistVideoFileToGallery(context, file, durationSec, currentConfig.resolution.label)
    if (saved != null && !saved.isPendingRetry) {
      file.delete()
      activeSessionState = RecordingSessionState(
        isRecording = false,
        isFinalizing = false,
        lastSavedItem = saved
      )
      saved
    } else {
      activeSessionState = RecordingSessionState(
        isRecording = false,
        isFinalizing = false,
        lastError = "Video recorded locally but failed to save to Gallery. Tap Retry Save.",
        pendingRetryFilePath = file.absolutePath
      )
      saved
    }
  }

  suspend fun retrySavePending(context: Context): RecordedItem? = withContext(Dispatchers.IO) {
    val path = activeSessionState.pendingRetryFilePath ?: return@withContext null
    val file = File(path)
    if (!file.exists() || file.length() == 0L) {
      activeSessionState = activeSessionState.copy(pendingRetryFilePath = null, lastError = "Pending recording file missing")
      return@withContext null
    }
    val res = persistVideoFileToGallery(context, file, 1L, currentConfig.resolution.label)
    if (res != null && !res.isPendingRetry) {
      file.delete()
      activeSessionState = activeSessionState.copy(
        lastError = null,
        pendingRetryFilePath = null,
        lastSavedItem = res
      )
    }
    res
  }

  private fun persistVideoFileToGallery(
    context: Context,
    sourceMp4: File,
    durationSec: Long,
    resolutionLabel: String
  ): RecordedItem? {
    val fileName = sourceMp4.name
    val sizeBytes = sourceMp4.length()
    val nowMs = System.currentTimeMillis()

    // Android 10+ Scoped Storage MediaStore.Video.Media
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, RELATIVE_MOVIES_PATH)
        put(MediaStore.Video.Media.IS_PENDING, 1)
        put(MediaStore.Video.Media.DATE_ADDED, nowMs / 1000L)
        put(MediaStore.Video.Media.DATE_TAKEN, nowMs)
      }
      var insertedUri: Uri? = null
      try {
        val resolver = context.contentResolver
        insertedUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        if (insertedUri != null) {
          resolver.openOutputStream(insertedUri)?.use { out ->
            FileInputStream(sourceMp4).use { inp -> inp.copyTo(out) }
          } ?: throw IllegalStateException("MediaStore output stream unavailable")
          val publishValues = ContentValues().apply {
            put(MediaStore.Video.Media.IS_PENDING, 0)
          }
          resolver.update(insertedUri, publishValues, null, null)

          DiagnosticLogger.info(LogCategory.IO, "ViewportRecorder", "Saved MP4 to MediaStore: $RELATIVE_MOVIES_PATH/$fileName")
          return RecordedItem(
            id = insertedUri.toString(),
            fileName = fileName,
            filePath = insertedUri.toString(),
            durationSec = durationSec,
            fileSizeBytes = sizeBytes,
            timestamp = nowMs,
            resolution = resolutionLabel,
            isVideo = true,
            contentUri = insertedUri.toString(),
            storageLocation = RELATIVE_MOVIES_PATH,
            isPendingRetry = false
          )
        }
      } catch (e: Throwable) {
        DiagnosticLogger.error(LogCategory.IO, "ViewportRecorder", "MediaStore insert failed: ${e.message}", throwable = e)
        if (insertedUri != null) {
          runCatching { context.contentResolver.delete(insertedUri, null, null) }
        }
      }
    }

    // Legacy public Movies/IN3D Ultimate (API 24-28) or app-external fallback
    return try {
      @Suppress("DEPRECATION")
      val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), ALBUM_NAME)
      val targetDir = if (publicDir.exists() || publicDir.mkdirs()) publicDir else getRecordingsDir(context)
      val outFile = File(targetDir, fileName)
      sourceMp4.copyTo(outFile, overwrite = true)
      MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("video/mp4"), null)
      val isPublic = outFile.absolutePath.contains(ALBUM_NAME)
      RecordedItem(
        id = outFile.absolutePath,
        fileName = outFile.name,
        filePath = outFile.absolutePath,
        durationSec = durationSec,
        fileSizeBytes = outFile.length(),
        timestamp = nowMs,
        resolution = resolutionLabel,
        isVideo = true,
        storageLocation = if (isPublic) RELATIVE_MOVIES_PATH else "App Storage/IN3D_Captures",
        isPendingRetry = false
      )
    } catch (e: Throwable) {
      DiagnosticLogger.error(LogCategory.IO, "ViewportRecorder", "Fallback movie write failed: ${e.message}", throwable = e)
      RecordedItem(
        id = sourceMp4.absolutePath,
        fileName = fileName,
        filePath = sourceMp4.absolutePath,
        durationSec = durationSec,
        fileSizeBytes = sizeBytes,
        timestamp = nowMs,
        resolution = resolutionLabel,
        isVideo = true,
        storageLocation = "Pending Staging (Retry Required)",
        isPendingRetry = true
      )
    }
  }

  suspend fun takeHighResScreenshot(
    context: Context,
    objects: List<SceneObject>,
    camera: Camera3D,
    worldSettings: WorldSettings,
    width: Int = 1920,
    height: Int = 1080,
    baseName: String = "IN3D_Screenshot"
  ): RecordedItem? = withContext(Dispatchers.IO) {
    try {
      val bitmap = FileExportHelper.renderSceneToBitmap(
        objects = objects,
        camera = camera,
        worldSettings = worldSettings,
        requestedWidth = width,
        requestedHeight = height
      ) ?: return@withContext null

      val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
      val fileName = "${baseName}_${width}x${height}_$timeStamp.png"
      val dir = getRecordingsDir(context)
      val file = File(dir, fileName)

      FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
      }
      if (!bitmap.isRecycled) bitmap.recycle()

      RecordedItem(
        id = file.absolutePath,
        fileName = file.name,
        filePath = file.absolutePath,
        durationSec = 0L,
        fileSizeBytes = file.length(),
        timestamp = System.currentTimeMillis(),
        resolution = "${width}x${height}",
        isVideo = false,
        storageLocation = "App Storage/IN3D_Captures"
      )
    } catch (e: Throwable) {
      DiagnosticLogger.error(LogCategory.IO, "ViewportRecorder", "Failed to capture screenshot: ${e.message}", throwable = e)
      null
    }
  }

  fun getSavedRecordings(context: Context): List<RecordedItem> {
    val results = mutableListOf<RecordedItem>()
    val seenNames = HashSet<String>()

    // 1. Query MediaStore for public Movies/IN3D Ultimate videos (only apps own contributions on API 29+)
    runCatching {
      val projection = mutableListOf(
        MediaStore.Video.Media._ID,
        MediaStore.Video.Media.DISPLAY_NAME,
        MediaStore.Video.Media.SIZE,
        MediaStore.Video.Media.DATE_ADDED,
        MediaStore.Video.Media.DURATION,
        MediaStore.Video.Media.WIDTH,
        MediaStore.Video.Media.HEIGHT
      )
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        projection.add(MediaStore.Video.Media.RELATIVE_PATH)
      }
      context.contentResolver.query(
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        projection.toTypedArray(),
        "${MediaStore.Video.Media.DISPLAY_NAME} LIKE ?",
        arrayOf("IN3D_%"),
        "${MediaStore.Video.Media.DATE_ADDED} DESC"
      )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
        val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
        val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
        val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
        val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
        val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
        val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH) else -1

        while (cursor.moveToNext()) {
          val mediaId = cursor.getLong(idCol)
          val name = cursor.getString(nameCol) ?: continue
          val size = cursor.getLong(sizeCol)
          if (size <= 0L) continue
          val rel = if (relCol >= 0) cursor.getString(relCol).orEmpty() else RELATIVE_MOVIES_PATH
          val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, mediaId)
          val w = cursor.getInt(wCol)
          val h = cursor.getInt(hCol)
          val resStr = if (w > 0 && h > 0) "${w}x${h}" else "MP4"
          val durSec = (cursor.getLong(durCol) / 1000L).coerceAtLeast(1L)
          val ts = cursor.getLong(dateCol) * 1000L
          seenNames.add(name)
          results.add(
            RecordedItem(
              id = uri.toString(),
              fileName = name,
              filePath = uri.toString(),
              durationSec = durSec,
              fileSizeBytes = size,
              timestamp = ts,
              resolution = resStr,
              isVideo = true,
              contentUri = uri.toString(),
              storageLocation = rel.trimEnd('/').ifBlank { RELATIVE_MOVIES_PATH }
            )
          )
        }
      }
    }

    // 2. App-local captures & screenshots
    val localDirs = listOf(getRecordingsDir(context), getPendingStagingDir(context))
    for (dir in localDirs) {
      val files = dir.listFiles() ?: continue
      val isPending = dir.name == "pending_recordings"
      for (f in files) {
        if (!f.isFile || f.length() == 0L) continue
        if (!(f.name.endsWith(".mp4") || f.name.endsWith(".png"))) continue
        if (f.name in seenNames) continue
        val isVid = f.name.endsWith(".mp4")
        val res = when {
          f.name.contains("720p") -> "720p HD"
          f.name.contains("1080p") || f.name.contains("1920x1080") -> "1080p FHD"
          f.name.contains("1440p") || f.name.contains("2560x1440") -> "1440p 2K"
          f.name.contains("4K") || f.name.contains("3840x2160") -> "4K UHD"
          else -> if (isVid) "MP4" else "PNG"
        }
        seenNames.add(f.name)
        results.add(
          RecordedItem(
            id = f.absolutePath,
            fileName = f.name,
            filePath = f.absolutePath,
            durationSec = if (isVid) 1L else 0L,
            fileSizeBytes = f.length(),
            timestamp = f.lastModified(),
            resolution = res,
            isVideo = isVid,
            storageLocation = if (isPending) "Pending Staging" else "App Storage/IN3D_Captures",
            isPendingRetry = isPending
          )
        )
      }
    }

    return results.sortedByDescending { it.timestamp }
  }

  fun deleteRecording(context: Context, item: RecordedItem): Boolean {
    return try {
      if (item.contentUri != null) {
        val deleted = context.contentResolver.delete(Uri.parse(item.contentUri), null, null) > 0
        if (deleted) return true
      }
      val file = File(item.filePath)
      file.exists() && file.delete()
    } catch (e: Throwable) {
      DiagnosticLogger.error(LogCategory.IO, "ViewportRecorder", "Failed to delete ${item.fileName}: ${e.message}", throwable = e)
      false
    }
  }

  fun renameRecording(context: Context, item: RecordedItem, newName: String): Boolean {
    return try {
      val cleanBase = newName.trim().replace("[^a-zA-Z0-9_\\-.]".toRegex(), "_")
      if (cleanBase.isBlank()) return false
      val ext = if (item.isVideo) ".mp4" else ".png"
      val sanitized = if (cleanBase.endsWith(ext, ignoreCase = true)) cleanBase else "$cleanBase$ext"

      if (item.contentUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val cv = ContentValues().apply {
          put(MediaStore.Video.Media.DISPLAY_NAME, sanitized)
        }
        val updated = context.contentResolver.update(Uri.parse(item.contentUri), cv, null, null) > 0
        if (updated) return true
      }

      val src = File(item.filePath)
      val dst = File(src.parentFile, sanitized)
      src.exists() && src.renameTo(dst)
    } catch (e: Throwable) {
      DiagnosticLogger.error(LogCategory.IO, "ViewportRecorder", "Failed to rename ${item.fileName}: ${e.message}", throwable = e)
      false
    }
  }
}
