package com.roy.android.reader

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roy.android.reader.common.sqlite.SQLiteDatabase
import com.roy.android.reader.common.sqlite.SQLiteException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SQLiteBridgeTest {
  @Test
  fun loadsThroughAppAndRoundTripsTypes() {
    assertTrue(InstrumentationRegistry.getInstrumentation().targetContext.applicationContext is App)
    SQLiteDatabase.open(":memory:").use { db ->
      db.version = 11
      assertEquals(11, db.version)
      db.execute("CREATE TABLE sample(i INTEGER, r REAL, s TEXT, b BLOB, n TEXT)")
      assertTrue(db.hasTable("sample"))
      val text = "月光\u0000📚"
      val blob = byteArrayOf(0, -1, 1)
      db.compile("INSERT INTO sample VALUES(?,?,?,?,?)").use { insert ->
        insert.bind(Long.MAX_VALUE, 1.25, text, blob, null).stepThis()
        insert.bind(2, 1f, "", byteArrayOf(), "a").stepThis()
      }
      db.compile("SELECT * FROM sample ORDER BY rowid").use { statement ->
        statement.query().use { cursor ->
          assertThrows(IllegalStateException::class.java) { cursor.getInt32(0) }
          assertEquals(5, cursor.count)
          assertTrue(cursor.next())
          assertEquals(Long.MAX_VALUE, cursor.getInt64(0))
          assertEquals(1.25, cursor.getDouble(1), 0.0)
          assertEquals(text, cursor.getString(2))
          assertArrayEquals(blob, cursor.getBlob(3))
          assertTrue(cursor.columnIsNull(4))
          assertTrue(cursor.next())
          assertArrayEquals(byteArrayOf(), cursor.getBlob(3))
          assertFalse(cursor.next())
          assertFalse(cursor.next())
        }
        assertThrows(IllegalStateException::class.java) { statement.step() }
      }
    }
  }

  @Test
  fun rollsBackFailedWritesAndClosesOutstandingStatements() {
    val db = SQLiteDatabase.open(":memory:")
    db.execute("CREATE TABLE sample(id INTEGER PRIMARY KEY)")
    assertThrows(SQLiteException::class.java) {
      db.transaction {
        db.execute("INSERT INTO sample VALUES(?)", 1)
        db.execute("INSERT INTO sample VALUES(?)", 1)
      }
    }
    assertEquals(0, db.query("SELECT count(*) FROM sample") { it.getInt32(0) }.single())
    val statement = db.compile("SELECT 1")
    db.close()
    db.close()
    assertThrows(IllegalStateException::class.java) { statement.step() }
  }
}
