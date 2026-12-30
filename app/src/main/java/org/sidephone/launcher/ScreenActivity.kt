package org.sidephone.launcher

import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import kotlin.math.abs

/** One screen of the launcher. It is rebuilt whenever something it shows changes. */
abstract class Screen(val host: ScreenActivity) {
  val look by lazy { Look(host) }
  abstract fun build(): View
  /** Returns true if the key was used. */
  abstract fun onKey(key: SideKey): Boolean
  /** For screens that take letters. Returns true if they were used. */
  open fun onLetters(letters: String): Boolean = false
  /** A swipe up or down does the same as 9 or 7. */
  open val pagesBySwipe = false
  fun back() = host.pop()
}

/** Shows a stack of [Screen]s and sends them keypad presses. */
abstract class ScreenActivity : Activity() {
  private val stack = ArrayDeque<Screen>()
  val top: Screen get() = stack.last()
  private var touching = false
  private var stale = false
  private var startY = 0f
  private var swiped = false
  private val held = mutableSetOf<Int>()
  private val onChange: () -> Unit = { refresh() }

  abstract fun first(): Screen

  override fun onCreate(state: Bundle?) {
    super.onCreate(state)
    // Keeps the keyboard app from taking SYM, Shift, Enter and Erase. No screen here has a text field.
    window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
    window.setDecorFitsSystemWindows(false)
    Apps.start(this)
    stack += first()
    render()
  }

  override fun onStart() {
    super.onStart()
    Apps.changed.add(onChange)
    Notes.changed.add(onChange)
    Media.changed.add(onChange)
  }

  override fun onStop() {
    Apps.changed.remove(onChange)
    Notes.changed.remove(onChange)
    Media.changed.remove(onChange)
    super.onStop()
  }

  override fun onResume() {
    super.onResume()
    refresh()
  }

  override fun onWindowFocusChanged(focused: Boolean) {
    super.onWindowFocusChanged(focused)
    if (!focused) { held.clear(); touching = false }
    if (focused) window.insetsController?.run {
      systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      hide(WindowInsets.Type.systemBars())
    }
  }

  fun push(s: Screen) { stack += s; render() }
  fun pop() { if (stack.size > 1) { stack.removeLast(); render() } else onRootBack() }
  fun popAll() { while (stack.size > 1) stack.removeLast(); render() }
  open fun onRootBack() {}
  /** A swipe down from the top edge. */
  open fun onPull() {}

  /** Rows must not move under a finger or a held key, so a refresh waits for both. */
  fun refresh() { if (touching || held.isNotEmpty()) stale = true else render() }
  /** Redraws at once, for a change the person just made. */
  fun redraw() = render()
  private fun settle() { if (stale && !touching && held.isEmpty()) render() }

  private fun render() {
    stale = false
    setContentView(top.build())
  }

  override fun dispatchTouchEvent(e: MotionEvent): Boolean {
    if (e.actionMasked == MotionEvent.ACTION_DOWN) { touching = true; startY = e.y; swiped = false }
    if (e.actionMasked == MotionEvent.ACTION_MOVE && !swiped && abs(e.y - startY) > px(60)) {
      val down = e.y > startY
      val act: (() -> Unit)? = when {
        down && startY < px(60) -> ::onPull
        top.pagesBySwipe -> { { top.onKey(if (down) SideKey.K7 else SideKey.K9) } }
        else -> null
      }
      if (act != null) {
        swiped = true
        // The row under the finger must not open.
        val cancel = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
        act()
      }
    }
    val used = swiped || super.dispatchTouchEvent(e)
    if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
      touching = false
      // Let the click land first.
      window.decorView.post { settle() }
    }
    return used
  }

  override fun dispatchKeyEvent(e: KeyEvent): Boolean {
    val key = SideKey.from(e.keyCode) ?: return super.dispatchKeyEvent(e)
    if (e.action == KeyEvent.ACTION_UP) { held -= e.keyCode; settle(); return true }
    if (e.action != KeyEvent.ACTION_DOWN) return true
    // Only paging repeats while a key is held.
    if (e.repeatCount > 0 && key != SideKey.K7 && key != SideKey.K9) return true
    held += e.keyCode
    val letters = qwertyLetters(e.keyCode)
    if (letters == null || !top.onLetters(letters)) top.onKey(key)
    return true
  }

  @Deprecated("Deprecated in Java")
  override fun onBackPressed() = pop()
}
