package com.example.editor.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.editor.data.CustomFilterPreset
import com.example.editor.data.FilterLibraryStore
import com.example.editor.media.MediaAssetExtractor
import com.example.editor.model.ClipKind
import com.example.editor.model.EditorTool
import com.example.editor.model.FilterCategory
import com.example.editor.model.TimelineClip
import com.example.editor.model.VideoFilterPreset
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TimecodeTextStyle
import kotlin.math.roundToInt

private val VnStudioBg = Color(0xFF14161A)
private val VnCardBg = Color(0xFF252830)
private val VnDivider = Color(0xFF262932)
private val VnGold = Color(0xFFF5C518)
private val VnInactiveTab = Color(0xFF8C919C)

enum class VnAdjustMetric(val label: String, val isSigned: Boolean) {
  EXPOSURE("Exposure", true),
  CONTRAST("Contrast", true),
  BRIGHTNESS("Brightness", true),
  SATURATION("Saturation", true),
  TEMPERATURE("Temp", true),
  HIGHLIGHTS("Highlights", true),
  SHADOWS("Shadows", true),
  VIGNETTE("Vignette", false),
  SHARPEN("Sharpen", false),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VnFilterStudioPanel(
  initialTab: EditorTool,
  clip: TimelineClip?,
  playheadMs: Long,
  assetExtractor: MediaAssetExtractor,
  onSwitchTab: (EditorTool) -> Unit,
  onUpdateClip: (recordUndo: Boolean, (TimelineClip) -> TimelineClip) -> Unit,
  onCancel: () -> Unit,
  onApplyToAll: (includeAdjustments: Boolean) -> Unit,
  onDone: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val libraryStore = remember(context) { FilterLibraryStore(context) }

  var favorites by remember { mutableStateOf(libraryStore.loadFavorites()) }
  var customPresets by remember { mutableStateOf(libraryStore.loadCustomPresets()) }
  var selectedCategory by remember(clip?.id) {
    val presetCat = clip?.filterPreset?.category
    mutableStateOf(
      if (presetCat != null && presetCat != FilterCategory.ORIGINAL) presetCat else FilterCategory.AESTHETIC
    )
  }
  var activeCustomId by remember(clip?.id) { mutableStateOf<String?>(null) }
  var isExpandedGrid by remember { mutableStateOf(false) }
  var showAddCustomDialog by remember { mutableStateOf(false) }
  var selectedAdjustMetric by remember { mutableStateOf(VnAdjustMetric.EXPOSURE) }

  val isAdjustTab = initialTab == EditorTool.ADJUST

  // Load real frame thumbnail from the active clip for authentic live filter cards
  var thumbBitmap by remember(clip?.id, clip?.mediaUri) { mutableStateOf<ImageBitmap?>(null) }
  LaunchedEffect(clip?.id, clip?.mediaUri) {
    val uriStr = clip?.mediaUri
    if (!uriStr.isNullOrBlank()) {
      val sampleMs = if (clip.kind == ClipKind.IMAGE) {
        0L
      } else {
        (clip.trimStartMs + ((playheadMs - clip.timelineStartMs).coerceAtLeast(0L) * clip.speed).toLong())
          .coerceIn(clip.trimStartMs, clip.trimEndMs)
      }
      thumbBitmap = assetExtractor.getVideoFrame(
        uriString = uriStr,
        timeMs = sampleMs,
        isImage = clip.kind == ClipKind.IMAGE,
      )
    } else {
      thumbBitmap = null
    }
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(VnStudioBg)
      .windowInsetsPadding(WindowInsets.navigationBars)
      .testTag("vn_filter_studio_panel"),
  ) {
    HorizontalDivider(color = VnDivider, thickness = 0.8.dp)

    // 1. Top Centered Tab Switcher: Filter | Adjust
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 10.dp, bottom = 6.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      VnStudioTabItem(
        label = "Filter",
        selected = !isAdjustTab,
        onClick = { onSwitchTab(EditorTool.FILTERS) },
        testTag = "vn_tab_filter",
      )
      Spacer(modifier = Modifier.width(52.dp))
      VnStudioTabItem(
        label = "Adjust",
        selected = isAdjustTab,
        onClick = { onSwitchTab(EditorTool.ADJUST) },
        testTag = "vn_tab_adjust",
      )
    }

    if (clip == null) {
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "Select a video or photo clip to apply filters.",
          fontSize = 13.sp,
          color = InkSecondary,
        )
      }
    } else if (!isAdjustTab) {
      // 2A. Category Bar + Expand Chevron (Favorites, Original, Aesthetic, Create, Vivid, Essence, Film)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 14.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier
            .weight(1f)
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilterCategory.entries.forEach { category ->
            val selected = selectedCategory == category
            Text(
              text = category.label,
              fontSize = 12.sp,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
              color = if (selected) Color.White else VnInactiveTab,
              modifier = Modifier
                .clickable {
                  selectedCategory = category
                  if (category == FilterCategory.ORIGINAL) {
                    activeCustomId = null
                    onUpdateClip(false) { it.copy(filterPreset = VideoFilterPreset.NONE) }
                  }
                }
                .padding(vertical = 4.dp)
                .testTag("filter_cat_${category.name.lowercase()}"),
            )
          }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Box(
          modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(VnCardBg)
            .clickable { isExpandedGrid = !isExpandedGrid }
            .testTag("filter_expand_btn"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = if (isExpandedGrid) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
            contentDescription = if (isExpandedGrid) "Collapse filter presets" else "Expand filter presets",
            tint = Color.White,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      // 2B. Filter Thumbnail Strip (or Expanded Grid when ^ clicked)
      val presetsForCategory = remember(selectedCategory, favorites) {
        when (selectedCategory) {
          FilterCategory.FAVORITES -> favorites.toList()
          FilterCategory.ORIGINAL -> emptyList()
          else -> VideoFilterPreset.entries.filter { it.category == selectedCategory }
        }
      }

      if (isExpandedGrid) {
        FlowRow(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          VnAddFilterCard(onClick = { showAddCustomDialog = true })
          VnFilterThumbCard(
            label = "Original",
            thumbBitmap = thumbBitmap,
            colorFilter = null,
            isSelected = clip.filterPreset == VideoFilterPreset.NONE && activeCustomId == null,
            isFavorite = false,
            showFavoriteStar = false,
            onClick = {
              activeCustomId = null
              onUpdateClip(false) { it.copy(filterPreset = VideoFilterPreset.NONE) }
            },
            onToggleFavorite = {},
            testTag = "filter_preset_none",
          )
          customPresets.forEach { custom ->
            VnFilterThumbCard(
              label = custom.name,
              thumbBitmap = thumbBitmap,
              colorFilter = colorFilterForPreset(custom.basePreset, custom.filterIntensity),
              isSelected = activeCustomId == custom.id,
              isFavorite = false,
              showFavoriteStar = false,
              onClick = {
                activeCustomId = custom.id
                onUpdateClip(false) { applyCustomPresetToClip(it, custom) }
              },
              onToggleFavorite = {},
              testTag = "filter_custom_${custom.id}",
            )
          }
          VideoFilterPreset.entries.filter { it != VideoFilterPreset.NONE }.forEach { preset ->
            val selected = clip.filterPreset == preset && activeCustomId == null
            VnFilterThumbCard(
              label = preset.displayName,
              thumbBitmap = thumbBitmap,
              colorFilter = colorFilterForPreset(preset, 1f),
              isSelected = selected,
              isFavorite = preset in favorites,
              showFavoriteStar = selected || preset in favorites,
              onClick = {
                activeCustomId = null
                onUpdateClip(false) { it.copy(filterPreset = preset) }
              },
              onToggleFavorite = {
                favorites = libraryStore.toggleFavorite(preset)
              },
              testTag = "filter_preset_${preset.name.lowercase()}",
            )
          }
        }
      } else {
        LazyRow(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
          contentPadding = PaddingValues(horizontal = 14.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          item(key = "add_custom") {
            VnAddFilterCard(onClick = { showAddCustomDialog = true })
          }

          if (customPresets.isNotEmpty() &&
            (selectedCategory == FilterCategory.FAVORITES || selectedCategory == FilterCategory.CREATE || selectedCategory == FilterCategory.AESTHETIC)
          ) {
            items(customPresets, key = { "custom_${it.id}" }) { custom ->
              VnFilterThumbCard(
                label = custom.name,
                thumbBitmap = thumbBitmap,
                colorFilter = colorFilterForPreset(custom.basePreset, custom.filterIntensity),
                isSelected = activeCustomId == custom.id,
                isFavorite = false,
                showFavoriteStar = false,
                onClick = {
                  activeCustomId = custom.id
                  onUpdateClip(false) { applyCustomPresetToClip(it, custom) }
                },
                onToggleFavorite = {},
                testTag = "filter_custom_${custom.id}",
              )
            }
          }

          item(key = "original_card") {
            VnFilterThumbCard(
              label = "Original",
              thumbBitmap = thumbBitmap,
              colorFilter = null,
              isSelected = clip.filterPreset == VideoFilterPreset.NONE && activeCustomId == null,
              isFavorite = false,
              showFavoriteStar = false,
              onClick = {
                activeCustomId = null
                onUpdateClip(false) { it.copy(filterPreset = VideoFilterPreset.NONE) }
              },
              onToggleFavorite = {},
              testTag = "filter_preset_none",
            )
          }

          if (selectedCategory == FilterCategory.FAVORITES && presetsForCategory.isEmpty()) {
            item(key = "fav_empty_hint") {
              Box(
                modifier = Modifier
                  .height(76.dp)
                  .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "Tap ★ on any filter to save it here",
                  fontSize = 11.sp,
                  color = VnInactiveTab,
                )
              }
            }
          } else {
            items(presetsForCategory, key = { it.name }) { preset ->
              val selected = clip.filterPreset == preset && activeCustomId == null
              VnFilterThumbCard(
                label = preset.displayName,
                thumbBitmap = thumbBitmap,
                colorFilter = colorFilterForPreset(preset, 1f),
                isSelected = selected,
                isFavorite = preset in favorites,
                showFavoriteStar = selected || preset in favorites,
                onClick = {
                  activeCustomId = null
                  onUpdateClip(false) { it.copy(filterPreset = preset) }
                },
                onToggleFavorite = {
                  favorites = libraryStore.toggleFavorite(preset)
                },
                testTag = "filter_preset_${preset.name.lowercase()}",
              )
            }
          }
        }

        Spacer(modifier = Modifier.weight(1f, fill = true))
      }

      // 2C. Intensity Slider Row (exact VN gold track + white thumb + 0..100 readout)
      val intensityPct = (clip.filterIntensity.coerceIn(0f, 1f) * 100f).roundToInt()
      VnGoldSliderRow(
        label = "Intensity",
        value = clip.filterIntensity.coerceIn(0f, 1f),
        range = 0f..1f,
        valueDisplay = "$intensityPct",
        onValueChange = { v ->
          onUpdateClip(false) { it.copy(filterIntensity = v.coerceIn(0f, 1f)) }
        },
        testTag = "filter_intensity_slider",
      )
    } else {
      // 3. Adjust Tab (clean VN dark styling matching Filter tab)
      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier
              .weight(1f)
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            VnAdjustMetric.entries.forEach { metric ->
              val active = metric == selectedAdjustMetric
              val hasOffset = kotlin.math.abs(readAdjustValue(clip, metric)) > 0.01f
              Column(
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (active) VnCardBg else Color(0xFF1B1D24))
                  .border(
                    width = 1.dp,
                    color = if (active) VnGold else Color.Transparent,
                    shape = RoundedCornerShape(8.dp),
                  )
                  .clickable { selectedAdjustMetric = metric }
                  .padding(horizontal = 12.dp, vertical = 8.dp)
                  .testTag("adjust_metric_${metric.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = metric.label,
                  fontSize = 11.sp,
                  fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                  color = if (active) Color.White else if (hasOffset) VnGold else VnInactiveTab,
                )
              }
            }
          }

          Surface(
            onClick = {
              onUpdateClip(false) { c ->
                c.copy(
                  brightness = 0f,
                  contrast = 0f,
                  saturation = 0f,
                  exposure = 0f,
                  temperature = 0f,
                  highlights = 0f,
                  shadows = 0f,
                  vignetteAmount = 0f,
                  sharpenAmount = 0f,
                )
              }
            },
            color = VnCardBg,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.testTag("adjust_reset_btn"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Default.RestartAlt,
                contentDescription = "Reset adjustments",
                tint = InkSecondary,
                modifier = Modifier.size(14.dp),
              )
              Text("Reset", fontSize = 11.sp, color = InkSecondary)
            }
          }
        }

        val curVal = readAdjustValue(clip, selectedAdjustMetric)
        val displayVal = if (selectedAdjustMetric.isSigned) {
          val n = (curVal * 100f).roundToInt()
          if (n > 0) "+$n" else "$n"
        } else {
          "${(curVal * 100f).roundToInt()}"
        }

        VnGoldSliderRow(
          label = selectedAdjustMetric.label,
          value = curVal,
          range = if (selectedAdjustMetric.isSigned) -1f..1f else 0f..1f,
          valueDisplay = displayVal,
          onValueChange = { v ->
            onUpdateClip(false) { writeAdjustValue(it, selectedAdjustMetric, v) }
          },
          testTag = "adjust_value_slider",
        )
      }
    }

    HorizontalDivider(color = VnDivider, thickness = 0.6.dp)

    // 4. Bottom 3-Action Bar: X (Cancel) | CheckAll (Apply to All) | Check (Confirm)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onCancel,
        modifier = Modifier
          .size(44.dp)
          .testTag("vn_filter_cancel_btn"),
      ) {
        Icon(
          imageVector = Icons.Default.Close,
          contentDescription = "Discard filter changes",
          tint = Color(0xFFE0E3EA),
          modifier = Modifier.size(22.dp),
        )
      }

      IconButton(
        onClick = { onApplyToAll(isAdjustTab) },
        modifier = Modifier
          .size(44.dp)
          .testTag("vn_filter_apply_all_btn"),
      ) {
        Icon(
          imageVector = Icons.Default.DoneAll,
          contentDescription = "Apply to all clips",
          tint = Color(0xFFE0E3EA),
          modifier = Modifier.size(22.dp),
        )
      }

      IconButton(
        onClick = onDone,
        modifier = Modifier
          .size(44.dp)
          .testTag("vn_filter_done_btn"),
      ) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = "Confirm filter changes",
          tint = Color(0xFFE0E3EA),
          modifier = Modifier.size(22.dp),
        )
      }
    }
  }

  if (showAddCustomDialog && clip != null) {
    var presetName by remember { mutableStateOf("Look ${customPresets.size + 1}") }
    AlertDialog(
      onDismissRequest = { showAddCustomDialog = false },
      containerColor = Color(0xFF1D1F26),
      title = {
        Text(
          text = "Save Custom Preset",
          fontSize = 16.sp,
          fontWeight = FontWeight.SemiBold,
          color = InkPrimary,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Saves your current filter (${clip.filterPreset.displayName}) and color adjustments for reuse.",
            fontSize = 12.sp,
            color = InkSecondary,
          )
          OutlinedTextField(
            value = presetName,
            onValueChange = { presetName = it },
            singleLine = true,
            label = { Text("Preset name", fontSize = 12.sp) },
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = VnGold,
              unfocusedBorderColor = StudioBorder,
              focusedTextColor = InkPrimary,
              unfocusedTextColor = InkPrimary,
            ),
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val trimmed = presetName.trim().ifBlank { "Custom ${customPresets.size + 1}" }
            val created = CustomFilterPreset(
              name = trimmed,
              basePreset = clip.filterPreset,
              filterIntensity = clip.filterIntensity,
              brightness = clip.brightness,
              contrast = clip.contrast,
              saturation = clip.saturation,
              exposure = clip.exposure,
              temperature = clip.temperature,
              highlights = clip.highlights,
              shadows = clip.shadows,
            )
            customPresets = libraryStore.addCustomPreset(created)
            activeCustomId = created.id
            showAddCustomDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = VnGold),
        ) {
          Text("Save", color = Color(0xFF101216), fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddCustomDialog = false }) {
          Text("Cancel", color = InkSecondary)
        }
      },
    )
  }
}

@Composable
private fun VnStudioTabItem(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  Column(
    modifier = Modifier
      .clip(RoundedCornerShape(6.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 4.dp)
      .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = label,
      fontSize = 15.sp,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
      color = if (selected) Color.White else VnInactiveTab,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Box(
      modifier = Modifier
        .width(16.dp)
        .height(2.5.dp)
        .clip(RoundedCornerShape(2.dp))
        .background(if (selected) Color.White else Color.Transparent),
    )
  }
}

@Composable
private fun VnAddFilterCard(
  onClick: () -> Unit,
) {
  Column(
    modifier = Modifier
      .size(width = 62.dp, height = 74.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(VnCardBg)
      .clickable(onClick = onClick)
      .testTag("filter_add_custom_btn"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = Icons.Default.Add,
      contentDescription = "Save custom filter preset",
      tint = Color.White,
      modifier = Modifier.size(22.dp),
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "Add",
      fontSize = 12.sp,
      fontWeight = FontWeight.Medium,
      color = Color(0xFFD5D8DF),
    )
  }
}

@Composable
private fun VnFilterThumbCard(
  label: String,
  thumbBitmap: ImageBitmap?,
  colorFilter: androidx.compose.ui.graphics.ColorFilter?,
  isSelected: Boolean,
  isFavorite: Boolean,
  showFavoriteStar: Boolean,
  onClick: () -> Unit,
  onToggleFavorite: () -> Unit,
  testTag: String,
) {
  Box(
    modifier = Modifier
      .size(width = 62.dp, height = 74.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(VnCardBg)
      .then(
        if (isSelected) Modifier.border(1.5.dp, VnGold, RoundedCornerShape(6.dp))
        else Modifier
      )
      .clickable(onClick = onClick)
      .testTag(testTag),
  ) {
    if (thumbBitmap != null) {
      Image(
        bitmap = thumbBitmap,
        contentDescription = label,
        contentScale = ContentScale.Crop,
        colorFilter = colorFilter,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.linearGradient(
              colors = listOf(Color(0xFF3A4152), Color(0xFF1F2430)),
            )
          ),
      )
    }

    if (showFavoriteStar) {
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(3.dp)
          .size(18.dp)
          .clip(CircleShape)
          .background(Color(0x99101216))
          .clickable(onClick = onToggleFavorite),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
          contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
          tint = if (isFavorite) VnGold else Color.White,
          modifier = Modifier.size(12.dp),
        )
      }
    }

    Box(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .background(Color(0xB3121418))
        .padding(vertical = 3.dp, horizontal = 4.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        fontSize = 11.sp,
        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (isSelected) Color.White else Color(0xFFB4B9C4),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VnGoldSliderRow(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  valueDisplay: String,
  onValueChange: (Float) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = label,
      fontSize = 12.sp,
      color = Color(0xFFC8CCD4),
      maxLines = 1,
      modifier = Modifier.width(64.dp),
    )

    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onValueChange,
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = VnGold,
        inactiveTrackColor = Color(0xFF333640),
      ),
      thumb = {
        Box(
          modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(Color.White),
        )
      },
      track = { sliderState ->
        SliderDefaults.Track(
          sliderState = sliderState,
          colors = SliderDefaults.colors(
            activeTrackColor = VnGold,
            inactiveTrackColor = Color(0xFF333640),
          ),
          drawStopIndicator = null,
          thumbTrackGapSize = 0.dp,
          modifier = Modifier.height(3.dp),
        )
      },
      modifier = Modifier
        .weight(1f)
        .height(28.dp)
        .testTag(testTag),
    )

    Text(
      text = valueDisplay,
      style = TimecodeTextStyle.copy(fontSize = 13.sp),
      color = Color(0xFFE6E9F0),
      textAlign = TextAlign.End,
      modifier = Modifier.width(34.dp),
    )
  }
}

private fun applyCustomPresetToClip(
  clip: TimelineClip,
  custom: CustomFilterPreset,
): TimelineClip = clip.copy(
  filterPreset = custom.basePreset,
  filterIntensity = custom.filterIntensity,
  brightness = custom.brightness,
  contrast = custom.contrast,
  saturation = custom.saturation,
  exposure = custom.exposure,
  temperature = custom.temperature,
  highlights = custom.highlights,
  shadows = custom.shadows,
)

private fun readAdjustValue(clip: TimelineClip, metric: VnAdjustMetric): Float = when (metric) {
  VnAdjustMetric.EXPOSURE -> clip.exposure
  VnAdjustMetric.CONTRAST -> clip.contrast
  VnAdjustMetric.BRIGHTNESS -> clip.brightness
  VnAdjustMetric.SATURATION -> clip.saturation
  VnAdjustMetric.TEMPERATURE -> clip.temperature
  VnAdjustMetric.HIGHLIGHTS -> clip.highlights
  VnAdjustMetric.SHADOWS -> clip.shadows
  VnAdjustMetric.VIGNETTE -> clip.vignetteAmount
  VnAdjustMetric.SHARPEN -> clip.sharpenAmount
}

private fun writeAdjustValue(
  clip: TimelineClip,
  metric: VnAdjustMetric,
  value: Float,
): TimelineClip = when (metric) {
  VnAdjustMetric.EXPOSURE -> clip.copy(exposure = value)
  VnAdjustMetric.CONTRAST -> clip.copy(contrast = value)
  VnAdjustMetric.BRIGHTNESS -> clip.copy(brightness = value)
  VnAdjustMetric.SATURATION -> clip.copy(saturation = value)
  VnAdjustMetric.TEMPERATURE -> clip.copy(temperature = value)
  VnAdjustMetric.HIGHLIGHTS -> clip.copy(highlights = value)
  VnAdjustMetric.SHADOWS -> clip.copy(shadows = value)
  VnAdjustMetric.VIGNETTE -> clip.copy(vignetteAmount = value)
  VnAdjustMetric.SHARPEN -> clip.copy(sharpenAmount = value)
}
