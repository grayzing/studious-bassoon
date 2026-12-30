package org.sidephone.launcher

import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.provider.Settings

class Admin : DeviceAdminReceiver()

/** Everything that needs the Device Owner role, and the checks for the other access the launcher needs. */
object Owner {
  private fun dpm(c: Context) = c.getSystemService(DevicePolicyManager::class.java)
  private fun admin(c: Context) = ComponentName(c, Admin::class.java)

  fun isOwner(c: Context) = dpm(c).isDeviceOwnerApp(c.packageName)
  fun isHome(c: Context) = c.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
  fun canOverlay(c: Context) = Settings.canDrawOverlays(c)
  fun hasNotes(c: Context) = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty()
    .split(':').any { ComponentName.unflattenFromString(it) == ComponentName(c, Notes::class.java) }

  /** Android's own shade is only turned off while ours can fully stand in for it. */
  fun canReplaceShade(c: Context) = isOwner(c) && hasNotes(c) && canOverlay(c)
  fun canLock(c: Context) = hasNotes(c) && canOverlay(c)

  /** Android packages that apps hand off to, and that must keep working in kiosk mode. */
  private val HANDOFFS = listOf(
    "com.android.phone", "com.android.server.telecom", "com.android.emergency", "com.android.systemui", "com.android.settings",
    "com.android.permissioncontroller", "com.android.packageinstaller", "com.android.documentsui", "com.android.intentresolver",
    "com.android.providers.media", "com.android.providers.media.module", "com.android.providers.downloads.ui", "com.android.certinstaller", "com.android.launcher3",
  )

  /** Brings Android in line with the settings. Safe to call at any time. */
  fun apply(c: Context) {
    if (!isOwner(c)) return
    val prefs = Prefs(c)
    dpm(c).setStatusBarDisabled(admin(c), prefs.pullDown && canReplaceShade(c))
    if (prefs.kiosk) {
      dpm(c).setLockTaskPackages(admin(c), (listOf(c.packageName) + Apps.all.map { it.pkg } + HANDOFFS).distinct().toTypedArray())
      setFeatures(c)
    } else {
      dpm(c).setLockTaskPackages(admin(c), emptyArray())
    }
  }

  /** False while our lock screen is in front. Going Home from there would uncover Android's lock screen. */
  private var homeGesture = true

  /** Only kiosk mode can switch the home gesture off. Without it, [LockActivity.coverAgain] has to do. */
  fun allowHome(c: Context, on: Boolean) {
    if (homeGesture == on) return
    homeGesture = on
    if (isOwner(c) && Prefs(c).kiosk) setFeatures(c)
  }

  private fun setFeatures(c: Context) {
    // KEYGUARD matters: without it, lock task mode turns off Android's PIN screen.
    // SYSTEM_INFO keeps the time, battery and signal in the status bar of other apps.
    val always = DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD or DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS or DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO
    dpm(c).setLockTaskFeatures(admin(c), if (homeGesture) always or DevicePolicyManager.LOCK_TASK_FEATURE_HOME else always)
  }

  /** Enters or leaves kiosk mode. Call it while [a] is in front. */
  fun applyKiosk(a: Activity) {
    if (!isOwner(a)) return
    val locked = a.getSystemService(ActivityManager::class.java).lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
    val wanted = Prefs(a).kiosk
    if (wanted && !locked && Apps.all.isNotEmpty()) runCatching { a.startLockTask() }
    if (!wanted && locked) runCatching { a.stopLockTask() }
  }

  fun giveUp(c: Context) {
    val prefs = Prefs(c)
    prefs.kiosk = false
    prefs.pullDown = false
    apply(c)
    @Suppress("DEPRECATION") dpm(c).clearDeviceOwnerApp(c.packageName)
  }
}
