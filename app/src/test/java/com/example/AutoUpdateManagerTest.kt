package com.example

import com.example.update.AutoUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoUpdateManagerTest {

  @Test
  fun parseVersionJson_parsesCompleteManifest() {
    val json = """
      {
        "package_name": "com.aistudio.in3dstudio.qpvlw",
        "version_name": "1.2.0",
        "version_code": 3,
        "apk_url": "https://github.com/mdraja031126/IN3D-Ultimate/releases/download/v1.2.0/IN3D-Ultimate-v1.2.0.apk",
        "apk_sha256": "abc123def456",
        "release_date": "2026-11-24",
        "release_notes": "New Features:\n- Fur Engine\nFixes:\n- Auto Update",
        "update_title": "NEW UPDATE AVAILABLE!",
        "update_description": "IN3D Ultimate v1.2.0 is ready.",
        "mandatory_update": true,
        "file_size_mb": 31.4
      }
    """.trimIndent()

    val info = AutoUpdateManager.parseVersionJson(json)
    assertNotNull(info)
    info!!
    assertEquals("com.aistudio.in3dstudio.qpvlw", info.packageName)
    assertEquals("1.2.0", info.versionName)
    assertEquals(3, info.versionCode)
    assertTrue(info.apkUrl.endsWith(".apk"))
    assertEquals("abc123def456", info.apkSha256)
    assertEquals("2026-11-24", info.releaseDate)
    assertTrue(info.releaseNotes.contains("Fur Engine"))
    assertTrue(info.mandatoryUpdate)
    assertEquals(31.4f, info.fileSizeMb, 0.01f)
  }

  @Test
  fun parseVersionJson_rejectsMissingOrZeroVersionCode() {
    assertNull(AutoUpdateManager.parseVersionJson("""{"version_name":"1.0","version_code":0}"""))
    assertNull(AutoUpdateManager.parseVersionJson("""not json"""))
  }

  @Test
  fun parseGitHubReleaseJson_extractsApkAssetAndVersion() {
    val payload = """
      {
        "tag_name": "v1.4.2",
        "name": "IN3D Ultimate v1.4.2",
        "published_at": "2026-11-24T12:00:00Z",
        "body": "Performance improvements and bug fixes.",
        "assets": [
          {
            "name": "checksums.txt",
            "size": 512,
            "browser_download_url": "https://example.com/checksums.txt"
          },
          {
            "name": "IN3D-Ultimate-release.apk",
            "size": 26214400,
            "browser_download_url": "https://example.com/IN3D-Ultimate-release.apk"
          }
        ]
      }
    """.trimIndent()

    val info = AutoUpdateManager.parseGitHubReleaseJson(payload)
    assertNotNull(info)
    info!!
    assertEquals("1.4.2", info.versionName)
    assertEquals(10402, info.versionCode)
    assertEquals("https://example.com/IN3D-Ultimate-release.apk", info.apkUrl)
    assertEquals("2026-11-24", info.releaseDate)
    assertEquals(25.0f, info.fileSizeMb, 0.05f)
  }

  @Test
  fun parseGitHubReleaseJson_returnsNullWithoutApkAsset() {
    val payload = """
      {
        "tag_name": "v2.0.0",
        "assets": [
          {
            "name": "source.zip",
            "size": 1000,
            "browser_download_url": "https://example.com/source.zip"
          }
        ]
      }
    """.trimIndent()

    assertNull(AutoUpdateManager.parseGitHubReleaseJson(payload))
  }

  @Test
  fun versionComparison_worksCorrectly() {
    assertTrue(AutoUpdateManager.isNewerVersion(remoteVersionCode = 2, installedVersionCode = 1))
    assertFalse(AutoUpdateManager.isNewerVersion(remoteVersionCode = 1, installedVersionCode = 1))
    assertFalse(AutoUpdateManager.isNewerVersion(remoteVersionCode = 1, installedVersionCode = 2))
    assertEquals(20305, AutoUpdateManager.deriveVersionCodeFromTag("v2.3.5"))
    assertEquals(105, AutoUpdateManager.deriveVersionCodeFromTag("1.5"))
  }
}
