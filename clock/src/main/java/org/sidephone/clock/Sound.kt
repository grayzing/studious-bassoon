package org.sidephone.clock

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log

/** Plays alarm sounds. An alarm's sound is a Uri, "" for the phone's own alarm sound, or [VIBRATE]. */
class Sound(private val c: Context) {
  private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
  private val audio = c.getSystemService(AudioManager::class.java)
  private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attributes).setOnAudioFocusChangeListener {}.build()
  private val vibrator = c.getSystemService(VibratorManager::class.java).defaultVibrator
  private val handler = Handler(Looper.getMainLooper())
  private var player: MediaPlayer? = null
  private var beeper: ToneGenerator? = null

  /** Rings until [stop]. A [preview] plays the sound once and doesn't vibrate. */
  fun play(sound: String, preview: Boolean = false) {
    stop()
    if (!preview || sound == VIBRATE) vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 500), if (preview) -1 else 0), attributes)
    if (sound == VIBRATE) return
    audio.requestAudioFocus(focus)
    // The chosen sound may be gone, or not readable yet right after a restart.
    val own = if (sound.isEmpty()) emptyList() else listOf(Uri.parse(sound))
    val usual = listOf(RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_ALARM), Settings.System.DEFAULT_ALARM_ALERT_URI, Settings.System.DEFAULT_RINGTONE_URI)
    if ((own + usual).filterNotNull().none { start(it, !preview) }) beep(preview)
  }

  private fun start(uri: Uri, loop: Boolean): Boolean {
    val p = MediaPlayer()
    return try {
      p.setAudioAttributes(attributes)
      p.setDataSource(c, uri)
      p.isLooping = loop
      // Quiet during a call.
      if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) p.setVolume(0.12f, 0.12f)
      p.prepare()
      p.start()
      player = p
      true
    } catch (e: Exception) {
      Log.w("Clock", "Can't play $uri", e)
      p.release()
      false
    }
  }

  private fun beep(once: Boolean) {
    val b = beeper ?: runCatching { ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME) }.getOrNull() ?: return
    beeper = b
    b.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 600)
    if (!once) handler.postDelayed({ beep(false) }, 1200)
  }

  fun stop() {
    handler.removeCallbacksAndMessages(null)
    player?.release(); player = null
    beeper?.release(); beeper = null
    vibrator.cancel()
    audio.abandonAudioFocusRequest(focus)
  }

  companion object {
    const val VIBRATE = "vibrate"

    /** Name and value of every sound that can be picked. */
    fun all(c: Context): List<Pair<String, String>> {
      val found = runCatching {
        val m = RingtoneManager(c).apply { setType(RingtoneManager.TYPE_ALARM) }
        m.cursor.use { q -> List(q.count) { q.moveToPosition(it); q.getString(RingtoneManager.TITLE_COLUMN_INDEX) to m.getRingtoneUri(it).toString() } }
      }.getOrDefault(emptyList())
      return listOf("Phone’s sound" to "", "Vibrate only" to VIBRATE) + found
    }

    fun name(c: Context, sound: String) = all(c).firstOrNull { it.second == sound }?.first ?: "Phone’s sound"
  }
}
