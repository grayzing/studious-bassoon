package org.sidephone.launcher

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.sidephone.ui.findBy
import org.sidephone.ui.lettersFor
import org.sidephone.ui.matchRank

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LogicTest {
  private fun t9(digits: String) = digits.map { lettersFor(it - '0') }

  @Test fun findMatchesStartThenLaterWords() {
    assertEquals(0, matchRank("Messages", t9("637")))
    assertEquals(1, matchRank("Proton Mail", t9("6245")))
    assertEquals(0, matchRank("F-Droid", t9("3376")))
    assertEquals(0, matchRank("Últimas", t9("85")))
    assertNull(matchRank("Messages", t9("77")))
    assertEquals(listOf("Maps", "Proton Mail"), findBy(listOf("Proton Mail", "Clock", "Maps"), t9("62")) { it })
  }

  @Test fun photoIsDarkenedOnlyWhenNeeded() {
    assertEquals(0f, Wallpaper.dimFor(IntArray(100) { Color.rgb(20, 30, 50) }), 0f)
    assertTrue(Wallpaper.dimFor(IntArray(100) { Color.WHITE }) in 0.5f..0.65f)
    val out = Wallpaper.prepare(Bitmap.createBitmap(900, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }, 480, 640)
    assertEquals(480, out.width); assertEquals(640, out.height)
    assertTrue(Color.red(out.getPixel(240, 100)) < 130)
  }

  @Test fun alertsFollowAndroidsRules() {
    val app = org.robolectric.RuntimeEnvironment.getApplication()
    fun n(f: android.app.Notification.Builder.() -> Unit = {}) = android.app.Notification.Builder(app, "c").apply(f).build()
    assertTrue(Alerts.wanted(n(), 3, allowed = true, seen = false))
    assertTrue("A second message in a chat", Alerts.wanted(n(), 3, allowed = true, seen = true))
    assertFalse("Quiet channel", Alerts.wanted(n(), 2, allowed = true, seen = false))
    assertFalse("Do Not Disturb", Alerts.wanted(n(), 4, allowed = false, seen = false))
    assertFalse("Silent update", Alerts.wanted(n { setOnlyAlertOnce(true) }, 4, allowed = true, seen = true))
    assertFalse("Summary of a group", Alerts.wanted(n { setGroup("g"); setGroupSummary(true); setGroupAlertBehavior(android.app.Notification.GROUP_ALERT_CHILDREN) }, 4, allowed = true, seen = false))
  }

  @Test fun topSwipeSurvivesAndroidCancellingIt() {
    val down = 0; val up = 1; val move = 2; val cancel = 3
    fun run(vararg e: Pair<Int, Float>): Int { val s = PullSwipe(20f); return e.count { s.pulled(it.first, it.second) } }
    assertEquals("As seen on the phone", 1, run(down to 4f, move to 23.8f, cancel to 42.3f))
    assertEquals("Opens once", 1, run(down to 4f, move to 30f, move to 200f, up to 400f))
    assertEquals("A tap", 0, run(down to 4f, move to 6f, up to 6f))
    assertEquals("A tap cut off", 0, run(down to 4f, cancel to 5f))
  }
}
