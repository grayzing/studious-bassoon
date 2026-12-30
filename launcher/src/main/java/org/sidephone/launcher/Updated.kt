package org.sidephone.launcher

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Runs after the launcher is updated. Android brings up its own launcher while ours is being replaced
 * and leaves it there, so ours has to go back on top, with the lock screen above it if the phone is locked.
 */
class Updated : BroadcastReceiver() {
  override fun onReceive(c: Context, i: Intent) {
    if (i.action != Intent.ACTION_MY_PACKAGE_REPLACED || !Owner.isHome(c)) return
    c.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClass(c, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    if (c.getSystemService(KeyguardManager::class.java).isKeyguardLocked && Prefs(c).lock && Owner.canLock(c)) {
      c.startActivity(Intent(c, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }
  }
}
