package org.sidephone.launcher

import android.app.KeyguardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * Shown on top of Android's lock screen. It protects nothing itself: Unlock always hands over to
 * Android's own PIN screen, and the phone stays locked until that is passed.
 */
class LockActivity : ScreenActivity() {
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

  private val onMedia: () -> Unit = { refresh() }
  override fun onStart() { super.onStart(); Media.changed.add(onMedia) }
  override fun onStop() { Media.changed.remove(onMedia); super.onStop() }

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
  private fun leave() { if (!moveTaskToBack(true)) finish() }

  fun camera() {
    val secure = getSystemService(KeyguardManager::class.java).isKeyguardLocked
    runCatching { startActivity(Intent(if (secure) MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE else MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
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
    Media.now?.let { views += mediaCard(look, it, lines = if (notes.isEmpty()) 2 else 1); if (notes.isNotEmpty()) views += look.space(10) }
    if (notes.isNotEmpty()) views += look.card(notes.mapIndexed { i, n -> look.noteRow(c, n, "${i + 1}", show) { open(n) } })
    views += look.bar(1, look.button(R.drawable.ic_camera, null, "0", "Camera") { c.camera() }, look.button(R.drawable.ic_unlock, "Unlock", "#", main = true) { c.unlock() })
    return FrameLayout(c).apply {
      // The window itself is see-through, so this has to be solid.
      setBackgroundColor(c.getColor(R.color.background))
      c.photo?.let { addView(ImageView(c).apply { setImageBitmap(it); scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(FILL, FILL)) }
      addView(look.column(*views.toTypedArray()), FrameLayout.LayoutParams(FILL, FILL))
    }
  }

  private fun mediaCard(look: Look, m: Playing, lines: Int): View {
    val c = lock
    val cover = ImageView(c).apply {
      background = look.round(look.key, 14)
      clipToOutline = true
      scaleType = if (m.art != null) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.CENTER
      if (m.art != null) setImageBitmap(m.art) else { setImageResource(R.drawable.ic_music); imageTintList = ColorStateList.valueOf(look.text) }
      importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    val words = LinearLayout(c).apply {
      orientation = LinearLayout.VERTICAL
      addView(look.label(m.title, 31, 600).apply { maxLines = lines })
      if (m.artist.isNotEmpty()) addView(look.label(m.artist, 25, 400, look.muted), LinearLayout.LayoutParams(FILL, WRAP).apply { topMargin = c.px(4) })
    }
    val top = LinearLayout(c).apply {
      gravity = Gravity.CENTER_VERTICAL
      setPadding(c.px(16), c.px(14), c.px(18), c.px(12))
      addView(cover, LinearLayout.LayoutParams(c.px(76), c.px(76)))
      addView(words, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = c.px(16) })
    }
    val buttons = LinearLayout(c).apply {
      setPadding(c.px(12), 0, c.px(12), c.px(12))
      listOfNotNull(
        m.previous?.let { look.button(R.drawable.ic_previous, null, "4", "Back", inCard = true, onClick = it) },
        look.button(if (m.playing) R.drawable.ic_pause else R.drawable.ic_play, null, "5", if (m.playing) "Pause" else "Play", inCard = true, onClick = m.toggle),
        m.next?.let { look.button(R.drawable.ic_next, null, "6", "Forward", inCard = true, onClick = it) },
      ).forEachIndexed { i, b -> addView(b, LinearLayout.LayoutParams(0, c.px(64), 1f).apply { if (i > 0) marginStart = c.px(10) }) }
    }
    return look.card(listOf(look.column(top, buttons)))
  }

  private fun open(n: Note) = lock.unlock { Notes.open(n) }

  override fun onKey(key: SideKey): Boolean {
    when (key) {
      SideKey.K0 -> lock.camera()
      SideKey.K1, SideKey.K2 -> shown().getOrNull(key.digit!! - 1)?.let(::open)
      SideKey.K4 -> Media.now?.previous?.invoke()
      SideKey.K5 -> Media.now?.toggle?.invoke()
      SideKey.K6 -> Media.now?.next?.invoke()
      SideKey.POUND -> lock.unlock()
      else -> return false
    }
    return true
  }
}
