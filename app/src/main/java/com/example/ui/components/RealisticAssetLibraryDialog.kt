package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.animation.FacialExpression
import com.example.engine.ObjectType
import com.example.engine.SceneObject
import com.example.model3d.CharacterPresetInfo
import com.example.model3d.CharacterProportionParams
import com.example.model3d.CharacterStudio
import com.example.model3d.ClothingAssetSpec
import com.example.model3d.ClothingCategory
import com.example.model3d.ClothingLibrary
import com.example.model3d.ClothingStyle
import com.example.model3d.FabricMaterialPreset
import com.example.model3d.HairAssetSpec
import com.example.model3d.HairCategory
import com.example.model3d.HairLibrary
import com.example.model3d.HairStylePreset
import com.example.model3d.RealisticObjectCategory
import com.example.model3d.RealisticObjectLibrary
import com.example.model3d.RealisticObjectSpec
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.StudioPalette
import kotlin.math.roundToInt

enum class AssetLibraryTab(
  val label: String,
  val icon: ImageVector,
  val testTag: String
) {
  HUMANS("Humans", Icons.Default.AccessibilityNew, "tab_asset_humans"),
  CLOTHING("Clothing", Icons.Default.Checkroom, "tab_asset_clothing"),
  HAIR("Hair & Facial", Icons.Default.FaceRetouchingNatural, "tab_asset_hair"),
  OBJECTS("Objects", Icons.Default.ViewInAr, "tab_asset_objects")
}

@Composable
fun RealisticAssetLibraryDialog(
  initialTab: AssetLibraryTab = AssetLibraryTab.HUMANS,
  selectedSceneObject: SceneObject? = null,
  onSpawnHuman: (
    preset: CharacterPresetInfo,
    materialPreset: String,
    proportions: CharacterProportionParams,
    clothingStyle: ClothingStyle,
    hairStyle: HairStylePreset,
    initialExpression: FacialExpression,
    withRig: Boolean,
    withShapeKeys: Boolean,
    withWalkCycle: Boolean
  ) -> Unit,
  onSpawnClothing: (
    spec: ClothingAssetSpec,
    customColor: Color,
    fabric: FabricMaterialPreset,
    attachToSelected: Boolean
  ) -> Unit,
  onSpawnHair: (
    spec: HairAssetSpec,
    hairColor: Color,
    roughness: Float,
    attachToSelected: Boolean
  ) -> Unit,
  onSpawnObject: (RealisticObjectSpec) -> Unit,
  onImportCustomAsset: () -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalStudioPalette.current
  var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
  var searchQuery by remember { mutableStateOf("") }
  var compactShowInspector by remember { mutableStateOf(false) }

  // Human Character Library state
  val humanCatalog = remember { CharacterStudio.getBuiltInCharacterLibrary() }
  val humanCategories = remember(humanCatalog) {
    listOf("All") + humanCatalog.map { it.category }.distinct()
  }
  val materialPresets = remember { CharacterStudio.getAvailableMaterialPresets() }
  var selectedHumanCat by remember { mutableStateOf("All") }
  var selectedHuman by remember { mutableStateOf(humanCatalog.first()) }
  var selectedMaterialPreset by remember { mutableStateOf(humanCatalog.first().materialPreset) }
  var proportions by remember { mutableStateOf(CharacterProportionParams()) }
  var humanClothingStyle by remember { mutableStateOf(ClothingStyle.NONE) }
  var humanHairStyle by remember { mutableStateOf(HairStylePreset.SHORT) }
  var humanExpression by remember { mutableStateOf(FacialExpression.NEUTRAL) }
  var withRig by remember { mutableStateOf(true) }
  var withShapeKeys by remember { mutableStateOf(true) }
  var withWalkCycle by remember { mutableStateOf(false) }

  // Clothing Library state
  val clothingCatalog = remember { ClothingLibrary.getCatalog() }
  val clothingSwatches = remember { ClothingLibrary.getColorSwatches() }
  var selectedClothingCat by remember { mutableStateOf(ClothingCategory.ALL) }
  var selectedClothing by remember { mutableStateOf(clothingCatalog.first()) }
  var selectedFabric by remember { mutableStateOf(clothingCatalog.first().defaultFabric) }
  var selectedClothingColor by remember { mutableStateOf(Color(clothingCatalog.first().defaultColorHex)) }
  var attachClothing by remember(selectedSceneObject?.id) {
    mutableStateOf(selectedSceneObject?.mesh != null)
  }

  // Hair & Facial Library state
  val hairCatalog = remember { HairLibrary.getCatalog() }
  val hairSwatches = remember { HairLibrary.getColorSwatches() }
  var selectedHairCat by remember { mutableStateOf(HairCategory.ALL) }
  var selectedHair by remember { mutableStateOf(hairCatalog.first()) }
  var selectedHairColor by remember { mutableStateOf(Color(hairCatalog.first().defaultColorHex)) }
  var hairRoughness by remember { mutableFloatStateOf(0.42f) }
  var attachHair by remember(selectedSceneObject?.id) {
    mutableStateOf(selectedSceneObject?.mesh != null)
  }

  // Realistic Object Library state
  val objectCatalog = remember { RealisticObjectLibrary.getCatalog() }
  var selectedObjectCat by remember { mutableStateOf(RealisticObjectCategory.ALL) }
  var selectedObjectAsset by remember { mutableStateOf(objectCatalog.first()) }

  val filteredHumans = remember(humanCatalog, selectedHumanCat, searchQuery) {
    val q = searchQuery.trim()
    humanCatalog.filter { preset ->
      val catOk = selectedHumanCat == "All" || preset.category.equals(selectedHumanCat, ignoreCase = true)
      val qOk = q.isBlank() ||
        preset.name.contains(q, ignoreCase = true) ||
        preset.category.contains(q, ignoreCase = true) ||
        preset.description.contains(q, ignoreCase = true) ||
        preset.materialPreset.contains(q, ignoreCase = true)
      catOk && qOk
    }
  }

  val filteredClothing = remember(clothingCatalog, selectedClothingCat, searchQuery) {
    val q = searchQuery.trim()
    clothingCatalog.filter { spec ->
      val catOk = selectedClothingCat == ClothingCategory.ALL || spec.category == selectedClothingCat
      val qOk = q.isBlank() ||
        spec.name.contains(q, ignoreCase = true) ||
        spec.category.label.contains(q, ignoreCase = true) ||
        spec.description.contains(q, ignoreCase = true) ||
        spec.tags.any { it.contains(q, ignoreCase = true) }
      catOk && qOk
    }
  }

  val filteredHair = remember(hairCatalog, selectedHairCat, searchQuery) {
    val q = searchQuery.trim()
    hairCatalog.filter { spec ->
      val catOk = selectedHairCat == HairCategory.ALL || spec.category == selectedHairCat
      val qOk = q.isBlank() ||
        spec.name.contains(q, ignoreCase = true) ||
        spec.category.label.contains(q, ignoreCase = true) ||
        spec.description.contains(q, ignoreCase = true) ||
        spec.tags.any { it.contains(q, ignoreCase = true) }
      catOk && qOk
    }
  }

  val filteredObjects = remember(objectCatalog, selectedObjectCat, searchQuery) {
    val q = searchQuery.trim()
    objectCatalog.filter { spec ->
      val catOk = selectedObjectCat == RealisticObjectCategory.ALL || spec.category == selectedObjectCat
      val qOk = q.isBlank() ||
        spec.name.contains(q, ignoreCase = true) ||
        spec.category.label.contains(q, ignoreCase = true) ||
        spec.description.contains(q, ignoreCase = true) ||
        spec.materialSummary.contains(q, ignoreCase = true) ||
        spec.tags.any { it.contains(q, ignoreCase = true) }
      catOk && qOk
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth(0.96f)
        .fillMaxHeight(0.92f)
        .testTag("dialog_realistic_asset_library"),
      shape = RoundedCornerShape(14.dp),
      color = palette.panelSurface,
      border = BorderStroke(1.dp, palette.borderBright),
      tonalElevation = 10.dp
    ) {
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxSize()
          .padding(14.dp)
      ) {
        val isWide = maxWidth >= 680.dp

        Column(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          // Top Header
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Icon(Icons.Default.ViewInAr, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
              Column {
                Text(
                  text = "IN3D Realistic 3D Asset Library",
                  color = palette.textPrimary,
                  fontSize = 15.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = "${humanCatalog.size} Humans • ${clothingCatalog.size} Garments • ${hairCatalog.size} Hair/Facial • ${objectCatalog.size} Objects",
                  color = palette.textSecondary,
                  fontSize = 10.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }

            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              OutlinedButton(
                onClick = onImportCustomAsset,
                border = BorderStroke(1.dp, palette.secondaryAccent),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                  .defaultMinSize(minHeight = 48.dp)
                  .testTag("btn_import_custom_asset")
              ) {
                Icon(Icons.Default.FileUpload, contentDescription = null, tint = palette.secondaryAccent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Import GLB/glTF", color = palette.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }

              IconButton(
                onClick = onDismiss,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("btn_close_realistic_library")
              ) {
                Icon(Icons.Default.Close, contentDescription = "Close Asset Library", tint = palette.textPrimary)
              }
            }
          }

          // Primary Category Tabs (1 entry per category)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            AssetLibraryTab.entries.forEach { tab ->
              val selected = activeTab == tab
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) palette.accent else palette.cardBg,
                border = BorderStroke(1.dp, if (selected) palette.accentLight else palette.border),
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .defaultMinSize(minHeight = 42.dp)
                  .clickable {
                    activeTab = tab
                    compactShowInspector = false
                  }
                  .testTag(tab.testTag)
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint = if (selected) palette.textOnAccent else palette.secondaryAccent,
                    modifier = Modifier.size(16.dp)
                  )
                  Text(
                    text = tab.label,
                    color = if (selected) palette.textOnAccent else palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                  )
                }
              }
            }
          }

          // Search Field
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
              val hint = when (activeTab) {
                AssetLibraryTab.HUMANS -> "Search white clay, male, female, half-body, child, elderly..."
                AssetLibraryTab.CLOTHING -> "Search shirt, t-shirt, jeans, jacket, suit, dress, shoes..."
                AssetLibraryTab.HAIR -> "Search short, long, wavy, curly, eyebrows, beard, mustache..."
                AssetLibraryTab.OBJECTS -> "Search phone, tablet, laptop, PC, watch, glasses, sofa, car, tools..."
              }
              Text(hint, fontSize = 11.sp, color = palette.textMuted)
            },
            leadingIcon = {
              Icon(Icons.Default.Search, contentDescription = "Search", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            },
            trailingIcon = if (searchQuery.isNotEmpty()) {
              {
                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(48.dp)) {
                  Icon(Icons.Default.Clear, contentDescription = "Clear Search", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                }
              }
            } else null,
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("input_realistic_asset_search"),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = palette.accent,
              unfocusedBorderColor = palette.border,
              focusedTextColor = palette.textPrimary,
              unfocusedTextColor = palette.textPrimary
            )
          )

          // Subcategory Filters
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            when (activeTab) {
              AssetLibraryTab.HUMANS -> humanCategories.forEach { cat ->
                FilterChip(
                  selected = selectedHumanCat == cat,
                  onClick = { selectedHumanCat = cat },
                  label = { Text(cat, fontSize = 10.5.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.accent,
                    selectedLabelColor = palette.textOnAccent,
                    containerColor = palette.cardBg,
                    labelColor = palette.textPrimary
                  ),
                  modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .testTag("chip_human_cat_${cat.lowercase().replace(" ", "_")}")
                )
              }

              AssetLibraryTab.CLOTHING -> ClothingCategory.entries.forEach { cat ->
                FilterChip(
                  selected = selectedClothingCat == cat,
                  onClick = { selectedClothingCat = cat },
                  label = { Text(cat.label, fontSize = 10.5.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.accent,
                    selectedLabelColor = palette.textOnAccent,
                    containerColor = palette.cardBg,
                    labelColor = palette.textPrimary
                  ),
                  modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .testTag("chip_cloth_cat_${cat.name.lowercase()}")
                )
              }

              AssetLibraryTab.HAIR -> HairCategory.entries.forEach { cat ->
                FilterChip(
                  selected = selectedHairCat == cat,
                  onClick = { selectedHairCat = cat },
                  label = { Text(cat.label, fontSize = 10.5.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.accent,
                    selectedLabelColor = palette.textOnAccent,
                    containerColor = palette.cardBg,
                    labelColor = palette.textPrimary
                  ),
                  modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .testTag("chip_hair_cat_${cat.name.lowercase()}")
                )
              }

              AssetLibraryTab.OBJECTS -> RealisticObjectCategory.entries.forEach { cat ->
                FilterChip(
                  selected = selectedObjectCat == cat,
                  onClick = { selectedObjectCat = cat },
                  label = { Text(cat.label, fontSize = 10.5.sp) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.accent,
                    selectedLabelColor = palette.textOnAccent,
                    containerColor = palette.cardBg,
                    labelColor = palette.textPrimary
                  ),
                  modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .testTag("chip_obj_cat_${cat.name.lowercase()}")
                )
              }
            }
          }

          if (!isWide) {
            // Compact screen mode switcher between Catalog & Customize/3D Turntable
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              OutlinedButton(
                onClick = { compactShowInspector = false },
                border = BorderStroke(1.dp, if (!compactShowInspector) palette.accent else palette.border),
                colors = ButtonDefaults.outlinedButtonColors(
                  containerColor = if (!compactShowInspector) palette.accent.copy(alpha = 0.18f) else palette.cardBg
                ),
                modifier = Modifier
                  .weight(1f)
                  .defaultMinSize(minHeight = 40.dp)
                  .testTag("btn_compact_catalog")
              ) {
                Text("Browse Catalog", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
              }
              OutlinedButton(
                onClick = { compactShowInspector = true },
                border = BorderStroke(1.dp, if (compactShowInspector) palette.accent else palette.border),
                colors = ButtonDefaults.outlinedButtonColors(
                  containerColor = if (compactShowInspector) palette.accent.copy(alpha = 0.18f) else palette.cardBg
                ),
                modifier = Modifier
                  .weight(1f)
                  .defaultMinSize(minHeight = 40.dp)
                  .testTag("btn_compact_inspector")
              ) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("3D Preview & Edit", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
              }
            }
          }

          // Catalog & Inspector Area
          val catalogPane: @Composable (Modifier) -> Unit = { mod ->
            LazyColumn(
              modifier = mod,
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              when (activeTab) {
                AssetLibraryTab.HUMANS -> {
                  if (filteredHumans.isEmpty()) {
                    item { EmptySearchCard(palette) }
                  } else {
                    items(filteredHumans, key = { it.id }) { preset ->
                      val isSel = preset.id == selectedHuman.id
                      val previewKey = "human_${preset.id}_${preset.materialPreset}"
                      AssetCatalogRowCard(
                        title = preset.name,
                        badge = preset.category + if (preset.isHalfBody) " • Upper" else "",
                        subtitle = preset.description,
                        meta = "~${preset.estimatedPolys} faces • ${preset.materialPreset} • UV + Rig",
                        selected = isSel,
                        previewKey = previewKey,
                        buildPreview = {
                          listOf(
                            SceneObject(
                              id = "thumb_${preset.id}",
                              name = preset.name,
                              type = ObjectType.MESH,
                              mesh = CharacterStudio.buildProceduralCharacter(
                                bodyType = preset.bodyType,
                                clothingStyle = ClothingStyle.NONE,
                                hairStyle = HairStylePreset.SHORT
                              ),
                              material = CharacterStudio.skinPresetMaterial(preset.materialPreset)
                            )
                          )
                        },
                        palette = palette,
                        testTag = "card_human_${preset.id}",
                        onClick = {
                          selectedHuman = preset
                          selectedMaterialPreset = preset.materialPreset
                        }
                      )
                    }
                  }
                }

                AssetLibraryTab.CLOTHING -> {
                  if (filteredClothing.isEmpty()) {
                    item { EmptySearchCard(palette) }
                  } else {
                    items(filteredClothing, key = { it.id }) { spec ->
                      val isSel = spec.id == selectedClothing.id
                      AssetCatalogRowCard(
                        title = spec.name,
                        badge = spec.category.label,
                        subtitle = spec.description,
                        meta = "${spec.defaultFabric.label} • Character-Fitted & UV Unwrapped",
                        selected = isSel,
                        previewKey = "cloth_${spec.id}",
                        buildPreview = {
                          listOf(
                            ClothingLibrary.buildClothingObject(
                              spec = spec,
                              customColor = Color(spec.defaultColorHex),
                              fabric = spec.defaultFabric,
                              targetCharacter = null
                            ) { "t_${spec.id}" }
                          )
                        },
                        palette = palette,
                        testTag = "card_clothing_${spec.id}",
                        onClick = {
                          selectedClothing = spec
                          selectedFabric = spec.defaultFabric
                          selectedClothingColor = Color(spec.defaultColorHex)
                        }
                      )
                    }
                  }
                }

                AssetLibraryTab.HAIR -> {
                  if (filteredHair.isEmpty()) {
                    item { EmptySearchCard(palette) }
                  } else {
                    items(filteredHair, key = { it.id }) { spec ->
                      val isSel = spec.id == selectedHair.id
                      AssetCatalogRowCard(
                        title = spec.name,
                        badge = spec.category.label,
                        subtitle = spec.description,
                        meta = "Scalp/Face-Fitted 3D Groom • Editable Color & Sheen",
                        selected = isSel,
                        previewKey = "hair_${spec.id}",
                        buildPreview = {
                          listOf(
                            HairLibrary.buildHairObject(
                              spec = spec,
                              hairColor = Color(spec.defaultColorHex),
                              roughness = 0.42f,
                              targetCharacter = null
                            ) { "h_${spec.id}" }
                          )
                        },
                        palette = palette,
                        testTag = "card_hair_${spec.id}",
                        onClick = {
                          selectedHair = spec
                          selectedHairColor = Color(spec.defaultColorHex)
                        }
                      )
                    }
                  }
                }

                AssetLibraryTab.OBJECTS -> {
                  if (filteredObjects.isEmpty()) {
                    item { EmptySearchCard(palette) }
                  } else {
                    items(filteredObjects, key = { it.id }) { spec ->
                      val isSel = spec.id == selectedObjectAsset.id
                      AssetCatalogRowCard(
                        title = spec.name,
                        badge = spec.category.label,
                        subtitle = spec.description,
                        meta = "${spec.materialSummary}${if (spec.hasBehavior) " • Interactive Rig" else ""}",
                        selected = isSel,
                        previewKey = "obj_${spec.id}",
                        buildPreview = {
                          RealisticObjectLibrary.spawnRealisticObjectAssembly(spec) { "p_${spec.id}_$it" }.allObjects
                        },
                        palette = palette,
                        testTag = "card_object_${spec.id}",
                        onClick = { selectedObjectAsset = spec }
                      )
                    }
                  }
                }
              }
            }
          }

          val inspectorPane: @Composable (Modifier) -> Unit = { mod ->
            Surface(
              color = palette.darkBase,
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, palette.border),
              modifier = mod
            ) {
              Column(
                modifier = Modifier
                  .fillMaxSize()
                  .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                when (activeTab) {
                  AssetLibraryTab.HUMANS -> {
                    val propKey = "${proportions.heightScale.q2()}_${proportions.shoulderWidth.q2()}_${proportions.waistRatio.q2()}_${proportions.hipWidth.q2()}_${proportions.limbThickness.q2()}_${proportions.headScale.q2()}_${proportions.jawWidth.q2()}_${proportions.noseProminence.q2()}_${proportions.browRidge.q2()}_${proportions.cheekboneFullness.q2()}_${proportions.lipFullness.q2()}_${proportions.eyeSpacing.q2()}"
                    val previewKey = "insp_human_${selectedHuman.id}_${selectedMaterialPreset}_${humanClothingStyle.name}_${humanHairStyle.name}_$propKey"

                    LazyColumn(
                      modifier = Modifier.weight(1f),
                      verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      item {
                        AssetPreviewThumbnail(
                          previewKey = previewKey,
                          buildPreviewObjects = {
                            listOf(
                              SceneObject(
                                id = "preview_char",
                                name = selectedHuman.name,
                                type = ObjectType.MESH,
                                mesh = CharacterStudio.buildProceduralCharacter(
                                  bodyType = selectedHuman.bodyType,
                                  clothingStyle = humanClothingStyle,
                                  hairStyle = humanHairStyle,
                                  proportions = proportions
                                ),
                                material = CharacterStudio.skinPresetMaterial(selectedMaterialPreset)
                              )
                            )
                          },
                          pixelSize = 200,
                          interactiveOrbit = true,
                          modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                        )
                      }
                      item {
                        Text(selectedHuman.name, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(selectedHuman.description, color = palette.textSecondary, fontSize = 10.5.sp)
                      }
                      item {
                        Text("Skin / Clay Material", color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Row(
                          modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                          horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                          materialPresets.forEach { presetName ->
                            val mat = remember(presetName) { CharacterStudio.skinPresetMaterial(presetName) }
                            val isSel = selectedMaterialPreset == presetName
                            FilterChip(
                              selected = isSel,
                              onClick = { selectedMaterialPreset = presetName },
                              leadingIcon = {
                                Box(
                                  modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(mat.baseColor)
                                    .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                                )
                              },
                              label = { Text(presetName, fontSize = 10.sp) },
                              colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.accent,
                                selectedLabelColor = palette.textOnAccent,
                                containerColor = palette.cardBg,
                                labelColor = palette.textPrimary
                              ),
                              modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("chip_char_mat_${presetName.lowercase().replace(" ", "_")}")
                            )
                          }
                        }
                      }

                      item {
                        HorizontalDivider(color = palette.border)
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.CenterVertically
                        ) {
                          Text("Body Proportions", color = palette.accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                          Text(
                            "Reset",
                            color = palette.secondaryAccent,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                              .clickable { proportions = CharacterProportionParams() }
                              .padding(horizontal = 6.dp, vertical = 2.dp)
                          )
                        }
                        ProportionSlider("Height", proportions.heightScale, 0.7f..1.35f, palette) {
                          proportions = proportions.copy(heightScale = it)
                        }
                        ProportionSlider("Shoulders", proportions.shoulderWidth, 0.7f..1.45f, palette) {
                          proportions = proportions.copy(shoulderWidth = it)
                        }
                        ProportionSlider("Waist", proportions.waistRatio, 0.65f..1.45f, palette) {
                          proportions = proportions.copy(waistRatio = it)
                        }
                        ProportionSlider("Hip Width", proportions.hipWidth, 0.7f..1.45f, palette) {
                          proportions = proportions.copy(hipWidth = it)
                        }
                        ProportionSlider("Limb Build", proportions.limbThickness, 0.7f..1.45f, palette) {
                          proportions = proportions.copy(limbThickness = it)
                        }
                        ProportionSlider("Head Scale", proportions.headScale, 0.8f..1.25f, palette) {
                          proportions = proportions.copy(headScale = it)
                        }
                      }

                      item {
                        HorizontalDivider(color = palette.border)
                        Text("Facial Features", color = palette.accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        ProportionSlider("Jaw Width", proportions.jawWidth, 0.7f..1.4f, palette) {
                          proportions = proportions.copy(jawWidth = it)
                        }
                        ProportionSlider("Nose Prominence", proportions.noseProminence, 0.6f..1.5f, palette) {
                          proportions = proportions.copy(noseProminence = it)
                        }
                        ProportionSlider("Brow Ridge", proportions.browRidge, 0.6f..1.5f, palette) {
                          proportions = proportions.copy(browRidge = it)
                        }
                        ProportionSlider("Cheekbones", proportions.cheekboneFullness, 0.7f..1.45f, palette) {
                          proportions = proportions.copy(cheekboneFullness = it)
                        }
                        ProportionSlider("Lip Fullness", proportions.lipFullness, 0.6f..1.5f, palette) {
                          proportions = proportions.copy(lipFullness = it)
                        }
                        ProportionSlider("Eye Spacing", proportions.eyeSpacing, 0.75f..1.3f, palette) {
                          proportions = proportions.copy(eyeSpacing = it)
                        }
                      }

                      item {
                        HorizontalDivider(color = palette.border)
                        Text("Base Outfit & Hair Preset", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                          horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                          ClothingStyle.entries.forEach { st ->
                            FilterChip(
                              selected = humanClothingStyle == st,
                              onClick = { humanClothingStyle = st },
                              label = { Text(st.label, fontSize = 9.5.sp) },
                              modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                            )
                          }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                          horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                          HairStylePreset.entries.forEach { hs ->
                            FilterChip(
                              selected = humanHairStyle == hs,
                              onClick = { humanHairStyle = hs },
                              label = { Text(hs.label, fontSize = 9.5.sp) },
                              modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                            )
                          }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Expression", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                          horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                          FacialExpression.entries.forEach { expr ->
                            FilterChip(
                              selected = humanExpression == expr,
                              onClick = { humanExpression = expr },
                              label = { Text(expr.label, fontSize = 9.5.sp) },
                              modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                            )
                          }
                        }
                      }

                      item {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.CenterVertically
                        ) {
                          Text("Attach Humanoid Skeleton Rig", color = palette.textSecondary, fontSize = 11.sp)
                          Switch(checked = withRig, onCheckedChange = { withRig = it })
                        }
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.CenterVertically
                        ) {
                          Text("Facial Expression Blendshapes", color = palette.textSecondary, fontSize = 11.sp)
                          Switch(checked = withShapeKeys, onCheckedChange = { withShapeKeys = it })
                        }
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.CenterVertically
                        ) {
                          Text("Generate Walk Cycle Track", color = palette.textSecondary, fontSize = 11.sp)
                          Switch(checked = withWalkCycle, onCheckedChange = { withWalkCycle = it })
                        }
                      }
                    }

                    Button(
                      onClick = {
                        onSpawnHuman(
                          selectedHuman,
                          selectedMaterialPreset,
                          proportions,
                          humanClothingStyle,
                          humanHairStyle,
                          humanExpression,
                          withRig,
                          withShapeKeys,
                          withWalkCycle
                        )
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                      modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("btn_spawn_selected_human")
                    ) {
                      Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("Add Human to 3D Viewport", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                  }

                  AssetLibraryTab.CLOTHING -> {
                    val colorInt = selectedClothingColor.hashCode()
                    val previewKey = "insp_cloth_${selectedClothing.id}_${selectedFabric.name}_$colorInt"
                    LazyColumn(
                      modifier = Modifier.weight(1f),
                      verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      item {
                        AssetPreviewThumbnail(
                          previewKey = previewKey,
                          buildPreviewObjects = {
                            listOf(
                              ClothingLibrary.buildClothingObject(
                                spec = selectedClothing,
                                customColor = selectedClothingColor,
                                fabric = selectedFabric,
                                targetCharacter = null
                              ) { "insp_${selectedClothing.id}" }
                            )
                          },
                          pixelSize = 200,
                          interactiveOrbit = true,
                          modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                        )
                      }
                      item {
                        Text(selectedClothing.name, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(selectedClothing.description, color = palette.textSecondary, fontSize = 10.5.sp)
                      }
                      item {
                        Text("Fabric Material", color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Row(
                          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                          horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                          FabricMaterialPreset.entries.forEach { fp ->
                            FilterChip(
                              selected = selectedFabric == fp,
                              onClick = { selectedFabric = fp },
                              label = { Text(fp.label, fontSize = 10.sp) },
                              colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.accent,
                                selectedLabelColor = palette.textOnAccent,
                                containerColor = palette.cardBg,
                                labelColor = palette.textPrimary
                              ),
                              modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("chip_fabric_${fp.name.lowercase()}")
                            )
                          }
                        }
                      }
                      item {
                        Text("Garment Color", color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Row(
                          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                          horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                          clothingSwatches.forEach { sw ->
                            val isSel = selectedClothingColor == sw.color
                            Box(
                              modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(sw.color)
                                .border(if (isSel) 2.5.dp else 1.dp, if (isSel) palette.accent else palette.borderBright, CircleShape)
                                .clickable { selectedClothingColor = sw.color }
                                .testTag("swatch_cloth_${sw.name.lowercase().replace(" ", "_")}"),
                              contentAlignment = Alignment.Center
                            ) {
                              if (isSel) {
                                Icon(Icons.Default.Check, contentDescription = sw.name, tint = Color.White, modifier = Modifier.size(16.dp))
                              }
                            }
                          }
                        }
                      }
                      item {
                        Surface(
                          color = palette.cardBg,
                          shape = RoundedCornerShape(8.dp),
                          border = BorderStroke(1.dp, palette.border),
                          modifier = Modifier.fillMaxWidth()
                        ) {
                          Row(
                            modifier = Modifier
                              .fillMaxWidth()
                              .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                          ) {
                            Column(modifier = Modifier.weight(1f)) {
                              Text("Fit & Attach to Selected Character", color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                              Text(
                                text = if (selectedSceneObject != null) "Target: ${selectedSceneObject.name}" else "No object selected in scene (adds standalone)",
                                color = if (selectedSceneObject != null) palette.secondaryAccent else palette.textMuted,
                                fontSize = 10.sp
                              )
                            }
                            Switch(
                              checked = attachClothing && selectedSceneObject != null,
                              enabled = selectedSceneObject != null,
                              onCheckedChange = { attachClothing = it }
                            )
                          }
                        }
                      }
                    }

                    Button(
                      onClick = {
                        onSpawnClothing(
                          selectedClothing,
                          selectedClothingColor,
                          selectedFabric,
                          attachClothing && selectedSceneObject != null
                        )
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                      modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("btn_spawn_selected_clothing")
                    ) {
                      Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text(
                        if (attachClothing && selectedSceneObject != null) "Fit & Attach Garment" else "Add Garment to Viewport",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                      )
                    }
                  }

                  AssetLibraryTab.HAIR -> {
                    val colorInt = selectedHairColor.hashCode()
                    val previewKey = "insp_hair_${selectedHair.id}_${colorInt}_${hairRoughness.q2()}"
                    LazyColumn(
                      modifier = Modifier.weight(1f),
                      verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      item {
                        AssetPreviewThumbnail(
                          previewKey = previewKey,
                          buildPreviewObjects = {
                            listOf(
                              HairLibrary.buildHairObject(
                                spec = selectedHair,
                                hairColor = selectedHairColor,
                                roughness = hairRoughness,
                                targetCharacter = null
                              ) { "insp_${selectedHair.id}" }
                            )
                          },
                          pixelSize = 200,
                          interactiveOrbit = true,
                          modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                        )
                      }
                      item {
                        Text(selectedHair.name, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(selectedHair.description, color = palette.textSecondary, fontSize = 10.5.sp)
                      }
                      item {
                        Text("Hair Color", color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Row(
                          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                          horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                          hairSwatches.forEach { sw ->
                            val isSel = selectedHairColor == sw.color
                            Box(
                              modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(sw.color)
                                .border(if (isSel) 2.5.dp else 1.dp, if (isSel) palette.accent else palette.borderBright, CircleShape)
                                .clickable { selectedHairColor = sw.color }
                                .testTag("swatch_hair_${sw.name.lowercase().replace(" ", "_")}"),
                              contentAlignment = Alignment.Center
                            ) {
                              if (isSel) {
                                Icon(Icons.Default.Check, contentDescription = sw.name, tint = Color.White, modifier = Modifier.size(16.dp))
                              }
                            }
                          }
                        }
                      }
                      item {
                        ProportionSlider("Hair Matte / Roughness", hairRoughness, 0.15f..0.88f, palette) {
                          hairRoughness = it
                        }
                      }
                      item {
                        Surface(
                          color = palette.cardBg,
                          shape = RoundedCornerShape(8.dp),
                          border = BorderStroke(1.dp, palette.border),
                          modifier = Modifier.fillMaxWidth()
                        ) {
                          Row(
                            modifier = Modifier
                              .fillMaxWidth()
                              .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                          ) {
                            Column(modifier = Modifier.weight(1f)) {
                              Text("Fit to Selected Character Head", color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                              Text(
                                text = if (selectedSceneObject != null) "Target: ${selectedSceneObject.name}" else "No character selected (adds standalone)",
                                color = if (selectedSceneObject != null) palette.secondaryAccent else palette.textMuted,
                                fontSize = 10.sp
                              )
                            }
                            Switch(
                              checked = attachHair && selectedSceneObject != null,
                              enabled = selectedSceneObject != null,
                              onCheckedChange = { attachHair = it }
                            )
                          }
                        }
                      }
                    }

                    Button(
                      onClick = {
                        onSpawnHair(
                          selectedHair,
                          selectedHairColor,
                          hairRoughness,
                          attachHair && selectedSceneObject != null
                        )
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                      modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("btn_spawn_selected_hair")
                    ) {
                      Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text(
                        if (attachHair && selectedSceneObject != null) "Attach Hair / Brow to Character" else "Add Hair / Brow to Viewport",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                      )
                    }
                  }

                  AssetLibraryTab.OBJECTS -> {
                    val previewKey = "insp_obj_${selectedObjectAsset.id}"
                    LazyColumn(
                      modifier = Modifier.weight(1f),
                      verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      item {
                        AssetPreviewThumbnail(
                          previewKey = previewKey,
                          buildPreviewObjects = {
                            RealisticObjectLibrary.spawnRealisticObjectAssembly(selectedObjectAsset) { "insp_${selectedObjectAsset.id}_$it" }.allObjects
                          },
                          pixelSize = 200,
                          interactiveOrbit = true,
                          modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                        )
                      }
                      item {
                        Text(selectedObjectAsset.name, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(2.dp))
                        Text(selectedObjectAsset.description, color = palette.textSecondary, fontSize = 11.sp)
                      }
                      item {
                        Surface(
                          color = palette.cardBg,
                          shape = RoundedCornerShape(8.dp),
                          border = BorderStroke(1.dp, palette.border),
                          modifier = Modifier.fillMaxWidth()
                        ) {
                          Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                          ) {
                            Text("Category: ${selectedObjectAsset.category.label}", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text("PBR Materials: ${selectedObjectAsset.materialSummary}", color = palette.secondaryAccent, fontSize = 11.sp)
                            Text(
                              if (selectedObjectAsset.hasBehavior) "Interactive Mechanical Parts & Animation Enabled" else "Multi-Part UV-Unwrapped 3D Assembly",
                              color = palette.positive,
                              fontSize = 10.5.sp
                            )
                          }
                        }
                      }
                    }

                    Button(
                      onClick = { onSpawnObject(selectedObjectAsset) },
                      colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                      modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("btn_spawn_selected_object")
                    ) {
                      Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("Add Object to 3D Viewport", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }
            }
          }

          if (isWide) {
            Row(
              modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              catalogPane(Modifier.weight(1.05f).fillMaxHeight())
              inspectorPane(Modifier.weight(0.95f).fillMaxHeight())
            }
          } else {
            Box(
              modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
            ) {
              if (compactShowInspector) {
                inspectorPane(Modifier.fillMaxSize())
              } else {
                Column(
                  modifier = Modifier.fillMaxSize(),
                  verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  catalogPane(Modifier.weight(1f).fillMaxWidth())
                  // Quick bottom insert bar on compact portrait phones so adding selected asset is 1 tap
                  Button(
                    onClick = {
                      when (activeTab) {
                        AssetLibraryTab.HUMANS -> onSpawnHuman(
                          selectedHuman,
                          selectedMaterialPreset,
                          proportions,
                          humanClothingStyle,
                          humanHairStyle,
                          humanExpression,
                          withRig,
                          withShapeKeys,
                          withWalkCycle
                        )
                        AssetLibraryTab.CLOTHING -> onSpawnClothing(
                          selectedClothing,
                          selectedClothingColor,
                          selectedFabric,
                          attachClothing && selectedSceneObject != null
                        )
                        AssetLibraryTab.HAIR -> onSpawnHair(
                          selectedHair,
                          selectedHairColor,
                          hairRoughness,
                          attachHair && selectedSceneObject != null
                        )
                        AssetLibraryTab.OBJECTS -> onSpawnObject(selectedObjectAsset)
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                      .fillMaxWidth()
                      .defaultMinSize(minHeight = 48.dp)
                      .testTag(
                        when (activeTab) {
                          AssetLibraryTab.HUMANS -> "btn_spawn_selected_human"
                          AssetLibraryTab.CLOTHING -> "btn_spawn_selected_clothing"
                          AssetLibraryTab.HAIR -> "btn_spawn_selected_hair"
                          AssetLibraryTab.OBJECTS -> "btn_spawn_selected_object"
                        }
                      )
                  ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    val targetName = when (activeTab) {
                      AssetLibraryTab.HUMANS -> selectedHuman.name
                      AssetLibraryTab.CLOTHING -> selectedClothing.name
                      AssetLibraryTab.HAIR -> selectedHair.name
                      AssetLibraryTab.OBJECTS -> selectedObjectAsset.name
                    }
                    Text("Add $targetName to Viewport", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AssetCatalogRowCard(
  title: String,
  badge: String,
  subtitle: String,
  meta: String,
  selected: Boolean,
  previewKey: String,
  buildPreview: () -> List<SceneObject>,
  palette: StudioPalette,
  testTag: String,
  onClick: () -> Unit
) {
  Surface(
    color = if (selected) palette.accent.copy(alpha = 0.14f) else palette.cardBg,
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) palette.accent else palette.border),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .testTag(testTag)
  ) {
    Row(
      modifier = Modifier.padding(8.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      AssetPreviewThumbnail(
        previewKey = previewKey,
        buildPreviewObjects = buildPreview,
        pixelSize = 96,
        interactiveOrbit = false,
        modifier = Modifier.size(64.dp)
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Text(
            text = title,
            color = palette.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
          Surface(
            color = palette.darkBase,
            shape = RoundedCornerShape(4.dp)
          ) {
            Text(
              text = badge,
              color = palette.secondaryAccent,
              fontSize = 9.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
          }
        }
        Text(
          text = subtitle,
          color = palette.textSecondary,
          fontSize = 10.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = meta,
          color = palette.accentLight,
          fontSize = 9.5.sp,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

@Composable
private fun ProportionSlider(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  palette: StudioPalette,
  onValueChange: (Float) -> Unit
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Text(label, color = palette.textSecondary, fontSize = 10.sp)
      Text("${(value * 100f).roundToInt()}%", color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
    Slider(
      value = value,
      onValueChange = onValueChange,
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = palette.accent,
        activeTrackColor = palette.accent,
        inactiveTrackColor = palette.border
      ),
      modifier = Modifier
        .fillMaxWidth()
        .height(26.dp)
    )
  }
}

@Composable
private fun EmptySearchCard(palette: StudioPalette) {
  Surface(
    color = palette.cardBg,
    shape = RoundedCornerShape(8.dp),
    border = BorderStroke(1.dp, palette.border),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Icon(Icons.Default.Search, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(24.dp))
      Text("No matching 3D assets", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
      Text("Try clearing filters or adjusting your search query.", color = palette.textSecondary, fontSize = 10.5.sp)
    }
  }
}

private fun Float.q2(): Int = (this * 20f).roundToInt()
