package com.example.editor.data

import android.content.Context
import com.example.editor.model.AspectRatioOption
import com.example.editor.model.ExportResolution

data class StudioSettings(
  val defaultRatio: AspectRatioOption = AspectRatioOption.RATIO_9_16,
  val defaultResolution: ExportResolution = ExportResolution.RES_1080P,
  val defaultFps: Int = 30,
  val snapToFrameByDefault: Boolean = true,
)

class StudioSettingsStore(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences("cutframe_studio_prefs", Context.MODE_PRIVATE)

  fun load(): StudioSettings {
    val ratioName = prefs.getString("default_ratio", AspectRatioOption.RATIO_9_16.name)
    val resName = prefs.getString("default_resolution", ExportResolution.RES_1080P.name)
    val fps = prefs.getInt("default_fps", 30).coerceIn(24, 60)
    val snap = prefs.getBoolean("snap_to_frame", true)

    val ratio = AspectRatioOption.entries.firstOrNull { it.name == ratioName } ?: AspectRatioOption.RATIO_9_16
    val res = ExportResolution.entries.firstOrNull { it.name == resName } ?: ExportResolution.RES_1080P
    return StudioSettings(
      defaultRatio = ratio,
      defaultResolution = res,
      defaultFps = fps,
      snapToFrameByDefault = snap,
    )
  }

  fun save(settings: StudioSettings) {
    prefs.edit()
      .putString("default_ratio", settings.defaultRatio.name)
      .putString("default_resolution", settings.defaultResolution.name)
      .putInt("default_fps", settings.defaultFps)
      .putBoolean("snap_to_frame", settings.snapToFrameByDefault)
      .apply()
  }
}
