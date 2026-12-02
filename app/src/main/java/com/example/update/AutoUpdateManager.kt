package com.example.update

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.diagnostics.DiagnosticLogger
import com.example.diagnostics.LogCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
  val packageName: String,
  val versionName: String,
  val versionCode: Int,
  val apkUrl: String,
  val apkSha256: String,
  val releaseDate: String,
  val releaseNotes: String,
  val updateTitle: String,
  val updateDescription: String,
  val mandatoryUpdate: Boolean,
  val fileSizeMb: Float = 24.5f
)

data class UpdateDownloadState(
  val isDownloading: Boolean = false,
  val progress: Float = 0f, // 0..1
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = 1L,
  val downloadSpeedKbps: Float = 0f,
  val errorMessage: String? = null,
  val isCompleted: Boolean = false,
  val downloadedFile: File? = null,
  val needsInstallPermission: Boolean = false
)

data class UpdateCheckState(
  val isChecking: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
  val isUpToDate: Boolean = false,
  val updateServerUrl: String = AutoUpdateManager.DEFAULT_VERSION_JSON_URL
)

enum class InstallTriggerResult {
  LAUNCHED,
  NEEDS_PERMISSION,
  FAILED
}

object AutoUpdateManager {
  private const val TAG = "AutoUpdateManager"
  private const val PREFS_NAME = "in3d_auto_update_prefs"
  private const val KEY_AUTO_CHECK = "auto_check_enabled"
  private const val KEY_WIFI_ONLY = "wifi_only_download"
  private const val KEY_SERVER_URL = "update_server_url"
  private const val KEY_SKIPPED_VERSION_CODE = "skipped_version_code"
  private const val KEY_LAST_CHECK_TS = "last_check_ts"

  const val DEFAULT_VERSION_JSON_URL =
    "https://raw.githubusercontent.com/mdraja031126/IN3D-Ultimate/main/version.json"
  private const val GITHUB_LATEST_RELEASE_API =
    "https://api.github.com/repos/mdraja031126/IN3D-Ultimate/releases/latest"

  private val client = OkHttpClient.Builder()
    .connectTimeout(12, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .followRedirects(true)
    .followSslRedirects(true)
    .build()

  private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
  val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

  private val _downloadState = MutableStateFlow(UpdateDownloadState())
  val downloadState: StateFlow<UpdateDownloadState> = _downloadState.asStateFlow()

  private val _checkState = MutableStateFlow(UpdateCheckState())
  val checkState: StateFlow<UpdateCheckState> = _checkState.asStateFlow()

  private val _autoCheckEnabled = MutableStateFlow(true)
  val autoCheckEnabled: StateFlow<Boolean> = _autoCheckEnabled.asStateFlow()

  private val _wifiOnlyDownload = MutableStateFlow(false)
  val wifiOnlyDownload: StateFlow<Boolean> = _wifiOnlyDownload.asStateFlow()

  private val _lastCheckTimestamp = MutableStateFlow(0L)
  val lastCheckTimestamp: StateFlow<Long> = _lastCheckTimestamp.asStateFlow()

  private var downloadCall: okhttp3.Call? = null
  private var prefsLoaded = false

  fun loadPreferences(context: Context) {
    if (prefsLoaded) return
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    _autoCheckEnabled.value = prefs.getBoolean(KEY_AUTO_CHECK, true)
    _wifiOnlyDownload.value = prefs.getBoolean(KEY_WIFI_ONLY, false)
    _lastCheckTimestamp.value = prefs.getLong(KEY_LAST_CHECK_TS, 0L)
    val savedUrl = prefs.getString(KEY_SERVER_URL, DEFAULT_VERSION_JSON_URL)
      ?.takeIf { it.isNotBlank() } ?: DEFAULT_VERSION_JSON_URL
    _checkState.value = _checkState.value.copy(updateServerUrl = savedUrl)
    prefsLoaded = true
  }

  fun setUpdateServerUrl(context: Context, url: String) {
    val clean = url.trim().ifBlank { DEFAULT_VERSION_JSON_URL }
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_SERVER_URL, clean)
      .apply()
    _checkState.value = _checkState.value.copy(updateServerUrl = clean, errorMessage = null)
  }

  fun resetUpdateServerUrl(context: Context) {
    setUpdateServerUrl(context, DEFAULT_VERSION_JSON_URL)
  }

  suspend fun checkForUpdates(
    context: Context,
    customUrl: String? = null,
    forceShow: Boolean = false
  ): AppUpdateInfo? = withContext(Dispatchers.IO) {
    loadPreferences(context)
    val appContext = context.applicationContext
    val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val now = System.currentTimeMillis()
    _lastCheckTimestamp.value = now
    prefs.edit().putLong(KEY_LAST_CHECK_TS, now).apply()

    val targetUrl = customUrl.takeIf { !it.isNullOrBlank() } ?: _checkState.value.updateServerUrl
    _checkState.value = _checkState.value.copy(
      isChecking = true,
      errorMessage = null,
      statusMessage = "Checking $targetUrl...",
      isUpToDate = false
    )

    try {
      val primaryResult = fetchVersionManifest(targetUrl)
      var info = primaryResult.first
      var lastError = primaryResult.second

      // Fallback to GitHub Releases API if default raw version.json returned 404/error
      if (info == null && targetUrl == DEFAULT_VERSION_JSON_URL) {
        val ghResult = fetchGitHubLatestRelease(GITHUB_LATEST_RELEASE_API)
        if (ghResult.first != null) {
          info = ghResult.first
          lastError = null
        } else if (lastError == null) {
          lastError = ghResult.second
        }
      }

      if (info == null) {
        val errMsg = lastError ?: "Unable to reach update server."
        DiagnosticLogger.warn(LogCategory.NETWORK, TAG, "Update check failed: $errMsg")
        _checkState.value = _checkState.value.copy(
          isChecking = false,
          isUpToDate = false,
          statusMessage = null,
          errorMessage = errMsg
        )
        return@withContext null
      }

      val installedCode = BuildConfig.VERSION_CODE
      val skippedCode = prefs.getInt(KEY_SKIPPED_VERSION_CODE, -1)
      DiagnosticLogger.info(
        LogCategory.NETWORK,
        TAG,
        "Installed versionCode: $installedCode, Remote versionCode: ${info.versionCode} (${info.versionName})"
      )

      val hasNewer = isNewerVersion(info.versionCode, installedCode)
      val shouldPresent = hasNewer && (forceShow || info.versionCode != skippedCode || info.mandatoryUpdate)
      if (shouldPresent) {
        _availableUpdate.value = info
        _checkState.value = _checkState.value.copy(
          isChecking = false,
          isUpToDate = false,
          statusMessage = "Update v${info.versionName} (Build ${info.versionCode}) available!",
          errorMessage = null
        )
        return@withContext info
      }

      _checkState.value = _checkState.value.copy(
        isChecking = false,
        isUpToDate = !hasNewer,
        statusMessage = if (hasNewer) {
          "Update v${info.versionName} (Build ${info.versionCode}) available (deferred)."
        } else {
          "You are on the latest version (v${BuildConfig.VERSION_NAME} • Build $installedCode)."
        },
        errorMessage = null
      )
      return@withContext null
    } catch (e: Throwable) {
      val msg = e.message ?: "Network error while checking updates."
      DiagnosticLogger.error(LogCategory.NETWORK, TAG, "Failed to check for updates: $msg", throwable = e)
      _checkState.value = _checkState.value.copy(
        isChecking = false,
        isUpToDate = false,
        statusMessage = null,
        errorMessage = msg
      )
      return@withContext null
    }
  }

  private fun fetchVersionManifest(url: String): Pair<AppUpdateInfo?, String?> {
    if (!url.startsWith("http://") && !url.startsWith("https://")) {
      return null to "Invalid update URL scheme (must start with https:// or http://)."
    }
    return try {
      val request = Request.Builder()
        .url(url)
        .header("Accept", "application/json")
        .cacheControl(CacheControl.FORCE_NETWORK)
        .build()
      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          return null to "Update server returned HTTP ${response.code} for manifest."
        }
        val body = response.body?.string() ?: return null to "Empty response from update server."
        val parsed = parseVersionJson(body)
        if (parsed == null) null to "Invalid version.json format." else parsed to null
      }
    } catch (e: Throwable) {
      null to "Connection error: ${e.message ?: e::class.java.simpleName}"
    }
  }

  private fun fetchGitHubLatestRelease(apiUrl: String): Pair<AppUpdateInfo?, String?> {
    return try {
      val request = Request.Builder()
        .url(apiUrl)
        .header("Accept", "application/vnd.github+json")
        .cacheControl(CacheControl.FORCE_NETWORK)
        .build()
      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          return null to "GitHub Releases returned HTTP ${response.code}."
        }
        val body = response.body?.string() ?: return null to "Empty GitHub release payload."
        val parsed = parseGitHubReleaseJson(body)
        if (parsed == null) null to "No downloadable APK asset found in latest release." else parsed to null
      }
    } catch (e: Throwable) {
      null to "GitHub connection failed: ${e.message ?: e::class.java.simpleName}"
    }
  }

  fun startDownloadingUpdate(context: Context, updateInfo: AppUpdateInfo) {
    if (_downloadState.value.isDownloading) return
    val appContext = context.applicationContext

    if (updateInfo.apkUrl.isBlank() ||
      (!updateInfo.apkUrl.startsWith("http://") && !updateInfo.apkUrl.startsWith("https://"))
    ) {
      _downloadState.value = UpdateDownloadState(
        isDownloading = false,
        errorMessage = "No valid APK download URL provided in release manifest."
      )
      return
    }

    if (_wifiOnlyDownload.value && !isOnWifi(appContext)) {
      _downloadState.value = UpdateDownloadState(
        isDownloading = false,
        errorMessage = "Wi-Fi Only mode is enabled. Connect to Wi-Fi or disable Wi-Fi Only to download."
      )
      return
    }

    CoroutineScope(Dispatchers.IO).launch {
      val downloadsDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        ?: appContext.filesDir
      if (!downloadsDir.exists()) downloadsDir.mkdirs()
      val safeVersion = updateInfo.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
      val apkFile = File(downloadsDir, "IN3D_Ultimate_$safeVersion.apk")

      try {
        val fallbackTotal = (updateInfo.fileSizeMb.coerceAtLeast(1f) * 1024f * 1024f).toLong()
        _downloadState.value = UpdateDownloadState(
          isDownloading = true,
          progress = 0f,
          downloadedBytes = 0L,
          totalBytes = fallbackTotal
        )
        if (apkFile.exists()) apkFile.delete()

        val request = Request.Builder()
          .url(updateInfo.apkUrl)
          .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
          .build()
        val call = client.newCall(request)
        downloadCall = call

        call.execute().use { response ->
          if (!response.isSuccessful) {
            throw IllegalStateException("Download failed with HTTP ${response.code}")
          }
          val body = response.body ?: throw IllegalStateException("Empty APK download response")
          val headerLength = body.contentLength()
          val totalSize = if (headerLength > 0L) headerLength else fallbackTotal

          body.byteStream().use { input ->
            FileOutputStream(apkFile).use { output ->
              val buffer = ByteArray(16384)
              var bytesRead: Int
              var totalRead = 0L
              val startTime = System.currentTimeMillis()
              var lastEmitTime = 0L

              while (input.read(buffer).also { bytesRead = it } != -1) {
                output.write(buffer, 0, bytesRead)
                totalRead += bytesRead
                val now = System.currentTimeMillis()
                if (now - lastEmitTime >= 100L || totalRead >= totalSize) {
                  lastEmitTime = now
                  val elapsedSec = (now - startTime).coerceAtLeast(1L) / 1000f
                  val speed = (totalRead / 1024f) / elapsedSec
                  val effectiveTotal = totalSize.coerceAtLeast(totalRead).coerceAtLeast(1L)
                  val progress = (totalRead.toFloat() / effectiveTotal.toFloat()).coerceIn(0f, 1f)
                  _downloadState.value = UpdateDownloadState(
                    isDownloading = true,
                    progress = progress,
                    downloadedBytes = totalRead,
                    totalBytes = effectiveTotal,
                    downloadSpeedKbps = speed
                  )
                }
              }
              output.flush()
            }
          }
        }

        if (!isValidApkFile(apkFile)) {
          apkFile.delete()
          _downloadState.value = UpdateDownloadState(
            isDownloading = false,
            errorMessage = "Downloaded file is not a valid Android APK package."
          )
          return@launch
        }

        if (updateInfo.apkSha256.isNotBlank()) {
          val calculatedHash = computeSha256(apkFile)
          if (!calculatedHash.equals(updateInfo.apkSha256.trim(), ignoreCase = true)) {
            apkFile.delete()
            DiagnosticLogger.error(
              LogCategory.IO,
              TAG,
              "APK checksum mismatch! Expected: ${updateInfo.apkSha256}, Got: $calculatedHash"
            )
            _downloadState.value = UpdateDownloadState(
              isDownloading = false,
              errorMessage = "APK checksum verification failed. Please retry download."
            )
            return@launch
          }
        }

        val installRes = withContext(Dispatchers.Main) {
          triggerInstall(appContext, apkFile)
        }

        _downloadState.value = UpdateDownloadState(
          isDownloading = false,
          isCompleted = true,
          progress = 1f,
          downloadedBytes = apkFile.length(),
          totalBytes = apkFile.length().coerceAtLeast(1L),
          downloadedFile = apkFile,
          needsInstallPermission = installRes == InstallTriggerResult.NEEDS_PERMISSION,
          errorMessage = if (installRes == InstallTriggerResult.FAILED) {
            "Could not launch Android package installer automatically. Tap Install Update."
          } else null
        )
        DiagnosticLogger.info(LogCategory.IO, TAG, "APK ready for install: ${apkFile.absolutePath}")
      } catch (e: Throwable) {
        if (apkFile.exists()) apkFile.delete()
        if (e is kotlinx.coroutines.CancellationException) {
          _downloadState.value = UpdateDownloadState(isDownloading = false)
        } else {
          DiagnosticLogger.error(LogCategory.IO, TAG, "Update download failed: ${e.message}", throwable = e)
          _downloadState.value = UpdateDownloadState(
            isDownloading = false,
            errorMessage = e.message ?: "Network interruption during download."
          )
        }
      } finally {
        downloadCall = null
      }
    }
  }

  fun installLocalApkUri(context: Context, uri: Uri) {
    val appContext = context.applicationContext
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val downloadsDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
          ?: appContext.filesDir
        if (!downloadsDir.exists()) downloadsDir.mkdirs()
        val destFile = File(downloadsDir, "IN3D_Ultimate_Local_Update.apk")
        if (destFile.exists()) destFile.delete()

        appContext.contentResolver.openInputStream(uri)?.use { input ->
          FileOutputStream(destFile).use { output ->
            input.copyTo(output, bufferSize = 16384)
            output.flush()
          }
        } ?: throw IllegalStateException("Could not open selected APK file.")

        if (!isValidApkFile(destFile)) {
          destFile.delete()
          _downloadState.value = UpdateDownloadState(
            isDownloading = false,
            errorMessage = "Selected file is not a valid .apk package."
          )
          return@launch
        }

        val installRes = withContext(Dispatchers.Main) {
          triggerInstall(appContext, destFile)
        }
        _downloadState.value = UpdateDownloadState(
          isDownloading = false,
          isCompleted = true,
          progress = 1f,
          downloadedBytes = destFile.length(),
          totalBytes = destFile.length().coerceAtLeast(1L),
          downloadedFile = destFile,
          needsInstallPermission = installRes == InstallTriggerResult.NEEDS_PERMISSION
        )
      } catch (e: Throwable) {
        _downloadState.value = UpdateDownloadState(
          isDownloading = false,
          errorMessage = e.message ?: "Failed to stage local APK update."
        )
      }
    }
  }

  fun cancelDownload() {
    try {
      downloadCall?.cancel()
    } catch (_: Throwable) {}
    _downloadState.value = UpdateDownloadState(isDownloading = false)
  }

  fun deferUpdate(context: Context) {
    val cur = _availableUpdate.value
    if (cur != null) {
      context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putInt(KEY_SKIPPED_VERSION_CODE, cur.versionCode)
        .apply()
    }
    _availableUpdate.value = null
  }

  fun dismissUpdate() {
    _availableUpdate.value = null
  }

  fun canInstallPackages(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(true)
    } else true
  }

  fun openInstallPermissionSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      runCatching { context.startActivity(intent) }
    }
  }

  fun triggerInstall(context: Context, apkFile: File): InstallTriggerResult {
    if (!apkFile.exists() || apkFile.length() == 0L) {
      return InstallTriggerResult.FAILED
    }

    if (!canInstallPackages(context)) {
      _downloadState.value = _downloadState.value.copy(needsInstallPermission = true)
      openInstallPermissionSettings(context)
      return InstallTriggerResult.NEEDS_PERMISSION
    }

    return try {
      val uri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
      } else {
        Uri.fromFile(apkFile)
      }

      val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      _downloadState.value = _downloadState.value.copy(needsInstallPermission = false)
      DiagnosticLogger.info(LogCategory.IO, TAG, "Launched Android package installer for ${apkFile.name}")
      InstallTriggerResult.LAUNCHED
    } catch (e: Throwable) {
      DiagnosticLogger.error(LogCategory.IO, TAG, "Failed to launch installer: ${e.message}", throwable = e)
      InstallTriggerResult.FAILED
    }
  }

  private fun isOnWifi(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
      caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
  }

  private fun isValidApkFile(file: File): Boolean {
    if (!file.exists() || file.length() < 128L) return false
    return runCatching {
      file.inputStream().use { input ->
        val b0 = input.read()
        val b1 = input.read()
        // APK files are ZIP archives starting with 'PK' (0x50, 0x4B)
        b0 == 0x50 && b1 == 0x4B
      }
    }.getOrDefault(false)
  }

  private fun computeSha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
      val buffer = ByteArray(16384)
      var read: Int
      while (input.read(buffer).also { read = it } != -1) {
        digest.update(buffer, 0, read)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  fun setAutoCheck(context: Context? = null, enabled: Boolean) {
    _autoCheckEnabled.value = enabled
    context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      ?.edit()?.putBoolean(KEY_AUTO_CHECK, enabled)?.apply()
  }

  fun setWifiOnly(context: Context? = null, wifiOnly: Boolean) {
    _wifiOnlyDownload.value = wifiOnly
    context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      ?.edit()?.putBoolean(KEY_WIFI_ONLY, wifiOnly)?.apply()
  }

  fun isNewerVersion(remoteVersionCode: Int, installedVersionCode: Int = BuildConfig.VERSION_CODE): Boolean {
    return remoteVersionCode > installedVersionCode
  }

  fun deriveVersionCodeFromTag(tag: String): Int {
    val cleanTag = tag.removePrefix("v").removePrefix("V").trim()
    val parts = cleanTag.split(".").mapNotNull { seg ->
      seg.takeWhile(Char::isDigit).toIntOrNull()
    }
    return when {
      parts.size >= 3 -> parts[0] * 10000 + parts[1] * 100 + parts[2]
      parts.size == 2 -> parts[0] * 100 + parts[1]
      parts.size == 1 -> parts[0]
      else -> 1
    }
  }

  fun parseVersionJson(jsonStr: String): AppUpdateInfo? {
    return runCatching {
      val root = SimpleJsonReader(jsonStr).parseValue() as? Map<*, *> ?: return null
      val verName = (root["version_name"] as? String)?.takeIf { it.isNotBlank() } ?: "1.0.0"
      val verCode = (root["version_code"] as? Number)?.toInt() ?: 0
      if (verCode <= 0) return null
      AppUpdateInfo(
        packageName = (root["package_name"] as? String)?.takeIf { it.isNotBlank() } ?: BuildConfig.APPLICATION_ID,
        versionName = verName,
        versionCode = verCode,
        apkUrl = (root["apk_url"] as? String) ?: "",
        apkSha256 = (root["apk_sha256"] as? String) ?: "",
        releaseDate = (root["release_date"] as? String)?.takeIf { it.isNotBlank() } ?: "2026-11-24",
        releaseNotes = (root["release_notes"] as? String)?.takeIf { it.isNotBlank() }
          ?: "Performance enhancements & 3D stability updates.",
        updateTitle = (root["update_title"] as? String)?.takeIf { it.isNotBlank() }
          ?: "NEW UPDATE AVAILABLE!",
        updateDescription = (root["update_description"] as? String)?.takeIf { it.isNotBlank() }
          ?: "Upgrade to the latest IN3D Ultimate release.",
        mandatoryUpdate = (root["mandatory_update"] as? Boolean) ?: false,
        fileSizeMb = (root["file_size_mb"] as? Number)?.toFloat() ?: 24.5f
      )
    }.getOrNull()
  }

  fun parseGitHubReleaseJson(jsonStr: String): AppUpdateInfo? {
    return runCatching {
      val root = SimpleJsonReader(jsonStr).parseValue() as? Map<*, *> ?: return null
      val tag = ((root["tag_name"] as? String) ?: "").removePrefix("v").removePrefix("V").trim()
      if (tag.isBlank()) return null

      val derivedCode = deriveVersionCodeFromTag(tag)
      val assets = root["assets"] as? List<*>
      var apkUrl = ""
      var sizeMb = 24.5f
      if (assets != null) {
        for (item in assets) {
          val asset = item as? Map<*, *> ?: continue
          val name = (asset["name"] as? String) ?: ""
          if (name.endsWith(".apk", ignoreCase = true)) {
            apkUrl = (asset["browser_download_url"] as? String) ?: ""
            val bytes = (asset["size"] as? Number)?.toLong() ?: 0L
            if (bytes > 0L) sizeMb = bytes / (1024f * 1024f)
            break
          }
        }
      }
      if (apkUrl.isBlank()) return null

      val published = ((root["published_at"] as? String) ?: "2026-11-24").take(10)
      val notes = ((root["body"] as? String)?.takeIf { it.isNotBlank() }) ?: "Latest GitHub release update."
      val releaseName = ((root["name"] as? String)?.takeIf { it.isNotBlank() }) ?: "IN3D Ultimate v$tag"
      AppUpdateInfo(
        packageName = BuildConfig.APPLICATION_ID,
        versionName = tag,
        versionCode = derivedCode,
        apkUrl = apkUrl,
        apkSha256 = "",
        releaseDate = published,
        releaseNotes = notes,
        updateTitle = "NEW UPDATE AVAILABLE!",
        updateDescription = releaseName,
        mandatoryUpdate = false,
        fileSizeMb = sizeMb
      )
    }.getOrNull()
  }

  private class SimpleJsonReader(private val src: String) {
    private var pos = 0

    fun parseValue(): Any? {
      skipWhitespace()
      if (pos >= src.length) return null
      return when (val ch = src[pos]) {
        '{' -> parseObject()
        '[' -> parseArray()
        '"' -> parseString()
        't', 'f' -> parseBoolean()
        'n' -> parseNull()
        '-', in '0'..'9' -> parseNumber()
        else -> throw IllegalArgumentException("Unexpected JSON char '$ch' at $pos")
      }
    }

    private fun parseObject(): Map<String, Any?> {
      pos++ // '{'
      val map = LinkedHashMap<String, Any?>()
      skipWhitespace()
      if (pos < src.length && src[pos] == '}') {
        pos++
        return map
      }
      while (pos < src.length) {
        skipWhitespace()
        if (pos >= src.length || src[pos] != '"') break
        val key = parseString()
        skipWhitespace()
        if (pos >= src.length || src[pos] != ':') {
          throw IllegalArgumentException("Expected ':' at $pos")
        }
        pos++ // ':'
        val value = parseValue()
        map[key] = value
        skipWhitespace()
        if (pos < src.length && src[pos] == ',') {
          pos++
        } else if (pos < src.length && src[pos] == '}') {
          pos++
          break
        } else {
          break
        }
      }
      return map
    }

    private fun parseArray(): List<Any?> {
      pos++ // '['
      val list = ArrayList<Any?>()
      skipWhitespace()
      if (pos < src.length && src[pos] == ']') {
        pos++
        return list
      }
      while (pos < src.length) {
        list.add(parseValue())
        skipWhitespace()
        if (pos < src.length && src[pos] == ',') {
          pos++
        } else if (pos < src.length && src[pos] == ']') {
          pos++
          break
        } else {
          break
        }
      }
      return list
    }

    private fun parseString(): String {
      pos++ // '"'
      val sb = StringBuilder()
      while (pos < src.length) {
        val c = src[pos++]
        when (c) {
          '"' -> return sb.toString()
          '\\' -> {
            if (pos >= src.length) break
            when (val esc = src[pos++]) {
              '"', '\\', '/' -> sb.append(esc)
              'b' -> sb.append('\b')
              'f' -> sb.append('\u000C')
              'n' -> sb.append('\n')
              'r' -> sb.append('\r')
              't' -> sb.append('\t')
              'u' -> {
                if (pos + 4 <= src.length) {
                  val hex = src.substring(pos, pos + 4)
                  sb.append(hex.toInt(16).toChar())
                  pos += 4
                }
              }
              else -> sb.append(esc)
            }
          }
          else -> sb.append(c)
        }
      }
      return sb.toString()
    }

    private fun parseNumber(): Number {
      val start = pos
      if (pos < src.length && src[pos] == '-') pos++
      var isFloat = false
      while (pos < src.length) {
        val c = src[pos]
        if (c in '0'..'9') {
          pos++
        } else if (c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
          if (c == '-' && pos > start && src[pos - 1] != 'e' && src[pos - 1] != 'E') break
          isFloat = true
          pos++
        } else {
          break
        }
      }
      val token = src.substring(start, pos)
      return if (isFloat) token.toDouble() else token.toLong()
    }

    private fun parseBoolean(): Boolean {
      return if (src.startsWith("true", pos)) {
        pos += 4
        true
      } else if (src.startsWith("false", pos)) {
        pos += 5
        false
      } else {
        throw IllegalArgumentException("Invalid boolean at $pos")
      }
    }

    private fun parseNull(): Any? {
      if (src.startsWith("null", pos)) {
        pos += 4
        return null
      }
      throw IllegalArgumentException("Invalid null at $pos")
    }

    private fun skipWhitespace() {
      while (pos < src.length && src[pos].isWhitespace()) pos++
    }
  }
}
