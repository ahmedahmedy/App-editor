package com.example.photo

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Title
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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
import kotlin.math.roundToInt

private class HorizontalSplitShape(
  private val startFraction: Float,
  private val endFraction: Float,
) : Shape {
  override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
    val rect = Rect(
      left = size.width * startFraction.coerceIn(0f, 1f),
      top = 0f,
      right = size.width * endFraction.coerceIn(0f, 1f),
      bottom = size.height,
    )
    return Outline.Rectangle(rect)
  }
}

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

  val editState by viewModel.editState.collectAsStateWithLifecycle()
  val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
  val previewImage by viewModel.previewImage.collectAsStateWithLifecycle()
  val originalImage by viewModel.originalImage.collectAsStateWithLifecycle()
  val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
  val isAiProcessing by viewModel.isAiProcessing.collectAsStateWithLifecycle()
  val saveState by viewModel.saveState.collectAsStateWithLifecycle()
  val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
  val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()

  var splitFraction by remember { mutableFloatStateOf(0.28f) }

  val launchSafely: (() -> Unit) -> Unit = { block ->
    runCatching(block).onFailure {
      Toast.makeText(context, "Action not supported on this device", Toast.LENGTH_SHORT).show()
    }
  }

  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      viewModel.replacePhoto(uri)
    }
  }

  BackHandler {
    if (activeTab != null) {
      viewModel.closeToolTray()
    } else {
      onNavigateBack()
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF050507)),
  ) {
    // Minimalist Top Bar matching reference screenshot: [X]   Result   [White Download Circle]
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(Color(0xFF050507))
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
      Row(
        modifier = Modifier.align(Alignment.CenterStart),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onNavigateBack,
          modifier = Modifier
            .size(40.dp)
            .testTag("photo_back_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Close",
            tint = InkPrimary,
            modifier = Modifier.size(22.dp),
          )
        }
        if (canUndo || canRedo) {
          IconButton(
            onClick = viewModel::undo,
            enabled = canUndo,
            modifier = Modifier.size(34.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Undo,
              contentDescription = "Undo",
              tint = if (canUndo) InkPrimary else InkMuted.copy(alpha = 0.3f),
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(
            onClick = viewModel::redo,
            enabled = canRedo,
            modifier = Modifier.size(34.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Redo,
              contentDescription = "Redo",
              tint = if (canRedo) InkPrimary else InkMuted.copy(alpha = 0.3f),
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      Text(
        text = "Result",
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = InkPrimary,
        modifier = Modifier.align(Alignment.Center),
      )

      Row(
        modifier = Modifier.align(Alignment.CenterEnd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        IconButton(
          onClick = { viewModel.sendToVideoEditor(onOpenVideoProject) },
          enabled = previewImage != null && !isLoading,
          modifier = Modifier
            .size(36.dp)
            .testTag("photo_to_video_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.MovieCreation,
            contentDescription = "Send to Video Editor",
            tint = CyanAccent,
            modifier = Modifier.size(20.dp),
          )
        }

        // White circular download button matching screenshot
        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (previewImage != null) Color.White else Color.White.copy(alpha = 0.35f))
            .clickable(enabled = previewImage != null && saveState !is PhotoSaveState.Saving) {
              viewModel.saveToGallery()
            }
            .testTag("photo_save_btn"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.Download,
            contentDescription = "Save Photo",
            tint = Color(0xFF0A0B0F),
            modifier = Modifier.size(21.dp),
          )
        }
      }
    }

    // Center Full-Bleed Before/After Split Preview Stage
    BoxWithConstraints(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .background(Color(0xFF090A0F)),
    ) {
      val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
      val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
      val density = LocalDensity.current

      if (editState.isTransparentCutout) {
        CheckerboardBackdrop(modifier = Modifier.fillMaxSize())
      }

      val afterBmp = previewImage
      val beforeBmp = originalImage
      val canSplitCompare = beforeBmp != null &&
        afterBmp != null &&
        beforeBmp.width == afterBmp.width &&
        beforeBmp.height == afterBmp.height

      if (afterBmp != null) {
        if (canSplitCompare && beforeBmp != null) {
          // Left: Before (Original)
          Image(
            bitmap = beforeBmp,
            contentDescription = "Before original photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxSize()
              .clip(HorizontalSplitShape(0f, splitFraction)),
          )
          // Right: After (Processed)
          Image(
            bitmap = afterBmp,
            contentDescription = "After enhanced photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxSize()
              .clip(HorizontalSplitShape(splitFraction, 1f)),
          )

          // Interactive Horizontal Split Scrubber Layer
          Box(
            modifier = Modifier
              .fillMaxSize()
              .pointerInput(Unit) {
                detectTapGestures { offset ->
                  splitFraction = (offset.x / widthPx).coerceIn(0.04f, 0.96f)
                }
              }
              .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                  change.consume()
                  splitFraction = (splitFraction + dragAmount / widthPx).coerceIn(0.04f, 0.96f)
                }
              },
          ) {
            val dividerX = (widthPx * splitFraction).roundToInt()

            // Crisp 1.5dp Vertical Divider Line
            Box(
              modifier = Modifier
                .offset { IntOffset(dividerX - 1, 0) }
                .width(1.5.dp)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.92f)),
            )

            // White Circular Drag Handle with < > arrows matching screenshot
            val handleSizePx = with(density) { 34.dp.roundToPx() }
            val handleY = (heightPx * 0.78f).roundToInt() - handleSizePx / 2
            Box(
              modifier = Modifier
                .offset { IntOffset(dividerX - handleSizePx / 2, handleY) }
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, Color(0x33000000), CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              SplitHandleArrowsGraphic(modifier = Modifier.size(18.dp))
            }
          }

          // Top-left "Before" Pill & Top-right "After" Pill
          Surface(
            color = Color(0x9911131B),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(12.dp),
          ) {
            Text(
              text = "Before",
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            )
          }

          Surface(
            color = Color(0x9911131B),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(12.dp),
          ) {
            Text(
              text = "After",
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            )
          }
        } else {
          // Transformed / Rotated image view
          Image(
            bitmap = afterBmp,
            contentDescription = "Edited photo preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
          )
        }
      } else if (!isLoading) {
        Column(
          modifier = Modifier.align(Alignment.Center),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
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
              launchSafely {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
              }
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
            .background(Color(0xAA050508)),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Color.White)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = if (isAiProcessing) "AI Segmenting Subject..." else "Loading Photo...",
              color = InkPrimary,
              fontSize = 13.sp,
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }

      // Floating Contextual Tool Adjustment Tray (above bottom bar when a tool is tapped)
      androidx.compose.animation.AnimatedVisibility(
        visible = activeTab != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = Modifier.align(Alignment.BottomCenter),
      ) {
        activeTab?.let { tab ->
          ToolAdjustmentTray(
            tab = tab,
            state = editState,
            isProcessing = isAiProcessing,
            onClose = viewModel::closeToolTray,
            onToggleEnabled = { viewModel.toggleToolEnabled(tab) },
            onUpdate = { record, fn -> viewModel.updateState(record, fn) },
            onRunAiCutout = { viewModel.runAiCutout(BgReplaceMode.TRANSPARENT) },
            onPickNewPhoto = {
              launchSafely {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
              }
            },
            onResetAll = viewModel::resetAllEdits,
          )
        }
      }
    }

    // Bottom Black Style & Mode Bar matching reference screenshot
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(Color(0xFF050507))
        .windowInsetsPadding(WindowInsets.navigationBars)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.Top,
    ) {
      StyleToolButton(
        label = PhotoEditorTab.BG_BLUR.label,
        isEnabled = editState.bgBlurEnabled,
        isSelected = activeTab == PhotoEditorTab.BG_BLUR,
        testTag = "photo_tool_bg_blur",
        onClick = { viewModel.onToolSelected(PhotoEditorTab.BG_BLUR) },
      ) {
        BgBlurStyleIcon()
      }

      StyleToolButton(
        label = PhotoEditorTab.COLORS.label,
        isEnabled = editState.colorsEnabled,
        isSelected = activeTab == PhotoEditorTab.COLORS,
        testTag = "photo_tool_colors",
        onClick = { viewModel.onToolSelected(PhotoEditorTab.COLORS) },
      ) {
        ColorsStyleIcon()
      }

      StyleToolButton(
        label = PhotoEditorTab.BG_ENHANCER.label,
        isEnabled = editState.bgEnhancerEnabled,
        isSelected = activeTab == PhotoEditorTab.BG_ENHANCER,
        testTag = "photo_tool_bg_enhancer",
        onClick = { viewModel.onToolSelected(PhotoEditorTab.BG_ENHANCER) },
      ) {
        BgEnhancerStyleIcon()
      }

      StyleToolButton(
        label = PhotoEditorTab.FACE_RETOUCH.label,
        isEnabled = editState.faceRetouchEnabled,
        isSelected = activeTab == PhotoEditorTab.FACE_RETOUCH,
        testTag = "photo_tool_face_retouch",
        onClick = { viewModel.onToolSelected(PhotoEditorTab.FACE_RETOUCH) },
      ) {
        FaceRetouchStyleIcon()
      }

      StyleToolButton(
        label = PhotoEditorTab.ENHANCE.label,
        isEnabled = editState.enhanceEnabled,
        isSelected = activeTab == PhotoEditorTab.ENHANCE,
        testTag = "photo_tool_enhance",
        onClick = { viewModel.onToolSelected(PhotoEditorTab.ENHANCE) },
      ) {
        Icon(
          imageVector = Icons.Default.AutoFixHigh,
          contentDescription = "Enhance",
          tint = Color.White,
          modifier = Modifier.size(26.dp),
        )
      }

      StyleToolButton(
        label = PhotoEditorTab.TRANSFORM.label,
        isEnabled = editState.rotationDegrees != 0f || editState.flipHorizontal,
        isSelected = activeTab == PhotoEditorTab.TRANSFORM,
        testTag = "photo_tool_transform",
        onClick = { viewModel.onToolSelected(PhotoEditorTab.TRANSFORM) },
      ) {
        Icon(
          imageVector = Icons.Default.RotateRight,
          contentDescription = "Transform",
          tint = Color.White,
          modifier = Modifier.size(26.dp),
        )
      }

      StyleToolButton(
        label = PhotoEditorTab.TEXT.label,
        isEnabled = editState.overlayText.isNotBlank(),
        isSelected = activeTab == PhotoEditorTab.TEXT,
        testTag = "photo_tool_text",
        onClick = { viewModel.onToolSelected(PhotoEditorTab.TEXT) },
      ) {
        Icon(
          imageVector = Icons.Default.Title,
          contentDescription = "Text",
          tint = Color.White,
          modifier = Modifier.size(26.dp),
        )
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
                runCatching {
                  context.startActivity(Intent.createChooser(share, "Share Photo"))
                }.onFailure {
                  Toast.makeText(context, "No sharing app available", Toast.LENGTH_SHORT).show()
                }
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
private fun StyleToolButton(
  label: String,
  isEnabled: Boolean,
  isSelected: Boolean,
  testTag: String,
  onClick: () -> Unit,
  iconContent: @Composable () -> Unit,
) {
  Column(
    modifier = Modifier
      .width(74.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(if (isSelected) Color(0xFF1B1E29) else Color.Transparent)
      .clickable(onClick = onClick)
      .padding(vertical = 6.dp, horizontal = 4.dp)
      .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier = Modifier.size(40.dp),
      contentAlignment = Alignment.Center,
    ) {
      iconContent()
      if (isEnabled) {
        Box(
          modifier = Modifier
            .align(Alignment.TopStart)
            .size(14.dp)
            .clip(CircleShape)
            .background(Color.White),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.Check,
            contentDescription = "Active",
            tint = Color(0xFF050507),
            modifier = Modifier.size(10.dp),
          )
        }
      }
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = label,
      fontSize = 11.sp,
      lineHeight = 13.sp,
      fontWeight = if (isSelected || isEnabled) FontWeight.SemiBold else FontWeight.Normal,
      color = if (isSelected || isEnabled) Color.White else InkSecondary,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun ToolAdjustmentTray(
  tab: PhotoEditorTab,
  state: PhotoEditState,
  isProcessing: Boolean,
  onClose: () -> Unit,
  onToggleEnabled: () -> Unit,
  onUpdate: (Boolean, (PhotoEditState) -> PhotoEditState) -> Unit,
  onRunAiCutout: () -> Unit,
  onPickNewPhoto: () -> Unit,
  onResetAll: () -> Unit,
) {
  val isToggleable = tab in listOf(
    PhotoEditorTab.BG_BLUR,
    PhotoEditorTab.COLORS,
    PhotoEditorTab.BG_ENHANCER,
    PhotoEditorTab.FACE_RETOUCH,
    PhotoEditorTab.ENHANCE,
  )
  val currentEnabled = when (tab) {
    PhotoEditorTab.BG_BLUR -> state.bgBlurEnabled
    PhotoEditorTab.COLORS -> state.colorsEnabled
    PhotoEditorTab.BG_ENHANCER -> state.bgEnhancerEnabled
    PhotoEditorTab.FACE_RETOUCH -> state.faceRetouchEnabled
    PhotoEditorTab.ENHANCE -> state.enhanceEnabled
    else -> true
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(Color(0xEE10121A), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
      .border(1.dp, StudioBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
      .padding(horizontal = 16.dp, vertical = 12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = tab.label.replace('\n', ' '),
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = InkPrimary,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (isToggleable) {
          Switch(
            checked = currentEnabled,
            onCheckedChange = { onToggleEnabled() },
            colors = SwitchDefaults.colors(
              checkedThumbColor = Color(0xFF050507),
              checkedTrackColor = Color.White,
            ),
          )
        }
        IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
          Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = "Collapse panel",
            tint = InkSecondary,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    when (tab) {
      PhotoEditorTab.BG_BLUR -> {
        PhotoSliderRow(
          label = "Bokeh Blur Intensity",
          value = state.bgBlurStrength,
          range = 0f..1f,
          display = "${(state.bgBlurStrength * 100).toInt()}%",
        ) { v ->
          onUpdate(false) { it.copy(bgBlurEnabled = true, bgBlurStrength = v) }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(0.25f to "Subtle", 0.50f to "Portrait", 0.75f to "Bokeh", 1.0f to "Max").forEach { (preset, title) ->
            FilterChip(
              selected = kotlin.math.abs(state.bgBlurStrength - preset) < 0.08f,
              onClick = { onUpdate(true) { it.copy(bgBlurEnabled = true, bgBlurStrength = preset) } },
              label = { Text(title, fontSize = 12.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = Color.White,
                selectedLabelColor = Color(0xFF050507),
              ),
            )
          }
        }
      }

      PhotoEditorTab.COLORS -> {
        Column(
          modifier = Modifier
            .height(185.dp)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterPresetStrip(
            selected = state.filterPreset,
            onSelect = { preset ->
              onUpdate(true) { it.copy(colorsEnabled = true, filterPreset = preset) }
            },
          )
          PhotoSliderRow("Saturation", state.saturation, 0f..1.8f, "${(state.saturation * 100).toInt()}%") { v ->
            onUpdate(false) { it.copy(colorsEnabled = true, saturation = v) }
          }
          PhotoSliderRow("Warmth", state.warmth, -0.35f..0.35f, "${(state.warmth * 100).toInt()}") { v ->
            onUpdate(false) { it.copy(colorsEnabled = true, warmth = v) }
          }
          PhotoSliderRow("Contrast", state.contrast, 0.6f..1.6f, "${(state.contrast * 100).toInt()}%") { v ->
            onUpdate(false) { it.copy(colorsEnabled = true, contrast = v) }
          }
          PhotoSliderRow("Brightness", state.brightness, -0.35f..0.35f, "${(state.brightness * 100).toInt()}") { v ->
            onUpdate(false) { it.copy(colorsEnabled = true, brightness = v) }
          }
        }
      }

      PhotoEditorTab.BG_ENHANCER -> {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          PhotoSliderRow(
            label = "Background Pop & Clarity",
            value = state.bgEnhanceBoost,
            range = 0f..1f,
            display = "${(state.bgEnhanceBoost * 100).toInt()}%",
          ) { v ->
            onUpdate(false) { it.copy(bgEnhancerEnabled = true, bgMode = BgReplaceMode.KEEP_ORIGINAL, bgEnhanceBoost = v) }
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            BgReplaceMode.entries.forEach { mode ->
              FilterChip(
                selected = state.bgEnhancerEnabled && state.bgMode == mode,
                onClick = {
                  if (mode == BgReplaceMode.TRANSPARENT) {
                    onRunAiCutout()
                  } else {
                    onUpdate(true) { it.copy(bgEnhancerEnabled = true, bgMode = mode) }
                  }
                },
                enabled = !isProcessing,
                label = { Text(mode.displayName, fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = Color.White,
                  selectedLabelColor = Color(0xFF050507),
                ),
              )
            }
          }
        }
      }

      PhotoEditorTab.FACE_RETOUCH -> {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          PhotoSliderRow("Skin Smooth", state.skinSmooth, 0f..1f, "${(state.skinSmooth * 100).toInt()}%") { v ->
            onUpdate(false) { it.copy(faceRetouchEnabled = true, skinSmooth = v) }
          }
          PhotoSliderRow("Face Glow & Lift", state.faceBrighten, 0f..1f, "${(state.faceBrighten * 100).toInt()}%") { v ->
            onUpdate(false) { it.copy(faceRetouchEnabled = true, faceBrighten = v) }
          }
        }
      }

      PhotoEditorTab.ENHANCE -> {
        PhotoSliderRow(
          label = "HD Detail & Auto Enhance",
          value = state.enhanceStrength,
          range = 0f..1f,
          display = "${(state.enhanceStrength * 100).toInt()}%",
        ) { v ->
          onUpdate(false) { it.copy(enhanceEnabled = true, enhanceStrength = v) }
        }
      }

      PhotoEditorTab.TRANSFORM -> {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { onUpdate(true) { it.copy(rotationDegrees = (it.rotationDegrees + 270f) % 360f) } },
              modifier = Modifier.weight(1f),
            ) { Text("-90°", color = InkPrimary) }
            OutlinedButton(
              onClick = { onUpdate(true) { it.copy(rotationDegrees = (it.rotationDegrees + 90f) % 360f) } },
              modifier = Modifier.weight(1f),
            ) { Text("+90°", color = InkPrimary) }
            OutlinedButton(
              onClick = { onUpdate(true) { it.copy(flipHorizontal = !it.flipHorizontal) } },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Flip", color = InkPrimary)
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPickNewPhoto, modifier = Modifier.weight(1f)) {
              Text("Replace Photo", color = CyanAccent)
            }
            OutlinedButton(onClick = onResetAll, modifier = Modifier.weight(1f)) {
              Text("Reset All", color = CoralAccent)
            }
          }
        }
      }

      PhotoEditorTab.TEXT -> {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                  .size(26.dp)
                  .clip(CircleShape)
                  .background(Color(hex))
                  .border(2.dp, if (state.textColorHex == hex) CyanAccent else StudioBorder, CircleShape)
                  .clickable { onUpdate(true) { it.copy(textColorHex = hex) } },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FilterPresetStrip(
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
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    PhotoFilterPreset.entries.forEach { preset ->
      val isSel = preset == selected
      val colors = swatches[preset] ?: listOf(Color.Gray, Color.DarkGray)
      Column(
        modifier = Modifier
          .width(70.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (isSel) Color.White.copy(alpha = 0.14f) else StudioSurface)
          .border(1.5.dp, if (isSel) Color.White else StudioBorder, RoundedCornerShape(10.dp))
          .clickable { onSelect(preset) }
          .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(colors)),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = preset.displayName,
          fontSize = 10.sp,
          color = InkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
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
      Text(display, style = TimecodeTextStyle.copy(fontSize = 11.sp), color = Color.White)
    }
    Slider(
      value = value,
      onValueChange = onChange,
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = Color.White,
        inactiveTrackColor = StudioBorder,
      ),
      modifier = Modifier.height(30.dp),
    )
  }
}

@Composable
private fun SplitHandleArrowsGraphic(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val color = Color(0xFF0A0B0F)
    val leftArrow = Path().apply {
      moveTo(w * 0.36f, cy - 4.dp.toPx())
      lineTo(w * 0.16f, cy)
      lineTo(w * 0.36f, cy + 4.dp.toPx())
      close()
    }
    val rightArrow = Path().apply {
      moveTo(w * 0.64f, cy - 4.dp.toPx())
      lineTo(w * 0.84f, cy)
      lineTo(w * 0.64f, cy + 4.dp.toPx())
      close()
    }
    drawPath(leftArrow, color)
    drawPath(rightArrow, color)
  }
}

@Composable
private fun BgBlurStyleIcon() {
  Canvas(modifier = Modifier.size(26.dp)) {
    val stroke = 1.7.dp.toPx()
    val w = size.width
    val h = size.height
    // Frame box
    drawRoundRect(
      color = Color.White,
      topLeft = Offset(w * 0.16f, h * 0.22f),
      size = Size(w * 0.56f, h * 0.62f),
      cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
      style = Stroke(width = stroke),
    )
    // Dotted blur accents on top-right
    val dotR = 1.2.dp.toPx()
    val cols = listOf(0.55f, 0.72f, 0.88f)
    val rows = listOf(0.14f, 0.30f, 0.46f)
    for (r in rows) {
      for (c in cols) {
        drawCircle(Color.White, radius = dotR, center = Offset(w * c, h * r))
      }
    }
  }
}

@Composable
private fun ColorsStyleIcon() {
  Canvas(modifier = Modifier.size(26.dp)) {
    val stroke = 1.7.dp.toPx()
    val r = size.minDimension * 0.23f
    val cx = size.width / 2f
    val cy = size.height / 2f
    drawCircle(Color.White, radius = r, center = Offset(cx, cy - r * 0.52f), style = Stroke(stroke))
    drawCircle(Color.White, radius = r, center = Offset(cx - r * 0.55f, cy + r * 0.45f), style = Stroke(stroke))
    drawCircle(Color.White, radius = r, center = Offset(cx + r * 0.55f, cy + r * 0.45f), style = Stroke(stroke))
  }
}

@Composable
private fun BgEnhancerStyleIcon() {
  Canvas(modifier = Modifier.size(26.dp)) {
    val stroke = 1.7.dp.toPx()
    val w = size.width
    val h = size.height
    drawRoundRect(
      color = Color.White,
      topLeft = Offset(w * 0.18f, h * 0.18f),
      size = Size(w * 0.64f, h * 0.64f),
      cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
      style = Stroke(stroke),
    )
    drawCircle(
      color = Color.White,
      radius = w * 0.12f,
      center = Offset(w * 0.48f, h * 0.48f),
      style = Stroke(stroke),
    )
    drawCircle(
      color = Color.White,
      radius = 1.6.dp.toPx(),
      center = Offset(w * 0.66f, h * 0.32f),
    )
  }
}

@Composable
private fun FaceRetouchStyleIcon() {
  Canvas(modifier = Modifier.size(26.dp)) {
    val stroke = 1.7.dp.toPx()
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    drawCircle(Color.White, radius = w * 0.34f, center = Offset(cx, cy), style = Stroke(stroke))
    // Eyes
    drawCircle(Color.White, radius = 1.4.dp.toPx(), center = Offset(cx - w * 0.12f, cy - h * 0.04f))
    drawCircle(Color.White, radius = 1.4.dp.toPx(), center = Offset(cx + w * 0.12f, cy - h * 0.04f))
    // Smile arc
    drawArc(
      color = Color.White,
      startAngle = 20f,
      sweepAngle = 140f,
      useCenter = false,
      topLeft = Offset(cx - w * 0.14f, cy + h * 0.02f),
      size = Size(w * 0.28f, h * 0.18f),
      style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    // Top-right sparkle
    drawCircle(Color.White, radius = 1.6.dp.toPx(), center = Offset(w * 0.80f, h * 0.24f))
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
