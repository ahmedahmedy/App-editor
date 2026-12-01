package com.example.editor.ui

import android.net.Uri
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.editor.model.ClipKind
import com.example.editor.model.EditorSelection
import com.example.editor.model.TimelineClip
import com.example.editor.model.TimelineProject
import com.example.editor.model.TrackType
import com.example.editor.model.VideoFilterPreset
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import kotlin.math.roundToInt

@Composable
fun PreviewStage(
  project: TimelineProject,
  playheadMs: Long,
  activeMainVideoClip: TimelineClip?,
  activeMainImageClip: TimelineClip?,
  activeOverlayVideoClip: TimelineClip?,
  activeOverlayImageClip: TimelineClip?,
  selection: EditorSelection?,
  playbackError: String?,
  onDismissError: () -> Unit,
  onAttachMainTexture: (TextureView) -> Unit,
  onDetachMainTexture: (TextureView) -> Unit,
  onAttachOverlayTexture: (TextureView) -> Unit,
  onDetachOverlayTexture: (TextureView) -> Unit,
  onTransformSelectedOverlay: (offsetX: Float, offsetY: Float, scale: Float) -> Unit,
  onPickVisualMedia: () -> Unit,
  onPickAudioMedia: () -> Unit,
  onCreateColorCanvas: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current

  val activeEffects = project.tracks
    .filter { it.type == TrackType.EFFECT && it.isVisible }
    .flatMap { it.clips }
    .filter { playheadMs >= it.timelineStartMs && playheadMs < it.timelineEndMs }

  val activeTexts = project.tracks
    .filter { it.type == TrackType.TEXT && it.isVisible }
    .flatMap { track -> track.clips.map { track.id to it } }
    .filter { (_, clip) -> playheadMs >= clip.timelineStartMs && playheadMs < clip.timelineEndMs }

  val activeStickers = project.tracks
    .filter { it.type == TrackType.STICKER && it.isVisible }
    .flatMap { track -> track.clips.map { track.id to it } }
    .filter { (_, clip) -> playheadMs >= clip.timelineStartMs && playheadMs < clip.timelineEndMs }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(StudioObsidian),
    contentAlignment = Alignment.Center,
  ) {
    if (!project.hasAnyMedia) {
      EmptyPreviewWelcomeCard(
        onPickVisualMedia = onPickVisualMedia,
        onPickAudioMedia = onPickAudioMedia,
        onCreateColorCanvas = onCreateColorCanvas,
      )
      return@BoxWithConstraints
    }

    val canvasRatio = project.aspectRatio.ratio
    val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else canvasRatio
    val frameModifier = if (containerRatio > canvasRatio) {
      Modifier
        .height(maxHeight - 12.dp)
        .aspectRatio(canvasRatio)
    } else {
      Modifier
        .width(maxWidth - 24.dp)
        .aspectRatio(canvasRatio)
    }

    BoxWithConstraints(
      modifier = frameModifier
        .clip(RoundedCornerShape(8.dp))
        .background(Color.Black)
        .border(1.dp, StudioBorder.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
    ) {
      val stageWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
      val stageHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

      // 1. Hardware-Accelerated Main Video TextureView (persistently mounted to avoid black-frame surface resets)
      AndroidView(
        factory = { ctx ->
          TextureView(ctx).also(onAttachMainTexture)
        },
        update = { view -> onAttachMainTexture(view) },
        onRelease = { view -> onDetachMainTexture(view) },
        modifier = Modifier
          .fillMaxSize()
          .alpha(if (activeMainVideoClip != null) 1f else 0f),
      )

      // 2. Main Image / Color Canvas Layer (when current main clip is IMAGE)
      if (activeMainImageClip != null && !activeMainImageClip.mediaUri.isNullOrBlank()) {
        AsyncImage(
          model = ImageRequest.Builder(context)
            .data(Uri.parse(activeMainImageClip.mediaUri))
            .crossfade(false)
            .build(),
          contentDescription = activeMainImageClip.label,
          contentScale = ContentScale.Crop,
          colorFilter = colorFilterForPreset(activeMainImageClip.filterPreset),
          modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
              rotationZ = activeMainImageClip.rotationDegrees
              scaleX = if (activeMainImageClip.flipHorizontal) -1f else 1f
              alpha = activeMainImageClip.opacity
            },
        )
      }

      // 3. Hardware-Accelerated Overlay Video / Image PiP Layer
      val activeOverlay = activeOverlayVideoClip ?: activeOverlayImageClip
      if (activeOverlay != null) {
        val isOverlaySelected = selection?.clipId == activeOverlay.id
        val pipModifier = Modifier
          .align(Alignment.Center)
          .fillMaxSize(activeOverlay.scale.coerceIn(0.2f, 1.0f))
          .offset {
            IntOffset(
              (activeOverlay.offsetX * stageWidthPx).roundToInt(),
              (activeOverlay.offsetY * stageHeightPx).roundToInt(),
            )
          }
          .graphicsLayer {
            alpha = activeOverlay.opacity
            rotationZ = activeOverlay.rotationDegrees
            scaleX = if (activeOverlay.flipHorizontal) -1f else 1f
          }
          .clip(RoundedCornerShape(8.dp))
          .then(
            if (isOverlaySelected) Modifier.border(2.dp, CyanAccent, RoundedCornerShape(8.dp))
            else Modifier
          )
          .then(
            if (isOverlaySelected) {
              Modifier.pointerInput(activeOverlay.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                  onTransformSelectedOverlay(
                    (activeOverlay.offsetX + pan.x / stageWidthPx).coerceIn(-0.45f, 0.45f),
                    (activeOverlay.offsetY + pan.y / stageHeightPx).coerceIn(-0.45f, 0.45f),
                    (activeOverlay.scale * zoom).coerceIn(0.2f, 1.0f),
                  )
                }
              }
            } else Modifier
          )

        if (activeOverlayVideoClip != null) {
          AndroidView(
            factory = { ctx -> TextureView(ctx).also(onAttachOverlayTexture) },
            update = { view -> onAttachOverlayTexture(view) },
            onRelease = { view -> onDetachOverlayTexture(view) },
            modifier = pipModifier,
          )
        } else if (!activeOverlayImageClip?.mediaUri.isNullOrBlank()) {
          AsyncImage(
            model = Uri.parse(activeOverlayImageClip!!.mediaUri),
            contentDescription = activeOverlayImageClip.label,
            contentScale = ContentScale.Crop,
            modifier = pipModifier,
          )
        }
      }

      // 4. Live Effect Track Visual Filters (Flash Light, Cinema Glow, Warm Film, etc.)
      activeEffects.forEach { fx ->
        when (fx.filterPreset) {
          VideoFilterPreset.FLASH_LIGHT -> {
            val elapsed = (playheadMs - fx.timelineStartMs).coerceAtLeast(0L)
            val pulseAlpha = ((elapsed % 450L) / 450f) * 0.45f
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(Color.White.copy(alpha = 0.48f - pulseAlpha)),
            )
          }
          VideoFilterPreset.WARM_FILM -> {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(Color(0x28FF8A3D)),
            )
          }
          VideoFilterPreset.COOL_NOIR -> {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(Color(0x282962FF)),
            )
          }
          VideoFilterPreset.CINEMA_GLOW -> {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(Color(0x22FFD54F)),
            )
          }
          VideoFilterPreset.BW_MONO -> {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(Color(0x44121212)),
            )
          }
          else -> Unit
        }
      }

      // 5. Live Text / Subtitle Overlays (drag-to-reposition when selected)
      activeTexts.forEach { (_, clip) ->
        val isSelected = selection?.clipId == clip.id
        Box(
          modifier = Modifier
            .align(Alignment.Center)
            .offset {
              IntOffset(
                (clip.offsetX * stageWidthPx).roundToInt(),
                (clip.offsetY * stageHeightPx).roundToInt(),
              )
            }
            .graphicsLayer {
              scaleX = clip.scale
              scaleY = clip.scale
              alpha = clip.opacity
            }
            .then(
              if (isSelected) {
                Modifier
                  .border(1.5.dp, CyanAccent, RoundedCornerShape(8.dp))
                  .pointerInput(clip.id) {
                    detectTransformGestures { _, pan, zoom, _ ->
                      onTransformSelectedOverlay(
                        (clip.offsetX + pan.x / stageWidthPx).coerceIn(-0.45f, 0.45f),
                        (clip.offsetY + pan.y / stageHeightPx).coerceIn(-0.45f, 0.45f),
                        (clip.scale * zoom).coerceIn(0.5f, 2.5f),
                      )
                    }
                  }
              } else Modifier
            )
            .clip(RoundedCornerShape(8.dp))
            .background(Color(clip.textBgHex))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
          Text(
            text = clip.textContent,
            color = Color(clip.textColorHex),
            fontSize = (clip.textFontSizeSp * 0.72f).sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
          )
        }
      }

      // 6. Live Sticker Overlays
      activeStickers.forEach { (_, clip) ->
        val isSelected = selection?.clipId == clip.id
        Box(
          modifier = Modifier
            .align(Alignment.Center)
            .offset {
              IntOffset(
                (clip.offsetX * stageWidthPx).roundToInt(),
                (clip.offsetY * stageHeightPx).roundToInt(),
              )
            }
            .graphicsLayer {
              scaleX = clip.scale
              scaleY = clip.scale
              alpha = clip.opacity
            }
            .then(
              if (isSelected) {
                Modifier
                  .border(1.5.dp, CyanAccent, RoundedCornerShape(10.dp))
                  .pointerInput(clip.id) {
                    detectTransformGestures { _, pan, zoom, _ ->
                      onTransformSelectedOverlay(
                        (clip.offsetX + pan.x / stageWidthPx).coerceIn(-0.45f, 0.45f),
                        (clip.offsetY + pan.y / stageHeightPx).coerceIn(-0.45f, 0.45f),
                        (clip.scale * zoom).coerceIn(0.5f, 3.0f),
                      )
                    }
                  }
              } else Modifier
            )
            .padding(6.dp),
        ) {
          Text(
            text = clip.stickerKey,
            fontSize = 36.sp,
          )
        }
      }

      if (!playbackError.isNullOrBlank()) {
        Surface(
          color = Color(0xDD1F1118),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(8.dp)
            .border(1.dp, CoralAccent, RoundedCornerShape(10.dp)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Default.ErrorOutline,
              contentDescription = null,
              tint = CoralAccent,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = playbackError,
              color = InkPrimary,
              fontSize = 11.sp,
              modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Dismiss error",
              tint = InkSecondary,
              modifier = Modifier
                .size(16.dp)
                .clickable(onClick = onDismissError),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyPreviewWelcomeCard(
  onPickVisualMedia: () -> Unit,
  onPickAudioMedia: () -> Unit,
  onCreateColorCanvas: () -> Unit,
) {
  Column(
    modifier = Modifier
      .padding(horizontal = 24.dp)
      .clip(RoundedCornerShape(20.dp))
      .background(StudioSurfaceElevated)
      .border(1.dp, StudioBorder, RoundedCornerShape(20.dp))
      .padding(20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Icon(
      imageVector = Icons.Default.VideoLibrary,
      contentDescription = null,
      tint = CoralAccent,
      modifier = Modifier.size(36.dp),
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = "Start Your Timeline",
      fontSize = 17.sp,
      fontWeight = FontWeight.Bold,
      color = InkPrimary,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = "Import videos, photos, or multi-track audio from your device for frame-accurate editing.",
      fontSize = 12.sp,
      color = InkSecondary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(14.dp))
    Button(
      onClick = onPickVisualMedia,
      colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.testTag("empty_import_media_btn"),
    ) {
      Icon(
        imageVector = Icons.Default.AddPhotoAlternate,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text("Add Video or Photo", fontWeight = FontWeight.SemiBold)
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(
        onClick = onPickAudioMedia,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.testTag("empty_import_audio_btn"),
      ) {
        Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Audio", fontSize = 12.sp)
      }
      OutlinedButton(
        onClick = onCreateColorCanvas,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.testTag("empty_color_canvas_btn"),
      ) {
        Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Color Canvas", fontSize = 12.sp)
      }
    }
  }
}

private fun colorFilterForPreset(preset: VideoFilterPreset): ColorFilter? {
  return when (preset) {
    VideoFilterPreset.BW_MONO -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    VideoFilterPreset.VIVID -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.35f) })
    VideoFilterPreset.WARM_FILM -> ColorFilter.colorMatrix(
      ColorMatrix(
        floatArrayOf(
          1.12f, 0f, 0f, 0f, 10f,
          0f, 1.02f, 0f, 0f, 4f,
          0f, 0f, 0.88f, 0f, -6f,
          0f, 0f, 0f, 1f, 0f,
        )
      )
    )
    VideoFilterPreset.COOL_NOIR -> ColorFilter.colorMatrix(
      ColorMatrix(
        floatArrayOf(
          0.9f, 0f, 0f, 0f, -4f,
          0f, 0.98f, 0f, 0f, 2f,
          0f, 0f, 1.15f, 0f, 12f,
          0f, 0f, 0f, 1f, 0f,
        )
      )
    )
    else -> null
  }
}
