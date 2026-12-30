package org.sidephone.launcher

import android.app.KeyguardManager
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

private class Row(val icon: Int, val title: String, val value: String?, val run: () -> Unit)

/** A titled list of rows, each on its own number key. */
abstract class MenuScreen(host: ScreenActivity, private val title: String) : Screen(host) {
  private val rows = mutableListOf<Row>()
  protected fun row(icon: Int, title: String, value: String? = null, run: () -> Unit) { rows += Row(icon, title, value, run) }
  protected abstract fun rows()
  protected open val note: String? = null

  override fun build(): View {
    rows.clear()
    rows()
    val card = look.card(rows.mapIndexed { i, r -> look.row(84, look.icon(r.icon, 36), r.title, "${i + 1}", value = r.value) { r.run() } })
    return look.column(*listOfNotNull(look.status(time = true), look.header(title, { back() }), look.space(8), card, note?.let(look::para)).toTypedArray())
  }

  override fun onKey(key: SideKey): Boolean {
    if (key == SideKey.STAR) back() else rows.getOrNull((key.digit ?: return false) - 1)?.run?.invoke() ?: return false
    return true
  }
}

private fun onOff(b: Boolean) = if (b) "On" else "Off"

class SettingsScreen(host: ScreenActivity) : MenuScreen(host, "Settings") {
  override fun rows() {
    val prefs = Prefs(host)
    row(R.drawable.ic_gallery, "Wallpaper", if (Wallpaper.exists(host)) "Photo" else "None") { host.push(WallpaperScreen(host)) }
    row(R.drawable.ic_lock, "Lock screen", if (!Owner.canLock(host)) "Set up" else onOff(prefs.lock)) { host.push(LockSettingsScreen(host)) }
    row(R.drawable.ic_pull, "Pull-down", if (!Owner.canReplaceShade(host)) "Set up" else onOff(prefs.pullDown)) {
      if (!Owner.canReplaceShade(host)) host.push(SetupScreen(host)) else {
        prefs.pullDown = !prefs.pullDown
        Owner.apply(host)
        Notes.refreshStrip()
        host.redraw()
      }
    }
    row(R.drawable.ic_kiosk, "Kiosk mode", if (!Owner.isOwner(host)) "Set up" else onOff(prefs.kiosk)) {
      host.push(if (Owner.isOwner(host)) KioskScreen(host) else SetupScreen(host))
    }
    row(R.drawable.ic_keypad, "Keys") { host.push(KeysScreen(host)) }
    row(R.drawable.ic_phone_device, "Phone settings") { host.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
  }
}

class KioskScreen(host: ScreenActivity) : MenuScreen(host, "Kiosk mode") {
  override val note get() = "Hides Android's bars in every app. The PIN screen and power menu stay."
  override fun rows() {
    val prefs = Prefs(host)
    row(R.drawable.ic_kiosk, "Kiosk mode", onOff(prefs.kiosk)) {
      prefs.kiosk = !prefs.kiosk
      if (prefs.kiosk) { Owner.apply(host); Owner.applyKiosk(host) } else { Owner.applyKiosk(host); Owner.apply(host) }
      host.redraw()
    }
    row(R.drawable.ic_settings, "Setup") { host.push(SetupScreen(host)) }
  }
}

class WallpaperScreen(host: ScreenActivity) : MenuScreen(host, "Wallpaper") {
  override val note get() = "The photo goes behind the lock screen. Bright photos are darkened so the clock stays readable."
  override fun rows() {
    row(R.drawable.ic_gallery, "Choose a photo") {
      host.startActivity(Intent(host, PickPhotoActivity::class.java))
    }
    if (Wallpaper.exists(host)) row(R.drawable.ic_erase, "Use no photo") { Wallpaper.remove(host); host.redraw() }
  }
}

/** Opens Android's file picker and saves the chosen photo. */
class PickPhotoActivity : android.app.Activity() {
  override fun onCreate(state: android.os.Bundle?) {
    super.onCreate(state)
    if (state == null) runCatching {
      @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 1)
    }.onFailure { finish() }
  }

  @Deprecated("Deprecated in Java")
  override fun onActivityResult(request: Int, result: Int, data: Intent?) {
    val uri = data?.data
    if (result != RESULT_OK || uri == null) return finish()
    val size = windowManager.maximumWindowMetrics.bounds
    thread {
      val saved = runCatching { Wallpaper.save(applicationContext, uri, size.width(), size.height()) }.isSuccess
      runOnUiThread {
        Toast.makeText(this, if (saved) "Photo set" else "That photo can't be opened. Try another one.", Toast.LENGTH_SHORT).show()
        finish()
      }
    }
  }
}

class LockSettingsScreen(host: ScreenActivity) : MenuScreen(host, "Lock screen") {
  override val note get() = if (host.getSystemService(KeyguardManager::class.java).isDeviceSecure) "Unlock opens Android's own PIN screen. Turned off, Android's lock screen shows instead."
    else "This phone has no PIN, so anyone can unlock it. Set one in Phone settings, Security."

  override fun rows() {
    val prefs = Prefs(host)
    if (Owner.canLock(host)) row(R.drawable.ic_lock, "This lock screen", onOff(prefs.lock)) { prefs.lock = !prefs.lock; host.redraw() }
    else row(R.drawable.ic_lock, "Set it up") { host.push(SetupScreen(host)) }
    row(R.drawable.ic_message, "Notifications", prefs.show.label) { prefs.show = Prefs.Show.entries[(prefs.show.ordinal + 1) % 3]; host.redraw() }
  }
}

class SetupScreen(host: ScreenActivity) : MenuScreen(host, "Setup") {
  override val note get() = "Device Owner is set from a computer."
  private fun state(b: Boolean) = if (b) "Done" else "Not yet"
  private fun go(i: Intent) { runCatching { host.startActivity(i) } }

  override fun rows() {
    val home = Owner.isHome(host)
    row(R.drawable.ic_grid, "Home app", state(home)) {
      @Suppress("DEPRECATION")
      if (!home) host.startActivityForResult(host.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME), 2)
    }
    row(R.drawable.ic_bell, "Notifications", state(Owner.hasNotes(host))) { go(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
    row(R.drawable.ic_pull, "Show on top", state(Owner.canOverlay(host))) { go(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${host.packageName}"))) }
    row(R.drawable.ic_up, "Top edge", state(TopEdge.isOn(host))) { go(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    row(R.drawable.ic_settings, "Device Owner", state(Owner.isOwner(host))) { if (Owner.isOwner(host)) host.push(GiveUpScreen(host)) }
  }
}

class GiveUpScreen(host: ScreenActivity) : MenuScreen(host, "Device Owner") {
  override val note get() = "Giving it up turns off the pull-down and kiosk mode. Getting it back needs a computer."
  override fun rows() = row(R.drawable.ic_erase, "Give it up") { Owner.giveUp(host); Notes.refreshStrip(); back() }
}

/** The key map. It has to explain 7 and 9, which are not always labelled. */
class KeysScreen(host: ScreenActivity) : Screen(host) {
  override fun build(): View {
    fun line(k: String, what: String) = LinearLayout(host).apply {
      gravity = android.view.Gravity.CENTER_VERTICAL
      setPadding(host.px(20), 0, host.px(18), 0)
      addView(look.badge(k))
      addView(look.label(what, 28) as TextView, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = host.px(18) })
      layoutParams = LinearLayout.LayoutParams(FILL, host.px(80))
    }
    return look.column(
      look.status(time = true), look.header("Keys", { back() }), look.space(8),
      look.card(listOf(line("1–6", "Open the item on that row"), line("7", "Previous page"), line("9", "Next page"), line("0", "Find, Clear all, Camera"), line("*", "Go back or erase"), line("#", "Pull-down, open, unlock"))),
    )
  }

  override fun onKey(key: SideKey): Boolean { if (key == SideKey.STAR) back(); return true }
}
