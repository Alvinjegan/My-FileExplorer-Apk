package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import com.example.domain.model.AudioMediaItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class AudioPlaybackState(
  val activeTrack: AudioMediaItem? = null,
  val isPlaying: Boolean = false,
  val isPrepared: Boolean = false,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val errorMessage: String? = null,
)

interface MediaPlayerBackend {
  fun prepareAndPlay(
    uri: Uri,
    onPrepared: (durationMs: Long) -> Unit,
    onCompletion: () -> Unit,
    onError: (String) -> Unit,
  )

  fun start()

  fun pause()

  fun seekTo(positionMs: Long)

  fun currentPositionMs(): Long

  fun isPlaying(): Boolean

  fun stopAndRelease()
}

class AndroidMediaPlayerBackend(
  private val context: Context,
) : MediaPlayerBackend {

  private var player: MediaPlayer? = null

  override fun prepareAndPlay(
    uri: Uri,
    onPrepared: (durationMs: Long) -> Unit,
    onCompletion: () -> Unit,
    onError: (String) -> Unit,
  ) {
    stopAndRelease()
    val mp = MediaPlayer()
    player = mp
    try {
      mp.setAudioAttributes(
        AudioAttributes.Builder()
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .build()
      )
      mp.setOnPreparedListener { prepared ->
        prepared.start()
        onPrepared(prepared.duration.coerceAtLeast(0).toLong())
      }
      mp.setOnCompletionListener { onCompletion() }
      mp.setOnErrorListener { _, what, extra ->
        onError("Unable to play audio (code $what/$extra)")
        true
      }
      mp.setDataSource(context, uri)
      mp.prepareAsync()
    } catch (t: Throwable) {
      stopAndRelease()
      onError(t.message ?: "Unable to open audio file")
    }
  }

  override fun start() {
    runCatching { player?.start() }
  }

  override fun pause() {
    runCatching { player?.pause() }
  }

  override fun seekTo(positionMs: Long) {
    runCatching { player?.seekTo(positionMs.coerceAtLeast(0L).toInt()) }
  }

  override fun currentPositionMs(): Long =
    runCatching { player?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)

  override fun isPlaying(): Boolean = runCatching { player?.isPlaying == true }.getOrDefault(false)

  override fun stopAndRelease() {
    val current = player
    player = null
    if (current != null) {
      runCatching {
        if (current.isPlaying) current.stop()
      }
      runCatching { current.release() }
    }
  }
}

@Singleton
class AudioPlaybackController(
  private val backendFactory: () -> MediaPlayerBackend,
  private val scope: CoroutineScope,
) {

  @Inject
  constructor(
    @ApplicationContext context: Context,
  ) : this(
    backendFactory = { AndroidMediaPlayerBackend(context) },
    scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
  )

  private val _state = MutableStateFlow(AudioPlaybackState())
  val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

  private var backend: MediaPlayerBackend? = null
  private var tickerJob: Job? = null

  fun playOrToggle(track: AudioMediaItem) {
    val current = _state.value
    if (current.activeTrack?.file?.id == track.file.id && current.isPrepared) {
      if (current.isPlaying) pause() else resume()
      return
    }
    startNewTrack(track)
  }

  private fun startNewTrack(track: AudioMediaItem) {
    stopTicker()
    backend?.stopAndRelease()
    val newBackend = backendFactory().also { backend = it }
    val uri =
      if (!track.file.path.isNullOrBlank()) Uri.fromFile(java.io.File(track.file.path))
      else Uri.parse(track.file.uriString)

    _state.value =
      AudioPlaybackState(
        activeTrack = track,
        isPlaying = false,
        isPrepared = false,
        positionMs = 0L,
        durationMs = track.durationMs,
        errorMessage = null,
      )

    newBackend.prepareAndPlay(
      uri = uri,
      onPrepared = { preparedDurationMs ->
        val resolvedDuration = if (preparedDurationMs > 0L) preparedDurationMs else track.durationMs
        _state.value =
          _state.value.copy(
            isPlaying = true,
            isPrepared = true,
            durationMs = resolvedDuration,
            errorMessage = null,
          )
        startTicker()
      },
      onCompletion = {
        stopTicker()
        _state.value =
          _state.value.copy(
            isPlaying = false,
            positionMs = _state.value.durationMs,
          )
      },
      onError = { msg ->
        stopTicker()
        _state.value =
          _state.value.copy(
            isPlaying = false,
            isPrepared = false,
            errorMessage = msg,
          )
      },
    )
  }

  fun pause() {
    backend?.pause()
    stopTicker()
    _state.value = _state.value.copy(isPlaying = false)
  }

  fun resume() {
    val current = _state.value
    if (current.activeTrack == null || !current.isPrepared) return
    if (current.durationMs > 0L && current.positionMs >= current.durationMs) {
      backend?.seekTo(0L)
    }
    backend?.start()
    _state.value = _state.value.copy(isPlaying = true)
    startTicker()
  }

  fun seekTo(positionMs: Long) {
    val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
    backend?.seekTo(clamped)
    _state.value = _state.value.copy(positionMs = clamped)
  }

  fun stop() {
    stopTicker()
    backend?.stopAndRelease()
    backend = null
    _state.value = AudioPlaybackState()
  }

  private fun startTicker() {
    stopTicker()
    tickerJob =
      scope.launch {
        while (isActive && _state.value.isPlaying) {
          val pos = backend?.currentPositionMs() ?: _state.value.positionMs
          _state.value = _state.value.copy(positionMs = pos)
          delay(250L)
        }
      }
  }

  private fun stopTicker() {
    tickerJob?.cancel()
    tickerJob = null
  }
}
