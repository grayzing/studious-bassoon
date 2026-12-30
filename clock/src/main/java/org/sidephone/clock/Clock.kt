package org.sidephone.clock

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import org.sidephone.ui.Listeners

/** Everything the app remembers. Each change is saved, given to Android's alarm service and shown at once. Main thread only. */
@SuppressLint("StaticFieldLeak") // It only holds the application context.
object Clock {
  private var context: Context? = null
  private val c get() = context!!
  /** Storage that can be read before the PIN is entered. */
  private val saved: SharedPreferences get() = c.createDeviceProtectedStorageContext().getSharedPreferences("clock", Context.MODE_PRIVATE)
  val changed = Listeners()

  var alarms: List<Alarm> = emptyList()
    private set
  var timer = Timer()
    private set
  var watch = Watch()
    private set
  var cities: List<String> = emptyList()
    private set

  fun start(from: Context) {
    if (context != null) return
    context = from.applicationContext
    load()
  }

  internal fun forget() { context = null; alarms = emptyList(); timer = Timer(); watch = Watch(); cities = emptyList() }

  fun setAlarms(list: List<Alarm>) { alarms = list.sortedWith(compareBy({ it.minutes }, { it.id })); keep() }
  fun setTimer(t: Timer) { timer = t; keep() }
  fun setWatch(w: Watch) { watch = w; keep() }
  fun setCities(list: List<String>) { cities = list.distinct(); keep() }

  fun alarm(id: Int) = alarms.firstOrNull { it.id == id }
  fun put(a: Alarm) = setAlarms(alarms.filter { it.id != a.id } + a)
  fun newId() = (alarms.maxOfOrNull { it.id } ?: 0) + 1
  fun next(): Alarm? = alarms.filter { it.active }.minByOrNull { it.next!! }

  /** Takes the alarms whose time has come out of the plan. Returns those to ring now and those that are too late. */
  fun takeDue(now: Long): Pair<List<Alarm>, List<Alarm>> {
    val due = alarms.filter { it.active && it.next!! <= now }
    if (due.isNotEmpty()) setAlarms(alarms.map { if (it in due) it.rung(now) else it })
    return due.partition { now - it.next!! < RINGS_FOR }
  }

  /** After the phone's clock or time zone changed. Alarms keep their time of day. */
  fun replan(now: Long) = setAlarms(alarms.map { a ->
    (if (a.on) a.planned(now) else a).let { if (it.snooze > now + SNOOZE) it.copy(snooze = now + SNOOZE) else it }
  })

  private fun keep() {
    val list = JSONArray(alarms.map { a ->
      JSONObject().put("id", a.id).put("minutes", a.minutes).put("days", a.days).put("name", a.name).put("sound", a.sound).put("on", a.on).put("due", a.due).put("snooze", a.snooze)
    })
    val all = JSONObject().put("alarms", list)
      .put("timer", JSONArray(listOf(timer.total, timer.left, timer.end)))
      .put("watch", JSONArray(listOf(watch.before, watch.since))).put("laps", JSONArray(watch.laps))
      .put("cities", JSONArray(cities)).put("boot", boots()).put("booted", booted())
    // Waits for the disk: an alarm must not be lost if the phone dies right after it is set.
    saved.edit().putString("all", all.toString()).commit()
    schedule()
    changed.fire()
  }

  private fun boots() = Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, 0)
  private fun booted() = System.currentTimeMillis() - SystemClock.elapsedRealtime()

  private fun load() {
    val all = JSONObject(saved.getString("all", null) ?: return)
    alarms = all.getJSONArray("alarms").let { l -> List(l.length()) { l.getJSONObject(it) } }.map {
      Alarm(it.getInt("id"), it.getInt("minutes"), it.getInt("days"), it.getString("name"), it.getString("sound"), it.getBoolean("on"), it.getLong("due"), it.getLong("snooze"))
    }
    fun longs(k: String) = all.getJSONArray(k).let { l -> List(l.length()) { l.getLong(it) } }
    // elapsedRealtime starts again from 0 at every boot.
    val shift = if (all.getInt("boot") == boots()) 0 else all.getLong("booted") - booted()
    val now = SystemClock.elapsedRealtime()
    timer = longs("timer").let { (total, left, end) -> Timer(total, left, if (end > 0) maxOf(1, end + shift) else 0) }
    watch = longs("watch").let { (before, since) ->
      val began = since + shift
      // A start before this boot would be negative, so what has passed is counted already.
      if (since == 0L) Watch(before, 0, longs("laps")) else if (began > 0) Watch(before, began, longs("laps")) else Watch(before + now - began, now, longs("laps"))
    }
    cities = all.getJSONArray("cities").let { l -> List(l.length()) { l.getString(it) } }
  }

  private fun due(timer: Boolean) = PendingIntent.getBroadcast(c, if (timer) 1 else 0, Intent(c, Due::class.java).putExtra("timer", timer), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

  /** Safe to call at any time. */
  fun schedule() {
    val service = c.getSystemService(AlarmManager::class.java)
    val exact = service.canScheduleExactAlarms()
    val at = next()?.next
    if (at == null) service.cancel(due(false))
    // Without the permission it may ring late, which is still better than not at all.
    else if (!exact) service.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, due(false))
    else service.setAlarmClock(AlarmManager.AlarmClockInfo(at, PendingIntent.getActivity(c, 0, Intent(c, ClockActivity::class.java), PendingIntent.FLAG_IMMUTABLE)), due(false))
    if (!timer.running) service.cancel(due(true))
    else if (!exact) service.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, timer.end, due(true))
    else service.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, timer.end, due(true))
  }
}
