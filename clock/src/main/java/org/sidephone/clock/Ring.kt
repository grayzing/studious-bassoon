package org.sidephone.clock

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import org.sidephone.ui.FILL
import org.sidephone.ui.Listeners
import org.sidephone.ui.R
import org.sidephone.ui.Screen
import org.sidephone.ui.ScreenActivity
import org.sidephone.ui.SideKey
import org.sidephone.ui.WRAP
import org.sidephone.ui.px

/** Something that is ringing: an alarm, or the timer if [alarm] is null. */
data class Ring(val alarm: Alarm?)

/** What is ringing now. Only the first one sounds and shows, and the next follows when it is stopped. */
object Ringing {
  var all: List<Ring> = emptyList()
    private set
  val now get() = all.firstOrNull()
  val changed = Listeners()

  fun add(r: Ring) { if (all.none { it.alarm?.id == r.alarm?.id }) set(all + r) }
  internal fun set(list: List<Ring>) { all = list; changed.fire() }
  private fun done(r: Ring) = set(all - r)

  fun stop() { now?.let(::done) }

  /** Nine minutes more for an alarm, one minute more for the timer. */
  fun later() {
    val r = now ?: return
    if (r.alarm != null) Clock.alarm(r.alarm.id)?.let { Clock.put(it.copy(snooze = System.currentTimeMillis() + SNOOZE)) }
    else Clock.setTimer(Clock.timer.copy(left = 0, end = SystemClock.elapsedRealtime() + MINUTE))
    done(r)
  }
}

/** Android calls this when an alarm or the timer is due. */
class Due : BroadcastReceiver() {
  override fun onReceive(c: Context, i: Intent) {
    Clock.start(c)
    if (i.getBooleanExtra("timer", false)) ringTimer(c) else ringAlarms(c)
  }
}

/** Android forgets alarms when it restarts, and alarms follow the phone's clock when that is changed. */
class Restore : BroadcastReceiver() {
  override fun onReceive(c: Context, i: Intent) {
    Clock.start(c)
    ringAlarms(c)
    ringTimer(c)
    if (i.action == Intent.ACTION_TIME_CHANGED || i.action == Intent.ACTION_TIMEZONE_CHANGED) Clock.replan(System.currentTimeMillis())
    else Clock.schedule()
  }
}

private fun ringAlarms(c: Context) {
  val (now, missed) = Clock.takeDue(System.currentTimeMillis())
  missed.forEach { Notices.missed(c, it) }
  if (now.isNotEmpty()) RingService.start(c, now.map { it.id }.toIntArray(), timer = false) else Clock.schedule()
}

private fun ringTimer(c: Context) {
  val t = Clock.timer
  if (!t.running || t.end > SystemClock.elapsedRealtime()) return
  Clock.setTimer(Timer(total = t.total))
  RingService.start(c, IntArray(0), timer = true)
}

object Notices {
  private const val RINGING = "ringing"
  private const val MISSED = "missed"

  private fun service(c: Context) = c.getSystemService(NotificationManager::class.java).apply {
    // The sound comes from RingService, so that it can go on until it is stopped.
    createNotificationChannel(NotificationChannel(RINGING, "Ringing", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC; setBypassDnd(true) })
    createNotificationChannel(NotificationChannel(MISSED, "Missed alarms", NotificationManager.IMPORTANCE_DEFAULT))
  }

  fun ringing(c: Context, r: Ring?): Notification {
    service(c)
    val open = PendingIntent.getActivity(c, 0, RingActivity.intent(c), PendingIntent.FLAG_IMMUTABLE)
    val title = r?.alarm?.let { it.name.ifEmpty { "Alarm" } } ?: "Timer"
    val text = r?.alarm?.let { c.timeOfDay(it.minutes) } ?: timerDone(Clock.timer.total)
    return Notification.Builder(c, RINGING).setSmallIcon(R.drawable.ic_bell).setContentTitle(title).setContentText(text)
      .setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true)
      .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
      .setContentIntent(open).setFullScreenIntent(open, true).build()
  }

  fun missed(c: Context, a: Alarm) {
    val open = PendingIntent.getActivity(c, 0, Intent(c, ClockActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    service(c).notify(100 + a.id, Notification.Builder(c, MISSED).setSmallIcon(R.drawable.ic_bell).setContentTitle("Missed alarm")
      .setContentText(listOf(c.timeOfDay(a.minutes), a.name).filter { it.isNotEmpty() }.joinToString(", ")).setContentIntent(open).setAutoCancel(true).build())
  }

  fun update(c: Context, r: Ring) = service(c).notify(RingService.NOTE, ringing(c, r))
}

/** Keeps the sound going and the ringing screen in front until everything has been stopped. */
class RingService : Service() {
  private val sound by lazy { Sound(this) }
  private val handler = Handler(Looper.getMainLooper())
  private var current: Ring? = null
  private val onChange: () -> Unit = ::follow

  /** Pressing the power button brings up the lock screen, which would cover this one. */
  private val screenOn = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = show() }

  override fun onCreate() {
    super.onCreate()
    Clock.start(this)
    Ringing.changed.add(onChange)
    registerReceiver(screenOn, IntentFilter(Intent.ACTION_SCREEN_ON))
  }

  override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
    // Has to come first: Android stops the app if this takes long.
    startForeground(NOTE, Notices.ringing(this, Ringing.now))
    i?.getIntArrayExtra("alarms")?.forEach { a -> Clock.alarm(a)?.let { Ringing.add(Ring(it)) } }
    if (i?.getBooleanExtra("timer", false) == true) Ringing.add(Ring(null))
    follow()
    // Starts again with the same alarms if Android had to end the app.
    return START_REDELIVER_INTENT
  }

  private fun follow() {
    val r = Ringing.now
    if (r == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return }
    if (r == current) return
    current = r
    Notices.update(this, r)
    sound.play(r.alarm?.sound.orEmpty())
    handler.removeCallbacksAndMessages(null)
    handler.postDelayed({ r.alarm?.let { Notices.missed(this, it) }; Ringing.stop() }, RINGS_FOR)
    show()
  }

  private fun show() { runCatching { startActivity(RingActivity.intent(this)) }.onFailure { Log.w("Clock", "Ringing screen", it) } }

  override fun onDestroy() {
    Ringing.changed.remove(onChange)
    unregisterReceiver(screenOn)
    handler.removeCallbacksAndMessages(null)
    sound.stop()
    awake?.let { if (it.isHeld) it.release() }
    awake = null
    super.onDestroy()
  }

  override fun onBind(i: Intent?): IBinder? = null

  companion object {
    const val NOTE = 1
    private var awake: PowerManager.WakeLock? = null

    @SuppressLint("WakelockTimeout")
    fun start(c: Context, alarms: IntArray, timer: Boolean) {
      // Android may go back to sleep between the receiver ending and the service starting.
      if (awake == null) awake = c.applicationContext.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "clock:ring").apply { setReferenceCounted(false) }
      awake?.acquire(RINGS_FOR * 3)
      try {
        c.startForegroundService(Intent(c, RingService::class.java).putExtra("alarms", alarms).putExtra("timer", timer))
      } catch (e: IllegalStateException) {
        Log.e("Clock", "Not allowed to ring", e)
        awake?.release()
        alarms.forEach { a -> Clock.alarm(a)?.let { Notices.missed(c, it) } }
      }
    }
  }
}

/** Shown over everything, also over the lock screen, while something rings. */
class RingActivity : ScreenActivity() {
  private var opened = 0L
  override val watched = listOf(Ringing.changed)
  override fun first(): Screen { Clock.start(this); return RingScreen(this) }

  override fun onCreate(state: Bundle?) {
    super.onCreate(state)
    opened = SystemClock.uptimeMillis()
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    volumeControlStream = AudioManager.STREAM_ALARM
  }

  /** Whoever is typing when it opens must not stop the alarm by accident. */
  fun justOpened() = SystemClock.uptimeMillis() - opened < 800

  companion object {
    fun intent(c: Context): Intent = Intent(c, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
  }
}

class RingScreen(private val ring: RingActivity) : Screen(ring) {
  override fun build(): View {
    val c = ring
    val r = Ringing.now
    if (r == null) { c.finishAndRemoveTask(); return View(c) }
    if (r.alarm == null) return look.column(
      look.status(time = true), look.big(c, look.digits(countdown(0), 128), timerDone(Clock.timer.total)),
      look.bar(1, look.button(R.drawable.ic_plus, "1 min", "0", "Add 1 minute") { Ringing.later() }, look.button(null, "Stop", "5", main = true) { Ringing.stop() }),
    )
    val name = LinearLayout(c).apply {
      gravity = Gravity.CENTER
      setPadding(c.px(24), c.px(24), c.px(24), 0)
      addView(look.icon(R.drawable.ic_bell, 36))
      addView(look.label(r.alarm.name.ifEmpty { "Alarm" }, 31, 600), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = c.px(12) })
      layoutParams = LinearLayout.LayoutParams(FILL, WRAP)
    }
    val time = look.bigClock(c, 128)
    val date = look.clock(28, 400, look.muted, "EEEE, MMMM d", "EEEE, MMMM d", grows = true)
    return look.column(
      look.status(time = false), look.big(c, time, date, name),
      look.bar(1, look.button(null, "Snooze 9 min", "0") { Ringing.later() }, look.button(null, "Stop", "5", main = true) { Ringing.stop() }),
    )
  }

  override fun onKey(key: SideKey): Boolean {
    if (ring.justOpened()) return true
    when (key) {
      SideKey.K0 -> Ringing.later()
      SideKey.K5 -> Ringing.stop()
      else -> return false
    }
    return true
  }
}
