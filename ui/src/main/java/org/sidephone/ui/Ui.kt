package org.sidephone.ui

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.BatteryManager
import android.telephony.SignalStrength
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import kotlin.math.min
import kotlin.math.roundToInt

/** Sizes in docs/design-rules.md are pixels on the 240 dpi display. */
fun Context.px(designPx: Int): Int = (designPx * resources.displayMetrics.densityDpi / 240f).roundToInt()

private val fonts = HashMap<Int, Typeface>()
fun Context.inter(weight: Int): Typeface = fonts.getOrPut(weight) {
  Typeface.Builder(assets, "inter.ttf").setFontVariationSettings("'wght' $weight").setWeight(weight).build() ?: Typeface.DEFAULT
}

const val FILL = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** Colours for one screen. Over a photo the cards are see-through and always dark. */
class Look(private val c: Context, val photo: Boolean = false) {
  val text = if (photo) Color.parseColor("#EDEDF0") else c.getColor(R.color.text)
  val muted = if (photo) text else c.getColor(R.color.muted)
  val card = if (photo) Color.parseColor("#C71D1D20") else c.getColor(R.color.card)
  val key = if (photo) Color.parseColor("#45454C") else c.getColor(R.color.key)
  val divider = if (photo) Color.parseColor("#38EDEDF0") else c.getColor(R.color.divider)
  val accent = c.getColor(R.color.accent)
  val danger = c.getColor(R.color.danger)

  fun round(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = c.px(radius).toFloat() }
  private fun press(content: Drawable?, radius: Int) = RippleDrawable(ColorStateList.valueOf(key), content, round(Color.WHITE, radius))

  fun label(s: CharSequence, size: Int, weight: Int = 400, color: Int = text, grows: Boolean = true) = TextView(c).apply { style(this, size, weight, color, grows); text = s }

  fun style(v: TextView, size: Int, weight: Int, color: Int, grows: Boolean) {
    // Titles, buttons and badges grow by at most 10% with the system text size.
    val scale = c.resources.configuration.fontScale.let { if (grows) it else min(it, 1.1f) }
    v.setTextSize(TypedValue.COMPLEX_UNIT_PX, c.px(size) * scale)
    v.typeface = c.inter(weight)
    v.setTextColor(color)
    v.includeFontPadding = false
    v.maxLines = 1
    v.ellipsize = TextUtils.TruncateAt.END
  }

  fun clock(size: Int, weight: Int, color: Int, format12: String, format24: String, grows: Boolean = false) = TextClock(c).apply {
    style(this, size, weight, color, grows)
    fontFeatureSettings = "tnum"
    format12Hour = format12
    format24Hour = format24
  }

  fun badge(k: String) = label(k, 23, 600, grows = false).apply {
    gravity = Gravity.CENTER
    background = round(key, 11)
    minWidth = c.px(32)
    setPadding(c.px(6), 0, c.px(6), 0)
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    layoutParams = LinearLayout.LayoutParams(WRAP, c.px(34))
  }

  fun count(n: Int) = label(if (n > 99) "99+" else "$n", 24, 600, Color.WHITE, grows = false).apply {
    gravity = Gravity.CENTER
    background = round(accent, 18)
    minWidth = c.px(36)
    setPadding(c.px(8), 0, c.px(8), 0)
    layoutParams = LinearLayout.LayoutParams(WRAP, c.px(36)).apply { marginStart = c.px(12) }
  }

  fun icon(res: Int, size: Int, color: Int = text) = ImageView(c).apply {
    setImageResource(res)
    imageTintList = ColorStateList.valueOf(color)
    layoutParams = LinearLayout.LayoutParams(c.px(size), c.px(size))
  }

  /** A pill button. [spoken] is read by TalkBack, followed by the key. */
  fun button(icon: Int?, label: String?, key: String?, spoken: String = label!!, main: Boolean = false, inCard: Boolean = false, height: Int = 64, onClick: () -> Unit) = LinearLayout(c).apply {
    gravity = Gravity.CENTER
    background = press(round(if (main) accent else if (inCard) this@Look.key else card, height / 2), height / 2)
    minimumHeight = c.px(height)
    setPadding(c.px(if (height < 64) 8 else 16), 0, c.px(if (height < 64) 10 else 16), 0)
    val color = if (main) Color.WHITE else text
    if (icon != null) addView(icon(icon, if (height < 64) 32 else 34, color))
    if (label != null) addView(label(label, 28, 500, color, grows = false).apply { layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = c.px(if (icon != null) 10 else 0) } })
    if (key != null) addView(badge(key).apply { (layoutParams as LinearLayout.LayoutParams).marginStart = c.px(if (icon == null && label == null) 0 else if (height < 64) 4 else 10); if (inCard) background = round(card, 11) })
    contentDescription = if (key != null) "$spoken, key $key" else spoken
    setOnClickListener { onClick() }
  }

  /** A row in a card. [end] sits before the key badge. [live] stands in for [value] when it changes by itself. */
  fun row(height: Int, start: View?, title: String, key: String?, sub: String? = null, value: String? = null, end: View? = null, bold: Boolean = false, lit: Boolean = false, danger: Boolean = false, live: TextView? = null, onClick: (() -> Unit)?) = LinearLayout(c).apply {
    gravity = Gravity.CENTER_VERTICAL
    background = press(if (lit) round(this@Look.key, 0) else null, 0)
    setPadding(c.px(20), 0, c.px(18), 0)
    layoutParams = LinearLayout.LayoutParams(FILL, c.px(height))
    if (start != null) addView(start)
    val words = LinearLayout(c).apply {
      orientation = LinearLayout.VERTICAL
      layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = if (start != null) c.px(18) else 0; marginEnd = c.px(12) }
      val head = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
      head.addView(label(title, 31, if (bold) 600 else 500, if (danger) this@Look.danger else text, grows = value == null && live == null), LinearLayout.LayoutParams(0, WRAP, 1f))
      val right = live ?: value?.let { label(it, if (sub != null) 23 else 25, 400, muted, grows = false) }
      if (right != null) head.addView(right, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = c.px(10) })
      addView(head)
      if (sub != null) addView(label(sub, 25, 400, muted), LinearLayout.LayoutParams(FILL, WRAP).apply { topMargin = c.px(4) })
    }
    addView(words)
    if (end != null) addView(end)
    if (key != null) addView(badge(key).apply { (layoutParams as LinearLayout.LayoutParams).marginStart = c.px(if (end != null) 12 else 0); if (lit) background = round(card, 11) })
    contentDescription = listOfNotNull(title, value ?: live?.text, sub, (end as? TextView)?.let { "${it.text} new" }, key?.let { "key $it" }).joinToString(", ")
    if (onClick != null) setOnClickListener { onClick() }
  }

  fun card(rows: List<View>) = LinearLayout(c).apply {
    orientation = LinearLayout.VERTICAL
    background = round(card, 28)
    clipToOutline = true
    rows.forEachIndexed { i, r ->
      if (i > 0) addView(View(c).apply { setBackgroundColor(divider) }, LinearLayout.LayoutParams(FILL, c.px(2)))
      addView(r)
    }
    layoutParams = LinearLayout.LayoutParams(FILL, WRAP).apply { marginStart = c.px(12); marginEnd = c.px(12) }
  }

  fun column(vararg views: View) = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; views.forEach { addView(it) } }
  fun gap() = View(c).apply { layoutParams = LinearLayout.LayoutParams(FILL, 0, 1f) }
  fun space(h: Int) = View(c).apply { layoutParams = LinearLayout.LayoutParams(FILL, c.px(h)) }

  /** Rows of buttons laid out like the keypad. A null leaves its place empty. */
  fun pad(rows: List<List<View?>>) = column(*rows.mapIndexed { r, row ->
    LinearLayout(c).apply {
      setPadding(c.px(12), 0, c.px(12), 0)
      row.forEachIndexed { i, b ->
        addView((b ?: View(c)).apply { setPadding(0, 0, 0, 0) }, LinearLayout.LayoutParams(0, c.px(64), 1f).apply { if (i > 0) marginStart = c.px(10) })
      }
      layoutParams = LinearLayout.LayoutParams(FILL, WRAP).apply { bottomMargin = c.px(if (r < rows.size - 1) 10 else 12) }
    }
  }.toTypedArray())

  /** Keys 1 to 9 with their letters, for finding something by its name. */
  fun letterPad(type: (String) -> Unit) = pad((1..9).map { d ->
    val letters = lettersFor(d).drop(1).uppercase()
    button(null, letters.ifEmpty { null }, "$d", letters.ifEmpty { "1" }) { type(lettersFor(d)) }
  }.chunked(3))

  /** The buttons along the bottom. The one at [wide] takes the room that is left. */
  fun bar(wide: Int, vararg buttons: View) = LinearLayout(c).apply {
    setPadding(c.px(12), c.px(12), c.px(12), c.px(12))
    buttons.forEachIndexed { i, b ->
      addView(b, LinearLayout.LayoutParams(if (i == wide) 0 else WRAP, c.px(64), if (i == wide) 1f else 0f).apply { if (i > 0) marginStart = c.px(10) })
    }
    layoutParams = LinearLayout.LayoutParams(FILL, c.px(88))
  }

  fun header(title: String, back: () -> Unit, end: View? = null, backKey: String? = "*") = LinearLayout(c).apply {
    gravity = Gravity.CENTER_VERTICAL
    setPadding(c.px(12), 0, c.px(12), 0)
    addView(button(R.drawable.ic_back, null, backKey, "Back", height = 52, onClick = back), LinearLayout.LayoutParams(WRAP, c.px(52)))
    addView(label(title, 30, 600, grows = false).apply { isAccessibilityHeading = true }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = c.px(12) })
    if (end != null) addView(end, LinearLayout.LayoutParams(WRAP, c.px(52)))
    layoutParams = LinearLayout.LayoutParams(FILL, c.px(68))
  }

  fun para(s: String) = label(s, 28).apply {
    maxLines = 20
    ellipsize = null
    setLineSpacing(0f, 1.12f)
    layoutParams = LinearLayout.LayoutParams(FILL, WRAP).apply { marginStart = c.px(24); marginEnd = c.px(24); topMargin = c.px(12) }
  }

  fun status(time: Boolean) = StatusLine(c, this, time)
}

/** Signal, time and battery. The suite's screens hide Android's status bar and show this. */
@SuppressLint("ViewConstructor")
class StatusLine(c: Context, look: Look, time: Boolean) : LinearLayout(c) {
  private val signal = SignalBars(c, look.muted)
  private val battery = BatteryShape(c, look.muted)
  private val percent = look.label("", 23, 500, look.muted, grows = false)

  private val power = object : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
      val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / maxOf(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100))
      val charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
      battery.level = level
      battery.charging = charging
      battery.invalidate()
      percent.text = "$level%"
      percent.contentDescription = "Battery $level%" + if (charging) ", charging" else ""
    }
  }

  private inner class Bars : TelephonyCallback(), TelephonyCallback.SignalStrengthsListener {
    override fun onSignalStrengthsChanged(s: SignalStrength) { signal.level = s.level; signal.contentDescription = "Signal, ${s.level} of 4 bars"; signal.invalidate() }
  }
  private var bars: Bars? = null

  init {
    gravity = Gravity.CENTER_VERTICAL
    setPadding(c.px(24), c.px(4), c.px(24), 0)
    addView(signal, LayoutParams(c.px(30), c.px(22)))
    addView(View(c), LayoutParams(0, 1, 1f))
    if (time) addView(look.clock(23, 500, look.muted, "h:mm", "H:mm"), LayoutParams(WRAP, WRAP).apply { marginEnd = c.px(14) })
    addView(battery, LayoutParams(c.px(36), c.px(20)).apply { marginEnd = c.px(6) })
    addView(percent)
    layoutParams = LayoutParams(FILL, c.px(32))
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    context.registerReceiver(power, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    bars = Bars().also { b -> runCatching { context.getSystemService(TelephonyManager::class.java).registerTelephonyCallback(context.mainExecutor, b) } }
  }

  override fun onDetachedFromWindow() {
    context.unregisterReceiver(power)
    bars?.let { b -> runCatching { context.getSystemService(TelephonyManager::class.java).unregisterTelephonyCallback(b) } }
    super.onDetachedFromWindow()
  }
}

private class SignalBars(c: Context, private val color: Int) : View(c) {
  var level = 0
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  override fun onDraw(canvas: Canvas) {
    val u = width / 30f
    for (i in 0..3) {
      paint.color = color
      if (i >= level) paint.alpha = 90
      canvas.drawRoundRect(i * 8 * u, (15 - i * 5) * u, (i * 8 + 5) * u, 22 * u, 1.5f * u, 1.5f * u, paint)
    }
  }
}

private class BatteryShape(c: Context, private val color: Int) : View(c) {
  var level = 0
  var charging = false
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  override fun onDraw(canvas: Canvas) {
    val u = width / 36f
    paint.color = color
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2 * u
    canvas.drawRoundRect(u, u, 31 * u, 19 * u, 5 * u, 5 * u, paint)
    paint.strokeCap = Paint.Cap.ROUND
    canvas.drawLine(34.5f * u, 7 * u, 34.5f * u, 13 * u, paint)
    if (charging) {
      canvas.drawLine(12 * u, 10 * u, 20 * u, 10 * u, paint)
      canvas.drawLine(16 * u, 6 * u, 16 * u, 14 * u, paint)
      return
    }
    paint.style = Paint.Style.FILL
    canvas.drawRoundRect(4.5f * u, 4.5f * u, (4.5f + 23 * level / 100f) * u, 15.5f * u, 2 * u, 2 * u, paint)
  }
}
