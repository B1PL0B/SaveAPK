package com.saveapk.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class IconCache(context: Context) {
  private val appContext = context.applicationContext
  private val pm = appContext.packageManager

  private val cache: LruCache<String, ImageBitmap>

  init {
    val maxBytes =
      (Runtime.getRuntime().maxMemory() / 32L).toInt().coerceIn(2 * 1024 * 1024, 12 * 1024 * 1024)
    cache =
      object : LruCache<String, ImageBitmap>(maxBytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
          return (value.width * value.height * 4).coerceAtLeast(1)
        }
      }
  }

  fun getCached(key: String): ImageBitmap? = cache.get(key)

  fun getCachedInstalledIcon(packageName: String): ImageBitmap? = cache.get("pkg:$packageName")

  fun put(key: String, bitmap: ImageBitmap) {
    cache.put(key, bitmap)
  }

  suspend fun getInstalledIcon(packageName: String, targetPx: Int): ImageBitmap? {
    val key = "pkg:$packageName"
    cache.get(key)?.let { return it }
    return withContext(Dispatchers.IO) {
      cache.get(key)?.let { return@withContext it }
      val drawable =
        runCatching { pm.getApplicationIcon(packageName) }.getOrNull() ?: return@withContext null
      val img = drawableToImageBitmap(drawable, targetPx)
      cache.put(key, img)
      img
    }
  }

  fun drawableToImageBitmap(drawable: Drawable, targetPx: Int): ImageBitmap {
    val size = targetPx.coerceIn(48, 144)
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
      val bmp = drawable.bitmap
      if (bmp.width == size && bmp.height == size) {
        return bmp.asImageBitmap()
      }
    }
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(canvas)
    return bitmap.asImageBitmap()
  }

  fun trimToHalf() {
    cache.trimToSize(cache.maxSize() / 2)
  }

  fun clear() {
    cache.evictAll()
  }

  companion object {
    @Volatile private var instance: IconCache? = null

    fun getIfCreated(): IconCache? = instance

    fun get(context: Context): IconCache =
      instance ?: synchronized(this) { instance ?: IconCache(context).also { instance = it } }
  }
}
