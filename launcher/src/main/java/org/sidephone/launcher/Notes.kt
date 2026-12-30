package org.sidephone.launcher

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.view.Display
import android.view.WindowManager
import org.sidephone.ui.Listeners

class Note(
  val key: String, val pkg: String, val title: String, val text: String, val time: Long, val count: Int,
  val ongoing: Boolean, val clearable: Boolean, val secret: Boolean, val open: PendingIntent?,
  val media: Boolean = false,
)

/**
 * Reads notifications. Android keeps this service running, so it also starts the lock screen
 * when the display turns off and holds the top-edge strip for the pull-down.
 */
class Notes : NotificationListenerService() {
  private val strip by lazy { Strip(this, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) }
  private val alerts by lazy { Alerts(this) }
  private val seen = mutableSetOf<String>()

  private val power by lazy { getSystemService(PowerManager::class.java) }
  private var covered = false

  /**
   * Puts our lock screen up as soon as the display goes off, so Android's is not seen first when the
   * phone is woken again quickly. The display reports this sooner than the SCREEN_OFF broadcast does.
   */
  private fun cover(from: String) {
    if (covered || power.isInteractive) return
    covered = true
    if (!Prefs(this).lock || !Owner.canLock(this)) return
    Log.i("LockScreen", "Shown on $from")
    startActivity(Intent(this, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
  }

  private val screen = object : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
      if (i.action == Intent.ACTION_SCREEN_ON) { covered = false; return }
      if (!covered && power.isInteractive) {
        // Woken before the message arrived. Android's lock screen is up, so ours still has to go on top.
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked && Prefs(c).lock && Owner.canLock(c)) {
          Log.i("LockScreen", "Shown late")
          startActivity(Intent(c, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
        }
      } else cover("broadcast")
    }
  }

  private val display = object : DisplayManager.DisplayListener {
    override fun onDisplayAdded(id: Int) {}
    override fun onDisplayRemoved(id: Int) {}
    override fun onDisplayChanged(id: Int) {
      if (id != Display.DEFAULT_DISPLAY) return
      if (power.isInteractive) covered = false else cover("display")
    }
  }

  override fun onCreate() {
    super.onCreate()
    registerReceiver(screen, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON); priority = IntentFilter.SYSTEM_HIGH_PRIORITY - 1 })
    getSystemService(DisplayManager::class.java).registerDisplayListener(display, Handler(Looper.getMainLooper()))
    Apps.start(this)
  }

  override fun onDestroy() {
    unregisterReceiver(screen)
    getSystemService(DisplayManager::class.java).unregisterDisplayListener(display)
    strip.set(false)
    super.onDestroy()
  }

  override fun onListenerConnected() { service = this; Media.start(this); read(); seen += all.map { it.key }; updateStrip() }
  override fun onListenerDisconnected() { service = null; Media.stop(); strip.set(false); set(emptyList()) }
  override fun onNotificationPosted(n: StatusBarNotification, r: RankingMap) {
    val ranking = Ranking()
    if (r.getRanking(n.key, ranking)) alerts.posted(n, ranking, n.key in seen)
    seen += n.key
    read()
  }
  override fun onNotificationRemoved(n: StatusBarNotification) { seen -= n.key; read() }
  override fun onNotificationRankingUpdate(r: RankingMap) = read()

  private fun read() {
    val active = runCatching { activeNotifications }.getOrNull() ?: return
    val ranking = Ranking()
    set(active.filter { n ->
      val ranked = currentRanking.getRanking(n.key, ranking)
      val summary = n.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
      !(summary && active.any { it !== n && it.groupKey == n.groupKey }) &&
        !(ranked && (ranking.importance <= android.app.NotificationManager.IMPORTANCE_MIN || ranking.isSuspended))
    }.map(::note))
  }

  private fun note(n: StatusBarNotification): Note {
    val e = n.notification.extras
    val label = Apps.all.firstOrNull { it.pkg == n.packageName }?.label ?: n.packageName
    val title = (e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: e.getCharSequence(Notification.EXTRA_TITLE))?.toString().orEmpty().trim()
    val text = (e.getCharSequence(Notification.EXTRA_TEXT) ?: e.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString().orEmpty().trim().replace('\n', ' ')
    return Note(
      n.key, n.packageName, title.ifEmpty { label }, text.ifEmpty { label }, n.postTime, maxOf(1, n.notification.number),
      n.isOngoing, n.isClearable, n.notification.visibility == Notification.VISIBILITY_SECRET, n.notification.contentIntent,
      e.containsKey(Notification.EXTRA_MEDIA_SESSION),
    )
  }

  /** The plain strip is the fallback for when the one above the status bar is not turned on. */
  private fun updateStrip() {
    strip.set(Prefs(this).pullDown && Owner.canReplaceShade(this) && !TopEdge.running)
  }

  companion object {
    private var service: Notes? = null
    val changed = Listeners()

    /** Newest first, with ongoing ones last. */
    var all: List<Note> = emptyList()
      private set

    internal fun set(list: List<Note>) {
      all = list.sortedWith(compareBy<Note> { it.ongoing }.thenByDescending { it.time })
      changed.fire()
    }

    fun countFor(pkg: String) = all.filter { it.pkg == pkg && !it.ongoing && !it.media }.sumOf { it.count }
    fun clearAll() { service?.cancelAllNotifications() }
    fun refreshStrip() { service?.updateStrip(); TopEdge.refresh() }

    fun open(note: Note) {
      val options = ActivityOptions.makeBasic()
      if (android.os.Build.VERSION.SDK_INT >= 34) options.pendingIntentBackgroundActivityStartMode = ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
      runCatching { note.open?.send(null, 0, null, null, null, null, options.toBundle()) }
      if (note.clearable) service?.cancelNotification(note.key)
    }
  }
}
