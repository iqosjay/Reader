package com.roy.android.reader.modules.library

import com.roy.android.reader.database.Book
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.settings.setting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfOrderTest {
  private fun book(digit: Char, added: Long) = Book(
    digit.toString().repeat(64), "book.txt", "Title", "Author", "UTF-8", 1, added = added
  )

  private val first = book('a', 1L)
  private val second = book('b', 2L)
  private val third = book('c', 3L)

  @Test
  fun legacyOptionsKeepTheirNamesWhenTheOrderChanges() {
    // Use the original serialized names here so a renamed constant cannot hide a broken backup.
    val legacy = mapOf(
      "sort" to "5",
      "shelfOrder" to "${second.id},${first.id}",
      "size" to "28",
      "eink" to "true",
      "unknown" to "preserved"
    )
    val options = Options(legacy)
    assertEquals(MANUAL_SORT, options.setting(PreferenceKeys.SORT))
    assertEquals(28, options.setting(PreferenceKeys.FONT_SIZE))
    assertTrue(options.flag(PreferenceKeys.E_INK))
    assertEquals(listOf(second, first), options.orderShelf(listOf(first, second)))

    val reordered = options.withShelfOrder(listOf(first.id, second.id))
    assertEquals(legacy + ("shelfOrder" to "${first.id},${second.id}"), reordered.values)
  }

  @Test
  fun droppedOrderSurvivesSettingsReloadAndBookChanges() {
    val saved = Options().change(PreferenceKeys.FONT_SIZE, 20).withShelfOrder(listOf(second.id, first.id, third.id))
    val reloaded = Options(saved.values.toMap())
    assertEquals(MANUAL_SORT, reloaded.setting(PreferenceKeys.SORT))
    assertEquals(20, reloaded.number(PreferenceKeys.FONT_SIZE))
    val renamed = first.copy(title = "Updated", updated = 100L)
    val automatic = reloaded.change(PreferenceKeys.SORT, 0)
    assertEquals(0, automatic.setting(PreferenceKeys.SORT))
    val manual = automatic.change(PreferenceKeys.SORT, MANUAL_SORT)
    assertEquals(listOf(second, renamed, third), manual.orderShelf(listOf(renamed, third, second)))
  }

  @Test
  fun staleAndRepeatedEntriesAreIgnoredAndNewBooksFollowNewestFirst() {
    val saved = Options().withShelfOrder(listOf(first.id, second.id, first.id))
    val newest = book('d', 4L)
    val books = listOf(third, newest, first)
    assertEquals(listOf(first, newest, third), saved.orderShelf(books))
    assertEquals(listOf(first, third), saved.orderShelf(listOf(third, first)))
    assertEquals(emptyList<Book>(), saved.orderShelf(emptyList()))
  }

  @Test
  fun tiesAreStableWhenNoOrderHasBeenSaved() {
    val tied = second.copy(added = first.added)
    val expected = listOf(third, first, tied)
    assertEquals(expected, Options().orderShelf(listOf(tied, first, third)))
    assertEquals(expected, Options().orderShelf(expected))
  }
}
