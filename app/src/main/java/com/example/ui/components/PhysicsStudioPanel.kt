package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model3d.Vec3
import com.example.physics.*
import com.example.ui.theme.*

@Composable
fun EnhancedPhysicsControlBar(
  rigidBody: RigidBodySimulator,
  multiRigidWorld: MultiRigidBodyWorld,
  ragdollSolver: RagdollSolver,
  softBodySolver: SoftBodyMeshSolver,
  hairRopeSim: HairRopeVerletSim,
  fluidOceanSolver: FluidOceanWaveSolver,
  particles: ParticleSimulator,
  cloth: ClothSimulator,
  worldSettings: PhysicsWorldSettings,
  onToggleRigidBody: () -> Unit,
  onToggleMultiRigid: () -> Unit,
  onApplyImpulse: () -> Unit,
  onToggleCloth: () -> Unit,
  onToggleSoftBody: () -> Unit,
  onToggleHairRope: () -> Unit,
  onToggleOcean: () -> Unit,
  onSetRagdollMode: (RagdollMode) -> Unit,
  onSelectPreset: (ParticlePreset) -> Unit,
  onWindChange: (Float) -> Unit,
  onResetPhysics: () -> Unit,
  onOpenSettings: () -> Unit,
  onToggleParticles: () -> Unit = { particles.isEmitting = !particles.isEmitting },
  hasActiveCloth: Boolean = false,
  onResetCloth: () -> Unit = {},
  onRemoveCloth: () -> Unit = {},
  onClose: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  var activePreset by remember { mutableStateOf(particles.preset) }

  Card(
    modifier = modifier
      .widthIn(max = 350.dp)
      .heightIn(max = 185.dp),
    colors = CardDefaults.cardColors(containerColor = BlenderHeader.copy(alpha = 0.96f)),
    border = BorderStroke(1.dp, BlenderBorder),
    shape = RoundedCornerShape(10.dp)
  ) {
    Column(
      modifier = Modifier
        .verticalScroll(rememberScrollState())
        .padding(7.dp),
      verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text("Physics Quick Bar", color = BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (onClose != null) {
          StudioPanelCloseButton(
            onClick = onClose,
            contentDescription = "Close Physics Bar",
            size = 26.dp,
            testTag = "btn_close_physics_bar"
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Button(
          onClick = onToggleMultiRigid,
          colors = ButtonDefaults.buttonColors(containerColor = if (multiRigidWorld.isRunning) BlenderBlue else BlenderOrange),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.height(28.dp).testTag("btn_toggle_physics")
        ) { Text(if (multiRigidWorld.isRunning) "Pause World" else "Multi-Rigid", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }

        Button(
          onClick = onToggleRigidBody,
          colors = ButtonDefaults.buttonColors(containerColor = if (rigidBody.isRunning) BlenderBlue else BlenderCardBg),
          border = BorderStroke(1.dp, BlenderBorder),
          contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
          modifier = Modifier.height(28.dp)
        ) { Text(if (rigidBody.isRunning) "Drop: ON" else "Drop", color = Color.White, fontSize = 10.sp) }

        Button(
          onClick = onApplyImpulse,
          colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
          border = BorderStroke(1.dp, BlenderBorder),
          contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
          modifier = Modifier.height(28.dp)
        ) { Text("Kick!", color = BlenderYellow, fontSize = 10.sp, fontWeight = FontWeight.Bold) }

        Button(
          onClick = onToggleCloth,
          colors = ButtonDefaults.buttonColors(containerColor = if (cloth.isRunning) BlenderCyan else BlenderCardBg),
          border = BorderStroke(1.dp, BlenderBorder),
          contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
          modifier = Modifier.height(28.dp).testTag("btn_toggle_cloth")
        ) { Text("Cloth", color = if (cloth.isRunning) Color.Black else Color.White, fontSize = 10.sp) }

        if (hasActiveCloth) {
          Button(
            onClick = onResetCloth,
            colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
            border = BorderStroke(1.dp, BlenderCyan.copy(alpha = 0.7f)),
            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
            modifier = Modifier.height(28.dp).testTag("btn_reset_cloth")
          ) { Text("Reset Cloth", color = BlenderCyan, fontSize = 10.sp) }

          Button(
            onClick = onRemoveCloth,
            colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
            border = BorderStroke(1.dp, BlenderRed.copy(alpha = 0.75f)),
            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
            modifier = Modifier.height(28.dp).testTag("btn_remove_cloth")
          ) { Text("Remove Cloth", color = BlenderRed, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) }
        }

        Button(
          onClick = onToggleSoftBody,
          colors = ButtonDefaults.buttonColors(containerColor = if (softBodySolver.isRunning) BlenderGreen else BlenderCardBg),
          border = BorderStroke(1.dp, BlenderBorder),
          contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
          modifier = Modifier.height(28.dp)
        ) { Text("SoftBody", color = Color.White, fontSize = 10.sp) }
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Button(
          onClick = {
            val next = if (ragdollSolver.mode == RagdollMode.OFF) RagdollMode.FULL_BODY else RagdollMode.OFF
            onSetRagdollMode(next)
          },
          colors = ButtonDefaults.buttonColors(containerColor = if (ragdollSolver.mode != RagdollMode.OFF) BlenderRed else BlenderCardBg),
          border = BorderStroke(1.dp, BlenderBorder),
          contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
          modifier = Modifier.height(28.dp).testTag("btn_ragdoll_quick")
        ) { Text(if (ragdollSolver.mode == RagdollMode.OFF) "Ragdoll" else "Ragdoll: ON", color = Color.White, fontSize = 10.sp) }

        Button(
          onClick = onToggleHairRope,
          colors = ButtonDefaults.buttonColors(containerColor = if (hairRopeSim.isRunning) BlenderOrange else BlenderCardBg),
          border = BorderStroke(1.dp, BlenderBorder),
          contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
          modifier = Modifier.height(28.dp)
        ) { Text("Hair/Rope", color = Color.White, fontSize = 10.sp) }

        Button(
          onClick = onToggleOcean,
          colors = ButtonDefaults.buttonColors(containerColor = if (fluidOceanSolver.isRunning) BlenderBlue else BlenderCardBg),
          border = BorderStroke(1.dp, BlenderBorder),
          contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
          modifier = Modifier.height(28.dp)
        ) { Text("Ocean", color = Color.White, fontSize = 10.sp) }

        Button(
          onClick = onToggleParticles,
          colors = ButtonDefaults.buttonColors(containerColor = if (particles.isEmitting) BlenderGreen else BlenderCardBg),
          border = BorderStroke(1.dp, BlenderBorder),
          contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
          modifier = Modifier.height(28.dp).testTag("btn_toggle_particles_fx")
        ) { Text(if (particles.isEmitting) "FX: ON" else "FX: Off", color = Color.White, fontSize = 10.sp) }

        Button(
          onClick = onOpenSettings,
          colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
          border = BorderStroke(1.dp, BlenderOrangeLight),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.height(28.dp).testTag("btn_physics_studio_dialog")
        ) { Text("Engine / Bake", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }

        Button(
          onClick = onResetPhysics,
          colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
          border = BorderStroke(1.dp, BlenderBorder),
          contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
          modifier = Modifier.height(28.dp)
        ) { Text("Reset", color = TextPrimary, fontSize = 10.sp) }
      }

      Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ParticlePreset.entries.forEach { preset ->
          FilterChip(
            selected = activePreset == preset,
            onClick = { activePreset = preset; onSelectPreset(preset) },
            label = { Text(preset.label, fontSize = 9.sp) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = BlenderOrange,
              selectedLabelColor = Color.White,
              containerColor = BlenderCardBg,
              labelColor = TextPrimary
            ),
            modifier = Modifier.height(26.dp)
          )
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Wind: ${"%.1f".format(worldSettings.windForce.x)}", color = TextPrimary, fontSize = 10.sp, modifier = Modifier.width(60.dp))
        Slider(
          value = worldSettings.windForce.x,
          onValueChange = onWindChange,
          valueRange = -8f..8f,
          modifier = Modifier.weight(1f).height(20.dp),
          colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange)
        )
      }
    }
  }
}

@Composable
fun PhysicsSettingsDialog(
  worldSettings: PhysicsWorldSettings,
  ragdollSolver: RagdollSolver,
  hasSelectedObject: Boolean,
  hasArmature: Boolean,
  onUpdateWorld: (PhysicsWorldSettings) -> Unit,
  onSetBodyRole: (BodyMotionRole) -> Unit,
  onSetRagdollMode: (RagdollMode) -> Unit,
  onSetRagdollBlend: (Float) -> Unit,
  onTriggerRagdollBlast: () -> Unit,
  onRagdollGetUp: () -> Unit,
  onBakePhysics: () -> Unit,
  onBakeRagdoll: () -> Unit,
  onResetAll: () -> Unit,
  onDismiss: () -> Unit
) {
  var tab by remember { mutableIntStateOf(0) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.84f),
      shape = RoundedCornerShape(14.dp),
      color = BlenderPanelSurface
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Science, contentDescription = "Physics Engine", tint = BlenderOrange)
            Text("Physics World, Ragdoll & Simulation Bake", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = TextPrimary)
          }
        }

        Spacer(Modifier.height(8.dp))
        TabRow(selectedTabIndex = tab, containerColor = BlenderDarkBase, contentColor = BlenderOrange) {
          Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Ragdoll & Roles", fontSize = 11.sp) })
          Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("World & Fields", fontSize = 11.sp) })
          Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Bake & Cache", fontSize = 11.sp) })
        }
        Spacer(Modifier.height(10.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          when (tab) {
            0 -> {
              item {
                Text("Selected Object Collision Role", color = BlenderOrange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  BodyMotionRole.entries.forEach { role ->
                    Button(
                      onClick = { onSetBodyRole(role) },
                      enabled = hasSelectedObject,
                      colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
                      modifier = Modifier.weight(1f).height(40.dp)
                    ) { Text(role.label.substringBefore(' '), fontSize = 10.sp) }
                  }
                }
              }

              item {
                HorizontalDivider(color = BlenderBorder)
                Spacer(Modifier.height(4.dp))
                Text("Character Ragdoll Solver", color = BlenderCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  RagdollMode.entries.forEach { mode ->
                    val sel = ragdollSolver.mode == mode
                    Button(
                      onClick = { onSetRagdollMode(mode) },
                      colors = ButtonDefaults.buttonColors(containerColor = if (sel) BlenderRed else BlenderCardBg),
                      contentPadding = PaddingValues(horizontal = 6.dp),
                      modifier = Modifier.weight(1f).height(40.dp)
                    ) { Text(mode.label.substringBefore(' '), fontSize = 10.sp) }
                  }
                }
                Spacer(Modifier.height(6.dp))
                PhySlider("Animation <-> Ragdoll Blend", ragdollSolver.blendFactor, 0f, 1f, onSetRagdollBlend)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Button(
                    onClick = onTriggerRagdollBlast,
                    colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
                    modifier = Modifier.weight(1f).height(42.dp)
                  ) { Text("Impact Blast!", fontSize = 11.sp) }
                  Button(
                    onClick = onRagdollGetUp,
                    colors = ButtonDefaults.buttonColors(containerColor = BlenderGreen),
                    modifier = Modifier.weight(1f).height(42.dp)
                  ) { Text("Get-Up Recovery", fontSize = 11.sp) }
                }
              }
            }

            1 -> {
              item {
                PhySlider("Gravity Y (m/s²)", worldSettings.gravityY, -25f, 5f) {
                  onUpdateWorld(worldSettings.copy(gravityY = it))
                }
                PhySlider("Air Drag / Damping", worldSettings.airDrag, 0f, 0.15f) {
                  onUpdateWorld(worldSettings.copy(airDrag = it))
                }
                PhySlider("Substeps (${worldSettings.substeps})", worldSettings.substeps.toFloat(), 1f, 8f) {
                  onUpdateWorld(worldSettings.copy(substeps = it.toInt().coerceIn(1, 8)))
                }
                PhySlider("Solver Iterations (${worldSettings.solverIterations})", worldSettings.solverIterations.toFloat(), 2f, 12f) {
                  onUpdateWorld(worldSettings.copy(solverIterations = it.toInt().coerceIn(2, 12)))
                }
                HorizontalDivider(color = BlenderBorder)
                Text("Force Fields (Wind, Turbulence, Vortex, Magnet)", color = BlenderCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                PhySlider("Wind X", worldSettings.windForce.x, -10f, 10f) {
                  onUpdateWorld(worldSettings.copy(windForce = worldSettings.windForce.copy(x = it)))
                }
                PhySlider("Wind Z", worldSettings.windForce.z, -10f, 10f) {
                  onUpdateWorld(worldSettings.copy(windForce = worldSettings.windForce.copy(z = it)))
                }
                PhySlider("Turbulence", worldSettings.turbulenceStrength, 0f, 12f) {
                  onUpdateWorld(worldSettings.copy(turbulenceStrength = it))
                }
                PhySlider("Vortex Swirl", worldSettings.vortexStrength, 0f, 15f) {
                  onUpdateWorld(worldSettings.copy(vortexStrength = it))
                }
                PhySlider("Magnet (+Attract / -Repel)", worldSettings.magneticStrength, -15f, 15f) {
                  onUpdateWorld(worldSettings.copy(magneticStrength = it))
                }
              }
            }

            else -> {
              item {
                Card(colors = CardDefaults.cardColors(containerColor = BlenderDarkBase), shape = RoundedCornerShape(8.dp)) {
                  Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Baked Simulation Cache", color = BlenderOrange, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Cached Timeline Frames: ${PhysicsBakeCache.cachedFramesCount}", color = TextPrimary, fontSize = 11.sp)
                    Text("Baking records simulated world transforms & skeleton rotations directly into keyframes for smooth playback.", color = TextSecondary, fontSize = 10.sp)
                  }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                  onClick = { onBakePhysics(); onDismiss() },
                  colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange),
                  modifier = Modifier.fillMaxWidth().height(46.dp).testTag("btn_bake_physics")
                ) { Text("Bake Rigid Physics to Timeline (72f)", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                Spacer(Modifier.height(8.dp))
                Button(
                  onClick = { onBakeRagdoll(); onDismiss() },
                  enabled = hasArmature,
                  colors = ButtonDefaults.buttonColors(containerColor = BlenderCyan),
                  modifier = Modifier.fillMaxWidth().height(46.dp).testTag("btn_bake_ragdoll")
                ) { Text("Bake Ragdoll Skeleton to Timeline (60f)", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                  onClick = onResetAll,
                  modifier = Modifier.fillMaxWidth().height(42.dp)
                ) { Text("Reset All Physics & Simulators", color = BlenderRed, fontSize = 11.sp) }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PhySlider(label: String, value: Float, min: Float, max: Float, onChange: (Float) -> Unit) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, color = TextPrimary, fontSize = 11.sp)
      Text("%.2f".format(value), color = BlenderOrange, fontSize = 10.sp)
    }
    Slider(value = value.coerceIn(min, max), onValueChange = onChange, valueRange = min..max, modifier = Modifier.height(22.dp))
  }
}
