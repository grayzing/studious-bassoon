package org.sidephone.launcher

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.sidephone.ui.Listeners

/** What is playing. A button is null if the app doesn't offer it. */
class Playing(
  val pkg: String, val title: String, val artist: String, val art: Bitmap?, val playing: Boolean, val pausedAt: Long,
  val toggle: () -> Unit, val previous: (() -> Unit)?, val next: (() -> Unit)?,
) {
  fun same(o: Playing?) = o != null && pkg == o.pkg && title == o.title && artist == o.artist && art === o.art && playing == o.playing &&
    (previous == null) == (o.previous == null) && (next == null) == (o.next == null)
}

/** Follows the music, podcast or video that is playing. It relies on notification access. */
object Media {
  val changed = Listeners()
  private var latest: Playing? = null
  private var controllers = emptyList<MediaController>()
  private var manager: MediaSessionManager? = null

  private const val KEEP_PAUSED = 30 * 60_000L

  /** Something paused stays for half an hour, so it can be started again. */
  val now: Playing? get() = latest?.takeIf { it.playing || SystemClock.elapsedRealtime() - it.pausedAt < KEEP_PAUSED }

  private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }
  private val callback = object : MediaController.Callback() {
    override fun onMetadataChanged(m: MediaMetadata?) = update()
    override fun onPlaybackStateChanged(s: PlaybackState?) = update()
    override fun onSessionDestroyed() = update()
  }

  fun start(c: Context) {
    stop()
    val listener = ComponentName(c, Notes::class.java)
    manager = c.getSystemService(MediaSessionManager::class.java)
    runCatching {
      manager?.addOnActiveSessionsChangedListener(sessions, listener, Handler(Looper.getMainLooper()))
      follow(manager?.getActiveSessions(listener).orEmpty())
    }
  }

  fun stop() {
    manager?.removeOnActiveSessionsChangedListener(sessions)
    manager = null
    follow(emptyList())
  }

  private fun follow(list: List<MediaController>) {
    controllers.forEach { it.unregisterCallback(callback) }
    controllers = list
    controllers.forEach { it.registerCallback(callback) }
    update()
  }

  private fun update() {
    val all = controllers.mapNotNull(::read)
    set(all.firstOrNull { it.playing } ?: all.maxByOrNull { it.pausedAt })
  }

  /** Position updates arrive all the time, so listeners only hear about changes that can be seen. */
  internal fun set(p: Playing?) {
    val quiet = p?.same(latest) ?: (latest == null)
    latest = p
    if (!quiet) changed.fire()
  }

  private fun read(c: MediaController): Playing? {
    val state = c.playbackState ?: return null
    val playing = state.state in listOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS)
    if (!playing && state.state != PlaybackState.STATE_PAUSED) return null
    val m = c.metadata ?: return null
    fun text(vararg keys: String) = keys.firstNotNullOfOrNull { k -> m.getText(k)?.toString()?.trim()?.ifEmpty { null } }
    val title = text(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return null
    val artist = text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
    val art = listOf(MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON).firstNotNullOfOrNull { m.getBitmap(it) }
    val t = c.transportControls
    fun can(action: Long) = state.actions and action != 0L
    return Playing(
      c.packageName, title, artist, art, playing, state.lastPositionUpdateTime,
      toggle = { if (playing) t.pause() else t.play() },
      // Podcast players often jump within an episode instead of changing track.
      previous = if (can(PlaybackState.ACTION_SKIP_TO_PREVIOUS)) t::skipToPrevious else if (can(PlaybackState.ACTION_REWIND)) t::rewind else null,
      next = if (can(PlaybackState.ACTION_SKIP_TO_NEXT)) t::skipToNext else if (can(PlaybackState.ACTION_FAST_FORWARD)) t::fastForward else null,
    )
  }
}
