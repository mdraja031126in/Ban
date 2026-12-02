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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.animation.FacialAnimator
import com.example.animation.FacialExpression
import com.example.model3d.Vec3
import com.example.rigging.Armature
import com.example.rigging.HandGesturePreset
import com.example.rigging.RigPreset
import com.example.ui.theme.*

@Composable
fun RiggingStudioDialog(
  armature: Armature?,
  selectedBoneId: String?,
  weightPaintMode: Boolean,
  weightPaintSubtract: Boolean,
  weightPaintRadius: Float,
  facialAnimator: FacialAnimator,
  hasSelectedMesh: Boolean,
  onGeneratePreset: (RigPreset) -> Unit,
  onSelectBone: (String) -> Unit,
  onAddCustomBone: (name: String, parentId: String?) -> Unit,
  onDeleteBone: () -> Unit,
  onMirrorBone: () -> Unit,
  onMirrorPose: () -> Unit,
  onToggleBoneLimits: (Boolean) -> Unit,
  onPoseChanged: () -> Unit,
  onSolveTwoBoneIk: (String, String, Vec3) -> Unit,
  onSolveFabrikIk: (List<String>, Vec3) -> Unit,
  onSolveFootGroundAlign: () -> Unit,
  onSolveHeadLookAt: () -> Unit,
  onResetPose: () -> Unit,
  onComputeAutoWeights: () -> Unit,
  onToggleWeightPaint: () -> Unit,
  onSetWeightSubtract: (Boolean) -> Unit,
  onSetWeightRadius: (Float) -> Unit,
  onSmoothWeights: () -> Unit,
  onMirrorWeights: () -> Unit,
  onTransferWeights: () -> Unit,
  onSetFacialExpression: (FacialExpression) -> Unit,
  onSetJawOpen: (Float) -> Unit,
  onToggleAutoBlink: () -> Unit,
  onToggleLipSync: () -> Unit,
  onSetEyelidOpen: (Float, Float) -> Unit = { _, _ -> },
  onSetEyebrowState: (Float, Float, Float) -> Unit = { _, _, _ -> },
  onTriggerManualBlink: () -> Unit = {},
  onSetFingerCurl: (Boolean, String, Float) -> Unit = { _, _, _ -> },
  onApplyHandGesture: (Boolean, HandGesturePreset) -> Unit = { _, _ -> },
  onDismiss: () -> Unit
) {
  val palette = LocalStudioPalette.current
  var activeTab by remember { mutableIntStateOf(0) }
  var newBoneName by remember { mutableStateOf("Accessory.L") }
  var handSideRight by remember { mutableStateOf(false) }

  val selectedBone = remember(armature, selectedBoneId, armature?.bones?.size) {
    armature?.bones?.firstOrNull { it.id == selectedBoneId || it.isSelected }
      ?: armature?.bones?.firstOrNull()
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .fillMaxHeight(0.90f)
        .testTag("dialog_rigging_studio"),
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
            Icon(Icons.Default.AccessibilityNew, contentDescription = "Rigging Studio", tint = palette.accent)
            Column {
              Text("Character Rigging & Weight Studio", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
              Text(
                armature?.let { "${it.name} • ${it.bones.size} bones" } ?: "No Armature in scene",
                color = palette.textSecondary,
                fontSize = 11.sp
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
              onClick = onDismiss,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_cancel_rigging_studio")
            ) {
              Text("Cancel", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp).testTag("btn_close_rigging_studio")) {
              Icon(Icons.Default.Close, contentDescription = "Close", tint = palette.textPrimary)
            }
          }
        }

        Spacer(Modifier.height(8.dp))
        TabRow(
          selectedTabIndex = activeTab,
          containerColor = palette.darkBase,
          contentColor = palette.accent
        ) {
          Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Skeleton", fontSize = 11.sp) })
          Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("IK / Hands", fontSize = 11.sp) })
          Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("Weights & Face", fontSize = 11.sp) })
        }
        Spacer(Modifier.height(10.dp))

        when (activeTab) {
          0 -> {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                Text("Auto-Generate Skeleton Preset (Auto-Fits & Skins Mesh)", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  RigPreset.entries.forEach { preset ->
                    Button(
                      onClick = { onGeneratePreset(preset) },
                      colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                      border = BorderStroke(1.dp, palette.border),
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                      modifier = Modifier.weight(1f).height(42.dp).testTag("btn_rig_${preset.name.lowercase()}")
                    ) {
                      Text(preset.label, color = palette.textPrimary, fontSize = 10.sp, maxLines = 1)
                    }
                  }
                }
              }

              item {
                Text("Custom Bone Editing", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedTextField(
                    value = newBoneName,
                    onValueChange = { newBoneName = it },
                    label = { Text("New Bone Name", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                      focusedTextColor = palette.textPrimary,
                      unfocusedTextColor = palette.textPrimary,
                      focusedBorderColor = palette.accent,
                      unfocusedBorderColor = palette.border
                    )
                  )
                  Button(
                    onClick = { onAddCustomBone(newBoneName, selectedBone?.id) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
                    modifier = Modifier.height(48.dp)
                  ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Bone", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(onClick = onMirrorBone, border = BorderStroke(1.dp, palette.borderBright), modifier = Modifier.weight(1f).height(40.dp)) {
                    Text("Mirror Bone", color = palette.textPrimary, fontSize = 10.sp)
                  }
                  OutlinedButton(onClick = onDeleteBone, border = BorderStroke(1.dp, palette.borderBright), modifier = Modifier.weight(1f).height(40.dp)) {
                    Text("Delete Selected", color = palette.textPrimary, fontSize = 10.sp)
                  }
                }
              }

              if (armature != null) {
                val rigTree = buildBoneTreeEntries(armature.bones)
                item {
                  Text("Bone Hierarchy (${armature.bones.size})", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                items(rigTree, key = { it.first.id }) { (bone, depth) ->
                  val sel = bone.id == selectedBone?.id
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(start = (depth * 12).coerceAtMost(56).dp)
                      .clip(RoundedCornerShape(6.dp))
                      .background(if (sel) palette.accent.copy(alpha = 0.22f) else palette.cardBg)
                      .clickable { onSelectBone(bone.id) }
                      .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        if (depth > 0) "└ ${bone.name}" else bone.name,
                        color = if (sel) palette.accent else palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Text(
                        "Parent: ${bone.parentId ?: "Root"} • Layer: ${bone.layer.label}",
                        color = palette.textSecondary,
                        fontSize = 10.sp
                      )
                    }
                    Text(
                      "${bone.rotation.x.toInt()}°, ${bone.rotation.y.toInt()}°, ${bone.rotation.z.toInt()}°",
                      color = palette.textPrimary,
                      fontSize = 10.sp
                    )
                  }
                }
              }
            }
          }

          1 -> {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                if (selectedBone != null) {
                  var rx by remember(selectedBone.id, selectedBone.rotation) { mutableFloatStateOf(selectedBone.rotation.x) }
                  var ry by remember(selectedBone.id, selectedBone.rotation) { mutableFloatStateOf(selectedBone.rotation.y) }
                  var rz by remember(selectedBone.id, selectedBone.rotation) { mutableFloatStateOf(selectedBone.rotation.z) }
                  var limEnabled by remember(selectedBone.id) { mutableStateOf(selectedBone.limits.enabled) }

                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Active Bone: ${selectedBone.name}", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text("Limits", color = palette.textSecondary, fontSize = 11.sp)
                      Switch(checked = limEnabled, onCheckedChange = { limEnabled = it; onToggleBoneLimits(it) })
                    }
                  }

                  PrecisionSliderField("FK Rotate X", rx, -150f..150f, unit = "°", decimals = 0, defaultValue = 0f, onValueChange = {
                    rx = it; selectedBone.rotation = selectedBone.rotation.copy(x = it); onPoseChanged()
                  }, testTagPrefix = "rig_fk_x")

                  PrecisionSliderField("FK Twist Y", ry, -150f..150f, unit = "°", decimals = 0, defaultValue = 0f, onValueChange = {
                    ry = it; selectedBone.rotation = selectedBone.rotation.copy(y = it); onPoseChanged()
                  }, testTagPrefix = "rig_fk_y")

                  PrecisionSliderField("FK Bend Z", rz, -150f..150f, unit = "°", decimals = 0, defaultValue = 0f, onValueChange = {
                    rz = it; selectedBone.rotation = selectedBone.rotation.copy(z = it); onPoseChanged()
                  }, testTagPrefix = "rig_fk_z")
                } else {
                  Text("Generate a Rig Preset in tab 1 first.", color = palette.textMuted, fontSize = 12.sp)
                }
              }

              item {
                HorizontalDivider(color = palette.border)
                Spacer(Modifier.height(4.dp))
                Text("10-Finger Hand Pose & Gestures", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                  StudioActionChip("Left Hand", onClick = { handSideRight = false }, selected = !handSideRight, modifier = Modifier.weight(1f), testTag = "chip_hand_left")
                  StudioActionChip("Right Hand", onClick = { handSideRight = true }, selected = handSideRight, modifier = Modifier.weight(1f), testTag = "chip_hand_right")
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  HandGesturePreset.entries.forEach { preset ->
                    StudioActionChip(
                      label = preset.label,
                      onClick = { onApplyHandGesture(handSideRight, preset) },
                      testTag = "btn_hand_gesture_${preset.name.lowercase()}"
                    )
                  }
                }
                Spacer(Modifier.height(6.dp))
                val suffix = if (handSideRight) "r" else "l"
                val fingerList = listOf("thumb" to "Thumb", "index" to "Index", "middle" to "Middle", "ring" to "Ring", "pinky" to "Pinky")
                fingerList.forEach { (prefix, fLabel) ->
                  val bone = armature?.bones?.firstOrNull { it.id == "${prefix}_$suffix" }
                  val curCurl = ((bone?.rotation?.x ?: 0f) / 78f).coerceIn(0f, 1f)
                  var curlState by remember(bone?.id, curCurl) { mutableFloatStateOf(curCurl) }
                  PrecisionSliderField(
                    label = "$fLabel Curl",
                    value = curlState * 100f,
                    range = 0f..100f,
                    unit = "%",
                    decimals = 0,
                    defaultValue = 0f,
                    onValueChange = { pct ->
                      curlState = pct / 100f
                      onSetFingerCurl(handSideRight, prefix, curlState)
                    },
                    testTagPrefix = "finger_${prefix}_$suffix"
                  )
                }
              }

              item {
                HorizontalDivider(color = palette.border)
                Text("IK Solvers (2-Bone, FABRIK Full-Body Chain, Foot Align, Look-At)", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Button(
                    onClick = { onSolveTwoBoneIk("shoulder_l", "arm_l", Vec3(-0.85f, 1.8f, 0.45f)) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.weight(1f).height(40.dp)
                  ) { Text("2-Bone Arm.L", fontSize = 10.sp, color = palette.textPrimary) }
                  Button(
                    onClick = { onSolveTwoBoneIk("shoulder_r", "arm_r", Vec3(0.85f, 1.8f, 0.45f)) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.weight(1f).height(40.dp)
                  ) { Text("2-Bone Arm.R", fontSize = 10.sp, color = palette.textPrimary) }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Button(
                    onClick = {
                      onSolveFabrikIk(listOf("spine", "chest", "clavicle_r", "shoulder_r", "arm_r"), Vec3(0.95f, 1.9f, 0.65f))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
                    modifier = Modifier.weight(1f).height(42.dp).testTag("btn_fabrik_reach")
                  ) { Text("FABRIK Spine+Arm Reach", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                  Button(
                    onClick = onSolveFootGroundAlign,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.cardBg),
                    border = BorderStroke(1.dp, palette.borderBright),
                    modifier = Modifier.weight(1f).height(42.dp)
                  ) { Text("Foot Ground Align", color = palette.textPrimary, fontSize = 10.sp) }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(onClick = onSolveHeadLookAt, border = BorderStroke(1.dp, palette.border), modifier = Modifier.weight(1f).height(40.dp)) {
                    Text("Head Look-At", color = palette.textPrimary, fontSize = 10.sp)
                  }
                  OutlinedButton(onClick = onMirrorPose, border = BorderStroke(1.dp, palette.border), modifier = Modifier.weight(1f).height(40.dp)) {
                    Text("Mirror Pose", color = palette.textPrimary, fontSize = 10.sp)
                  }
                  OutlinedButton(onClick = onResetPose, border = BorderStroke(1.dp, palette.border), modifier = Modifier.weight(1f).height(40.dp)) {
                    Text("Reset Pose", color = palette.textPrimary, fontSize = 10.sp)
                  }
                }
              }
            }
          }

          else -> {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                Text("Skin Weights & Interactive Weight Painting", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Button(
                    onClick = onComputeAutoWeights,
                    enabled = hasSelectedMesh && armature != null,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.textOnAccent),
                    modifier = Modifier.weight(1f).height(42.dp).testTag("btn_auto_weights")
                  ) { Text("Auto Skin Weights", fontSize = 11.sp, fontWeight = FontWeight.Bold) }

                  Button(
                    onClick = { onToggleWeightPaint(); onDismiss() },
                    enabled = hasSelectedMesh && armature != null,
                    colors = ButtonDefaults.buttonColors(
                      containerColor = if (weightPaintMode) palette.accent else palette.cardBg,
                      contentColor = if (weightPaintMode) palette.textOnAccent else palette.textPrimary
                    ),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.weight(1f).height(42.dp).testTag("btn_weight_paint_toggle")
                  ) {
                    Text(if (weightPaintMode) "Painting Active" else "Paint on Mesh", fontSize = 11.sp)
                  }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                  Text("Subtract Mode", color = palette.textPrimary, fontSize = 11.sp)
                  Switch(checked = weightPaintSubtract, onCheckedChange = onSetWeightSubtract)
                }
                PrecisionSliderField(
                  label = "Brush Radius",
                  value = weightPaintRadius,
                  range = 0.15f..1.2f,
                  unit = "m",
                  decimals = 2,
                  defaultValue = 0.45f,
                  onValueChange = onSetWeightRadius,
                  testTagPrefix = "rig_weight_radius"
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(onClick = onSmoothWeights, enabled = hasSelectedMesh, border = BorderStroke(1.dp, palette.border), modifier = Modifier.weight(1f).height(40.dp)) {
                    Text("Smooth Weights", color = palette.textPrimary, fontSize = 10.sp)
                  }
                  OutlinedButton(onClick = onMirrorWeights, enabled = hasSelectedMesh, border = BorderStroke(1.dp, palette.border), modifier = Modifier.weight(1f).height(40.dp)) {
                    Text("Mirror L->R", color = palette.textPrimary, fontSize = 10.sp)
                  }
                  OutlinedButton(onClick = onTransferWeights, enabled = hasSelectedMesh, border = BorderStroke(1.dp, palette.border), modifier = Modifier.weight(1f).height(40.dp)) {
                    Text("Transfer", color = palette.textPrimary, fontSize = 10.sp)
                  }
                }
              }

              item {
                HorizontalDivider(color = palette.border)
                Spacer(Modifier.height(4.dp))
                Text("Facial Rig: Eyelids, Eyebrows, Expressions & Lip-Sync", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  FacialExpression.entries.forEach { expr ->
                    val sel = facialAnimator.activeExpression == expr
                    FilterChip(
                      selected = sel,
                      onClick = { onSetFacialExpression(expr) },
                      label = { Text(expr.label, fontSize = 10.sp) },
                      colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent, selectedLabelColor = palette.textOnAccent)
                    )
                  }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("Auto-Blink Eye Rig", color = palette.textPrimary, fontSize = 11.sp)
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = onTriggerManualBlink, border = BorderStroke(1.dp, palette.border), contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.height(32.dp).testTag("btn_manual_blink")) {
                      Text("Blink Now", color = palette.textPrimary, fontSize = 10.sp)
                    }
                    Switch(checked = facialAnimator.autoBlinkEnabled, onCheckedChange = { onToggleAutoBlink() })
                  }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("Auto Lip-Sync Jaw Wave", color = palette.textPrimary, fontSize = 11.sp)
                  Switch(checked = facialAnimator.lipSyncActive, onCheckedChange = { onToggleLipSync() })
                }

                var lidL by remember(facialAnimator.eyelidOpenL) { mutableFloatStateOf(facialAnimator.eyelidOpenL * 100f) }
                var lidR by remember(facialAnimator.eyelidOpenR) { mutableFloatStateOf(facialAnimator.eyelidOpenR * 100f) }
                var browL by remember(facialAnimator.eyebrowHeightL) { mutableFloatStateOf(facialAnimator.eyebrowHeightL * 100f) }
                var browR by remember(facialAnimator.eyebrowHeightR) { mutableFloatStateOf(facialAnimator.eyebrowHeightR * 100f) }
                var browTilt by remember(facialAnimator.eyebrowTiltDeg) { mutableFloatStateOf(facialAnimator.eyebrowTiltDeg) }
                var jawPct by remember(facialAnimator.jawOpen) { mutableFloatStateOf(facialAnimator.jawOpen * 100f) }

                PrecisionSliderField("Left Eyelid Open", lidL, 0f..100f, unit = "%", decimals = 0, defaultValue = 100f, onValueChange = {
                  lidL = it; onSetEyelidOpen(lidL / 100f, lidR / 100f)
                }, testTagPrefix = "face_lid_l")

                PrecisionSliderField("Right Eyelid Open", lidR, 0f..100f, unit = "%", decimals = 0, defaultValue = 100f, onValueChange = {
                  lidR = it; onSetEyelidOpen(lidL / 100f, lidR / 100f)
                }, testTagPrefix = "face_lid_r")

                PrecisionSliderField("Left Eyebrow Height", browL, -100f..100f, unit = "%", decimals = 0, defaultValue = 0f, onValueChange = {
                  browL = it; onSetEyebrowState(browL / 100f, browR / 100f, browTilt)
                }, testTagPrefix = "face_brow_l")

                PrecisionSliderField("Right Eyebrow Height", browR, -100f..100f, unit = "%", decimals = 0, defaultValue = 0f, onValueChange = {
                  browR = it; onSetEyebrowState(browL / 100f, browR / 100f, browTilt)
                }, testTagPrefix = "face_brow_r")

                PrecisionSliderField("Eyebrow Tilt", browTilt, -35f..35f, unit = "°", decimals = 0, defaultValue = 0f, onValueChange = {
                  browTilt = it; onSetEyebrowState(browL / 100f, browR / 100f, browTilt)
                }, testTagPrefix = "face_brow_tilt")

                PrecisionSliderField("Manual Jaw Open", jawPct, 0f..100f, unit = "%", decimals = 0, defaultValue = 0f, onValueChange = {
                  jawPct = it; onSetJawOpen(it / 100f)
                }, testTagPrefix = "face_jaw_open")
              }
            }
          }
        }
      }
    }
  }
}
