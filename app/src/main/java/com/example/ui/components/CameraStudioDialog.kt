package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.*
import com.example.io.FileExportHelper
import com.example.model3d.Vec3
import com.example.ui.theme.*
import com.example.viewmodel.StudioViewModel

@Composable
fun CameraStudioDialog(
  viewModel: StudioViewModel,
  onDismiss: () -> Unit
) {
  val camera = viewModel.camera
  val sceneCameras by viewModel.sceneCameras.collectAsState()
  val activeCameraId by viewModel.activeCameraId.collectAsState()
  val objects by viewModel.objects.collectAsState()
  val worldSettings by viewModel.worldSettings.collectAsState()
  val vfxSnapshot by viewModel.vfxSnapshot.collectAsState()
  val viewportRevision by viewModel.viewportRevision.collectAsState()

  val activeSceneCam = remember(sceneCameras, activeCameraId) {
    sceneCameras.firstOrNull { it.id == activeCameraId } ?: sceneCameras.firstOrNull()
  }

  var selectedTab by remember { mutableStateOf("Transform & Clip") }
  var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var showRenameDialog by remember { mutableStateOf(false) }
  var renameText by remember { mutableStateOf("") }

  DisposableEffect(Unit) {
    onDispose {
      previewBitmap?.let { if (!it.isRecycled) it.recycle() }
      previewBitmap = null
    }
  }

  LaunchedEffect(
    activeCameraId,
    sceneCameras,
    objects,
    worldSettings,
    viewportRevision,
    camera.distance,
    camera.azimuth,
    camera.elevation,
    camera.focalLengthMm,
    camera.near,
    camera.far,
    camera.isOrthographic,
    camera.orthoSize,
    camera.lensShiftX,
    camera.lensShiftY,
    camera.target,
    camera.rollDeg,
    camera.isCameraViewActive
  ) {
    val snap = viewModel.getRenderCameraSnapshot(useActiveSceneCamera = true)
    val bmp = FileExportHelper.renderSceneToBitmap(
      objects = objects,
      camera = snap,
      worldSettings = worldSettings,
      requestedWidth = 360,
      requestedHeight = 200,
      vfx = vfxSnapshot
    )
    previewBitmap?.let { if (!it.isRecycled) it.recycle() }
    previewBitmap = bmp
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .fillMaxHeight(0.9f)
        .testTag("dialog_camera_studio"),
      shape = RoundedCornerShape(12.dp),
      colors = CardDefaults.cardColors(containerColor = BlenderPanelSurface),
      border = androidx.compose.foundation.BorderStroke(1.dp, BlenderBorder)
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Videocam, null, tint = BlenderOrange, modifier = Modifier.size(22.dp))
            Text("3D CAMERA & CINEMATICS", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 15.sp)
            Surface(
              color = if (camera.isCameraViewActive) BlenderOrange else Color(0xFF37474F),
              shape = RoundedCornerShape(4.dp)
            ) {
              Text(
                if (camera.isCameraViewActive) "CAMERA VIEW" else "FREE VIEW",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
            Icon(Icons.Default.Close, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
          }
        }

        Spacer(Modifier.height(8.dp))

        // Live 3D Camera Preview
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(135.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(BlenderDarkBase)
            .border(1.dp, BlenderBorder, RoundedCornerShape(8.dp))
            .testTag("camera_live_preview")
        ) {
          val bmp = previewBitmap
          if (bmp != null && !bmp.isRecycled) {
            Image(
              bitmap = bmp.asImageBitmap(),
              contentDescription = "Live 3D Camera Preview",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              Text("Rendering Live Camera Preview...", color = TextMuted, fontSize = 11.sp)
            }
          }
          Surface(
            color = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
          ) {
            val typeLbl = activeSceneCam?.cameraType?.label ?: "Perspective"
            Text(
              "LIVE: ${activeSceneCam?.name ?: camera.activeCameraName} • $typeLbl • ${camera.focalLengthMm.toInt()}mm",
              color = Color.White,
              fontSize = 9.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
          Button(
            onClick = { viewModel.toggleCameraView() },
            colors = ButtonDefaults.buttonColors(
              containerColor = if (camera.isCameraViewActive) BlenderOrange else BlenderBlue.copy(alpha = 0.9f)
            ),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).height(26.dp).testTag("btn_toggle_camera_view")
          ) {
            Text(if (camera.isCameraViewActive) "Exit View" else "Enter View (0)", fontSize = 9.sp, color = Color.White)
          }
        }

        Spacer(Modifier.height(8.dp))

        // Active Camera Switcher & CRUD Bar
        Column(
          modifier = Modifier.fillMaxWidth().background(BlenderDarkBase, RoundedCornerShape(8.dp)).padding(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text("Cameras:", fontSize = 11.sp, color = TextSecondary)
            sceneCameras.forEach { cam ->
              val isCur = cam.id == activeCameraId
              Button(
                onClick = { viewModel.setActiveCamera(cam.id) },
                colors = ButtonDefaults.buttonColors(
                  containerColor = if (isCur) BlenderOrange else BlenderCardBg
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.height(28.dp)
              ) {
                Text(cam.name, fontSize = 11.sp, color = if (isCur) Color.White else TextPrimary)
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedButton(
              onClick = { viewModel.addCamera() },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.height(28.dp).testTag("btn_add_camera")
            ) {
              Icon(Icons.Default.Add, null, tint = BlenderCyan, modifier = Modifier.size(14.dp))
              Spacer(Modifier.width(3.dp))
              Text("Add", fontSize = 10.sp, color = BlenderCyan)
            }
            OutlinedButton(
              onClick = { activeSceneCam?.let { viewModel.duplicateCamera(it.id) } },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.height(28.dp).testTag("btn_duplicate_camera")
            ) {
              Icon(Icons.Default.ContentCopy, null, tint = TextPrimary, modifier = Modifier.size(13.dp))
              Spacer(Modifier.width(3.dp))
              Text("Duplicate", fontSize = 10.sp, color = TextPrimary)
            }
            OutlinedButton(
              onClick = {
                activeSceneCam?.let {
                  renameText = it.name
                  showRenameDialog = true
                }
              },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.height(28.dp)
            ) {
              Icon(Icons.Default.Edit, null, tint = TextPrimary, modifier = Modifier.size(13.dp))
              Spacer(Modifier.width(3.dp))
              Text("Rename", fontSize = 10.sp, color = TextPrimary)
            }
            if (sceneCameras.size > 1) {
              OutlinedButton(
                onClick = { activeSceneCam?.let { viewModel.deleteCamera(it.id) } },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp).testTag("btn_delete_camera")
              ) {
                Icon(Icons.Default.Delete, null, tint = BlenderRed, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(3.dp))
                Text("Delete", fontSize = 10.sp, color = BlenderRed)
              }
            }
          }
        }

        Spacer(Modifier.height(8.dp))

        // Tabs
        val tabs = listOf("Transform & Clip", "Lens & Optics", "Cinematic Shots", "Composition", "Tracking & Shake")
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          tabs.forEach { tab ->
            val sel = selectedTab == tab
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (sel) BlenderOrange else BlenderCardBg)
                .clickable { selectedTab = tab }
                .padding(horizontal = 10.dp, vertical = 6.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(tab, fontSize = 10.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, color = if (sel) Color.White else TextPrimary)
            }
          }
        }

        Spacer(Modifier.height(8.dp))

        // Tab Content
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          when (selectedTab) {
            "Transform & Clip" -> {
              if (activeSceneCam != null) {
                item {
                  Text("CAMERA TYPE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                  Spacer(Modifier.height(4.dp))
                  val camTypes = listOf(
                    CameraType.PERSPECTIVE,
                    CameraType.ORTHOGRAPHIC,
                    CameraType.PANORAMIC,
                    CameraType.CINEMATIC,
                    CameraType.TRACKING
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                  ) {
                    camTypes.forEach { ct ->
                      val isSel = activeSceneCam.cameraType == ct
                      Box(
                        modifier = Modifier
                          .clip(RoundedCornerShape(5.dp))
                          .background(if (isSel) BlenderOrange else BlenderCardBg)
                          .clickable {
                            viewModel.updateSceneCamera(
                              activeSceneCam.copy(
                                cameraType = ct,
                                isOrthographic = (ct == CameraType.ORTHOGRAPHIC)
                              )
                            )
                          }
                          .padding(horizontal = 8.dp, vertical = 5.dp)
                      ) {
                        Text(ct.label, fontSize = 10.sp, color = if (isSel) Color.White else TextPrimary)
                      }
                    }
                  }
                }

                item {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text("POSITION (X, Y, Z)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      TextButton(
                        onClick = { viewModel.focusSelectedObject() },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(24.dp)
                      ) {
                        Text("Focus Selected", fontSize = 10.sp, color = BlenderCyan)
                      }
                      TextButton(
                        onClick = {
                          viewModel.updateSceneCamera(
                            activeSceneCam.copy(
                              transform = activeSceneCam.transform.copy(
                                position = camera.getEyePosition(),
                                rotation = Vec3(camera.elevationDeg, camera.azimuthDeg, camera.rollDeg)
                              ),
                              targetPosition = camera.target,
                              distance = camera.distance
                            )
                          )
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(24.dp)
                      ) {
                        Text("Match Viewport", fontSize = 10.sp, color = BlenderOrange)
                      }
                    }
                  }
                  val pos = activeSceneCam.transform.position
                  CamSlider("Pos X", pos.x, -30f..30f) { x ->
                    val nextT = activeSceneCam.transform.copy(position = pos.copy(x = x))
                    viewModel.updateSceneCamera(activeSceneCam.copy(transform = nextT))
                  }
                  CamSlider("Pos Y", pos.y, -15f..30f) { y ->
                    val nextT = activeSceneCam.transform.copy(position = pos.copy(y = y))
                    viewModel.updateSceneCamera(activeSceneCam.copy(transform = nextT))
                  }
                  CamSlider("Pos Z", pos.z, -30f..30f) { z ->
                    val nextT = activeSceneCam.transform.copy(position = pos.copy(z = z))
                    viewModel.updateSceneCamera(activeSceneCam.copy(transform = nextT))
                  }
                }

                item {
                  Text("ROTATION & ROLL", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                  val rot = activeSceneCam.transform.rotation
                  CamSlider("Pitch X°", rot.x, -85f..85f) { px ->
                    val pitchRad = px * (kotlin.math.PI.toFloat() / 180f)
                    val yawRad = rot.y * (kotlin.math.PI.toFloat() / 180f)
                    val dist = activeSceneCam.distance.coerceIn(1f, 80f)
                    val p = activeSceneCam.transform.position
                    val tgt = Vec3(
                      p.x - dist * kotlin.math.cos(pitchRad) * kotlin.math.sin(yawRad),
                      p.y - dist * kotlin.math.sin(pitchRad),
                      p.z - dist * kotlin.math.cos(pitchRad) * kotlin.math.cos(yawRad)
                    )
                    viewModel.updateSceneCamera(
                      activeSceneCam.copy(
                        transform = activeSceneCam.transform.copy(rotation = rot.copy(x = px)),
                        targetPosition = tgt
                      )
                    )
                  }
                  CamSlider("Yaw Y°", rot.y, -180f..180f) { py ->
                    val pitchRad = rot.x * (kotlin.math.PI.toFloat() / 180f)
                    val yawRad = py * (kotlin.math.PI.toFloat() / 180f)
                    val dist = activeSceneCam.distance.coerceIn(1f, 80f)
                    val p = activeSceneCam.transform.position
                    val tgt = Vec3(
                      p.x - dist * kotlin.math.cos(pitchRad) * kotlin.math.sin(yawRad),
                      p.y - dist * kotlin.math.sin(pitchRad),
                      p.z - dist * kotlin.math.cos(pitchRad) * kotlin.math.cos(yawRad)
                    )
                    viewModel.updateSceneCamera(
                      activeSceneCam.copy(
                        transform = activeSceneCam.transform.copy(rotation = rot.copy(y = py)),
                        targetPosition = tgt
                      )
                    )
                  }
                  CamSlider("Dutch Roll°", activeSceneCam.rollDeg, -45f..45f) { r ->
                    viewModel.updateSceneCamera(activeSceneCam.copy(rollDeg = r))
                  }
                }

                item {
                  Text("CLIPPING, ORTHO & LENS SHIFT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                  if (activeSceneCam.isOrthographic || activeSceneCam.cameraType == CameraType.ORTHOGRAPHIC) {
                    CamSlider("Ortho Scale", activeSceneCam.orthoSize, 0.5f..30f) { os ->
                      viewModel.updateSceneCamera(activeSceneCam.copy(orthoSize = os))
                    }
                  }
                  CamSlider("Near Clip", activeSceneCam.nearClip, 0.01f..5f) { nc ->
                    viewModel.updateSceneCamera(activeSceneCam.copy(nearClip = nc.coerceAtMost(activeSceneCam.farClip - 1f)))
                  }
                  CamSlider("Far Clip", activeSceneCam.farClip, 20f..1000f) { fc ->
                    viewModel.updateSceneCamera(activeSceneCam.copy(farClip = fc.coerceAtLeast(activeSceneCam.nearClip + 5f)))
                  }
                  CamSlider("Shift X", activeSceneCam.lensShiftX, -0.35f..0.35f) { sx ->
                    viewModel.updateSceneCamera(activeSceneCam.copy(lensShiftX = sx))
                  }
                  CamSlider("Shift Y", activeSceneCam.lensShiftY, -0.35f..0.35f) { sy ->
                    viewModel.updateSceneCamera(activeSceneCam.copy(lensShiftY = sy))
                  }
                }
              }
            }

            "Lens & Optics" -> {
              item {
                Text("LENS PRESETS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                Spacer(Modifier.height(6.dp))
                val lenses = LensPreset.values()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  lenses.toList().chunked(3).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      rowItems.forEach { lp ->
                        Box(
                          modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (camera.focalLengthMm == lp.focalLengthMm) BlenderOrange else BlenderCardBg)
                            .clickable { viewModel.setCameraLensPreset(lp) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                          contentAlignment = Alignment.Center
                        ) {
                          Text(lp.label, fontSize = 9.sp, color = TextPrimary)
                        }
                      }
                    }
                  }
                }
              }

              item {
                Text("Focal Length & Field of View", fontSize = 11.sp, color = TextSecondary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("${camera.focalLengthMm.toInt()} mm", fontSize = 12.sp, color = BlenderCyan, fontWeight = FontWeight.Bold, modifier = Modifier.width(55.dp))
                  Slider(
                    value = camera.focalLengthMm,
                    onValueChange = { mm ->
                      camera.setFocalLength(mm)
                      activeSceneCam?.let { viewModel.updateSceneCamera(it.copy(focalLengthMm = mm)) }
                    },
                    valueRange = 12f..300f,
                    modifier = Modifier.weight(1f)
                  )
                  val fovDeg = (camera.getFovFromFocalLength() * (180f / kotlin.math.PI.toFloat())).toInt()
                  Text("FOV: ${fovDeg}°", fontSize = 10.sp, color = TextSecondary, modifier = Modifier.width(55.dp))
                }
              }

              item {
                Text("APERTURE / F-STOP", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                Spacer(Modifier.height(4.dp))
                val fStops = listOf(1.4f, 2.0f, 2.8f, 4.0f, 5.6f, 8.0f, 11f, 16f)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  fStops.forEach { fs ->
                    val isCur = camera.fStop == fs
                    Box(
                      modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isCur) BlenderOrange else BlenderCardBg)
                        .clickable {
                          camera.fStop = fs
                          activeSceneCam?.let { viewModel.updateSceneCamera(it.copy(fStop = fs)) }
                        }
                        .padding(vertical = 6.dp),
                      contentAlignment = Alignment.Center
                    ) {
                      Text("f/$fs", fontSize = 9.sp, color = if (isCur) Color.White else TextPrimary)
                    }
                  }
                }
              }

              item {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text("Depth of Field (DoF)", fontSize = 12.sp, color = TextPrimary)
                  Switch(
                    checked = camera.depthOfFieldEnabled,
                    onCheckedChange = { dof ->
                      camera.depthOfFieldEnabled = dof
                      activeSceneCam?.let { viewModel.updateSceneCamera(it.copy(depthOfFieldEnabled = dof)) }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = BlenderOrange, checkedTrackColor = Color(0xFFE65100))
                  )
                }
                if (camera.depthOfFieldEnabled) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Focus: ${"%.1f".format(camera.focusDistance)}m", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(80.dp))
                    Slider(
                      value = camera.focusDistance,
                      onValueChange = { fd ->
                        camera.focusDistance = fd
                        activeSceneCam?.let { viewModel.updateSceneCamera(it.copy(focusDistance = fd)) }
                      },
                      valueRange = 0.5f..35f,
                      modifier = Modifier.weight(1f)
                    )
                  }
                }
              }

              item {
                Text("RENDER ASPECT RATIO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                Spacer(Modifier.height(4.dp))
                val ratios = CameraAspectRatio.values()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  ratios.toList().chunked(2).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      rowItems.forEach { r ->
                        val isCur = camera.cameraAspectRatio == r
                        Box(
                          modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isCur) BlenderOrange else BlenderCardBg)
                            .clickable { viewModel.setCameraAspectRatio(r) }
                            .padding(vertical = 6.dp, horizontal = 6.dp),
                          contentAlignment = Alignment.Center
                        ) {
                          Text(r.label, fontSize = 10.sp, color = if (isCur) Color.White else TextPrimary)
                        }
                      }
                    }
                  }
                }
              }
            }

            "Cinematic Shots" -> {
              item {
                Text("CINEMATIC CAMERA PRESETS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                Text("Instant Blender-quality camera framings centered on selected object", fontSize = 10.sp, color = TextSecondary)
                Spacer(Modifier.height(6.dp))
              }
              val presets = CameraShotPreset.values()
              items(presets.toList().chunked(2)) { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  pair.forEach { p ->
                    Button(
                      onClick = { viewModel.applyCameraShotPreset(p) },
                      colors = ButtonDefaults.buttonColors(containerColor = BlenderCardBg),
                      shape = RoundedCornerShape(6.dp),
                      modifier = Modifier.weight(1f).height(40.dp)
                    ) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.CameraAlt, null, tint = BlenderOrange, modifier = Modifier.size(14.dp))
                        Text(p.label, fontSize = 10.sp, color = Color.White)
                      }
                    }
                  }
                }
              }
            }

            "Composition" -> {
              item {
                Text("VIEWPORT COMPOSITION GUIDES", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                Spacer(Modifier.height(6.dp))
                val guides = camera.compositionGuides

                CompositionToggleRow("Passepartout Dark Frame", guides.showCameraFrame) {
                  viewModel.setCompositionGuides(guides.copy(showCameraFrame = it))
                }
                CompositionToggleRow("Rule of Thirds (3x3 Grid)", guides.showRuleOfThirds) {
                  viewModel.setCompositionGuides(guides.copy(showRuleOfThirds = it))
                }
                CompositionToggleRow("Center Crosshair", guides.showCenterCrosshair) {
                  viewModel.setCompositionGuides(guides.copy(showCenterCrosshair = it))
                }
                CompositionToggleRow("Safe Areas (Title & Action)", guides.showSafeAreas) {
                  viewModel.setCompositionGuides(guides.copy(showSafeAreas = it))
                }
                CompositionToggleRow("Horizon Line", guides.showHorizonLine) {
                  viewModel.setCompositionGuides(guides.copy(showHorizonLine = it))
                }
                CompositionToggleRow("Lock Camera to View (Orbit moves active camera)", guides.lockCameraToView) {
                  viewModel.setCameraLockToView(it)
                }

                Spacer(Modifier.height(8.dp))
                Text("Passepartout Opacity: ${(guides.passepartoutOpacity * 100).toInt()}%", fontSize = 11.sp, color = TextSecondary)
                Slider(
                  value = guides.passepartoutOpacity,
                  onValueChange = { viewModel.setCompositionGuides(guides.copy(passepartoutOpacity = it)) },
                  valueRange = 0.2f..0.95f
                )
              }
            }

            "Tracking & Shake" -> {
              item {
                Text("TARGET TRACKING / LOOK-AT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = BlenderOrange)
                Spacer(Modifier.height(6.dp))
                Text("Select scene object for active camera to continuously track:", fontSize = 10.sp, color = TextSecondary)
                Spacer(Modifier.height(4.dp))
                val curTargetId = activeSceneCam?.targetObjectId ?: camera.focusTargetObjectId
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Button(
                    onClick = {
                      camera.focusTargetObjectId = null
                      activeSceneCam?.let { viewModel.updateSceneCamera(it.copy(targetObjectId = null)) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (curTargetId == null) BlenderOrange else BlenderCardBg),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.height(28.dp)
                  ) {
                    Text("Free Aim", fontSize = 10.sp, color = Color.White)
                  }
                  objects.filter { it.type == ObjectType.MESH }.forEach { obj ->
                    val isSel = curTargetId == obj.id
                    Button(
                      onClick = {
                        camera.focusTargetObjectId = obj.id
                        camera.target = obj.transform.position
                        activeSceneCam?.let {
                          viewModel.updateSceneCamera(
                            it.copy(
                              targetObjectId = obj.id,
                              targetPosition = obj.transform.position
                            )
                          )
                        }
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = if (isSel) BlenderOrange else BlenderCardBg),
                      shape = RoundedCornerShape(4.dp),
                      modifier = Modifier.height(28.dp)
                    ) {
                      Text(obj.name, fontSize = 10.sp, color = if (isSel) Color.White else TextPrimary)
                    }
                  }
                }
              }

              item {
                Spacer(Modifier.height(8.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text("Handheld Camera Shake", fontSize = 12.sp, color = TextPrimary)
                  Switch(
                    checked = camera.cameraShakeEnabled,
                    onCheckedChange = { viewModel.toggleCameraShake(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = BlenderOrange, checkedTrackColor = Color(0xFFE65100))
                  )
                }
                if (camera.cameraShakeEnabled) {
                  Text("Shake Intensity: ${"%.3f".format(camera.shakeIntensity)}", fontSize = 11.sp, color = TextSecondary)
                  Slider(
                    value = camera.shakeIntensity,
                    onValueChange = { si ->
                      camera.shakeIntensity = si
                      activeSceneCam?.let { viewModel.updateSceneCamera(it.copy(shakeIntensity = si)) }
                    },
                    valueRange = 0.005f..0.08f
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (showRenameDialog && activeSceneCam != null) {
    AlertDialog(
      onDismissRequest = { showRenameDialog = false },
      title = { Text("Rename Camera", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = renameText,
          onValueChange = { renameText = it },
          label = { Text("Camera Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.renameCamera(activeSceneCam.id, renameText)
            showRenameDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = BlenderOrange)
        ) { Text("Save") }
      },
      dismissButton = {
        TextButton(onClick = { showRenameDialog = false }) { Text("Cancel", color = TextSecondary) }
      },
      containerColor = BlenderPanelSurface
    )
  }
}

@Composable
private fun CamSlider(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  onValueChange: (Float) -> Unit
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(label, fontSize = 10.sp, color = TextSecondary, modifier = Modifier.width(74.dp))
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onValueChange,
      valueRange = range,
      modifier = Modifier.weight(1f).height(24.dp),
      colors = SliderDefaults.colors(thumbColor = BlenderOrange, activeTrackColor = BlenderOrange, inactiveTrackColor = BlenderBorder)
    )
    Text("%.2f".format(value), fontSize = 10.sp, color = TextPrimary, modifier = Modifier.width(44.dp))
  }
}

@Composable
private fun CompositionToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(label, fontSize = 11.sp, color = TextPrimary)
    Checkbox(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors = CheckboxDefaults.colors(checkedColor = BlenderOrange)
    )
  }
}

