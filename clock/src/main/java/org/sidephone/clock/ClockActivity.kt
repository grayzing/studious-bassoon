package org.sidephone.clock

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import org.sidephone.ui.FILL
import org.sidephone.ui.Look
import org.sidephone.ui.R
import org.sidephone.ui.Screen
import org.sidephone.ui.ScreenActivity
import org.sidephone.ui.SideKey
import org.sidephone.ui.WRAP
import org.sidephone.ui.px
import java.time.Instant
import java.time.ZoneId

class ClockActivity : ScreenActivity() {
  override val watched = listOf(Clock.changed)
  override fun first(): Screen { Clock.start(this); return MainScreen(this) }
  override fun onRootBack() = finish()

  /** Keeps "In 8 h 3 min" and the times in other cities right. */
  private val minute = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = refresh() }

  override fun onStart() {
    super.onStart()
    registerReceiver(minute, IntentFilter(Intent.ACTION_TIME_TICK).apply { addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
  }
  override fun onStop() { unregisterReceiver(minute); super.onStop() }

  override fun onResume() {
    super.onResume()
    Clock.schedule()
    if (Ringing.now != null) startActivity(RingActivity.intent(this))
  }
}

/** What still has to be allowed before alarms can ring, and where to allow it. */
class Missing(val text: String, val settings: Intent) {
  companion object {
    fun first(c: Context): Missing? {
      val app = Uri.parse("package:${c.packageName}")
      return when {
        !c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms() ->
          Missing("Alarms can’t ring yet. Allow them in Phone settings.", Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app))
        !c.getSystemService(NotificationManager::class.java).areNotificationsEnabled() ->
          Missing("Alarms can’t show yet. Allow them in Phone settings.", Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
        !Settings.canDrawOverlays(c) ->
          Missing("Alarms can’t pop up yet. Allow them in Phone settings.", Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app))
        else -> null
      }
    }
  }
}

/** Large digits. They keep their size at every system text size. */
fun Look.digits(s: CharSequence, size: Int): TextView = label(s, size, 500, grows = false).apply {
  setTextSize(TypedValue.COMPLEX_UNIT_PX, context.px(size).toFloat())
  letterSpacing = -0.03f
  fontFeatureSettings = "tnum"
}

fun Look.bigClock(c: Context, size: Int) = clock(size, 500, text, "h:mm", "H:mm").apply {
  setTextSize(TypedValue.COMPLEX_UNIT_PX, c.px(size).toFloat())
  letterSpacing = -0.03f
}

/** Digits in the middle of the room that is left, with a line under them. */
fun Look.big(c: Context, digits: View, sub: View?, under: View? = null) = LinearLayout(c).apply {
  orientation = LinearLayout.VERTICAL
  gravity = Gravity.CENTER
  addView(digits, LinearLayout.LayoutParams(WRAP, WRAP))
  if (sub != null) addView(sub, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = c.px(8); marginStart = c.px(24); marginEnd = c.px(24) })
  if (under != null) addView(under)
  layoutParams = LinearLayout.LayoutParams(FILL, 0, 1f)
}

fun Look.big(c: Context, digits: View, sub: String) = big(c, digits, label(sub, 28, color = muted))

/** Sets the text again and again while it is on screen. */
fun TextView.live(every: Long, words: () -> CharSequence): TextView = apply {
  val again = object : Runnable {
    override fun run() {
      words().let { if (it.toString() != text.toString()) text = it }
      postDelayed(this, every - SystemClock.uptimeMillis() % every)
    }
  }
  text = words()
  addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
    override fun onViewAttachedToWindow(v: View) = again.run()
    override fun onViewDetachedFromWindow(v: View) { removeCallbacks(again) }
  })
}

/** Keys 1 to 9, then erase, 0 and [confirm], as on the keypad. */
fun Look.numberPad(type: (Int) -> Unit, erase: (() -> Unit)?, confirm: String?, onConfirm: () -> Unit): View {
  fun digit(d: Int) = button(null, null, "$d", "Digit $d") { type(d) }
  return pad((1..9).map(::digit).chunked(3) + listOf(listOf(
    erase?.let { button(R.drawable.ic_erase, null, "*", "Erase") { it() } }, digit(0), confirm?.let { button(null, it, "#", main = true) { onConfirm() } },
  )))
}

class MainScreen(host: ScreenActivity) : Screen(host) {
  override fun build(): View {
    val c = host
    val top = LinearLayout(c).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(c.px(24), c.px(4), c.px(24), c.px(14))
      addView(look.bigClock(c, 96))
      addView(look.clock(28, 400, look.muted, "EEEE, MMMM d", "EEEE, MMMM d"))
    }
    fun ticking(words: () -> CharSequence) = look.label("", 25, 400, look.muted, grows = false).apply { fontFeatureSettings = "tnum" }.live(200, words)
    val timer = Clock.timer
    val watch = Clock.watch
    val now = SystemClock::elapsedRealtime
    val cities = Clock.cities.size
    fun row(i: Int, icon: Int, title: String, value: String?, live: TextView? = null) =
      look.row(84, look.icon(icon, 36), title, "$i", value = value, live = live) { open(i) }
    return look.column(
      look.status(time = false), top,
      look.card(listOf(
        row(1, R.drawable.ic_bell, "Alarms", nextAlarm()),
        row(2, R.drawable.ic_timer, "Timer", if (timer.paused) "Paused" else "Off".takeIf { !timer.running }, if (timer.running) ticking { countdown(Clock.timer.left(now())) + " left" } else null),
        row(3, R.drawable.ic_stopwatch, "Stopwatch", if (watch.running) null else if (watch.used) "Stopped" else "Off", if (watch.running) ticking { tenths(Clock.watch.time(now())).dropLast(2) } else null),
        row(4, R.drawable.ic_world, "World clock", if (cities == 0) "No cities" else if (cities == 1) "1 city" else "$cities cities"),
      )),
      look.gap(), look.bar(0, look.button(R.drawable.ic_plus, "New alarm", "0", main = true) { host.push(TimeScreen(host, null)) }),
    )
  }

  private fun nextAlarm(): String {
    if (Missing.first(host) != null) return "Set up"
    val at = Clock.next()?.next ?: return "Off"
    val soon = at - System.currentTimeMillis() < 24 * 60 * MINUTE
    return (if (soon) "" else dayName(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).dayOfWeek.value - 1, short = true) + " ") + host.timeOfDay(at)
  }

  private fun open(i: Int) = host.push(when (i) { 1 -> AlarmsScreen(host); 2 -> TimerScreen(host); 3 -> WatchScreen(host); else -> WorldScreen(host) })

  override fun onKey(key: SideKey): Boolean {
    when (key) {
      SideKey.K0 -> host.push(TimeScreen(host, null))
      SideKey.K1, SideKey.K2, SideKey.K3, SideKey.K4 -> open(key.digit!!)
      else -> return false
    }
    return true
  }
}
