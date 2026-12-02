package com.example.addon.io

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
