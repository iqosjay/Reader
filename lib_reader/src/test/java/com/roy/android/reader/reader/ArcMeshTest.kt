package com.roy.android.reader.reader

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcMeshTest {
  private val mesh = ArcMesh()
  private val columns = ArcMesh.COLUMNS
  private val rows = ArcMesh.ROWS

  private fun x(column: Int, row: Int) = mesh.vertices[2 * (row * (columns + 1) + column)]
  private fun y(column: Int, row: Int) = mesh.vertices[2 * (row * (columns + 1) + column) + 1]

  @Test
  fun boundPageKeepsTheSpineFixedWhileTheFreeEdgeMoves() {
    val width = 600.5f
    val height = 720f
    for (step in 0..100) {
      val edge = step * width / 100f
      mesh.project(width, height, edge, hinged = true)
      for (row in 0..rows) {
        assertEquals(0f, x(0, row), 0f)
        assertEquals(height * row / rows, y(0, row), .001f)
        assertEquals(edge, x(columns, row), 0f)
      }
      for (column in 1..columns) {
        assertTrue(x(column - 1, 0) <= x(column, 0))
      }
      if (0 < step && 100 > step) {
        assertTrue(0f > y(columns, 0))
        assertTrue(height < y(columns, rows))
      }
    }
  }

  @Test
  fun flatSheetAndCancelledDragUseExactlyTheSameCoordinates() {
    mesh.project(1080f, 2376f, 1080f)
    val flat = mesh.vertices.copyOf()
    for (row in 0..rows) {
      for (column in 0..columns) {
        assertEquals(1080f * column / columns, x(column, row), .001f)
        assertEquals(2376f * row / rows, y(column, row), .001f)
      }
    }
    mesh.project(1080f, 2376f, 800f)
    val partial = mesh.vertices.copyOf()
    mesh.project(1080f, 2376f, 20f)
    mesh.project(1080f, 2376f, 800f)
    assertArrayEquals(partial, mesh.vertices, 0f)
    mesh.project(1080f, 2376f, 1080f)
    assertArrayEquals(flat, mesh.vertices, 0f)
  }

  @Test
  fun spineHoldsWhileTheSheetBowsThenSlidesOffscreen() {
    mesh.project(1000f, 2000f, 900f)
    assertEquals(0f, x(0, 0), .001f)
    assertTrue(y(columns / 4, 0) < y(0, 0))
    assertTrue(y(columns / 4, 0) < y(columns, 0))
    mesh.project(1000f, 2000f, 500f)
    assertTrue(0f > x(0, 0))
    assertTrue(y(columns * 3 / 4, 0) < y(columns, 0))
    assertTrue(0f > y(columns, 0))
    mesh.project(1000f, 2000f, 0f)
    assertEquals(0f, x(columns, 0), 0f)
  }

  @Test
  fun edgeTracksTheDragWithoutGapsOrInvertedText() {
    for ((width, height) in listOf(1080f to 2376f, 2376f to 1080f, 1536f to 2048f)) {
      for (step in 0..100) {
        val edge = width * step / 100f
        mesh.project(width, height, edge)
        assertTrue(0f >= x(0, 0))
        for (row in 0..rows) {
          assertEquals(edge, x(columns, row), 0f)
        }
        for (column in 0..columns) {
          assertTrue(0f >= y(column, 0))
          assertTrue(height <= y(column, rows))
          assertEquals(height / 2f, y(column, rows / 2), .001f)
          for (row in 1..rows) {
            assertEquals(height, y(column, row) + y(column, rows - row), .001f)
            assertTrue(y(column, row - 1) < y(column, row))
            if (0 < column) {
              assertTrue(x(column - 1, row) < x(column, row))
            }
          }
        }
      }
    }
  }
}
