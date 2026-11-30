package com.example.terminal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.example.ui.theme.TerminalPalette

object AnsiParser {

  private data class AnsiStyleState(
    val fg: Color? = null,
    val bg: Color? = null,
    val bold: Boolean = false,
    val dim: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val reverse: Boolean = false,
  ) {
    fun toSpanStyle(defaultFg: Color, defaultBg: Color): SpanStyle {
      val resolvedFg = if (reverse) (bg ?: defaultBg) else (fg ?: defaultFg)
      val resolvedBg = if (reverse) (fg ?: defaultFg) else bg
      val finalFg = if (dim) resolvedFg.copy(alpha = 0.65f) else resolvedFg
      val decoration =
        when {
          underline && strikethrough ->
            TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
          underline -> TextDecoration.Underline
          strikethrough -> TextDecoration.LineThrough
          else -> null
        }
      return SpanStyle(
        color = finalFg,
        background = resolvedBg ?: Color.Unspecified,
        fontWeight = if (bold) FontWeight.Bold else null,
        fontStyle = if (italic) FontStyle.Italic else null,
        textDecoration = decoration,
      )
    }
  }

  private val ansiEscapeRegex =
    Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]|\u001B\\][^\u0007\u001B]*(?:\u0007|\u001B\\\\)")

  fun stripAnsi(input: String): String = ansiEscapeRegex.replace(input, "")

  fun parse(rawInput: String, palette: TerminalPalette, defaultFg: Color): AnnotatedString {
    // Normalize carriage returns on single-line progress updates
    val normalized = normalizeCarriageReturns(rawInput)
    return buildAnnotatedString {
      var state = AnsiStyleState()
      var i = 0
      val len = normalized.length
      val segment = StringBuilder()

      fun flushSegment() {
        if (segment.isNotEmpty()) {
          val span = state.toSpanStyle(defaultFg = defaultFg, defaultBg = palette.background)
          val start = length
          append(segment.toString())
          addStyle(span, start, length)
          segment.clear()
        }
      }

      while (i < len) {
        val ch = normalized[i]
        if (ch == '\u001B' && i + 1 < len) {
          val next = normalized[i + 1]
          if (next == '[') {
            val seqEnd = findCsiEnd(normalized, i + 2)
            if (seqEnd != -1) {
              val finalChar = normalized[seqEnd]
              val params = normalized.substring(i + 2, seqEnd)
              if (finalChar == 'm') {
                flushSegment()
                state = applySgrParams(state, params, palette)
              }
              i = seqEnd + 1
              continue
            }
          } else if (next == ']') {
            val oscEnd = findOscEnd(normalized, i + 2)
            if (oscEnd != -1) {
              i = oscEnd
              continue
            }
          }
        }
        segment.append(ch)
        i++
      }
      flushSegment()
    }
  }

  private fun normalizeCarriageReturns(text: String): String {
    if (!text.contains('\r')) return text
    return text.split('\n').joinToString("\n") { line ->
      val cleaned = line.trimEnd('\r')
      val lastCr = cleaned.lastIndexOf('\r')
      if (lastCr >= 0) cleaned.substring(lastCr + 1) else cleaned
    }
  }

  private fun findCsiEnd(text: String, start: Int): Int {
    var idx = start
    while (idx < text.length) {
      val code = text[idx].code
      if (code in 0x40..0x7E) return idx
      idx++
    }
    return -1
  }

  private fun findOscEnd(text: String, start: Int): Int {
    var idx = start
    while (idx < text.length) {
      if (text[idx] == '\u0007') return idx + 1
      if (text[idx] == '\u001B' && idx + 1 < text.length && text[idx + 1] == '\\') return idx + 2
      idx++
    }
    return -1
  }

  private fun applySgrParams(
    initial: AnsiStyleState,
    paramsStr: String,
    palette: TerminalPalette,
  ): AnsiStyleState {
    if (paramsStr.isEmpty()) return AnsiStyleState()
    val codes = paramsStr.split(';').map { it.toIntOrNull() ?: 0 }
    var state = initial
    var idx = 0
    while (idx < codes.size) {
      when (val code = codes[idx]) {
        0 -> state = AnsiStyleState()
        1 -> state = state.copy(bold = true)
        2 -> state = state.copy(dim = true)
        3 -> state = state.copy(italic = true)
        4 -> state = state.copy(underline = true)
        7 -> state = state.copy(reverse = true)
        9 -> state = state.copy(strikethrough = true)
        22 -> state = state.copy(bold = false, dim = false)
        23 -> state = state.copy(italic = false)
        24 -> state = state.copy(underline = false)
        27 -> state = state.copy(reverse = false)
        29 -> state = state.copy(strikethrough = false)
        in 30..37 -> state = state.copy(fg = standardColor(code - 30, bright = false, palette))
        39 -> state = state.copy(fg = null)
        in 40..47 -> state = state.copy(bg = standardColor(code - 40, bright = false, palette))
        49 -> state = state.copy(bg = null)
        in 90..97 -> state = state.copy(fg = standardColor(code - 90, bright = true, palette))
        in 100..107 -> state = state.copy(bg = standardColor(code - 100, bright = true, palette))
        38,
        48 -> {
          val isForeground = code == 38
          if (idx + 1 < codes.size) {
            when (codes[idx + 1]) {
              5 -> {
                if (idx + 2 < codes.size) {
                  val color = xterm256Color(codes[idx + 2], palette)
                  state = if (isForeground) state.copy(fg = color) else state.copy(bg = color)
                  idx += 2
                }
              }
              2 -> {
                if (idx + 4 < codes.size) {
                  val r = codes[idx + 2].coerceIn(0, 255)
                  val g = codes[idx + 3].coerceIn(0, 255)
                  val b = codes[idx + 4].coerceIn(0, 255)
                  val color = Color(r, g, b)
                  state = if (isForeground) state.copy(fg = color) else state.copy(bg = color)
                  idx += 4
                }
              }
            }
          }
        }
      }
      idx++
    }
    return state
  }

  private fun standardColor(index: Int, bright: Boolean, p: TerminalPalette): Color =
    if (!bright) {
      when (index) {
        0 -> p.ansiBlack
        1 -> p.ansiRed
        2 -> p.ansiGreen
        3 -> p.ansiYellow
        4 -> p.ansiBlue
        5 -> p.ansiMagenta
        6 -> p.ansiCyan
        else -> p.ansiWhite
      }
    } else {
      when (index) {
        0 -> p.ansiBrightBlack
        1 -> p.ansiBrightRed
        2 -> p.ansiBrightGreen
        3 -> p.ansiBrightYellow
        4 -> p.ansiBrightBlue
        5 -> p.ansiBrightMagenta
        6 -> p.ansiBrightCyan
        else -> p.ansiBrightWhite
      }
    }

  private fun xterm256Color(index: Int, p: TerminalPalette): Color {
    if (index < 0) return p.foreground
    if (index < 8) return standardColor(index, bright = false, p)
    if (index < 16) return standardColor(index - 8, bright = true, p)
    if (index in 16..231) {
      val c = index - 16
      val rIdx = c / 36
      val gIdx = (c % 36) / 6
      val bIdx = c % 6
      val levels = intArrayOf(0, 95, 135, 175, 215, 255)
      return Color(levels[rIdx], levels[gIdx], levels[bIdx])
    }
    if (index in 232..255) {
      val gray = (8 + (index - 232) * 10).coerceIn(0, 255)
      return Color(gray, gray, gray)
    }
    return p.foreground
  }
}
