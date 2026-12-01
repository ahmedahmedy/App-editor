package com.example.editor.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.editor.media.MediaAssetExtractor
import com.example.editor.model.ClipKind
import com.example.editor.model.EditorSelection
import com.example.editor.model.TimelineClip
import com.example.editor.model.TimelineProject
import com.example.editor.model.TimelineTrack
import com.example.editor.model.TrackType
import com.example.editor.model.formatTimecode
import com.example.ui.theme.AudioViolet
import com.example.ui.theme.AudioVioletDark
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EffectSky
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OverlayAmber
import com.example.ui.theme.PlayheadWhite
import com.example.ui.theme.StickerTeal
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.SubtitleEmerald
import com.example.ui.theme.TimecodeTextStyle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun MultiTrackTimeline(
  project: TimelineProject,
  playheadMs: Long,
  isPlaying: Boolean,
  pxPerSec: Float,
  selection: EditorSelection?,
  assetExtractor: MediaAssetExtractor,
  onSeek: (Long) -> Unit,
  onZoomBy: (Float) -> Unit,
  onSelectClip: (trackId: String, clipId: String) -> Unit,
  onClearSelection: () -> Unit,
  onBeginGesture: () -> Unit,
  onEndGesture: () -> Unit,
  onTrimLeft: (trackId: String, clipId: String, deltaMs: Long) -> Unit,
  onTrimRight: (trackId: String, clipId: String, deltaMs: Long) -> Unit,
  onSlideClip: (trackId: String, clipId: String, deltaMs: Long) -> Unit,
  onToggleTrackMute: (trackId: String) -> Unit,
  onSetCoverAtPlayhead: () -> Unit,
  onAddMainClip: () -> Unit,
  onAddOverlayTrack: () -> Unit,
  onAddAudioTrack: () -> Unit,
  onAddText: () -> Unit,
  onAddSticker: () -> Unit,
  onAddEffect: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val scrollState = rememberScrollState()
  val verticalScrollState = rememberScrollState()
  val rulerHeight = 24.dp
  val trackSpacing = 6.dp
  val topTracksPadding = 4.dp

  var isProgrammaticScroll by remember { mutableStateOf(false) }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .background(StudioSurface)
      .pointerInput(Unit) {
        awaitPointerEventScope {
          var prevSpan = 0f
          while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 2) {
              val p1 = pressed[0].position
              val p2 = pressed[1].position
              val span = hypot(p1.x - p2.x, p1.y - p2.y)
              if (prevSpan > 0f && span > 0f) {
                val factor = (span / prevSpan).coerceIn(0.85f, 1.15f)
                if (abs(factor - 1f) > 0.005f) {
                  onZoomBy(factor)
                }
              }
              prevSpan = span
              pressed.forEach { it.consume() }
            } else {
              prevSpan = 0f
            }
          }
        }
      }
  ) {
    val totalWidth = maxWidth
    // Center the playhead just like CapCut (48% across the screen), with tracks starting directly at playheadX
    val playheadX = (totalWidth * 0.48f).coerceAtLeast(136.dp)
    val timelineLeadPadding = playheadX
    val timelineTailPadding = (totalWidth - playheadX) + 96.dp
    val pxPerMsDp = pxPerSec / 1000f
    val pxPerMsPx = with(density) { pxPerMsDp.dp.toPx() }
    val stepMs = project.frameDurationMs

    val totalTimelineMs = (project.totalDurationMs + 12_000L).coerceAtLeast(20_000L)
    val fullTimelineWidth = (totalTimelineMs * pxPerMsDp).dp + timelineLeadPadding + timelineTailPadding

    // Sync timeline scroll -> playhead during user drag/fling
    LaunchedEffect(scrollState, pxPerMsPx) {
      snapshotFlow { scrollState.value to scrollState.isScrollInProgress }
        .distinctUntilChanged()
        .collect { (scrollPx, inProgress) ->
          if (inProgress && !isProgrammaticScroll && pxPerMsPx > 0f) {
            val targetMs = (scrollPx / pxPerMsPx).roundToLong()
              .coerceIn(0L, project.totalDurationMs.coerceAtLeast(0L))
            onSeek(targetMs)
          }
        }
    }

    // Sync playhead -> timeline scroll when playing or stepping frames
    LaunchedEffect(playheadMs, pxPerMsPx, isPlaying) {
      if (!scrollState.isScrollInProgress && pxPerMsPx > 0f) {
        val targetScrollPx = (playheadMs * pxPerMsPx).roundToInt()
        if (abs(scrollState.value - targetScrollPx) > 1) {
          isProgrammaticScroll = true
          scrollState.scrollTo(targetScrollPx)
          isProgrammaticScroll = false
        }
      }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .clickable(
          interactionSource = null,
          indication = null,
          onClick = onClearSelection,
        ),
    ) {
      // 1. Unified Full-Bleed Synchronized Horizontal Timeline (Ruler + All Tracks move together pixel-for-pixel)
      Column(
        modifier = Modifier
          .fillMaxSize()
          .horizontalScroll(scrollState),
      ) {
        // Time Ruler at top — directly adjacent to tracks with zero gap
        TimeRulerCanvas(
          totalDurationMs = totalTimelineMs,
          pxPerSec = pxPerSec,
          fps = project.fps,
          leadPadding = timelineLeadPadding,
          modifier = Modifier
            .width(fullTimelineWidth)
            .height(rulerHeight)
            .background(StudioObsidian),
        )

        // Tracks Stack
        Column(
          modifier = Modifier
            .width(fullTimelineWidth)
            .weight(1f)
            .verticalScroll(verticalScrollState)
            .padding(top = topTracksPadding, bottom = 10.dp),
          verticalArrangement = Arrangement.spacedBy(trackSpacing),
        ) {
          project.tracks.forEach { track ->
            val laneHeight = trackHeightFor(track.type)
            TrackLane(
              track = track,
              pxPerMsDp = pxPerMsDp,
              pxPerMsPx = pxPerMsPx,
              stepMs = stepMs,
              leadPadding = timelineLeadPadding,
              laneHeight = laneHeight,
              selection = selection,
              assetExtractor = assetExtractor,
              onSelectClip = { clipId -> onSelectClip(track.id, clipId) },
              onBeginGesture = onBeginGesture,
              onEndGesture = onEndGesture,
              onTrimLeft = { clipId, delta -> onTrimLeft(track.id, clipId, delta) },
              onTrimRight = { clipId, delta -> onTrimRight(track.id, clipId, delta) },
              onSlideClip = { clipId, delta -> onSlideClip(track.id, clipId, delta) },
              onAddMainClip = onAddMainClip,
              onAddAudioToTrack = onAddAudioTrack,
              onAddOverlayToTrack = onAddOverlayTrack,
            )
          }
        }
      }

      // 2. Left Sticky Control Rail placed cleanly right beside the playhead (zero awkward gap!)
      val railWidth = (playheadX - 8.dp).coerceAtLeast(108.dp)
      val railVisibleScrim = scrollState.value > 4
      Column(
        modifier = Modifier
          .width(railWidth)
          .fillMaxHeight(),
      ) {
        // Compact Zoom Header aligned with Ruler height
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .height(rulerHeight)
            .background(StudioObsidian.copy(alpha = 0.94f))
            .padding(horizontal = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Start,
        ) {
          TimelineZoomPill(
            pxPerSec = pxPerSec,
            onZoomBy = onZoomBy,
          )
        }

        // Track Controls synced vertically with the track stack
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .then(
              if (railVisibleScrim) {
                Modifier.background(
                  Brush.horizontalGradient(
                    listOf(
                      StudioSurface.copy(alpha = 0.94f),
                      StudioSurface.copy(alpha = 0.85f),
                      StudioSurface.copy(alpha = 0f),
                    )
                  )
                )
              } else Modifier
            )
            .verticalScroll(verticalScrollState)
            .padding(top = topTracksPadding, bottom = 10.dp, end = 6.dp),
          verticalArrangement = Arrangement.spacedBy(trackSpacing),
        ) {
          project.tracks.forEach { track ->
            val laneHeight = trackHeightFor(track.type)
            when (track.type) {
              TrackType.MAIN_VIDEO -> {
                MainTrackRailControls(
                  isMuted = track.isMuted,
                  onToggleMute = { onToggleTrackMute(track.id) },
                  onSetCover = onSetCoverAtPlayhead,
                  modifier = Modifier.height(laneHeight),
                )
              }

              TrackType.OVERLAY_VIDEO -> {
                SecondaryTrackRailControl(
                  icon = Icons.Default.Layers,
                  label = track.name,
                  tint = OverlayAmber,
                  isMuted = track.isMuted,
                  onToggleMute = { onToggleTrackMute(track.id) },
                  onAddClick = onAddOverlayTrack,
                  modifier = Modifier.height(laneHeight),
                )
              }

              TrackType.AUDIO -> {
                SecondaryTrackRailControl(
                  icon = Icons.Default.MusicNote,
                  label = track.name,
                  tint = AudioViolet,
                  isMuted = track.isMuted,
                  onToggleMute = { onToggleTrackMute(track.id) },
                  onAddClick = onAddAudioTrack,
                  modifier = Modifier.height(laneHeight),
                )
              }

              TrackType.TEXT -> {
                SecondaryTrackRailControl(
                  icon = Icons.Default.Title,
                  label = track.name,
                  tint = SubtitleEmerald,
                  isMuted = false,
                  onToggleMute = null,
                  onAddClick = onAddText,
                  modifier = Modifier.height(laneHeight),
                )
              }

              TrackType.STICKER -> {
                SecondaryTrackRailControl(
                  icon = Icons.Default.Mood,
                  label = track.name,
                  tint = StickerTeal,
                  isMuted = false,
                  onToggleMute = null,
                  onAddClick = onAddSticker,
                  modifier = Modifier.height(laneHeight),
                )
              }

              TrackType.EFFECT -> {
                SecondaryTrackRailControl(
                  icon = Icons.Default.AutoAwesome,
                  label = track.name,
                  tint = EffectSky,
                  isMuted = false,
                  onToggleMute = null,
                  onAddClick = onAddEffect,
                  modifier = Modifier.height(laneHeight),
                )
              }
            }
          }

          // Quick multi-track add shortcuts neatly right-aligned near playhead
          QuickTrackShortcutColumn(
            hasOverlay = project.tracks.any { it.type == TrackType.OVERLAY_VIDEO },
            hasAudio = project.tracks.any { it.type == TrackType.AUDIO },
            hasText = project.tracks.any { it.type == TrackType.TEXT },
            hasSticker = project.tracks.any { it.type == TrackType.STICKER },
            hasEffect = project.tracks.any { it.type == TrackType.EFFECT },
            onAddOverlay = onAddOverlayTrack,
            onAddAudio = onAddAudioTrack,
            onAddText = onAddText,
            onAddSticker = onAddSticker,
            onAddEffect = onAddEffect,
          )
        }
      }

      // 3. Fixed Center White Playhead Needle across Ruler & Tracks
      Box(
        modifier = Modifier
          .offset(x = playheadX - 1.dp)
          .width(2.dp)
          .fillMaxHeight()
          .background(PlayheadWhite),
      )

      // Playhead top cap on ruler
      Box(
        modifier = Modifier
          .offset(x = playheadX - 5.dp, y = 0.dp)
          .size(width = 10.dp, height = 7.dp)
          .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
          .background(PlayheadWhite),
      )
    }
  }
}

private fun trackHeightFor(type: TrackType): Dp = when (type) {
  TrackType.MAIN_VIDEO -> 56.dp
  TrackType.OVERLAY_VIDEO -> 42.dp
  TrackType.AUDIO -> 40.dp
  else -> 34.dp
}

@Composable
private fun TimelineZoomPill(
  pxPerSec: Float,
  onZoomBy: (Float) -> Unit,
) {
  val zoomLabel = when {
    pxPerSec >= 240f -> "Frame"
    pxPerSec >= 120f -> "2x"
    pxPerSec <= 48f -> "0.5x"
    else -> "1x"
  }
  Row(
    modifier = Modifier
      .height(20.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(StudioSurfaceElevated)
      .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
      .padding(horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Box(
      modifier = Modifier
        .size(18.dp)
        .clip(CircleShape)
        .clickable { onZoomBy(0.75f) }
        .testTag("timeline_zoom_out_btn"),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Default.ZoomOut,
        contentDescription = "Contract timeline zoom",
        tint = InkSecondary,
        modifier = Modifier.size(13.dp),
      )
    }
    Text(
      text = zoomLabel,
      style = TimecodeTextStyle.copy(fontSize = 10.sp),
      color = CyanAccent,
    )
    Box(
      modifier = Modifier
        .size(18.dp)
        .clip(CircleShape)
        .clickable { onZoomBy(1.33f) }
        .testTag("timeline_zoom_in_btn"),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Default.ZoomIn,
        contentDescription = "Expand timeline zoom",
        tint = InkSecondary,
        modifier = Modifier.size(13.dp),
      )
    }
  }
}

@Composable
private fun TimeRulerCanvas(
  totalDurationMs: Long,
  pxPerSec: Float,
  fps: Int,
  leadPadding: Dp,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val majorStepMs = when {
    pxPerSec >= 240f -> 500L
    pxPerSec >= 110f -> 1_000L
    pxPerSec >= 55f -> 2_000L
    else -> 5_000L
  }
  val subDivisions = when {
    pxPerSec >= 240f -> (fps / 2).coerceAtLeast(5)
    else -> 2
  }
  val tickColor = InkMuted

  Box(modifier = modifier) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val leadPx = with(density) { leadPadding.toPx() }
      val pxPerMs = with(density) { (pxPerSec / 1000f).dp.toPx() }
      var t = 0L
      while (t <= totalDurationMs) {
        val x = leadPx + t * pxPerMs
        drawLine(
          color = tickColor,
          start = Offset(x, size.height - 6.dp.toPx()),
          end = Offset(x, size.height),
          strokeWidth = 1.2.dp.toPx(),
        )
        val subStep = majorStepMs / subDivisions
        for (s in 1 until subDivisions) {
          val sx = leadPx + (t + s * subStep) * pxPerMs
          drawLine(
            color = tickColor.copy(alpha = 0.5f),
            start = Offset(sx, size.height - 3.dp.toPx()),
            end = Offset(sx, size.height),
            strokeWidth = 1.dp.toPx(),
          )
        }
        t += majorStepMs
      }
    }

    var t = 0L
    while (t <= totalDurationMs) {
      val xDp = leadPadding + ((t / 1000f) * pxPerSec).dp
      Text(
        text = if (majorStepMs < 1_000L && t % 1_000L != 0L) {
          ".${(t % 1_000L) / 100}s"
        } else {
          formatTimecode(t)
        },
        style = TimecodeTextStyle.copy(fontSize = 10.sp),
        color = InkSecondary,
        modifier = Modifier.offset(x = xDp + 3.dp, y = 3.dp),
      )
      t += majorStepMs
    }
  }
}

@Composable
private fun MainTrackRailControls(
  isMuted: Boolean,
  onToggleMute: () -> Unit,
  onSetCover: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(
      modifier = Modifier
        .width(46.dp)
        .fillMaxHeight()
        .clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onToggleMute)
        .testTag("main_track_mute_btn"),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
        contentDescription = if (isMuted) "Unmute main video" else "Mute main video",
        tint = if (isMuted) CoralAccent else InkPrimary,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = if (isMuted) "Muted" else "Mute",
        fontSize = 10.sp,
        color = if (isMuted) CoralAccent else InkSecondary,
        maxLines = 1,
      )
    }

    Column(
      modifier = Modifier
        .width(50.dp)
        .fillMaxHeight()
        .clip(RoundedCornerShape(8.dp))
        .background(StudioSurfaceElevated)
        .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
        .clickable(onClick = onSetCover)
        .testTag("set_cover_btn"),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = Icons.Default.Edit,
        contentDescription = "Set project cover frame",
        tint = InkPrimary,
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = "Cover",
        fontSize = 10.sp,
        color = InkPrimary,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun SecondaryTrackRailControl(
  icon: ImageVector,
  label: String,
  tint: Color,
  isMuted: Boolean,
  onToggleMute: (() -> Unit)?,
  onAddClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.End,
  ) {
    Row(
      modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .background(StudioSurfaceElevated.copy(alpha = 0.85f))
        .border(1.dp, StudioBorder.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
        .padding(horizontal = 7.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Row(
        modifier = Modifier.clickable(onClick = onAddClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = tint,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = label,
          fontSize = 10.sp,
          color = InkSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (onToggleMute != null) {
        Icon(
          imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
          contentDescription = "Toggle $label mute",
          tint = if (isMuted) CoralAccent else InkMuted,
          modifier = Modifier
            .size(15.dp)
            .clickable(onClick = onToggleMute),
        )
      }
    }
  }
}

@Composable
private fun QuickTrackShortcutColumn(
  hasOverlay: Boolean,
  hasAudio: Boolean,
  hasText: Boolean,
  hasSticker: Boolean,
  hasEffect: Boolean,
  onAddOverlay: () -> Unit,
  onAddAudio: () -> Unit,
  onAddText: () -> Unit,
  onAddSticker: () -> Unit,
  onAddEffect: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 2.dp),
    horizontalAlignment = Alignment.End,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (!hasOverlay) {
      ShortcutIconChip(Icons.Default.Layers, "Add overlay video", onAddOverlay)
    }
    if (!hasAudio) {
      ShortcutIconChip(Icons.Default.MusicNote, "Add audio track", onAddAudio)
    }
    if (!hasText) {
      ShortcutIconChip(Icons.Default.Title, "Add subtitle", onAddText)
    }
    if (!hasSticker) {
      ShortcutIconChip(Icons.Default.Mood, "Add sticker", onAddSticker)
    }
    if (!hasEffect) {
      ShortcutIconChip(Icons.Default.AutoAwesome, "Add effect", onAddEffect)
    }
  }
}

@Composable
private fun ShortcutIconChip(
  icon: ImageVector,
  description: String,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .size(28.dp)
      .clip(RoundedCornerShape(8.dp))
      .background(StudioSurfaceElevated.copy(alpha = 0.72f))
      .clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = description,
      tint = InkMuted,
      modifier = Modifier.size(15.dp),
    )
  }
}

@Composable
private fun TrackLane(
  track: TimelineTrack,
  pxPerMsDp: Float,
  pxPerMsPx: Float,
  stepMs: Long,
  leadPadding: Dp,
  laneHeight: Dp,
  selection: EditorSelection?,
  assetExtractor: MediaAssetExtractor,
  onSelectClip: (clipId: String) -> Unit,
  onBeginGesture: () -> Unit,
  onEndGesture: () -> Unit,
  onTrimLeft: (clipId: String, deltaMs: Long) -> Unit,
  onTrimRight: (clipId: String, deltaMs: Long) -> Unit,
  onSlideClip: (clipId: String, deltaMs: Long) -> Unit,
  onAddMainClip: () -> Unit,
  onAddAudioToTrack: () -> Unit,
  onAddOverlayToTrack: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(laneHeight),
  ) {
    // Subtle lane guideline starting right at playhead 00:00
    Box(
      modifier = Modifier
        .padding(start = leadPadding)
        .fillMaxWidth()
        .fillMaxHeight()
        .clip(RoundedCornerShape(8.dp))
        .background(StudioObsidian.copy(alpha = 0.42f)),
    )

    if (track.clips.isEmpty() && track.type != TrackType.MAIN_VIDEO) {
      val hint = when (track.type) {
        TrackType.AUDIO -> "Tap + to add audio clip to ${track.name}"
        TrackType.OVERLAY_VIDEO -> "Tap + to add overlay video/photo"
        else -> "Empty ${track.name} track"
      }
      Row(
        modifier = Modifier
          .padding(start = leadPadding + 8.dp)
          .fillMaxHeight()
          .clip(RoundedCornerShape(8.dp))
          .clickable {
            when (track.type) {
              TrackType.AUDIO -> onAddAudioToTrack()
              TrackType.OVERLAY_VIDEO -> onAddOverlayToTrack()
              else -> Unit
            }
          }
          .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Default.Add, contentDescription = null, tint = InkMuted, modifier = Modifier.size(14.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = hint, fontSize = 11.sp, color = InkMuted)
      }
    }

    track.clips.forEachIndexed { index, clip ->
      val isSelected = selection?.trackId == track.id && selection.clipId == clip.id
      val startX = leadPadding + (clip.timelineStartMs * pxPerMsDp).dp
      val clipWidth = (clip.effectiveDurationMs * pxPerMsDp).dp.coerceAtLeast(24.dp)

      TimelineClipCapsule(
        clip = clip,
        trackType = track.type,
        isSelected = isSelected,
        width = clipWidth,
        height = laneHeight,
        pxPerMsPx = pxPerMsPx,
        stepMs = stepMs,
        assetExtractor = assetExtractor,
        onClick = { onSelectClip(clip.id) },
        onBeginGesture = onBeginGesture,
        onEndGesture = onEndGesture,
        onTrimLeft = { deltaMs -> onTrimLeft(clip.id, deltaMs) },
        onTrimRight = { deltaMs -> onTrimRight(clip.id, deltaMs) },
        onSlideClip = { deltaMs -> onSlideClip(clip.id, deltaMs) },
        modifier = Modifier.offset(x = startX),
      )

      // Transition join indicator between consecutive main clips
      if (track.type == TrackType.MAIN_VIDEO && index < track.clips.lastIndex) {
        val joinX = startX + clipWidth - 10.dp
        Box(
          modifier = Modifier
            .offset(x = joinX, y = (laneHeight - 20.dp) / 2f)
            .size(20.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(InkPrimary)
            .border(1.dp, StudioObsidian, RoundedCornerShape(6.dp)),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier = Modifier
              .width(2.dp)
              .height(10.dp)
              .background(StudioObsidian),
          )
        }
      }
    }

    // End-of-main-track '+' button matching reference
    if (track.type == TrackType.MAIN_VIDEO) {
      val mainEndMs = track.clips.maxOfOrNull { it.timelineEndMs } ?: 0L
      val addX = leadPadding + (mainEndMs * pxPerMsDp).dp + 8.dp
      Surface(
        onClick = onAddMainClip,
        color = InkPrimary,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .offset(x = addX, y = (laneHeight - 36.dp) / 2f)
          .size(36.dp)
          .testTag("timeline_add_main_clip_btn"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Default.Add,
            contentDescription = "Add video or photo clip",
            tint = StudioObsidian,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun TimelineClipCapsule(
  clip: TimelineClip,
  trackType: TrackType,
  isSelected: Boolean,
  width: Dp,
  height: Dp,
  pxPerMsPx: Float,
  stepMs: Long,
  assetExtractor: MediaAssetExtractor,
  onClick: () -> Unit,
  onBeginGesture: () -> Unit,
  onEndGesture: () -> Unit,
  onTrimLeft: (Long) -> Unit,
  onTrimRight: (Long) -> Unit,
  onSlideClip: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptic = LocalHapticFeedback.current
  var dragRemainderPx by remember { mutableFloatStateOf(0f) }

  val accentColor by animateColorAsState(
    targetValue = when (trackType) {
      TrackType.MAIN_VIDEO -> StudioSurfaceHighlight
      TrackType.OVERLAY_VIDEO -> OverlayAmber.copy(alpha = 0.35f)
      TrackType.AUDIO -> AudioViolet
      TrackType.TEXT -> SubtitleEmerald
      TrackType.STICKER -> StickerTeal
      TrackType.EFFECT -> EffectSky
    },
    label = "clipAccent",
  )

  val borderColor = if (isSelected) PlayheadWhite else Color.Transparent
  val borderWidth = if (isSelected) 2.dp else 0.dp

  Box(
    modifier = modifier
      .width(width)
      .height(height)
      .clip(RoundedCornerShape(8.dp))
      .background(accentColor)
      .then(
        if (isSelected) Modifier.border(borderWidth, borderColor, RoundedCornerShape(8.dp))
        else Modifier
      )
      .clickable(onClick = onClick)
      .pointerInput(clip.id, pxPerMsPx, stepMs) {
        detectDragGesturesAfterLongPress(
          onDragStart = {
            dragRemainderPx = 0f
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onBeginGesture()
          },
          onDragEnd = { onEndGesture() },
          onDragCancel = { onEndGesture() },
          onDrag = { change, dragAmount ->
            change.consume()
            if (pxPerMsPx > 0f) {
              dragRemainderPx += dragAmount.x
              val rawMs = dragRemainderPx / pxPerMsPx
              val steps = (rawMs / stepMs.coerceAtLeast(1L)).toInt()
              if (steps != 0) {
                val deltaMs = steps * stepMs.coerceAtLeast(1L)
                dragRemainderPx -= deltaMs * pxPerMsPx
                onSlideClip(deltaMs)
              }
            }
          },
        )
      }
      .testTag("clip_capsule_${clip.id}"),
  ) {
    when (clip.kind) {
      ClipKind.VIDEO, ClipKind.IMAGE -> {
        FilmstripRow(
          clip = clip,
          width = width,
          assetExtractor = assetExtractor,
        )
        Row(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(4.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(StudioObsidian.copy(alpha = 0.72f))
            .padding(horizontal = 4.dp, vertical = 1.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = String.format("%.1fs", clip.effectiveDurationMs / 1000f),
            style = TimecodeTextStyle.copy(fontSize = 9.sp),
            color = InkPrimary,
          )
          if (abs(clip.speed - 1f) > 0.05f) {
            Text(
              text = "${String.format("%.1f", clip.speed)}x",
              style = TimecodeTextStyle.copy(fontSize = 9.sp),
              color = CyanAccent,
            )
          }
        }
      }

      ClipKind.AUDIO -> {
        AudioWaveformContent(
          clip = clip,
          assetExtractor = assetExtractor,
        )
      }

      ClipKind.TEXT -> {
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = clip.textContent.ifBlank { clip.label },
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = StudioObsidian,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      ClipKind.STICKER -> {
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(text = clip.stickerKey, fontSize = 16.sp)
          Text(
            text = clip.label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = StudioObsidian,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      ClipKind.EFFECT -> {
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = null,
            tint = InkPrimary,
            modifier = Modifier.size(13.dp),
          )
          Text(
            text = clip.label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    // CapCut-style Left & Right Expand/Contract Trim Handles when selected
    if (isSelected) {
      TrimHandle(
        isLeft = true,
        pxPerMsPx = pxPerMsPx,
        stepMs = stepMs,
        onBeginGesture = onBeginGesture,
        onEndGesture = onEndGesture,
        onDeltaMs = { delta ->
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onTrimLeft(delta)
        },
        modifier = Modifier
          .align(Alignment.CenterStart)
          .testTag("trim_left_handle"),
      )
      TrimHandle(
        isLeft = false,
        pxPerMsPx = pxPerMsPx,
        stepMs = stepMs,
        onBeginGesture = onBeginGesture,
        onEndGesture = onEndGesture,
        onDeltaMs = { delta ->
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onTrimRight(delta)
        },
        modifier = Modifier
          .align(Alignment.CenterEnd)
          .testTag("trim_right_handle"),
      )
    }
  }
}

@Composable
private fun TrimHandle(
  isLeft: Boolean,
  pxPerMsPx: Float,
  stepMs: Long,
  onBeginGesture: () -> Unit,
  onEndGesture: () -> Unit,
  onDeltaMs: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var accumulatedPx by remember { mutableFloatStateOf(0f) }
  Box(
    modifier = modifier
      .width(14.dp)
      .fillMaxHeight()
      .background(
        color = PlayheadWhite,
        shape = if (isLeft) RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp)
        else RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp),
      )
      .pointerInput(pxPerMsPx, stepMs) {
        detectHorizontalDragGestures(
          onDragStart = {
            accumulatedPx = 0f
            onBeginGesture()
          },
          onDragEnd = { onEndGesture() },
          onDragCancel = { onEndGesture() },
          onHorizontalDrag = { change, dragAmount ->
            change.consume()
            if (pxPerMsPx > 0f) {
              accumulatedPx += dragAmount
              val rawMs = accumulatedPx / pxPerMsPx
              val steps = (rawMs / stepMs.coerceAtLeast(1L)).toInt()
              if (steps != 0) {
                val deltaMs = steps * stepMs.coerceAtLeast(1L)
                accumulatedPx -= deltaMs * pxPerMsPx
                onDeltaMs(deltaMs)
              }
            }
          },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .width(2.dp)
        .height(16.dp)
        .clip(CircleShape)
        .background(StudioObsidian),
    )
  }
}

@Composable
private fun FilmstripRow(
  clip: TimelineClip,
  width: Dp,
  assetExtractor: MediaAssetExtractor,
) {
  val uriStr = clip.mediaUri ?: return
  val frameSlotWidth = 44.dp
  val slotCount = (width / frameSlotWidth).toInt().coerceIn(1, 32)
  val spanMs = clip.sourceSpanMs

  Row(modifier = Modifier.fillMaxSize()) {
    for (i in 0 until slotCount) {
      val sampleMs = if (clip.kind == ClipKind.IMAGE) {
        0L
      } else {
        clip.trimStartMs + ((spanMs * i) / slotCount.coerceAtLeast(1))
      }
      var frameBitmap by remember(uriStr, sampleMs) { mutableStateOf<ImageBitmap?>(null) }
      LaunchedEffect(uriStr, sampleMs) {
        frameBitmap = assetExtractor.getVideoFrame(
          uriString = uriStr,
          timeMs = sampleMs,
          isImage = clip.kind == ClipKind.IMAGE,
        )
      }
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxHeight()
          .background(StudioSurfaceHighlight),
      ) {
        frameBitmap?.let { bmp ->
          Image(
            bitmap = bmp,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
  }
}

@Composable
private fun AudioWaveformContent(
  clip: TimelineClip,
  assetExtractor: MediaAssetExtractor,
) {
  val uriStr = clip.mediaUri
  var peaks by remember(uriStr) { mutableStateOf<List<Float>>(emptyList()) }
  LaunchedEffect(uriStr) {
    if (!uriStr.isNullOrBlank()) {
      peaks = assetExtractor.getAudioWaveform(uriStr, bucketCount = 72)
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.horizontalGradient(
          listOf(AudioViolet, AudioVioletDark.copy(alpha = 0.9f))
        )
      )
      .drawBehind {
        if (peaks.isNotEmpty()) {
          val barCount = (size.width / 4.dp.toPx()).toInt().coerceIn(8, 120)
          val barWidth = 2.dp.toPx()
          val gap = (size.width - barCount * barWidth) / barCount.coerceAtLeast(1)
          for (i in 0 until barCount) {
            val peakIdx = ((i.toFloat() / barCount) * peaks.size).toInt().coerceIn(0, peaks.lastIndex)
            val amp = peaks[peakIdx]
            val barH = (size.height * 0.65f * amp).coerceAtLeast(3.dp.toPx())
            val x = i * (barWidth + gap)
            val top = (size.height - barH) / 2f
            drawRoundRect(
              color = Color.White.copy(alpha = 0.52f),
              topLeft = Offset(x, top),
              size = Size(barWidth, barH),
              cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
            )
          }
        }
      }
      .padding(horizontal = 10.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Text(
      text = clip.label,
      fontSize = 11.sp,
      fontWeight = FontWeight.SemiBold,
      color = InkPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
