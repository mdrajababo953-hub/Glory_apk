package com.example

import com.example.python.AnsiParser
import com.example.python.TerminalBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnsiParserTest {

  @Test
  fun `parses 256-color and reset ANSI codes cleanly`() {
    val raw = "\u001B[1;38;5;51mHELLO\u001B[0m world"
    val annotated = AnsiParser.parse(raw)
    assertEquals("HELLO world", annotated.text)
    assertTrue(annotated.spanStyles.isNotEmpty())
  }

  @Test
  fun `carriage return overwrites active line and clear screen resets buffer`() {
    val buf = TerminalBuffer(maxLines = 100)
    buf.appendChunk("line1\n")
    buf.appendChunk("progress 10%\rprogress 50%")
    var snap = buf.snapshot()
    assertEquals(2, snap.size)
    assertEquals("line1", snap[0].rawText)
    assertEquals("progress 50%", snap[1].rawText)

    buf.appendChunk("\u001B[2J\u001B[Hfresh\n")
    snap = buf.snapshot()
    assertEquals(1, snap.size)
    assertEquals("fresh", snap[0].rawText)
  }

  @Test
  fun `auto clear top logs toggle and revision tracking keep buffer lag-free`() {
    val buf = TerminalBuffer(maxLines = 80, autoClearEnabled = true)
    val rev0 = buf.currentRevision()
    val batch = (1..150).joinToString("\n") { "log-$it" } + "\n"
    buf.appendChunk(batch)
    assertTrue(buf.currentRevision() > rev0)
    assertEquals(80, buf.snapshot().size)
    assertEquals("log-71", buf.snapshot().first().rawText)

    buf.setAutoClearTopLogs(false)
    val batch2 = (151..220).joinToString("\n") { "log-$it" } + "\n"
    buf.appendChunk(batch2)
    assertTrue(buf.snapshot().size > 80)

    buf.setAutoClearTopLogs(true)
    assertEquals(80, buf.snapshot().size)
    assertEquals("log-141", buf.snapshot().first().rawText)
  }
}
