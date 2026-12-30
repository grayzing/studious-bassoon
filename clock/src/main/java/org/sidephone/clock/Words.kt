package org.sidephone.clock

import android.content.Context
import android.text.format.DateFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

fun Context.is24() = DateFormat.is24HourFormat(this)

fun Context.timeOfDay(minutes: Int): String {
  val m = "%02d".format(minutes % 60)
  return if (is24()) "${minutes / 60}:$m" else "${(minutes / 60 + 11) % 12 + 1}:$m ${if (minutes < 720) "AM" else "PM"}"
}

fun Context.timeOfDay(at: Long, zone: ZoneId = ZoneId.systemDefault()): String =
  Instant.ofEpochMilli(at).atZone(zone).let { timeOfDay(it.hour * 60 + it.minute) }

fun dayName(i: Int, short: Boolean = false): String = DayOfWeek.of(i + 1).getDisplayName(if (short) TextStyle.SHORT else TextStyle.FULL, Locale.getDefault())

fun repeats(days: Int): String = when (days) {
  0 -> "Once"
  EVERY_DAY -> "Every day"
  WEEKDAYS -> "Weekdays"
  WEEKENDS -> "Weekends"
  else -> (0..6).filter { days shr it and 1 == 1 }.joinToString(" ") { dayName(it, short = true) }
}

/** "8 h 3 min". Part of a minute counts as a whole one. */
fun span(ms: Long): String {
  val min = (ms + MINUTE - 1) / MINUTE
  val d = min / 1440; val h = min / 60 % 24; val m = min % 60
  return listOfNotNull(
    if (d > 0) "$d ${if (d == 1L) "day" else "days"}" else null, if (h > 0) "$h h" else null,
    if (d == 0L && (m > 0 || h == 0L)) "$m min" else null,
  ).joinToString(" ")
}

private fun hms(s: Long) = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)

/** What is left on a timer. It shows 0:01 until the very end. */
fun countdown(ms: Long) = hms((ms + 999) / 1000)
fun tenths(ms: Long) = hms(ms / 1000) + "." + ms / 100 % 10

fun timerDone(total: Long): String =
  if (total in MINUTE until 60 * MINUTE && total % MINUTE == 0L) "${total / MINUTE}-minute timer is done" else "${countdown(total)} timer is done"

/** "13½ h". Every time zone is a multiple of a quarter of an hour. */
private fun hours(ms: Long) = (ms / (60 * MINUTE)).let { h -> (if (h > 0) "$h" else "") + listOf("", "¼", "½", "¾")[(ms / (15 * MINUTE) % 4).toInt()] } + " h"

/** "Tomorrow, 14 h ahead" */
fun away(zone: ZoneId, now: Long, here: ZoneId = ZoneId.systemDefault()): String {
  val at = Instant.ofEpochMilli(now)
  val days = at.atZone(zone).toLocalDate().toEpochDay() - at.atZone(here).toLocalDate().toEpochDay()
  val day = if (days > 0) "Tomorrow" else if (days < 0) "Yesterday" else "Today"
  val diff = (zone.rules.getOffset(at).totalSeconds - here.rules.getOffset(at).totalSeconds) * 1000L
  return if (diff == 0L) "$day, same time" else "$day, ${hours(abs(diff))} ${if (diff > 0) "ahead" else "behind"}"
}
