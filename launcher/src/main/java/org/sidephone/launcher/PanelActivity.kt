package org.sidephone.launcher

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import org.sidephone.ui.Look
import org.sidephone.ui.R
import org.sidephone.ui.Screen
import org.sidephone.ui.SideKey
import org.sidephone.ui.WRAP
import org.sidephone.ui.px

/** The pull-down: notifications and three quick controls. */
class PanelActivity : LauncherActivity() {
  var torch = false
    private set
  private val camera by lazy { getSystemService(CameraManager::class.java) }
  private val torchId by lazy {
    runCatching { camera.cameraIdList.firstOrNull { camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrNull()
  }
  private val torchState = object : CameraManager.TorchCallback() {
    override fun onTorchModeChanged(id: String, on: Boolean) { if (id == torchId && torch != on) { torch = on; refresh() } }
  }

  override fun first(): Screen = PanelScreen(this)
  override fun onCreate(state: Bundle?) { super.onCreate(state); camera.registerTorchCallback(torchState, Handler(Looper.getMainLooper())) }
  override fun onDestroy() { camera.unregisterTorchCallback(torchState); super.onDestroy() }
  /** Always opens on notifications, not on whatever was left open. */
  override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); popAll(); (top as PanelScreen).reset() }
  override fun onRootBack() = finish()
  fun toggleTorch() { torchId?.let { runCatching { camera.setTorchMode(it, !torch) } } }

  companion object {
    fun open(c: Context) = c.startActivity(Intent(c, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
  }
}

fun Look.noteRow(c: Context, note: Note, key: String, show: Prefs.Show, onClick: () -> Unit): View {
  val icon = when (Apps.all.firstOrNull { it.pkg == note.pkg }?.icon) {
    null -> icon(R.drawable.ic_bell, 40)
    else -> android.widget.ImageView(c).apply { setImageDrawable(Apps.all.first { it.pkg == note.pkg }.icon); layoutParams = LinearLayout.LayoutParams(c.px(42), c.px(42)) }
  }
  val time = if (System.currentTimeMillis() - note.time < 60_000) "Now" else DateUtils.formatDateTime(c, note.time, if (DateUtils.isToday(note.time)) DateUtils.FORMAT_SHOW_TIME else DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY)
    .replace(Regex("\\s?[AP]M$", RegexOption.IGNORE_CASE), "")
  return row(98, icon, note.title, key, sub = if (show == Prefs.Show.ALL) note.text else "New notification", value = time, bold = true, onClick = onClick)
}

class PanelScreen(private val panel: PanelActivity) : Screen(panel) {
  override val pagesBySwipe = true
  private var page = 0
  /** Set when 8 was pressed to see Wi-Fi, light and sound while something plays. */
  private var controls = false
  private val media get() = if (controls) null else Media.now
  private val rows get() = if (media != null) 2 else 3
  // What the card already shows is not listed again.
  private val notes get() = Notes.all.filter { !(it.media && it.pkg == media?.pkg) }
  private fun shown() = notes.drop(page * rows).take(rows)
  private val more get() = notes.size > (page + 1) * rows
  private val audio = panel.getSystemService(AudioManager::class.java)
  private val wifi = panel.applicationContext.getSystemService(WifiManager::class.java)

  override fun build(): View {
    val c = panel
    page = page.coerceIn(0, maxOf(0, (notes.size - 1) / rows))
    val list: View = when {
      !Owner.hasNotes(c) -> look.para("Notifications can't be shown yet. Press # for Settings, then Pull-down.")
      notes.isEmpty() -> look.para("No new notifications.")
      else -> look.card(shown().mapIndexed { i, n -> look.noteRow(c, n, "${i + 1}", Prefs.Show.ALL) { open(n) } })
    }
    val tiles = LinearLayout(c).apply {
      setPadding(c.px(12), 0, c.px(12), 0)
      addView(control(R.drawable.ic_wifi, "Wi-Fi", if (wifi.isWifiEnabled) "On" else "Off", "4", ::toggleWifi), LinearLayout.LayoutParams(0, c.px(112), 1f))
      addView(control(R.drawable.ic_torch, "Light", if (panel.torch) "On" else "Off", "5", panel::toggleTorch), LinearLayout.LayoutParams(0, c.px(112), 1f).apply { marginStart = c.px(10) })
      addView(control(R.drawable.ic_sound, "Sound", if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) "Ring" else if (audio.ringerMode == AudioManager.RINGER_MODE_VIBRATE) "Vibrate" else "Silent", "6", ::toggleSound), LinearLayout.LayoutParams(0, c.px(112), 1f).apply { marginStart = c.px(10) })
    }
    val swap = when {
      Media.now == null -> null
      controls -> look.button(R.drawable.ic_music, null, "8", "Show what is playing", height = 52) { swap() }
      else -> look.button(R.drawable.ic_wifi, null, "8", "Show Wi-Fi, light and sound", height = 52) { swap() }
    }
    val clear = Notes.all.any { it.clearable }
    val buttons = listOfNotNull(
      if (clear) look.button(null, "Clear all", "0") { Notes.clearAll() } else null,
      if (more) look.button(R.drawable.ic_down, null, "9", "Older") { turn(1) } else if (page > 0) look.button(R.drawable.ic_up, null, "7", "Newer") { turn(-1) } else null,
      look.button(R.drawable.ic_settings, if (clear) null else "Settings", "#", "Settings") { host.push(SettingsScreen(host)) },
    )
    return look.column(look.status(time = true), look.header("Notifications", { back() }, swap), look.space(4), list, look.gap(), media?.let { look.mediaCard(c, it, lines = 2) } ?: tiles, look.bar(0, *buttons.toTypedArray()))
  }

  private fun control(icon: Int, name: String, state: String, key: String, onClick: () -> Unit) = LinearLayout(panel).apply {
    val c = panel
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER_VERTICAL
    background = look.round(look.card, 28)
    setPadding(c.px(16), 0, c.px(12), 0)
    addView(LinearLayout(c).apply {
      gravity = Gravity.CENTER_VERTICAL
      addView(look.icon(icon, 36))
      addView(look.gap().apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
      addView(look.badge(key))
    })
    addView(look.label(state, 25, 500, grows = false), LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = c.px(10) })
    contentDescription = "$name, $state, key $key"
    setOnClickListener { onClick() }
  }

  fun reset() { controls = false; page = 0; host.redraw() }
  private fun swap() { controls = !controls; page = 0; host.redraw() }
  private fun turn(by: Int) { page = maxOf(0, page + by); host.redraw() }
  private fun open(n: Note) { Notes.open(n); panel.finish() }

  private fun toggleWifi() {
    @Suppress("DEPRECATION")
    // Only a Device Owner may switch Wi-Fi itself. Otherwise Android's own switch opens.
    if (Owner.isOwner(panel) && wifi.setWifiEnabled(!wifi.isWifiEnabled)) panel.window.decorView.postDelayed({ panel.refresh() }, 800)
    else panel.startActivity(Intent(Settings.Panel.ACTION_WIFI))
  }

  private fun toggleSound() {
    runCatching { audio.ringerMode = if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL }
    host.redraw()
  }

  override fun onKey(key: SideKey): Boolean {
    if (media != null && mediaKey(key)) return true
    when (key) {
      SideKey.K0 -> Notes.clearAll()
      SideKey.K1, SideKey.K2, SideKey.K3 -> shown().getOrNull(key.digit!! - 1)?.let(::open)
      SideKey.K4 -> toggleWifi()
      SideKey.K5 -> panel.toggleTorch()
      SideKey.K6 -> toggleSound()
      SideKey.K7 -> turn(-1)
      SideKey.K8 -> if (Media.now != null) swap()
      SideKey.K9 -> if (more) turn(1)
      SideKey.STAR -> back()
      SideKey.POUND -> host.push(SettingsScreen(host))
      else -> return false
    }
    return true
  }
}
