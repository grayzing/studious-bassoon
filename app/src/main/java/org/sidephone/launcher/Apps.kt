package org.sidephone.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.widget.Toast
import java.text.Collator
import java.util.concurrent.Executors

class App(val component: ComponentName, val label: String, val icon: Drawable?) {
  val pkg: String get() = component.packageName
}

/** Every installed app with a launcher icon, A to Z. */
object Apps {
  var all: List<App> = emptyList()
    private set
  val changed = Listeners()
  private var started = false
  private val worker = Executors.newSingleThreadExecutor()
  private val main = Handler(Looper.getMainLooper())

  fun start(context: Context) {
    if (started) return
    started = true
    val app = context.applicationContext
    val service = app.getSystemService(LauncherApps::class.java)
    service.registerCallback(object : LauncherApps.Callback() {
      override fun onPackageRemoved(p: String, u: UserHandle) = load(app)
      override fun onPackageAdded(p: String, u: UserHandle) = load(app)
      override fun onPackageChanged(p: String, u: UserHandle) = load(app)
      override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, replacing: Boolean) = load(app)
      override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, replacing: Boolean) = load(app)
    }, main)
    load(app)
  }

  private fun load(context: Context) = worker.execute {
    val service = context.getSystemService(LauncherApps::class.java)
    val density = context.resources.displayMetrics.densityDpi
    val list = service.getActivityList(null, Process.myUserHandle())
      .filter { it.componentName.packageName != context.packageName }
      .map { info: LauncherActivityInfo -> App(info.componentName, info.label.toString().trim(), runCatching { info.getIcon(density * 2) }.getOrNull()) }
    main.post { set(list); Owner.apply(context) }
  }

  internal fun set(list: List<App>) {
    val order = Collator.getInstance()
    all = list.sortedWith { a, b -> order.compare(a.label, b.label) }
    changed.fire()
  }

  fun open(context: Context, app: App) {
    try {
      context.getSystemService(LauncherApps::class.java).startMainActivity(app.component, Process.myUserHandle(), null, null)
    } catch (e: RuntimeException) {
      Toast.makeText(context, "${app.label} can't be opened", Toast.LENGTH_SHORT).show()
    }
  }
}

class Listeners {
  private val list = linkedSetOf<() -> Unit>()
  fun add(f: () -> Unit) { list += f }
  fun remove(f: () -> Unit) { list -= f }
  fun fire() = list.toList().forEach { it() }
}
