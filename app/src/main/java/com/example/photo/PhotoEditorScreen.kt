package com.example.photo

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.AudioViolet
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EffectSky
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.SubtitleEmerald
import com.example.ui.theme.TimecodeTextStyle

@Composable
fun PhotoEditorScreen(
  projectId: String,
  initialUri: String?,
  initialTab: String?,
  onNavigateBack: () -> Unit,
  onOpenVideoProject: (String) -> Unit,
  viewModel: PhotoEditorViewModel = viewModel(),
) {
  val context = LocalContext.current

  LaunchedEffect(projectId, initialUri, initialTab) {
    viewModel.initialize(projectId, initialUri, initialTab)
  }

  val title by viewModel.projectTitle.collectAsStateWithLifecycle()
  val editState by viewModel.editState.collectAsStateWithLifecycle()
  val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
  val previewImage by viewModel.previewImage.collectAsStateWithLifecycle()
  val originalImage by viewModel.originalImage.collectAsStateWithLifecycle()
  val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
  val isAiProcessing by viewModel.isAiProcessing.collectAsStateWithLifecycle()
  val isComparing by viewModel.isComparingOriginal.collectAsStateWithLifecycle()
  val saveState by viewModel.saveState.collectAsStateWithLifecycle()
  val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
  val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()

  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      viewModel.replacePhoto(uri)
    }
  }

  BackHandler { onNavigateBack() }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(StudioObsidian),
  ) {
    // Top App Bar
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        IconButton(
          onClick = onNavigateBack,
          modifier = Modifier.testTag("photo_back_btn"),
        ) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = InkPrimary)
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "Photo Studio",
            fontSize = 11.sp,
            color = InkSecondary,
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        IconButton(
          onClick = viewModel::undo,
          enabled = canUndo,
          modifier = Modifier.size(36.dp),
        ) {
          Icon(
            Icons.AutoMirrored.Filled.Undo,
            contentDescription = "Undo",
            tint = if (canUndo) InkPrimary else InkMuted.copy(alpha = 0.4f),
            modifier = Modifier.size(19.dp),
          )
        }
        IconButton(
          onClick = viewModel::redo,
          enabled = canRedo,
          modifier = Modifier.size(36.dp),
        ) {
          Icon(
            Icons.AutoMirrored.Filled.Redo,
            contentDescription = "Redo",
            tint = if (canRedo) InkPrimary else InkMuted.copy(alpha = 0.4f),
            modifier = Modifier.size(19.dp),
          )
        }
        IconButton(
          onClick = { viewModel.sendToVideoEditor(onOpenVideoProject) },
          enabled = previewImage != null && !isLoading,
          modifier = Modifier
            .size(36.dp)
            .testTag("photo_to_video_btn"),
        ) {
          Icon(
            Icons.Default.MovieCreation,
            contentDescription = "Open in Video Editor",
            tint = CyanAccent,
            modifier = Modifier.size(19.dp),
          )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Button(
          onClick = viewModel::saveToGallery,
          enabled = previewImage != null && saveState !is PhotoSaveState.Saving,
          colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier
            .height(34.dp)
            .testTag("photo_save_btn"),
        ) {
          Text("Save", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
      }
    }

    // Main Photo Canvas Preview
    Box(
      modifier = Modifier
        .weight(0.52f)
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 6.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(Color(0xFF06070B))
        .border(1.dp, StudioBorder, RoundedCornerShape(14.dp)),
      contentAlignment = Alignment.Center,
    ) {
      if (editState.bgRemoved && editState.bgMode == BgReplaceMode.TRANSPARENT) {
        CheckerboardBackdrop(modifier = Modifier.fillMaxSize())
      }

      val shownBitmap = if (isComparing) originalImage else previewImage
      if (shownBitmap != null) {
        Image(
          bitmap = shownBitmap,
          contentDescription = "Photo preview",
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize(),
        )

        // Compare Original Hold Chip
        Surface(
          color = StudioObsidian.copy(alpha = 0.78f),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(10.dp)
            .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
              detectTapGestures(
                onPress = {
                  viewModel.setComparingOriginal(true)
                  tryAwaitRelease()
                  viewModel.setComparingOriginal(false)
                },
              )
            },
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector = Icons.Default.Compare,
              contentDescription = "Hold to compare original",
              tint = if (isComparing) CyanAccent else InkSecondary,
              modifier = Modifier.size(15.dp),
            )
            Text(
              text = if (isComparing) "Original" else "Hold Compare",
              fontSize = 11.sp,
              color = if (isComparing) CyanAccent else InkPrimary,
              fontWeight = FontWeight.Medium,
            )
          }
        }
      } else if (!isLoading) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Default.AddPhotoAlternate,
            contentDescription = null,
            tint = InkMuted,
            modifier = Modifier.size(44.dp),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text("Choose a photo to start editing", color = InkSecondary, fontSize = 13.sp)
          Spacer(modifier = Modifier.height(10.dp))
          Button(
            onClick = {
              photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            colors = ButtonDefaults.buttonColors(containerColor = EffectSky),
          ) {
            Text("Pick Photo")
          }
        }
      }

      if (isLoading || isAiProcessing) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(StudioObsidian.copy(alpha = 0.65f)),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = CyanAccent)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = if (isAiProcessing) "AI Removing Background..." else "Loading Photo...",
              color = InkPrimary,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }

    // Active Tool Controls Panel
    Box(
      modifier = Modifier
        .weight(0.48f)
        .fillMaxWidth()
        .background(StudioSurface)
        .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Tab Controls Body
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
          when (activeTab) {
            PhotoEditorTab.RETOUCH -> RetouchControls(
              state = editState,
              onUpdate = { record, fn -> viewModel.updateState(record, fn) },
              onReset = viewModel::resetEdits,
            )

            PhotoEditorTab.FILTERS -> FilterPresetGrid(
              selected = editState.filterPreset,
              onSelect = { preset ->
                viewModel.updateState(true) { it.copy(filterPreset = preset) }
              },
            )

            PhotoEditorTab.AI_BG -> AiBackgroundControls(
              state = editState,
              isProcessing = isAiProcessing,
              onRunAiCutout = { viewModel.runAiBgRemoval(BgReplaceMode.TRANSPARENT) },
              onSelectMode = viewModel::selectBgMode,
            )

            PhotoEditorTab.TRANSFORM -> TransformPhotoControls(
              onRotateLeft = {
                viewModel.updateState(true) { it.copy(rotationDegrees = (it.rotationDegrees + 270f) % 360f) }
              },
              onRotateRight = {
                viewModel.updateState(true) { it.copy(rotationDegrees = (it.rotationDegrees + 90f) % 360f) }
              },
              onFlipHorizontal = {
                viewModel.updateState(true) { it.copy(flipHorizontal = !it.flipHorizontal) }
              },
              onPickNewPhoto = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
              },
              onResetAll = viewModel::resetEdits,
            )

            PhotoEditorTab.TEXT -> TextOverlayControls(
              state = editState,
              onUpdate = { record, fn -> viewModel.updateState(record, fn) },
            )
          }
        }

        // Bottom Studio Tab Bar
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(StudioObsidian)
            .border(1.dp, StudioBorder)
            .padding(vertical = 8.dp, horizontal = 8.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          PhotoTabButton(
            icon = Icons.Default.Tune,
            label = PhotoEditorTab.RETOUCH.label,
            selected = activeTab == PhotoEditorTab.RETOUCH,
            onClick = { viewModel.setActiveTab(PhotoEditorTab.RETOUCH) },
          )
          PhotoTabButton(
            icon = Icons.Default.Palette,
            label = PhotoEditorTab.FILTERS.label,
            selected = activeTab == PhotoEditorTab.FILTERS,
            onClick = { viewModel.setActiveTab(PhotoEditorTab.FILTERS) },
          )
          PhotoTabButton(
            icon = Icons.Default.AutoFixHigh,
            label = PhotoEditorTab.AI_BG.label,
            selected = activeTab == PhotoEditorTab.AI_BG,
            accentColor = AudioViolet,
            onClick = { viewModel.setActiveTab(PhotoEditorTab.AI_BG) },
          )
          PhotoTabButton(
            icon = Icons.Default.RotateRight,
            label = PhotoEditorTab.TRANSFORM.label,
            selected = activeTab == PhotoEditorTab.TRANSFORM,
            onClick = { viewModel.setActiveTab(PhotoEditorTab.TRANSFORM) },
          )
          PhotoTabButton(
            icon = Icons.Default.Title,
            label = PhotoEditorTab.TEXT.label,
            selected = activeTab == PhotoEditorTab.TEXT,
            onClick = { viewModel.setActiveTab(PhotoEditorTab.TEXT) },
          )
        }
      }
    }
  }

  // Save Result Dialog
  when (val s = saveState) {
    PhotoSaveState.Idle -> Unit
    PhotoSaveState.Saving -> {
      AlertDialog(
        onDismissRequest = {},
        containerColor = StudioSurfaceElevated,
        title = { Text("Saving Photo...", color = InkPrimary, fontWeight = FontWeight.Bold) },
        text = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CircularProgressIndicator(color = CyanAccent, modifier = Modifier.size(24.dp))
            Text("Rendering full resolution image...", color = InkSecondary, fontSize = 13.sp)
          }
        },
        confirmButton = {},
      )
    }
    is PhotoSaveState.Saved -> {
      AlertDialog(
        onDismissRequest = viewModel::dismissSaveState,
        containerColor = StudioSurfaceElevated,
        title = { Text("Photo Saved", color = InkPrimary, fontWeight = FontWeight.Bold) },
        text = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SubtitleEmerald, modifier = Modifier.size(28.dp))
            Column {
              Text(s.fileName, color = InkPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
              Text("Saved to Pictures/CutFrame", color = InkSecondary, fontSize = 12.sp)
            }
          }
        },
        confirmButton = {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                val share = Intent(Intent.ACTION_SEND).apply {
                  type = "image/*"
                  putExtra(Intent.EXTRA_STREAM, Uri.parse(s.uriString))
                  addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(share, "Share Photo"))
              },
            ) {
              Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Share")
            }
            Button(
              onClick = viewModel::dismissSaveState,
              colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
            ) {
              Text("Done")
            }
          }
        },
      )
    }
    is PhotoSaveState.Error -> {
      AlertDialog(
        onDismissRequest = viewModel::dismissSaveState,
        containerColor = StudioSurfaceElevated,
        title = { Text("Save Error", color = DangerRed, fontWeight = FontWeight.Bold) },
        text = { Text(s.message, color = InkPrimary, fontSize = 13.sp) },
        confirmButton = {
          Button(onClick = viewModel::dismissSaveState) { Text("Close") }
        },
      )
    }
  }
}

@Composable
private fun RetouchControls(
  state: PhotoEditState,
  onUpdate: (Boolean, (PhotoEditState) -> PhotoEditState) -> Unit,
  onReset: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("Retouch & Tone", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
      TextButton(onClick = onReset) {
        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp), tint = CyanAccent)
        Spacer(modifier = Modifier.width(4.dp))
        Text("Reset", color = CyanAccent, fontSize = 12.sp)
      }
    }

    PhotoSliderRow("Soft Glow", state.softGlow, 0f..1f, "${(state.softGlow * 100).toInt()}%") { v ->
      onUpdate(false) { it.copy(softGlow = v) }
    }
    PhotoSliderRow("Brightness", state.brightness, -0.35f..0.35f, "${(state.brightness * 100).toInt()}") { v ->
      onUpdate(false) { it.copy(brightness = v) }
    }
    PhotoSliderRow("Contrast", state.contrast, 0.6f..1.6f, "${(state.contrast * 100).toInt()}%") { v ->
      onUpdate(false) { it.copy(contrast = v) }
    }
    PhotoSliderRow("Saturation", state.saturation, 0f..1.8f, "${(state.saturation * 100).toInt()}%") { v ->
      onUpdate(false) { it.copy(saturation = v) }
    }
    PhotoSliderRow("Warmth", state.warmth, -0.35f..0.35f, "${(state.warmth * 100).toInt()}") { v ->
      onUpdate(false) { it.copy(warmth = v) }
    }
    PhotoSliderRow("Vignette", state.vignette, 0f..1f, "${(state.vignette * 100).toInt()}%") { v ->
      onUpdate(false) { it.copy(vignette = v) }
    }
  }
}

@Composable
private fun PhotoSliderRow(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  display: String,
  onChange: (Float) -> Unit,
) {
  Column {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(label, fontSize = 12.sp, color = InkSecondary)
      Text(display, style = TimecodeTextStyle.copy(fontSize = 11.sp), color = CyanAccent)
    }
    Slider(
      value = value,
      onValueChange = onChange,
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = CyanAccent,
        activeTrackColor = CyanAccent,
        inactiveTrackColor = StudioBorder,
      ),
      modifier = Modifier.height(30.dp),
    )
  }
}

@Composable
private fun FilterPresetGrid(
  selected: PhotoFilterPreset,
  onSelect: (PhotoFilterPreset) -> Unit,
) {
  val swatches = mapOf(
    PhotoFilterPreset.ORIGINAL to listOf(Color(0xFF475569), Color(0xFF1E293B)),
    PhotoFilterPreset.VIVID to listOf(Color(0xFFFF2E63), Color(0xFF06B6D4)),
    PhotoFilterPreset.WARM to listOf(Color(0xFFF59E0B), Color(0xFFEA580C)),
    PhotoFilterPreset.COOL to listOf(Color(0xFF38BDF8), Color(0xFF3B82F6)),
    PhotoFilterPreset.BW_NOIR to listOf(Color(0xFF94A3B8), Color(0xFF0F172A)),
    PhotoFilterPreset.CINEMA to listOf(Color(0xFF14B8A6), Color(0xFF7C3AED)),
    PhotoFilterPreset.FADE to listOf(Color(0xFFA78BFA), Color(0xFF475569)),
    PhotoFilterPreset.GOLDEN to listOf(Color(0xFFFACC15), Color(0xFFD97706)),
  )

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("Filters & Color Presets", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      PhotoFilterPreset.entries.forEach { preset ->
        val isSel = preset == selected
        val colors = swatches[preset] ?: listOf(Color.Gray, Color.DarkGray)
        Column(
          modifier = Modifier
            .width(78.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSel) CoralAccent.copy(alpha = 0.22f) else StudioSurfaceElevated)
            .border(1.5.dp, if (isSel) CoralAccent else StudioBorder, RoundedCornerShape(12.dp))
            .clickable { onSelect(preset) }
            .padding(8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Box(
            modifier = Modifier
              .size(46.dp)
              .clip(CircleShape)
              .background(Brush.linearGradient(colors)),
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = preset.displayName,
            fontSize = 11.sp,
            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
            color = InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun AiBackgroundControls(
  state: PhotoEditState,
  isProcessing: Boolean,
  onRunAiCutout: () -> Unit,
  onSelectMode: (BgReplaceMode) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("AI Background Removal", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
    Text(
      text = "Isolate your subject automatically and swap or blur the backdrop.",
      fontSize = 12.sp,
      color = InkSecondary,
    )
    Button(
      onClick = onRunAiCutout,
      enabled = !isProcessing,
      colors = ButtonDefaults.buttonColors(containerColor = AudioViolet),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .height(44.dp)
        .testTag("ai_bg_remove_action_btn"),
    ) {
      Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = if (state.bgRemoved) "Re-Run AI Cutout" else "Remove Background Now",
        fontWeight = FontWeight.Bold,
      )
    }

    Text("Backdrop Style", fontSize = 12.sp, color = InkSecondary)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      BgReplaceMode.entries.forEach { mode ->
        val selected = (!state.bgRemoved && mode == BgReplaceMode.KEEP_ORIGINAL) ||
          (state.bgRemoved && state.bgMode == mode)
        FilterChip(
          selected = selected,
          onClick = { onSelectMode(mode) },
          label = { Text(mode.displayName, fontSize = 12.sp) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = CyanAccent,
            selectedLabelColor = StudioObsidian,
          ),
        )
      }
    }
  }
}

@Composable
private fun TransformPhotoControls(
  onRotateLeft: () -> Unit,
  onRotateRight: () -> Unit,
  onFlipHorizontal: () -> Unit,
  onPickNewPhoto: () -> Unit,
  onResetAll: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text("Transform & Source", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedButton(onClick = onRotateLeft, modifier = Modifier.weight(1f)) {
        Text("-90°", color = InkPrimary)
      }
      OutlinedButton(onClick = onRotateRight, modifier = Modifier.weight(1f)) {
        Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("+90°", color = InkPrimary)
      }
      OutlinedButton(onClick = onFlipHorizontal, modifier = Modifier.weight(1f)) {
        Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Flip", color = InkPrimary)
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedButton(onClick = onPickNewPhoto, modifier = Modifier.weight(1f)) {
        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Replace Photo", color = CyanAccent)
      }
      OutlinedButton(onClick = onResetAll, modifier = Modifier.weight(1f)) {
        Text("Reset Edits", color = CoralAccent)
      }
    }
  }
}

@Composable
private fun TextOverlayControls(
  state: PhotoEditState,
  onUpdate: (Boolean, (PhotoEditState) -> PhotoEditState) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text("Photo Caption Stamp", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
    OutlinedTextField(
      value = state.overlayText,
      onValueChange = { txt -> onUpdate(false) { it.copy(overlayText = txt) } },
      label = { Text("Caption text") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      listOf(0xFFFFFFFFL, 0xFFFF2E63L, 0xFF2EE6D6L, 0xFFFACC15L, 0xFF34C759L).forEach { hex ->
        Box(
          modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Color(hex))
            .border(2.dp, if (state.textColorHex == hex) CyanAccent else StudioBorder, CircleShape)
            .clickable { onUpdate(true) { it.copy(textColorHex = hex) } },
        )
      }
    }
    PhotoSliderRow("Vertical Position", state.textPositionY, 0.15f..0.90f, "${(state.textPositionY * 100).toInt()}%") { v ->
      onUpdate(false) { it.copy(textPositionY = v) }
    }
  }
}

@Composable
private fun PhotoTabButton(
  icon: ImageVector,
  label: String,
  selected: Boolean,
  accentColor: Color = CyanAccent,
  onClick: () -> Unit,
) {
  Column(
    modifier = Modifier
      .clip(RoundedCornerShape(10.dp))
      .background(if (selected) StudioSurfaceElevated else Color.Transparent)
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = if (selected) accentColor else InkSecondary,
      modifier = Modifier.size(20.dp),
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = label,
      fontSize = 10.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color = if (selected) accentColor else InkSecondary,
    )
  }
}

@Composable
private fun CheckerboardBackdrop(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val cell = 14.dp.toPx()
    val cols = (size.width / cell).toInt() + 1
    val rows = (size.height / cell).toInt() + 1
    val light = Color(0xFF232734)
    val dark = Color(0xFF171A24)
    for (r in 0 until rows) {
      for (c in 0 until cols) {
        drawRect(
          color = if ((r + c) % 2 == 0) light else dark,
          topLeft = Offset(c * cell, r * cell),
          size = Size(cell, cell),
        )
      }
    }
  }
}
