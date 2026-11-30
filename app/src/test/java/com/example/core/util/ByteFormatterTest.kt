package com.example.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ByteFormatterTest {

  @Test
  fun `format zero and negative bytes returns 0 B`() {
    assertEquals("0 B", ByteFormatter.format(0L))
    assertEquals("0 B", ByteFormatter.format(-42L))
  }

  @Test
  fun `format bytes kilobytes megabytes and gigabytes`() {
    assertEquals("512 B", ByteFormatter.format(512L))
    assertEquals("1.0 KB", ByteFormatter.format(1024L))
    assertEquals("1.5 MB", ByteFormatter.format((1.5 * 1024 * 1024).toLong()))
    assertEquals("2.0 GB", ByteFormatter.format(2L * 1024L * 1024L * 1024L))
  }

  @Test
  fun `usedFraction clamps between zero and one`() {
    assertEquals(0f, ByteFormatter.usedFraction(100L, 0L), 0.0001f)
    assertEquals(0.25f, ByteFormatter.usedFraction(250L, 1000L), 0.0001f)
    assertEquals(1f, ByteFormatter.usedFraction(1200L, 1000L), 0.0001f)
  }
}
