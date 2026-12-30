package org.sidephone.launcher

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import org.sidephone.ui.px

/**
 * Spots one downward swipe. Android watches the top edge too, and cancels the touch after about
 * 40 px, so this has to decide before then. A swipe that is cut off on its way down also counts.
 */
class PullSwipe(private val distance: Float) {
  private var from = 0f
  private var done = true

  /** True once per swipe, when it has gone far enough. */
  fun pulled(action: Int, y: Float): Boolean {
    when (action) {
      MotionEvent.ACTION_DOWN -> { from = y; done = false }
      MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL -> if (!done) {
        val enough = if (action == MotionEvent.ACTION_CANCEL) distance / 2 else distance
        if (y - from >= enough) { done = true; return true }
        if (action == MotionEvent.ACTION_CANCEL) done = true
      }
      MotionEvent.ACTION_UP -> done = true
    }
    return false
  }
}

/** The thin strip along the top that catches a swipe down inside other apps. */
class Strip(private val c: Context, private val type: Int) {
  private var view: View? = null

  @SuppressLint("ClickableViewAccessibility", "InternalInsetResource", "DiscouragedApi")
  fun set(on: Boolean) {
    val windows = c.getSystemService(WindowManager::class.java)
    if (on == (view != null)) return
    if (!on) { runCatching { windows.removeView(view) }; view = null; return }
    val status = c.resources.getIdentifier("status_bar_height", "dimen", "android").let { if (it != 0) c.resources.getDimensionPixelSize(it) else 0 }
    val v = View(c)
    val swipe = PullSwipe(c.px(20).toFloat())
    v.setOnTouchListener { _, e -> if (swipe.pulled(e.actionMasked, e.rawY)) PanelActivity.open(c); true }
    // Above the status bar the strip needs no extra height. Below it, it has to reach a little further down.
    val height = if (type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) status else status + c.px(14)
    val p = WindowManager.LayoutParams(
      WindowManager.LayoutParams.MATCH_PARENT, height, type,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
      PixelFormat.TRANSLUCENT,
    )
    p.gravity = Gravity.TOP
    if (runCatching { windows.addView(v, p) }.isSuccess) view = v
  }
}

/**
 * Only here because an accessibility overlay is the one kind that sits above Android's status bar.
 * It asks for no events and can't read the screen (see res/xml/top_edge.xml).
 */
class TopEdge : AccessibilityService() {
  private val strip by lazy { Strip(this, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) }

  override fun onServiceConnected() { service = this; update(); Notes.refreshStrip() }
  override fun onUnbind(intent: android.content.Intent?): Boolean { strip.set(false); service = null; Notes.refreshStrip(); return super.onUnbind(intent) }
  override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
  override fun onInterrupt() {}
  private fun update() = strip.set(Prefs(this).pullDown && Owner.canReplaceShade(this))

  companion object {
    private var service: TopEdge? = null
    val running get() = service != null
    fun refresh() { service?.update() }
    fun isOn(c: Context) = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
      .split(':').any { ComponentName.unflattenFromString(it) == ComponentName(c, TopEdge::class.java) }
  }
}
