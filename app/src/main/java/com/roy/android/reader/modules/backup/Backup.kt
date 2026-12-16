package com.roy.android.reader.modules.backup

import android.net.Uri
import com.google.gson.Gson
import com.roy.android.reader.R
import com.roy.android.reader.data.Repository
import com.roy.android.reader.data.Task
import com.roy.android.reader.data.UserMessage
import com.roy.android.reader.database.Book
import com.roy.android.reader.database.Daily
import com.roy.android.reader.database.Mark
import com.roy.android.reader.database.Options
import com.roy.android.reader.widgets.ReaderWidget
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private data class Backup(
  val version: Int,
  val books: List<Book>,
  val notes: List<Mark>,
  val records: List<Daily>,
  val options: Map<String, String>
)

private suspend fun InputStream.transfer(output: OutputStream) {
  val buffer = ByteArray(65536)
  while (true) {
    currentCoroutineContext().ensureActive()
    val size = read(buffer)
    if (0 > size) {
      return
    }
    output.write(buffer, 0, size)
  }
}

fun Repository.backup(uri: Uri) = launchTask(strings.getString(R.string.backup_create)) {
  val snapshot = Backup(1, db.library().first(), db.allMarks(), db.history().first(), options.value.values)
  val stream = requireNotNull(app.contentResolver.openOutputStream(uri, "wt"))
  ZipOutputStream(stream.buffered()).use { zip ->
    suspend fun include(file: File, name: String) {
      zip.putNextEntry(ZipEntry(name))
      file.inputStream().use { it.transfer(zip) }
      zip.closeEntry()
    }
    zip.putNextEntry(ZipEntry("reader.json"))
    zip.write(Gson().toJson(snapshot).toByteArray())
    zip.closeEntry()
    for ((index, book) in snapshot.books.withIndex()) {
      task.value = Task(strings.getString(R.string.backup_book, book.title), index * 100 / snapshot.books.size)
      val dir = directory(book.id)
      include(File(dir, "source"), "${book.id}/source")
      val cover = File(dir, "cover")
      if (cover.isFile) {
        include(cover, "${book.id}/cover")
      }
    }
    for (file in listOf(font, texture)) {
      if (file.isFile) {
        include(file, file.name)
      }
    }
  }
  strings.getString(R.string.backup_complete, snapshot.books.size)
}

fun Repository.restore(uri: Uri) = launchTask(strings.getString(R.string.backup_loading)) {
  val file = File.createTempFile("restore", ".zip", app.cacheDir)
  try {
    requireNotNull(app.contentResolver.openInputStream(uri)).use { input ->
      file.outputStream().use { input.transfer(it) }
    }
    ZipFile(file).use { zip ->
      val entry = zip.getEntry("reader.json") ?: throw UserMessage(strings.getString(R.string.backup_invalid))
      require(entry.size in 1L..33554432L)
      val snapshot = zip.getInputStream(entry).bufferedReader().use { Gson().fromJson(it, Backup::class.java) }
      if (1 != snapshot.version) {
        throw UserMessage(strings.getString(R.string.backup_version))
      }
      val ids = snapshot.books.map { it.id }.toSet()
      if (ids.size != snapshot.books.size || snapshot.notes.any { it.book !in ids }) {
        throw UserMessage(strings.getString(R.string.backup_corrupt))
      }
      for (book in snapshot.books) {
        directory(book.id)
        val source = requireNotNull(zip.getEntry("${book.id}/source"))
        if (0 >= source.size || source.size >= root.usableSpace) {
          throw UserMessage(strings.getString(R.string.backup_space))
        }
      }
      suspend fun restoreFile(name: String, dest: File) {
        val resource = zip.getEntry(name) ?: return
        require(resource.size in 1L..67108864L)
        val tmp = File.createTempFile("asset", ".tmp", dest.parentFile)
        try {
          zip.getInputStream(resource).use { input ->
            tmp.outputStream().use { input.transfer(it) }
          }
          if (dest == font) {
            android.graphics.Typeface.createFromFile(tmp)
          }
          check(tmp.renameTo(dest))
        } finally {
          tmp.delete()
        }
      }
      for ((index, book) in snapshot.books.withIndex()) {
        task.value = Task(strings.getString(R.string.restore_book, book.title), index * 100 / snapshot.books.size)
        zip.getInputStream(zip.getEntry("${book.id}/source")).use { importOne(it, book.name, book) }
        restoreFile("${book.id}/cover", File(directory(book.id), "cover"))
      }
      snapshot.notes.forEach { db.annotate(it) }
      snapshot.records.forEach { db.saveDay(it) }
      restoreFile(font.name, font)
      restoreFile(texture.name, texture)
      withContext(Dispatchers.Main) {
        configure(Options(snapshot.options))
        ReaderWidget.update(app)
      }
      strings.getString(R.string.restore_complete, snapshot.books.size)
    }
  } finally {
    file.delete()
  }
}
