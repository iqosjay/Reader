package com.roy.android.reader.modules.backup

import android.net.Uri
import com.google.gson.Gson
import com.roy.android.reader.R
import com.roy.android.reader.data.BookFiles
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

private const val BACKUP_VERSION = 1
private const val MANIFEST_ENTRY = "reader.json"
private const val WRITE_TRUNCATE = "wt"
private const val RESTORE_PREFIX = "restore"
private const val ARCHIVE_SUFFIX = ".zip"
private const val ASSET_PREFIX = "asset"

private val Book.sourceEntry get() = "$id/${BookFiles.SOURCE}"
private val Book.coverEntry get() = "$id/${BookFiles.COVER}"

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
  val snapshot = Backup(BACKUP_VERSION, db.library().first(), db.allMarks(), db.history().first(), options.value.values)
  val stream = requireNotNull(app.contentResolver.openOutputStream(uri, WRITE_TRUNCATE))
  ZipOutputStream(stream.buffered()).use { zip ->
    suspend fun include(file: File, name: String) {
      zip.putNextEntry(ZipEntry(name))
      file.inputStream().use { it.transfer(zip) }
      zip.closeEntry()
    }
    zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
    zip.write(Gson().toJson(snapshot).toByteArray())
    zip.closeEntry()
    for ((index, book) in snapshot.books.withIndex()) {
      task.value = Task(strings.getString(R.string.backup_book, book.title), index * 100 / snapshot.books.size)
      val dir = directory(book.id)
      include(File(dir, BookFiles.SOURCE), book.sourceEntry)
      val cover = File(dir, BookFiles.COVER)
      if (cover.isFile) {
        include(cover, book.coverEntry)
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
  val file = File.createTempFile(RESTORE_PREFIX, ARCHIVE_SUFFIX, app.cacheDir)
  try {
    requireNotNull(app.contentResolver.openInputStream(uri)).use { input ->
      file.outputStream().use { input.transfer(it) }
    }
    ZipFile(file).use { zip ->
      val entry = zip.getEntry(MANIFEST_ENTRY) ?: throw UserMessage(strings.getString(R.string.backup_invalid))
      require(entry.size in 1L..33554432L)
      val snapshot = zip.getInputStream(entry).bufferedReader().use { Gson().fromJson(it, Backup::class.java) }
      if (BACKUP_VERSION != snapshot.version) {
        throw UserMessage(strings.getString(R.string.backup_version))
      }
      val ids = snapshot.books.map { it.id }.toSet()
      if (ids.size != snapshot.books.size || snapshot.notes.any { it.book !in ids }) {
        throw UserMessage(strings.getString(R.string.backup_corrupt))
      }
      for (book in snapshot.books) {
        directory(book.id)
        val source = requireNotNull(zip.getEntry(book.sourceEntry))
        if (0 >= source.size || source.size >= root.usableSpace) {
          throw UserMessage(strings.getString(R.string.backup_space))
        }
      }
      suspend fun restoreFile(name: String, dest: File) {
        val resource = zip.getEntry(name) ?: return
        require(resource.size in 1L..67108864L)
        val tmp = File.createTempFile(ASSET_PREFIX, BookFiles.TEMP_SUFFIX, dest.parentFile)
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
        zip.getInputStream(zip.getEntry(book.sourceEntry)).use { importOne(it, book.name, book) }
        restoreFile(book.coverEntry, File(directory(book.id), BookFiles.COVER))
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
