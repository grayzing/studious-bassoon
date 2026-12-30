package org.sidephone.clock

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

const val MINUTE = 60_000L
const val SNOOZE = 9 * MINUTE
/** Rings for this long. An alarm found to be later than this counts as missed. */
const val RINGS_FOR = 10 * MINUTE

/**
 * [minutes] is the time of day. [days] has bit 0 for Monday to bit 6 for Sunday, and 0 rings once.
 * [due] is when it rings next, and [snooze] when it rings again after a snooze, or 0.
 */
data class Alarm(
  val id: Int, val minutes: Int, val days: Int = 0, val name: String = "", val sound: String = "",
  val on: Boolean = true, val due: Long = 0, val snooze: Long = 0,
) {
  val active get() = on || snooze > 0
  /** When it rings next, or null. */
  val next: Long? get() = listOfNotNull(due.takeIf { on }, snooze.takeIf { it > 0 }).minOrNull()

  /** Sets [due] to the first time that comes after [now]. */
  fun planned(now: Long, zone: ZoneId = ZoneId.systemDefault()) = copy(due = nextRing(minutes, days, now, zone))

  /** What is left of it once it has started ringing. */
  fun rung(now: Long, zone: ZoneId = ZoneId.systemDefault()): Alarm {
    val spent = on && due <= now
    val rest = copy(snooze = if (snooze <= now) 0 else snooze)
    return if (!spent) rest else if (days == 0) rest.copy(on = false) else rest.planned(now, zone)
  }

  fun toggled(now: Long) = when {
    snooze > 0 -> copy(snooze = 0, on = on && days != 0)
    on -> copy(on = false)
    else -> copy(on = true).planned(now)
  }
}

const val WEEKDAYS = 0b0011111
const val WEEKENDS = 0b1100000
const val EVERY_DAY = 0b1111111

fun nextRing(minutes: Int, days: Int, now: Long, zone: ZoneId): Long {
  val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
  return (0L..8L).map { today.plusDays(it) }
    .filter { days == 0 || days shr (it.dayOfWeek.value - 1) and 1 == 1 }
    .map { ZonedDateTime.of(it, LocalTime.of(minutes / 60, minutes % 60), zone).toInstant().toEpochMilli() }
    .first { it > now }
}

/** Times are from SystemClock.elapsedRealtime, so changing the phone's clock doesn't move them. */
data class Timer(val total: Long = 0, val left: Long = 0, val end: Long = 0) {
  val running get() = end > 0
  val paused get() = !running && left > 0
  fun left(now: Long) = if (running) maxOf(0, end - now) else left
  fun paused(now: Long) = copy(left = maxOf(1, left(now)), end = 0)
  fun resumed(now: Long) = copy(left = 0, end = now + left)
}

data class Watch(val before: Long = 0, val since: Long = 0, val laps: List<Long> = emptyList()) {
  val running get() = since > 0
  val used get() = running || before > 0
  fun time(now: Long) = before + if (running) now - since else 0
  fun started(now: Long) = copy(since = now)
  fun stopped(now: Long) = copy(before = time(now), since = 0)
  /** [laps] holds the length of each lap, oldest first. */
  fun lap(now: Long) = copy(laps = laps + (time(now) - laps.sum()))
}

/**
 * A time as it is being typed. One or two digits are an hour, and the rest are minutes: 7 is 7:00,
 * 645 is 6:45 and 1230 is 12:30. [minutes] is null while it isn't a time.
 */
class TypedTime(digits: String) {
  private val hourDigits = when {
    digits.length == 4 || digits.startsWith("0") -> 2
    digits.length == 3 -> 1
    (digits.toIntOrNull() ?: 0) > 23 -> 1
    else -> 2
  }
  val hour = digits.take(hourDigits)
  val minute = digits.drop(hourDigits)
  /** More digits could still make it a time. */
  val unfinished = minute.length == 1 && minute[0] < '6' && hour.toInt() < 24
  val minutes: Int? = if (hour.isEmpty() || minute.length == 1 || hour.toInt() > 23 || (minute.toIntOrNull() ?: 0) > 59) null
    else hour.toInt() * 60 + (minute.toIntOrNull() ?: 0)
}

/** Digits typed for a timer fill up from the right: 500 is 5 minutes. */
fun typedTimer(digits: String): Long {
  val d = digits.padStart(6, '0')
  return ((d.substring(0, 2).toLong() * 60 + d.substring(2, 4).toLong()) * 60 + d.substring(4).toLong()) * 1000
}

fun typedTimerText(digits: String): String {
  val d = digits.trimStart('0').padStart(3, '0')
  return if (d.length <= 4) "${d.dropLast(2)}:${d.takeLast(2)}" else "${d.dropLast(4)}:${d.takeLast(4).take(2)}:${d.takeLast(2)}"
}
