package com.saveapk.app

import android.app.Application
import android.content.ComponentCallbacks2
import com.saveapk.app.data.IconCache

class SaveApkApp : Application() {
  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    val cache = IconCache.getIfCreated() ?: return
    @Suppress("DEPRECATION")
    when {
      level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
        level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> cache.clear()
      level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> cache.trimToHalf()
    }
  }

  override fun onLowMemory() {
    super.onLowMemory()
    IconCache.getIfCreated()?.clear()
  }
}
