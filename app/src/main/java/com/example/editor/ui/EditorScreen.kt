package com.example.editor.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.editor.model.ClipKind
import com.example.editor.model.ToolCategory
import com.example.editor.model.formatPreciseTimecode
import com.example.editor.model.formatTimecode
import com.example.editor.viewmodel.EditorViewModel
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TimecodeTextStyle

@Composable
fun EditorScreen(
  projectId: String,
  initialTool: String = "",
  onNavigateBack: () -> Unit,
  viewModel: EditorViewModel = viewModel(),
) {
  val context = LocalContext.current

  val project by viewModel.project.collectAsStateWithLifecycle()
  val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
  val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
  val pxPerSec by viewModel.timelinePxPerSec.collectAsStateWithLifecycle()
  val snapToFrame by viewModel.snapToFrame.collectAsStateWithLifecycle()
  val isFullscreen by viewModel.isFullscreen.collectAsStateWithLifecycle()
  val selection by viewModel.selection.collectAsStateWithLifecycle()
  val activeTool by viewModel.activeTool.collectAsStateWithLifecycle()
  val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
  val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
  val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
  val exportState by viewModel.exportState.collectAsStateWithLifecycle()
  val playbackError by viewModel.playbackError.collectAsStateWithLifecycle()
  val activeMainVideoClip by viewModel.activeMainVideoClip.collectAsStateWithLifecycle()
  val activeMainImageClip by viewModel.activeMainImageClip.collectAsStateWithLifecycle()
  val activeOverlayVideoClip by viewModel.activeOverlayVideoClip.collectAsStateWithLifecycle()
  val activeOverlayImageClip by viewModel.activeOverlayImageClip.collectAsStateWithLifecycle()

  var activeSheet by remember { mutableStateOf(EditorSheet.NONE) }
  var pendingOverlayPick by remember { mutableStateOf(false) }
  var pendingAutoSheet by remember { mutableStateOf(EditorSheet.NONE) }
  var handledInitialToolForProject by remember(projectId) { mutableStateOf(false) }

  val visualPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10),
  ) { uris ->
    if (uris.isNotEmpty()) {
      val autoSheet = pendingAutoSheet
      pendingAutoSheet = EditorSheet.NONE
      viewModel.importVisualMedia(uris, asOverlay = pendingOverlayPick) {
        if (autoSheet != EditorSheet.NONE) {
          if (autoSheet == EditorSheet.SPEED || autoSheet == EditorSheet.FILTER) {
            viewModel.selectMainClipAtPlayhead()
          }
          activeSheet = autoSheet
        }
      }
    } else {
      pendingAutoSheet = EditorSheet.NONE
    }
  }

  val audioPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenMultipleDocuments(),
  ) { uris ->
    if (uris.isNotEmpty()) {
      viewModel.importAudioMedia(uris)
    }
  }

  val launchSafely: (() -> Unit) -> Unit = { block ->
    runCatching(block).onFailure {
      Toast.makeText(context, "No media picker available on this device", Toast.LENGTH_SHORT).show()
    }
  }

  LaunchedEffect(projectId) {
    viewModel.loadProject(projectId)
  }

  LaunchedEffect(project.id, project.hasAnyMedia, initialTool) {
    if (project.id == projectId && !handledInitialToolForProject && initialTool.isNotBlank()) {
      handledInitialToolForProject = true
      val targetSheet = when (initialTool.lowercase()) {
        "speed" -> EditorSheet.SPEED
        "captions" -> EditorSheet.TEXT_EDITOR
        "filters" -> EditorSheet.FILTER
        else -> EditorSheet.NONE
      }
      if (targetSheet != EditorSheet.NONE) {
        if (project.hasAnyMedia) {
          if (targetSheet == EditorSheet.SPEED || targetSheet == EditorSheet.FILTER) {
            viewModel.selectMainClipAtPlayhead()
          }
          activeSheet = targetSheet
        } else {
          pendingOverlayPick = false
          pendingAutoSheet = targetSheet
          val mediaType = if (targetSheet == EditorSheet.SPEED) {
            ActivityResultContracts.PickVisualMedia.VideoOnly
          } else {
            ActivityResultContracts.PickVisualMedia.ImageAndVideo
          }
          launchSafely {
            visualPicker.launch(PickVisualMediaRequest(mediaType))
          }
        }
      }
    }
  }

  BackHandler {
    if (isFullscreen) {
      viewModel.toggleFullscreen()
    } else if (selection != null) {
      viewModel.clearSelection()
    } else {
      viewModel.pausePlayback()
      onNavigateBack()
    }
  }

  val selectedClip = remember(project, selection) {
    val sel = selection ?: return@remember null
    project.tracks.firstOrNull { it.id == sel.trackId }?.clips?.firstOrNull { it.id == sel.clipId }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(StudioObsidian),
  ) {
    // Top Header Bar
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        IconButton(
          onClick = {
            viewModel.pausePlayback()
            onNavigateBack()
          },
          modifier = Modifier.testTag("editor_close_btn"),
        ) {
          Icon(Icons.Default.Close, contentDescription = "Close editor", tint = InkPrimary)
        }
        IconButton(
          onClick = { activeSheet = EditorSheet.HELP },
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(StudioSurfaceElevated)
            .testTag("editor_help_btn"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
            contentDescription = "Gestures and shortcuts",
            tint = InkSecondary,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (isImporting) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = CyanAccent,
          )
        }
        Surface(
          onClick = { activeSheet = EditorSheet.RESOLUTION },
          color = StudioSurfaceElevated,
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.testTag("resolution_pill_btn"),
        ) {
          Text(
            text = project.resolution.label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = InkPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
          )
        }
        Button(
          onClick = { viewModel.startExport() },
          colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier
            .height(34.dp)
            .testTag("export_done_btn"),
        ) {
          Text(
            text = "Done",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = InkPrimary,
          )
        }
      }
    }

    // Hardware-Accelerated Preview Stage
    PreviewStage(
      project = project,
      playheadMs = playheadMs,
      activeMainVideoClip = activeMainVideoClip,
      activeMainImageClip = activeMainImageClip,
      activeOverlayVideoClip = activeOverlayVideoClip,
      activeOverlayImageClip = activeOverlayImageClip,
      selection = selection,
      playbackError = playbackError,
      onDismissError = viewModel::clearPlaybackError,
      onAttachMainTexture = viewModel::attachMainTexture,
      onDetachMainTexture = viewModel::detachMainTexture,
      onAttachOverlayTexture = viewModel::attachOverlayTexture,
      onDetachOverlayTexture = viewModel::detachOverlayTexture,
      onTransformSelectedOverlay = { ox, oy, sc ->
        viewModel.updateSelectedClip(recordUndo = false) {
          it.copy(offsetX = ox, offsetY = oy, scale = sc)
        }
      },
      onPickVisualMedia = {
        pendingOverlayPick = false
        launchSafely {
          visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        }
      },
      onPickAudioMedia = {
        launchSafely {
          audioPicker.launch(arrayOf("audio/*"))
        }
      },
      onCreateColorCanvas = { activeSheet = EditorSheet.COLOR_CANVAS },
      modifier = Modifier
        .weight(if (isFullscreen) 1f else 0.45f)
        .fillMaxWidth(),
    )

    // Transport & Frame-Step Control Bar
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      // Timecode Readout (shows frame precision when zoomed in!)
      val timeText = if (pxPerSec >= 200f) {
        "${formatPreciseTimecode(playheadMs, project.fps)} / ${formatTimecode(project.totalDurationMs)}"
      } else {
        "${formatTimecode(playheadMs)} / ${formatTimecode(project.totalDurationMs)}"
      }
      Text(
        text = timeText,
        style = TimecodeTextStyle,
        color = InkPrimary,
        modifier = Modifier.testTag("transport_timecode"),
      )

      // Frame Step & Play Controls
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        IconButton(
          onClick = { viewModel.toggleSnapToFrame() },
          modifier = Modifier
            .size(36.dp)
            .testTag("snap_frame_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.GridOn,
            contentDescription = "Snap to frame",
            tint = if (snapToFrame) CyanAccent else InkMuted,
            modifier = Modifier.size(18.dp),
          )
        }
        IconButton(
          onClick = { viewModel.stepFrame(-1) },
          modifier = Modifier
            .size(38.dp)
            .testTag("step_prev_frame_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.ChevronLeft,
            contentDescription = "Previous frame",
            tint = InkPrimary,
          )
        }
        IconButton(
          onClick = { viewModel.togglePlayPause() },
          modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(StudioSurfaceElevated)
            .testTag("play_pause_btn"),
        ) {
          Icon(
            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = InkPrimary,
          )
        }
        IconButton(
          onClick = { viewModel.stepFrame(1) },
          modifier = Modifier
            .size(38.dp)
            .testTag("step_next_frame_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = "Next frame",
            tint = InkPrimary,
          )
        }
      }

      // Undo / Redo / Fullscreen
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp),
      ) {
        IconButton(
          onClick = { viewModel.undo() },
          enabled = canUndo,
          modifier = Modifier
            .size(36.dp)
            .testTag("undo_btn"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Undo,
            contentDescription = "Undo",
            tint = if (canUndo) InkPrimary else InkMuted.copy(alpha = 0.4f),
            modifier = Modifier.size(19.dp),
          )
        }
        IconButton(
          onClick = { viewModel.redo() },
          enabled = canRedo,
          modifier = Modifier
            .size(36.dp)
            .testTag("redo_btn"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Redo,
            contentDescription = "Redo",
            tint = if (canRedo) InkPrimary else InkMuted.copy(alpha = 0.4f),
            modifier = Modifier.size(19.dp),
          )
        }
        IconButton(
          onClick = { viewModel.toggleFullscreen() },
          modifier = Modifier
            .size(36.dp)
            .testTag("fullscreen_btn"),
        ) {
          Icon(
            imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
            contentDescription = "Toggle fullscreen preview",
            tint = InkPrimary,
            modifier = Modifier.size(19.dp),
          )
        }
      }
    }

    if (!isFullscreen) {
      // Multi-Track Interactive Timeline
      MultiTrackTimeline(
        project = project,
        playheadMs = playheadMs,
        isPlaying = isPlaying,
        pxPerSec = pxPerSec,
        selection = selection,
        assetExtractor = viewModel.assetExtractor,
        onSeek = viewModel::seekTo,
        onZoomBy = viewModel::zoomTimelineBy,
        onSelectClip = viewModel::selectClip,
        onClearSelection = viewModel::clearSelection,
        onBeginGesture = viewModel::beginGestureEdit,
        onEndGesture = viewModel::endGestureEdit,
        onTrimLeft = viewModel::trimClipLeft,
        onTrimRight = viewModel::trimClipRight,
        onSlideClip = viewModel::slideClip,
        onToggleTrackMute = viewModel::toggleTrackMute,
        onSetCoverAtPlayhead = {
          viewModel.setCoverAtPlayhead()
          Toast.makeText(context, "Project cover frame updated", Toast.LENGTH_SHORT).show()
        },
        onAddMainClip = {
          pendingOverlayPick = false
          launchSafely {
            visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
          }
        },
        onAddOverlayTrack = {
          pendingOverlayPick = true
          launchSafely {
            visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
          }
        },
        onAddAudioTrack = {
          launchSafely {
            audioPicker.launch(arrayOf("audio/*"))
          }
        },
        onAddText = { activeSheet = EditorSheet.TEXT_EDITOR },
        onAddSticker = { activeSheet = EditorSheet.STICKER_PICKER },
        onAddEffect = { activeSheet = EditorSheet.EFFECT_PICKER },
        modifier = Modifier
          .weight(0.55f)
          .fillMaxWidth(),
      )

      // Bottom Contextual Tool Dock
      EditorToolDock(
        selectedClip = selectedClip,
        activeTool = activeTool,
        onClearSelection = viewModel::clearSelection,
        onToolClick = { category ->
          viewModel.setActiveTool(category)
          when (category) {
            ToolCategory.EDIT -> {
              if (project.totalDurationMs > 0L) {
                viewModel.splitSelectedOrPlayheadClip()
              } else {
                pendingOverlayPick = false
                launchSafely {
                  visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }
              }
            }
            ToolCategory.RATIO -> activeSheet = EditorSheet.RATIO
            ToolCategory.OVERLAY -> {
              pendingOverlayPick = true
              launchSafely {
                visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
              }
            }
            ToolCategory.EFFECT -> activeSheet = EditorSheet.EFFECT_PICKER
            ToolCategory.AUDIO -> launchSafely { audioPicker.launch(arrayOf("audio/*")) }
            ToolCategory.SUBTITLE -> activeSheet = EditorSheet.TEXT_EDITOR
            ToolCategory.STICKER -> activeSheet = EditorSheet.STICKER_PICKER
          }
        },
        onSplit = viewModel::splitSelectedOrPlayheadClip,
        onDuplicate = viewModel::duplicateSelectedClip,
        onDelete = viewModel::deleteSelectedClip,
        onRotate = {
          viewModel.updateSelectedClip(recordUndo = true) {
            it.copy(rotationDegrees = (it.rotationDegrees + 90f) % 360f)
          }
        },
        onFlip = {
          viewModel.updateSelectedClip(recordUndo = true) {
            it.copy(flipHorizontal = !it.flipHorizontal)
          }
        },
        onOpenSpeed = { activeSheet = EditorSheet.SPEED },
        onOpenVolume = { activeSheet = EditorSheet.VOLUME },
        onOpenFilter = { activeSheet = EditorSheet.FILTER },
        onOpenTextEdit = { activeSheet = EditorSheet.TEXT_EDITOR },
      )
    }
  }

  EditorModalSheets(
    activeSheet = activeSheet,
    currentRatio = project.aspectRatio,
    currentResolution = project.resolution,
    currentFps = project.fps,
    selectedClip = selectedClip,
    onDismiss = { activeSheet = EditorSheet.NONE },
    onSelectRatio = viewModel::setAspectRatio,
    onSelectResolution = viewModel::setExportResolution,
    onUpdateSpeed = { newSpeed ->
      viewModel.updateSelectedClip(recordUndo = true) { it.copy(speed = newSpeed) }
    },
    onUpdateVolume = { newVol, fadeIn, fadeOut ->
      viewModel.updateSelectedClip(recordUndo = true) {
        it.copy(volume = newVol, fadeInMs = fadeIn, fadeOutMs = fadeOut)
      }
    },
    onSelectFilter = { preset ->
      viewModel.updateSelectedClip(recordUndo = true) { it.copy(filterPreset = preset) }
    },
    onAddEffectClip = viewModel::addEffectClip,
    onConfirmText = { text, colorHex, bgHex, sizeSp ->
      if (selectedClip?.kind == ClipKind.TEXT) {
        viewModel.updateSelectedClip(recordUndo = true) {
          it.copy(
            label = text.trim(),
            textContent = text.trim(),
            textColorHex = colorHex,
            textBgHex = bgHex,
            textFontSizeSp = sizeSp,
          )
        }
      } else {
        viewModel.addTextClip(text, colorHex, bgHex, sizeSp)
      }
    },
    onAddSticker = viewModel::addStickerClip,
    onAddColorCanvas = { label, c1, c2 ->
      viewModel.addColorCanvasClip(label, c1, c2, asOverlay = false)
    },
  )

  ExportProgressDialog(
    exportState = exportState,
    onCancel = viewModel::cancelExport,
    onDismiss = viewModel::resetExportState,
  )
}
