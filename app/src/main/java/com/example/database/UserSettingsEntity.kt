package com.example.database

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.engine.VfxQualityTier
import com.example.engine.VfxRenderConfig
import com.example.engine.WorldSettings
import com.example.model3d.HdriPreset
import com.example.model3d.InputControlMode
import com.example.model3d.QualityMode

@Entity(tableName = "user_settings")
data class UserSettingsEntity(
  @PrimaryKey
  val id: Int = SINGLETON_ID,
  val qualityMode: String = QualityMode.AUTO.name,
  val vfxQualityTier: String = VfxQualityTier.HIGH.name,
  val hdriPreset: String = HdriPreset.STUDIO_NEUTRAL.name,
  val showGrid: Boolean = true,
  val shadowsEnabled: Boolean = true,
  val aoEnabled: Boolean = true,
  val dofEnabled: Boolean = false,
  val dofFocusDistance: Float = 6.5f,
  val motionBlurEnabled: Boolean = false,
  val lowMemoryMode: Boolean = false,
  val showParticlePreviews: Boolean = true,
  val fullscreenMode: Boolean = false,
  val inputControlMode: String = InputControlMode.HYBRID.name,
  val ambientIntensity: Float = 0.25f,
  val backgroundColorArgb: Int = Color(0xFF141416).toArgb(),
  val updatedAt: Long = System.currentTimeMillis()
) {
  fun toWorldSettings(): WorldSettings {
    val tier = runCatching { VfxQualityTier.valueOf(vfxQualityTier) }.getOrDefault(VfxQualityTier.HIGH)
    return WorldSettings(
      backgroundColor = Color(backgroundColorArgb),
      ambientIntensity = ambientIntensity,
      shadowsEnabled = shadowsEnabled,
      showGrid = showGrid,
      qualityMode = runCatching { QualityMode.valueOf(qualityMode) }.getOrDefault(QualityMode.AUTO),
      hdriPreset = runCatching { HdriPreset.valueOf(hdriPreset) }.getOrDefault(HdriPreset.STUDIO_NEUTRAL),
      aoEnabled = aoEnabled,
      dofEnabled = dofEnabled,
      dofFocusDistance = dofFocusDistance,
      motionBlurEnabled = motionBlurEnabled,
      lowMemoryMode = lowMemoryMode,
      vfxQualityTier = tier,
      vfxRenderConfig = VfxRenderConfig.forTier(tier, lowMemoryMode),
      showParticlePreviews = showParticlePreviews,
      fullscreenMode = fullscreenMode,
      inputControlMode = runCatching { InputControlMode.valueOf(inputControlMode) }.getOrDefault(InputControlMode.HYBRID)
    )
  }

  companion object {
    const val SINGLETON_ID = 1

    fun fromWorldSettings(settings: WorldSettings): UserSettingsEntity = UserSettingsEntity(
      id = SINGLETON_ID,
      qualityMode = settings.qualityMode.name,
      vfxQualityTier = settings.vfxQualityTier.name,
      hdriPreset = settings.hdriPreset.name,
      showGrid = settings.showGrid,
      shadowsEnabled = settings.shadowsEnabled,
      aoEnabled = settings.aoEnabled,
      dofEnabled = settings.dofEnabled,
      dofFocusDistance = settings.dofFocusDistance,
      motionBlurEnabled = settings.motionBlurEnabled,
      lowMemoryMode = settings.lowMemoryMode,
      showParticlePreviews = settings.showParticlePreviews,
      fullscreenMode = settings.fullscreenMode,
      inputControlMode = settings.inputControlMode.name,
      ambientIntensity = settings.ambientIntensity,
      backgroundColorArgb = settings.backgroundColor.toArgb(),
      updatedAt = System.currentTimeMillis()
    )
  }
}
