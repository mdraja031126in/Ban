package com.example.rigging

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.animation.AnimProp
import com.example.animation.InterpolationMode
import com.example.animation.TimelineController
import com.example.engine.SceneObject
import com.example.model3d.Vec3
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

enum class MouthPhoneme(val label: String, val jawTarget: Float, val mouthWide: Float) {
  SILENT("Silent", 0.0f, 0.0f),
  AA("AA (Open)", 0.92f, 0.25f),
  EE("EE (Wide)", 0.35f, 0.88f),
  OO("OO (Round)", 0.58f, -0.45f),
  BMP("B/M/P (Closed)", 0.05f, 0.05f),
  FV("F/V (Lip)", 0.22f, 0.42f)
}

data class PhonemeFrame(
  val timeSec: Float,
  val phoneme: MouthPhoneme,
  val jawWeight: Float,
  val mouthWidth: Float,
  val amplitude: Float,
  val headNodDeg: Float = 0f,
  val eyeBlinkWeight: Float = 0f
)

/**
 * Real-time Voice & Audio Lip-Sync Studio Engine:
 * - Captures microphone audio via AudioRecord (only when RECORD_AUDIO permission is granted)
 * - Analyzes imported WAV/PCM buffers by RMS energy & zero-crossing frequency into phonemes
 * - Bakes synchronized jaw, facial shape key, blink, and micro head-nod keyframes onto TimelineController
 */
class VoiceLipSyncEngine {
  var isRecordingMic by mutableStateOf(false)
  var currentAmplitude by mutableFloatStateOf(0f)
  var currentPhoneme by mutableStateOf(MouthPhoneme.SILENT)
  var activeStatus by mutableStateOf("Ready for voice capture or audio import")
  val recordedFrames = mutableStateListOf<PhonemeFrame>()

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var recordJob: Job? = null
  private val recordedSamples = mutableListOf<Short>()
  private var capturedSampleRate = 16000

  @SuppressLint("MissingPermission")
  fun startMicCapture(sampleRate: Int = 16000): Boolean {
    if (isRecordingMic) return true
    val minBuf = AudioRecord.getMinBufferSize(
      sampleRate,
      AudioFormat.CHANNEL_IN_MONO,
      AudioFormat.ENCODING_PCM_16BIT
    ).coerceAtLeast(2048)

    val recorder = try {
      AudioRecord(
        MediaRecorder.AudioSource.MIC,
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        minBuf * 2
      )
    } catch (t: Throwable) {
      activeStatus = "Microphone unavailable: ${t.message}"
      return false
    }

    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
      recorder.release()
      activeStatus = "Microphone initialization failed"
      return false
    }

    capturedSampleRate = sampleRate
    recordedSamples.clear()
    recordedFrames.clear()
    isRecordingMic = true
    activeStatus = "Listening... speak clearly"

    recordJob = scope.launch {
      val chunk = ShortArray(minBuf / 2)
      var elapsed = 0f
      try {
        recorder.startRecording()
        while (isActive && isRecordingMic) {
          val read = recorder.read(chunk, 0, chunk.size)
          if (read > 0) {
            val slice = chunk.copyOf(read)
            synchronized(recordedSamples) {
              for (s in slice) recordedSamples.add(s)
            }
            val frame = classifyPcmWindow(slice, read, sampleRate, elapsed)
            elapsed += read.toFloat() / sampleRate.toFloat()
            currentAmplitude = frame.amplitude
            currentPhoneme = frame.phoneme
            recordedFrames.add(frame)
          }
        }
      } catch (t: Throwable) {
        activeStatus = "Audio capture stopped: ${t.message}"
      } finally {
        runCatching { recorder.stop() }
        runCatching { recorder.release() }
        isRecordingMic = false
      }
    }
    return true
  }

  fun stopMicCapture(): List<PhonemeFrame> {
    isRecordingMic = false
    recordJob?.cancel()
    recordJob = null
    currentAmplitude = 0f
    activeStatus = "Captured ${recordedFrames.size} voice phoneme frames"
    return recordedFrames.toList()
  }

  fun analyzeAudioFile(file: File): List<PhonemeFrame> {
    if (!file.exists()) {
      activeStatus = "Audio file not found"
      return emptyList()
    }
    val bytes = runCatching { file.readBytes() }.getOrNull() ?: return emptyList()
    // Parse standard 16-bit PCM WAV header if present; otherwise treat raw bytes safely
    val (samples, sr) = parseWavOrPcm16(bytes)
    val frames = analyzePcmSamples(samples, sr)
    recordedFrames.clear()
    recordedFrames.addAll(frames)
    activeStatus = "Analyzed ${frames.size} lip-sync frames from ${file.name}"
    return frames
  }

  fun analyzePcmSamples(
    samples: ShortArray,
    sampleRate: Int = 16000,
    windowMs: Int = 33
  ): List<PhonemeFrame> {
    if (samples.isEmpty()) return emptyList()
    val windowSize = ((sampleRate * windowMs) / 1000).coerceIn(128, 4096)
    val out = mutableListOf<PhonemeFrame>()
    var idx = 0
    while (idx < samples.size) {
      val len = minOf(windowSize, samples.size - idx)
      val timeSec = idx.toFloat() / sampleRate.toFloat()
      val slice = ShortArray(len) { k -> samples[idx + k] }
      out.add(classifyPcmWindow(slice, len, sampleRate, timeSec))
      idx += windowSize
    }
    return out
  }

  private fun classifyPcmWindow(
    samples: ShortArray,
    count: Int,
    sampleRate: Int,
    timeSec: Float
  ): PhonemeFrame {
    if (count <= 1) return PhonemeFrame(timeSec, MouthPhoneme.SILENT, 0f, 0f, 0f)
    var sumSq = 0.0
    var zcr = 0
    var prev = samples[0].toInt()
    for (i in 0 until count) {
      val v = samples[i].toDouble() / 32768.0
      sumSq += v * v
      val cur = samples[i].toInt()
      if ((prev >= 0 && cur < 0) || (prev < 0 && cur >= 0)) zcr++
      prev = cur
    }
    val rms = sqrt(sumSq / count.toDouble()).toFloat()
    val amp = (rms * 4.5f).coerceIn(0f, 1f)
    val zeroCrossFreqHz = (zcr.toFloat() * sampleRate) / (2f * count)

    val phoneme = when {
      amp < 0.06f -> MouthPhoneme.SILENT
      amp < 0.16f && zeroCrossFreqHz < 650f -> MouthPhoneme.BMP
      zeroCrossFreqHz > 2400f -> MouthPhoneme.FV
      zeroCrossFreqHz > 1450f -> MouthPhoneme.EE
      zeroCrossFreqHz < 620f && amp > 0.25f -> MouthPhoneme.OO
      else -> MouthPhoneme.AA
    }

    val jawWeight = (phoneme.jawTarget * (0.4f + 0.6f * amp)).coerceIn(0f, 1f)
    val headNod = if (amp > 0.2f) sin(timeSec * 2f * PI.toFloat() * 1.4f) * (3.5f * amp) else 0f
    val blink = if (((timeSec * 10f).toInt() % 34) == 0) 0.9f else 0f
    return PhonemeFrame(
      timeSec = timeSec,
      phoneme = phoneme,
      jawWeight = jawWeight,
      mouthWidth = phoneme.mouthWide * amp,
      amplitude = amp,
      headNodDeg = headNod,
      eyeBlinkWeight = blink
    )
  }

  private fun parseWavOrPcm16(bytes: ByteArray): Pair<ShortArray, Int> {
    var offset = 0
    var sampleRate = 16000
    if (bytes.size >= 44 &&
      bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
      bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte()
    ) {
      sampleRate = ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int.coerceIn(8000, 48000)
      offset = 44
    }
    val remaining = ((bytes.size - offset) / 2).coerceAtLeast(0)
    val samples = ShortArray(remaining)
    val bb = ByteBuffer.wrap(bytes, offset, remaining * 2).order(ByteOrder.LITTLE_ENDIAN)
    for (i in 0 until remaining) {
      samples[i] = bb.short
    }
    return samples to sampleRate
  }

  fun bakePhonemesToTimeline(
    frames: List<PhonemeFrame>,
    timeline: TimelineController,
    targetObj: SceneObject?,
    armature: Armature?
  ): Int {
    if (frames.isEmpty()) return 0
    val fps = timeline.fps.coerceIn(12, 120)
    val startF = timeline.currentFrame.coerceAtLeast(1)
    var inserted = 0

    for (pf in frames) {
      val f = startF + (pf.timeSec * fps).toInt()
      if (armature != null) {
        if (armature.bones.any { it.id == "jaw" }) {
          timeline.getOrCreateBoneTrack("jaw", AnimProp.ROT_X).insert(f, pf.jawWeight * 28f, InterpolationMode.LINEAR)
          inserted++
        }
        if (armature.bones.any { it.id == "head" }) {
          timeline.getOrCreateBoneTrack("head", AnimProp.ROT_X).insert(f, pf.headNodDeg, InterpolationMode.BEZIER)
        }
        if (armature.bones.any { it.id == "eye_l" }) {
          timeline.getOrCreateBoneTrack("eye_l", AnimProp.ROT_X).insert(f, pf.eyeBlinkWeight * 12f, InterpolationMode.LINEAR)
        }
        if (armature.bones.any { it.id == "eye_r" }) {
          timeline.getOrCreateBoneTrack("eye_r", AnimProp.ROT_X).insert(f, pf.eyeBlinkWeight * 12f, InterpolationMode.LINEAR)
        }
      }
      if (targetObj != null && targetObj.shapeKeys.isNotEmpty()) {
        val objSkMap = timeline.shapeKeyTracks.getOrPut(targetObj.id) { mutableMapOf() }
        for (sk in targetObj.shapeKeys) {
          val n = sk.name.lowercase()
          when {
            n.contains("jaw") || n.contains("surpris") || n.contains("open") -> {
              objSkMap.getOrPut(sk.id) { com.example.animation.AnimationTrack(AnimProp.LOC_X) }
                .insert(f, pf.jawWeight, InterpolationMode.LINEAR)
              inserted++
            }
            n.contains("smile") || n.contains("wide") -> {
              objSkMap.getOrPut(sk.id) { com.example.animation.AnimationTrack(AnimProp.LOC_X) }
                .insert(f, pf.mouthWidth.coerceIn(0f, 1f), InterpolationMode.LINEAR)
            }
            n.contains("blink") -> {
              objSkMap.getOrPut(sk.id) { com.example.animation.AnimationTrack(AnimProp.LOC_X) }
                .insert(f, pf.eyeBlinkWeight, InterpolationMode.LINEAR)
            }
          }
        }
      }
    }
    val maxF = startF + ((frames.lastOrNull()?.timeSec ?: 0f) * fps).toInt() + 10
    if (maxF > timeline.endFrame) timeline.endFrame = maxF
    timeline.keyframeRevision++
    activeStatus = "Baked $inserted lip-sync keyframes onto timeline"
    return inserted
  }
}
