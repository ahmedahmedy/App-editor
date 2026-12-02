package com.example.editor.data

import android.content.Context
import com.example.editor.model.VideoFilterPreset
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.UUID

data class CustomFilterPreset(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val basePreset: VideoFilterPreset = VideoFilterPreset.NONE,
  val filterIntensity: Float = 1.0f,
  val brightness: Float = 0f,
  val contrast: Float = 0f,
  val saturation: Float = 0f,
  val exposure: Float = 0f,
  val temperature: Float = 0f,
  val highlights: Float = 0f,
  val shadows: Float = 0f,
)

class FilterLibraryStore(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences(
    "cutframe_filter_library",
    Context.MODE_PRIVATE,
  )

  private val moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  private val listType = Types.newParameterizedType(List::class.java, CustomFilterPreset::class.java)
  private val customAdapter = moshi.adapter<List<CustomFilterPreset>>(listType)

  fun loadFavorites(): Set<VideoFilterPreset> {
    val raw = prefs.getStringSet("favorite_presets", null)
      ?: return setOf(VideoFilterPreset.A1, VideoFilterPreset.VIVID)
    return raw.mapNotNull { name ->
      VideoFilterPreset.entries.firstOrNull { it.name == name }
    }.toSet()
  }

  fun toggleFavorite(preset: VideoFilterPreset): Set<VideoFilterPreset> {
    if (preset == VideoFilterPreset.NONE) return loadFavorites()
    val current = loadFavorites().toMutableSet()
    if (!current.add(preset)) {
      current.remove(preset)
    }
    prefs.edit().putStringSet("favorite_presets", current.map { it.name }.toSet()).apply()
    return current
  }

  fun loadCustomPresets(): List<CustomFilterPreset> {
    val json = prefs.getString("custom_presets_json", null) ?: return emptyList()
    return runCatching { customAdapter.fromJson(json) }.getOrNull().orEmpty()
  }

  fun addCustomPreset(preset: CustomFilterPreset): List<CustomFilterPreset> {
    val updated = listOf(preset) + loadCustomPresets()
    val json = customAdapter.toJson(updated)
    prefs.edit().putString("custom_presets_json", json).apply()
    return updated
  }

  fun deleteCustomPreset(id: String): List<CustomFilterPreset> {
    val updated = loadCustomPresets().filterNot { it.id == id }
    val json = customAdapter.toJson(updated)
    prefs.edit().putString("custom_presets_json", json).apply()
    return updated
  }
}
