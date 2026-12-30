package org.sidephone.launcher

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.VibrationEffect
import android.os.VibratorManager
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.StatusBarNotification

/**
 * Sounds and vibrates for new notifications. Android stops doing this itself while its shade is
 * turned off or the phone is in kiosk mode, so without this messages would arrive in silence.
 */
class Alerts(private val c: Context) {
  private val audio = c.getSystemService(AudioManager::class.java)
  private var playing: Ringtone? = null
  private var last = 0L

  /** True while Android leaves alerts out. */
  private fun needed() = Owner.isOwner(c) && ((Prefs(c).pullDown && Owner.canReplaceShade(c)) ||
    c.getSystemService(ActivityManager::class.java).lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE)

  fun posted(n: StatusBarNotification, ranking: Ranking, seen: Boolean) {
    if (!needed() || !wanted(n.notification, ranking.importance, ranking.matchesInterruptionFilter(), seen)) return
    val now = System.currentTimeMillis()
    if (now - last < 1000) return
    last = now
    val channel = ranking.channel
    val mode = audio.ringerMode
    if (mode == AudioManager.RINGER_MODE_SILENT) return
    val sound = channel?.sound
    if (mode == AudioManager.RINGER_MODE_NORMAL && sound != null) {
      playing?.stop()
      playing = RingtoneManager.getRingtone(c, sound)?.apply { audioAttributes = channel.audioAttributes ?: attributes; play() }
    }
    if (mode == AudioManager.RINGER_MODE_VIBRATE || channel?.shouldVibrate() == true) {
      val pattern = channel?.vibrationPattern?.takeIf { it.size > 1 } ?: longArrayOf(0, 250, 150, 250)
      c.getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(VibrationEffect.createWaveform(pattern, -1), attributes)
    }
  }

  companion object {
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

    /** The same choices Android makes: quiet channels, Do Not Disturb, silent updates and grouped messages stay quiet. */
    fun wanted(n: Notification, importance: Int, allowed: Boolean, seen: Boolean): Boolean {
      val summary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0
      return importance >= NotificationManager.IMPORTANCE_DEFAULT && allowed &&
        !(seen && n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0) &&
        !(n.group != null && summary && n.groupAlertBehavior == Notification.GROUP_ALERT_CHILDREN) &&
        !(n.group != null && !summary && n.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY)
    }
  }
}
