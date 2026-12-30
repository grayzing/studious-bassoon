package org.sidephone.launcher

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import org.sidephone.ui.FILL
import org.sidephone.ui.Look
import org.sidephone.ui.R
import org.sidephone.ui.Screen
import org.sidephone.ui.SideKey
import org.sidephone.ui.WRAP

/**
 * Shown on top of Android's lock screen. It protects nothing itself: Unlock always hands over to
 * Android's own PIN screen, and the phone stays locked until that is passed.
 */
class LockActivity : LauncherActivity() {
  var photo: Bitmap? = null
    private set

  override fun onCreate(state: Bundle?) {
    photo = Wallpaper.load(this)
    super.onCreate(state)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    photo = Wallpaper.load(this)
    unlocking(false)
    refresh()
  }

  override fun first(): Screen = LockScreen(this)

  override fun onResume() {
    super.onResume()
    Owner.allowHome(this, false)
  }

  override fun onStop() {
    Owner.allowHome(this, true)
    super.onStop()
  }

  private var unlocking = false

  /**
   * While Android's PIN screen covers this one, it turns see-through. Otherwise it would flash up
   * between the PIN being accepted and this activity stepping aside.
   */
  private fun unlocking(on: Boolean) {
    unlocking = on
    if (!on) window.decorView.alpha = 1f
  }

  override fun onWindowFocusChanged(focused: Boolean) {
    super.onWindowFocusChanged(focused)
    if (!focused && unlocking) window.decorView.alpha = 0f
  }

  /** [then] runs only once the phone is unlocked. */
  fun unlock(then: () -> Unit = {}) {
    val guard = getSystemService(KeyguardManager::class.java)
    if (!guard.isKeyguardLocked) { then(); leave(); return }
    unlocking(true)
    guard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
      override fun onDismissSucceeded() { then(); leave() }
      override fun onDismissCancelled() = unlocking(false)
      override fun onDismissError() = unlocking(false)
    })
  }

  /** Steps out of the way. Android may keep it loaded for next time, or close it. */
  private fun leave() {
    Owner.allowHome(this, true)
    if (!moveTaskToBack(true)) finish()
  }

  fun camera() {
    val secure = getSystemService(KeyguardManager::class.java).isKeyguardLocked
    runCatching { startActivity(Intent(if (secure) MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE else MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
  }

  companion object {
    /** Goes back on top if the phone is still locked. Returns true if it did. */
    fun coverAgain(c: Context): Boolean {
      if (!c.getSystemService(KeyguardManager::class.java).isKeyguardLocked || !Prefs(c).lock || !Owner.canLock(c)) return false
      c.startActivity(Intent(c, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
      return true
    }
  }
}

class LockScreen(private val lock: LockActivity) : Screen(lock) {
  private fun shown(): List<Note> {
    val show = Prefs(lock).show
    return if (show == Prefs.Show.NONE) emptyList() else Notes.all.filter { !it.ongoing && !it.secret && !it.media }.take(if (Media.now != null) 1 else 2)
  }

  override fun build(): View {
    val c = lock
    val look = Look(c, photo = c.photo != null)
    val show = Prefs(c).show
    val clock = LinearLayout(c).apply {
      orientation = LinearLayout.VERTICAL
      gravity = Gravity.CENTER
      addView(look.clock(if (Media.now != null && shown().isNotEmpty()) 120 else 148, 500, look.text, "h:mm", "H:mm").apply { letterSpacing = -0.035f }, LinearLayout.LayoutParams(WRAP, WRAP))
      addView(look.clock(28, 400, look.muted, "EEEE, MMMM d", "EEEE, MMMM d"), LinearLayout.LayoutParams(WRAP, WRAP))
      layoutParams = LinearLayout.LayoutParams(FILL, 0, 1f)
    }
    val views = mutableListOf<View>(look.status(time = false), clock)
    val notes = shown()
    Media.now?.let { views += look.mediaCard(c, it, lines = if (notes.isEmpty()) 2 else 1); if (notes.isNotEmpty()) views += look.space(10) }
    if (notes.isNotEmpty()) views += look.card(notes.mapIndexed { i, n -> look.noteRow(c, n, "${i + 1}", show) { open(n) } })
    views += look.bar(1, look.button(R.drawable.ic_camera, null, "0", "Camera") { c.camera() }, look.button(R.drawable.ic_unlock, "Unlock", "#", main = true) { c.unlock() })
    return FrameLayout(c).apply {
      // The window itself is see-through, so this has to be solid.
      setBackgroundColor(c.getColor(R.color.background))
      c.photo?.let { addView(ImageView(c).apply { setImageBitmap(it); scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(FILL, FILL)) }
      addView(look.column(*views.toTypedArray()), FrameLayout.LayoutParams(FILL, FILL))
    }
  }

  private fun open(n: Note) = lock.unlock { Notes.open(n) }

  override fun onKey(key: SideKey): Boolean {
    if (mediaKey(key)) return true
    when (key) {
      SideKey.K0 -> lock.camera()
      SideKey.K1, SideKey.K2 -> shown().getOrNull(key.digit!! - 1)?.let(::open)
      SideKey.POUND -> lock.unlock()
      else -> return false
    }
    return true
  }
}
