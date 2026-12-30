package org.sidephone.launcher

import java.text.Normalizer

private val MARKS = Regex("\\p{Mn}+")

private fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase()

/**
 * How well [name] matches the pressed [keys], each given as the characters it can stand for.
 * 0: the name starts with them. 1: a later word does. Null: no match.
 */
fun matchRank(name: String, keys: List<String>): Int? {
  val words = plain(name).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
  for (i in words.indices) {
    val rest = words.drop(i).joinToString("")
    if (rest.length >= keys.size && keys.indices.all { rest[it] in keys[it] }) return if (i == 0) 0 else 1
  }
  return null
}

fun <T> findBy(items: List<T>, keys: List<String>, name: (T) -> String): List<T> =
  items.mapNotNull { item -> matchRank(name(item), keys)?.let { item to it } }.sortedBy { it.second }.map { it.first }
