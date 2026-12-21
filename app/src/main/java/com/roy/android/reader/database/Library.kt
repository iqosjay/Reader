package com.roy.android.reader.database

import android.content.Context
import com.roy.android.reader.R
import com.roy.android.reader.common.sqlite.SQLiteCursor
import com.roy.android.reader.common.sqlite.SQLiteDatabase
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private const val DATABASE_FILE = "reader.db"

class Library(context: Context) {
  private val file = File(context.filesDir, DATABASE_FILE)
  private val worker = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
  private val booksChanged = MutableStateFlow(0L)
  private val marksChanged = MutableStateFlow(0L)
  private val daysChanged = MutableStateFlow(0L)

  // The connection and statements never escape the database thread.
  private val database by lazy {
    val db = SQLiteDatabase.open(file.absolutePath)
    try {
      db.transaction {
        when (db.version) {
          0    -> {
            db.execute("""CREATE TABLE books(
              id TEXT PRIMARY KEY, name TEXT NOT NULL, title TEXT NOT NULL, author TEXT NOT NULL,
              encoding TEXT NOT NULL, count INTEGER NOT NULL, pattern TEXT NOT NULL, category TEXT NOT NULL,
              archived INTEGER NOT NULL, chapter INTEGER NOT NULL, position INTEGER NOT NULL, progress INTEGER NOT NULL,
              updated INTEGER NOT NULL, added INTEGER NOT NULL, coverRevision INTEGER NOT NULL)""")
            db.execute("""CREATE TABLE marks(
              id TEXT PRIMARY KEY, book TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
              chapter INTEGER NOT NULL, start INTEGER NOT NULL, end INTEGER NOT NULL, excerpt TEXT NOT NULL,
              note TEXT NOT NULL, color INTEGER NOT NULL, created INTEGER NOT NULL)""")
            db.execute("CREATE INDEX book_marks ON marks(book,created)")
            db.execute("CREATE TABLE daily(day TEXT PRIMARY KEY, seconds INTEGER NOT NULL, characters INTEGER NOT NULL)")
            db.version = 1
          }
          1    -> Unit
          else -> error(context.getString(R.string.database_newer))
        }
      }
      db
    } catch (x: Throwable) {
      db.close()
      throw x
    }
  }

  private suspend fun <T> read(block: SQLiteDatabase.() -> T): T = withContext(worker) { database.block() }

  private suspend fun write(signal: MutableStateFlow<Long>, block: SQLiteDatabase.() -> Unit) {
    withContext(worker) {
      database.block()
      signal.value = signal.value + 1
    }
  }

  private fun book(c: SQLiteCursor) = Book(
    c.getString(0)!!, c.getString(1)!!, c.getString(2)!!, c.getString(3)!!, c.getString(4)!!,
    c.getInt32(5), c.getString(6)!!, c.getString(7)!!, 0 != c.getInt32(8), c.getInt32(9),
    c.getInt32(10), c.getInt32(11), c.getInt64(12), c.getInt64(13), c.getInt64(14)
  )

  private fun mark(c: SQLiteCursor) = Mark(
    c.getString(0)!!, c.getString(1)!!, c.getInt32(2), c.getInt32(3), c.getInt32(4),
    c.getString(5)!!, c.getString(6)!!, c.getInt32(7), c.getInt64(8)
  )

  fun library() = booksChanged.map {
    read { query("SELECT * FROM books ORDER BY updated DESC, added DESC", ::book) }
  }.distinctUntilChanged()

  suspend fun find(id: String) = read { query("SELECT * FROM books WHERE id=?", arrayOf(id), ::book).firstOrNull() }
  suspend fun allMarks() = read { query("SELECT * FROM marks ORDER BY created DESC", ::mark) }
  fun annotations() = marksChanged.map { allMarks() }.distinctUntilChanged()
  fun marks(id: String) = marksChanged.map {
    read { query("SELECT * FROM marks WHERE book=? ORDER BY created DESC", arrayOf(id), ::mark) }
  }.distinctUntilChanged()

  fun history() = daysChanged.map {
    read { query("SELECT * FROM daily ORDER BY day DESC") { Daily(it.getString(0)!!, it.getInt64(1), it.getInt64(2)) } }
  }.distinctUntilChanged()

  suspend fun put(book: Book) = write(booksChanged) {
    // REPLACE deletes a conflicting row first and would cascade into notes.
    execute("""INSERT INTO books VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
      ON CONFLICT(id) DO UPDATE SET name=excluded.name,title=excluded.title,author=excluded.author,
      encoding=excluded.encoding,count=excluded.count,pattern=excluded.pattern,category=excluded.category,
      archived=excluded.archived,chapter=excluded.chapter,position=excluded.position,progress=excluded.progress,
      updated=excluded.updated,added=excluded.added,coverRevision=excluded.coverRevision""",
      book.id, book.name, book.title, book.author, book.encoding, book.count, book.pattern, book.category,
      book.archived, book.chapter, book.position, book.progress, book.updated, book.added, book.coverRevision)
  }

  suspend fun annotate(mark: Mark) = write(marksChanged) {
    execute("INSERT OR REPLACE INTO marks VALUES(?,?,?,?,?,?,?,?,?)", mark.id, mark.book, mark.chapter, mark.start,
      mark.end, mark.excerpt, mark.note, mark.color, mark.created)
  }

  suspend fun saveDay(record: Daily) = write(daysChanged) {
    execute("INSERT OR REPLACE INTO daily VALUES(?,?,?)", record.day, record.seconds, record.characters)
  }

  suspend fun record(date: String, seconds: Long, characters: Long) = write(daysChanged) {
    execute("""INSERT INTO daily VALUES(?,?,?) ON CONFLICT(day) DO UPDATE SET
      seconds=seconds+excluded.seconds,characters=characters+excluded.characters""", date, seconds, characters)
  }

  suspend fun progress(id: String, chapter: Int, offset: Int, percent: Int, time: Long) = write(booksChanged) {
    execute("UPDATE books SET chapter=?, position=?, progress=?, updated=? WHERE id=?", chapter, offset, percent, time, id)
  }

  suspend fun archive(ids: List<String>, archived: Boolean) = write(booksChanged) {
    transaction {
      compile("UPDATE books SET archived=? WHERE id=?").use { stmt ->
        ids.forEach { stmt.bind(archived, it).stepThis() }
      }
    }
  }

  suspend fun group(ids: List<String>, category: String) = write(booksChanged) {
    transaction {
      compile("UPDATE books SET category=? WHERE id=?").use { stmt ->
        ids.forEach { stmt.bind(category, it).stepThis() }
      }
    }
  }

  suspend fun rename(id: String, title: String, author: String) = write(booksChanged) {
    execute("UPDATE books SET title=?, author=? WHERE id=?", title, author, id)
  }

  suspend fun cover(id: String, revision: Long) = write(booksChanged) {
    execute("UPDATE books SET coverRevision=? WHERE id=?", revision, id)
  }

  suspend fun deleteMark(id: String) = write(marksChanged) {
    execute("DELETE FROM marks WHERE id=?", id)
  }

  suspend fun delete(id: String) = write(booksChanged) {
    execute("DELETE FROM books WHERE id=?", id)
    marksChanged.value = marksChanged.value + 1
  }
}
