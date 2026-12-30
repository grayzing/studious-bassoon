package org.sidephone.launcher

import android.content.Context
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import org.sidephone.ui.FILL
import org.sidephone.ui.Look
import org.sidephone.ui.R
import org.sidephone.ui.SideKey
import org.sidephone.ui.WRAP
import org.sidephone.ui.px

/** What is playing, with its buttons on 4, 5 and 6. The lock screen and the pull-down share it. */
fun Look.mediaCard(c: Context, m: Playing, lines: Int): View {
  val cover = ImageView(c).apply {
    background = round(key, 14)
    clipToOutline = true
    scaleType = if (m.art != null) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.CENTER
    if (m.art != null) setImageBitmap(m.art) else { setImageResource(R.drawable.ic_music); imageTintList = ColorStateList.valueOf(text) }
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
  }
  val words = LinearLayout(c).apply {
    orientation = LinearLayout.VERTICAL
    addView(label(m.title, 31, 600).apply { maxLines = lines })
    if (m.artist.isNotEmpty()) addView(label(m.artist, 25, 400, muted), LinearLayout.LayoutParams(FILL, WRAP).apply { topMargin = c.px(4) })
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
      m.previous?.let { button(R.drawable.ic_previous, null, "4", "Back", inCard = true, onClick = it) },
      button(if (m.playing) R.drawable.ic_pause else R.drawable.ic_play, null, "5", if (m.playing) "Pause" else "Play", inCard = true, onClick = m.toggle),
      m.next?.let { button(R.drawable.ic_next, null, "6", "Forward", inCard = true, onClick = it) },
    ).forEachIndexed { i, b -> addView(b, LinearLayout.LayoutParams(0, c.px(64), 1f).apply { if (i > 0) marginStart = c.px(10) }) }
  }
  return card(listOf(column(top, buttons)))
}

/** The keys on the card. Returns false if nothing is playing or [key] is not one of them. */
fun mediaKey(key: SideKey): Boolean {
  val m = Media.now ?: return false
  when (key) {
    SideKey.K4 -> m.previous?.invoke()
    SideKey.K5 -> m.toggle()
    SideKey.K6 -> m.next?.invoke()
    else -> return false
  }
  return true
}
