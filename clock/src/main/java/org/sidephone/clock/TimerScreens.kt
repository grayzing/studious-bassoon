package org.sidephone.clock

import android.os.SystemClock
import android.view.View
import org.sidephone.ui.R
import org.sidephone.ui.Screen
import org.sidephone.ui.ScreenActivity
import org.sidephone.ui.SideKey

private fun now() = SystemClock.elapsedRealtime()

/** Setting the timer, and the timer itself once it has started. */
class TimerScreen(host: ScreenActivity) : Screen(host) {
  /** Null until a key is pressed. Until then the last timer is offered again. */
  private var typed: String? = null
  private val total get() = typed?.let(::typedTimer) ?: Clock.timer.total
  private val setting get() = !Clock.timer.running && !Clock.timer.paused

  override fun build(): View {
    val t = Clock.timer
    if (setting) {
      val s = typed?.let(::typedTimerText) ?: countdown(total)
      val digits = look.digits(s, 96).apply { if (total == 0L) setTextColor(look.muted) }
      return look.column(
        look.status(time = true), look.header("Timer", { back() }, backKey = if (total == 0L) "*" else null),
        look.big(host, digits, if (total == 0L) "Type 5 0 0 for 5 minutes" else "Rings at " + host.timeOfDay(System.currentTimeMillis() + total)),
        look.numberPad(::type, if (total == 0L) null else ::erase, if (total == 0L) null else "Start", ::start),
      )
    }
    val size = if (t.left(now()) >= 60 * MINUTE) 96 else 128
    val digits = look.digits("", size).live(200) { countdown(Clock.timer.left(now())) }
    val bar = if (t.running) look.bar(1, look.button(R.drawable.ic_plus, "1 min", "0", "Add 1 minute") { zero() }, look.button(R.drawable.ic_pause, "Pause", "5", main = true) { five() })
      else look.bar(1, look.button(null, "Reset", "0") { zero() }, look.button(R.drawable.ic_play, "Resume", "5", main = true) { five() })
    return look.column(look.status(time = true), look.header("Timer", { back() }), look.big(host, digits, if (t.paused) "Paused" else "Rings at " + host.timeOfDay(System.currentTimeMillis() + t.left(now()))), bar)
  }

  private fun type(d: Int) { val old = typed.orEmpty(); if (old.length < 6 && (old.isNotEmpty() || d > 0)) { typed = old + d; host.redraw() } }
  private fun erase() { typed = typed.orEmpty().dropLast(1); host.redraw() }
  private fun start() { val ms = total; if (ms > 0) { typed = null; Clock.setTimer(Timer(total = ms, end = now() + ms)); host.redraw() } }
  private fun five() { Clock.setTimer(Clock.timer.let { if (it.running) it.paused(now()) else it.resumed(now()) }); host.redraw() }
  private fun zero() { Clock.setTimer(Clock.timer.let { if (it.running) it.copy(end = it.end + MINUTE) else Timer(total = it.total) }); host.redraw() }

  override fun onKey(key: SideKey): Boolean {
    if (setting) when (key) {
      SideKey.STAR -> if (total == 0L) back() else erase()
      SideKey.POUND -> start()
      else -> type(key.digit!!)
    } else when (key) {
      SideKey.STAR -> back()
      SideKey.K0 -> zero()
      SideKey.K5 -> five()
      else -> return false
    }
    return true
  }
}

class WatchScreen(host: ScreenActivity) : PagedScreen<Pair<Int, Long>>(host) {
  /** Numbered, newest first. */
  override val items get() = Clock.watch.laps.mapIndexed { i, ms -> i + 1 to ms }.reversed()
  override val rows = 3

  override fun build(): View {
    fit()
    val w = Clock.watch
    val size = if (w.time(now()) >= 60 * MINUTE) 96 else 112
    val digits = look.digits("", size).live(100) { tenths(Clock.watch.time(now())) }
    // With a third button there is no room for icons.
    val more = pager()
    val main = look.button(if (more != null) null else if (w.running) R.drawable.ic_pause else R.drawable.ic_play, if (w.running) "Stop" else if (w.used) "Resume" else "Start", "5", main = true) { five() }
    val side = if (w.running) look.button(if (more != null) null else R.drawable.ic_flag, "Lap", "0") { zero() } else if (w.used) look.button(null, "Reset", "0") { zero() } else null
    val laps = if (items.isEmpty()) null else look.card(shown().map { (n, ms) -> look.row(80, null, "Lap $n", null, value = tenths(ms), onClick = null) })
    val middle = if (w.used && !w.running) look.big(host, digits, "Stopped") else look.big(host, digits, null as View?)
    return look.column(*listOfNotNull(look.status(time = true), look.header("Stopwatch", { back() }), middle, laps, look.bar(if (side == null) 0 else 1, *listOfNotNull(side, main, more).toTypedArray())).toTypedArray())
      .apply { keepScreenOn = w.running }
  }

  private fun five() { Clock.setWatch(Clock.watch.let { if (it.running) it.stopped(now()) else it.started(now()) }); host.redraw() }
  private fun zero() { page = 0; Clock.setWatch(Clock.watch.let { if (it.running) it.lap(now()) else Watch() }); host.redraw() }
  override fun open(item: Pair<Int, Long>) {}

  override fun onKey(key: SideKey): Boolean {
    when (key) {
      SideKey.K5 -> five()
      SideKey.K0 -> zero()
      else -> return super.onKey(key)
    }
    return true
  }
}
