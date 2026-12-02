package com.in3d.ultimate.addon.model

/**
 * Adapter contracts only. Implement these using the existing IN3D renderer/scene.
 */
@JvmInline
value class SceneObjectId(val value: String)

data class Transform3D(
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val positionZ: Float = 0f,
    val rotationX: Float = 0f,
    val rotationY: Float = 0f,
    val rotationZ: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val scaleZ: Float = 1f
)

interface SceneSelectionAdapter {
    fun selectedIds(): Set<SceneObjectId>
    fun select(ids: Set<SceneObjectId>, additive: Boolean = false)
    fun clearSelection()
    fun isVisible(id: SceneObjectId): Boolean
    fun setVisible(id: SceneObjectId, visible: Boolean)
    fun transform(id: SceneObjectId): Transform3D?
    fun setTransform(id: SceneObjectId, transform: Transform3D)
}

enum class MeshSelectionMode { OBJECT, VERTEX, EDGE, FACE }

enum class MeshOperation {
    EXTRUDE, INSET, BEVEL, SUBDIVIDE, LOOP_CUT, MIRROR, ARRAY, BOOLEAN, SOLIDIFY, REMESH
}

/** Must call real mesh-engine operations; do not implement as UI-only state. */
interface MeshOperationAdapter {
    fun supports(operation: MeshOperation): Boolean
    fun apply(operation: MeshOperation, objectIds: Set<SceneObjectId>, parameters: Map<String, Float>): Result<Unit>
}
