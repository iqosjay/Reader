package com.roy.android.reader.reader

import com.roy.android.reader.parser.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookmarkIndexTest {
  @Test
  fun pageBoundaryBelongsToTheFollowingPage() {
    val bookmarks = BookmarkIndex(listOf(Position(3, 100)))
    assertNull(bookmarks.first(3, 0, 100))
    assertEquals(100, bookmarks.first(3, 100, 200))
    assertNull(bookmarks.first(3, 101, 200))
    assertNull(bookmarks.first(4, 100, 200))
  }

  @Test
  fun visibleRangeIncludesInteriorBookmarksAfterReflow() {
    val bookmarks = BookmarkIndex(listOf(Position(2, 180), Position(2, 10), Position(2, 55), Position(2, 55)))
    assertEquals(55, bookmarks.first(2, 40, 60))
    assertEquals(55, bookmarks.first(2, 40, 190))
    assertNull(bookmarks.first(2, 56, 180))
    assertEquals(180, bookmarks.first(2, 56, 181))
    assertNull(bookmarks.first(2, 180, 180))
  }

  @Test
  fun removingLastBookmarkClearsState() {
    val bookmarks = BookmarkIndex(emptyList())
    assertTrue(bookmarks.isEmpty)
    assertNull(bookmarks.first(0, 0, 100))
  }
}
