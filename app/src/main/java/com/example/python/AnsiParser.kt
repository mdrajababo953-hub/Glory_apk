package com.example.python

import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.max

data class TerminalLine(
  val id: Long,
  val annotated: AnnotatedString,
  val rawText: String,
)

object AnsiParser {
  private val CSI_PATTERN = Regex("\u001B\\[([0-9;?]*)([A-Za-z])")
  private val DEFAULT_FG = Color(0xFFF1F5F9)

  private val STANDARD_16 = arrayOf(
    Color(0xFF1E293B), // 0 black
    Color(0xFFF43F5E), // 1 red
    Color(0xFF10B981), // 2 green
    Color(0xFFF59E0B), // 3 yellow
    Color(0xFF3B82F6), // 4 blue
    Color(0xFFA855F7), // 5 magenta
    Color(0xFF06B6D4), // 6 cyan
    Color(0xFFE2E8F0), // 7 white
    Color(0xFF64748B), // 8 bright black
    Color(0xFFFB7185), // 9 bright red
    Color(0xFF34D399), // 10 bright green
    Color(0xFFFBBF24), // 11 bright yellow
    Color(0xFF60A5FA), // 12 bright blue
    Color(0xFFE879F9), // 13 bright magenta
    Color(0xFF22D3EE), // 14 bright cyan
    Color(0xFFF8FAFC), // 15 bright white
  )

  fun xterm256Color(index: Int): Color {
    val n = index.coerceIn(0, 255)
    if (n < 16) return STANDARD_16[n]
    if (n >= 232) {
      val gray = 8 + (n - 232) * 10
      return Color(gray, gray, gray)
    }
    val idx = n - 16
    val rIdx = idx / 36
    val gIdx = (idx % 36) / 6
    val bIdx = idx % 6
    val levels = intArrayOf(0, 95, 135, 175, 215, 255)
    return Color(levels[rIdx], levels[gIdx], levels[bIdx])
  }

  private fun visitSegments(
    raw: String,
    defaultColor: Color,
    onSegment: (text: String, color: Color, bold: Boolean) -> Unit,
  ) {
    if (!raw.contains('\u001B')) {
      onSegment(raw, defaultColor, false)
      return
    }
    var fg: Color? = null
    var bold = false
    var dim = false
    var cursor = 0

    for (match in CSI_PATTERN.findAll(raw)) {
      if (match.range.first > cursor) {
        val segment = raw.substring(cursor, match.range.first)
        val effectiveColor = (fg ?: defaultColor).let { if (dim) it.copy(alpha = 0.65f) else it }
        onSegment(segment, effectiveColor, bold)
      }

      val paramsStr = match.groupValues[1]
      val cmd = match.groupValues[2]
      if (cmd == "m") {
        val codes = if (paramsStr.isEmpty()) listOf(0) else paramsStr.split(';').mapNotNull { it.toIntOrNull() }
        var i = 0
        while (i < codes.size) {
          when (val code = codes[i]) {
            0 -> {
              fg = null
              bold = false
              dim = false
            }
            1 -> bold = true
            2 -> dim = true
            22 -> {
              bold = false
              dim = false
            }
            39 -> fg = null
            in 30..37 -> fg = STANDARD_16[code - 30]
            in 90..97 -> fg = STANDARD_16[code - 90 + 8]
            38 -> {
              if (i + 2 < codes.size && codes[i + 1] == 5) {
                fg = xterm256Color(codes[i + 2])
                i += 2
              } else if (i + 4 < codes.size && codes[i + 1] == 2) {
                fg = Color(
                  codes[i + 2].coerceIn(0, 255),
                  codes[i + 3].coerceIn(0, 255),
                  codes[i + 4].coerceIn(0, 255),
                )
                i += 4
              }
            }
          }
          i++
        }
      }
      cursor = match.range.last + 1
    }

    if (cursor < raw.length) {
      val tail = raw.substring(cursor)
      val effectiveColor = (fg ?: defaultColor).let { if (dim) it.copy(alpha = 0.65f) else it }
      onSegment(tail, effectiveColor, bold)
    }
  }

  fun parse(raw: String, defaultColor: Color = DEFAULT_FG): AnnotatedString {
    if (!raw.contains('\u001B')) {
      return AnnotatedString(raw)
    }
    return buildAnnotatedString {
      visitSegments(raw, defaultColor) { text, color, bold ->
        pushStyle(
          SpanStyle(
            color = color,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
          )
        )
        append(text)
        pop()
      }
    }
  }

  fun parseToSpannable(raw: String, defaultColor: Color = DEFAULT_FG): CharSequence {
    val ssb = SpannableStringBuilder()
    visitSegments(raw, defaultColor) { text, color, bold ->
      val start = ssb.length
      ssb.append(text)
      val end = ssb.length
      if (end > start) {
        ssb.setSpan(ForegroundColorSpan(color.toArgb()), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (bold) {
          ssb.setSpan(StyleSpan(Typeface.BOLD), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
      }
    }
    return ssb
  }
}

class TerminalBuffer(
  private var maxLines: Int = 120,
  private var autoClearEnabled: Boolean = true,
) {
  private val lines = ArrayDeque<TerminalLine>(128)
  private var nextId = 1L
  private var revision = 0L
  private val currentLineBuilder = StringBuilder()
  private var cachedPartialRaw: String? = null
  private var cachedPartialLine: TerminalLine? = null

  @Synchronized
  fun currentRevision(): Long = revision

  @Synchronized
  fun setMaxLines(limit: Int) {
    maxLines = limit.coerceIn(60, MAX_HARD_CAP)
    if (trimOverflowIfNeeded()) {
      revision++
    }
  }

  @Synchronized
  fun setAutoClearTopLogs(enabled: Boolean) {
    if (autoClearEnabled == enabled) return
    autoClearEnabled = enabled
    if (trimOverflowIfNeeded()) {
      revision++
    }
  }

  @Synchronized
  fun clear() {
    lines.clear()
    currentLineBuilder.setLength(0)
    cachedPartialRaw = null
    cachedPartialLine = null
    revision++
  }

  @Synchronized
  fun appendChunkOnly(chunk: String): Boolean {
    if (chunk.isEmpty()) return false

    var working = chunk
    val clearIdx = max(working.lastIndexOf("\u001B[2J"), working.lastIndexOf("\u001B[H\u001B[2J"))
    if (clearIdx >= 0) {
      lines.clear()
      currentLineBuilder.setLength(0)
      cachedPartialRaw = null
      cachedPartialLine = null
      working = working.substring(clearIdx)
        .removePrefix("\u001B[H\u001B[2J")
        .removePrefix("\u001B[2J")
        .removePrefix("\u001B[H")
    }

    var idx = 0
    while (idx < working.length) {
      when (val ch = working[idx]) {
        '\r' -> {
          if (idx + 1 < working.length && working[idx + 1] == '\n') {
            commitCurrentLine()
            idx++
          } else {
            currentLineBuilder.setLength(0)
            cachedPartialRaw = null
            cachedPartialLine = null
          }
        }
        '\n' -> commitCurrentLine()
        else -> {
          if (currentLineBuilder.length < MAX_LINE_CHARS) {
            currentLineBuilder.append(ch)
          }
        }
      }
      idx++
    }
    cachedPartialRaw = null
    cachedPartialLine = null
    revision++
    return true
  }

  @Synchronized
  fun appendChunk(chunk: String): List<TerminalLine> {
    if (!appendChunkOnly(chunk)) return snapshot()
    return snapshot()
  }

  private fun trimOverflowIfNeeded(): Boolean {
    val activeCap = if (autoClearEnabled) maxLines else maxOf(maxLines, 600).coerceAtMost(MAX_HARD_CAP)
    var trimmed = false
    while (lines.size > activeCap) {
      lines.removeFirst()
      trimmed = true
    }
    return trimmed
  }

  private fun commitCurrentLine() {
    val raw = currentLineBuilder.toString()
    currentLineBuilder.setLength(0)
    cachedPartialRaw = null
    cachedPartialLine = null
    lines.addLast(TerminalLine(id = nextId++, annotated = AnsiParser.parse(raw), rawText = raw))
    trimOverflowIfNeeded()
  }

  @Synchronized
  fun snapshot(): List<TerminalLine> {
    if (currentLineBuilder.isEmpty()) {
      return lines.toList()
    }
    val rawPartial = currentLineBuilder.toString()
    val partial = if (cachedPartialRaw == rawPartial && cachedPartialLine != null) {
      cachedPartialLine!!
    } else {
      TerminalLine(
        id = nextId,
        annotated = AnsiParser.parse(rawPartial),
        rawText = rawPartial,
      ).also {
        cachedPartialRaw = rawPartial
        cachedPartialLine = it
      }
    }
    val result = ArrayList<TerminalLine>(lines.size + 1)
    result.addAll(lines)
    result.add(partial)
    return result
  }

  companion object {
    private const val MAX_LINE_CHARS = 1600
    private const val MAX_HARD_CAP = 2000
  }
}
