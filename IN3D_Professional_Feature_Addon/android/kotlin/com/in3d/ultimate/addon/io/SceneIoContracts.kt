package com.in3d.ultimate.addon.io

/**
 * Bridge to existing IN3D import/export implementation.
 * Use Android Storage Access Framework URIs; do not hard-code filesystem paths.
 */
data class ImportReport(
    val importedObjectCount: Int,
    val warnings: List<String> = emptyList()
)

interface SceneImportAdapter {
    fun importGlbOrGltf(uri: String): Result<ImportReport>
}

interface SceneExportAdapter {
    fun exportGlb(uri: String): Result<Unit>
    fun exportStillImage(uri: String, width: Int, height: Int): Result<Unit>
    fun exportAnimationVideo(
        uri: String,
        startFrame: Int,
        endFrame: Int,
        fps: Int
    ): Result<Unit>
}
