package com.example.editor.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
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
import com.example.editor.model.ClipAnimationType
import com.example.editor.model.ClipKind
import com.example.editor.model.EditorTool
import com.example.editor.model.FxStyle
import com.example.editor.model.TimelineClip
import com.example.editor.model.VideoFilterPreset
import com.example.editor.model.formatPreciseTimecode
import com.example.editor.model.formatTimecode
import com.example.editor.viewmodel.EditorViewModel
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TimecodeTextStyle

private val VnHeaderBg = Color(0xFF16171B)
private val VnTransportBg = Color(0xFF1A1B1F)
private val VnGoldAccent = Color(0xFFF5C518)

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
  val multiSelection by viewModel.multiSelection.collectAsStateWithLifecycle()
  val multiSelectMode by viewModel.multiSelectMode.collectAsStateWithLifecycle()
  val activePanelTool by viewModel.activePanelTool.collectAsStateWithLifecycle()
  val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
  val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
  val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
  val processingMessage by viewModel.processingMessage.collectAsStateWithLifecycle()
  val isRecordingVoiceover by viewModel.isRecordingVoiceover.collectAsStateWithLifecycle()
  val voiceoverElapsedMs by viewModel.voiceoverElapsedMs.collectAsStateWithLifecycle()
  val voiceoverAmplitude by viewModel.voiceoverAmplitude.collectAsStateWithLifecycle()
  val exportState by viewModel.exportState.collectAsStateWithLifecycle()
  val playbackError by viewModel.playbackError.collectAsStateWithLifecycle()
  val activeMainVideoClip by viewModel.activeMainVideoClip.collectAsStateWithLifecycle()
  val activeMainImageClip by viewModel.activeMainImageClip.collectAsStateWithLifecycle()
  val activeOverlayVideoClip by viewModel.activeOverlayVideoClip.collectAsStateWithLifecycle()
  val activeOverlayImageClip by viewModel.activeOverlayImageClip.collectAsStateWithLifecycle()
  val mainVideoAspectRatio by viewModel.mainVideoAspectRatio.collectAsStateWithLifecycle()
  val overlayVideoAspectRatio by viewModel.overlayVideoAspectRatio.collectAsStateWithLifecycle()

  var activeSheet by remember { mutableStateOf(EditorSheet.NONE) }
  var pendingOverlayPick by remember { mutableStateOf(false) }
  var pendingColorOverlay by remember { mutableStateOf(false) }
  var pendingAutoTool by remember { mutableStateOf<EditorTool?>(null) }
  var handledInitialToolForProject by remember(projectId) { mutableStateOf(false) }

  val visualPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10),
  ) { uris ->
    if (uris.isNotEmpty()) {
      val autoTool = pendingAutoTool
      pendingAutoTool = null
      viewModel.importVisualMedia(uris, asOverlay = pendingOverlayPick) {
        if (autoTool != null) {
          if (autoTool == EditorTool.SPEED || autoTool == EditorTool.FILTERS) {
            viewModel.selectMainClipAtPlayhead()
          }
          viewModel.openPanelTool(autoTool)
        }
      }
    } else {
      pendingAutoTool = null
    }
  }

  val replaceVisualPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      viewModel.replaceSelectedClipMedia(uri) { ok ->
        val msg = if (ok) "Clip replaced" else "Could not replace clip"
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
      }
    }
  }

  val replaceAudioPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.replaceSelectedClipMedia(uri) { ok ->
        val msg = if (ok) "Audio clip replaced" else "Could not replace audio clip"
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
      }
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
      val targetTool = when (initialTool.lowercase()) {
        "speed" -> EditorTool.SPEED
        "captions" -> EditorTool.TEXT
        "filters" -> EditorTool.FILTERS
        else -> null
      }
      if (targetTool != null) {
        if (project.hasAnyMedia) {
          if (targetTool == EditorTool.SPEED || targetTool == EditorTool.FILTERS) {
            viewModel.selectMainClipAtPlayhead()
          }
          viewModel.openPanelTool(targetTool)
        } else {
          pendingOverlayPick = false
          pendingAutoTool = targetTool
          val mediaType = if (targetTool == EditorTool.SPEED) {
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

  val isFilterStudioOpen = !isFullscreen &&
    (activePanelTool == EditorTool.FILTERS || activePanelTool == EditorTool.ADJUST)

  BackHandler {
    when {
      isFullscreen -> viewModel.toggleFullscreen()
      isFilterStudioOpen -> viewModel.cancelPanelTool()
      activePanelTool != null -> viewModel.closePanelTool()
      selection != null || multiSelectMode -> viewModel.clearSelection()
      else -> {
        viewModel.pausePlayback()
        onNavigateBack()
      }
    }
  }

  val selectedClip = remember(project, selection) {
    val sel = selection ?: return@remember null
    project.tracks.firstOrNull { it.id == sel.trackId }?.clips?.firstOrNull { it.id == sel.clipId }
  }
  val selectedTrackType = remember(project, selection) {
    val sel = selection ?: return@remember null
    project.tracks.firstOrNull { it.id == sel.trackId }?.type
  }
  val launchReplaceClip: (TimelineClip) -> Unit = { target ->
    if (target.kind == ClipKind.AUDIO) {
      launchSafely { replaceAudioPicker.launch(arrayOf("audio/*")) }
    } else {
      launchSafely {
        replaceVisualPicker.launch(
          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
        )
      }
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .background(VnHeaderBg),
    ) {
      // Minimalist VN-style Top Header Bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(VnHeaderBg)
          .windowInsetsPadding(WindowInsets.statusBars)
          .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          IconButton(
            onClick = {
              viewModel.pausePlayback()
              onNavigateBack()
            },
            modifier = Modifier
              .size(38.dp)
              .testTag("editor_close_btn"),
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close editor", tint = InkPrimary)
          }
          IconButton(
            onClick = { activeSheet = EditorSheet.HELP },
            modifier = Modifier
              .size(34.dp)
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

        // Aspect Ratio quick selector in center
        Surface(
          onClick = { togglePanel(viewModel, activePanelTool, EditorTool.RATIO) },
          color = Color(0xFF24262D),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.testTag("header_ratio_btn"),
        ) {
          Text(
            text = project.aspectRatio.label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = InkPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (isImporting) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = VnGoldAccent,
            )
          }
          Surface(
            onClick = { activeSheet = EditorSheet.RESOLUTION },
            color = Color(0xFF24262D),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.testTag("resolution_pill_btn"),
          ) {
            Text(
              text = project.resolution.label,
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium,
              color = InkSecondary,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
          Button(
            onClick = { viewModel.startExport() },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2D6CF6)),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier
              .height(30.dp)
              .testTag("export_done_btn"),
          ) {
            Text(
              text = "Export",
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = Color.White,
            )
          }
        }
      }

      // Hardware-Accelerated Preview Stage (true aspect ratio, bottom-right fullscreen toggle)
      PreviewStage(
        project = project,
        playheadMs = playheadMs,
        activeMainVideoClip = activeMainVideoClip,
        activeMainImageClip = activeMainImageClip,
        activeOverlayVideoClip = activeOverlayVideoClip,
        activeOverlayImageClip = activeOverlayImageClip,
        mainVideoAspectRatio = mainVideoAspectRatio,
        overlayVideoAspectRatio = overlayVideoAspectRatio,
        isFullscreen = isFullscreen,
        onToggleFullscreen = viewModel::toggleFullscreen,
        selection = selection,
        multiSelection = multiSelection,
        onSelectClip = viewModel::selectClip,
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
        onCreateColorCanvas = {
          pendingColorOverlay = false
          activeSheet = EditorSheet.COLOR_CANVAS
        },
        modifier = Modifier
          .weight(
            when {
              isFullscreen -> 1f
              isFilterStudioOpen -> 0.54f
              activePanelTool != null -> 0.44f
              else -> 0.49f
            }
          )
          .fillMaxWidth(),
      )

      if (!isFilterStudioOpen) {
        // VN-style Transport Control Strip (Timecode left | |< ▶ >| center | Snap Undo Redo right)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(VnTransportBg)
            .padding(horizontal = 12.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          val timeText = if (pxPerSec >= 200f) {
            "${formatPreciseTimecode(playheadMs, project.fps)} / ${formatTimecode(project.totalDurationMs)}"
          } else {
            "${formatTimecode(playheadMs)} / ${formatTimecode(project.totalDurationMs)}"
          }
          Text(
            text = timeText,
            style = TimecodeTextStyle.copy(fontSize = 11.sp),
            color = InkSecondary,
            modifier = Modifier.testTag("transport_timecode"),
          )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(
            onClick = { viewModel.stepFrame(-1) },
            modifier = Modifier
              .size(34.dp)
              .testTag("step_prev_frame_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.SkipPrevious,
              contentDescription = "Previous frame",
              tint = InkPrimary,
              modifier = Modifier.size(20.dp),
            )
          }
          IconButton(
            onClick = { viewModel.togglePlayPause() },
            modifier = Modifier
              .size(38.dp)
              .testTag("play_pause_btn"),
          ) {
            Icon(
              imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
              contentDescription = if (isPlaying) "Pause" else "Play",
              tint = Color.White,
              modifier = Modifier.size(26.dp),
            )
          }
          IconButton(
            onClick = { viewModel.stepFrame(1) },
            modifier = Modifier
              .size(34.dp)
              .testTag("step_next_frame_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.SkipNext,
              contentDescription = "Next frame",
              tint = InkPrimary,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(0.dp),
        ) {
          IconButton(
            onClick = { viewModel.toggleSnapToFrame() },
            modifier = Modifier
              .size(34.dp)
              .testTag("snap_frame_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.GridOn,
              contentDescription = "Snap to frame",
              tint = if (snapToFrame) VnGoldAccent else InkMuted,
              modifier = Modifier.size(17.dp),
            )
          }
          IconButton(
            onClick = { viewModel.undo() },
            enabled = canUndo,
            modifier = Modifier
              .size(34.dp)
              .testTag("undo_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Undo,
              contentDescription = "Undo",
              tint = if (canUndo) InkPrimary else InkMuted.copy(alpha = 0.35f),
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(
            onClick = { viewModel.redo() },
            enabled = canRedo,
            modifier = Modifier
              .size(34.dp)
              .testTag("redo_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Redo,
              contentDescription = "Redo",
              tint = if (canRedo) InkPrimary else InkMuted.copy(alpha = 0.35f),
              modifier = Modifier.size(18.dp),
            )
          }
        }
        }
      }

      if (isFilterStudioOpen) {
        val targetClip = selectedClip ?: activeMainVideoClip ?: activeMainImageClip
        VnFilterStudioPanel(
          initialTab = activePanelTool ?: EditorTool.FILTERS,
          clip = targetClip,
          playheadMs = playheadMs,
          assetExtractor = viewModel.assetExtractor,
          onSwitchTab = { tabTool -> viewModel.switchFilterStudioTab(tabTool) },
          onUpdateClip = { undo, transform ->
            viewModel.updateSelectedClip(recordUndo = undo, forceReload = false, transform = transform)
          },
          onCancel = { viewModel.cancelPanelTool() },
          onApplyToAll = { includeAdjust ->
            viewModel.applyFilterAndAdjustToAllMainClips(includeAdjust)
            viewModel.closePanelTool()
            Toast.makeText(context, "Applied to all clips", Toast.LENGTH_SHORT).show()
          },
          onDone = { viewModel.closePanelTool() },
          modifier = Modifier
            .weight(0.46f)
            .fillMaxWidth(),
        )
      } else if (!isFullscreen) {
        // Multi-Track Interactive Timeline
        MultiTrackTimeline(
          project = project,
          playheadMs = playheadMs,
          isPlaying = isPlaying,
          pxPerSec = pxPerSec,
          selection = selection,
          multiSelection = multiSelection,
          multiSelectMode = multiSelectMode,
          onToggleMultiSelectMode = viewModel::toggleMultiSelectMode,
          assetExtractor = viewModel.assetExtractor,
          onSeek = viewModel::seekTo,
          onBeginScrub = viewModel::beginScrubbing,
          onEndScrub = viewModel::endScrubbing,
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
            viewModel.openPanelTool(EditorTool.OVERLAY)
          },
          onAddAudioTrack = {
            viewModel.openPanelTool(EditorTool.MUSIC)
          },
          onAddText = { viewModel.openPanelTool(EditorTool.TEXT) },
          onAddSticker = { viewModel.openPanelTool(EditorTool.STICKERS) },
          onAddEffect = { viewModel.openPanelTool(EditorTool.FX) },
          modifier = Modifier
            .weight(if (activePanelTool != null) 0.56f else 0.51f)
            .fillMaxWidth(),
        )

        // Inline Editing Panel directly above Bottom Toolbar
        InlineEditingPanelContainer(
          activeTool = activePanelTool,
          selectedClip = selectedClip,
          onClose = {
            viewModel.endGestureEdit()
            viewModel.closePanelTool()
          },
          onResetCurrentTool = resetActionForTool(activePanelTool, selectedClip, viewModel),
        ) { tool ->
          when (tool) {
            EditorTool.TRIM -> TrimInlinePanel(
              clip = selectedClip,
              fps = project.fps,
              frameDurationMs = project.frameDurationMs,
              onUpdateClip = { undo, transform ->
                viewModel.updateSelectedClip(recordUndo = undo, forceReload = false, transform = transform)
              },
            )
            EditorTool.CROP -> CropInlinePanel(
              clip = selectedClip,
              onUpdateClip = { undo, transform ->
                viewModel.updateSelectedClip(recordUndo = undo, forceReload = false, transform = transform)
              },
            )
            EditorTool.ROTATE, EditorTool.FLIP -> RotateFlipInlinePanel(
              clip = selectedClip,
              onUpdateClip = { undo, transform ->
                viewModel.updateSelectedClip(recordUndo = undo, forceReload = false, transform = transform)
              },
            )
            EditorTool.SPEED -> SpeedInlinePanel(
              clip = selectedClip,
              onUpdateClip = { undo, transform ->
                viewModel.updateSelectedClip(recordUndo = undo, forceReload = false, transform = transform)
              },
            )
            EditorTool.VOLUME, EditorTool.FADE -> VolumeAndFadeInlinePanel(
              clip = selectedClip,
              onUpdateClip = { undo, transform ->
                viewModel.updateSelectedClip(recordUndo = undo, forceReload = false, transform = transform)
              },
            )
            EditorTool.RATIO -> RatioInlinePanel(
              currentRatio = project.aspectRatio,
              onSelectRatio = viewModel::setAspectRatio,
            )
            EditorTool.FILTERS -> FiltersInlinePanel(
              clip = selectedClip,
              onSelectFilter = { preset ->
                viewModel.updateSelectedClip(recordUndo = true) { it.copy(filterPreset = preset) }
              },
            )
            EditorTool.ADJUST -> AdjustInlinePanel(
              clip = selectedClip,
              onUpdateClip = { undo, transform ->
                viewModel.updateSelectedClip(recordUndo = undo, forceReload = false, transform = transform)
              },
            )
            EditorTool.FX -> FxInlinePanel(
              clip = selectedClip,
              onUpdateClip = { undo, transform ->
                viewModel.updateSelectedClip(recordUndo = undo, forceReload = false, transform = transform)
              },
              onAddEffectClip = viewModel::addEffectClip,
            )
            EditorTool.BLUR, EditorTool.GLITCH, EditorTool.VIGNETTE, EditorTool.SHARPEN -> SingleEffectSliderPanel(
              tool = tool,
              clip = selectedClip,
              onUpdateClip = { undo, transform ->
                viewModel.updateSelectedClip(recordUndo = undo, forceReload = false, transform = transform)
              },
            )
            EditorTool.TEXT -> TextInlinePanel(
              selectedClip = selectedClip,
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
              onDuplicateSelected = {
                viewModel.duplicateSelectedClip()
                Toast.makeText(context, "Text duplicated", Toast.LENGTH_SHORT).show()
              },
              onDeleteSelected = { viewModel.deleteSelectedClip() },
            )
            EditorTool.STICKERS -> StickersInlinePanel(onAddSticker = viewModel::addStickerClip)
            EditorTool.OVERLAY -> OverlayInlinePanel(
              selectedClip = selectedClip,
              onPickOverlayMedia = {
                pendingOverlayPick = true
                launchSafely {
                  visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }
              },
              onAddColorCanvasOverlay = {
                pendingColorOverlay = true
                activeSheet = EditorSheet.COLOR_CANVAS
              },
              onUpdateClip = { undo, transform ->
                viewModel.updateSelectedClip(recordUndo = undo, forceReload = false, transform = transform)
              },
              onDuplicateSelected = {
                viewModel.duplicateSelectedClip()
                Toast.makeText(context, "Clip duplicated", Toast.LENGTH_SHORT).show()
              },
              onReplaceSelected = {
                selectedClip?.let(launchReplaceClip)
              },
              onDeleteSelected = { viewModel.deleteSelectedClip() },
            )
            EditorTool.ANIMATION -> AnimationInlinePanel(
              clip = selectedClip,
              onUpdateClip = { undo, transform ->
                viewModel.updateSelectedClip(recordUndo = undo, forceReload = false, transform = transform)
              },
            )
            EditorTool.CHROMA_KEY -> ChromaKeyInlinePanel(
              clip = selectedClip,
              onUpdateClip = { undo, transform ->
                viewModel.updateSelectedClip(recordUndo = undo, forceReload = false, transform = transform)
              },
            )
            EditorTool.MUSIC -> MusicInlinePanel(
              onAddBuiltInMusic = { item ->
                viewModel.addBuiltInAudio(item) {
                  Toast.makeText(context, "Added ${item.title}", Toast.LENGTH_SHORT).show()
                }
              },
              onPickDeviceAudio = {
                launchSafely { audioPicker.launch(arrayOf("audio/*")) }
              },
            )
            EditorTool.SOUND_FX -> SoundEffectsInlinePanel(
              onAddBuiltInSfx = { item ->
                viewModel.addBuiltInAudio(item) {
                  Toast.makeText(context, "Added SFX: ${item.title}", Toast.LENGTH_SHORT).show()
                }
              },
              onPickDeviceSfx = {
                launchSafely { audioPicker.launch(arrayOf("audio/*")) }
              },
            )
            EditorTool.VOICEOVER -> VoiceoverInlinePanel(
              isRecording = isRecordingVoiceover,
              elapsedMs = voiceoverElapsedMs,
              amplitude = voiceoverAmplitude,
              onStartRecording = {
                viewModel.startVoiceoverRecording { msg ->
                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
              },
              onStopAndSave = {
                viewModel.stopVoiceoverRecording { saved ->
                  val msg = if (saved) "Voiceover saved to Audio track" else "Recording too short"
                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
              },
              onCancelRecording = viewModel::cancelVoiceoverRecording,
            )
            EditorTool.AUDIO_SYNC -> AudioSyncInlinePanel(
              selectedClip = selectedClip,
              frameDurationMs = project.frameDurationMs,
              onSnapToPlayhead = {
                viewModel.snapSelectedAudioToPlayhead { msg ->
                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
              },
              onAlignToMainClip = {
                viewModel.alignSelectedAudioToMainClip { msg ->
                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
              },
              onAutoBeatSync = {
                viewModel.autoBeatAlignSelectedAudio { msg ->
                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
              },
              onNudgeAudio = viewModel::shiftSelectedAudioBy,
            )
            else -> Unit
          }
        }

        // VN-Ordered Contextual Bottom Editing Toolbar
        ProBottomToolbar(
          activePanelTool = activePanelTool,
          selectedClip = selectedClip,
          selectedTrackType = selectedTrackType,
          multiSelection = multiSelection,
          isRecordingVoiceover = isRecordingVoiceover,
          onClearSelection = viewModel::clearSelection,
          onSelectTool = { tool ->
            when (tool) {
              EditorTool.SPLIT -> {
                val ok = viewModel.splitSelectedOrPlayheadClip()
                if (!ok) {
                  Toast.makeText(context, "Move playhead inside a clip to split", Toast.LENGTH_SHORT).show()
                }
              }
              EditorTool.DELETE -> {
                if (viewModel.ensureTargetClipSelected() != null) {
                  viewModel.deleteSelectedClip()
                } else {
                  Toast.makeText(context, "Select a clip to delete", Toast.LENGTH_SHORT).show()
                }
              }
              EditorTool.COPY -> {
                if (viewModel.ensureTargetClipSelected() != null) {
                  viewModel.duplicateSelectedClip()
                  Toast.makeText(context, "Clip duplicated", Toast.LENGTH_SHORT).show()
                } else {
                  Toast.makeText(context, "Select a clip to duplicate", Toast.LENGTH_SHORT).show()
                }
              }
              EditorTool.REPLACE -> {
                val target = viewModel.ensureTargetClipSelected()
                if (target == null) {
                  Toast.makeText(context, "Select a clip to replace", Toast.LENGTH_SHORT).show()
                } else {
                  launchReplaceClip(target)
                }
              }
              EditorTool.REVERSE -> {
                viewModel.reverseSelectedClip { msg ->
                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
              }
              EditorTool.FREEZE -> {
                viewModel.createFreezeFrameAtPlayhead { msg ->
                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
              }
              EditorTool.EXTRACT_AUDIO -> {
                viewModel.extractAudioFromSelectedClip { msg ->
                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
              }
              EditorTool.VOLUME, EditorTool.FADE, EditorTool.AUDIO_SYNC -> {
                viewModel.ensureTargetClipSelected(preferAudio = true)
                togglePanel(viewModel, activePanelTool, tool)
              }
              EditorTool.TRIM, EditorTool.CROP, EditorTool.ROTATE, EditorTool.FLIP,
              EditorTool.SPEED, EditorTool.FILTERS, EditorTool.ADJUST, EditorTool.FX,
              EditorTool.BLUR, EditorTool.GLITCH, EditorTool.VIGNETTE, EditorTool.SHARPEN,
              EditorTool.ANIMATION, EditorTool.CHROMA_KEY -> {
                viewModel.ensureTargetClipSelected(preferAudio = false)
                togglePanel(viewModel, activePanelTool, tool)
              }
              EditorTool.RATIO, EditorTool.TEXT, EditorTool.STICKERS,
              EditorTool.OVERLAY, EditorTool.MUSIC, EditorTool.SOUND_FX,
              EditorTool.VOICEOVER -> {
                togglePanel(viewModel, activePanelTool, tool)
              }
            }
          },
        )
      }
    }

    // Blocking Processing Overlay (Reverse Video, Audio Extraction, Freeze Frame)
    if (processingMessage != null) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xB80A0B0E)),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 24.dp, vertical = 20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircularProgressIndicator(color = VnGoldAccent, strokeWidth = 3.dp)
          Text(
            text = processingMessage.orEmpty(),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = InkPrimary,
          )
        }
      }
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
      viewModel.addTextClip(text, colorHex, bgHex, sizeSp)
    },
    onAddSticker = viewModel::addStickerClip,
    onAddColorCanvas = { label, c1, c2 ->
      viewModel.addColorCanvasClip(label, c1, c2, asOverlay = pendingColorOverlay)
      pendingColorOverlay = false
    },
  )

  ExportProgressDialog(
    exportState = exportState,
    onCancel = viewModel::cancelExport,
    onDismiss = viewModel::resetExportState,
  )
}

private fun togglePanel(
  viewModel: EditorViewModel,
  current: EditorTool?,
  target: EditorTool,
) {
  if (current == target) {
    viewModel.closePanelTool()
  } else {
    viewModel.openPanelTool(target)
  }
}

private fun resetActionForTool(
  tool: EditorTool?,
  selectedClip: TimelineClip?,
  viewModel: EditorViewModel,
): (() -> Unit)? {
  if (tool == null || selectedClip == null) return null
  return when (tool) {
    EditorTool.CROP -> ({
      viewModel.updateSelectedClip(recordUndo = true) {
        it.copy(cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)
      }
    })
    EditorTool.ROTATE, EditorTool.FLIP -> ({
      viewModel.updateSelectedClip(recordUndo = true) {
        it.copy(rotationDegrees = 0f, flipHorizontal = false, flipVertical = false)
      }
    })
    EditorTool.SPEED -> ({
      viewModel.updateSelectedClip(recordUndo = true) { it.copy(speed = 1.0f) }
    })
    EditorTool.VOLUME, EditorTool.FADE -> ({
      viewModel.updateSelectedClip(recordUndo = true) {
        it.copy(volume = 1.0f, isMuted = false, fadeInMs = 0L, fadeOutMs = 0L)
      }
    })
    EditorTool.FILTERS -> ({
      viewModel.updateSelectedClip(recordUndo = true) { it.copy(filterPreset = VideoFilterPreset.NONE) }
    })
    EditorTool.ADJUST -> ({
      viewModel.updateSelectedClip(recordUndo = true) {
        it.copy(
          brightness = 0f,
          contrast = 0f,
          saturation = 0f,
          exposure = 0f,
          temperature = 0f,
          highlights = 0f,
          shadows = 0f,
        )
      }
    })
    EditorTool.FX -> ({
      viewModel.updateSelectedClip(recordUndo = true) { it.copy(fxStyle = FxStyle.NONE, fxIntensity = 0.7f) }
    })
    EditorTool.BLUR -> ({ viewModel.updateSelectedClip(recordUndo = true) { it.copy(blurAmount = 0f) } })
    EditorTool.GLITCH -> ({ viewModel.updateSelectedClip(recordUndo = true) { it.copy(glitchAmount = 0f) } })
    EditorTool.VIGNETTE -> ({ viewModel.updateSelectedClip(recordUndo = true) { it.copy(vignetteAmount = 0f) } })
    EditorTool.SHARPEN -> ({ viewModel.updateSelectedClip(recordUndo = true) { it.copy(sharpenAmount = 0f) } })
    EditorTool.ANIMATION -> ({
      viewModel.updateSelectedClip(recordUndo = true) {
        it.copy(animIn = ClipAnimationType.NONE, animOut = ClipAnimationType.NONE, animCombo = ClipAnimationType.NONE)
      }
    })
    EditorTool.CHROMA_KEY -> ({
      viewModel.updateSelectedClip(recordUndo = true) { it.copy(chromaKeyEnabled = false) }
    })
    else -> null
  }
}
