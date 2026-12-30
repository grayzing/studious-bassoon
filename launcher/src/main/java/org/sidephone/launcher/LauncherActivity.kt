package org.sidephone.launcher

import android.os.Bundle
import org.sidephone.ui.ScreenActivity

/** A screen host that keeps up with the installed apps, the notifications and what is playing. */
abstract class LauncherActivity : ScreenActivity() {
  override val watched = listOf(Apps.changed, Notes.changed, Media.changed)

  override fun onCreate(state: Bundle?) {
    super.onCreate(state)
    Apps.start(this)
  }
}
