package org.sidephone.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import java.io.File
import kotlin.math.max
import kotlin.math.pow

/** The lock screen photo. It is cropped to the screen and darkened only as far as the clock needs. */
object Wallpaper {
  private fun file(context: Context) = File(context.filesDir, "wallpaper.jpg")

  fun exists(context: Context) = file(context).exists()
  fun load(context: Context): Bitmap? = if (exists(context)) BitmapFactory.decodeFile(file(context).path) else null
  fun remove(context: Context) { file(context).delete() }

  /** Slow. Call it off the main thread. */
  fun save(context: Context, uri: Uri, width: Int, height: Int) {
    val source = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
      d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
      val scale = max(width.toFloat() / info.size.width, height.toFloat() / info.size.height)
      if (scale < 1) d.setTargetSize(max(width, (info.size.width * scale).toInt()), max(height, (info.size.height * scale).toInt()))
    }
    val out = prepare(source, width, height)
    val temp = File(context.filesDir, "wallpaper.tmp")
    temp.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    check(temp.renameTo(file(context)))
  }

  fun prepare(source: Bitmap, width: Int, height: Int): Bitmap {
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawColor(Color.BLACK)
    val scale = max(width.toFloat() / source.width, height.toFloat() / source.height)
    val matrix = Matrix().apply {
      setScale(scale, scale)
      postTranslate((width - source.width * scale) / 2, (height - source.height * scale) / 2)
    }
    canvas.drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
    // The clock, date and status line are in the top 55%.
    val rows = height * 55 / 100
    val pixels = IntArray(width * rows)
    out.getPixels(pixels, 0, width, 0, 0, width, rows)
    val sample = IntArray(pixels.size / 7) { pixels[it * 7] }
    canvas.drawColor(Color.argb((dimFor(sample) * 255).toInt(), 0, 0, 0))
    return out
  }

  /** How much black to lay over [pixels] so that 95% of them give light text a contrast of 4.5:1. */
  fun dimFor(pixels: IntArray): Float {
    if (pixels.isEmpty()) return 0f
    var dim = 0f
    while (dim < 0.8f) {
      val keep = 1 - dim
      val tooBright = pixels.count { luminance(Color.red(it) * keep, Color.green(it) * keep, Color.blue(it) * keep) > MAX_LUMINANCE }
      if (tooBright <= pixels.size / 20) return dim
      dim += 0.05f
    }
    return dim
  }

  private const val MAX_LUMINANCE = 0.149f // (luminance of #EDEDF0 + 0.05) / 4.5 - 0.05

  private fun luminance(r: Float, g: Float, b: Float) = 0.2126f * linear(r) + 0.7152f * linear(g) + 0.0722f * linear(b)
  private fun linear(c: Float): Float { val s = c / 255f; return if (s <= 0.04045f) s / 12.92f else ((s + 0.055f) / 1.055f).pow(2.4f) }
}
