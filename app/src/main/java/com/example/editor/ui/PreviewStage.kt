package com.example.editor.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.TextureView
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import com.example.editor.media.ClipAnimationEvaluator
import com.example.editor.media.applyChromaKeyToBitmap
import com.example.editor.model.EditorSelection
import com.example.editor.model.FxStyle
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun PreviewStage(
  project: TimelineProject,
  playheadMs: Long,
  activeMainVideoClip: TimelineClip?,
  activeMainImageClip: TimelineClip?,
  activeOverlayVideoClip: TimelineClip?,
  activeOverlayImageClip: TimelineClip?,
  mainVideoAspectRatio: Float? = null,
  overlayVideoAspectRatio: Float? = null,
  isFullscreen: Boolean = false,
  onToggleFullscreen: () -> Unit = {},
  selection: EditorSelection?,
  multiSelection: Set<EditorSelection> = emptySet(),
  onSelectClip: (trackId: String, clipId: String) -> Unit = { _, _ -> },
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
      .background(Color(0xFF1A1B1E)),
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
        .height(maxHeight.coerceAtLeast(80.dp))
        .aspectRatio(canvasRatio)
    } else {
      Modifier
        .width(maxWidth.coerceAtLeast(80.dp))
        .aspectRatio(canvasRatio)
    }

    val activeMainClip = activeMainVideoClip ?: activeMainImageClip
    val mainTrackId = project.mainTrack?.id

    BoxWithConstraints(
      modifier = frameModifier
        .background(Color.Black)
        .then(
          if (mainTrackId != null && activeMainClip != null) {
            Modifier.clickable(
              interactionSource = null,
              indication = null,
            ) {
              onSelectClip(mainTrackId, activeMainClip.id)
            }
          } else Modifier
        ),
    ) {
      val stageWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
      val stageHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
      val canvasBoxRatio = stageWidthPx / stageHeightPx

      // 1. Hardware-Accelerated Main Video TextureView (fits true video aspect ratio without stretching!)
      val vRatio = mainVideoAspectRatio?.coerceIn(0.2f, 5f) ?: canvasBoxRatio
      val videoBoxModifier = if (vRatio > canvasBoxRatio) {
        Modifier
          .align(Alignment.Center)
          .width(maxWidth)
          .aspectRatio(vRatio)
      } else {
        Modifier
          .align(Alignment.Center)
          .height(maxHeight)
          .aspectRatio(vRatio)
      }
      AndroidView(
        factory = { ctx ->
          TextureView(ctx).also(onAttachMainTexture)
        },
        update = { view -> onAttachMainTexture(view) },
        onRelease = { view -> onDetachMainTexture(view) },
        modifier = videoBoxModifier
          .alpha(if (activeMainVideoClip != null) 1f else 0f),
      )

      // 2. Main Image / Freeze / Color Canvas Layer
      if (activeMainImageClip != null && !activeMainImageClip.mediaUri.isNullOrBlank()) {
        val elapsed = (playheadMs - activeMainImageClip.timelineStartMs).coerceAtLeast(0L)
        val anim = ClipAnimationEvaluator.evaluateAtClipTime(activeMainImageClip, elapsed)
        val blurModifier = if (activeMainImageClip.blurAmount > 0.02f) {
          Modifier.blur((activeMainImageClip.blurAmount * 14f).dp)
        } else Modifier

        Box(
          modifier = Modifier
            .fillMaxSize()
            .then(blurModifier)
            .graphicsLayer {
              rotationZ = activeMainImageClip.rotationDegrees + anim.rotationDelta
              val cropZoom = if (activeMainImageClip.hasCrop) {
                1f / (activeMainImageClip.cropRight - activeMainImageClip.cropLeft).coerceIn(0.2f, 1f)
              } else 1f
              scaleX = (if (activeMainImageClip.flipHorizontal) -1f else 1f) * anim.scaleX * cropZoom
              scaleY = (if (activeMainImageClip.flipVertical) -1f else 1f) * anim.scaleY * cropZoom
              translationX = anim.offsetXDelta * stageWidthPx
              translationY = anim.offsetYDelta * stageHeightPx
              alpha = (activeMainImageClip.opacity * anim.alpha).coerceIn(0f, 1f)
            },
        ) {
          AsyncImage(
            model = ImageRequest.Builder(context)
              .data(Uri.parse(activeMainImageClip.mediaUri))
              .crossfade(false)
              .build(),
            contentDescription = activeMainImageClip.label,
            contentScale = ContentScale.Fit,
            colorFilter = colorFilterForClip(activeMainImageClip),
            modifier = Modifier.fillMaxSize(),
          )
          // Vignette + FX preview overlay on still images
          ImageFxOverlay(clip = activeMainImageClip, playheadMs = playheadMs)
        }
      }

      // 3. Hardware-Accelerated Overlay Video / Image PiP Layer
      val activeOverlay = activeOverlayVideoClip ?: activeOverlayImageClip
      if (activeOverlay != null) {
        val activeOverlayTrackId = remember(project.tracks, activeOverlay.id) {
          project.tracks.firstOrNull { track ->
            track.type == TrackType.OVERLAY_VIDEO && track.clips.any { it.id == activeOverlay.id }
          }?.id
        }
        val isOverlaySelected = selection?.clipId == activeOverlay.id ||
          multiSelection.any { it.clipId == activeOverlay.id }
        val elapsed = (playheadMs - activeOverlay.timelineStartMs).coerceAtLeast(0L)
        val anim = ClipAnimationEvaluator.evaluateAtClipTime(activeOverlay, elapsed)
        val blurModifier = if (activeOverlay.blurAmount > 0.02f) {
          Modifier.blur((activeOverlay.blurAmount * 12f).dp)
        } else Modifier

        val overlayAspect = if (activeOverlayVideoClip != null) {
          overlayVideoAspectRatio?.coerceIn(0.25f, 4f) ?: canvasBoxRatio
        } else {
          canvasBoxRatio
        }

        val pipModifier = Modifier
          .align(Alignment.Center)
          .fillMaxSize((activeOverlay.scale * anim.scaleX).coerceIn(0.15f, 1.3f))
          .let { base ->
            if (activeOverlayVideoClip != null) base.aspectRatio(overlayAspect, matchHeightConstraintsFirst = overlayAspect < 1f)
            else base
          }
          .offset {
            IntOffset(
              ((activeOverlay.offsetX + anim.offsetXDelta) * stageWidthPx).roundToInt(),
              ((activeOverlay.offsetY + anim.offsetYDelta) * stageHeightPx).roundToInt(),
            )
          }
          .then(blurModifier)
          .graphicsLayer {
            alpha = (activeOverlay.opacity * anim.alpha).coerceIn(0f, 1f)
            rotationZ = activeOverlay.rotationDegrees + anim.rotationDelta
            scaleX = if (activeOverlay.flipHorizontal) -1f else 1f
            scaleY = if (activeOverlay.flipVertical) -1f else 1f
          }
          .clip(RoundedCornerShape(6.dp))
          .then(
            if (isOverlaySelected) Modifier.border(1.5.dp, Color(0xFFF5C518), RoundedCornerShape(6.dp))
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
            } else if (activeOverlayTrackId != null) {
              Modifier.clickable {
                onSelectClip(activeOverlayTrackId, activeOverlay.id)
              }
            } else Modifier
          )
          .testTag("preview_overlay_${activeOverlay.id}")

        if (activeOverlayVideoClip != null) {
          AndroidView(
            factory = { ctx ->
              TextureView(ctx).apply { isOpaque = false }.also(onAttachOverlayTexture)
            },
            update = { view ->
              view.isOpaque = false
              onAttachOverlayTexture(view)
            },
            onRelease = { view -> onDetachOverlayTexture(view) },
            modifier = pipModifier,
          )
        } else if (!activeOverlayImageClip?.mediaUri.isNullOrBlank()) {
          val imgClip = activeOverlayImageClip!!
          if (imgClip.chromaKeyEnabled) {
            var keyedBitmap by remember(
              imgClip.id,
              imgClip.mediaUri,
              imgClip.chromaKeyColorHex,
              imgClip.chromaKeySensitivity,
              imgClip.chromaKeySmoothness,
            ) { mutableStateOf<ImageBitmap?>(null) }

            LaunchedEffect(
              imgClip.mediaUri,
              imgClip.chromaKeyColorHex,
              imgClip.chromaKeySensitivity,
              imgClip.chromaKeySmoothness,
            ) {
              keyedBitmap = withContext(Dispatchers.IO) {
                runCatching {
                  val uri = Uri.parse(imgClip.mediaUri)
                  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                  context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                  }
                  var sample = 1
                  while (bounds.outWidth / sample > 720 || bounds.outHeight / sample > 720) sample *= 2
                  val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                  val raw = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                  } ?: return@withContext null
                  val keyed = applyChromaKeyToBitmap(
                    raw,
                    imgClip.chromaKeyColorHex,
                    imgClip.chromaKeySensitivity,
                    imgClip.chromaKeySmoothness,
                  )
                  if (keyed !== raw) raw.recycle()
                  keyed.asImageBitmap()
                }.getOrNull()
              }
            }

            keyedBitmap?.let { bmp ->
              Image(
                bitmap = bmp,
                contentDescription = imgClip.label,
                contentScale = ContentScale.Crop,
                colorFilter = colorFilterForClip(imgClip),
                modifier = pipModifier,
              )
            }
          } else {
            AsyncImage(
              model = Uri.parse(imgClip.mediaUri),
              contentDescription = imgClip.label,
              contentScale = ContentScale.Crop,
              colorFilter = colorFilterForClip(imgClip),
              modifier = pipModifier,
            )
          }
        }
      }

      // 4. Live Effect Track Visual Filters
      activeEffects.forEach { fx ->
        when (fx.filterPreset) {
          VideoFilterPreset.FLASH_LIGHT -> {
            val elapsed = (playheadMs - fx.timelineStartMs).coerceAtLeast(0L)
            val pulseAlpha = ((elapsed % 450L) / 450f) * 0.45f
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(Color.White.copy(alpha = (0.48f - pulseAlpha).coerceIn(0f, 0.5f))),
            )
          }
          VideoFilterPreset.WARM_FILM -> Box(Modifier.fillMaxSize().background(Color(0x28FF8A3D)))
          VideoFilterPreset.COOL_NOIR -> Box(Modifier.fillMaxSize().background(Color(0x282962FF)))
          VideoFilterPreset.CINEMA_GLOW -> Box(Modifier.fillMaxSize().background(Color(0x22FFD54F)))
          VideoFilterPreset.BW_MONO -> Box(Modifier.fillMaxSize().background(Color(0x44121212)))
          VideoFilterPreset.VHS_RETRO -> Box(Modifier.fillMaxSize().background(Color(0x28D946EF)))
          else -> Unit
        }
      }

      // 5. Live Text / Subtitle Overlays (animated + tap-to-select + drag-to-reposition)
      activeTexts.forEach { (trackId, clip) ->
        val isSelected = selection?.clipId == clip.id || multiSelection.any { it.clipId == clip.id }
        val elapsed = (playheadMs - clip.timelineStartMs).coerceAtLeast(0L)
        val anim = ClipAnimationEvaluator.evaluateAtClipTime(clip, elapsed)

        Box(
          modifier = Modifier
            .align(Alignment.Center)
            .offset {
              IntOffset(
                ((clip.offsetX + anim.offsetXDelta) * stageWidthPx).roundToInt(),
                ((clip.offsetY + anim.offsetYDelta) * stageHeightPx).roundToInt(),
              )
            }
            .graphicsLayer {
              scaleX = clip.scale * anim.scaleX
              scaleY = clip.scale * anim.scaleY
              rotationZ = clip.rotationDegrees + anim.rotationDelta
              alpha = (clip.opacity * anim.alpha).coerceIn(0f, 1f)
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
              } else {
                Modifier.clickable { onSelectClip(trackId, clip.id) }
              }
            )
            .clip(RoundedCornerShape(8.dp))
            .background(Color(clip.textBgHex))
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("preview_text_${clip.id}"),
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

      // 6. Live Sticker Overlays (animated + tap-to-select + drag-to-reposition)
      activeStickers.forEach { (trackId, clip) ->
        val isSelected = selection?.clipId == clip.id || multiSelection.any { it.clipId == clip.id }
        val elapsed = (playheadMs - clip.timelineStartMs).coerceAtLeast(0L)
        val anim = ClipAnimationEvaluator.evaluateAtClipTime(clip, elapsed)

        Box(
          modifier = Modifier
            .align(Alignment.Center)
            .offset {
              IntOffset(
                ((clip.offsetX + anim.offsetXDelta) * stageWidthPx).roundToInt(),
                ((clip.offsetY + anim.offsetYDelta) * stageHeightPx).roundToInt(),
              )
            }
            .graphicsLayer {
              scaleX = clip.scale * anim.scaleX
              scaleY = clip.scale * anim.scaleY
              rotationZ = clip.rotationDegrees + anim.rotationDelta
              alpha = (clip.opacity * anim.alpha).coerceIn(0f, 1f)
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
              } else {
                Modifier.clickable { onSelectClip(trackId, clip.id) }
              }
            )
            .padding(6.dp)
            .testTag("preview_sticker_${clip.id}"),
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

    // Bottom-right VN-style Fullscreen button
    IconButton(
      onClick = onToggleFullscreen,
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(8.dp)
        .size(36.dp)
        .testTag("fullscreen_btn"),
    ) {
      Icon(
        imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
        contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen preview",
        tint = Color.White,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@Composable
private fun ImageFxOverlay(clip: TimelineClip, playheadMs: Long) {
  val elapsed = (playheadMs - clip.timelineStartMs).coerceAtLeast(0L)
  val tSec = elapsed / 1000f

  if (clip.vignetteAmount > 0.02f) {
    val vAlpha = (clip.vignetteAmount * 0.85f).coerceIn(0f, 0.9f)
    Box(
      modifier = Modifier
        .fillMaxSize()
        .drawBehind {
          drawRect(
            brush = Brush.radialGradient(
              colors = listOf(Color.Transparent, Color.Black.copy(alpha = vAlpha)),
              radius = size.maxDimension * 0.68f,
            )
          )
        },
    )
  }

  if (clip.fxStyle != FxStyle.NONE) {
    val overlayColor = when (clip.fxStyle) {
      FxStyle.FLASH -> {
        val pulse = (0.5f + 0.5f * sin(tSec * 14f)).pow(3) * 0.55f * clip.fxIntensity
        Color.White.copy(alpha = pulse.coerceIn(0f, 0.7f))
      }
      FxStyle.RETRO_VHS -> Color(0x33D946EF).copy(alpha = 0.25f * clip.fxIntensity)
      FxStyle.CINEMA_GLOW -> Color(0x33FFD54F).copy(alpha = 0.25f * clip.fxIntensity)
      FxStyle.NEON_EDGE -> Color(0x3300E5FF).copy(alpha = 0.28f * clip.fxIntensity)
      FxStyle.DREAM_HAZE -> Color(0x33E9D5FF).copy(alpha = 0.30f * clip.fxIntensity)
      FxStyle.PRISM_SHIFT -> Color(0x332EE6D6).copy(alpha = 0.24f * clip.fxIntensity)
      FxStyle.FILM_GRAIN -> Color(0x22111827).copy(alpha = 0.20f * clip.fxIntensity)
      FxStyle.NONE -> Color.Transparent
    }
    if (overlayColor != Color.Transparent) {
      Box(Modifier.fillMaxSize().background(overlayColor))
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

internal fun colorFilterForPreset(
  preset: VideoFilterPreset,
  intensity: Float = 1f,
): ColorFilter? {
  if (preset == VideoFilterPreset.NONE || intensity <= 0.01f) return null
  val matrix = buildFilterGradeColorMatrix(preset, intensity)
  return ColorFilter.colorMatrix(matrix)
}

private fun buildFilterGradeColorMatrix(
  preset: VideoFilterPreset,
  intensity: Float,
): ColorMatrix {
  val spec = preset.gradeSpec()
  val t = intensity.coerceIn(0f, 1f)
  val sat = 1f + (spec.saturationScale - 1f) * t
  val rS = 1f + (spec.rScale - 1f) * t
  val gS = 1f + (spec.gScale - 1f) * t
  val bS = 1f + (spec.bScale - 1f) * t
  val c = (1f + spec.contrastDelta * t).coerceIn(0.25f, 2.2f)
  val rShift = (spec.rShift * 255f * t)
  val gShift = (spec.gShift * 255f * t)
  val bShift = (spec.bShift * 255f * t)
  val bright = (spec.brightnessDelta * 255f * t) + (1f - c) * 128f

  val mat = ColorMatrix().apply { setToSaturation(sat) }
  mat.timesAssign(
    ColorMatrix(
      floatArrayOf(
        rS * c, 0f, 0f, 0f, rShift * c + bright,
        0f, gS * c, 0f, 0f, gShift * c + bright,
        0f, 0f, bS * c, 0f, bShift * c + bright,
        0f, 0f, 0f, 1f, 0f,
      )
    )
  )
  return mat
}

private fun colorFilterForClip(clip: TimelineClip): ColorFilter? {
  val isIdentity = (clip.filterPreset == VideoFilterPreset.NONE || clip.filterIntensity <= 0.01f) &&
    !clip.hasColorAdjustments
  if (isIdentity) return null

  val matrix = ColorMatrix()
  if (clip.filterPreset != VideoFilterPreset.NONE && clip.filterIntensity > 0.01f) {
    matrix.timesAssign(buildFilterGradeColorMatrix(clip.filterPreset, clip.filterIntensity))
  }

  if (abs(clip.saturation) > 0.01f) {
    matrix.timesAssign(ColorMatrix().apply { setToSaturation((1f + clip.saturation).coerceIn(0f, 2f)) })
  }

  val c = (1f + clip.contrast * 1.2f).coerceIn(0.25f, 2.2f)
  val expScale = 2f.pow(clip.exposure * 1.1f)
  val bShift = clip.brightness * 180f + (1f - c) * 128f
  val tempR = clip.temperature * 26f
  val tempB = -clip.temperature * 26f

  if (abs(clip.contrast) > 0.01f || abs(clip.brightness) > 0.01f || abs(clip.exposure) > 0.01f || abs(clip.temperature) > 0.01f) {
    matrix.timesAssign(
      ColorMatrix(
        floatArrayOf(
          c * expScale, 0f, 0f, 0f, bShift + tempR,
          0f, c * expScale, 0f, 0f, bShift,
          0f, 0f, c * expScale, 0f, bShift + tempB,
          0f, 0f, 0f, 1f, 0f,
        )
      )
    )
  }

  return ColorFilter.colorMatrix(matrix)
}
