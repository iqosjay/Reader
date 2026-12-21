package com.roy.android.reader.modules.speech

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import com.roy.android.reader.R
import com.roy.android.reader.base.PageArgs
import com.roy.android.reader.data.UserMessage
import com.roy.android.reader.database.PreferenceKeys
import com.roy.android.reader.modules.main.LauncherActivity
import com.roy.android.reader.modules.settings.setting
import com.roy.android.reader.parser.Position
import com.roy.android.reader.reader.TextTransform
import com.roy.android.reader.repo
import java.util.Locale
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

class SpeechService : Service() {
  companion object {
    val spoken = MutableStateFlow<Pair<String, Position>?>(null)
    private const val CHANNEL = "speech"
    private const val STOP = "reader.stop"
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val initialized = CompletableDeferred<Boolean>()
  private val completed = Channel<Pair<String, Boolean>>(Channel.UNLIMITED)
  private var task: Job? = null
  private var timer: Job? = null
  private var tts: TextToSpeech? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    if (26 <= Build.VERSION.SDK_INT) {
      val manager = getSystemService(NotificationManager::class.java)
      manager?.createNotificationChannel(NotificationChannel(CHANNEL, repo.strings.getString(R.string.speech_channel), NotificationManager.IMPORTANCE_LOW))
    }
    tts = TextToSpeech(this) { status -> initialized.complete(TextToSpeech.SUCCESS == status) }
    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
      override fun onStart(utteranceId: String) {}
      override fun onDone(utteranceId: String) {
        completed.trySend(utteranceId to true)
      }
      @Deprecated("Required by Android")
      override fun onError(utteranceId: String) {
        completed.trySend(utteranceId to false)
      }
    })
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val id = intent?.getStringExtra(PageArgs.BOOK)
    if (STOP == intent?.action || null == id) {
      stopSelf()
      return START_NOT_STICKY
    }
    val point = Position(intent.getIntExtra(PageArgs.CHAPTER, 0), intent.getIntExtra(PageArgs.OFFSET, 0))
    val stop = PendingIntent.getService(this, 0, Intent(this, SpeechService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
    val launch = PendingIntent.getActivity(this, 0, Intent(this, LauncherActivity::class.java).putExtra(LauncherActivity.EXTRA_RESUME, id),
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val title = repo.books.value.find { it.id == id }?.title ?: repo.strings.getString(R.string.app_name)
    val notification = NotificationCompat.Builder(this, CHANNEL)
      .setContentTitle(title).setContentText(repo.strings.getString(R.string.speech_active)).setSmallIcon(R.drawable.ic_audio)
      .setContentIntent(launch).setOngoing(true).addAction(R.drawable.ic_audio, repo.strings.getString(R.string.speech_stop), stop).build()
    startForeground(41, notification)
    task?.cancel()
    timer?.cancel()
    spoken.value = id to point
    task = scope.launch {
      try {
        repo.ready.first { it }
        val options = repo.options.value
        val timerMinutes = options.setting(PreferenceKeys.SPEECH_TIMER)
        if (0 < timerMinutes) {
          timer = scope.launch {
            delay(timerMinutes.minutes)
            stopSelf(startId)
          }
        }
        if (!withTimeout(15.seconds) { initialized.await() }) {
          throw UserMessage(repo.strings.getString(R.string.no_voice_engine))
        }
        val engine = checkNotNull(tts)
        val book = withContext(Dispatchers.IO) { repo.novel(id) }
        val transform = withContext(Dispatchers.Default) {
          TextTransform(applicationContext, options.setting(PreferenceKeys.CONVERSION), options.text(PreferenceKeys.RULES))
        }
        val sample = withContext(Dispatchers.IO) { book.read(point.chapter).text.take(1024) }
        val preferred = if (sample.any { it in '\u3400'..'\u9fff' }) { Locale.CHINESE } else { Locale.getDefault() }
        val voice = engine.voices.orEmpty().filter { !it.isNetworkConnectionRequired && preferred.language == it.locale.language }
          .maxByOrNull { it.quality }
        if (null == voice || TextToSpeech.SUCCESS != engine.setVoice(voice)) {
          throw UserMessage(repo.strings.getString(R.string.install_voice, preferred.displayLanguage))
        }
        engine.apply {
          this.setSpeechRate(options.setting(PreferenceKeys.SPEECH_RATE) / 100f)
          this.setPitch(options.setting(PreferenceKeys.SPEECH_PITCH) / 100f)
          this.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        }
        val length = book.chapters.sumOf { it.length.toLong() }.coerceAtLeast(1)
        var base = book.chapters.take(point.chapter).sumOf { it.length.toLong() }
        for (chapter in point.chapter until book.chapters.size) {
          val text = withContext(Dispatchers.IO) { book.read(chapter).text }
          var offset = if (chapter == point.chapter) { point.offset } else { 0 }
          while (isActive && offset < text.length) {
            val punctuation = text.indexOfAny(charArrayOf('。', '！', '？', '.', '\n'), offset).takeIf { 0 <= it } ?: text.length
            val end = minOf(text.length, offset + 300, punctuation + 1)
            val chunk = transform.apply(text.substring(offset, end)).first.replace("\uFFFC", "").trim()
            if (chunk.isNotBlank()) {
              val token = "$startId-$chapter-$offset"
              spoken.value = id to Position(chapter, offset)
              repo.db.progress(id, chapter, offset, ((base + offset) * 100 / length).toInt(), System.currentTimeMillis())
              if (TextToSpeech.SUCCESS != engine.speak(chunk, TextToSpeech.QUEUE_FLUSH, null, token)) {
                throw UserMessage(repo.strings.getString(R.string.speech_start_failed))
              }
              while (true) {
                val result = completed.receive()
                if (result.first == token) {
                  if (!result.second) {
                    throw UserMessage(repo.strings.getString(R.string.speech_voice_failed))
                  }
                  break
                }
              }
            }
            offset = end
          }
          base += text.length
        }
      } catch (x: Throwable) {
        if (x is CancellationException) {
          throw x
        }
        repo.notice(repo.errorText(x, R.string.speech_failed))
      } finally {
        stopSelf(startId)
      }
    }
    return START_NOT_STICKY
  }

  override fun onDestroy() {
    scope.cancel()
    completed.close()
    spoken.value = null
    tts?.let {
      it.stop()
      it.shutdown()
    }
    tts = null
    stopForeground(STOP_FOREGROUND_REMOVE)
    super.onDestroy()
  }
}
