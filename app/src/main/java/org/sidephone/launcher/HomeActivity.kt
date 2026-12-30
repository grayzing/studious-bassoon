package org.sidephone.launcher

import android.content.Context
import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout

class HomeActivity : ScreenActivity() {
  override fun first(): Screen = HomeScreen(this)

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    // The Home key always goes back to the start of the list.
    popAll()
    (top as HomeScreen).toStart()
  }

  override fun onResume() {
    super.onResume()
    Owner.apply(this)
    Owner.applyKiosk(this)
    Notes.refreshStrip()
  }

  override fun onPull() = PanelActivity.open(this)
}

fun Look.appIcon(c: Context, app: App): View =
  if (app.icon == null) icon(R.drawable.ic_grid, 46)
  else ImageView(c).apply { setImageDrawable(app.icon); layoutParams = LinearLayout.LayoutParams(c.px(46), c.px(46)) }

/** Every app, A to Z, five at a time. */
class HomeScreen(host: ScreenActivity) : Screen(host) {
  override val pagesBySwipe = true
  private var page = 0
  private val pages get() = maxOf(1, (Apps.all.size + ROWS - 1) / ROWS)
  private fun shown() = Apps.all.drop(page * ROWS).take(ROWS)

  fun toStart() { page = 0; host.refresh() }
  private fun turn(by: Int) { page = (page + by).coerceIn(0, pages - 1); host.redraw() }

  override fun build(): View {
    page = page.coerceIn(0, pages - 1)
    val c = host
    val top = LinearLayout(c).apply {
      gravity = Gravity.CENTER_VERTICAL
      setPadding(c.px(24), 0, c.px(24), c.px(8))
      addView(look.clock(64, 500, look.text, "h:mm", "H:mm").apply { letterSpacing = -0.03f })
      addView(look.clock(28, 400, look.muted, "EEE, MMM d", "EEE, MMM d").apply { gravity = Gravity.END }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = c.px(12) })
      layoutParams = LinearLayout.LayoutParams(FILL, c.px(88))
    }
    val rows = shown().mapIndexed { i, app ->
      val n = Notes.countFor(app.pkg)
      look.row(82, look.appIcon(c, app), app.label, "${i + 1}", end = if (n > 0) look.count(n) else null, bold = n > 0) { open(app) }
    }
    val buttons = listOfNotNull(
      look.button(R.drawable.ic_search, "Find", "0") { host.push(FindScreen(host)) },
      // Three buttons at most. In the middle of the list, 7 or a swipe goes back up.
      if (page < pages - 1) look.button(R.drawable.ic_down, null, "9", "More apps") { turn(1) }
      else if (page > 0) look.button(R.drawable.ic_up, null, "7", "Earlier apps") { turn(-1) } else null,
      look.button(R.drawable.ic_bell, null, "#", "Notifications and controls") { PanelActivity.open(host) },
    )
    return look.column(look.status(time = false), top, look.card(rows), look.gap(), look.bar(0, *buttons.toTypedArray()))
  }

  private fun open(app: App) = host.openApp(app)

  override fun onKey(key: SideKey): Boolean {
    when (key) {
      SideKey.K0 -> host.push(FindScreen(host))
      SideKey.K7 -> turn(-1)
      SideKey.K9 -> turn(1)
      SideKey.POUND -> PanelActivity.open(host)
      else -> open(shown().getOrNull((key.digit ?: return false) - 1) ?: return false)
    }
    return true
  }

  private companion object { const val ROWS = 5 }
}

/** Android's Settings row opens the launcher's settings, which has Phone settings on 6. */
fun ScreenActivity.openApp(app: App) {
  if (app.pkg == "com.android.settings") push(SettingsScreen(this)) else Apps.open(this, app)
}

/** Finds an app by the keys of its name. */
class FindScreen(host: ScreenActivity) : Screen(host) {
  private val typed = mutableListOf<String>()
  private fun results() = if (typed.isEmpty()) emptyList() else findBy(Apps.all, typed) { it.label }

  override fun build(): View {
    val c = host
    val name = if (typed.isEmpty()) "Find an app" else typed.joinToString(" ") { k -> (k.firstOrNull { it.isDigit() } ?: k.first().uppercaseChar()).toString() }
    val erase = if (typed.isEmpty()) null else look.button(R.drawable.ic_erase, null, "*", "Erase", height = 52) { erase() }
    val found = results().take(3)
    val rows = found.mapIndexed { i, app ->
      look.row(80, look.appIcon(c, app), app.label, if (i == 0) "#" else null, lit = i == 0, bold = i == 0) { open(app) }
    }
    val middle: View = when {
      rows.isNotEmpty() -> look.card(rows)
      typed.isEmpty() -> look.para("Press the keys that spell its name. For Messages, press 6\u00a03\u00a07.")
      else -> look.para("No app matches. Erase a key to try again.")
    }
    val pad = (0..2).map { r ->
      LinearLayout(c).apply {
        setPadding(c.px(12), 0, c.px(12), 0)
        for (i in 0..2) {
          val d = r * 3 + i + 1
          val letters = lettersFor(d).drop(1).uppercase()
          addView(look.button(null, letters.ifEmpty { null }, "$d", letters.ifEmpty { "1" }) { type(lettersFor(d)) }.apply { setPadding(0, 0, 0, 0) },
            LinearLayout.LayoutParams(0, c.px(64), 1f).apply { if (i > 0) marginStart = c.px(10) })
        }
        layoutParams = LinearLayout.LayoutParams(FILL, WRAP).apply { bottomMargin = c.px(if (r < 2) 10 else 12) }
      }
    }
    return look.column(look.status(time = true), look.header(name, { back() }, erase, if (typed.isEmpty()) "*" else null), look.space(8), middle, look.gap(), *pad.toTypedArray())
  }

  private fun type(letters: String) { typed += letters; host.redraw() }
  private fun erase() { typed.removeLastOrNull(); host.redraw() }
  private fun open(app: App) { host.popAll(); host.openApp(app) }

  override fun onLetters(letters: String): Boolean { type(letters); return true }

  override fun onKey(key: SideKey): Boolean {
    when (key) {
      SideKey.STAR -> if (typed.isEmpty()) back() else erase()
      SideKey.POUND -> results().firstOrNull()?.let(::open)
      else -> type(lettersFor(key.digit!!))
    }
    return true
  }
}
