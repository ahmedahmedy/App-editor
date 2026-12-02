package com.example.editor.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.editor.media.AudioSynthesisEngine
import com.example.editor.media.BuiltInAudioItem
import com.example.editor.model.ClipAnimationType
import com.example.editor.model.ClipKind
import com.example.editor.model.TimelineClip
import com.example.editor.model.formatTimecode
import com.example.ui.theme.AudioViolet
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DangerRed
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.SubtitleEmerald
import com.example.ui.theme.TimecodeTextStyle
import kotlin.math.sin

@Composable
fun TextInlinePanel(
  selectedClip: TimelineClip?,
  onConfirmText: (text: String, colorHex: Long, bgHex: Long, sizeSp: Float) -> Unit,
  onDuplicateSelected: () -> Unit = {},
  onDeleteSelected: () -> Unit = {},
) {
  val editingExisting = selectedClip?.kind == ClipKind.TEXT
  var textValue by remember(selectedClip?.id) {
    mutableStateOf(if (editingExisting) selectedClip?.textContent.orEmpty() else "")
  }
  var selectedColor by remember(selectedClip?.id) {
    mutableLongStateOf(selectedClip?.textColorHex ?: 0xFFFFFFFFL)
  }
  var selectedBg by remember(selectedClip?.id) {
    mutableLongStateOf(selectedClip?.textBgHex ?: 0x99090A0FL)
  }
  var fontSize by remember(selectedClip?.id) {
    mutableFloatStateOf(selectedClip?.textFontSizeSp ?: 24f)
  }

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      OutlinedTextField(
        value = textValue,
        onValueChange = { textValue = it },
        placeholder = { Text("Type title or caption...", fontSize = 12.sp) },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = CyanAccent,
          unfocusedBorderColor = StudioBorder,
          focusedTextColor = InkPrimary,
          unfocusedTextColor = InkPrimary,
        ),
        modifier = Modifier
          .weight(1f)
          .testTag("inline_text_input"),
      )
      Button(
        onClick = {
          if (textValue.isNotBlank()) {
            onConfirmText(textValue, selectedColor, selectedBg, fontSize)
            if (!editingExisting) textValue = ""
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = SubtitleEmerald),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier.testTag("inline_text_apply_btn"),
      ) {
        Text(
          text = if (editingExisting) "Update" else "Add",
          color = StudioObsidian,
          fontWeight = FontWeight.Bold,
          fontSize = 12.sp,
        )
      }
      if (editingExisting) {
        Surface(
          onClick = onDuplicateSelected,
          color = StudioSurfaceElevated,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.testTag("inline_text_duplicate_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.ContentCopy,
            contentDescription = "Duplicate text",
            tint = InkPrimary,
            modifier = Modifier.padding(9.dp).size(18.dp),
          )
        }
        Surface(
          onClick = onDeleteSelected,
          color = Color(0x26FF5A5F),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.testTag("inline_text_delete_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.Delete,
            contentDescription = "Delete text",
            tint = DangerRed,
            modifier = Modifier.padding(9.dp).size(18.dp),
          )
        }
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("Ink", fontSize = 10.sp, color = InkSecondary)
      listOf(0xFFFFFFFFL, 0xFFFF2E63L, 0xFF2EE6D6L, 0xFFFACC15L, 0xFF34C759L, 0xFF000000L).forEach { hex ->
        Box(
          modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(Color(hex))
            .border(2.dp, if (selectedColor == hex) CyanAccent else StudioBorder, CircleShape)
            .clickable { selectedColor = hex },
        )
      }
      Spacer(modifier = Modifier.width(6.dp))
      Text("Pill", fontSize = 10.sp, color = InkSecondary)
      listOf(0x00000000L, 0x99090A0FL, 0xCCFF2E63L, 0xCC34C759L, 0xCC1E293BL).forEach { hex ->
        Box(
          modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (hex == 0L) StudioSurfaceElevated else Color(hex))
            .border(2.dp, if (selectedBg == hex) CyanAccent else StudioBorder, CircleShape)
            .clickable { selectedBg = hex },
        )
      }
      Spacer(modifier = Modifier.width(6.dp))
      Text("${fontSize.toInt()}sp", style = TimecodeTextStyle.copy(fontSize = 10.sp), color = CyanAccent)
      Slider(
        value = fontSize,
        onValueChange = { fontSize = it },
        valueRange = 14f..44f,
        modifier = Modifier.width(100.dp),
      )
    }
  }
}

@Composable
fun StickersInlinePanel(
  onAddSticker: (symbol: String, label: String) -> Unit,
) {
  val stickers = remember {
    listOf(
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
      "💥" to "Boom",
      "💯" to "100",
      "🎵" to "Note",
      "👑" to "Crown",
    )
  }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    stickers.forEach { (symbol, label) ->
      Column(
        modifier = Modifier
          .width(56.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(StudioSurfaceElevated)
          .clickable { onAddSticker(symbol, label) }
          .padding(vertical = 8.dp)
          .testTag("sticker_btn_$label"),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(text = symbol, fontSize = 22.sp)
        Text(text = label, fontSize = 9.sp, color = InkSecondary, maxLines = 1)
      }
    }
  }
}

@Composable
fun OverlayInlinePanel(
  selectedClip: TimelineClip?,
  onPickOverlayMedia: () -> Unit,
  onAddColorCanvasOverlay: () -> Unit,
  onUpdateClip: (recordUndo: Boolean, (TimelineClip) -> TimelineClip) -> Unit,
  onDuplicateSelected: () -> Unit = {},
  onReplaceSelected: () -> Unit = {},
  onDeleteSelected: () -> Unit = {},
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = onPickOverlayMedia,
        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent),
        modifier = Modifier
          .weight(1f)
          .testTag("overlay_pick_media_btn"),
      ) {
        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = StudioObsidian, modifier = Modifier.size(16.dp))
        Text(" Video / Photo PiP", color = StudioObsidian, fontWeight = FontWeight.Bold, fontSize = 11.sp)
      }
      OutlinedButton(
        onClick = onAddColorCanvasOverlay,
        modifier = Modifier
          .weight(1f)
          .testTag("overlay_color_canvas_btn"),
      ) {
        Icon(Icons.Default.Palette, contentDescription = null, tint = InkPrimary, modifier = Modifier.size(16.dp))
        Text(" Color Overlay", color = InkPrimary, fontSize = 11.sp)
      }
    }

    if (selectedClip != null) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        LabeledMiniSlider(
          label = "Opacity ${(selectedClip.opacity * 100).toInt()}%",
          value = selectedClip.opacity,
          range = 0.05f..1f,
          onChange = { v -> onUpdateClip(false) { it.copy(opacity = v) } },
          modifier = Modifier.weight(1f),
        )
        LabeledMiniSlider(
          label = "Scale ${String.format("%.2fx", selectedClip.scale)}",
          value = selectedClip.scale,
          range = 0.2f..2.0f,
          onChange = { v -> onUpdateClip(false) { it.copy(scale = v) } },
          modifier = Modifier.weight(1f),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onDuplicateSelected,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          modifier = Modifier
            .weight(1f)
            .testTag("overlay_duplicate_btn"),
        ) {
          Icon(Icons.Default.ContentCopy, contentDescription = null, tint = InkPrimary, modifier = Modifier.size(14.dp))
          Text(" Duplicate", fontSize = 11.sp, color = InkPrimary)
        }
        if (selectedClip.kind == ClipKind.IMAGE || selectedClip.kind == ClipKind.VIDEO) {
          OutlinedButton(
            onClick = onReplaceSelected,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier
              .weight(1f)
              .testTag("overlay_replace_btn"),
          ) {
            Icon(Icons.Default.FindReplace, contentDescription = null, tint = InkPrimary, modifier = Modifier.size(14.dp))
            Text(" Replace", fontSize = 11.sp, color = InkPrimary)
          }
        }
        OutlinedButton(
          onClick = onDeleteSelected,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          modifier = Modifier
            .weight(1f)
            .testTag("overlay_delete_btn"),
        ) {
          Icon(Icons.Default.Delete, contentDescription = null, tint = DangerRed, modifier = Modifier.size(14.dp))
          Text(" Delete", fontSize = 11.sp, color = DangerRed)
        }
      }
    }
  }
}

@Composable
fun AnimationInlinePanel(
  clip: TimelineClip?,
  onUpdateClip: (recordUndo: Boolean, (TimelineClip) -> TimelineClip) -> Unit,
) {
  if (clip == null) {
    EmptyClipHint("Select any visual, text, or sticker clip to animate.")
    return
  }
  var tabIdx by remember { mutableIntStateOf(0) } // 0 = In, 1 = Out, 2 = Combo
  val tabTypes = when (tabIdx) {
    0, 1 -> listOf(
      ClipAnimationType.NONE,
      ClipAnimationType.FADE,
      ClipAnimationType.SLIDE_UP,
      ClipAnimationType.SLIDE_DOWN,
      ClipAnimationType.SLIDE_LEFT,
      ClipAnimationType.SLIDE_RIGHT,
      ClipAnimationType.ZOOM_IN,
      ClipAnimationType.ZOOM_OUT,
      ClipAnimationType.SPIN,
    )
    else -> listOf(
      ClipAnimationType.NONE,
      ClipAnimationType.PULSE,
      ClipAnimationType.BOUNCE,
      ClipAnimationType.SHAKE,
      ClipAnimationType.SPIN,
    )
  }

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("Entrance", "Exit", "Combo").forEachIndexed { idx, title ->
        FilterChip(
          selected = tabIdx == idx,
          onClick = { tabIdx = idx },
          label = { Text(title, fontSize = 11.sp) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = CoralAccent,
            selectedLabelColor = InkPrimary,
          ),
        )
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      tabTypes.forEach { animType ->
        val isSelected = when (tabIdx) {
          0 -> clip.animIn == animType
          1 -> clip.animOut == animType
          else -> clip.animCombo == animType
        }
        FilterChip(
          selected = isSelected,
          onClick = {
            onUpdateClip(true) { c ->
              when (tabIdx) {
                0 -> c.copy(animIn = animType)
                1 -> c.copy(animOut = animType)
                else -> c.copy(animCombo = animType)
              }
            }
          },
          label = { Text(animType.displayName, fontSize = 11.sp) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = CyanAccent,
            selectedLabelColor = StudioObsidian,
          ),
        )
      }
    }

    if (tabIdx != 2) {
      val durMs = if (tabIdx == 0) clip.animInDurationMs else clip.animOutDurationMs
      LabeledMiniSlider(
        label = "Duration ${String.format("%.2fs", durMs / 1000f)}",
        value = durMs.toFloat(),
        range = 200f..2000f,
        onChange = { ms ->
          onUpdateClip(false) { c ->
            if (tabIdx == 0) c.copy(animInDurationMs = ms.toLong())
            else c.copy(animOutDurationMs = ms.toLong())
          }
        },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
fun ChromaKeyInlinePanel(
  clip: TimelineClip?,
  onUpdateClip: (recordUndo: Boolean, (TimelineClip) -> TimelineClip) -> Unit,
) {
  if (clip == null || (clip.kind != ClipKind.VIDEO && clip.kind != ClipKind.IMAGE)) {
    EmptyClipHint("Select a video or image overlay clip to key out a background color.")
    return
  }
  val swatchColors = listOf(
    0xFF00CC44L to "Green",
    0xFF0066FFL to "Blue",
    0xFFFF2244L to "Red",
    0xFF00DDD8L to "Cyan",
    0xFF101010L to "Black",
    0xFFF5F5F5L to "White",
  )

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("Enable Key", fontSize = 12.sp, color = InkPrimary, fontWeight = FontWeight.SemiBold)
        Switch(
          checked = clip.chromaKeyEnabled,
          onCheckedChange = { enabled ->
            onUpdateClip(true) { it.copy(chromaKeyEnabled = enabled) }
          },
          colors = SwitchDefaults.colors(checkedThumbColor = StudioObsidian, checkedTrackColor = CyanAccent),
          modifier = Modifier.testTag("chroma_enable_switch"),
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        swatchColors.forEach { (hex, name) ->
          val active = clip.chromaKeyColorHex == hex
          Box(
            modifier = Modifier
              .size(24.dp)
              .clip(CircleShape)
              .background(Color(hex))
              .border(2.dp, if (active) CyanAccent else StudioBorder, CircleShape)
              .clickable {
                onUpdateClip(true) { it.copy(chromaKeyEnabled = true, chromaKeyColorHex = hex) }
              }
              .testTag("chroma_color_$name"),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      LabeledMiniSlider(
        label = "Sensitivity ${(clip.chromaKeySensitivity * 100).toInt()}%",
        value = clip.chromaKeySensitivity,
        range = 0.05f..0.75f,
        onChange = { v -> onUpdateClip(false) { it.copy(chromaKeyEnabled = true, chromaKeySensitivity = v) } },
        modifier = Modifier.weight(1f),
      )
      LabeledMiniSlider(
        label = "Shadow Softness ${(clip.chromaKeySmoothness * 100).toInt()}%",
        value = clip.chromaKeySmoothness,
        range = 0.02f..0.45f,
        onChange = { v -> onUpdateClip(false) { it.copy(chromaKeyEnabled = true, chromaKeySmoothness = v) } },
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
fun MusicInlinePanel(
  onAddBuiltInMusic: (BuiltInAudioItem) -> Unit,
  onPickDeviceAudio: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        onClick = onPickDeviceAudio,
        color = AudioViolet.copy(alpha = 0.25f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
          .border(1.dp, AudioViolet, RoundedCornerShape(10.dp))
          .testTag("music_device_picker_btn"),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = InkPrimary, modifier = Modifier.size(18.dp))
          Text("From Device", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InkPrimary)
          Text("MP3 / M4A", fontSize = 9.sp, color = InkSecondary)
        }
      }

      AudioSynthesisEngine.musicTracks.forEach { item ->
        Column(
          modifier = Modifier
            .width(124.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
            .clickable { onAddBuiltInMusic(item) }
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("builtin_audio_${item.id}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = item.title,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = InkPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(text = item.durationLabel, fontSize = 9.sp, color = CyanAccent)
          }
          Text(
            text = item.subtitle,
            fontSize = 9.sp,
            color = InkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
fun SoundEffectsInlinePanel(
  onAddBuiltInSfx: (BuiltInAudioItem) -> Unit,
  onPickDeviceSfx: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Surface(
      onClick = onPickDeviceSfx,
      color = CyanAccent.copy(alpha = 0.16f),
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier
        .border(1.dp, CyanAccent, RoundedCornerShape(10.dp))
        .testTag("sfx_device_picker_btn"),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(Icons.Default.AudioFile, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
        Text("Custom SFX", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CyanAccent)
        Text("Pick file", fontSize = 9.sp, color = InkSecondary)
      }
    }

    AudioSynthesisEngine.soundEffects.forEach { sfx ->
      Column(
        modifier = Modifier
          .width(96.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(StudioSurfaceElevated)
          .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
          .clickable { onAddBuiltInSfx(sfx) }
          .padding(horizontal = 8.dp, vertical = 8.dp)
          .testTag("builtin_sfx_${sfx.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = CoralAccent, modifier = Modifier.size(16.dp))
        Text(sfx.title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary, maxLines = 1)
        Text(sfx.durationLabel, fontSize = 9.sp, color = InkSecondary)
      }
    }
  }
}

@Composable
fun VoiceoverInlinePanel(
  isRecording: Boolean,
  elapsedMs: Long,
  amplitude: Float,
  onStartRecording: () -> Unit,
  onStopAndSave: () -> Unit,
  onCancelRecording: () -> Unit,
) {
  val context = LocalContext.current
  var permissionDenied by remember { mutableStateOf(false) }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      permissionDenied = false
      onStartRecording()
    } else {
      permissionDenied = true
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (permissionDenied) {
      Text(
        text = "Microphone permission is required to record voiceover.",
        fontSize = 11.sp,
        color = DangerRed,
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(
          modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(if (isRecording) CoralAccent else InkSecondary),
        )
        Text(
          text = if (isRecording) "Recording ${formatTimecode(elapsedMs)}" else "Tap mic to record at playhead",
          style = TimecodeTextStyle.copy(fontSize = 12.sp),
          color = if (isRecording) CoralAccent else InkPrimary,
        )
      }

      // Live VU bar visualizer
      Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        for (i in 0 until 12) {
          val wave = if (isRecording) {
            (amplitude * (0.55f + 0.45f * sin(i * 0.9f + elapsedMs * 0.015f))).coerceIn(0.15f, 1f)
          } else {
            0.15f
          }
          Box(
            modifier = Modifier
              .width(3.dp)
              .height((22f * wave).dp)
              .clip(RoundedCornerShape(2.dp))
              .background(if (isRecording) CoralAccent else StudioBorder),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (isRecording) {
        OutlinedButton(
          onClick = onCancelRecording,
          modifier = Modifier
            .weight(1f)
            .testTag("voiceover_discard_btn"),
        ) {
          Text("Discard", fontSize = 12.sp, color = InkSecondary)
        }
        Button(
          onClick = onStopAndSave,
          colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
          modifier = Modifier
            .weight(1.4f)
            .testTag("voiceover_stop_btn"),
        ) {
          Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
          Text(" Stop & Save", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
      } else {
        Button(
          onClick = {
            val granted = ContextCompat.checkSelfPermission(
              context,
              Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
              permissionDenied = false
              onStartRecording()
            } else {
              permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("voiceover_record_btn"),
        ) {
          Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(17.dp))
          Text(" Start Voiceover Recording", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
fun AudioSyncInlinePanel(
  selectedClip: TimelineClip?,
  frameDurationMs: Long,
  onSnapToPlayhead: () -> Unit,
  onAlignToMainClip: () -> Unit,
  onAutoBeatSync: () -> Unit,
  onNudgeAudio: (Long) -> Unit,
) {
  if (selectedClip == null || selectedClip.kind != ClipKind.AUDIO) {
    EmptyClipHint("Select an audio track clip to synchronize with video.")
    return
  }
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Button(
        onClick = onSnapToPlayhead,
        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        modifier = Modifier.testTag("sync_playhead_btn"),
      ) {
        Icon(Icons.Default.CenterFocusStrong, contentDescription = null, tint = StudioObsidian, modifier = Modifier.size(14.dp))
        Text(" Snap Playhead", fontSize = 11.sp, color = StudioObsidian, fontWeight = FontWeight.Bold)
      }
      OutlinedButton(
        onClick = onAlignToMainClip,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        modifier = Modifier.testTag("sync_main_clip_btn"),
      ) {
        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
        Text(" Align Video", fontSize = 11.sp)
      }
      OutlinedButton(
        onClick = onAutoBeatSync,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        modifier = Modifier.testTag("sync_beat_peak_btn"),
      ) {
        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = CoralAccent, modifier = Modifier.size(14.dp))
        Text(" Beat Peak Sync", fontSize = 11.sp)
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "Start: ${formatTimecode(selectedClip.timelineStartMs)}",
        style = TimecodeTextStyle.copy(fontSize = 11.sp),
        color = CyanAccent,
        modifier = Modifier.weight(1f),
      )
      NudgeButton("-100ms", "audio_nudge_m100") { onNudgeAudio(-100L) }
      NudgeButton("-1F", "audio_nudge_m1f") { onNudgeAudio(-frameDurationMs) }
      NudgeButton("+1F", "audio_nudge_p1f") { onNudgeAudio(frameDurationMs) }
      NudgeButton("+100ms", "audio_nudge_p100") { onNudgeAudio(100L) }
    }
  }
}
