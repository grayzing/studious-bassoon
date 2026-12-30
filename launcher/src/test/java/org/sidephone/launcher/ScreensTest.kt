package org.sidephone.launcher

import android.app.NotificationManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.io.File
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
import org.sidephone.ui.Screen
import org.sidephone.ui.ScreenActivity

/** Drives the launcher by keypad at the phone's size and saves a picture of each screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w320dp-h427dp-night-hdpi")
class ScreensTest {
  private val app get() = RuntimeEnvironment.getApplication()
  private val names = listOf("Calculator", "Calendar", "Camera", "Clock", "Contacts", "Files", "Gallery", "Messages", "Phone", "Proton Mail", "Settings", "Transit")

  @Before fun data() {
    shadowOf(android.os.Looper.getMainLooper()).idle()
    Apps.set(names.map { App(ComponentName(if (it == "Settings") "com.android.settings" else "app.$it", "Main"), it, null) })
    Notes.set(listOf(note("a", "Maya Torres", "Can you bring the big cooler?", 3), note("b", "Dad", "Missed call", 2), note("c", "Music", "Playing", 9, ongoing = true)))
  }

  private val open = mutableListOf<org.robolectric.android.controller.ActivityController<*>>()
  private fun <T : ScreenActivity> start(type: Class<T>): T = Robolectric.buildActivity(type).setup().also { open += it }.get()

  @After fun clear() { open.forEach { it.pause().stop().destroy() }; Notes.set(emptyList()); Media.set(null); Prefs(app).show = Prefs.Show.ALL }

  private fun note(k: String, t: String, s: String, age: Int, ongoing: Boolean = false) =
    Note(k, "app.Messages", t, s, System.currentTimeMillis() - age, 1, ongoing, !ongoing, false, null)

  private fun home(): HomeActivity { val a = start(HomeActivity::class.java); data(); return a }

  private fun ScreenActivity.press(vararg codes: Int) = codes.forEach {
    dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, it)); dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, it))
  }
  private fun texts(v: View): List<String> = when (v) {
    is TextView -> listOf(v.text.toString())
    is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
    else -> emptyList()
  }
  private fun ScreenActivity.shows(t: String) = assertTrue("No \"$t\" in ${texts(window.decorView)}", t in texts(window.decorView))
  private fun ScreenActivity.hides(t: String) = assertFalse("\"$t\" is shown", t in texts(window.decorView))
  private fun ScreenActivity.save(name: String) {
    val v = window.decorView
    v.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY))
    v.layout(0, 0, 480, 640)
    val b = Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888)
    v.draw(Canvas(b))
    File(System.getProperty("screens")!!, "$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  @Test fun homePagesAndOpens() {
    val a = home()
    a.shows("Calculator"); a.shows("Contacts"); a.hides("Files"); a.save("home")
    a.press(KeyEvent.KEYCODE_9)
    a.shows("Files"); a.shows("Messages"); a.shows("2"); a.hides("Clock"); a.save("home2")
    a.press(KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_9)
    a.press(KeyEvent.KEYCODE_1) // Settings, first on the last page
    a.shows("Wallpaper"); a.save("settings")
    a.press(KeyEvent.KEYCODE_STAR); a.shows("Transit")
    a.press(KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_7); a.shows("Calculator")
  }

  @Test fun heldKeyOpensOnceAndQwertyWorks() {
    val a = home()
    a.press(KeyEvent.KEYCODE_M) // printed 9
    a.shows("Files")
    a.dispatchKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_0, 1))
    a.hides("Find an app")
  }

  private fun ScreenActivity.swipe(from: Float, to: Float) {
    val v = window.decorView
    v.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 480, 640)
    listOf(MotionEvent.ACTION_DOWN to from, MotionEvent.ACTION_MOVE to (from + to) / 2, MotionEvent.ACTION_MOVE to to, MotionEvent.ACTION_UP to to).forEach { (a, y) -> dispatchTouchEvent(MotionEvent.obtain(0, 0, a, 240f, y, 0)) }
    shadowOf(android.os.Looper.getMainLooper()).idle()
  }

  @Test fun swipesTurnPagesAndPullDown() {
    val a = home()
    a.swipe(400f, 200f); a.shows("Files")
    assertNull("A swipe must not open the app under it", shadowOf(a).nextStartedActivity)
    a.swipe(200f, 400f); a.shows("Calculator")
    a.swipe(10f, 300f)
    assertEquals(PanelActivity::class.java.name, shadowOf(a).nextStartedActivity.component!!.className)
  }

  @Test fun findByKeys() {
    val a = home()
    a.press(KeyEvent.KEYCODE_0); a.shows("Find an app"); a.save("find-empty")
    a.press(KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_2); a.shows("Calculator"); a.shows("Camera"); a.save("find")
    a.press(KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_7); a.shows("No app matches. Erase a key to try again.")
    a.press(*IntArray(4) { KeyEvent.KEYCODE_STAR }); a.shows("Find an app")
    a.press(KeyEvent.KEYCODE_STAR); a.shows("Calculator")
    a.press(KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_T, KeyEvent.KEYCODE_E); a.shows("Transit") // QWERTY keys TY, ER
  }

  @Test fun rowsWaitForAHeldKey() {
    val a = home()
    a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_8))
    Apps.set(listOf(App(ComponentName("x", "y"), "Aardvark", null)))
    a.hides("Aardvark")
    a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_8))
    a.shows("Aardvark")
  }

  @Test fun settingsScreens() {
    val a = home()
    a.push(SettingsScreen(a)); a.shows("Set up")
    a.press(KeyEvent.KEYCODE_4); a.shows("Device Owner"); a.save("setup")
    a.press(KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_1); a.shows("Choose a photo"); a.save("wallpaper")
    a.press(KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_5); a.shows("Find, Clear all, Camera"); a.save("keys")
    a.press(KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_2); a.save("lock-settings")
    a.press(KeyEvent.KEYCODE_2); a.shows("Names")
  }

  @Test fun deviceOwnerCanBeGivenUp() {
    val dpm = app.getSystemService(android.app.admin.DevicePolicyManager::class.java)
    shadowOf(dpm).setDeviceOwner(ComponentName(app, Admin::class.java))
    Prefs(app).pullDown = true
    val a = home()
    a.push(SettingsScreen(a))
    a.press(KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_5); a.shows("Give it up")
    a.press(KeyEvent.KEYCODE_1)
    // Robolectric does not simulate clearDeviceOwnerApp, so losing the role itself has to be checked on a phone.
    assertFalse(Prefs(app).pullDown); a.shows("Home app")
  }

  @Test fun lockHidesTextWhenAsked() {
    val a = start(LockActivity::class.java); data()
    a.shows("Can you bring the big cooler?"); a.hides("Music"); a.save("lock")
    Prefs(app).show = Prefs.Show.NAME; a.redraw()
    a.shows("Maya Torres"); a.hides("Can you bring the big cooler?")
    Prefs(app).show = Prefs.Show.NONE; a.redraw(); a.hides("Maya Torres")
  }

  @Test fun lockIsSeeThroughOnlyBehindThePinScreen() {
    val guard = shadowOf(app.getSystemService(android.app.KeyguardManager::class.java)); guard.setKeyguardLocked(true)
    val c = Robolectric.buildActivity(LockActivity::class.java).setup().also { open += it }; val a = c.get()
    a.onWindowFocusChanged(false); assertEquals("Focus lost without unlocking", 1f, a.window.decorView.alpha)
    a.press(KeyEvent.KEYCODE_POUND); assertEquals(1f, a.window.decorView.alpha)
    a.onWindowFocusChanged(false); assertEquals(0f, a.window.decorView.alpha)
    c.newIntent(android.content.Intent()); assertEquals("Screen went off again", 1f, a.window.decorView.alpha)
  }

  private fun access(on: Boolean) {
    org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(on)
    android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", if (on) ComponentName(app, Notes::class.java).flattenToString() else "")
  }

  @Test fun goingHomeWhileLockedBringsTheLockScreenBack() {
    val guard = shadowOf(app.getSystemService(android.app.KeyguardManager::class.java))
    val c = Robolectric.buildActivity(HomeActivity::class.java).setup().also { open += it }
    access(true)
    try {
      c.newIntent(android.content.Intent())
      assertNull("Unlocked, Home just opens", shadowOf(c.get()).nextStartedActivity)
      guard.setKeyguardLocked(true)
      c.newIntent(android.content.Intent())
      assertEquals(LockActivity::class.java.name, shadowOf(c.get()).nextStartedActivity.component!!.className)
    } finally { guard.setKeyguardLocked(false); access(false) }
  }

  @Test fun kioskHasNoHomeGestureOnTheLockScreen() {
    val dpm = app.getSystemService(android.app.admin.DevicePolicyManager::class.java)
    val admin = ComponentName(app, Admin::class.java)
    shadowOf(dpm).setDeviceOwner(admin)
    Prefs(app).kiosk = true
    fun home() = dpm.getLockTaskFeatures(admin) and android.app.admin.DevicePolicyManager.LOCK_TASK_FEATURE_HOME != 0
    fun pin() = dpm.getLockTaskFeatures(admin) and android.app.admin.DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD != 0
    try {
      Owner.apply(app); assertTrue(home())
      assertTrue("Other apps need the time and battery", dpm.getLockTaskFeatures(admin) and android.app.admin.DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO != 0)
      val c = Robolectric.buildActivity(LockActivity::class.java).setup().also { open += it }
      assertFalse(home()); assertTrue("The PIN screen must stay on", pin())
      Owner.apply(app); assertFalse("A change of apps must not bring it back", home())
      c.pause().stop(); assertTrue(home()); assertTrue(pin())
      c.start().resume(); assertFalse(home())
      c.get().unlock(); assertTrue(home())
    } finally { Prefs(app).kiosk = false }
  }

  @Test fun topBarFollowsAndroids() {
    val bar = TopBar(app)
    fun insets(on: Boolean) = bar.watcher.dispatchApplyWindowInsets(android.view.WindowInsets.Builder().setVisible(android.view.WindowInsets.Type.statusBars(), on).build())
    insets(true); assertEquals(View.VISIBLE, bar.getChildAt(0).visibility)
    bar.dispatchConfigurationChanged(app.resources.configuration)
    assertEquals("Still there after light or dark changes", View.VISIBLE, bar.getChildAt(0).visibility)
    insets(false); assertEquals("Full screen", View.INVISIBLE, bar.getChildAt(0).visibility)
  }

  @Test fun comesBackAfterAnUpdate() {
    val replaced = android.content.Intent(android.content.Intent.ACTION_MY_PACKAGE_REPLACED)
    Updated().onReceive(app, replaced); assertNull("Not the Home app", shadowOf(app).nextStartedActivity)
    shadowOf(app.getSystemService(android.app.role.RoleManager::class.java)).addHeldRole(android.app.role.RoleManager.ROLE_HOME)
    Updated().onReceive(app, replaced)
    assertEquals(HomeActivity::class.java.name, shadowOf(app).nextStartedActivity.component!!.className)
  }

  @Test fun lockShowsAndControlsMedia() {
    val done = mutableListOf<String>()
    fun song(playing: Boolean, title: String = "Riders On The Storm", pausedAt: Long = android.os.SystemClock.elapsedRealtime(), next: Boolean = true) =
      Playing("app.Music", title, "The Doors", null, playing, pausedAt, { done += "toggle" }, { done += "back" }, if (next) ({ done += "forward"; Unit }) else null)
    val a = start(LockActivity::class.java); data()
    a.shows("Dad"); a.shows("Maya Torres"); a.hides("4")
    Media.set(song(true)); a.shows("Riders On The Storm"); a.shows("The Doors"); a.hides("Maya Torres"); a.save("lock-media")
    a.press(KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_6); assertEquals(listOf("back", "toggle", "forward"), done)
    Media.set(song(false, "Another Song")); a.shows("Another Song")
    Media.set(song(false, next = false)); a.hides("6")
    Notes.set(emptyList()); Media.set(song(true, "A Much Longer Title That Needs Two Whole Lines")); a.save("lock-media-long")
    Media.set(song(false, "Old", pausedAt = android.os.SystemClock.elapsedRealtime() - 31 * 60_000)); a.hides("Old"); a.hides("5")
  }

  @Test fun panelControlsMediaAndSwapsWith8() {
    android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", ComponentName(app, Notes::class.java).flattenToString())
    val done = mutableListOf<String>()
    val c = Robolectric.buildActivity(PanelActivity::class.java).setup().also { open += it }; val a = c.get(); data()
    a.shows("Off"); a.hides("8")
    Notes.set(Notes.all + Note("m", "app.Music", "Riders notification", "x", 1, 1, true, false, false, null, media = true))
    Media.set(Playing("app.Music", "Riders On The Storm", "The Doors", null, true, 0, { done += "toggle" }, { done += "back" }, { done += "forward" }))
    a.shows("Riders On The Storm"); a.shows("8"); a.hides("Off"); a.hides("Riders notification"); a.save("panel-media")
    a.press(KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_6); assertEquals(listOf("back", "toggle", "forward"), done)
    a.press(KeyEvent.KEYCODE_8); a.shows("Off"); a.hides("Riders On The Storm"); a.save("panel-controls")
    a.press(KeyEvent.KEYCODE_6); assertEquals("6 is sound now", 3, done.size)
    c.newIntent(android.content.Intent()); a.shows("Riders On The Storm")
    Media.set(null); a.shows("Off"); a.hides("8")
  }

  @Test fun panelAlwaysOpensOnNotifications() {
    val c = Robolectric.buildActivity(PanelActivity::class.java).setup().also { open += it }
    c.get().press(KeyEvent.KEYCODE_POUND); c.get().shows("Wallpaper")
    c.newIntent(android.content.Intent()); c.get().shows("Notifications"); c.get().hides("Wallpaper")
  }

  @Test fun panel() {
    app.getSystemService(NotificationManager::class.java)
    android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", ComponentName(app, Notes::class.java).flattenToString())
    val a = start(PanelActivity::class.java); data()
    a.shows("Maya Torres"); a.shows("Clear all"); a.save("panel")
  }

  @Test @Config(qualifiers = "w320dp-h427dp-notnight-hdpi", fontScale = 1.3f) fun largeLight() {
    val a = home(); a.save("home-large-light")
    a.push(SettingsScreen(a)); a.save("settings-large-light")
  }
}
