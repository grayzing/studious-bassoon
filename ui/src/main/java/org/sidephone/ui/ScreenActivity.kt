package org.sidephone.ui

import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import kotlin.math.abs

/** One screen of an app. It is rebuilt whenever something it shows changes. */
abstract class Screen(val host: ScreenActivity) {
  val look by lazy { Look(host) }
  abstract fun build(): View
  /** Returns true if the key was used. */
  abstract fun onKey(key: SideKey): Boolean
  /** For screens that take letters. Returns true if they were used. */
  open fun onLetters(letters: String): Boolean = false
  /** A swipe up or down does the same as 9 or 7. */
  open val pagesBySwipe = false
  /** True while a text field is open. The keyboard app then gets every key. */
  open val writes = false
  /** Another screen or app has taken this one's place. */
  open fun onHide() {}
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
  /** What the screens show. A change in any of these redraws the top one. */
  open val watched: List<Listeners> = emptyList()

  override fun onCreate(state: Bundle?) {
    super.onCreate(state)
    window.setDecorFitsSystemWindows(false)
    stack += first()
    render()
  }

  override fun onStart() {
    super.onStart()
    watched.forEach { it.add(onChange) }
  }

  override fun onStop() {
    watched.forEach { it.remove(onChange) }
    top.onHide()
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

  fun push(s: Screen) { top.onHide(); stack += s; render() }
  fun pop() { if (stack.size > 1) { top.onHide(); stack.removeLast(); render() } else onRootBack() }
  fun popAll() { top.onHide(); while (stack.size > 1) stack.removeLast(); render() }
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
    // Keeps the keyboard app from taking SYM, Shift, Enter and Erase outside text fields.
    if (top.writes) window.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM) else window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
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
    if (top.writes) return super.dispatchKeyEvent(e)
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
