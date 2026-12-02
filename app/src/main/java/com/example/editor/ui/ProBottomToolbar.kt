package com.example.editor.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Details
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.Filter
import androidx.compose.material.icons.outlined.FilterCenterFocus
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vignette
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.editor.model.ClipKind
import com.example.editor.model.EditorSelection
import com.example.editor.model.EditorTool
import com.example.editor.model.TimelineClip
import com.example.editor.model.TrackType
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.DangerRed
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary

private val VnToolbarBg = Color(0xFF121316)
private val VnQuickBarBg = Color(0xFF17191F)
private val VnPanelBg = Color(0xFF1C1E24)
private val VnDivider = Color(0xFF2B2E38)
private val VnGold = Color(0xFFF5C518)
private val VnDeleteRed = Color(0xFFFF5A5F)

private val vnOrderedTools = listOf(
  EditorTool.FILTERS,
  EditorTool.TRIM,
  EditorTool.FX,
  EditorTool.SPLIT,
  EditorTool.SPEED,
  EditorTool.VOLUME,
  EditorTool.FADE,
  EditorTool.ADJUST,
  EditorTool.CROP,
  EditorTool.ROTATE,
  EditorTool.FLIP,
  EditorTool.DELETE,
  EditorTool.COPY,
  EditorTool.REPLACE,
  EditorTool.REVERSE,
  EditorTool.FREEZE,
  EditorTool.BLUR,
  EditorTool.GLITCH,
  EditorTool.VIGNETTE,
  EditorTool.SHARPEN,
  EditorTool.TEXT,
  EditorTool.STICKERS,
  EditorTool.OVERLAY,
  EditorTool.ANIMATION,
  EditorTool.CHROMA_KEY,
  EditorTool.MUSIC,
  EditorTool.SOUND_FX,
  EditorTool.VOICEOVER,
  EditorTool.EXTRACT_AUDIO,
  EditorTool.AUDIO_SYNC,
  EditorTool.RATIO,
)

private val imageContextTools = listOf(
  EditorTool.DELETE,
  EditorTool.COPY,
  EditorTool.TRIM,
  EditorTool.SPLIT,
  EditorTool.REPLACE,
  EditorTool.FILTERS,
  EditorTool.ADJUST,
  EditorTool.CROP,
  EditorTool.ROTATE,
  EditorTool.FLIP,
  EditorTool.ANIMATION,
  EditorTool.OVERLAY,
  EditorTool.CHROMA_KEY,
  EditorTool.BLUR,
  EditorTool.VIGNETTE,
  EditorTool.SHARPEN,
  EditorTool.GLITCH,
  EditorTool.FX,
  EditorTool.RATIO,
)

private val videoContextTools = listOf(
  EditorTool.SPLIT,
  EditorTool.TRIM,
  EditorTool.DELETE,
  EditorTool.COPY,
  EditorTool.SPEED,
  EditorTool.VOLUME,
  EditorTool.FILTERS,
  EditorTool.ADJUST,
  EditorTool.FX,
  EditorTool.CROP,
  EditorTool.ROTATE,
  EditorTool.FLIP,
  EditorTool.REPLACE,
  EditorTool.REVERSE,
  EditorTool.FREEZE,
  EditorTool.ANIMATION,
  EditorTool.CHROMA_KEY,
  EditorTool.EXTRACT_AUDIO,
  EditorTool.BLUR,
  EditorTool.GLITCH,
  EditorTool.VIGNETTE,
  EditorTool.SHARPEN,
  EditorTool.FADE,
  EditorTool.OVERLAY,
  EditorTool.RATIO,
)

private val audioContextTools = listOf(
  EditorTool.VOLUME,
  EditorTool.FADE,
  EditorTool.SPLIT,
  EditorTool.DELETE,
  EditorTool.COPY,
  EditorTool.TRIM,
  EditorTool.SPEED,
  EditorTool.REPLACE,
  EditorTool.AUDIO_SYNC,
  EditorTool.MUSIC,
  EditorTool.SOUND_FX,
  EditorTool.VOICEOVER,
)

private val textContextTools = listOf(
  EditorTool.TEXT,
  EditorTool.COPY,
  EditorTool.DELETE,
  EditorTool.SPLIT,
  EditorTool.ANIMATION,
  EditorTool.TRIM,
  EditorTool.ROTATE,
  EditorTool.FLIP,
)

private val stickerContextTools = listOf(
  EditorTool.ANIMATION,
  EditorTool.COPY,
  EditorTool.DELETE,
  EditorTool.SPLIT,
  EditorTool.TRIM,
  EditorTool.ROTATE,
  EditorTool.FLIP,
  EditorTool.STICKERS,
)

private val effectContextTools = listOf(
  EditorTool.FX,
  EditorTool.COPY,
  EditorTool.DELETE,
  EditorTool.SPLIT,
  EditorTool.TRIM,
)

private val multiSelectContextTools = listOf(
  EditorTool.DELETE,
  EditorTool.COPY,
  EditorTool.FILTERS,
  EditorTool.ADJUST,
  EditorTool.VOLUME,
  EditorTool.SPEED,
  EditorTool.ANIMATION,
  EditorTool.ROTATE,
  EditorTool.FLIP,
)

private val vnDividerAfterTools = setOf(
  EditorTool.SPLIT,
  EditorTool.FREEZE,
  EditorTool.SHARPEN,
  EditorTool.CHROMA_KEY,
)

private fun toolsForContext(
  selectedClip: TimelineClip?,
  multiCount: Int,
): List<EditorTool> = when {
  multiCount > 1 -> multiSelectContextTools
  selectedClip == null -> vnOrderedTools
  else -> when (selectedClip.kind) {
    ClipKind.IMAGE -> imageContextTools
    ClipKind.VIDEO -> videoContextTools
    ClipKind.AUDIO -> audioContextTools
    ClipKind.TEXT -> textContextTools
    ClipKind.STICKER -> stickerContextTools
    ClipKind.EFFECT -> effectContextTools
  }
}

private fun displayLabelForTool(
  tool: EditorTool,
  selectedClip: TimelineClip?,
): String = when (tool) {
  EditorTool.FILTERS -> "Filter"
  EditorTool.COPY -> "Duplicate"
  EditorTool.TEXT -> if (selectedClip?.kind == ClipKind.TEXT) "Edit" else "Text"
  EditorTool.TRIM -> if (selectedClip?.kind == ClipKind.IMAGE) "Duration" else "Trim"
  else -> tool.label
}

@Composable
fun InlineEditingPanelContainer(
  activeTool: EditorTool?,
  selectedClip: TimelineClip?,
  onClose: () -> Unit,
  onResetCurrentTool: (() -> Unit)? = null,
  content: @Composable (EditorTool) -> Unit,
) {
  AnimatedVisibility(
    visible = activeTool != null,
    enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
    exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
  ) {
    val tool = activeTool ?: return@AnimatedVisibility
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(VnPanelBg)
        .border(width = 0.5.dp, color = VnDivider),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = displayLabelForTool(tool, selectedClip),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = InkPrimary,
          )
          if (selectedClip != null) {
            Surface(
              color = Color(0xFF282B33),
              shape = RoundedCornerShape(6.dp),
            ) {
              Text(
                text = selectedClip.label,
                fontSize = 10.sp,
                color = InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (onResetCurrentTool != null) {
            TextButton(
              onClick = onResetCurrentTool,
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
              modifier = Modifier.testTag("panel_reset_btn"),
            ) {
              Text("Reset", fontSize = 11.sp, color = InkSecondary, fontWeight = FontWeight.Medium)
            }
          }
          IconButton(
            onClick = onClose,
            modifier = Modifier
              .size(34.dp)
              .testTag("panel_done_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.Check,
              contentDescription = "Apply and close tool panel",
              tint = VnGold,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 6.dp),
      ) {
        content(tool)
      }
      HorizontalDivider(color = VnDivider, thickness = 0.5.dp)
    }
  }
}

@Composable
fun ProBottomToolbar(
  activePanelTool: EditorTool?,
  selectedClip: TimelineClip?,
  selectedTrackType: TrackType? = null,
  multiSelection: Set<EditorSelection>,
  isRecordingVoiceover: Boolean,
  onSelectTool: (EditorTool) -> Unit,
  onClearSelection: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val hasSelection = selectedClip != null || multiSelection.size > 1
  val displayedTools = remember(selectedClip?.kind, multiSelection.size) {
    toolsForContext(selectedClip, multiSelection.size)
  }
  val listState = rememberLazyListState()

  // Reset scroll to the first contextual actions whenever selection changes
  LaunchedEffect(selectedClip?.id, multiSelection.size) {
    if (activePanelTool == null) {
      listState.scrollToItem(0)
    }
  }

  LaunchedEffect(activePanelTool, displayedTools) {
    if (activePanelTool != null) {
      val idx = displayedTools.indexOf(activePanelTool)
      if (idx >= 0) {
        val scrollIdx = (if (hasSelection) idx else idx - 1).coerceAtLeast(0)
        listState.animateScrollToItem(scrollIdx)
      }
    }
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(VnToolbarBg)
      .windowInsetsPadding(WindowInsets.navigationBars),
  ) {
    // Always-visible Contextual Selected-Clip Quick Action Strip (Duplicate, Split, Replace, Delete)
    AnimatedVisibility(
      visible = hasSelection,
      enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
      exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
    ) {
      Column {
        HorizontalDivider(color = VnDivider, thickness = 0.6.dp)
        SelectedClipQuickBar(
          selectedClip = selectedClip,
          selectedTrackType = selectedTrackType,
          multiCount = multiSelection.size,
          onDuplicate = { onSelectTool(EditorTool.COPY) },
          onSplit = { onSelectTool(EditorTool.SPLIT) },
          onReplace = { onSelectTool(EditorTool.REPLACE) },
          onDelete = { onSelectTool(EditorTool.DELETE) },
          onClearSelection = onClearSelection,
        )
      }
    }

    HorizontalDivider(color = VnDivider, thickness = 0.6.dp)

    LazyRow(
      state = listState,
      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("pro_bottom_toolbar"),
    ) {
      if (hasSelection) {
        item(key = "context_back_deselect") {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
              modifier = Modifier
                .width(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1D2027))
                .clickable(onClick = onClearSelection)
                .padding(vertical = 6.dp, horizontal = 2.dp)
                .testTag("pro_tool_back_deselect"),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                contentDescription = "All tools",
                tint = InkPrimary,
                modifier = Modifier.size(21.dp),
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "Tools",
                fontSize = 10.sp,
                color = InkSecondary,
                maxLines = 1,
              )
            }
            Box(
              modifier = Modifier
                .padding(horizontal = 6.dp)
                .width(1.dp)
                .height(28.dp)
                .background(VnDivider),
            )
          }
        }
      }

      itemsIndexed(displayedTools, key = { _, t -> t.name }) { _, tool ->
        val isToolActive = activePanelTool == tool ||
          (tool == EditorTool.REVERSE && selectedClip?.isReversed == true) ||
          (tool == EditorTool.VOICEOVER && isRecordingVoiceover) ||
          (tool == EditorTool.CHROMA_KEY && selectedClip?.chromaKeyEnabled == true)

        val iconTint = when {
          tool == EditorTool.VOICEOVER && isRecordingVoiceover -> CoralAccent
          tool == EditorTool.DELETE -> VnDeleteRed
          isToolActive -> VnGold
          else -> Color(0xFFE6E8EC)
        }
        val labelTint = when {
          tool == EditorTool.DELETE -> VnDeleteRed
          isToolActive -> VnGold
          else -> InkMuted
        }

        val label = if (tool == EditorTool.DELETE && multiSelection.size > 1) {
          "Delete (${multiSelection.size})"
        } else {
          displayLabelForTool(tool, selectedClip)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          VnToolbarButton(
            icon = iconForTool(tool),
            label = label,
            isActive = isToolActive,
            iconTint = iconTint,
            labelTint = labelTint,
            onClick = { onSelectTool(tool) },
            testTag = "pro_tool_${tool.name.lowercase()}",
          )
          if (!hasSelection && tool in vnDividerAfterTools) {
            Box(
              modifier = Modifier
                .padding(horizontal = 6.dp)
                .width(1.dp)
                .height(28.dp)
                .background(VnDivider),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SelectedClipQuickBar(
  selectedClip: TimelineClip?,
  selectedTrackType: TrackType?,
  multiCount: Int,
  onDuplicate: () -> Unit,
  onSplit: () -> Unit,
  onReplace: () -> Unit,
  onDelete: () -> Unit,
  onClearSelection: () -> Unit,
) {
  val summaryText = when {
    multiCount > 1 -> "$multiCount clips"
    selectedClip == null -> ""
    else -> {
      val kindLabel = when (selectedClip.kind) {
        ClipKind.IMAGE -> if (selectedTrackType == TrackType.OVERLAY_VIDEO) "PiP Photo" else "Photo"
        ClipKind.VIDEO -> if (selectedTrackType == TrackType.OVERLAY_VIDEO) "PiP Video" else "Video"
        ClipKind.AUDIO -> "Audio"
        ClipKind.TEXT -> "Text"
        ClipKind.STICKER -> "Sticker"
        ClipKind.EFFECT -> "FX"
      }
      "$kindLabel · ${String.format("%.1fs", selectedClip.effectiveDurationMs / 1000f)}"
    }
  }
  val canReplace = multiCount <= 1 && selectedClip != null &&
    (selectedClip.kind == ClipKind.IMAGE || selectedClip.kind == ClipKind.VIDEO || selectedClip.kind == ClipKind.AUDIO)

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(VnQuickBarBg)
      .padding(horizontal = 10.dp, vertical = 5.dp)
      .testTag("selected_clip_quick_bar"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.weight(1f, fill = false),
    ) {
      Box(
        modifier = Modifier
          .size(6.dp)
          .clip(RoundedCornerShape(3.dp))
          .background(VnGold),
      )
      Text(
        text = summaryText,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = InkPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      QuickActionPill(
        icon = Icons.Outlined.ContentCopy,
        label = "Duplicate",
        tint = InkPrimary,
        bgColor = Color(0xFF252832),
        onClick = onDuplicate,
        testTag = "quick_duplicate_btn",
      )
      if (multiCount <= 1 && selectedClip != null) {
        QuickActionPill(
          icon = Icons.Outlined.ContentCut,
          label = "Split",
          tint = InkPrimary,
          bgColor = Color(0xFF252832),
          onClick = onSplit,
          testTag = "quick_split_btn",
        )
      }
      if (canReplace) {
        QuickActionPill(
          icon = Icons.Outlined.FindReplace,
          label = "Replace",
          tint = InkPrimary,
          bgColor = Color(0xFF252832),
          onClick = onReplace,
          testTag = "quick_replace_btn",
        )
      }
      QuickActionPill(
        icon = Icons.Outlined.Delete,
        label = "Delete",
        tint = VnDeleteRed,
        bgColor = Color(0x26FF5A5F),
        onClick = onDelete,
        testTag = "quick_delete_btn",
      )
      Box(
        modifier = Modifier
          .size(26.dp)
          .clip(RoundedCornerShape(6.dp))
          .clickable(onClick = onClearSelection)
          .testTag("quick_deselect_btn"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.Close,
          contentDescription = "Clear clip selection",
          tint = InkSecondary,
          modifier = Modifier.size(15.dp),
        )
      }
    }
  }
}

@Composable
private fun QuickActionPill(
  icon: ImageVector,
  label: String,
  tint: Color,
  bgColor: Color,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .clip(RoundedCornerShape(7.dp))
      .background(bgColor)
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 5.dp)
      .testTag(testTag),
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
      fontWeight = FontWeight.Medium,
      color = tint,
      maxLines = 1,
    )
  }
}

@Composable
private fun VnToolbarButton(
  icon: ImageVector,
  label: String,
  isActive: Boolean,
  iconTint: Color,
  labelTint: Color,
  onClick: () -> Unit,
  testTag: String,
) {
  Column(
    modifier = Modifier
      .width(60.dp)
      .clip(RoundedCornerShape(8.dp))
      .background(if (isActive) Color(0x18FFFFFF) else Color.Transparent)
      .clickable(onClick = onClick)
      .padding(vertical = 6.dp, horizontal = 2.dp)
      .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = iconTint,
      modifier = Modifier.size(21.dp),
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = label,
      fontSize = 10.sp,
      fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
      color = labelTint,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

private fun iconForTool(tool: EditorTool): ImageVector = when (tool) {
  EditorTool.FILTERS -> Icons.Outlined.Filter
  EditorTool.TRIM -> Icons.Outlined.Crop
  EditorTool.FX -> Icons.Outlined.AutoAwesome
  EditorTool.SPLIT -> Icons.Outlined.ContentCut
  EditorTool.SPEED -> Icons.Outlined.Speed
  EditorTool.VOLUME -> Icons.AutoMirrored.Outlined.VolumeUp
  EditorTool.FADE -> Icons.Outlined.GraphicEq
  EditorTool.ADJUST -> Icons.Outlined.Tune
  EditorTool.CROP -> Icons.Outlined.AspectRatio
  EditorTool.ROTATE -> Icons.Outlined.RotateRight
  EditorTool.FLIP -> Icons.Outlined.Flip
  EditorTool.DELETE -> Icons.Outlined.Delete
  EditorTool.COPY -> Icons.Outlined.ContentCopy
  EditorTool.REPLACE -> Icons.Outlined.FindReplace
  EditorTool.REVERSE -> Icons.Outlined.FastRewind
  EditorTool.FREEZE -> Icons.Outlined.CameraAlt
  EditorTool.BLUR -> Icons.Outlined.BlurOn
  EditorTool.GLITCH -> Icons.Outlined.BrokenImage
  EditorTool.VIGNETTE -> Icons.Outlined.Vignette
  EditorTool.SHARPEN -> Icons.Outlined.Details
  EditorTool.TEXT -> Icons.Outlined.Title
  EditorTool.STICKERS -> Icons.Outlined.Mood
  EditorTool.OVERLAY -> Icons.Outlined.Layers
  EditorTool.ANIMATION -> Icons.Outlined.Animation
  EditorTool.CHROMA_KEY -> Icons.Outlined.FilterCenterFocus
  EditorTool.MUSIC -> Icons.Outlined.LibraryMusic
  EditorTool.SOUND_FX -> Icons.Outlined.Equalizer
  EditorTool.VOICEOVER -> Icons.Outlined.Mic
  EditorTool.EXTRACT_AUDIO -> Icons.Outlined.AudioFile
  EditorTool.AUDIO_SYNC -> Icons.Outlined.Sync
  EditorTool.RATIO -> Icons.Outlined.Waves
}
