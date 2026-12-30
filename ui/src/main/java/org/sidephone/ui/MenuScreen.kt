package org.sidephone.ui

import android.view.View

private class Row(val icon: Int?, val title: String, val value: String?, val bold: Boolean, val danger: Boolean, val run: () -> Unit)

/** A titled list of rows, each on its own number key. */
abstract class MenuScreen(host: ScreenActivity, private val title: String) : Screen(host) {
  private val rows = mutableListOf<Row>()
  protected fun row(icon: Int?, title: String, value: String? = null, bold: Boolean = false, danger: Boolean = false, run: () -> Unit) { rows += Row(icon, title, value, bold, danger, run) }
  protected abstract fun rows()
  protected open val note: String? = null

  override fun build(): View {
    rows.clear()
    rows()
    val card = look.card(rows.mapIndexed { i, r -> look.row(84, r.icon?.let { look.icon(it, 36, if (r.danger) look.danger else look.text) }, r.title, "${i + 1}", value = r.value, bold = r.bold, danger = r.danger) { r.run() } })
    return look.column(*listOfNotNull(look.status(time = true), look.header(title, { back() }), look.space(8), card, note?.let(look::para)).toTypedArray())
  }

  override fun onKey(key: SideKey): Boolean {
    if (key == SideKey.STAR) back() else rows.getOrNull((key.digit ?: return false) - 1)?.run?.invoke() ?: return false
    return true
  }
}
