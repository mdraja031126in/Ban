package com.example.addon.material

data class PbrMaterialData(
    val name: String,
    val baseColorRgba: List<Float> = listOf(0.8f, 0.8f, 0.8f, 1f),
    val metallic: Float = 0f,
    val roughness: Float = 0.7f,
    val opacity: Float = 1f,
    val baseColorTextureUri: String? = null,
    val normalTextureUri: String? = null,
    val roughnessTextureUri: String? = null,
    val metallicTextureUri: String? = null
) {
    init {
        require(baseColorRgba.size == 4)
        require(metallic in 0f..1f)
        require(roughness in 0f..1f)
        require(opacity in 0f..1f)
    }
}

interface MaterialAdapter {
    fun assignMaterial(objectId: String, material: PbrMaterialData): Result<Unit>
    fun loadImageTexture(contentUri: String): Result<String>
    fun updateMaterial(material: PbrMaterialData): Result<Unit>
}
