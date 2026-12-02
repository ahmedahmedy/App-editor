package com.example.editor.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import com.example.editor.model.ClipAnimationType
import com.example.editor.model.FxStyle
import com.example.editor.model.TimelineClip
import com.example.editor.model.VideoFilterPreset
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

@OptIn(UnstableApi::class)
object VideoEffectFactory {

  fun buildClipEffects(
    clip: TimelineClip,
    timestampsAreZeroBased: Boolean,
    includeCropAndTransform: Boolean = true,
    includeAnimations: Boolean = true,
  ): List<Effect> {
    val effects = mutableListOf<Effect>()

    // 1. Crop (normalized 0..1 -> Media3 NDC -1..1)
    if (includeCropAndTransform && clip.hasCrop) {
      val left = (clip.cropLeft.coerceIn(0f, 0.9f) * 2f) - 1f
      val right = (clip.cropRight.coerceIn(clip.cropLeft + 0.08f, 1f) * 2f) - 1f
      val top = ((1f - clip.cropTop.coerceIn(0f, 0.9f)) * 2f) - 1f
      val bottom = ((1f - clip.cropBottom.coerceIn(clip.cropTop + 0.08f, 1f)) * 2f) - 1f
      effects.add(Crop(left, right, bottom, top))
    }

    // 2. Rotate & Flip (H / V)
    if (includeCropAndTransform && (abs(clip.rotationDegrees) > 0.1f || clip.flipHorizontal || clip.flipVertical)) {
      val builder = ScaleAndRotateTransformation.Builder()
        .setRotationDegrees(-clip.rotationDegrees)
      val sx = if (clip.flipHorizontal) -1f else 1f
      val sy = if (clip.flipVertical) -1f else 1f
      if (sx != 1f || sy != 1f) {
        builder.setScale(sx, sy)
      }
      effects.add(builder.build())
    }

    // 3. Animated Matrix Transform (for Entrance / Exit / Combo scale, slide, spin)
    if (includeAnimations && (
        clip.animIn != ClipAnimationType.NONE ||
          clip.animOut != ClipAnimationType.NONE ||
          clip.animCombo != ClipAnimationType.NONE
        )
    ) {
      effects.add(AnimatedClipMatrixTransformation(clip, timestampsAreZeroBased))
    }

    // 4. Filter Presets
    when (clip.filterPreset) {
      VideoFilterPreset.BW_MONO -> effects.add(RgbFilter.createGrayscaleFilter())
      VideoFilterPreset.WARM_FILM -> effects.add(
        RgbMatrix { _, _ ->
          floatArrayOf(
            1.12f, 0f, 0f, 0f,
            0f, 1.03f, 0f, 0f,
            0f, 0f, 0.86f, 0f,
            0.03f, 0.01f, 0f, 1f,
          )
        }
      )
      VideoFilterPreset.COOL_NOIR -> effects.add(
        RgbMatrix { _, _ ->
          floatArrayOf(
            0.88f, 0f, 0f, 0f,
            0f, 0.98f, 0f, 0f,
            0f, 0f, 1.16f, 0f,
            0f, 0f, 0.03f, 1f,
          )
        }
      )
      VideoFilterPreset.VIVID -> effects.add(
        RgbMatrix { _, _ ->
          floatArrayOf(
            1.14f, 0f, 0f, 0f,
            0f, 1.12f, 0f, 0f,
            0f, 0f, 1.14f, 0f,
            -0.05f, -0.05f, -0.05f, 1f,
          )
        }
      )
      VideoFilterPreset.FLASH_LIGHT -> effects.add(Brightness(0.18f))
      VideoFilterPreset.CINEMA_GLOW -> {
        effects.add(Contrast(0.16f))
        effects.add(
          RgbAdjustment.Builder()
            .setRedScale(1.06f)
            .setGreenScale(1.02f)
            .setBlueScale(0.92f)
            .build()
        )
      }
      VideoFilterPreset.VHS_RETRO -> {
        effects.add(Contrast(-0.12f))
        effects.add(
          RgbAdjustment.Builder()
            .setRedScale(1.08f)
            .setGreenScale(0.96f)
            .setBlueScale(1.05f)
            .build()
        )
      }
      VideoFilterPreset.NONE -> Unit
    }

    // 5. Color Adjustments (Brightness, Contrast, Saturation) via native Media3 effects
    if (abs(clip.brightness) > 0.01f) {
      effects.add(Brightness(clip.brightness.coerceIn(-0.6f, 0.6f)))
    }
    if (abs(clip.contrast) > 0.01f) {
      effects.add(Contrast(clip.contrast.coerceIn(-0.6f, 0.6f)))
    }
    if (abs(clip.saturation) > 0.01f) {
      effects.add(
        HslAdjustment.Builder()
          .adjustSaturation((clip.saturation * 100f).coerceIn(-100f, 100f))
          .build()
      )
    }

    // 6. Custom OpenGL Shader for Exposure, Temperature, Highlights, Shadows, Sharpen, Vignette, Glitch, FX, Fade, ChromaKey
    val hasFadeAnim = clip.animIn != ClipAnimationType.NONE ||
      clip.animOut != ClipAnimationType.NONE ||
      clip.animCombo != ClipAnimationType.NONE
    val needsShader = abs(clip.exposure) > 0.01f ||
      abs(clip.temperature) > 0.01f ||
      abs(clip.highlights) > 0.01f ||
      abs(clip.shadows) > 0.01f ||
      clip.sharpenAmount > 0.02f ||
      clip.vignetteAmount > 0.02f ||
      clip.glitchAmount > 0.02f ||
      clip.fxStyle != FxStyle.NONE ||
      clip.chromaKeyEnabled ||
      clip.opacity < 0.99f ||
      (includeAnimations && hasFadeAnim)

    if (needsShader) {
      effects.add(CutFrameGlEffect(clip, timestampsAreZeroBased, includeAnimations))
    }

    // 7. Hardware Gaussian Blur
    if (clip.blurAmount > 0.02f) {
      val sigma = (clip.blurAmount * 14f).coerceIn(0.5f, 14f)
      effects.add(GaussianBlur(sigma))
    }

    return effects
  }
}

@OptIn(UnstableApi::class)
private class AnimatedClipMatrixTransformation(
  private val clip: TimelineClip,
  private val timestampsAreZeroBased: Boolean,
) : MatrixTransformation {
  private var width = 1
  private var height = 1

  override fun configure(inputWidth: Int, inputHeight: Int): Size {
    width = inputWidth.coerceAtLeast(1)
    height = inputHeight.coerceAtLeast(1)
    return Size(width, height)
  }

  override fun getMatrix(presentationTimeUs: Long): Matrix {
    val clipElapsedMs = computeClipElapsedMs(clip, presentationTimeUs, timestampsAreZeroBased)
    val anim = ClipAnimationEvaluator.evaluateAtClipTime(clip, clipElapsedMs)
    return Matrix().apply {
      postScale(anim.scaleX, anim.scaleY)
      if (abs(anim.rotationDelta) > 0.05f) {
        postRotate(-anim.rotationDelta)
      }
      if (abs(anim.offsetXDelta) > 0.001f || abs(anim.offsetYDelta) > 0.001f) {
        postTranslate(anim.offsetXDelta * 2f, -anim.offsetYDelta * 2f)
      }
    }
  }
}

@OptIn(UnstableApi::class)
private class CutFrameGlEffect(
  private val clip: TimelineClip,
  private val timestampsAreZeroBased: Boolean,
  private val includeAnimations: Boolean,
) : GlEffect {
  override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
    return CutFramePixelShaderProgram(clip, timestampsAreZeroBased, includeAnimations, useHdr)
  }

  override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false
}

@OptIn(UnstableApi::class)
private class CutFramePixelShaderProgram(
  private val clip: TimelineClip,
  private val timestampsAreZeroBased: Boolean,
  private val includeAnimations: Boolean,
  useHdr: Boolean,
) : BaseGlShaderProgram(useHdr, 1) {

  private var glProgram: GlProgram? = null
  private var inputW = 1
  private var inputH = 1

  override fun configure(inputWidth: Int, inputHeight: Int): Size {
    inputW = inputWidth.coerceAtLeast(1)
    inputH = inputHeight.coerceAtLeast(1)
    return Size(inputW, inputH)
  }

  override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
    val program = glProgram ?: try {
      GlProgram(VERTEX_SHADER, FRAGMENT_SHADER).also { p ->
        p.setBufferAttribute(
          "aFramePosition",
          GlUtil.getNormalizedCoordinateBounds(),
          GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
        )
        glProgram = p
      }
    } catch (e: GlUtil.GlException) {
      throw VideoFrameProcessingException(e)
    }

    val clipElapsedMs = computeClipElapsedMs(clip, presentationTimeUs, timestampsAreZeroBased)
    val animAlpha = if (includeAnimations) {
      ClipAnimationEvaluator.evaluateAtClipTime(clip, clipElapsedMs).alpha
    } else 1f
    val alphaScale = (clip.opacity * animAlpha).coerceIn(0f, 1f)

    val fxModeInt = when (clip.fxStyle) {
      FxStyle.NONE -> 0
      FxStyle.FLASH -> 1
      FxStyle.RETRO_VHS -> 2
      FxStyle.CINEMA_GLOW -> 3
      FxStyle.NEON_EDGE -> 4
      FxStyle.DREAM_HAZE -> 5
      FxStyle.PRISM_SHIFT -> 6
      FxStyle.FILM_GRAIN -> 7
    }

    val keyColor = clip.chromaKeyColorHex.toInt()
    val keyR = ((keyColor ushr 16) and 0xFF) / 255f
    val keyG = ((keyColor ushr 8) and 0xFF) / 255f
    val keyB = (keyColor and 0xFF) / 255f

    try {
      program.use()
      program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
      program.setFloatsUniform("uTexelSize", floatArrayOf(1f / inputW.toFloat(), 1f / inputH.toFloat()))
      program.setFloatUniform("uTimeSec", (clipElapsedMs / 1000f))
      program.setFloatUniform("uExposure", clip.exposure.coerceIn(-1f, 1f))
      program.setFloatUniform("uTemperature", clip.temperature.coerceIn(-1f, 1f))
      program.setFloatUniform("uHighlights", clip.highlights.coerceIn(-1f, 1f))
      program.setFloatUniform("uShadows", clip.shadows.coerceIn(-1f, 1f))
      program.setFloatUniform("uSharpen", clip.sharpenAmount.coerceIn(0f, 1f))
      program.setFloatUniform("uVignette", clip.vignetteAmount.coerceIn(0f, 1f))
      program.setFloatUniform("uGlitch", clip.glitchAmount.coerceIn(0f, 1f))
      program.setIntUniform("uFxMode", fxModeInt)
      program.setFloatUniform("uFxIntensity", clip.fxIntensity.coerceIn(0f, 1f))
      program.setFloatUniform("uAlphaScale", alphaScale)
      program.setIntUniform("uChromaEnabled", if (clip.chromaKeyEnabled) 1 else 0)
      program.setFloatsUniform("uChromaKeyRgb", floatArrayOf(keyR, keyG, keyB))
      program.setFloatUniform("uChromaSens", clip.chromaKeySensitivity.coerceIn(0.05f, 0.85f))
      program.setFloatUniform("uChromaSmooth", clip.chromaKeySmoothness.coerceIn(0.01f, 0.45f))
      program.bindAttributesAndUniforms()

      GLES20.glClearColor(0f, 0f, 0f, 0f)
      GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
      GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
      GlUtil.checkGlError()
    } catch (e: GlUtil.GlException) {
      throw VideoFrameProcessingException(e)
    }
  }

  override fun release() {
    super.release()
    runCatching { glProgram?.delete() }
    glProgram = null
  }

  companion object {
    private const val VERTEX_SHADER = """
      #version 100
      attribute vec4 aFramePosition;
      varying vec2 vTexSamplingCoord;
      void main() {
        gl_Position = aFramePosition;
        vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
      }
    """

    private const val FRAGMENT_SHADER = """
      #version 100
      precision mediump float;
      uniform sampler2D uTexSampler;
      uniform vec2 uTexelSize;
      uniform float uTimeSec;
      uniform float uExposure;
      uniform float uTemperature;
      uniform float uHighlights;
      uniform float uShadows;
      uniform float uSharpen;
      uniform float uVignette;
      uniform float uGlitch;
      uniform int uFxMode;
      uniform float uFxIntensity;
      uniform float uAlphaScale;
      uniform int uChromaEnabled;
      uniform vec3 uChromaKeyRgb;
      uniform float uChromaSens;
      uniform float uChromaSmooth;
      varying vec2 vTexSamplingCoord;

      float hash12(vec2 p) {
        vec3 p3 = fract(vec3(p.xyx) * 0.1031);
        p3 += dot(p3, p3.yzx + 33.33);
        return fract((p3.x + p3.y) * p3.z);
      }

      void main() {
        vec2 uv = vTexSamplingCoord;

        // Glitch + Prism UV displacement
        float glitchAmt = uGlitch;
        if (uFxMode == 2) {
          glitchAmt = max(glitchAmt, 0.25 * uFxIntensity);
        }
        if (glitchAmt > 0.01) {
          float band = floor(uv.y * 28.0 + uTimeSec * 18.0);
          float rnd = hash12(vec2(band, floor(uTimeSec * 24.0)));
          if (rnd > 0.72) {
            uv.x += (rnd - 0.86) * 0.12 * glitchAmt;
          }
        }

        vec4 base = texture2D(uTexSampler, clamp(uv, 0.0, 1.0));
        vec3 rgb = base.rgb;

        // Chromatic aberration for Glitch or Prism FX
        if (glitchAmt > 0.01 || uFxMode == 6) {
          float shift = max(glitchAmt * 0.018, (uFxMode == 6 ? 0.014 * uFxIntensity : 0.0));
          float rCh = texture2D(uTexSampler, clamp(uv + vec2(shift, 0.0), 0.0, 1.0)).r;
          float bCh = texture2D(uTexSampler, clamp(uv - vec2(shift, 0.0), 0.0, 1.0)).b;
          rgb.r = mix(rgb.r, rCh, 0.85);
          rgb.b = mix(rgb.b, bCh, 0.85);
        }

        // Sharpen (unsharp mask 4-neighbor kernel)
        if (uSharpen > 0.01) {
          vec3 n1 = texture2D(uTexSampler, clamp(uv + vec2(uTexelSize.x, 0.0), 0.0, 1.0)).rgb;
          vec3 n2 = texture2D(uTexSampler, clamp(uv - vec2(uTexelSize.x, 0.0), 0.0, 1.0)).rgb;
          vec3 n3 = texture2D(uTexSampler, clamp(uv + vec2(0.0, uTexelSize.y), 0.0, 1.0)).rgb;
          vec3 n4 = texture2D(uTexSampler, clamp(uv - vec2(0.0, uTexelSize.y), 0.0, 1.0)).rgb;
          vec3 blurAvg = (n1 + n2 + n3 + n4) * 0.25;
          rgb = rgb + (rgb - blurAvg) * (uSharpen * 2.4);
        }

        // Neon Edge FX
        if (uFxMode == 4) {
          vec3 nx = texture2D(uTexSampler, clamp(uv + vec2(uTexelSize.x * 2.0, 0.0), 0.0, 1.0)).rgb;
          vec3 ny = texture2D(uTexSampler, clamp(uv + vec2(0.0, uTexelSize.y * 2.0), 0.0, 1.0)).rgb;
          vec3 edge = abs(rgb - nx) + abs(rgb - ny);
          vec3 neonTint = vec3(edge.r * 0.4 + edge.b * 1.4, edge.g * 1.6, edge.b * 1.8 + edge.r * 0.9);
          rgb = mix(rgb, neonTint * 2.2, clamp(uFxIntensity, 0.0, 1.0));
        }

        // Exposure
        if (abs(uExposure) > 0.01) {
          rgb *= pow(2.0, uExposure * 1.25);
        }

        // Temperature (Warm / Cool)
        if (abs(uTemperature) > 0.01) {
          rgb.r += uTemperature * 0.14;
          rgb.b -= uTemperature * 0.14;
        }

        // Highlights & Shadows
        float lum = dot(rgb, vec3(0.299, 0.587, 0.114));
        if (abs(uShadows) > 0.01) {
          float shadowMask = (1.0 - smoothstep(0.0, 0.55, lum));
          rgb += shadowMask * uShadows * 0.28;
        }
        if (abs(uHighlights) > 0.01) {
          float highMask = smoothstep(0.45, 1.0, lum);
          rgb += highMask * uHighlights * 0.28;
        }

        // Stylized FX Modes
        if (uFxMode == 1) {
          // Flash strobe pulse
          float pulse = pow(0.5 + 0.5 * sin(uTimeSec * 14.0), 3.0);
          rgb = mix(rgb, vec3(1.0), pulse * 0.55 * uFxIntensity);
        } else if (uFxMode == 2) {
          // Retro VHS scanlines + warm tape fade
          float scan = 0.90 + 0.10 * sin(uv.y * 420.0);
          rgb *= scan;
          rgb = mix(rgb, vec3(rgb.r * 1.08 + 0.04, rgb.g * 0.96, rgb.b * 1.02 + 0.03), 0.55 * uFxIntensity);
        } else if (uFxMode == 3) {
          // Cinema Glow (warm golden lift + soft contrast)
          vec3 glow = rgb * rgb * 0.4 + vec3(0.06, 0.04, 0.0);
          rgb = mix(rgb, rgb + glow * 0.55, uFxIntensity);
        } else if (uFxMode == 5) {
          // Dream Haze (pastel soft bloom lift)
          rgb = mix(rgb, sqrt(clamp(rgb, 0.0, 1.0)) * 0.92 + vec3(0.06, 0.05, 0.09), 0.55 * uFxIntensity);
        } else if (uFxMode == 7) {
          // Film Grain
          float n = (hash12(uv * 512.0 + vec2(uTimeSec * 37.0, uTimeSec * 19.0)) - 0.5) * 0.22 * uFxIntensity;
          rgb += vec3(n);
        }

        // Vignette
        if (uVignette > 0.01) {
          float dist = distance(uv, vec2(0.5, 0.5));
          float vig = smoothstep(0.32, 0.88, dist);
          rgb *= (1.0 - vig * uVignette * 0.88);
        }

        rgb = clamp(rgb, 0.0, 1.0);

        float outAlpha = base.a * uAlphaScale;
        if (uChromaEnabled == 1) {
          float distColor = distance(rgb, uChromaKeyRgb);
          float keyMask = smoothstep(uChromaSens, uChromaSens + uChromaSmooth, distColor);
          outAlpha *= keyMask;
        }

        gl_FragColor = vec4(rgb * outAlpha, outAlpha);
      }
    """
  }
}

private fun computeClipElapsedMs(
  clip: TimelineClip,
  presentationTimeUs: Long,
  timestampsAreZeroBased: Boolean,
): Long {
  val rawMs = (presentationTimeUs / 1_000L).coerceAtLeast(0L)
  return if (timestampsAreZeroBased) {
    (rawMs / clip.speed.coerceIn(0.25f, 4.0f)).toLong().coerceAtLeast(0L)
  } else {
    ((rawMs - clip.trimStartMs).coerceAtLeast(0L) / clip.speed.coerceIn(0.25f, 4.0f)).toLong()
  }
}

fun applyChromaKeyToBitmap(
  source: Bitmap,
  keyColorHex: Long,
  sensitivity: Float,
  smoothness: Float,
): Bitmap {
  val width = source.width
  val height = source.height
  if (width <= 0 || height <= 0) return source
  val out = source.copy(Bitmap.Config.ARGB_8888, true)
  val pixels = IntArray(width * height)
  out.getPixels(pixels, 0, width, 0, 0, width, height)

  val keyInt = keyColorHex.toInt()
  val kr = ((keyInt ushr 16) and 0xFF) / 255f
  val kg = ((keyInt ushr 8) and 0xFF) / 255f
  val kb = (keyInt and 0xFF) / 255f
  val sens = sensitivity.coerceIn(0.05f, 0.85f)
  val smooth = smoothness.coerceIn(0.01f, 0.45f)

  for (i in pixels.indices) {
    val px = pixels[i]
    val a = (px ushr 24) and 0xFF
    if (a == 0) continue
    val r = ((px ushr 16) and 0xFF) / 255f
    val g = ((px ushr 8) and 0xFF) / 255f
    val b = (px and 0xFF) / 255f
    val dr = r - kr
    val dg = g - kg
    val db = b - kb
    val dist = sqrt(dr * dr + dg * dg + db * db)
    val factor = when {
      dist <= sens -> 0f
      dist >= sens + smooth -> 1f
      else -> (dist - sens) / max(smooth, 0.001f)
    }
    val newA = (a * factor).toInt().coerceIn(0, 255)
    pixels[i] = (newA shl 24) or (px and 0x00FFFFFF)
  }

  out.setPixels(pixels, 0, width, 0, 0, width, height)
  return out
}
