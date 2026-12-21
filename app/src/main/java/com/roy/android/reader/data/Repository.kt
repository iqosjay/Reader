package com.roy.android.reader.data

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.content.res.Configuration
import androidx.core.content.ContextCompat
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.documentfile.provider.DocumentFile
import com.roy.android.reader.R
import com.roy.android.reader.common.util.MyLogger
import com.roy.android.reader.database.Book
import com.roy.android.reader.database.Library
import com.roy.android.reader.database.Options
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.database.Settings
import com.roy.android.reader.modules.transfer.Transfer
import com.roy.android.reader.parser.ChapterIndex
import com.roy.android.reader.parser.LocalNovel
import com.roy.android.reader.parser.NovelFormat
import com.roy.android.reader.parser.ParseFailure
import com.roy.android.reader.parser.parseNovel
import com.roy.android.reader.theme.Palette
import com.roy.android.reader.widgets.ReaderWidget
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class UserMessage(message: String) : RuntimeException(message)

data class Task(val message: String, val percent: Int = -1, val importing: Boolean = false)
internal data class ImportResult(val id: String, val fresh: Boolean)

class Repository(val app: Application) {
  private companion object {
    const val TAG = "Repository"
    const val BOOK_ID_ALGORITHM = "SHA-256"
    const val READ_MODE = "r"
    val BOOK_EXTENSIONS = setOf(NovelFormat.TXT_EXTENSION, NovelFormat.EPUB_EXTENSION)
  }

  // AppCompat applies per-app locales to Activities only on older Android versions.
  @Volatile
  var strings: Context = ContextCompat.getContextForLanguage(app)
    private set

  private var lastLocales = strings.resources.configuration.locales

  fun syncLanguage(context: Context) {
    val locales = context.resources.configuration.locales
    if (locales != lastLocales) {
      lastLocales = locales
      strings = app.createConfigurationContext(Configuration().apply { this.setLocales(locales) })
      scope.launch { ReaderWidget.update(app) }
    }
  }

  val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  val db = Library(app)
  val books = db.library().stateIn(scope, SharingStarted.Eagerly, emptyList())
  val days = db.history().stateIn(scope, SharingStarted.Eagerly, emptyList())
  val options = MutableStateFlow(Options())
  val task = MutableStateFlow<Task?>(null)
  val pendingOpen = MutableStateFlow<String?>(null)
  val ready = MutableStateFlow(false)
  private val settings = Settings(app)
  private val lock = Mutex()
  private val writes = Mutex()
  private var work: Job? = null
  val root = File(app.filesDir, BookFiles.LIBRARY)
  val font = File(app.filesDir, BookFiles.FONT)
  val texture = File(app.filesDir, BookFiles.TEXTURE)
  private val previousTexture = File(app.cacheDir, BookFiles.PREVIOUS_TEXTURE)
  @Volatile private var previousRevision = ""
  val transfer by lazy { Transfer(this) }

  init {
    scope.launch {
      withContext(Dispatchers.IO) {
        root.mkdirs()
        for (dir in root.listFiles().orEmpty()) {
          if (dir.name.startsWith(BookFiles.PENDING_PREFIX)) {
            dir.deleteRecursively()
          } else if (dir.name.matches(BookFiles.idPattern)) {
            // A process death can interrupt the two renames used to replace a chapter index.
            val content = File(dir, BookFiles.CONTENT)
            val old = File(dir, BookFiles.PREVIOUS_CONTENT)
            if (!content.exists() && old.isDirectory) {
              old.renameTo(content)
            }
            File(dir, BookFiles.NEW_CONTENT).deleteRecursively()
          }
        }
        val saved = settings.flow.first()
        // Even plain white can open the full gallery. Keep its first palette read off the UI thread.
        Palette.preload(app)
        options.value = saved
      }
      ready.value = true
    }
  }

  fun configure(next: Options) {
    options.value = next
    scope.launch {
      writes.withLock { settings.write(next) }
    }
  }

  fun configure(key: String, value: Any) = configure(options.value.change(key, value))

  fun directory(id: String): File {
    require(id.matches(BookFiles.idPattern))
    return File(root, id)
  }

  fun novel(id: String) = LocalNovel(File(directory(id), BookFiles.CONTENT)) { index, epub ->
    if (!epub && 0 == index) {
      strings.getString(R.string.main_text)
    } else {
      strings.getString(R.string.chapter_number, index + 1)
    }
  }

  // Details and notes must remain accessible even when the text index needs rebuilding.
  internal fun splitChapters(id: String): ChapterIndex? = try {
    val source = novel(id)
    source.chapterIndex.takeIf { it.starts.isNotEmpty() && it.starts.size < source.chapters.size }
  } catch (x: Throwable) {
    if (x is CancellationException || x is Error) {
      throw x
    }
    MyLogger.warn(TAG, "Unable to read the chapter index. Using stored section numbers.", x)
    null
  }

  fun errorText(x: Throwable, fallback: Int): String = when (x) {
    is ParseFailure                           -> strings.getString(x.messageId, x.detail)
    is java.util.regex.PatternSyntaxException -> strings.getString(R.string.bad_pattern)
    is UserMessage                            -> x.message.orEmpty()
    else                                      -> strings.getString(fallback)
  }

  fun cover(book: Book): File {
    val dir = directory(book.id)
    return File(dir, BookFiles.COVER).takeIf { it.isFile } ?: File(dir, BookFiles.CONTENT_COVER)
  }

  fun notice(message: String) {
    scope.launch { Toast.makeText(app, message, Toast.LENGTH_LONG).show() }
  }

  fun launchTask(label: String, importing: Boolean = false, action: suspend () -> String): Boolean {
    // Cancellation may still be cleaning up the previous task and its progress state.
    if (work?.let { !it.isCompleted } ?: false) {
      notice(strings.getString(R.string.task_busy))
      return false
    }
    task.value = Task(label, importing = importing)
    work = scope.launch {
      try {
        val message = withContext(Dispatchers.IO) { lock.withLock { action() } }
        notice(message)
      } catch (x: Throwable) {
        if (x is CancellationException) {
          notice(strings.getString(R.string.task_cancelled))
          throw x
        }
        MyLogger.error(TAG, "Library operation failed", x)
        notice(errorText(x, R.string.operation_failed))
      } finally {
        task.value = null
      }
    }
    return true
  }

  fun cancel() {
    work?.cancel()
  }

  fun importFiles(files: List<Uri>, tree: Uri? = null, openAfter: Boolean = false) = launchTask(
    strings.getString(if (null == tree) { R.string.import_preparing } else { R.string.scanning }), importing = true
  ) {
    ready.first { it }
    val list = files.toMutableList()
    if (null != tree) {
      val pending = ArrayDeque<DocumentFile>()
      val seen = hashSetOf<Uri>()
      pending.add(requireNotNull(DocumentFile.fromTreeUri(app, tree)))
      while (pending.isNotEmpty()) {
        currentCoroutineContext().ensureActive()
        val folder = pending.removeFirst()
        if (!seen.add(folder.uri)) {
          continue
        }
        for (file in folder.listFiles()) {
          if (file.isDirectory) {
            pending.add(file)
          } else if (file.name.orEmpty().substringAfterLast('.').lowercase() in BOOK_EXTENSIONS) {
            list.add(file.uri)
          }
        }
      }
    }
    if (list.isEmpty()) {
      throw UserMessage(strings.getString(R.string.no_books))
    }
    var imported = 0
    var duplicates = 0
    var failed = 0
    var reason = ""
    for ((index, uri) in list.withIndex()) {
      currentCoroutineContext().ensureActive()
      try {
        if (ContentResolver.SCHEME_CONTENT != uri.scheme) {
          throw UserMessage(strings.getString(R.string.file_permission))
        }
        val name = displayName(uri)
        val item = strings.getString(R.string.import_progress, index + 1, list.size, name)
        val label = strings.getString(R.string.import_copying, item)
        val start = index * 100L
        // Some document providers stream a file without reporting its length.
        var percent = if (1 == list.size) { -1 } else { (start / list.size).toInt() }
        task.value = Task(label, percent, importing = true)
        val result = requireNotNull(app.contentResolver.openAssetFileDescriptor(uri, READ_MODE)).use { asset ->
          val length = asset.length
          asset.createInputStream().use { input ->
            importOne(input, name, onIndexing = {
              percent = ((start + 99L) / list.size).toInt()
              task.value = Task(strings.getString(R.string.import_indexing, item), percent, importing = true)
            }) { copied ->
              if (0 < length) {
                val next = ((start + minOf(99L, copied * 100 / length)) / list.size).toInt()
                if (percent != next) {
                  percent = next
                  task.value = Task(label, percent, importing = true)
                }
              }
            }
          }
        }
        if (openAfter && 1 == list.size) {
          pendingOpen.value = result.id
        }
        if (result.fresh) {
          ++imported
        } else {
          ++duplicates
        }
      } catch (x: Throwable) {
        if (x is CancellationException) {
          throw x
        }
        ++failed
        reason = "\n" + errorText(x, R.string.read_failed)
      }
    }
    strings.getString(R.string.import_summary, imported, duplicates, failed, reason)
  }

  private fun displayName(uri: Uri): String {
    val name = app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
      if (it.moveToFirst()) { it.getString(0) } else { null }
    }
    if (null != name) {
      return name
    }
    val suffix = if (MimeTypes.EPUB == app.contentResolver.getType(uri)) { NovelFormat.EPUB_SUFFIX } else { NovelFormat.TXT_SUFFIX }
    return strings.getString(R.string.untitled) + suffix
  }

  suspend fun receive(input: InputStream, name: String, expectedId: String? = null): Boolean = lock.withLock {
    ready.first { it }
    importOne(input, name, expectedId = expectedId).fresh
  }

  internal suspend fun importOne(
    input: InputStream,
    name: String,
    original: Book? = null,
    expectedId: String? = null,
    onIndexing: () -> Unit = {},
    progress: (Long) -> Unit = {}
  ): ImportResult {
    val stage = File(root, BookFiles.PENDING_PREFIX + UUID.randomUUID())
    if (!stage.mkdirs()) {
      throw UserMessage(strings.getString(R.string.directory_failed))
    }
    try {
      val source = File(stage, BookFiles.SOURCE)
      val hash = MessageDigest.getInstance(BOOK_ID_ALGORITHM)
      var size = 0L
      source.outputStream().use { output ->
        val buffer = ByteArray(65536)
        while (true) {
          currentCoroutineContext().ensureActive()
          val bytes = input.read(buffer)
          if (0 > bytes) {
            break
          }
          hash.update(buffer, 0, bytes)
          output.write(buffer, 0, bytes)
          size += bytes
          progress(size)
        }
      }
      val id = hash.digest().joinToString("") { "%02x".format(it) }
      if (null != original && original.id != id) {
        throw UserMessage(strings.getString(R.string.backup_checksum))
      }
      if (null != expectedId && expectedId != id) {
        throw UserMessage(strings.getString(R.string.direct_corrupt))
      }
      val existing = db.find(id)
      if (null != existing) {
        if (null == original) {
          db.archive(listOf(id), false)
        } else {
          db.put(original.copy(count = existing.count, encoding = existing.encoding, pattern = existing.pattern))
        }
        return ImportResult(id, false)
      }
      if (0L >= size) {
        throw UserMessage(strings.getString(R.string.empty_file))
      }
      val epub = source.inputStream().use { 80 == it.read() && 75 == it.read() && 3 == it.read() && 4 == it.read() }
      val filename = if (epub && !name.endsWith(NovelFormat.EPUB_SUFFIX, true)) { name + NovelFormat.EPUB_SUFFIX } else { name }
      onIndexing()
      val metadata = parseNovel(
        source, File(stage, BookFiles.CONTENT), filename,
        original?.encoding ?: options.value.text(PreferenceKeys.ENCODING),
        original?.pattern ?: options.value.text(PreferenceKeys.PATTERN)
      )
      val book = original?.copy(count = metadata.chapters) ?: Book(
        id, filename, metadata.title, metadata.author, metadata.encoding, metadata.chapters, options.value.text(PreferenceKeys.PATTERN)
      )
      currentCoroutineContext().ensureActive()
      withContext(NonCancellable) {
        val dest = directory(id)
        if (dest.exists()) {
          check(dest.deleteRecursively())
        }
        if (!stage.renameTo(dest)) {
          throw UserMessage(strings.getString(R.string.save_failed))
        }
        try {
          db.put(book)
        } catch (x: Throwable) {
          dest.deleteRecursively()
          throw x
        }
      }
      return ImportResult(id, true)
    } finally {
      stage.deleteRecursively()
    }
  }

  fun reindex(book: Book, encoding: String, pattern: String) = launchTask(strings.getString(R.string.indexing)) {
    val dir = directory(book.id)
    val stage = File(dir, BookFiles.NEW_CONTENT)
    val content = File(dir, BookFiles.CONTENT)
    val old = File(dir, BookFiles.PREVIOUS_CONTENT)
    stage.deleteRecursively()
    try {
      val meta = parseNovel(File(dir, BookFiles.SOURCE), stage, book.name, encoding, pattern)
      currentCoroutineContext().ensureActive()
      withContext(NonCancellable) {
        old.deleteRecursively()
        check(content.renameTo(old))
        try {
          check(stage.renameTo(content))
          db.put(book.copy(encoding = meta.encoding, pattern = pattern, count = meta.chapters, chapter = 0, position = 0, progress = 0))
        } catch (x: Throwable) {
          content.deleteRecursively()
          old.renameTo(content)
          throw x
        }
        old.deleteRecursively()
      }
    } finally {
      stage.deleteRecursively()
    }
    strings.getString(R.string.index_updated)
  }

  fun delete(ids: List<String>) = launchTask(strings.getString(R.string.deleting)) {
    for (id in ids) {
      currentCoroutineContext().ensureActive()
      withContext(NonCancellable) {
        db.delete(id)
        if (!directory(id).deleteRecursively()) {
          throw UserMessage(strings.getString(R.string.delete_failed))
        }
      }
    }
    withContext(Dispatchers.Main) { ReaderWidget.update(app) }
    strings.getString(R.string.copy_deleted)
  }

  fun restoreReadingTheme(next: Options) {
    if (null != task.value) {
      notice(strings.getString(R.string.task_busy))
      return
    }
    val revision = next.text(PreferenceKeys.TEXTURE)
    if (revision.isNotEmpty() && revision == previousRevision) {
      if (!previousTexture.renameTo(texture)) {
        notice(strings.getString(R.string.operation_failed))
        return
      }
      previousRevision = ""
    }
    configure(next)
  }

  fun asset(uri: Uri, target: String, retainTexture: String = "") = launchTask(strings.getString(R.string.loading_asset)) {
    val file = when (target) {
      PreferenceKeys.FONT    -> font
      PreferenceKeys.TEXTURE -> texture
      else                   -> File(directory(target), BookFiles.COVER)
    }
    val temp = File(file.parentFile, file.name + BookFiles.TEMP_SUFFIX)
    try {
      requireNotNull(app.contentResolver.openInputStream(uri)).use { input ->
        temp.outputStream().use { input.copyTo(it) }
      }
      if (file == font) {
        android.graphics.Typeface.createFromFile(temp)
      } else {
        val bounds = android.graphics.BitmapFactory.Options().apply { this.inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(temp.path, bounds)
        if (0 >= bounds.outWidth) {
          throw UserMessage(strings.getString(R.string.unsupported_image))
        }
      }
      // A sheet can preview several replacements before reverting to its opening image.
      if (file == texture && retainTexture.isNotEmpty() && previousRevision != retainTexture && texture.isFile) {
        previousRevision = ""
        texture.copyTo(previousTexture, overwrite = true)
        previousRevision = retainTexture
      }
      check(temp.renameTo(file))
      if (file == font || file == texture) {
        withContext(Dispatchers.Main) {
          val next = options.value.change(target, System.currentTimeMillis())
          configure(if (file == texture) { next.change(PreferenceKeys.READING_NIGHT, false) } else { next })
        }
      } else {
        db.cover(target, System.currentTimeMillis())
      }
    } finally {
      temp.delete()
    }
    strings.getString(R.string.updated)
  }
}
