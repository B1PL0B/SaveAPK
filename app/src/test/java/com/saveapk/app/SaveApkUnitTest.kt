package com.saveapk.app

import com.saveapk.app.data.InstalledAppItem
import com.saveapk.app.data.SortOption
import com.saveapk.app.data.ThemeMode
import com.saveapk.app.util.FileNames
import com.saveapk.app.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveApkUnitTest {

  @Test
  fun sanitizeName_removesForbiddenCharsAndFallsBackToPackage() {
    assertEquals("My App", FileNames.sanitizeName("My/\\:*?\"<>| App..", "com.test.app"))
    assertEquals("com.test.app", FileNames.sanitizeName("///:::**...", "com.test.app"))
    assertEquals("com.test.app", FileNames.sanitizeName(null, "com.test.app"))
  }

  @Test
  fun buildBackupFileName_respectsKeepOldVersionsAndSplitFlag() {
    assertEquals(
      "SaveAPK_1.2.3.apk",
      FileNames.buildBackupFileName(
        appName = "SaveAPK",
        packageName = "com.saveapk.app",
        versionName = "1.2.3",
        keepOldVersions = true,
        isSplitApk = false,
      ),
    )
    assertEquals(
      "SaveAPK.apk",
      FileNames.buildBackupFileName(
        appName = "SaveAPK",
        packageName = "com.saveapk.app",
        versionName = "1.2.3",
        keepOldVersions = false,
        isSplitApk = false,
      ),
    )
    assertEquals(
      "BundleApp_com.bundle.app_2.0.apks",
      FileNames.buildBackupFileName(
        appName = "BundleApp",
        packageName = "com.bundle.app",
        versionName = "2.0",
        keepOldVersions = true,
        isSplitApk = true,
        needsPackageDisambiguation = true,
      ),
    )
  }

  @Test
  fun formatters_formatSizeAndVersion() {
    assertEquals("0 KB", Formatters.formatSize(0L))
    assertEquals("512 KB", Formatters.formatSize(512L * 1024L))
    assertEquals("2.5 MB", Formatters.formatSize((2.5 * 1024 * 1024).toLong()))
    assertEquals("v1.0.4", Formatters.formatVersion("1.0.4"))
    assertEquals("v2.0", Formatters.formatVersion("v2.0"))
    assertEquals("v?", Formatters.formatVersion(""))
  }

  @Test
  fun systemAppFiltering_hidesOnlyUnmodifiedSystemApps() {
    val userApp =
      InstalledAppItem("com.user", "User", "1.0", 1L, 100L, 100L, false, false, false, emptyList())
    val unmodifiedSystem =
      InstalledAppItem("com.sys", "Sys", "1.0", 1L, 100L, 100L, true, false, false, emptyList())
    val updatedSystem =
      InstalledAppItem("com.sys.upd", "SysUpd", "1.1", 2L, 100L, 100L, true, true, false, emptyList())

    assertFalse(userApp.isUnmodifiedSystemApp)
    assertTrue(unmodifiedSystem.isUnmodifiedSystemApp)
    assertFalse(updatedSystem.isUnmodifiedSystemApp)
  }

  @Test
  fun enumParsers_defaultSafely() {
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))
    assertEquals(ThemeMode.DARK, ThemeMode.fromKey("dark"))
    assertEquals(SortOption.NAME_ASC, SortOption.fromKey("unknown"))
    assertEquals(SortOption.SIZE_DESC, SortOption.fromKey("size_desc"))
  }
}
