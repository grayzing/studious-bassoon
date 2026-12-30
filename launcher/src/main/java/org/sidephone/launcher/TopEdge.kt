package org.sidephone.launcher

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import org.sidephone.ui.FILL
import org.sidephone.ui.Look
import org.sidephone.ui.R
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

/**
 * The suite's status line, drawn over Android's in other apps. It is solid, so Android's can't be seen
 * behind it. It follows Android's: gone in full screen, and on our own screens, which have their own.
 */
class TopBar(c: Context) : FrameLayout(c) {
  private var shown = false
    set(on) { field = on; getChildAt(0)?.visibility = if (on) VISIBLE else INVISIBLE }

  init { fill() }

  private fun fill() {
    removeAllViews()
    addView(Look(context).status(time = true).apply { setBackgroundColor(context.getColor(R.color.background)) }, LayoutParams(FILL, FILL))
    getChildAt(0).visibility = if (shown) VISIBLE else INVISIBLE
  }

  /**
   * Android only tells windows below its status bar whether that is showing, and this one is above.
   * So an unseen 1 px window below it does the watching.
   */
  val watcher = object : View(c) {
    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
      shown = insets.isVisible(WindowInsets.Type.statusBars())
      return super.onApplyWindowInsets(insets)
    }
  }

  // The app's, not the service's. Android puts every window of an accessibility service above the status bar.
  private val windows = c.applicationContext.getSystemService(WindowManager::class.java)
  private var place: WindowManager.LayoutParams? = null

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    place = WindowManager.LayoutParams(
      1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
      PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }
    runCatching { windows.addView(watcher, place) }
  }

  /**
   * Settings, Phone and some others hide every app's floating windows, and Android then stops updating
   * the watcher. Moving it makes Android answer with the current state, hidden or not.
   */
  private val ask = Runnable {
    val p = place ?: return@Runnable
    p.x = 1 - p.x
    runCatching { windows.updateViewLayout(watcher, p) }
  }

  /** Asks at once, and again when the change of screen has settled. */
  fun check() {
    removeCallbacks(ask)
    ask.run()
    postDelayed(ask, 400)
  }

  override fun onDetachedFromWindow() {
    removeCallbacks(ask)
    place = null
    runCatching { windows.removeViewImmediate(watcher) }
    super.onDetachedFromWindow()
  }

  /** Light or dark may have changed. */
  override fun onConfigurationChanged(new: Configuration) { super.onConfigurationChanged(new); fill() }
}

/** The thin strip along the top that catches a swipe down inside other apps. */
class Strip(private val c: Context, private val type: Int) {
  private var view: View? = null

  /** Another screen has opened. */
  fun check() { (view as? TopBar)?.check() }

  @SuppressLint("ClickableViewAccessibility", "InternalInsetResource", "DiscouragedApi")
  fun set(on: Boolean) {
    val windows = c.getSystemService(WindowManager::class.java)
    if (on == (view != null)) return
    if (!on) { runCatching { windows.removeView(view) }; view = null; return }
    val status = c.resources.getIdentifier("status_bar_height", "dimen", "android").let { if (it != 0) c.resources.getDimensionPixelSize(it) else 0 }
    // Only the strip above the status bar can cover it.
    val v = if (type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) TopBar(c) else View(c)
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
 * It is only told that a screen has opened, and can't read what is on it (see res/xml/top_edge.xml).
 */
class TopEdge : AccessibilityService() {
  private val strip by lazy { Strip(this, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) }

  override fun onServiceConnected() { service = this; update(); Notes.refreshStrip() }
  override fun onUnbind(intent: android.content.Intent?): Boolean { strip.set(false); service = null; Notes.refreshStrip(); return super.onUnbind(intent) }
  override fun onAccessibilityEvent(e: AccessibilityEvent?) = strip.check()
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
