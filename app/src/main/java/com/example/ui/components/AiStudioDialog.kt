package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.*
import com.example.model3d.Vec3
import com.example.rigging.Armature
import com.example.rigging.Bone
import com.example.ui.theme.*
import kotlinx.coroutines.launch

import androidx.compose.ui.platform.testTag

private enum class AiHubTab(val label: String) {
  GEN_3D("3D Gen"),
  SCENE_CMD("Scene AI"),
  TEX_MAT("Tex / Mat"),
  MESH_AI("Mesh AI"),
  ASSISTANT("Assistant"),
  API_CONFIG("API")
}

@Composable
fun AiGeneratorDialog(
  isLoading: Boolean,
  errorMessage: String?,
  aiSettings: AiSettings,
  connectionResult: ApiConnectionTestResult?,
  assistantAnswer: String,
  sceneCommandSummary: String = "",
  meshReport: AiMeshReport?,
  hasSelectedObject: Boolean,
  onGenerate3D: (String, AiGenCategory) -> Unit,
  onExecuteSceneCommand: (String) -> Unit = {},
  onPickImageFor3D: (String) -> Unit,
  onEnhancePrompt: suspend (String, AiGenCategory) -> Result<String>,
  onGenerateTexture: (String) -> Unit,
  onGenerateMaterial: (String) -> Unit,
  onRunMeshAi: (isRepairMode: Boolean) -> Unit,
  onAskAssistant: (String) -> Unit,
  onSaveSettings: (AiSettings) -> Unit,
  onTestConnection: () -> Unit,
  onRetryLast: () -> Unit,
  onDismiss: () -> Unit
) {
  val scope = rememberCoroutineScope()
  var activeTab by remember { mutableStateOf(AiHubTab.GEN_3D) }
  var prompt by remember { mutableStateOf("") }
  var sceneCmdPrompt by remember { mutableStateOf("Build alpine mountain highway with a red sports car driving an oval track and Sunset lighting") }
  var selectedCategory by remember { mutableStateOf(AiGenCategory.GENERAL) }
  var texPrompt by remember { mutableStateOf("Weathered brushed titanium with rivets") }
  var matPrompt by remember { mutableStateOf("Iridescent Sapphire Crystal Glass") }
  var question by remember { mutableStateOf("How do I add smooth bevels and clean UVs to my mesh?") }

  var draftProvider by remember(aiSettings) { mutableStateOf(aiSettings.providerMode) }
  var draftModel by remember(aiSettings) { mutableStateOf(aiSettings.modelTier) }
  var draftProxy by remember(aiSettings) { mutableStateOf(aiSettings.customProxyUrl) }
  var draftTimeout by remember(aiSettings) { mutableIntStateOf(aiSettings.timeoutSeconds) }
  var isEnhancing by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = { if (!isLoading) onDismiss() },
    confirmButton = {
      when (activeTab) {
        AiHubTab.GEN_3D -> Button(
          onClick = { if (prompt.isNotBlank()) onGenerate3D(prompt, selectedCategory) },
          enabled = !isLoading && prompt.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange)
        ) {
          if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
            Spacer(Modifier.width(6.dp))
            Text("Generating...")
          } else {
            Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Generate 3D")
          }
        }
        AiHubTab.SCENE_CMD -> Button(
          onClick = { if (sceneCmdPrompt.isNotBlank()) onExecuteSceneCommand(sceneCmdPrompt) },
          enabled = !isLoading && sceneCmdPrompt.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
          modifier = Modifier.heightIn(min = 48.dp).testTag("btn_ai_execute_scene_cmd")
        ) {
          if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
            Spacer(Modifier.width(6.dp))
            Text("Staging...")
          } else {
            Icon(Icons.Default.MovieCreation, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Run Scene AI")
          }
        }
        AiHubTab.API_CONFIG -> Button(
          onClick = {
            onSaveSettings(AiSettings(draftProvider, draftModel, draftProxy, draftTimeout))
          },
          colors = ButtonDefaults.buttonColors(containerColor = BlenderGreen)
        ) {
          Text("Save API Config")
        }
        else -> TextButton(onClick = onDismiss, enabled = !isLoading) {
          Text("Done", color = TextPrimary)
        }
      }
    },
    dismissButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (errorMessage != null && !isLoading) {
          TextButton(onClick = onRetryLast) {
            Text("Retry", color = BlenderCyan, fontWeight = FontWeight.Bold)
          }
        }
        TextButton(onClick = onDismiss, enabled = !isLoading) {
          Text("Close", color = TextSecondary)
        }
      }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.AutoAwesome, null, tint = BlenderOrange)
        Spacer(Modifier.width(8.dp))
        Text("IN3D AI Studio (Gemini / App Check)", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          AiHubTab.entries.forEach { tab ->
            val sel = tab == activeTab
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(if (sel) BlenderOrange else BlenderCardBg)
                .clickable { activeTab = tab }
                .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
              Text(tab.label, color = if (sel) Color.White else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
          }
        }

        when (activeTab) {
          AiHubTab.GEN_3D -> {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              AiGenCategory.entries.forEach { cat ->
                FilterChip(
                  selected = selectedCategory == cat,
                  onClick = { selectedCategory = cat },
                  label = { Text(cat.label, fontSize = 10.sp) },
                  colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BlenderOrange, selectedLabelColor = Color.White),
                  modifier = Modifier.height(26.dp)
                )
              }
            }

            OutlinedTextField(
              value = prompt,
              onValueChange = { prompt = it },
              placeholder = { Text("Describe object, character, vehicle, building...", fontSize = 11.sp) },
              modifier = Modifier.fillMaxWidth(),
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BlenderOrange, unfocusedBorderColor = BlenderBorder,
                focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary
              )
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              OutlinedButton(
                onClick = {
                  if (prompt.isNotBlank()) {
                    isEnhancing = true
                    scope.launch {
                      val res = onEnhancePrompt(prompt, selectedCategory)
                      res.onSuccess { prompt = it }
                      isEnhancing = false
                    }
                  }
                },
                enabled = !isLoading && !isEnhancing && prompt.isNotBlank(),
                modifier = Modifier.weight(1f).height(32.dp),
                contentPadding = PaddingValues(horizontal = 6.dp)
              ) {
                Icon(Icons.Default.AutoFixHigh, null, tint = BlenderCyan, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isEnhancing) "Enhancing..." else "Prompt Assist", fontSize = 10.sp, color = BlenderCyan)
              }

              OutlinedButton(
                onClick = { onPickImageFor3D(prompt) },
                enabled = !isLoading,
                modifier = Modifier.weight(1f).height(32.dp),
                contentPadding = PaddingValues(horizontal = 6.dp)
              ) {
                Icon(Icons.Default.AddPhotoAlternate, null, tint = BlenderYellow, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Image-to-3D", fontSize = 10.sp, color = BlenderYellow)
              }
            }

            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              listOf("Armored Knight", "Sports Coupe", "Alpine Cabin", "Mechanical Wolf").forEach { idea ->
                SuggestionChip(onClick = { prompt = idea }, label = { Text(idea, fontSize = 10.sp, color = TextPrimary) })
              }
            }
          }

          AiHubTab.SCENE_CMD -> {
            Text(
              "Direct the 3D engine with natural language: generate terrain worlds, spawn rigged vehicles/characters, set lighting, materials & camera orbit.",
              color = TextSecondary,
              fontSize = 11.sp
            )
            OutlinedTextField(
              value = sceneCmdPrompt,
              onValueChange = { sceneCmdPrompt = it },
              label = { Text("Scene Director Command", fontSize = 10.sp) },
              placeholder = { Text("e.g. Coastal valley with speedboat + sunset lighting", fontSize = 10.sp) },
              minLines = 2,
              maxLines = 4,
              modifier = Modifier.fillMaxWidth().testTag("input_ai_scene_cmd"),
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BlenderOrange, unfocusedBorderColor = BlenderBorder,
                focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary
              )
            )
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              listOf(
                "Mountain chase + red sports car",
                "Cyber city + neon rim + robot",
                "Coastal sunset + speedboat",
                "360 studio turntable + chrome material"
              ).forEach { quick ->
                SuggestionChip(
                  onClick = { sceneCmdPrompt = quick },
                  label = { Text(quick, fontSize = 10.sp, color = TextPrimary) }
                )
              }
            }
            if (sceneCommandSummary.isNotBlank()) {
              Card(colors = CardDefaults.cardColors(containerColor = BlenderDarkBase), shape = RoundedCornerShape(6.dp)) {
                Text(
                  sceneCommandSummary,
                  color = BlenderCyan,
                  fontSize = 11.sp,
                  modifier = Modifier.padding(8.dp)
                )
              }
            }
          }

          AiHubTab.TEX_MAT -> {
            if (!hasSelectedObject) {
              Text("Select a 3D mesh in the scene to apply generated textures or PBR shaders.", color = BlenderYellow, fontSize = 11.sp)
            }
            OutlinedTextField(
              value = texPrompt,
              onValueChange = { texPrompt = it },
              label = { Text("AI Texture Prompt (Nano Banana 2.1)", fontSize = 10.sp) },
              modifier = Modifier.fillMaxWidth()
            )
            Button(
              onClick = { onGenerateTexture(texPrompt) },
              enabled = !isLoading && hasSelectedObject && texPrompt.isNotBlank(),
              colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
              modifier = Modifier.fillMaxWidth()
            ) { Text("Generate & Apply Tileable Texture", fontSize = 11.sp) }

            HorizontalDivider(color = BlenderBorder)
            OutlinedTextField(
              value = matPrompt,
              onValueChange = { matPrompt = it },
              label = { Text("AI Material / Shader Prompt", fontSize = 10.sp) },
              modifier = Modifier.fillMaxWidth()
            )
            Button(
              onClick = { onGenerateMaterial(matPrompt) },
              enabled = !isLoading && hasSelectedObject && matPrompt.isNotBlank(),
              colors = ButtonDefaults.buttonColors(containerColor = BlenderBlue),
              modifier = Modifier.fillMaxWidth()
            ) { Text("Generate & Apply PBR Shader", fontSize = 11.sp) }
          }

          AiHubTab.MESH_AI -> {
            Text("Inspect selected mesh topology with Gemini and apply manifold repair or 4GB-safe decimation.", color = TextSecondary, fontSize = 11.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Button(
                onClick = { onRunMeshAi(true) },
                enabled = !isLoading && hasSelectedObject,
                colors = ButtonDefaults.buttonColors(containerColor = BlenderGreen),
                modifier = Modifier.weight(1f)
              ) { Text("AI Repair", fontSize = 11.sp) }
              Button(
                onClick = { onRunMeshAi(false) },
                enabled = !isLoading && hasSelectedObject,
                colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
                modifier = Modifier.weight(1f)
              ) { Text("AI Optimize", fontSize = 11.sp) }
            }
            if (meshReport != null) {
              Card(colors = CardDefaults.cardColors(containerColor = BlenderDarkBase), shape = RoundedCornerShape(6.dp)) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  Text(meshReport.summary, color = TextPrimary, fontSize = 11.sp)
                  Text("Action: ${meshReport.recommendedAction}", color = BlenderCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                  Text("Decimate Ratio: ${"%.2f".format(meshReport.suggestedDecimateRatio)} | Solidify: ${meshReport.needsSolidify}", color = TextSecondary, fontSize = 10.sp)
                }
              }
            }
          }

          AiHubTab.ASSISTANT -> {
            OutlinedTextField(
              value = question,
              onValueChange = { question = it },
              label = { Text("Ask Modeling / Rigging / Shader Coach", fontSize = 10.sp) },
              modifier = Modifier.fillMaxWidth()
            )
            Button(
              onClick = { if (question.isNotBlank()) onAskAssistant(question) },
              enabled = !isLoading && question.isNotBlank(),
              colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
              modifier = Modifier.fillMaxWidth()
            ) { Text(if (isLoading) "Streaming Reply..." else "Ask Modeling Assistant", fontSize = 11.sp) }
            if (assistantAnswer.isNotBlank()) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(max = 180.dp)
                  .background(BlenderDarkBase, RoundedCornerShape(6.dp))
                  .verticalScroll(rememberScrollState())
                  .padding(8.dp)
              ) {
                Text(assistantAnswer, color = TextPrimary, fontSize = 11.sp)
              }
            }
          }

          AiHubTab.API_CONFIG -> {
            Text("Provider Mode", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            AiProviderMode.entries.forEach { pm ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { draftProvider = pm }
              ) {
                RadioButton(selected = draftProvider == pm, onClick = { draftProvider = pm })
                Text(pm.label, color = TextPrimary, fontSize = 11.sp)
              }
            }

            if (draftProvider == AiProviderMode.CUSTOM_BACKEND_PROXY) {
              OutlinedTextField(
                value = draftProxy,
                onValueChange = { draftProxy = it },
                label = { Text("HTTPS Backend Endpoint", fontSize = 10.sp) },
                placeholder = { Text("https://api.yourdomain.com/in3d-ai", fontSize = 10.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
              )
            }

            Text("Model Tier", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            AiModelTier.entries.forEach { tier ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { draftModel = tier }
              ) {
                RadioButton(selected = draftModel == tier, onClick = { draftModel = tier })
                Text(tier.label, color = TextPrimary, fontSize = 11.sp)
              }
            }

            Text("Timeout: ${draftTimeout}s", color = TextSecondary, fontSize = 11.sp)
            Slider(
              value = draftTimeout.toFloat(),
              onValueChange = { draftTimeout = it.toInt() },
              valueRange = 30f..60f,
              modifier = Modifier.height(24.dp)
            )

            OutlinedButton(
              onClick = {
                onSaveSettings(AiSettings(draftProvider, draftModel, draftProxy, draftTimeout))
                onTestConnection()
              },
              enabled = !isLoading,
              modifier = Modifier.fillMaxWidth()
            ) {
              Icon(Icons.Default.NetworkCheck, null, tint = BlenderCyan, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Test Live AI Connection", fontSize = 11.sp, color = BlenderCyan)
            }

            if (connectionResult != null) {
              Text(
                connectionResult.message,
                color = if (connectionResult.success) BlenderGreen else BlenderRed,
                fontSize = 11.sp
              )
            }
          }
        }

        if (errorMessage != null) {
          Card(colors = CardDefaults.cardColors(containerColor = BlenderRed.copy(alpha = 0.16f))) {
            Text(
              errorMessage,
              color = BlenderRed,
              fontSize = 11.sp,
              modifier = Modifier.padding(8.dp)
            )
          }
        }
      }
    },
    containerColor = BlenderPanelSurface,
    shape = RoundedCornerShape(12.dp)
  )
}

@Composable
fun ArmaturePoseBar(
  armature: Armature,
  onPoseChanged: () -> Unit,
  onSolveIk: (upperId: String, lowerId: String, target: Vec3) -> Unit = { _, _, _ -> },
  onResetPose: () -> Unit = {},
  selectedBoneId: String? = null,
  onSelectBone: (String) -> Unit = {},
  showBones: Boolean = true,
  onToggleShowBones: () -> Unit = {},
  onUpdateBoneRotation: ((String, Vec3) -> Unit)? = null,
  onExit: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  if (armature.bones.isEmpty()) return
  val activeIdx = armature.bones.indexOfFirst { it.id == selectedBoneId || it.isSelected }.coerceAtLeast(0)
  val bone: Bone = armature.bones[activeIdx]
  var rotX by remember(bone.id, bone.rotation) { mutableFloatStateOf(bone.rotation.x) }
  var rotY by remember(bone.id, bone.rotation) { mutableFloatStateOf(bone.rotation.y) }
  var rotZ by remember(bone.id, bone.rotation) { mutableFloatStateOf(bone.rotation.z) }

  fun pushBoneRot(nextRot: Vec3) {
    if (onUpdateBoneRotation != null) {
      onUpdateBoneRotation(bone.id, nextRot)
    } else {
      bone.rotation = nextRot
      onPoseChanged()
    }
  }

  Card(
    modifier = modifier.width(268.dp).testTag("armature_pose_bar"),
    colors = CardDefaults.cardColors(containerColor = palette.panelSurface.copy(alpha = 0.96f)),
    border = BorderStroke(1.dp, palette.border),
    shape = RoundedCornerShape(10.dp)
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            "Bone ${activeIdx + 1}/${armature.bones.size}: ${bone.name}",
            color = palette.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
          )
          if (bone.parentId != null) {
            Text("Parent: ${bone.parentId}", color = palette.textMuted, fontSize = 9.sp, maxLines = 1)
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
          TextButton(
            onClick = {
              val prevIdx = (activeIdx - 1 + armature.bones.size) % armature.bones.size
              val nextId = armature.bones[prevIdx].id
              armature.bones.forEach { it.isSelected = (it.id == nextId) }
              onSelectBone(nextId)
            },
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
            modifier = Modifier.height(24.dp).testTag("btn_pose_prev_bone")
          ) { Text("Prev", fontSize = 10.sp, color = palette.secondaryAccent) }
          TextButton(
            onClick = {
              val nextIdx = (activeIdx + 1) % armature.bones.size
              val nextId = armature.bones[nextIdx].id
              armature.bones.forEach { it.isSelected = (it.id == nextId) }
              onSelectBone(nextId)
            },
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
            modifier = Modifier.height(24.dp).testTag("btn_pose_next_bone")
          ) { Text("Next", fontSize = 10.sp, color = palette.secondaryAccent) }
          if (onExit != null) {
            TextButton(
              onClick = onExit,
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
              modifier = Modifier.height(24.dp).testTag("btn_exit_pose_mode")
            ) { Text("Exit", fontSize = 10.sp, color = BlenderRed, fontWeight = FontWeight.Bold) }
          }
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(
          onClick = onToggleShowBones,
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
          border = BorderStroke(1.dp, if (showBones) palette.secondaryAccent else palette.border),
          modifier = Modifier.weight(1f).height(26.dp).testTag("btn_pose_toggle_bones")
        ) {
          Text(if (showBones) "Bones: ON" else "Bones: OFF", fontSize = 9.sp, color = if (showBones) palette.secondaryAccent else palette.textSecondary)
        }
        OutlinedButton(
          onClick = {
            rotX = 0f; rotY = 0f; rotZ = 0f
            bone.localOffset = Vec3.ZERO
            pushBoneRot(Vec3.ZERO)
          },
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
          border = BorderStroke(1.dp, palette.border),
          modifier = Modifier.height(26.dp).testTag("btn_pose_reset_bone")
        ) { Text("Zero Bone", fontSize = 9.sp, color = palette.textPrimary) }
        OutlinedButton(
          onClick = {
            rotX = 0f; rotY = 0f; rotZ = 0f
            onResetPose()
          },
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
          border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.65f)),
          modifier = Modifier.height(26.dp).testTag("btn_pose_reset_all")
        ) { Text("Reset All", fontSize = 9.sp, color = palette.danger) }
      }

      Text("Rotate X: ${rotX.toInt()}°", color = palette.textSecondary, fontSize = 10.sp)
      Slider(
        value = rotX.coerceIn(-160f, 160f),
        onValueChange = {
          rotX = it
          pushBoneRot(Vec3(it, rotY, rotZ))
        },
        valueRange = -160f..160f,
        modifier = Modifier.height(22.dp).testTag("slider_pose_rot_x")
      )

      Text("Twist Y: ${rotY.toInt()}°", color = palette.textSecondary, fontSize = 10.sp)
      Slider(
        value = rotY.coerceIn(-160f, 160f),
        onValueChange = {
          rotY = it
          pushBoneRot(Vec3(rotX, it, rotZ))
        },
        valueRange = -160f..160f,
        modifier = Modifier.height(22.dp).testTag("slider_pose_rot_y")
      )

      Text("Bend Z: ${rotZ.toInt()}°", color = palette.textSecondary, fontSize = 10.sp)
      Slider(
        value = rotZ.coerceIn(-160f, 160f),
        onValueChange = {
          rotZ = it
          pushBoneRot(Vec3(rotX, rotY, it))
        },
        valueRange = -160f..160f,
        modifier = Modifier.height(22.dp).testTag("slider_pose_rot_z")
      )

      Text("2-Bone IK Quick Targets:", color = palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(
          onClick = { onSolveIk("shoulder_l", "arm_l", Vec3(-0.9f, 1.75f, 0.35f)) },
          contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
          modifier = Modifier.weight(1f).height(26.dp)
        ) { Text("IK Arm.L", fontSize = 9.sp, color = palette.secondaryAccent) }
        OutlinedButton(
          onClick = { onSolveIk("shoulder_r", "arm_r", Vec3(0.9f, 1.75f, 0.35f)) },
          contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
          modifier = Modifier.weight(1f).height(26.dp)
        ) { Text("IK Arm.R", fontSize = 9.sp, color = palette.secondaryAccent) }
        OutlinedButton(
          onClick = { onSolveIk("thigh_l", "shin_l", Vec3(-0.25f, -0.8f, 0.55f)) },
          contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
          modifier = Modifier.weight(1f).height(26.dp)
        ) { Text("IK Leg.L", fontSize = 9.sp, color = palette.positive) }
      }
    }
  }
}
