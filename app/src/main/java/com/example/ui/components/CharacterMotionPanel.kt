package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.animation.*
import com.example.ui.theme.*

@Composable
fun MotionStudioDialog(
  walkCfg: WalkCycleConfig,
  activeBvhClip: BvhClip?,
  isControllerActive: Boolean,
  onUpdateWalkConfig: (WalkCycleConfig) -> Unit,
  onPreviewAction: (CharacterAction) -> Unit,
  onBakeAction: (CharacterAction, Boolean, Int) -> Unit,
  onToggleControllerMode: () -> Unit,
  onLoadSampleBvh: () -> Unit,
  onImportBvhFile: () -> Unit,
  onRetargetBvh: (extractRoot: Boolean, smoothWindow: Int) -> Unit,
  onExportBvh: () -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalStudioPalette.current
  var activeTab by remember { mutableIntStateOf(0) }
  var selectedCategory by remember { mutableStateOf("All") }
  var moveRootForward by remember { mutableStateOf(true) }
  var cycleCount by remember { mutableIntStateOf(2) }
  var extractBvhRoot by remember { mutableStateOf(true) }
  var bvhSmoothWin by remember { mutableIntStateOf(3) }

  val actionCount = CharacterAction.entries.size
  val categories = remember { listOf("All", "Locomotion", "Acrobatics", "Posture", "Combat & Emotes", "Creature / Style") }
  val filteredActions = remember(selectedCategory) {
    if (selectedCategory == "All") CharacterAction.entries.toList()
    else CharacterAction.entries.filter { it.category == selectedCategory }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.88f).testTag("dialog_motion_studio"),
      shape = RoundedCornerShape(14.dp),
      color = palette.panelSurface,
      border = BorderStroke(1.dp, palette.border)
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = "Motion Studio", tint = palette.accent)
            Column {
              Text("Character Motion & BVH Mocap Studio", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
              Text("$actionCount Procedural Actions • Walk Cycle Engine • BVH Retargeting", color = palette.textSecondary, fontSize = 10.sp)
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_cancel_motion_studio")) {
              Text("Cancel", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp).testTag("btn_close_motion_studio")) {
              Icon(Icons.Default.Close, contentDescription = "Close", tint = palette.textPrimary)
            }
          }
        }

        Spacer(Modifier.height(8.dp))
        TabRow(selectedTabIndex = activeTab, containerColor = palette.darkBase, contentColor = palette.accent) {
          Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("$actionCount Actions", fontSize = 11.sp) })
          Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Walk Cycle & Control", fontSize = 11.sp) })
          Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("BVH Mocap", fontSize = 11.sp) })
        }
        Spacer(Modifier.height(10.dp))

        when (activeTab) {
          0 -> {
            Column(modifier = Modifier.weight(1f)) {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                categories.forEach { cat ->
                  FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat, fontSize = 10.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent, selectedLabelColor = palette.textOnAccent)
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Checkbox(checked = moveRootForward, onCheckedChange = { moveRootForward = it })
                  Text("Move Root Forward", color = palette.textPrimary, fontSize = 11.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text("Loops:", color = palette.textSecondary, fontSize = 11.sp)
                  listOf(1, 2, 3).forEach { c ->
                    Box(
                      modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (cycleCount == c) palette.accent else palette.cardBg)
                        .clickable { cycleCount = c }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) { Text("${c}x", color = if (cycleCount == c) palette.textOnAccent else palette.textPrimary, fontSize = 10.sp) }
                  }
                }
              }

              LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filteredActions, key = { it.name }) { action ->
                  Card(
                    colors = CardDefaults.cardColors(containerColor = palette.cardBg),
                    border = BorderStroke(1.dp, palette.border),
                    shape = RoundedCornerShape(8.dp)
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(action.label, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("${action.category} • ${action.durationFrames} frames", color = palette.textSecondary, fontSize = 10.sp)
                      }
                      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                          onClick = { onPreviewAction(action) },
                          border = BorderStroke(1.dp, palette.borderBright),
                          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                          modifier = Modifier.height(34.dp)
                        ) { Text("Pose", color = palette.textPrimary, fontSize = 10.sp) }
                        Button(
                          onClick = { onBakeAction(action, moveRootForward, cycleCount); onDismiss() },
                          colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
                          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                          modifier = Modifier.height(34.dp).testTag("btn_bake_${action.name.lowercase()}")
                        ) { Text("Bake & Play", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                      }
                    }
                  }
                }
              }
            }
          }

          1 -> {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              item {
                Button(
                  onClick = { onToggleControllerMode(); onDismiss() },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = if (isControllerActive) palette.cardBg else palette.accent,
                    contentColor = if (isControllerActive) palette.textPrimary else palette.textOnAccent
                  ),
                  border = BorderStroke(1.dp, palette.borderBright),
                  modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_toggle_character_controller")
                ) {
                  Icon(Icons.Default.SportsEsports, contentDescription = "Controller Mode", modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(
                    if (isControllerActive) "Stop Interactive Game Controller" else "Launch Live Character Controller (D-Pad + Jump)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
                Spacer(Modifier.height(6.dp))
                Text("Walk Cycle Biomechanics Parameters", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
              }

              item {
                PrecisionSliderField("Speed Multiplier", walkCfg.speed, 0.4f..2.2f, unit = "x", decimals = 2, defaultValue = 1.0f, onValueChange = { onUpdateWalkConfig(walkCfg.copy(speed = it)) })
                PrecisionSliderField("Stride Length", walkCfg.strideLength, 0.5f..3.2f, unit = "m", decimals = 2, defaultValue = 1.6f, onValueChange = { onUpdateWalkConfig(walkCfg.copy(strideLength = it)) })
                PrecisionSliderField("Step Height", walkCfg.stepHeight, 0.05f..0.6f, unit = "m", decimals = 2, defaultValue = 0.25f, onValueChange = { onUpdateWalkConfig(walkCfg.copy(stepHeight = it)) })
                PrecisionSliderField("Heel Strike", walkCfg.heelStrikeAngle, 0f..45f, unit = "°", decimals = 0, defaultValue = 18f, onValueChange = { onUpdateWalkConfig(walkCfg.copy(heelStrikeAngle = it)) })
                PrecisionSliderField("Toe Off", walkCfg.toeOffAngle, 0f..55f, unit = "°", decimals = 0, defaultValue = 28f, onValueChange = { onUpdateWalkConfig(walkCfg.copy(toeOffAngle = it)) })
                PrecisionSliderField("Foot Roll", walkCfg.footRoll, 0f..35f, unit = "°", decimals = 0, defaultValue = 14f, onValueChange = { onUpdateWalkConfig(walkCfg.copy(footRoll = it)) })
                PrecisionSliderField("Hip Sway", walkCfg.hipSway, 0f..20f, unit = "°", decimals = 0, defaultValue = 7f, onValueChange = { onUpdateWalkConfig(walkCfg.copy(hipSway = it)) })
                PrecisionSliderField("Pelvis Bounce", walkCfg.pelvisBounce, 0f..0.25f, unit = "m", decimals = 2, defaultValue = 0.08f, onValueChange = { onUpdateWalkConfig(walkCfg.copy(pelvisBounce = it)) })
                PrecisionSliderField("Arm Swing", walkCfg.armSwing, 0f..65f, unit = "°", decimals = 0, defaultValue = 32f, onValueChange = { onUpdateWalkConfig(walkCfg.copy(armSwing = it)) })
                PrecisionSliderField("Spine Twist", walkCfg.spineTwist, 0f..25f, unit = "°", decimals = 0, defaultValue = 10f, onValueChange = { onUpdateWalkConfig(walkCfg.copy(spineTwist = it)) })

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("Head Stabilization", color = palette.textPrimary, fontSize = 11.sp)
                  Switch(checked = walkCfg.headStabilize, onCheckedChange = { onUpdateWalkConfig(walkCfg.copy(headStabilize = it)) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("Foot Ground Alignment IK", color = palette.textPrimary, fontSize = 11.sp)
                  Switch(checked = walkCfg.groundAlign, onCheckedChange = { onUpdateWalkConfig(walkCfg.copy(groundAlign = it)) })
                }
              }
            }
          }

          else -> {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("Biovision Hierarchy (.BVH) Motion Capture", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = onImportBvhFile,
                  colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                  border = BorderStroke(1.dp, palette.border),
                  modifier = Modifier.weight(1f).height(44.dp).testTag("btn_import_bvh")
                ) {
                  Icon(Icons.Default.FileUpload, contentDescription = "Pick BVH", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Import .BVH File", color = palette.textPrimary, fontSize = 11.sp)
                }
                Button(
                  onClick = onLoadSampleBvh,
                  colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                  border = BorderStroke(1.dp, palette.border),
                  modifier = Modifier.weight(1f).height(44.dp).testTag("btn_sample_bvh")
                ) {
                  Icon(Icons.AutoMirrored.Filled.DirectionsWalk, contentDescription = "Sample BVH", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Sample Mocap", color = palette.textPrimary, fontSize = 11.sp)
                }
              }

              Card(colors = CardDefaults.cardColors(containerColor = palette.darkBase), border = BorderStroke(1.dp, palette.border), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  if (activeBvhClip != null) {
                    Text("Clip: ${activeBvhClip.name}", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                      "Joints: ${activeBvhClip.joints.size} | Frames: ${activeBvhClip.frameCount} | FPS: ${(1f / activeBvhClip.frameTimeSec).toInt()}",
                      color = palette.textPrimary,
                      fontSize = 11.sp
                    )
                    Text(
                      "Sample hierarchy: ${activeBvhClip.joints.take(6).joinToString { it.name }}...",
                      color = palette.textSecondary,
                      fontSize = 10.sp
                    )
                  } else {
                    Text("No BVH clip loaded yet. Tap 'Import .BVH File' or 'Sample Mocap'.", color = palette.textMuted, fontSize = 11.sp)
                  }
                }
              }

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Extract Root Motion (Travel)", color = palette.textPrimary, fontSize = 11.sp)
                Switch(checked = extractBvhRoot, onCheckedChange = { extractBvhRoot = it })
              }
              PrecisionSliderField(
                label = "Jitter Filter Window",
                value = bvhSmoothWin.toFloat(),
                range = 1f..7f,
                unit = "f",
                decimals = 0,
                defaultValue = 3f,
                onValueChange = { bvhSmoothWin = it.toInt().coerceIn(1, 7) }
              )

              Button(
                onClick = { onRetargetBvh(extractBvhRoot, bvhSmoothWin); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
                modifier = Modifier.fillMaxWidth().height(46.dp).testTag("btn_retarget_bvh")
              ) {
                Icon(Icons.Default.Transform, contentDescription = "Retarget", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Retarget BVH onto Character Rig & Play", fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }

              OutlinedButton(
                onClick = onExportBvh,
                border = BorderStroke(1.dp, palette.borderBright),
                modifier = Modifier.fillMaxWidth().height(42.dp).testTag("btn_export_bvh")
              ) {
                Icon(Icons.Default.FileDownload, contentDescription = "Export BVH", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export Rig Animation as .BVH", color = palette.textPrimary, fontSize = 11.sp)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun CharacterControllerOverlay(
  controller: CharacterController,
  onMoveInput: (Float, Float) -> Unit,
  onJump: () -> Unit,
  onToggleCrouch: () -> Unit,
  onToggleSprint: () -> Unit,
  onEmote: (CharacterAction) -> Unit,
  onRagdollToggle: () -> Unit,
  onExit: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalStudioPalette.current
  Card(
    modifier = modifier.fillMaxWidth(0.96f),
    colors = CardDefaults.cardColors(containerColor = palette.header.copy(alpha = 0.94f)),
    border = BorderStroke(1.dp, palette.borderBright),
    shape = RoundedCornerShape(10.dp)
  ) {
    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          "Controller: ${controller.currentAction.label} • ${if (controller.isGrounded) "Grounded" else "Air(${controller.jumpCount})"}",
          color = palette.accent,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold
        )
        TextButton(onClick = onExit, contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.height(28.dp).testTag("btn_exit_char_ctrl")) {
          Text("Exit", color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
          DirBtn("◄", -1f, 0f, onMoveInput)
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DirBtn("▲", 0f, 1f, onMoveInput)
            DirBtn("▼", 0f, -1f, onMoveInput)
          }
          DirBtn("►", 1f, 0f, onMoveInput)
          Button(
            onClick = { onMoveInput(0f, 0f) },
            colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
            border = BorderStroke(1.dp, palette.border),
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.height(36.dp)
          ) { Text("Stop", color = palette.textSecondary, fontSize = 9.sp) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.End) {
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(
              onClick = onJump,
              colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
              contentPadding = PaddingValues(horizontal = 8.dp),
              modifier = Modifier.height(34.dp).testTag("btn_ctrl_jump")
            ) { Text("Jump 2x", fontSize = 9.sp, fontWeight = FontWeight.Bold) }
            Button(
              onClick = onToggleSprint,
              colors = ButtonDefaults.buttonColors(
                containerColor = if (controller.isSprinting) palette.accent else palette.cardBg,
                contentColor = if (controller.isSprinting) palette.textOnAccent else palette.textPrimary
              ),
              contentPadding = PaddingValues(horizontal = 8.dp),
              modifier = Modifier.height(34.dp)
            ) { Text("Sprint", fontSize = 9.sp) }
            Button(
              onClick = onToggleCrouch,
              colors = ButtonDefaults.buttonColors(
                containerColor = if (controller.isCrouching) palette.accent else palette.cardBg,
                contentColor = if (controller.isCrouching) palette.textOnAccent else palette.textPrimary
              ),
              contentPadding = PaddingValues(horizontal = 8.dp),
              modifier = Modifier.height(34.dp)
            ) { Text("Crouch", fontSize = 9.sp) }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SmallActionPill("Wave") { onEmote(CharacterAction.WAVE) }
            SmallActionPill("Dance") { onEmote(CharacterAction.DANCE) }
            SmallActionPill("Punch") { onEmote(CharacterAction.PUNCH) }
            SmallActionPill("Kick") { onEmote(CharacterAction.KICK) }
            SmallActionPill("Ragdoll") { onRagdollToggle() }
          }
        }
      }
    }
  }
}

@Composable
private fun DirBtn(label: String, dx: Float, dz: Float, onMove: (Float, Float) -> Unit) {
  val palette = LocalStudioPalette.current
  Button(
    onClick = { onMove(dx, dz) },
    colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
    border = BorderStroke(1.dp, palette.border),
    contentPadding = PaddingValues(0.dp),
    modifier = Modifier.size(36.dp)
  ) { Text(label, color = palette.textPrimary, fontSize = 12.sp) }
}

@Composable
private fun SmallActionPill(label: String, onClick: () -> Unit) {
  val palette = LocalStudioPalette.current
  Box(
    modifier = Modifier
      .clip(RoundedCornerShape(4.dp))
      .background(palette.cardBg)
      .clickable(onClick = onClick)
      .padding(horizontal = 7.dp, vertical = 5.dp)
  ) {
    Text(label, color = palette.textPrimary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
  }
}
