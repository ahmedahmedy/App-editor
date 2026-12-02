package com.example.editor.media

import android.content.Context
import android.net.Uri
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.example.editor.model.ClipKind
import com.example.editor.model.TimelineClip
import com.example.editor.model.TimelineProject
import com.example.editor.model.TrackType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToLong

@OptIn(UnstableApi::class)
class PlaybackEngine(
  private val context: Context,
  private val scope: CoroutineScope,
) {
  private var mainPlayer: ExoPlayer? = null
  private var overlayPlayer: ExoPlayer? = null
  private val audioPlayers = mutableMapOf<String, ExoPlayer>()

  private var mainTextureView: TextureView? = null
  private var overlayTextureView: TextureView? = null

  private var currentProject: TimelineProject = TimelineProject()
  private var activeMainClipId: String? = null
  private var lastMainEffectsKey: String? = null
  private var activeOverlayClipId: String? = null
  private var lastOverlayEffectsKey: String? = null
  private var activeMainUri: String? = null
  private var activeOverlayUri: String? = null
  private val activeAudioClipIds = mutableMapOf<String, String?>()

  private var isScrubbing = false
  private var effectsDebounceJob: Job? = null
  private var lastClipSwitchRealtimeMs = 0L

  private val _playheadMs = MutableStateFlow(0L)
  val playheadMs: StateFlow<Long> = _playheadMs.asStateFlow()

  private val _isPlaying = MutableStateFlow(false)
  val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

  private val _playbackError = MutableStateFlow<String?>(null)
  val playbackError: StateFlow<String?> = _playbackError.asStateFlow()

  private val _mainVideoAspectRatio = MutableStateFlow<Float?>(null)
  val mainVideoAspectRatio: StateFlow<Float?> = _mainVideoAspectRatio.asStateFlow()

  private val _overlayVideoAspectRatio = MutableStateFlow<Float?>(null)
  val overlayVideoAspectRatio: StateFlow<Float?> = _overlayVideoAspectRatio.asStateFlow()

  private val _activeMainImageClip = MutableStateFlow<TimelineClip?>(null)
  val activeMainImageClip: StateFlow<TimelineClip?> = _activeMainImageClip.asStateFlow()

  private val _activeOverlayImageClip = MutableStateFlow<TimelineClip?>(null)
  val activeOverlayImageClip: StateFlow<TimelineClip?> = _activeOverlayImageClip.asStateFlow()

  private val _activeOverlayVideoClip = MutableStateFlow<TimelineClip?>(null)
  val activeOverlayVideoClip: StateFlow<TimelineClip?> = _activeOverlayVideoClip.asStateFlow()

  private val _activeMainVideoClip = MutableStateFlow<TimelineClip?>(null)
  val activeMainVideoClip: StateFlow<TimelineClip?> = _activeMainVideoClip.asStateFlow()

  private var tickerJob: Job? = null
  private var lastTickRealtimeMs: Long = 0L

  fun attachMainTexture(textureView: TextureView) {
    if (mainTextureView === textureView) return
    mainTextureView = textureView
    ensureMainPlayer().setVideoTextureView(textureView)
  }

  fun detachMainTexture(textureView: TextureView) {
    if (mainTextureView === textureView) {
      mainPlayer?.clearVideoTextureView(textureView)
      mainTextureView = null
    }
  }

  fun attachOverlayTexture(textureView: TextureView) {
    if (overlayTextureView === textureView) return
    textureView.isOpaque = false
    overlayTextureView = textureView
    ensureOverlayPlayer().setVideoTextureView(textureView)
  }

  fun detachOverlayTexture(textureView: TextureView) {
    if (overlayTextureView === textureView) {
      overlayPlayer?.clearVideoTextureView(textureView)
      overlayTextureView = null
    }
  }

  fun clearError() {
    _playbackError.value = null
  }

  fun beginScrubbing() {
    if (_isPlaying.value) pause()
    isScrubbing = true
    mainPlayer?.setSeekParameters(SeekParameters.CLOSEST_SYNC)
    overlayPlayer?.setSeekParameters(SeekParameters.CLOSEST_SYNC)
  }

  fun endScrubbing() {
    if (!isScrubbing) return
    isScrubbing = false
    mainPlayer?.setSeekParameters(SeekParameters.EXACT)
    syncAllTracksToPlayhead(_playheadMs.value, forceSeek = true)
  }

  fun updateProject(project: TimelineProject, forceReloadMedia: Boolean = false) {
    currentProject = project
    val clamped = _playheadMs.value.coerceIn(0L, project.totalDurationMs.coerceAtLeast(0L))
    if (clamped != _playheadMs.value) {
      _playheadMs.value = clamped
    }
    if (forceReloadMedia) {
      activeMainClipId = null
      activeMainUri = null
      lastMainEffectsKey = null
      activeOverlayClipId = null
      activeOverlayUri = null
      lastOverlayEffectsKey = null
      activeAudioClipIds.clear()
    }
    val validAudioTrackIds = project.tracks.filter { it.type == TrackType.AUDIO }.map { it.id }.toSet()
    val toRemove = audioPlayers.keys.filter { it !in validAudioTrackIds }
    toRemove.forEach { trackId ->
      audioPlayers.remove(trackId)?.release()
      activeAudioClipIds.remove(trackId)
    }
    syncAllTracksToPlayhead(_playheadMs.value, forceSeek = forceReloadMedia)
  }

  fun seekTo(targetMs: Long) {
    val duration = currentProject.totalDurationMs.coerceAtLeast(0L)
    val clamped = targetMs.coerceIn(0L, duration)
    _playheadMs.value = clamped
    syncAllTracksToPlayhead(clamped, forceSeek = true)
  }

  fun stepFrame(deltaFrames: Int) {
    pause()
    isScrubbing = false
    mainPlayer?.setSeekParameters(SeekParameters.EXACT)
    val frameMs = currentProject.frameDurationMs
    seekTo(_playheadMs.value + deltaFrames * frameMs)
  }

  fun togglePlayPause() {
    if (_isPlaying.value) pause() else play()
  }

  fun play() {
    val total = currentProject.totalDurationMs
    if (total <= 0L) return
    isScrubbing = false
    if (_playheadMs.value >= total - 25L) {
      _playheadMs.value = 0L
    }
    _playbackError.value = null
    mainPlayer?.setSeekParameters(SeekParameters.CLOSEST_SYNC)
    overlayPlayer?.setSeekParameters(SeekParameters.CLOSEST_SYNC)
    _isPlaying.value = true
    lastTickRealtimeMs = android.os.SystemClock.elapsedRealtime()
    lastClipSwitchRealtimeMs = lastTickRealtimeMs
    syncAllTracksToPlayhead(_playheadMs.value, forceSeek = true)
    startTicker()
  }

  fun pause() {
    if (!_isPlaying.value) return
    _isPlaying.value = false
    tickerJob?.cancel()
    tickerJob = null
    mainPlayer?.pause()
    overlayPlayer?.pause()
    audioPlayers.values.forEach { it.pause() }
  }

  private fun startTicker() {
    tickerJob?.cancel()
    tickerJob = scope.launch {
      while (isActive && _isPlaying.value) {
        val now = android.os.SystemClock.elapsedRealtime()
        val delta = (now - lastTickRealtimeMs).coerceIn(0L, 48L)
        lastTickRealtimeMs = now

        val total = currentProject.totalDurationMs
        if (total <= 0L) {
          pause()
          break
        }

        val currentMainVideo = _activeMainVideoClip.value
        val player = mainPlayer
        val nextMs = if (currentMainVideo != null && player != null) {
          when {
            player.playbackState == Player.STATE_BUFFERING -> {
              // Wait smoothly while decoder prepares a new clip boundary
              _playheadMs.value
            }
            player.isPlaying && player.playbackState == Player.STATE_READY -> {
              val playerPos = player.currentPosition.coerceAtLeast(currentMainVideo.trimStartMs)
              val mappedTimelineMs = currentMainVideo.timelineStartMs +
                ((playerPos - currentMainVideo.trimStartMs) / currentMainVideo.speed).roundToLong()
              // Trust player audio/video clock when close; avoid backward jumps or stale position jumps
              if (now - lastClipSwitchRealtimeMs > 250L && abs(mappedTimelineMs - _playheadMs.value) < 400L) {
                maxOf(_playheadMs.value, mappedTimelineMs)
              } else {
                _playheadMs.value + delta
              }
            }
            else -> _playheadMs.value + delta
          }
        } else {
          _playheadMs.value + delta
        }

        if (nextMs >= total) {
          _playheadMs.value = total
          pause()
          syncAllTracksToPlayhead(total, forceSeek = true)
          break
        } else {
          _playheadMs.value = nextMs
          syncAllTracksToPlayhead(nextMs, forceSeek = false)
        }
        delay(16L)
      }
    }
  }

  private fun syncAllTracksToPlayhead(timelineMs: Long, forceSeek: Boolean) {
    syncMainVideoTrack(timelineMs, forceSeek)
    syncOverlayVideoTracks(timelineMs, forceSeek)
    syncAudioTracks(timelineMs, forceSeek)
  }

  private fun syncMainVideoTrack(timelineMs: Long, forceSeek: Boolean) {
    val mainTrack = currentProject.tracks.firstOrNull { it.type == TrackType.MAIN_VIDEO }
    val activeClip = mainTrack?.clips?.firstOrNull {
      timelineMs >= it.timelineStartMs && timelineMs < it.timelineEndMs
    } ?: mainTrack?.clips?.lastOrNull {
      timelineMs == it.timelineEndMs && timelineMs == currentProject.totalDurationMs
    }

    if (activeClip == null || mainTrack?.isVisible == false) {
      _activeMainVideoClip.value = null
      _activeMainImageClip.value = null
      mainPlayer?.pause()
      return
    }

    if (activeClip.kind == ClipKind.IMAGE) {
      _activeMainVideoClip.value = null
      _activeMainImageClip.value = activeClip
      mainPlayer?.pause()
      return
    }

    _activeMainImageClip.value = null
    _activeMainVideoClip.value = activeClip

    val player = ensureMainPlayer()
    val uriStr = activeClip.mediaUri ?: return
    val targetSourceMs = (activeClip.trimStartMs + ((timelineMs - activeClip.timelineStartMs) * activeClip.speed).roundToLong())
      .coerceIn(activeClip.trimStartMs, activeClip.trimEndMs)

    val effectKey = buildEffectsKey(activeClip)
    val uriChanged = activeMainUri != uriStr
    val clipChanged = activeMainClipId != activeClip.id
    val effectsChanged = lastMainEffectsKey != effectKey

    if (uriChanged) {
      effectsDebounceJob?.cancel()
      activeMainClipId = activeClip.id
      activeMainUri = uriStr
      lastMainEffectsKey = effectKey
      lastClipSwitchRealtimeMs = android.os.SystemClock.elapsedRealtime()
      player.setMediaItem(MediaItem.fromUri(Uri.parse(uriStr)))
      player.setVideoEffects(buildMainPreviewEffects(activeClip))
      player.prepare()
      player.seekTo(targetSourceMs)
    } else if (clipChanged) {
      activeMainClipId = activeClip.id
      lastClipSwitchRealtimeMs = android.os.SystemClock.elapsedRealtime()
      if (effectsChanged) {
        lastMainEffectsKey = effectKey
        player.setVideoEffects(buildMainPreviewEffects(activeClip))
      }
      // Seamless continuation at split points if player is already within 180ms of targetSourceMs!
      if (forceSeek || effectsChanged || abs(player.currentPosition - targetSourceMs) > 180L) {
        player.seekTo(targetSourceMs)
      }
    } else if (effectsChanged) {
      lastMainEffectsKey = effectKey
      scheduleLiveEffectsUpdate(player, activeClip, targetSourceMs)
    } else if (forceSeek) {
      if (abs(player.currentPosition - targetSourceMs) > 25L || player.playbackState == Player.STATE_ENDED) {
        player.seekTo(targetSourceMs)
      }
    }

    val fadeFactor = computeAudioFadeFactor(activeClip, timelineMs)
    val effectiveVol = if (mainTrack?.isMuted == true || activeClip.isMuted) {
      0f
    } else {
      (activeClip.volume * fadeFactor).coerceIn(0f, 1f)
    }
    if (abs(player.volume - effectiveVol) > 0.01f) {
      player.volume = effectiveVol
    }
    val targetSpeed = activeClip.speed.coerceIn(0.25f, 4.0f)
    if (abs(player.playbackParameters.speed - targetSpeed) > 0.01f) {
      player.playbackParameters = PlaybackParameters(targetSpeed)
    }

    if (_isPlaying.value && timelineMs < activeClip.timelineEndMs) {
      if (!player.isPlaying) player.play()
    } else {
      if (player.isPlaying) player.pause()
    }
  }

  private fun scheduleLiveEffectsUpdate(
    player: ExoPlayer,
    clip: TimelineClip,
    targetSourceMs: Long,
  ) {
    effectsDebounceJob?.cancel()
    effectsDebounceJob = scope.launch {
      // Short debounce avoids tearing down Media3 VideoFrameProcessor 60x/sec during slider drags
      delay(if (_isPlaying.value) 40L else 70L)
      if (activeMainClipId != clip.id) return@launch
      player.setVideoEffects(buildMainPreviewEffects(clip))
      if (!_isPlaying.value) {
        player.seekTo(targetSourceMs)
      }
    }
  }

  private fun syncOverlayVideoTracks(timelineMs: Long, forceSeek: Boolean) {
    val overlayTracks = currentProject.tracks.filter { it.type == TrackType.OVERLAY_VIDEO && it.isVisible }
    val activeClipWithTrack = overlayTracks.asSequence()
      .flatMap { track -> track.clips.asSequence().map { track to it } }
      .firstOrNull { (_, clip) -> timelineMs >= clip.timelineStartMs && timelineMs < clip.timelineEndMs }

    if (activeClipWithTrack == null) {
      _activeOverlayVideoClip.value = null
      _activeOverlayImageClip.value = null
      overlayPlayer?.pause()
      return
    }

    val (track, clip) = activeClipWithTrack
    if (clip.kind == ClipKind.IMAGE) {
      _activeOverlayVideoClip.value = null
      _activeOverlayImageClip.value = clip
      overlayPlayer?.pause()
      return
    }

    _activeOverlayImageClip.value = null
    _activeOverlayVideoClip.value = clip
    val player = ensureOverlayPlayer()
    val uriStr = clip.mediaUri ?: return
    val targetSourceMs = (clip.trimStartMs + ((timelineMs - clip.timelineStartMs) * clip.speed).roundToLong())
      .coerceIn(clip.trimStartMs, clip.trimEndMs)

    val effectKey = buildEffectsKey(clip)
    val uriChanged = activeOverlayUri != uriStr
    val clipChanged = activeOverlayClipId != clip.id
    val effectsChanged = lastOverlayEffectsKey != effectKey

    if (uriChanged) {
      activeOverlayClipId = clip.id
      activeOverlayUri = uriStr
      lastOverlayEffectsKey = effectKey
      player.setMediaItem(MediaItem.fromUri(Uri.parse(uriStr)))
      player.setVideoEffects(buildOverlayPreviewEffects(clip))
      player.prepare()
      player.seekTo(targetSourceMs)
    } else if (clipChanged || effectsChanged) {
      activeOverlayClipId = clip.id
      if (effectsChanged) {
        lastOverlayEffectsKey = effectKey
        player.setVideoEffects(buildOverlayPreviewEffects(clip))
      }
      if (forceSeek || effectsChanged || abs(player.currentPosition - targetSourceMs) > 220L) {
        player.seekTo(targetSourceMs)
      }
    } else if (forceSeek) {
      if (abs(player.currentPosition - targetSourceMs) > 35L) {
        player.seekTo(targetSourceMs)
      }
    }

    val fadeFactor = computeAudioFadeFactor(clip, timelineMs)
    player.volume = if (track.isMuted || clip.isMuted) 0f else (clip.volume * fadeFactor).coerceIn(0f, 1f)
    val targetSpeed = clip.speed.coerceIn(0.25f, 4.0f)
    if (abs(player.playbackParameters.speed - targetSpeed) > 0.01f) {
      player.playbackParameters = PlaybackParameters(targetSpeed)
    }

    if (_isPlaying.value) {
      if (!player.isPlaying) player.play()
    } else {
      if (player.isPlaying) player.pause()
    }
  }

  private fun syncAudioTracks(timelineMs: Long, forceSeek: Boolean) {
    val audioTracks = currentProject.tracks.filter { it.type == TrackType.AUDIO }
    audioTracks.forEach { track ->
      val activeClip = track.clips.firstOrNull {
        timelineMs >= it.timelineStartMs && timelineMs < it.timelineEndMs
      }
      val player = audioPlayers.getOrPut(track.id) { createAudioOnlyPlayer() }

      if (activeClip == null || activeClip.mediaUri.isNullOrBlank()) {
        if (player.isPlaying) player.pause()
        activeAudioClipIds.remove(track.id)
        return@forEach
      }

      val targetSourceMs = (activeClip.trimStartMs + ((timelineMs - activeClip.timelineStartMs) * activeClip.speed).roundToLong())
        .coerceIn(activeClip.trimStartMs, activeClip.trimEndMs)

      if (activeAudioClipIds[track.id] != activeClip.id) {
        activeAudioClipIds[track.id] = activeClip.id
        player.setMediaItem(MediaItem.fromUri(Uri.parse(activeClip.mediaUri)))
        player.prepare()
        player.seekTo(targetSourceMs)
      } else if (forceSeek && abs(player.currentPosition - targetSourceMs) > 50L) {
        player.seekTo(targetSourceMs)
      } else if (_isPlaying.value && player.playbackState == Player.STATE_READY &&
        abs(player.currentPosition - targetSourceMs) > 750L
      ) {
        // Resync audio only on major drift (>750ms) so audio never stutters during normal playback
        player.seekTo(targetSourceMs)
      }

      val fadeFactor = computeAudioFadeFactor(activeClip, timelineMs)
      val vol = if (track.isMuted || activeClip.isMuted) 0f else (activeClip.volume * fadeFactor).coerceIn(0f, 1f)
      if (abs(player.volume - vol) > 0.01f) {
        player.volume = vol
      }
      val targetSpeed = activeClip.speed.coerceIn(0.25f, 4.0f)
      if (abs(player.playbackParameters.speed - targetSpeed) > 0.01f) {
        player.playbackParameters = PlaybackParameters(targetSpeed)
      }

      if (_isPlaying.value) {
        if (!player.isPlaying) player.play()
      } else {
        if (player.isPlaying) player.pause()
      }
    }
  }

  private fun computeAudioFadeFactor(clip: TimelineClip, timelineMs: Long): Float {
    val elapsed = (timelineMs - clip.timelineStartMs).coerceAtLeast(0L)
    val remaining = (clip.timelineEndMs - timelineMs).coerceAtLeast(0L)
    var factor = 1f
    if (clip.fadeInMs > 0L && elapsed < clip.fadeInMs) {
      factor = minOf(factor, elapsed.toFloat() / clip.fadeInMs.toFloat())
    }
    if (clip.fadeOutMs > 0L && remaining < clip.fadeOutMs) {
      factor = minOf(factor, remaining.toFloat() / clip.fadeOutMs.toFloat())
    }
    return factor.coerceIn(0f, 1f)
  }

  private fun buildEffectsKey(clip: TimelineClip): String =
    "${clip.id}:${clip.rotationDegrees}:${clip.flipHorizontal}:${clip.flipVertical}:" +
      "${clip.cropLeft}:${clip.cropTop}:${clip.cropRight}:${clip.cropBottom}:" +
      "${clip.filterPreset}:${clip.filterIntensity}:${clip.brightness}:${clip.contrast}:${clip.saturation}:" +
      "${clip.exposure}:${clip.temperature}:${clip.highlights}:${clip.shadows}:" +
      "${clip.blurAmount}:${clip.glitchAmount}:${clip.vignetteAmount}:${clip.sharpenAmount}:" +
      "${clip.fxStyle}:${clip.fxIntensity}:${clip.animIn}:${clip.animInDurationMs}:" +
      "${clip.animOut}:${clip.animOutDurationMs}:${clip.animCombo}:" +
      "${clip.chromaKeyEnabled}:${clip.chromaKeyColorHex}:${clip.chromaKeySensitivity}:${clip.chromaKeySmoothness}:${clip.opacity}"

  private fun buildMainPreviewEffects(clip: TimelineClip): List<Effect> =
    VideoEffectFactory.buildClipEffects(
      clip = clip,
      timestampsAreZeroBased = false,
      includeCropAndTransform = true,
      includeAnimations = true,
    )

  private fun buildOverlayPreviewEffects(clip: TimelineClip): List<Effect> =
    VideoEffectFactory.buildClipEffects(
      clip = clip,
      timestampsAreZeroBased = false,
      includeCropAndTransform = true,
      includeAnimations = false,
    )

  private fun ensureMainPlayer(): ExoPlayer {
    return mainPlayer ?: ExoPlayer.Builder(context)
      .setSeekParameters(SeekParameters.EXACT)
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(C.USAGE_MEDIA)
          .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
          .build(),
        true,
      )
      .build()
      .apply {
        repeatMode = Player.REPEAT_MODE_OFF
        addListener(object : Player.Listener {
          override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
              val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
              if (ratio > 0.05f && ratio < 20f) {
                _mainVideoAspectRatio.value = ratio
              }
            }
          }

          override fun onPlayerError(error: PlaybackException) {
            _playbackError.value = error.localizedMessage ?: "Video playback error"
            pause()
          }
        })
        mainTextureView?.let { setVideoTextureView(it) }
      }
      .also { mainPlayer = it }
  }

  private fun ensureOverlayPlayer(): ExoPlayer {
    return overlayPlayer ?: ExoPlayer.Builder(context)
      .setSeekParameters(SeekParameters.CLOSEST_SYNC)
      .build()
      .apply {
        repeatMode = Player.REPEAT_MODE_OFF
        addListener(object : Player.Listener {
          override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
              val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
              if (ratio > 0.05f && ratio < 20f) {
                _overlayVideoAspectRatio.value = ratio
              }
            }
          }
        })
        overlayTextureView?.let { setVideoTextureView(it) }
      }
      .also { overlayPlayer = it }
  }

  private fun createAudioOnlyPlayer(): ExoPlayer {
    return ExoPlayer.Builder(context)
      .setSeekParameters(SeekParameters.CLOSEST_SYNC)
      .build()
      .apply {
        repeatMode = Player.REPEAT_MODE_OFF
      }
  }

  fun release() {
    effectsDebounceJob?.cancel()
    pause()
    mainPlayer?.release()
    mainPlayer = null
    overlayPlayer?.release()
    overlayPlayer = null
    audioPlayers.values.forEach { it.release() }
    audioPlayers.clear()
  }
}
