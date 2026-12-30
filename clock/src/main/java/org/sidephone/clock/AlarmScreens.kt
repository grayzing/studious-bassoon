package org.sidephone.clock

import android.text.InputFilter
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import org.sidephone.ui.FILL
import org.sidephone.ui.MenuScreen
import org.sidephone.ui.R
import org.sidephone.ui.Screen
import org.sidephone.ui.ScreenActivity
import org.sidephone.ui.SideKey
import org.sidephone.ui.px

/** A list that shows a few rows at a time. 7, 9 and swiping turn the page. */
abstract class PagedScreen<T>(host: ScreenActivity) : Screen(host) {
  override val pagesBySwipe = true
  protected var page = 0
  protected abstract val items: List<T>
  protected abstract val rows: Int
  protected fun shown() = items.drop(page * rows).take(rows)
  protected fun fit() { page = page.coerceIn(0, maxOf(0, (items.size - 1) / rows)) }
  private val last get() = (page + 1) * rows >= items.size

  protected fun turn(by: Int) { page += by; fit(); host.redraw() }
  /** [words] is for when the button is alone in the bar. */
  protected fun pager(words: Boolean = false): View? =
    if (!last) look.button(R.drawable.ic_down, "More".takeIf { words }, "9", "More") { turn(1) }
    else if (page > 0) look.button(R.drawable.ic_up, "Earlier".takeIf { words }, "7", "Earlier") { turn(-1) } else null

  protected abstract fun open(item: T)

  override fun onKey(key: SideKey): Boolean {
    when (key) {
      SideKey.STAR -> back()
      SideKey.K7 -> turn(-1)
      SideKey.K9 -> turn(1)
      else -> open(shown().getOrNull((key.digit ?: return false) - 1) ?: return false)
    }
    return true
  }
}

class AlarmsScreen(host: ScreenActivity) : PagedScreen<Alarm>(host) {
  private var missing: Missing? = null
  override val items get() = Clock.alarms
  /** Large text needs three lines for what is missing. */
  override val rows get() = if (missing == null) 4 else if (host.resources.configuration.fontScale > 1.1f) 2 else 3

  override fun build(): View {
    val c = host
    missing = Missing.first(c)
    fit()
    val m = missing
    val list = shown().mapIndexed { i, a ->
      val again = if (a.snooze > 0) "Again at ${c.timeOfDay(a.snooze)}" else repeats(a.days)
      look.row(108, null, c.timeOfDay(a.minutes), "${i + 1}", sub = listOf(again, a.name).filter { it.isNotEmpty() }.joinToString(", "),
        value = if (a.snooze > 0) "Snoozed" else if (a.on) "On" else "Off", bold = a.active) { open(a) }
    }
    val views = mutableListOf<View>(look.status(time = true), look.header("Alarms", { back() }))
    if (m != null) { views += look.para(m.text); views += look.space(16) }
    views += if (list.isNotEmpty()) look.card(list).also { if (m == null) views += look.space(8) } else look.para("No alarms yet. Press 0 to add one.")
    views += look.gap()
    val add = look.button(R.drawable.ic_plus, if (m == null) "New alarm" else null, "0", "New alarm", main = m == null) { add() }
    val allow = m?.let { look.button(R.drawable.ic_settings, "Allow", "#", main = true) { allow() } }
    views += look.bar(if (m == null) 0 else 1, *listOfNotNull(add, allow, pager()).toTypedArray())
    return look.column(*views.toTypedArray())
  }

  private fun add() = host.push(TimeScreen(host, null))
  private fun allow() { missing?.let { runCatching { host.startActivity(it.settings) } } }
  override fun open(item: Alarm) = host.push(AlarmScreen(host, item.id))

  override fun onKey(key: SideKey): Boolean {
    when (key) {
      SideKey.K0 -> add()
      SideKey.POUND -> allow()
      else -> return super.onKey(key)
    }
    return true
  }
}

/** Sets the time of [alarm], or of a new one. */
class TimeScreen(host: ScreenActivity, private val alarm: Alarm?) : Screen(host) {
  private var typed = ""
  private val time get() = TypedTime(typed)

  /** 6:45 can be morning or evening, 18:45 and 0:45 can't. */
  private fun asks(minutes: Int) = !host.is24() && minutes / 60 in 1..12

  override fun build(): View {
    val t = time
    val at = t.minutes
    val rest = "00".drop(t.minute.length)
    val digits = SpannableStringBuilder((t.hour.ifEmpty { "0" }) + ":" + t.minute + rest).apply {
      val from = if (typed.isEmpty()) 0 else if (t.minute.isEmpty()) t.hour.length else length - rest.length
      setSpan(ForegroundColorSpan(look.muted), from, length, 0)
    }
    val sub = when {
      typed.isEmpty() -> "Type a time, like 6 4 5"
      at == null -> if (t.unfinished) "One more digit" else "Not a time. Erase a digit."
      asks(at) -> "Next, choose AM or PM"
      else -> "In " + span(nextRing(at, alarm?.days ?: 0, System.currentTimeMillis(), java.time.ZoneId.systemDefault()) - System.currentTimeMillis())
    }
    return look.column(
      look.status(time = true), look.header(if (alarm == null) "New alarm" else "Change time", { back() }, backKey = if (typed.isEmpty()) "*" else null),
      look.big(host, look.digits(digits, 96), sub),
      look.numberPad(::type, if (typed.isEmpty()) null else ::erase, if (at == null) null else if (asks(at)) "Next" else "Save", ::next),
    )
  }

  private fun type(d: Int) { if (typed.length < 4) { typed += d; host.redraw() } }
  private fun erase() { typed = typed.dropLast(1); host.redraw() }
  private fun next() { val at = time.minutes ?: return; if (asks(at)) host.push(HalfScreen(host, alarm, at % 720)) else host.saveTime(alarm, at) }

  override fun onKey(key: SideKey): Boolean {
    when (key) {
      SideKey.STAR -> if (typed.isEmpty()) back() else erase()
      SideKey.POUND -> next()
      else -> type(key.digit!!)
    }
    return true
  }
}

private fun ScreenActivity.saveTime(old: Alarm?, minutes: Int) {
  val a = (old?.let { Clock.alarm(it.id) } ?: Alarm(Clock.newId(), minutes)).copy(minutes = minutes, on = true, snooze = 0).planned(System.currentTimeMillis())
  Clock.put(a)
  popAll()
  push(AlarmsScreen(this))
  push(AlarmScreen(this, a.id))
}

/** Morning or evening. [minutes] is the time before noon. */
class HalfScreen(host: ScreenActivity, private val alarm: Alarm?, private val minutes: Int) : Screen(host) {
  override fun build(): View {
    val now = System.currentTimeMillis()
    fun row(key: String, icon: Int, at: Int) = look.row(108, look.icon(icon, 36), host.timeOfDay(at), key,
      sub = "In " + span(nextRing(at, alarm?.days ?: 0, now, java.time.ZoneId.systemDefault()) - now)) { host.saveTime(alarm, at) }
    return look.column(
      look.status(time = true), look.header(host.timeOfDay(minutes).substringBefore(' '), { back() }), look.space(8),
      look.card(listOf(row("1", R.drawable.ic_morning, minutes), row("2", R.drawable.ic_evening, minutes + 720))),
    )
  }

  override fun onKey(key: SideKey): Boolean {
    when (key) {
      SideKey.STAR -> back()
      SideKey.K1 -> host.saveTime(alarm, minutes)
      SideKey.K2 -> host.saveTime(alarm, minutes + 720)
      else -> return false
    }
    return true
  }
}

class AlarmScreen(host: ScreenActivity, private val id: Int) : MenuScreen(host, Clock.alarm(id)?.let { host.timeOfDay(it.minutes) } ?: "Alarm") {
  override fun rows() {
    val a = Clock.alarm(id) ?: return
    row(R.drawable.ic_bell, "Alarm", if (a.snooze > 0) "Snoozed" else if (a.on) "On" else "Off") { Clock.alarm(id)?.let { Clock.put(it.toggled(System.currentTimeMillis())) }; host.redraw() }
    row(R.drawable.ic_clock, "Time", host.timeOfDay(a.minutes)) { host.push(TimeScreen(host, a)) }
    // Three short days still fit beside the title.
    row(R.drawable.ic_repeat, "Repeat", if (Integer.bitCount(a.days) in 4..6 && a.days != WEEKDAYS) "${Integer.bitCount(a.days)} days" else repeats(a.days)) { host.push(RepeatScreen(host, id)) }
    row(R.drawable.ic_name, "Name", a.name.ifEmpty { "None" }.let { if (it.length > 14) it.take(13).trim() + "…" else it }) { host.push(NameScreen(host, id)) }
    row(R.drawable.ic_sound, "Sound", Sound.name(host, a.sound).let { if (it.length > 14) it.take(13).trim() + "…" else it }) { host.push(SoundScreen(host, id)) }
    row(R.drawable.ic_delete, "Delete", danger = true) { host.push(DeleteScreen(host, id)) }
  }
}

private fun setDays(id: Int, days: Int) { Clock.alarm(id)?.let { a -> Clock.put(a.copy(days = days).planned(System.currentTimeMillis())) } }

class RepeatScreen(host: ScreenActivity, private val id: Int) : MenuScreen(host, "Repeat") {
  override fun rows() {
    val days = Clock.alarm(id)?.days ?: 0
    val usual = listOf(0, EVERY_DAY, WEEKDAYS, WEEKENDS)
    for (d in usual) row(null, repeats(d), if (d == days) "Now" else null, bold = d == days) { setDays(id, d); back() }
    row(null, "Choose days", if (days !in usual) "Now" else null, bold = days !in usual) { host.push(DaysScreen(host, id)) }
  }
}

/** Monday to Friday, then the weekend, because 7 always goes back a page. */
class DaysScreen(host: ScreenActivity, private val id: Int) : PagedScreen<Int>(host) {
  override val items = (0..6).toList()
  override val rows = 5

  override fun build(): View {
    val days = Clock.alarm(id)?.days ?: 0
    val card = look.card(shown().mapIndexed { i, d ->
      val on = days shr d and 1 == 1
      look.row(80, null, dayName(d), "${i + 1}", value = if (on) "On" else "Off", bold = on) { open(d) }
    })
    val other = if (page == 0) look.button(R.drawable.ic_down, "Saturday, Sunday", "9") { turn(1) } else look.button(R.drawable.ic_up, "Monday to Friday", "7") { turn(-1) }
    return look.column(look.status(time = true), look.header("Choose days", { back() }), look.space(8), card, look.gap(), look.bar(0, other))
  }

  override fun open(item: Int) { setDays(id, (Clock.alarm(id)?.days ?: 0) xor (1 shl item)); host.redraw() }
}

class NameScreen(host: ScreenActivity, private val id: Int) : Screen(host) {
  override val writes = true
  private val field by lazy {
    EditText(host).apply {
      look.style(this, 34, 400, look.text, true)
      inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
      imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
      filters = arrayOf(InputFilter.LengthFilter(30))
      background = look.round(look.card, 28)
      hint = "Name"
      setHintTextColor(look.muted)
      setPadding(host.px(20), 0, host.px(20), 0)
      setText(Clock.alarm(this@NameScreen.id)?.name.orEmpty())
      setSelection(text.length)
      setOnEditorActionListener { _, _, _ -> save(); true }
    }
  }
  // Kept, so that what is being typed survives a redraw.
  private val view by lazy {
    look.column(look.status(time = true), look.header("Name", { back() }, look.button(null, "Save", null, main = true, height = 52) { save() }.apply { setPadding(host.px(20), 0, host.px(20), 0) }, backKey = null), look.space(8), field).apply {
      field.layoutParams = LinearLayout.LayoutParams(FILL, host.px(84)).apply { marginStart = host.px(12); marginEnd = host.px(12) }
    }
  }
  private val keyboard get() = host.getSystemService(InputMethodManager::class.java)

  override fun build(): View { field.post { field.requestFocus(); keyboard.showSoftInput(field, 0) }; return view }
  override fun onHide() { keyboard.hideSoftInputFromWindow(field.windowToken, 0) }
  private fun save() { Clock.alarm(id)?.let { Clock.put(it.copy(name = field.text.toString().trim())) }; back() }
  override fun onKey(key: SideKey) = false
}

/** Picking a sound plays it. */
class SoundScreen(host: ScreenActivity, private val id: Int) : PagedScreen<Pair<String, String>>(host) {
  private val sound = Sound(host)
  override val items = Sound.all(host)
  override val rows = 5
  init { page = maxOf(0, items.indexOfFirst { it.second == Clock.alarm(id)?.sound }) / rows }

  override fun build(): View {
    val now = Clock.alarm(id)?.sound
    val card = look.card(shown().mapIndexed { i, s -> look.row(80, null, s.first, "${i + 1}", value = if (s.second == now) "Now" else null, bold = s.second == now) { open(s) } })
    return look.column(*listOfNotNull(look.status(time = true), look.header("Sound", { back() }), look.space(8), card, look.gap(), pager(words = true)?.let { look.bar(0, it) }).toTypedArray())
  }

  override fun open(item: Pair<String, String>) {
    Clock.alarm(id)?.let { Clock.put(it.copy(sound = item.second)) }
    sound.play(item.second, preview = true)
    host.redraw()
  }

  override fun onHide() = sound.stop()
}

class DeleteScreen(host: ScreenActivity, private val id: Int) : MenuScreen(host, "Delete alarm?") {
  override val note get() = Clock.alarm(id)?.let { a -> "The ${host.timeOfDay(a.minutes)} alarm${if (a.name.isEmpty()) "" else ", ${a.name},"} will be gone." }
  override fun rows() {
    row(R.drawable.ic_check, "Keep it") { back() }
    row(R.drawable.ic_delete, "Delete", danger = true) { Clock.setAlarms(Clock.alarms.filter { it.id != id }); host.popAll(); host.push(AlarmsScreen(host)) }
  }
}
