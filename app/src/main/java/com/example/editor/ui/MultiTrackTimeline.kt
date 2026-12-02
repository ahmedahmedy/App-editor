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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.VideoCall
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
import com.example.ui.theme.AudioViolet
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
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.SubtitleEmerald
import com.example.ui.theme.TimecodeTextStyle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val VnTimelineBg = Color(0xFF1A1B1F)
private val VnLanePlaceholderBg = Color(0xFF26282E)
private val VnGoldAccent = Color(0xFFF5C518)
private val VnWaveformGold = Color(0xFFC8A028)

@Composable
fun MultiTrackTimeline(
  project: TimelineProject,
  playheadMs: Long,
  isPlaying: Boolean,
  pxPerSec: Float,
  selection: EditorSelection?,
  multiSelection: Set<EditorSelection> = emptySet(),
  multiSelectMode: Boolean = false,
  onToggleMultiSelectMode: () -> Unit = {},
  assetExtractor: MediaAssetExtractor,
  onSeek: (Long) -> Unit,
  onBeginScrub: () -> Unit = {},
  onEndScrub: () -> Unit = {},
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
  val rulerHeight = 22.dp
  val trackSpacing = 6.dp
  val topTracksPadding = 8.dp

  var isProgrammaticScroll by remember { mutableStateOf(false) }
  var wasScrolling by remember { mutableStateOf(false) }

  // Partition tracks into VN vertical order: Audio -> Text -> Overlay/Sticker/Effect -> Main Video (+ attached audio waveform)
  val audioTracks = remember(project.tracks) { project.tracks.filter { it.type == TrackType.AUDIO } }
  val textTracks = remember(project.tracks) { project.tracks.filter { it.type == TrackType.TEXT } }
  val overlayAndFxTracks = remember(project.tracks) {
    project.tracks.filter {
      it.type == TrackType.OVERLAY_VIDEO || it.type == TrackType.STICKER || it.type == TrackType.EFFECT
    }
  }
  val mainTrack = remember(project.tracks) { project.tracks.firstOrNull { it.type == TrackType.MAIN_VIDEO } }

  val hasAudioClips = audioTracks.any { it.clips.isNotEmpty() }
  val hasTextClips = textTracks.any { it.clips.isNotEmpty() }
  val hasOverlayOrStickerClips = overlayAndFxTracks.any { it.clips.isNotEmpty() }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .background(VnTimelineBg)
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
      },
  ) {
    val totalWidth = maxWidth
    // Center the white playhead needle just like VN (50% across screen)
    val playheadX = (totalWidth * 0.50f).coerceAtLeast(148.dp)
    val timelineLeadPadding = playheadX
    val timelineTailPadding = (totalWidth - playheadX) + 84.dp
    val pxPerMsDp = pxPerSec / 1000f
    val pxPerMsPx = with(density) { pxPerMsDp.dp.toPx() }
    val stepMs = project.frameDurationMs

    val totalTimelineMs = (project.totalDurationMs + 12_000L).coerceAtLeast(20_000L)
    val fullTimelineWidth = (totalTimelineMs * pxPerMsDp).dp + timelineLeadPadding + timelineTailPadding

    // Smooth scrubbing lifecycle + timeline scroll -> playhead sync
    LaunchedEffect(scrollState, pxPerMsPx) {
      snapshotFlow { scrollState.value to scrollState.isScrollInProgress }
        .distinctUntilChanged()
        .collect { (scrollPx, inProgress) ->
          if (inProgress && !isProgrammaticScroll) {
            if (!wasScrolling) {
              wasScrolling = true
              onBeginScrub()
            }
            if (pxPerMsPx > 0f) {
              val targetMs = (scrollPx / pxPerMsPx).roundToLong()
                .coerceIn(0L, project.totalDurationMs.coerceAtLeast(0L))
              onSeek(targetMs)
            }
          } else if (!inProgress && wasScrolling) {
            wasScrolling = false
            onEndScrub()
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
      // 1. Unified Scrollable Track Stack + Bottom Ruler (matching VN exact layout)
      Column(
        modifier = Modifier
          .fillMaxSize()
          .horizontalScroll(scrollState),
      ) {
        Column(
          modifier = Modifier
            .width(fullTimelineWidth)
            .weight(1f)
            .verticalScroll(verticalScrollState)
            .padding(top = topTracksPadding, bottom = 4.dp),
          verticalArrangement = Arrangement.spacedBy(trackSpacing),
        ) {
          // Slot 1: Music / Audio
          if (hasAudioClips) {
            audioTracks.filter { it.clips.isNotEmpty() }.forEach { track ->
              TrackLane(
                track = track,
                pxPerMsDp = pxPerMsDp,
                pxPerMsPx = pxPerMsPx,
                stepMs = stepMs,
                leadPadding = timelineLeadPadding,
                laneHeight = 32.dp,
                selection = selection,
                multiSelection = multiSelection,
                assetExtractor = assetExtractor,
                onSelectClip = { clipId -> onSelectClip(track.id, clipId) },
                onBeginGesture = onBeginGesture,
                onEndGesture = onEndGesture,
                onTrimLeft = { clipId, delta -> onTrimLeft(track.id, clipId, delta) },
                onTrimRight = { clipId, delta -> onTrimRight(track.id, clipId, delta) },
                onSlideClip = { clipId, delta -> onSlideClip(track.id, clipId, delta) },
                onAddMainClip = onAddMainClip,
              )
            }
          } else {
            VnEmptyPromptLane(
              text = "Tap to add music",
              leadPadding = timelineLeadPadding,
              height = 30.dp,
              onClick = onAddAudioTrack,
              testTag = "vn_tap_add_music",
            )
          }

          // Slot 2: Subtitle / Text
          if (hasTextClips) {
            textTracks.filter { it.clips.isNotEmpty() }.forEach { track ->
              TrackLane(
                track = track,
                pxPerMsDp = pxPerMsDp,
                pxPerMsPx = pxPerMsPx,
                stepMs = stepMs,
                leadPadding = timelineLeadPadding,
                laneHeight = 30.dp,
                selection = selection,
                multiSelection = multiSelection,
                assetExtractor = assetExtractor,
                onSelectClip = { clipId -> onSelectClip(track.id, clipId) },
                onBeginGesture = onBeginGesture,
                onEndGesture = onEndGesture,
                onTrimLeft = { clipId, delta -> onTrimLeft(track.id, clipId, delta) },
                onTrimRight = { clipId, delta -> onTrimRight(track.id, clipId, delta) },
                onSlideClip = { clipId, delta -> onSlideClip(track.id, clipId, delta) },
                onAddMainClip = onAddMainClip,
              )
            }
          } else {
            VnEmptyPromptLane(
              text = "Tap to add subtitle",
              leadPadding = timelineLeadPadding,
              height = 30.dp,
              onClick = onAddText,
              testTag = "vn_tap_add_subtitle",
            )
          }

          // Slot 3: Sticker / PiP / FX
          if (hasOverlayOrStickerClips) {
            overlayAndFxTracks.filter { it.clips.isNotEmpty() }.forEach { track ->
              TrackLane(
                track = track,
                pxPerMsDp = pxPerMsDp,
                pxPerMsPx = pxPerMsPx,
                stepMs = stepMs,
                leadPadding = timelineLeadPadding,
                laneHeight = if (track.type == TrackType.OVERLAY_VIDEO) 38.dp else 30.dp,
                selection = selection,
                multiSelection = multiSelection,
                assetExtractor = assetExtractor,
                onSelectClip = { clipId -> onSelectClip(track.id, clipId) },
                onBeginGesture = onBeginGesture,
                onEndGesture = onEndGesture,
                onTrimLeft = { clipId, delta -> onTrimLeft(track.id, clipId, delta) },
                onTrimRight = { clipId, delta -> onTrimRight(track.id, clipId, delta) },
                onSlideClip = { clipId, delta -> onSlideClip(track.id, clipId, delta) },
                onAddMainClip = onAddMainClip,
              )
            }
          } else {
            VnEmptyPromptLane(
              text = "Tap to add sticker / PiP",
              leadPadding = timelineLeadPadding,
              height = 30.dp,
              onClick = onAddOverlayTrack,
              testTag = "vn_tap_add_pip",
            )
          }

          // Slot 4: Main Video Track + Seamless Attached Waveform Strip directly beneath
          if (mainTrack != null) {
            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              TrackLane(
                track = mainTrack,
                pxPerMsDp = pxPerMsDp,
                pxPerMsPx = pxPerMsPx,
                stepMs = stepMs,
                leadPadding = timelineLeadPadding,
                laneHeight = 54.dp,
                selection = selection,
                multiSelection = multiSelection,
                assetExtractor = assetExtractor,
                onSelectClip = { clipId -> onSelectClip(mainTrack.id, clipId) },
                onBeginGesture = onBeginGesture,
                onEndGesture = onEndGesture,
                onTrimLeft = { clipId, delta -> onTrimLeft(mainTrack.id, clipId, delta) },
                onTrimRight = { clipId, delta -> onTrimRight(mainTrack.id, clipId, delta) },
                onSlideClip = { clipId, delta -> onSlideClip(mainTrack.id, clipId, delta) },
                onAddMainClip = onAddMainClip,
              )

              // Attached Audio Waveform Bar directly beneath Main Video (VN signature look!)
              if (mainTrack.clips.any { it.kind == ClipKind.VIDEO }) {
                MainVideoWaveformStrip(
                  mainTrack = mainTrack,
                  pxPerMsDp = pxPerMsDp,
                  leadPadding = timelineLeadPadding,
                  assetExtractor = assetExtractor,
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                )
              }
            }
          }
        }

        // Bottom Time Ruler right beneath main track & waveform (0s, 8s, 16s...)
        TimeRulerCanvas(
          totalDurationMs = totalTimelineMs,
          pxPerSec = pxPerSec,
          fps = project.fps,
          leadPadding = timelineLeadPadding,
          modifier = Modifier
            .width(fullTimelineWidth)
            .height(rulerHeight)
            .background(VnTimelineBg),
        )
      }

      // 2. Left Rail Icons right to the left of the playhead (VN iconic layout!)
      val railWidth = (playheadX - 8.dp).coerceAtLeast(120.dp)
      val railVisibleScrim = scrollState.value > 6
      Column(
        modifier = Modifier
          .width(railWidth)
          .fillMaxHeight(),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .then(
              if (railVisibleScrim) {
                Modifier.background(VnTimelineBg.copy(alpha = 0.92f))
              } else Modifier
            )
            .verticalScroll(verticalScrollState)
            .padding(top = topTracksPadding, bottom = 4.dp, end = 8.dp),
          verticalArrangement = Arrangement.spacedBy(trackSpacing),
        ) {
          // Row 1 Rail: Music+
          if (hasAudioClips) {
            audioTracks.filter { it.clips.isNotEmpty() }.forEachIndexed { idx, track ->
              VnRailIconRow(
                icon = Icons.Default.MusicNote,
                description = "Add music or mute ${track.name}",
                height = 32.dp,
                showAddBadge = idx == 0,
                isMuted = track.isMuted,
                onIconClick = onAddAudioTrack,
                onMuteClick = { onToggleTrackMute(track.id) },
              )
            }
          } else {
            VnRailIconRow(
              icon = Icons.Default.MusicNote,
              description = "Add music",
              height = 30.dp,
              showAddBadge = true,
              onIconClick = onAddAudioTrack,
            )
          }

          // Row 2 Rail: T+
          if (hasTextClips) {
            textTracks.filter { it.clips.isNotEmpty() }.forEachIndexed { idx, _ ->
              VnRailIconRow(
                icon = Icons.Default.Title,
                description = "Add subtitle",
                height = 30.dp,
                showAddBadge = idx == 0,
                onIconClick = onAddText,
              )
            }
          } else {
            VnRailIconRow(
              icon = Icons.Default.Title,
              description = "Add subtitle",
              height = 30.dp,
              showAddBadge = true,
              onIconClick = onAddText,
            )
          }

          // Row 3 Rail: Sticker / PiP+
          if (hasOverlayOrStickerClips) {
            overlayAndFxTracks.filter { it.clips.isNotEmpty() }.forEachIndexed { idx, track ->
              val icon = when (track.type) {
                TrackType.STICKER -> Icons.Default.Mood
                TrackType.EFFECT -> Icons.Default.AutoAwesome
                else -> Icons.Default.Layers
              }
              VnRailIconRow(
                icon = icon,
                description = "Add overlay or sticker",
                height = if (track.type == TrackType.OVERLAY_VIDEO) 38.dp else 30.dp,
                showAddBadge = idx == 0,
                onIconClick = when (track.type) {
                  TrackType.STICKER -> onAddSticker
                  TrackType.EFFECT -> onAddEffect
                  else -> onAddOverlayTrack
                },
              )
            }
          } else {
            VnRailIconRow(
              icon = Icons.Default.AddPhotoAlternate,
              description = "Add sticker or PiP overlay",
              height = 30.dp,
              showAddBadge = true,
              onIconClick = onAddOverlayTrack,
            )
          }

          // Row 4 Rail: Cover card + Main Video+ + Speaker Mute (right beside playhead like VN!)
          if (mainTrack != null) {
            val hasWaveform = mainTrack.clips.any { it.kind == ClipKind.VIDEO }
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .height(if (hasWaveform) 76.dp else 54.dp)
                .padding(start = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              // Cover Box on far left
              Column(
                modifier = Modifier
                  .size(width = 50.dp, height = 50.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(Color(0xFF23252C))
                  .border(1.dp, Color(0xFF343742), RoundedCornerShape(8.dp))
                  .clickable(onClick = onSetCoverAtPlayhead)
                  .testTag("set_cover_btn"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.Edit,
                  contentDescription = "Set project cover frame",
                  tint = InkSecondary,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "Cover",
                  fontSize = 10.sp,
                  color = InkSecondary,
                  maxLines = 1,
                )
              }

              // Film+ and Speaker Mute column right beside playhead
              Column(
                modifier = Modifier.fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Box(
                  modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onAddMainClip),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Default.VideoCall,
                    contentDescription = "Add video clip",
                    tint = InkSecondary,
                    modifier = Modifier.size(20.dp),
                  )
                }
                Box(
                  modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onToggleTrackMute(mainTrack.id) }
                    .testTag("main_track_mute_btn"),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = if (mainTrack.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (mainTrack.isMuted) "Unmute main video" else "Mute main video",
                    tint = if (mainTrack.isMuted) CoralAccent else InkSecondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }

        // Bottom-Left compact Zoom & Multi-Select controls aligned cleanly with ruler row
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .height(rulerHeight)
            .background(VnTimelineBg.copy(alpha = 0.94f))
            .padding(horizontal = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          TimelineZoomPill(
            pxPerSec = pxPerSec,
            onZoomBy = onZoomBy,
          )
          Row(
            modifier = Modifier
              .height(18.dp)
              .clip(RoundedCornerShape(9.dp))
              .background(if (multiSelectMode) VnGoldAccent.copy(alpha = 0.22f) else StudioSurfaceElevated)
              .border(
                1.dp,
                if (multiSelectMode) VnGoldAccent else StudioBorder,
                RoundedCornerShape(9.dp),
              )
              .clickable(onClick = onToggleMultiSelectMode)
              .padding(horizontal = 5.dp)
              .testTag("timeline_multi_select_btn"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Icon(
              imageVector = if (multiSelectMode) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
              contentDescription = "Multi-select clips",
              tint = if (multiSelectMode) VnGoldAccent else InkMuted,
              modifier = Modifier.size(10.dp),
            )
            Text(
              text = if (multiSelection.size > 1) "${multiSelection.size}" else "Multi",
              fontSize = 9.sp,
              fontWeight = FontWeight.Medium,
              color = if (multiSelectMode) VnGoldAccent else InkSecondary,
            )
          }
        }
      }

      // 3. Fixed Center White Playhead Needle across all tracks and ruler
      Box(
        modifier = Modifier
          .offset(x = playheadX - 1.dp)
          .width(2.dp)
          .fillMaxHeight()
          .background(PlayheadWhite),
      )
    }
  }
}

@Composable
private fun VnEmptyPromptLane(
  text: String,
  leadPadding: Dp,
  height: Dp,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(height)
      .padding(start = leadPadding, end = 24.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .width(240.dp)
        .fillMaxHeight()
        .clip(RoundedCornerShape(6.dp))
        .background(VnLanePlaceholderBg)
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp)
        .testTag(testTag),
      contentAlignment = Alignment.CenterStart,
    ) {
      Text(
        text = text,
        fontSize = 11.sp,
        color = InkMuted,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun VnRailIconRow(
  icon: ImageVector,
  description: String,
  height: Dp,
  showAddBadge: Boolean = false,
  isMuted: Boolean = false,
  onIconClick: () -> Unit,
  onMuteClick: (() -> Unit)? = null,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(height),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
  ) {
    if (onMuteClick != null) {
      Icon(
        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
        contentDescription = "Toggle track mute",
        tint = if (isMuted) CoralAccent else InkMuted,
        modifier = Modifier
          .size(16.dp)
          .clickable(onClick = onMuteClick),
      )
    }
    Box(
      modifier = Modifier
        .size(28.dp)
        .clip(RoundedCornerShape(6.dp))
        .clickable(onClick = onIconClick),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = description,
        tint = InkSecondary,
        modifier = Modifier.size(19.dp),
      )
      if (showAddBadge) {
        Text(
          text = "+",
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          color = InkPrimary,
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(bottom = 1.dp, end = 1.dp),
        )
      }
    }
  }
}

@Composable
private fun MainVideoWaveformStrip(
  mainTrack: TimelineTrack,
  pxPerMsDp: Float,
  leadPadding: Dp,
  assetExtractor: MediaAssetExtractor,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier) {
    mainTrack.clips.forEach { clip ->
      if (clip.kind == ClipKind.VIDEO) {
        val startX = leadPadding + (clip.timelineStartMs * pxPerMsDp).dp
        val clipWidth = (clip.effectiveDurationMs * pxPerMsDp).dp.coerceAtLeast(24.dp)
        val uriStr = clip.mediaUri
        var peaks by remember(uriStr) { mutableStateOf<List<Float>>(emptyList()) }
        LaunchedEffect(uriStr) {
          if (!uriStr.isNullOrBlank() && clip.sourceHasAudio) {
            peaks = assetExtractor.getAudioWaveform(uriStr, bucketCount = 80)
          }
        }
        val muted = mainTrack.isMuted || clip.isMuted || !clip.sourceHasAudio
        Box(
          modifier = Modifier
            .offset(x = startX)
            .width(clipWidth)
            .fillMaxHeight()
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF23221D))
            .drawBehind {
              if (muted) {
                drawLine(
                  color = InkMuted.copy(alpha = 0.35f),
                  start = Offset(0f, size.height / 2f),
                  end = Offset(size.width, size.height / 2f),
                  strokeWidth = 1.dp.toPx(),
                )
              } else {
                val barCount = (size.width / 4.dp.toPx()).toInt().coerceIn(6, 140)
                val barW = 1.8.dp.toPx()
                val stepX = size.width / barCount.coerceAtLeast(1)
                for (i in 0 until barCount) {
                  val amp = if (peaks.isNotEmpty()) {
                    val idx = ((i.toFloat() / barCount) * peaks.size).toInt().coerceIn(0, peaks.lastIndex)
                    peaks[idx]
                  } else {
                    0.25f + 0.35f * ((i % 5) / 4f)
                  }
                  val h = (size.height * 0.72f * amp).coerceAtLeast(2.dp.toPx())
                  val x = i * stepX
                  drawRoundRect(
                    color = VnWaveformGold,
                    topLeft = Offset(x, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                  )
                }
              }
            },
        )
      }
    }
  }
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
      .height(18.dp)
      .clip(RoundedCornerShape(9.dp))
      .background(StudioSurfaceElevated)
      .border(1.dp, StudioBorder, RoundedCornerShape(9.dp))
      .padding(horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Box(
      modifier = Modifier
        .size(16.dp)
        .clip(CircleShape)
        .clickable { onZoomBy(0.75f) }
        .testTag("timeline_zoom_out_btn"),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Default.ZoomOut,
        contentDescription = "Contract timeline zoom",
        tint = InkSecondary,
        modifier = Modifier.size(11.dp),
      )
    }
    Text(
      text = zoomLabel,
      style = TimecodeTextStyle.copy(fontSize = 9.sp),
      color = InkPrimary,
    )
    Box(
      modifier = Modifier
        .size(16.dp)
        .clip(CircleShape)
        .clickable { onZoomBy(1.33f) }
        .testTag("timeline_zoom_in_btn"),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Default.ZoomIn,
        contentDescription = "Expand timeline zoom",
        tint = InkSecondary,
        modifier = Modifier.size(11.dp),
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
    pxPerSec >= 55f -> 4_000L
    else -> 8_000L
  }
  val subDivisions = when {
    pxPerSec >= 240f -> (fps / 2).coerceAtLeast(5)
    else -> 4
  }
  val tickColor = InkMuted.copy(alpha = 0.7f)

  Box(modifier = modifier) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val leadPx = with(density) { leadPadding.toPx() }
      val pxPerMs = with(density) { (pxPerSec / 1000f).dp.toPx() }
      var t = 0L
      while (t <= totalDurationMs) {
        val x = leadPx + t * pxPerMs
        drawLine(
          color = tickColor,
          start = Offset(x, 0f),
          end = Offset(x, 5.dp.toPx()),
          strokeWidth = 1.dp.toPx(),
        )
        val subStep = majorStepMs / subDivisions
        for (s in 1 until subDivisions) {
          val sx = leadPx + (t + s * subStep) * pxPerMs
          drawLine(
            color = tickColor.copy(alpha = 0.4f),
            start = Offset(sx, 0f),
            end = Offset(sx, 2.5.dp.toPx()),
            strokeWidth = 0.8.dp.toPx(),
          )
        }
        t += majorStepMs
      }
    }

    var t = 0L
    while (t <= totalDurationMs) {
      val xDp = leadPadding + ((t / 1000f) * pxPerSec).dp
      val secLabel = if (majorStepMs < 1_000L && t % 1_000L != 0L) {
        ".${(t % 1_000L) / 100}s"
      } else {
        "${t / 1000L}s"
      }
      Text(
        text = secLabel,
        style = TimecodeTextStyle.copy(fontSize = 10.sp),
        color = InkMuted,
        modifier = Modifier.offset(x = xDp + 2.dp, y = 5.dp),
      )
      t += majorStepMs
    }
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
  multiSelection: Set<EditorSelection>,
  assetExtractor: MediaAssetExtractor,
  onSelectClip: (clipId: String) -> Unit,
  onBeginGesture: () -> Unit,
  onEndGesture: () -> Unit,
  onTrimLeft: (clipId: String, deltaMs: Long) -> Unit,
  onTrimRight: (clipId: String, deltaMs: Long) -> Unit,
  onSlideClip: (clipId: String, deltaMs: Long) -> Unit,
  onAddMainClip: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(laneHeight),
  ) {
    track.clips.forEachIndexed { index, clip ->
      val isPrimarySelected = selection?.trackId == track.id && selection.clipId == clip.id
      val isMultiSelected = multiSelection.any { it.trackId == track.id && it.clipId == clip.id }
      val startX = leadPadding + (clip.timelineStartMs * pxPerMsDp).dp
      val clipWidth = (clip.effectiveDurationMs * pxPerMsDp).dp.coerceAtLeast(24.dp)

      TimelineClipCapsule(
        clip = clip,
        trackType = track.type,
        isSelected = isPrimarySelected,
        isMultiSelected = isMultiSelected,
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
        val joinX = startX + clipWidth - 9.dp
        Box(
          modifier = Modifier
            .offset(x = joinX, y = (laneHeight - 18.dp) / 2f)
            .size(18.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Color.White)
            .border(1.dp, VnTimelineBg, RoundedCornerShape(5.dp)),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier = Modifier
              .width(2.dp)
              .height(9.dp)
              .background(VnTimelineBg),
          )
        }
      }
    }

    // End-of-main-track '+' button
    if (track.type == TrackType.MAIN_VIDEO) {
      val mainEndMs = track.clips.maxOfOrNull { it.timelineEndMs } ?: 0L
      val addX = leadPadding + (mainEndMs * pxPerMsDp).dp + 8.dp
      Surface(
        onClick = onAddMainClip,
        color = Color(0xFF2B2E36),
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
            tint = InkPrimary,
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
  isMultiSelected: Boolean = false,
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
      TrackType.OVERLAY_VIDEO -> OverlayAmber.copy(alpha = 0.42f)
      TrackType.AUDIO -> AudioViolet.copy(alpha = 0.85f)
      TrackType.TEXT -> SubtitleEmerald.copy(alpha = 0.88f)
      TrackType.STICKER -> StickerTeal.copy(alpha = 0.88f)
      TrackType.EFFECT -> EffectSky.copy(alpha = 0.85f)
    },
    label = "clipAccent",
  )

  val borderColor = when {
    isSelected -> VnGoldAccent
    isMultiSelected -> CyanAccent
    else -> Color.Transparent
  }
  val borderWidth = if (isSelected || isMultiSelected) 2.dp else 0.dp

  Box(
    modifier = modifier
      .width(width)
      .height(height)
      .clip(RoundedCornerShape(6.dp))
      .background(accentColor)
      .then(
        if (isSelected || isMultiSelected) Modifier.border(borderWidth, borderColor, RoundedCornerShape(6.dp))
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
            .padding(start = if (isSelected) 16.dp else 4.dp, bottom = 3.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xB3090A0F))
            .padding(horizontal = 4.dp, vertical = 1.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = String.format("%.2fs", clip.effectiveDurationMs / 1000f),
            style = TimecodeTextStyle.copy(fontSize = 9.sp),
            color = InkPrimary,
          )
          if (abs(clip.speed - 1f) > 0.05f) {
            Text(
              text = "${String.format("%.1f", clip.speed)}x",
              style = TimecodeTextStyle.copy(fontSize = 9.sp),
              color = VnGoldAccent,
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
            .padding(horizontal = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = clip.textContent.ifBlank { clip.label },
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF0A0B0E),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      ClipKind.STICKER -> {
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(text = clip.stickerKey, fontSize = 14.sp)
          Text(
            text = clip.label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF0A0B0E),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      ClipKind.EFFECT -> {
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = null,
            tint = InkPrimary,
            modifier = Modifier.size(12.dp),
          )
          Text(
            text = clip.label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    // VN-style Left & Right Expand/Contract Trim Handles when selected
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

    if (isMultiSelected) {
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(3.dp)
          .size(13.dp)
          .clip(CircleShape)
          .background(VnGoldAccent),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = "Selected clip",
          tint = Color(0xFF0A0B0E),
          modifier = Modifier.size(9.dp),
        )
      }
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
      .width(13.dp)
      .fillMaxHeight()
      .background(
        color = PlayheadWhite,
        shape = if (isLeft) RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp)
        else RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp),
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
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Box(modifier = Modifier.size(2.5.dp).clip(CircleShape).background(Color(0xFF141518)))
      Box(modifier = Modifier.size(2.5.dp).clip(CircleShape).background(Color(0xFF141518)))
    }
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
      .background(Color(0xFF3E3168))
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
              color = Color.White.copy(alpha = 0.55f),
              topLeft = Offset(x, top),
              size = Size(barWidth, barH),
              cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
            )
          }
        }
      }
      .padding(horizontal = 8.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Text(
      text = clip.label,
      fontSize = 10.sp,
      fontWeight = FontWeight.SemiBold,
      color = InkPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
