package org.sidephone.launcher

import android.view.KeyEvent

enum class SideKey {
  K0, K1, K2, K3, K4, K5, K6, K7, K8, K9, STAR, POUND;

  /** 0 to 9, or null. */
  val digit: Int? get() = if (ordinal <= 9) ordinal else null

  companion object {
    /**
     * The same mapping as the Signal client, tested there on a real phone. The Compact QWERTY sends only the first
     * letter of each key, so letters count as the digit printed above them. Space is 0, SYM (left Alt) is * and Shift is #.
     */
    fun from(keyCode: Int): SideKey? = when (keyCode) {
      in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> entries[keyCode - KeyEvent.KEYCODE_0]
      in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> entries[keyCode - KeyEvent.KEYCODE_NUMPAD_0]
      KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_R -> K1
      KeyEvent.KEYCODE_T, KeyEvent.KEYCODE_Y -> K2
      KeyEvent.KEYCODE_U, KeyEvent.KEYCODE_I -> K3
      KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_F -> K4
      KeyEvent.KEYCODE_G, KeyEvent.KEYCODE_H -> K5
      KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_K -> K6
      KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_V -> K7
      KeyEvent.KEYCODE_B, KeyEvent.KEYCODE_N -> K8
      KeyEvent.KEYCODE_M -> K9
      KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_O, KeyEvent.KEYCODE_P -> K0
      KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_NUMPAD_MULTIPLY, KeyEvent.KEYCODE_SYM, KeyEvent.KEYCODE_PICTSYMBOLS,
      KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT, KeyEvent.KEYCODE_DEL -> STAR
      KeyEvent.KEYCODE_POUND, KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT, KeyEvent.KEYCODE_CAPS_LOCK,
      KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> POUND
      else -> null
    }
  }
}

/** What a T9 key can stand for in Find: its digit, then its letters. */
fun lettersFor(digit: Int): String = arrayOf("0", "1", "2abc", "3def", "4ghi", "5jkl", "6mno", "7pqrs", "8tuv", "9wxyz")[digit]

private val QWERTY_KEYS = listOf("qw", "1er", "2ty", "3ui", "op", "as", "4df", "5gh", "6jk", "l", "zx", "7cv", "8bn", "9m")

/** The same for a Compact QWERTY key, or null if [keyCode] is not a letter. */
fun qwertyLetters(keyCode: Int): String? {
  if (keyCode !in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) return null
  val letter = 'a' + (keyCode - KeyEvent.KEYCODE_A)
  return QWERTY_KEYS.first { letter in it }
}
