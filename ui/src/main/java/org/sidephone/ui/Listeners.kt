package org.sidephone.ui

class Listeners {
  private val list = linkedSetOf<() -> Unit>()
  fun add(f: () -> Unit) { list += f }
  fun remove(f: () -> Unit) { list -= f }
  fun fire() = list.toList().forEach { it() }
}
