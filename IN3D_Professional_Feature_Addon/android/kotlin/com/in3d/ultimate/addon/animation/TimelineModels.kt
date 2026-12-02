package com.in3d.ultimate.addon.animation

import com.in3d.ultimate.addon.model.SceneObjectId

enum class KeyframeProperty { POSITION, ROTATION, SCALE, OPACITY, CAMERA }
enum class Interpolation { STEP, LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT }

data class TransformKeyframe(
    val objectId: SceneObjectId,
    val frame: Int,
    val property: KeyframeProperty,
    val values: List<Float>,
    val interpolation: Interpolation = Interpolation.LINEAR
) {
    init {
        require(frame >= 0) { "Frame must be non-negative" }
        require(values.isNotEmpty()) { "Keyframe requires values" }
    }
}

data class TimelineSettings(
    val startFrame: Int = 0,
    val endFrame: Int = 250,
    val framesPerSecond: Int = 30
) {
    init {
        require(startFrame >= 0)
        require(endFrame >= startFrame)
        require(framesPerSecond in 1..240)
    }
}

interface AnimationAdapter {
    fun insert(keyframe: TransformKeyframe)
    fun remove(objectId: SceneObjectId, frame: Int, property: KeyframeProperty)
    fun keyframes(objectId: SceneObjectId): List<TransformKeyframe>
    fun evaluate(frame: Int)
}
