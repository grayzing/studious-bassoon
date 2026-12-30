package org.sidephone.clock

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowSettings
import org.sidephone.ui.ScreenActivity
import java.io.File
import java.time.Duration

/** Drives the app by keypad at the phone's size and saves a picture of each screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w320dp-h427dp-night-hdpi")
class ScreensTest {
  private val app get() = RuntimeEnvironment.getApplication()
  private val alarms get() = app.getSystemService(AlarmManager::class.java)
  private val open = mutableListOf<org.robolectric.android.controller.ActivityController<*>>()
  private val STAR = KeyEvent.KEYCODE_STAR
  private val POUND = KeyEvent.KEYCODE_POUND

  @Before fun ready() { Ringing.set(emptyList()); Clock.forget(); ShadowAlarmManager.setCanScheduleExactAlarms(true); ShadowSettings.setCanDrawOverlays(true); Clock.start(app) }
  @After fun clear() { open.forEach { it.pause().stop().destroy() }; Ringing.set(emptyList()); Clock.forget() }

  private fun <T : ScreenActivity> start(type: Class<T>): T = Robolectric.buildActivity(type).setup().also { open += it }.get()
  private fun clock() = start(ClockActivity::class.java)
  private fun ScreenActivity.press(vararg codes: Int) = codes.forEach { dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, it)); dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, it)) }
  private fun ScreenActivity.digits(s: String) = s.forEach { press(KeyEvent.KEYCODE_0 + (it - '0')) }
  private fun views(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()
  private fun texts(v: View) = views(v).filterIsInstance<TextView>().map { it.text.toString() }
  private fun ScreenActivity.shows(vararg t: String) = t.forEach { assertTrue("No \"$it\" in ${texts(window.decorView)}", it in texts(window.decorView)) }
  private fun ScreenActivity.hides(t: String) = assertFalse("\"$t\" is shown", t in texts(window.decorView))

  /** Also checks that everything fits and no text is too small. */
  private fun ScreenActivity.save(name: String) {
    val v = window.decorView
    v.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY))
    v.layout(0, 0, 480, 640)
    for (t in views(v).filterIsInstance<TextView>().filter { it.text.isNotEmpty() }) {
      val at = IntArray(2); t.getLocationInWindow(at)
      assertTrue("$name: \"${t.text}\" ends at ${at[1] + t.height}", at[1] + t.height <= 640 && at[0] + t.width <= 480 && t.height > 0)
      assertTrue("$name: \"${t.text}\" is too small", t.textSize >= 23f)
      assertTrue("$name: \"${t.text}\" is cut off", t.layout == null || t.lineCount == 0 || t.layout.getEllipsisCount(t.lineCount - 1) == 0)
    }
    for (t in views(v).filter { it.isClickable }) { val at = IntArray(2); t.getLocationInWindow(at); assertTrue("$name: ${t.contentDescription} is off the screen", at[1] + t.height <= 640 && at[0] + t.width <= 480) }
    val b = Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888)
    v.draw(Canvas(b))
    File(System.getProperty("screens")!!, "$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  private fun some() {
    val now = System.currentTimeMillis()
    Clock.setAlarms(listOf(Alarm(1, 405, WEEKDAYS, "Work"), Alarm(2, 510, WEEKENDS), Alarm(3, 795, EVERY_DAY, "Medicine"), Alarm(4, 300, 0, "Airport", on = false), Alarm(5, 1200, 0b10101)).map { if (it.on) it.planned(now) else it })
    Clock.setCities(listOf("Los Angeles|America/Los_Angeles", "London|Europe/London", "Tokyo|Asia/Tokyo", "Mumbai|Asia/Kolkata", "Sydney|Australia/Sydney"))
  }

  @Test fun setsAnAlarm() {
    val a = clock()
    a.shows("Alarms", "Off", "No cities"); a.digits("1"); a.shows("No alarms yet. Press 0 to add one."); a.save("alarms-empty")
    a.digits("0"); a.shows("Type a time, like 6 4 5"); a.hides("Next"); a.save("time-empty")
    a.press(POUND); a.shows("New alarm")
    a.digits("67"); a.shows("Not a time. Erase a digit."); a.press(STAR); a.shows("6:00")
    a.digits("4"); a.shows("One more digit"); a.digits("5"); a.shows("6:45", "Next, choose AM or PM"); a.save("time")
    a.press(POUND); a.shows("6:45 AM", "6:45 PM"); a.save("half")
    a.digits("2"); a.shows("Repeat", "Once", "None"); a.save("alarm")
    val alarm = Clock.alarms.single()
    assertEquals(18 * 60 + 45, alarm.minutes)
    assertEquals(alarm.due, alarms.nextAlarmClock.triggerTime)
    a.digits("35"); a.digits("13"); assertEquals(0b101, Clock.alarms.single().days); a.save("days")
    a.digits("9"); a.shows("Saturday"); a.digits("2"); a.shows("On"); a.save("days-weekend"); assertEquals(0b1000101, Clock.alarms.single().days)
    a.digits("7"); a.shows("Monday"); a.press(STAR); a.save("repeat"); a.press(STAR); a.shows("Mon Wed Sun"); a.save("alarm-days")
    a.digits("1"); a.shows("Off"); assertNull(alarms.nextAlarmClock)
    a.digits("6"); a.save("delete"); a.digits("1"); a.shows("Repeat"); a.digits("62"); assertTrue(Clock.alarms.isEmpty()); a.shows("No alarms yet. Press 0 to add one.")
    a.press(STAR); a.shows("World clock")
  }

  @Test fun afternoonTimesSkipTheQuestion() {
    val a = clock()
    a.digits("01845"); a.shows("Save"); a.press(POUND); assertEquals(18 * 60 + 45, Clock.alarms.single().minutes); a.shows("6:45 PM")
    a.digits("2"); a.shows("Change time"); a.digits("7"); a.press(POUND); a.digits("1")
    assertEquals("Changed, not added", 7 * 60, Clock.alarms.single().minutes)
  }

  @Test fun phoneOn24Hours() {
    android.provider.Settings.System.putString(app.contentResolver, "time_12_24", "24")
    val a = clock(); a.digits("0645"); a.shows("Save"); a.press(POUND); a.shows("6:45"); assertEquals(405, Clock.alarms.single().minutes)
  }

  @Test fun listsAndPages() {
    some(); val a = clock(); a.save("main")
    a.digits("1"); a.shows("5:00 AM", "Off", "Weekdays, Work"); a.hides("8:00 PM"); a.save("alarms")
    a.digits("9"); a.shows("8:00 PM", "Mon Wed Fri"); a.digits("7"); a.shows("5:00 AM")
    a.press(STAR); a.digits("4"); a.shows("Los Angeles", "Mumbai"); a.hides("Sydney"); a.save("world")
    a.digits("91"); a.shows("Sydney", "Move to the top"); a.save("city"); a.digits("1"); assertTrue(Clock.cities.first().startsWith("Sydney"))
    a.digits("7"); a.digits("1"); a.hides("Move to the top"); a.digits("1"); a.save("city-remove"); a.digits("2"); assertEquals(4, Clock.cities.size)
    a.digits("0"); a.save("find-city-empty"); a.digits("736"); a.save("find-city"); a.press(STAR, STAR, STAR); a.digits("8"); a.digits("65"); a.shows("Tokyo"); a.press(POUND)
    assertEquals("Not twice", 4, Clock.cities.size)
    a.digits("0"); a.press(KeyEvent.KEYCODE_B, KeyEvent.KEYCODE_E); a.hides("Find a city") // QWERTY
  }

  @Test fun everyCityHasAZone() {
    assertTrue("${City.all.size}", City.all.size > 400)
    for (n in listOf("San Francisco", "Mumbai", "London", "Tokyo", "Lagos", "Montreal", "Wellington", "Hanoi")) assertNotNull(n, City.all.firstOrNull { it.name == n })
  }

  @Test fun namesAnAlarm() {
    some(); val a = clock(); a.digits("12"); a.shows("6:45 AM", "Work"); a.digits("4")
    val field = views(a.window.decorView).filterIsInstance<EditText>().single(); assertEquals("Work", field.text.toString()); a.save("name")
    a.digits("5"); assertNotNull("Keys belong to the keyboard here", views(a.window.decorView).filterIsInstance<EditText>().singleOrNull())
    field.setText("Early shift "); Clock.setTimer(Timer()) // a redraw
    assertEquals("Early shift ", field.text.toString()); field.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_DONE)
    a.shows("Early shift", "Repeat"); assertEquals("Early shift", Clock.alarm(1)!!.name)
    a.digits("5"); a.shows("Vibrate only"); a.digits("2"); a.shows("Now"); a.save("sound"); assertEquals(Sound.VIBRATE, Clock.alarm(1)!!.sound)
  }

  @Test fun saysWhatIsMissing() {
    some(); ShadowAlarmManager.setCanScheduleExactAlarms(false)
    val a = clock(); a.shows("Set up"); a.digits("1"); a.shows("Alarms can’t ring yet. Allow them in Phone settings."); a.save("alarms-blocked")
    a.press(POUND); assertEquals(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, shadowOf(a).nextStartedActivity.action)
    ShadowAlarmManager.setCanScheduleExactAlarms(true); ShadowSettings.setCanDrawOverlays(false); a.redraw(); a.save("alarms-on-top")
  }

  @Test fun timer() {
    val a = clock(); a.digits("2"); a.shows("0:00"); a.save("timer-empty")
    a.digits("0500"); a.shows("5:00"); a.save("timer"); a.press(POUND); a.shows("5:00", "Pause"); a.save("timer-running")
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(48_300)); a.shows("4:12")
    a.digits("0"); a.shows("5:12"); a.digits("5"); a.shows("Paused"); a.save("timer-paused")
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(48)); a.shows("5:12"); a.digits("5")
    a.press(STAR); a.shows("5:12 left"); a.digits("25"); a.digits("0"); a.shows("5:00", "Start") // the last timer again
    a.press(STAR); a.shows("0:00"); a.digits("10500"); a.press(POUND); a.shows("1:05:00"); a.save("timer-long")
  }

  @Test fun stopwatch() {
    val a = clock(); a.digits("3"); a.shows("0:00.0", "Start"); a.save("stopwatch"); a.digits("5")
    fun wait(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    wait(30_600); a.digits("0"); wait(29_400); a.digits("0"); a.shows("Lap 2", "0:29.4", "0:30.6"); wait(31_800); a.digits("0"); wait(11_400); a.save("stopwatch-laps")
    a.digits("0"); a.hides("Lap 1"); a.shows("Lap 4"); a.save("stopwatch-more"); a.digits("9"); a.shows("Lap 1")
    a.digits("5"); a.shows("Stopped", "1:43.2"); a.save("stopwatch-stopped"); a.digits("0"); a.shows("0:00.0"); assertEquals(Watch(), Clock.watch)
  }

  @Test fun ringsSnoozesAndStops() {
    val now = System.currentTimeMillis()
    Clock.setAlarms(listOf(Alarm(1, 405, 0, "Work", due = now - 1), Alarm(2, 405, EVERY_DAY, due = now - 1), Alarm(3, 400, 0, "Old", due = now - RINGS_FOR - 1)))
    Due().onReceive(app, Intent())
    assertEquals("Too late to ring", 1, shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.size)
    val begun = shadowOf(app).nextStartedService; assertEquals(listOf(1, 2), begun.getIntArrayExtra("alarms")!!.toList())
    val s = Robolectric.buildService(RingService::class.java, begun).create().startCommand(0, 1)
    assertEquals(RingActivity::class.java.name, shadowOf(app).nextStartedActivity.component!!.className)
    val a = start(RingActivity::class.java); a.shows("Work", "Snooze 9 min", "Stop"); a.save("ringing")
    a.digits("5"); assertEquals("Pressed just as it opened", 2, Ringing.all.size)
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    a.digits("0"); assertTrue(Clock.alarm(1)!!.snooze > now); a.shows("Alarm") // the second one
    a.digits("5"); assertTrue(a.isFinishing); assertNull(Ringing.now); assertTrue(shadowOf(s.get()).isStoppedBySelf)
    assertEquals(Clock.alarm(1)!!.snooze, alarms.nextAlarmClock.triggerTime); assertTrue(Clock.alarm(2)!!.due > now)
    val c = clock(); c.digits("1"); c.shows("Snoozed"); c.save("alarms-snoozed")
    s.destroy()
  }

  @Test fun givesUpAfterAWhile() {
    Clock.setAlarms(listOf(Alarm(1, 405, 0, "Work")))
    val s = Robolectric.buildService(RingService::class.java, Intent().putExtra("alarms", intArrayOf(1))).create().startCommand(0, 1)
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(RINGS_FOR + 1000)); assertNull(Ringing.now); s.destroy()
  }

  @Test fun timerRings() {
    Clock.setTimer(Timer(total = 5 * MINUTE, end = 1)); Due().onReceive(app, Intent().putExtra("timer", true)); assertFalse(Clock.timer.running)
    val s = Robolectric.buildService(RingService::class.java, shadowOf(app).nextStartedService).create().startCommand(0, 1)
    val a = start(RingActivity::class.java); a.shows("5-minute timer is done"); a.save("timer-done")
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)); a.digits("0")
    assertTrue(Clock.timer.left(SystemClock.elapsedRealtime()) in MINUTE - 1000..MINUTE); assertNull(Ringing.now); s.destroy()
  }

  @Test fun survivesARestart() {
    some(); val before = Clock.alarms
    val now = SystemClock.elapsedRealtime()
    Clock.setTimer(Timer(5 * MINUTE, 0, now + 5 * MINUTE)); Clock.setWatch(Watch(1000, 0, listOf(400)))
    Clock.forget(); Clock.start(app); assertEquals(before, Clock.alarms); assertEquals(now + 5 * MINUTE, Clock.timer.end); assertEquals(5, Clock.cities.size)
    // Another boot: the uptime saved then was 40 minutes ahead of this one's.
    val store = app.createDeviceProtectedStorageContext().getSharedPreferences("clock", Context.MODE_PRIVATE)
    val all = org.json.JSONObject(store.getString("all", null)!!); all.put("boot", 99).put("booted", all.getLong("booted") - 40 * MINUTE).getJSONArray("timer").put(2, now + 45 * MINUTE)
    store.edit().putString("all", all.toString()).commit()
    Clock.forget(); Clock.start(app); assertTrue(kotlin.math.abs(Clock.timer.end - now - 5 * MINUTE) < 2000); assertEquals(1000L, Clock.watch.before)
  }

  @Test @Config(qualifiers = "en-rUS-w320dp-h427dp-notnight-hdpi", fontScale = 1.3f) fun largeLight() {
    some(); val a = clock(); a.save("main-large-light"); a.digits("1"); a.save("alarms-large-light"); ShadowSettings.setCanDrawOverlays(false); a.redraw(); a.save("alarms-on-top-large-light"); ShadowSettings.setCanDrawOverlays(true); a.redraw(); a.digits("2"); a.save("alarm-large-light")
    a.press(STAR); a.digits("0645"); a.save("time-large-light"); a.press(POUND); a.save("half-large-light"); a.digits("16"); a.save("delete-large-light")
    a.press(STAR, STAR, STAR); a.digits("4"); a.save("world-large-light")
  }
}
