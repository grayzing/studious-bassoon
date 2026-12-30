package org.sidephone.clock

import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class LogicTest {
  private val la = ZoneId.of("America/Los_Angeles")
  private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int, zone: ZoneId = la) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli()
  private val now = at(2026, 12, 30, 22, 42) // a Wednesday

  @Test fun ringsNext() {
    assertEquals(at(2026, 12, 31, 6, 45), nextRing(405, 0, now, la))
    assertEquals(at(2026, 12, 30, 22, 43), nextRing(22 * 60 + 43, 0, now, la))
    assertEquals("Never at this very moment", at(2026, 12, 31, 22, 42), nextRing(22 * 60 + 42, 0, now, la))
    assertEquals(at(2027, 1, 2, 8, 30), nextRing(510, WEEKENDS, now, la))
    assertEquals("Only on Wednesdays, a week on", at(2027, 1, 6, 6, 45), nextRing(405, 0b100, now, la))
  }

  @Test fun keepsItsTimeWhenTheClocksChange() {
    assertEquals(at(2027, 3, 14, 6, 45), nextRing(405, EVERY_DAY, at(2027, 3, 13, 7, 0), la))
    assertEquals("2:30 is skipped that night", at(2027, 3, 14, 3, 30), nextRing(150, 0, at(2027, 3, 13, 7, 0), la))
    assertEquals("1:30 comes twice and rings once", at(2027, 11, 8, 1, 30), nextRing(90, EVERY_DAY, nextRing(90, EVERY_DAY, at(2027, 11, 6, 7, 0), la), la))
  }

  @Test fun afterRinging() {
    val once = Alarm(1, 405).planned(now, la)
    val later = once.due + 5
    assertFalse(once.rung(later, la).active)
    val daily = once.copy(days = EVERY_DAY)
    assertEquals(once.due + 24 * 60 * MINUTE, daily.rung(later, la).next)
    val snoozed = once.copy(on = false, snooze = later + SNOOZE)
    assertEquals(later + SNOOZE, snoozed.next)
    assertFalse(snoozed.rung(later + SNOOZE, la).active)
    assertFalse("Turned off while snoozed", snoozed.toggled(later).active)
    val both = daily.copy(due = once.due + 24 * 60 * MINUTE, snooze = later + SNOOZE)
    assertEquals("The snooze doesn't move the next day", once.due + 24 * 60 * MINUTE, both.rung(later + SNOOZE, la).next)
    assertTrue(both.toggled(later).on)
  }

  @Test fun typingATime() {
    fun m(s: String) = TypedTime(s).minutes
    assertNull(m("")); assertEquals(7 * 60, m("7")); assertEquals(12 * 60, m("12")); assertEquals(405, m("645")); assertEquals(405, m("0645"))
    assertEquals(750, m("1230")); assertEquals(18 * 60 + 45, m("1845")); assertEquals(30, m("0030")); assertEquals(0, m("0"))
    assertNull(m("64")); assertTrue(TypedTime("64").unfinished); assertNull(m("67")); assertFalse(TypedTime("67").unfinished)
    assertNull(m("2460")); assertNull(m("2500")); assertNull(m("064")); assertNull(m("999"))
    // Every start of a real time has to be typeable.
    for (t in 0 until 1440) { val s = "%02d%02d".format(t / 60, t % 60); assertEquals(t, m(s)); if (t >= 60 && s[0] == '0') assertEquals(t, m(s.drop(1))) }
  }

  @Test fun typingATimer() {
    assertEquals(5 * MINUTE, typedTimer("500")); assertEquals("5:00", typedTimerText("500")); assertEquals("0:05", typedTimerText("5"))
    assertEquals(90_000, typedTimer("90")); assertEquals("1:05:00", typedTimerText("10500")); assertEquals(65 * MINUTE, typedTimer("10500")); assertEquals("0:00", typedTimerText(""))
  }

  @Test fun timerAndStopwatch() {
    val t = Timer(total = 5 * MINUTE, end = 1000 + 5 * MINUTE)
    assertEquals("4:12", countdown(t.left(1000 + 48_000)))
    val p = t.paused(1000 + 48_000); assertFalse(p.running); assertEquals("4:12", countdown(p.left(999_999)))
    assertEquals(4 * MINUTE + 12_000, p.resumed(2_000_000).left(2_000_000))
    val w = Watch().started(1000).lap(31_600).lap(61_000).stopped(62_900)
    assertEquals(listOf(30_600L, 29_400L), w.laps); assertEquals("1:01.9", tenths(w.time(99_999))); assertEquals(61_900 + 100, w.started(5).time(105))
    assertEquals("1:02:03.4", tenths(3_723_456))
  }

  @Test fun words() {
    assertEquals("8 h 3 min", span(at(2026, 12, 31, 6, 45) - now)); assertEquals("1 min", span(10)); assertEquals("2 days 3 h", span(51 * 60 * MINUTE)); assertEquals("1 h", span(60 * MINUTE))
    assertEquals("5-minute timer is done", timerDone(5 * MINUTE)); assertEquals("1:30 timer is done", timerDone(90_000))
    assertEquals("Tomorrow, 17 h ahead", away(ZoneId.of("Asia/Tokyo"), now, la)); assertEquals("Today, 1 h ahead", away(ZoneId.of("America/Denver"), now, la))
    assertEquals("Tomorrow, 13½ h ahead", away(ZoneId.of("Asia/Kolkata"), now, la)); assertEquals("Today, same time", away(ZoneId.of("America/Tijuana"), now, la))
  }
}
