package com.example.editor.media

import com.example.editor.model.ClipAnimationType
import com.example.editor.model.TimelineClip
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

data class ClipAnimTransform(
  val alpha: Float = 1f,
  val scaleX: Float = 1f,
  val scaleY: Float = 1f,
  val offsetXDelta: Float = 0f,
  val offsetYDelta: Float = 0f,
  val rotationDelta: Float = 0f,
)

object ClipAnimationEvaluator {

  fun evaluateAtClipTime(
    clip: TimelineClip,
    clipElapsedMs: Long,
  ): ClipAnimTransform {
    val totalMs = clip.effectiveDurationMs.coerceAtLeast(100L)
    val clampedElapsed = clipElapsedMs.coerceIn(0L, totalMs)
    val remainingMs = (totalMs - clampedElapsed).coerceAtLeast(0L)

    var alpha = 1f
    var scale = 1f
    var dx = 0f
    var dy = 0f
    var rot = 0f

    // 1. Entrance Animation
    if (clip.animIn != ClipAnimationType.NONE) {
      val inDur = clip.animInDurationMs.coerceIn(120L, (totalMs * 0.8f).toLong().coerceAtLeast(120L))
      if (clampedElapsed < inDur) {
        val t = easeOutCubic(clampedElapsed.toFloat() / inDur.toFloat())
        when (clip.animIn) {
          ClipAnimationType.FADE -> alpha *= t
          ClipAnimationType.SLIDE_UP -> {
            alpha *= t.coerceIn(0f, 1f)
            dy += (1f - t) * 0.42f
          }
          ClipAnimationType.SLIDE_DOWN -> {
            alpha *= t.coerceIn(0f, 1f)
            dy -= (1f - t) * 0.42f
          }
          ClipAnimationType.SLIDE_LEFT -> {
            alpha *= t.coerceIn(0f, 1f)
            dx += (1f - t) * 0.48f
          }
          ClipAnimationType.SLIDE_RIGHT -> {
            alpha *= t.coerceIn(0f, 1f)
            dx -= (1f - t) * 0.48f
          }
          ClipAnimationType.ZOOM_IN -> {
            alpha *= t
            scale *= (0.45f + 0.55f * t)
          }
          ClipAnimationType.ZOOM_OUT -> {
            alpha *= t
            scale *= (1.65f - 0.65f * t)
          }
          ClipAnimationType.BOUNCE -> {
            val bounce = easeOutBounce(clampedElapsed.toFloat() / inDur.toFloat())
            scale *= (0.35f + 0.65f * bounce)
            alpha *= (t * 1.4f).coerceIn(0f, 1f)
          }
          ClipAnimationType.SPIN -> {
            alpha *= t
            scale *= (0.5f + 0.5f * t)
            rot += (1f - t) * -360f
          }
          ClipAnimationType.SHAKE -> {
            val decay = 1f - t
            dx += sin(t * PI.toFloat() * 10f) * 0.045f * decay
          }
          ClipAnimationType.PULSE -> {
            scale *= 1f + sin(t * PI.toFloat() * 2f) * 0.12f
          }
          ClipAnimationType.NONE -> Unit
        }
      }
    }

    // 2. Exit Animation
    if (clip.animOut != ClipAnimationType.NONE) {
      val outDur = clip.animOutDurationMs.coerceIn(120L, (totalMs * 0.8f).toLong().coerceAtLeast(120L))
      if (remainingMs < outDur) {
        val progress = 1f - (remainingMs.toFloat() / outDur.toFloat())
        val t = easeInCubic(progress)
        when (clip.animOut) {
          ClipAnimationType.FADE -> alpha *= (1f - t)
          ClipAnimationType.SLIDE_UP -> {
            alpha *= (1f - t * 0.85f)
            dy -= t * 0.42f
          }
          ClipAnimationType.SLIDE_DOWN -> {
            alpha *= (1f - t * 0.85f)
            dy += t * 0.42f
          }
          ClipAnimationType.SLIDE_LEFT -> {
            alpha *= (1f - t * 0.85f)
            dx -= t * 0.48f
          }
          ClipAnimationType.SLIDE_RIGHT -> {
            alpha *= (1f - t * 0.85f)
            dx += t * 0.48f
          }
          ClipAnimationType.ZOOM_IN -> {
            alpha *= (1f - t)
            scale *= (1f + 0.65f * t)
          }
          ClipAnimationType.ZOOM_OUT -> {
            alpha *= (1f - t)
            scale *= (1f - 0.55f * t)
          }
          ClipAnimationType.SPIN -> {
            alpha *= (1f - t)
            scale *= (1f - 0.5f * t)
            rot += t * 360f
          }
          ClipAnimationType.BOUNCE -> {
            alpha *= (1f - t)
            scale *= (1f - 0.4f * t)
          }
          ClipAnimationType.SHAKE -> {
            dx += sin(progress * PI.toFloat() * 10f) * 0.045f * progress
          }
          ClipAnimationType.PULSE -> {
            alpha *= (1f - t)
            scale *= (1f + sin(progress * PI.toFloat() * 2f) * 0.14f)
          }
          ClipAnimationType.NONE -> Unit
        }
      }
    }

    // 3. Combo (continuous) Animation
    if (clip.animCombo != ClipAnimationType.NONE) {
      val phaseSec = clampedElapsed / 1000f
      when (clip.animCombo) {
        ClipAnimationType.PULSE -> {
          scale *= 1f + sin(phaseSec * 4.5f) * 0.08f
        }
        ClipAnimationType.BOUNCE -> {
          dy -= abs(sin(phaseSec * 4.2f)) * 0.055f
        }
        ClipAnimationType.SHAKE -> {
          dx += sin(phaseSec * 28f) * 0.022f
          rot += sin(phaseSec * 22f) * 2.5f
        }
        ClipAnimationType.SPIN -> {
          rot += (phaseSec * 120f) % 360f
        }
        ClipAnimationType.ZOOM_IN -> {
          val u = (clampedElapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
          scale *= (1f + 0.22f * u)
        }
        ClipAnimationType.ZOOM_OUT -> {
          val u = (clampedElapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
          scale *= (1.22f - 0.22f * u)
        }
        ClipAnimationType.FADE -> {
          alpha *= (0.72f + 0.28f * sin(phaseSec * 4f))
        }
        else -> Unit
      }
    }

    return ClipAnimTransform(
      alpha = alpha.coerceIn(0f, 1f),
      scaleX = scale.coerceIn(0.15f, 3.0f),
      scaleY = scale.coerceIn(0.15f, 3.0f),
      offsetXDelta = dx,
      offsetYDelta = dy,
      rotationDelta = rot,
    )
  }

  private fun easeOutCubic(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return 1f - (1f - t).pow(3)
  }

  private fun easeInCubic(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * t
  }

  private fun easeOutBounce(x: Float): Float {
    var t = x.coerceIn(0f, 1f)
    val n1 = 7.5625f
    val d1 = 2.75f
    return when {
      t < 1f / d1 -> n1 * t * t
      t < 2f / d1 -> {
        t -= 1.5f / d1
        n1 * t * t + 0.75f
      }
      t < 2.5f / d1 -> {
        t -= 2.25f / d1
        n1 * t * t + 0.9375f
      }
      else -> {
        t -= 2.625f / d1
        n1 * t * t + 0.984375f
      }
    }
  }
}
