package com.example.editor.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.editor.model.AspectRatioOption
import com.example.editor.model.ClipKind
import com.example.editor.model.ExportResolution
import com.example.editor.model.ExportState
import com.example.editor.model.TimelineClip
import com.example.editor.model.ToolCategory
import com.example.editor.model.VideoFilterPreset
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DangerRed
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.SubtitleEmerald
import com.example.ui.theme.TimecodeTextStyle

enum class EditorSheet {
  NONE,
  RATIO,
  RESOLUTION,
  SPEED,
  VOLUME,
  FILTER,
  TEXT_EDITOR,
  STICKER_PICKER,
  EFFECT_PICKER,
  COLOR_CANVAS,
  HELP,
}

@Composable
fun EditorToolDock(
  selectedClip: TimelineClip?,
  activeTool: ToolCategory,
  onClearSelection: () -> Unit,
  onToolClick: (ToolCategory) -> Unit,
  onSplit: () -> Unit,
  onDuplicate: () -> Unit,
  onDelete: () -> Unit,
  onRotate: () -> Unit,
  onFlip: () -> Unit,
  onOpenSpeed: () -> Unit,
  onOpenVolume: () -> Unit,
  onOpenFilter: () -> Unit,
  onOpenTextEdit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .background(StudioObsidian)
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(vertical = 8.dp),
  ) {
    AnimatedContent(
      targetState = selectedClip != null,
      label = "dockMode",
    ) { hasSelection ->
      if (hasSelection && selectedClip != null) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onClearSelection,
            modifier = Modifier
              .size(44.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(StudioSurfaceElevated)
              .testTag("dock_back_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back to root tools",
              tint = InkPrimary,
            )
          }

          DockActionButton(
            icon = Icons.Default.ContentCut,
            label = "Split",
            onClick = onSplit,
            testTag = "tool_split_btn",
          )

          if (selectedClip.kind == ClipKind.VIDEO || selectedClip.kind == ClipKind.AUDIO) {
            DockActionButton(
              icon = Icons.Default.Speed,
              label = "Speed",
              onClick = onOpenSpeed,
              testTag = "tool_speed_btn",
            )
            DockActionButton(
              icon = Icons.AutoMirrored.Filled.VolumeUp,
              label = "Volume",
              onClick = onOpenVolume,
              testTag = "tool_volume_btn",
            )
          }

          if (selectedClip.kind == ClipKind.VIDEO || selectedClip.kind == ClipKind.IMAGE) {
            DockActionButton(
              icon = Icons.Default.Tune,
              label = "Filters",
              onClick = onOpenFilter,
              testTag = "tool_filter_btn",
            )
            DockActionButton(
              icon = Icons.Default.RotateRight,
              label = "Rotate",
              onClick = onRotate,
              testTag = "tool_rotate_btn",
            )
            DockActionButton(
              icon = Icons.Default.Flip,
              label = "Flip",
              onClick = onFlip,
              testTag = "tool_flip_btn",
            )
          }

          if (selectedClip.kind == ClipKind.TEXT) {
            DockActionButton(
              icon = Icons.Default.Style,
              label = "Edit Text",
              onClick = onOpenTextEdit,
              testTag = "tool_edit_text_btn",
            )
          }

          DockActionButton(
            icon = Icons.Default.ContentCopy,
            label = "Duplicate",
            onClick = onDuplicate,
            testTag = "tool_duplicate_btn",
          )
          DockActionButton(
            icon = Icons.Default.Delete,
            label = "Delete",
            tint = DangerRed,
            onClick = onDelete,
            testTag = "tool_delete_btn",
          )
        }
      } else {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DockActionButton(
            icon = Icons.Default.ContentCut,
            label = "Edit",
            isActive = activeTool == ToolCategory.EDIT,
            onClick = { onToolClick(ToolCategory.EDIT) },
            testTag = "root_tool_edit",
          )
          DockActionButton(
            icon = Icons.Default.AspectRatio,
            label = "Ratio",
            isActive = activeTool == ToolCategory.RATIO,
            onClick = { onToolClick(ToolCategory.RATIO) },
            testTag = "root_tool_ratio",
          )
          DockActionButton(
            icon = Icons.Default.Layers,
            label = "Overlay",
            isActive = activeTool == ToolCategory.OVERLAY,
            onClick = { onToolClick(ToolCategory.OVERLAY) },
            testTag = "root_tool_overlay",
          )
          DockActionButton(
            icon = Icons.Default.AutoAwesome,
            label = "Effect",
            isActive = activeTool == ToolCategory.EFFECT,
            onClick = { onToolClick(ToolCategory.EFFECT) },
            testTag = "root_tool_effect",
          )
          DockActionButton(
            icon = Icons.Default.MusicNote,
            label = "Audio",
            isActive = activeTool == ToolCategory.AUDIO,
            onClick = { onToolClick(ToolCategory.AUDIO) },
            testTag = "root_tool_audio",
          )
          DockActionButton(
            icon = Icons.Default.Title,
            label = "Subtitle",
            isActive = activeTool == ToolCategory.SUBTITLE,
            onClick = { onToolClick(ToolCategory.SUBTITLE) },
            testTag = "root_tool_subtitle",
          )
          DockActionButton(
            icon = Icons.Default.Mood,
            label = "Sticker",
            isActive = activeTool == ToolCategory.STICKER,
            onClick = { onToolClick(ToolCategory.STICKER) },
            testTag = "root_tool_sticker",
          )
        }
      }
    }
  }
}

@Composable
private fun DockActionButton(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  testTag: String,
  tint: Color = InkPrimary,
  isActive: Boolean = false,
) {
  Column(
    modifier = Modifier
      .width(62.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(if (isActive) StudioSurfaceElevated else Color.Transparent)
      .clickable(onClick = onClick)
      .padding(vertical = 6.dp)
      .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = if (isActive) CyanAccent else tint,
      modifier = Modifier.size(21.dp),
    )
    Spacer(modifier = Modifier.height(3.dp))
    Text(
      text = label,
      fontSize = 11.sp,
      fontWeight = FontWeight.Medium,
      color = if (isActive) CyanAccent else InkSecondary,
      maxLines = 1,
    )
  }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorModalSheets(
  activeSheet: EditorSheet,
  currentRatio: AspectRatioOption,
  currentResolution: ExportResolution,
  currentFps: Int,
  selectedClip: TimelineClip?,
  onDismiss: () -> Unit,
  onSelectRatio: (AspectRatioOption) -> Unit,
  onSelectResolution: (ExportResolution, Int) -> Unit,
  onUpdateSpeed: (Float) -> Unit,
  onUpdateVolume: (Float, Long, Long) -> Unit,
  onSelectFilter: (VideoFilterPreset) -> Unit,
  onAddEffectClip: (VideoFilterPreset) -> Unit,
  onConfirmText: (text: String, colorHex: Long, bgHex: Long, sizeSp: Float) -> Unit,
  onAddSticker: (symbol: String, label: String) -> Unit,
  onAddColorCanvas: (label: String, topColor: Int, bottomColor: Int) -> Unit,
) {
  if (activeSheet == EditorSheet.NONE) return

  if (activeSheet == EditorSheet.HELP) {
    AlertDialog(
      onDismissRequest = onDismiss,
      containerColor = StudioSurfaceElevated,
      title = { Text("CutFrame Timeline Gestures", fontWeight = FontWeight.Bold, color = InkPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("• Slide Timeline: Drag horizontally anywhere on the ruler or tracks for smooth scrubbing.", fontSize = 13.sp, color = InkSecondary)
          Text("• Pinch Zoom / Frame Mode: Pinch with two fingers (or tap + / -) to expand into frame-by-frame ticks.", fontSize = 13.sp, color = InkSecondary)
          Text("• Expand & Contract Clips: Tap any clip to reveal white trim handles, then drag left or right.", fontSize = 13.sp, color = InkSecondary)
          Text("• Reposition Clips: Long-press and drag any clip horizontally along its track.", fontSize = 13.sp, color = InkSecondary)
          Text("• Multi-Track Layering: Add unlimited video overlay tracks and audio tracks from Overlay / Audio tools.", fontSize = 13.sp, color = InkSecondary)
        }
      },
      confirmButton = {
        TextButton(onClick = onDismiss) { Text("Got it", color = CoralAccent) }
      },
    )
    return
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = StudioSurface,
    contentColor = InkPrimary,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
    ) {
      when (activeSheet) {
        EditorSheet.RATIO -> {
          Text("Canvas Aspect Ratio", fontSize = 16.sp, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(14.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AspectRatioOption.entries.forEach { ratio ->
              val selected = ratio == currentRatio
              FilterChip(
                selected = selected,
                onClick = {
                  onSelectRatio(ratio)
                  onDismiss()
                },
                label = { Text(ratio.label, fontWeight = FontWeight.SemiBold) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = CoralAccent,
                  selectedLabelColor = InkPrimary,
                ),
              )
            }
          }
        }

        EditorSheet.RESOLUTION -> {
          var fpsChoice by remember(currentFps) { mutableStateOf(currentFps) }
          var resChoice by remember(currentResolution) { mutableStateOf(currentResolution) }
          Text("Export Quality", fontSize = 16.sp, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(12.dp))
          Text("Resolution", fontSize = 12.sp, color = InkSecondary)
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExportResolution.entries.forEach { res ->
              FilterChip(
                selected = res == resChoice,
                onClick = { resChoice = res },
                label = { Text(res.label) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = CoralAccent,
                  selectedLabelColor = InkPrimary,
                ),
              )
            }
          }
          Spacer(modifier = Modifier.height(12.dp))
          Text("Frame Rate", fontSize = 12.sp, color = InkSecondary)
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(24, 30, 60).forEach { fps ->
              FilterChip(
                selected = fps == fpsChoice,
                onClick = { fpsChoice = fps },
                label = { Text("$fps FPS") },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = CyanAccent,
                  selectedLabelColor = StudioObsidian,
                ),
              )
            }
          }
          Spacer(modifier = Modifier.height(16.dp))
          Button(
            onClick = {
              onSelectResolution(resChoice, fpsChoice)
              onDismiss()
            },
            colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Apply Settings", fontWeight = FontWeight.SemiBold)
          }
        }

        EditorSheet.SPEED -> {
          var speed by remember(selectedClip?.id) {
            mutableFloatStateOf(selectedClip?.speed ?: 1.0f)
          }
          val rampPresets = listOf(
            0.5f to "Slow Mo 0.5x",
            0.75f to "Hero 0.75x",
            1.0f to "Normal 1.0x",
            1.5f to "Montage 1.5x",
            2.0f to "Bullet 2.0x",
            3.0f to "Hyper 3.0x",
          )
          Text("Speed Ramp & Playback Speed", fontSize = 16.sp, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "${String.format("%.2f", speed)}x",
            style = TimecodeTextStyle.copy(fontSize = 24.sp),
            color = CyanAccent,
          )
          Slider(
            value = speed,
            onValueChange = {
              speed = it
              onUpdateSpeed(it)
            },
            valueRange = 0.25f..4.0f,
            colors = SliderDefaults.colors(thumbColor = CyanAccent, activeTrackColor = CyanAccent),
          )
          Spacer(modifier = Modifier.height(6.dp))
          LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.height(104.dp),
          ) {
            items(rampPresets) { (preset, title) ->
              val isSelected = kotlin.math.abs(speed - preset) < 0.05f
              FilterChip(
                selected = isSelected,
                onClick = {
                  speed = preset
                  onUpdateSpeed(preset)
                },
                label = { Text(title, fontSize = 11.sp, maxLines = 1) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = CyanAccent,
                  selectedLabelColor = StudioObsidian,
                ),
              )
            }
          }
        }

        EditorSheet.VOLUME -> {
          var volume by remember(selectedClip?.id) {
            mutableFloatStateOf(selectedClip?.volume ?: 1.0f)
          }
          var fadeInMs by remember(selectedClip?.id) {
            mutableLongStateOf(selectedClip?.fadeInMs ?: 0L)
          }
          var fadeOutMs by remember(selectedClip?.id) {
            mutableLongStateOf(selectedClip?.fadeOutMs ?: 0L)
          }
          Text("Clip Volume & Fades", fontSize = 16.sp, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Volume: ${(volume * 100).toInt()}%",
            style = TimecodeTextStyle.copy(fontSize = 14.sp),
            color = CyanAccent,
          )
          Slider(
            value = volume,
            onValueChange = {
              volume = it
              onUpdateVolume(it, fadeInMs, fadeOutMs)
            },
            valueRange = 0f..2.0f,
          )
          Text(
            text = "Fade In: ${String.format("%.1fs", fadeInMs / 1000f)}",
            style = TimecodeTextStyle.copy(fontSize = 12.sp),
            color = InkSecondary,
          )
          Slider(
            value = fadeInMs.toFloat(),
            onValueChange = {
              fadeInMs = it.toLong()
              onUpdateVolume(volume, fadeInMs, fadeOutMs)
            },
            valueRange = 0f..3000f,
          )
          Text(
            text = "Fade Out: ${String.format("%.1fs", fadeOutMs / 1000f)}",
            style = TimecodeTextStyle.copy(fontSize = 12.sp),
            color = InkSecondary,
          )
          Slider(
            value = fadeOutMs.toFloat(),
            onValueChange = {
              fadeOutMs = it.toLong()
              onUpdateVolume(volume, fadeInMs, fadeOutMs)
            },
            valueRange = 0f..3000f,
          )
        }

        EditorSheet.FILTER, EditorSheet.EFFECT_PICKER -> {
          val isEffectTrack = activeSheet == EditorSheet.EFFECT_PICKER
          Text(
            text = if (isEffectTrack) "Add Effect Clip" else "Clip Color Filter",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.height(12.dp))
          LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.height(210.dp),
          ) {
            items(VideoFilterPreset.entries) { preset ->
              val isSelected = !isEffectTrack && selectedClip?.filterPreset == preset
              Box(
                modifier = Modifier
                  .height(58.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(if (isSelected) CoralAccent.copy(alpha = 0.25f) else StudioSurfaceElevated)
                  .border(
                    1.dp,
                    if (isSelected) CoralAccent else StudioBorder,
                    RoundedCornerShape(12.dp),
                  )
                  .clickable {
                    if (isEffectTrack) onAddEffectClip(preset) else onSelectFilter(preset)
                    onDismiss()
                  },
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = preset.displayName,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = InkPrimary,
                )
              }
            }
          }
        }

        EditorSheet.TEXT_EDITOR -> {
          var textValue by remember(selectedClip?.id) {
            mutableStateOf(selectedClip?.textContent ?: "")
          }
          var selectedColor by remember(selectedClip?.id) {
            mutableLongStateOf(selectedClip?.textColorHex ?: 0xFFFFFFFF)
          }
          var selectedBg by remember(selectedClip?.id) {
            mutableLongStateOf(selectedClip?.textBgHex ?: 0x99090A0F)
          }
          var fontSize by remember(selectedClip?.id) {
            mutableFloatStateOf(selectedClip?.textFontSizeSp ?: 24f)
          }

          Text("Subtitle / Text Overlay", fontSize = 16.sp, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedTextField(
            value = textValue,
            onValueChange = { textValue = it },
            label = { Text("Enter text") },
            singleLine = false,
            maxLines = 3,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("text_overlay_input"),
          )
          Spacer(modifier = Modifier.height(12.dp))
          Text("Text Color", fontSize = 12.sp, color = InkSecondary)
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(0xFFFFFFFFL, 0xFFFF2E63L, 0xFF2EE6D6L, 0xFFFACC15L, 0xFF34C759L).forEach { hex ->
              Box(
                modifier = Modifier
                  .size(28.dp)
                  .clip(CircleShape)
                  .background(Color(hex))
                  .border(
                    2.dp,
                    if (selectedColor == hex) CyanAccent else StudioBorder,
                    CircleShape,
                  )
                  .clickable { selectedColor = hex },
              )
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          Text("Pill Backdrop", fontSize = 12.sp, color = InkSecondary)
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(0x00000000L, 0x99090A0FL, 0xCCFF2E63L, 0xCC34C759L, 0xCC1E293BL).forEach { hex ->
              Box(
                modifier = Modifier
                  .size(28.dp)
                  .clip(CircleShape)
                  .background(if (hex == 0L) StudioSurfaceElevated else Color(hex))
                  .border(
                    2.dp,
                    if (selectedBg == hex) CyanAccent else StudioBorder,
                    CircleShape,
                  )
                  .clickable { selectedBg = hex },
              )
            }
          }
          Spacer(modifier = Modifier.height(14.dp))
          Button(
            onClick = {
              if (textValue.isNotBlank()) {
                onConfirmText(textValue, selectedColor, selectedBg, fontSize)
                onDismiss()
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = SubtitleEmerald),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("confirm_text_overlay_btn"),
          ) {
            Text("Apply Text", color = StudioObsidian, fontWeight = FontWeight.Bold)
          }
        }

        EditorSheet.STICKER_PICKER -> {
          val stickers = listOf(
            "🔥" to "Fire",
            "✨" to "Sparkle",
            "🎬" to "Clapper",
            "⚡" to "Flash",
            "🎧" to "Beats",
            "🚀" to "Launch",
            "💎" to "Gem",
            "❤️" to "Heart",
            "⭐" to "Star",
            "🎯" to "Focus",
            "🌊" to "Wave",
            "🎉" to "Party",
          )
          Text("Add Sticker Overlay", fontSize = 16.sp, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(12.dp))
          LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.height(210.dp),
          ) {
            items(stickers) { (symbol, label) ->
              Column(
                modifier = Modifier
                  .clip(RoundedCornerShape(12.dp))
                  .background(StudioSurfaceElevated)
                  .clickable {
                    onAddSticker(symbol, label)
                    onDismiss()
                  }
                  .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(text = symbol, fontSize = 26.sp)
                Text(text = label, fontSize = 10.sp, color = InkSecondary)
              }
            }
          }
        }

        EditorSheet.COLOR_CANVAS -> {
          val palettes = listOf(
            Triple("Obsidian Ink", 0xFF0F172A.toInt(), 0xFF020617.toInt()),
            Triple("Coral Sunset", 0xFFFF2E63.toInt(), 0xFF7C3AED.toInt()),
            Triple("Cyber Cyan", 0xFF0EA5E9.toInt(), 0xFF14B8A6.toInt()),
            Triple("Emerald Dusk", 0xFF10B981.toInt(), 0xFF064E3B.toInt()),
            Triple("Amber Gold", 0xFFF59E0B.toInt(), 0xFFB45309.toInt()),
            Triple("Pure White", 0xFFF8FAFC.toInt(), 0xFFE2E8F0.toInt()),
          )
          Text("Create Color Canvas Clip", fontSize = 16.sp, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(10.dp))
          LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.height(190.dp),
          ) {
            items(palettes) { (label, c1, c2) ->
              Column(
                modifier = Modifier
                  .clip(RoundedCornerShape(12.dp))
                  .background(StudioSurfaceElevated)
                  .clickable {
                    onAddColorCanvas(label, c1, c2)
                    onDismiss()
                  }
                  .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Brush.linearGradient(listOf(Color(c1), Color(c2)))),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = label, fontSize = 11.sp, color = InkPrimary)
              }
            }
          }
        }

        EditorSheet.NONE, EditorSheet.HELP -> Unit
      }
    }
  }
}

@Composable
fun ExportProgressDialog(
  exportState: ExportState,
  onCancel: () -> Unit,
  onDismiss: () -> Unit,
) {
  if (exportState is ExportState.Idle) return
  val context = LocalContext.current

  AlertDialog(
    onDismissRequest = {
      if (exportState !is ExportState.Exporting) onDismiss()
    },
    containerColor = StudioSurfaceElevated,
    title = {
      Text(
        text = when (exportState) {
          is ExportState.Exporting -> "Exporting Video..."
          is ExportState.Completed -> "Export Complete"
          is ExportState.Failed -> "Export Error"
          ExportState.Idle -> ""
        },
        fontWeight = FontWeight.Bold,
        color = InkPrimary,
      )
    },
    text = {
      when (exportState) {
        is ExportState.Exporting -> {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
              text = "Hardware encoding with Media3 Transformer (${exportState.progressPercent}%)",
              fontSize = 13.sp,
              color = InkSecondary,
            )
            LinearProgressIndicator(
              progress = { exportState.progressPercent / 100f },
              color = CoralAccent,
              trackColor = StudioBorder,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }

        is ExportState.Completed -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Default.CheckCircle,
              contentDescription = null,
              tint = SubtitleEmerald,
              modifier = Modifier.size(28.dp),
            )
            Column {
              Text(exportState.fileName, fontWeight = FontWeight.SemiBold, color = InkPrimary)
              Text("Saved to Movies/CutFrame", fontSize = 12.sp, color = InkSecondary)
            }
          }
        }

        is ExportState.Failed -> {
          Text(exportState.message, fontSize = 13.sp, color = DangerRed)
        }

        ExportState.Idle -> Unit
      }
    },
    confirmButton = {
      when (exportState) {
        is ExportState.Exporting -> {
          TextButton(onClick = onCancel) { Text("Cancel", color = DangerRed) }
        }
        is ExportState.Completed -> {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                  type = "video/mp4"
                  putExtra(Intent.EXTRA_STREAM, Uri.parse(exportState.outputUri))
                  addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching {
                  context.startActivity(Intent.createChooser(shareIntent, "Share Video"))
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
              onClick = onDismiss,
              colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
            ) {
              Text("Done")
            }
          }
        }
        is ExportState.Failed -> {
          Button(onClick = onDismiss) { Text("Close") }
        }
        ExportState.Idle -> Unit
      }
    },
  )
}
