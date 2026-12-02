package com.example.editor.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.editor.model.AspectRatioOption
import com.example.editor.model.EditorTool
import com.example.editor.model.FxStyle
import com.example.editor.model.TimelineClip
import com.example.editor.model.VideoFilterPreset
import com.example.editor.model.formatPreciseTimecode
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TimecodeTextStyle
import kotlin.math.abs
import kotlin.math.roundToLong

private enum class AdjustParam(val label: String) {
  BRIGHTNESS("Brightness"),
  CONTRAST("Contrast"),
  SATURATION("Saturation"),
  EXPOSURE("Exposure"),
  TEMPERATURE("Temp"),
  HIGHLIGHTS("Highlights"),
  SHADOWS("Shadows"),
}

@Composable
fun TrimInlinePanel(
  clip: TimelineClip?,
  fps: Int,
  frameDurationMs: Long,
  onUpdateClip: (recordUndo: Boolean, (TimelineClip) -> TimelineClip) -> Unit,
) {
  if (clip == null) {
    EmptyClipHint("Select a clip on the timeline to trim its start or end.")
    return
  }
  val maxSourceMs = if (clip.isResizableBeyondSource) {
    maxOf(60_000L, clip.trimEndMs)
  } else {
    clip.sourceDurationMs.coerceAtLeast(300L)
  }
  val minSpanSource = maxOf(100L, (frameDurationMs * clip.speed).roundToLong())
  val stepMs = (frameDurationMs * clip.speed).roundToLong().coerceAtLeast(16L)

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "In: ${formatPreciseTimecode(clip.trimStartMs, fps)}",
        style = TimecodeTextStyle.copy(fontSize = 11.sp),
        color = CyanAccent,
      )
      Text(
        text = "Span: ${String.format("%.2fs", clip.effectiveDurationMs / 1000f)}",
        style = TimecodeTextStyle.copy(fontSize = 11.sp),
        color = InkPrimary,
      )
      Text(
        text = "Out: ${formatPreciseTimecode(clip.trimEndMs, fps)}",
        style = TimecodeTextStyle.copy(fontSize = 11.sp),
        color = CoralAccent,
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      NudgeButton("-1F", "trim_start_minus_btn") {
        onUpdateClip(true) { c ->
          c.copy(trimStartMs = (c.trimStartMs - stepMs).coerceAtLeast(0L))
        }
      }
      Slider(
        value = clip.trimStartMs.toFloat(),
        onValueChange = { raw ->
          val newStart = raw.toLong().coerceIn(0L, (clip.trimEndMs - minSpanSource).coerceAtLeast(0L))
          onUpdateClip(false) { c -> c.copy(trimStartMs = newStart) }
        },
        valueRange = 0f..maxSourceMs.toFloat(),
        colors = SliderDefaults.colors(thumbColor = CyanAccent, activeTrackColor = CyanAccent),
        modifier = Modifier.weight(1f),
      )
      NudgeButton("+1F", "trim_start_plus_btn") {
        onUpdateClip(true) { c ->
          val maxStart = (c.trimEndMs - minSpanSource).coerceAtLeast(0L)
          c.copy(trimStartMs = (c.trimStartMs + stepMs).coerceAtMost(maxStart))
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      NudgeButton("-1F", "trim_end_minus_btn") {
        onUpdateClip(true) { c ->
          val minEnd = (c.trimStartMs + minSpanSource).coerceAtMost(maxSourceMs)
          c.copy(trimEndMs = (c.trimEndMs - stepMs).coerceAtLeast(minEnd))
        }
      }
      Slider(
        value = clip.trimEndMs.toFloat().coerceIn(0f, maxSourceMs.toFloat()),
        onValueChange = { raw ->
          val minEnd = (clip.trimStartMs + minSpanSource).coerceAtMost(maxSourceMs)
          val newEnd = raw.toLong().coerceIn(minEnd, maxSourceMs)
          onUpdateClip(false) { c -> c.copy(trimEndMs = newEnd) }
        },
        valueRange = 0f..maxSourceMs.toFloat(),
        colors = SliderDefaults.colors(thumbColor = CoralAccent, activeTrackColor = CoralAccent),
        modifier = Modifier.weight(1f),
      )
      NudgeButton("+1F", "trim_end_plus_btn") {
        onUpdateClip(true) { c ->
          c.copy(trimEndMs = (c.trimEndMs + stepMs).coerceAtMost(maxSourceMs))
        }
      }
    }
  }
}

@Composable
fun CropInlinePanel(
  clip: TimelineClip?,
  onUpdateClip: (recordUndo: Boolean, (TimelineClip) -> TimelineClip) -> Unit,
) {
  if (clip == null) {
    EmptyClipHint("Select a video or image clip to crop.")
    return
  }
  val cropPresets = listOf(
    "Free" to listOf(0f, 0f, 1f, 1f),
    "16:9" to listOf(0f, 0.16f, 1f, 0.84f),
    "9:16" to listOf(0.22f, 0f, 0.78f, 1f),
    "1:1" to listOf(0.12f, 0.12f, 0.88f, 0.88f),
    "4:5" to listOf(0.16f, 0.08f, 0.84f, 0.92f),
    "Tight" to listOf(0.18f, 0.18f, 0.82f, 0.82f),
  )
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      cropPresets.forEach { (label, rect) ->
        val selected = abs(clip.cropLeft - rect[0]) < 0.02f &&
          abs(clip.cropTop - rect[1]) < 0.02f &&
          abs(clip.cropRight - rect[2]) < 0.02f &&
          abs(clip.cropBottom - rect[3]) < 0.02f
        FilterChip(
          selected = selected,
          onClick = {
            onUpdateClip(true) {
              it.copy(cropLeft = rect[0], cropTop = rect[1], cropRight = rect[2], cropBottom = rect[3])
            }
          },
          label = { Text(label, fontSize = 11.sp) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = CyanAccent,
            selectedLabelColor = StudioObsidian,
          ),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      LabeledMiniSlider(
        label = "Left ${(clip.cropLeft * 100).toInt()}%",
        value = clip.cropLeft,
        range = 0f..(clip.cropRight - 0.15f).coerceAtLeast(0.05f),
        onChange = { v -> onUpdateClip(false) { it.copy(cropLeft = v) } },
        modifier = Modifier.weight(1f),
      )
      LabeledMiniSlider(
        label = "Right ${((1f - clip.cropRight) * 100).toInt()}%",
        value = clip.cropRight,
        range = (clip.cropLeft + 0.15f).coerceAtMost(0.95f)..1f,
        onChange = { v -> onUpdateClip(false) { it.copy(cropRight = v) } },
        modifier = Modifier.weight(1f),
      )
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      LabeledMiniSlider(
        label = "Top ${(clip.cropTop * 100).toInt()}%",
        value = clip.cropTop,
        range = 0f..(clip.cropBottom - 0.15f).coerceAtLeast(0.05f),
        onChange = { v -> onUpdateClip(false) { it.copy(cropTop = v) } },
        modifier = Modifier.weight(1f),
      )
      LabeledMiniSlider(
        label = "Bottom ${((1f - clip.cropBottom) * 100).toInt()}%",
        value = clip.cropBottom,
        range = (clip.cropTop + 0.15f).coerceAtMost(0.95f)..1f,
        onChange = { v -> onUpdateClip(false) { it.copy(cropBottom = v) } },
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
fun RotateFlipInlinePanel(
  clip: TimelineClip?,
  onUpdateClip: (recordUndo: Boolean, (TimelineClip) -> TimelineClip) -> Unit,
) {
  if (clip == null) {
    EmptyClipHint("Select a clip to rotate or flip.")
    return
  }
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = {
          onUpdateClip(true) { it.copy(rotationDegrees = (it.rotationDegrees - 90f + 360f) % 360f) }
        },
        modifier = Modifier
          .weight(1f)
          .testTag("rotate_left_btn"),
      ) {
        Icon(Icons.Default.RotateLeft, contentDescription = null, modifier = Modifier.size(16.dp))
        Text(" -90°", fontSize = 11.sp)
      }
      OutlinedButton(
        onClick = {
          onUpdateClip(true) { it.copy(rotationDegrees = (it.rotationDegrees + 90f) % 360f) }
        },
        modifier = Modifier
          .weight(1f)
          .testTag("rotate_right_btn"),
      ) {
        Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
        Text(" +90°", fontSize = 11.sp)
      }
      OutlinedButton(
        onClick = { onUpdateClip(true) { it.copy(flipHorizontal = !it.flipHorizontal) } },
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = if (clip.flipHorizontal) CyanAccent.copy(alpha = 0.2f) else androidx.compose.ui.graphics.Color.Transparent,
        ),
        modifier = Modifier
          .weight(1f)
          .testTag("flip_h_btn"),
      ) {
        Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
        Text(" Flip H", fontSize = 11.sp)
      }
      OutlinedButton(
        onClick = { onUpdateClip(true) { it.copy(flipVertical = !it.flipVertical) } },
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = if (clip.flipVertical) CoralAccent.copy(alpha = 0.2f) else androidx.compose.ui.graphics.Color.Transparent,
        ),
        modifier = Modifier
          .weight(1f)
          .testTag("flip_v_btn"),
      ) {
        Text("Flip V", fontSize = 11.sp)
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Angle ${clip.rotationDegrees.toInt()}°",
        style = TimecodeTextStyle.copy(fontSize = 11.sp),
        color = CyanAccent,
      )
      Slider(
        value = clip.rotationDegrees,
        onValueChange = { deg -> onUpdateClip(false) { it.copy(rotationDegrees = deg) } },
        valueRange = 0f..360f,
        colors = SliderDefaults.colors(thumbColor = CyanAccent, activeTrackColor = CyanAccent),
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
fun SpeedInlinePanel(
  clip: TimelineClip?,
  onUpdateClip: (recordUndo: Boolean, (TimelineClip) -> TimelineClip) -> Unit,
) {
  if (clip == null) {
    EmptyClipHint("Select a video or audio clip to change speed.")
    return
  }
  val presets = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f)
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "${String.format("%.2f", clip.speed)}x",
        style = TimecodeTextStyle.copy(fontSize = 16.sp),
        color = CyanAccent,
      )
      Text(
        text = "Duration: ${String.format("%.2fs", clip.effectiveDurationMs / 1000f)}",
        style = TimecodeTextStyle.copy(fontSize = 11.sp),
        color = InkSecondary,
      )
    }
    Slider(
      value = clip.speed,
      onValueChange = { spd -> onUpdateClip(false) { it.copy(speed = spd) } },
      valueRange = 0.25f..4.0f,
      colors = SliderDefaults.colors(thumbColor = CyanAccent, activeTrackColor = CyanAccent),
    )
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      presets.forEach { preset ->
        FilterChip(
          selected = abs(clip.speed - preset) < 0.04f,
          onClick = { onUpdateClip(true) { it.copy(speed = preset) } },
          label = { Text("${preset}x", fontSize = 11.sp) },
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
fun VolumeAndFadeInlinePanel(
  clip: TimelineClip?,
  onUpdateClip: (recordUndo: Boolean, (TimelineClip) -> TimelineClip) -> Unit,
) {
  if (clip == null) {
    EmptyClipHint("Select a video or audio clip to edit volume and fades.")
    return
  }
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        onClick = { onUpdateClip(true) { it.copy(isMuted = !it.isMuted) } },
        color = if (clip.isMuted) CoralAccent.copy(alpha = 0.22f) else StudioSurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.testTag("clip_mute_toggle_btn"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = if (clip.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = "Mute clip",
            tint = if (clip.isMuted) CoralAccent else InkPrimary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = if (clip.isMuted) "Muted" else "${(clip.volume * 100).toInt()}%",
            style = TimecodeTextStyle.copy(fontSize = 11.sp),
            color = if (clip.isMuted) CoralAccent else CyanAccent,
          )
        }
      }
      Slider(
        value = clip.volume,
        onValueChange = { v -> onUpdateClip(false) { it.copy(volume = v, isMuted = false) } },
        valueRange = 0f..2.0f,
        colors = SliderDefaults.colors(thumbColor = CyanAccent, activeTrackColor = CyanAccent),
        modifier = Modifier.weight(1f),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      LabeledMiniSlider(
        label = "Fade In ${String.format("%.1fs", clip.fadeInMs / 1000f)}",
        value = clip.fadeInMs.toFloat(),
        range = 0f..5000f,
        onChange = { ms -> onUpdateClip(false) { it.copy(fadeInMs = ms.toLong()) } },
        modifier = Modifier.weight(1f),
      )
      LabeledMiniSlider(
        label = "Fade Out ${String.format("%.1fs", clip.fadeOutMs / 1000f)}",
        value = clip.fadeOutMs.toFloat(),
        range = 0f..5000f,
        onChange = { ms -> onUpdateClip(false) { it.copy(fadeOutMs = ms.toLong()) } },
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
fun RatioInlinePanel(
  currentRatio: AspectRatioOption,
  onSelectRatio: (AspectRatioOption) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    AspectRatioOption.entries.forEach { ratio ->
      FilterChip(
        selected = ratio == currentRatio,
        onClick = { onSelectRatio(ratio) },
        label = { Text(ratio.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
        colors = FilterChipDefaults.filterChipColors(
          selectedContainerColor = CoralAccent,
          selectedLabelColor = InkPrimary,
        ),
      )
    }
  }
}

@Composable
fun FiltersInlinePanel(
  clip: TimelineClip?,
  onSelectFilter: (VideoFilterPreset) -> Unit,
) {
  if (clip == null) {
    EmptyClipHint("Select a video or image clip to apply color filters.")
    return
  }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    VideoFilterPreset.entries.forEach { preset ->
      val selected = clip.filterPreset == preset
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(10.dp))
          .background(if (selected) CoralAccent.copy(alpha = 0.25f) else StudioSurfaceElevated)
          .border(1.dp, if (selected) CoralAccent else StudioBorder, RoundedCornerShape(10.dp))
          .clickable { onSelectFilter(preset) }
          .padding(horizontal = 14.dp, vertical = 10.dp)
          .testTag("filter_preset_${preset.name.lowercase()}"),
      ) {
        Text(
          text = preset.displayName,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          color = if (selected) InkPrimary else InkSecondary,
        )
      }
    }
  }
}

@Composable
fun AdjustInlinePanel(
  clip: TimelineClip?,
  onUpdateClip: (recordUndo: Boolean, (TimelineClip) -> TimelineClip) -> Unit,
) {
  if (clip == null) {
    EmptyClipHint("Select a video or image clip to adjust color.")
    return
  }
  var activeParam by remember { mutableStateOf(AdjustParam.BRIGHTNESS) }
  val currentVal = when (activeParam) {
    AdjustParam.BRIGHTNESS -> clip.brightness
    AdjustParam.CONTRAST -> clip.contrast
    AdjustParam.SATURATION -> clip.saturation
    AdjustParam.EXPOSURE -> clip.exposure
    AdjustParam.TEMPERATURE -> clip.temperature
    AdjustParam.HIGHLIGHTS -> clip.highlights
    AdjustParam.SHADOWS -> clip.shadows
  }

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      AdjustParam.entries.forEach { param ->
        FilterChip(
          selected = param == activeParam,
          onClick = { activeParam = param },
          label = { Text(param.label, fontSize = 11.sp) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = CyanAccent,
            selectedLabelColor = StudioObsidian,
          ),
        )
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "${activeParam.label}: ${String.format("%+.0f", currentVal * 100f)}",
        style = TimecodeTextStyle.copy(fontSize = 11.sp),
        color = CyanAccent,
      )
      Slider(
        value = currentVal,
        onValueChange = { v ->
          onUpdateClip(false) { c ->
            when (activeParam) {
              AdjustParam.BRIGHTNESS -> c.copy(brightness = v)
              AdjustParam.CONTRAST -> c.copy(contrast = v)
              AdjustParam.SATURATION -> c.copy(saturation = v)
              AdjustParam.EXPOSURE -> c.copy(exposure = v)
              AdjustParam.TEMPERATURE -> c.copy(temperature = v)
              AdjustParam.HIGHLIGHTS -> c.copy(highlights = v)
              AdjustParam.SHADOWS -> c.copy(shadows = v)
            }
          }
        },
        valueRange = -1f..1f,
        colors = SliderDefaults.colors(thumbColor = CyanAccent, activeTrackColor = CyanAccent),
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
fun FxInlinePanel(
  clip: TimelineClip?,
  onUpdateClip: (recordUndo: Boolean, (TimelineClip) -> TimelineClip) -> Unit,
  onAddEffectClip: (VideoFilterPreset) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (clip != null) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FxStyle.entries.forEach { style ->
          val selected = clip.fxStyle == style
          FilterChip(
            selected = selected,
            onClick = { onUpdateClip(true) { it.copy(fxStyle = style) } },
            label = { Text(style.displayName, fontSize = 11.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = CoralAccent,
              selectedLabelColor = InkPrimary,
            ),
          )
        }
      }
      if (clip.fxStyle != FxStyle.NONE) {
        LabeledMiniSlider(
          label = "FX Intensity ${(clip.fxIntensity * 100).toInt()}%",
          value = clip.fxIntensity,
          range = 0f..1f,
          onChange = { v -> onUpdateClip(false) { it.copy(fxIntensity = v) } },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("FX Track:", fontSize = 11.sp, color = InkSecondary)
      listOf(
        VideoFilterPreset.FLASH_LIGHT,
        VideoFilterPreset.VHS_RETRO,
        VideoFilterPreset.CINEMA_GLOW,
        VideoFilterPreset.VIVID,
      ).forEach { preset ->
        Surface(
          onClick = { onAddEffectClip(preset) },
          color = StudioSurfaceElevated,
          shape = RoundedCornerShape(10.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(13.dp))
            Text(preset.displayName, fontSize = 11.sp, color = InkPrimary)
          }
        }
      }
    }
  }
}

@Composable
fun SingleEffectSliderPanel(
  tool: EditorTool,
  clip: TimelineClip?,
  onUpdateClip: (recordUndo: Boolean, (TimelineClip) -> TimelineClip) -> Unit,
) {
  if (clip == null) {
    EmptyClipHint("Select a video or image clip to apply ${tool.label}.")
    return
  }
  val currentVal = when (tool) {
    EditorTool.BLUR -> clip.blurAmount
    EditorTool.GLITCH -> clip.glitchAmount
    EditorTool.VIGNETTE -> clip.vignetteAmount
    EditorTool.SHARPEN -> clip.sharpenAmount
    else -> 0f
  }
  val applyValue: (Float, Boolean) -> Unit = { v, undo ->
    onUpdateClip(undo) { c ->
      when (tool) {
        EditorTool.BLUR -> c.copy(blurAmount = v)
        EditorTool.GLITCH -> c.copy(glitchAmount = v)
        EditorTool.VIGNETTE -> c.copy(vignetteAmount = v)
        EditorTool.SHARPEN -> c.copy(sharpenAmount = v)
        else -> c
      }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "${tool.label} Strength: ${(currentVal * 100).toInt()}%",
        style = TimecodeTextStyle.copy(fontSize = 12.sp),
        color = CyanAccent,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(0f to "Off", 0.3f to "Low", 0.6f to "Mid", 0.9f to "Max").forEach { (lvl, lbl) ->
          FilterChip(
            selected = abs(currentVal - lvl) < 0.08f,
            onClick = { applyValue(lvl, true) },
            label = { Text(lbl, fontSize = 10.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = CyanAccent,
              selectedLabelColor = StudioObsidian,
            ),
          )
        }
      }
    }
    Slider(
      value = currentVal,
      onValueChange = { applyValue(it, false) },
      valueRange = 0f..1f,
      colors = SliderDefaults.colors(thumbColor = CyanAccent, activeTrackColor = CyanAccent),
    )
  }
}

@Composable
internal fun LabeledMiniSlider(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  onChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier) {
    Text(text = label, style = TimecodeTextStyle.copy(fontSize = 10.sp), color = InkSecondary)
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onChange,
      valueRange = range,
      colors = SliderDefaults.colors(thumbColor = CyanAccent, activeTrackColor = CyanAccent),
      modifier = Modifier.height(28.dp),
    )
  }
}

@Composable
internal fun NudgeButton(
  text: String,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    color = StudioSurfaceElevated,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier.testTag(testTag),
  ) {
    Text(
      text = text,
      fontSize = 10.sp,
      fontWeight = FontWeight.SemiBold,
      color = InkPrimary,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
    )
  }
}

@Composable
internal fun EmptyClipHint(message: String) {
  Text(
    text = message,
    fontSize = 12.sp,
    color = InkSecondary,
    modifier = Modifier.padding(vertical = 8.dp),
  )
}
