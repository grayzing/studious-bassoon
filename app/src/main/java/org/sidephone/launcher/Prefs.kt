package org.sidephone.launcher

import android.content.Context
import android.content.SharedPreferences

/** The launcher's own settings. */
class Prefs(context: Context) {
  private val p: SharedPreferences = context.applicationContext.getSharedPreferences("launcher", Context.MODE_PRIVATE)

  enum class Show(val label: String) { ALL("All"), NAME("Names"), NONE("None") }

  var lock: Boolean get() = p.getBoolean("lock", true); set(v) = p.edit().putBoolean("lock", v).apply()
  var show: Show get() = Show.entries[p.getInt("show", 0)]; set(v) = p.edit().putInt("show", v.ordinal).apply()
  var pullDown: Boolean get() = p.getBoolean("pullDown", false); set(v) = p.edit().putBoolean("pullDown", v).apply()
  var kiosk: Boolean get() = p.getBoolean("kiosk", false); set(v) = p.edit().putBoolean("kiosk", v).apply()
}
